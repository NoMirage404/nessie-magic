package org.inputweave.core

object AiTextPolicy {
    const val INSTRUCTION = "保持原文的句尾标点：原文末尾没有标点时，不额外添加句号；已有问号、感叹号等应保留。"
    private const val TERMINALS = "。．.!！?？…"
    private val initialism = Regex("(?:[A-Za-z]\\.){2,}$")
    fun prompt(style: StyleCard, preserve: Boolean) = if (preserve) style.copy(systemPrompt = style.systemPrompt + "\n" + INSTRUCTION) else style
    fun output(input: String, output: String, preserve: Boolean = true): String {
        if (!preserve || input.isBlank() || output.isBlank()) return output
        val source = input.trimEnd()
        val result = output.trimEnd()
        val trailingSpace = output.substring(result.length)
        val originalEnding = source.takeLastWhile { it in TERMINALS }
        if (originalEnding.isNotEmpty()) {
            return result.dropLastWhile { it in TERMINALS } + originalEnding + trailingSpace
        }
        // Do not change question/exclamation semantics or periods inside numbers and initialisms.
        if (initialism.containsMatchIn(result)) return output
        return result.dropLastWhile { it == '。' || it == '．' || it == '.' } + trailingSpace
    }
}

enum class ConnectionVerdict { VERIFIED, UNAVAILABLE, COMPOSING, MISMATCH, PRIVATE }
object ApplyPolicy {
    fun mayProcess(verdict: ConnectionVerdict, manual: Boolean) =
        verdict == ConnectionVerdict.VERIFIED || (manual && verdict == ConnectionVerdict.UNAVAILABLE)
}
