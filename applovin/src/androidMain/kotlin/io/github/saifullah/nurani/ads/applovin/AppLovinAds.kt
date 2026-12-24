package io.github.saifullah.nurani.ads.applovin

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import com.applovin.sdk.AppLovinMediationProvider
import com.applovin.sdk.AppLovinSdk
import com.applovin.sdk.AppLovinSdkInitializationConfiguration
import io.github.saifullah.nurani.ads.core.AdInitResult
import io.github.saifullah.nurani.ads.core.AdConfig
import io.github.saifullah.nurani.ads.core.AdLog
import io.github.saifullah.nurani.ads.core.AdLogger
import io.github.saifullah.nurani.ads.core.OnUserRewardedListener
import io.github.saifullah.nurani.ads.core.compose.PlatformContext
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

actual object AppLovinAds {
    private const val TAG = "AppLovinAds"
    private val log get() = AdLog(TAG, currentConfig?.adLogger)

    private var applicationContext: WeakReference<Context>? = null
    private var currentConfig: Config? = null

    private val mInterstitialAds = ConcurrentHashMap<String, WeakReference<AppLovinInterstitialAd>>()
    private val mRewardedAds = ConcurrentHashMap<String, WeakReference<AppLovinRewardedAd>>()

    class Config private constructor(
        val interstitialConfig: AdConfig,
        val rewardedConfig: AdConfig,
        val adLogger: AdLogger?,
        val testDeviceIds: List<String>
    ) {
        class Builder {
            private var defaultConfig: AdConfig? = null
            private var adLogger: AdLogger? = null
            private var interstitialConfig: AdConfig? = null
            private var rewardedConfig: AdConfig? = null
            private var testDeviceIds: List<String> = emptyList()

            fun setDefaultConfig(config: AdConfig): Builder {
                defaultConfig = config
                return this
            }

            fun setAdLogger(adLogger: AdLogger): Builder {
                this.adLogger = adLogger
                return this
            }

            fun setInterstitialConfig(config: AdConfig): Builder {
                interstitialConfig = config
                return this
            }

            fun setRewardedConfig(config: AdConfig): Builder {
                rewardedConfig = config
                return this
            }

            /** Advertising ids of your test phones. They get test ads for your own ad units. */
            fun setTestDeviceIds(ids: List<String>): Builder {
                testDeviceIds = ids
                return this
            }

            fun build(): Config {
                val fallbackConfig = defaultConfig ?: AdConfig.default
                return Config(
                    interstitialConfig = interstitialConfig ?: fallbackConfig,
                    rewardedConfig = rewardedConfig ?: fallbackConfig,
                    adLogger = adLogger,
                    testDeviceIds = testDeviceIds
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    @JvmStatic
    fun init(appContext: Context, sdkKey: String, config: Config, onComplete: ((Boolean) -> Unit)? = null) {
        applicationContext = WeakReference(appContext.applicationContext)
        currentConfig = config
        hasTestDevices = config.testDeviceIds.isNotEmpty()

        val initConfig = AppLovinSdkInitializationConfiguration.builder(sdkKey, appContext)
            .setMediationProvider(AppLovinMediationProvider.MAX)
            .setTestDeviceAdvertisingIds(config.testDeviceIds)
            .build()

        AppLovinSdk.getInstance(appContext).initialize(initConfig) {
            log.d("SDK ready")
            onComplete?.invoke(true)
        }
    }

    @JvmStatic
    fun init(appContext: Context, sdkKey: String) {
        init(appContext, sdkKey, Config.Builder().build())
    }

    actual fun init(
        context: PlatformContext,
        androidSdkKey: String,
        iosSdkKey: String,
        testDeviceIds: List<String>,
        onComplete: ((AdInitResult) -> Unit)?
    ) {
        init(context, androidSdkKey, Config.Builder().setTestDeviceIds(testDeviceIds).build()) { success ->
            onComplete?.invoke(AdInitResult(success))
        }
    }

    @JvmStatic
    actual fun isInitialized(): Boolean = applicationContext?.get() != null

    private fun checkInitialized() {
        if (applicationContext == null) {
            throw IllegalStateException("AppLovinAds is not initialized. Call AppLovinAds.init(appContext, sdkKey) first.")
        }
    }

    private fun getContext(): Context {
        return applicationContext?.get() ?: throw IllegalStateException("Context lost. Reinitialize AppLovinAds.")
    }

    @JvmStatic
    fun loadInterstitialAd(adUnitId: String) {
        checkInitialized()
        val ref = mInterstitialAds[adUnitId]
        var ad = ref?.get()
        if (ad == null) {
            ad = AppLovinInterstitialAd(getContext(), adUnitId, currentConfig!!.interstitialConfig, null)
            mInterstitialAds[adUnitId] = WeakReference(ad)
        }
        if (!ad.isAdLoading) {
            ad.loadAd()
        }
    }

    @JvmStatic
    fun showInterstitialAd(activity: Activity, adUnitId: String) {
        checkInitialized()
        val ad = mInterstitialAds[adUnitId]?.get()
        if (ad != null && ad.isAdAvailable) {
            ad.showAd(activity)
        } else {
            log.e("no interstitial ad ready for $adUnitId")
        }
    }

    @JvmStatic
    fun loadRewardedAd(adUnitId: String) {
        checkInitialized()
        val ref = mRewardedAds[adUnitId]
        var ad = ref?.get()
        if (ad == null) {
            ad = AppLovinRewardedAd(getContext(), adUnitId, currentConfig!!.rewardedConfig, null)
            mRewardedAds[adUnitId] = WeakReference(ad)
        }
        if (!ad.isAdLoading) {
            ad.loadAd()
        }
    }

    @JvmStatic
    fun showRewardedAd(activity: Activity, adUnitId: String) {
        showRewardedAd(activity, adUnitId, object : OnUserRewardedListener {
            override fun onUserRewarded() = Unit
        })
    }

    @JvmStatic
    fun showRewardedAd(activity: Activity, adUnitId: String, listener: OnUserRewardedListener) {
        checkInitialized()
        val ad = mRewardedAds[adUnitId]?.get()
        if (ad != null && ad.isAdAvailable) {
            ad.showAd(activity, listener)
        } else {
            log.e("no rewarded ad ready for $adUnitId")
        }
    }
}
