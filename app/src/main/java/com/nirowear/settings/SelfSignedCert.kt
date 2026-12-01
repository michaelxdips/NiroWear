package com.nirowear.settings

import java.math.BigInteger
import java.net.InetAddress
import java.security.KeyPair
import java.security.KeyStore
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * A self-signed TLS certificate minted in-process, so the pairing page can be served over https.
 *
 * The page needs a SECURE CONTEXT: browsers expose WebCrypto only on https, file, localhost or
 * 127.0.0.1, and this page is served from a LAN IP — measured in a real browser at the plain-HTTP
 * URL: `isSecureContext === false`, `typeof crypto.subtle === "undefined"`, so the ECDH handshake
 * never ran. TLS removes that wall.
 *
 * Android's public API mints no certificates: `KeyGenParameterSpec` has no subject field (the
 * `KeyPairGeneratorSpec` that did was removed in API 23), and BouncyCastle — the usual answer — is a
 * new dependency. The smallest correct alternative is the DER writer below, verified by parsing the
 * result back with `CertificateFactory` and by a real TLS handshake in a JVM test.
 *
 * This is not trust: no client knows the certificate, so the phone still shows "not private" and the
 * user clicks through. That warning is expected and the page copy says so. Authorisation is the
 * unguessable capability token in the URL, which no certificate would improve.
 */
internal object SelfSignedCert {
    private const val OID_ECDSA_SHA256 = "1.2.840.10045.4.3.2"
    private const val OID_CN = "2.5.4.3"
    private const val OID_BASIC_CONSTRAINTS = "2.5.29.19"
    private const val OID_KEY_USAGE = "2.5.29.15"
    private const val OID_SUBJECT_ALT_NAME = "2.5.29.17"
    private const val OID_EXT_KEY_USAGE = "2.5.29.37"
    private const val OID_SERVER_AUTH = "1.3.6.1.5.5.7.3.1"

    /**
     * Validity bounds: 366 days centered on the device clock when the clock is sane (>= 2025) so
     * Safari/WebKit (398/825-day cap) and Chrome/Firefox accept it cleanly. When a watch boots at
     * epoch 0 without RTC sync, falls back to a fixed 365-day UTCTime window (`2026-06-01..2027-06-01`)
     * so `notBefore` never wraps past `notAfter` into 2069.
     */
    private val MIN_SANE_CLOCK: Instant = Instant.parse("2025-01-01T00:00:00Z")
    private val MAX_SANE_CLOCK: Instant = Instant.parse("2048-12-31T00:00:00Z")
    private val FALLBACK_NOT_BEFORE: Instant = Instant.parse("2026-06-01T00:00:00Z")
    private val FALLBACK_NOT_AFTER: Instant = Instant.parse("2027-06-01T00:00:00Z")

    private val TIME = DateTimeFormatter.ofPattern("yyMMddHHmmss'Z'").withZone(ZoneOffset.UTC)
    private val secureRandom = SecureRandom()

    fun mint(
        keyPair: KeyPair,
        host: String,
        address: InetAddress,
        now: () -> Instant = Instant::now,
    ): X509Certificate = parse(encode(keyPair, host, address, now))

    /** The DER itself. Separate from [parse] so a test can name the failing bytes, not just the throw. */
    internal fun encode(
        keyPair: KeyPair,
        host: String,
        address: InetAddress,
        now: () -> Instant = Instant::now,
    ): ByteArray {
        val current = now()
        val (notBefore, notAfter) =
            if (!current.isBefore(MIN_SANE_CLOCK) && !current.isAfter(MAX_SANE_CLOCK)) {
                current.minusSeconds(86_400L) to current.plusSeconds(365L * 86_400L)
            } else {
                FALLBACK_NOT_BEFORE to FALLBACK_NOT_AFTER
            }
        val algorithm = der(0x30, oid(OID_ECDSA_SHA256))
        val name = der(0x30, der(0x31, der(0x30, oid(OID_CN) + der(0x0C, host.toByteArray(Charsets.UTF_8)))))
        val validity = der(0x30, utcTime(notBefore) + utcTime(notAfter))
        val sanEntries =
            if (host == address.hostAddress) {
                der(0x87, address.address)
            } else {
                der(0x87, address.address) + der(0x82, host.toByteArray(Charsets.US_ASCII))
            }
        val extensions =
            der(
                0xA3,
                der(
                    0x30,
                    extension(OID_BASIC_CONSTRAINTS, critical = true, value = der(0x30, ByteArray(0))) +
                        // ECDSA uses digitalSignature only (bit 0, 7 unused bits).
                        extension(OID_KEY_USAGE, critical = true, value = der(0x03, byteArrayOf(7, 0x80.toByte()))) +
                        extension(OID_EXT_KEY_USAGE, critical = false, value = der(0x30, oid(OID_SERVER_AUTH))) +
                        extension(
                            OID_SUBJECT_ALT_NAME,
                            critical = false,
                            // The phone types an IP, so the IP must be in the SAN or the browser reports
                            // a name mismatch on top of the unknown-issuer warning.
                            value = der(0x30, sanEntries),
                        ),
                ),
            )
        val serial =
            BigInteger(1, ByteArray(16).also { secureRandom.nextBytes(it) })
                .let { if (it.signum() > 0) it else BigInteger.ONE }
        val tbs =
            der(
                0x30,
                der(0xA0, integer(BigInteger.valueOf(2))) + // v3
                    integer(serial) +
                    algorithm +
                    name +
                    validity +
                    name +
                    keyPair.public.encoded +
                    extensions,
            )
        val signature =
            Signature
                .getInstance("SHA256withECDSA")
                .run {
                    initSign(keyPair.private)
                    update(tbs)
                    sign()
                }
        val encoded = der(0x30, tbs + algorithm + der(0x03, byteArrayOf(0) + signature))
        return encoded
    }

    /** Parsing it back is the cheapest proof the DER is well formed. */
    internal fun parse(encoded: ByteArray): X509Certificate =
        CertificateFactory
            .getInstance("X.509")
            .generateCertificate(encoded.inputStream()) as X509Certificate

    /**
     * TLS server context for [certificate]. PKCS12 rather than the platform default: the default
     * keystore type has changed across Android versions, and only PKCS12 reliably accepts an
     * in-memory key entry.
     */
    fun serverContext(
        keyPair: KeyPair,
        certificate: X509Certificate,
    ): SSLContext {
        val password = CharArray(24) { "0123456789abcdef"[secureRandom.nextInt(16)] }
        try {
            val store = KeyStore.getInstance("PKCS12")
            store.load(null, null)
            store.setKeyEntry("pairing", keyPair.private, password, arrayOf(certificate))
            val managers =
                KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
                    init(store, password)
                }
            return SSLContext.getInstance("TLS").apply { init(managers.keyManagers, null, null) }
        } finally {
            password.fill('\u0000')
        }
    }

    private fun extension(
        dotted: String,
        critical: Boolean,
        value: ByteArray,
    ): ByteArray {
        val criticalPart = if (critical) der(0x01, byteArrayOf(0xFF.toByte())) else ByteArray(0)
        return der(0x30, oid(dotted) + criticalPart + der(0x04, value))
    }

    private fun utcTime(instant: Instant): ByteArray = der(0x17, TIME.format(instant).toByteArray(Charsets.US_ASCII))

    private fun integer(value: BigInteger): ByteArray = der(0x02, value.toByteArray())

    private fun oid(dotted: String): ByteArray {
        val arcs = dotted.split('.').map { it.toLong() }
        require(arcs.size >= 2) { "an OID has at least two arcs" }
        val body = ArrayList<Byte>(8)

        fun emit(value: Long) {
            if (value < 0x80) {
                body.add(value.toByte())
            } else {
                val stack = ArrayList<Byte>(8)
                var rest = value
                while (rest > 0) {
                    stack.add((rest and 0x7F).toByte())
                    rest = rest shr 7
                }
                for (index in stack.indices.reversed()) {
                    val byte = stack[index].toInt()
                    body.add((if (index == 0) byte else byte or 0x80).toByte())
                }
            }
        }
        emit(arcs[0] * 40 + arcs[1])
        for (index in 2 until arcs.size) emit(arcs[index])
        return der(0x06, body.toByteArray())
    }

    private fun der(
        tag: Int,
        content: ByteArray,
    ): ByteArray {
        val length = content.size
        val header =
            when {
                length < 0x80 -> {
                    byteArrayOf(tag.toByte(), length.toByte())
                }

                length < 0x100 -> {
                    byteArrayOf(tag.toByte(), 0x81.toByte(), length.toByte())
                }

                length < 0x10000 -> {
                    byteArrayOf(tag.toByte(), 0x82.toByte(), (length shr 8).toByte(), length.toByte())
                }

                else -> {
                    byteArrayOf(
                        tag.toByte(),
                        0x83.toByte(),
                        (length shr 16).toByte(),
                        (length shr 8).toByte(),
                        length.toByte(),
                    )
                }
            }
        return header + content
    }
}
