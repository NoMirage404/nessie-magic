package org.inputweave.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionPipelineTest {
    @Test fun selectionTracksLengthChangesBetweenRules() {
        val rules = listOf(
            TextRule("grow", "grow", pattern = "a", action = RuleAction.REPLACE, value = "long", scope = TextScope.SELECTION),
            TextRule("append", "append", pattern = "long", action = RuleAction.AFTER, value = "!", scope = TextScope.SELECTION),
        )
        assertEquals("long! a", RuleEngine(RulePack(id = "p", name = "p", rules = rules)).process(TextContext("a a", 0, 1)).text)
    }
    @Test fun selectedContextSurvivesWorkflowStages() {
        val first = TextContext("a", 0, 1).withText("long")
        assertEquals(TextContext("long", 0, 4), first)
        assertEquals(TextContext("word", 4, 0), TextContext("a", 1, 0).withText("word"))
    }
    @Test fun currentLineUsesActualCursor() {
        val rule = TextRule("r", "r", pattern = "a", action = RuleAction.AFTER, value = "!", scope = TextScope.CURRENT_LINE)
        assertEquals("a!\na", RuleEngine(RulePack(id = "p", name = "p", rules = listOf(rule))).process(TextContext("a\na", 1)).text)
    }
}
