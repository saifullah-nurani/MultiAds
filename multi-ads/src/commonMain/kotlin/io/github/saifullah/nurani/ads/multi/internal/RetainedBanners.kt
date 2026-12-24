package io.github.saifullah.nurani.ads.multi.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Keeps banner views alive for a screen (its ViewModelStoreOwner: a navigation entry or the
 * activity/view controller), so recomposition, scrolling a list or coming back to the screen
 * reuses the loaded banner instead of requesting a new one. Views are destroyed when the screen
 * is cleared. Detached views beyond [maxDetached] are destroyed oldest first, and those made for an
 * activity that Android has recreated go with it.
 *
 * A view is used by one node at a time. When two live nodes ask for the same key (a loop without
 * `key()`, or a repeated explicit key), the second gets its own view.
 */
internal class RetainedBanners(
    maxDetached: Int = DEFAULT_MAX_DETACHED,
    private val isGone: (host: Any?) -> Boolean = ::isHostGone,
) {
    // Detached (not currently shown) banners kept for reuse. Scrolling an ad off screen releases
    // its view here; scrolling back reuses it instead of requesting a new ad. A list raises this so
    // more just-off-screen ads stay loaded; views beyond it are destroyed, oldest first.
    private var maxDetached: Int = maxDetached.coerceAtLeast(1)

    private class Entry(
        val key: Any,
        val view: Any,
        val host: Any?,
        val destroy: () -> Unit,
    ) {
        var inUse = true
        var releasedAt = 0L
    }

    private val entries = mutableListOf<Entry>()
    private var clock = 0L

    /**
     * Returns a free retained view for [key], creating one when none is free. [host] identifies
     * what the view is bound to (the Android activity); free views made for another host are
     * destroyed.
     */
    @Suppress("UNCHECKED_CAST")
    fun <V : Any> acquire(key: Any, host: Any?, create: () -> V, destroy: (V) -> Unit): V {
        destroyFree { isGone(it.host) || (it.key == key && it.host !== host) }

        val free = entries.filter { it.key == key && !it.inUse }.maxByOrNull { it.releasedAt }
        if (free != null) {
            free.inUse = true
            return free.view as V
        }
        val view = create()
        entries += Entry(key, view, host) { destroy(view) }
        return view
    }

    fun release(view: Any) {
        val entry = entries.firstOrNull { it.view === view } ?: return
        if (!entry.inUse) return
        entry.inUse = false
        entry.releasedAt = ++clock
        destroyFree { isGone(it.host) }
        trim()
    }

    private fun destroyFree(matches: (Entry) -> Boolean) {
        entries.filter { !it.inUse && matches(it) }.forEach { entries.remove(it); it.destroy() }
    }

    private fun trim() {
        val detached = entries.filter { !it.inUse }.sortedBy { it.releasedAt }
        val excess = detached.size - maxDetached
        if (excess <= 0) return
        detached.take(excess).forEach { entry ->
            entries.remove(entry)
            entry.destroy()
        }
    }

    /** Raises the detached-view budget so a list can keep more off-screen ads loaded. */
    fun ensureCapacity(min: Int) {
        if (min > maxDetached) maxDetached = min
    }

    fun clear() {
        val all = entries.toList()
        entries.clear()
        all.forEach { it.destroy() }
    }

    companion object {
        const val DEFAULT_MAX_DETACHED = 6
    }
}

/** True once the system is replacing [host] (an Android activity) with a new one, or already has. */
internal expect fun isHostGone(host: Any?): Boolean

internal class RetainedBannersViewModel : ViewModel() {
    val banners = RetainedBanners()
    override fun onCleared() = banners.clear()
}

/**
 * The least number of detached ad views the screen's banner store should keep. The ad-list API
 * raises it so scrolling through several ads does not reload them; standalone banners use the small
 * default.
 */
internal val LocalMinRetainedBanners = staticCompositionLocalOf { RetainedBanners.DEFAULT_MAX_DETACHED }

/** The banner store of the current screen; falls back to this composition when none exists. */
@Composable
internal fun rememberRetainedBanners(): RetainedBanners {
    val minCapacity = LocalMinRetainedBanners.current
    val owner = LocalViewModelStoreOwner.current
    val banners = if (owner != null) {
        viewModel(viewModelStoreOwner = owner, key = "io.github.saifullah.nurani.ads.multi.banners") {
            RetainedBannersViewModel()
        }.banners
    } else {
        val local = remember { RetainedBanners() }
        DisposableEffect(local) { onDispose { local.clear() } }
        local
    }
    remember(banners, minCapacity) { banners.ensureCapacity(minCapacity) }
    return banners
}

/**
 * Takes a retained view for this composition node and gives it back when the node leaves, or
 * when the composition that acquired it is abandoned.
 */
@Composable
internal fun <V : Any> rememberRetainedBanner(
    banners: RetainedBanners,
    key: Any,
    host: Any?,
    create: () -> V,
    destroy: (V) -> Unit,
): V = remember(banners, key, host) {
    BannerLease(banners, banners.acquire(key, host, create, destroy))
}.view

private class BannerLease<V : Any>(private val banners: RetainedBanners, val view: V) : RememberObserver {
    override fun onRemembered() = Unit
    override fun onForgotten() = banners.release(view)
    override fun onAbandoned() = banners.release(view)
}
