package com.fares.glass.sys

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.net.NetworkInterface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Finds this device's own Wireless debugging address and port. Blocking: call off the main thread. */
object AdbDiscovery {
    const val CONNECT = "_adb-tls-connect._tcp"
    const val PAIRING = "_adb-tls-pairing._tcp"

    fun find(ctx: Context, type: String, timeoutMs: Long = 4000): List<Pair<String, Int>> {
        val nsd = ctx.getSystemService(Context.NSD_SERVICE) as NsdManager
        val seen = LinkedBlockingQueue<NsdServiceInfo>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) {}
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onServiceFound(s: NsdServiceInfo) { seen.add(s) }
            override fun onServiceLost(s: NsdServiceInfo) {}
        }
        val mine = NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }.mapNotNull { it.hostAddress }.toSet()
        val found = ArrayList<Pair<String, Int>>()
        runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { return found }
        val end = System.currentTimeMillis() + timeoutMs
        try {
            while (found.isEmpty()) {
                val s = seen.poll(end - System.currentTimeMillis(), TimeUnit.MILLISECONDS) ?: break
                val done = CountDownLatch(1)
                @Suppress("DEPRECATION")
                nsd.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo, e: Int) { done.countDown() }
                    override fun onServiceResolved(i: NsdServiceInfo) {
                        val h = i.host?.hostAddress
                        // Only this device, never someone else's on the same Wi-Fi.
                        if (h != null && h in mine) synchronized(found) { found.add(h to i.port) }
                        done.countDown()
                    }
                })
                done.await(2, TimeUnit.SECONDS)
            }
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
        return synchronized(found) { found.toList() }
    }
}
