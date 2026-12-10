package org.inputweave.app.ui

import android.content.Context
import android.text.Layout
import android.widget.LinearLayout
import com.google.android.material.button.MaterialButton
import kotlin.math.ceil
import kotlin.math.roundToInt

internal class ActionButtonRow(context: Context) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val gap = (8 * density).roundToInt()
    private val touchWidth = (48 * density).roundToInt()

    init {
        isBaselineAligned = false
    }

    fun addAction(button: MaterialButton) {
        button.minWidth = 0
        button.minimumWidth = 0
        button.setPaddingRelative(gap, button.paddingTop, gap, button.paddingBottom)
        addView(button, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val cellWidth = (available - gap * (childCount - 1)) / childCount.coerceAtLeast(1)
        val fitsRow = MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED &&
            (0 until childCount).all { index ->
                val button = getChildAt(index) as MaterialButton
                val textWidth = ceil(Layout.getDesiredWidth(button.text, button.paint)).toInt()
                cellWidth >= maxOf(touchWidth, textWidth + button.compoundPaddingStart + button.compoundPaddingEnd)
            }
        orientation = if (fitsRow) HORIZONTAL else VERTICAL
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        for (index in 0 until childCount) {
            val params = getChildAt(index).layoutParams as LayoutParams
            params.width = if (fitsRow) 0 else LayoutParams.MATCH_PARENT
            params.height = if (fitsRow) LayoutParams.MATCH_PARENT else LayoutParams.WRAP_CONTENT
            params.weight = if (fitsRow) 1f else 0f
            val spacing = if (fitsRow && index < childCount - 1) gap else 0
            params.setMargins(if (rtl) spacing else 0, 0, if (rtl) 0 else spacing, 0)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
