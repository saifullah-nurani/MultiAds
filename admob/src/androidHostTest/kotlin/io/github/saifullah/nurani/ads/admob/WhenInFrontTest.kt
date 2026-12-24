package io.github.saifullah.nurani.ads.admob

import org.junit.Assert.assertEquals
import org.junit.Test

class WhenInFrontTest {
    private var isInFront = false
    private var shown = 0
    private val waiting = ArrayDeque<() -> Unit>()

    private fun show(polls: Int = 40) = whenTrue({ isInFront }, { waiting += it }, polls) { shown++ }
    private fun nextCheck() = waiting.removeFirst().invoke()

    @Test
    fun showsAtOnceWhenTheAppIsInFront() {
        isInFront = true
        show()
        assertEquals(1, shown)
        assertEquals(0, waiting.size)
    }

    @Test
    fun waitsForAndroidToCatchUpAndShowsOnce() {
        show()
        nextCheck()
        assertEquals(0, shown)
        isInFront = true
        nextCheck()
        assertEquals(1, shown)
        assertEquals(0, waiting.size)
    }

    @Test
    fun asksAdMobAnywayWhenItTakesTooLong() {
        show(polls = 3)
        repeat(2) { nextCheck() }
        assertEquals(0, shown)
        nextCheck()
        assertEquals(1, shown)
        assertEquals(0, waiting.size)
    }
}
