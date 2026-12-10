package org.inputweave.core

data class TriggerEvent(val snapshot: EditorSnapshot, val manual: Boolean = false, val idleMs: Long = 0)
class TriggerEngine {
    fun matches(config: TriggerConfig, event: TriggerEvent): Boolean {
        val s = event.snapshot
        if (!config.enabled || s.identity.packageName in config.denyPackages) return false
        if (config.allowPackages.isNotEmpty() && s.identity.packageName !in config.allowPackages) return false
        if (!event.manual && s.composition != Composition.COMMITTED) return false
        if (config.conditions.isEmpty()) return false
        val values = config.conditions.map { c -> when (c.kind) {
            TriggerKind.MANUAL -> event.manual
            TriggerKind.REALTIME -> !event.manual
            TriggerKind.IDLE -> event.idleMs >= config.debounceMs.coerceIn(200, 10_000)
            TriggerKind.KEYWORD -> c.value.isNotEmpty() && s.text.contains(c.value)
            TriggerKind.COMMAND -> c.value.isNotEmpty() && s.text.trimEnd().endsWith(c.value)
            TriggerKind.SPACE -> s.text.getOrNull(s.selectionStart - 1)?.isWhitespace() == true
            TriggerKind.PUNCTUATION -> s.text.getOrNull(s.selectionStart - 1) in "，。！？；：,.!?;:".toList()
            TriggerKind.SELECTION -> s.selectionStart >= 0 && s.selectionEnd > s.selectionStart
            TriggerKind.APPLICATION -> s.identity.packageName == c.value
        } }
        return if (config.combination == Combination.ALL) values.all { it } else values.any { it }
    }
}
