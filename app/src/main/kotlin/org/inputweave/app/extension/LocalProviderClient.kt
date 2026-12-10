package org.inputweave.app.extension

import android.content.*
import android.content.pm.PackageManager
import android.os.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import kotlinx.serialization.encodeToString
import org.inputweave.app.WeaveApp
import org.inputweave.app.input.DebugMetrics
import org.inputweave.core.*
import org.inputweave.extension.ILocalCallback
import org.inputweave.extension.ILocalProvider
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class LocalProviderClient(private val app: WeaveApp) : AiProvider {
    override val protocol = "local"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()
    private var connection: ServiceConnection? = null
    private var bound: ILocalProvider? = null
    private var component: ComponentName? = null
    private var idle: Job? = null
    private var activeRequest: String? = null
    private var activeJob: Job? = null
    private val grantedUris = mutableSetOf<android.net.Uri>()
    private var observingLock = false
    private val lockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) { release() }
    }

    private suspend fun connect(profile: ModelProfile): ILocalProvider = withContext(Dispatchers.Main.immediate) {
        val target = requireNotNull(profile.localComponent?.let(ComponentName::unflattenFromString)) { "Select an approved extension component" }
        require(app.settings.extensionPin(target.flattenToString()) == certificate(app, target)) { "Extension is not approved or its signing certificate changed" }
        if (target == component && bound?.asBinder()?.isBinderAlive == true) return@withContext bound!!
        release()
        val remote = withTimeout(5000) { suspendCancellableCoroutine<ILocalProvider> { continuation ->
            val c = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName, service: IBinder) {
                    if (continuation.isActive) continuation.resume(ILocalProvider.Stub.asInterface(service))
                }
                override fun onServiceDisconnected(name: ComponentName) { bound = null; DebugMetrics.localModel = "已断开" }
                override fun onNullBinding(name: ComponentName) { if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Extension rejected binding")) }
                override fun onBindingDied(name: ComponentName) { bound = null }
            }
            connection = c; component = target
            continuation.invokeOnCancellation { scope.launch { if (connection === c) release() } }
            if (!app.bindService(Intent(ACTION).setComponent(target), c, Context.BIND_AUTO_CREATE)) {
                connection = null; component = null; continuation.resumeWithException(IllegalStateException("Cannot bind extension"))
            }
        } }
        val version = try { withContext(Dispatchers.IO) { remote.apiVersion() } } catch (e: Exception) { release(); throw e }
        if (version != 1) { release(); error("Incompatible local provider API") }
        bound = remote; remote
            .also {
                if (!observingLock) {
                    if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(lockReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF), Context.RECEIVER_NOT_EXPORTED)
                    else app.registerReceiver(lockReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
                    observingLock = true
                }
            }
    }
    override suspend fun complete(profile: ModelProfile, secret: String?, style: StyleCard, text: String): String = withContext(Dispatchers.Main.immediate) { lock.withLock {
        idle?.cancel()
        require(profile.threads in 1..4 && profile.contextLength in 256..8192)
        require(!(app.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked)) { "Device is locked" }
        val remote = connect(profile)
        if (app.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) { release(); error("Device is locked") }
        activeJob = currentCoroutineContext()[Job]
        val id = UUID.randomUUID().toString(); activeRequest = id
        val limits = Bundle().apply {
            putInt("threads", profile.threads); putInt("contextLength", profile.contextLength)
            putInt("maxTokens", style.generation.maxTokens.coerceAtMost(profile.contextLength))
            putDouble("temperature", style.generation.temperature); putDouble("topP", style.generation.topP)
            putLong("idleUnloadMs", 30_000); putBoolean("releaseOnLock", true)
            putLong("timeoutMs", profile.timeoutSeconds.coerceIn(5, 180) * 1000L)
            putString("examplesJson", ResourceCodec.json.encodeToString(style.examples))
        }
        app.modelFiles.list().firstOrNull { it.id == profile.model }?.let { model ->
            val uri = android.net.Uri.parse(model.uri)
            app.grantUriPermission(requireNotNull(component).packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            grantedUris.add(uri)
            limits.putString("modelUri", model.uri); limits.putString("modelName", model.name); limits.putLong("modelBytes", model.bytes)
        }
        DebugMetrics.localModel = "按需推理"
        try {
            withTimeout(profile.timeoutSeconds.coerceIn(5, 180) * 1000L) {
                suspendCancellableCoroutine { continuation ->
                    val delivered = java.util.concurrent.atomic.AtomicBoolean(false)
                    continuation.invokeOnCancellation { runCatching { remote.cancel(id) } }
                    remote.generate(id, profile.model, style.systemPrompt, text, limits, object : ILocalCallback.Stub() {
                        override fun onResult(requestId: String?, output: String?) {
                            if (requestId == id && continuation.isActive && delivered.compareAndSet(false, true)) {
                                if (output != null && output.length in 1..MAX_TEXT) continuation.resume(output)
                                else continuation.resumeWithException(IllegalArgumentException("Invalid local output"))
                            }
                        }
                        override fun onError(requestId: String?, code: Int, safeMessage: String?) {
                            if (requestId == id && continuation.isActive && delivered.compareAndSet(false, true)) continuation.resumeWithException(IllegalStateException("Local inference failed (code $code). No online fallback."))
                        }
                    })
                }
            }
        } finally {
            if (activeRequest == id) {
                activeRequest = null; activeJob = null
                DebugMetrics.localModel = "等待卸载"
                idle = scope.launch { delay(30_000); release() }
            }
        }
    } }
    override suspend fun models(profile: ModelProfile, secret: String?): List<String> = lock.withLock {
        try {
            val remote = connect(profile)
            val json = withContext(Dispatchers.IO) { remote.modelsJson() }
            require(json.length <= 65_536)
            ResourceCodec.json.parseToJsonElement(json).jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content }
        } finally { idle = scope.launch { delay(30_000); release() } }
    }
    fun release() {
        idle?.cancel(); idle = null
        activeRequest?.let { runCatching { bound?.cancel(it) } }; activeRequest = null
        val job = activeJob; activeJob = null; job?.cancel(CancellationException("Local provider released"))
        runCatching { bound?.unload() }
        connection?.let { runCatching { app.unbindService(it) } }
        grantedUris.forEach { app.revokeUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }; grantedUris.clear()
        connection = null; bound = null; component = null; DebugMetrics.localModel = "未加载"
        if (observingLock) { runCatching { app.unregisterReceiver(lockReceiver) }; observingLock = false }
    }
    companion object {
        const val ACTION = "org.inputweave.LOCAL_PROVIDER_V1"

        fun discover(context: Context): List<ComponentName> = context.packageManager.queryIntentServices(Intent(ACTION), PackageManager.GET_META_DATA)
            .map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }

        fun certificate(context: Context, component: ComponentName): String {
            val signatures = context.packageManager.getPackageInfo(component.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners
            require(!signatures.isNullOrEmpty() && signatures.size == 1) { "扩展必须只有一个签名者" }
            return MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }
}
