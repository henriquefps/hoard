package dev.hfps.hoard.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.app.ui.common.LocalToaster
import dev.hfps.hoard.app.ui.common.MessageHost
import dev.hfps.hoard.app.ui.common.MessagePill
import dev.hfps.hoard.app.ui.common.ScreenBottomBar
import dev.hfps.hoard.app.ui.common.Toaster
import dev.hfps.hoard.app.ui.common.keepMessagesAbove
import dev.hfps.hoard.app.ui.common.rememberToaster
import dev.hfps.hoard.app.ui.shell.Tab
import dev.hfps.hoard.app.ui.shell.TabbedLayout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Where messages go (ADR 0026 A): above what is really at the bottom, or a pill a viewer places itself. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-port-xhdpi")
class MessagesTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var toaster: Toaster
    private var tall by mutableStateOf(false)
    private var own by mutableStateOf(false)
    private var viewer by mutableStateOf(false)

    private fun start() = compose.setContent {
        FixedNowTheme(darkTheme = false) {
            toaster = rememberToaster(remember { SnackbarHostState() })
            CompositionLocalProvider(LocalToaster provides toaster) {
                TabbedLayout(Tab.Files, {}) {
                    ScreenBottomBar(tall) { Box(Modifier.fillMaxWidth().height(150.dp).testTag("bar")) }
                    Box(Modifier.fillMaxSize()) {
                        if (own) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(90.dp).keepMessagesAbove().testTag("own"))
                        if (viewer) MessagePill()
                        MessageHost(toaster, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
    }

    private fun bottomOf(text: String) = compose.onNodeWithText(text).getBoundsInRoot().bottom

    @Test fun aMessageIsAboveTheBarThatIsThere() {
        start()
        compose.runOnIdle { toaster.show("Saved") }
        assertThat(bottomOf("Saved")).isLessThan(compose.onNodeWithText("Files").getBoundsInRoot().top)
        tall = true
        compose.waitForIdle()
        assertThat(bottomOf("Saved")).isLessThan(compose.onNodeWithTag("bar").getBoundsInRoot().top)
        own = true
        compose.waitForIdle()
        assertThat(bottomOf("Saved")).isLessThan(compose.onNodeWithTag("own").getBoundsInRoot().top)
        own = false
        compose.waitForIdle()
        assertThat(bottomOf("Saved")).isGreaterThan(844.dp - 150.dp - 90.dp)
    }

    @Test fun theNextMessageReplacesThePillWhichLeavesByItself() {
        start()
        viewer = true
        compose.waitForIdle()
        compose.runOnIdle { listOf("One", "Two", "Three").forEach { toaster.show(it) } }
        compose.onNodeWithText("Three").assertExists()
        assertThat(bottomOf("Three")).isLessThan(100.dp)
        compose.onNodeWithText("One").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(2_600)
        compose.waitForIdle()
        compose.onNodeWithTag("message-pill").assertDoesNotExist()
        compose.onNodeWithText("Two").assertDoesNotExist()
    }
}
