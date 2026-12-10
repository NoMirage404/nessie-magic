package org.inputweave.app.input

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.InputMethod
import android.os.Build
import android.view.inputmethod.EditorInfo
import androidx.annotation.RequiresApi
import org.inputweave.core.Composition

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class CompositionInputMethod(service: AccessibilityService, private val owner: WeaveAccessibilityService) : InputMethod(service) {
    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        // Do not invoke editing operations in lifecycle callbacks.
        owner.onEditorStarted(attribute.packageName, EditorPrivacy.privateEditor(attribute))
    }
    override fun onFinishInput() {
        // Framework default clears composition. This tool must never clear the user's IME composition.
        owner.onEditorFinished()
    }
    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        owner.onComposition(newSelStart, newSelEnd,
            if (candidatesStart >= 0 && candidatesEnd >= candidatesStart) Composition.COMPOSING else Composition.COMMITTED)
    }
}
