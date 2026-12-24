package io.github.saifullah.nurani.ads.multi.internal

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import io.github.saifullah.nurani.ads.core.NativeAdStyle

private val DarkText = Color(0xFF1A1A1A)
private val Accent = Color(0xFF3D5AFE)
private val Badge = Color(0xFFFFC107)

/** Fills in every colour the caller left out, keeping text readable on whatever is behind it. */
internal fun NativeAdStyle.resolved(systemDark: Boolean): NativeAdStyle {
    val card = backgroundColor.takeOrElse { if (systemDark) Color(0xFF232326) else Color.White }
    // A see-through card shows the app behind it, so its text follows the system theme.
    val text = if (if (card.alpha < 0.5f) systemDark else card.isDark()) Color.White else DarkText
    val button = callToActionBackgroundColor.takeOrElse { Accent }
    val badge = badgeBackgroundColor.takeOrElse { Badge }
    return copy(
        badgeTextColor = badgeTextColor.takeOrElse { textOn(badge) },
        badgeBackgroundColor = badge,
        backgroundColor = card,
        headlineColor = headlineColor.takeOrElse { text },
        bodyColor = bodyColor.takeOrElse { text.copy(alpha = 0.72f) },
        callToActionTextColor = callToActionTextColor.takeOrElse { textOn(button) },
        callToActionBackgroundColor = button,
    )
}

private fun textOn(background: Color): Color = if (background.isDark()) Color.White else DarkText

// 0.18 is where white and black text have the same contrast.
private fun Color.isDark(): Boolean = luminance() < 0.18f

/** Fills the width. A horizontal list has none to fill, so the ad gets a phone-width card there. */
internal fun Modifier.nativeAdWidth(): Modifier = layout { measurable, constraints ->
    val width = if (constraints.hasBoundedWidth) {
        constraints.maxWidth
    } else {
        maxOf(constraints.minWidth, 320.dp.roundToPx())
    }
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}
