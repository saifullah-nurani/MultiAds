package io.github.saifullah.nurani.ads.core

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.Application
import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import java.util.Collections
import java.util.WeakHashMap

/**
 * Shows the bound [AppOpenAd] when the app comes to the foreground and a screen matches a rule.
 * Moving between the app's own screens, a rotation, a permission dialog or a closing ad never
 * counts as coming to the foreground.
 */
object AppOpenAdLifecycleManager {
    private var application: Application? = null
    private var autoShow: AppOpenAutoShow? = null
    private val activityRules = mutableListOf<ActivityTriggerRule>()
    private val fragmentRules = mutableListOf<FragmentTriggerRule>()

    // The app's started activities. Binding can happen after some of them started, so every event
    // adds its activity.
    private val visible = mutableSetOf<Activity>()
    // The last visible activity stopped only to be recreated (rotation, theme, locale...).
    private var isRecreating = false
    private val watchedForFragments = Collections.newSetFromMap(WeakHashMap<Activity, Boolean>())

    class ActivityTriggerRule(
        val activityClass: Class<out Activity>,
        val event: Lifecycle.Event,
        val condition: (Activity) -> Boolean
    )

    class FragmentTriggerRule(
        val fragmentClass: Class<out Fragment>,
        val event: Lifecycle.Event,
        val condition: (Fragment) -> Boolean
    )

    /**
     * Initializes the manager with the application context and the App Open Ad instance.
     */
    fun init(application: Application, ad: AppOpenAd) {
        watchActivities(application)
        setAd(ad)
    }

    internal fun watchActivities(application: Application) {
        if (this.application != null) return
        this.application = application
        application.registerActivityLifecycleCallbacks(activityCallbacks)
    }

    /**
     * Sets or updates the App Open Ad instance. The previous one stops loading by itself.
     */
    fun setAd(ad: AppOpenAd) {
        if (autoShow?.ad !== ad) setAd(ad, AndroidAppOpenAutoShowBuilder())
    }

    internal fun setAd(ad: AppOpenAd, options: AppOpenAutoShowBuilder) {
        autoShow?.takeIf { it.ad !== ad }?.detach()
        autoShow = AppOpenAutoShow(ad, options)
    }

    internal fun loadFirstAd() {
        autoShow?.loadFirstAd(isAppOpen())
    }

    /**
     * Registers a custom rule to show the ad when a specific Activity lifecycle event is triggered.
     */
    fun registerActivityRule(
        activityClass: Class<out Activity>,
        event: Lifecycle.Event = Lifecycle.Event.ON_START,
        condition: (Activity) -> Boolean = { true }
    ) {
        activityRules.add(ActivityTriggerRule(activityClass, event, condition))
    }

    /**
     * Registers a custom rule to show the ad when a specific Fragment lifecycle event is triggered.
     */
    fun registerFragmentRule(
        fragmentClass: Class<out Fragment>,
        event: Lifecycle.Event = Lifecycle.Event.ON_START,
        condition: (Fragment) -> Boolean = { true }
    ) {
        fragmentRules.add(FragmentTriggerRule(fragmentClass, event, condition))
    }

    /**
     * Clears all registered rules.
     */
    fun clearRules() {
        activityRules.clear()
        fragmentRules.clear()
    }

    /**
     * Stops auto show and destroys the ad, for example after the user bought an ad-free version.
     * Register again to start over.
     */
    fun dispose() {
        application?.unregisterActivityLifecycleCallbacks(activityCallbacks)
        application = null
        visible.clear()
        isRecreating = false
        clearRules()
        autoShow?.dispose()
        autoShow = null
    }

    private val activityCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            onActivityEvent(activity, Lifecycle.Event.ON_CREATE)
        }

        override fun onActivityStarted(activity: Activity) {
            val cameToForeground = visible.isEmpty() && !isRecreating
            isRecreating = false
            visible += activity
            if (cameToForeground) autoShow?.onForeground()
            onActivityEvent(activity, Lifecycle.Event.ON_START)
        }

        override fun onActivityResumed(activity: Activity) {
            visible += activity
            onActivityEvent(activity, Lifecycle.Event.ON_RESUME)
        }

        override fun onActivityPaused(activity: Activity) {
            visible += activity
            onActivityEvent(activity, Lifecycle.Event.ON_PAUSE)
        }

        override fun onActivityStopped(activity: Activity) {
            if (visible.remove(activity) && visible.isEmpty()) {
                if (activity.isChangingConfigurations) isRecreating = true else autoShow?.onBackground()
            }
            onActivityEvent(activity, Lifecycle.Event.ON_STOP)
        }

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

        override fun onActivityDestroyed(activity: Activity) {
            visible -= activity
            onActivityEvent(activity, Lifecycle.Event.ON_DESTROY)
        }
    }

    private fun onActivityEvent(activity: Activity, event: Lifecycle.Event) {
        val autoShow = autoShow ?: return
        if (isAdScreen(activity)) {
            if (event == Lifecycle.Event.ON_START) autoShow.onAdScreen()
            return
        }
        watchFragments(activity)
        if (!autoShow.isWaiting) return
        val matches = activityRules.any { rule ->
            rule.event == event && rule.activityClass.isInstance(activity) && rule.condition(activity)
        }
        if (matches) autoShow.onMatch { autoShow.ad.showAd(activity) }
    }

    private fun watchFragments(activity: Activity) {
        if (fragmentRules.isEmpty() || activity !is FragmentActivity) return
        if (!watchedForFragments.add(activity)) return
        // true: nested fragments too
        activity.supportFragmentManager.registerFragmentLifecycleCallbacks(fragmentCallbacks, true)
    }

    private val fragmentCallbacks = object : FragmentManager.FragmentLifecycleCallbacks() {
        override fun onFragmentCreated(fm: FragmentManager, f: Fragment, savedInstanceState: Bundle?) =
            onFragmentEvent(f, Lifecycle.Event.ON_CREATE)

        override fun onFragmentStarted(fm: FragmentManager, f: Fragment) =
            onFragmentEvent(f, Lifecycle.Event.ON_START)

        override fun onFragmentResumed(fm: FragmentManager, f: Fragment) =
            onFragmentEvent(f, Lifecycle.Event.ON_RESUME)

        override fun onFragmentPaused(fm: FragmentManager, f: Fragment) =
            onFragmentEvent(f, Lifecycle.Event.ON_PAUSE)

        override fun onFragmentStopped(fm: FragmentManager, f: Fragment) =
            onFragmentEvent(f, Lifecycle.Event.ON_STOP)

        override fun onFragmentDestroyed(fm: FragmentManager, f: Fragment) =
            onFragmentEvent(f, Lifecycle.Event.ON_DESTROY)
    }

    private fun onFragmentEvent(fragment: Fragment, event: Lifecycle.Event) {
        val autoShow = autoShow?.takeIf { it.isWaiting } ?: return
        val activity = fragment.activity?.takeUnless(::isAdScreen) ?: return
        val matches = fragmentRules.any { rule ->
            rule.event == event && rule.fragmentClass.isInstance(fragment) && rule.condition(fragment)
        }
        if (matches) autoShow.onMatch { autoShow.ad.showAd(activity) }
    }

    private val adSdkPackages = listOf(
        "com.google.android.gms.ads.", "com.applovin.", "com.bytedance.sdk.", "com.vungle.",
        "com.ironsource.", "com.unity3d.", "com.inmobi.", "com.facebook.ads.", "com.mbridge.",
        "com.fyber.", "com.chartboost.", "com.mintegral.",
    )

    private fun isAdScreen(activity: Activity): Boolean {
        val name = activity.javaClass.name
        return adSdkPackages.any { name.startsWith(it) }
    }

    /** False when a push, a job or a broadcast started the process and no screen is on its way. */
    private fun isAppOpen(): Boolean {
        val process = RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(process)
        return process.importance == RunningAppProcessInfo.IMPORTANCE_FOREGROUND ||
            process.importance == RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }
}
