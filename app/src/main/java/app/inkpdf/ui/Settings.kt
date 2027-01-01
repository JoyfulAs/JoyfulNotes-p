package app.inkpdf.ui

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class Tool { READ, PEN, HIGHLIGHT, ERASE, NOTE, SELECT, PIN, SNIP }

val PEN_COLORS = listOf(0xfe2c55, 0x25f4ee, 0xffffff, 0x000000, 0xffd60a, 0x34c759, 0x7c5cff, 0xff9f0a)
val HIGHLIGHT_COLORS = listOf(0xffe94a, 0x7dff7a, 0xff8fd0, 0x5de8ff, 0xffb347, 0xc9a7ff)

/** A folder this phone was allowed to write to means nothing in a backup read on another. */
private val OF_THIS_PHONE = setOf("backupFolder", "backupFailed")

/** User choices, remembered between launches. */
@Singleton
class Settings @Inject constructor(private val store: DataStore<Preferences>) {
    // Read once at start, so the first screen is already right.
    private val initial = runBlocking { store.data.first().asMap().mapKeys { it.key.name } }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val saved = mutableListOf<Saved<*>>()

    private inner class Saved<T : Any>(val key: String, private val default: T) {
        private val state = mutableStateOf(load(default))

        init {
            saved += this
        }

        val value: Any get() = state.value

        /** Takes a value from a backup, if it is the right kind. */
        fun restore(other: Any) {
            if (other.javaClass != default.javaClass) return
            @Suppress("UNCHECKED_CAST")
            store(other as T)
        }

        @Suppress("UNCHECKED_CAST")
        private fun load(default: T): T = (initial[key] as? T) ?: default

        operator fun getValue(owner: Any?, property: kotlin.reflect.KProperty<*>): T = state.value
        operator fun setValue(owner: Any?, property: kotlin.reflect.KProperty<*>, value: T) = store(value)

        private fun store(value: T) {
            state.value = value
            scope.launch {
                store.edit {
                    when (value) {
                        is Boolean -> it[booleanPreferencesKey(key)] = value
                        is Int -> it[intPreferencesKey(key)] = value
                        is Float -> it[floatPreferencesKey(key)] = value
                        is String -> it[stringPreferencesKey(key)] = value
                    }
                }
            }
        }
    }

    var arabic by Saved("arabic", Locale.getDefault().language == "ar")
    var theme by Saved("theme", "system") // system, light, dark
    var swipe by Saved("swipe", false)
    var fitPage by Saved("fitPage", false)

    var calcSimple by Saved("calcSimple", false) // the simple keypad of the calculator
    var deleteBin by Saved("deleteBin", false) // a bin instead of the pointed key on delete buttons
    var penColor by Saved("penColor", PEN_COLORS[0])
    var penWidth by Saved("penWidth", 4f)
    var penOpacity by Saved("penOpacity", 100f)
    var highlightColor by Saved("hlColor", HIGHLIGHT_COLORS[0])
    var highlightWidth by Saved("hlWidth", 18f)
    var highlightOpacity by Saved("hlOpacity", 40f)
    var erasePartOnly by Saved("erasePart", false)
    var eraserSize by Saved("eraserSize", 16f)

    var penNib by Saved("penNib", "BALL") // a Nib name, or TAPE
    var tapeWidth by Saved("tapeWidth", 30f)
    var highlightNib by Saved("hlNib", "BALL") // BALL or CHISEL
    var highlightStyle by Saved("hlStyle", "NORMAL") // NORMAL, UNDERLINE, STRIKE
    var snapToText by Saved("snapText", false)
    var straighten by Saved("straighten", false)
    var holdToSnap by Saved("holdSnap", true)
    var palmGuard by Saved("palmGuard", true)
    var lowLatency by Saved("lowLatency", true)
    var textSize by Saved("textSize", 18f)
    var signature by Saved("signature", "")
    var penPresets by Saved("penPresets", "BALL,16657493,3,100;BALL,0,2,100;BALL,2487534,4,100")
    var highlightPresets by Saved("hlPresets", "BALL,16771402,18,40;BALL,8257402,18,40;BALL,16748496,18,40")

    var customPen by Saved("customPen", "")
    var customHighlight by Saved("customHighlight", "")
    var gridView by Saved("gridView", true)
    var sort by Saved("sort", "recent") // recent, name, progress
    var fullScreen by Saved("fullScreen", false)

    // First-run visual onboarding and explicit replay request.
    var tutorialCompleted by Saved("tutorialCompleted", false)
    var replayTutorial by Saved("replayTutorial", false)
    var tabs by Saved("tabs", "") // ids of the books kept open, oldest first
    var hintsSeen by Saved("hintsSeen", "") // names of the gesture hints already shown
    var pinned by Saved("pinned", "bookmark") // the one menu button kept outside
    var circle by Saved("circle", "bookmark,ink,colour,calc,pin,ruler") // the circle of the three dots, at most six
    var toolOrder by Saved("toolOrder", "") // the bottom bar, left to right
    var calcUnit by Saved("calcUnit", "DEG")

    var spread by Saved("spread", false)
    var zoomOut by Saved("zoomOut", true)
    var smoothing by Saved("smoothing", 30f)
    var penOnly by Saved("penOnly", false) // fingers scroll, only a pen writes
    var eraseHighlightOnly by Saved("eraseHighlightOnly", false)
    var pageTone by Saved("pageTone", "WHITE") // WHITE, SEPIA, GREY
    var grid by Saved("grid", "OFF") // OFF, LINES, GRID, DOTS
    var fingerUndo by Saved("fingerUndo", true)
    var inkIntoFile by Saved("inkIntoFile", true) // ink is saved into the PDF it was opened from
    var zoomLock by Saved("zoomLock", false)

    // The floating pen bar.
    var penSizes by Saved("barPenSizes", "2,4,8")
    var highlightSizes by Saved("barHlSizes", "12,18,30")
    var tapeSizes by Saved("barTapeSizes", "20,30,45")
    var eraserSizes by Saved("barEraserSizes", "8,16,32")
    var barPenColors by Saved("barPenColors", "") // empty: the first six
    var barHighlightColors by Saved("barHlColors", "")
    var barUndo by Saved("barUndo", false)
    var barEraser by Saved("barEraser", false)
    var barRuler by Saved("barRuler", false)
    // Styles chosen for the bar; empty leaves it to the short or long bar.
    var barPenStyles by Saved("barPenStyles", "")
    var barHighlightStyles by Saved("barHlStyles", "")

    // More room for the page. The short pen bar fits a phone without scrolling; the two
    // that move tools somewhere else start off.
    var hideTopBar by Saved("hideTopBar", false)
    var shortPenBar by Saved("shortPenBar", true)
    var shortPageBar by Saved("shortPageBar", false)
    var floatingBar by Saved("floatingBar", true) // the bottom bar as a pill over the page
    // Where the tool bar stands: LEFT, RIGHT or BOTTOM. Empty means the screen's own usual place.
    var barSide by Saved("barSide", "")
    var multiTabs by Saved("multiTabs", false) // open books along the top
    var scanLook by Saved("scanLook", "ORIGINAL") // the look last chosen for a scan
    var fadeBars by Saved("fadeBars", true)

    var tableTourSeen by Saved("tableTourSeen", false)
    var remindAsked by Saved("remindAsked", false)
    var streakShown by Saved("streakShown", 0) // the day the kept streak was last marked

    // Books whose reading direction was picked by hand, as ids between bars.
    var directionPicked by Saved("directionPicked", "|")

    // The folder automatic backups go to, and whether the last one failed. They belong to this phone.
    var backupFolder by Saved("backupFolder", "")
    var backupFailed by Saved("backupFailed", false)

    // Days counted from 1970.
    var lastBackup by Saved("lastBackup", 0)
    var remindAfter by Saved("remindAfter", 0)

    var tool by mutableStateOf(Tool.READ)

    fun snapshot(): Map<String, Any> = saved.filterNot { it.key in OF_THIS_PHONE }.associate { it.key to it.value }

    fun restore(values: Map<String, Any>) =
        saved.filterNot { it.key in OF_THIS_PHONE }.forEach { s -> values[s.key]?.let(s::restore) }

    init {
        // Tape moved from the pen to the highlighter.
        if (penNib == "TAPE") {
            penNib = "BALL"
            highlightNib = "TAPE"
        }
    }
}
