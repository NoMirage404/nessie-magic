package org.inputweave.app.input

import android.os.Build
import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo

object EditorPrivacy {
    fun sensitiveType(type: Int): Boolean {
        val cls = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        return (cls == InputType.TYPE_CLASS_TEXT && variation in setOf(InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
    }
    fun readable(node: AccessibilityNodeInfo, excluded: Set<String>, allowed: Set<String>, ownPackage: String): Boolean {
        val pkg = node.packageName?.toString() ?: return false
        if (pkg == ownPackage || pkg in excluded || (allowed.isNotEmpty() && pkg !in allowed)) return false
        // All checks precede reading node.text.
        return node.isEditable && node.isFocused && node.isEnabled && node.isVisibleToUser && !node.isPassword &&
            !sensitiveType(node.inputType) && !(Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive)
    }
    fun privateEditor(info: EditorInfo) = sensitiveType(info.inputType) ||
        info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
}
