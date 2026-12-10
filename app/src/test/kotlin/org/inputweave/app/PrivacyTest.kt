package org.inputweave.app

import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import org.inputweave.app.input.EditorPrivacy
import org.inputweave.app.data.ResourceManager
import org.inputweave.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PrivacyTest {
    @Test fun allPasswordTypesArePrivate() {
        listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD).forEach {
            assertTrue(EditorPrivacy.sensitiveType(InputType.TYPE_CLASS_TEXT or it))
        }
        assertTrue(EditorPrivacy.sensitiveType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertFalse(EditorPrivacy.sensitiveType(InputType.TYPE_CLASS_TEXT))
    }
    @Test fun editorPrivacyFlagBlocksProcessing() { assertTrue(EditorPrivacy.privateEditor(EditorInfo().apply { imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING })) }
    @Test fun excludedAppNeverReadable() { val node=AccessibilityNodeInfo.obtain().apply { packageName="excluded";isEditable=true;isFocused=true;isEnabled=true;isVisibleToUser=true };assertFalse(EditorPrivacy.readable(node,setOf("excluded"),emptySet(),"self")) }
    @Test fun bundledResourcesValidateAndResolveDependencies() { val manager=ResourceManager(RuntimeEnvironment.getApplication()); val all=manager.all();assertTrue(all.size >= 7);ResourceCodec.validateDependencies(all) }
    @Test(expected=IllegalArgumentException::class) fun zipTraversalRejectedBeforeExtraction() {
        val out=ByteArrayOutputStream();ZipOutputStream(out).use{it.putNextEntry(ZipEntry("../evil.style.json"));it.write("{}".toByteArray());it.closeEntry()}
        ResourceManager(RuntimeEnvironment.getApplication()).readImport(out.toByteArray().inputStream(),true)
    }
    @Test(expected=IllegalArgumentException::class) fun codeInPackRejected() {
        val out=ByteArrayOutputStream();ZipOutputStream(out).use{it.putNextEntry(ZipEntry("code.dex"));it.write(byteArrayOf(1));it.closeEntry()}
        ResourceManager(RuntimeEnvironment.getApplication()).readImport(out.toByteArray().inputStream(),true)
    }
    @Test fun packRoundTripIsDeclarative() { val m=ResourceManager(RuntimeEnvironment.getApplication());val out=ByteArrayOutputStream();m.exportPack(m.all(),out);val all=m.readImport(out.toByteArray().inputStream(),true);assertEquals(m.all().toSet(),all.toSet());assertFalse(out.toString().contains("apiKey")) }
    private fun packWithPrefix(prefix: (ZipOutputStream) -> Unit): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            prefix(zip)
            zip.putNextEntry(ZipEntry("safe.style.json"))
            zip.write(ResourceCodec.encode(Resource.Style(StyleCard(id="safe", name="safe", systemPrompt="test"))).toByteArray())
            zip.closeEntry()
        }
        return out.toByteArray()
    }
    @Test(expected=IllegalArgumentException::class) fun directoryPayloadRejectedWithoutDraining() {
        val bytes = packWithPrefix { it.putNextEntry(ZipEntry("folder/")); it.write(ByteArray(2_000_000)); it.closeEntry() }
        ResourceManager(RuntimeEnvironment.getApplication()).readImport(bytes.inputStream(), true)
    }
    @Test(expected=IllegalArgumentException::class) fun directoryEntriesCountTowardPackLimit() {
        val bytes = packWithPrefix { zip -> repeat(64) { zip.putNextEntry(ZipEntry("dir$it/")); zip.closeEntry() } }
        ResourceManager(RuntimeEnvironment.getApplication()).readImport(bytes.inputStream(), true)
    }
    @Test(expected=IllegalArgumentException::class) fun windowsDrivePathRejected() {
        val bytes = packWithPrefix { it.putNextEntry(ZipEntry("C:/folder/")); it.closeEntry() }
        ResourceManager(RuntimeEnvironment.getApplication()).readImport(bytes.inputStream(), true)
    }
}
