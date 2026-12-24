package io.github.saifullah.nurani.ads.multi.internal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import io.github.saifullah.nurani.ads.core.AdBadgePosition
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.NativeAdTemplate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NativeAdDefaultsTest {

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun assertReadable(style: NativeAdStyle) {
        assertTrue(contrast(style.headlineColor, style.backgroundColor) >= 4.5f, "headline")
        val body = style.bodyColor.compositeOver(style.backgroundColor)
        assertTrue(contrast(body, style.backgroundColor) >= 4.5f, "body")
        assertTrue(contrast(style.callToActionTextColor, style.callToActionBackgroundColor) >= 4.5f, "button")
        assertTrue(contrast(style.badgeTextColor, style.badgeBackgroundColor) >= 4.5f, "badge")
    }

    @Test
    fun defaultsAreReadableInLightAndDark() {
        assertReadable(NativeAdStyle().resolved(systemDark = false))
        assertReadable(NativeAdStyle().resolved(systemDark = true))
    }

    @Test
    fun textFollowsTheCardColourNotTheSystemTheme() {
        assertReadable(NativeAdStyle(backgroundColor = Color.Black).resolved(systemDark = false))
        assertReadable(NativeAdStyle(backgroundColor = Color.White).resolved(systemDark = true))
    }

    @Test
    fun transparentCardFollowsTheSystemTheme() {
        val style = NativeAdStyle(backgroundColor = Color.Transparent)
        assertEquals(Color.White, style.resolved(systemDark = true).headlineColor)
        assertFalse(style.resolved(systemDark = false).headlineColor == Color.White)
        assertEquals(Color.Transparent, style.resolved(systemDark = false).backgroundColor)
    }

    @Test
    fun chosenColoursAreKept() {
        val style = NativeAdStyle(headlineColor = Color.Red, badgeTextColor = Color.Blue)
        val resolved = style.resolved(systemDark = false)
        assertEquals(Color.Red, resolved.headlineColor)
        assertEquals(Color.Blue, resolved.badgeTextColor)
    }

    @Test
    fun onlyLayoutChangesNeedNewViews() {
        val style = NativeAdStyle()
        assertTrue(style.hasSameLayout(style.copy(badgeText = "Sponsored", headlineColor = Color.Red)))
        assertFalse(style.hasSameLayout(style.copy(template = NativeAdTemplate.SMALL)))
        assertFalse(style.hasSameLayout(style.copy(badgePosition = AdBadgePosition.TOP_END)))
    }

    @Test
    fun adLabelCannotBeBlank() {
        assertFailsWith<IllegalArgumentException> { NativeAdStyle(badgeText = " ") }
    }
}
