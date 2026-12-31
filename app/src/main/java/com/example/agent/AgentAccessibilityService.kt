package com.example.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.diagnostics.MemoryProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

/**
 * On-device AccessibilityService enabling Agent Jenny to observe screens
 * and perform tap, type, scroll, and global navigation actions without root or ADB.
 */
class AgentAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            _currentPackage.value = pkg
        }
    }

    override fun onInterrupt() {
        // Keep service registered; AgentRunner handles stop/pause cleanly.
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        super.onDestroy()
    }

    fun captureScreenTree(): ScreenSnapshot {
        val limits = MemoryProfile.get(this)
        val root = runCatching { rootInActiveWindow }.getOrNull()
        val pkg = root?.packageName?.toString() ?: _currentPackage.value
        val snapshot = try {
            TreeCompressor.compress(
                root = root,
                packageName = pkg,
                maxNodes = limits.maxTreeNodes,
                maxDepth = limits.maxTreeDepth
            )
        } finally {
            if (root != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                runCatching { root.recycle() }
            }
        }
        _lastSnapshot.value = snapshot
        return snapshot
    }

    suspend fun captureScreenshotBase64(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val limits = MemoryProfile.get(this)
        return suspendCancellableCoroutine { cont ->
            runCatching {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(result: ScreenshotResult) {
                            val b64 = runCatching {
                                val buffer = result.hardwareBuffer
                                var hw: Bitmap? = null
                                var sw: Bitmap? = null
                                var scaled: Bitmap? = null
                                try {
                                    hw = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                                    val copyConfig = if (limits.isCompactDevice) {
                                        Bitmap.Config.RGB_565
                                    } else {
                                        Bitmap.Config.ARGB_8888
                                    }
                                    sw = hw?.copy(copyConfig, false) ?: return@runCatching null
                                    scaled = scaleDown(sw, limits.screenshotMaxWidth)
                                    val out = ByteArrayOutputStream(16_384)
                                    scaled.compress(
                                        Bitmap.CompressFormat.JPEG,
                                        limits.screenshotJpegQuality,
                                        out
                                    )
                                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                                } finally {
                                    if (scaled != null && scaled !== sw) scaled.recycle()
                                    sw?.recycle()
                                    if (hw != null && hw !== sw) hw.recycle()
                                    runCatching { buffer.close() }
                                }
                            }.getOrNull()
                            if (cont.isActive) cont.resume(b64)
                        }

                        override fun onFailure(errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                )
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxWidth: Int): Bitmap {
        if (bitmap.width <= maxWidth) return bitmap
        val ratio = maxWidth.toFloat() / bitmap.width.toFloat()
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, maxWidth, targetH, true)
    }

    suspend fun tap(x: Float, y: Float, durationMs: Long = 80L): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    suspend fun tapNode(index: Int): Result<String> {
        val snapshot = _lastSnapshot.value ?: captureScreenTree()
        val target = snapshot.nodes.firstOrNull { it.index == index }
            ?: return Result.failure(IllegalArgumentException("Element [$index] not found on screen."))
        val ok = tap(target.centerX.toFloat(), target.centerY.toFloat())
        return if (ok) {
            Result.success("Tapped [$index] \"${target.label}\" at (${target.centerX}, ${target.centerY}).")
        } else {
            Result.failure(IllegalStateException("Gesture dispatch failed for [$index]."))
        }
    }

    suspend fun scroll(direction: String): Boolean {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat()
        val h = metrics.heightPixels.toFloat()
        val (sx, sy, ex, ey) = when (direction.lowercase()) {
            "up" -> listOf(w * 0.5f, h * 0.30f, w * 0.5f, h * 0.75f)
            "left" -> listOf(w * 0.20f, h * 0.5f, w * 0.80f, h * 0.5f)
            "right" -> listOf(w * 0.80f, h * 0.5f, w * 0.20f, h * 0.5f)
            else -> listOf(w * 0.5f, h * 0.75f, w * 0.5f, h * 0.28f) // down
        }
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        return dispatchGestureSuspend(gesture)
    }

    fun typeText(nodeIndex: Int?, text: String): Result<String> {
        val root = rootInActiveWindow
            ?: return Result.failure(IllegalStateException("No active window available."))
        val snapshot = _lastSnapshot.value ?: captureScreenTree()
        val compressedTarget = nodeIndex?.let { idx -> snapshot.nodes.firstOrNull { it.index == idx } }

        if (compressedTarget?.isPassword == true) {
            return Result.failure(SecurityException("PASSWORD_FIELD_BLOCKED"))
        }

        val node: AccessibilityNodeInfo? = if (compressedTarget != null) {
            findNodeAt(root, compressedTarget.centerX, compressedTarget.centerY)
                ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        } else {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: findFirstEditable(root)
        }

        if (node == null) {
            return Result.failure(IllegalStateException("No editable input field found on screen."))
        }
        if (node.isPassword) {
            return Result.failure(SecurityException("PASSWORD_FIELD_BLOCKED"))
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (ok) {
            Result.success("Typed \"${text.take(40)}\" into input field.")
        } else {
            Result.failure(IllegalStateException("Could not enter text into that field."))
        }
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            findFirstEditable(node.getChild(i))?.let { return it }
        }
        return null
    }

    private fun findNodeAt(node: AccessibilityNodeInfo?, x: Int, y: Int): AccessibilityNodeInfo? {
        if (node == null || !node.isVisibleToUser) return null
        val rect = android.graphics.Rect().also { node.getBoundsInScreen(it) }
        if (!rect.contains(x, y)) return null
        for (i in node.childCount - 1 downTo 0) {
            findNodeAt(node.getChild(i), x, y)?.let {
                if (it.isEditable || it.isPassword) return it
            }
        }
        return if (node.isEditable || node.isPassword) node else null
    }

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun pressRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            val started = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!started && cont.isActive) {
                cont.resume(false)
            }
        }

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _currentPackage = MutableStateFlow("")
        val currentPackage: StateFlow<String> = _currentPackage.asStateFlow()

        private val _lastSnapshot = MutableStateFlow<ScreenSnapshot?>(null)
        val lastSnapshot: StateFlow<ScreenSnapshot?> = _lastSnapshot.asStateFlow()

        fun isEnabledInSettings(context: Context): Boolean = runCatching {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return@runCatching false
            val target = "${context.packageName}/${AgentAccessibilityService::class.java.name}"
            enabledServices.split(':').any { it.equals(target, ignoreCase = true) }
        }.getOrDefault(false)
    }
}
