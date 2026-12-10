package org.inputweave.core

import org.junit.Test

class DependencyTest {
    @Test(expected = IllegalArgumentException::class) fun workflowRejectsWrongStepType() {
        val style = Resource.Style(StyleCard(id = "s", name = "s", systemPrompt = "s"))
        val flow = Resource.Flow(Workflow(id = "f", name = "f", steps = listOf(WorkflowStep(StepType.RULE, "s"))))
        ResourceCodec.validateDependencies(listOf(style, flow))
    }
    @Test(expected = IllegalArgumentException::class) fun workflowRejectsWrongTriggerType() {
        val rules = Resource.Rules(RulePack(id = "r", name = "r", rules = emptyList()))
        val flow = Resource.Flow(Workflow(id = "f", name = "f", steps = listOf(WorkflowStep(StepType.RULE, "r")), triggerId = "r"))
        ResourceCodec.validateDependencies(listOf(rules, flow))
    }
}
