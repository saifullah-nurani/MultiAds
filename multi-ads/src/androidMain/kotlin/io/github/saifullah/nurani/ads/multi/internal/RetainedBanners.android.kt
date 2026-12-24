package io.github.saifullah.nurani.ads.multi.internal

import android.content.Context
import io.github.saifullah.nurani.ads.core.utils.ContextUtils

// "Changing configurations" is already true while the old activity's composition is taken down.
internal actual fun isHostGone(host: Any?): Boolean {
    val activity = (host as? Context)?.let { ContextUtils.findActivity(it) } ?: return false
    return activity.isDestroyed || activity.isChangingConfigurations
}
