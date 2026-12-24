package io.github.saifullah.nurani.ads.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class FullScreenTrackerTest {
    private var time = 0L
    private val ads = FullScreenTracker { time }
    private val first = Any()
    private val second = Any()

    @Test
    fun isBusyWhileAnAdShowsAndForThePauseAfterIt() {
        assertFalse(ads.isBusy(2.seconds))
        ads.shown(first)
        assertTrue(ads.isShowing)
        assertTrue(ads.isBusy(Duration.ZERO))
        ads.ended(first)
        assertFalse(ads.isShowing)
        assertFalse(ads.isBusy(Duration.ZERO))
        time = 1_999
        assertTrue(ads.isBusy(2.seconds))
        time = 2_000
        assertFalse(ads.isBusy(2.seconds))
    }

    @Test
    fun severalSignalsOfOneAdCountOnce() {
        ads.shown(first)
        ads.shown(first)
        assertEquals(1, ads.shownCount)
    }

    @Test
    fun anOlderAdCannotEndTheOneOnScreen() {
        ads.shown(first)
        ads.shown(second)
        ads.ended(first)
        assertTrue(ads.isShowing)
        ads.ended(second)
        assertFalse(ads.isShowing)
    }

    @Test
    fun anAdThatNeverReportsItsCloseDoesNotBlockForever() {
        time = 5_000
        ads.shown(first)
        time += LONGEST_AD_MILLIS - 1
        assertTrue(ads.isShowing)
        time += 1
        assertFalse(ads.isBusy(2.seconds))
        ads.shown(first)
        assertTrue(ads.isShowing)
        assertEquals(2, ads.shownCount)
    }

    @Test
    fun aFailedShowEndsWithoutEverShowing() {
        ads.ended(first)
        assertEquals(1, ads.endedCount)
        assertEquals(0, ads.shownCount)
        assertFalse(ads.isBusy(2.seconds))
    }
}
