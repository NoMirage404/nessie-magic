package org.inputweave.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Stretch the leading end of a shared pill, then let the trailing end catch up. */
internal class DropTabs(
    context: Context, labels: List<String>, private val palette: NessiePalette, select: (Int) -> Unit
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.container }
    private var current = -1
    private var position = 0f
    private var stretch = 0f
    private var animator: ValueAnimator? = null

    init {
        setPadding(dp(4), dp(3), dp(4), dp(3))
        background = GradientDrawable().apply { setColor(palette.surface); cornerRadius = dp(26).toFloat() }
        labels.forEachIndexed { index, name ->
            val tab = Button(context, null, 0).apply {
                text = name
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                textSize = 14f
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                minimumHeight = dp(52)
                setPadding(dp(2), 0, dp(2), 0)
                stateListAnimator = null
                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply {
                        cornerRadius = dp(24).toFloat()
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(2), palette.primary)
                    })
                    addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
                }
                setOnClickListener { if (index != current) select(index) }
            }
            addView(tab, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    fun mark(index: Int, animate: Boolean = true) {
        if (index == current) return
        val moving = animate && current >= 0 && isLaidOut && isAttachedToWindow && ValueAnimator.areAnimatorsEnabled()
        animator?.cancel()
        current = index
        for (i in 0 until childCount) {
            val button = getChildAt(i) as Button
            button.isSelected = i == index
            button.setTextColor(if (button.isSelected) palette.onContainer else palette.ink)
        }
        if (!moving) {
            position = index.toFloat()
            stretch = 0f
            invalidate()
            return
        }
        val start = position
        val startStretch = stretch
        val distance = abs(index - start)
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (210 + 28 * distance.coerceAtMost(3f)).toLong()
            interpolator = motionEasing
            addUpdateListener {
                val fraction = it.animatedValue as Float
                position = start + (index - start) * fraction
                val pulse = sin(Math.PI * fraction).toFloat() * distance.coerceAtMost(1f)
                stretch = startStretch * (1f - fraction) + (1f - startStretch) * pulse
                invalidate()
            }
            start()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (current >= 0 && childCount > 0) {
            val low = position.toInt().coerceIn(0, childCount - 1)
            val first = getChildAt(low)
            val second = getChildAt((low + 1).coerceAtMost(childCount - 1))
            val t = position - low
            val center = centerX(first) + (centerX(second) - centerX(first)) * t
            val halfWidth = (first.width + (second.width - first.width) * t) / 2 - dp(2) + stretch * dp(10)
            val top = paddingTop + dp(3) + stretch * dp(2)
            val bottom = height - top
            canvas.drawRoundRect(center - halfWidth, top, center + halfWidth, bottom,
                (bottom - top) / 2, (bottom - top) / 2, paint)
        }
        super.dispatchDraw(canvas)
    }

    private fun centerX(view: View) = (view.left + view.right) / 2f
    private fun dp(value: Int) = (value * density).roundToInt()
    companion object {
        val motionEasing = PathInterpolator(0.2f, 0f, 0f, 1f)
    }
    override fun onDetachedFromWindow() {
        animator?.cancel()
        position = current.coerceAtLeast(0).toFloat()
        stretch = 0f
        super.onDetachedFromWindow()
    }
}
