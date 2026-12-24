package io.github.saifullah.nurani.ads.core.utils

import io.github.saifullah.nurani.ads.core.AdLogger
import platform.Foundation.NSLog

actual class DefaultAdLogger actual constructor(tag: String?) : AdLogger {
    val tag: String = tag ?: "MultiAds"
    actual override fun d(message: String?) = log(message)

    actual override fun e(message: String?) = log(message)

    private fun log(message: String?) {
        // NSLog reads its text as a format string, and SDK errors can contain "%".
        if (message != null) NSLog("$tag: $message".replace("%", "%%"))
    }
}
