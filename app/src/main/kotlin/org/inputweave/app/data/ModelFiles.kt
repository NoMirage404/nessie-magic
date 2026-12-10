package org.inputweave.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.inputweave.core.ResourceCodec
import java.util.UUID

@Serializable data class ModelFile(val id: String, val name: String, val uri: String, val bytes: Long)
class ModelFiles(private val context: Context) {
    private val prefs = context.getSharedPreferences("model-files", Context.MODE_PRIVATE)
    fun list(): List<ModelFile> = ResourceCodec.json.decodeFromString(prefs.getString("models", "[]")!!)
    fun add(uri: Uri): ModelFile {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        var name = "model"; var bytes = -1L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) { name = c.getString(0); bytes = c.getLong(1) }
        }
        val existing = list()
        val reference = uri.toString()
        val id = existing.firstOrNull { it.uri == reference }?.id ?: UUID.randomUUID().toString()
        val entry = ModelFile(id, name, reference, bytes)
        prefs.edit().putString("models", ResourceCodec.json.encodeToString(existing.filterNot { it.uri == reference } + entry)).apply()
        return entry
    }
    fun remove(id: String) {
        val old = list(); val model = old.firstOrNull { it.id == id } ?: return
        prefs.edit().putString("models", ResourceCodec.json.encodeToString(old.filterNot { it.id == id })).apply()
        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(model.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
}
