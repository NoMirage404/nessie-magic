package org.inputweave.app

import android.app.Application
import org.inputweave.app.data.SettingsStore
import org.inputweave.app.data.ResourceManager
import org.inputweave.app.ai.ProviderRegistry
import org.inputweave.app.extension.LocalProviderClient
import org.inputweave.app.data.ModelFiles
import org.inputweave.core.*

class WeaveApp : Application() {
    val settings by lazy { SettingsStore(this) }
    val resourcesStore by lazy { ResourceManager(this) }
    val modelFiles by lazy { ModelFiles(this) }
    private val localDelegate = lazy { LocalProviderClient(this) }
    val local get() = localDelegate.value
    val providers by lazy { ProviderRegistry { local } }
    fun approvedLocalComponents() = LocalProviderClient.discover(this).filter { component ->
        val pin = settings.extensionPin(component.flattenToString())
        pin != null && runCatching { pin == LocalProviderClient.certificate(this, component) }.getOrDefault(false)
    }
    fun stylesInOrder() = ordered(resourcesStore.all().filterIsInstance<Resource.Style>(), settings.user.styleOrder)
    fun activeStyle(): StyleCard? = resourcesStore.style(settings.user.selectedStyle) ?: resourcesStore.style("classical")
    fun workflowsInOrder() = ordered(resourcesStore.all().filterIsInstance<Resource.Flow>(), settings.user.workflowOrder)
    private fun <T : Resource> ordered(resources: List<T>, order: List<String>): List<T> {
        val byId = resources.associateBy { it.id }
        val knownIds = order.toSet()
        return order.distinct().mapNotNull(byId::get) + resources.filter { it.id !in knownIds }
    }
    fun releaseLocal() { if (localDelegate.isInitialized()) local.release() }
    suspend fun complete(style: StyleCard, input: String): String {
        require(input.isNotBlank()) { "请先输入要处理的文字" }
        val profile = requireNotNull(settings.profileFor(style.id)) { "请先在 AI 页面连接一个模型" }
        val effective = if (style.useProfileGeneration) style.copy(generation = profile.generation) else style
        val preserve = settings.user.preserveTerminalPunctuation
        val output = providers.get(profile.protocol).complete(profile, settings.secrets.get(profile.id), AiTextPolicy.prompt(effective, preserve), input)
        return AiTextPolicy.output(input, output, preserve).also { require(it.isNotBlank() && it.length <= MAX_TEXT) { "模型没有返回可用的文字，请重试或更换风格" } }
    }
}
