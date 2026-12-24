package io.github.saifullah.nurani.ads.admob

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RequestGateTest {
    private val gate = RequestGate()
    private val sent = mutableListOf<String>()

    @Test
    fun isOpenUntilSomebodyClosesIt() {
        gate.pass { sent += "a" }
        assertEquals(listOf("a"), sent)
        assertFalse(gate.isClosed)
    }

    @Test
    fun holdsRequestsAndSendsThemInOrder() {
        assertTrue(gate.close())
        gate.pass { sent += "a" }
        gate.pass { sent += "b" }
        assertTrue(gate.isClosed)
        assertTrue(sent.isEmpty())
        gate.open()
        gate.open()
        assertEquals(listOf("a", "b"), sent)
    }

    @Test
    fun aRequestMadeWhileOpeningGoesOut() {
        gate.close()
        gate.pass { gate.pass { sent += "inner" } }
        gate.open()
        assertEquals(listOf("inner"), sent)
    }

    @Test
    fun aSecondStartDoesNotDropWhatWaits() {
        gate.close()
        gate.pass { sent += "a" }
        assertFalse(gate.close())
        gate.open()
        assertEquals(listOf("a"), sent)
    }
}
