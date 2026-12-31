package com.example.sharedrop.core

/**
 * Centralized error model for RimiWire Send with user-friendly messages and recovery actions.
 */
sealed class ShareDropError(
    open val title: String,
    open val message: String,
    open val recoveryHint: String,
    open val recoverable: Boolean = true
) {
    data object NoNearbyDevices : ShareDropError(
        title = "No nearby devices found",
        message = "Make sure the other device has RimiWire Send open on Receive mode.",
        recoveryHint = "Try scanning a QR code or switching to Wi-Fi Direct / Hotspot."
    )

    data object WifiUnavailable : ShareDropError(
        title = "Wi-Fi is turned off",
        message = "Local discovery and transfers require Wi-Fi radio to be enabled.",
        recoveryHint = "Enable Wi-Fi in Settings (no internet connection is needed)."
    )

    data class UnsupportedMethod(val methodName: String) : ShareDropError(
        title = "$methodName unavailable",
        message = "This device or Android version does not support $methodName.",
        recoveryHint = "RimiWire Send will automatically switch to an available connection method."
    )

    data class ConnectionTimeout(val peerName: String) : ShareDropError(
        title = "Connection timed out",
        message = "Could not reach $peerName before the timeout elapsed.",
        recoveryHint = "Move closer and verify both devices are on the same network."
    )

    data class PairingFailed(val reason: String) : ShareDropError(
        title = "Pairing failed",
        message = reason,
        recoveryHint = "Refresh the QR code on the receiver and try again."
    )

    data class InvalidQrCode(val reason: String) : ShareDropError(
        title = "Invalid QR code",
        message = reason,
        recoveryHint = "Scan a fresh RimiWire Send QR code from the receiving device."
    )

    data class ReceiverRejected(val peerName: String) : ShareDropError(
        title = "Transfer declined",
        message = "$peerName declined the incoming pairing or file transfer request.",
        recoveryHint = "Confirm with the recipient before resending."
    )

    data class InsufficientStorage(val requiredBytes: Long, val availableBytes: Long) : ShareDropError(
        title = "Not enough storage space",
        message = "Need ${FileUtils.formatBytes(requiredBytes)}, but only ${FileUtils.formatBytes(availableBytes)} is available.",
        recoveryHint = "Free up device storage or send fewer files."
    )

    data class PermissionDenied(val permissionLabel: String) : ShareDropError(
        title = "Permission required",
        message = "RimiWire Send needs $permissionLabel permission to perform this action.",
        recoveryHint = "Grant permission when prompted or enable it in App Settings."
    )

    data class FileReadFailure(val fileName: String) : ShareDropError(
        title = "Couldn't read file",
        message = "Unable to open $fileName from storage.",
        recoveryHint = "Verify the file still exists and re-select it."
    )

    data class NetworkInterrupted(val detail: String) : ShareDropError(
        title = "Connection interrupted",
        message = detail,
        recoveryHint = "Keep both devices nearby; RimiWire Send can retry or resume safely."
    )

    data class ChecksumMismatch(val fileName: String) : ShareDropError(
        title = "Integrity check failed",
        message = "SHA-256 verification failed for $fileName. Partial data was discarded.",
        recoveryHint = "Retry the transfer to receive an uncorrupted copy."
    )

    data object TransferCancelled : ShareDropError(
        title = "Transfer cancelled",
        message = "The transfer was cancelled before completion.",
        recoveryHint = "Tap Retry whenever you're ready to send again.",
        recoverable = true
    )

    data class WebShareFailure(val detail: String) : ShareDropError(
        title = "Web Share error",
        message = detail,
        recoveryHint = "Ensure your phone and browser are connected to the same Wi-Fi or hotspot."
    )

    data class Unknown(val detail: String) : ShareDropError(
        title = "Something went wrong",
        message = detail,
        recoveryHint = "Try again or restart the connection session."
    )
}
