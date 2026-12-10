package org.inputweave.core

import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

class WorkflowEngine(private val resources: ResourceResolver, private val ai: suspend (StyleCard, String) -> String) {
    suspend fun execute(workflow: Workflow, input: TextContext, suppressed: Set<String> = emptySet()): TransformResult {
        require(workflow.steps.size in 1..12) { "Workflow must contain 1–12 steps" }
        var context = input
        val changed = mutableSetOf<String>()
        for (step in workflow.steps.filter { it.enabled }) {
            coroutineContext.ensureActive()
            val next = when (step.type) {
                StepType.RULE -> requireNotNull(resources.ruleEngine(step.resourceId)) { "Missing rules: ${step.resourceId}" }.process(context, suppressed)
                StepType.AI -> TransformResult(ai(requireNotNull(resources.style(step.resourceId)) { "Missing style: ${step.resourceId}" }, context.text))
            }
            require(next.text.length <= MAX_TEXT)
            changed += next.changedRules
            context = context.withText(next.text)
        }
        return TransformResult(context.text, changed)
    }
}
