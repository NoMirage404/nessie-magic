package org.inputweave.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.inputweave.core.ResourceCodec
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@Serializable data class Catalog(val schemaVersion: Int, val name: String, val entries: List<CatalogEntry>)
@Serializable data class CatalogEntry(val name: String, val url: String, val sha256: String, val version: String, val zip: Boolean = false)
/** Constructed only for a user-initiated repository action. No scheduled or startup network. */
class CommunityClient {
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(45, TimeUnit.SECONDS).build()
    private suspend fun bytes(url: String, limit: Int) = withContext(Dispatchers.IO) {
        val parsed = url.toHttpUrl()
        require(parsed.isHttps && parsed.username.isEmpty() && parsed.password.isEmpty()) { "Repository requires HTTPS without credentials" }
        client.newCall(Request.Builder().url(parsed).build()).execute().use { response ->
            require(response.isSuccessful) { "Repository HTTP ${response.code}" }
            ResourceManager.readBounded(requireNotNull(response.body).byteStream(), limit)
        }
    }
    suspend fun catalog(url: String): Catalog = ResourceCodec.json.decodeFromString<Catalog>(bytes(url, 262_144).toString(Charsets.UTF_8)).also {
        require(it.schemaVersion == 1 && it.entries.size <= 256)
    }
    suspend fun download(entry: CatalogEntry): ByteArray {
        require(entry.sha256.matches(Regex("[a-fA-F0-9]{64}")))
        val bytes = bytes(entry.url, 8_388_608)
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        require(sha.equals(entry.sha256, true)) { "Resource checksum mismatch" }
        return bytes
    }
}
