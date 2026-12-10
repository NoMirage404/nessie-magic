package org.inputweave.core

import com.google.re2j.Pattern
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

/** Linear-time RE2 regular expressions; intentionally no backreferences/lookaround. */
class RuleEngine(pack: RulePack, private val random: Random = Random.Default) {
    private data class Compiled(val rule: TextRule, val pattern: Pattern?, val dictionary: DictionaryConverter?)
    private val packId = pack.id
    private val conflict = pack.conflict
    private val rules: List<Compiled>
    init {
        require(pack.rules.size <= 256) { "A rule pack may contain at most 256 rules" }
        rules = pack.rules.filter { it.enabled }.sortedByDescending { it.priority }.map { r ->
            require(r.pattern.length <= 512 && r.maxExecutions in 1..100)
            require(r.match == MatchKind.ALWAYS || r.pattern.isNotEmpty())
            val regex = if (r.match == MatchKind.REGEX) Pattern.compile(r.pattern, if (r.caseSensitive) 0 else Pattern.CASE_INSENSITIVE) else null
            Compiled(r, regex, if (r.action == RuleAction.DICTIONARY) DictionaryConverter(r.dictionary) else null)
        }
    }
    fun process(context: TextContext, suppressed: Set<String> = emptySet()): TransformResult {
        require(context.text.length <= MAX_TEXT)
        var text = context.text
        var current = context
        val changed = mutableSetOf<String>()
        for (compiled in rules) {
            val r = compiled.rule
            if (!r.allowRepeat && "$packId/${r.id}" in suppressed) continue
            val range = when (r.scope) {
                TextScope.ALL -> 0 to text.length
                TextScope.SELECTION -> minOf(current.selectionStart, current.selectionEnd).coerceIn(0, text.length) to maxOf(current.selectionStart, current.selectionEnd).coerceIn(0, text.length)
                TextScope.CURRENT_LINE -> {
                    val cursor = current.selectionStart.coerceIn(0, text.length)
                    (if (cursor == 0) 0 else text.lastIndexOf('\n', cursor - 1) + 1) to (text.indexOf('\n', cursor).takeIf { it >= 0 } ?: text.length)
                }
            }
            if (range.first > range.second) continue
            val segment = text.substring(range.first, range.second)
            val matches = findMatches(segment, compiled).take(r.maxExecutions)
            val output = StringBuilder(segment)
            for ((start, end) in matches.asReversed()) {
                val found = segment.substring(start, end)
                val value = variables(r.value)
                val replacement = when (r.action) {
                    RuleAction.REPLACE, RuleAction.EXPAND -> value
                    RuleAction.DELETE -> ""
                    RuleAction.BEFORE -> value + found
                    RuleAction.AFTER -> found + value
                    RuleAction.BOTH -> value + found + variables(r.suffix)
                    RuleAction.RANDOM_PHRASE -> r.choices.randomOrNull(random)?.let(::variables) ?: found
                    RuleAction.RANDOM_EMOTICON -> found + (r.choices.randomOrNull(random)?.let(::variables) ?: "")
                    RuleAction.UPPERCASE -> found.uppercase(Locale.ROOT)
                    RuleAction.LOWERCASE -> found.lowercase(Locale.ROOT)
                    RuleAction.FULL_WIDTH -> found.map { if (it == ' ') '　' else if (it in '!'..'~') (it.code + 0xFEE0).toChar() else it }.joinToString("")
                    RuleAction.HALF_WIDTH -> found.map { if (it == '　') ' ' else if (it in '！'..'～') (it.code - 0xFEE0).toChar() else it }.joinToString("")
                    RuleAction.DICTIONARY -> requireNotNull(compiled.dictionary).convert(found)
                    RuleAction.DATETIME -> value
                }
                output.replace(start, end, replacement)
                require(output.length <= MAX_TEXT) { "Rule output exceeds text limit" }
            }
            val next = text.replaceRange(range.first, range.second, output.toString())
            require(next.length <= MAX_TEXT)
            if (next != text) { changed += "$packId/${r.id}"; current = current.withText(next); text = next; if (conflict == ConflictPolicy.FIRST_MATCH) break }
        }
        return TransformResult(text, changed)
    }
    private fun findMatches(text: String, compiled: Compiled): List<Pair<Int, Int>> {
        val r = compiled.rule
        if (r.match == MatchKind.ALWAYS) return listOf(0 to text.length)
        if (compiled.pattern != null) {
            val m = compiled.pattern.matcher(text)
            return buildList { while (size < r.maxExecutions && m.find()) if (m.start() != m.end()) add(m.start() to m.end()) }
        }
        val ignore = !r.caseSensitive
        if (r.match == MatchKind.PREFIX) return if (text.startsWith(r.pattern, ignore)) listOf(0 to r.pattern.length) else emptyList()
        if (r.match == MatchKind.SUFFIX) return if (text.endsWith(r.pattern, ignore)) listOf(text.length - r.pattern.length to text.length) else emptyList()
        val result = mutableListOf<Pair<Int, Int>>()
        var from = 0
        while (from <= text.length && result.size < r.maxExecutions) {
            val index = text.indexOf(r.pattern, from, ignore)
            if (index < 0) break
            val end = index + r.pattern.length
            val left = index == 0 || !word(text[index - 1])
            val right = end == text.length || !word(text[end])
            if ((r.match != MatchKind.WHOLE_WORD && r.match != MatchKind.COMMAND) || (left && right)) result += index to end
            from = end
        }
        return result
    }
    private fun word(c: Char) = c.isLetterOrDigit() || c == '_'
    private fun variables(value: String): String {
        val now = ZonedDateTime.now()
        return value.replace("{{date}}", now.toLocalDate().toString()).replace("{{time}}", now.format(DateTimeFormatter.ofPattern("HH:mm")))
            .replace("{{datetime}}", now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)).replace("{{year}}", now.year.toString())
    }
    private class DictionaryConverter(mappings: Map<String, String>) {
        private class Node(val children: MutableMap<Char, Node> = mutableMapOf(), var value: String? = null)
        private val root = Node()
        init {
        require(mappings.size <= 10_000 && mappings.keys.none { it.isEmpty() })
            mappings.forEach { (key, value) -> var node = root; key.forEach { node = node.children.getOrPut(it) { Node() } }; node.value = value }
        }
        fun convert(text: String): String = buildString {
            var i = 0
            while (i < text.length) {
                var node = root; var end = i; var replacement: String? = null; var matchedEnd = i
                while (end < text.length) { node = node.children[text[end]] ?: break; end++; node.value?.let { replacement = it; matchedEnd = end } }
                if (replacement != null) { append(replacement); i = matchedEnd } else append(text[i++])
            }
        }
    }
}
