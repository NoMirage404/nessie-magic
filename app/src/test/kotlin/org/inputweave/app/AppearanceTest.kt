package org.inputweave.app

import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import org.inputweave.app.ui.*
import org.inputweave.core.LayoutRect
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN")
class AppearanceTest {
    private fun views(root: View): Sequence<View> = sequence {
        yield(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) yieldAll(views(root.getChildAt(i)))
    }

    @Test fun cardActionsAlignWithFullWidthButtonsAndStackWhenLabelsDoNotFit() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        try {
            fun layout(card: View, widthDp: Int) {
                val width = (widthDp * activity.resources.displayMetrics.density).roundToInt()
                card.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
                card.layout(0, 0, width, card.measuredHeight)
            }
            val samples = listOf(
                Triple("本地", "starter", "在这一组添加规则"),
                Triple("AI", "classical", "复制、分享与高级编辑"),
                Triple("流程", "classical-emoticon", "添加模块")
            )
            for ((page, cardId, fullWidthLabel) in samples) {
                val decor = activity.window.decorView
                views(decor).filterIsInstance<Button>().first { it.text == page }.performClick()
                val body = requireNotNull(decor.findViewWithTag<View>(cardId))
                val card = body.parent as MaterialCardView
                val row = views(body).filterIsInstance<ActionButtonRow>().first()
                val longButton = views(card).filterIsInstance<Button>().first { it.text.startsWith(fullWidthLabel) }
                fun bounds(view: View): Rect = Rect(0, 0, view.width, view.height).also { card.offsetDescendantRectToMyCoords(view, it) }
                layout(card, 330)
                val buttons = (0 until row.childCount).map { row.getChildAt(it) as Button }
                val cells = buttons.map(::bounds)
                val fullWidth = bounds(longButton)
                assertEquals(page, LinearLayout.HORIZONTAL, row.orientation)
                assertEquals(if (page == "流程") 4 else 3, cells.size)
                assertTrue("$page button positions: $cells", cells.all { it.width() > 0 && it.height() > 0 })
                assertEquals(fullWidth.left, cells.first().left)
                assertEquals(fullWidth.right, cells.last().right)
                assertTrue("$page button positions: $cells", cells.zipWithNext().all { (left, right) -> left.right < right.left })
                assertTrue(cells.maxOf { it.width() } - cells.minOf { it.width() } <= 1)
                assertEquals(1, cells.map { it.height() }.distinct().size)
                assertTrue(buttons.all { it.lineCount == 1 })

                buttons.forEach { it.textSize = 32f }
                layout(card, 176)
                assertEquals(page, LinearLayout.VERTICAL, row.orientation)
                val stacked = buttons.map(::bounds)
                assertTrue(stacked.all { it.left == bounds(longButton).left && it.right == bounds(longButton).right })
                assertTrue(stacked.zipWithNext().all { (upper, lower) -> upper.bottom <= lower.top })
            }
        } finally { controller.pause().stop().destroy() }
    }

    @Test fun styleImportAndPunctuationAreOnTheAiTab() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        try {
            val all = views(activity.window.decorView)
            val setting = activity.getString(R.string.ai_keep_ending)
            assertFalse(all.filterIsInstance<MaterialSwitch>().any { it.text == setting })
            all.filterIsInstance<Button>().first { it.text == "AI" }.performClick()
            assertTrue(all.filterIsInstance<TextView>().any { it.text == activity.getString(R.string.ai_keep_ending_help) })
            val toggle = all.filterIsInstance<MaterialSwitch>().single { it.text == setting }
            assertTrue(toggle.isChecked)
            toggle.performClick()
            assertFalse((activity.application as WeaveApp).settings.user.preserveTerminalPunctuation)
            all.filterIsInstance<Button>().single { it.text == "导入风格卡" }.performClick()
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, Shadows.shadowOf(activity).nextStartedActivityForResult.intent.action)
        } finally { controller.pause().stop().destroy() }
    }
    @Test
    fun homeAndPickerSupportWheelRgbHexAndExplicitApply() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        try {
            val all = views(activity.window.decorView)
            assertTrue(all.filterIsInstance<TextView>().any { it.text == "V${BuildConfig.VERSION_NAME}" })
            assertTrue(all.filterIsInstance<TextView>().any { it.text == activity.getString(R.string.home_guide) })
            all.filterIsInstance<Button>().first { it.text == "更多" }.performClick()
            all.filterIsInstance<Button>().first { it.text == "主题取色盘" }.performClick()
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val dialog = ShadowDialog.getLatestDialog() as AlertDialog
            val controls = views(dialog.window!!.decorView)
            fun field(label: String) = controls.filterIsInstance<EditText>().first { it.contentDescription == label }
            val hex = field("HEX")
            val positive = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            hex.setText("#369")
            assertEquals("51", field("R").text.toString())
            assertEquals("153", field("B").text.toString())
            field("R").setText("333")
            assertFalse(positive.isEnabled)
            field("R").setText("255")
            assertEquals("#FF6699", hex.text.toString())
            val wheel = controls.filterIsInstance<ColorWheel>().single()
            wheel.layout(0, 0, 250, 250)
            listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
                val event = MotionEvent.obtain(0, 1, it, 125f, 125f, 0)
                try { wheel.onTouchEvent(event) } finally { event.recycle() }
            }
            assertEquals("#FFFFFF", hex.text.toString())
            assertEquals(activity.getColor(R.color.nessie_seed), NessiePalette.readSeed(activity))
            hex.setText("#1267AA")
            positive.performClick()
            assertEquals(Color.rgb(18, 103, 170), NessiePalette.readSeed(activity))
        } finally { controller.pause().stop().destroy() }
    }

    @Test fun previewActionStaysOutsideScrollingTextOnTheEdgeFacingTheBar() {
        val context = RuntimeEnvironment.getApplication()
        val scroll = ScrollView(context)
        val dock = PreviewDock(context, scroll)
        val action = Button(context)
        val bar = LayoutRect(20, 500, 280, 556)
        dock.setAction(action)
        dock.place(LayoutRect(20, 100, 340, 494), bar)
        assertSame(action, dock.getChildAt(1))
        dock.place(LayoutRect(20, 562, 340, 1000), bar)
        assertSame(action, dock.getChildAt(0))
        dock.place(LayoutRect(286, 500, 606, 580), bar)
        assertEquals(android.widget.LinearLayout.HORIZONTAL, dock.orientation)
        assertSame(action, dock.getChildAt(0))
        dock.clearAction()
        assertNull(action.parent)
        assertSame(scroll, dock.getChildAt(0))
    }
}
