package org.inputweave.fixture

import android.annotation.TargetApi
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.view.*
import android.view.accessibility.*
import android.view.inputmethod.*
import android.widget.*

/** Incomplete custom editor fixture: findFocus is absent and surrounding-text offset is unknown. */
class VirtualEditorActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 64, 20, 20) }
        root.addView(TextView(this).apply { text = "Custom editor fixture · virtual focus / unknown surrounding-text offset" })
        root.addView(VirtualEditor(this), LinearLayout.LayoutParams(-1, 220)); setContentView(root)
    }
}

private class VirtualEditor(context: Context) : View(context) {
    private val content = SpannableStringBuilder()
    private var start = 0; private var end = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 36f; color = 0xff263c30.toInt() }
    private val childId = 42
    init { isFocusable = true; isFocusableInTouchMode = true; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }
    override fun onCheckIsTextEditor() = true
    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT; outAttrs.imeOptions = EditorInfo.IME_ACTION_NONE
        outAttrs.initialSelStart = start; outAttrs.initialSelEnd = end
        return if (Build.VERSION.SDK_INT >= 31) UnknownOffsetConnection(this, content, { start }, { end })
        else object : BaseInputConnection(this, true) { override fun getEditable(): Editable = content }
    }
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(info); info.className = "android.view.View"; info.isEditable = false; info.addChild(this, childId) }
    private val provider = object : AccessibilityNodeProvider() {
        @Suppress("DEPRECATION") override fun createAccessibilityNodeInfo(id: Int): AccessibilityNodeInfo? {
            if (id == HOST_VIEW_ID) return AccessibilityNodeInfo.obtain(this@VirtualEditor).also { onInitializeAccessibilityNodeInfo(it) }
            if (id != childId) return null
            return AccessibilityNodeInfo.obtain().apply {
                setSource(this@VirtualEditor, childId); setParent(this@VirtualEditor)
                packageName = context.packageName; className = "android.widget.EditText"; viewIdResourceName = "${context.packageName}:id/virtual_editor"
                text = content.toString(); isEditable = true; isFocusable = true; isFocused = this@VirtualEditor.isFocused
                isVisibleToUser = isShown; isEnabled = true; inputType = InputType.TYPE_CLASS_TEXT; setTextSelection(start, end)
                setBoundsInParent(Rect(0, 0, width, height)); val location = IntArray(2); getLocationOnScreen(location)
                setBoundsInScreen(Rect(location[0], location[1], location[0] + width, location[1] + height))
                addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_FOCUS); addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT); addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_SELECTION)
            }
        }
        override fun findFocus(focus: Int): AccessibilityNodeInfo? = null
        override fun performAction(id: Int, action: Int, arguments: Bundle?): Boolean {
            if (id != childId) return false
            if (action == AccessibilityNodeInfo.ACTION_FOCUS) { requestFocus(); emit(AccessibilityEvent.TYPE_VIEW_FOCUSED); return true }
            if (!isFocused) return false
            when (action) {
                AccessibilityNodeInfo.ACTION_SET_TEXT -> {
                    val text = arguments?.getCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE)?.toString() ?: return false
                    if (text.length > 16_384) return false
                    content.replace(0, content.length, text); start = text.length; end = start
                    emit(AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED)
                }
                AccessibilityNodeInfo.ACTION_SET_SELECTION -> {
                    val a = arguments?.getInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, -1) ?: return false
                    val b = arguments.getInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, -1)
                    if (a !in 0..content.length || b !in 0..content.length) return false
                    start = a; end = b
                }
                else -> return false
            }
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).updateSelection(this@VirtualEditor, start, end, -1, -1)
            emit(AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED); invalidate(); return true
        }
    }
    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = provider
    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previous: Rect?) { super.onFocusChanged(gainFocus, direction, previous); if (gainFocus) emit(AccessibilityEvent.TYPE_VIEW_FOCUSED) }
    override fun onTouchEvent(event: MotionEvent): Boolean { if (event.actionMasked == MotionEvent.ACTION_UP) performClick(); return true }
    override fun performClick(): Boolean { super.performClick(); requestFocus(); emit(AccessibilityEvent.TYPE_VIEW_FOCUSED); (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(this, InputMethodManager.SHOW_IMPLICIT); return true }
    private fun emit(type: Int) {
        @Suppress("DEPRECATION") val event = AccessibilityEvent.obtain(type)
        event.packageName = context.packageName; event.className = "android.widget.EditText"; event.isEnabled = true; event.setSource(this, childId)
        event.itemCount = content.length; event.fromIndex = start; event.toIndex = end
        parent?.requestSendAccessibilityEvent(this, event)
    }
    override fun onDraw(canvas: Canvas) { super.onDraw(canvas); canvas.drawText(if (content.isEmpty()) "点此测试自定义输入框" else content.toString(), 12f, 70f, paint) }
}

@TargetApi(31)
private class UnknownOffsetConnection(view: View, private val buffer: Editable, private val start: () -> Int, private val end: () -> Int) : BaseInputConnection(view, true) {
    override fun getEditable(): Editable = buffer
    override fun getSurroundingText(beforeLength: Int, afterLength: Int, flags: Int): SurroundingText = SurroundingText(SpannableStringBuilder(buffer), start(), end(), -1)
}
