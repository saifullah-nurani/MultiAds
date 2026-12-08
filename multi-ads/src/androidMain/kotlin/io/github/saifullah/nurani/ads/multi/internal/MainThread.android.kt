package io.github.saifullah.nurani.ads.multi.internal

import android.os.Handler
import android.os.Looper

private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

internal actual fun postToMainThread(task: () -> Unit) {
    mainHandler.post(task)
}
