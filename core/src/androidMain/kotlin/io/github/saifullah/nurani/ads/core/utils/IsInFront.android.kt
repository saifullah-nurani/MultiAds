package io.github.saifullah.nurani.ads.core.utils

import io.github.saifullah.nurani.ads.core.compose.PlatformActivity

internal actual fun PlatformActivity.isInFront(): Boolean = hasWindowFocus()
