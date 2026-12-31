package com.example.sharedrop.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object PermissionHelper {

    fun requiredDiscoveryPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun requiredNotificationPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            emptyArray()
        }
    }

    fun hasDiscoveryPermission(context: Context): Boolean {
        return requiredDiscoveryPermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return requiredNotificationPermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun discoveryRationale(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            "RimiWire Send needs Nearby Wi-Fi Devices permission to discover Android phones via Wi-Fi Direct and Local-Only Hotspot. Your location is never collected."
        } else {
            "Android 12 and below require Location permission for Wi-Fi Direct peer discovery. RimiWire Send never tracks or stores your GPS location."
        }
    }

    const val CAMERA_RATIONALE =
        "Camera access is used solely on-device to scan temporary RimiWire Send QR pairing codes."

    const val NOTIFICATION_RATIONALE =
        "Notifications keep you updated on transfer progress and incoming file requests while the app runs in the background."
}
