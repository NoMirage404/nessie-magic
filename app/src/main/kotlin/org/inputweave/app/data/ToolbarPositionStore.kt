package org.inputweave.app.data

import android.content.Context
import org.inputweave.core.ToolbarAnchor

/** Stores geometry only. No editor identity, text or history. Separate portrait/landscape anchors. */
class ToolbarPositionStore(context: Context) {
    private val prefs = context.getSharedPreferences("toolbar-position-v1", Context.MODE_PRIVATE)
    fun load(landscape: Boolean): ToolbarAnchor? {
        val key = if (landscape) "landscape" else "portrait"
        if (!prefs.contains("$key:x") || !prefs.contains("$key:y")) return null
        val x = prefs.getFloat("$key:x", 0f); val y = prefs.getFloat("$key:y", 1f)
        return if (x.isFinite() && y.isFinite()) ToolbarAnchor(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f)) else null
    }
    fun save(landscape: Boolean, anchor: ToolbarAnchor) {
        val key = if (landscape) "landscape" else "portrait"
        prefs.edit().putFloat("$key:x", anchor.x).putFloat("$key:y", anchor.y).apply()
    }
    fun reset() { prefs.edit().clear().apply() }
}
