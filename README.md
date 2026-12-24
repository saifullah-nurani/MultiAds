<div align="center">

# 💎 MultiAds

**A Premium, Lightweight & Mediated Kotlin Multiplatform Ad Library for Android and iOS**

[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.10-blue.svg?style=for-the-badge&logo=kotlin)](http://kotlinlang.org)
[![KMP](https://img.shields.io/badge/KMP-Supported-purple.svg?style=for-the-badge&logo=kotlin)](https://kotlinlang.org/docs/multiplatform.html)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.saifullah-nurani.ads/multi-ads?style=for-the-badge&color=brightgreen)](https://central.sonatype.com/artifact/io.github.saifullah-nurani.ads/multi-ads)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg?style=for-the-badge)](https://opensource.org/licenses/MIT)

---

🤖 **Android (SDK 24+)** &nbsp;•&nbsp; 🍏 **iOS (14.1+)** &nbsp;•&nbsp; 🎨 **Compose Multiplatform** &nbsp;•&nbsp; ⚡ **Waterfall Mediation**

</div>

`MultiAds` provides a complete, performance-optimized, and unified solution to load and show ads across both Android and iOS platforms. It wraps official native SDKs to ensure maximum rendering reliability and ad delivery rates.

### Key Features 🌟

- **⚡ Unified Mediation (Waterfall)**: Prioritized loading, concurrent network requests, and automatic fallbacks on ad load failure.
- **🎨 Compose Multiplatform UI**: Ready-to-use composables for banner (`MultiBannerAd`) and native (`MultiNativeAd`) ads, and remember-hooks for fullscreen formats.
- **💎 Pure Platform Native Binding**: Direct integration via native views (`UIView` for iOS, native `FrameLayout` for Android) preventing container rendering issues (like white background/recomposition overlaps).
- **📦 Modular Design**: Standalone sub-modules for AdMob, AppLovin, Pangle, Vungle, InMobi, and Meta if you don't need waterfall mediation.
- **🔄 Auto-Orchestrated Lifecycle**: Automatic auto-reload policy management, state restoration, and background state handling.
- **📝 Clear logs**: Every message names its ad. Quiet by default, and easy to send to your own logger.

---

## Modules

| Module | Artifact Name | Supported Formats | Description |
| :--- | :--- | :--- | :--- |
| **Core** | `core` | Shared abstractions | Shared configurations, retry/refresh policies, callback managers |
| **AdMob** | `admob` | Banner, Interstitial, Rewarded, Rewarded Interstitial, App Open | Google Mobile Ads SDK implementation |
| **AppLovin** | `applovin` | Banner, Interstitial, Rewarded, App Open | AppLovin MAX SDK implementation |
| **Pangle** | `pangle` | Banner, Interstitial, Rewarded, App Open | ByteDance PAGAdSDK implementation |
| **Vungle** | `vungle` | Banner, Interstitial, Rewarded | Liftoff Vungle Ads SDK implementation |
| **InMobi** | `inmobi` | Banner, Interstitial, Rewarded | InMobi Ads SDK implementation |
| **Meta** | `man` | Banner, Interstitial, Rewarded | Meta Audience Network SDK implementation |
| **Waterfall** | `multi-ads` | Mediation Banner, Native, Interstitial, Rewarded, App Open | Priority-concurrency mediated waterfall orchestration |

---

## Version

The latest release version for all multiplatform artifacts:

```kotlin
val multiAdsVersion = "2.0.0"
```

## Repositories

Some ad SDK repositories must be added in the consumer app:

```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven(url = "https://artifact.bytedance.com/repository/pangle/")
    }
}
```

## Installation

### KMM / Compose Multiplatform

Add modules in `commonMain`:

```kotlin
sourceSets {
    commonMain.dependencies {
        implementation("io.github.saifullah-nurani.ads:multi-ads:2.0.0")

        // Optional standalone modules
        implementation("io.github.saifullah-nurani.ads:admob:2.0.0")
        implementation("io.github.saifullah-nurani.ads:applovin:2.0.0")
        implementation("io.github.saifullah-nurani.ads:pangle:2.0.0")
        implementation("io.github.saifullah-nurani.ads:vungle:2.0.0")
        implementation("io.github.saifullah-nurani.ads:inmobi:2.0.0")
        implementation("io.github.saifullah-nurani.ads:man:2.0.0")
    }
}
```

### Android-only

Use Android AAR variants:

```kotlin
dependencies {
    implementation("io.github.saifullah-nurani.ads:multi-ads-android:2.0.0")

    // Optional standalone modules
    implementation("io.github.saifullah-nurani.ads:admob-android:2.0.0")
    implementation("io.github.saifullah-nurani.ads:applovin-android:2.0.0")
    implementation("io.github.saifullah-nurani.ads:pangle-android:2.0.0")
    implementation("io.github.saifullah-nurani.ads:vungle-android:2.0.0")
    implementation("io.github.saifullah-nurani.ads:inmobi-android:2.0.0")
    implementation("io.github.saifullah-nurani.ads:man-android:2.0.0")
}
```

## R8 / ProGuard

You don't need any rules. The library uses no reflection, so R8 can shrink all of it. Each ad SDK brings its own rules, and the `admob` and `vungle` modules add the few that are missing there.

## Logging

By default only errors are written, to logcat on Android and to Xcode's console on iOS, under the tag `MultiAds`. While developing, turn on every step:

```kotlin
AdLog.level = AdLogLevel.DEBUG // or NONE
```

```
MultiInterstitialAd: ADMOB: loading
MultiInterstitialAd: ready from ADMOB
```

With several ads of the same kind, set `tag` to tell them apart in the log.

To send the messages of an ad somewhere else, give it an `AdLogger`. It gets everything, whatever the level is:

```kotlin
val crashLogger = object : AdLogger {
    override fun d(message: String?) {}
    override fun e(message: String?) = myCrashTool.log(message.orEmpty())
}

MultiBannerAd(waterfallConfig = config, adLogger = crashLogger)
```

## Initialization

Initialize each SDK once before loading ads.

### Compose commonMain

```kotlin
val admobReady = rememberAdmobAdsInit(
    androidAppId = "ANDROID_APP_ID",
    iosAppId = "IOS_APP_ID"
)

val appLovinReady = rememberAppLovinAdsInit(
    androidSdkKey = "ANDROID_SDK_KEY",
    iosSdkKey = "IOS_SDK_KEY"
)

val pangleReady = rememberPangleAdsInit(
    androidAppId = "ANDROID_APP_ID",
    iosAppId = "IOS_APP_ID"
)

val vungleReady = rememberVungleAdsInit(
    androidAppId = "ANDROID_APP_ID",
    iosAppId = "IOS_APP_ID"
)

val inMobiReady = rememberInMobiAdsInit(
    androidAccountId = "ANDROID_ACCOUNT_ID",
    iosAccountId = "IOS_ACCOUNT_ID"
)

val metaReady = rememberMetaAudienceNetworkAdsInit()
```

### Shared non-Compose init

```kotlin
AdmobAds.init(context)

AppLovinAds.init(
    context = context,
    androidSdkKey = "ANDROID_SDK_KEY",
    iosSdkKey = "IOS_SDK_KEY"
)

PangleAds.init(
    context = context,
    androidAppId = "ANDROID_APP_ID",
    iosAppId = "IOS_APP_ID"
)

VungleAds.init(
    context = context,
    androidAppId = "ANDROID_APP_ID",
    iosAppId = "IOS_APP_ID"
)

InMobiAds.init(
    context = context,
    androidAccountId = "ANDROID_ACCOUNT_ID",
    iosAccountId = "IOS_ACCOUNT_ID"
)

MetaAudienceNetworkAds.init(context)
```

The waterfall and the AdMob classes wait until their SDK is up, so you can request ads right away.
With another network on its own, start loading in `onComplete`.

## Test ads

`testModeEnabled = true` works differently for each network, because not all of them have public test ids:

| Network | What you need |
|---|---|
| AdMob, Meta | Nothing, test mode always gives test ads |
| Pangle | Start the SDK with `PangleTestIds.APP`. With your own app id, add your phone as a test device in the dashboard |
| AppLovin | Your own SDK key and ad units, and your phone's advertising id at init |
| InMobi | Turn on test mode for the placement in the dashboard |
| Vungle | Turn on test mode for the app, or add your phone as a test device, in the dashboard |

```kotlin
AppLovinAds.init(
    context = context,
    androidSdkKey = "ANDROID_SDK_KEY",
    iosSdkKey = "IOS_SDK_KEY",
    testDeviceIds = listOf("YOUR_ADVERTISING_ID")
)
```

Without these steps you get live ads, and clicking your own live ads can get your account closed. The log warns you once.

## Shared property helpers

All standalone modules support a request `tag`.

```kotlin
import io.github.saifullah.nurani.ads.admob.compose.admobAdProperties
import io.github.saifullah.nurani.ads.applovin.compose.appLovinAdProperties
import io.github.saifullah.nurani.ads.pangle.compose.pangleAdProperties
import io.github.saifullah.nurani.ads.vungle.compose.vunglePlacementProperties
import io.github.saifullah.nurani.ads.inmobi.compose.inMobiPlacementProperties
import io.github.saifullah.nurani.ads.man.compose.metaPlacementProperties

val admob = admobAdProperties(
    androidAdUnitId = "ANDROID_ID",
    iosAdUnitId = "IOS_ID",
    tag = "session-123"
)

val appLovin = appLovinAdProperties(
    androidAdUnitId = "ANDROID_ID",
    iosAdUnitId = "IOS_ID",
    tag = "session-123"
)

val pangle = pangleAdProperties(
    androidAdUnitId = "ANDROID_ID",
    iosAdUnitId = "IOS_ID",
    tag = "session-123"
)

val vungle = vunglePlacementProperties(
    androidPlacementId = "ANDROID_PLACEMENT",
    iosPlacementId = "IOS_PLACEMENT",
    tag = "session-123"
)

val inmobi = inMobiPlacementProperties(
    androidPlacementId = 123456789L,
    iosPlacementId = 987654321L,
    tag = "session-123"
)

val meta = metaPlacementProperties(
    androidPlacementId = "ANDROID_PLACEMENT_ID",
    iosPlacementId = "IOS_PLACEMENT_ID",
    tag = "session-123"
)
```

## Standalone module usage

### AdMob

```kotlin
import io.github.saifullah.nurani.ads.admob.compose.AdmobBannerAd
import io.github.saifullah.nurani.ads.admob.compose.rememberAdmobInterstitialAd
import io.github.saifullah.nurani.ads.admob.compose.rememberAdmobRewardedAd
import io.github.saifullah.nurani.ads.admob.compose.rememberAdmobRewardedInterstitialAd

val interstitial = rememberAdmobInterstitialAd(properties = admob)
val rewarded = rememberAdmobRewardedAd(properties = admob)
val rewardedInterstitial = rememberAdmobRewardedInterstitialAd(properties = admob)

AdmobBannerAd(
    properties = admob,
    testModeEnabled = true,
    expandWhenReady = true
)
```

### AppLovin

```kotlin
import io.github.saifullah.nurani.ads.applovin.compose.AppLovinBannerAd
import io.github.saifullah.nurani.ads.applovin.compose.rememberAppLovinInterstitialAd
import io.github.saifullah.nurani.ads.applovin.compose.rememberAppLovinRewardedAd

val interstitial = rememberAppLovinInterstitialAd(properties = appLovin)
val rewarded = rememberAppLovinRewardedAd(properties = appLovin)

AppLovinBannerAd(
    properties = appLovin,
    testModeEnabled = true,
    expandWhenReady = true
)
```

### Pangle

```kotlin
import io.github.saifullah.nurani.ads.pangle.compose.PangleBannerAd
import io.github.saifullah.nurani.ads.pangle.compose.rememberPangleInterstitialAd
import io.github.saifullah.nurani.ads.pangle.compose.rememberPangleRewardedAd

val interstitial = rememberPangleInterstitialAd(properties = pangle)
val rewarded = rememberPangleRewardedAd(properties = pangle)

PangleBannerAd(
    properties = pangle,
    testModeEnabled = true,
    expandWhenReady = true
)
```

### Vungle

```kotlin
import io.github.saifullah.nurani.ads.vungle.compose.VungleBannerAd
import io.github.saifullah.nurani.ads.vungle.compose.rememberVungleInterstitialAd
import io.github.saifullah.nurani.ads.vungle.compose.rememberVungleRewardedAd

val interstitial = rememberVungleInterstitialAd(properties = vungle)
val rewarded = rememberVungleRewardedAd(properties = vungle)

VungleBannerAd(
    properties = vungle,
    testModeEnabled = true,
    expandWhenReady = true
)
```

### InMobi

```kotlin
import io.github.saifullah.nurani.ads.inmobi.compose.InMobiBannerAd
import io.github.saifullah.nurani.ads.inmobi.compose.rememberInMobiInterstitialAd
import io.github.saifullah.nurani.ads.inmobi.compose.rememberInMobiRewardedAd

val interstitial = rememberInMobiInterstitialAd(properties = inmobi)
val rewarded = rememberInMobiRewardedAd(properties = inmobi)

InMobiBannerAd(
    properties = inmobi,
    testModeEnabled = true,
    expandWhenReady = true
)
```

### Meta

```kotlin
import io.github.saifullah.nurani.ads.man.compose.MetaBannerAd
import io.github.saifullah.nurani.ads.man.compose.rememberMetaInterstitialAd
import io.github.saifullah.nurani.ads.man.compose.rememberMetaRewardedAd

val interstitial = rememberMetaInterstitialAd(properties = meta)
val rewarded = rememberMetaRewardedAd(properties = meta)

MetaBannerAd(
    properties = meta,
    testModeEnabled = true,
    expandWhenReady = true
)
```

## Waterfall module (`multi-ads`)

`multi-ads` fills one ad from several networks. All formats (banner, interstitial, rewarded,
rewarded interstitial, app open) share one engine on Android and iOS:

1. The top `maxConcurrentLoads` networks (by `priority`, lower first) request at the same time.
   Set it to 1, 2, 3, 4, ... or `0` (`WaterfallConfig.ALL_NETWORKS`) to start every network at once.
2. A network that fails or does not answer within `networkTimeout` frees its slot, and the next
   pending network starts in its place.
3. A loaded network wins as soon as no higher-priority network is still loading. If one is, the
   engine waits at most `priorityGrace` for it, then takes the loaded ad. Nothing lower is started
   once an ad has loaded.
4. Networks never retry on their own inside a waterfall. When the whole cycle fails, `retry`
   starts it again from the top after a delay, up to `maxCycles` times. Only then is
   `onAdFailedToLoad` called.
5. `autoReload` decides every load the app did not ask for. `interval = 0` (default) means no
   timed reloads.

### Waterfall config

```kotlin
import io.github.saifullah.nurani.ads.multi.models.waterfallConfig
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

val waterfall = waterfallConfig {
    maxConcurrentLoads(3)          // default 3; 1 = one by one, 0 = all networks at once
    networkTimeout(10.seconds)     // default 10s, Duration.ZERO = wait for the SDK
    priorityGrace(1.5.seconds)     // default 1.5s

    retry {                        // whole-waterfall retry after every network failed
        maxCycles = 3              // 0 = report failure at once (or call noRetry())
        delay = 5.seconds          // 5s, 10s, 20s ... capped at maxDelay
        multiplier = 2f
        maxDelay = 60.seconds
    }

    autoReload {
        interval = Duration.ZERO   // e.g. 5.minutes: load a fresh ad every 5 minutes
        afterShow = true           // full-screen: load the next ad after dismiss
        onExpiry = true            // full-screen: reload when the held ad expires
        expiry = null              // null = format default (55 min, app open 3h55m), ZERO = never
        // disabled()              // turn every automatic load off
    }

    admob("ADMOB_UNIT_ID", priority = 1)
    applovin("APPLOVIN_UNIT_ID", priority = 2)
    pangle("PANGLE_UNIT_ID", priority = 3)
    vungle("VUNGLE_PLACEMENT_ID", priority = 4)
    inmobi(123456789L, priority = 5)
}
```

With a timed `interval`, the ad you hold stays usable (a banner stays on screen) until the fresh
one has loaded; if the fresh load fails, the old ad is kept. Requests wait while the screen is
stopped or the banner is not attached to a window.

`loadAd()` does nothing while an ad is ready, loading or waiting to retry, so it is safe to call
often. `reloadAd()` forces a fresh ad.

### Interstitial

```kotlin
import io.github.saifullah.nurani.ads.multi.compose.rememberMultiInterstitialAd

val interstitial = rememberMultiInterstitialAd(
    waterfallConfig = waterfall,
    testModeEnabled = true,
    initialLoad = true,
    tag = "session-123"
)
```

### Rewarded

```kotlin
import io.github.saifullah.nurani.ads.multi.compose.rememberMultiRewardedAd

val rewarded = rememberMultiRewardedAd(
    waterfallConfig = waterfall,
    testModeEnabled = true,
    initialLoad = true,
    tag = "session-123",
    onUserRewarded = {
        // reward user
    }
)
```

`MultiRewardedInterstitialAd` works with AdMob only; other networks in its waterfall are skipped.

### Banner

The banner is kept for the screen (navigation entry or activity). Recomposition, scrolling it
off and back on, or returning to the screen shows the same banner without a new request. Pass
`key` when one call site shows different banners.

Simple overload:

```kotlin
import io.github.saifullah.nurani.ads.core.AdSize
import io.github.saifullah.nurani.ads.core.BannerAd
import io.github.saifullah.nurani.ads.multi.compose.MultiBannerAd

MultiBannerAd(
    waterfallConfig = waterfall,
    testModeEnabled = true,
    expandWhenReady = true,
    animateExpansion = true,
    adSize = BannerAd.Fixed(AdSize.BANNER),
    tag = "banner-session"
)
```

Advanced DSL config:

```kotlin
import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.core.AdSize
import io.github.saifullah.nurani.ads.core.BannerAd
import io.github.saifullah.nurani.ads.core.BannerAdListener
import io.github.saifullah.nurani.ads.multi.compose.MultiBannerAd
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig
import io.github.saifullah.nurani.ads.multi.models.MultiAdListener
import io.github.saifullah.nurani.ads.multi.models.multiBannerAdConfig

MultiBannerAd(
    waterfallConfig = waterfall,
    config = multiBannerAdConfig {
        testModeEnabled = true
        expandWhenReady = true
        animateExpansion = true
        adSize = BannerAd.Fixed(AdSize.BANNER)
        tag = "banner-session"
        adListener = BannerAdListener(
            onAdLoaded = { println("banner loaded") },
            onAdFailedToLoad = { println("banner failed: ${it?.message}") }
        )
    },
    adListener = object : MultiAdListener {
        override fun onAdLoaded(network: AdNetworkConfig) {
            println("loaded from ${network.network}")
        }

        override fun onAdFailedToLoad(network: AdNetworkConfig, error: AdError?) {
            println("${network.network} failed: ${error?.message}")
        }
    }
)
```

### Ads in a list

To place ads inside a `LazyColumn` or `LazyRow`, use `itemsWithBannerAds`. An ad goes after every
`repeatEvery` items, the first after `firstAt`, and the list never ends on an ad. Each ad keeps its
own loaded banner across scrolling, and your content indices stay untouched.

```kotlin
import androidx.compose.foundation.lazy.LazyColumn
import io.github.saifullah.nurani.ads.multi.compose.itemsWithBannerAds

LazyColumn {
    itemsWithBannerAds(
        items = articles,
        waterfallConfig = waterfall,
        repeatEvery = 5,
        firstAt = 3,
        itemKey = { it.id }
    ) { article ->
        ArticleRow(article)
    }
}
```

For the common case there is a ready-made list:

```kotlin
import io.github.saifullah.nurani.ads.multi.compose.LazyAdsColumn

LazyAdsColumn(
    items = articles,
    waterfallConfig = waterfall,
    repeatEvery = 5
) { article ->
    ArticleRow(article)
}
```

`LazyAdsRow` is the same for a row. In-feed ads default to a 300x250 rectangle that expands only
once filled; pass `adConfig` to change the size. To keep more off-screen ads loaded while scrolling,
raise `maxRetainedAds` (or wrap a hand-built list in `ProvideAdListCapacity`).

### Native ads

`MultiNativeAd` fills a native ad from the waterfall and draws it with one of the built-in
templates. It takes no space until an ad has loaded. All six networks are supported on Android and
iOS.

```kotlin
import io.github.saifullah.nurani.ads.core.NativeAdTemplate
import io.github.saifullah.nurani.ads.multi.compose.MultiNativeAd

MultiNativeAd(
    waterfallConfig = waterfall,
    template = NativeAdTemplate.MEDIUM
)
```

| Template | Layout |
|---|---|
| `SMALL` | One row: icon, text and button. No image or video. |
| `TEXT` | Icon, headline, text and a wide button. No image or video. |
| `APP` | A big icon with everything centred below it. No image or video. |
| `SIDE` | A small image or video, with the text and button next to it. |
| `TILE` | Image or video, headline and button. Good for narrow cards. |
| `MEDIUM` | Icon and headline, then the image or video, text and button. |
| `LARGE` | Image or video first, then the rest. |
| `FEED` | Image or video with `SMALL`'s row below it. |
| `ARTICLE` | Headline and text, then the image or video and the button. No icon. |

If none of them fits, put your own together:

```kotlin
import io.github.saifullah.nurani.ads.core.nativeAdTemplate

val myTemplate = nativeAdTemplate {
    media(heightDp = 200)
    row {
        icon(sizeDp = 48)
        column {
            headline(maxLines = 1)
            rating()
        }
        button()
    }
    body(maxLines = 2)
}
```

A template needs a headline, a button, and an icon or media. Anything the ad doesn't have takes no
space. Create it once, outside your composables.

Pass a config to change the colours, text sizes, corners, border and padding, or the "Ad" label and
where it sits:

```kotlin
import androidx.compose.ui.graphics.Color
import io.github.saifullah.nurani.ads.core.AdBadgePosition
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.NativeAdTemplate
import io.github.saifullah.nurani.ads.multi.compose.MultiNativeAd
import io.github.saifullah.nurani.ads.multi.models.multiNativeAdConfig

MultiNativeAd(
    waterfallConfig = waterfall,
    config = multiNativeAdConfig {
        style = NativeAdStyle(
            template = NativeAdTemplate.LARGE,
            badgeText = "Ad",
            badgePosition = AdBadgePosition.TOP_END,
            borderColor = Color.LightGray,
            headlineSizeSp = 16,
            callToActionCornerRadiusDp = 20
        )
    }
)
```

Colours you leave out follow the system's light or dark theme. The label can't be blank, because
every network requires one.

To place native ads in a list, use `itemsWithNativeAds`, which works like `itemsWithBannerAds`:

```kotlin
LazyColumn {
    itemsWithNativeAds(
        items = articles,
        waterfallConfig = waterfall,
        repeatEvery = 6,
        itemKey = { it.id }
    ) { article ->
        ArticleRow(article)
    }
}
```

A few things to know about the networks:

- Meta: templates without an image or video need a Native Banner placement, the others a Native one.
- AppLovin: the MAX ad unit has to be a native one with the "Manual" template.
- Pangle: pictures come from TikTok's servers, so they stay empty on networks that block TikTok.
- Test ads: see [Test ads](#test-ads).

### Multi callbacks

`multi-ads` supports network-aware callbacks:

- `MultiAdLoadCallback`
- `MultiAdContentCallback`
- `MultiAdListener` for banners and native ads

These callbacks tell you which network actually loaded or showed the ad.

### App open ads

AdMob, AppLovin and Pangle have them. Register once: the library loads the ad, shows it when
somebody comes back to the app, and loads the next one.

```kotlin
val waterfall = waterfallConfig {
    admob("ADMOB_APP_OPEN_ID", 1)
    applovin("APPLOVIN_APP_OPEN_ID", 2)
}
```

Android, in `Application.onCreate` or after the user gave consent:

```kotlin
MultiNativeAppOpen.register(application = this, waterfallConfig = waterfall) {
    anyActivity { it !is PaymentActivity }
    minTimeAway = 30.seconds
    minTimeBetweenAds = 2.minutes
}
```

iOS, keep the handle for as long as ads should show:

```kotlin
val appOpen = MultiNativeAppOpen.register(waterfall) {
    appDidBecomeActive()
    minTimeAway = 30.seconds
}
```

You get at most one ad per return, and only if it is already loaded. Switching screens, rotating,
permission dialogs and closing another ad of this library never trigger one.

For a cold start, show the ad on your loading screen, before any content:

```kotlin
appOpenAd.showWhenReady(activity, timeoutMillis = 4_000)
openHome()
```

It returns once the ad is closed, or right away if there is none. `appOpenAd` is what `register`
returns on Android, and `appOpen.ad` on iOS.

- Other rules: `activity<T>()`, `fragment<T>()`, and `viewController<T>()` on iOS, where you call
  `appOpen.notifyViewDidAppear(this)` from `viewDidAppear`.
- Turn it off, for example after a purchase, with `AppOpenAdLifecycleManager.dispose()` or
  `appOpen.dispose()`.
- For a single network use `AdmobNativeAppOpen`, `AppLovinNativeAppOpen` or `PangleNativeAppOpen`.
- Google suggests waiting until people have used the app a few times before the first one.

## Android SDK setup reminders

Some SDKs still require their normal manifest / plist setup:

- AdMob: `APPLICATION_ID` in AndroidManifest and `GADApplicationIdentifier` in `Info.plist`
- AppLovin: SDK key in Android manifest / placeholders and `Info.plist`
- Pangle: app id initialization before load
- Vungle: app id initialization before load
- InMobi: account id initialization before load

## Sample app

The `sample` module contains working showcase screens for:

- standalone networks
- multi-network waterfall
- banner, native, interstitial, rewarded, and app-open scenarios
- ads inside a scrolling list

## License

MIT. See [LICENSE](LICENSE).
