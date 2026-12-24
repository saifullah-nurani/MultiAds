package io.github.saifullah.nurani.ads.core.utils

/**
 * Milliseconds on a clock that keeps running while the device sleeps. Only the difference between
 * two readings means something.
 */
expect fun elapsedMillis(): Long
