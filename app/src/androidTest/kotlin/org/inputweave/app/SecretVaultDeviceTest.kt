package org.inputweave.app

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.inputweave.app.data.SecretVault
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Actual Android Keystore tests; uses a synthetic value and never prints a stored credential. */
@RunWith(AndroidJUnit4::class)
class SecretVaultDeviceTest {
    @Test fun encryptedRoundTripUsesFreshNonceAndRejectsTampering() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = SecretVault(context)
        val prefs = context.getSharedPreferences("encrypted-secrets", Context.MODE_PRIVATE)
        val id = "instrumentation-only"
        val synthetic = "synthetic-device-test-value"
        try {
            vault.put(id, synthetic)
            assertEquals(synthetic, vault.get(id))
            val first = requireNotNull(prefs.getString(id, null))
            assertFalse(first.contains(synthetic))
            vault.put(id, synthetic)
            val second = requireNotNull(prefs.getString(id, null))
            assertNotEquals(first, second)
            val bytes = android.util.Base64.decode(second, android.util.Base64.NO_WRAP)
            bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
            prefs.edit().putString(id, android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)).commit()
            assertTrue(runCatching { vault.get(id) }.isFailure)
        } finally { vault.remove(id) }
        assertNull(vault.get(id))
    }
}
