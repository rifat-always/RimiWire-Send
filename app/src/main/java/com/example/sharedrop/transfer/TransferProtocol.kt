package com.example.sharedrop.transfer

import com.example.sharedrop.core.SecurityUtils
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import javax.crypto.SecretKey

/**
 * Framed binary wire protocol over local TCP sockets:
 * 1. Plaintext HandshakeFrame (JSON): protocolVersion, deviceId, deviceName, sessionId,
 *    pairingToken (one-time), ephemeral ECDH P-256 X.509 public key (Base64).
 * 2. Both sides derive independent per-session AES-256-GCM key bound to pairingToken + ECDH secret.
 * 3. Every subsequent control message and 64 KB file chunk is AES-256-GCM encrypted
 *    with a fresh random 96-bit IV per frame and 128-bit authentication tag.
 */
object TransferProtocol {

    const val PROTOCOL_VERSION = 1
    const val CHUNK_SIZE = 64 * 1024 // 64 KB bounded buffer
    const val MAX_FRAME_BYTES = 2 * 1024 * 1024 // 2 MB hard safety cap per frame
    const val DEFAULT_PORT = 45880

    const val FRAME_JSON: Byte = 1
    const val FRAME_CHUNK: Byte = 2
    const val FRAME_FILE_END: Byte = 3
    const val FRAME_CANCEL: Byte = 4
    const val FRAME_PAUSE: Byte = 5
    const val FRAME_RESUME: Byte = 6

    fun writeRawJson(output: DataOutputStream, json: JSONObject) {
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_FRAME_BYTES) { "Handshake frame exceeds limit" }
        output.writeByte(FRAME_JSON.toInt())
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    fun readRawJson(input: DataInputStream): JSONObject {
        val type = input.readByte()
        require(type == FRAME_JSON) { "Expected JSON handshake frame" }
        val length = input.readInt()
        require(length in 1..MAX_FRAME_BYTES) { "Invalid handshake length: $length" }
        val buffer = ByteArray(length)
        input.readFully(buffer)
        return JSONObject(String(buffer, Charsets.UTF_8))
    }

    fun writeEncryptedFrame(output: DataOutputStream, key: SecretKey, type: Byte, payload: ByteArray) {
        val encrypted = SecurityUtils.encryptAesGcm(key, payload)
        require(encrypted.size <= MAX_FRAME_BYTES) { "Encrypted frame exceeds limit" }
        output.writeByte(type.toInt())
        output.writeInt(encrypted.size)
        output.write(encrypted)
        output.flush()
    }

    fun readEncryptedFrame(input: DataInputStream, key: SecretKey): Pair<Byte, ByteArray> {
        val type = input.readByte()
        val length = input.readInt()
        require(length in 1..MAX_FRAME_BYTES) { "Invalid encrypted frame length: $length" }
        val encrypted = ByteArray(length)
        input.readFully(encrypted)
        val plaintext = SecurityUtils.decryptAesGcm(key, encrypted)
        return type to plaintext
    }

    fun writeEncryptedJson(output: DataOutputStream, key: SecretKey, json: JSONObject) {
        writeEncryptedFrame(output, key, FRAME_JSON, json.toString().toByteArray(Charsets.UTF_8))
    }

    fun readEncryptedJson(input: DataInputStream, key: SecretKey): JSONObject {
        val (type, data) = readEncryptedFrame(input, key)
        require(type == FRAME_JSON) { "Expected encrypted JSON frame, got $type" }
        return JSONObject(String(data, Charsets.UTF_8))
    }
}
