package com.pocketaudio.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.InetAddress
import java.net.Socket
import javax.net.SocketFactory

/**
 * Finds the active WiFi [Network] (`TRANSPORT_WIFI`) and provides a [SocketFactory] that routes
 * every OkHttp socket over WiFi instead of cellular data (4G/5G).
 */
class WifiNetworkBinder(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isWifiConnected = MutableStateFlow(checkCurrentWifiAvailable())
    val isWifiConnected: StateFlow<Boolean> = _isWifiConnected.asStateFlow()

    @Volatile
    private var currentWifiNetwork: Network? = findActiveWifiNetwork()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            currentWifiNetwork = network
            _isWifiConnected.value = true
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                currentWifiNetwork = network
                _isWifiConnected.value = true
            }
        }

        override fun onLost(network: Network) {
            if (currentWifiNetwork == network) {
                currentWifiNetwork = findActiveWifiNetwork()
            }
            _isWifiConnected.value = checkCurrentWifiAvailable()
        }
    }

    init {
        try {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            connectivityManager.registerNetworkCallback(request, networkCallback)
        } catch (_: Exception) {
        }
    }

    fun refreshWifiState(): Boolean {
        val net = findActiveWifiNetwork()
        currentWifiNetwork = net
        val available = net != null
        _isWifiConnected.value = available
        return available
    }

    @Suppress("DEPRECATION")
    private fun findActiveWifiNetwork(): Network? {
        return try {
            val active = connectivityManager.activeNetwork
            if (active != null) {
                val caps = connectivityManager.getNetworkCapabilities(active)
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    return active
                }
            }
            for (net in connectivityManager.allNetworks) {
                val caps = connectivityManager.getNetworkCapabilities(net)
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    return net
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun checkCurrentWifiAvailable(): Boolean = findActiveWifiNetwork() != null

    /**
     * Returns a [SocketFactory] that delegates directly to the active WiFi [Network.getSocketFactory]
     * whenever available, ensuring all local HTTP requests bypass mobile data.
     */
    val wifiSocketFactory: SocketFactory = object : SocketFactory() {
        private fun delegate(): SocketFactory {
            val wifiNet = currentWifiNetwork ?: findActiveWifiNetwork().also { currentWifiNetwork = it }
            return wifiNet?.socketFactory ?: getDefault()
        }

        override fun createSocket(): Socket = delegate().createSocket()

        override fun createSocket(host: String?, port: Int): Socket =
            delegate().createSocket(host, port)

        override fun createSocket(
            host: String?,
            port: Int,
            localHost: InetAddress?,
            localPort: Int
        ): Socket = delegate().createSocket(host, port, localHost, localPort)

        override fun createSocket(host: InetAddress?, port: Int): Socket =
            delegate().createSocket(host, port)

        override fun createSocket(
            address: InetAddress?,
            port: Int,
            localAddress: InetAddress?,
            localPort: Int
        ): Socket = delegate().createSocket(address, port, localAddress, localPort)
    }
}
