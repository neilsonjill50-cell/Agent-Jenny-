package com.example.overlay

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import com.example.agent.PendingRiskPrompt
import com.example.agent.RiskDecision
import com.example.diagnostics.CrashLogger
import kotlin.math.abs

/**
 * Gemini-style floating hover overlay for Agent Jenny.
 * Stays draggable over other apps while a task runs so the user can monitor live progress,
 * approve/deny RiskGuard prompts, speak, or type mid-task instructions immediately.
 */
class JennyOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null

    private var pillDot: View? = null
    private var pillStatusText: TextView? = null
    private var expandedPanel: LinearLayout? = null
    private var panelStatusText: TextView? = null
    private var riskBox: LinearLayout? = null
    private var riskLabel: TextView? = null
    private var commandInput: EditText? = null
    private var isExpanded = false

    private val density: Float get() = resources.displayMetrics.density
    private fun dp(value: Int): Int = (value * density).toInt()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        instance = this
        try {
            attachOverlay()
        } catch (t: Throwable) {
            CrashLogger.logError("JennyOverlayService", "Failed to attach floating overlay", t)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            updateUi(
                status = currentStatus,
                isRunning = currentRunning,
                riskPrompt = currentRiskPrompt
            )
        } catch (t: Throwable) {
            CrashLogger.logError("JennyOverlayService", "Failed to update overlay UI", t)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        rootView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (t: Throwable) {
                CrashLogger.logError("JennyOverlayService", "Failed to remove overlay view", t)
            }
        }
        rootView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlay() {
        if (!canDrawOverlays(this)) {
            stopSelf()
            return
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(130)
        }
        params = lp

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        // --- Collapsed Floating Pill ---
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(9), dp(14), dp(9))
            elevation = dp(10).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(Color.parseColor("#EE111113"))
                setStroke(dp(1), Color.parseColor("#353540"))
            }
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#10B981"))
            }
        }
        pillDot = dot

        val pillLabel = TextView(this).apply {
            text = "Jenny · Ready"
            setTextColor(Color.parseColor("#F4F4F6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(200)
        }
        pillStatusText = pillLabel

        pill.addView(dot)
        pill.addView(pillLabel)

        // Drag-to-move + tap-to-expand touch handler
        var startX = 0
        var startY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        var dragged = false
        pill.setOnTouchListener { _, event ->
            val currentParams = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = currentParams.x
                    startY = currentParams.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchStartX).toInt()
                    val dy = (event.rawY - touchStartY).toInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) {
                        dragged = true
                        currentParams.x = startX + dx
                        currentParams.y = startY + dy
                        runCatching { windowManager?.updateViewLayout(container, currentParams) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) toggleExpanded()
                    true
                }
                else -> false
            }
        }

        // --- Expanded Command & Control Panel ---
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(14), dp(12), dp(14), dp(12))
            elevation = dp(12).toFloat()
            layoutParams = LinearLayout.LayoutParams(dp(290), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(Color.parseColor("#F7141418"))
                setStroke(dp(1), Color.parseColor("#2B2B33"))
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "Agent Jenny"
            setTextColor(Color.parseColor("#F4F4F6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val openBtn = makeSmallButton("Open", "#232329", "#F4F4F6") {
            collapse()
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { startActivity(intent) }
        }
        val closeBtn = makeSmallButton("×", "#232329", "#9898A6") {
            collapse()
        }
        (closeBtn.layoutParams as LinearLayout.LayoutParams).marginStart = dp(6)
        headerRow.addView(title)
        headerRow.addView(openBtn)
        headerRow.addView(closeBtn)

        val statusView = TextView(this).apply {
            text = "Ready for instructions"
            setTextColor(Color.parseColor("#9898A6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(4), 0, dp(8))
        }
        panelStatusText = statusView

        // Inline RiskGuard confirmation area
        val rBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#2E2209"))
                setStroke(dp(1), Color.parseColor("#F59E0B"))
            }
        }
        val rText = TextView(this).apply {
            setTextColor(Color.parseColor("#FDE68A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, 0, dp(6))
        }
        riskLabel = rText
        val rButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val allowBtn = makeSmallButton("Allow", "#10B981", "#0E0E11") {
            onRiskDecision?.invoke(RiskDecision.ALLOW)
        }
        val denyBtn = makeSmallButton("Deny", "#2B2B33", "#F4F4F6") {
            onRiskDecision?.invoke(RiskDecision.DENY)
        }
        (denyBtn.layoutParams as LinearLayout.LayoutParams).marginStart = dp(6)
        rButtons.addView(allowBtn)
        rButtons.addView(denyBtn)
        rBox.addView(rText)
        rBox.addView(rButtons)
        riskBox = rBox

        // Mid-task instruction input
        val input = EditText(this).apply {
            hint = "Send new instruction mid-task…"
            setHintTextColor(Color.parseColor("#71717F"))
            setTextColor(Color.parseColor("#F4F4F6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#0B0B0E"))
                setStroke(dp(1), Color.parseColor("#2B2B33"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitOverlayInput()
                true
            } else false
        }
        commandInput = input

        // Action row: Mic | Send | Stop
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val micBtn = makeSmallButton("Mic", "#232329", "#F4F4F6") {
            onVoiceTrigger?.invoke()
            collapse()
        }
        val sendBtn = makeSmallButton("Send", "#F4F4F6", "#0E0E11") {
            submitOverlayInput()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                marginStart = dp(6)
                marginEnd = dp(6)
            }
        }
        val stopBtn = makeSmallButton("Stop", "#EF4444", "#FFFFFF") {
            onStopRequested?.invoke()
            collapse()
        }
        actionsRow.addView(micBtn)
        actionsRow.addView(sendBtn)
        actionsRow.addView(stopBtn)

        panel.addView(headerRow)
        panel.addView(statusView)
        panel.addView(rBox)
        panel.addView(input)
        panel.addView(actionsRow)
        expandedPanel = panel

        container.addView(pill)
        container.addView(panel)

        rootView = container
        try {
            windowManager?.addView(container, lp)
        } catch (t: Throwable) {
            CrashLogger.logError("JennyOverlayService", "WindowManager.addView failed", t)
            rootView = null
            stopSelf()
        }
    }

    private fun submitOverlayInput() {
        val text = commandInput?.text?.toString()?.trim().orEmpty()
        if (text.isBlank()) return
        commandInput?.setText("")
        onInstructionSubmitted?.invoke(text)
        hideKeyboard()
        collapse()
    }

    private fun toggleExpanded() {
        if (isExpanded) collapse() else expand()
    }

    private fun expand() {
        isExpanded = true
        expandedPanel?.visibility = View.VISIBLE
        params?.let { lp ->
            // Allow keyboard focus only while expanded so underlying app stays interactive otherwise
            lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            rootView?.let { runCatching { windowManager?.updateViewLayout(it, lp) } }
        }
    }

    private fun collapse() {
        isExpanded = false
        hideKeyboard()
        expandedPanel?.visibility = View.GONE
        params?.let { lp ->
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            rootView?.let { runCatching { windowManager?.updateViewLayout(it, lp) } }
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(InputMethodManager::class.java)
        commandInput?.windowToken?.let { imm?.hideSoftInputFromWindow(it, 0) }
    }

    private fun makeSmallButton(
        label: String,
        bgHex: String,
        textHex: String,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.parseColor(textHex))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(12), 0, dp(12), 0)
        minimumWidth = dp(48)
        minWidth = dp(48)
        minimumHeight = dp(36)
        minHeight = dp(36)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(36)
        )
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10).toFloat()
            setColor(Color.parseColor(bgHex))
        }
        setOnClickListener { onClick() }
    }

    private fun updateUi(status: String, isRunning: Boolean, riskPrompt: PendingRiskPrompt?) {
        val dotColor = when {
            riskPrompt != null && riskPrompt.isHandoff -> "#EF4444"
            riskPrompt != null -> "#F59E0B"
            isRunning -> "#10B981"
            else -> "#9898A6"
        }
        (pillDot?.background as? GradientDrawable)?.setColor(Color.parseColor(dotColor))

        pillStatusText?.text = when {
            riskPrompt != null && riskPrompt.isHandoff -> "Jenny · Your turn"
            riskPrompt != null -> "Jenny · Confirm?"
            status.isNotBlank() -> status
            isRunning -> "Jenny · Working…"
            else -> "Jenny · Ready"
        }

        panelStatusText?.text = when {
            riskPrompt != null -> riskPrompt.assessment.reason
            status.isNotBlank() -> status
            isRunning -> "Running task — send updates below"
            else -> "Tap to send a command anytime"
        }

        if (riskPrompt != null) {
            riskBox?.visibility = View.VISIBLE
            riskLabel?.text = "${riskPrompt.actionName}: ${riskPrompt.targetSummary}"
            if (!isExpanded) expand()
        } else {
            riskBox?.visibility = View.GONE
        }
    }

    companion object {
        @Volatile
        private var instance: JennyOverlayService? = null

        private var currentStatus: String = ""
        private var currentRunning: Boolean = false
        private var currentRiskPrompt: PendingRiskPrompt? = null

        var onInstructionSubmitted: ((String) -> Unit)? = null
        var onStopRequested: (() -> Unit)? = null
        var onVoiceTrigger: (() -> Unit)? = null
        var onRiskDecision: ((RiskDecision) -> Unit)? = null

        fun canDrawOverlays(context: Context): Boolean = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else true
        } catch (t: Throwable) {
            CrashLogger.logError("JennyOverlayService", "canDrawOverlays check failed", t)
            false
        }

        fun show(context: Context) {
            if (!canDrawOverlays(context)) return
            try {
                context.startService(Intent(context, JennyOverlayService::class.java))
            } catch (t: Throwable) {
                CrashLogger.logError("JennyOverlayService", "Failed to start overlay service", t)
            }
        }

        fun hide(context: Context) {
            try {
                context.stopService(Intent(context, JennyOverlayService::class.java))
            } catch (t: Throwable) {
                CrashLogger.logError("JennyOverlayService", "Failed to stop overlay service", t)
            }
        }

        fun pushState(status: String, isRunning: Boolean, riskPrompt: PendingRiskPrompt?) {
            currentStatus = status
            currentRunning = isRunning
            currentRiskPrompt = riskPrompt
            instance?.let { svc ->
                svc.rootView?.post {
                    try {
                        svc.updateUi(status, isRunning, riskPrompt)
                    } catch (t: Throwable) {
                        CrashLogger.logError("JennyOverlayService", "Overlay post updateUi failed", t)
                    }
                }
            }
        }
    }
}
