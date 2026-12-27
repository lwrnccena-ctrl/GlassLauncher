package com.vclwrnz.tongitstv.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Is the device online? [isOnline] is a live check (used before opening anything online); [online] follows the network as it
 * changes, and [listen] tells the online link the moment the connection drops or comes back.
 * "Online" means Android says the network really reaches the internet (not just Wi-Fi with no internet behind it).
 */
object Net {
    var online by mutableStateOf(true)
        private set
    private var started = false
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<(Boolean) -> Unit>()

    fun isOnline(ctx: Context): Boolean {
        val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        return try {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) { true }
    }

    /** Start following the network (once, from the activity). */
    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        online = isOnline(app)
        try {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onLost(network: Network) { update(false) }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    update(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                }
            })
        } catch (_: Exception) { }
    }

    private fun update(v: Boolean) {
        main.post {
            if (online != v) {
                online = v
                for (l in listeners) l(v)
            }
        }
    }

    fun listen(l: (Boolean) -> Unit) { listeners.add(l) }
    fun unlisten(l: (Boolean) -> Unit) { listeners.remove(l) }
}
