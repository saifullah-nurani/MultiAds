package io.github.saifullah.nurani.ads.core

import io.github.saifullah.nurani.ads.core.utils.DefaultAdLogger
import kotlin.concurrent.Volatile
import kotlin.jvm.JvmStatic

/** How much the library writes to logcat, or to Xcode's console on iOS. */
enum class AdLogLevel { NONE, ERROR, DEBUG }

/**
 * Writes the messages of one ad, called [source]. A [logger] gets all of them. Without one they go
 * to the system log under the tag "MultiAds", as far as [level] allows.
 */
class AdLog internal constructor(
    private val source: String,
    private val logger: AdLogger?,
    private val systemLog: AdLogger,
) {
    constructor(source: String, logger: AdLogger? = null) : this(source, logger, defaultLog)

    fun d(message: String) {
        if (logger != null) logger.d("$source: $message")
        else if (level == AdLogLevel.DEBUG) systemLog.d("$source: $message")
    }

    fun e(message: String) {
        if (logger != null) logger.e("$source: $message")
        else if (level != AdLogLevel.NONE) systemLog.e("$source: $message")
    }

    companion object {
        private val defaultLog = DefaultAdLogger("MultiAds")

        /** For ads without their own [AdLogger]. Set [AdLogLevel.DEBUG] while developing to see every step. */
        @JvmStatic
        @Volatile
        var level: AdLogLevel = AdLogLevel.ERROR
    }
}
