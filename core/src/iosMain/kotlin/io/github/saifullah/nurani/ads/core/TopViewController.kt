@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.saifullah.nurani.ads.core

import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow

/** The view controller on top right now, which ads present their full-screen pages from. */
fun topViewController(): UIViewController? {
    val app = UIApplication.sharedApplication
    // keyWindow can be nil with scenes while the app is becoming active; fall back to any window.
    val window = app.keyWindow
        ?: app.windows.firstOrNull { (it as? UIWindow)?.isKeyWindow() == true } as? UIWindow
        ?: app.windows.firstOrNull { (it as? UIWindow)?.rootViewController != null } as? UIWindow
    var controller = window?.rootViewController
    while (controller?.presentedViewController != null) {
        controller = controller.presentedViewController
    }
    return controller
}
