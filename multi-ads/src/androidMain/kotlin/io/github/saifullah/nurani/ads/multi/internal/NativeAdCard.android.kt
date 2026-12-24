package io.github.saifullah.nurani.ads.multi.internal

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.toArgb
import io.github.saifullah.nurani.ads.core.NATIVE_AD_ROW_GAP_DP
import io.github.saifullah.nurani.ads.core.NativeAdPart
import io.github.saifullah.nurani.ads.core.NativeAdStyle
import io.github.saifullah.nurani.ads.core.fillsColumn
import io.github.saifullah.nurani.ads.core.fillsRow
import io.github.saifullah.nurani.ads.core.nativeAdGapDp
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.roundToInt

internal const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
internal const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/**
 * The card every network fills. The ad label and the network's ad-choices icons share a row of
 * their own, so they never cover the content.
 */
internal class NativeAdCard(private val context: Context, style: NativeAdStyle) {
    private val density = context.resources.displayMetrics.density
    private val badge = text(bold = true).apply {
        textSize = 10f
        setPadding(px(5), px(1), px(5), px(1))
    }
    val advertiser = text().apply { textSize = 12f }

    // Parts the template leaves out stay null, so the SDKs never track a view nobody can see.
    var body: TextView? = null
        private set
    var rating: TextView? = null
        private set
    var icon: ImageView? = null
        private set
    var media: FrameLayout? = null
        private set
    lateinit var headline: TextView
        private set
    lateinit var button: Button // MAX only accepts a Button here, so every network gets one.
        private set
    val choices = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }

    private val content = build(style.template.content, style, isInRow = false, centered = false)

    // AdMob opens the ad for a tap anywhere inside its view, empty space included, though Google's
    // rules forbid that. So the card keeps every tap that no text, image or button has taken.
    @SuppressLint("ClickableViewAccessibility")
    val view = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(style.paddingDp), px(style.paddingDp), px(style.paddingDp), px(style.paddingDp))
        setOnTouchListener { _, _ -> true }
    }

    /** What a tap may open. Empty space on the card does nothing, as the networks require. */
    val clickable: List<View>
        get() = listOfNotNull(button, headline, body, icon).filter { it.visibility == View.VISIBLE }

    init {
        val badgeFirst = style.badgePosition.isStart
        // Texts are as wide as their words, so there is no invisible area next to them to tap.
        val advertiserSpace = FrameLayout(context).apply {
            val side = if (badgeFirst) Gravity.START else Gravity.END
            addView(advertiser, FrameLayout.LayoutParams(WRAP, WRAP, side))
        }
        val labels = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(20)
            add(if (badgeFirst) badge else choices, WRAP)
            add(advertiserSpace, width = 0, weight = 1f, start = 8, end = 8)
            add(if (badgeFirst) choices else badge, WRAP)
        }
        val rows = listOf(labels, content.view)
        (if (style.badgePosition.isTop) rows else rows.asReversed()).forEachIndexed { index, row ->
            view.add(row, MATCH, top = if (index == 0) 0 else 8)
        }
        arrange()
    }

    /** A part of the template with the view that shows it. */
    private class Placed(val part: NativeAdPart, val view: View, val children: List<Placed> = emptyList())

    private fun build(part: NativeAdPart, style: NativeAdStyle, isInRow: Boolean, centered: Boolean): Placed =
        when (part) {
            is NativeAdPart.Headline -> Placed(part, text(part.maxLines, bold = true, centered).also { headline = it })
            is NativeAdPart.Body -> Placed(part, text(part.maxLines, centered = centered).also { body = it })
            NativeAdPart.Rating -> Placed(part, text().apply { textSize = 12f }.also { rating = it })
            is NativeAdPart.Icon -> Placed(part, roundedImage().also { icon = it })
            is NativeAdPart.Media ->
                Placed(part, FrameLayout(context).apply { visibility = View.GONE }.also { media = it })
            NativeAdPart.Button -> Placed(part, actionButton(isInRow).also { button = it })
            is NativeAdPart.Row -> {
                val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
                val children = part.parts.map { build(it, style, isInRow = true, centered = false) }
                children.forEach { child ->
                    val fills = child.part.fillsRow
                    row.add(child.view, if (fills) 0 else child.part.width(), child.part.height(style), if (fills) 1f else 0f)
                }
                Placed(part, row, children)
            }
            is NativeAdPart.Column -> {
                val column = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = if (part.centered) Gravity.CENTER_HORIZONTAL else Gravity.START
                }
                val children = part.parts.map { build(it, style, isInRow = false, centered = part.centered) }
                children.forEach { child ->
                    column.add(child.view, if (child.part.fillsColumn) MATCH else child.part.width(), child.part.height(style))
                }
                Placed(part, column, children)
            }
        }

    private fun NativeAdPart.width(): Int = when (this) {
        is NativeAdPart.Icon -> sizeDp
        is NativeAdPart.Media -> widthDp ?: MATCH
        else -> WRAP
    }

    private fun NativeAdPart.height(style: NativeAdStyle): Int = when (this) {
        is NativeAdPart.Icon -> sizeDp
        is NativeAdPart.Media -> heightDp ?: style.mediaHeightDp
        else -> WRAP
    }

    /** Puts the space between what is visible, so a missing part leaves no gap. */
    private fun arrange() {
        arrange(content)
    }

    private fun arrange(placed: Placed): Boolean {
        if (placed.children.isEmpty()) return placed.view.visibility == View.VISIBLE
        val isColumn = placed.part is NativeAdPart.Column
        var before: NativeAdPart? = null
        placed.children.forEach { child ->
            val isShown = arrange(child)
            // In a row an empty column still takes the spare width, which keeps the button at the end.
            val takesSpace = isShown || (!isColumn && child.part.fillsRow)
            if (child.children.isNotEmpty()) child.view.visibility = if (takesSpace) View.VISIBLE else View.GONE
            if (!takesSpace) return@forEach
            val params = child.view.layoutParams as LinearLayout.LayoutParams
            val previous = before
            if (isColumn) {
                params.topMargin = if (previous == null) 0 else px(nativeAdGapDp(previous, child.part))
            } else {
                params.marginStart = if (previous == null) 0 else px(NATIVE_AD_ROW_GAP_DP)
            }
            child.view.layoutParams = params
            before = child.part
        }
        return placed.children.any { it.view.visibility == View.VISIBLE }
    }

    fun paint(style: NativeAdStyle) {
        view.background = rounded(style.backgroundColor, style.cornerRadiusDp).apply {
            if (style.borderColor.isSpecified) setStroke(px(1), style.borderColor.toArgb())
        }
        headline.setTextColor(style.headlineColor.toArgb())
        headline.textSize = style.headlineSizeSp.toFloat()
        body?.textSize = style.bodySizeSp.toFloat()
        listOfNotNull(body, advertiser, rating).forEach { it.setTextColor(style.bodyColor.toArgb()) }
        button.setTextColor(style.callToActionTextColor.toArgb())
        button.background = rounded(style.callToActionBackgroundColor, style.callToActionCornerRadiusDp)
        badge.text = style.badgeText
        badge.setTextColor(style.badgeTextColor.toArgb())
        badge.background = rounded(style.badgeBackgroundColor, 4)
    }

    /** Sets the ad's texts. What the network left out takes no space. */
    fun fill(headline: String?, body: String?, button: String?, advertiser: String? = null, rating: Double? = null) {
        this.headline.show(headline)
        this.body?.show(body)
        this.button.show(button)
        this.rating?.show(rating?.takeIf { it > 0 }?.let { "★ %.1f".format(it) })
        this.advertiser.show(advertiser)
        arrange()
    }

    fun showIcon(drawable: Drawable?) {
        icon?.setImageDrawable(drawable)
        icon?.visibility = if (drawable == null) View.GONE else View.VISIBLE
        arrange()
    }

    /** For networks that only give the icon's address. */
    fun loadIcon(url: String?) {
        val icon = icon ?: return
        icon.visibility = if (url.isNullOrEmpty()) View.GONE else View.VISIBLE
        arrange()
        if (url.isNullOrEmpty()) return
        thread(isDaemon = true, name = "ad-icon") {
            val bitmap = runCatching {
                val connection = URL(url).openConnection().apply {
                    connectTimeout = 8_000
                    readTimeout = 8_000
                }
                connection.getInputStream().use(BitmapFactory::decodeStream)
            }.getOrNull()
            postToMainThread {
                if (bitmap == null) showIcon(null) else icon.setImageBitmap(bitmap)
            }
        }
    }

    fun showMedia(view: View?) {
        val media = media ?: return
        media.removeAllViews()
        if (view != null) media.addView(view.detached(), FrameLayout.LayoutParams(MATCH, MATCH))
        openMedia(view != null)
    }

    /** For MAX, which puts its own view into [media]. */
    fun openMedia(hasMedia: Boolean) {
        media?.visibility = if (hasMedia) View.VISIBLE else View.GONE
        arrange()
    }

    fun addChoices(view: View?, sizeDp: Int = WRAP) {
        if (view != null) choices.add(view.detached(), sizeDp, sizeDp, start = if (choices.childCount == 0) 0 else 4)
    }

    private fun roundedImage() = ImageView(context).apply {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) =
                outline.setRoundRect(0, 0, view.width, view.height, view.width / 5f)
        }
    }

    private fun actionButton(isInRow: Boolean) = Button(context).apply {
        isAllCaps = false
        stateListAnimator = null
        textSize = 14f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        minWidth = 0
        minimumWidth = 0
        minHeight = px(40)
        minimumHeight = px(40)
        setPadding(px(14), px(8), px(14), px(8))
        if (isInRow) maxWidth = px(120)
    }

    private fun text(lines: Int = 1, bold: Boolean = false, centered: Boolean = false) = TextView(context).apply {
        maxLines = lines
        ellipsize = TextUtils.TruncateAt.END
        if (centered) gravity = Gravity.CENTER_HORIZONTAL
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun TextView.show(value: String?) {
        text = value
        visibility = if (value.isNullOrBlank()) View.GONE else View.VISIBLE
    }

    private fun rounded(color: Color, radiusDp: Int) = GradientDrawable().apply {
        setColor(color.toArgb())
        cornerRadius = px(radiusDp).toFloat()
    }

    private fun LinearLayout.add(
        child: View,
        width: Int,
        height: Int = WRAP,
        weight: Float = 0f,
        start: Int = 0,
        end: Int = 0,
        top: Int = 0,
    ) = addView(child, LinearLayout.LayoutParams(px(width), px(height), weight).apply {
        marginStart = px(start)
        marginEnd = px(end)
        topMargin = px(top)
    })

    /** dp to pixels; leaves [MATCH] and [WRAP] as they are. */
    private fun px(dp: Int): Int = if (dp < 0) dp else (dp * density).roundToInt()
}

/** The view, taken out of the parent it was last shown in. */
internal fun View.detached(): View = apply { (parent as? ViewGroup)?.removeView(this) }
