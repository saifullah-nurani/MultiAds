package io.github.saifullah.nurani.ads.core

import androidx.compose.runtime.Stable

/** Receives the library's messages. Pass one to an ad to send them to your own log. */
@Stable
interface AdLogger {

    /** What an ad is doing: loading, loaded, shown, clicked. */
    fun d(message: String?)

    /** What went wrong. */
    fun e(message: String?)

    companion object {
        /** Writes nothing. */
        val NONE: AdLogger = object : AdLogger {
            override fun d(message: String?) {}
            override fun e(message: String?) {}
        }
    }
}
