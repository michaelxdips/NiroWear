package com.nirowear.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec

/** The on-curve gate behind `PairingServer.decodePoint`, exercised without depending on provider behaviour. */
class PairingPointTest {
    private val key =
        KeyPairGenerator
            .getInstance("EC")
            .apply { initialize(ECGenParameterSpec("secp256r1")) }
            .generateKeyPair()
            .public as ECPublicKey
    private val params: ECParameterSpec = key.params
    private val p: BigInteger = (params.curve.field as ECFieldFp).p
    private val x: BigInteger = key.w.affineX
    private val y: BigInteger = key.w.affineY

    @Test
    fun aGeneratedPointIsOnTheCurve() {
        assertTrue(PairingServer.isOnCurve(x, y, params))
        val g = params.generator
        assertTrue("the generator is on its own curve", PairingServer.isOnCurve(g.affineX, g.affineY, params))
    }

    @Test
    fun theNegatedPointIsOnTheCurve() {
        assertTrue(PairingServer.isOnCurve(x, p.subtract(y), params))
    }

    @Test
    fun hostilePointsOffTheCurveAreRefused() {
        assertFalse("(1,1)", PairingServer.isOnCurve(BigInteger.ONE, BigInteger.ONE, params))
        assertFalse("(0,0)", PairingServer.isOnCurve(BigInteger.ZERO, BigInteger.ZERO, params))
        assertFalse("y off by one", PairingServer.isOnCurve(x, y.add(BigInteger.ONE), params))
        assertFalse("x off by one", PairingServer.isOnCurve(x.add(BigInteger.ONE), y, params))
        assertFalse("swapped coordinates", PairingServer.isOnCurve(y, x, params))
    }

    @Test
    fun unreducedAndNegativeCoordinatesAreRefused() {
        assertFalse("x + p alias", PairingServer.isOnCurve(x.add(p), y, params))
        assertFalse("y + p alias", PairingServer.isOnCurve(x, y.add(p), params))
        assertFalse("x == p", PairingServer.isOnCurve(p, y, params))
        assertFalse("negative y", PairingServer.isOnCurve(x, y.negate(), params))
        assertFalse("negative x", PairingServer.isOnCurve(x.negate(), y, params))
    }
}
