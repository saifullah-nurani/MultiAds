package io.github.saifullah.nurani.ads.core.utils

import io.github.saifullah.nurani.ads.core.compose.PlatformActivity

/** True when nothing covers this screen, as far as the platform can tell. */
internal expect fun PlatformActivity.isInFront(): Boolean
