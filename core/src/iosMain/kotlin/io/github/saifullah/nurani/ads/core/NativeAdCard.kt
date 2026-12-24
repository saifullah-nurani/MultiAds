@file:OptIn(ExperimentalForeignApi::class)

package io.github.saifullah.nurani.ads.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.isSpecified
import kotlin.math.roundToInt
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPoint
import platform.CoreGraphics.CGRectContainsPoint
import platform.CoreGraphics.CGRectZero
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.dataTaskWithURL
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.NSLineBreakByTruncatingTail
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeCustom
import platform.UIKit.UIColor
import platform.UIKit.UIControlStateNormal
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.UIFont
import platform.UIKit.UIImage
import platform.UIKit.UIImageView
import platform.UIKit.UILabel
import platform.UIKit.UILayoutConstraintAxis
import platform.UIKit.UILayoutConstraintAxisHorizontal
import platform.UIKit.UILayoutConstraintAxisVertical
import platform.UIKit.UILayoutPriorityFittingSizeLevel
import platform.UIKit.UILayoutPriorityRequired
import platform.UIKit.UIStackView
import platform.UIKit.UIStackViewAlignmentCenter
import platform.UIKit.UIStackViewAlignmentFill
import platform.UIKit.UIStackViewAlignmentLeading
import platform.UIKit.UIUserInterfaceLayoutDirection
import platform.UIKit.UIView
import platform.UIKit.UIViewContentMode
import platform.UIKit.contentEdgeInsets
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * The card every network fills. [root] is the SDK's own ad view, or a plain one. The ad label and
 * the network's ad-choices icons share a row of their own, so they never cover the content.
 */
class NativeAdCard(val root: UIView, style: NativeAdStyle) {
    private val badge = UIView(frame = CGRectZero.readValue())
    private val badgeText = label().apply { font = UIFont.boldSystemFontOfSize(10.0) }

    val isRtl: Boolean =
        UIView.userInterfaceLayoutDirectionForSemanticContentAttribute(root.semanticContentAttribute) ==
            UIUserInterfaceLayoutDirection.UIUserInterfaceLayoutDirectionRightToLeft

    val advertiser: UILabel = label().apply { font = UIFont.systemFontOfSize(12.0) }

    // Parts the template leaves out stay null, so the SDKs never track a view nobody can see.
    var body: UILabel? = null
        private set
    var rating: UILabel? = null
        private set
    var icon: UIImageView? = null
        private set
    var media: UIView? = null
        private set
    lateinit var headline: UILabel
        private set
    lateinit var button: UIButton
        private set
    val choices: UIStackView = stack(UILayoutConstraintAxisHorizontal, spacing = 4.0)

    // Collected while the template is built, and switched on once everything has a common parent.
    private val limits = mutableListOf<NSLayoutConstraint>()
    private val content = build(style.template.content, style, isInRow = false, centered = false)

    /** What a tap may open. Empty space on the card does nothing, as the networks require. */
    val clickable: List<UIView> get() = listOfNotNull(button, headline, body, icon).filterNot { it.hidden }

    /** True when [point], in the root's coordinates, is on something visible and not on empty space. */
    fun hasContentAt(point: CValue<CGPoint>): Boolean =
        (clickable + listOfNotNull(advertiser, rating, media, choices)).any {
            !it.hidden && CGRectContainsPoint(it.convertRect(it.bounds, toView = root), point)
        }

    init {
        listOfNotNull(headline, body, icon).forEach { it.userInteractionEnabled = true }
        val badgeFirst = style.badgePosition.isStart
        badge.layer.cornerRadius = 4.0
        badgeText.translatesAutoresizingMaskIntoConstraints = false
        badge.addSubview(badgeText)
        // Texts are as wide as their words, so there is no invisible area next to them to tap.
        val advertiserSpace = UIView(frame = CGRectZero.readValue())
        advertiser.translatesAutoresizingMaskIntoConstraints = false
        advertiserSpace.addSubview(advertiser)

        val labels = stack(UILayoutConstraintAxisHorizontal, spacing = 8.0)
        listOf(if (badgeFirst) badge else choices, advertiserSpace, if (badgeFirst) choices else badge)
            .forEach(labels::addArrangedSubview)
        val rows = stack(UILayoutConstraintAxisVertical, spacing = 8.0)
        (if (style.badgePosition.isTop) listOf(labels, content.view) else listOf(content.view, labels))
            .forEach(rows::addArrangedSubview)
        rows.translatesAutoresizingMaskIntoConstraints = false
        root.addSubview(rows)

        keepWidth(badgeText)
        val padding = style.paddingDp.toDouble()
        // Compose sizes the root a moment later; until then these two may not fit.
        limits += rows.trailingAnchor.constraintEqualToAnchor(root.trailingAnchor, constant = -padding).weak()
        limits += rows.bottomAnchor.constraintEqualToAnchor(root.bottomAnchor, constant = -padding).weak()
        limits += choices.widthAnchor.constraintEqualToConstant(0.0).apply { priority = 50f }
        limits += listOf(
            rows.topAnchor.constraintEqualToAnchor(root.topAnchor, constant = padding),
            rows.leadingAnchor.constraintEqualToAnchor(root.leadingAnchor, constant = padding),
            labels.heightAnchor.constraintGreaterThanOrEqualToConstant(20.0),
            advertiser.topAnchor.constraintEqualToAnchor(advertiserSpace.topAnchor),
            advertiser.bottomAnchor.constraintEqualToAnchor(advertiserSpace.bottomAnchor),
            advertiser.widthAnchor.constraintLessThanOrEqualToAnchor(advertiserSpace.widthAnchor),
            if (badgeFirst) advertiser.leadingAnchor.constraintEqualToAnchor(advertiserSpace.leadingAnchor)
            else advertiser.trailingAnchor.constraintEqualToAnchor(advertiserSpace.trailingAnchor),
            badge.heightAnchor.constraintEqualToConstant(16.0),
            badgeText.centerYAnchor.constraintEqualToAnchor(badge.centerYAnchor),
            badgeText.leadingAnchor.constraintEqualToAnchor(badge.leadingAnchor, constant = 6.0),
            badgeText.trailingAnchor.constraintEqualToAnchor(badge.trailingAnchor, constant = -6.0),
        )
        NSLayoutConstraint.activateConstraints(limits)
        paint(style)
        arrange()
    }

    /** A part of the template with the view that shows it. */
    private class Placed(val part: NativeAdPart, val view: UIView, val children: List<Placed> = emptyList())

    private fun build(part: NativeAdPart, style: NativeAdStyle, isInRow: Boolean, centered: Boolean): Placed =
        when (part) {
            is NativeAdPart.Headline -> Placed(part, label(part.maxLines, centered).also { headline = it })
            is NativeAdPart.Body -> Placed(part, label(part.maxLines, centered).also { body = it })
            NativeAdPart.Rating ->
                Placed(part, label().apply { font = UIFont.systemFontOfSize(12.0) }.also { rating = it })
            is NativeAdPart.Icon -> {
                val image = UIImageView(frame = CGRectZero.readValue()).apply {
                    contentMode = UIViewContentMode.UIViewContentModeScaleAspectFit
                    layer.cornerRadius = part.sizeDp / 5.0
                    clipsToBounds = true
                }
                size(image, part.sizeDp, part.sizeDp)
                Placed(part, image.also { icon = it })
            }
            is NativeAdPart.Media -> {
                val space = UIView(frame = CGRectZero.readValue()).apply { hidden = true }
                size(space, part.widthDp, part.heightDp ?: style.mediaHeightDp)
                Placed(part, space.also { media = it })
            }
            NativeAdPart.Button -> Placed(part, actionButton(isInRow).also { button = it })
            is NativeAdPart.Row -> {
                val row = stack(UILayoutConstraintAxisHorizontal, NATIVE_AD_ROW_GAP_DP.toDouble())
                val children = part.parts.map { build(it, style, isInRow = true, centered = false) }
                children.forEach { row.addArrangedSubview(it.view) }
                val flexible = children.filter { it.part.fillsRow }.map { it.view }
                flexible.drop(1).forEach {
                    limits += it.widthAnchor.constraintEqualToAnchor(flexible.first().widthAnchor).weak()
                }
                // Without one the last part would be stretched to fill the row.
                if (flexible.isEmpty()) row.addArrangedSubview(UIView(frame = CGRectZero.readValue()))
                Placed(part, row, children)
            }
            is NativeAdPart.Column -> {
                val column = stack(UILayoutConstraintAxisVertical, spacing = 8.0)
                column.alignment = if (part.centered) UIStackViewAlignmentCenter else UIStackViewAlignmentLeading
                val children = part.parts.map { build(it, style, isInRow = false, centered = part.centered) }
                children.forEach {
                    column.addArrangedSubview(it.view)
                    if (it.part.fillsColumn) {
                        limits += it.view.widthAnchor.constraintEqualToAnchor(column.widthAnchor)
                    }
                }
                Placed(part, column, children)
            }
        }

    private fun size(view: UIView, width: Int?, height: Int) {
        if (width != null) limits += view.widthAnchor.constraintEqualToConstant(width.toDouble())
        limits += view.heightAnchor.constraintEqualToConstant(height.toDouble())
    }

    private fun NSLayoutConstraint.weak() = apply { priority = 999f }

    /** The spare width in a row belongs to the text, not to the label or the button beside it. */
    private fun keepWidth(view: UIView) {
        view.setContentHuggingPriority(UILayoutPriorityRequired, forAxis = UILayoutConstraintAxisHorizontal)
        view.setContentCompressionResistancePriority(998f, forAxis = UILayoutConstraintAxisHorizontal)
    }

    /** Puts the space between what is visible, so a missing part leaves no gap. */
    private fun arrange() {
        arrange(content)
    }

    private fun arrange(placed: Placed): Boolean {
        if (placed.children.isEmpty()) return !placed.view.hidden
        val isColumn = placed.part is NativeAdPart.Column
        var above: Placed? = null
        placed.children.forEach { child ->
            val isShown = arrange(child)
            // In a row an empty column still takes the spare width, which keeps the button at the end.
            val takesSpace = isShown || (!isColumn && child.part.fillsRow)
            if (child.children.isNotEmpty()) child.view.hidden = !takesSpace
            if (!takesSpace) return@forEach
            above?.takeIf { isColumn }?.let {
                val gap = nativeAdGapDp(it.part, child.part).toDouble()
                (placed.view as UIStackView).setCustomSpacing(gap, afterView = it.view)
            }
            above = child
        }
        return placed.children.any { !it.view.hidden }
    }

    fun paint(style: NativeAdStyle) {
        root.backgroundColor = style.backgroundColor.toUIColor()
        root.layer.cornerRadius = style.cornerRadiusDp.toDouble()
        root.layer.borderWidth = if (style.borderColor.isSpecified) 1.0 else 0.0
        if (style.borderColor.isSpecified) root.layer.borderColor = style.borderColor.toUIColor().CGColor
        headline.textColor = style.headlineColor.toUIColor()
        headline.font = UIFont.boldSystemFontOfSize(style.headlineSizeSp.toDouble())
        body?.font = UIFont.systemFontOfSize(style.bodySizeSp.toDouble())
        listOfNotNull(body, advertiser, rating).forEach { it.textColor = style.bodyColor.toUIColor() }
        button.setTitleColor(style.callToActionTextColor.toUIColor(), forState = UIControlStateNormal)
        button.backgroundColor = style.callToActionBackgroundColor.toUIColor()
        button.layer.cornerRadius = style.callToActionCornerRadiusDp.toDouble()
        badgeText.text = style.badgeText
        badgeText.textColor = style.badgeTextColor.toUIColor()
        badge.backgroundColor = style.badgeBackgroundColor.toUIColor()
    }

    /** Sets the ad's texts. What the network left out takes no space. */
    fun fill(headline: String?, body: String?, button: String?, advertiser: String? = null, rating: Double? = null) {
        this.headline.show(headline)
        this.body?.show(body)
        this.rating?.show(rating?.takeIf { it > 0 }?.let { "★ ${(it * 10).roundToInt() / 10.0}" })
        this.button.setTitle(button, forState = UIControlStateNormal)
        this.button.hidden = button.isNullOrBlank()
        this.advertiser.show(advertiser)
        arrange()
    }

    fun showIcon(image: UIImage?) {
        icon?.image = image
        icon?.hidden = image == null
        arrange()
    }

    /** For networks that hand over a finished icon view. */
    fun showIconView(view: UIView?) {
        val icon = icon ?: return
        icon.hidden = view == null
        if (view != null) icon.addFilling(view)
        arrange()
    }

    /** For networks that only give the icon's address. */
    fun loadIcon(url: String?) {
        val icon = icon ?: return
        val address = url?.takeIf { it.isNotBlank() }?.let { NSURL.URLWithString(it) }
        icon.hidden = address == null
        arrange()
        if (address == null) return
        NSURLSession.sharedSession.dataTaskWithURL(address) { data, _, _ ->
            val image = data?.let { UIImage.imageWithData(it) }
            dispatch_async(dispatch_get_main_queue()) { showIcon(image) }
        }.resume()
    }

    fun showMedia(view: UIView?) {
        if (view != null) media?.addFilling(view)
        openMedia(view != null)
    }

    /** For MAX, which puts its own view into [media]. */
    fun openMedia(hasMedia: Boolean) {
        media?.hidden = !hasMedia
        arrange()
    }

    fun addChoices(view: UIView?, width: Double = 20.0, height: Double = 20.0) {
        if (view == null) return
        view.translatesAutoresizingMaskIntoConstraints = false
        choices.addArrangedSubview(view)
        view.widthAnchor.constraintEqualToConstant(width).active = true
        view.heightAnchor.constraintEqualToConstant(height).active = true
    }

    /** The height, in points, the card needs at [width]. */
    fun heightFor(width: Double): Double = root.systemLayoutSizeFittingSize(
        targetSize = CGSizeMake(width, 0.0),
        withHorizontalFittingPriority = UILayoutPriorityRequired,
        verticalFittingPriority = UILayoutPriorityFittingSizeLevel,
    ).useContents { height }

    private fun actionButton(isInRow: Boolean) = UIButton.buttonWithType(UIButtonTypeCustom).apply {
        titleLabel?.font = UIFont.boldSystemFontOfSize(14.0)
        titleLabel?.lineBreakMode = NSLineBreakByTruncatingTail
        contentEdgeInsets = UIEdgeInsetsMake(8.0, 14.0, 8.0, 14.0)
        limits += heightAnchor.constraintEqualToConstant(40.0)
        if (isInRow) {
            limits += widthAnchor.constraintLessThanOrEqualToConstant(120.0).weak()
            keepWidth(this)
        }
    }

    private fun label(lines: Int = 1, centered: Boolean = false) = UILabel(frame = CGRectZero.readValue()).apply {
        numberOfLines = lines.toLong()
        if (centered) textAlignment = NSTextAlignmentCenter
    }

    private fun stack(axis: UILayoutConstraintAxis, spacing: Double) =
        UIStackView(frame = CGRectZero.readValue()).apply {
            this.axis = axis
            this.spacing = spacing
            alignment = if (axis == UILayoutConstraintAxisVertical) UIStackViewAlignmentFill else UIStackViewAlignmentCenter
        }

    private fun UILabel.show(value: String?) {
        text = value
        hidden = value.isNullOrBlank()
    }
}

/** Adds [child] so that it always covers this view. */
fun UIView.addFilling(child: UIView) {
    child.translatesAutoresizingMaskIntoConstraints = false
    addSubview(child)
    NSLayoutConstraint.activateConstraints(
        listOf(
            child.topAnchor.constraintEqualToAnchor(topAnchor),
            child.bottomAnchor.constraintEqualToAnchor(bottomAnchor),
            child.leadingAnchor.constraintEqualToAnchor(leadingAnchor),
            child.trailingAnchor.constraintEqualToAnchor(trailingAnchor),
        ),
    )
}

private fun Color.toUIColor(): UIColor = with(convert(ColorSpaces.Srgb)) {
    UIColor(red = red.toDouble(), green = green.toDouble(), blue = blue.toDouble(), alpha = alpha.toDouble())
}
