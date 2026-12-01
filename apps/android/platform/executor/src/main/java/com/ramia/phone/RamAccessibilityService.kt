package com.ramia.phone

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** Read-only screen text access. It runs only after the user enables this Android service. */
class RamAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    /** Do not inspect or cache other apps in the background. Screen text is read only
     * when the user explicitly confirms the one-shot phone.screen.read action. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }

    private fun captureVisibleText(): String? {
        val root = rootInActiveWindow ?: return null
        val lines = LinkedHashSet<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val activePackage = root.packageName?.toString().orEmpty()
        try {
            while (queue.isNotEmpty() && lines.sumOf { it.length } < MAX_CHARS) {
                val node = queue.removeFirst()
                try {
                    if (node.isVisibleToUser && !node.isPassword) {
                        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(lines::add)
                        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(lines::add)
                    }
                    for (index in 0 until node.childCount) node.getChild(index)?.let(queue::addLast)
                } finally {
                    runCatching { node.recycle() }
                }
            }
        } finally {
            queue.forEach { runCatching { it.recycle() } }
        }
        val text = lines.joinToString("\n").take(MAX_CHARS)
        if (text.isBlank()) return null
        return "Application au premier plan : $activePackage\n$text"
    }

    companion object {
        private const val MAX_CHARS = 8_000
        @Volatile private var instance: RamAccessibilityService? = null
        @Volatile private var lastSnapshot: String? = null

        /** Call only from the user's confirmed read-screen action. */
        fun readScreenOnce(): String? {
            val service = instance ?: return null
            val current = service.captureVisibleText()
            val selected = current?.takeUnless { it.startsWith("Application au premier plan : ${service.packageName}") }
            lastSnapshot = selected
            return selected
        }
        fun takeLastSnapshot(): String? = lastSnapshot.also { lastSnapshot = null }
        fun isEnabledInApp(): Boolean = instance != null
    }
}
