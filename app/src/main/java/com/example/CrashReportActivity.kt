package com.example

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.diagnostics.CrashLogger

/**
 * Zero-dependency native Android crash report viewer.
 * Runs in an isolated ":crash" process with NO Compose, NO Room, NO DataStore,
 * NO ViewModel, and NO custom fonts so it can always display, copy, and share
 * the exact error log even when the main app crashes at startup.
 */
class CrashReportActivity : Activity() {

    private var reportText: String = ""

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val extraReport = intent?.getStringExtra(EXTRA_REPORT)?.trim().orEmpty()
        val fileReport = runCatching {
            CrashLogger.getUnseenCrash(this)
                ?: CrashLogger.readLog(this)
        }.getOrDefault("")
        reportText = extraReport.ifBlank {
            fileReport.ifBlank {
                "No crash details were captured.\nDevice: ${CrashLogger.buildDeviceSummary(this)}"
            }
        }
        val logPath = CrashLogger.getShareableLogPath(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0B0E"))
            setPadding(dp(18), dp(28), dp(18), dp(20))
        }

        val title = TextView(this).apply {
            text = "Agent Jenny Error Log"
            setTextColor(Color.parseColor("#F87171"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Copy or share this exact error report so it can be fixed immediately."
            setTextColor(Color.parseColor("#B4B4C2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(4), 0, dp(8))
        }
        root.addView(subtitle)

        if (!logPath.isNullOrBlank()) {
            val pathView = TextView(this).apply {
                text = "Saved to: $logPath"
                setTextColor(Color.parseColor("#8A8A9A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(0, 0, 0, dp(10))
            }
            root.addView(pathView)
        }

        // Scrollable selectable stack trace container
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#14141A"))
                setStroke(dp(1), Color.parseColor("#2B2B36"))
            }
        }
        val traceView = TextView(this).apply {
            text = reportText
            setTextColor(Color.parseColor("#F4F4F6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setLineSpacing(dp(2).toFloat(), 1.0f)
        }
        scroll.addView(traceView)
        root.addView(scroll)

        // Primary action row: Copy + Share
        val primaryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        val copyBtn = makeButton("Copy Log", "#F4F4F6", "#0B0B0E") {
            copyToClipboard()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) }
        }
        val shareBtn = makeButton("Share Log", "#10B981", "#0B0B0E") {
            shareLog()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) }
        }
        primaryRow.addView(copyBtn)
        primaryRow.addView(shareBtn)
        root.addView(primaryRow)

        // Secondary action row: Retry + Clear
        val secondaryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val retryBtn = makeButton("Restart App", "#23232C", "#F4F4F6") {
            CrashLogger.markCrashSeen(this)
            val launch = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            runCatching { startActivity(launch) }
            finish()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) }
        }
        val clearBtn = makeButton("Clear Log", "#23232C", "#B4B4C2") {
            CrashLogger.clearLog(this)
            reportText = "Log cleared."
            traceView.text = reportText
            Toast.makeText(this, "Error log cleared", Toast.LENGTH_SHORT).show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) }
        }
        secondaryRow.addView(retryBtn)
        secondaryRow.addView(clearBtn)
        root.addView(secondaryRow)

        setContentView(root)
    }

    private fun copyToClipboard() {
        runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Agent Jenny Crash Log", reportText))
            Toast.makeText(this, "Error log copied! Paste it in chat.", Toast.LENGTH_LONG).show()
        }.onFailure {
            Toast.makeText(this, "Could not copy. Select text above manually.", Toast.LENGTH_LONG).show()
        }
    }

    private fun shareLog() {
        runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Agent Jenny Crash Log")
                putExtra(Intent.EXTRA_TEXT, reportText.take(120_000))
            }
            startActivity(Intent.createChooser(sendIntent, "Share error log"))
        }.onFailure {
            copyToClipboard()
        }
    }

    private fun makeButton(
        label: String,
        bgHex: String,
        textHex: String,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.parseColor(textHex))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor(bgHex))
        }
        setOnClickListener { onClick() }
    }

    companion object {
        const val EXTRA_REPORT = "extra_crash_report"
        private const val MAX_INTENT_CHARS = 120_000

        fun launch(context: Context, report: String): Boolean = try {
            val intent = Intent(context.applicationContext, CrashReportActivity::class.java).apply {
                putExtra(EXTRA_REPORT, report.take(MAX_INTENT_CHARS))
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            }
            context.applicationContext.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
