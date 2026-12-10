package org.inputweave.fixture

import android.app.UiAutomation
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.filters.SdkSuppress
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith

/** The fixture is the instrumentation target: starting tests must not stop the host service. */
@RunWith(AndroidJUnit4::class)
class CrossAppTest {
    private lateinit var device: UiDevice
    private val editorSelector get() = By.res("org.inputweave.fixture", "editor")
    private val confirmSelector = By.desc("确认预览并写回当前输入框")
    @get:Rule val evidence = object : TestWatcher() {
        override fun failed(error: Throwable, description: Description) {
            if (!::device.isInitialized) return
            val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir("test-evidence") ?: return
            device.takeScreenshot(java.io.File(dir, "${description.methodName}.png"))
            device.dumpWindowHierarchy(java.io.File(dir, "${description.methodName}.xml"))
        }
    }
    private fun launch(pkg: String, activity: String) {
        InstrumentationRegistry.getInstrumentation().targetContext.startActivity(
            Intent().setClassName(pkg, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }
    @Before fun setup() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        Configurator.getInstance().uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        device = UiDevice.getInstance(instrumentation)
        launch("org.inputweave.app", "org.inputweave.app.ui.MainActivity")
        assertTrue("Install host with default settings and enable its accessibility service before testing",
            device.wait(Until.hasObject(By.text("无障碍服务已连接")), 10_000))
        launch("org.inputweave.fixture", "org.inputweave.fixture.EditorActivity")
        assertTrue(device.wait(Until.hasObject(editorSelector), 5000))
    }
    private fun clickLocal() {
        assertTrue(device.wait(Until.hasObject(By.descStartsWith("运行本地规则")), 5000))
        device.findObject(By.descStartsWith("运行本地规则")).click()
    }
    private fun clickText(text: String) {
        val objectToClick = device.wait(Until.findObject(By.text(text)), 5000)
        assertNotNull("Expected visible control: $text", objectToClick); objectToClick.click()
    }
    private fun menuItem(text: String) { device.findObject(By.desc("打开工具菜单")).click(); clickText(text); device.waitForIdle(1000) }
    private fun previewRules(): UiObject2 {
        val editor = device.findObject(editorSelector)
        editor.click(); editor.text = "晚安"
        assertTrue(device.wait(Until.hasObject(By.desc("打开工具菜单")), 5000))
        clickLocal()
        assertTrue(device.wait(Until.hasObject(confirmSelector), 5000))
        return editor
    }
    @Test fun manualRulesWriteToSeparateApp() {
        previewRules()
        device.findObject(confirmSelector).click()
        assertNotNull(device.wait(Until.findObject(editorSelector.textStartsWith("晚安 ")), 5000))
    }
    @Test fun passwordFocusRemovesToolbar() {
        val editor = device.findObject(editorSelector); editor.click(); editor.text = "晚安"
        assertTrue(device.wait(Until.hasObject(By.desc("打开工具菜单")), 5000))
        val password = device.findObject(By.res("org.inputweave.fixture", "password")).visibleBounds
        device.click(password.right - 12, password.centerY())
        assertTrue(device.wait(Until.gone(By.desc("打开工具菜单")), 3000))
    }
    @Test fun userEditInvalidatesPreview() {
        val editor = previewRules()
        editor.text = "用户的新输入"
        assertTrue(device.wait(Until.gone(confirmSelector), 3000))
        assertEquals("用户的新输入", editor.text)
    }
    @Test fun switchingEditorsInvalidatesPreview() {
        previewRules()
        // The panel can cover the center; the right edge remains outside its bounds.
        val bounds = device.findObject(By.res("org.inputweave.fixture", "other")).visibleBounds
        device.click(bounds.right - 12, bounds.centerY())
        assertTrue("Second editor must actually receive focus", device.wait(Until.hasObject(By.res("org.inputweave.fixture", "other").focused(true)), 3000))
        assertTrue(device.wait(Until.gone(confirmSelector), 3000))
        assertEquals("晚安", device.findObject(editorSelector).text)
    }
    @Test fun ownWriteDoesNotApplySameRuleAgain() {
        previewRules(); device.findObject(confirmSelector).click()
        val written = device.wait(Until.findObject(editorSelector.textStartsWith("晚安 ")), 5000)
        assertNotNull(written)
        val once = written.text
        device.findObject(By.descStartsWith("运行本地规则")).click()
        assertTrue(device.wait(Until.hasObject(By.text("没有需要修改的内容")), 5000))
        assertEquals(once, device.findObject(editorSelector).text)
    }
    @Test fun undoRequiresPreviewAndRestoresOriginal() {
        previewRules(); device.findObject(confirmSelector).click()
        assertNotNull(device.wait(Until.findObject(editorSelector.textStartsWith("晚安 ")), 5000))
        menuItem("撤销")
        assertTrue(device.wait(Until.hasObject(confirmSelector), 5000))
        assertNotEquals("晚安", device.findObject(editorSelector).text)
        device.findObject(confirmSelector).click()
        assertNotNull(device.wait(Until.findObject(editorSelector.text("晚安")), 5000))
    }
    @Test @SdkSuppress(minSdkVersion = 33) fun composingSpanBlocksManualWrite() {
        device.findObject(editorSelector).click()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).single() as EditorActivity
            val editor = activity.findViewById<android.widget.EditText>(R.id.editor)
            editor.onCreateInputConnection(android.view.inputmethod.EditorInfo())!!.setComposingText("晚安", 1)
        }
        assertTrue(device.wait(Until.hasObject(By.desc("打开工具菜单")), 5000))
        clickLocal()
        assertTrue(device.wait(Until.hasObject(By.text(java.util.regex.Pattern.compile(".*(候选词|组词).*"))), 5000))
        assertFalse(device.hasObject(confirmSelector))
        assertEquals("晚安", device.findObject(editorSelector).text)
    }
    @Test fun menuAndInsertPanelsKeepCompactBarStill() {
        val editor = device.findObject(editorSelector); editor.click(); editor.text = "晚安"
        assertTrue(device.wait(Until.hasObject(By.desc("打开工具菜单")), 5000))
        val before = device.findObject(By.desc("打开工具菜单")).visibleBounds
        device.findObject(By.desc("打开工具菜单")).click()
        assertTrue(device.wait(Until.hasObject(By.text("选择风格")), 3000))
        assertEquals(before, device.findObject(By.desc("返回")).visibleBounds)
        clickText("选择风格")
        assertTrue(device.wait(Until.hasObject(By.textStartsWith("选择风格 ·")), 3000))
        device.findObject(By.desc("返回")).click()
        assertTrue(device.wait(Until.hasObject(By.text("选择风格")), 3000))
        device.findObject(By.desc("返回")).click()
        device.findObject(By.desc("打开快捷插入")).click()
        assertTrue(device.wait(Until.hasObject(By.text("谢谢")), 3000))
        assertEquals(before, device.findObject(By.desc("返回")).visibleBounds)
    }
    @Test fun dragPositionSurvivesEditorSession() {
        val editor = device.findObject(editorSelector); editor.click(); editor.text = "晚安"
        assertTrue(device.wait(Until.hasObject(By.desc("打开工具菜单")), 5000))
        menuItem("重置位置")
        val original = device.findObject(By.descStartsWith("运行本地规则")).visibleBounds
        device.swipe(original.centerX(), original.centerY(), original.centerX() + 70, original.centerY() - 120, 20)
        val moved = device.findObject(By.descStartsWith("运行本地规则")).visibleBounds
        assertTrue(kotlin.math.abs(moved.top - original.top) > 30)
        launch("org.inputweave.fixture", "org.inputweave.fixture.EditorActivity")
        assertTrue(device.wait(Until.hasObject(editorSelector), 5000))
        device.findObject(editorSelector).click(); device.findObject(editorSelector).text = "晚安"
        assertTrue(device.wait(Until.hasObject(By.desc("打开工具菜单")), 5000))
        android.os.SystemClock.sleep(800)
        val restored = device.findObject(By.descStartsWith("运行本地规则")).visibleBounds
        assertTrue("Dragged horizontal position must persist", kotlin.math.abs(restored.left - moved.left) <= 3)
        assertTrue("Dragged vertical position must persist", kotlin.math.abs(restored.top - moved.top) <= 3)
        menuItem("重置位置")
    }
    @Test fun virtualEditorWithUnknownOffsetUsesSafePreview() {
        launch("org.inputweave.fixture", "org.inputweave.fixture.VirtualEditorActivity")
        val selector = By.res("org.inputweave.fixture", "virtual_editor")
        val virtual = device.wait(Until.findObject(selector), 5000)
        assertNotNull(virtual); virtual.click(); virtual.text = "晚安"
        clickLocal()
        assertTrue(device.wait(Until.hasObject(confirmSelector), 5000))
        assertEquals("晚安", device.findObject(By.res("org.inputweave.fixture", "virtual_editor")).text)
        device.findObject(confirmSelector).click()
        assertNotNull(device.wait(Until.findObject(By.res("org.inputweave.fixture", "virtual_editor").textStartsWith("晚安 ")), 5000))
    }
    @Test @SdkSuppress(minSdkVersion = 33) fun committedEditorStillRequiresPreviewConfirmation() {
        val editor = device.findObject(editorSelector); editor.click(); editor.text = "晚安"
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).single() as EditorActivity
            val field = activity.findViewById<android.widget.EditText>(R.id.editor)
            android.view.inputmethod.BaseInputConnection.removeComposingSpans(field.text)
            val imm = activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.updateSelection(field, 0, 0, -1, -1); field.setSelection(field.length()); imm.updateSelection(field, field.length(), field.length(), -1, -1)
        }
        assertTrue(device.wait(Until.hasObject(By.descContains("组词已确认")), 5000))
        clickLocal()
        assertTrue(device.wait(Until.hasObject(confirmSelector), 5000))
        assertEquals("晚安", editor.text)
        device.findObject(confirmSelector).click()
        assertNotNull(device.wait(Until.findObject(editorSelector.textStartsWith("晚安 ")), 5000))
    }
    @Test fun commonCustomFormsHideAdvancedFields() {
        launch("org.inputweave.app", "org.inputweave.app.ui.MainActivity")
        clickText("AI"); clickText("模型连接")
        clickText("连接我的第一个模型")
        assertTrue(device.wait(Until.hasObject(By.desc("API 地址")), 3000))
        assertTrue(device.hasObject(By.desc("API Key"))); assertTrue(device.hasObject(By.desc("模型")))
        assertFalse(device.hasObject(By.desc("创造性 Temperature（0–2）")))
        clickText("取消")
        clickText("AI 风格"); clickText("新建风格")
        assertTrue(device.wait(Until.hasObject(By.desc("希望 AI 怎样改写")), 3000))
        assertFalse(device.hasObject(By.desc("作者"))); assertFalse(device.hasObject(By.desc("版本化 JSON")))
        clickText("取消")
    }
}
