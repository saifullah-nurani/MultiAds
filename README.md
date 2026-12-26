# MultiAds

[![Maven Central](https://img.shields.io/maven-central/v/io.github.saifullah-nurani.ads/multi-ads)](https://central.sonatype.com/artifact/io.github.saifullah-nurani.ads/multi-ads)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.10-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue)](LICENSE)

Ads for Kotlin Multiplatform apps, on Android and iOS, from one Compose API.

MultiAds asks several ad networks for an ad in the order you choose and shows the first good one. If a network has nothing, the next one gets its turn. You can also use a single network without the waterfall.

- Banner, native, interstitial, rewarded, rewarded interstitial and app open ads
- AdMob, Meta, AppLovin, Pangle, InMobi and Vungle
- Ads between the items of a list, kept while you scroll
- Native ad templates, or your own layout
- Android 7.0 (API 24) and iOS 14.1 or newer

## Contents

- [Installation](#installation)
- [Quick start](#quick-start)
- [Test ads](#test-ads)
- [Waterfall](#waterfall)
- [Banner](#banner)
- [Ads in a list](#ads-in-a-list)
- [Native ads](#native-ads)
- [Interstitial and rewarded](#interstitial-and-rewarded)
- [App open ads](#app-open-ads)
- [Using one network](#using-one-network)
- [Logging](#logging)

## Installation

Pangle has its own repository, so add it in `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven(url = "https://artifact.bytedance.com/repository/pangle/")
    }
}
```

Then add the library:

```kotlin
// Kotlin Multiplatform
commonMain.dependencies {
    implementation("io.github.saifullah-nurani.ads:multi-ads:3.0.0")
}

// Android only
dependencies {
    implementation("io.github.saifullah-nurani.ads:multi-ads-android:3.0.0")
}
```

`multi-ads` brings all six networks with it. If you only want one, use its own artifact instead:

| Network | Artifact | Formats |
|---|---|---|
| AdMob | `admob` | Banner, interstitial, rewarded, rewarded interstitial, app open |
| AppLovin | `applovin` | Banner, interstitial, rewarded, app open |
| Pangle | `pangle` | Banner, interstitial, rewarded, app open |
| Vungle | `vungle` | Banner, interstitial, rewarded |
| InMobi | `inmobi` | Banner, interstitial, rewarded |
| Meta | `man` | Banner, interstitial, rewarded |

Native ads come with `multi-ads`, for all six.

### App setup

AdMob needs its app id in both apps:

- Android: `com.google.android.gms.ads.APPLICATION_ID` in `AndroidManifest.xml`
- iOS: `GADApplicationIdentifier` in `Info.plist`

On iOS, also add the SDK of each network to your `Podfile`. [The sample's Podfile](iosApp/Podfile) has all six.

You don't need any ProGuard rules. The library and the ad SDKs bring their own.

## Quick start

```kotlin
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.github.saifullah.nurani.ads.admob.compose.rememberAdmobAdsInit
import io.github.saifullah.nurani.ads.core.compose.LocalPlatformActivity
import io.github.saifullah.nurani.ads.man.compose.rememberMetaAudienceNetworkAdsInit
import io.github.saifullah.nurani.ads.multi.compose.MultiBannerAd
import io.github.saifullah.nurani.ads.multi.compose.rememberMultiInterstitialAd
import io.github.saifullah.nurani.ads.multi.models.waterfallConfig

val waterfall = waterfallConfig {
    admob("ADMOB_UNIT_ID", priority = 1)
    meta("META_PLACEMENT_ID", priority = 2)
}

@Composable
fun HomeScreen() {
    rememberAdmobAdsInit(androidAppId = "ANDROID_APP_ID", iosAppId = "IOS_APP_ID")
    rememberMetaAudienceNetworkAdsInit()

    val activity = LocalPlatformActivity.current
    val interstitial = rememberMultiInterstitialAd(waterfall, testModeEnabled = true)

    Column {
        MultiBannerAd(waterfallConfig = waterfall, testModeEnabled = true)
        Button(onClick = { activity?.let(interstitial::showAd) }) { Text("Show ad") }
    }
}
```

In a real app each format has its own ad unit, so make one waterfall per format.

### Starting the SDKs

Start each network you use once. The waterfall waits for them, so you can ask for ads right away.

| Network | In Compose | Elsewhere |
|---|---|---|
| AdMob | `rememberAdmobAdsInit(androidAppId, iosAppId)` | `AdmobAds.init(context)` |
| AppLovin | `rememberAppLovinAdsInit(androidSdkKey, iosSdkKey)` | `AppLovinAds.init(context, androidSdkKey, iosSdkKey)` |
| Pangle | `rememberPangleAdsInit(androidAppId, iosAppId)` | `PangleAds.init(context, androidAppId, iosAppId)` |
| Vungle | `rememberVungleAdsInit(androidAppId, iosAppId)` | `VungleAds.init(context, androidAppId, iosAppId)` |
| InMobi | `rememberInMobiAdsInit(androidAccountId, iosAccountId)` | `InMobiAds.init(context, androidAccountId, iosAccountId)` |
| Meta | `rememberMetaAudienceNetworkAdsInit()` | `MetaAudienceNetworkAds.init(context)` |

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

## Waterfall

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

To see which network loaded or showed an ad, use `MultiAdListener` for banners and native ads, and `MultiAdLoadCallback` or `MultiAdContentCallback` for full-screen ads.

## Banner

```kotlin
MultiBannerAd(
    waterfallConfig = waterfall,
    adSize = BannerAd.Fixed(AdSize.MEDIUM_RECTANGLE),
    expandWhenReady = true, // takes no space until an ad is there
    adListener = object : MultiAdListener {
        override fun onAdLoaded(network: AdNetworkConfig) = println("from ${network.network}")
    }
)
```

The banner is kept for the screen. Recomposition, scrolling it off and back on, or returning to the screen shows the same banner without a new request. Pass `key` when one call site shows different banners.

## Ads in a list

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

## Native ads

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

## Interstitial and rewarded

```kotlin
val activity = LocalPlatformActivity.current
val rewarded = rememberMultiRewardedAd(
    waterfallConfig = waterfall,
    onUserRewarded = { coins += 10 }
)

Button(onClick = { activity?.let(rewarded::showAd) }) { Text("Watch an ad") }
```

The ad loads by itself, and the next one loads after it is closed. `rememberMultiInterstitialAd` and `rememberMultiRewardedInterstitialAd` work the same way. Rewarded interstitials exist on AdMob only, so other networks in that waterfall are skipped.

## App open ads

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

## Using one network

Every network module has the same three pieces: properties with your ids, a banner, and `remember` functions for full-screen ads. With AdMob:

```kotlin
val properties = admobAdProperties(androidAdUnitId = "ANDROID_ID", iosAdUnitId = "IOS_ID")

val interstitial = rememberAdmobInterstitialAd(properties = properties)
val rewarded = rememberAdmobRewardedAd(properties = properties)

AdmobBannerAd(properties = properties, testModeEnabled = true)
```

| Network | Properties | Banner | Full-screen |
|---|---|---|---|
| AdMob | `admobAdProperties` | `AdmobBannerAd` | `rememberAdmobInterstitialAd`, `rememberAdmobRewardedAd`, `rememberAdmobRewardedInterstitialAd` |
| AppLovin | `appLovinAdProperties` | `AppLovinBannerAd` | `rememberAppLovinInterstitialAd`, `rememberAppLovinRewardedAd` |
| Pangle | `pangleAdProperties` | `PangleBannerAd` | `rememberPangleInterstitialAd`, `rememberPangleRewardedAd` |
| Vungle | `vunglePlacementProperties` | `VungleBannerAd` | `rememberVungleInterstitialAd`, `rememberVungleRewardedAd` |
| InMobi | `inMobiPlacementProperties` | `InMobiBannerAd` | `rememberInMobiInterstitialAd`, `rememberInMobiRewardedAd` |
| Meta | `metaPlacementProperties` | `MetaBannerAd` | `rememberMetaInterstitialAd`, `rememberMetaRewardedAd` |

Apart from AdMob, wait until the SDK has started before you load an ad. The init functions above return `true` once it has, and `init` calls `onComplete`.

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

## Sample app

The `sample` module shows every network, the waterfall, ads in a list and native templates. Run `androidApp` on Android, or open `iosApp/iosApp.xcworkspace` in Xcode after `pod install`.

## License

[MIT](LICENSE)
