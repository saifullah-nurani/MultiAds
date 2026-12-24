package io.github.saifullah.nurani.ads.core

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.saifullah.nurani.ads.core.utils.elapsedMillis

/**
 * @param isFullScreenAdReady Set by ads that cover the app: whether one is loaded and not shown yet.
 * [FullScreenAds] follows these ads.
 * @param canLoadBehindAd Whether the SDK keeps the current ad while the next one loads. If not, a
 * request waits until the open ad has closed, and a timed refresh leaves a ready ad alone.
 */
@Stable
class AdStateManager(
    private val reloadPolicies: Set<AdReloadPolicy>,
    private val failedAdRetryRule: AdFailedRetryRule,
    refreshStrategy: AdRefreshStrategy,
    logger: AdLogger? = null,
    private val scheduler: Scheduler = Scheduler(),
    tag: String?,
    private val isFullScreenAdReady: (() -> Boolean)? = null,
    private val canLoadBehindAd: Boolean = false,
    private val onLoadAd: () -> Unit,
) : DefaultAdLifecycleManager(), AdLoadCallback, AdContentCallback {
    private val name: String = tag ?: "Ad"
    private var log = AdLog(name, logger)
    var logger: AdLogger? = logger
        set(value) {
            field = value
            log = AdLog(name, value)
        }
    private val maxAttempt = failedAdRetryRule.maxRetry
    private var refreshIntervalMillis: Long = -1
    private var preserveOnFailure: Boolean = true
    val shouldPreserveOnFailure get() = preserveOnFailure
    private var isRefreshingEnabled = false
    private var adLoadType: LoadType = LoadType.Usual
    private var _isAdAvailable by mutableStateOf(false)
    val isAdAvailable: Boolean get() = _isAdAvailable
    private var _isAdLoading by mutableStateOf(false)
    val isAdLoading: Boolean get() = _isAdLoading
    private var _isRetryingAdFailedLoad by mutableStateOf(false)
    val isRetryingAdFailedLoad get() = _isRetryingAdFailedLoad
    private var _isAdRefreshing by mutableStateOf(false)
    val isAdRefreshing: Boolean get() = _isAdRefreshing
    private var _isAdReloading by mutableStateOf(false)
    val isAdReloading: Boolean get() = _isAdReloading
    private var _isAdLoadScheduled by mutableStateOf(false)
    val isAdLoadScheduled: Boolean get() = _isAdLoadScheduled
    private var _attemptCount by mutableIntStateOf(0)
    val attemptCount: Int get() = _attemptCount
    private var resumeScheduledLoadOnStart = false
    private var isLifecycleStarted = true
    private var isDestroyed = false
    private var loadedAt = 0L
    // Set once the ad has closed and no other is loaded: a late impression is not a new show.
    private var isAdOver = true
    // The ad is on screen or about to be, as far as the SDK told us.
    private var inUseUntil = 0L
    private var loadWhenClosed = false

    private val adLoadRunnable: () -> Unit = {
        _isAdLoadScheduled = false
        loadAdIfNotLoading()
    }

    init {
        if (refreshStrategy is AdRefreshStrategy.Periodic) {
            refreshIntervalMillis = refreshStrategy.intervalMillis
            preserveOnFailure = refreshStrategy.preserveOnFailure
            isRefreshingEnabled = refreshIntervalMillis > 0
        }
    }


    fun loadAd() {
        isDestroyed = false
        _attemptCount = 0
        resumeScheduledLoadOnStart = false
        adLoadType = LoadType.Usual
        cancelSchedule()
        loadAdIfNotLoading()
    }

    fun loadAdIfIdle() {
        if (isAdAvailable || isAdLoading || isAdLoadScheduled) {
            log.d("load skipped, an ad is ready or on its way")
            return
        }
        _attemptCount = 0
        adLoadType = LoadType.Usual
        loadAdIfNotLoading()
    }

    private fun loadAdIfNotLoading() {
        if (isAdLoading) {
            log.d("load skipped, already loading")
            return
        }
        // Most SDKs drop the ready ad for the new request, and a failed one would leave nothing to show.
        if (adLoadType == LoadType.Refreshing && !canLoadBehindAd && isFullScreenAdReady?.invoke() == true) {
            log.d("refresh skipped, the ad is still waiting to be shown")
            scheduleAdLoad(refreshIntervalMillis, LoadType.Refreshing)
            return
        }
        loadWhenClosed = !canLoadBehindAd && isInUse
        if (loadWhenClosed) {
            log.d("the next ad loads once this one has closed")
            return
        }
        resetLoadState()
        _isAdLoading = true
        when (adLoadType) {
            LoadType.Usual -> {}
            LoadType.Reloading -> _isAdReloading = true
            LoadType.Refreshing -> _isAdRefreshing = true
            LoadType.FailedAd -> {
                _attemptCount++
                _isRetryingAdFailedLoad = true
            }
        }

        log.d(
            when (adLoadType) {
                LoadType.Usual -> "loading"
                LoadType.Reloading -> "loading the next ad"
                LoadType.Refreshing -> "refreshing"
                LoadType.FailedAd -> "loading again, retry $_attemptCount of $maxAttempt"
            },
        )
        onLoadAd()
    }

    // -----------------------------
    // Load Callbacks
    // -----------------------------

    override fun onAdLoaded() {
        resetLoadState()
        _attemptCount = 0
        resumeScheduledLoadOnStart = false
        _isAdAvailable = true
        loadedAt = elapsedMillis()
        isAdOver = false

        log.d("loaded")

        // While stopped, onStart schedules it.
        if (isRefreshingEnabled && isLifecycleStarted) {
            scheduleAdLoad(refreshIntervalMillis, LoadType.Refreshing)
        }
    }

    override fun onAdFailedToLoad(error: AdError?) {

        // Note: we don't set _isAdAvailable to false here if preserveOnFailure is true
        // and an ad was already available.
        resetLoadState()
        if (maxAttempt > 0 && _attemptCount < maxAttempt) {
            val delay = failedAdRetryRule.getDelayMillis(_attemptCount)
            if (isLifecycleStarted) {
                log.d("failed to load: ${error.reason()}. Next try in ${delay / 1000} s")
                scheduleAdLoad(delay, LoadType.FailedAd)
            } else {
                adLoadType = LoadType.FailedAd
                resumeScheduledLoadOnStart = true
                _isRetryingAdFailedLoad = true
                log.d("failed to load: ${error.reason()}. Next try when the app is back in front")
            }
        } else {
            resumeScheduledLoadOnStart = false
            log.e("failed to load: ${error.reason()}" + if (maxAttempt > 0) ". Gave up after $_attemptCount retries" else "")
        }
    }

    /** True once the loaded ad is [millis] old; time asleep counts too. */
    fun isAdOlderThan(millis: Long): Boolean = elapsedMillis() - loadedAt >= millis

    fun finalFailureCallback(callback: AdLoadCallback?): AdLoadCallback? = callback?.let { delegate ->
        object : AdLoadCallback {
            override fun onAdLoaded() {
                delegate.onAdLoaded()
            }

            override fun onAdFailedToLoad(error: AdError?) {
                if (!isRetryingAdFailedLoad) {
                    delegate.onAdFailedToLoad(error)
                }
            }
        }
    }

    private fun resetLoadState() {
        _isAdLoading = false
        _isAdRefreshing = false
        _isRetryingAdFailedLoad = false
        _isAdReloading = false
    }

    // -----------------------------
    // Ad Content Callbacks
    // -----------------------------

    override fun onAdDismissed() {
        log.d("closed")
        onAdOver()
        reloadAdWhen(AdReloadPolicy.OnDismissed)
    }

    override fun onAdClicked() {
        log.d("clicked")
        reloadAdWhen(AdReloadPolicy.OnClicked)
    }

    override fun onAdFailedToShow(error: AdError?) {
        log.e("failed to show: ${error.reason()}")
        onAdOver()
        reloadAdWhen(AdReloadPolicy.OnFailedToShow)
    }

    /** From the show call until the ad has closed. SDKs may still call it ready, but it is not. */
    val isInUse: Boolean get() = elapsedMillis() < inUseUntil

    /** Call right before the SDK shows the ad. */
    fun onAdShowing() {
        inUseUntil = elapsedMillis() + SHOW_START_MILLIS
    }

    // Some networks report only one of these two.
    override fun onAdDisplayed() {
        log.d("impression")
        onAdOnScreen()
    }

    override fun onAdShowed() {
        log.d("shown")
        onAdOnScreen()
    }

    private fun onAdOnScreen() {
        if (isFullScreenAdReady == null || isAdOver) return
        inUseUntil = elapsedMillis() + LONGEST_AD_MILLIS
        FullScreenAds.tracker.shown(this)
    }

    private fun onAdOver() {
        val isNextReady = isFullScreenAdReady ?: return
        inUseUntil = 0L
        isAdOver = !isNextReady()
        FullScreenAds.tracker.ended(this)
    }

    // -----------------------------
    // Lifecycle
    // -----------------------------

    override fun onDestroy() {
        isDestroyed = true
        isLifecycleStarted = false
        resumeScheduledLoadOnStart = false
        cancelSchedule()
        resetLoadState()
        _isAdAvailable = false
        onAdOver()
        super.onDestroy()
    }

    override fun onStop() {
        isLifecycleStarted = false
        resumeScheduledLoadOnStart = resumeScheduledLoadOnStart || isAdLoadScheduled
        cancelSchedule()
    }

    override fun onStart() {
        isLifecycleStarted = true
        if (resumeScheduledLoadOnStart && !isAdLoading) {
            resumeScheduledLoadOnStart = false
            loadAdIfNotLoading()
        } else if (isRefreshingEnabled && !isAdLoading) {
            scheduleAdLoad(refreshIntervalMillis, LoadType.Refreshing)
        }
    }

    // -----------------------------
    // Reload Logic
    // -----------------------------

    private fun reloadAdWhen(policy: AdReloadPolicy) {

        if (isDestroyed || (policy !in reloadPolicies && !loadWhenClosed)) return
        if (isFullScreenAdReady?.invoke() == true) {
            log.d("the next ad is already loaded")
            return
        }

        cancelSchedule()
        adLoadType = LoadType.Reloading
        loadAdIfNotLoading()
    }

    private fun scheduleAdLoad(delayMillis: Long, type: LoadType) {
        cancelSchedule()
        adLoadType = type
        _isAdLoadScheduled = true
        if (type == LoadType.FailedAd) {
            _isRetryingAdFailedLoad = true
        }
        scheduler.schedule(delayMillis, adLoadRunnable)
    }

    private fun cancelSchedule() {
        scheduler.cancel(adLoadRunnable)
        _isAdLoadScheduled = false
    }

    private fun AdError?.reason(): String = if (this == null) "no reason given" else "$message (code $code)"

    private enum class LoadType {
        Usual, FailedAd, Reloading, Refreshing;
    }

    private companion object {
        // How long an SDK may take to open its screen.
        const val SHOW_START_MILLIS = 10_000L
    }
}
