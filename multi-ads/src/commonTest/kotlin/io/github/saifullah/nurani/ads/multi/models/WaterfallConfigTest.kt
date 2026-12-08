package io.github.saifullah.nurani.ads.multi.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class WaterfallConfigTest {
    private val admob = AdNetworkConfig(AdNetwork.ADMOB, "a", 1)

    @Test
    fun defaultIsThreeAtOnce() {
        assertEquals(3, WaterfallConfig(listOf(admob)).maxConcurrentLoads)
        assertEquals(3, waterfallConfig { admob("a", 1) }.maxConcurrentLoads)
    }

    @Test
    fun builderKeepsChosenConcurrency() {
        for (n in 0..4) {
            val config = waterfallConfig {
                maxConcurrentLoads(n)
                admob("a", 1)
            }
            assertEquals(n, config.maxConcurrentLoads)
        }
    }

    @Test
    fun zeroMeansNoLimit() {
        val config = WaterfallConfig(listOf(admob), maxConcurrentLoads = WaterfallConfig.ALL_NETWORKS)
        assertEquals(Int.MAX_VALUE, config.concurrencyLimit)
        assertEquals(2, WaterfallConfig(listOf(admob), maxConcurrentLoads = 2).concurrencyLimit)
    }

    @Test
    fun negativeIsRejectedByConstructorAndClampedByBuilders() {
        assertFailsWith<IllegalArgumentException> { WaterfallConfig(listOf(admob), maxConcurrentLoads = -1) }
        assertEquals(0, waterfallConfig { maxConcurrentLoads(-5); admob("a", 1) }.maxConcurrentLoads)
        assertEquals(0, waterfallConfig(admob, maxConcurrentLoads = -5).maxConcurrentLoads)
    }
}
