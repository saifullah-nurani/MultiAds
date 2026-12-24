package io.github.saifullah.nurani.ads.multi.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.layout.LazyLayoutIntervalContent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositeKeyHashCode
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.currentCompositeKeyHashCode
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.saifullah.nurani.ads.core.AdSize
import io.github.saifullah.nurani.ads.core.BannerAd
import io.github.saifullah.nurani.ads.multi.internal.AdInterleaving
import io.github.saifullah.nurani.ads.multi.internal.LocalMinRetainedBanners
import io.github.saifullah.nurani.ads.multi.models.MultiAdListener
import io.github.saifullah.nurani.ads.multi.models.MultiBannerAdConfig
import io.github.saifullah.nurani.ads.multi.models.MultiNativeAdConfig
import io.github.saifullah.nurani.ads.multi.models.WaterfallConfig
import io.github.saifullah.nurani.ads.multi.models.multiBannerAdConfig
import io.github.saifullah.nurani.ads.multi.models.multiNativeAdConfig

// Keys for the list itself. Strings, because Android crashes on list keys that do not fit in a Bundle.
private const val AD_ITEM_KEY = "io.github.saifullah.nurani.ads.multi.ad:"
private const val CONTENT_ITEM_KEY = "io.github.saifullah.nurani.ads.multi.item:"

private const val AD_ITEM_CONTENT_TYPE = "io.github.saifullah.nurani.ads.multi.ad-item"

// Which kept ad belongs to a slot, so scrolling back shows the loaded ad instead of asking for a new
// one. The position keeps two lists on one screen, such as tabs, from taking each other's ads, and
// the block does the same for two blocks in one list.
private data class AdSlotKey(val listPosition: CompositeKeyHashCode, val block: Int, val slot: Int)

@Composable
private fun adSlotKey(block: Int, slot: Int): Any = AdSlotKey(currentCompositeKeyHashCode, block, slot)

/** The list keys of one block with ads. [block] keeps them apart from those of the list's other blocks. */
private class AdBlockKeys<T>(
    private val block: Int,
    private val layout: AdInterleaving,
    private val items: List<T>,
    private val itemKey: ((item: T) -> Any)?,
) : (Int) -> Any {
    override fun invoke(position: Int): Any {
        if (layout.isAd(position)) return "$AD_ITEM_KEY$block:${layout.adSlotAt(position)}"
        val index = layout.contentIndexAt(position)
        return itemKey?.invoke(items[index]) ?: "$CONTENT_ITEM_KEY$block:$index"
    }
}

/** How many blocks with ads come before the next one in this list. */
private fun LazyListScope.adBlockCount(): Int {
    val earlier = (this as? LazyLayoutIntervalContent<*>)?.intervals ?: return 0
    var count = 0
    // Compose's forEach throws on an empty list.
    if (earlier.size > 0) earlier.forEach { if (it.value.key is AdBlockKeys<*>) count++ }
    return count
}

/** The in-feed banner size used by default: a 300x250 rectangle that expands only once filled. */
fun defaultInFeedBannerConfig(): MultiBannerAdConfig = multiBannerAdConfig {
    adSize = BannerAd.Fixed(AdSize.MEDIUM_RECTANGLE)
    expandWhenReady = true
    animateExpansion = true
}

/**
 * Places an ad into this list after every [repeatEvery] content items, the first after [firstAt].
 * No ad is placed after the last item, so the list never ends on an ad. One list can have several
 * of these blocks.
 *
 * The ad composable receives a zero-based [ad] slot; give it to the ad as its `key` so the ad is
 * kept across scrolling. Content indices passed to [item] are the caller's own indices — injecting
 * ads never shifts them. As in any lazy list, Android needs [itemKey] to return something that fits
 * in a `Bundle`, such as a string or a number.
 *
 * This is the format-agnostic layout: pass any ad composable. For a waterfall banner, prefer
 * [itemsWithBannerAds], which wires the slot key for you.
 */
fun <T> LazyListScope.itemsWithAds(
    items: List<T>,
    repeatEvery: Int,
    firstAt: Int = repeatEvery,
    itemKey: ((item: T) -> Any)? = null,
    itemContentType: ((item: T) -> Any?)? = null,
    ad: @Composable LazyItemScope.(slot: Int) -> Unit,
    item: @Composable LazyItemScope.(item: T) -> Unit,
) {
    val layout = AdInterleaving(items.size, repeatEvery, firstAt)
    items(
        count = layout.totalCount,
        key = AdBlockKeys(adBlockCount(), layout, items, itemKey),
        contentType = { position ->
            if (layout.isAd(position)) AD_ITEM_CONTENT_TYPE
            else itemContentType?.invoke(items[layout.contentIndexAt(position)])
        },
    ) { position ->
        if (layout.isAd(position)) ad(layout.adSlotAt(position))
        else item(items[layout.contentIndexAt(position)])
    }
}

/**
 * Places a waterfall banner into this list after every [repeatEvery] content items, the first after
 * [firstAt]. Each ad keeps its own loaded banner across scrolling and does not reload; content
 * indices passed to [item] stay the caller's own.
 *
 * Use inside a `LazyColumn` or `LazyRow`. To keep more off-screen ads loaded, wrap the list in
 * [ProvideAdListCapacity]; [LazyAdsColumn] and [LazyAdsRow] do that for you.
 */
fun <T> LazyListScope.itemsWithBannerAds(
    items: List<T>,
    waterfallConfig: WaterfallConfig,
    repeatEvery: Int,
    firstAt: Int = repeatEvery,
    adConfig: MultiBannerAdConfig = defaultInFeedBannerConfig(),
    adListener: MultiAdListener? = null,
    itemKey: ((item: T) -> Any)? = null,
    itemContentType: ((item: T) -> Any?)? = null,
    item: @Composable LazyItemScope.(item: T) -> Unit,
) {
    val block = adBlockCount()
    itemsWithAds(
        items = items,
        repeatEvery = repeatEvery,
        firstAt = firstAt,
        itemKey = itemKey,
        itemContentType = itemContentType,
        ad = { slot ->
            MultiBannerAd(
                waterfallConfig = waterfallConfig,
                config = adConfig,
                adListener = adListener,
                key = adSlotKey(block, slot),
            )
        },
        item = item,
    )
}

/**
 * Places a waterfall native ad into this list after every [repeatEvery] content items, the first
 * after [firstAt], drawn with one of the built-in templates (see [MultiNativeAdConfig]). Each ad
 * keeps its own loaded native ad across scrolling, and content indices stay the caller's own.
 */
fun <T> LazyListScope.itemsWithNativeAds(
    items: List<T>,
    waterfallConfig: WaterfallConfig,
    repeatEvery: Int,
    firstAt: Int = repeatEvery,
    adConfig: MultiNativeAdConfig = multiNativeAdConfig(),
    adListener: MultiAdListener? = null,
    itemKey: ((item: T) -> Any)? = null,
    itemContentType: ((item: T) -> Any?)? = null,
    item: @Composable LazyItemScope.(item: T) -> Unit,
) {
    val block = adBlockCount()
    itemsWithAds(
        items = items,
        repeatEvery = repeatEvery,
        firstAt = firstAt,
        itemKey = itemKey,
        itemContentType = itemContentType,
        ad = { slot ->
            MultiNativeAd(
                waterfallConfig = waterfallConfig,
                config = adConfig,
                adListener = adListener,
                key = adSlotKey(block, slot),
            )
        },
        item = item,
    )
}

/**
 * Keeps at least [maxRetainedAds] off-screen ad views loaded for reuse while scrolling. Wrap a
 * `LazyColumn`/`LazyRow` that uses [itemsWithBannerAds] in this to raise the default. Higher values
 * scroll more smoothly but hold more ad views in memory.
 */
@Composable
fun ProvideAdListCapacity(maxRetainedAds: Int, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMinRetainedBanners provides maxRetainedAds, content = content)
}

/**
 * A `LazyColumn` that shows a waterfall banner after every [repeatEvery] items, the first after
 * [firstAt]. Ads are counted and keyed for you, kept across scrolling, and never shift the indices
 * of your own content.
 *
 * For a custom list, use [LazyListScope.itemsWithBannerAds] inside your own `LazyColumn` instead.
 */
@Composable
fun <T> LazyAdsColumn(
    items: List<T>,
    waterfallConfig: WaterfallConfig,
    repeatEvery: Int,
    modifier: Modifier = Modifier,
    firstAt: Int = repeatEvery,
    maxRetainedAds: Int = DEFAULT_MAX_RETAINED_ADS,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(0.dp),
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    userScrollEnabled: Boolean = true,
    adConfig: MultiBannerAdConfig = defaultInFeedBannerConfig(),
    adListener: MultiAdListener? = null,
    itemKey: ((item: T) -> Any)? = null,
    itemContentType: ((item: T) -> Any?)? = null,
    item: @Composable LazyItemScope.(item: T) -> Unit,
) {
    ProvideAdListCapacity(maxRetainedAds) {
        LazyColumn(
            modifier = modifier,
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            userScrollEnabled = userScrollEnabled,
        ) {
            itemsWithBannerAds(
                items = items,
                waterfallConfig = waterfallConfig,
                repeatEvery = repeatEvery,
                firstAt = firstAt,
                adConfig = adConfig,
                adListener = adListener,
                itemKey = itemKey,
                itemContentType = itemContentType,
                item = item,
            )
        }
    }
}

/**
 * A `LazyRow` that shows a waterfall banner after every [repeatEvery] items, the first after
 * [firstAt]. See [LazyAdsColumn] for how ads are counted, keyed and retained.
 */
@Composable
fun <T> LazyAdsRow(
    items: List<T>,
    waterfallConfig: WaterfallConfig,
    repeatEvery: Int,
    modifier: Modifier = Modifier,
    firstAt: Int = repeatEvery,
    maxRetainedAds: Int = DEFAULT_MAX_RETAINED_ADS,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(0.dp),
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    userScrollEnabled: Boolean = true,
    adConfig: MultiBannerAdConfig = defaultInFeedBannerConfig(),
    adListener: MultiAdListener? = null,
    itemKey: ((item: T) -> Any)? = null,
    itemContentType: ((item: T) -> Any?)? = null,
    item: @Composable LazyItemScope.(item: T) -> Unit,
) {
    ProvideAdListCapacity(maxRetainedAds) {
        LazyRow(
            modifier = modifier,
            state = state,
            contentPadding = contentPadding,
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment,
            userScrollEnabled = userScrollEnabled,
        ) {
            itemsWithBannerAds(
                items = items,
                waterfallConfig = waterfallConfig,
                repeatEvery = repeatEvery,
                firstAt = firstAt,
                adConfig = adConfig,
                adListener = adListener,
                itemKey = itemKey,
                itemContentType = itemContentType,
                item = item,
            )
        }
    }
}

/** Off-screen ad views kept loaded for reuse by [LazyAdsColumn]/[LazyAdsRow] by default. */
const val DEFAULT_MAX_RETAINED_ADS = 10
