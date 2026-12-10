package org.inputweave.app.input

import java.lang.ref.WeakReference
import kotlinx.coroutines.flow.MutableStateFlow

object ServiceBridge {
    var reference: WeakReference<WeaveAccessibilityService>? = null
        set(value) { field = value; connected.value = value?.get() != null }
    val connected = MutableStateFlow(false)
    val service get() = reference?.get()
}
