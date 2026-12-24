package io.github.saifullah.nurani.ads.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class NativeAdTemplateTest {

    private val builtIn = with(NativeAdTemplate) { listOf(SMALL, TEXT, APP, SIDE, TILE, MEDIUM, LARGE, FEED, ARTICLE) }

    private fun partsOf(part: NativeAdPart): List<NativeAdPart> = when (part) {
        is NativeAdPart.Row -> part.parts.flatMap(::partsOf)
        is NativeAdPart.Column -> part.parts.flatMap(::partsOf)
        else -> listOf(part)
    }

    @Test
    fun builtInTemplatesAreAllDifferent() {
        assertEquals(builtIn.size, builtIn.toSet().size)
    }

    @Test
    fun onlySmallTextAndAppHaveNoMedia() {
        val withoutMedia = builtIn.filterNot { it.hasMedia }
        assertEquals(listOf(NativeAdTemplate.SMALL, NativeAdTemplate.TEXT, NativeAdTemplate.APP), withoutMedia)
    }

    @Test
    fun templatesWithoutMediaHaveAnIcon() {
        // Meta's native banner cannot be registered without one.
        builtIn.filterNot { it.hasMedia }.forEach { template ->
            assertTrue(partsOf(template.content).any { it is NativeAdPart.Icon })
        }
    }

    @Test
    fun sameLayoutBuiltTwiceIsEqual() {
        fun build(lines: Int) = nativeAdTemplate { media(); headline(maxLines = lines); button() }
        assertEquals(build(2), build(2))
        assertEquals(build(2).hashCode(), build(2).hashCode())
        assertNotEquals(build(2), build(1))
        assertEquals(NativeAdTemplate.TILE, build(2))
        assertTrue(NativeAdStyle(build(2)).hasSameLayout(NativeAdStyle(build(2))))
        assertFalse(NativeAdStyle(build(2)).hasSameLayout(NativeAdStyle(build(1))))
    }

    @Test
    fun whatTheNetworksRequireCannotBeLeftOut() {
        assertFailsWith<IllegalArgumentException> { nativeAdTemplate { icon(); button() } }
        assertFailsWith<IllegalArgumentException> { nativeAdTemplate { icon(); headline() } }
        assertFailsWith<IllegalArgumentException> { nativeAdTemplate { headline(); button() } }
    }

    @Test
    fun aPartCanOnlyBeThereOnce() {
        assertFailsWith<IllegalArgumentException> {
            nativeAdTemplate { icon(); row { headline(); button() }; button() }
        }
    }

    @Test
    fun mediaIsNeverSmallerThanVideoNeeds() {
        assertFailsWith<IllegalArgumentException> { nativeAdTemplate { media(heightDp = 100); headline(); button() } }
        assertFailsWith<IllegalArgumentException> {
            nativeAdTemplate { row { media(widthDp = 80) }; headline(); button() }
        }
        assertFailsWith<IllegalArgumentException> { NativeAdStyle(mediaHeightDp = 119) }
        val media = partsOf(NativeAdTemplate.SIDE.content).filterIsInstance<NativeAdPart.Media>().single()
        assertEquals(NativeAdPart.Media(120, 120), media)
    }

    @Test
    fun textInARowSharesTheWidth() {
        val row = nativeAdTemplate { row { icon(); headline(); button() } }.content.parts.single() as NativeAdPart.Row
        assertEquals(listOf(false, true, false), row.parts.map { it.fillsRow })
    }

    @Test
    fun badStyleNumbersAreRefused() {
        assertFailsWith<IllegalArgumentException> { NativeAdStyle(headlineSizeSp = 0) }
        assertFailsWith<IllegalArgumentException> { NativeAdStyle(paddingDp = -1) }
        assertFailsWith<IllegalArgumentException> { NativeAdStyle(callToActionCornerRadiusDp = -1) }
    }

    @Test
    fun sizesAndBorderOnlyRepaint() {
        val style = NativeAdStyle()
        assertTrue(style.hasSameLayout(style.copy(headlineSizeSp = 20, bodySizeSp = 16, callToActionCornerRadiusDp = 0)))
        assertFalse(style.hasSameLayout(style.copy(paddingDp = 0)))
    }
}
