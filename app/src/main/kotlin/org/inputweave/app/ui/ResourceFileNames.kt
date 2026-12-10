package org.inputweave.app.ui

import org.inputweave.core.Resource

private val unsafeFileCharacters = Regex("""[\\/:*?"<>|\s\p{Cc}\p{Cf}]+""")

internal fun Resource.exportFileName(): String = when (this) {
    is Resource.Style -> {
        val name = filePart(value.name, 40).ifBlank { filePart(id, 40) }
        val version = filePart(value.version, 16)
        val suffix = if (version.isBlank()) "" else "-v$version"
        "NessieMagic-$name$suffix.style.json"
    }
    is Resource.Rules -> "$id.rule.json"
    is Resource.Trigger -> "$id.trigger.json"
    is Resource.Flow -> "$id.workflow.json"
}

private fun filePart(value: String, limit: Int): String {
    val cleaned = value.replace(unsafeFileCharacters, "-").trim('.', '-', ' ')
    val count = cleaned.codePointCount(0, cleaned.length)
    return cleaned.substring(0, cleaned.offsetByCodePoints(0, count.coerceAtMost(limit))).trimEnd('.', '-', ' ')
}
