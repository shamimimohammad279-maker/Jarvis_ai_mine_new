package com.example.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.ScreenActionStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

private const val TAG = "JarvisAccessibility"

data class ScreenNodeSnapshot(
    val text: String,
    val contentDescription: String,
    val viewId: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val centerX: Int,
    val centerY: Int
)

data class ScreenAgentState(
    val connected: Boolean = false,
    val currentPackage: String = "",
    val nodeCount: Int = 0,
    val nodesPreview: List<ScreenNodeSnapshot> = emptyList(),
    val lastStatus: String = "سرویس دسترسی غیرفعال است."
)

class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _state.value = _state.value.copy(
            connected = true,
            lastStatus = "جارویس متصل و آماده کنترل صفحه است."
        )
        Log.i(TAG, "JarvisAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString().orEmpty()
        if (pkg.isNotBlank() && pkg != packageName) {
            _state.value = _state.value.copy(currentPackage = pkg)
        }
    }

    override fun onInterrupt() {
        _state.value = _state.value.copy(lastStatus = "سرویس دسترسی موقتاً متوقف شد.")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        _state.value = ScreenAgentState(connected = false)
    }

    fun refreshScreenNodes(): List<ScreenNodeSnapshot> {
        val root = rootInActiveWindow ?: return emptyList()
        val nodes = mutableListOf<ScreenNodeSnapshot>()
        traverse(root, nodes, 0)
        _state.value = _state.value.copy(
            connected = true,
            currentPackage = root.packageName?.toString().orEmpty(),
            nodeCount = nodes.size,
            nodesPreview = nodes.take(80),
            lastStatus = "${nodes.size} عنصر روی صفحه شناسایی شد."
        )
        return nodes
    }

    private fun traverse(
        node: AccessibilityNodeInfo?,
        out: MutableList<ScreenNodeSnapshot>,
        depth: Int
    ) {
        if (node == null || depth > 14 || out.size >= 140) return
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val txt = node.text?.toString().orEmpty().trim()
        val desc = node.contentDescription?.toString().orEmpty().trim()
        if ((txt.isNotEmpty() || desc.isNotEmpty() || node.isClickable || node.isEditable) &&
            rect.width() > 0 && rect.height() > 0
        ) {
            out.add(
                ScreenNodeSnapshot(
                    text = txt.take(80),
                    contentDescription = desc.take(80),
                    viewId = node.viewIdResourceName?.substringAfterLast("/").orEmpty(),
                    className = node.className?.toString()?.substringAfterLast(".").orEmpty(),
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    centerX = rect.centerX(),
                    centerY = rect.centerY()
                )
            )
        }
        for (i in 0 until node.childCount) {
            traverse(node.getChild(i), out, depth + 1)
        }
    }

    fun nodesAsPromptSummary(): String {
        val nodes = refreshScreenNodes()
        if (nodes.isEmpty()) return "No interactive elements currently detected."
        return nodes.take(60).joinToString("\n") { n ->
            val label = n.text.ifBlank { n.contentDescription }.ifBlank { n.viewId }
            val flags = buildString {
                if (n.clickable) append("clickable ")
                if (n.editable) append("editable ")
            }.trim()
            "- [$flags] ${n.className}: \"$label\" @(${n.centerX},${n.centerY})"
        }
    }

    suspend fun tapAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 80L)
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 320L): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(120L, 1200L))
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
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
            if (!dispatched && cont.isActive) cont.resume(false)
        }

    suspend fun scrollScreen(down: Boolean): Boolean {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels * 0.5f
        val startY = if (down) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.30f
        val endY = if (down) metrics.heightPixels * 0.28f else metrics.heightPixels * 0.74f
        return swipe(cx, startY, cx, endY, 350L)
    }

    suspend fun tapNodeByText(query: String): Boolean {
        if (query.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val target = findNodeByQuery(root, query.trim().lowercase()) ?: return false
        if (target.isClickable && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val parent = target.parent
        if (parent != null && parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val rect = Rect()
        target.getBoundsInScreen(rect)
        return if (rect.width() > 0 && rect.height() > 0) {
            tapAt(rect.exactCenterX(), rect.exactCenterY())
        } else {
            false
        }
    }

    private fun findNodeByQuery(node: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val t = node.text?.toString().orEmpty().lowercase()
        val d = node.contentDescription?.toString().orEmpty().lowercase()
        if (t.contains(query) || d.contains(query)) return node
        for (i in 0 until node.childCount) {
            findNodeByQuery(node.getChild(i), query)?.let { return it }
        }
        return null
    }

    fun inputTextIntoFocused(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditable(root)
            ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            findFirstEditable(node.getChild(i))?.let { return it }
        }
        return null
    }

    fun performNamedGlobal(name: String): Boolean {
        val actionId = when (name.trim().lowercase()) {
            "back", "بازگشت" -> GLOBAL_ACTION_BACK
            "home", "خانه" -> GLOBAL_ACTION_HOME
            "recents", "اخیر" -> GLOBAL_ACTION_RECENTS
            "notifications", "اعلان" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "screenshot", "اسکرین" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                GLOBAL_ACTION_TAKE_SCREENSHOT
            } else return false
            else -> return false
        }
        return performGlobalAction(actionId)
    }

    suspend fun captureScreenshotBitmap(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            try {
                                val hw = Bitmap.wrapHardwareBuffer(
                                    screenshot.hardwareBuffer,
                                    screenshot.colorSpace
                                )
                                val sw = hw?.copy(Bitmap.Config.ARGB_8888, false)
                                screenshot.hardwareBuffer.close()
                                if (cont.isActive) cont.resume(sw)
                            } catch (e: Exception) {
                                Log.e(TAG, "Screenshot conversion failed", e)
                                if (cont.isActive) cont.resume(null)
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.w(TAG, "takeScreenshot failed with code=$errorCode")
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "takeScreenshot threw", e)
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    suspend fun executeStep(step: ScreenActionStep): Pair<Boolean, String> = withContext(Dispatchers.Main) {
        val metrics = resources.displayMetrics
        val ok = when (step.action) {
            "tap_text" -> tapNodeByText(step.target)
            "tap_xy" -> tapAt(step.x * metrics.widthPixels, step.y * metrics.heightPixels)
            "scroll_down" -> scrollScreen(down = true)
            "scroll_up" -> scrollScreen(down = false)
            "swipe" -> swipe(
                step.x * metrics.widthPixels,
                step.y * metrics.heightPixels,
                step.x2 * metrics.widthPixels,
                step.y2 * metrics.heightPixels
            )
            "type_text" -> inputTextIntoFocused(step.target)
            "global" -> performNamedGlobal(step.target)
            "open_app" -> openAppByName(this@JarvisAccessibilityService, step.target)
            else -> false
        }
        delay(260L)
        val desc = step.reason.ifBlank { "${step.action}: ${step.target}" }
        _state.value = _state.value.copy(lastStatus = if (ok) "اجرا شد: $desc" else "ناموفق: $desc")
        ok to desc
    }

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set

        private val _state = MutableStateFlow(ScreenAgentState())
        val state: StateFlow<ScreenAgentState> = _state.asStateFlow()

        fun openAccessibilitySettings(context: Context) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }

        fun openAppByName(context: Context, query: String): Boolean {
            if (query.isBlank()) return false
            val pm = context.packageManager
            val normalized = query.trim().lowercase()
            val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(launchIntent, 0)
            val matched = apps.firstOrNull { info ->
                val label = info.loadLabel(pm).toString().lowercase()
                val pkg = info.activityInfo.packageName.lowercase()
                label.contains(normalized) || pkg.contains(normalized)
            } ?: return false
            val targetIntent = pm.getLaunchIntentForPackage(matched.activityInfo.packageName) ?: return false
            targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(targetIntent)
            return true
        }
    }
}
