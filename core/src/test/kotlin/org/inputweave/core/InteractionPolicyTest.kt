package org.inputweave.core

import org.junit.Assert.*
import org.junit.Test

class InteractionPolicyTest {
    @Test fun noUnrequestedFullStop() {
        assertEquals("晚安", AiTextPolicy.output("晚安", "晚安。"))
        assertEquals("Good night", AiTextPolicy.output("晚安", "Good night."))
        assertEquals("三点一四为 3.14", AiTextPolicy.output("圆周率", "三点一四为 3.14。"))
        assertEquals("U.S.", AiTextPolicy.output("美国", "U.S."))
    }
    @Test fun preservesExplicitSentenceEndingAndLineBreaks() {
        assertEquals("可乎？", AiTextPolicy.output("好吗？", "可乎。"))
        assertEquals("善哉！\n", AiTextPolicy.output("太好了！", "善哉。\n"))
        assertEquals("第一句。\n末句", AiTextPolicy.output("两行", "第一句。\n末句。"))
        assertEquals("Hello.", AiTextPolicy.output("你好", "Hello.", preserve = false))
    }
    @Test fun automaticPreparationRequiresVerifiedConnection() {
        assertTrue(ApplyPolicy.mayProcess(ConnectionVerdict.VERIFIED, false))
        assertTrue(ApplyPolicy.mayProcess(ConnectionVerdict.UNAVAILABLE, true))
        assertFalse(ApplyPolicy.mayProcess(ConnectionVerdict.UNAVAILABLE, false))
        assertFalse(ApplyPolicy.mayProcess(ConnectionVerdict.MISMATCH, true))
    }
    @Test fun expansionCannotMoveCompactBarAndPanelStaysOutsideKeyboardReserve() {
        val safe = LayoutRect(8, 28, 352, 500)
        val bar = ToolbarGeometry.header(safe, 232, 48, null)
        for (height in listOf(100, 250, 1000)) {
            val panel = ToolbarGeometry.panel(safe, bar, 320, height, 6)
            assertTrue(panel.top >= safe.top); assertTrue(panel.bottom <= safe.bottom)
            assertEquals(bar, ToolbarGeometry.header(safe, 232, 48, null))
            assertTrue(panel.bottom <= bar.top || panel.top >= bar.bottom)
        }
    }
    @Test fun draggedAnchorSurvivesNewSessionAndScreenSizeChange() {
        val area = LayoutRect(8, 28, 352, 500)
        val moved = LayoutRect(76, 128, 308, 176)
        val anchor = ToolbarGeometry.anchor(area, moved)
        val restored = ToolbarGeometry.header(area, 232, 48, anchor)
        assertTrue(kotlin.math.abs(moved.left - restored.left) <= 1); assertTrue(kotlin.math.abs(moved.top - restored.top) <= 1)
        val smaller = LayoutRect(8, 28, 280, 300)
        val adapted = ToolbarGeometry.header(smaller, 232, 48, anchor)
        assertTrue(adapted.left >= smaller.left && adapted.right <= smaller.right && adapted.bottom <= smaller.bottom)
    }
    @Test fun shortLandscapeUsesSidePanel() {
        val safe = LayoutRect(8, 28, 800, 90)
        val bar = ToolbarGeometry.header(safe, 232, 48, null)
        val panel = ToolbarGeometry.panel(safe, bar, 320, 250, 6)
        assertTrue(panel.left >= bar.right); assertTrue(panel.height >= 44); assertTrue(panel.bottom <= safe.bottom)
        val rightBar = ToolbarGeometry.header(safe, 232, 48, ToolbarAnchor(1f, 1f))
        val leftPanel = ToolbarGeometry.panel(safe, rightBar, 320, 250, 6)
        assertTrue(leftPanel.right <= rightBar.left); assertTrue(leftPanel.height >= 44)
    }
    @Test fun insertionCannotUseOutOfBoundsOrSplitEmojiSelection() {
        assertTrue(WriteGuard.validSelection("a😊b", 1, 3))
        assertFalse(WriteGuard.validSelection("a😊b", 2, 2))
        assertFalse(WriteGuard.validSelection("abc", -1, 1))
        assertFalse(WriteGuard.validSelection("abc", 0, 4))
        val invalid = EditorSnapshot(EditorIdentity("test", 1, "node", 1), 0, "a😊b", 2, 2, Composition.COMMITTED, 1)
        assertFalse(WriteGuard.canApply(invalid, invalid))
    }
}
