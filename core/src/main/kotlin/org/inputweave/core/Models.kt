package org.inputweave.core

import kotlinx.serialization.Serializable

const val SCHEMA_VERSION = 1
const val MAX_TEXT = 16_384

@Serializable enum class MatchKind { KEYWORD, REGEX, WHOLE_WORD, PREFIX, SUFFIX, COMMAND, ALWAYS }
@Serializable enum class RuleAction { REPLACE, DELETE, BEFORE, AFTER, BOTH, RANDOM_PHRASE, RANDOM_EMOTICON, EXPAND, UPPERCASE, LOWERCASE, FULL_WIDTH, HALF_WIDTH, DICTIONARY, DATETIME }
@Serializable enum class TextScope { ALL, SELECTION, CURRENT_LINE }
@Serializable enum class ConflictPolicy { SEQUENTIAL, FIRST_MATCH }
@Serializable data class Generation(val temperature: Double = 0.7, val topP: Double = 1.0, val maxTokens: Int = 1024)
@Serializable data class Example(val input: String, val output: String)
@Serializable data class StyleCard(
    val schemaVersion: Int = SCHEMA_VERSION, val kind: String = "style", val id: String,
    val name: String, val author: String = "", val version: String = "1.0.0", val description: String = "",
    val icon: String = "✦", val tags: List<String> = emptyList(), val systemPrompt: String,
    val examples: List<Example> = emptyList(), val recommendedModel: String? = null,
    val generation: Generation = Generation(), val dependencies: List<String> = emptyList(),
    val useProfileGeneration: Boolean = false,
)
@Serializable data class TextRule(
    val id: String, val name: String, val enabled: Boolean = true,
    val match: MatchKind = MatchKind.KEYWORD, val pattern: String = "",
    val action: RuleAction = RuleAction.AFTER, val value: String = "", val suffix: String = "",
    val choices: List<String> = emptyList(), val dictionary: Map<String, String> = emptyMap(),
    val priority: Int = 0, val maxExecutions: Int = 1, val allowRepeat: Boolean = false,
    val scope: TextScope = TextScope.ALL, val caseSensitive: Boolean = true,
)
@Serializable data class RulePack(
    val schemaVersion: Int = SCHEMA_VERSION, val kind: String = "rule", val id: String,
    val name: String, val version: String = "1.0.0", val rules: List<TextRule>,
    val conflict: ConflictPolicy = ConflictPolicy.SEQUENTIAL, val dependencies: List<String> = emptyList(),
)
@Serializable enum class TriggerKind { MANUAL, REALTIME, KEYWORD, SPACE, PUNCTUATION, IDLE, COMMAND, SELECTION, APPLICATION }
@Serializable enum class Combination { ANY, ALL }
@Serializable data class TriggerCondition(val kind: TriggerKind, val value: String = "")
@Serializable data class TriggerConfig(
    val schemaVersion: Int = SCHEMA_VERSION, val kind: String = "trigger", val id: String,
    val name: String, val enabled: Boolean = false, val debounceMs: Long = 800,
    val conditions: List<TriggerCondition> = listOf(TriggerCondition(TriggerKind.MANUAL)),
    val combination: Combination = Combination.ANY,
    val allowPackages: Set<String> = emptySet(), val denyPackages: Set<String> = emptySet(),
    val dependencies: List<String> = emptyList(),
)
@Serializable enum class StepType { RULE, AI }
@Serializable data class WorkflowStep(val type: StepType, val resourceId: String, val enabled: Boolean = true)
@Serializable data class Workflow(
    val schemaVersion: Int = SCHEMA_VERSION, val kind: String = "workflow", val id: String,
    val name: String, val version: String = "1.0.0", val steps: List<WorkflowStep>,
    val triggerId: String? = null, val dependencies: List<String> = emptyList(),
)
@Serializable data class ModelProfile(
    val id: String, val name: String, val protocol: String = "openai-chat", val baseUrl: String,
    val model: String, val generation: Generation = Generation(), val timeoutSeconds: Int = 45,
    val allowCleartextLocal: Boolean = false,
    val localComponent: String? = null, val threads: Int = 2, val contextLength: Int = 2048,
)
@Serializable data class UserSettings(
    val autoRules: Boolean = false, val autoAi: Boolean = false, val overlay: Boolean = true,
    val debounceMs: Long = 800, val excludedPackages: Set<String> = emptySet(),
    val allowedPackages: Set<String> = emptySet(), val selectedStyle: String = "classical",
    val selectedProfile: String? = null, val styleBindings: Map<String, String> = emptyMap(),
    val selectedWorkflow: String? = null, val developerPanel: Boolean = false,
    val activeRulePacks: Set<String> = setOf("starter"),
    val preserveTerminalPunctuation: Boolean = true,
    val quickPhrases: List<QuickPhrase> = listOf(QuickPhrase("thanks", "谢谢", "谢谢"), QuickPhrase("wait", "稍等一下", "稍等一下")),
    val styleOrder: List<String> = emptyList(), val workflowOrder: List<String> = emptyList(),
)
@Serializable data class QuickPhrase(val id: String, val name: String, val text: String)

enum class Composition { UNKNOWN, COMPOSING, COMMITTED }
data class EditorIdentity(val packageName: String, val windowId: Int, val nodeId: String, val generation: Long)
data class EditorSnapshot(
    val identity: EditorIdentity, val revision: Long, val text: String,
    val selectionStart: Int, val selectionEnd: Int,
    val composition: Composition, val observedAt: Long,
)
data class TextContext(val text: String, val selectionStart: Int = text.length, val selectionEnd: Int = selectionStart) {
    fun withText(output: String): TextContext {
        if (text == output) return this
        val patch = WriteGuard.diff(text, output)
        if (selectionStart == selectionEnd) return TextContext(output, WriteGuard.cursorAfter(selectionStart, patch).coerceIn(0, output.length))
        val low = minOf(selectionStart, selectionEnd)
        val high = maxOf(selectionStart, selectionEnd)
        val start = (if (low <= patch.start) low else if (low >= patch.end) low + patch.replacement.length - (patch.end - patch.start) else patch.start).coerceIn(0, output.length)
        val end = WriteGuard.cursorAfter(high, patch).coerceIn(start, output.length)
        return if (selectionStart <= selectionEnd) TextContext(output, start, end) else TextContext(output, end, start)
    }
}
data class TransformResult(val text: String, val changedRules: Set<String> = emptySet())
data class TextPatch(val start: Int, val end: Int, val replacement: String)

interface TextProcessor { suspend fun process(context: TextContext): TransformResult }
interface AiProvider {
    val protocol: String
    suspend fun complete(profile: ModelProfile, secret: String?, style: StyleCard, text: String): String
    suspend fun models(profile: ModelProfile, secret: String?): List<String>
}
interface ResourceResolver {
    fun style(id: String): StyleCard?
    fun rules(id: String): RulePack?
    fun workflow(id: String): Workflow?
    fun ruleEngine(id: String): RuleEngine? = rules(id)?.let(::RuleEngine)
}
