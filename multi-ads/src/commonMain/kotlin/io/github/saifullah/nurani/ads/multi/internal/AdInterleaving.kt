package io.github.saifullah.nurani.ads.multi.internal

/**
 * Maps the positions of a list that mixes real content with ads placed at a fixed cadence.
 *
 * There are [contentCount] content items. An ad is inserted after every [repeatEvery] of them, the
 * first after [firstAt] items. No ad is placed after the last content item, so a list never ends on
 * an ad. All maths is O(1); nothing is allocated per position.
 *
 * Positions, content indices and ad slots are all zero-based. An ad slot is a stable identity for
 * the nth injected ad (0, 1, 2 ...), used as its retained-view key so scrolling keeps the same ad.
 */
internal class AdInterleaving(
    val contentCount: Int,
    repeatEvery: Int,
    firstAt: Int,
) {
    private val step: Int = repeatEvery.coerceAtLeast(1)
    private val offset: Int = firstAt.coerceAtLeast(0)
    private val stride: Int = step + 1

    /** How many ads are injected for this content count. */
    val adCount: Int = if (contentCount <= offset) 0 else (contentCount - offset - 1) / step + 1

    /** Total number of list positions: content plus ads. */
    val totalCount: Int = contentCount + adCount

    /** True when [position] holds an ad rather than a content item. */
    fun isAd(position: Int): Boolean {
        if (position < offset) return false
        val delta = position - offset
        return delta % stride == 0 && delta / stride < adCount
    }

    /** The ad slot at [position]. Only meaningful when [isAd] is true. */
    fun adSlotAt(position: Int): Int = (position - offset) / stride

    /** The content index at [position]. Only meaningful when [isAd] is false. */
    fun contentIndexAt(position: Int): Int = position - adsBefore(position)

    private fun adsBefore(position: Int): Int {
        if (position <= offset) return 0
        return ((position - offset - 1) / stride + 1).coerceAtMost(adCount)
    }
}
