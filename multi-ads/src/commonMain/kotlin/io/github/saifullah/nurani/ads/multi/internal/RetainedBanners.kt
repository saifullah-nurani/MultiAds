package io.github.saifullah.nurani.ads.multi.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Keeps banner views alive for a screen (its ViewModelStoreOwner: a navigation entry or the
 * activity/view controller), so recomposition, scrolling a list or coming back to the screen
 * reuses the loaded banner instead of requesting a new one. Views are destroyed when the screen
 * is cleared. Detached views beyond [maxDetached] are destroyed oldest first.
 *
 * A view is used by one node at a time. When two live nodes ask for the same key (a loop without
 * `key()`, or a repeated explicit key), the second gets its own view.
 */
internal class RetainedBanners(private val maxDetached: Int = 6) {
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
        val stale = entries.filter { it.key == key && !it.inUse && it.host !== host }
        stale.forEach { entries.remove(it); it.destroy() }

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
        trim()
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

    fun clear() {
        val all = entries.toList()
        entries.clear()
        all.forEach { it.destroy() }
    }
}

internal class RetainedBannersViewModel : ViewModel() {
    val banners = RetainedBanners()
    override fun onCleared() = banners.clear()
}

/** The banner store of the current screen; falls back to this composition when none exists. */
@Composable
internal fun rememberRetainedBanners(): RetainedBanners {
    val owner = LocalViewModelStoreOwner.current
    if (owner != null) {
        return viewModel(viewModelStoreOwner = owner, key = "io.github.saifullah.nurani.ads.multi.banners") {
            RetainedBannersViewModel()
        }.banners
    }
    val local = remember { RetainedBanners() }
    DisposableEffect(local) { onDispose { local.clear() } }
    return local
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
