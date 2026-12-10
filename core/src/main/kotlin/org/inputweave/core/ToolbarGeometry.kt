package org.inputweave.core

data class LayoutRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = (right - left).coerceAtLeast(0)
    val height get() = (bottom - top).coerceAtLeast(0)
}
data class ToolbarAnchor(val x: Float, val y: Float)

/** The compact bar is the stable anchor; expanding a separate panel never moves it. */
object ToolbarGeometry {
    fun header(area: LayoutRect, width: Int, height: Int, anchor: ToolbarAnchor?): LayoutRect {
        val w = width.coerceAtMost(area.width)
        val h = height.coerceAtMost(area.height)
        val x = anchor?.x?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        val y = anchor?.y?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        val left = area.left + ((area.width - w) * x).toInt()
        val top = area.top + ((area.height - h) * y).toInt()
        return LayoutRect(left, top, left + w, top + h)
    }
    fun anchor(area: LayoutRect, bar: LayoutRect): ToolbarAnchor = ToolbarAnchor(
        if (area.width <= bar.width) 0f else ((bar.left - area.left).toFloat() / (area.width - bar.width)).coerceIn(0f, 1f),
        if (area.height <= bar.height) 0f else ((bar.top - area.top).toFloat() / (area.height - bar.height)).coerceIn(0f, 1f),
    )
    fun panel(area: LayoutRect, bar: LayoutRect, width: Int, desiredHeight: Int, gap: Int): LayoutRect {
        val below = (area.bottom - bar.bottom - gap).coerceAtLeast(0)
        val above = (bar.top - area.top - gap).coerceAtLeast(0)
        val useBelow = below >= desiredHeight || below >= above
        val w = width.coerceAtMost(area.width)
        val rightRoom = area.right - bar.right - gap
        val leftRoom = bar.left - area.left - gap
        if (maxOf(below, above) < gap * 7 && maxOf(rightRoom, leftRoom) >= w) {
            val h = desiredHeight.coerceAtMost(area.height)
            val top = bar.top.coerceIn(area.top, (area.bottom - h).coerceAtLeast(area.top))
            val left = if (rightRoom >= w) bar.right + gap else bar.left - gap - w
            return LayoutRect(left, top, left + w, top + h)
        }
        val height = desiredHeight.coerceAtMost(if (useBelow) below else above).coerceAtLeast(0)
        val left = bar.left.coerceIn(area.left, (area.right - w).coerceAtLeast(area.left))
        val top = if (useBelow) bar.bottom + gap else bar.top - gap - height
        return LayoutRect(left, top, left + w, top + height)
    }
}
