package io.github.saifullah.nurani.ads.core.utils

import android.os.SystemClock

actual fun elapsedMillis(): Long = SystemClock.elapsedRealtime()
