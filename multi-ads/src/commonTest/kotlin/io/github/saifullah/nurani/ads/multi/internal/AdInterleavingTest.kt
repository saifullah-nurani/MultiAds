package io.github.saifullah.nurani.ads.multi.internal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdInterleavingTest {

    // A straightforward reference built by walking the list; the class under test does the same
    // with O(1) maths. Each entry is a content index (>= 0) or -1 for an ad.
    private fun reference(contentCount: Int, repeatEvery: Int, firstAt: Int): List<Int> {
        val step = repeatEvery.coerceAtLeast(1)
        val offset = firstAt.coerceAtLeast(0)
        // Insert an ad at content boundaries offset, offset + step, offset + 2*step ... as long as
        // content still follows (so the list never ends on an ad).
        val result = mutableListOf<Int>()
        var nextBoundary = offset
        for (i in 0 until contentCount) {
            if (i == nextBoundary) {
                result.add(-1)
                nextBoundary += step
            }
            result.add(i)
        }
        return result
    }

    private fun check(contentCount: Int, repeatEvery: Int, firstAt: Int) {
        val ref = reference(contentCount, repeatEvery, firstAt)
        val layout = AdInterleaving(contentCount, repeatEvery, firstAt)
        assertEquals(ref.size, layout.totalCount, "total for c=$contentCount r=$repeatEvery f=$firstAt")
        assertEquals(ref.count { it == -1 }, layout.adCount, "adCount for c=$contentCount r=$repeatEvery f=$firstAt")

        var seenAds = 0
        for (pos in ref.indices) {
            val entry = ref[pos]
            if (entry == -1) {
                assertTrue(layout.isAd(pos), "expected ad at $pos (c=$contentCount r=$repeatEvery f=$firstAt)")
                assertEquals(seenAds, layout.adSlotAt(pos), "ad slot at $pos")
                seenAds++
            } else {
                assertFalse(layout.isAd(pos), "expected content at $pos (c=$contentCount r=$repeatEvery f=$firstAt)")
                assertEquals(entry, layout.contentIndexAt(pos), "content index at $pos")
            }
        }
    }

    @Test
    fun matchesReferenceAcrossManyShapes() {
        for (c in 0..40) {
            for (r in 1..8) {
                for (f in 0..10) {
                    check(c, r, f)
                }
            }
        }
    }

    @Test
    fun knownLayout() {
        val layout = AdInterleaving(contentCount = 10, repeatEvery = 3, firstAt = 3)
        assertEquals(3, layout.adCount)
        assertEquals(13, layout.totalCount)
        // c0 c1 c2 [A0] c3 c4 c5 [A1] c6 c7 c8 [A2] c9
        assertTrue(layout.isAd(3))
        assertTrue(layout.isAd(7))
        assertTrue(layout.isAd(11))
        assertEquals(0, layout.adSlotAt(3))
        assertEquals(2, layout.adSlotAt(11))
        assertEquals(9, layout.contentIndexAt(12))
        assertFalse(layout.isAd(12))
    }

    @Test
    fun noTrailingAdWhenContentEndsOnBoundary() {
        // 6 items, ad after every 3: an ad belongs after item 3 only (item 6 would be trailing).
        val layout = AdInterleaving(contentCount = 6, repeatEvery = 3, firstAt = 3)
        assertEquals(1, layout.adCount)
        assertEquals(7, layout.totalCount)
        assertTrue(layout.isAd(3))
        assertFalse(layout.isAd(6)) // last position is content, not an ad
    }

    @Test
    fun firstAtZeroPutsAdFirst() {
        val layout = AdInterleaving(contentCount = 5, repeatEvery = 2, firstAt = 0)
        assertTrue(layout.isAd(0))
        assertEquals(0, layout.adSlotAt(0))
        assertEquals(0, layout.contentIndexAt(1))
    }

    @Test
    fun noAdsWhenContentShorterThanFirstAt() {
        val layout = AdInterleaving(contentCount = 3, repeatEvery = 3, firstAt = 5)
        assertEquals(0, layout.adCount)
        assertEquals(3, layout.totalCount)
        assertFalse(layout.isAd(0))
        assertFalse(layout.isAd(2))
    }

    @Test
    fun emptyContentHasNoAds() {
        val layout = AdInterleaving(contentCount = 0, repeatEvery = 3, firstAt = 0)
        assertEquals(0, layout.adCount)
        assertEquals(0, layout.totalCount)
    }
}
