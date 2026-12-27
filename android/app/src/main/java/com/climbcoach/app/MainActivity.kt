package com.climbcoach.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val captureRequest = 4101
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderDashboard()
    }

    private fun renderDashboard() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(26), dp(20), dp(20))
            setBackgroundColor(0xFFF8FAFC.toInt())
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = "CLIMB AI COACH"
            textSize = 25f
            setTextColor(0xFF0F172A.toInt())
            setPadding(0, 0, 0, dp(5))
        }
        val subtitle = TextView(this).apply {
            text = "Automatic draft observer · Android 0.5.0"
            textSize = 14f
            setTextColor(0xFF475569.toInt())
        }
        statusText = TextView(this).apply {
            text = "Status: not observing\n\nScreen capture and overlay permissions are requested only when you start observation."
            textSize = 15f
            setTextColor(0xFF334155.toInt())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(0xFFE2E8F0.toInt())
        }
        content.addView(title)
        content.addView(subtitle, marginParams(bottom = 18))
        content.addView(section("OBSERVATION"))
        content.addView(statusText, marginParams(bottom = 12))
        content.addView(infoCard("Standalone mode", "Draft rankings and pre-game doctrine analysis run locally on this phone. No server URL, API key, or internet connection is required."), marginParams(bottom = 12))
        content.addView(actionButton("Start observing", 0xFF166534.toInt()) { startObservation() }, marginParams(bottom = 8))
        content.addView(actionButton("Stop observing", 0xFF991B1B.toInt()) { stopObservation() }, marginParams(bottom = 18))
        content.addView(section("DASHBOARD"))
        content.addView(infoCard("Automatic draft recognition", "On-device OCR tracks the 1–20 counter and action label. After the counter advances, the observer compares visible Icon cards and requires one unique disappeared/dimmed Icon across two stable samples before recording the pick or ban. Ambiguous changes are not auto-recorded."), marginParams(bottom = 10))
        content.addView(infoCard("Automatic Blue/Red detection", "The app samples the colored accent beside the team panel containing 'You' and requires two consistent high-confidence reads. The supplied screenshot shows blue and red team accents. If the color confidence is weak, use the manual side override in the expanded panel."), marginParams(bottom = 10))
        content.addView(infoCard("Continuous local draft coach", "Every confidently confirmed action updates the local draft state and recalculates pick/ban recommendations. A mismatch or uncertain Icon pauses recommendations until tracking is resolved. Enemy candidates remain heuristic rankings, not calibrated probabilities."), marginParams(bottom = 10))
        content.addView(infoCard("Strategy coach", "After all five of your Icons are recorded, the app recommends a provisional doctrine from the team composition. The eleven individual tactics still need to be set by you in Climb."), marginParams(bottom = 10))
        content.addView(infoCard("Best results", "Start observing before draft action 1/20 and keep the draft screen visible after every selection. If the observer cannot isolate exactly one changed Icon, it will pause rather than guess. The expanded panel includes a manual side override and correction controls."), marginParams(bottom = 10))
        content.addView(TextView(this).apply {
            text = "Privacy: screen capture starts only after your explicit Android consent. OCR and draft/strategy analysis run on-device. No screenshots, OCR text, draft data, or API requests are sent to a server. Pick/ban recognition is conservative: ambiguous UI changes pause auto-tracking instead of guessing. The assistant never taps, bans, picks, or otherwise controls Climb. Start observing from action 1 for automatic history synchronization."
            textSize = 12f
            setTextColor(0xFF64748B.toInt())
            setPadding(0, dp(18), 0, dp(12))
        })
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    private fun startObservation() {
        if (!Settings.canDrawOverlays(this)) {
            statusText.text = "Status: overlay permission required. Enable 'Display over other apps', then return and tap Start observing."
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivity(intent)
            return
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), captureRequest)
    }

    @Deprecated("Uses the platform activity result callback for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != captureRequest) return
        if (resultCode != RESULT_OK || data == null) {
            statusText.text = "Status: screen capture was not approved. No observation is running."
            return
        }
        val capture = Intent(this, ScreenCaptureService::class.java).apply {
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
        }
        startForegroundService(capture)
        startService(Intent(this, OverlayService::class.java))
        statusText.text = "Status: observing. Open Climb and keep the live draft screen visible. The assistant will detect your side and track confirmed picks/bans when the screen change is unambiguous."
    }

    private fun stopObservation() {
        stopService(Intent(this, ScreenCaptureService::class.java))
        stopService(Intent(this, OverlayService::class.java))
        statusText.text = "Status: not observing"
    }

    private fun section(text: String) = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(0xFF64748B.toInt())
        setPadding(0, dp(12), 0, dp(8))
    }

    private fun infoCard(heading: String, description: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(13), dp(14), dp(13))
        setBackgroundColor(0xFFFFFFFF.toInt())
        addView(TextView(this@MainActivity).apply {
            text = heading
            textSize = 16f
            setTextColor(0xFF0F172A.toInt())
        })
        addView(TextView(this@MainActivity).apply {
            text = description
            textSize = 13f
            setTextColor(0xFF475569.toInt())
            setPadding(0, dp(5), 0, 0)
        })
    }

    private fun actionButton(label: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        text = label
        setTextColor(0xFFFFFFFF.toInt())
        setBackgroundColor(color)
        setOnClickListener { onClick() }
        isAllCaps = false
    }

    private fun marginParams(bottom: Int) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(bottom) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
