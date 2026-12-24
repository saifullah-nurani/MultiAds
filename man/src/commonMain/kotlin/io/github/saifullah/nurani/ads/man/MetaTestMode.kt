package io.github.saifullah.nurani.ads.man

const val META_TEST_IMAGE: String = "IMG_16_9_APP_INSTALL"
const val META_TEST_VIDEO: String = "VID_HD_9_16_39S_APP_INSTALL"

/**
 * In test mode Meta's own placeholder, which gives a test ad of this [type] in every app. An id that
 * already has a type in front, like "VID_HD_16_9_15S_LINK#123", stays as it is.
 */
fun metaPlacement(id: String?, type: String, testMode: Boolean): String {
    if (testMode && (id == null || '#' !in id)) return "$type#YOUR_PLACEMENT_ID"
    return requireNotNull(id?.takeIf { it.isNotEmpty() }) { "placementId must be set." }
}
