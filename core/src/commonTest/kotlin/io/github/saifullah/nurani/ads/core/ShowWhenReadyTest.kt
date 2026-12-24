package io.github.saifullah.nurani.ads.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShowWhenReadyTest {
    private var time = 0L
    private val ads = FullScreenTracker { time }
    private val ad = FakeAppOpenAd()
    private var shows = 0
    private var inFront = false

    @Test
    fun waitsForTheAdAndReturnsOnceItIsClosed() = runBlocking {
        ad.loading = true
        launch {
            delay(100)
            ad.loading = false
            ad.ready = true
        }
        var closed = false
        val shown = ad.showWhenReady(ads, isInFront = { inFront }, timeoutMillis = 5_000) {
            shows++
            launch {
                delay(60)
                ads.shown(ad)
                delay(100)
                closed = true
                ads.ended(ad)
            }
        }
        assertTrue(shown)
        assertTrue(closed)
        assertEquals(1, shows)
        assertEquals(1, ad.loads)
    }

    @Test
    fun aFailedLoadDoesNotUseUpTheTimeout() = runBlocking {
        val shown = ad.showWhenReady(ads, isInFront = { inFront }, timeoutMillis = 60_000) { shows++ }
        assertFalse(shown)
        assertEquals(0, shows)
    }

    @Test
    fun aSlowAdIsGivenUp() = runBlocking {
        ad.loading = true
        val shown = ad.showWhenReady(ads, isInFront = { inFront }, timeoutMillis = 120) { shows++ }
        assertFalse(shown)
        assertEquals(0, shows)
    }

    @Test
    fun anAdThatCannotBeShownReturnsFalse() = runBlocking {
        ad.ready = true
        val shown = ad.showWhenReady(ads, isInFront = { inFront }, timeoutMillis = 5_000) { ads.ended(ad) }
        assertFalse(shown)
    }

    @Test
    fun anAdThatIsGoneWithoutAWordDoesNotHoldTheLoadingScreen() = runBlocking {
        ad.ready = true
        val shown = withTimeout(10_000) {
            ad.showWhenReady(ads, isInFront = { inFront }, timeoutMillis = 5_000) {
                ads.shown(ad)
                launch {
                    delay(100)
                    inFront = true
                }
            }
        }
        assertTrue(shown)
    }
}
