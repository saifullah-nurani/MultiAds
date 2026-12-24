package io.github.saifullah.nurani.ads.admob

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.KeyguardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager

private const val POLL_MILLIS = 25L
private const val MAX_POLLS = 40

/**
 * Runs [show] as soon as Android counts the app as being in front, or after a second.
 *
 * AdMob refuses to show an ad before that ("app is not in foreground"), and right after onResume or
 * an unlock Android can still be a moment behind.
 */
internal fun whenInFront(context: Context, show: () -> Unit) {
    val main = Handler(Looper.getMainLooper())
    whenTrue({ isInFront(context) }, { main.postDelayed(it, POLL_MILLIS) }, MAX_POLLS, show)
}

/** Runs [block] once [condition] holds or was checked [polls] times more; [later] runs the next check. */
internal fun whenTrue(condition: () -> Boolean, later: (() -> Unit) -> Unit, polls: Int, block: () -> Unit) {
    if (polls == 0 || condition()) block() else later { whenTrue(condition, later, polls - 1, block) }
}

/** The checks AdMob makes itself. */
private fun isInFront(context: Context): Boolean {
    val process = RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
    if (process.importance != RunningAppProcessInfo.IMPORTANCE_FOREGROUND) return false
    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return !keyguard.isKeyguardLocked && power.isInteractive
}
