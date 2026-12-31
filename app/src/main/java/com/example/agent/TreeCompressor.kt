package com.example.agent

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

data class CompressedNode(
    val index: Int,
    val className: String,
    val text: String,
    val contentDescription: String,
    val viewId: String,
    val bounds: Rect,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val isCheckable: Boolean,
    val isChecked: Boolean,
    val isPassword: Boolean
) {
    val label: String
        get() = when {
            isPassword -> "[REDACTED_PASSWORD]"
            text.isNotBlank() -> text
            contentDescription.isNotBlank() -> contentDescription
            viewId.isNotBlank() -> viewId.substringAfterLast("/")
            else -> className
        }

    val centerX: Int get() = bounds.centerX()
    val centerY: Int get() = bounds.centerY()

    fun toCompactLine(): String {
        val flags = buildList {
            if (isClickable) add("click")
            if (isEditable) add("edit")
            if (isScrollable) add("scroll")
            if (isCheckable) add(if (isChecked) "checked" else "unchecked")
            if (isPassword) add("PASSWORD")
        }.joinToString(",")
        val flagPart = if (flags.isNotEmpty()) " ($flags)" else ""
        val cleanText = label.replace("\n", " ").take(56)
        return "[$index] $className \"$cleanText\"$flagPart @ (${centerX},${centerY})"
    }
}

data class ScreenSnapshot(
    val packageName: String,
    val nodes: List<CompressedNode>,
    val capturedAt: Long = System.currentTimeMillis()
) {
    val compressedText: String
        get() = buildString {
            appendLine("App: ${packageName.ifBlank { "unknown" }}")
            appendLine("Elements: ${nodes.size}")
            if (nodes.isEmpty()) {
                appendLine("(No interactive elements detected)")
            } else {
                nodes.forEach { appendLine(it.toCompactLine()) }
            }
        }.trim()
}

/**
 * Compresses the Android AccessibilityNodeInfo tree into a numbered,
 * token-efficient list modeled after OpenPhoneUse's TreeCompressor.
 */
object TreeCompressor {
    private const val DEFAULT_MAX_NODES = 64
    private const val DEFAULT_MAX_DEPTH = 20

    fun compress(
        root: AccessibilityNodeInfo?,
        packageName: String,
        maxNodes: Int = DEFAULT_MAX_NODES,
        maxDepth: Int = DEFAULT_MAX_DEPTH
    ): ScreenSnapshot {
        if (root == null) return ScreenSnapshot(packageName, emptyList())
        val collected = ArrayList<CompressedNode>(minOf(maxNodes, 32))
        var nextIndex = 1
        val shouldRecycle = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > maxDepth || collected.size >= maxNodes) return
            if (!node.isVisibleToUser) return

            val text = node.text?.toString()?.trim()?.take(80).orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.take(80).orEmpty()
            val viewId = node.viewIdResourceName?.trim()?.take(80).orEmpty()
            val bounds = Rect().also { node.getBoundsInScreen(it) }
            val hasSize = bounds.width() > 4 && bounds.height() > 4

            val isInteractive = node.isClickable || node.isEditable || node.isScrollable ||
                node.isCheckable || node.isLongClickable
            val hasMeaningfulContent = text.isNotBlank() || desc.isNotBlank()

            if (hasSize && (isInteractive || hasMeaningfulContent || node.isPassword)) {
                val shortClass = node.className?.toString()?.substringAfterLast(".") ?: "View"
                collected += CompressedNode(
                    index = nextIndex++,
                    className = shortClass,
                    text = if (node.isPassword) "" else text,
                    contentDescription = if (node.isPassword) "" else desc,
                    viewId = viewId,
                    bounds = bounds,
                    isClickable = node.isClickable || node.isLongClickable,
                    isEditable = node.isEditable,
                    isScrollable = node.isScrollable,
                    isCheckable = node.isCheckable,
                    isChecked = node.isChecked,
                    isPassword = node.isPassword
                )
            }

            val count = node.childCount
            for (i in 0 until count) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                try {
                    traverse(child, depth + 1)
                } finally {
                    if (shouldRecycle) {
                        @Suppress("DEPRECATION")
                        runCatching { child.recycle() }
                    }
                }
                if (collected.size >= maxNodes) break
            }
        }

        traverse(root, 0)
        return ScreenSnapshot(
            packageName = packageName.ifBlank { root.packageName?.toString().orEmpty() },
            nodes = collected
        )
    }
}
