package com.sayho.sayload.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class NetType { WIFI, MOBILE, OTHER, NONE }

/**
 * Watches the active network so the queue can apply the right concurrency limit the moment the
 * connection changes (Wi-Fi <-> mobile data).
 */
@Singleton
class NetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _state = MutableStateFlow(readCurrent())
    val state: StateFlow<NetType> = _state

    private var started = false

    fun start() {
        if (started) return
        started = true
        _state.value = readCurrent()
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _state.value = readCurrent()
                }

                override fun onLost(network: Network) {
                    _state.value = readCurrent()
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    _state.value = readCurrent()
                }
            })
        }
    }

    fun readCurrent(): NetType {
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
            ?: return NetType.NONE
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return NetType.NONE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetType.MOBILE
            else -> NetType.OTHER
        }
    }

    fun isOnline(): Boolean = readCurrent() != NetType.NONE
}
