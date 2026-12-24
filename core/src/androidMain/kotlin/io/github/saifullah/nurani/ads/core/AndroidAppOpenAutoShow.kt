package io.github.saifullah.nurani.ads.core

import android.app.Activity
import android.app.Application
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import kotlin.reflect.KClass

/** Says on which screens an app open ad may show when the app comes to the foreground. */
class AndroidAppOpenAutoShowBuilder internal constructor() : AppOpenAutoShowBuilder() {
    internal val activityRules = mutableListOf<ActivityRule>()
    internal val fragmentRules = mutableListOf<FragmentRule>()

    fun anyActivity(
        event: Lifecycle.Event = Lifecycle.Event.ON_RESUME,
        condition: (Activity) -> Boolean = { true }
    ) {
        activity(Activity::class, event, condition)
    }

    fun activity(
        activityClass: KClass<out Activity>,
        event: Lifecycle.Event = Lifecycle.Event.ON_RESUME,
        condition: (Activity) -> Boolean = { true }
    ) {
        activityRules += ActivityRule(activityClass, event, condition)
    }

    inline fun <reified T : Activity> activity(
        event: Lifecycle.Event = Lifecycle.Event.ON_RESUME,
        noinline condition: (T) -> Boolean = { true }
    ) {
        activity(T::class, event) { activity -> condition(activity as T) }
    }

    fun fragment(
        fragmentClass: KClass<out Fragment>,
        event: Lifecycle.Event = Lifecycle.Event.ON_RESUME,
        condition: (Fragment) -> Boolean = { true }
    ) {
        fragmentRules += FragmentRule(fragmentClass, event, condition)
    }

    inline fun <reified T : Fragment> fragment(
        event: Lifecycle.Event = Lifecycle.Event.ON_RESUME,
        noinline condition: (T) -> Boolean = { true }
    ) {
        fragment(T::class, event) { fragment -> condition(fragment as T) }
    }

    internal data class ActivityRule(
        val activityClass: KClass<out Activity>,
        val event: Lifecycle.Event,
        val condition: (Activity) -> Boolean
    )

    internal data class FragmentRule(
        val fragmentClass: KClass<out Fragment>,
        val event: Lifecycle.Event,
        val condition: (Fragment) -> Boolean
    )
}

/**
 * Shows this ad when the app comes back to the foreground, until
 * [AppOpenAdLifecycleManager.dispose]. One ad is bound at a time; binding another replaces it.
 *
 * @param initialLoad Load the first ad now, or when the app is opened if it is not open yet.
 */
fun <T : AppOpenAd> T.bindToAndroidAppOpenAutoShow(
    application: Application,
    initialLoad: Boolean = false,
    configure: AndroidAppOpenAutoShowBuilder.() -> Unit = { anyActivity() }
): T {
    val builder = AndroidAppOpenAutoShowBuilder().apply(configure)
    if (builder.activityRules.isEmpty() && builder.fragmentRules.isEmpty()) builder.anyActivity()

    val manager = AppOpenAdLifecycleManager
    manager.watchActivities(application)
    manager.setAd(this, builder)
    manager.clearRules()
    builder.activityRules.forEach { manager.registerActivityRule(it.activityClass.java, it.event, it.condition) }
    builder.fragmentRules.forEach { manager.registerFragmentRule(it.fragmentClass.java, it.event, it.condition) }
    if (initialLoad) manager.loadFirstAd()
    return this
}
