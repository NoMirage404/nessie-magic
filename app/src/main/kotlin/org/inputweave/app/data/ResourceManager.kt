package org.inputweave.app.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.serialization.json.*
import org.inputweave.core.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

class ResourceManager(private val context: Context) : ResourceResolver {
    private val file = AtomicFile(File(context.filesDir, "resources-v1.json"))
    private val bundled: List<Resource> by lazy {
        context.assets.list("resources").orEmpty().filter { it.endsWith(".json") }.map { name ->
            context.assets.open("resources/$name").use { ResourceCodec.decode(it.reader().readText()) }
        }
    }
    private var customs: List<Resource> = loadCustoms()
    private val engines = mutableMapOf<String, RuleEngine>()
    @Synchronized fun all(): List<Resource> = (bundled + customs).associateBy { it.id }.values.toList()
    override fun style(id: String) = (all().firstOrNull { it.id == id } as? Resource.Style)?.value
    override fun rules(id: String) = (all().firstOrNull { it.id == id } as? Resource.Rules)?.value
    override fun workflow(id: String) = (all().firstOrNull { it.id == id } as? Resource.Flow)?.value
    @Synchronized override fun ruleEngine(id: String): RuleEngine? = rules(id)?.let { pack -> engines.getOrPut(id) { RuleEngine(pack) } }
    fun trigger(id: String) = (all().firstOrNull { it.id == id } as? Resource.Trigger)?.value
    fun checkWorkflow(id: String) = ResourceCodec.validateDependencies(all(), listOf(id))
    private fun loadCustoms(): List<Resource> {
        // openRead also recovers backup files left by an interrupted write on older Android.
        val input = try { file.openRead() } catch (e: FileNotFoundException) {
            if (file.baseFile.exists()) throw e else null
        }
        val stored = input?.use { stream ->
            ResourceCodec.json.parseToJsonElement(stream.reader().readText()).jsonArray.map { ResourceCodec.decode(it.toString()) }
        }.orEmpty()
        val migrations = context.getSharedPreferences("resource-migrations", Context.MODE_PRIVATE)
        val key = "style-author-1.1"
        val migrateAuthor = !migrations.getBoolean(key, false)
        val updated = stored.map { resource ->
            val credited = if (migrateAuthor && resource is Resource.Style && resource.value.author == "InputWeave contributors") {
                Resource.Style(resource.value.copy(author = "Mirage404"))
            } else resource
            refreshStyleMetadata(credited)
        }
        if (updated != stored) persist(updated)
        if (migrateAuthor) migrations.edit().putBoolean(key, true).apply()
        return updated
    }
    private fun refreshStyleMetadata(resource: Resource): Resource {
        val style = (resource as? Resource.Style)?.value ?: return resource
        val oldDescription = when (style.id) {
            "business", "maoniang" -> {
                if (style.name != "猫娘" || !style.systemPrompt.startsWith("你是一直可爱的柔情猫娘，将句子以猫娘的口吻输出")) {
                    return resource
                }
                val description = if (style.description == "保持事实和意图，改写为清晰得体的商务表达。") {
                    "用温柔俏皮的猫娘口吻改写原文，句尾加上「喵」。"
                } else style.description
                val tags = if (style.tags == listOf("润色", "商务")) listOf("润色", "猫娘") else style.tags
                return Resource.Style(style.copy(description = description, tags = tags))
            }
            "classical" -> "保持原意，将现代汉语改写为自然简练的文言文。需要自行配置模型。"
            "style-2cdbae0b-5034-4d7f-ae97-64f80d6a94f7" -> "喵喵喵"
            "style-3b65096a-271d-4541-bd03-a80c5224dd80" -> "也许能让你更有文化？"
            else -> return resource
        }
        if (style.description != oldDescription) return resource
        val preset = (bundled.firstOrNull { it.id == style.id } as? Resource.Style)?.value ?: return resource
        if (style.name != preset.name || style.systemPrompt != preset.systemPrompt) return resource
        return Resource.Style(style.copy(description = preset.description))
    }
    @Synchronized fun save(resource: Resource) = install(listOf(resource))
    @Synchronized fun install(incoming: List<Resource>) {
        require(incoming.isNotEmpty() && incoming.size <= 64 && incoming.map { it.id }.distinct().size == incoming.size)
        val checked = incoming.map { refreshStyleMetadata(ResourceCodec.decode(ResourceCodec.encode(it))) }
        val next = (customs + checked).associateBy { it.id }.values.toList()
        require(next.size <= 256) { "At most 256 local resources" }
        validateChanges(next, checked.mapTo(mutableSetOf()) { it.id })
        persist(next); customs = next; engines.clear()
    }
    @Synchronized fun delete(id: String) {
        val next = customs.filterNot { it.id == id }
        val combined = (bundled + next).associateBy { it.id }
        require(id in combined || combined.values.none { id in it.references() }) { "资源仍被其他资源引用：$id" }
        validateChanges(next, setOf(id))
        persist(next); customs = next; engines.clear()
    }
    private fun validateChanges(next: List<Resource>, edited: Set<String>) {
        val current = all()
        // Keep older workflows editable when an upgrade removes a built-in style they reference.
        // New or changed resources still have to resolve all dependencies before being saved.
        val unresolved = mutableSetOf("business", "modern", "maoniang").apply { removeAll(current.map { it.id }.toSet()) }
        if (unresolved.isNotEmpty()) {
            while (unresolved.addAll(current.filter { resource -> resource.references().any { it in unresolved } }.map { it.id })) {
                // Include indirect dependencies too.
            }
        }
        val combined = (bundled + next).associateBy { it.id }.values
        val roots = combined.map { it.id }.filter { it !in unresolved || it in edited }
        ResourceCodec.validateDependencies(combined, roots)
    }
    private fun persist(next: List<Resource>) {
        val bytes = JsonArray(next.map { ResourceCodec.json.parseToJsonElement(ResourceCodec.encode(it)) }).toString().toByteArray()
        require(bytes.size <= 8_388_608) { "Local resource storage exceeds 8 MiB" }
        val target = file.baseFile
        val pending = File(target.parentFile, target.name + ".pending")
        try {
            pending.outputStream().use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            // Propagate rename failures so an unsuccessful save cannot mark a migration complete.
            Files.move(pending.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            pending.delete()
        }
    }
    fun readImport(stream: InputStream, zip: Boolean): List<Resource> {
        if (!zip) return listOf(ResourceCodec.decode(readBounded(stream, 1_048_576).toString(Charsets.UTF_8)))
        val results = mutableListOf<Resource>()
        var total = 0
        var entries = 0
        ZipInputStream(LimitedInput(stream, 8_388_608)).use { archive ->
            var entry = archive.nextEntry
            while (entry != null) {
                require(++entries <= 64) { "Pack contains too many entries" }
                val path = entry.name.removeSuffix("/")
                require(path.length in 1..256 && !path.contains(':') && !path.contains('\\') &&
                    path.none { it.code < 32 } && path.split('/').none { it.isEmpty() || it == "." || it == ".." }) { "Unsafe ZIP path" }
                if (entry.isDirectory) {
                    // closeEntry() drains data: reject directory payloads before it can inflate a bomb.
                    require(archive.read() == -1) { "Directory entries must be empty" }
                } else {
                    require(entry.name.endsWith(".json")) { "Only JSON resources allowed" }
                    val bytes = readBounded(archive, 1_048_576)
                    total += bytes.size; require(total <= 8_388_608) { "Pack exceeds 8 MiB expanded" }
                    results += ResourceCodec.decode(bytes.toString(Charsets.UTF_8))
                }
                archive.closeEntry(); entry = archive.nextEntry
            }
        }
        require(results.isNotEmpty())
        return results
    }
    private class LimitedInput(private val source: InputStream, private val limit: Int) : InputStream() {
        private var consumed = 0L
        private fun count(size: Int) { if (size > 0) { consumed += size; require(consumed <= limit) { "Compressed pack exceeds 8 MiB" } } }
        override fun read(): Int = source.read().also { if (it >= 0) count(1) }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = source.read(buffer, offset, length).also(::count)
        override fun close() = source.close()
    }
    fun exportPack(resources: List<Resource>, output: java.io.OutputStream) {
        ZipOutputStream(output).use { zip -> resources.forEach { r ->
            val ext = when (r) { is Resource.Style -> "style"; is Resource.Rules -> "rule"; is Resource.Trigger -> "trigger"; is Resource.Flow -> "workflow" }
            zip.putNextEntry(ZipEntry("${r.id}.$ext.json")); zip.write(ResourceCodec.encode(r).toByteArray()); zip.closeEntry()
        } }
    }
    companion object {
        fun readBounded(input: InputStream, limit: Int): ByteArray {
            val out = ByteArrayOutputStream(); val buffer = ByteArray(8192)
            while (true) { val count = input.read(buffer); if (count < 0) break; require(out.size() + count <= limit) { "File exceeds limit" }; out.write(buffer, 0, count) }
            return out.toByteArray()
        }
    }
}
