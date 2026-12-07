package com.unciv.ui.components.input.controller

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.unciv.UncivGame
import com.unciv.ui.components.fonts.Fonts
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.components.input.ActorAttachments
import com.unciv.ui.components.input.KeyCharAndCode
import com.unciv.ui.components.input.KeyboardBinding
import com.unciv.ui.components.input.KeyboardBindings
import com.unciv.ui.popups.activePopup
import com.unciv.ui.screens.cityscreen.CityScreen
import com.unciv.ui.screens.cityscreen.CityScreenCityPickerTable
import com.unciv.ui.screens.civilopediascreen.CivilopediaScreen
import com.unciv.ui.screens.worldscreen.WorldScreen

/**
 *  On-screen button prompts (DESIGN.md section 7): small glyphs beside the widgets the pad's buttons press, drawn by
 *  [ControllerOverlay] on top of the stage; no widget is modified.
 *
 *  - World screen (map or HUD): Start on Next Turn's corner (with "hold" when it would end the turn), View on the menu button,
 *    Y above the unit action bar and LB / RB over the unit panel's idle-unit arrows (both in Map mode only).
 *  - City screen: Y on the city center's hex (to the map cursor on its tiles); there, A on the hovered hex.
 *  - Focus mode: A on the focused widget, Start on the context's main button ([FocusNavigator.primaryButton]), and in
 *    popups and screens B on the button bound to Back and LB / RB at the ends of the tab bar (a [TabbedPager]'s
 *    header, the Civilopedia's categories, the City screen's city picker).
 *
 *  Shown only while the pad is the device in use ([ControllerInput.isPadInUse]: real touch or mouse input hides them
 *  until the next pad press) and [ControllerSettings.showPrompts] is on. The glyphs are PNGs in
 *  `android/assets/ControllerPrompts/` loaded as plain textures, so no image atlas changes.
 */
object ButtonPrompts {
    /** [onRing]: anchored to the focus ring's bounds (clipped to scroll panes) rather than the actor's. */
    private class Prompt(val button: PadButton, val actor: Actor, val side: PromptSide, val hold: Boolean = false,
                         val onRing: Boolean = false)

    private val prompts = ArrayList<Prompt>()
    private val anchor = Rectangle()
    private val glyphRect = Rectangle()
    private val textures = HashMap<PadButton, Texture?>()
    private var holdLabel: Label? = null

    /** Searches of the widget tree (Back button, tab bar...) are redone this often, not every frame. */
    private const val REFRESH_SECONDS = 0.2f
    private var sinceRefresh = REFRESH_SECONDS
    private var refreshedFor: Any? = null
    private var backButton: Actor? = null
    private var tabBar: Actor? = null
    private var menuButton: Actor? = null
    private var prevUnitButton: Actor? = null
    private var nextUnitButton: Actor? = null
    private var cityCenter: Actor? = null

    private val holdColor = Color(1f, 1f, 1f, 0.95f)
    private val holdBackground = Color(0f, 0f, 0f, 0.55f)

    /** True if prompts should be drawn on [stage] now. */
    fun isShown(stage: Stage): Boolean {
        if (!ControllerInput.isStarted || !ControllerInput.isPadInUse) return false
        if (!UncivGame.Current.settings.controller.showPrompts) return false
        if (ControllerInput.mode == ControllerMode.Pointer) return false
        return UncivGame.Current.screen?.stage === stage
    }

    /** Draws the prompts for [stage]; the batch is already begun with the stage's projection. */
    fun draw(stage: Stage, batch: Batch) {
        collect(stage)
        if (prompts.isEmpty()) return
        val height = PromptLayout.glyphHeight(stage.width, stage.height)
        for (prompt in prompts) {
            val texture = texture(prompt.button)
                ?: continue
            if (prompt.actor.stage !== stage || !FocusCandidates.isShown(prompt.actor)) continue
            if (!prompt.onRing) FocusCandidates.stageBounds(prompt.actor, anchor)
            else if (ControllerInput.focus.ringBounds(anchor) == null) continue
            val glyphHeight = if (prompt.side == PromptSide.Corner) height * CORNER_SCALE else height
            val width = glyphHeight * texture.width / texture.height
            PromptLayout.place(anchor, prompt.side, width, glyphHeight, stage.width, stage.height, glyphRect)
            batch.color = Color.WHITE
            batch.draw(texture, glyphRect.x, glyphRect.y, glyphRect.width, glyphRect.height)
            if (prompt.hold) drawHold(batch, glyphRect, anchor)
        }
        batch.color = Color.WHITE
    }

    /** "hold" beside the Start glyph on Next Turn, on the side away from the button. */
    private fun drawHold(batch: Batch, glyph: Rectangle, button: Rectangle) {
        val label = getHoldLabel()
        label.setFontScale(glyph.height / Fonts.ORIGINAL_FONT_SIZE * HOLD_TEXT_SCALE)
        label.pack()
        val leftOfGlyph = glyph.x < button.x
        val x = if (leftOfGlyph) glyph.x - PromptLayout.GAP - label.width else glyph.x + glyph.width + PromptLayout.GAP
        label.setPosition(x, glyph.y + (glyph.height - label.height) / 2)
        val dot = ImageGetter.getWhiteDotDrawable()
        batch.color = holdBackground
        dot.draw(batch, label.x - HOLD_PAD, label.y, label.width + 2 * HOLD_PAD, label.height)
        batch.color = Color.WHITE
        label.color = holdColor
        label.draw(batch, 1f)
    }

    private fun getHoldLabel(): Label {
        val existing = holdLabel
        if (existing != null) return existing
        val label = Label("hold", Label.LabelStyle(Fonts.font, Color.WHITE))
        holdLabel = label
        return label
    }

    private fun collect(stage: Stage) {
        prompts.clear()
        val screen = UncivGame.Current.screen
            ?: return
        val focus = ControllerInput.focus
        val context = focus.hintContext
        sinceRefresh += Gdx.graphics.deltaTime
        if (sinceRefresh >= REFRESH_SECONDS || refreshedFor !== (context ?: screen)) refresh(screen, focus)

        if (screen is WorldScreen && screen.activePopup == null) {
            collectWorldScreen(screen)
            if (ControllerInput.mode == ControllerMode.Focus) addFocused(focus)
            return
        }
        if (screen is CityScreen && screen.activePopup == null && ControllerInput.mode == ControllerMode.Map) {
            val cursor = ControllerInput.cityCursor
            val hovered = cursor.hovered
            if (cursor.isVisible && hovered != null) prompts.add(Prompt(PadButton.A, hovered, PromptSide.Corner))
            return
        }
        if (ControllerInput.mode != ControllerMode.Focus || focus.container?.stage !== stage) return
        addFocused(focus)
        val center = cityCenter
        if (center != null && context is CityScreen) prompts.add(Prompt(PadButton.Y, center, PromptSide.Corner))
        val primary = focus.primaryButton()
        if (primary != null) prompts.add(Prompt(PadButton.Start, primary, PromptSide.Left))
        val back = backButton
        if (back != null && back !== primary) {
            val side = if (PromptLayout.isIconShaped(back.width, back.height)) PromptSide.Above else PromptSide.Left
            prompts.add(Prompt(PadButton.B, back, side))
        }
        val bar = tabBar
        if (bar is CityScreenCityPickerTable) {
            prompts.add(Prompt(PadButton.LB, bar, PromptSide.Left))
            prompts.add(Prompt(PadButton.RB, bar, PromptSide.Right))
        } else if (bar != null) {
            prompts.add(Prompt(PadButton.LB, bar, PromptSide.BelowStart))
            prompts.add(Prompt(PadButton.RB, bar, PromptSide.BelowEnd))
        }
    }

    private fun addFocused(focus: FocusNavigator) {
        if (!focus.isRingVisible) return
        val focused = focus.focused
            ?: return
        if (focused === focus.primaryButton()) return // Start's glyph says it, and A does the same
        prompts.add(Prompt(PadButton.A, focused, PromptSide.Corner, onRing = true))
    }

    private fun collectWorldScreen(screen: WorldScreen) {
        val nextTurn = screen.nextTurnButton
        if (nextTurn.isVisible) prompts.add(Prompt(PadButton.Start, nextTurn, PromptSide.CornerStart, hold = nextTurn.isNextTurnAction()))
        val menu = menuButton
        if (menu != null) prompts.add(Prompt(PadButton.View, menu, PromptSide.Above))
        if (ControllerInput.mode != ControllerMode.Map) return
        val actions = screen.unitActionsTable
        if (actions.isVisible && actions.hasChildren()) prompts.add(Prompt(PadButton.Y, actions, PromptSide.Above))
        val prev = prevUnitButton
        if (prev != null && FocusCandidates.isCandidate(prev)) prompts.add(Prompt(PadButton.LB, prev, PromptSide.Over))
        val next = nextUnitButton
        if (next != null && FocusCandidates.isCandidate(next)) prompts.add(Prompt(PadButton.RB, next, PromptSide.Over))
    }

    /** Redoes the widget-tree searches for the current screen or focus context. */
    private fun refresh(screen: Any, focus: FocusNavigator) {
        sinceRefresh = 0f
        val context = focus.hintContext
        refreshedFor = context ?: screen
        backButton = null
        tabBar = null
        menuButton = null
        prevUnitButton = null
        nextUnitButton = null
        cityCenter = null
        if (screen is WorldScreen && screen.activePopup == null) {
            menuButton = withKey(screen.topBar, KeyboardBindings[KeyboardBinding.Menu])
            prevUnitButton = withKey(screen.bottomUnitTable, KeyboardBindings[KeyboardBinding.PrevIdleButton])
            nextUnitButton = withKey(screen.bottomUnitTable, KeyboardBindings[KeyboardBinding.NextIdleButton])
            return
        }
        val root = focus.container
            ?: return
        backButton = backAmong(focus.candidates)
        tabBar = tabBarOf(context, focus.focused, root)
        if (context is CityScreen) cityCenter = CursorMap.of(context)?.groupOf(context.cityView.getCenterTile())
    }

    /** A visible candidate bound to Back or Escape (a popup's Close, a screen's back arrow), or null. */
    private fun backAmong(candidates: FocusCandidates): Actor? {
        for (index in candidates.actors.indices) {
            if (candidates.clips[index] != null) continue
            val actor = candidates.actors[index]
            val shortcuts = ActorAttachments.getOrNull(actor)?.keyShortcuts
                ?: continue
            if (KeyCharAndCode.BACK in shortcuts || KeyCharAndCode.ESC in shortcuts) return actor
        }
        return null
    }

    /** The widget whose ends LB / RB step through, for [context], or null. */
    private fun tabBarOf(context: Any?, focused: Actor?, root: Group): Actor? {
        if (context is CityScreen) {
            if (context.viewableCities.size < 2) return null
            for (child in context.stage.root.children)
                if (child is CityScreenCityPickerTable && child.isVisible) return child
            return null
        }
        if (context is CivilopediaScreen) return CivilopediaFocus.categoryBar(context)
        val pager = FocusHints.pagerAround(focused) ?: FocusHints.firstPager(root)
            ?: return null
        if (pager.pageCount() < 2) return null
        return pager.headerScroll
    }

    /** The first actor under [group] with [key] among its key shortcuts, or null. */
    private fun withKey(group: Group, key: KeyCharAndCode): Actor? {
        for (child in group.children) {
            val shortcuts = ActorAttachments.getOrNull(child)?.keyShortcuts
            if (shortcuts != null && key in shortcuts) return child
            if (child !is Group) continue
            val found = withKey(child, key)
            if (found != null) return found
        }
        return null
    }

    private fun texture(button: PadButton): Texture? {
        if (button in textures) return textures[button]
        val file = Gdx.files.internal("$GLYPH_FOLDER/${glyphName(button)}.png")
        if (!file.exists()) {
            textures[button] = null
            return null
        }
        // No mipmaps: the shoulder glyphs aren't a power of two wide, which GLES 2 can't mipmap
        val texture = Texture(file)
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        textures[button] = texture
        return texture
    }

    /** The glyph's file name (without .png) for [button]. The A/B swap setting will change A and B here. */
    fun glyphName(button: PadButton): String = when (button) {
        PadButton.DpadUp, PadButton.DpadDown, PadButton.DpadLeft, PadButton.DpadRight -> "Dpad"
        else -> button.name
    }

    private const val GLYPH_FOLDER = "ControllerPrompts/xbox"
    /** The focused widget's A glyph is smaller: it sits on the ring's corner, over neighbors. */
    private const val CORNER_SCALE = 0.85f
    private const val HOLD_TEXT_SCALE = 0.6f
    private const val HOLD_PAD = 4f
}
