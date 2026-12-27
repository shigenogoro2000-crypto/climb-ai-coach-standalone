package com.climbcoach.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.nio.ByteBuffer
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** User-consented capture plus on-device Climb screen text recognition. */
class ScreenCaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        private const val CHANNEL_ID = "climb_capture"
        private const val NOTIFICATION_ID = 4102
        private const val TAG = "ClimbCapture"
        private const val OCR_INTERVAL_MS = 1100L
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var worker: HandlerThread? = null
    private var recognizer: TextRecognizer? = null
    private var parser: ClimbScreenParser? = null
    private val autoTracker = AutoDraftTracker()
    private val sideStabilizer = SideDetectionStabilizer(requiredSamples = 2, minimumConfidence = 0.76f)
    @Volatile private var recognitionInFlight = false
    private var lastRecognitionAt = 0L
    private var lastPublishedSignature = ""
    private var frameCount = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Climb AI Coach is observing")
            .setContentText("On-device screen reading is active. Tap Stop in Climb AI Coach to end it.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        @Suppress("DEPRECATION")
        val resultData = intent?.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        if (resultCode == 0 || resultData == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        beginCapture(resultCode, resultData)
        return START_NOT_STICKY
    }

    private fun beginCapture(resultCode: Int, resultData: Intent) {
        try {
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
            val width = metrics.widthPixels
            val height = metrics.heightPixels
            val density = metrics.densityDpi

            val iconNames = assets.open("climb_icons.txt").bufferedReader().use { it.readLines() }
            parser = ClimbScreenParser(iconNames)
            recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            worker = HandlerThread("ClimbFrameObserver").also { it.start() }
            val handler = Handler(worker!!.looper)
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader!!.setOnImageAvailableListener({ reader ->
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                frameCount++
                val now = System.currentTimeMillis()
                if (recognitionInFlight || now - lastRecognitionAt < OCR_INTERVAL_MS) {
                    image.close()
                    return@setOnImageAvailableListener
                }
                lastRecognitionAt = now
                recognizeFrame(image)
            }, handler)

            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    Log.i(TAG, "MediaProjection was stopped by the system/user")
                    stopSelf()
                }
            }, handler)
            virtualDisplay = projection?.createVirtualDisplay(
                "ClimbAICoachCapture", width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader!!.surface, null, handler
            )
            Log.i(TAG, "Climb observer ready at ${width}x${height}; OCR stays on-device.")
        } catch (error: Exception) {
            Log.e(TAG, "Unable to start screen observation", error)
            stopSelf()
        }
    }

    private fun recognizeFrame(image: Image) {
        val textRecognizer = recognizer
        if (textRecognizer == null) {
            image.close()
            return
        }
        recognitionInFlight = true
        try {
            // ML Kit cannot take an RGBA media.Image, so copy it into a Bitmap.
            val plane = image.planes[0]
            val pixels = ByteBuffer.allocateDirect(plane.rowStride * image.height)
            pixels.put(plane.buffer)
            pixels.rewind()
            val bitmap = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(pixels)
            image.close()
            OverlayService.bounds?.let { Canvas(bitmap).drawRect(it, Paint().apply { color = Color.BLACK }) }
            val input = InputImage.fromBitmap(bitmap, 0)
            textRecognizer.process(input)
                .addOnSuccessListener { result ->
                    val ocrLines = result.textBlocks.flatMap { block ->
                        block.lines.mapNotNull { line ->
                            val bounds = line.boundingBox ?: return@mapNotNull null
                            OcrLineBox(line.text, bounds.left, bounds.top, bounds.right, bounds.bottom)
                        }
                    }
                    val observation = parser?.parse(result.text, ocrLines, bitmap) ?: return@addOnSuccessListener
                    val trackerUpdate = autoTracker.observe(observation)
                    val stableSide = sideStabilizer.observe(observation.detectedSide, observation.sideConfidence)
                    val update = trackerUpdate.copy(
                        detectedSide = stableSide?.first,
                        sideConfidence = stableSide?.second ?: 0f
                    )
                    val confirmedKey = update.confirmed?.let {
                        "${it.actionNumber}:${it.actor}:${it.type}:${it.icon}"
                    }.orEmpty()
                    val signature = listOf(
                        observation.signature(), update.detectedSide.orEmpty(),
                        update.status, confirmedKey
                    ).joinToString("|")
                    if (signature != lastPublishedSignature || update.confirmed != null) {
                        lastPublishedSignature = signature
                        publishObservation(observation, update)
                    }
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "On-device text recognition failed", error)
                }
                .addOnCompleteListener {
                    if (!bitmap.isRecycled) bitmap.recycle()
                    recognitionInFlight = false
                }
        } catch (error: Exception) {
            image.close()
            recognitionInFlight = false
            Log.w(TAG, "Unable to process captured frame", error)
        }
    }

    private fun publishObservation(observation: ClimbScreenObservation, trackerUpdate: AutoDraftUpdate) {
        val confirmed = trackerUpdate.confirmed
        val update = Intent(OverlayService.ACTION_OBSERVATION_UPDATED)
            .setPackage(packageName)
            .putExtra(OverlayService.EXTRA_SUMMARY, observation.dashboardSummary())
            .putExtra(OverlayService.EXTRA_SCREEN, observation.screen)
            .putExtra(OverlayService.EXTRA_NUMBER, observation.actionNumber ?: 0)
            .putExtra(OverlayService.EXTRA_ACTION, observation.actorAction ?: "")
            .putExtra(OverlayService.EXTRA_SIDE, trackerUpdate.detectedSide ?: "")
            .putExtra(OverlayService.EXTRA_SIDE_CONFIDENCE, trackerUpdate.sideConfidence)
            .putExtra(OverlayService.EXTRA_AUTO_STATUS, trackerUpdate.status)
        if (confirmed != null) {
            update.putExtra(OverlayService.EXTRA_CONFIRMED_ACTION_NUMBER, confirmed.actionNumber)
            update.putExtra(OverlayService.EXTRA_CONFIRMED_ACTOR, confirmed.actor.name)
            update.putExtra(OverlayService.EXTRA_CONFIRMED_TYPE, confirmed.type)
            update.putExtra(OverlayService.EXTRA_CONFIRMED_ICON, confirmed.icon)
            update.putExtra(OverlayService.EXTRA_CONFIDENCE, confirmed.confidence)
        }
        sendBroadcast(update)
        Log.i(TAG, "Screen recognized: ${observation.screen}; side=${trackerUpdate.detectedSide}; confirmed=${confirmed?.icon}; OCR chars=${observation.rawText.length}; sampled frames=$frameCount")
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "Climb screen observation", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        virtualDisplay?.release()
        imageReader?.close()
        projection?.stop()
        recognizer?.close()
        autoTracker.reset()
        worker?.quitSafely()
        super.onDestroy()
    }
}
