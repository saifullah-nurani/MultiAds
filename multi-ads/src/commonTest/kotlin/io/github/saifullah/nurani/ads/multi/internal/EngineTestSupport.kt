package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.core.AdError
import io.github.saifullah.nurani.ads.multi.models.AdNetwork
import io.github.saifullah.nurani.ads.multi.models.AdNetworkConfig

/** Virtual-time scheduler: nothing runs until [advanceBy] or [runPending]. */
internal class FakeScheduler : TaskScheduler {
    private class Task(val at: Long, val seq: Long, val block: () -> Unit) {
        var cancelled = false
    }

    private var now = 0L
    private var asleep = 0L
    private var seq = 0L
    private val tasks = mutableListOf<Task>()

    override fun schedule(delayMillis: Long, task: () -> Unit): Cancellable {
        val t = Task(now + delayMillis.coerceAtLeast(0), seq++, task)
        tasks += t
        return Cancellable { t.cancelled = true }
    }

    override fun nowMillis(): Long = now + asleep

    /** Time passes but no timer runs, like on a sleeping device. */
    fun sleep(millis: Long) {
        asleep += millis
    }

    fun runPending() = advanceBy(0)

    fun advanceBy(millis: Long) {
        val target = now + millis
        while (true) {
            val next = tasks.filter { !it.cancelled && it.at <= target }.minWithOrNull(compareBy({ it.at }, { it.seq })) ?: break
            tasks.remove(next)
            now = next.at
            next.block()
        }
        now = target
        tasks.removeAll { it.cancelled }
    }
}

internal class FakeHandle(val network: AdNetworkConfig, val id: Int) {
    var destroyed = false
    lateinit var onLoaded: () -> Unit
    lateinit var onFailed: (AdError?) -> Unit
    fun succeed() = onLoaded()
    fun fail() = onFailed(AdError(3, "no fill", null))
}

internal class FakeLoader : NetworkLoader<FakeHandle> {
    val created = mutableListOf<FakeHandle>()
    val unavailable = mutableSetOf<AdNetwork>()
    val initializing = mutableSetOf<AdNetwork>()

    override fun isReady(network: AdNetworkConfig): Boolean = network.network !in initializing

    override fun load(network: AdNetworkConfig, onLoaded: () -> Unit, onFailed: (AdError?) -> Unit): FakeHandle? {
        if (network.network in unavailable) return null
        return FakeHandle(network, created.size).also {
            it.onLoaded = onLoaded
            it.onFailed = onFailed
            created += it
        }
    }

    override fun destroy(handle: FakeHandle) {
        handle.destroyed = true
    }

    fun live() = created.filter { !it.destroyed }
    fun requested() = created.map { it.network.network }
    fun latest(network: AdNetwork) = created.last { it.network.network == network }
}

internal fun net(network: AdNetwork, priority: Int) = AdNetworkConfig(network, "${network.name.lowercase()}-unit", priority)
