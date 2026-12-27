package com.climbcoach.app

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.GridLayout
import android.widget.ScrollView
import android.graphics.Rect

/** Expandable observer overlay. It reports observations and never controls the game. */
class OverlayService : Service() {
    companion object {
        const val ACTION_OBSERVATION_UPDATED = "com.climbcoach.app.OBSERVATION_UPDATED"
        const val EXTRA_SUMMARY = "summary"
        const val EXTRA_SCREEN = "screen"
        const val EXTRA_ACTION = "action"
        const val EXTRA_NUMBER = "number"
        /** Panel area, blacked out before OCR so the app never reads itself. */
        @Volatile var bounds: Rect? = null
    }

    private var windowManager: WindowManager? = null
    private var panel: LinearLayout? = null
    private var bodyText: TextView? = null
    private var expanded = false
    private val draft = DraftState()
    private var side = "blue"
    private var actor = Actor.US
    private var screenAction: Int? = null
    private var lastActorLabel = ""
    private var advice = "Record each ban and pick to get advice."
    private var message = ""
    private val localEngine by lazy { LocalClimbEngine(this) }
    private var controls: LinearLayout? = null
    private var sideButton: Button? = null
    private var actorButton: Button? = null
    private var grid: GridLayout? = null
    private val icons by lazy { assets.open("climb_icons.txt").bufferedReader().use { r -> r.readLines().filter { it.isNotBlank() } } }
    private var layoutParams: WindowManager.LayoutParams? = null

    private val observationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.getStringExtra(EXTRA_SCREEN) != "draft") return
            val n = intent.getIntExtra(EXTRA_NUMBER, 0).takeIf { it > 0 }
            if (n != null) screenAction = n
            val label = intent.getStringExtra(EXTRA_ACTION).orEmpty()
            if (label != lastActorLabel && label.isNotEmpty()) {
                actor = if (label.startsWith("YOUR")) Actor.US else Actor.THEM
            }
            lastActorLabel = label
            render()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter(ACTION_OBSERVATION_UPDATED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(observationReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(observationReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (panel == null) showPanel()
        return START_NOT_STICKY
    }

    private fun showPanel() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.argb(246, 15, 18, 25))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "CLIMB AI  ·  OBSERVER"
            textSize = 12f
            setTextColor(0xFFFFD36A.toInt())
        }, LinearLayout.LayoutParams(0, -2, 1f))
        val expand = Button(this).apply {
            text = "Expand"
            textSize = 10f
            isAllCaps = false
            setOnClickListener { toggleExpanded() }
        }
        header.addView(expand)
        panel!!.addView(header)
        bodyText = TextView(this).apply {
            text = "Waiting for a recognizable Climb draft or team-tactics screen.\nOCR runs locally on this phone. No picks or bans are made automatically."
            textSize = 12f
            maxLines = 4
            setTextColor(0xFFE2E8F0.toInt())
            setPadding(0, dp(8), 0, 0)
        }
        panel!!.addView(bodyText)
        buildControls()
        val params = WindowManager.LayoutParams(
            dp(270), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(8)
            y = dp(110)
        }
        layoutParams = params
        panel!!.viewTreeObserver.addOnGlobalLayoutListener {
            panel?.let { v ->
                val at = IntArray(2)
                v.getLocationOnScreen(at)
                bounds = Rect(at[0], at[1], at[0] + v.width, at[1] + v.height).apply { inset(-dp(4), -dp(4)) }
            }
        }
        try { windowManager?.addView(panel, params) } catch (_: Exception) { stopSelf() }
    }

    private fun toggleExpanded() {
        expanded = !expanded
        val p = panel ?: return
        controls?.visibility = if (expanded) android.view.View.VISIBLE else android.view.View.GONE
        val button = (p.getChildAt(0) as? LinearLayout)?.getChildAt(1) as? Button
        if (expanded) {
            layoutParams?.width = dp(330)
            bodyText?.maxLines = 22
            button?.text = "Collapse"
        } else {
            layoutParams?.width = dp(270)
            bodyText?.maxLines = 4
            button?.text = "Expand"
        }
        try { windowManager?.updateViewLayout(p, layoutParams) } catch (_: Exception) {}
    }

    override fun onDestroy() {
        try { unregisterReceiver(observationReceiver) } catch (_: Exception) {}
        try { if (panel != null) windowManager?.removeView(panel) } catch (_: Exception) {}
        panel = null
        bounds = null
        bodyText = null
        super.onDestroy()
    }

    private fun small(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 10f
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun buildControls() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = android.view.View.GONE }
        val row = LinearLayout(this)
        val cell = { LinearLayout.LayoutParams(0, -2, 1f) }
        sideButton = small("") { side = if (side == "blue") "red" else "blue"; analyze() }
        actorButton = small("") { actor = if (actor == Actor.US) Actor.THEM else Actor.US; render() }
        row.addView(sideButton, cell())
        row.addView(actorButton, cell())
        row.addView(small("Undo") { draft.undo(); screenAction = null; message = ""; analyze() }, cell())
        row.addView(small("Reset") { draft.clear(); screenAction = null; message = ""; analyze() }, cell())
        box.addView(row)
        box.addView(small("Move panel top/bottom") {
            layoutParams?.let {
                it.gravity = if (it.gravity == (Gravity.TOP or Gravity.END)) Gravity.BOTTOM or Gravity.END else Gravity.TOP or Gravity.END
                windowManager?.updateViewLayout(panel, it)
            }
        })
        grid = GridLayout(this).apply { columnCount = 3 }
        box.addView(ScrollView(this).apply { addView(grid) }, LinearLayout.LayoutParams(-1, dp(200)))
        controls = box
        panel!!.addView(box)
        render()
    }

    private fun render() {
        sideButton?.text = "We: $side"
        actorButton?.text = if (actor == Actor.US) "By: us" else "By: them"
        val head = if (draft.complete) "Draft complete" else "Action ${draft.actions.size + 1}/20 · ${draft.nextType}"
        val history = draft.actions.mapIndexed { i, a -> "${i + 1} ${if (a.actor == Actor.US) "us" else "them"} ${a.icon}" }
        bodyText?.text = listOf(head, message, draft.mismatch(screenAction) ?: advice,
            if (expanded) history.takeLast(4).joinToString(" | ") else "").filter { it.isNotEmpty() }.joinToString("\n")
        val used = draft.actions.map { it.icon }.toSet()
        val free = icons.filter { it !in used }
        if (grid?.tag != free) {
            grid?.tag = free
            grid?.removeAllViews()
            free.forEach { name ->
                grid?.addView(small(name) {
                    val error = draft.record(actor, name)
                    message = error.orEmpty()
                    if (error == null) { screenAction = null; analyze() } else render()
                }, GridLayout.LayoutParams().apply { width = dp(102) })
            }
        }
    }

    private fun analyze() {
        val us = draft.picks(Actor.US)
        val them = draft.picks(Actor.THEM)
        val bluePicks = if (side == "blue") us else them
        val redPicks = if (side == "red") us else them
        val actingSide = if (actor == Actor.US) side else if (side == "blue") "red" else "blue"
        advice = "Analyzing locally on this phone…"
        render()
        advice = runCatching {
            localEngine.analyze(
                ourSide = side,
                actingSide = actingSide,
                actionType = draft.nextType,
                bluePicks = bluePicks,
                redPicks = redPicks,
                bans = draft.bans(),
                complete = draft.complete
            )
        }.getOrElse { error -> "LOCAL ANALYSIS ERROR: ${error.message ?: "Unable to analyze this draft."}" }
        render()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
