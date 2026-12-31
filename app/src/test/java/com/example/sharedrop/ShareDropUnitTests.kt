package com.example.sharedrop

import com.example.sharedrop.core.FileUtils
import com.example.sharedrop.core.NetworkUtils
import com.example.sharedrop.core.SecurityUtils
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.FileCategory
import com.example.sharedrop.domain.PairingPayload
import com.example.sharedrop.domain.RetryPolicy
import com.example.sharedrop.pairing.QrCodeUtils
import com.example.sharedrop.update.AppUpdateManager
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareDropUnitTests {

    @Test
    fun sanitizeFileName_blocksPathTraversalAndInvalidChars() {
        assertEquals("secret.txt", FileUtils.sanitizeFileName("../../etc/secret.txt"))
        assertEquals("file_name.pdf", FileUtils.sanitizeFileName("file:name.pdf"))
        assertTrue(FileUtils.sanitizeFileName("   ").startsWith("file_"))
    }

    @Test
    fun resolveConfinedFile_staysInsideBaseDirectory() {
        val base = java.nio.file.Files.createTempDirectory("sharedrop_test_").toFile()
        try {
            val resolved = FileUtils.resolveConfinedFile(base, "../../escape.bin")
            assertTrue(FileUtils.isPathConfined(base, resolved))
            assertEquals("escape.bin", resolved.name)
        } finally {
            base.deleteRecursively()
        }
    }

    @Test
    fun classifyCategory_mapsCommonExtensions() {
        assertEquals(FileCategory.PHOTOS, FileUtils.classifyCategory("holiday.JPG", null))
        assertEquals(FileCategory.VIDEOS, FileUtils.classifyCategory("clip.mp4", "video/mp4"))
        assertEquals(FileCategory.AUDIO, FileUtils.classifyCategory("song.flac", null))
        assertEquals(FileCategory.APKS, FileUtils.classifyCategory("app.apk", null))
        assertEquals(FileCategory.ARCHIVES, FileUtils.classifyCategory("bundle.zip", null))
        assertEquals(FileCategory.DOCUMENTS, FileUtils.classifyCategory("notes.pdf", null))
    }

    @Test
    fun sha256_producesConsistentHexDigest() {
        val data = "RimiWire Send offline transfer payload".toByteArray()
        val digestA = FileUtils.computeSha256(ByteArrayInputStream(data))
        val digestB = FileUtils.computeSha256(ByteArrayInputStream(data))
        assertEquals(64, digestA.length)
        assertEquals(digestA, digestB)
    }

    @Test
    fun qrPayload_roundTripsAndRejectsExpiredOrPublicIp() {
        val now = 1_700_000_000_000L
        val valid = PairingPayload(
            sessionId = "session12345678",
            host = "192.168.1.42",
            port = 45880,
            token = "tok_1234567890abcdef",
            expiresAtEpochMs = now + 60_000L,
            deviceName = "Pixel Test",
            method = ConnectionMethod.LOCAL_WIFI
        )
        val encoded = QrCodeUtils.encodePayload(valid)
        val decoded = QrCodeUtils.decodeAndValidatePayload(encoded, nowMs = now)
        assertTrue(decoded.isSuccess)
        assertEquals(valid.host, decoded.getOrThrow().host)
        assertEquals(valid.port, decoded.getOrThrow().port)

        // Expired QR must fail
        val expired = QrCodeUtils.decodeAndValidatePayload(encoded, nowMs = now + 120_000L)
        assertTrue(expired.isFailure)

        // Public IP QR must fail
        val publicPayload = valid.copy(host = "8.8.8.8")
        val publicDecoded = QrCodeUtils.decodeAndValidatePayload(
            QrCodeUtils.encodePayload(publicPayload),
            nowMs = now
        )
        assertTrue(publicDecoded.isFailure)
    }

    @Test
    fun ecdhAndAesGcm_roundTripEncryptsAndProducesMatchingSas() {
        val alice = SecurityUtils.generateEphemeralKeyPair()
        val bob = SecurityUtils.generateEphemeralKeyPair()
        val token = SecurityUtils.generatePairingToken()

        val aliceKey = SecurityUtils.deriveSessionKey(alice.private, bob.public.encoded, token)
        val bobKey = SecurityUtils.deriveSessionKey(bob.private, alice.public.encoded, token)

        assertEquals(SecurityUtils.deriveSasCode(aliceKey), SecurityUtils.deriveSasCode(bobKey))

        val plaintext = "Encrypted chunk #1".toByteArray()
        val encrypted = SecurityUtils.encryptAesGcm(aliceKey, plaintext)
        assertNotEquals(String(plaintext), String(encrypted))
        val decrypted = SecurityUtils.decryptAesGcm(bobKey, encrypted)
        assertArrayEquals(plaintext, decrypted)

        // Empty payload (used by FRAME_FILE_END and zero-byte files) must authenticate & decrypt
        val encryptedEmpty = SecurityUtils.encryptAesGcm(aliceKey, ByteArray(0))
        val decryptedEmpty = SecurityUtils.decryptAesGcm(bobKey, encryptedEmpty)
        assertArrayEquals(ByteArray(0), decryptedEmpty)

        val outBytes = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(outBytes).use { dos ->
            com.example.sharedrop.transfer.TransferProtocol.writeEncryptedFrame(
                dos,
                aliceKey,
                com.example.sharedrop.transfer.TransferProtocol.FRAME_FILE_END,
                ByteArray(0)
            )
        }
        val (frameType, framePayload) = java.io.DataInputStream(ByteArrayInputStream(outBytes.toByteArray())).use { dis ->
            com.example.sharedrop.transfer.TransferProtocol.readEncryptedFrame(dis, bobKey)
        }
        assertEquals(com.example.sharedrop.transfer.TransferProtocol.FRAME_FILE_END, frameType)
        assertArrayEquals(ByteArray(0), framePayload)
    }

    @Test
    fun retryPolicy_respectsMaxAttemptsAndBackoffCap() {
        val policy = RetryPolicy(maxAttempts = 3, initialDelayMs = 1000L, maxDelayMs = 3000L)
        assertTrue(policy.shouldRetry(0))
        assertTrue(policy.shouldRetry(2))
        assertFalse(policy.shouldRetry(3))
        assertEquals(1000L, policy.delayForAttempt(0))
        assertEquals(2000L, policy.delayForAttempt(1))
        assertEquals(3000L, policy.delayForAttempt(2))
    }

    @Test
    fun privateLanIp_detectsExpectedRanges() {
        assertTrue(NetworkUtils.isPrivateLanIp("192.168.43.1"))
        assertTrue(NetworkUtils.isPrivateLanIp("10.0.2.15"))
        assertTrue(NetworkUtils.isPrivateLanIp("172.16.1.10"))
        assertFalse(NetworkUtils.isPrivateLanIp("8.8.8.8"))
        assertFalse(NetworkUtils.isPrivateLanIp("not.an.ip"))
    }

    @Test
    fun appUpdateManager_comparesVersionsAndValidatesUrls() {
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.0", "1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0", "1.0.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.0.1", "1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.10", "1.2"))
        assertFalse(AppUpdateManager.isNewerVersion("invalid", "1.0"))

        val validUrl = "https://github.com/rifat-always/RimiWire-Send/releases/download/v1.0.1/app.apk"
        assertEquals(validUrl, AppUpdateManager.sanitizeUpdateUrl(validUrl))
        assertEquals(null, AppUpdateManager.sanitizeUpdateUrl("http://evil.example/app.apk"))
        assertEquals(null, AppUpdateManager.sanitizeUpdateUrl("https://github.com/other/repo/app.apk"))
    }

    @Test
    fun publicFolderLabel_mapsPhotosVideosAudioAndDownloads() {
        assertEquals("Gallery • Pictures/ShareDrop", FileUtils.publicFolderLabel("photo.png", "image/png"))
        assertEquals("Gallery • Movies/ShareDrop", FileUtils.publicFolderLabel("clip.mp4", "video/mp4"))
        assertEquals("Music/ShareDrop", FileUtils.publicFolderLabel("song.mp3", "audio/mpeg"))
        assertEquals("Downloads/ShareDrop", FileUtils.publicFolderLabel("doc.pdf", "application/pdf"))
        assertEquals("Gallery", FileUtils.publicShortFolder("photo.jpg", null))
        assertEquals("Downloads", FileUtils.publicShortFolder("archive.zip", null))
    }

    @Test
    fun textMessage_detectsUrlsAndPlainText() {
        val urlMsg = com.example.sharedrop.domain.ReceivedTextMessage(
            id = "1",
            text = "https://example.com/file",
            peerName = "Peer",
            peerDeviceId = "p1"
        )
        val noteMsg = com.example.sharedrop.domain.ReceivedTextMessage(
            id = "2",
            text = "Hello check this out https://example.com",
            peerName = "Peer",
            peerDeviceId = "p1"
        )
        assertTrue(urlMsg.isUrl)
        assertFalse(noteMsg.isUrl)
    }

    @Test
    fun pauseResumeFrames_roundTripEncrypted() {
        val alice = SecurityUtils.generateEphemeralKeyPair()
        val bob = SecurityUtils.generateEphemeralKeyPair()
        val token = SecurityUtils.generatePairingToken()
        val aliceKey = SecurityUtils.deriveSessionKey(alice.private, bob.public.encoded, token)
        val bobKey = SecurityUtils.deriveSessionKey(bob.private, alice.public.encoded, token)

        for (type in listOf(
            com.example.sharedrop.transfer.TransferProtocol.FRAME_PAUSE,
            com.example.sharedrop.transfer.TransferProtocol.FRAME_RESUME
        )) {
            val outBytes = java.io.ByteArrayOutputStream()
            java.io.DataOutputStream(outBytes).use { dos ->
                com.example.sharedrop.transfer.TransferProtocol.writeEncryptedFrame(dos, aliceKey, type, ByteArray(0))
            }
            val (decodedType, payload) = java.io.DataInputStream(ByteArrayInputStream(outBytes.toByteArray())).use { dis ->
                com.example.sharedrop.transfer.TransferProtocol.readEncryptedFrame(dis, bobKey)
            }
            assertEquals(type, decodedType)
            assertArrayEquals(ByteArray(0), payload)
        }
    }
}
