package io.github.saifullah.nurani.ads.multi.internal

// iOS ads are not tied to a screen object that the system recreates.
internal actual fun isHostGone(host: Any?): Boolean = false
