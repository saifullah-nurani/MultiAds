package io.github.saifullah.nurani.ads.admob

/** Holds ad requests while the SDK starts: sent too early, they block the main thread until it has. */
internal class RequestGate {
    private var waiting: ArrayList<() -> Unit>? = null

    val isClosed: Boolean @Synchronized get() = waiting != null

    /** False if it was closed already. */
    @Synchronized
    fun close(): Boolean {
        if (waiting != null) return false
        waiting = ArrayList()
        return true
    }

    /** Sends everything that waited, in order. */
    fun open() {
        val requests = synchronized(this) { waiting.orEmpty().also { waiting = null } }
        requests.forEach { it() }
    }

    /** Runs [request] now, or when the gate opens. */
    fun pass(request: () -> Unit) {
        val isHeld = synchronized(this) { waiting?.add(request) == true }
        if (!isHeld) request()
    }
}
