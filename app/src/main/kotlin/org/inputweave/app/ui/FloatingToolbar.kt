package org.inputweave.app.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.*
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.*
import com.google.android.material.progressindicator.CircularProgressIndicator
import org.inputweave.app.R
import org.inputweave.app.data.ToolbarPositionStore
import org.inputweave.app.input.WeaveAccessibilityService
import org.inputweave.core.*
import kotlin.math.abs
import kotlin.math.roundToInt

/** Separate non-focusable windows keep the bar in place when a panel opens. */
class FloatingToolbar(private val service: WeaveAccessibilityService) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val positions = ToolbarPositionStore(service)
    private val theme = ContextThemeWrapper(service, R.style.Theme_InputWeave)
    private val palette = NessiePalette(theme)
    private val ink = palette.ink
    private val fill = palette.surfaceHigh
    private val block = palette.surface
    private val selected = palette.container
    private val line = palette.outline
    private val ripple = ColorStateList.valueOf((ink and 0x00ffffff) or 0x24000000)
    private val dragSlop = ViewConfiguration.get(service).scaledTouchSlop
    private enum class Kind { NONE, MENU, INSERT, STYLES, PROCESSING, PREVIEW, MESSAGE }
    private var kind = Kind.NONE
    private var stylesFromMenu = false
    private var aiOperation = false
    private var confirming = false
    private var panelHeight = dp(260)
    private var attached = false
    private var panelAttached = false
    private var anchor: ToolbarAnchor? = null
    private var landscape: Boolean? = null
    private var barRect = LayoutRect(0, 0, 0, 0)
    private val barParams = parameters()
    private val panelParams = parameters()
    private val body = LinearLayout(theme).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), 0, dp(6), 0) }
    private val scroll = ScrollView(theme).apply { addView(body) }
    private val dock = PreviewDock(theme, scroll)
    private val bar = DragSurface()
    private val panel = DragSurface(allowScroll = true)
    private val menuButton = ImageButton(theme).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(dp(8), dp(8), dp(8), dp(8))
        background = touchBackground(Color.TRANSPARENT)
        setOnClickListener { backOrMenu() }
    }
    private val localButton = button("本地", "运行本地规则") { closePanel(); service.process(WeaveAccessibilityService.Mode.RULES) }
    private val insertButton = button("插入", "打开快捷插入") { if (kind == Kind.INSERT) closePanel() else insertMenu() }
    private val aiButton = button("AI", "使用当前风格和配置的模型") { closePanel(); service.process(WeaveAccessibilityService.Mode.AI) }
    private val hideButton = button("×", "隐藏悬浮工具栏", service::hideToolbar).apply { textSize = 22f }
    private var aiProgress: CircularProgressIndicator? = null
    private val aiSlot = FrameLayout(theme).apply { addView(aiButton, FrameLayout.LayoutParams(-1, -1)) }

    init {
        val row = LinearLayout(theme).apply { gravity = Gravity.CENTER_VERTICAL }
        listOf(menuButton, localButton, insertButton, aiSlot, hideButton).forEachIndexed { index, view ->
            if (index > 0) row.addView(View(theme).apply {
                setBackgroundColor(line)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(1), dp(18)))
            row.addView(view, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        bar.addView(row)
        panel.addView(dock, LinearLayout.LayoutParams(-1, -1))
        aiButton.setOnLongClickListener { styles(fromMenu = false); true }
        insertButton.setOnLongClickListener { service.openSettings("短语"); true }
        updateControls()
    }

    private inner class DragSurface(private val allowScroll: Boolean = false) : LinearLayout(theme) {
        private var downX = 0f
        private var downY = 0f
        private var origin = barRect
        private var moving = false

        init {
            orientation = VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = rounded(fill, 18)
            elevation = dp(6).toFloat()
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY; origin = barRect; moving = false
                }
                MotionEvent.ACTION_MOVE -> if (shouldDrag(event)) {
                    moving = true
                    moveTo(event)
                    return true
                }
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (moving || shouldDrag(event)) {
                    moving = true
                    moveTo(event)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moving) anchor?.let { positions.save(landscape == true, it) }
                    moving = false
                }
            }
            return true
        }

        private fun shouldDrag(event: MotionEvent): Boolean {
            val dx = abs(event.rawX - downX)
            val dy = event.rawY - downY
            if (dx + abs(dy) <= dragSlop) return false
            return !allowScroll || dx >= abs(dy) || !scroll.canScrollVertically(if (dy < 0) 1 else -1)
        }

        private fun moveTo(event: MotionEvent) {
            val dx = (event.rawX - downX).roundToInt()
            val dy = (event.rawY - downY).roundToInt()
            anchor = ToolbarGeometry.anchor(area(), LayoutRect(origin.left + dx, origin.top + dy, origin.right + dx, origin.bottom + dy))
            reposition()
        }
    }

    private fun parameters() = WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.LEFT; softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        cornerRadius = dp(radius).toFloat()
        setColor(color)
    }
    private fun touchBackground(fill: Int) = RippleDrawable(ripple, rounded(fill, 12), rounded(Color.WHITE, 12))
    private fun button(label: String, description: String = label, click: () -> Unit) = Button(theme).apply {
        text = label; contentDescription = description; textSize = 13f; minWidth = 0; minimumWidth = 0
        minHeight = 0; minimumHeight = dp(48); setPadding(dp(4), 0, dp(4), 0); isAllCaps = false
        setTextColor(ink); background = touchBackground(Color.TRANSPARENT)
        setOnClickListener { click() }
    }
    private fun text(value: String, size: Float = 13f) {
        body.addView(TextView(theme).apply {
            text = value; textSize = size; setTextColor(ink); setPadding(dp(4), dp(8), dp(4), dp(8))
            if (size == 13f) accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        })
    }
    private fun item(label: String, description: String = label, active: Boolean = false, click: () -> Unit) {
        body.addView(button(label, description, click).apply { background = touchBackground(if (active) selected else block) },
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })
    }
    private fun pair(first: Pair<String, () -> Unit>, second: Pair<String, () -> Unit>) {
        val row = LinearLayout(theme)
        listOf(first, second).forEachIndexed { index, (label, action) ->
            val tile = button(label, label, action).apply { background = touchBackground(block) }
            row.addView(tile, LinearLayout.LayoutParams(0, -2, 1f).apply { if (index == 0) marginEnd = dp(4) })
        }
        body.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })
    }
    private fun content(newKind: Kind, height: Int) {
        dock.clearAction()
        body.removeAllViews()
        kind = newKind
        panelHeight = dp(height)
        updateControls()
    }
    private fun showPanel() {
        if (!attached) return
        if (!panelAttached) { wm.addView(panel, panelParams); panelAttached = true }
        reposition()
        scroll.scrollTo(0, 0)
    }
    private fun backOrMenu() {
        when (kind) {
            Kind.NONE -> menu()
            Kind.STYLES -> if (stylesFromMenu) menu() else closePanel()
            Kind.PROCESSING, Kind.PREVIEW -> service.cancelTask()
            else -> closePanel()
        }
    }
    private fun updateControls() {
        val open = kind != Kind.NONE
        val operation = kind == Kind.PROCESSING || kind == Kind.PREVIEW
        menuButton.setImageResource(if (open) R.drawable.ic_toolbar_back else R.drawable.ic_nessie)
        menuButton.contentDescription = if (open) "返回" else "打开工具菜单"
        menuButton.tooltipText = if (open) "返回上一级" else "小水怪菜单"
        localButton.isEnabled = !operation
        insertButton.isEnabled = !operation
        aiButton.isEnabled = !operation
        localButton.alpha = if (operation) 0.55f else 1f
        insertButton.alpha = if (operation) 0.55f else 1f
        insertButton.background = touchBackground(if (kind == Kind.INSERT) selected else Color.TRANSPARENT)
        aiButton.tooltipText = "${service.selectedStyleName()}；长按切换风格"
        aiButton.text = if (aiOperation && kind == Kind.PREVIEW) "待确认" else "AI"
        val loading = aiOperation && (kind == Kind.PROCESSING || confirming)
        aiButton.visibility = if (loading) View.INVISIBLE else View.VISIBLE
        if (loading) {
            if (aiProgress == null) {
                aiProgress = CircularProgressIndicator(theme).apply {
                    indicatorSize = dp(20); trackThickness = dp(2); isIndeterminate = true
                    setIndicatorColor(palette.primary)
                    contentDescription = "正在处理"
                }.also { aiSlot.addView(it, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)) }
            }
        } else aiProgress?.let { aiSlot.removeView(it); aiProgress = null }
    }
    private fun menu() {
        content(Kind.MENU, 168)
        pair("选择风格" to { styles(fromMenu = true) }, "运行流程" to { closePanel(); service.process(WeaveAccessibilityService.Mode.WORKFLOW) })
        pair("撤销" to { closePanel(); service.undo() }, "恢复原文" to { closePanel(); service.undo(restoreOriginal = true) })
        pair("设置" to { service.openSettings() }, "重置位置" to { positions.reset(); anchor = null; closePanel(); reposition() })
        showPanel()
    }
    private fun styles(fromMenu: Boolean) {
        stylesFromMenu = fromMenu
        content(Kind.STYLES, 304)
        text("选择风格 · 下次点击 AI 时使用")
        service.styleChoices().forEach { (id, name) ->
            val active = id == service.selectedStyleId()
            item(name, if (active) "$name，当前风格" else name, active) {
                service.selectStyle(id); closePanel(); Toast.makeText(service, "已切换：$name", Toast.LENGTH_SHORT).show()
            }
        }
        item("管理 AI 风格") { service.openSettings("风格") }
        showPanel()
    }
    private fun insertMenu() {
        content(Kind.INSERT, 304); text("快捷插入 · 在光标或选区处插入")
        service.quickPhrases().forEach { phrase -> item(phrase.name) { closePanel(); service.insert(phrase.text) } }
        pair("( ˘ω˘ )" to { closePanel(); service.insert("( ˘ω˘ )") }, "😊" to { closePanel(); service.insert("😊") })
        pair("今天日期" to { closePanel(); service.insert(java.time.LocalDate.now().toString()) }, "当前时间" to { closePanel(); service.insert(java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))) })
        item("管理快捷短语") { service.openSettings("短语") }
        showPanel()
    }
    fun show() { if (!attached) { wm.addView(bar, barParams); attached = true; reposition() } }
    fun canAutoPreview() = kind == Kind.NONE
    fun editorState(state: Composition) {
        val suffix = when (state) { Composition.COMMITTED -> "组词已确认"; Composition.COMPOSING -> "请先确认候选词"; Composition.UNKNOWN -> "需要预览确认" }
        localButton.contentDescription = "运行本地规则；$suffix"; aiButton.contentDescription = "使用当前风格和配置的模型；$suffix"
    }
    fun processing(showAiProgress: Boolean) {
        aiOperation = showAiProgress
        confirming = false
        content(Kind.PROCESSING, 138)
        text("预览")
        text(if (showAiProgress) "正在处理，结果会显示在这里…" else "正在运行本地规则…")
        item("取消处理", click = service::cancelTask)
        showPanel()
    }
    fun status(value: String) {
        if (value == "就绪") return
        if (value.startsWith("已回填")) { closePanel(); Toast.makeText(service, value, Toast.LENGTH_SHORT).show(); return }
        aiOperation = false
        confirming = false
        content(Kind.MESSAGE, 138)
        text(value)
        item("关闭", click = ::closePanel)
        showPanel()
    }
    fun preview(result: String, needsCompositionConfirmation: Boolean, aiStyle: String?, apply: () -> Unit) {
        content(Kind.PREVIEW, if (aiStyle == null) 252 else 300)
        text("预览 · 确认后回填，不会发送")
        if (aiStyle != null) {
            text("风格：$aiStyle")
            item("切换风格") {
                service.cancelTask()
                styles(fromMenu = false)
            }
        }
        text(result, 16f)
        val confirm = button(if (needsCompositionConfirmation) "结束组词后回填" else "确认回填", "确认预览并写回当前输入框") {
            if (!confirming) {
                confirming = true
                content(Kind.PREVIEW, 92)
                text("正在核对输入框并回填…")
                apply()
            }
        }
        confirm.background = touchBackground(palette.primary)
        confirm.setTextColor(palette.onPrimary)
        dock.setAction(confirm)
        showPanel()
    }
    fun clearOperation() { if (kind == Kind.PROCESSING || kind == Kind.PREVIEW) closePanel() }
    private fun closePanel() {
        if (panelAttached) { wm.removeView(panel); panelAttached = false }
        aiOperation = false
        confirming = false
        content(Kind.NONE, 0)
    }
    private fun screen(): Rect = if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds else {
        @Suppress("DEPRECATION") val metrics = android.util.DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
        Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
    }
    private fun area(): LayoutRect {
        val screen = screen()
        val keyboard = service.windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.let { Rect().also(it::getBoundsInScreen) }
        val bottom = if (keyboard != null && keyboard.height() > dp(80)) keyboard.top - dp(64) else screen.bottom - dp(64)
        return LayoutRect(screen.left + dp(8), screen.top + dp(28), screen.right - dp(8), bottom.coerceAtLeast(screen.top + dp(80)))
    }
    fun reposition() {
        if (!attached) return
        val screen = screen(); val wide = screen.width() > screen.height()
        if (landscape != wide) { landscape = wide; anchor = positions.load(wide) }
        val safe = area(); barRect = ToolbarGeometry.header(safe, dp(260), dp(56), anchor); update(bar, barParams, barRect)
        if (panelAttached) {
            val bounds = ToolbarGeometry.panel(safe, barRect, dp(320), panelHeight, dp(6))
            dock.place(bounds, barRect)
            update(panel, panelParams, bounds)
        }
    }
    private fun update(view: View, params: WindowManager.LayoutParams, rect: LayoutRect) {
        if (params.x == rect.left && params.y == rect.top && params.width == rect.width && params.height == rect.height) return
        params.x = rect.left; params.y = rect.top; params.width = rect.width; params.height = rect.height; wm.updateViewLayout(view, params)
    }
    fun destroy() { closePanel(); if (attached) { wm.removeView(bar); attached = false } }
    private fun dp(value: Int) = (value * service.resources.displayMetrics.density).roundToInt()
}
