package org.inputweave.app.ui

import android.content.Intent
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.InputType
import android.view.*
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.*
import org.inputweave.app.BuildConfig
import org.inputweave.app.R
import org.inputweave.app.WeaveApp
import org.inputweave.app.data.*
import org.inputweave.app.extension.LocalProviderClient
import org.inputweave.app.input.DebugMetrics
import org.inputweave.app.input.ServiceBridge
import org.inputweave.core.*
import java.util.UUID

class MainActivity : AppCompatActivity() {
    private val app get() = application as WeaveApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val palette by lazy { NessiePalette(this) }
    private val pages = listOf("首页", "本地", "AI", "流程", "更多")
    private lateinit var navigation: DropTabs
    private val localTabs by lazy {
        DropTabs(this, listOf("本地规则", "快捷短语"), palette) { navigate(if (it == 0) "规则" else "短语") }
    }
    private val aiTabs by lazy {
        DropTabs(this, listOf("AI 风格", "模型连接"), palette) { navigate(if (it == 0) "风格" else "模型") }
    }
    private lateinit var content: LinearLayout
    private val morePages = setOf("资源", "离线扩展", "隐私")
    private var tab = "首页"
    private var renderedTab: String? = null
    private var scroller: ScrollView? = null
    private var aiSection = "风格"
    private var localSection = "规则"
    private enum class SortList { STYLES, WORKFLOWS }
    private var sorting: SortList? = null
    private val backFromMore = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = navigate("更多")
    }
    private val forms by lazy { EditorForms(this, app, ::changed, ::launch) }
    private var exportData: List<Resource> = emptyList()
    private var exportZip = false
    private var statusJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, backFromMore)
        page(savedInstanceState?.getString("tab") ?: intent.getStringExtra("page") ?: "首页")
        aiSection = savedInstanceState?.getString("aiSection") ?: aiSection
        localSection = savedInstanceState?.getString("localSection") ?: localSection
        createLayout()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("tab", tab); outState.putString("aiSection", aiSection); outState.putString("localSection", localSection)
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); navigate(intent.getStringExtra("page") ?: "首页") }
    private fun page(value: String) {
        when (value) {
            "风格", "模型" -> { tab = "AI"; aiSection = value }
            "规则" -> { tab = "本地"; localSection = "规则" }
            "短语" -> { tab = "本地"; localSection = "短语" }
            "开始" -> tab = "首页"
            "首页", "本地", "AI", "流程", "更多", "资源", "离线扩展", "隐私" -> tab = value
        }
    }
    private fun navigate(value: String) { sorting = null; page(value); render(keepScroll = false) }
    override fun onResume() { super.onResume(); if (::content.isInitialized) render() }
    override fun onStart() {
        super.onStart()
        statusJob = scope.launch { ServiceBridge.connected.collect { if (tab == "首页" && ::content.isInitialized) render() } }
    }
    override fun onStop() { statusJob?.cancel(); statusJob = null; super.onStop() }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    private fun createLayout() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(palette.background) }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); insets
        }
        val title = TextView(this).apply {
            setText(R.string.app_name); textSize = 24f; setTextColor(palette.ink)
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_nessie, 0, 0, 0)
            compoundDrawablePadding = dp(8); gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(6))
        }
        root.addView(title)
        navigation = DropTabs(this, pages, palette) { navigate(pages[it]) }
        root.addView(navigation, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(12), 0, dp(12), dp(4)) })
        content = column().apply { setPadding(dp(20), dp(8), dp(20), dp(24)) }
        val scroll = ScrollView(this).apply { addView(content) }
        scroller = scroll
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }
    private fun render(keepScroll: Boolean = true) {
        val scroll = scroller ?: return
        val previousTab = renderedTab
        val sameTab = previousTab == tab
        val scrollY = if (keepScroll && sameTab) scroll.scrollY else 0
        renderedTab = tab
        backFromMore.isEnabled = tab in morePages
        navigation.mark(if (tab in morePages) pages.lastIndex else pages.indexOf(tab))
        // Keep the active segment attached so rapid taps can retarget its moving indicator.
        val keep = when {
            sameTab && tab == "本地" -> localTabs
            sameTab && tab == "AI" -> aiTabs
            else -> null
        }
        val firstToRemove = if (keep != null && content.getChildAt(0) === keep) 1 else 0
        content.removeViews(firstToRemove, content.childCount - firstToRemove)
        runCatching {
            when (tab) {
                "首页" -> home(); "本地" -> local(); "AI" -> ai(); "流程" -> workflows(); "更多" -> more()
                "资源" -> resources()
                "离线扩展" -> extensions()
                "隐私" -> privacy()
            }
        }.onFailure { label("本地数据读取失败：${it.message}"); label("未覆盖数据。请先备份应用私有数据或通过调试构建检查文件。") }
        scroll.scrollTo(0, scrollY)
        if (!sameTab && previousTab != null && scroll.isLaidOut) {
            scroll.animate().cancel()
            if (ValueAnimator.areAnimatorsEnabled()) {
                scroll.translationY = dp(6).toFloat()
                scroll.animate().translationY(0f).setInterpolator(DropTabs.motionEasing).setDuration(180).start()
            } else scroll.translationY = 0f
        }
    }
    private fun home() {
        label(getString(R.string.home_title), 22f)
        label(getString(R.string.home_version, BuildConfig.VERSION_NAME))
        if (app.settings.user.let { app.settings.loadError }) label("设置文件读取失败，已暂停外部输入处理。请重新保存应用范围和开关。")
        val service = ServiceBridge.service
        label(if (service != null) "无障碍服务已连接" else "无障碍服务未连接")
        if (service == null) {
            action("开启无障碍服务") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            label("若系统限制开启服务，请先在应用详情中选择「允许受限设置」。")
            action("打开应用详情") { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        }
        switch("显示悬浮工具栏", app.settings.user.overlay) {
            update { copy(overlay = it) }
            render()
        }
        if (service != null && app.settings.user.overlay) {
            action("恢复悬浮工具栏") {
                service.refreshSettings()
                toast("点一下要处理的输入框，即可重新显示工具栏")
            }
        }
        label(getString(R.string.home_guide))
    }
    private fun automaticDelay(auto: LinearLayout) {
        val delayLabel = TextView(this).apply { text = "停顿多久再处理：${app.settings.user.debounceMs / 1000.0} 秒" }; auto.addView(delayLabel)
        auto.addView(SeekBar(this).apply {
            progressTintList = ColorStateList.valueOf(palette.primary); thumbTintList = progressTintList
            max = 97; progress = ((app.settings.user.debounceMs - 300) / 100).toInt().coerceIn(0, 97)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) { delayLabel.text = "停顿多久再处理：${(300 + value * 100) / 1000.0} 秒" }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) { update { copy(debounceMs = (300 + bar.progress * 100).toLong()) } }
            })
        })
        auto.addView(TextView(this).apply { text = "自动处理仅用于能确认组词状态的输入框。组词状态未知时，请手动预览。" })
    }
    private fun fold(parent: LinearLayout, title: String, expanded: Boolean = false): LinearLayout {
        val group = column().apply { visibility = if (expanded) View.VISIBLE else View.GONE }
        parent.addView(button(title) {}.apply { bindExpansion(title, group) })
        parent.addView(group)
        return group
    }
    private fun local() {
        if (localTabs.parent == null) content.addView(localTabs)
        localTabs.mark(if (localSection == "规则") 0 else 1)
        if (localSection == "短语") phrases() else rules()
    }
    private fun phrases() {
        label("快捷短语", 21f); label("保存常用句子，从悬浮栏「插入」中选择即可。")
        action("添加快捷短语") { forms.phrase() }
        app.settings.user.quickPhrases.forEach { phrase ->
            val card = tile()
            label(phrase.name, 17f, card); label(phrase.text.take(120), parent = card)
            actionRow(card,
                button("修改") { forms.phrase(phrase) },
                button("删除") { confirm("删除短语", phrase.name, { update { copy(quickPhrases = quickPhrases.filterNot { it.id == phrase.id }) }; render() }) }
            )
        }
    }
    private fun ai() {
        if (aiTabs.parent == null) content.addView(aiTabs)
        aiTabs.mark(if (aiSection == "风格") 0 else 1)
        if (aiSection == "模型") models() else styles()
    }
    private fun more() {
        label("更多", 21f)
        content.addView(button("主题取色盘") {
            ThemeColorDialog(this) { color ->
                if (color != palette.seed) {
                    NessiePalette.saveSeed(this, color)
                    ServiceBridge.service?.refreshSettings()
                    recreate()
                }
            }.show()
        }.apply {
            icon = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(palette.seed); setStroke(dp(1), palette.outline)
            }
            iconTint = null; iconSize = dp(20)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
        })
        action("社区资源与批量导入 / 导出") { navigate("资源") }
        action("离线 AI 扩展") { navigate("离线扩展") }
        action("隐私、应用范围与兼容诊断") { navigate("隐私") }
        label("${getString(R.string.app_name)} · GPL-3.0-only")
    }
    private fun rules() {
        label("本地文字规则", 21f)
        actions("添加规则" to { addRule(null) }, "导入规则包" to { pickImport(IMPORT_RULES) })
        val auto = fold(content, "自动预览本地规则")
        auto.addView(themedSwitch().apply {
            text = "停止输入后预览本地规则结果"
            isChecked = app.settings.user.autoRules
            setOnCheckedChangeListener { _, checked -> update { copy(autoRules = checked) } }
        })
        if (app.settings.user.autoAi) label("已启用自动预览流程，优先使用流程里的步骤。", parent = auto)
        action("调整停顿时间与应用范围", auto) { navigate("流程") }
        app.resourcesStore.all().filterIsInstance<Resource.Rules>().forEach { r ->
            val card = tile().apply { tag = r.id }
            label(r.value.name, 18f, card)
            val enabled = r.id in app.settings.user.activeRulePacks
            card.addView(themedSwitch().apply { text = "启用这一组规则"; isChecked = enabled; setOnCheckedChangeListener { _, checked -> update { copy(activeRulePacks = if (checked) activeRulePacks + r.id else activeRulePacks - r.id) } } })
            val rulesBox = fold(card, "查看规则（${r.value.rules.size}）", expanded = enabled)
            r.value.rules.forEach { rule ->
                rulesBox.addView(TextView(this).apply { text = rule.name + if (rule.enabled) "" else "（已停用）"; textSize = 16f; setPadding(0, dp(10), 0, 0) })
                if (rule.pattern.isNotBlank()) rulesBox.addView(TextView(this).apply { text = "遇到「${rule.pattern.take(40)}」"; textSize = 13f })
                actionRow(rulesBox,
                    button("修改") { forms.rule(r.value, rule) },
                    button(if (rule.enabled) "停用" else "启用") {
                        val updated = r.value.rules.map { if (it.id == rule.id) it.copy(enabled = !it.enabled) else it }
                        app.resourcesStore.save(Resource.Rules(r.value.copy(rules = updated)))
                        changed()
                    },
                    button("删除") { confirm("删除规则", rule.name, { app.resourcesStore.save(Resource.Rules(r.value.copy(rules = r.value.rules.filterNot { it.id == rule.id }))); changed() }) }
                )
            }
            action("在这一组添加规则", rulesBox) { addRule(r.value) }
            val extra = fold(card, "测试、分享与高级编辑")
            extra.addView(button("测试这一组规则") { test(r) }); extra.addView(button("高级 JSON 编辑") { editResource(r) }); extra.addView(button("导出这一组") { beginExport(listOf(r), false) })
        }
        val manage = fold(content, "整理规则组")
        manage.addView(button("新建规则组") { forms.newPack() })
    }
    private fun addRule(pack: RulePack?) {
        val labels = listOf("关键词后加颜文字", "输入口令展开短语", "把指定文字替换掉", "自定义规则")
        select("添加规则", labels) { index ->
            val draft = when (index) {
                0 -> TextRule(id("rule"), "", pattern = "晚安", action = RuleAction.AFTER, value = " ( ˘ω˘ )")
                1 -> TextRule(id("rule"), "", match = MatchKind.COMMAND, pattern = "/gg", action = RuleAction.EXPAND, value = "谢谢，合作愉快！")
                2 -> TextRule(id("rule"), "", action = RuleAction.REPLACE)
                else -> null
            }
            forms.rule(pack, template = draft)
        }
    }
    private fun styles() {
        label("AI 风格", 21f)
        val styles = app.stylesInOrder()
        if (sorting != SortList.STYLES) {
            actions(
                "导入风格卡" to { pickImport(IMPORT_STYLE) },
                "新建风格" to { forms.style(StyleCard(id = id("style"), name = "", systemPrompt = "", useProfileGeneration = true)) }
            )
        }
        if (sortList(SortList.STYLES, styles)) return
        switch(getString(R.string.ai_keep_ending), app.settings.user.preserveTerminalPunctuation) { update { copy(preserveTerminalPunctuation = it) } }
        label(getString(R.string.ai_keep_ending_help))
        val activeStyleId = app.activeStyle()?.id
        styles.sortedByDescending { it.id == activeStyleId }.forEach { r ->
            val style = r.value
            val current = activeStyleId == style.id
            val card = tile(current).apply { tag = r.id }
            label("${style.icon} ${style.name}".trim(), 18f, card)
            if (style.description.isNotBlank()) label(style.description, parent = card)
            actionRow(card,
                button(if (current) "正在使用" else "使用") { update { copy(selectedStyle = style.id) }; render() }.apply { isEnabled = !current },
                button("修改") { forms.style(style) },
                button("测试") {
                    if (app.settings.profileFor(style.id) == null) {
                        confirm("连接模型后测试", "为这个风格配置模型连接后，就可以用示例文字试用。", { navigate("模型") })
                    } else test(r)
                }
            )
            val extra = fold(card, "复制、分享与高级编辑")
            extra.addView(button("复制为新风格") { forms.style(style.copy(id = id("style"), name = style.name + " 副本")) })
            extra.addView(button("导出风格") { beginExport(listOf(r), false) }); extra.addView(button("高级 JSON 编辑") { editResource(r) })
        }
    }
    private fun styleEditor(style: StyleCard) { forms.style(style) }
    private fun models() {
        label("连接 AI 模型", 21f); label("填服务提供的 API 地址、密钥和模型即可。参数可先用默认值。")
        action(if (app.settings.profiles.isEmpty()) "连接我的第一个模型" else "添加连接") { forms.profile(null) }
        app.settings.profiles.forEach { p ->
            val card = tile(app.settings.user.selectedProfile == p.id)
            val modelName = if (p.protocol == "local") app.modelFiles.list().firstOrNull { it.id == p.model }?.name ?: p.model else p.model
            label("${p.name}${if (app.settings.user.selectedProfile == p.id) " · 默认" else ""}", 18f, card); label(modelName, parent = card)
            action("编辑 / 测试连接", card) { forms.profile(p) }
            if (app.settings.user.selectedProfile != p.id) action("设为默认连接", card) { update { copy(selectedProfile = p.id) }; render() }
            action("删除连接", card) { confirm("删除连接", "同时删除本机保存的密钥：${p.name}", {
                app.settings.profiles = app.settings.profiles.filterNot { it.id == p.id }; app.settings.secrets.remove(p.id)
                update { copy(selectedProfile = selectedProfile?.takeUnless { it == p.id }, styleBindings = styleBindings.filterValues { it != p.id }) }; render()
            }) }
        }
    }
    private fun profileEditor(existing: ModelProfile?) { forms.profile(existing) }
    private fun workflows() {
        label("处理流程", 21f); label("按顺序组合 AI 和本地规则。长按步骤可拖动排序。")
        val workflows = app.workflowsInOrder()
        if (sortList(SortList.WORKFLOWS, workflows)) return
        actions("新建流程" to ::newWorkflow, "导入流程" to { pickImport(IMPORT_FLOW) })
        val settings = app.settings.user
        val selected = workflows.firstOrNull { it.id == settings.selectedWorkflow }
        switch("自动预览当前流程", settings.autoAi) { enabled ->
            if (!enabled) update { copy(autoAi = false) }
            else if (selected == null) { toast("请先选择一个流程"); render() }
            else confirm("启用自动预览流程", "满足触发条件时会生成预览。流程中的 AI 可能向你配置的服务发送文字。请先核对应用范围。",
                { update { copy(autoAi = true) } }, { render() })
        }
        label(selected?.value?.let { "当前流程：${it.name}" } ?: "选择一个流程后可启用自动预览。")
        val automation = fold(content, "应用范围与停顿时间")
        appScope(automation)
        automaticDelay(automation)
        workflows.forEach { resource ->
            val f = resource.value
            val current = app.settings.user.selectedWorkflow == f.id
            val card = tile(current).apply { tag = f.id }
            label(f.name, 18f, card)
            card.addView(button(if (current) "正在使用这个流程" else "使用这个流程") { update { copy(selectedWorkflow = f.id) }; render() }.apply { isEnabled = !current })
            workflowTrigger(f, card)
            action("修改名称", card) { val box = column(); val name = field(box, "流程名称", f.name); dialog("修改名称", box, "保存") { attempt { saveFlow(f.copy(name = name.text.toString().ifBlank { f.name })) } } }
            f.steps.forEachIndexed { index, step ->
                val row = column()
                val stepName = if (step.type == StepType.AI) app.resourcesStore.style(step.resourceId)?.name else app.resourcesStore.rules(step.resourceId)?.name
                row.addView(TextView(this).apply { text = "第 ${index + 1} 步 · ${stepName ?: "缺少资源（${step.resourceId}）"}"; contentDescription = "$text，长按拖动排序"; textSize = 16f; setPadding(0, dp(12), 0, dp(6)) })
                if (stepName == null) {
                    action("替换此步骤的资源", row) {
                        val available = app.resourcesStore.all().filter { if (step.type == StepType.AI) it is Resource.Style else it is Resource.Rules }
                        select("选择替代资源", available.map(::resourceName)) { choice ->
                            val replacement = available[choice].id
                            saveFlow(f.copy(
                                steps = f.steps.map { if (it.resourceId == step.resourceId) it.copy(resourceId = replacement) else it },
                                dependencies = f.dependencies.map { if (it == step.resourceId) replacement else it }.distinct()
                            ))
                        }
                    }
                }
                row.setOnLongClickListener { it.startDragAndDrop(android.content.ClipData.newPlainText("${f.id}:$index", "$index"), View.DragShadowBuilder(it), "${f.id}:$index", 0); true }
                row.setOnDragListener { _, event ->
                    when (event.action) {
                        DragEvent.ACTION_DRAG_STARTED -> (event.localState as? String)?.startsWith("${f.id}:") == true
                        DragEvent.ACTION_DROP -> { val from = (event.localState as String).substringAfterLast(':').toInt(); moveStep(f, from, index); true }
                        else -> true
                    }
                }
                val controls = buildList {
                    add(button(if (step.enabled) "禁用" else "启用") {
                        val steps = f.steps.mapIndexed { i, value -> if (i == index) value.copy(enabled = !value.enabled) else value }
                        saveFlow(f.copy(steps = steps))
                    })
                    add(button("上移") { moveStep(f, index, index - 1) })
                    add(button("下移") { moveStep(f, index, index + 1) })
                    if (f.steps.size > 1) add(button("移除") { saveFlow(f.copy(steps = f.steps.filterIndexed { i, _ -> i != index })) })
                }
                actionRow(row, *controls.toTypedArray())
                card.addView(row)
            }
            action("添加模块", card) {
                val available = app.resourcesStore.all().filter { it is Resource.Style || it is Resource.Rules }
                select("选择处理步骤", available.map(::resourceName)) { index ->
                    val r = available[index]; saveFlow(f.copy(steps = f.steps + WorkflowStep(if (r is Resource.Style) StepType.AI else StepType.RULE, r.id)))
                }
            }
            val extra = fold(card, "测试、分享与高级编辑")
            extra.addView(button("测试流程") { test(resource) }); extra.addView(button("导出流程") { beginExport(listOf(resource), false) }); extra.addView(button("高级 JSON 编辑") { editResource(resource) })
        }
    }
    private fun newWorkflow() {
        val box = column()
        val name = field(box, "流程名称", "我的流程")
        dialog("新建流程", box, "创建") {
            attempt {
                val flow = Workflow(id = id("flow"), name = name.text.toString().ifBlank { "我的流程" }, steps = listOf(WorkflowStep(StepType.RULE, "starter")))
                app.resourcesStore.save(Resource.Flow(flow))
                update { copy(selectedWorkflow = flow.id) }
                changed()
            }
        }
    }
    private fun workflowTrigger(flow: Workflow, card: LinearLayout) {
        val trigger = flow.triggerId?.let(app.resourcesStore::trigger)
        val state = when {
            trigger == null -> "停止输入后（默认）"
            trigger.enabled -> trigger.name
            else -> "${trigger.name}（已停用）"
        }
        action("触发方式：$state", card) {
            val options = buildList<Pair<String, () -> Unit>> {
                add("选择已保存的触发条件" to {
                    val saved = app.resourcesStore.all().filterIsInstance<Resource.Trigger>()
                    select("选择触发条件", listOf("停止输入后（默认）") + saved.map { it.value.name }) { index ->
                        saveFlow(flow.copy(triggerId = saved.getOrNull(index - 1)?.id))
                    }
                })
                add("新建并用于此流程" to {
                    val draft = TriggerConfig(id = id("trigger"), name = "", enabled = true, conditions = listOf(TriggerCondition(TriggerKind.IDLE)))
                    forms.trigger(draft) { created ->
                        app.resourcesStore.install(listOf(Resource.Trigger(created), Resource.Flow(flow.copy(triggerId = created.id))))
                    }
                })
                if (trigger != null) add("编辑此触发条件" to { forms.trigger(trigger) })
            }
            select("设置流程触发条件", options.map { it.first }) { index ->
                options[index].second()
            }
        }
    }
    private fun sortList(section: SortList, items: List<Resource>): Boolean {
        if (sorting != section) {
            if (items.size > 1) action("自定义排序") { sorting = section; render(keepScroll = false) }
            return false
        }
        action("完成排序") { sorting = null; render(keepScroll = false) }
        label("长按卡片拖动，也可使用上移和下移。调整会立即保存。")
        fun move(from: Int, to: Int) {
            if (to !in items.indices || from == to || sorting != section) return
            val order = items.map { it.id }.toMutableList()
            order.add(to, order.removeAt(from))
            update { when (section) { SortList.STYLES -> copy(styleOrder = order); SortList.WORKFLOWS -> copy(workflowOrder = order) } }
            render()
        }
        items.forEachIndexed { index, resource ->
            val card = tile()
            val name = resourceName(resource)
            val title = label(name, 17f, card)
            val root = card.parent as MaterialCardView
            fun drag(): Boolean = root.startDragAndDrop(null, View.DragShadowBuilder(root), index, 0)
            title.contentDescription = "$name，长按拖动排序"
            title.setOnLongClickListener { drag() }
            root.setOnLongClickListener { drag() }
            root.setOnDragListener { _, event ->
                val from = event.localState as? Int ?: return@setOnDragListener false
                when (event.action) {
                    DragEvent.ACTION_DRAG_ENTERED -> root.strokeWidth = dp(2)
                    DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> root.strokeWidth = 0
                    DragEvent.ACTION_DROP -> root.post { move(from, index) }
                }
                true
            }
            actionRow(card,
                button("上移") { move(index, index - 1) }.apply { isEnabled = index > 0; contentDescription = "上移 $name" },
                button("下移") { move(index, index + 1) }.apply { isEnabled = index < items.lastIndex; contentDescription = "下移 $name" }
            )
        }
        return true
    }
    private fun moveStep(f: Workflow, from: Int, to: Int) { if (to in f.steps.indices) { val list = f.steps.toMutableList(); list.add(to, list.removeAt(from)); saveFlow(f.copy(steps = list)) } }
    private fun saveFlow(f: Workflow) { attempt { app.resourcesStore.save(Resource.Flow(f)); changed() } }
    private fun resources() {
        label("本机资源与社区仓库", 21f); label("只接受版本化 JSON；拒绝可执行代码、密钥和请求地址字段。导入先预览，原子保存。GitHub raw 地址可以作为自定义仓库索引。")
        action("导入 JSON 或 .pack.zip") { pickImport(IMPORT) }
        action("导出全部社区资源（无模型配置和密钥）") { beginExport(app.resourcesStore.all(), true) }
        val repos = getSharedPreferences("repositories", MODE_PRIVATE)
        val url = field(content, "仓库索引 HTTPS URL", repos.getString("last", "").orEmpty())
        action("读取仓库（主动联网）") {
            val endpoint = url.text.toString().trim(); repos.edit().putString("last", endpoint).apply()
            launch { val client = CommunityClient(); val catalog = client.catalog(endpoint)
                select(catalog.name, catalog.entries.map { "${it.name} ${it.version}" }) { index -> launch {
                    val entry = catalog.entries[index]; val bytes = client.download(entry)
                    reviewImport(app.resourcesStore.readImport(bytes.inputStream(), entry.zip))
                } }
            }
        }
        app.resourcesStore.all().forEach { r ->
            label(resourceName(r), 17f)
            when (r) {
                is Resource.Style -> action("修改风格") { forms.style(r.value) }
                is Resource.Trigger -> action("修改触发条件") { forms.trigger(r.value) }
                is Resource.Rules -> action("管理本地规则") { navigate("本地") }
                is Resource.Flow -> action("管理流程") { navigate("流程") }
            }
            exportButton(r)
            val advanced = fold(content, "高级数据编辑")
            advanced.addView(button("编辑 JSON") { editResource(r) })
            action("删除本机修改 / 恢复内置版本") { confirm("移除此资源", "被工作流依赖的资源将拒绝删除；内置资源会恢复内置版本。", { attempt { app.resourcesStore.delete(r.id); changed() } }) }
        }
    }
    private fun extensions() {
        label("离线 AI 扩展", 21f)
        label("本版提供接入接口。实际推理需要兼容的独立扩展，项目暂缓提供推理扩展。模型文件由你自行获取并从设备导入。离线失败时，可自行选择在线连接后重试。")
        val approved = app.approvedLocalComponents()
        action("查找已安装的扩展") {
            attempt {
                val components = LocalProviderClient.discover(this)
                if (components.isEmpty()) info("未安装扩展", "安装兼容的独立扩展 APK 后重新发现。")
                else select("选择扩展", components.map { it.flattenToString() }) { i -> attempt {
                    val c = components[i]; val pin = LocalProviderClient.certificate(this, c)
                    confirm("批准本机扩展", "${c.flattenToString()}\nSHA-256:\n$pin\n\n扩展是独立安装的可执行程序。批准后可接收你主动提交的输入文本及所选模型文件的临时只读权限。社区 JSON 无法授予此权限。", {
                        app.settings.approveExtension(c.flattenToString(), pin)
                        render()
                        info("已批准", "从设备导入兼容模型，然后在「AI → 模型连接」选择离线扩展和模型。")
                    })
                } }
            }
        }
        if (approved.isNotEmpty()) {
            action("取消任务并断开扩展") { ServiceBridge.service?.cancelTask(); app.releaseLocal(); toast("已请求卸载并断开") }
            action("撤销扩展批准") {
                select("撤销", approved.map { it.flattenToString() }) { i ->
                    app.releaseLocal(); app.settings.revokeExtension(approved[i].flattenToString()); render(); toast("批准已撤销")
                }
            }
            action("导入本地模型文件") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), MODEL) }
        }
        app.modelFiles.list().forEach { m ->
            val card = tile()
            label("${m.name}\n${m.bytes} 字节", 16f, card)
            action("移除此模型引用", card) { app.releaseLocal(); app.modelFiles.remove(m.id); render() }
        }
    }
    private fun privacy() {
        label("本地优先，隐私优先", 21f)
        label("无账号、广告、遥测、统计 SDK、官方中转服务器或自动上传。不保存输入历史。密码、安全输入框、锁屏及排除应用不处理。API Key 使用 Android Keystore AES-GCM 加密；配置和资源导出不包含密钥。\n\n除明确启用的在线 AI 和主动读取社区仓库外，无后台联网。离线失败绝不自动改用网络。系统无障碍能力不保证所有编辑器支持，安全检查失败会拒绝写入。")
        appScope(content)
        val advanced = fold(content, "手动填写包名（高级）")
        val excluded = field(advanced, "排除应用包名（每行一个）", app.settings.user.excludedPackages.joinToString("\n"), multiline = true)
        val allowed = field(advanced, "允许应用包名（空表示不限）", app.settings.user.allowedPackages.joinToString("\n"), multiline = true)
        advanced.addView(button("保存应用范围") { update { copy(excludedPackages = packages(excluded.text.toString()), allowedPackages = packages(allowed.text.toString())) }; toast("已保存") })
        switch("本地开发者指标（默认关闭，不记录原文）", app.settings.user.developerPanel) { update { copy(developerPanel = it) }; render() }
        if (app.settings.user.developerPanel) {
            val mem = Debug.MemoryInfo(); Debug.getMemoryInfo(mem)
            label("此刻进程 PSS：${mem.totalPss} KiB（包含当前设置界面）\n进程累计 CPU 时间：${Process.getElapsedCpuTime()} ms\n最近规则：${DebugMetrics.ruleMicros.get()} μs\n最近回填请求：${DebugMetrics.writeMicros.get()} μs（不代表编辑器完成时间）\nAPI 请求：${DebugMetrics.requests.get()}\n过期结果丢弃：${DebugMetrics.discarded.get()}\n活跃工作流：${DebugMetrics.workflow}\n本地模型：${DebugMetrics.localModel}")
            action("手动刷新指标") { render() }
        }
        label("性能与兼容性数据以实测为准；72 小时稳定性、8 小时待机耗电、不同品牌/输入法适配尚需真机验证。许可证 GPL-3.0-only。")
    }
    private fun appScope(parent: LinearLayout) {
        val settings = app.settings.user
        val allowed = if (settings.allowedPackages.isEmpty()) "不限" else "已选 ${settings.allowedPackages.size} 个"
        action("选择允许使用的应用（$allowed）", parent) { chooseApps(true) }
        action("选择不处理的应用（已选 ${settings.excludedPackages.size} 个）", parent) { chooseApps(false) }
    }
    private fun resourceName(r: Resource): String = when (r) {
        is Resource.Style -> "AI · ${r.value.name}"
        is Resource.Rules -> "本地 · ${r.value.name}"
        is Resource.Trigger -> "触发 · ${r.value.name}"
        is Resource.Flow -> "流程 · ${r.value.name}"
    }
    @Suppress("DEPRECATION") private fun chooseApps(allow: Boolean) {
        val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != packageName }.distinctBy { it.activityInfo.packageName }
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }.sortedBy { it.second }
        if (apps.isEmpty()) { info("暂时没有可选应用", "可在高级选项中手动填写包名。"); return }
        val selected = (if (allow) app.settings.user.allowedPackages else app.settings.user.excludedPackages).toMutableSet()
        palette.dialog(this).setTitle(if (allow) "只允许选中的应用（选空不限）" else "不处理这些应用")
            .setMultiChoiceItems(apps.map { it.second }.toTypedArray(), apps.map { it.first in selected }.toBooleanArray()) { _, index, checked -> if (checked) selected.add(apps[index].first) else selected.remove(apps[index].first) }
            .setNegativeButton("取消", null).setPositiveButton("保存") { _, _ -> update { if (allow) copy(allowedPackages = selected.toSet()) else copy(excludedPackages = selected.toSet()) }; render() }.show()
    }
    private fun editResource(resource: Resource) {
        val box = column(); val text = field(box, "版本化 JSON", ResourceCodec.encode(resource), multiline = true)
        dialog("编辑声明式资源", box, "校验并保存") { attempt { app.resourcesStore.save(ResourceCodec.decode(text.text.toString())); changed() } }
    }
    private fun test(resource: Resource) {
        val box = column(); val text = field(box, "测试文本（只在内存中）", multiline = true)
        dialog("测试 ${resource.id}", box, "运行") { launch {
            suspend fun ai(style: StyleCard, input: String): String {
                return app.complete(style, input)
            }
            val input = text.text.toString()
            val result = withContext(Dispatchers.Default) { when (resource) {
                is Resource.Rules -> RuleEngine(resource.value).process(TextContext(input)).text
                is Resource.Style -> ai(resource.value, input)
                is Resource.Flow -> {
                    app.resourcesStore.checkWorkflow(resource.id)
                    WorkflowEngine(app.resourcesStore, ::ai).execute(resource.value, TextContext(input)).text
                }
                is Resource.Trigger -> "触发器测试请在支持组词回调的编辑器中运行；不模拟提交状态。"
            } }
            info("测试结果（未写入其他应用）", result)
        }; true }
    }
    private fun pickImport(request: Int) {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), request)
    }
    private fun reviewImport(incoming: List<Resource>, request: Int = IMPORT) {
        val destination = when (request) {
            IMPORT_STYLE -> "风格" to requireNotNull(incoming.singleOrNull() as? Resource.Style) { "请选择单张风格卡 JSON。混合资源包请从「更多 → 社区资源」导入。" }
            IMPORT_RULES -> {
                require(incoming.all { it is Resource.Rules }) { "请选择规则 JSON 或仅包含规则的资源包。混合资源包请从「更多 → 社区资源」导入。" }
                "规则" to incoming.first()
            }
            IMPORT_FLOW -> "流程" to requireNotNull(incoming.firstOrNull { it is Resource.Flow }) { "请选择包含流程的 JSON 或资源包。" }
            else -> null
        }
        val localIds = app.resourcesStore.all().mapTo(mutableSetOf()) { it.id }
        val contents = incoming.joinToString("\n\n") { resource ->
            buildString {
                append(resourceName(resource))
                if (resource is Resource.Style) {
                    append("\n作者：").append(resource.value.author.ifBlank { "未署名" })
                    append(" · 版本 ").append(resource.value.version)
                }
                append("\nID：").append(resource.id)
                if (resource.id in localIds) append("\n将覆盖本机同 ID 资源")
            }
        }
        confirm("导入资源预览", "$contents\n\n资源只包含文本处理配置。", {
            attempt {
                app.resourcesStore.install(incoming)
                if (destination == null) changed()
                else {
                    ServiceBridge.service?.refreshSettings()
                    navigate(destination.first)
                    revealResource(destination.second.id)
                    toast("已导入")
                }
            }
        })
    }
    private fun revealResource(id: String) {
        val card = content.findViewWithTag<View>(id) ?: return
        content.doOnLayout {
            if (card.isAttachedToWindow) {
                val bounds = Rect().also(card::getDrawingRect)
                content.offsetDescendantRectToMyCoords(card, bounds)
                scroller?.scrollTo(0, bounds.top - dp(8))
                card.announceForAccessibility("已导入，位于当前列表")
            }
        }
    }
    private fun exportButton(resource: Resource) { action("导出分享 JSON") { beginExport(listOf(resource), false) } }
    private fun beginExport(resources: List<Resource>, zip: Boolean) {
        exportData = resources; exportZip = zip
        val name = if (zip) "nessie-magic.pack.zip" else resources.single().exportFileName()
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType(if (zip) "application/zip" else "application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, name), EXPORT)
    }
    @Deprecated("Activity result compatibility") override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        launch { when (requestCode) {
            IMPORT, IMPORT_STYLE, IMPORT_RULES, IMPORT_FLOW -> {
                val bytes = withContext(Dispatchers.IO) { contentResolver.openInputStream(uri)!!.use { ResourceManager.readBounded(it, 8_388_608) } }
                val zip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4b.toByte()
                reviewImport(withContext(Dispatchers.IO) { app.resourcesStore.readImport(bytes.inputStream(), zip) }, requestCode)
            }
            EXPORT -> { withContext(Dispatchers.IO) { contentResolver.openOutputStream(uri, "wt")!!.use { if (exportZip) app.resourcesStore.exportPack(exportData, it) else it.write(ResourceCodec.encode(exportData.first()).toByteArray()) } }; toast("已导出资源（无密钥）"); exportData = emptyList() }
            MODEL -> { withContext(Dispatchers.IO) { app.modelFiles.add(uri) }; render(); toast("已导入模型文件") }
        } }
    }
    private fun packages(text: String) = text.split(Regex("[\\s,;]+" )).filter { it.isNotBlank() }.toSet()
    private fun update(transform: UserSettings.() -> UserSettings) { app.settings.user = app.settings.user.transform(); ServiceBridge.service?.refreshSettings() }
    private fun changed() { ServiceBridge.service?.refreshSettings(); render(); toast("已保存") }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun label(value: String, size: Float = 14f, parent: LinearLayout = content): TextView = TextView(this).apply {
        text = value; textSize = size; setTextColor(palette.ink); setPadding(0, dp(8), 0, dp(6)); parent.addView(this)
    }
    private fun action(name: String, parent: LinearLayout = content, click: () -> Unit) { parent.addView(button(name, click)) }
    private fun actions(first: Pair<String, () -> Unit>, second: Pair<String, () -> Unit>) {
        actionRow(content, button(first.first, first.second), button(second.first, second.second))
    }
    private fun actionRow(parent: LinearLayout, vararg buttons: MaterialButton) {
        val row = ActionButtonRow(this)
        buttons.forEach(row::addAction)
        parent.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }
    private fun button(name: String, click: () -> Unit) = MaterialButton(this).apply {
        minHeight = dp(52); insetTop = dp(3); insetBottom = dp(3)
        text = name; isAllCaps = false; palette.styleButton(this); setOnClickListener { click() }
    }
    private fun tile(active: Boolean = false): LinearLayout {
        val card = MaterialCardView(this).apply {
            radius = dp(18).toFloat()
            cardElevation = 0f
            strokeWidth = 0
            setStrokeColor(palette.primary)
            setCardBackgroundColor(if (active) palette.surfaceHigh else palette.surface)
        }
        val body = column().apply { setPadding(dp(12), dp(12), dp(12), dp(14)) }
        card.addView(body)
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        return body
    }
    private fun field(parent: LinearLayout, hintText: String, value: String = "", multiline: Boolean = false, password: Boolean = false, numeric: Boolean = false): EditText {
        parent.addView(TextView(this).apply { text = hintText; textSize = 12f; setPadding(0, dp(12), 0, 0) })
        return EditText(this).apply {
            hint = hintText; setText(value); textSize = 15f; isSaveEnabled = false
            inputType = when { password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; numeric -> InputType.TYPE_CLASS_NUMBER; multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE; else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS }
            if (multiline) { minLines = 3; maxLines = 15 } else setSingleLine()
            parent.addView(this, LinearLayout.LayoutParams(-1, -2))
        }
    }
    private fun choose(parent: LinearLayout, title: String, values: List<String>, selected: String? = null): Spinner {
        parent.addView(TextView(this).apply { text = title })
        return Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, values); setSelection(values.indexOf(selected).coerceAtLeast(0)); parent.addView(this) }
    }
    private fun themedSwitch() = MaterialSwitch(this).also(palette::styleSwitch)
    private fun switch(name: String, checked: Boolean, change: (Boolean) -> Unit) { content.addView(themedSwitch().apply { text = name; isChecked = checked; setOnCheckedChangeListener { _, value -> change(value) } }) }
    private fun dialog(title: String, box: LinearLayout, positive: String, save: () -> Boolean) {
        box.setPadding(dp(20), dp(8), dp(20), dp(8))
        val dialog = palette.dialog(this).setTitle(title).setView(ScrollView(this).apply { addView(box) }).setNegativeButton("取消", null).setPositiveButton(positive, null).create()
        dialog.setOnShowListener { dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener { if (save()) dialog.dismiss() } }
        dialog.show()
    }
    private fun confirm(title: String, message: String, yes: () -> Unit, no: () -> Unit = {}) { palette.dialog(this).setTitle(title).setMessage(message).setNegativeButton("取消") { _, _ -> no() }.setPositiveButton("确认") { _, _ -> yes() }.setOnCancelListener { no() }.show() }
    private fun info(title: String, message: String) { palette.dialog(this).setTitle(title).setMessage(message).setPositiveButton("关闭", null).show() }
    private fun select(title: String, values: List<String>, selected: (Int) -> Unit) { if (values.isEmpty()) { toast("暂无可选项"); return }; palette.dialog(this).setTitle(title).setItems(values.toTypedArray()) { _, i -> selected(i) }.show() }
    private fun launch(block: suspend () -> Unit) {
        val job = scope.launch(start = CoroutineStart.LAZY) { try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { info("操作失败", e.message?.take(300) ?: "未知错误") } }
        val progress = palette.dialog(this).setMessage("处理中…").setNegativeButton("取消") { _, _ -> job.cancel() }.setOnCancelListener { job.cancel() }.create()
        job.invokeOnCompletion { runOnUiThread { progress.dismiss() } }; progress.show(); job.start()
    }
    private fun attempt(block: () -> Unit): Boolean = runCatching(block).onFailure { info("未保存", it.message?.take(300) ?: "校验失败") }.isSuccess
    private fun toast(value: String) { Toast.makeText(this, value, Toast.LENGTH_SHORT).show() }
    private fun id(prefix: String) = "$prefix-${UUID.randomUUID()}"
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    companion object {
        private const val IMPORT = 100
        private const val EXPORT = 101
        private const val MODEL = 102
        private const val IMPORT_STYLE = 103
        private const val IMPORT_RULES = 104
        private const val IMPORT_FLOW = 105
    }
}
