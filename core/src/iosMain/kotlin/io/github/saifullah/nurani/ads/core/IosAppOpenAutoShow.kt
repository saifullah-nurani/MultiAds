@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.saifullah.nurani.ads.core

import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import kotlin.reflect.KClass

enum class IosAppOpenLifecycleState {
    DID_BECOME_ACTIVE,
    WILL_ENTER_FOREGROUND,
    VIEW_WILL_APPEAR,
    VIEW_DID_APPEAR
}

class IosAppOpenAutoShowBuilder internal constructor() {
    internal val appStates = mutableSetOf<IosAppOpenLifecycleState>()
    internal val viewControllerRules = mutableListOf<ViewControllerRule>()

    fun appDidBecomeActive() {
        appStates += IosAppOpenLifecycleState.DID_BECOME_ACTIVE
    }

    fun appWillEnterForeground() {
        appStates += IosAppOpenLifecycleState.WILL_ENTER_FOREGROUND
    }

    fun viewController(
        controllerClass: KClass<out UIViewController>,
        state: IosAppOpenLifecycleState = IosAppOpenLifecycleState.VIEW_DID_APPEAR,
        condition: (UIViewController) -> Boolean = { true }
    ) {
        viewControllerRules += ViewControllerRule(controllerClass, state, condition)
    }

    inline fun <reified T : UIViewController> viewController(
        state: IosAppOpenLifecycleState = IosAppOpenLifecycleState.VIEW_DID_APPEAR,
        noinline condition: (T) -> Boolean = { true }
    ) {
        viewController(T::class, state) { controller -> condition(controller as T) }
    }

    internal data class ViewControllerRule(
        val controllerClass: KClass<out UIViewController>,
        val state: IosAppOpenLifecycleState,
        val condition: (UIViewController) -> Boolean
    )
}

class IosAppOpenAutoShowHandle internal constructor(
    private val ad: AppOpenAd,
    private val appStates: Set<IosAppOpenLifecycleState>,
    private val viewControllerRules: List<IosAppOpenAutoShowBuilder.ViewControllerRule>,
    private val observerTokens: List<Any>
) {
    // True on cold start and after the app went to the background. "Did become active" also
    // fires after system alerts and Control Center; those must not show an ad. When binding
    // happens while the app is already active, that launch is over: wait for the next foreground.
    private var foregroundPending =
        UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateActive

    internal fun onEnteredBackground() {
        foregroundPending = true
        ad.onStop()
    }

    fun notify(state: IosAppOpenLifecycleState, viewController: UIViewController? = null) {
        when (state) {
            IosAppOpenLifecycleState.DID_BECOME_ACTIVE,
            IosAppOpenLifecycleState.WILL_ENTER_FOREGROUND -> {
                if (state in appStates && foregroundPending) {
                    foregroundPending = false
                    showOrLoad(viewController ?: currentTopViewController())
                }
            }

            IosAppOpenLifecycleState.VIEW_WILL_APPEAR,
            IosAppOpenLifecycleState.VIEW_DID_APPEAR -> {
                val controller = viewController ?: return
                // Like the app states: once per foreground, not every time the screen appears.
                if (!foregroundPending) return
                val matched = viewControllerRules.any { rule ->
                    rule.state == state &&
                        rule.controllerClass.isInstance(controller) &&
                        rule.condition(controller)
                }
                if (matched) {
                    foregroundPending = false
                    showOrLoad(controller)
                }
            }
        }
    }

    fun notifyViewWillAppear(viewController: UIViewController) {
        notify(IosAppOpenLifecycleState.VIEW_WILL_APPEAR, viewController)
    }

    fun notifyViewDidAppear(viewController: UIViewController) {
        notify(IosAppOpenLifecycleState.VIEW_DID_APPEAR, viewController)
    }

    fun dispose() {
        observerTokens.forEach { token ->
            NSNotificationCenter.defaultCenter.removeObserver(token)
        }
        ad.onStop()
        ad.onDestroy()
    }

    private fun showOrLoad(viewController: UIViewController?) {
        ad.onStart()
        if (ad.isAdAvailable && viewController != null) {
            ad.showAd(viewController)
        } else {
            ad.loadAd()
        }
    }
}

fun <T : AppOpenAd> T.bindToIosAppOpenAutoShow(
    configure: IosAppOpenAutoShowBuilder.() -> Unit = {
        appDidBecomeActive()
    }
): IosAppOpenAutoShowHandle {
    val builder = IosAppOpenAutoShowBuilder().apply(configure)
    val center = NSNotificationCenter.defaultCenter
    val tokens = mutableListOf<Any>()

    val handle = IosAppOpenAutoShowHandle(
        ad = this,
        appStates = builder.appStates.toSet(),
        viewControllerRules = builder.viewControllerRules.toList(),
        observerTokens = tokens
    )

    tokens += center.addObserverForName(
        name = UIApplicationDidEnterBackgroundNotification,
        `object` = null,
        queue = null
    ) { handle.onEnteredBackground() }

    if (IosAppOpenLifecycleState.DID_BECOME_ACTIVE in builder.appStates) {
        tokens += center.addObserverForName(
            name = UIApplicationDidBecomeActiveNotification,
            `object` = null,
            queue = null
        ) { handle.notify(IosAppOpenLifecycleState.DID_BECOME_ACTIVE) }
    }

    if (IosAppOpenLifecycleState.WILL_ENTER_FOREGROUND in builder.appStates) {
        tokens += center.addObserverForName(
            name = UIApplicationWillEnterForegroundNotification,
            `object` = null,
            queue = null
        ) { handle.notify(IosAppOpenLifecycleState.WILL_ENTER_FOREGROUND) }
    }

    return handle
}

private fun currentTopViewController(): UIViewController? {
    val app = UIApplication.sharedApplication
    // keyWindow can be nil with scenes while the app is becoming active; fall back to any window.
    val window = app.keyWindow
        ?: app.windows.firstOrNull { (it as? UIWindow)?.isKeyWindow() == true } as? UIWindow
        ?: app.windows.firstOrNull { (it as? UIWindow)?.rootViewController != null } as? UIWindow
    var controller = window?.rootViewController
    while (controller?.presentedViewController != null) {
        controller = controller.presentedViewController
    }
    return controller
}
