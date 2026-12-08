package io.github.saifullah.nurani.ads.multi.models

import kotlin.math.pow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

enum class AdNetwork {
    ADMOB,
    APPLOVIN,
    META,
    VUNGLE,
    INMOBI,
    PANGLE,
    IRONSOURCE
}

/** One network in a waterfall. A lower [priority] number is tried first. */
data class AdNetworkConfig(
    val network: AdNetwork,
    val adUnitId: String,
    val priority: Int
)

/**
 * Retry of the whole waterfall. Individual networks never retry on their own inside a
 * waterfall; when every network of a cycle has failed, the waterfall starts again from the
 * highest priority after a delay, up to [maxCycles] more times.
 *
 * Delay before retry `n` (1-based) is `delayMillis * multiplier^(n-1)`, capped at [maxDelayMillis].
 */
data class WaterfallRetry(
    val maxCycles: Int = 3,
    val delayMillis: Long = 5_000,
    val multiplier: Float = 2f,
    val maxDelayMillis: Long = 60_000
) {
    init {
        require(maxCycles >= 0) { "maxCycles must be >= 0" }
        require(delayMillis >= 0) { "delayMillis must be >= 0" }
        require(multiplier >= 1f) { "multiplier must be >= 1" }
        require(maxDelayMillis >= 0) { "maxDelayMillis must be >= 0" }
    }

    internal fun delayForRetry(retryNumber: Int): Long {
        val raw = delayMillis * multiplier.toDouble().pow((retryNumber - 1).coerceAtLeast(0))
        return raw.coerceAtMost(maxDelayMillis.toDouble()).toLong()
    }

    companion object {
        /** A failed waterfall is reported at once and not started again automatically. */
        val None = WaterfallRetry(maxCycles = 0)
    }
}

/**
 * When an ad is loaded again without the app asking.
 *
 * @param intervalMillis Load a fresh ad every this many milliseconds while one is held (a banner
 *   swaps to the new creative only once it has loaded). After a waterfall gives up, the next
 *   attempt also waits this long. `0` turns timed reloading off.
 * @param afterShow Full-screen formats: start loading the next ad once the shown one is dismissed
 *   or failed to show.
 * @param onExpiry Full-screen formats: load a new ad when the held one expires.
 * @param expiryMillis How long a loaded full-screen ad stays usable. `null` uses the format
 *   default (about 1 hour, 4 hours for app open); `0` never expires it.
 */
data class AutoReload(
    val intervalMillis: Long = 0,
    val afterShow: Boolean = true,
    val onExpiry: Boolean = true,
    val expiryMillis: Long? = null
) {
    init {
        require(intervalMillis >= 0) { "intervalMillis must be >= 0" }
        require(expiryMillis == null || expiryMillis >= 0) { "expiryMillis must be >= 0" }
    }

    companion object {
        /** Nothing reloads by itself; the app calls `loadAd()` when it wants an ad. */
        val Disabled = AutoReload(intervalMillis = 0, afterShow = false, onExpiry = false)
    }
}

/**
 * @param maxConcurrentLoads How many networks request at the same time (1, 2, 3, ...). When one
 *   fails or times out, the next network by priority starts in its place. `0`
 *   ([WaterfallConfig.ALL_NETWORKS]) starts every network at once.
 * @param networkTimeoutMillis A network that has not answered in this time counts as failed.
 *   `0` waits for the SDK's own answer.
 * @param priorityGraceMillis When a lower-priority network loads while a higher-priority one is
 *   still loading, wait at most this long for the higher one before taking the loaded ad.
 */
data class WaterfallConfig(
    val networks: List<AdNetworkConfig>,
    val maxConcurrentLoads: Int = DEFAULT_CONCURRENT_LOADS,
    val networkTimeoutMillis: Long = DEFAULT_NETWORK_TIMEOUT_MS,
    val priorityGraceMillis: Long = DEFAULT_PRIORITY_GRACE_MS,
    val retry: WaterfallRetry = WaterfallRetry(),
    val autoReload: AutoReload = AutoReload()
) {
    init {
        require(maxConcurrentLoads >= 0) { "maxConcurrentLoads must be >= 0 (0 = all networks at once)" }
        require(networkTimeoutMillis >= 0) { "networkTimeoutMillis must be >= 0" }
        require(priorityGraceMillis >= 0) { "priorityGraceMillis must be >= 0" }
    }

    /** Networks in the order they are tried: priority, then declaration order. */
    internal val orderedNetworks: List<AdNetworkConfig>
        get() = networks.sortedBy { it.priority }

    /** The number of networks allowed to load at once; `0` means no limit. */
    internal val concurrencyLimit: Int
        get() = if (maxConcurrentLoads == ALL_NETWORKS) Int.MAX_VALUE else maxConcurrentLoads

    companion object {
        const val DEFAULT_CONCURRENT_LOADS = 3

        /** Pass as `maxConcurrentLoads` to start every network at once. */
        const val ALL_NETWORKS = 0
        const val DEFAULT_NETWORK_TIMEOUT_MS = 10_000L
        const val DEFAULT_PRIORITY_GRACE_MS = 1_500L
    }
}

@DslMarker
annotation class WaterfallDsl

@WaterfallDsl
class WaterfallRetryBuilder internal constructor() {
    var maxCycles: Int = 3
    var delay: Duration = 5.seconds
    var multiplier: Float = 2f
    var maxDelay: Duration = 60.seconds

    internal fun build() = WaterfallRetry(
        maxCycles = maxCycles,
        delayMillis = delay.inWholeMilliseconds,
        multiplier = multiplier,
        maxDelayMillis = maxDelay.inWholeMilliseconds
    )
}

@WaterfallDsl
class AutoReloadBuilder internal constructor() {
    /** `Duration.ZERO` turns timed reloading off. */
    var interval: Duration = Duration.ZERO
    var afterShow: Boolean = true
    var onExpiry: Boolean = true
    /** `null` uses the format default; `Duration.ZERO` never expires. */
    var expiry: Duration? = null

    /** Turns every automatic reload off. */
    fun disabled() {
        interval = Duration.ZERO
        afterShow = false
        onExpiry = false
    }

    internal fun build() = AutoReload(
        intervalMillis = interval.inWholeMilliseconds,
        afterShow = afterShow,
        onExpiry = onExpiry,
        expiryMillis = expiry?.inWholeMilliseconds
    )
}

@WaterfallDsl
class WaterfallConfigBuilder {
    private val networks = mutableListOf<AdNetworkConfig>()
    private var maxConcurrentLoads: Int = WaterfallConfig.DEFAULT_CONCURRENT_LOADS
    private var networkTimeoutMillis: Long = WaterfallConfig.DEFAULT_NETWORK_TIMEOUT_MS
    private var priorityGraceMillis: Long = WaterfallConfig.DEFAULT_PRIORITY_GRACE_MS
    private var retry: WaterfallRetry = WaterfallRetry()
    private var autoReload: AutoReload = AutoReload()

    /** Networks loading at the same time: 1, 2, 3, ... or `0` for all networks at once. */
    fun maxConcurrentLoads(value: Int) {
        maxConcurrentLoads = value.coerceAtLeast(WaterfallConfig.ALL_NETWORKS)
    }

    fun networkTimeout(value: Duration) {
        networkTimeoutMillis = value.inWholeMilliseconds.coerceAtLeast(0)
    }

    fun priorityGrace(value: Duration) {
        priorityGraceMillis = value.inWholeMilliseconds.coerceAtLeast(0)
    }

    fun retry(block: WaterfallRetryBuilder.() -> Unit) {
        retry = WaterfallRetryBuilder().apply(block).build()
    }

    fun noRetry() {
        retry = WaterfallRetry.None
    }

    fun autoReload(block: AutoReloadBuilder.() -> Unit) {
        autoReload = AutoReloadBuilder().apply(block).build()
    }

    fun network(
        network: AdNetwork,
        adUnitId: String,
        priority: Int
    ) {
        networks += AdNetworkConfig(
            network = network,
            adUnitId = adUnitId,
            priority = priority
        )
    }

    fun admob(adUnitId: String, priority: Int) = network(AdNetwork.ADMOB, adUnitId, priority)
    fun applovin(adUnitId: String, priority: Int) = network(AdNetwork.APPLOVIN, adUnitId, priority)
    fun meta(placementId: String, priority: Int) = network(AdNetwork.META, placementId, priority)
    fun vungle(placementId: String, priority: Int) = network(AdNetwork.VUNGLE, placementId, priority)
    fun inmobi(placementId: Long, priority: Int) = network(AdNetwork.INMOBI, placementId.toString(), priority)
    fun pangle(adUnitId: String, priority: Int) = network(AdNetwork.PANGLE, adUnitId, priority)
    fun ironsource(adUnitId: String, priority: Int) = network(AdNetwork.IRONSOURCE, adUnitId, priority)

    internal fun build(): WaterfallConfig {
        return WaterfallConfig(
            networks = networks.toList(),
            maxConcurrentLoads = maxConcurrentLoads,
            networkTimeoutMillis = networkTimeoutMillis,
            priorityGraceMillis = priorityGraceMillis,
            retry = retry,
            autoReload = autoReload
        )
    }
}

fun waterfallConfig(block: WaterfallConfigBuilder.() -> Unit): WaterfallConfig {
    return WaterfallConfigBuilder().apply(block).build()
}

fun waterfallConfig(
    vararg networks: AdNetworkConfig,
    maxConcurrentLoads: Int = WaterfallConfig.DEFAULT_CONCURRENT_LOADS
): WaterfallConfig {
    return WaterfallConfig(
        networks = networks.asList(),
        maxConcurrentLoads = maxConcurrentLoads.coerceAtLeast(WaterfallConfig.ALL_NETWORKS)
    )
}
