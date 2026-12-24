package io.github.saifullah.nurani.ads.core

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp

/**
 * Sizes and centres a banner's UIKit view. Compose cuts a hole in its canvas for the view, and the
 * window behind shows through wherever the ad does not reach: white in light mode, black in dark.
 * So the view is exactly as wide as the ad, and has no width while there is no ad.
 */
@Composable
fun BannerHeightController.bannerSlot(): Modifier {
    val slotHeight = animatedHeight()
    val adWidth = adWidth
    return Modifier.layout { measurable, constraints ->
        val rowWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else null
        val width = when {
            adWidth == null -> 0
            adWidth < 0 -> rowWidth ?: FALLBACK_WIDTH.dp.roundToPx()
            else -> adWidth.dp.roundToPx().coerceAtMost(rowWidth ?: Int.MAX_VALUE)
        }
        val height = constraints.constrainHeight(slotHeight.roundToPx())
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(rowWidth ?: width, height) {
            placeable.place(((rowWidth ?: width) - width) / 2, 0)
        }
    }
}

/** For an ad that fills the row, inside a row that scrolls and so has no width of its own. */
private const val FALLBACK_WIDTH = 320
