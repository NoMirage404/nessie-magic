package org.inputweave.core

object WriteGuard {
    fun validSelection(text: String, start: Int, end: Int): Boolean {
        fun boundary(index: Int) = index in 0..text.length &&
            !(index > 0 && index < text.length && text[index].isLowSurrogate() && text[index - 1].isHighSurrogate())
        return boundary(start) && boundary(end)
    }
    fun canApply(expected: EditorSnapshot, actual: EditorSnapshot?, allowUnknown: Boolean = false): Boolean =
        actual != null && validSelection(actual.text, actual.selectionStart, actual.selectionEnd) && expected.identity == actual.identity && expected.revision == actual.revision &&
            expected.text == actual.text && expected.selectionStart == actual.selectionStart &&
            expected.selectionEnd == actual.selectionEnd && actual.composition != Composition.COMPOSING &&
            (allowUnknown || actual.composition == Composition.COMMITTED)

    /** UTF-16 offsets, preserving surrogate pairs on both ends. */
    fun diff(before: String, after: String): TextPatch {
        var start = 0
        while (start < before.length && start < after.length && before[start] == after[start]) start++
        if (start > 0 && start < before.length && before[start].isLowSurrogate()) start--
        var oldEnd = before.length
        var newEnd = after.length
        while (oldEnd > start && newEnd > start && before[oldEnd - 1] == after[newEnd - 1]) { oldEnd--; newEnd-- }
        if (oldEnd < before.length && oldEnd > 0 && before[oldEnd].isLowSurrogate()) { oldEnd++; newEnd++ }
        return TextPatch(start, oldEnd, after.substring(start, newEnd))
    }
    fun cursorAfter(position: Int, patch: TextPatch): Int = when {
        position <= patch.start -> position
        position >= patch.end -> position + patch.replacement.length - (patch.end - patch.start)
        else -> patch.start + patch.replacement.length
    }
}

/** No text is persisted. A session change/deletion clears repeat suppression. */
class RepeatGuard {
    private var identity: EditorIdentity? = null
    private var seen = mutableSetOf<String>()
    private var lastLength = 0
    fun observe(snapshot: EditorSnapshot) {
        if (identity != snapshot.identity || snapshot.text.length < lastLength) seen.clear()
        identity = snapshot.identity; lastLength = snapshot.text.length
    }
    fun blocked() = seen.toSet()
    fun record(ids: Set<String>) { seen.addAll(ids) }
    fun clear() { identity = null; seen.clear(); lastLength = 0 }
}
