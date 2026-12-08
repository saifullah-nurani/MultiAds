package io.github.saifullah.nurani.ads.multi.internal

import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

internal actual fun postToMainThread(task: () -> Unit) {
    dispatch_async(dispatch_get_main_queue()) { task() }
}
