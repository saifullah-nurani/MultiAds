package io.github.saifullah.nurani.ads.core

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun rememberBannerHeightController(
    initialHeight: Int,
    expandWhenReady: Boolean,
    animateExpansion: Boolean
): BannerHeightController {
    // Kept outside the controller: a new size or animation setting does not take the ad away.
    val shownWidth = remember { mutableStateOf<Int?>(null) }
    return remember(initialHeight, expandWhenReady, animateExpansion) {
        BannerHeightController(
            initialHeight = initialHeight,
            expandWhenReady = expandWhenReady,
            animateExpansion = animateExpansion,
            shownWidth = shownWidth
        )
    }
}

@Stable
class BannerHeightController internal constructor(
    initialHeight: Int,
    private val expandWhenReady: Boolean,
    private val animateExpansion: Boolean,
    private val shownWidth: MutableState<Int?>
) {
    private val _currentHeight = mutableStateOf(initialHeight.coerceAtLeast(0))
    private val _showAdView = mutableStateOf(!expandWhenReady || shownWidth.value != null)

    val currentHeight: Int get() = _currentHeight.value
    val showAdView: Boolean get() = _showAdView.value

    /** The width of the ad on screen, negative when it fills the row, null while there is none. */
    val adWidth: Int? get() = shownWidth.value

    fun onAdLoaded(height: Int) = onAdLoaded(FILL_WIDTH, height)

    fun onAdLoaded(width: Int, height: Int) {
        shownWidth.value = width
        _currentHeight.value = height
        if (expandWhenReady && !_showAdView.value) {
            _showAdView.value = true
        }
    }

    fun onAdDisplayed() {
        if (shownWidth.value == null) shownWidth.value = FILL_WIDTH
        if (expandWhenReady && !_showAdView.value) {
            _showAdView.value = true
        }
    }

    /** Call when the ad's view is hidden again, for example after a failed refresh. */
    fun onAdHidden() {
        shownWidth.value = null
    }

    @Composable
    fun animatedHeight(): Dp {
        val targetHeight = if (showAdView) currentHeight.dp else 0.dp

        val animated by animateDpAsState(
            targetValue = targetHeight,
            label = "BannerHeight"
        )

        return if (animateExpansion) animated else targetHeight
    }

    private companion object {
        const val FILL_WIDTH = -1
    }
}
