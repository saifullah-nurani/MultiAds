package io.github.saifullah.nurani.ads.core

import androidx.compose.runtime.Immutable
import kotlin.jvm.JvmField

/**
 * The layout of a native ad: one of the built-in ones below, or your own from [nativeAdTemplate].
 *
 * The "Ad" label, the advertiser and the network's ad-choices icon are not part of it. They always
 * get a row of their own, placed by [NativeAdStyle.badgePosition].
 */
@Immutable
class NativeAdTemplate internal constructor(val content: NativeAdPart.Column) {

    /** Whether it has a place for an image or video. Without one, Meta needs a Native Banner placement. */
    val hasMedia: Boolean = content.contains { it is NativeAdPart.Media }

    override fun equals(other: Any?): Boolean = other is NativeAdTemplate && content == other.content
    override fun hashCode(): Int = content.hashCode()
    override fun toString(): String = "NativeAdTemplate($content)"

    companion object {
        /** One row: icon, headline, a line of text and the button. No image or video. */
        @JvmField
        val SMALL: NativeAdTemplate = nativeAdTemplate { iconRow() }

        /** Icon, headline, text and a wide button. No image or video. */
        @JvmField
        val TEXT: NativeAdTemplate = nativeAdTemplate {
            titleRow()
            body()
            button()
        }

        /** Everything centred under a big icon, like a store page. No image or video. */
        @JvmField
        val APP: NativeAdTemplate = nativeAdTemplate(centered = true) {
            icon(sizeDp = 64)
            headline()
            rating()
            body(maxLines = 2)
            button()
        }

        /** A small image or video at the start, with the texts and the button beside it. */
        @JvmField
        val SIDE: NativeAdTemplate = nativeAdTemplate {
            row {
                media()
                column {
                    headline()
                    body(maxLines = 2)
                    button()
                }
            }
        }

        /** Image or video, headline and button. Made for narrow cards in rows and grids. */
        @JvmField
        val TILE: NativeAdTemplate = nativeAdTemplate {
            media()
            headline()
            button()
        }

        /** Icon and headline, media, text, button. The usual in-feed card. */
        @JvmField
        val MEDIUM: NativeAdTemplate = nativeAdTemplate {
            titleRow()
            media()
            body()
            button()
        }

        /** Media first, then icon and headline, text, button. */
        @JvmField
        val LARGE: NativeAdTemplate = nativeAdTemplate {
            media()
            titleRow()
            body()
            button()
        }

        /** Media with [SMALL]'s row below it, as in a video feed. */
        @JvmField
        val FEED: NativeAdTemplate = nativeAdTemplate {
            media()
            iconRow()
        }

        /** Headline and text first, then media and button, like a news item. No icon. */
        @JvmField
        val ARTICLE: NativeAdTemplate = nativeAdTemplate {
            headline()
            body()
            media()
            button()
        }

        private fun NativeAdTemplateBuilder.titleRow() = row {
            icon()
            column {
                headline()
                rating()
            }
        }

        private fun NativeAdTemplateBuilder.iconRow() = row {
            icon()
            column {
                headline(maxLines = 1)
                body(maxLines = 1)
            }
            button()
        }
    }
}

/** What a [NativeAdTemplate] is made of. [nativeAdTemplate] puts the parts together. */
@Immutable
sealed interface NativeAdPart {
    data class Icon(val sizeDp: Int) : NativeAdPart
    data class Headline(val maxLines: Int) : NativeAdPart
    data class Body(val maxLines: Int) : NativeAdPart
    data object Rating : NativeAdPart

    /** Without [widthDp] it fills the width; without [heightDp] it uses [NativeAdStyle.mediaHeightDp]. */
    data class Media(val widthDp: Int?, val heightDp: Int?) : NativeAdPart
    data object Button : NativeAdPart
    data class Row(val parts: List<NativeAdPart>) : NativeAdPart
    data class Column(val parts: List<NativeAdPart>, val centered: Boolean) : NativeAdPart
}

/** Whether a column gives this part its full width. Texts stay as wide as their words. */
val NativeAdPart.fillsColumn: Boolean
    get() = when (this) {
        is NativeAdPart.Media -> widthDp == null
        NativeAdPart.Button, is NativeAdPart.Row, is NativeAdPart.Column -> true
        else -> false
    }

/** Whether this part takes the width the others in its row leave over. */
val NativeAdPart.fillsRow: Boolean get() = this is NativeAdPart.Row || this is NativeAdPart.Column

private val NativeAdPart.isText: Boolean
    get() = this is NativeAdPart.Headline || this is NativeAdPart.Body || this === NativeAdPart.Rating

/** Space in dp between two parts of a column. */
fun nativeAdGapDp(above: NativeAdPart, below: NativeAdPart): Int = if (above.isText && below.isText) 2 else 8

/** Space in dp between two parts of a row. */
const val NATIVE_AD_ROW_GAP_DP: Int = 10

private fun NativeAdPart.contains(test: (NativeAdPart) -> Boolean): Boolean = leaves().any(test)

private fun NativeAdPart.leaves(): List<NativeAdPart> = when (this) {
    is NativeAdPart.Row -> parts.flatMap { it.leaves() }
    is NativeAdPart.Column -> parts.flatMap { it.leaves() }
    else -> listOf(this)
}

@DslMarker
private annotation class NativeAdTemplateDsl

/**
 * Builds your own native ad layout, from top to bottom:
 * ```
 * val template = nativeAdTemplate {
 *     media()
 *     row {
 *         icon()
 *         column { headline(); rating() }
 *     }
 *     button()
 * }
 * ```
 * The networks require a headline, a button, and an icon or media. Each part can be there once.
 * What an ad does not have takes no space.
 */
fun nativeAdTemplate(centered: Boolean = false, block: NativeAdTemplateBuilder.() -> Unit): NativeAdTemplate {
    val content = NativeAdPart.Column(NativeAdTemplateBuilder().apply(block).parts.toList(), centered)
    val parts = content.leaves()
    val repeated = parts.groupBy { it::class }.values.firstOrNull { it.size > 1 }
    require(repeated == null) { "A native ad template can have only one ${repeated?.first()}" }
    require(parts.any { it is NativeAdPart.Headline }) { "A native ad template needs a headline()" }
    require(NativeAdPart.Button in parts) { "A native ad template needs a button()" }
    require(parts.any { it is NativeAdPart.Icon || it is NativeAdPart.Media }) {
        "A native ad template needs an icon() or media()"
    }
    return NativeAdTemplate(content)
}

@NativeAdTemplateDsl
class NativeAdTemplateBuilder internal constructor() {
    internal val parts = mutableListOf<NativeAdPart>()

    fun icon(sizeDp: Int = 40) {
        require(sizeDp > 0) { "sizeDp must be positive" }
        parts += NativeAdPart.Icon(sizeDp)
    }

    fun headline(maxLines: Int = 2) {
        require(maxLines > 0) { "maxLines must be positive" }
        parts += NativeAdPart.Headline(maxLines)
    }

    fun body(maxLines: Int = 3) {
        require(maxLines > 0) { "maxLines must be positive" }
        parts += NativeAdPart.Body(maxLines)
    }

    /** The star rating, which mostly app ads have. */
    fun rating() {
        parts += NativeAdPart.Rating
    }

    /**
     * The image or video, at least 120 x 120 dp (AdMob's minimum for video). It fills the width at
     * [NativeAdStyle.mediaHeightDp], or is 120 x 120 inside a [row].
     */
    fun media(widthDp: Int? = null, heightDp: Int? = null) {
        require(widthDp == null || widthDp >= MIN_MEDIA_DP) { "widthDp must be at least $MIN_MEDIA_DP" }
        require(heightDp == null || heightDp >= MIN_MEDIA_DP) { "heightDp must be at least $MIN_MEDIA_DP" }
        parts += NativeAdPart.Media(widthDp, heightDp)
    }

    fun button() {
        parts += NativeAdPart.Button
    }

    /** Parts side by side. Texts and columns share the width that is left. */
    fun row(block: NativeAdTemplateBuilder.() -> Unit) {
        val inside = NativeAdTemplateBuilder().apply(block).parts.map { part ->
            when {
                part.isText -> NativeAdPart.Column(listOf(part), centered = false)
                part is NativeAdPart.Media ->
                    NativeAdPart.Media(part.widthDp ?: MIN_MEDIA_DP, part.heightDp ?: MIN_MEDIA_DP)
                else -> part
            }
        }
        require(inside.isNotEmpty()) { "A row needs at least one part" }
        parts += NativeAdPart.Row(inside)
    }

    /** Parts below each other. */
    fun column(centered: Boolean = false, block: NativeAdTemplateBuilder.() -> Unit) {
        val inside = NativeAdTemplateBuilder().apply(block).parts.toList()
        require(inside.isNotEmpty()) { "A column needs at least one part" }
        parts += NativeAdPart.Column(inside, centered)
    }
}

internal const val MIN_MEDIA_DP = 120
