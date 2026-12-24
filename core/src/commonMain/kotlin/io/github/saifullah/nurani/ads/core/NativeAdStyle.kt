package io.github.saifullah.nurani.ads.core

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Where the "Ad" label sits. The network's ad-choices icon takes the other end of the same row. */
enum class AdBadgePosition(val isTop: Boolean, val isStart: Boolean) {
    TOP_START(isTop = true, isStart = true),
    TOP_END(isTop = true, isStart = false),
    BOTTOM_START(isTop = false, isStart = true),
    BOTTOM_END(isTop = false, isStart = false),
}

/**
 * How a native ad looks. A colour left [Color.Unspecified] gets a readable default for the system's
 * light or dark theme.
 *
 * @property badgeText the ad label. Every network requires one, so it cannot be blank.
 * @property borderColor a thin line around the card; there is none when left out.
 * @property mediaHeightDp height of a full-width image or video, at least 120 (AdMob's minimum for
 * video). A template can set its own.
 */
@Immutable
data class NativeAdStyle(
    val template: NativeAdTemplate = NativeAdTemplate.MEDIUM,
    val badgeText: String = "Ad",
    val badgePosition: AdBadgePosition = AdBadgePosition.TOP_START,
    val badgeTextColor: Color = Color.Unspecified,
    val badgeBackgroundColor: Color = Color.Unspecified,
    val backgroundColor: Color = Color.Unspecified,
    val headlineColor: Color = Color.Unspecified,
    val bodyColor: Color = Color.Unspecified,
    val callToActionTextColor: Color = Color.Unspecified,
    val callToActionBackgroundColor: Color = Color.Unspecified,
    val borderColor: Color = Color.Unspecified,
    val cornerRadiusDp: Int = 12,
    val callToActionCornerRadiusDp: Int = 8,
    val headlineSizeSp: Int = 15,
    val bodySizeSp: Int = 13,
    val paddingDp: Int = 12,
    val mediaHeightDp: Int = 170,
) {
    init {
        require(badgeText.isNotBlank()) { "badgeText must not be blank" }
        require(mediaHeightDp >= MIN_MEDIA_DP) { "mediaHeightDp must be at least $MIN_MEDIA_DP" }
        require(headlineSizeSp > 0 && bodySizeSp > 0) { "Text sizes must be positive" }
        require(cornerRadiusDp >= 0 && callToActionCornerRadiusDp >= 0 && paddingDp >= 0) {
            "Corners and padding must not be negative"
        }
    }

    /** True when the parts sit in the same places in [other], so the same views can be repainted. */
    fun hasSameLayout(other: NativeAdStyle): Boolean =
        template == other.template &&
            badgePosition == other.badgePosition &&
            paddingDp == other.paddingDp &&
            mediaHeightDp == other.mediaHeightDp
}
