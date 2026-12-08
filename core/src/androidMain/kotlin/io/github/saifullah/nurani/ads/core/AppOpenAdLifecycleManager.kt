package io.github.saifullah.nurani.ads.core

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Observes Activity and Fragment lifecycle events and shows the [AppOpenAd] when a rule matches,
 * but only once per app foreground (cold start or return from background). Returning from another
 * in-app screen, a permission dialog or a full-screen ad does not count, and ad SDK activities
 * never trigger a show.
 */
object AppOpenAdLifecycleManager {
    private var isInitialized = false
    private var startedActivities = 0
    // Set when the app comes to the foreground; consumed by the first matching rule.
    private var foregroundPending = false
    // The last started activity stopped only to be recreated (rotation, theme, locale...).
    private var changingConfiguration = false
    private val activityRules = mutableListOf<ActivityTriggerRule>()
    private val fragmentRules = mutableListOf<FragmentTriggerRule>()
    private var appOpenAd: AppOpenAd? = null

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
        if (isInitialized) {
            appOpenAd = ad
            return
        }
        isInitialized = true
        appOpenAd = ad

        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            // Rules are matched from these callbacks (not per-activity lifecycle observers), so an
            // activity that was already created when init() ran is still covered.
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                // Monitor fragments if it is a FragmentActivity (androidx)
                (activity as? FragmentActivity)?.supportFragmentManager?.registerFragmentLifecycleCallbacks(
                    object : FragmentManager.FragmentLifecycleCallbacks() {
                        override fun onFragmentCreated(fm: FragmentManager, f: Fragment, savedInstanceState: Bundle?) {
                            f.lifecycle.addObserver(object : LifecycleEventObserver {
                                override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                                    handleFragmentLifecycleEvent(f, event)
                                    if (event == Lifecycle.Event.ON_DESTROY) {
                                        f.lifecycle.removeObserver(this)
                                    }
                                }
                            })
                        }
                    },
                    true // recursive, so we get nested fragments too
                )
                handleActivityLifecycleEvent(activity, Lifecycle.Event.ON_CREATE)
            }

            override fun onActivityStarted(activity: Activity) {
                startedActivities++
                if (startedActivities == 1) {
                    if (changingConfiguration) {
                        // Rotation or another configuration change: still the same foreground.
                        changingConfiguration = false
                    } else {
                        foregroundPending = true
                        appOpenAd?.onStart()
                    }
                }
                handleActivityLifecycleEvent(activity, Lifecycle.Event.ON_START)
            }

            override fun onActivityResumed(activity: Activity) {
                handleActivityLifecycleEvent(activity, Lifecycle.Event.ON_RESUME)
            }

            override fun onActivityPaused(activity: Activity) {
                handleActivityLifecycleEvent(activity, Lifecycle.Event.ON_PAUSE)
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                if (startedActivities == 0) {
                    if (activity.isChangingConfigurations) {
                        changingConfiguration = true
                    } else {
                        foregroundPending = false
                        appOpenAd?.onStop()
                    }
                }
                handleActivityLifecycleEvent(activity, Lifecycle.Event.ON_STOP)
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

            override fun onActivityDestroyed(activity: Activity) {
                handleActivityLifecycleEvent(activity, Lifecycle.Event.ON_DESTROY)
            }
        })
    }

    /**
     * Sets or updates the App Open Ad instance.
     */
    fun setAd(ad: AppOpenAd) {
        appOpenAd = ad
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

    private fun handleActivityLifecycleEvent(activity: Activity, event: Lifecycle.Event) {
        val ad = appOpenAd ?: return
        if (!foregroundPending || isAdSdkActivity(activity)) return
        val matches = activityRules.any { rule ->
            rule.activityClass.isInstance(activity) && rule.event == event && rule.condition(activity)
        }
        if (matches) showOrLoad(ad, activity)
    }

    private fun showOrLoad(ad: AppOpenAd, activity: Activity) {
        foregroundPending = false
        if (ad.isAdAvailable) {
            ad.showAd(activity)
        } else {
            // Not ready: load for the next foreground instead of popping up late.
            ad.loadAd()
        }
    }

    private val adSdkPackages = listOf(
        "com.google.android.gms.ads.", "com.applovin.", "com.bytedance.sdk.", "com.vungle.",
        "com.ironsource.", "com.unity3d.", "com.inmobi.", "com.facebook.ads.", "com.mbridge.",
        "com.fyber.", "com.chartboost.", "com.mintegral.",
    )

    private fun isAdSdkActivity(activity: Activity): Boolean {
        val name = activity.javaClass.name
        return adSdkPackages.any { name.startsWith(it) }
    }

    private fun handleFragmentLifecycleEvent(fragment: Fragment, event: Lifecycle.Event) {
        val ad = appOpenAd ?: return
        val matches = fragmentRules.any { rule ->
            rule.fragmentClass.isInstance(fragment) && rule.event == event && rule.condition(fragment)
        }
        if (matches) {
            val activity = fragment.activity ?: return
            if (!foregroundPending || isAdSdkActivity(activity)) return
            showOrLoad(ad, activity)
        }
    }
}
