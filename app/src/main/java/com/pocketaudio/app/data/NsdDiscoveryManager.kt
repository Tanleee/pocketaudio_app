package com.pocketaudio.app.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.coroutines.resume

data class DiscoveredEndpoint(
    val serviceName: String,
    val host: String,
    val port: Int = 80
) {
    val hostWithPort: String
        get() = if (port == 80 || port <= 0) host else "$host:$port"
}

/**
 * Discovers the PocketAudio ESP32 over mDNS/NSD (`_http._tcp`, service name containing "PocketAudio"),
 * holding a [WifiManager.MulticastLock] while active.
 * - On Android 14+ (API 34+), uses `registerServiceInfoCallback`.
 * - On older Android versions, uses a sequential resolve queue with `resolveService` to avoid
 *   `FAILURE_ALREADY_ACTIVE`.
 */
class NsdDiscoveryManager(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager: NsdManager? =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager: WifiManager? =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val callbackExecutor = Executors.newSingleThreadExecutor()

    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var resolveQueueJob: Job? = null
    private val serviceCallbacks34 = ConcurrentHashMap<String, NsdManager.ServiceInfoCallback>()

    companion object {
        const val SERVICE_TYPE = "_http._tcp."
        const val TARGET_NAME_SUBSTRING = "PocketAudio"
        const val FALLBACK_MDNS_HOST = "musicplayer.local"
    }

    fun startDiscovery(onEndpointFound: (DiscoveredEndpoint) -> Unit) {
        stopDiscovery()
        acquireMulticastLock()

        val manager = nsdManager ?: return
        val resolveChannel = Channel<NsdServiceInfo>(Channel.UNLIMITED)

        // Sequential resolve queue for API < 34 (or fallback) to avoid FAILURE_ALREADY_ACTIVE
        resolveQueueJob = scope.launch {
            for (serviceInfo in resolveChannel) {
                if (!isActive) break
                val endpoint = resolveServiceSequentially(manager, serviceInfo)
                if (endpoint != null) {
                    onEndpointFound(endpoint)
                }
            }
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String?) {}

            override fun onServiceFound(service: NsdServiceInfo?) {
                val info = service ?: return
                val name = info.serviceName ?: ""
                if (!name.contains(TARGET_NAME_SUBSTRING, ignoreCase = true)) {
                    return
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    registerCallbackApi34(manager, info, onEndpointFound)
                } else {
                    resolveChannel.trySend(info)
                }
            }

            override fun onServiceLost(service: NsdServiceInfo?) {}

            override fun onDiscoveryStopped(serviceType: String?) {}

            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                stopDiscovery()
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
        }

        discoveryListener = listener
        try {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
        }
    }

    private fun registerCallbackApi34(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo,
        onEndpointFound: (DiscoveredEndpoint) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val key = serviceInfo.serviceName ?: return
        if (serviceCallbacks34.containsKey(key)) return

        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                serviceCallbacks34.remove(key)
            }

            override fun onServiceUpdated(info: NsdServiceInfo) {
                val hostAddress = extractIpv4OrHost(info) ?: return
                val port = if (info.port > 0) info.port else 80
                onEndpointFound(
                    DiscoveredEndpoint(
                        serviceName = info.serviceName ?: "PocketAudio ESP32",
                        host = hostAddress,
                        port = port
                    )
                )
            }

            override fun onServiceLost() {}

            override fun onServiceInfoCallbackUnregistered() {
                serviceCallbacks34.remove(key)
            }
        }

        serviceCallbacks34[key] = callback
        try {
            manager.registerServiceInfoCallback(serviceInfo, callbackExecutor, callback)
        } catch (_: Exception) {
            serviceCallbacks34.remove(key)
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveServiceSequentially(
        manager: NsdManager,
        serviceInfo: NsdServiceInfo
    ): DiscoveredEndpoint? {
        repeat(3) { attempt ->
            val result = suspendCancellableCoroutine<Pair<DiscoveredEndpoint?, Int>> { cont ->
                val resolveListener = object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {
                        if (cont.isActive) {
                            cont.resume(null to errorCode)
                        }
                    }

                    override fun onServiceResolved(resolvedInfo: NsdServiceInfo?) {
                        val hostAddr = resolvedInfo?.let { extractIpv4OrHost(it) }
                        val endpoint = if (hostAddr != null && resolvedInfo != null) {
                            DiscoveredEndpoint(
                                serviceName = resolvedInfo.serviceName ?: "PocketAudio ESP32",
                                host = hostAddr,
                                port = if (resolvedInfo.port > 0) resolvedInfo.port else 80
                            )
                        } else {
                            null
                        }
                        if (cont.isActive) {
                            cont.resume(endpoint to 0)
                        }
                    }
                }
                try {
                    manager.resolveService(serviceInfo, resolveListener)
                } catch (_: Exception) {
                    if (cont.isActive) {
                        cont.resume(null to -1)
                    }
                }
            }

            if (result.first != null) {
                return result.first
            }
            if (result.second == NsdManager.FAILURE_ALREADY_ACTIVE && attempt < 2) {
                delay(250L)
            } else {
                return null
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun extractIpv4OrHost(info: NsdServiceInfo): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val addresses = info.hostAddresses
            val ipv4 = addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull()
            if (ipv4 != null) {
                return ipv4.hostAddress
            }
        }
        val legacyHost = info.host
        return legacyHost?.hostAddress
    }

    fun stopDiscovery() {
        resolveQueueJob?.cancel()
        resolveQueueJob = null

        val manager = nsdManager
        if (manager != null) {
            discoveryListener?.let { listener ->
                try {
                    manager.stopServiceDiscovery(listener)
                } catch (_: Exception) {
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                for ((_, cb) in serviceCallbacks34) {
                    try {
                        manager.unregisterServiceInfoCallback(cb)
                    } catch (_: Exception) {
                    }
                }
                serviceCallbacks34.clear()
            }
        }
        discoveryListener = null
        releaseMulticastLock()
    }

    private fun acquireMulticastLock() {
        try {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("PocketAudioNsdLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Exception) {
        }
    }
}
