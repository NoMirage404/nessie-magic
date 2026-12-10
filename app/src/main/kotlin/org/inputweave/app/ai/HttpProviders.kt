package org.inputweave.app.ai

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.inputweave.app.data.ResourceManager
import org.inputweave.core.*
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ProviderRegistry(private val local: () -> AiProvider) {
    private val adapters: Map<String, AiProvider> by lazy { listOf(OpenAiCompatible(), GeminiAdapter(), AnthropicAdapter()).associateBy { it.protocol } }
    fun get(protocol: String) = if (protocol == "local") local() else requireNotNull(adapters[protocol]) { "Unsupported protocol: $protocol" }
}

abstract class HttpProvider : AiProvider {
    private val client by lazy { OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS).connectionPool(ConnectionPool(1, 30, TimeUnit.SECONDS)).build() }
    protected fun endpoint(profile: ModelProfile, vararg path: String): HttpUrl {
        val base = profile.baseUrl.toHttpUrl()
        require(base.username.isEmpty() && base.password.isEmpty() && base.fragment == null && base.query == null) { "Base URL cannot contain credentials, query or fragment" }
        require(base.isHttps || (profile.allowCleartextLocal && base.host in setOf("localhost", "127.0.0.1", "::1"))) { "HTTPS required (HTTP is allowed only for explicitly enabled loopback)" }
        require(profile.timeoutSeconds in 5..180 && profile.model.length <= 200)
        ResourceCodec.validate(profile.generation)
        val builder = base.newBuilder()
        if (!base.encodedPath.endsWith('/')) builder.addPathSegment("")
        path.forEach { builder.addPathSegment(it) }
        return builder.build()
    }
    protected suspend fun request(profile: ModelProfile, url: HttpUrl, secret: String?, body: JsonObject? = null, headers: Map<String, String> = emptyMap()): JsonObject {
        val builder = Request.Builder().url(url).header("Accept", "application/json")
        if (!secret.isNullOrBlank()) builder.header("Authorization", "Bearer $secret")
        headers.forEach { (k, v) -> builder.header(k, v) }
        if (body != null) builder.post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        val call = client.newCall(builder.build())
        org.inputweave.app.input.DebugMetrics.requests.incrementAndGet()
        call.timeout().timeout(profile.timeoutSeconds.toLong(), TimeUnit.SECONDS)
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isActive) return
                    val message = when (e) {
                        is UnknownHostException -> "无法找到 AI 服务，请检查网络和 API 地址"
                        is ConnectException -> "无法连接 AI 服务，请检查网络和服务是否可用"
                        is InterruptedIOException -> "AI 请求超时，请稍后重试"
                        else -> "AI 网络请求失败，请检查网络和连接设置"
                    }
                    continuation.resumeWithException(IOException(message))
                }
                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching { response.use {
                        require(it.isSuccessful) { "API HTTP ${it.code}. Check URL, credentials, quota and protocol." }
                        val bytes = ResourceManager.readBounded(requireNotNull(it.body).byteStream(), 1_048_576)
                        ResourceCodec.json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
                    } }
                    if (continuation.isActive) result.fold({ continuation.resume(it) }, { continuation.resumeWithException(it) })
                }
            })
        }
    }
    protected fun checked(text: String): String { require(text.isNotBlank() && text.length <= MAX_TEXT) { "Model returned empty or oversized output" }; return text }
}

class OpenAiCompatible : HttpProvider() {
    override val protocol = "openai-chat"
    override suspend fun complete(profile: ModelProfile, secret: String?, style: StyleCard, text: String): String {
        val g = style.generation
        val body = buildJsonObject {
            put("model", profile.model); put("stream", false); put("temperature", g.temperature); put("top_p", g.topP); put("max_tokens", g.maxTokens)
            putJsonArray("messages") {
                add(buildJsonObject { put("role", "system"); put("content", style.systemPrompt) })
                style.examples.forEach { example ->
                    add(buildJsonObject { put("role", "user"); put("content", example.input) })
                    add(buildJsonObject { put("role", "assistant"); put("content", example.output) })
                }
                add(buildJsonObject { put("role", "user"); put("content", text) })
            }
        }
        return checked(request(profile, endpoint(profile, "chat", "completions"), secret, body)["choices"]!!.jsonArray.first().jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content)
    }
    override suspend fun models(profile: ModelProfile, secret: String?) = request(profile, endpoint(profile, "models"), secret)["data"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }
}

class GeminiAdapter : HttpProvider() {
    override val protocol = "gemini"
    override suspend fun complete(profile: ModelProfile, secret: String?, style: StyleCard, text: String): String {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { add(buildJsonObject { put("text", style.systemPrompt) }) } }
            putJsonArray("contents") {
                style.examples.forEach { e -> listOf("user" to e.input, "model" to e.output).forEach { (role, content) -> add(buildJsonObject { put("role", role); putJsonArray("parts") { add(buildJsonObject { put("text", content) }) } }) } }
                add(buildJsonObject { put("role", "user"); putJsonArray("parts") { add(buildJsonObject { put("text", text) }) } })
            }
            putJsonObject("generationConfig") { put("temperature", style.generation.temperature); put("topP", style.generation.topP); put("maxOutputTokens", style.generation.maxTokens) }
        }
        val id = profile.model.removePrefix("models/")
        val response = request(profile, endpoint(profile, "models", "$id:generateContent"), null, body, mapOf("x-goog-api-key" to (secret ?: "")))
        return checked(response["candidates"]!!.jsonArray.first().jsonObject["content"]!!.jsonObject["parts"]!!.jsonArray.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() })
    }
    override suspend fun models(profile: ModelProfile, secret: String?) = request(profile, endpoint(profile, "models"), null, headers = mapOf("x-goog-api-key" to (secret ?: "")))["models"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content.removePrefix("models/") }
}

class AnthropicAdapter : HttpProvider() {
    override val protocol = "anthropic"
    private fun headers(secret: String?) = mapOf("x-api-key" to (secret ?: ""), "anthropic-version" to "2023-06-01")
    override suspend fun complete(profile: ModelProfile, secret: String?, style: StyleCard, text: String): String {
        val body = buildJsonObject {
            put("model", profile.model); put("system", style.systemPrompt); put("max_tokens", style.generation.maxTokens); put("temperature", style.generation.temperature); put("top_p", style.generation.topP)
            putJsonArray("messages") {
                style.examples.forEach { e -> listOf("user" to e.input, "assistant" to e.output).forEach { (role, content) -> add(buildJsonObject { put("role", role); put("content", content) }) } }
                add(buildJsonObject { put("role", "user"); put("content", text) })
            }
        }
        return checked(request(profile, endpoint(profile, "messages"), null, body, headers(secret))["content"]!!.jsonArray.filter { it.jsonObject["type"]?.jsonPrimitive?.content == "text" }.joinToString("") { it.jsonObject["text"]!!.jsonPrimitive.content })
    }
    override suspend fun models(profile: ModelProfile, secret: String?) = request(profile, endpoint(profile, "models"), null, headers = headers(secret))["data"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }
}
