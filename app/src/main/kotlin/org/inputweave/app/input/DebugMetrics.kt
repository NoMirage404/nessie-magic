package org.inputweave.app.input

import java.util.concurrent.atomic.AtomicLong

object DebugMetrics {
    val ruleMicros = AtomicLong(0)
    val writeMicros = AtomicLong(0)
    val requests = AtomicLong(0)
    val discarded = AtomicLong(0)
    @Volatile var workflow: String = "—"
    @Volatile var localModel: String = "未加载"
    // Deliberately no input, prompt, output, package history or API key fields.
}
