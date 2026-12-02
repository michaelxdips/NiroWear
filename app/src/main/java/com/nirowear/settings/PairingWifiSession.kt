package com.nirowear.settings

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.net.Inet4Address
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Active Wi-Fi network handle for LAN pairing.
 *
 * On Wear OS watches connected to a phone over Bluetooth, the Wi-Fi radio stays asleep until an app
 * explicitly requests `TRANSPORT_WIFI`, and the default process route points at the Bluetooth proxy.
 * Holding this session keeps Wi-Fi awake and bound for the pairing listener, and [close] releases both.
 */
internal class PairingWifiSession(
    val host: String,
    private val cleanup: () -> Unit,
) : Closeable {
    private val closed = AtomicBoolean(false)
    private val lostFlag = AtomicBoolean(false)

    val isLost: Boolean get() = lostFlag.get()

    internal fun markLost() {
        lostFlag.set(true)
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { cleanup() }
        }
    }
}

internal suspend fun acquirePairingWifi(
    context: Context,
    timeoutMs: Long = 10_000L,
    onLost: () -> Unit = {},
): PairingWifiSession? {
    val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    if (cm == null) {
        return lanAddress()?.let { PairingWifiSession(it) {} }
    }

    val deferred = CompletableDeferred<Pair<Network, String>?>()
    val boundNetwork = AtomicReference<Network?>(null)
    val sessionRef = AtomicReference<PairingWifiSession?>(null)
    val lostNetworks = HashSet<Network>()
    val lock = Any()
    val registered = AtomicBoolean(false)

    fun ipv4From(linkProperties: LinkProperties?): String? {
        if (linkProperties == null) return null
        val iface = linkProperties.interfaceName
        if (!iface.isNullOrBlank() && isNonLanInterface(iface)) return null
        return linkProperties.linkAddresses
            .asSequence()
            .filter { it.address is Inet4Address && isLanPrefixLength(it.prefixLength) }
            .map { it.address.hostAddress.orEmpty() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("127.") && !it.startsWith("169.254.") }
    }

    val callback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(
                network: Network,
                linkProperties: LinkProperties,
            ) {
                if (deferred.isCompleted) return
                ipv4From(linkProperties)?.let { ip ->
                    deferred.complete(network to ip)
                }
            }

            override fun onLost(network: Network) {
                val notifyLost =
                    synchronized(lock) {
                        lostNetworks.add(network)
                        if (boundNetwork.get() == network) {
                            boundNetwork.set(null)
                            runCatching { cm.bindProcessToNetwork(null) }
                            sessionRef.get()?.markLost()
                            true
                        } else {
                            false
                        }
                    }
                if (notifyLost) onLost()
            }
        }

    fun unregister() {
        if (registered.compareAndSet(true, false)) {
            synchronized(lock) { boundNetwork.set(null) }
            runCatching { cm.bindProcessToNetwork(null) }
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    val request =
        NetworkRequest
            .Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
    registered.set(true)
    try {
        cm.requestNetwork(request, callback)
    } catch (_: SecurityException) {
        registered.set(false)
        return lanAddress()?.let { PairingWifiSession(it) {} }
    } catch (_: RuntimeException) {
        registered.set(false)
        return lanAddress()?.let { PairingWifiSession(it) {} }
    }

    val result =
        try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
        } catch (cancelled: CancellationException) {
            unregister()
            throw cancelled
        }

    if (result != null) {
        val accepted =
            synchronized(lock) {
                if (result.first in lostNetworks) {
                    false
                } else {
                    boundNetwork.set(result.first)
                    runCatching { cm.bindProcessToNetwork(result.first) }
                    true
                }
            }
        if (accepted) {
            return PairingWifiSession(result.second) { unregister() }.also { createdSession ->
                sessionRef.set(createdSession)
                synchronized(lock) {
                    if (result.first in lostNetworks) createdSession.markLost()
                }
            }
        }
    }

    unregister()
    return lanAddress()?.let { PairingWifiSession(it) {} }
}
