package dev.kalebjs.speakr.recorder.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/** Metered-network detection: true when the active network is mobile data. */
object NetworkMonitor {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val watching = AtomicBoolean(false)

    fun isMetered(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.isActiveNetworkMetered
    }

    /**
     * Metered state as it changes. Emits the current state immediately, then
     * again on a new default network or a capability change. The callback is
     * unregistered when the collector is cancelled.
     */
    fun observe(context: Context): Flow<Boolean> = callbackFlow {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm == null) {
            trySend(false)
            awaitClose { }
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                // onCapabilitiesChanged is not guaranteed before the screen is
                // opened, so read the fresh capabilities here too.
                val caps = cm.getNetworkCapabilities(network) ?: return
                trySend(!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                trySend(!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
            }

            override fun onLost(network: Network) {
                trySend(cm.isActiveNetworkMetered)
            }
        }
        try {
            cm.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
            // Callbacks unavailable (rare) — the initial value still stands.
        }
        trySend(cm.isActiveNetworkMetered)
        awaitClose {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }.distinctUntilChanged().conflate()

    /**
     * Process-lifetime callback: fires whenever the default network becomes
     * unmetered (Wi-Fi). Used to wake the upload queue without polling.
     */
    fun watchUnmetered(context: Context, onUnmetered: () -> Unit) {
        if (!watching.compareAndSet(false, true)) return
        scope.launch {
            observe(context).collect { metered ->
                if (!metered) onUnmetered()
            }
        }
    }
}
