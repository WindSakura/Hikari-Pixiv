package moe.huiguang.pixiv.data.sync

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncCryptoTest {

    @Test
    fun encryptAndDecrypt_roundTripSucceedsAndProducesFreshCiphertext() {
        val secret = """{"accounts":[{"uid":"123","refresh":"secret-token-xyz"}]}"""
        val pass = "correct-horse-battery-staple"
        val enc1 = SyncCrypto.encrypt(secret, pass, "secrets.enc.json")
        val enc2 = SyncCrypto.encrypt(secret, pass, "secrets.enc.json")

        assertTrue(SyncCrypto.isEncryptedEnvelope(enc1))
        assertFalse(enc1.contains("secret-token-xyz"))
        assertFalse(enc1.contains(pass))
        assertNotEquals(enc1, enc2)

        assertEquals(secret, SyncCrypto.decrypt(enc1, pass, "secrets.enc.json"))
        assertEquals(secret, SyncCrypto.decrypt(enc2, pass, "secrets.enc.json"))
    }

    @Test(expected = SyncDecryptionException::class)
    fun decrypt_wrongPassphraseThrowsWithoutLeakingSecret() {
        val enc = SyncCrypto.encrypt("""{"token":"abc"}""", "right-pass", "secrets.enc.json")
        SyncCrypto.decrypt(enc, "wrong-pass", "secrets.enc.json")
    }

    @Test(expected = SyncDecryptionException::class)
    fun decrypt_swappedModuleNameFailsAadVerification() {
        val enc = SyncCrypto.encrypt("""{"k":"v"}""", "pass-1234", "settings.json")
        SyncCrypto.decrypt(enc, "pass-1234", "secrets.enc.json")
    }

    @Test(expected = SyncDecryptionException::class)
    fun decrypt_tamperedCiphertextFails() {
        val enc = SyncCrypto.encrypt("""{"k":"v"}""", "pass-1234", "tags.json")
        val obj = JSONObject(enc)
        val ct = obj.getString("ct")
        val flipped = (if (ct[0] == 'A') 'B' else 'A') + ct.substring(1)
        obj.put("ct", flipped)
        SyncCrypto.decrypt(obj.toString(), "pass-1234", "tags.json")
    }

    @Test
    fun isEncryptedEnvelope_rejectsPlainJson() {
        assertFalse(SyncCrypto.isEncryptedEnvelope("""{"v":1,"favoriteTags":["art"]}"""))
        assertFalse(SyncCrypto.isEncryptedEnvelope("not-json"))
    }
}
