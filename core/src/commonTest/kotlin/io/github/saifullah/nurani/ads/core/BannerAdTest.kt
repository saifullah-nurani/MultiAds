package io.github.saifullah.nurani.ads.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Banners written inline are created again on every recomposition and must not look like new ones. */
class BannerAdTest {

    @Test
    fun theSameSizeIsTheSameBanner() {
        assertEquals(BannerAd.Fixed(AdSize.BANNER), BannerAd.Fixed(AdSize.BANNER))
        assertEquals(BannerAd.Fixed(AdSize.BANNER).hashCode(), BannerAd.Fixed(AdSize.BANNER).hashCode())
        assertNotEquals(BannerAd.Fixed(AdSize.BANNER), BannerAd.Fixed(AdSize.LARGE_BANNER))
    }

    @Test
    fun randomSizesCompareInAnyOrder() {
        val banner = BannerAd.Random(AdSize.BANNER, AdSize.LARGE_BANNER)
        assertEquals(banner, BannerAd.Random(AdSize.LARGE_BANNER, AdSize.BANNER))
        assertEquals(banner.hashCode(), BannerAd.Random(AdSize.LARGE_BANNER, AdSize.BANNER).hashCode())
        assertNotEquals<BannerAd<AdSize>>(BannerAd.Random(AdSize.BANNER), BannerAd.Fixed(AdSize.BANNER))
    }
}
