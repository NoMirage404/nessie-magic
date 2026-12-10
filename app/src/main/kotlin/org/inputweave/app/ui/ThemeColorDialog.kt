package org.inputweave.app.ui

import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.inputweave.app.R
import java.util.Locale
import kotlin.math.*

internal fun parseThemeHex(text: String): Int? {
    val digits = text.trim().removePrefix("#")
    if (digits.length !in setOf(3, 6) || digits.any { it !in "0123456789abcdefABCDEF" }) return null
    val full = if (digits.length == 3) digits.map { "$it$it" }.joinToString("") else digits
    return Color.BLACK or full.toInt(16)
}

internal class ThemeColorDialog(private val activity: Activity, private val onApply: (Int) -> Unit) {
    fun show() {
        val palette = NessiePalette(activity)
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val swatch = View(activity).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        box.addView(swatch, LinearLayout.LayoutParams(-1, dp(28)))
        val wheel = ColorWheel(activity)
        box.addView(wheel, LinearLayout.LayoutParams(-1, dp(172)))
        val brightnessLabel = TextView(activity)
        box.addView(brightnessLabel)
        val brightness = SeekBar(activity).apply {
            max = 100; contentDescription = "亮度"
            progressTintList = ColorStateList.valueOf(palette.primary); thumbTintList = progressTintList
        }
        box.addView(brightness, LinearLayout.LayoutParams(-1, dp(48)))

        val row = LinearLayout(activity)
        box.addView(row)
        fun field(parent: LinearLayout, name: String, numeric: Boolean): TextInputEditText {
            val layout = TextInputLayout(activity).apply {
                hint = name
                boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
                boxStrokeColor = palette.primary
            }
            val edit = TextInputEditText(layout.context).apply {
                isSingleLine = true
                isSaveEnabled = false
                inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                contentDescription = name
                setSelectAllOnFocus(true)
            }
            layout.addView(edit)
            parent.addView(layout, LinearLayout.LayoutParams(if (numeric) 0 else -1, -2, if (numeric) 1f else 0f).apply {
                topMargin = dp(6); if (numeric && parent.childCount > 0) marginStart = dp(4)
            })
            return edit
        }
        val rgb = listOf("R", "G", "B").map { field(row, it, true) }
        val hex = field(box, "HEX", false)
        val error = TextView(activity).apply {
            setTextColor(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorError))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            visibility = View.GONE
        }
        box.addView(error)
        val dialog = palette.dialog(activity).setTitle("主题取色盘")
            .setView(ScrollView(activity).apply { addView(box); isFocusableInTouchMode = true })
            .setNeutralButton("恢复默认", null).setNegativeButton("取消", null).setPositiveButton("应用", null).create()
        var syncing = false
        var draft = palette.seed
        fun validity(message: String?) {
            error.text = message
            error.visibility = if (message == null) View.GONE else View.VISIBLE
            dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.isEnabled = message == null
        }
        fun display(color: Int, source: View? = null) {
            syncing = true
            draft = color
            if (source !== wheel && source !== brightness) wheel.setColor(color)
            val channels = intArrayOf(Color.red(color), Color.green(color), Color.blue(color))
            rgb.forEachIndexed { index, edit -> if (edit !== source) edit.setText(channels[index].toString()) }
            if (source !== hex) hex.setText(String.format(Locale.ROOT, "#%06X", color and 0xffffff))
            val percent = (wheel.value * 100).roundToInt()
            brightness.progress = percent
            brightnessLabel.text = "亮度  $percent%"
            swatch.background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(color) }
            validity(null)
            syncing = false
        }
        wheel.changed = { display(it, wheel) }
        brightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                if (!syncing && fromUser) display(wheel.changeValue(value / 100f), brightness)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) = Unit
        })
        for (edit in rgb) edit.doAfterTextChanged {
            if (!syncing) {
                val channels = rgb.map { it.text.toString().toIntOrNull()?.takeIf { n -> n in 0..255 } }
                if (channels.any { it == null }) validity("R、G、B 分别填写 0 到 255 的整数")
                else display(Color.rgb(channels[0]!!, channels[1]!!, channels[2]!!), edit)
            }
        }
        hex.doAfterTextChanged {
            if (!syncing) {
                val color = parseThemeHex(it.toString())
                if (color == null) validity("请输入 3 位或 6 位十六进制颜色，例如 #74B474")
                else display(color, hex)
            }
        }
        dialog.setOnShowListener {
            display(draft)
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener { display(activity.getColor(R.color.nessie_seed)) }
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { dialog.dismiss(); onApply(draft) }
        }
        dialog.show()
    }
    private fun dp(n: Int) = (activity.resources.displayMetrics.density * n).roundToInt()
}

internal class ColorWheel(context: Context) : View(context) {
    private val hsv = floatArrayOf(0f, 0f, 1f)
    val value get() = hsv[2]
    var changed: (Int) -> Unit = {}
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private var radius = 0f
    private var hue: Shader? = null
    private var saturation: Shader? = null

    init {
        contentDescription = "色相和饱和度取色轮盘"
        isClickable = true
    }

    fun setColor(color: Int) { Color.colorToHSV(color, hsv); invalidate() }
    fun changeValue(value: Float): Int { hsv[2] = value; invalidate(); return Color.HSVToColor(hsv) }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        radius = (min(w, h) * 0.5f - 10f * density).coerceAtLeast(1f)
        hue = SweepGradient(w / 2f, h / 2f, intArrayOf(Color.RED, Color.YELLOW, Color.GREEN,
            Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED), null)
        saturation = RadialGradient(w / 2f, h / 2f, radius, Color.WHITE, 0x00ffffff, Shader.TileMode.CLAMP)
    }
    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.shader = hue
        canvas.drawCircle(x, y, radius, paint)
        paint.shader = saturation
        canvas.drawCircle(x, y, radius, paint)
        paint.shader = null
        paint.color = Color.argb(((1 - value) * 255).roundToInt(), 0, 0, 0)
        canvas.drawCircle(x, y, radius, paint)
        val angle = Math.toRadians(hsv[0].toDouble())
        val px = x + radius * hsv[1] * cos(angle).toFloat()
        val py = y + radius * hsv[1] * sin(angle).toFloat()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f * density; paint.color = Color.DKGRAY
        canvas.drawCircle(px, py, 6f * density, paint)
        paint.strokeWidth = 2f * density; paint.color = Color.WHITE
        canvas.drawCircle(px, py, 6f * density, paint)
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = event.x - width / 2f
        val dy = event.y - height / 2f
        val distance = hypot(dx, dy)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (distance > radius + 8f * density) return false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP -> { parent?.requestDisallowInterceptTouchEvent(false); performClick() }
            MotionEvent.ACTION_CANCEL -> { parent?.requestDisallowInterceptTouchEvent(false); return true }
            MotionEvent.ACTION_MOVE -> Unit
            else -> return false
        }
        if (distance > 0f) hsv[0] = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360.0) % 360.0).toFloat()
        hsv[1] = (distance / radius).coerceIn(0f, 1f)
        invalidate()
        changed(Color.HSVToColor(hsv))
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
}
