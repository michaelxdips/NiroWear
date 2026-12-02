package com.nirowear.settings

import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * LAN address to advertise on the pairing page, or null when the watch has none.
 *
 * `NetworkInterface` enumeration instead of `ConnectivityManager` on purpose: it needs no permission,
 * and the manifest stays at `INTERNET` only. Link-local (169.254.x.x) and loopback addresses are
 * useless to a phone browser, so they are filtered out rather than printed.
 */
internal fun lanAddress(): String? =
    runCatching {
        NetworkInterface
            .getNetworkInterfaces()
            .asSequence()
            .filter { it.isUp && !it.isLoopback && !it.isPointToPoint && !isNonLanInterface(it.name) }
            .sortedBy { interfacePriority(it.name) }
            .flatMap { it.interfaceAddresses.asSequence() }
            .filter { it.address is Inet4Address && isLanPrefixLength(it.networkPrefixLength.toInt()) }
            .map { (it.address as Inet4Address).hostAddress.orEmpty() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("169.254.") && !it.startsWith("127.") }
    }.getOrNull()

/**
 * Interface names that carry mobile data rather than the local network.
 *
 * Enumeration order is unspecified and every up interface is considered, so on a watch with cellular
 * up and Wi-Fi down this could return the carrier address. The listener then bound the mobile
 * interface while the screen said "Same Wi-Fi only", and carrier NAT space (10/8, 172.16/12) passes
 * [isPrivateAddress]. No address is the honest answer there — the screen already tells the user to
 * turn Wi-Fi on. Point-to-point interfaces are excluded for the same reason; this list covers stacks
 * that do not set IFF_POINTOPOINT, including Wear OS companion proxy `ifb*` interfaces (e.g.
 * Xiaomi Watch 2 `ifb0` `192.168.167.239/32` alongside `wlan0`).
 */
private val MOBILE_INTERFACE_PREFIXES = listOf("rmnet", "ccmni", "pdp", "wwan", "dummy", "tun", "ppp")

private val NON_LAN_INTERFACE_PREFIXES =
    MOBILE_INTERFACE_PREFIXES +
        listOf(
            "ifb",
            "bt-pan",
            "p2p",
            "ap",
            "swlan",
            "v4-",
            "epdg",
            "iwlan",
            "wg",
            "ipsec",
            "xfrm",
            "sit",
            "gre",
            "veth",
            "rndis",
            "ncm",
            "usb",
        )

/** Excludes host-only `/32` proxy interfaces (such as Wear OS `COMPANION_PROXY` `ifb0`) and `/0`. */
internal fun isLanPrefixLength(prefixLength: Int): Boolean = prefixLength in 1..31

internal fun isMobileInterface(name: String): Boolean =
    MOBILE_INTERFACE_PREFIXES.any { name.lowercase().startsWith(it) }

internal fun isNonLanInterface(name: String): Boolean =
    NON_LAN_INTERFACE_PREFIXES.any { name.lowercase().startsWith(it) }

internal fun interfacePriority(name: String): Int {
    val lower = name.lowercase()
    return when {
        lower.startsWith("wlan") -> 0
        lower.startsWith("eth") -> 1
        lower.startsWith("ap") || lower.startsWith("swlan") -> 3
        else -> 2
    }
}

/** True only for RFC1918 / link-local space. A public address earns an extra warning, not a block. */
internal fun isPrivateAddress(host: String): Boolean {
    if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.")) return true
    if (!host.startsWith("172.")) return false
    val secondDot = host.indexOf('.', startIndex = 4)
    if (secondDot != 6) return false
    val octet = host.substring(4, 6).toIntOrNull() ?: return false
    return octet in 16..31
}
