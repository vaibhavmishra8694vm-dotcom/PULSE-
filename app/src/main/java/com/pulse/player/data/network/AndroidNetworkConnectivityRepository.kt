package com.pulse.player.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.pulse.player.domain.repository.NetworkConnectivityRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Passive, zero-polling network connectivity observer backed by [ConnectivityManager].
 *
 * Emits real-time online/offline state via [isOnline] without initiating outbound network
 * traffic or background polling on startup.
 */
class AndroidNetworkConnectivityRepository(
    context: Context
) : NetworkConnectivityRepository {

    private val connectivityManager: ConnectivityManager? =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(computeCurrentOnlineState())
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = computeCurrentOnlineState()
        }

        override fun onLost(network: Network) {
            _isOnline.value = computeCurrentOnlineState()
        }

        override fun onUnavailable() {
            _isOnline.value = false
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            _isOnline.value = hasValidatedInternet(networkCapabilities) || computeCurrentOnlineState()
        }
    }

    init {
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        }
    }

    private fun computeCurrentOnlineState(): Boolean {
        val manager = connectivityManager ?: return false
        return runCatching {
            val activeNetwork = manager.activeNetwork ?: return false
            val capabilities = manager.getNetworkCapabilities(activeNetwork) ?: return false
            hasValidatedInternet(capabilities)
        }.getOrDefault(false)
    }

    companion object {
        internal fun hasValidatedInternet(capabilities: NetworkCapabilities): Boolean {
            val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            return hasInternet && isValidated
        }
    }
}
