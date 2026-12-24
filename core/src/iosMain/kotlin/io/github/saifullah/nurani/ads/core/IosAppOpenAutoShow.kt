@file:OptIn(BetaInteropApi::class, ExperimentalForeignApi::class, ExperimentalNativeApi::class)

package io.github.saifullah.nurani.ads.core

import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState
import platform.UIKit.UIViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCClass
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference

enum class IosAppOpenLifecycleState {
    DID_BECOME_ACTIVE,
    WILL_ENTER_FOREGROUND,
    VIEW_WILL_APPEAR,
    VIEW_DID_APPEAR
}

/** Says when an app open ad may show after the app comes to the foreground. */
class IosAppOpenAutoShowBuilder internal constructor() : AppOpenAutoShowBuilder() {
    internal val appStates = mutableSetOf<IosAppOpenLifecycleState>()
    internal val viewControllerRules = mutableListOf<ViewControllerRule>()

    fun appDidBecomeActive() {
        appStates += IosAppOpenLifecycleState.DID_BECOME_ACTIVE
    }

    fun appWillEnterForeground() {
        appStates += IosAppOpenLifecycleState.WILL_ENTER_FOREGROUND
    }

    /**
     * Shows the ad on the view controllers that meet [condition]. iOS does not announce them by
     * itself: call [IosAppOpenAutoShowHandle.notifyViewDidAppear] from their `viewDidAppear`.
     */
    fun anyViewController(
        state: IosAppOpenLifecycleState = IosAppOpenLifecycleState.VIEW_DID_APPEAR,
        condition: (UIViewController) -> Boolean = { true }
    ) {
        viewControllerRules += ViewControllerRule(state, condition)
    }

    /** The same for one class: `MyViewController.self` in Swift. */
    fun viewController(
        controllerClass: ObjCClass,
        state: IosAppOpenLifecycleState = IosAppOpenLifecycleState.VIEW_DID_APPEAR,
        condition: (UIViewController) -> Boolean = { true }
    ) {
        anyViewController(state) { it.isKindOfClass(controllerClass) && condition(it) }
    }

    inline fun <reified T : UIViewController> viewController(
        state: IosAppOpenLifecycleState = IosAppOpenLifecycleState.VIEW_DID_APPEAR,
        noinline condition: (T) -> Boolean = { true }
    ) {
        anyViewController(state) { it is T && condition(it) }
    }

    internal class ViewControllerRule(
        val state: IosAppOpenLifecycleState,
        val condition: (UIViewController) -> Boolean
    )
}

/** Keeps auto show running until [dispose]. */
class IosAppOpenAutoShowHandle internal constructor(
    private val autoShow: AppOpenAutoShow,
    private val rules: IosAppOpenAutoShowBuilder,
    initialLoad: Boolean,
) {
    // "Did become active" also fires after system alerts and Control Center; those are no return
    // to the foreground.
    private var isInForeground: Boolean
    private var lastAppeared: WeakReference<UIViewController>? = null
    private val observers: List<Any>

    init {
        val state = UIApplication.sharedApplication.applicationState
        // Bound while the app is in use: that visit is over, the next one counts.
        isInForeground = state == UIApplicationState.UIApplicationStateActive
        if (state == UIApplicationState.UIApplicationStateInactive) onForeground()
        if (initialLoad) autoShow.loadFirstAd(isAppOpen = state != UIApplicationState.UIApplicationStateBackground)
        observers = listOf(
            observe(UIApplicationWillEnterForegroundNotification) {
                onForeground()
                notify(IosAppOpenLifecycleState.WILL_ENTER_FOREGROUND)
            },
            observe(UIApplicationDidBecomeActiveNotification) {
                // Not every launch announces the foreground first.
                if (!isInForeground) onForeground()
                notify(IosAppOpenLifecycleState.DID_BECOME_ACTIVE)
                screenOnTop()?.let {
                    notify(IosAppOpenLifecycleState.VIEW_WILL_APPEAR, it)
                    notify(IosAppOpenLifecycleState.VIEW_DID_APPEAR, it)
                }
            },
            observe(UIApplicationDidEnterBackgroundNotification) {
                isInForeground = false
                autoShow.onBackground()
            },
        )
    }

    fun notify(state: IosAppOpenLifecycleState, viewController: UIViewController? = null) {
        if (!autoShow.isWaiting) return
        val matches = when (state) {
            IosAppOpenLifecycleState.DID_BECOME_ACTIVE,
            IosAppOpenLifecycleState.WILL_ENTER_FOREGROUND -> state in rules.appStates

            IosAppOpenLifecycleState.VIEW_WILL_APPEAR,
            IosAppOpenLifecycleState.VIEW_DID_APPEAR -> viewController != null && rules.viewControllerRules.any { rule ->
                rule.state == state && rule.condition(viewController)
            }
        }
        if (!matches) return
        val controller = viewController ?: topViewController() ?: return
        autoShow.onMatch { autoShow.ad.showAd(controller) }
    }

    fun notifyViewWillAppear(viewController: UIViewController) {
        notify(IosAppOpenLifecycleState.VIEW_WILL_APPEAR, viewController)
    }

    fun notifyViewDidAppear(viewController: UIViewController) {
        lastAppeared = WeakReference(viewController)
        notify(IosAppOpenLifecycleState.VIEW_DID_APPEAR, viewController)
    }

    /** A screen that is already open does not appear again when the app comes back. */
    private fun screenOnTop(): UIViewController? =
        lastAppeared?.get()?.takeIf { it.viewIfLoaded?.window != null && it.presentedViewController == null }

    /**
     * Stops auto show and destroys the ad, for example after the user bought an ad-free version.
     */
    fun dispose() {
        observers.forEach { NSNotificationCenter.defaultCenter.removeObserver(it) }
        autoShow.dispose()
    }

    private fun onForeground() {
        isInForeground = true
        autoShow.onForeground()
    }

    private fun observe(name: String?, block: () -> Unit): Any =
        NSNotificationCenter.defaultCenter.addObserverForName(name = name, `object` = null, queue = null) { block() }
}

/**
 * Shows this ad when the app comes back to the foreground, until the returned handle is disposed.
 *
 * @param initialLoad Load the first ad now, or when the app is opened if it is not open yet.
 */
fun <T : AppOpenAd> T.bindToIosAppOpenAutoShow(
    initialLoad: Boolean = false,
    configure: IosAppOpenAutoShowBuilder.() -> Unit = { appDidBecomeActive() }
): IosAppOpenAutoShowHandle {
    val rules = IosAppOpenAutoShowBuilder().apply(configure)
    return IosAppOpenAutoShowHandle(AppOpenAutoShow(this, rules), rules, initialLoad)
}
