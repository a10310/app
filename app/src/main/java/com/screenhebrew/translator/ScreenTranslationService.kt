package com.screenhebrew.translator

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ConcurrentHashMap

class ScreenTranslationService : AccessibilityService() {
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cache = ConcurrentHashMap<String, String>()
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val shown = LinkedHashSet<String>()
    private var overlay: TextView? = null
    private var windowManager: WindowManager? = null
    private var lastScan = 0L
    private var phrases: Map<String, String> = emptyMap()
    private var words: Map<String, String> = emptyMap()

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        loadDictionary()
        mainHandler.post { ensureOverlay() }
    }

    private fun loadDictionary() {
        try {
            val json = assets.open("he_dictionary.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(json)
            phrases = root.getJSONObject("phrases").toStringMap()
            words = root.getJSONObject("words").toStringMap()
        } catch (_: Exception) {
            phrases = emptyMap()
            words = emptyMap()
        }
    }

    private fun JSONObject.toStringMap(): Map<String, String> {
        val result = HashMap<String, String>()
        val keys = keys()
        while (keys.hasNext()) {
            val key = keys.next()
            result[key.lowercase(Locale.ROOT)] = optString(key)
        }
        return result
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.packageName?.toString() == packageName) return
        val now = System.currentTimeMillis()
        if (now - lastScan < 900) return
        lastScan = now
        val root = rootInActiveWindow ?: return
        val found = ArrayList<String>()
        collect(root, found, 0)
        root.recycle()
        found.distinct().take(8).forEach { source ->
            if (!cache.containsKey(source) && pending.add(source)) {
                worker.execute {
                    val translated = translateOffline(source)
                    pending.remove(source)
                    if (!translated.isNullOrBlank() && translated != source) {
                        cache[source] = translated
                        mainHandler.post { addTranslation(source, translated) }
                    }
                }
            } else {
                cache[source]?.let { translated ->
                    mainHandler.post { addTranslation(source, translated) }
                }
            }
        }
    }

    private fun collect(node: AccessibilityNodeInfo?, output: MutableList<String>, depth: Int) {
        if (node == null || depth > 14 || output.size >= 30) return
        val text = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (isUseful(text)) output.add(text)
        if (isUseful(description)) output.add(description)
        for (i in 0 until node.childCount) {
            if (output.size >= 30) break
            collect(node.getChild(i), output, depth + 1)
        }
    }

    private fun isUseful(value: String): Boolean {
        if (value.length !in 2..240) return false
        if (value.any { it == '\n' } || value.all { it.isDigit() || it.isWhitespace() }) return false
        if (value.any { it in '\u0590'..'\u05FF' }) return false
        return value.any { it.isLetter() }
    }

    // Fully local phrase lookup and word-by-word fallback. No network access is used.
    private fun translateOffline(source: String): String? {
        val normalized = source.trim().lowercase(Locale.ROOT)
        phrases[normalized]?.let { return it }
        val tokenRegex = Regex("[A-Za-z]+(?:'[A-Za-z]+)?|[^A-Za-z]+")
        var translatedCount = 0
        val result = tokenRegex.replace(source) { match ->
            val token = match.value
            if (token.firstOrNull()?.isLetter() == true && token.all { it.isLetter() || it == '\'' }) {
                val replacement = words[token.lowercase(Locale.ROOT)]
                if (replacement != null) {
                    translatedCount++
                    replacement
                } else token
            } else token
        }
        return if (translatedCount > 0) result else null
    }

    private fun ensureOverlay() {
        if (overlay != null || windowManager == null) return
        val view = TextView(this).apply {
            text = "מתרגם מסך פעיל – תרגום מקומי ללא אינטרנט"
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(18, 14, 18, 14)
            textDirection = TextView.TEXT_DIRECTION_RTL
            background = GradientDrawable().apply {
                setColor(0xEE172554.toInt())
                cornerRadius = 22f
            }
            elevation = 8f
        }
        val type = if (Build.VERSION.SDK_INT >= 22) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 24
            width = (resources.displayMetrics.widthPixels * 0.94f).toInt()
        }
        try {
            windowManager?.addView(view, params)
            overlay = view
        } catch (_: Exception) { }
    }

    @Synchronized
    private fun addTranslation(source: String, translated: String) {
        if (!shown.add(source)) return
        while (shown.size > 6) shown.remove(shown.first())
        val lines = shown.mapNotNull { key -> cache[key]?.let { "• $it" } }
        mainHandler.post {
            ensureOverlay()
            overlay?.text = if (lines.isEmpty()) "מתרגם מסך פעיל" else lines.joinToString("\n")
        }
    }

    override fun onInterrupt() { }

    override fun onDestroy() {
        try { overlay?.let { windowManager?.removeView(it) } } catch (_: Exception) { }
        overlay = null
        worker.shutdownNow()
        super.onDestroy()
    }
}
