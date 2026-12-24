package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.man.META_TEST_IMAGE
import io.github.saifullah.nurani.ads.man.META_TEST_VIDEO
import io.github.saifullah.nurani.ads.man.metaPlacement
import io.github.saifullah.nurani.ads.pangle.PangleTestIds
import io.github.saifullah.nurani.ads.pangle.pangleAdUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TestModeTest {

    @Test
    fun metaTestModeWorksWithAnyPlacement() {
        assertEquals("123_456", metaPlacement("123_456", META_TEST_IMAGE, testMode = false))
        assertEquals("$META_TEST_IMAGE#YOUR_PLACEMENT_ID", metaPlacement("123_456", META_TEST_IMAGE, testMode = true))
        assertEquals("$META_TEST_VIDEO#YOUR_PLACEMENT_ID", metaPlacement("", META_TEST_VIDEO, testMode = true))
        assertEquals("VID_HD_16_9_15S_LINK#1", metaPlacement("VID_HD_16_9_15S_LINK#1", META_TEST_IMAGE, testMode = true))
        assertFailsWith<IllegalArgumentException> { metaPlacement("", META_TEST_IMAGE, testMode = false) }
    }

    @Test
    fun pangleKeepsYourIdWithoutTheDemoApp() {
        assertEquals("1", pangleAdUnit("1", PangleTestIds.BANNER, testMode = false))
        assertEquals("1", pangleAdUnit("1", PangleTestIds.BANNER, testMode = true))
        assertFailsWith<IllegalArgumentException> { pangleAdUnit(null, PangleTestIds.BANNER, testMode = true) }
    }
}
