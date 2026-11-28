package com.example.device

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

private const val TAG = "NetworkMonitor"

class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun isCurrentlyOnline(): Boolean {
        return try {
            val activeNetwork = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query active network capabilities: ${e.message}")
            false
        }
    }

    val isOnline: Flow<Boolean> = callbackFlow {
        val emitCurrentState = {
            trySend(isCurrentlyOnline())
        }

        // Emit initial network status immediately
        emitCurrentState()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                emitCurrentState()
            }

            override fun onLost(network: Network) {
                emitCurrentState()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                emitCurrentState()
            }

            override fun onUnavailable() {
                trySend(false)
            }
        }

        var registered = false
        try {
            connectivityManager.registerDefaultNetworkCallback(callback)
            registered = true
        } catch (e: Exception) {
            Log.e(TAG, "Unable to register default network callback", e)
        }

        awaitClose {
            if (registered) {
                try {
                    connectivityManager.unregisterNetworkCallback(callback)
                } catch (e: Exception) {
                    Log.w(TAG, "Error unregistering network callback: ${e.message}")
                }
            }
        }
    }.distinctUntilChanged()
}
