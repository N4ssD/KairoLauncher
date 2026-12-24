package com.n4ssd.kairolauncher.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.TextView
import com.n4ssd.kairolauncher.KairoActivity
import kotlin.math.roundToInt

/** One colour of Kairo's palette: its deep ground, its accent and its light. */
class Hue(val back: Int, val accent: Int, val shine: Int)

/**
 * Kairo's colours. They show on what's done with a finger: a control is neutral frosted glass at rest and takes its
 * colour as it's pressed or chosen.
 */
val CORAL = Hue(0xFF50362C.toInt(), 0xFFF7582A.toInt(), 0xFFFDA288.toInt())
val VIOLET = Hue(0xFF3E3B77.toInt(), 0xFF6853BA.toInt(), 0xFFACA0EB.toInt())
val JADE = Hue(0xFF244F45.toInt(), 0xFF00B17A.toInt(), 0xFF61BE95.toInt())
val STEEL = Hue(0xFF484952.toInt(), 0xFF7F8EE9.toInt(), 0xFF9798A1.toInt())
val TAUPE = Hue(0xFF52443B.toInt(), 0xFF8B7B70.toInt(), 0xFFBAAAA0.toInt())
val RED = Hue(0xFF562D35.toInt(), 0xFFE94450.toInt(), 0xFFFF9299.toInt())

/** A switch: green with a white thumb when on, grey with a grey thumb when off, the same in every theme. */
const val SWITCH_ON = 0xFF59AE7E.toInt()
const val SWITCH_ON_THUMB = 0xFFFFFFFF.toInt()
const val SWITCH_OFF = 0xFF484951.toInt()
const val SWITCH_OFF_THUMB = 0xFF9798A0.toInt()

/** The corner of a setting's own card, in dp. */
const val CARD_RADIUS = 24f

/** A card of frosted glass: the ink very faint, brighter at the top, with a hairline rim. */
fun KairoActivity.frost(radius: Float, ink: Int = m3.onSurface): GradientDrawable {
    // On the settings' pure black, a card is a near-black face with a blue-grey edge, the accent's a shade brighter.
    if (m3.night && (ink == m3.onSurface || ink == m3.primary))
        return GradientDrawable().apply {
            setColor(m3.raised)
            cornerRadius = radius
            setStroke(maxOf(1, dp.roundToInt()), if (ink == m3.primary) 0xFF252A45.toInt() else m3.outlineVariant)
        }
    val rgb = ink and 0xFFFFFF
    return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(rgb or (0x17 shl 24), rgb or (0x0D shl 24)))
        .apply {
            cornerRadius = radius
            setStroke(maxOf(1, (dp * 0.75f).roundToInt()), rgb or (0x1F shl 24))
        }
}

/** A settings page's card: on the ground the mark is sunk in, a glass that lets it through; else [frost]. */
fun KairoActivity.pageCard(radius: Float, ink: Int = m3.onSurface): GradientDrawable =
    if (ink != m3.onSurface && ink != m3.primary || !m3.sunk) frost(radius, ink)
    else if (m3.night) frost(radius, ink).apply { setColor(DARK_GLASS) }
    else dayGlass(radius)

/** What lets the dark ground through, and the light one. */
const val DARK_GLASS = 0x24242B4F
const val DAY_GLASS = 0x9EFFFFFF.toInt()

/** A card or a key on the light ground: a white glass in a hairline. */
fun KairoActivity.dayGlass(radius: Float): GradientDrawable =
    GradientDrawable().apply {
        setColor(DAY_GLASS)
        cornerRadius = radius
        setStroke(maxOf(1, (dp * 0.75f).roundToInt()), 0x1614161D)
    }

/**
 * A button's glass: neutral at rest, [hue]'s accent while pressed, fading out after. [inset] keeps the glass smaller than
 * what can be touched.
 */
fun KairoActivity.glassButton(
    hue: Hue,
    radius: Float = 20 * dp,
    insetX: Int = 0,
    insetY: Int = 0,
    rest: Drawable = frost(radius),
): Drawable {
    val lit =
        GradientDrawable().apply {
            cornerRadius = radius
            setColor(hue.accent)
            setStroke(maxOf(1, dp.roundToInt()), hue.shine and 0xFFFFFF or (0x99 shl 24).toInt())
        }
    val states =
        StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), lit)
            addState(intArrayOf(android.R.attr.state_focused), lit)
            addState(intArrayOf(), rest)
            setExitFadeDuration(320)
        }
    return if (insetX == 0 && insetY == 0) states else InsetDrawable(states, insetX, insetY, insetX, insetY)
}

/** Dresses [b] as a glass button that lights in [hue]: its text turns white with it. */
fun KairoActivity.dressButton(b: TextView, hue: Hue, ink: Int = m3.onSurface) {
    b.background = glassButton(hue)
    b.stateListAnimator = null
    b.setTextColor(
        ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_focused), intArrayOf()),
            intArrayOf(Color.WHITE, Color.WHITE, ink),
        ),
    )
}

/** What reads on a chosen face, in every theme. */
const val CHOSEN_INK = Color.WHITE

/** The chosen one of several (a chip, a tab, a row): solid violet with its light on the rim. */
fun KairoActivity.chosenFace(radius: Float): GradientDrawable =
    GradientDrawable().apply {
        cornerRadius = radius
        setColor(VIOLET.accent)
        setStroke(maxOf(1, dp.roundToInt()), VIOLET.shine and 0xFFFFFF or (0x80 shl 24).toInt())
    }

/** The chosen one of several cards that carry a drawing: a violet veil, so the drawing still reads, in a violet rim. */
fun KairoActivity.chosenCard(radius: Float): GradientDrawable =
    GradientDrawable().apply {
        cornerRadius = radius
        setColor(VIOLET.accent and 0xFFFFFF or (0x4D shl 24))
        setStroke((2 * dp).roundToInt(), VIOLET.shine)
    }
