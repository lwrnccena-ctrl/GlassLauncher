@file:Suppress("DEPRECATION", "MissingPermission") // Android 7 Bluetooth API; permissions granted over ADB.

package com.fares.glass.sys

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fares.glass.R

enum class BtKind(@StringRes val label: Int) {
    Audio(R.string.bt_kind_audio),
    Remote(R.string.bt_kind_remote),
    Gamepad(R.string.bt_kind_gamepad),
    Phone(R.string.bt_kind_phone),
    Computer(R.string.bt_kind_computer),
    Other(R.string.bt_device),
}

data class BtDevice(
    val address: String,
    val name: String,
    val bonded: Boolean,
    val connected: Boolean,
    /** Remote / controller: Glass never offers to forget it. */
    val protected: Boolean,
    val kind: BtKind,
)

/** Bluetooth state and commands for the Control Center. */
class BluetoothController(context: Context) {
    private val app = context.applicationContext
    private val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    private val seen = LinkedHashMap<String, BluetoothDevice>()

    val available get() = adapter != null
    var enabled by mutableStateOf(false)
        private set
    var paired by mutableStateOf<List<BtDevice>>(emptyList())
        private set
    var found by mutableStateOf<List<BtDevice>>(emptyList())
        private set
    var discovering by mutableStateOf(false)
        private set
    var status by mutableStateOf<String?>(null)

    private var listening = false
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothDevice.ACTION_FOUND) {
                intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)?.let { seen[it.address] = it }
            }
            if (intent.action == BluetoothDevice.ACTION_BOND_STATE_CHANGED) {
                val dev = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                status = when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1)) {
                    BluetoothDevice.BOND_BONDING -> app.getString(R.string.bt_pairing, dev?.name ?: app.getString(R.string.bt_the_device))
                    BluetoothDevice.BOND_BONDED -> app.getString(R.string.bt_paired, dev?.name ?: app.getString(R.string.bt_device))
                    else -> status
                }
            }
            refresh()
        }
    }

    fun start() {
        if (!listening) {
            app.registerReceiver(receiver, IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            })
            listening = true
        }
        refresh()
    }

    fun stop() {
        if (listening) runCatching { app.unregisterReceiver(receiver) }
        listening = false
        runCatching { if (adapter?.isDiscovering == true) adapter.cancelDiscovery() }
    }

    fun refresh() {
        val a = adapter ?: return
        try {
            enabled = a.isEnabled
            discovering = a.isDiscovering
            val bonded = if (enabled) a.bondedDevices.orEmpty() else emptySet()
            paired = bonded.map { it.toBt() }.sortedWith(compareByDescending<BtDevice> { it.connected }.thenBy { it.name })
            val bondedAddresses = bonded.map { it.address }.toSet()
            found = seen.values.filter { it.address !in bondedAddresses && !it.name.isNullOrBlank() }.map { it.toBt() }
        } catch (e: SecurityException) {
            status = app.getString(R.string.bt_permission_missing)
        }
    }

    /** Turns Bluetooth on or off. Returns false if the system refuses (Android 13+). */
    fun turn(on: Boolean): Boolean {
        if (android.os.Build.VERSION.SDK_INT >= 33) return false
        val ok = runCatching { if (on) adapter?.enable() else adapter?.disable() }
            .onFailure { Log.w("Glass", "Bluetooth", it) }.getOrNull() == true
        if (ok) {
            enabled = on
            if (!on) { paired = emptyList(); found = emptyList() }
        }
        return ok
    }

    fun discover() {
        val a = adapter ?: return
        seen.clear()
        found = emptyList()
        status = app.getString(
            if (runCatching { a.startDiscovery() }.getOrDefault(false)) R.string.bt_discovering else R.string.bt_discover_failed,
        )
        refresh()
    }

    fun pair(address: String) {
        val dev = seen[address] ?: return
        runCatching { adapter?.cancelDiscovery() }
        status = app.getString(if (dev.createBond()) R.string.bt_pairing else R.string.bt_pair_failed, dev.name)
    }

    /** Connects or disconnects audio. These are hidden Android calls, so some TVs refuse them. */
    fun link(address: String, on: Boolean) {
        val a = adapter ?: return
        val dev = a.bondedDevices?.firstOrNull { it.address == address } ?: return
        status = (if (on) "Connecting " else "Disconnecting ") + (dev.name ?: "device") + "\u2026"
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        for (profile in listOf(android.bluetooth.BluetoothProfile.A2DP, android.bluetooth.BluetoothProfile.HEADSET)) {
            a.getProfileProxy(app, object : android.bluetooth.BluetoothProfile.ServiceListener {
                override fun onServiceConnected(p: Int, proxy: android.bluetooth.BluetoothProfile) {
                    runCatching {
                        proxy.javaClass.getMethod(if (on) "connect" else "disconnect", BluetoothDevice::class.java).invoke(proxy, dev)
                    }.onFailure { status = "This TV doesn't let Glass do that." }
                    main.postDelayed({
                        a.closeProfileProxy(p, proxy)
                        refresh()
                        if (paired.firstOrNull { it.address == address }?.connected == on) status = null
                    }, 4000)
                }

                override fun onServiceDisconnected(p: Int) {}
            }, profile)
        }
    }

    /**
     * Connects or disconnects a speaker or headphones and reports whether it really happened.
     * With no [address], every connected one is disconnected. Hidden Android calls: some TVs refuse them.
     */
    fun audioLink(address: String?, on: Boolean, done: (Boolean) -> Unit) {
        val a = adapter ?: return done(false)
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val listener = object : android.bluetooth.BluetoothProfile.ServiceListener {
            override fun onServiceConnected(p: Int, proxy: android.bluetooth.BluetoothProfile) {
                fun finish(ok: Boolean) {
                    a.closeProfileProxy(p, proxy)
                    done(ok)
                }
                val targets = runCatching {
                    if (address == null) proxy.connectedDevices
                    else a.bondedDevices.orEmpty().filter { it.address == address }
                }.getOrDefault(emptyList())
                if (targets.isEmpty()) return finish(false)
                // Asks every device to connect or disconnect, then waits until they all have.
                fun change(devices: List<BluetoothDevice>, connect: Boolean, then: (Boolean) -> Unit) {
                    fun reached() = runCatching {
                        devices.all { (proxy.getConnectionState(it) == android.bluetooth.BluetoothProfile.STATE_CONNECTED) == connect }
                    }.getOrDefault(false)
                    if (reached()) return then(true)
                    val accepted = devices.all { dev ->
                        runCatching {
                            proxy.javaClass.getMethod(if (connect) "connect" else "disconnect", BluetoothDevice::class.java)
                                .invoke(proxy, dev) as Boolean
                        }.onFailure { Log.w("Glass", "Bluetooth audio", it) }.getOrDefault(false)
                    }
                    if (!accepted) return then(false)
                    var tries = 0
                    main.post(object : Runnable {
                        override fun run() {
                            val ok = reached()
                            if (ok || ++tries >= 20) then(ok) else main.postDelayed(this, 500)
                        }
                    })
                }
                // One output at a time: the device in use is let go before the new one is connected.
                val others = if (on) runCatching { proxy.connectedDevices.filter { it.address != address } }.getOrDefault(emptyList())
                    else emptyList()
                change(others, false) { change(targets, on, ::finish) }
            }

            override fun onServiceDisconnected(p: Int) {}
        }
        if (!runCatching { a.getProfileProxy(app, listener, android.bluetooth.BluetoothProfile.A2DP) }.getOrDefault(false)) done(false)
    }

    /** Forgets a paired device (hidden removeBond method, reachable on Android 7). */
    fun forget(address: String) {
        val dev = adapter?.bondedDevices?.firstOrNull { it.address == address } ?: return
        val ok = runCatching { dev.javaClass.getMethod("removeBond").invoke(dev) as Boolean }.getOrDefault(false)
        status = app.getString(if (ok) R.string.bt_forgotten else R.string.bt_forget_failed, dev.name)
        refresh()
    }

    private fun BluetoothDevice.toBt(): BtDevice {
        val major = bluetoothClass?.majorDeviceClass
        val label = name?.takeIf { it.isNotBlank() } ?: address
        // Device names are matched in English and French ("Amazon Fire TV Remote", "télécommande").
        val namedRemote = label.contains("remote", ignoreCase = true) || label.contains("télécommande", ignoreCase = true)
        val kind = when (major) {
            BluetoothClass.Device.Major.AUDIO_VIDEO -> BtKind.Audio
            BluetoothClass.Device.Major.PERIPHERAL -> if (namedRemote) BtKind.Remote else BtKind.Gamepad
            BluetoothClass.Device.Major.PHONE -> BtKind.Phone
            BluetoothClass.Device.Major.COMPUTER -> BtKind.Computer
            else -> BtKind.Other
        }
        // isConnected() is hidden but public on Android 7: called through reflection.
        val connected = runCatching { javaClass.getMethod("isConnected").invoke(this) as Boolean }.getOrDefault(false)
        return BtDevice(address, label, bondState == BluetoothDevice.BOND_BONDED, connected,
            major == BluetoothClass.Device.Major.PERIPHERAL || namedRemote, kind)
    }
}
