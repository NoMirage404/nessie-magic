package org.inputweave.app.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import org.inputweave.core.LayoutRect

/** Keep the action on the edge facing the toolbar, independent of preview text length. */
internal class PreviewDock(context: Context, private val scroll: ScrollView) : LinearLayout(context) {
    private enum class Edge { TOP, BOTTOM, LEFT, RIGHT }
    private var action: View? = null
    private var edge: Edge? = null

    init {
        orientation = VERTICAL
        addView(scroll, LayoutParams(-1, -1))
    }
    fun clearAction() {
        action?.let { removeView(it) }
        action = null
        edge = null
        orientation = VERTICAL
        scroll.layoutParams = LayoutParams(-1, -1)
    }
    fun setAction(button: View) {
        clearAction()
        action = button
    }
    fun place(panel: LayoutRect, bar: LayoutRect) {
        val button = action ?: return
        val minHeight = (52 + 44 * resources.configuration.fontScale) * resources.displayMetrics.density
        val next = when {
            panel.left >= bar.right -> Edge.LEFT
            panel.right <= bar.left -> Edge.RIGHT
            panel.height < minHeight -> Edge.RIGHT
            panel.top >= bar.bottom -> Edge.TOP
            else -> Edge.BOTTOM
        }
        if (next == edge) return
        edge = next
        if (button.parent === this) removeView(button)
        val side = next == Edge.LEFT || next == Edge.RIGHT
        orientation = if (side) HORIZONTAL else VERTICAL
        val first = if (side && layoutDirection == View.LAYOUT_DIRECTION_RTL) next == Edge.RIGHT else next == Edge.LEFT || next == Edge.TOP
        scroll.layoutParams = if (side) LayoutParams(0, -1, 0.62f) else LayoutParams(-1, 0, 1f)
        val params = if (side) LayoutParams(0, -2, 0.38f).apply { gravity = Gravity.CENTER_VERTICAL } else LayoutParams(-1, -2)
        addView(button, if (first) 0 else childCount, params)
    }
}
