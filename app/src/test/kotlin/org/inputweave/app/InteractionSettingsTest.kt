package org.inputweave.app

import org.inputweave.app.data.SettingsStore
import org.inputweave.app.data.ResourceManager
import org.inputweave.core.Resource
import org.inputweave.core.ResourceCodec
import org.inputweave.core.StyleCard
import org.inputweave.core.StepType
import org.inputweave.core.Workflow
import org.inputweave.core.WorkflowStep
import org.inputweave.app.ui.exportFileName
import org.inputweave.app.data.ToolbarPositionStore
import org.inputweave.core.ToolbarAnchor
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class InteractionSettingsTest {
    @Test fun upgradingMigratesOnlyTheOldAuthorAndPreservesSubsequentImports() {
        val context = RuntimeEnvironment.getApplication()
        val legacy = StyleCard(id = "classical", name = "我的文言文", author = "InputWeave contributors", systemPrompt = "保留这个提示词")
        val custom = legacy.copy(id = "my-style", author = "自定义作者")
        val file = java.io.File(context.filesDir, "resources-v1.json")
        file.writeText(listOf(legacy, custom).joinToString(prefix = "[", postfix = "]") { ResourceCodec.encode(Resource.Style(it)) })

        val store = ResourceManager(context)
        assertEquals(legacy.copy(author = "Mirage404"), store.style(legacy.id))
        assertEquals(custom, store.style(custom.id))
        assertEquals("Mirage404", store.style("english")?.author)

        val imported = legacy.copy(id = "community-style")
        store.install(listOf(Resource.Style(imported)))
        val reopened = ResourceManager(context)
        assertEquals(imported, reopened.style(imported.id))
        assertEquals(legacy.copy(author = "Mirage404"), reopened.style(legacy.id))
    }
    @Test fun retiredStyleDoesNotBlockImportsAndItsWorkflowCanBeRepaired() {
        val context = RuntimeEnvironment.getApplication()
        val legacy = Workflow(id = "old-flow", name = "我的流程", steps = listOf(WorkflowStep(StepType.AI, "maoniang")))
        java.io.File(context.filesDir, "resources-v1.json").writeText("[${ResourceCodec.encode(Resource.Flow(legacy))}]")
        val store = ResourceManager(context)
        val style = Resource.Style(StyleCard(id = "new", name = "试用/风格", version = "1.2.3", systemPrompt = "Test"))
        assertEquals("NessieMagic-试用-风格-v1.2.3.style.json", style.exportFileName())
        store.save(style)
        assertEquals(legacy, store.workflow(legacy.id))
        assertThrows(IllegalArgumentException::class.java) { store.checkWorkflow(legacy.id) }
        assertThrows(IllegalArgumentException::class.java) { store.save(Resource.Flow(legacy.copy(id = "new-invalid"))) }
        store.save(Resource.Flow(legacy.copy(steps = listOf(WorkflowStep(StepType.AI, style.id)))))
        store.checkWorkflow(legacy.id)
    }
    @Test fun onlyCustomCatCardsRemainAndTheirSettingsArePreserved() {
        val app = RuntimeEnvironment.getApplication() as WeaveApp
        val legacy = StyleCard(
            id = "business", name = "猫娘", author = "Mirage404",
            description = "保持事实和意图，改写为清晰得体的商务表达。",
            tags = listOf("润色", "商务"),
            systemPrompt = "你是一直可爱的柔情猫娘，将句子以猫娘的口吻输出。"
        )
        val workflow = Workflow(id = "old-cat-flow", name = "猫娘流程",
            steps = listOf(WorkflowStep(StepType.AI, legacy.id)), dependencies = listOf(legacy.id))
        val saved = listOf(Resource.Style(legacy), Resource.Flow(workflow))
        java.io.File(app.filesDir, "resources-v1.json").writeText(saved.joinToString(prefix = "[", postfix = "]") { ResourceCodec.encode(it) })
        val settings = app.settings.user.copy(
            selectedStyle = legacy.id, styleBindings = mapOf(legacy.id to "my-model"),
            styleOrder = listOf(legacy.id, "english"),
            autoAi = true, selectedWorkflow = workflow.id
        )
        app.settings.user = settings

        val updated = legacy.copy(description = "用温柔俏皮的猫娘口吻改写原文，句尾加上「喵」。", tags = listOf("润色", "猫娘"))
        assertEquals(updated, app.stylesInOrder().single { it.value.name == "猫娘" }.value)
        assertEquals(legacy.id, app.activeStyle()?.id)
        assertEquals(settings, app.settings.user)
        assertEquals(workflow, app.resourcesStore.workflow(workflow.id))
        app.resourcesStore.checkWorkflow(workflow.id)
        assertNull(app.resourcesStore.style("maoniang"))
        assertEquals(updated, ResourceManager(app).style(legacy.id))
    }
    @Test fun defaultCardsHaveAccurateDescriptions() {
        val store = ResourceManager(RuntimeEnvironment.getApplication())
        val cards = store.all().filterIsInstance<Resource.Style>()
        val expected = mapOf(
            "中文转文言文" to "把现代中文改写为自然简练的文言文，保留原意。",
            "诗词" to "根据原文联想并给出贴合内容的中文诗词。",
            "全部都是喵" to "将原文逐字替换为「喵」，保留原有标点。",
            "中文转英语" to "把中文译成自然、准确的英语。"
        )
        assertEquals(expected.size, cards.size)
        assertEquals(expected, cards.associate { it.value.name to it.value.description })
    }
    @Test fun upgradingOldSettingsKeepsProfilesAndAddsSafeDefaults() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("settings", 0)
        prefs.edit().putString("user", """{"selectedStyle":"english","selectedProfile":"existing","autoRules":false,"overlay":true,"previewBeforeApply":false}""")
            .putString("profiles", """[{"id":"existing","name":"Existing","baseUrl":"https://example.invalid/v1","model":"test-model"}]""").commit()
        val settings = SettingsStore(context)
        assertFalse(settings.loadError)
        assertEquals("english", settings.user.selectedStyle)
        assertEquals("test-model", settings.profileFor("english")?.model)
        assertTrue(settings.user.overlay)
        assertTrue(settings.user.styleOrder.isEmpty())
        assertTrue(settings.user.preserveTerminalPunctuation)
        assertTrue(settings.user.quickPhrases.isNotEmpty())
    }
    @Test fun geometryPersistsAcrossInstancesAndSeparatesOrientations() {
        val context = RuntimeEnvironment.getApplication()
        val first = ToolbarPositionStore(context); first.reset()
        first.save(false, ToolbarAnchor(0.25f, 0.75f)); first.save(true, ToolbarAnchor(0.75f, 0.25f))
        val next = ToolbarPositionStore(context)
        assertEquals(ToolbarAnchor(0.25f, 0.75f), next.load(false))
        assertEquals(ToolbarAnchor(0.75f, 0.25f), next.load(true))
        next.reset(); assertNull(first.load(false)); assertNull(first.load(true))
    }
}
