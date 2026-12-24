package io.github.saifullah.nurani.ads.multi.internal

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import com.applovin.mediation.MaxAd
import com.applovin.mediation.MaxError
import com.applovin.mediation.nativeAds.MaxNativeAdListener
import com.applovin.mediation.nativeAds.MaxNativeAdLoader
import com.applovin.mediation.nativeAds.MaxNativeAdView
import com.applovin.mediation.nativeAds.MaxNativeAdViewBinder
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAd
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAdInteractionListener
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeAdLoadListener
import com.bytedance.sdk.openadsdk.api.nativeAd.PAGNativeRequest
import com.facebook.ads.NativeAdBase
import com.facebook.ads.NativeAdLayout
import com.facebook.ads.NativeBannerAd
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.AdChoicesView
import com.google.android.gms.ads.nativead.NativeAdView
import com.inmobi.ads.AdMetaInfo
import com.inmobi.ads.InMobiAdRequestStatus
import com.inmobi.ads.InMobiNative
import com.inmobi.ads.listeners.NativeAdEventListener
import com.inmobi.media.ads.nativeAd.InMobiNativeViewData
import com.vungle.ads.BaseAd
import com.vungle.ads.VungleError
import io.github.saifullah.nurani.ads.admob.AdmobUtils
import io.github.saifullah.nurani.ads.core.AdBadgePosition
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.NativeAdTemplate
import com.facebook.ads.Ad as MetaAd
import com.facebook.ads.AdError as MetaError
import com.facebook.ads.MediaView as MetaMediaView
import com.facebook.ads.NativeAd as MetaNative
import com.facebook.ads.NativeAdListener as MetaListener
import com.google.android.gms.ads.nativead.MediaView as AdmobMediaView
import com.google.android.gms.ads.nativead.NativeAd as AdmobNative
import com.vungle.ads.NativeAd as VungleNative
import com.vungle.ads.NativeAdListener as VungleListener
import com.vungle.ads.internal.ui.view.MediaView as VungleMediaView

internal class AdmobNativeAd(context: Context, private val adUnitId: String) : AndroidNativeAd(context) {
    private var ad: AdmobNative? = null
    private var root: NativeAdView? = null

    override fun load(listener: BannerAdListener) {
        AdLoader.Builder(context, adUnitId)
            .forNativeAd { loaded ->
                deliver(late = { loaded.destroy() }) {
                    ad = loaded
                    listener.onAdLoaded()
                }
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) =
                    deliver { listener.onAdFailedToLoad(AdmobUtils.adErrorFrom(error)) }

                override fun onAdImpression() = deliver { listener.onAdDisplayed() }
                override fun onAdClicked() = deliver { listener.onAdClicked() }
            })
            .build()
            .loadAd(AdRequest.Builder().build())
    }

    override fun bind(card: NativeAdCard, style: NativeAdStyle): View? {
        val ad = ad ?: return null
        card.fill(ad.headline, ad.body, ad.callToAction, ad.advertiser, ad.starRating)
        card.showIcon(ad.icon?.drawable)
        val view = NativeAdView(context)
        view.addView(card.view, FrameLayout.LayoutParams(MATCH, WRAP))
        view.headlineView = card.headline
        view.bodyView = card.body
        view.callToActionView = card.button
        view.iconView = card.icon
        view.advertiserView = card.advertiser
        view.adChoicesView = AdChoicesView(context).also { card.addChoices(it) }
        view.starRatingView = card.rating
        if (card.media != null) {
            val media = AdmobMediaView(context)
            media.mediaContent = ad.mediaContent
            card.showMedia(media)
            view.mediaView = media
        }
        // Last, so the SDK tracks finished views.
        view.setNativeAd(ad)
        root = view
        return view
    }

    override fun unbind() {
        root?.destroy()
        root = null
    }

    override fun release() {
        ad?.destroy()
        ad = null
    }
}

internal class MetaNativeAd(
    context: Context,
    placementId: String,
    template: NativeAdTemplate,
) : AndroidNativeAd(context) {
    // Meta sells layouts without media as a format of their own, from a Native Banner placement.
    private val ad: NativeAdBase =
        if (!template.hasMedia) NativeBannerAd(context, placementId)
        else MetaNative(context, placementId)

    override fun load(listener: BannerAdListener) {
        val events = object : MetaListener {
            override fun onAdLoaded(loaded: MetaAd?) = deliver { listener.onAdLoaded() }
            override fun onError(failed: MetaAd?, error: MetaError) =
                deliver { listener.onAdFailedToLoad(AdError(error.errorCode, error.errorMessage, error)) }

            override fun onLoggingImpression(shown: MetaAd?) = deliver { listener.onAdDisplayed() }
            override fun onAdClicked(clicked: MetaAd?) = deliver { listener.onAdClicked() }
            override fun onMediaDownloaded(ready: MetaAd?) = Unit
        }
        ad.loadAd(ad.buildLoadAdConfig().withAdListener(events).build())
    }

    override fun bind(card: NativeAdCard, style: NativeAdStyle): View? {
        if (!ad.isAdLoaded) return null
        card.fill(ad.adHeadline, ad.adBodyText, ad.adCallToAction, ad.advertiserName)
        val root = NativeAdLayout(context)
        root.addView(card.view, FrameLayout.LayoutParams(MATCH, WRAP))
        // Deprecated, but Meta still supports placing it by hand, which keeps it in the label's row.
        @Suppress("DEPRECATION")
        card.addChoices(com.facebook.ads.AdOptionsView(context, ad, root))
        when (ad) {
            is NativeBannerAd -> ad.registerViewForInteraction(card.view, card.icon ?: return null, card.clickable)
            is MetaNative -> {
                val media = MetaMediaView(context)
                card.showMedia(media)
                if (ad.adIcon == null) card.showIcon(null)
                val icon = card.icon
                if (icon == null) ad.registerViewForInteraction(card.view, media, card.clickable)
                else ad.registerViewForInteraction(card.view, media, icon, card.clickable)
            }
        }
        return root
    }

    override fun unbind() = ad.unregisterView()

    override fun release() = ad.destroy()
}

internal class AppLovinNativeAd(context: Context, adUnitId: String) : AndroidNativeAd(context) {
    private val loader = MaxNativeAdLoader(adUnitId)
    private var ad: MaxAd? = null

    override fun load(listener: BannerAdListener) {
        loader.setNativeAdListener(object : MaxNativeAdListener() {
            override fun onNativeAdLoaded(view: MaxNativeAdView?, loaded: MaxAd) =
                deliver(late = { loader.destroy(loaded) }) {
                    ad = loaded
                    listener.onAdLoaded()
                }

            override fun onNativeAdLoadFailed(adUnitId: String, error: MaxError) =
                deliver { listener.onAdFailedToLoad(AdError(error.code, error.message, error)) }

            override fun onNativeAdClicked(clicked: MaxAd) = deliver { listener.onAdClicked() }
        })
        // MAX has no impression callback; it reports revenue once per impression.
        loader.setRevenueListener { deliver { listener.onAdDisplayed() } }
        loader.loadAd()
    }

    override fun bind(card: NativeAdCard, style: NativeAdStyle): View? {
        val ad = ad ?: return null
        val native = ad.nativeAd ?: return null
        card.fill(native.title, native.body, native.callToAction, native.advertiser, native.starRating)
        if (native.icon == null && native.iconView == null) card.showIcon(null)
        card.openMedia(native.mediaView != null)

        fun id(view: View): Int = View.generateViewId().also { view.id = it }
        val binder = MaxNativeAdViewBinder.Builder(card.view)
            .setTitleTextViewId(id(card.headline))
            .setAdvertiserTextViewId(id(card.advertiser))
            .setCallToActionButtonId(id(card.button))
            .setOptionsContentViewGroupId(id(card.choices))
        card.body?.let { binder.setBodyTextViewId(id(it)) }
        card.icon?.let { binder.setIconImageViewId(id(it)) }
        card.media?.let { binder.setMediaContentViewGroupId(id(it)) }
        val view = MaxNativeAdView(binder.build(), context)
        return if (loader.render(view, ad)) view else null
    }

    override fun release() {
        ad?.let { loader.destroy(it) }
        ad = null
        loader.destroy()
    }
}

internal class PangleNativeAd(context: Context, private val slotId: String) : AndroidNativeAd(context) {
    private var ad: PAGNativeAd? = null
    private var listener: BannerAdListener? = null

    override fun load(listener: BannerAdListener) {
        this.listener = listener
        PAGNativeAd.loadAd(slotId, PAGNativeRequest(), object : PAGNativeAdLoadListener {
            override fun onAdLoaded(loaded: PAGNativeAd) = deliver {
                ad = loaded
                listener.onAdLoaded()
            }

            override fun onError(code: Int, message: String?) =
                deliver { listener.onAdFailedToLoad(AdError(code, message)) }
        })
    }

    override fun bind(card: NativeAdCard, style: NativeAdStyle): View? {
        val ad = ad ?: return null
        val data = ad.nativeAdData ?: return null
        card.fill(data.title, data.description, data.buttonText)
        card.loadIcon(data.icon?.imageUrl)
        card.showMedia(data.mediaView)
        card.addChoices(data.adLogoView, sizeDp = 18)
        card.addChoices(data.adChoicesView, sizeDp = 18)
        ad.registerViewForInteraction(
            card.view,
            card.clickable - card.button,
            listOf<View>(card.button),
            null,
            object : PAGNativeAdInteractionListener {
                override fun onAdShowed() = deliver { listener?.onAdDisplayed() }
                override fun onAdClicked() = deliver { listener?.onAdClicked() }
                override fun onAdDismissed() = deliver { listener?.onAdDismissed() }
            },
        )
        return card.view
    }

    override fun release() {
        ad = null
        listener = null
    }
}

internal class InMobiNativeAd(context: Context, private val placementId: Long) : AndroidNativeAd(context) {
    private var ad: InMobiNative? = null

    override fun load(listener: BannerAdListener) {
        val events = object : NativeAdEventListener() {
            override fun onAdLoadSucceeded(loaded: InMobiNative, info: AdMetaInfo) = deliver { listener.onAdLoaded() }
            override fun onAdLoadFailed(failed: InMobiNative, status: InMobiAdRequestStatus) =
                deliver { listener.onAdFailedToLoad(AdError(-1, status.message, status)) }

            override fun onAdImpression(shown: InMobiNative) = deliver { listener.onAdDisplayed() }
            override fun onAdClicked(clicked: InMobiNative, params: MutableMap<Any, Any>?) =
                deliver { listener.onAdClicked() }
        }
        ad = InMobiNative(context, placementId, events).also { it.load() }
    }

    override fun bind(card: NativeAdCard, style: NativeAdStyle): View? {
        val ad = ad ?: return null
        card.fill(ad.getAdTitle(), ad.getAdDescription(), ad.getCtaText(), ad.getAdvertiserName(), ad.getAdRating().toDouble())
        card.loadIcon(ad.getAdIcon()?.url)
        if (card.media != null) card.showMedia(ad.getMediaView())
        card.addChoices(ad.getAdChoiceIcon(), sizeDp = 18)
        // InMobi listens for taps on these views itself.
        val views = InMobiNativeViewData.Builder(card.view)
            .setTitleView(card.headline)
            .setCTAView(card.button)
            .setAdvertiserView(card.advertiser)
        card.body?.let { views.setDescriptionView(it) }
        card.icon?.let { views.setIconView(it) }
        card.rating?.let { views.setRatingView(it) }
        ad.registerViewForTracking(views.build())
        return card.view
    }

    override fun unbind() {
        ad?.unTrackViews()
    }

    override fun release() {
        ad?.destroy()
        ad = null
    }
}

internal class VungleNativeAd(context: Context, placementId: String) : AndroidNativeAd(context) {
    private val ad = VungleNative(context, placementId)

    override fun load(listener: BannerAdListener) {
        ad.adListener = object : VungleListener {
            override fun onAdLoaded(baseAd: BaseAd) = deliver { listener.onAdLoaded() }
            override fun onAdFailedToLoad(baseAd: BaseAd, adError: VungleError) =
                deliver { listener.onAdFailedToLoad(AdError(adError.code, adError.message, adError)) }

            override fun onAdImpression(baseAd: BaseAd) = deliver { listener.onAdDisplayed() }
            override fun onAdClicked(baseAd: BaseAd) = deliver { listener.onAdClicked() }
            override fun onAdFailedToPlay(baseAd: BaseAd, adError: VungleError) = Unit
            override fun onAdStart(baseAd: BaseAd) = Unit
            override fun onAdEnd(baseAd: BaseAd) = Unit
            override fun onAdLeftApplication(baseAd: BaseAd) = Unit
        }
        ad.load()
    }

    override fun bind(card: NativeAdCard, style: NativeAdStyle): View {
        card.fill(ad.getAdTitle(), ad.getAdBodyText(), ad.getAdCallToActionText(), ad.getAdSponsoredText(), ad.getAdStarRating())
        if (ad.getAppIcon().isNullOrEmpty()) card.showIcon(null)
        val media = VungleMediaView(context)
        card.showMedia(media)
        val root = FrameLayout(context)
        root.addView(card.view, FrameLayout.LayoutParams(MATCH, WRAP))
        // Vungle draws its ad-choices icon in a corner of the root. Keep that end of the row free.
        card.addChoices(View(context), sizeDp = 20)
        ad.adOptionsPosition = optionsCorner(style.badgePosition)
        ad.registerViewForInteraction(root, media, card.icon, card.clickable + media)
        return root
    }

    private fun optionsCorner(badge: AdBadgePosition): Int {
        val isRtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val isRight = badge.isStart != isRtl
        return when {
            badge.isTop -> if (isRight) VungleNative.TOP_RIGHT else VungleNative.TOP_LEFT
            isRight -> VungleNative.BOTTOM_RIGHT
            else -> VungleNative.BOTTOM_LEFT
        }
    }

    override fun unbind() = ad.unregisterView()

    override fun release() {
        ad.adListener = null
    }
}
