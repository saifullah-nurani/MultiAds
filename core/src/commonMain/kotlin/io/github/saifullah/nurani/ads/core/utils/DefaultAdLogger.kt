package io.github.saifullah.nurani.ads.core.utils

import io.github.saifullah.nurani.ads.core.AdLogger

/** Writes every message to logcat, or to Xcode's console on iOS. */
expect class DefaultAdLogger(tag: String? = null) : AdLogger {
    override fun d(message: String?)
    override fun e(message: String?)
}
