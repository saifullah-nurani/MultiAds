package io.github.saifullah.nurani.ads.multi.internal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RetainedBannersTest {
    private class View(val id: Int) {
        var destroyed = false
    }

    private var made = 0
    private var goneHost: Any? = null
    private val store = RetainedBanners(maxDetached = 2, isGone = { it == goneHost })
    private fun take(key: Any, host: Any? = "a") = store.acquire(key, host, { View(made++) }, { it.destroyed = true })

    @Test
    fun releasedViewIsReusedForTheSameKey() {
        val v = take("k")
        store.release(v)
        assertSame(v, take("k"))
        assertEquals(1, made)
    }

    @Test
    fun twoLiveNodesWithTheSameKeyGetSeparateViews() {
        val a = take("k")
        val b = take("k")
        assertNotSame(a, b)
        store.release(a)
        store.release(b)
        // Both come back, one each.
        val c = take("k")
        val d = take("k")
        assertEquals(setOf(a, b), setOf(c, d))
        assertEquals(2, made)
    }

    @Test
    fun viewForAnotherHostIsReplaced() {
        val v = take("k", host = "old")
        store.release(v)
        val w = take("k", host = "new")
        assertNotSame(v, w)
        assertTrue(v.destroyed)
    }

    @Test
    fun recreatedActivityTakesItsOffScreenViewsWithIt() {
        val offScreen = take("first")
        val onScreen = take("second")
        store.release(offScreen)
        assertFalse(offScreen.destroyed)

        goneHost = "a"
        store.release(onScreen)

        assertTrue(offScreen.destroyed)
        assertTrue(onScreen.destroyed)
    }

    @Test
    fun nextAdFreesViewsOfARecreatedActivityWhenNoneWasOnScreen() {
        val offScreen = take("first")
        store.release(offScreen)

        goneHost = "a"
        val next = take("other", host = "b")

        assertTrue(offScreen.destroyed)
        assertFalse(next.destroyed)
    }

    @Test
    fun oldestDetachedViewsAreTrimmed() {
        val views = (1..3).map { take(it) }
        views.forEach(store::release)
        assertTrue(views[0].destroyed)
        assertEquals(listOf(false, false), views.drop(1).map { it.destroyed })
    }

    @Test
    fun releaseTwiceIsHarmlessAndClearDestroysAll() {
        val v = take("k")
        store.release(v)
        store.release(v)
        val w = take("k")
        assertSame(v, w)
        store.clear()
        assertTrue(v.destroyed)
    }
}
