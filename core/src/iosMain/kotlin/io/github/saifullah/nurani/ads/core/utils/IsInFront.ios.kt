package io.github.saifullah.nurani.ads.core.utils

import io.github.saifullah.nurani.ads.core.compose.PlatformActivity

// Some SDKs show their ad in a window of its own, which a view controller cannot see.
internal actual fun PlatformActivity.isInFront(): Boolean = false
