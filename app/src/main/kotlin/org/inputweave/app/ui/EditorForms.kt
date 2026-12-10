package org.inputweave.app.ui

import android.app.Activity
import android.text.InputType
import android.view.View
import android.widget.*
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.inputweave.app.WeaveApp
import org.inputweave.core.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.UUID

/** Everyday forms expose intent first. Schema/IPC details stay in optional advanced controls. */
class EditorForms(private val activity: Activity, private val app: WeaveApp, private val changed: () -> Unit,
    private val runTask: (suspend () -> Unit) -> Unit) {
    private val palette = NessiePalette(activity)
    private data class Input(val box: TextInputLayout, val edit: TextInputEditText) {
        fun value() = edit.text?.toString().orEmpty()
        fun required(message: String): String = value().also { box.error = if (it.isBlank()) message else null; require(it.isNotBlank()) { message } }
    }
    private fun column() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private fun note(box: LinearLayout, message: String) = TextView(activity).apply { text = message; textSize = 13f; setPadding(0, dp(8), 0, dp(8)); box.addView(this) }
    private fun field(box: LinearLayout, title: String, value: String = "", hint: String = "", multiline: Boolean = false, number: Boolean = false, decimal: Boolean = false, secret: Boolean = false): Input {
        val layout = TextInputLayout(activity).apply {
            this.hint = title; boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE; boxStrokeColor = palette.primary; isSaveEnabled = false
            placeholderText = hint.ifBlank { null }
            if (secret) endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        }
        val edit = TextInputEditText(layout.context).apply {
            setText(value); textSize = 15f; isSaveEnabled = false
            contentDescription = title
            imeOptions = imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            inputType = when {
                secret -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                number -> InputType.TYPE_CLASS_NUMBER or if (decimal) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0
                multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            if (multiline) { minLines = 3; maxLines = 8 } else setSingleLine()
            if (secret) importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        layout.addView(edit); box.addView(layout, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(6), 0, dp(6)) })
        return Input(layout, edit)
    }
    private fun button(box: LinearLayout, title: String, action: () -> Unit) = MaterialButton(activity, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
        text = title; isAllCaps = false; setTextColor(palette.primary); setOnClickListener { action() }; box.addView(this)
    }
    private fun advanced(box: LinearLayout, title: String = "高级选项（可选）"): LinearLayout {
        val group = column().apply { visibility = View.GONE }
        button(box, title) {}.bindExpansion(title, group)
        box.addView(group); return group
    }
    private fun choose(box: LinearLayout, title: String, values: List<String>, index: Int = 0): Spinner {
        note(box, title)
        return Spinner(activity).apply { adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, values); setSelection(index.coerceAtLeast(0)); box.addView(this) }
    }
    private fun toggle(box: LinearLayout, title: String, checked: Boolean) = MaterialSwitch(activity).apply { text = title; isChecked = checked; palette.styleSwitch(this); box.addView(this) }
    private fun change(spinner: Spinner, action: (Int) -> Unit) {
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = action(position)
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }; action(spinner.selectedItemPosition)
    }
    private fun dialog(title: String, box: LinearLayout, save: () -> Unit) {
        val error = note(box, "").apply { visibility = View.GONE; setTextColor(android.graphics.Color.rgb(180, 40, 40)) }
        box.setPadding(dp(20), dp(8), dp(20), dp(12))
        val dialog = palette.dialog(activity).setTitle(title).setView(ScrollView(activity).apply { addView(box) })
            .setNegativeButton("取消", null).setPositiveButton("保存", null).create()
        dialog.setOnShowListener { dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            runCatching { save() }.onSuccess { dialog.dismiss(); changed() }.onFailure { error.text = it.message ?: "请检查填写的内容"; error.visibility = View.VISIBLE }
        } }; dialog.show()
    }
    fun newPack() {
        val box = column(); val name = field(box, "规则组名称", hint = "例如：聊天小习惯")
        dialog("新建规则组", box) { app.resourcesStore.save(Resource.Rules(RulePack(id = id("rules"), name = name.required("请给规则组起个名字"), rules = emptyList()))) }
    }
    fun rule(pack: RulePack?, existing: TextRule? = null, template: TextRule? = null) {
        val savedPack = pack ?: app.resourcesStore.rules("my-rules")
        val target = savedPack ?: RulePack(id = "my-rules", name = "我的规则", rules = emptyList())
        val initial = existing ?: template
        val box = column()
        val actions = listOf(RuleAction.AFTER to "关键词后加内容", RuleAction.BEFORE to "关键词前加内容", RuleAction.EXPAND to "快捷口令展开", RuleAction.REPLACE to "替换文字", RuleAction.RANDOM_EMOTICON to "关键词后加随机颜文字", RuleAction.DELETE to "删除匹配内容", RuleAction.BOTH to "在文字两边加内容", RuleAction.RANDOM_PHRASE to "随机替换为短语", RuleAction.UPPERCASE to "转为大写", RuleAction.LOWERCASE to "转为小写", RuleAction.FULL_WIDTH to "转为全角", RuleAction.HALF_WIDTH to "转为半角", RuleAction.DATETIME to "插入日期或时间", RuleAction.DICTIONARY to "按词库替换")
        val action = choose(box, "想做什么", actions.map { it.second }, actions.indexOfFirst { it.first == initial?.action })
        val pattern = field(box, "遇到这些文字", initial?.pattern.orEmpty(), "例如：晚安，或 /gg")
        val value = field(box, "加上这些内容", initial?.value.orEmpty(), "例如： ( ˘ω˘ )", multiline = true)
        val suffix = field(box, "后方内容", existing?.suffix.orEmpty())
        val choices = field(box, "可随机选择的内容（每行一个）", existing?.choices?.joinToString("\n") ?: "( ˘ω˘ )\n(｡•ᴗ•｡)", multiline = true)
        val dictionary = field(box, "词库（每行：原词=新词）", existing?.dictionary?.entries?.joinToString("\n") { "${it.key}=${it.value}" }.orEmpty(), multiline = true)
        val extra = advanced(box)
        val name = field(extra, "规则名称（可不填）", existing?.name.orEmpty())
        val matches = listOf(MatchKind.KEYWORD to "包含关键词", MatchKind.COMMAND to "快捷口令（独立词）", MatchKind.WHOLE_WORD to "完整词", MatchKind.PREFIX to "句首", MatchKind.SUFFIX to "句尾", MatchKind.REGEX to "正则表达式", MatchKind.ALWAYS to "整段文字")
        val match = choose(extra, "匹配方式", matches.map { it.second }, matches.indexOfFirst { it.first == initial?.match })
        val scopes = listOf(TextScope.ALL to "本次处理的全部文字", TextScope.SELECTION to "仅选区", TextScope.CURRENT_LINE to "光标所在行")
        val scope = choose(extra, "范围", scopes.map { it.second }, scopes.indexOfFirst { it.first == existing?.scope })
        val priority = field(extra, "优先级（较大者先执行）", (existing?.priority ?: 0).toString())
        val count = field(extra, "每次最多匹配几处（1–100）", (existing?.maxExecutions ?: 1).toString(), number = true)
        val repeat = toggle(extra, "允许再次手动处理同一内容", existing?.allowRepeat ?: false)
        val case = toggle(extra, "区分英文字母大小写", existing?.caseSensitive ?: true)
        change(match) { pattern.box.visibility = if (matches[it].first == MatchKind.ALWAYS) View.GONE else View.VISIBLE }
        change(action) { index ->
            val a = actions[index].first
            value.box.visibility = if (a in listOf(RuleAction.AFTER, RuleAction.BEFORE, RuleAction.REPLACE, RuleAction.EXPAND, RuleAction.BOTH, RuleAction.DATETIME)) View.VISIBLE else View.GONE
            value.box.hint = when (a) { RuleAction.BEFORE, RuleAction.BOTH -> "前方插入的内容"; RuleAction.REPLACE, RuleAction.EXPAND -> "替换成什么"; RuleAction.DATETIME -> "内容（可用 {{date}}、{{time}}）"; else -> "后方插入的内容" }
            suffix.box.visibility = if (a == RuleAction.BOTH) View.VISIBLE else View.GONE
            choices.box.visibility = if (a == RuleAction.RANDOM_EMOTICON || a == RuleAction.RANDOM_PHRASE) View.VISIBLE else View.GONE
            dictionary.box.visibility = if (a == RuleAction.DICTIONARY) View.VISIBLE else View.GONE
        }
        dialog(if (existing == null) "添加本地规则" else "修改规则", box) {
            val a = actions[action.selectedItemPosition].first
            val m = if (existing == null && a == RuleAction.EXPAND && match.selectedItemPosition == 0) MatchKind.COMMAND else matches[match.selectedItemPosition].first
            val patternText = if (m == MatchKind.ALWAYS) pattern.value() else pattern.required("请填写要匹配的文字")
            val options = choices.value().lines().filter { it.isNotBlank() }
            if (a == RuleAction.RANDOM_EMOTICON || a == RuleAction.RANDOM_PHRASE) require(options.isNotEmpty()) { "至少填写一个随机内容" }
            val mappings = if (a == RuleAction.DICTIONARY) dictionary.value().lines().filter { it.isNotBlank() }.associate { line ->
                require('=' in line && line.substringBefore('=').isNotEmpty()) { "词库格式为：原词=新词" }; line.substringBefore('=') to line.substringAfter('=')
            } else emptyMap()
            val max = requireNotNull(count.value().toIntOrNull()) { "匹配次数应为 1–100 的数字" }; require(max in 1..100) { "匹配次数应为 1–100" }
            val rule = TextRule(initial?.id ?: id("rule"), name.value().ifBlank { patternText.take(24).ifBlank { actions[action.selectedItemPosition].second } },
                existing?.enabled ?: true, m, patternText, a, value.value(), suffix.value(), options, mappings,
                requireNotNull(priority.value().toIntOrNull()) { "优先级应为整数" }, max, repeat.isChecked, scopes[scope.selectedItemPosition].first, case.isChecked)
            val rules = if (existing == null) target.rules + rule else target.rules.map { if (it.id == rule.id) rule else it }
            app.resourcesStore.save(Resource.Rules(target.copy(rules = rules)))
            if (savedPack == null) app.settings.user = app.settings.user.copy(activeRulePacks = app.settings.user.activeRulePacks + target.id)
        }
    }
    fun phrase(existing: QuickPhrase? = null) {
        val box = column(); val name = field(box, "按钮名称", existing?.name.orEmpty(), "例如：礼貌回复")
        val value = field(box, "要插入的文字", existing?.text.orEmpty(), multiline = true)
        note(box, "保存后可从悬浮栏的「插入」中使用。")
        dialog("快捷短语", box) {
            val content = value.required("请填写要插入的文字"); require(content.length <= 4096) { "短语最多 4096 字" }
            val phrase = QuickPhrase(existing?.id ?: id("phrase"), name.value().ifBlank { content.take(16) }, content)
            val list = app.settings.user.quickPhrases.filterNot { it.id == phrase.id } + phrase
            require(list.size <= 100) { "最多保存 100 条快捷短语" }; app.settings.user = app.settings.user.copy(quickPhrases = list)
        }
    }
    fun trigger(config: TriggerConfig, save: (TriggerConfig) -> Unit = { app.resourcesStore.save(Resource.Trigger(it)) }) {
        val box = column(); val name = field(box, "触发器名称", config.name)
        val enabled = toggle(box, "启用这个触发器", config.enabled)
        val combination = choose(box, "组合方式", listOf("满足任一条件", "同时满足所有条件"), if (config.combination == Combination.ALL) 1 else 0)
        val kinds = listOf(TriggerKind.IDLE to "停止输入后", TriggerKind.KEYWORD to "包含关键词", TriggerKind.COMMAND to "快捷口令", TriggerKind.SPACE to "输入空格后", TriggerKind.PUNCTUATION to "输入标点后", TriggerKind.SELECTION to "有文字选区时", TriggerKind.REALTIME to "文字变化后", TriggerKind.MANUAL to "手动点击时", TriggerKind.APPLICATION to "指定应用（高级）")
        val conditions = mutableListOf<Pair<Spinner, Input>>()
        fun condition(c: TriggerCondition) {
            val row = column().also(box::addView)
            val kind = choose(row, "触发条件 ${conditions.size + 1}", kinds.map { it.second }, kinds.indexOfFirst { it.first == c.kind })
            val value = field(row, "匹配内容", c.value, "关键词、口令或应用包名")
            conditions += kind to value
            button(row, "移除此条件") { conditions.removeAll { it.first === kind }; box.removeView(row) }
            change(kind) { value.box.visibility = if (kinds[it].first in setOf(TriggerKind.KEYWORD, TriggerKind.COMMAND, TriggerKind.APPLICATION)) View.VISIBLE else View.GONE }
        }
        config.conditions.forEach(::condition)
        button(box, "再加一个条件") { if (conditions.size < 16) condition(TriggerCondition(TriggerKind.KEYWORD)) }
        val extra = advanced(box)
        val delay = field(extra, "停顿时间（200–10000 毫秒）", config.debounceMs.toString(), number = true)
        note(extra, "当前流程的自动预览需要在「流程」页单独开启。")
        dialog("设置触发条件", box) {
            val ms = requireNotNull(delay.value().toLongOrNull()) { "停顿时间应为数字" }; require(ms in 200..10_000) { "停顿时间应为 200–10000 毫秒" }
            val selected = conditions.map { (kind, value) ->
                val type = kinds[kind.selectedItemPosition].first
                TriggerCondition(type, if (type in setOf(TriggerKind.KEYWORD, TriggerKind.COMMAND, TriggerKind.APPLICATION)) value.required("请填写条件的匹配内容") else "")
            }
            require(selected.isNotEmpty()) { "请至少添加一个触发条件" }
            save(config.copy(name = name.required("请填写触发器名称"), enabled = enabled.isChecked, debounceMs = ms, conditions = selected, combination = if (combination.selectedItemPosition == 1) Combination.ALL else Combination.ANY))
        }
    }
    fun style(style: StyleCard) {
        val box = column(); val name = field(box, "风格名称", style.name)
        val prompt = field(box, "希望 AI 怎样改写", style.systemPrompt, "例如：改写成简洁的文言文，只输出结果", multiline = true)
        val profiles = app.settings.profiles
        val binding = app.settings.user.styleBindings[style.id]
        val model = choose(box, "使用哪个模型", listOf("跟随默认连接") + profiles.map { it.name }, profiles.indexOfFirst { it.id == binding } + 1)
        val extra = advanced(box, "作者、示例和生成参数（可选）")
        val desc = field(extra, "简介", style.description); val author = field(extra, "作者", style.author)
        val version = field(extra, "版本", style.version); val icon = field(extra, "图标（文字或 emoji）", style.icon)
        val tags = field(extra, "标签（逗号分隔）", style.tags.joinToString(", "))
        val useProfile = toggle(extra, "使用连接中保存的生成参数", style.useProfileGeneration)
        val temperature = field(extra, "创造性 Temperature（0–2）", style.generation.temperature.toString(), number = true, decimal = true)
        val top = field(extra, "Top P（0–1）", style.generation.topP.toString(), number = true, decimal = true)
        val tokens = field(extra, "最多生成 Token 数", style.generation.maxTokens.toString(), number = true)
        val examples = mutableListOf<Pair<Input, Input>>()
        fun addExample(example: Example) { examples += field(extra, "示例原文", example.input, multiline = true) to field(extra, "示例结果", example.output, multiline = true) }
        style.examples.forEach(::addExample); button(extra, "添加一组示例") { if (examples.size < 32) addExample(Example("", "")) }
        dialog("编辑 AI 风格", box) {
            val g = Generation(requireNotNull(temperature.value().toDoubleOrNull()) { "Temperature 应为 0–2 的数字" }, requireNotNull(top.value().toDoubleOrNull()) { "Top P 应为 0–1 的数字" }, requireNotNull(tokens.value().toIntOrNull()) { "Token 数应为整数" })
            ResourceCodec.validate(g)
            app.resourcesStore.save(Resource.Style(style.copy(name = name.required("请填写风格名称"), systemPrompt = prompt.required("请描述希望 AI 怎样改写"), description = desc.value(), author = author.value(),
                version = version.value(), icon = icon.value(), tags = tags.value().split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }, generation = g, useProfileGeneration = useProfile.isChecked,
                examples = examples.map { Example(it.first.value(), it.second.value()) }.filter { it.input.isNotBlank() || it.output.isNotBlank() })))
            val id = profiles.getOrNull(model.selectedItemPosition - 1)?.id
            app.settings.user = app.settings.user.copy(styleBindings = if (id == null) app.settings.user.styleBindings - style.id else app.settings.user.styleBindings + (style.id to id))
        }
    }
    fun profile(existing: ModelProfile?) {
        val box = column(); val profileId = existing?.id ?: id("model")
        var approved = app.approvedLocalComponents()
        val available = linkedMapOf("openai-chat" to "OpenAI 兼容接口（常用）", "gemini" to "Google Gemini", "anthropic" to "Anthropic")
        if (approved.isNotEmpty() || existing?.protocol == "local") available["local"] = "设备上的离线扩展"
        val protocols = available.keys.toList()
        val protocol = choose(box, "连接方式", available.values.toList(), protocols.indexOf(existing?.protocol))
        val url = field(box, "API 地址", existing?.baseUrl.orEmpty(), "https://你的服务地址/v1")
        val secret = field(box, "API Key", hint = if (existing == null) "服务需要时填写" else "留空保留已保存的密钥", secret = true)
        val localBox = column().also(box::addView).apply { visibility = View.GONE }
        val engine = choose(localBox, "已批准的离线引擎", listOf("尚未选择"))
        val localHint = note(localBox, "请先在「更多 → 离线扩展」中安装并批准引擎。")
        val model = field(box, "模型", existing?.model.orEmpty(), "填写模型 ID，或点击下方获取列表")
        val chooseModelFile = button(box, "选择已导入的模型") {
            val files = app.modelFiles.list()
            val builder = palette.dialog(activity).setTitle("选择本地模型文件")
            if (files.isEmpty()) {
                builder.setMessage("先前往「更多 → 离线 AI 扩展」，从设备导入模型文件。").setPositiveButton("知道了", null).show()
            } else builder.setItems(files.map { it.name }.toTypedArray()) { _, index -> model.edit.setText(files[index].id) }.show()
        }
        val extra = advanced(box)
        val name = field(extra, "连接名称（可不填）", existing?.name.orEmpty())
        val temp = field(extra, "创造性 Temperature（0–2）", (existing?.generation?.temperature ?: 0.7).toString(), number = true, decimal = true)
        val top = field(extra, "Top P（0–1）", (existing?.generation?.topP ?: 1.0).toString(), number = true, decimal = true)
        val tokens = field(extra, "最多生成 Token 数", (existing?.generation?.maxTokens ?: 1024).toString(), number = true)
        val timeout = field(extra, "等待时间上限（5–180 秒）", (existing?.timeoutSeconds ?: 45).toString(), number = true)
        val http = toggle(extra, "允许设备本机 HTTP 服务（回环地址）", existing?.allowCleartextLocal == true)
        val threads = field(localBox, "最多使用线程（1–4）", (existing?.threads ?: 2).toString(), number = true)
        val context = field(localBox, "上下文长度（256–8192）", (existing?.contextLength ?: 2048).toString(), number = true)
        var removeSecret = false
        if (existing != null) button(extra, "移除已保存的 API Key") { removeSecret = true; secret.edit.setText(""); secret.box.helperText = "保存后移除密钥；取消则保留" }
        change(protocol) { index ->
            val local = protocols[index] == "local"
            url.box.visibility = if (local) View.GONE else View.VISIBLE; secret.box.visibility = if (local) View.GONE else View.VISIBLE; localBox.visibility = if (local) View.VISIBLE else View.GONE
            chooseModelFile.visibility = if (local) View.VISIBLE else View.GONE
            if (local) {
                approved = app.approvedLocalComponents()
                engine.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, if (approved.isEmpty()) listOf("暂无已批准引擎") else approved.map { c -> runCatching { app.packageManager.getApplicationLabel(app.packageManager.getApplicationInfo(c.packageName, 0)).toString() }.getOrDefault(c.packageName) })
                engine.setSelection(approved.indexOfFirst { it.flattenToString() == existing?.localComponent }.coerceAtLeast(0))
                localHint.visibility = if (approved.isEmpty()) View.VISIBLE else View.GONE
            }
        }
        fun profile(requireModel: Boolean): ModelProfile {
            val local = protocols[protocol.selectedItemPosition] == "local"
            val g = Generation(requireNotNull(temp.value().toDoubleOrNull()) { "Temperature 应为 0–2 的数字" }, requireNotNull(top.value().toDoubleOrNull()) { "Top P 应为 0–1 的数字" }, requireNotNull(tokens.value().toIntOrNull()) { "Token 数应为整数" }); ResourceCodec.validate(g)
            val seconds = requireNotNull(timeout.value().toIntOrNull()) { "等待时间应为数字" }; require(seconds in 5..180) { "等待时间应为 5–180 秒" }
            val component = if (local) requireNotNull(approved.getOrNull(engine.selectedItemPosition)) { "请先安装并批准一个离线引擎" }.flattenToString() else null
            val modelId = if (requireModel) model.required("请填写或选择一个模型").trim() else model.value().trim()
            val base = if (local) "" else url.required("请填写服务提供的 API 地址").trim()
            if (!local) {
                val parsed = requireNotNull(base.toHttpUrlOrNull()) { "请填写有效的 API 地址" }
                require(parsed.username.isEmpty() && parsed.password.isEmpty() && parsed.query == null && parsed.fragment == null) { "地址中不能包含密钥、账号、查询参数或片段；密钥请填写到 API Key" }
                require(parsed.isHttps || (http.isChecked && parsed.host in setOf("127.0.0.1", "localhost", "::1"))) { "请使用 HTTPS 地址；明文 HTTP 仅允许设备本机服务" }
            }
            val count = requireNotNull(threads.value().toIntOrNull()) { "线程数应为数字" }; require(count in 1..4) { "线程数应为 1–4" }
            val length = requireNotNull(context.value().toIntOrNull()) { "上下文长度应为数字" }; require(length in 256..8192) { "上下文长度应为 256–8192" }
            val fileName = if (local) app.modelFiles.list().firstOrNull { it.id == modelId }?.name else null
            return ModelProfile(profileId, name.value().ifBlank { fileName ?: modelId.ifBlank { "我的连接" } }, protocols[protocol.selectedItemPosition], base, modelId, g, seconds, http.isChecked, component, count, length)
        }
        fun key() = secret.value().ifBlank { if (removeSecret) "" else app.settings.secrets.get(profileId).orEmpty() }.ifBlank { null }
        button(box, "获取模型列表") { runTask {
            val p = profile(false); val models = app.providers.get(p.protocol).models(p, key())
            if (models.isEmpty()) palette.dialog(activity).setMessage("服务未返回可选模型，可手动填写模型 ID。").setPositiveButton("知道了", null).show()
            else palette.dialog(activity).setTitle("选择模型").setItems(models.toTypedArray()) { _, index -> model.edit.setText(models[index]) }.show()
        } }
        button(box, "测试连接") { runTask {
            val p = profile(true); val reply = app.providers.get(p.protocol).complete(p, key(), StyleCard(id = "connection-test", name = "连接测试", systemPrompt = "Reply briefly to the greeting.", generation = p.generation), "hello")
            palette.dialog(activity).setTitle("连接成功").setMessage(reply).setPositiveButton("关闭", null).show()
        } }
        // Keep connection actions ahead of the optional parameter section in the scroll order.
        val extraToggle = box.getChildAt(box.indexOfChild(extra) - 1)
        box.removeView(extraToggle); box.removeView(extra); box.addView(extraToggle); box.addView(extra)
        dialog("连接 AI 模型", box) {
            val p = profile(true)
            if (removeSecret) app.settings.secrets.remove(profileId)
            if (secret.value().isNotBlank()) app.settings.secrets.put(profileId, secret.value())
            app.settings.profiles = app.settings.profiles.filterNot { it.id == profileId } + p
            if (app.settings.user.selectedProfile == null) app.settings.user = app.settings.user.copy(selectedProfile = profileId)
        }
    }
    private fun id(prefix: String) = "$prefix-${UUID.randomUUID()}"
    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()
}
