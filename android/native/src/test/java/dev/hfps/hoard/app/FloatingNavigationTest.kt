package dev.hfps.hoard.app

import android.os.Looper
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.app.gallery.FakeThumbs
import dev.hfps.hoard.app.gallery.GallerySamples
import dev.hfps.hoard.app.gallery.GallerySelection
import dev.hfps.hoard.app.gallery.layout
import dev.hfps.hoard.app.ui.common.HideNavigationWith
import dev.hfps.hoard.app.ui.common.LocalToaster
import dev.hfps.hoard.app.ui.common.MessageHost
import dev.hfps.hoard.app.ui.common.NavigationHiding
import dev.hfps.hoard.app.ui.common.ScreenBottomBar
import dev.hfps.hoard.app.ui.common.Toaster
import dev.hfps.hoard.app.ui.common.rememberToaster
import dev.hfps.hoard.app.ui.gallery.GalleryContent
import dev.hfps.hoard.app.ui.gallery.GalleryUi
import dev.hfps.hoard.app.ui.shell.Tab
import dev.hfps.hoard.app.ui.shell.TabbedLayout
import dev.hfps.hoard.designsystem.components.LocalBottomCover
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The rule of the floating navigation (ADR 0026 F), pure. */
class NavigationHidingTest {
    private val slop = 10f

    private fun NavigationHiding.by(vararg deltas: Float, canGoUp: Boolean = true, canGoDown: Boolean = true) =
        deltas.fold(this) { s, d -> s.scrolled(d, canGoUp, canGoDown, slop) }

    @Test fun itHidesDownTheListAndComesBackUpIt() {
        val down = NavigationHiding().by(-4f, -4f)
        assertThat(down.hidden).isFalse()
        assertThat(down.by(-4f).hidden).isTrue()
        assertThat(down.by(-40f, 6f).hidden).isTrue()
        assertThat(down.by(-40f, 6f, 6f).hidden).isFalse()
    }

    @Test fun aTremblingFingerDoesNothing() {
        assertThat(NavigationHiding().by(-6f, 3f, -6f, 3f, -6f, 3f).hidden).isFalse()
        assertThat(NavigationHiding(hidden = true).by(6f, -3f, 6f, -3f, 6f).hidden).isTrue()
    }

    @Test fun leavingAnEndStartsFromTheNavigationShown() {
        val atTheEnd = NavigationHiding().by(-40f)
        assertThat(atTheEnd.by(2f, canGoDown = false)).isEqualTo(NavigationHiding(hidden = false, travel = 2f))
        // Pulling on past the bottom does not hide it; leaving the top does.
        assertThat(atTheEnd.by(-40f, canGoDown = false).hidden).isFalse()
        assertThat(NavigationHiding().by(-40f, canGoUp = false).hidden).isTrue()
    }
}

/** What the floating navigation covers, and what goes down with it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-port-xhdpi")
class FloatingNavigationTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var toaster: Toaster
    private val list = LazyListState()
    private var selecting by mutableStateOf(false)
    private var pasting by mutableStateOf(false)
    private var count by mutableIntStateOf(60)
    private var screen by mutableIntStateOf(0)
    private var compositions = 0

    private fun start() = compose.setContent {
        FixedNowTheme(darkTheme = true) {
            toaster = rememberToaster(remember { SnackbarHostState() })
            CompositionLocalProvider(LocalToaster provides toaster) {
                TabbedLayout(
                    Tab.Files,
                    {},
                    screen = screen,
                    messages = { MessageHost(toaster) },
                    pasteBar = { if (pasting) Box(Modifier.fillMaxWidth().height(60.dp).testTag("paste")) },
                ) {
                    ScreenBottomBar(selecting) { Box(Modifier.fillMaxWidth().height(57.dp).testTag("bar")) }
                    HideNavigationWith(list)
                    LazyColumn(Modifier.fillMaxSize().testTag("list"), list, contentPadding = PaddingValues(bottom = LocalBottomCover.current)) {
                        items(count) { Text("Row $it", Modifier.fillMaxWidth().height(50.dp)) }
                    }
                    SideEffect { compositions++ }
                }
            }
        }
    }

    private fun top(text: String) = compose.onNodeWithText(text).getBoundsInRoot().top
    private fun bottom(text: String) = compose.onNodeWithText(text).getBoundsInRoot().bottom
    private val hidden get() = top("Files") >= 844.dp

    private fun drag(dy: Float) {
        compose.onNodeWithTag("list").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, dy / 10)) }
            // Still before lifting: no fling.
            advanceEventTime(500)
            move()
            up()
        }
        compose.waitForIdle()
    }

    private fun toTheEnd() {
        compose.runOnIdle { runBlocking { list.scrollToItem(count - 1) } }
        compose.waitForIdle()
    }

    @Test fun scrollingDownHidesItAndScrollingUpBringsItBackWithoutComposingTheScreen() {
        start()
        compose.waitForIdle()
        assertThat(hidden).isFalse()
        val before = compositions
        drag(-600f)
        assertThat(hidden).isTrue()
        drag(200f)
        assertThat(hidden).isFalse()
        assertThat(compositions).isEqualTo(before)
    }

    @Test fun itIsThereAtTheEndsWhenNothingScrollsAndOnAnotherScreen() {
        start()
        drag(-600f)
        assertThat(hidden).isTrue()
        toTheEnd()
        assertThat(hidden).isFalse()
        drag(600f)
        drag(-200f)
        assertThat(hidden).isTrue()
        screen++
        compose.waitForIdle()
        assertThat(hidden).isFalse()
        drag(-200f)
        assertThat(hidden).isTrue()
        count = 3
        compose.waitForIdle()
        assertThat(hidden).isFalse()
    }

    @Test fun itStaysWhenThePasteBarAppearsAtTheEndAndIsBackAfterASelection() {
        start()
        drag(-600f)
        toTheEnd()
        pasting = true
        compose.waitForIdle()
        assertThat(list.canScrollForward).isTrue()
        assertThat(hidden).isFalse()
        drag(600f)
        drag(-200f)
        assertThat(hidden).isTrue()
        selecting = true
        compose.waitForIdle()
        selecting = false
        compose.waitForIdle()
        assertThat(hidden).isFalse()
    }

    @Test fun withTalkBackItNeverHides() {
        shadowOf(ApplicationProvider.getApplicationContext<HoardApplication>().getSystemService(AccessibilityManager::class.java)).setTouchExplorationEnabled(true)
        start()
        drag(-600f)
        assertThat(hidden).isFalse()
    }

    @Test fun theLastRowEndsAboveItAndStaysWhereItIsWhileSelecting() {
        start()
        toTheEnd()
        val last = "Row ${count - 1}"
        assertThat(bottom(last)).isAtMost(top("Files"))
        val at = top(last)
        selecting = true
        compose.waitForIdle()
        compose.onNodeWithText("Files").assertDoesNotExist()
        assertThat(top(last)).isEqualTo(at)
        assertThat(bottom(last)).isAtMost(compose.onNodeWithTag("bar").getBoundsInRoot().top)
        selecting = false
        compose.waitForIdle()
        assertThat(top(last)).isEqualTo(at)
    }

    @Test fun thePasteBarAndTheMessagesAreAboveItAndGoDownWithIt() {
        pasting = true
        start()
        compose.runOnIdle { toaster.show("Saved", long = true) }
        fun paste() = compose.onNodeWithTag("paste").getBoundsInRoot()
        val paste = paste()
        val message = bottom("Saved")
        assertThat(message).isAtMost(paste.top)
        assertThat(paste.bottom).isAtMost(top("Files"))
        toTheEnd()
        assertThat(bottom("Row ${count - 1}")).isAtMost(paste.top)
        drag(600f)
        drag(-200f)
        assertThat(hidden).isTrue()
        assertThat(paste().top).isGreaterThan(paste.top)
        assertThat(bottom("Saved")).isGreaterThan(message)
        // Docked over the screen's bar, the paste bar takes its place from the list.
        selecting = true
        compose.waitForIdle()
        assertThat(paste().bottom).isEqualTo(compose.onNodeWithTag("bar").getBoundsInRoot().top)
        assertThat(compose.onNodeWithTag("list").getBoundsInRoot().bottom).isEqualTo(paste().top)
    }

    @Test @Config(qualifiers = "w1280dp-h800dp-land-hdpi")
    fun nextToTheRailEndingASelectionAtTheEndMovesNothing() {
        val grid = LazyGridState()
        val ui = GalleryUi(layout(GallerySamples.big(600), byMonth = false))
        var selection by mutableStateOf(GallerySelection())
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            FixedNowTheme(darkTheme = true) {
                TabbedLayout(Tab.Gallery, {}) {
                    GalleryContent(ui, FakeThumbs, grid = grid, selection = selection, onSelection = { selection = it })
                }
            }
        }
        fun settle() {
            repeat(5) { shadowOf(Looper.getMainLooper()).idle() }
            compose.waitForIdle()
        }
        // A navigation bar of 72 px (48 dp).
        compose.runOnIdle {
            val bars = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 72)).build()
            ViewCompat.dispatchApplyWindowInsets(view, bars)
        }
        settle()
        compose.runOnIdle { runBlocking { grid.scrollToItem(ui.layout!!.rows.lastIndex) } }
        settle()
        fun lastTop(): Float {
            val item = grid.layoutInfo.visibleItemsInfo.last()
            assertThat(item.index).isEqualTo(ui.layout!!.rows.lastIndex)
            return compose.onNodeWithTag("gallery-grid").fetchSemanticsNode().boundsInRoot.top + item.offset.y
        }
        val at = lastTop()
        assertThat(at + grid.layoutInfo.visibleItemsInfo.last().size.height).isAtMost(view.height - 72f)
        selection = GallerySelection(setOf(ui.layout!!.entries.last().key))
        settle()
        compose.onNodeWithText("Files").assertExists()
        assertThat(lastTop()).isEqualTo(at)
        selection = GallerySelection()
        settle()
        assertThat(lastTop()).isEqualTo(at)
    }

    @Test fun itsTabsAreLargeEnoughAndSayWhatTheyAre() {
        start()
        listOf("Gallery", "Files").forEach {
            compose.onNodeWithText(it).assertHeightIsAtLeast(48.dp).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        }
        compose.onNodeWithText("Files").assertIsSelected()
        compose.onNodeWithText("Gallery").assertIsNotSelected()
    }
}
