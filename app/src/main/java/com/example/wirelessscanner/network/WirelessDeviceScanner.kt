package com.example.wirelessscanner.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class DiscoveredDevice(
    val ipAddress: String,
    val hostName: String,
    val isGateway: Boolean,
    val isSelf: Boolean
)

data class NetworkContextInfo(
    val isWifiConnected: Boolean,
    val phoneIpv4: String,
    val gatewayIp: String,
    val subnetPrefix: String
)

object WirelessDeviceScanner {

    private val commonPorts = listOf(80, 443, 554, 8008, 8080, 9100, 62078)

    fun getNetworkContext(context: Context): NetworkContextInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = cm.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val lp = activeNetwork?.let { cm.getLinkProperties(it) }

        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        var ipv4: String? = null
        lp?.linkAddresses?.forEach { linkAddr ->
            val addr = linkAddr.address
            if (!addr.isLoopbackAddress && addr is Inet4Address) {
                if (ipv4 == null) ipv4 = addr.hostAddress
            }
        }

        if (ipv4 == null) {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val ipInt = wm.connectionInfo?.ipAddress ?: 0
            if (ipInt != 0) {
                ipv4 = "${ipInt and 0xff}.${ipInt shr 8 and 0xff}.${ipInt shr 16 and 0xff}.${ipInt shr 24 and 0xff}"
            }
        }

        val gateway = lp?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
            ?: ipv4?.let { guessGateway(it) }
            ?: "192.168.1.1"

        val prefix = ipv4?.let { toPrefix(it) } ?: toPrefix(gateway)

        return NetworkContextInfo(
            isWifiConnected = isWifi,
            phoneIpv4 = ipv4 ?: "Unavailable",
            gatewayIp = gateway,
            subnetPrefix = prefix
        )
    }

    suspend fun scanSubnet(
        subnetPrefix: String,
        phoneIp: String,
        gatewayIp: String,
        onProgress: (Float) -> Unit,
        onDeviceFound: (DiscoveredDevice) -> Unit
    ) = withContext(Dispatchers.IO) {
        val semaphore = Semaphore(32)
        val completed = AtomicInteger(0)

        coroutineScope {
            (1..254).map { lastOctet ->
                async {
                    semaphore.withPermit {
                        val ip = "$subnetPrefix.$lastOctet"
                        val reachable = when {
                            ip == phoneIp -> true
                            ip == gatewayIp -> true
                            else -> probeIp(ip)
                        }
                        if (reachable) {
                            val resolvedName = resolveHostLabel(ip, phoneIp, gatewayIp)
                            onDeviceFound(
                                DiscoveredDevice(
                                    ipAddress = ip,
                                    hostName = resolvedName,
                                    isGateway = ip == gatewayIp,
                                    isSelf = ip == phoneIp
                                )
                            )
                        }
                        val done = completed.incrementAndGet()
                        onProgress(done / 254f)
                    }
                }
            }.awaitAll()
        }
    }

    private fun probeIp(ip: String): Boolean {
        try {
            val address = InetAddress.getByName(ip)
            if (address.isReachable(220)) {
                return true
            }
        } catch (_: Exception) {
        }
        for (port in commonPorts) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(ip, port), 140)
                    return true
                }
            } catch (_: Exception) {
            }
        }
        return false
    }

    private fun resolveHostLabel(ip: String, phoneIp: String, gatewayIp: String): String {
        if (ip == phoneIp) return "This Android Phone"
        if (ip == gatewayIp) return "Wi-Fi Router / Gateway"
        return try {
            val host = InetAddress.getByName(ip).canonicalHostName
            if (!host.isNullOrBlank() && host != ip) host else "Wireless Device"
        } catch (_: Exception) {
            "Wireless Device"
        }
    }

    private fun guessGateway(ip: String): String {
        val parts = ip.split(".")
        return if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}.1" else "192.168.1.1"
    }

    private fun toPrefix(ip: String): String {
        val parts = ip.split(".")
        return if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}" else "192.168.1"
    }
}
