package com.example.sharedrop.pairing

import android.graphics.Bitmap
import android.graphics.Color
import com.example.sharedrop.core.NetworkUtils
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.domain.PairingPayload
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject

/**
 * Real ZXing QR code generation, decoding from CameraX YUV frames,
 * and strict payload validation (blocks expired, malformed, or non-local payloads).
 */
object QrCodeUtils {

    private const val PAYLOAD_SCHEME = "sharedrop://pair"
    private const val MAX_QR_LENGTH = 2048

    fun encodePayload(payload: PairingPayload): String {
        val json = JSONObject().apply {
            put("v", payload.protocolVersion)
            put("s", payload.sessionId)
            put("h", payload.host)
            put("p", payload.port)
            put("t", payload.token)
            put("e", payload.expiresAtEpochMs)
            put("n", payload.deviceName.take(36))
            put("m", payload.method.name)
        }
        return "$PAYLOAD_SCHEME?data=${java.net.URLEncoder.encode(json.toString(), "UTF-8")}"
    }

    fun decodeAndValidatePayload(
        rawContent: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<PairingPayload> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_QR_LENGTH) {
            return Result.failure(IllegalArgumentException("QR code payload is empty or too large."))
        }
        if (!trimmed.startsWith("$PAYLOAD_SCHEME?data=")) {
            return Result.failure(IllegalArgumentException("Not a valid RimiWire Send pairing QR code."))
        }
        return runCatching {
            val encodedJson = trimmed.substringAfter("?data=")
            val jsonStr = java.net.URLDecoder.decode(encodedJson, "UTF-8")
            val json = JSONObject(jsonStr)
            val version = json.getInt("v")
            require(version == PairingPayload.CURRENT_PROTOCOL_VERSION) {
                "Incompatible RimiWire Send protocol version ($version)."
            }
            val sessionId = json.getString("s")
            val host = json.getString("h")
            val port = json.getInt("p")
            val token = json.getString("t")
            val expiresAt = json.getLong("e")
            val deviceName = json.optString("n", "Nearby Device").take(36)
            val method = runCatching { ConnectionMethod.valueOf(json.optString("m")) }
                .getOrDefault(ConnectionMethod.LOCAL_WIFI)

            require(sessionId.length >= 8) { "Invalid session identifier." }
            require(token.length >= 12) { "Invalid pairing token." }
            require(port in 1024..65535) { "Invalid port number." }
            require(NetworkUtils.isPrivateLanIp(host)) {
                "QR endpoint must be a local private network address."
            }
            require(nowMs <= expiresAt) {
                "This QR pairing code has expired. Generate a fresh QR on the receiver."
            }

            PairingPayload(
                protocolVersion = version,
                sessionId = sessionId,
                host = host,
                port = port,
                token = token,
                expiresAtEpochMs = expiresAt,
                deviceName = deviceName,
                method = method
            )
        }
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    fun decodeYuvFrame(
        yPlaneBytes: ByteArray,
        width: Int,
        height: Int
    ): String? {
        return try {
            val source = PlanarYUVLuminanceSource(
                yPlaneBytes, width, height,
                0, 0, width, height,
                false
            )
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            val reader = MultiFormatReader().apply {
                setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
            }
            reader.decode(bitmap).text
        } catch (_: Exception) {
            null
        }
    }
}
