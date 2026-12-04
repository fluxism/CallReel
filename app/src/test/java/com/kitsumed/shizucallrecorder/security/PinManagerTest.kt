package com.kitsumed.shizucallrecorder.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinManagerTest {

    @Test
    fun validPinRequiresExactlyFourDigits() {
        assertTrue(PinManager.isValidPin("1234"))
        assertTrue(PinManager.isValidPin("0000"))
        assertFalse(PinManager.isValidPin("123"))
        assertFalse(PinManager.isValidPin("12345"))
        assertFalse(PinManager.isValidPin("12ab"))
        assertFalse(PinManager.isValidPin(""))
    }

    @Test
    fun hashedPinVerifiesMatchingPinAndRejectsOthers() {
        val hashed = PinManager.hashPin("4829")
        assertNotEquals("4829", hashed.hashBase64)
        assertTrue(PinManager.verifyPin("4829", hashed.hashBase64, hashed.saltBase64))
        assertFalse(PinManager.verifyPin("4828", hashed.hashBase64, hashed.saltBase64))
        assertFalse(PinManager.verifyPin("0000", hashed.hashBase64, hashed.saltBase64))
        assertFalse(PinManager.verifyPin("4829", null, hashed.saltBase64))
    }

    @Test
    fun samePinProducesDistinctSaltsAndHashes() {
        val first = PinManager.hashPin("7391")
        val second = PinManager.hashPin("7391")
        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)
        assertTrue(PinManager.verifyPin("7391", first.hashBase64, first.saltBase64))
        assertTrue(PinManager.verifyPin("7391", second.hashBase64, second.saltBase64))
    }
}
