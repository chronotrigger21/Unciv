package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.unciv.ui.components.input.ActivationTypes
import com.unciv.ui.components.input.activate
import com.unciv.models.translations.tr
import com.unciv.ui.components.widgets.TabbedPager
import com.unciv.ui.screens.cityscreen.CityScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaScreen
import com.unciv.ui.screens.diplomacyscreen.DiplomacyScreen
import com.unciv.ui.screens.mainmenuscreen.MainMenuScreen
import com.unciv.ui.screens.mapeditorscreen.MapEditorScreen
import com.unciv.ui.screens.modmanager.ModManagementScreen
import com.unciv.ui.screens.multiplayerscreens.MultiplayerScreen
import com.unciv.ui.screens.newgamescreen.NationPickerPopup
import com.unciv.ui.screens.newgamescreen.NewGameScreen
import com.unciv.ui.popups.options.OptionsPopup
import com.unciv.ui.screens.overviewscreen.EmpireOverviewScreen
import com.unciv.ui.screens.pickerscreens.PickerScreen
import com.unciv.ui.screens.pickerscreens.PolicyPickerScreen
import com.unciv.ui.screens.pickerscreens.PromotionButton
import com.unciv.ui.screens.pickerscreens.PromotionPickerScreen
import com.unciv.ui.screens.pickerscreens.ReligiousBeliefsPickerScreen
import com.unciv.ui.screens.pickerscreens.TechButton
import com.unciv.ui.screens.pickerscreens.TechPickerScreen
import com.unciv.ui.screens.savescreens.LoadGameScreen
import com.unciv.ui.screens.savescreens.LoadOrSaveScreen
import com.unciv.ui.screens.victoryscreen.VictoryScreen
import com.unciv.ui.screens.victoryscreen.VictoryScreenOurVictory
import com.unciv.ui.screens.civilopediascreen.CivilopediaSearchPopup
import com.badlogic.gdx.scenes.scene2d.ui.TextField
import com.unciv.ui.screens.worldscreen.WorldScreen

/**
 *  What geometry alone can't know about a screen or popup. See docs/controller/DESIGN.md, "Focus navigator".
 *  Every field is optional; a null (or false) field falls back to the next hint up the class hierarchy, then to the
 *  standard behavior.
 *
 *  @property pointerOnly The controller never focuses this screen: it stays in Pointer mode (e.g. the map editor).
 *  @property defaultFocus The actor to focus when the context opens with no remembered focus (null: the standard default).
 *  @property primary The button Start presses ("Pick" on picker screens); ignored while it's disabled or hidden.
 *  @property neighbor An explicit neighbor of `from` in a direction, for layouts where geometry guesses wrong (null:
 *    geometry decides; returning `from` itself means "stay").
 *  @property tabs LB / RB ([forward] false / true) for this context, if it isn't a [TabbedPager] (e.g. previous / next
 *    city). Returns the actor to focus next, or null to keep the focus (or let it be re-found if it's gone).
 *  @property readingPane The scroll pane the right stick and LT / RT scroll, wherever the focus is (the Civilopedia's
 *    article), instead of the pane around the focus.
 *  @property selectOnFocus Whether a d-pad move onto [actor] also activates it, so the selection follows the focus (the
 *    Civilopedia's entry list, as its keyboard Up / Down do).
 *  @property activated Called when A activates [actor] (the Civilopedia keeps the entry as a history step).
 *  @property walkInto Whether [actor], which would be a candidate, is walked into instead, so the candidates inside it are
 *    separate stops (the world screen's unit panel: its arrows, unit icon, name and promotions).
 *  @property refocus Where focus goes when the focused widget was removed (its list was rebuilt) and had its center at
 *    ([x], [y]) in stage coordinates; null: the candidate nearest that point.
 */
class FocusHint(
    val pointerOnly: Boolean? = null,
    val defaultFocus: ((context: Any, candidates: FocusCandidates) -> Actor?)? = null,
    val primary: ((context: Any) -> Actor?)? = null,
    val neighbor: ((context: Any, candidates: FocusCandidates, from: Actor, direction: NavAction) -> Actor?)? = null,
    val tabs: ((context: Any, forward: Boolean) -> Actor?)? = null,
    val readingPane: ((context: Any) -> ScrollPane?)? = null,
    val selectOnFocus: ((context: Any, actor: Actor) -> Boolean)? = null,
    val walkInto: ((context: Any, actor: Actor) -> Boolean)? = null,
    val activated: ((context: Any, actor: Actor) -> Unit)? = null,
    val refocus: ((context: Any, candidates: FocusCandidates, x: Float, y: Float) -> Actor?)? = null,
)

/**
 *  Hints keyed by class. [resolve] merges them field by field along the class hierarchy, most specific first, so a
 *  [PickerScreen] hint applies to every picker screen and a [TechPickerScreen] hint can override parts of it.
 *  Pure logic, unit-tested.
 */
class FocusHintTable(entries: List<Pair<Class<*>, FocusHint>>) {
    private val byClass = HashMap<Class<*>, FocusHint>()
    private val cache = HashMap<Class<*>, FocusHint>()

    init {
        for ((type, hint) in entries) byClass[type] = hint
    }

    fun resolve(type: Class<*>): FocusHint {
        val cached = cache[type]
        if (cached != null) return cached
        var pointerOnly: Boolean? = null
        var defaultFocus: ((Any, FocusCandidates) -> Actor?)? = null
        var primary: ((Any) -> Actor?)? = null
        var neighbor: ((Any, FocusCandidates, Actor, NavAction) -> Actor?)? = null
        var tabs: ((Any, Boolean) -> Actor?)? = null
        var readingPane: ((Any) -> ScrollPane?)? = null
        var selectOnFocus: ((Any, Actor) -> Boolean)? = null
        var walkInto: ((Any, Actor) -> Boolean)? = null
        var activated: ((Any, Actor) -> Unit)? = null
        var refocus: ((Any, FocusCandidates, Float, Float) -> Actor?)? = null
        var current: Class<*>? = type
        while (current != null) {
            val hint = byClass[current]
            if (hint != null) {
                if (pointerOnly == null) pointerOnly = hint.pointerOnly
                if (defaultFocus == null) defaultFocus = hint.defaultFocus
                if (primary == null) primary = hint.primary
                if (neighbor == null) neighbor = hint.neighbor
                if (tabs == null) tabs = hint.tabs
                if (readingPane == null) readingPane = hint.readingPane
                if (selectOnFocus == null) selectOnFocus = hint.selectOnFocus
                if (walkInto == null) walkInto = hint.walkInto
                if (activated == null) activated = hint.activated
                if (refocus == null) refocus = hint.refocus
            }
            current = current.superclass
        }
        val merged = FocusHint(pointerOnly, defaultFocus, primary, neighbor, tabs, readingPane, selectOnFocus, walkInto, activated, refocus)
        cache[type] = merged
        return merged
    }
}

/**
 *  The hints for Unciv's screens and popups. Add a hint only when a screen actually needs one; record why next to it.
 */
object FocusHints {
    private val table = FocusHintTable(listOf(
        // The world screen's HUD: the unit panel (bottom left) is one big tap target (it centers the map on the unit, as
        // LB / RB do), which hid its previous / next unit arrows, the unit icon (Civilopedia), its name (rename) and
        // promotions. Its parts are the stops instead. That also stops Left from the map entering on the panel's small
        // close (X) button, whose height the panel's middle no longer shadows.
        // The left edge is one column: Up from the unit panel reaches the diplomacy / policy / tech buttons above it, across
        // the map's edge, and Down from them comes back (HudFocus.leftColumn).
        WorldScreen::class.java to FocusHint(
            walkInto = { context, actor -> actor.parent === (context as WorldScreen).bottomUnitTable && actor !== context.bottomUnitTable.closeButton },
            neighbor = { context, candidates, from, direction -> HudFocus.leftColumn(context as WorldScreen, candidates, from, direction) },
        ),

        // Painting terrain is a pointer job, and its tabs are full of tiny brushes
        MapEditorScreen::class.java to FocusHint(pointerOnly = true),

        // Start presses the "Pick" button (rightSideButton) on every picker screen. Left / Right on the bottom bar (Close,
        // description, Pick) stay on it: with Pick disabled, Right from the description went up into the tech tree.
        PickerScreen::class.java to FocusHint(
            primary = { (it as PickerScreen).rightSideButton },
            neighbor = { context, candidates, from, direction -> alongBottomBar(context as PickerScreen, candidates, from, direction) },
        ),

        // The tree opens centered on the current (or first researchable) tech: focus the current research, else the
        // tech button at the center of the view. The standard default would be the Close button, the only Scene2D
        // Button on the screen. The view center alone picked a neighbor: the tree centers itself a frame later.
        TechPickerScreen::class.java to FocusHint(
            defaultFocus = { context, candidates ->
                val screen = context as TechPickerScreen
                currentTechButton(screen, candidates) ?: nearestToViewCenter(screen.scrollPane, candidates)
            },
            // The tree is a sparse grid: geometry let Down drift sideways through the columns and Right skip columns
            neighbor = { context, candidates, from, direction ->
                val screen = context as TechPickerScreen
                if (from is TechButton) gridNeighbor(candidates, from, direction, TechButton::class.java, screen.bottomTable)
                else alongBottomBar(screen, candidates, from, direction)
            },
        ),

        // The policy branches fill the scroll pane: start at the first one's header (top left), not on Close
        PolicyPickerScreen::class.java to FocusHint(
            defaultFocus = { context, candidates -> nearestToTopLeft((context as PolicyPickerScreen).scrollPane, candidates) },
        ),

        // Promotions: start on the first one the unit can take, not on "Choose name" (the first Scene2D Button). The
        // tree is a grid like the tech tree's, and geometry drifted between columns the same way.
        PromotionPickerScreen::class.java to FocusHint(
            defaultFocus = { _, candidates -> firstPickablePromotion(candidates) },
            neighbor = { context, candidates, from, direction ->
                val screen = context as PromotionPickerScreen
                if (from is PromotionButton) gridNeighbor(candidates, from, direction, PromotionButton::class.java, screen.bottomTable)
                else alongBottomBar(screen, candidates, from, direction)
            },
        ),

        // Founding / enhancing a religion: the chosen beliefs (left) and the beliefs to choose from (right) are two
        // scroll panes side by side. After picking a belief on the right, Left goes to the next empty slot ("Choose a
        // ... belief!"), not by geometry: the slot just filled is disabled while selected, and geometry fell through
        // to another slot or the bottom bar. Right from a slot goes to the first belief in the list (geometry picked the one
        // nearest in line, halfway down a long list).
        ReligiousBeliefsPickerScreen::class.java to FocusHint(
            neighbor = { context, candidates, from, direction ->
                alongBottomBar(context as PickerScreen, candidates, from, direction)
                    ?: toEmptyBeliefSlot(candidates, from, direction)
                    ?: toFirstBelief(candidates, from, direction)
            },
        ),

        // The City screen opens on the construction queue (top left), where the player usually starts, rather than on
        // Stats, the first Scene2D Button. LB / RB go to the previous / next city, like the arrows beside its name.
        // Up from the queue's top entry and Down from "Exit city" stay put rather than jump across the screen
        // (ControllerDecisions.CITY_EDGES_STAY).
        CityScreen::class.java to FocusHint(
            defaultFocus = { context, candidates -> nearestToTopLeft((context as CityScreen).stage.root, candidates) },
            neighbor = { context, candidates, from, direction -> cityEdge(context as CityScreen, candidates, from, direction) },
            tabs = { context, forward ->
                (context as CityScreen).page(if (forward) 1 else -1)
                null
            },
        ),

        // The Civilopedia: start on the selected entry, not the first category button. LB / RB step the categories (as
        // the keyboard's Left / Right do), the entry list's selection follows the focus (as Up / Down do), and the right
        // stick and LT / RT scroll the article wherever the focus is. The back button's history gets a step only when A
        // opens an entry, not for every entry the focus passes (see CivilopediaFocus.selectOnFocus); Back from an entry
        // only passed through drops it rather than leaving it as a forward step (CivilopediaFocus.commit).
        CivilopediaScreen::class.java to FocusHint(
            defaultFocus = { context, _ -> CivilopediaFocus.selectedEntry(context as CivilopediaScreen) },
            tabs = { context, forward -> CivilopediaFocus.stepCategory(context as CivilopediaScreen, forward) },
            readingPane = { context -> CivilopediaFocus.articlePane(context as CivilopediaScreen) },
            selectOnFocus = { context, actor -> CivilopediaFocus.selectOnFocus(context as CivilopediaScreen, actor) },
            activated = { context, actor -> CivilopediaFocus.commit(context as CivilopediaScreen, actor) },
            // The entry list is rebuilt by Back, the history menu and links, and the article by links: focus goes to the
            // entry now selected, or stays in the new article
            refocus = { context, candidates, x, y -> CivilopediaFocus.refocusAt(context as CivilopediaScreen, candidates, x, y) },
            neighbor = { context, candidates, from, direction ->
                CivilopediaFocus.neighbor(context as CivilopediaScreen, candidates, from, direction)
            },
        ),

        // Diplomacy: the civ list (left) and the selected civ's diplomacy or trade table (right) are the two sides of a
        // SplitPane, and the list runs the full height of the screen, so geometry crossed between them (Down in the trade
        // table went to a civ). Up / Down stay on their side; Right from the list goes into the right side; Left from the
        // right side's left edge goes back to the selected civ (SideNavigation). Start on the selected civ, if any.
        DiplomacyScreen::class.java to FocusHint(
            defaultFocus = { context, _ -> DiplomacyFocus.selectedCiv(context as DiplomacyScreen) },
            neighbor = { context, candidates, from, direction ->
                DiplomacyFocus.neighbor(context as DiplomacyScreen, candidates, from, direction)
            },
        ),

        // Load / Save: the save list (left) and the column of buttons beside it. Geometry sent Right from the top save to
        // the fourth button down (a wide centered button sticking out to the left), so the two sides follow
        // SideNavigation, as on the Diplomacy screen. Start is Load / Save (the PickerScreen hint), its bottom bar too.
        LoadOrSaveScreen::class.java to FocusHint(
            neighbor = { context, candidates, from, direction ->
                val screen = context as LoadOrSaveScreen
                alongBottomBar(screen, candidates, from, direction)
                    ?: SaveScreenFocus.neighbor(screen, candidates, from, direction)
            },
        ),
        // Loading: the selection follows the focus through the list, as the keyboard's Up / Down do, so Start loads the
        // save under the ring. Not when saving: there a selection replaces the name typed for the new save.
        // It opens on the first save, selected too (as the Multiplayer screen does), so Start loads it right away.
        LoadGameScreen::class.java to FocusHint(
            defaultFocus = { context, candidates ->
                val list = SaveScreenFocus.fileList(context as LoadOrSaveScreen)
                val first = if (list == null) null else nearestToTopLeft(list, candidates)
                first?.activate(ActivationTypes.Tap)
                first
            },
            selectOnFocus = { context, actor -> SaveScreenFocus.isSave(context as LoadOrSaveScreen, actor) },
        ),

        // Empire Overview: its categories are a TabbedPager. Down from the tab bar entered the Units page in the middle of
        // its grid, and Right from a wonder's icon jumped up to the tab bar; TabNavigation keeps the page and the tabs apart.
        // Both open on the page last used, so focus starts on that page's tab, not the first one.
        EmpireOverviewScreen::class.java to FocusHint(
            defaultFocus = { context, _ -> PagerFocus.activeTabUnder((context as EmpireOverviewScreen).stage.root) },
            neighbor = { context, candidates, from, direction ->
                PagerFocus.neighbor((context as EmpireOverviewScreen).stage.root, candidates, from, direction)
            },
        ),

        // Victory status: a TabbedPager like the Empire Overview's. It opened on Close (the first Scene2D Button), and Up
        // from the page's top went to the Replay tab instead of the open one. Its bottom bar is a picker screen's.
        // On the "Our status" page, Down stays in a victory's column and past its end reaches the bottom bar (it drifted into
        // the next column).
        VictoryScreen::class.java to FocusHint(
            defaultFocus = { context, _ -> PagerFocus.activeTabUnder((context as VictoryScreen).stage.root) },
            neighbor = { context, candidates, from, direction ->
                val screen = context as VictoryScreen
                alongBottomBar(screen, candidates, from, direction)
                    ?: downVictoryColumn(screen, candidates, from, direction)
                    ?: PagerFocus.neighbor(screen.stage.root, candidates, from, direction)
            },
        ),

        // Multiplayer: the game list, the selected game's buttons and the general buttons are columns side by side.
        // Geometry skipped the game's buttons (Right from a game went to "Add multiplayer game") and crossed columns at
        // their ends (Down from "Refresh list" to "Delete save"), so they follow ColumnNavigation, as on New Game. The
        // selection follows the focus through the list (selecting only shows the game's details and enables its
        // buttons), so Start joins the game under the ring, as on the Load screen. Start on the first game, if any, and
        // select it too: otherwise its buttons stayed disabled and Right skipped them.
        MultiplayerScreen::class.java to FocusHint(
            defaultFocus = { context, candidates ->
                val columns = ColumnsFocus.multiplayerColumns(context as MultiplayerScreen)
                val list = columns?.firstOrNull() as? Group
                val first = if (list == null) null else nearestToTopLeft(list, candidates)
                first?.activate(ActivationTypes.Tap)
                if (first != null) MultiplayerFocus.noteSelected(context, first)
                first
            },
            selectOnFocus = { context, actor ->
                MultiplayerFocus.noteSelected(context as MultiplayerScreen, actor)
                MultiplayerFocus.isGame(context, actor)
            },
            activated = { context, actor -> MultiplayerFocus.noteSelected(context as MultiplayerScreen, actor) },
            // Left from the game's buttons returns to the selected game, not the one nearest in height
            neighbor = { context, candidates, from, direction ->
                val screen = context as MultiplayerScreen
                val columns = ColumnsFocus.multiplayerColumns(screen)
                alongBottomBar(screen, candidates, from, direction)
                    ?: if (columns == null) null else MultiplayerFocus.neighbor(columns, candidates, from, direction)
                        ?: ColumnsFocus.neighbor(screen.stage.root, columns, candidates, from, direction)
            },
        ),

        // Mods: installed mods, downloadable mods and the selected mod's info are three scroll panes side by side, under
        // their sort headers. Geometry skipped the info pane (Right from a downloadable mod went to "Sort and Filter")
        // and Down from the "Current mods" header went to the next column, so they follow ColumnNavigation. Start on the
        // first installed mod, not "Download mod from URL" (the first Scene2D Button). A selects a mod, as a tap does
        // (a downloadable mod's info comes from the network, so the selection doesn't follow the focus). Start is
        // Download / Delete (the PickerScreen hint); deleting asks first, and that popup defaults to Cancel.
        ModManagementScreen::class.java to FocusHint(
            defaultFocus = { context, candidates ->
                val columns = ColumnsFocus.modColumns(context as ModManagementScreen)
                val installed = columns?.firstOrNull() as? Group
                if (installed == null) null else nearestToTopLeft(installed, candidates)
            },
            neighbor = { context, candidates, from, direction ->
                val screen = context as ModManagementScreen
                val columns = ColumnsFocus.modColumns(screen)
                alongBottomBar(screen, candidates, from, direction)
                    ?: if (columns == null) null else ColumnsFocus.neighbor(screen.stage.root, columns, candidates, from, direction)
            },
        ),

        // The Options popup: a TabbedPager like the Empire Overview's. Right from a checkbox jumped up to the tab bar. When it
        // reopens itself (a new UI scale reloads the screen), focus stays on the same setting (OptionsFocus).
        OptionsPopup::class.java to FocusHint(
            defaultFocus = { context, candidates ->
                OptionsFocus.reopened(context as OptionsPopup, candidates) ?: PagerFocus.activeTabUnder(context)
            },
            neighbor = { context, candidates, from, direction ->
                PagerFocus.neighbor(context as OptionsPopup, candidates, from, direction)
            },
        ),

        // The Civilopedia's search popup: start on the search text (A opens the keyboard; its Enter searches), not on
        // "Search!", which searched for nothing.
        CivilopediaSearchPopup::class.java to FocusHint(
            defaultFocus = { _, candidates -> candidates.actors.firstOrNull { it is TextField } },
        ),

        // The Main Menu: Left / Right stay among the menu buttons; geometry jumped from Resume to the "?" corner button.
        MainMenuScreen::class.java to FocusHint(
            neighbor = { context, candidates, from, direction ->
                MainMenuFocus.neighbor(context as MainMenuScreen, candidates, from, direction)
            },
        ),

        // New Game: three columns side by side (game options, map options, civilizations), each scrolling on its own.
        // Up from the top of one went over to another, so they follow ColumnNavigation. Start on the first option (top
        // left), not the first Scene2D Button (the "Scientific" victory checkbox halfway down).
        NewGameScreen::class.java to FocusHint(
            defaultFocus = { context, candidates -> nearestToTopLeft((context as NewGameScreen).topTable, candidates) },
            neighbor = { context, candidates, from, direction ->
                val screen = context as NewGameScreen
                val columns = ColumnsFocus.newGameColumns(screen)
                alongBottomBar(screen, candidates, from, direction)
                    ?: if (columns == null) null else ColumnsFocus.neighbor(screen.stage.root, columns, candidates, from, direction)
            },
        ),

        // New Game's nation picker: the nation list and the selected nation's details side by side. Geometry sent Left from
        // the details to a nation halfway down the list; they follow SideNavigation, as on the Diplomacy screen. Start on
        // the player's current nation (not the confirm button), the details follow the focus through the list (as a
        // click on an entry does), and Start confirms, as a click on the details does.
        NationPickerPopup::class.java to FocusHint(
            defaultFocus = { context, _ -> NationPickerFocus.selectedEntry(context as NationPickerPopup) },
            primary = { context -> NationPickerFocus.details(context as NationPickerPopup) },
            selectOnFocus = { context, actor -> NationPickerFocus.isEntry(context as NationPickerPopup, actor) },
            neighbor = { context, candidates, from, direction ->
                NationPickerFocus.neighbor(context as NationPickerPopup, candidates, from, direction)
            },
        ),
    ))

    fun forContext(context: Any): FocusHint = table.resolve(context.javaClass)

    fun isPointerOnly(context: Any): Boolean = forContext(context).pointerOnly == true

    private val rect = Rectangle()

    /** The tech button of [screen]'s civ's current research, or null (nothing being researched). */
    private fun currentTechButton(screen: TechPickerScreen, candidates: FocusCandidates): Actor? {
        val tech = screen.civInfo.tech.currentTechnology()
            ?: return null
        val name = tech.name.tr(true)
        for (actor in candidates.actors)
            if (actor is TechButton && actor.text.text.toString() == name) return actor
        return null
    }

    /** The candidate inside [pane] whose center is nearest to the center of its visible area. */
    fun nearestToViewCenter(pane: ScrollPane, candidates: FocusCandidates): Actor? {
        FocusCandidates.stageBounds(pane, rect)
        val centerX = rect.x + rect.width / 2
        val centerY = rect.y + rect.height / 2
        val xs = ArrayList<Float>(candidates.size)
        val ys = ArrayList<Float>(candidates.size)
        for (index in candidates.actors.indices) {
            val inside = candidates.clips[index] == null && candidates.actors[index].isDescendantOf(pane)
            val bounds = candidates.rects[index]
            xs.add(if (inside) bounds.x + bounds.width / 2 else Float.MAX_VALUE / 4)
            ys.add(if (inside) bounds.y + bounds.height / 2 else Float.MAX_VALUE / 4)
        }
        val index = FocusMath.nearestIndex(xs, ys, centerX, centerY)
        if (index < 0 || xs[index] == Float.MAX_VALUE / 4) return null
        return candidates.actors[index]
    }

    /** The visible candidate inside [within] whose top-left corner is nearest to [within]'s own. */
    fun nearestToTopLeft(within: Group, candidates: FocusCandidates): Actor? {
        FocusCandidates.stageBounds(within, rect)
        // The stage's root group has no size of its own: its corner is the stage's (the City screen opened on "Other",
        // bottom left, when the queue was empty)
        val stage = within.stage
        if (within.parent == null && stage != null) rect.set(0f, 0f, stage.width, stage.height)
        val xs = ArrayList<Float>(candidates.size)
        val ys = ArrayList<Float>(candidates.size)
        for (index in candidates.actors.indices) {
            val bounds = candidates.rects[index]
            val inside = candidates.clips[index] == null && candidates.actors[index].isDescendantOf(within)
            xs.add(if (inside) bounds.x else Float.MAX_VALUE / 4)
            ys.add(if (inside) bounds.y + bounds.height else Float.MAX_VALUE / 4)
        }
        val index = FocusMath.nearestIndex(xs, ys, rect.x, rect.y + rect.height)
        if (index < 0 || xs[index] == Float.MAX_VALUE / 4) return null
        return candidates.actors[index]
    }

    /**
     *  City screen edges ([ControllerDecisions.CITY_EDGES_STAY]): Up from the top of the construction queue (the scroll
     *  pane holding the default, top-left candidate) once it can't scroll up, and Down from "Exit city", stay; null
     *  (geometry) otherwise.
     */
    private fun cityEdge(screen: CityScreen, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        if (!ControllerDecisions.CITY_EDGES_STAY) return null
        val root = screen.stage.root
        if (direction == NavAction.Down) {
            val exit = from as? TextButton
                ?: return null
            return if (exit.parent === root && exit.text.toString() == "Exit city".tr()) from else null
        }
        if (direction != NavAction.Up) return null
        val pane = FocusCandidates.scrollPanesAround(from).firstOrNull()
            ?: return null
        if (FocusScrolling.canScroll(pane, direction)) return null
        val queueTop = nearestToTopLeft(root, candidates)
            ?: return null
        if (!queueTop.isDescendantOf(pane)) return null
        val above = candidates.best(from, direction, pane)
        return if (above < 0) from else null
    }

    /**
     *  The Victory screen's "Our status" page ([VictoryScreenOurVictory]): its first row holds one column (a Table) per
     *  victory. Down stays in the column, and past its end goes to the bottom bar (anything outside the page), else stays.
     *  Null (the pager's rules) elsewhere.
     */
    private fun downVictoryColumn(screen: VictoryScreen, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        if (direction != NavAction.Down) return null
        var column: Actor = from
        while (column.parent != null && column.parent !is VictoryScreenOurVictory) column = column.parent
        if (column.parent !is VictoryScreenOurVictory || column !is Group) return null
        val inColumn = candidates.best(from, direction, column)
        if (inColumn >= 0) return candidates.actors[inColumn]
        val pager = pagerAround(from)
            ?: return from
        val below = candidates.best(from, direction, acceptActor = { !PagerFocus.isInPage(pager, it) && !it.isDescendantOf(pager.headerScroll) })
        return if (below >= 0) candidates.actors[below] else from
    }

    /** The first visible promotion the unit can take, else the first visible promotion. */
    private fun firstPickablePromotion(candidates: FocusCandidates): Actor? {
        var first: Actor? = null
        for (index in candidates.actors.indices) {
            val actor = candidates.actors[index]
            if (actor !is PromotionButton || candidates.clips[index] != null) continue
            if (actor.isPickable) return actor
            if (first == null) first = actor
        }
        return first
    }

    /**
     *  Left from a pane that has another scroll pane beside it on the left (the religion picker's belief list): the
     *  topmost empty belief slot there (a button holding only its "Choose a ... belief!" label), else the best
     *  candidate in that pane by geometry; null (plain geometry) anywhere else.
     */
    private fun toEmptyBeliefSlot(candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        if (direction != NavAction.Left) return null
        val pane = FocusCandidates.scrollPanesAround(from).firstOrNull()
            ?: return null
        val leftPane = paneBeside(pane)
            ?: return null
        var best: Actor? = null
        var bestTop = -Float.MAX_VALUE
        for (index in candidates.actors.indices) {
            val actor = candidates.actors[index]
            if (actor !is Button || actor.children.size != 1 || !actor.isDescendantOf(leftPane)) continue
            val top = candidates.rects[index].y + candidates.rects[index].height
            if (top <= bestTop) continue
            best = actor
            bestTop = top
        }
        if (best != null) return best
        val index = candidates.best(from, direction, leftPane)
        return if (index >= 0) candidates.actors[index] else null
    }

    /**
     *  Right from a pane that has another scroll pane beside it on the right (the religion picker's belief slots): the
     *  topmost candidate in view there (the list's first belief; for a filled slot the list scrolls to its chosen belief,
     *  which is disabled while selected, so the one at the top of the view), else the topmost one; null (plain geometry)
     *  anywhere else.
     */
    private fun toFirstBelief(candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        if (direction != NavAction.Right) return null
        val pane = FocusCandidates.scrollPanesAround(from).firstOrNull()
            ?: return null
        val rightPane = paneBeside(pane, leftOf = false)
            ?: return null
        var best: Actor? = null
        var bestTop = -Float.MAX_VALUE
        var bestVisible = false
        for (index in candidates.actors.indices) {
            val actor = candidates.actors[index]
            if (!actor.isDescendantOf(rightPane)) continue
            val visible = candidates.clips[index] == null
            val top = candidates.rects[index].y + candidates.rects[index].height
            if (bestVisible && !visible) continue
            if (visible == bestVisible && top <= bestTop) continue
            best = actor
            bestTop = top
            bestVisible = visible
        }
        return best
    }

    /** The [ScrollPane] sharing [pane]'s parent and lying left of it ([leftOf]) or right of it, if any. */
    private fun paneBeside(pane: ScrollPane, leftOf: Boolean = true): ScrollPane? {
        val parent = pane.parent
            ?: return null
        for (sibling in parent.children) {
            if (sibling !is ScrollPane || sibling === pane) continue
            if (if (leftOf) sibling.x < pane.x else sibling.x > pane.x) return sibling
        }
        return null
    }

    /**
     *  On a picker screen's bottom bar, Left / Right move along it (or stay at its ends) and Down stays (nothing lies
     *  below; on New Game, Close sat 2 units lower than "Reset to defaults" and Down went across to it); null elsewhere.
     */
    fun alongBottomBar(screen: PickerScreen, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        if (direction == NavAction.Up) return null
        if (!from.isDescendantOf(screen.bottomTable)) return null
        if (direction == NavAction.Down) return from
        val best = candidates.best(from, direction, screen.bottomTable)
        return if (best >= 0) candidates.actors[best] else from
    }

    /**
     *  [from]'s neighbor in a grid of [cellType] candidates ([GridNavigation]). Past the last cell of a column, Down goes
     *  to the best candidate in [below] (a picker screen's bottom bar); anywhere else past the grid's edge, focus stays.
     */
    fun gridNeighbor(candidates: FocusCandidates, from: Actor, direction: NavAction, cellType: Class<*>, below: Group?): Actor {
        val cells = ArrayList<Rectangle>()
        val actors = ArrayList<Actor>()
        for (index in candidates.actors.indices) {
            val actor = candidates.actors[index]
            if (actor === from || !cellType.isInstance(actor)) continue
            cells.add(candidates.rects[index])
            actors.add(actor)
        }
        val index = GridNavigation.neighbor(FocusCandidates.stageBounds(from, rect), cells, direction)
        if (index >= 0) return actors[index]
        if (direction != NavAction.Down || below == null) return from
        val best = candidates.best(from, direction, below)
        return if (best >= 0) candidates.actors[best] else from
    }

    /**
     *  LB / RB: the context's own [FocusHint.tabs] handler if it has one, else the previous / next enabled page of the
     *  [TabbedPager] around the focus (or the first one under [root]). Returns the actor to focus next: the new page's
     *  tab button, so the ring shows which page is active and Down goes into it (or whatever the [FocusHint.tabs] handler
     *  returns); null if there's none to move to (focus stays, or is re-found if it's gone).
     */
    fun stepTabs(context: Any, focused: Actor?, root: Group, forward: Boolean): Actor? {
        val handler = forContext(context).tabs
        if (handler != null) return handler(context, forward)
        val pager = pagerAround(focused) ?: firstPager(root)
            ?: return null
        for (index in FocusMath.tabOrder(pager.activePage, pager.pageCount(), forward))
            if (pager.selectPage(index)) return pager.getPageButton(index) // false for disabled pages
        return null
    }

    fun pagerAround(actor: Actor?): TabbedPager? {
        var current = actor
        while (current != null) {
            if (current is TabbedPager) return current
            current = current.parent
        }
        return null
    }

    fun firstPager(group: Group): TabbedPager? {
        for (child in group.children) {
            if (!child.isVisible) continue
            if (child is TabbedPager) return child
            if (child !is Group) continue
            val found = firstPager(child)
            if (found != null) return found
        }
        return null
    }
}
