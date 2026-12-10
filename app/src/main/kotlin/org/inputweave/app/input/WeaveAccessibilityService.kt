package org.inputweave.app.input

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.InputMethod
import android.app.KeyguardManager
import android.content.*
import android.os.*
import android.text.Spanned
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.InputConnection
import android.widget.Toast
import androidx.annotation.RequiresApi
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.inputweave.app.WeaveApp
import org.inputweave.app.ui.FloatingToolbar
import org.inputweave.core.*
import java.lang.ref.WeakReference

/** Main-thread editor state, worker-thread transformations. No polling or foreground service. */
class WeaveAccessibilityService : AccessibilityService() {
    private val app get() = application as WeaveApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var task: Job? = null
    private var autoTrigger: Job? = null
    private var probe: Job? = null
    private var node: AccessibilityNodeInfo? = null
    private var snapshot: EditorSnapshot? = null
    private var generation = 0L
    private var revision = 0L
    private var composition = Composition.UNKNOWN
    private var compositionPackage: String? = null
    private var privateInput = false
    private var selectionCallbackAt = 0L
    private var textChangedAt = 0L
    private var lastApiAt = -100_000L
    private val requestMutex = Mutex()
    private var activeKey: String? = null
    private var lastAutoKey: String? = null
    private var toolbar: FloatingToolbar? = null
    private var hiddenGeneration: Long? = null
    private val repeat = RepeatGuard()
    private var pending: Pending? = null
    private var undo: Undo? = null
    private var suppressAutoText: String? = null
    private data class Pending(val expected: EditorSnapshot, val output: String, val ids: Set<String>, val at: Long, val restoring: Boolean)
    private data class Undo(val identity: EditorIdentity, val original: String, val previous: String, val output: String, val at: Long)
    private val screenOff = object : BroadcastReceiver() { override fun onReceive(context: Context?, intent: Intent?) { clearEditor(); app.releaseLocal() } }

    override fun onServiceConnected() {
        ServiceBridge.reference = WeakReference(this)
        if (Build.VERSION.SDK_INT >= 33) serviceInfo = serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_INPUT_METHOD_EDITOR }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), RECEIVER_NOT_EXPORTED)
        else registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }
    @RequiresApi(33) override fun onCreateInputMethod(): InputMethod = CompositionInputMethod(this, this)

    fun onEditorStarted(packageName: String?, sensitive: Boolean) {
        compositionPackage = packageName; privateInput = sensitive; composition = Composition.UNKNOWN
        selectionCallbackAt = 0
        if (sensitive) clearEditor()
    }
    fun onEditorFinished() { compositionPackage = null; privateInput = false; composition = Composition.UNKNOWN; clearEditor() }
    fun onComposition(start: Int, end: Int, state: Composition) {
        selectionCallbackAt = SystemClock.uptimeMillis()
        composition = state
        if (state == Composition.COMPOSING) { task?.cancel(); autoTrigger?.cancel(); probe?.cancel(); toolbar?.clearOperation() }
        val current = capture() ?: return
        showToolbar()
        toolbar?.editorState(current.composition)
        if (current.identity.packageName == compositionPackage && current.selectionStart == minOf(start, end) && current.selectionEnd == maxOf(start, end)) {
            composition = state
            snapshot = current.copy(composition = state)
            toolbar?.editorState(state)
            if (state == Composition.COMMITTED) schedule()
        }
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if ((getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked) { clearEditor(); return }
        val type = event.eventType
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) toolbar?.reposition()
        if (type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            val pkg = event.packageName?.toString()
            if (pkg == snapshot?.identity?.packageName) { textChangedAt = SystemClock.uptimeMillis(); composition = Composition.UNKNOWN }
        }
        val hint = if (type == AccessibilityEvent.TYPE_VIEW_FOCUSED || type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED || type == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) event.source else null
        capture(hint) ?: return
        showToolbar()
        if (type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED || type == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) schedule()
    }
    private fun focused(hint: AccessibilityNodeInfo? = null): AccessibilityNodeInfo? {
        val applicationWindows = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val window = applicationWindows.firstOrNull { it.isFocused } ?: applicationWindows.singleOrNull { it.isActive }
        if (window == null) { hint?.let(::recycle); return null }
        val root = window.root
        val pkg = root?.packageName?.toString()
        val found = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        root?.let(::recycle)
        fun matches(n: AccessibilityNodeInfo?) = n != null && n.windowId == window.id &&
            (pkg == null || n.packageName?.toString() == pkg) && n.isFocused && n.isEditable && n.isVisibleToUser
        // Some virtual/custom editors do not implement findFocus. Use their focused event node,
        // or refresh the exact retained node in the same focused application window. Never scan.
        val result = when {
            matches(found) -> found
            matches(hint) -> hint
            else -> node?.let { old ->
                @Suppress("DEPRECATION") val refreshed = AccessibilityNodeInfo.obtain(old)
                if (refreshed.refresh() && matches(refreshed)) refreshed else { recycle(refreshed); null }
            }
        }
        if (found !== result) found?.let(::recycle)
        if (hint !== result) hint?.let(::recycle)
        return result
    }
    private fun capture(hint: AccessibilityNodeInfo? = null): EditorSnapshot? {
        val fresh = focused(hint) ?: run { clearEditor(); return null }
        val settings = app.settings.user
        val info = if (Build.VERSION.SDK_INT >= 33) inputMethod?.currentInputEditorInfo else null
        if (!EditorPrivacy.readable(fresh, settings.excludedPackages, settings.allowedPackages, packageName) ||
            (privateInput && compositionPackage == fresh.packageName?.toString()) ||
            (info?.packageName == fresh.packageName?.toString() && info != null && EditorPrivacy.privateEditor(info))) {
            recycle(fresh); clearEditor(); return null
        }
        val same = node == fresh
        if (!same) {
            clearEditor(); generation++; revision = 0; node = fresh
            composition = Composition.UNKNOWN
        }
        val text = fresh.text?.toString().orEmpty()
        if (text.length > MAX_TEXT || !WriteGuard.validSelection(text, fresh.textSelectionStart, fresh.textSelectionEnd)) {
            if (same) recycle(fresh); clearEditor(); return null
        }
        val identity = EditorIdentity(fresh.packageName.toString(), fresh.windowId, "${fresh.viewIdResourceName}:${fresh.hashCode()}", generation)
        val old = snapshot
        val selStart = minOf(fresh.textSelectionStart, fresh.textSelectionEnd)
        val selEnd = maxOf(fresh.textSelectionStart, fresh.textSelectionEnd)
        val changed = old != null && (old.text != text || old.selectionStart != selStart || old.selectionEnd != selEnd)
        val echo = pending?.takeIf { it.expected.identity == identity && it.output == text && SystemClock.uptimeMillis() - it.at <= 2000 }
        if (changed) {
            revision++; task?.cancel(); autoTrigger?.cancel(); probe?.cancel(); toolbar?.clearOperation()
            if (old.text != text && echo == null) { pending = null; undo = null; suppressAutoText = null }
        }
        val state = if (Build.VERSION.SDK_INT >= 33 && compositionPackage == identity.packageName && selectionCallbackAt >= textChangedAt) composition else Composition.UNKNOWN
        val result = EditorSnapshot(identity, revision, text, selStart, selEnd, state, SystemClock.uptimeMillis())
        snapshot = result
        toolbar?.editorState(state)
        repeat.observe(result)
        if (echo != null) {
            repeat.record(echo.ids)
            suppressAutoText = text
            if (!echo.restoring) undo = Undo(identity, undo?.takeIf { it.identity == identity }?.original ?: echo.expected.text, echo.expected.text, text, SystemClock.uptimeMillis())
            else undo = null
            pending = null
        }
        if (same) recycle(fresh)
        return result
    }
    private fun schedule() {
        val expected = snapshot ?: return
        val settings = app.settings.user
        if ((!settings.autoRules && !settings.autoAi) || toolbar?.canAutoPreview() != true) return
        if (pending != null || expected.composition != Composition.COMMITTED || expected.text.isBlank() || expected.text == suppressAutoText) return
        autoTrigger?.cancel()
        autoTrigger = scope.launch {
            val selectedFlow = if (settings.autoAi) settings.selectedWorkflow?.let(app.resourcesStore::workflow) else null
            val trigger = selectedFlow?.triggerId?.let(app.resourcesStore::trigger)
                ?: TriggerConfig(id = "local-idle", name = "Idle", enabled = true, debounceMs = settings.debounceMs, conditions = listOf(TriggerCondition(TriggerKind.IDLE)))
            delay(maxOf(settings.debounceMs, trigger.debounceMs).coerceIn(300, 10_000))
            val current = capture() ?: return@launch
            if (!WriteGuard.canApply(expected, current) || toolbar?.canAutoPreview() != true || task?.isActive == true) return@launch
            if (!TriggerEngine().matches(trigger, TriggerEvent(current, idleMs = SystemClock.uptimeMillis() - textChangedAt))) return@launch
            process(if (settings.autoAi) Mode.WORKFLOW else Mode.RULES, manual = false)
        }
    }
    enum class Mode { RULES, AI, WORKFLOW }
    fun process(mode: Mode, manual: Boolean = true) {
        val expected = capture() ?: run { status("请先点一下要处理的输入框，再使用工具栏"); return }
        if (expected.composition == Composition.COMPOSING) { status("请先确认输入法候选词"); return }
        val style = if (mode == Mode.AI) app.activeStyle() else null
        val key = "${expected.identity}:${expected.revision}:$mode:${style?.id}:${app.settings.user.selectedProfile}:${app.settings.user.selectedWorkflow}"
        if (!manual && key == lastAutoKey) return
        if (key == activeKey && task?.isActive == true) return
        if (!manual) lastAutoKey = key
        if (manual) autoTrigger?.cancel()
        task?.cancel()
        activeKey = key
        val operation = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val verified = verifyConnection(expected)
                ensureActive()
                if (!ApplyPolicy.mayProcess(verified, manual)) { rejectConnection(verified); return@launch }
                if (!WriteGuard.canApply(expected, capture(), allowUnknown = manual)) { status("输入已变化，已取消处理"); return@launch }
                val selected = expected.selectionEnd > expected.selectionStart
                val start = if (selected) expected.selectionStart else 0
                val end = if (selected) expected.selectionEnd else expected.text.length
                val context = TextContext(expected.text.substring(start, end), if (selected) 0 else expected.selectionStart, if (selected) end - start else expected.selectionEnd)
                val suppressed = repeat.blocked()
                val result = withContext(Dispatchers.Default) {
                    when (mode) {
                        Mode.RULES -> applyRules(context, suppressed)
                        Mode.AI -> TransformResult(complete(requireNotNull(style) { "请先选择 AI 风格" }, context.text))
                        Mode.WORKFLOW -> {
                            val workflow = app.settings.user.selectedWorkflow?.let(app.resourcesStore::workflow)
                                ?: error("请在设置中选择工作流")
                            app.resourcesStore.checkWorkflow(workflow.id)
                            DebugMetrics.workflow = workflow.name
                            if (!manual && !app.settings.user.autoAi && workflow.steps.any { it.enabled && it.type == StepType.AI }) error("未启用自动在线处理")
                            WorkflowEngine(app.resourcesStore) { style, text -> complete(style, text) }.execute(workflow, context, suppressed)
                        }
                    }
                }
                val output = expected.text.replaceRange(start, end, result.text)
                require(output.length <= MAX_TEXT)
                if (!WriteGuard.canApply(expected, capture(), allowUnknown = manual)) { DebugMetrics.discarded.incrementAndGet(); status("输入已变化，结果已丢弃"); return@launch }
                if (output == expected.text) { status("没有需要修改的内容"); return@launch }
                present(expected, output, result.changedRules, manual, aiStyle = style?.name)
            } catch (_: TimeoutCancellationException) { ensureActive(); status("处理超时，请重试") }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (e: Exception) { ensureActive(); status(e.message?.take(140) ?: "处理失败") }
            finally {
                if (task === coroutineContext[Job]) {
                    activeKey = null
                    DebugMetrics.workflow = "—"
                }
            }
        }
        task = operation
        toolbar?.processing(mode != Mode.RULES)
        operation.start()
    }
    private fun applyRules(context: TextContext, suppressed: Set<String>): TransformResult {
        val begin = System.nanoTime()
        var current = context; val changed = mutableSetOf<String>()
        app.resourcesStore.all().filterIsInstance<Resource.Rules>().filter { it.id in app.settings.user.activeRulePacks }.forEach {
            val result = requireNotNull(app.resourcesStore.ruleEngine(it.id)).process(current, suppressed); changed += result.changedRules; current = current.withText(result.text)
        }
        DebugMetrics.ruleMicros.set((System.nanoTime() - begin) / 1000)
        return TransformResult(current.text, changed)
    }
    private suspend fun complete(style: StyleCard, text: String): String {
        val profile = requireNotNull(app.settings.profileFor(style.id)) { "请先配置并选择模型" }
        if (profile.protocol != "local") requestMutex.withLock {
            val wait = 3000 - (SystemClock.elapsedRealtime() - lastApiAt)
            if (wait > 0) delay(wait)
            lastApiAt = SystemClock.elapsedRealtime()
        }
        return app.complete(style, text)
    }
    private suspend fun verifyConnection(expected: EditorSnapshot): ConnectionVerdict {
        val current = capture()
        if (!WriteGuard.canApply(expected, current, allowUnknown = true)) return if (current?.composition == Composition.COMPOSING) ConnectionVerdict.COMPOSING else ConnectionVerdict.MISMATCH
        if (Build.VERSION.SDK_INT < 33) return ConnectionVerdict.UNAVAILABLE
        val method = inputMethod ?: return ConnectionVerdict.UNAVAILABLE
        val info = method.currentInputEditorInfo ?: return ConnectionVerdict.UNAVAILABLE
        if (EditorPrivacy.privateEditor(info)) return ConnectionVerdict.PRIVATE
        if (info.packageName.isNullOrEmpty()) return ConnectionVerdict.UNAVAILABLE
        if (info.packageName != expected.identity.packageName) return ConnectionVerdict.MISMATCH
        val connection = method.currentInputConnection ?: return ConnectionVerdict.UNAVAILABLE
        val surrounding = withContext(Dispatchers.IO) { connection.getSurroundingText(MAX_TEXT, MAX_TEXT, InputConnection.GET_TEXT_WITH_STYLES) } ?: return ConnectionVerdict.UNAVAILABLE
        val spanned = surrounding.text as? Spanned
        if (spanned != null && spanned.getSpans(0, spanned.length, Any::class.java).any { spanned.getSpanFlags(it) and Spanned.SPAN_COMPOSING != 0 }) return ConnectionVerdict.COMPOSING
        val offset = surrounding.offset
        if (offset < 0) return ConnectionVerdict.UNAVAILABLE
        if (offset + surrounding.text.length > expected.text.length) return ConnectionVerdict.MISMATCH
        val matches = expected.text.regionMatches(offset, surrounding.text.toString(), 0, surrounding.text.length) &&
            offset + minOf(surrounding.selectionStart, surrounding.selectionEnd) == expected.selectionStart && offset + maxOf(surrounding.selectionStart, surrounding.selectionEnd) == expected.selectionEnd
        return if (matches) ConnectionVerdict.VERIFIED else ConnectionVerdict.MISMATCH
    }
    private suspend fun present(expected: EditorSnapshot, output: String, ids: Set<String>, manual: Boolean, restoring: Boolean = false, aiStyle: String? = null) {
        val current = capture()
        if (!WriteGuard.canApply(expected, current, allowUnknown = manual)) { status("输入已变化，结果已丢弃"); return }
        val verdict = verifyConnection(expected)
        currentCoroutineContext().ensureActive()
        if (!ApplyPolicy.mayProcess(verdict, manual)) { rejectConnection(verdict); return }
        toolbar?.preview(output, needsCompositionConfirmation = current?.composition != Composition.COMMITTED, aiStyle = aiStyle) {
            task?.cancel()
            task = scope.launch {
                val ready = verifyConnection(expected)
                ensureActive()
                if (ApplyPolicy.mayProcess(ready, manual = true)) apply(expected, output, ids, restoring)
                else rejectConnection(ready)
            }
        }
    }
    private fun rejectConnection(verdict: ConnectionVerdict) {
        when (verdict) {
            ConnectionVerdict.PRIVATE -> { clearEditor(); status("这个输入框不允许处理") }
            ConnectionVerdict.COMPOSING -> status("请先确认输入法候选词")
            ConnectionVerdict.MISMATCH -> status("应用返回的文字或光标不一致，请点一下输入框后重试")
            else -> status("此应用需要先预览确认")
        }
    }
    private fun apply(expected: EditorSnapshot, output: String, ids: Set<String>, restoring: Boolean) {
        val current = capture()
        if (!WriteGuard.canApply(expected, current, allowUnknown = true) || pending != null) { status("输入框已变化，未写入"); return }
        if (output == expected.text) return
        val target = node ?: return
        if (!target.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }) { status("此编辑器不支持安全回填"); return }
        val begin = System.nanoTime()
        pending = Pending(expected, output, ids, SystemClock.uptimeMillis(), restoring)
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, output) }
        if (!target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) { pending = null; status("应用拒绝回填"); return }
        // ACTION_SET_TEXT targets this exact node. Do not emulate typing, paste, Enter or Send.
        val patch = WriteGuard.diff(expected.text, output)
        val position = if (patch.start == expected.selectionStart && patch.end == expected.selectionEnd) patch.start + patch.replacement.length
            else WriteGuard.cursorAfter(expected.selectionEnd, patch).coerceIn(0, output.length)
        target.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, position)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, position)
        })
        DebugMetrics.writeMicros.set((System.nanoTime() - begin) / 1000)
        status("已回填，点小水怪可撤销")
        // A single bounded verification, not a polling loop. No retry on mismatch.
        probe?.cancel(); probe = scope.launch { delay(180); capture(); if (pending != null) { pending = null; status("未收到一致回填确认；请检查编辑器") } else status("就绪") }
    }
    fun undo(restoreOriginal: Boolean = false) {
        val current = capture() ?: return
        val record = undo ?: run { status("没有可撤销的操作"); return }
        if (current.identity != record.identity || current.text != record.output || SystemClock.uptimeMillis() - record.at > 90_000) { undo = null; status("文本已变化，撤销已失效"); return }
        val output = if (restoreOriginal) record.original else record.previous
        task?.cancel(); task = scope.launch { present(current, output, emptySet(), manual = true, restoring = true) }
    }
    fun insert(text: String) {
        if (text.isEmpty() || text.length > MAX_TEXT) return
        val expected = capture() ?: run { status("请先点一下要插入的输入框"); return }
        if (expected.composition == Composition.COMPOSING) { status("请先确认输入法候选词"); return }
        val output = expected.text.replaceRange(expected.selectionStart, expected.selectionEnd, text)
        if (output.length > MAX_TEXT) { status("插入后文字过长"); return }
        task?.cancel(); task = scope.launch { present(expected, output, emptySet(), manual = true) }
    }
    fun styleChoices(): List<Pair<String, String>> = app.stylesInOrder().map { it.id to it.value.name }
    fun selectedStyleId() = app.activeStyle()?.id
    fun selectedStyleName(): String = app.activeStyle()?.name ?: "未选择风格"
    fun selectStyle(id: String) { if (app.resourcesStore.style(id) != null) { task?.cancel(); autoTrigger?.cancel(); toolbar?.clearOperation(); app.settings.user = app.settings.user.copy(selectedStyle = id) } }
    fun quickPhrases(): List<QuickPhrase> = app.settings.user.quickPhrases.take(100)
    fun openSettings(page: String = "首页") { startActivity(Intent(this, org.inputweave.app.ui.MainActivity::class.java).putExtra("page", page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    fun cycleStyle(): String {
        val styles = app.stylesInOrder()
        if (styles.isEmpty()) return "无风格"
        val index = styles.indexOfFirst { it.id == app.settings.user.selectedStyle }
        val next = styles[(index + 1) % styles.size].value
        app.settings.user = app.settings.user.copy(selectedStyle = next.id)
        return next.name
    }
    fun hideToolbar() { cancelTask(); hiddenGeneration = generation; toolbar?.destroy(); toolbar = null }
    fun cancelTask() { task?.cancel(); autoTrigger?.cancel(); toolbar?.clearOperation() }
    fun refreshSettings() { clearEditor() }
    private fun showToolbar() {
        if (!app.settings.user.overlay || hiddenGeneration == generation || snapshot == null) return
        if (toolbar == null) toolbar = FloatingToolbar(this).also { it.show() }
    }
    private fun status(value: String) { toolbar?.status(value) ?: Toast.makeText(this, value, Toast.LENGTH_SHORT).show() }
    private fun clearEditor() {
        task?.cancel(); autoTrigger?.cancel(); probe?.cancel(); task = null; autoTrigger = null; probe = null
        snapshot = null; pending = null; undo = null; suppressAutoText = null; activeKey = null; lastAutoKey = null; repeat.clear()
        node?.let(::recycle); node = null
        toolbar?.destroy(); toolbar = null
    }
    @Suppress("DEPRECATION") private fun recycle(n: AccessibilityNodeInfo) { if (Build.VERSION.SDK_INT < 33) n.recycle() }
    override fun onInterrupt() { clearEditor() }
    override fun onDestroy() {
        clearEditor(); scope.cancel(); runCatching { unregisterReceiver(screenOff) }; ServiceBridge.reference = null; super.onDestroy()
    }
}
