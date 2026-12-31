package com.example.sharedrop.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket

object NetworkUtils {

    fun isWifiEnabled(context: Context): Boolean {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return try {
            wifi?.isWifiEnabled == true || getLocalIpAddress() != null
        } catch (_: SecurityException) {
            getLocalIpAddress() != null
        }
    }

    fun isConnectedToWifiOrLan(context: Context): Boolean {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return getLocalIpAddress() != null
        val caps = cm.getNetworkCapabilities(network) ?: return getLocalIpAddress() != null
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            getLocalIpAddress() != null
    }

    fun supportsLocalOnlyHotspot(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    /**
     * Returns the best reachable private IPv4 address for local LAN/P2P/hotspot binding.
     * Avoids loopback and virtual/cellular addresses.
     */
    fun getLocalIpAddress(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = mutableListOf<Pair<Int, String>>()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val name = iface.name.lowercase()
                val priority = when {
                    name.startsWith("wlan") -> 1
                    name.startsWith("ap") || name.startsWith("swlan") -> 2
                    name.startsWith("p2p") -> 3
                    name.startsWith("eth") -> 4
                    else -> 5
                }
                for (addr in iface.inetAddresses) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val ip = addr.hostAddress ?: continue
                        if (isPrivateLanIp(ip)) {
                            candidates.add(priority to ip)
                        }
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second
        } catch (_: Exception) {
            null
        }
    }

    fun isPrivateLanIp(ip: String): Boolean {
        val parts = ip.split(".")
        if (parts.size != 4) return false
        val a = parts[0].toIntOrNull() ?: return false
        val b = parts[1].toIntOrNull() ?: return false
        return a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 169 && b == 254)
    }

    fun findAvailablePort(preferredPort: Int = 45880): Int {
        return try {
            ServerSocket(preferredPort).use { it.localPort }
        } catch (_: Exception) {
            try {
                ServerSocket(0).use { it.localPort }
            } catch (_: Exception) {
                preferredPort
            }
        }
    }
}
