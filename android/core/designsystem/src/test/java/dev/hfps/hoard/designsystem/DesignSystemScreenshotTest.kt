package dev.hfps.hoard.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import dev.hfps.hoard.designsystem.icons.PhosphorFill
import dev.hfps.hoard.designsystem.components.HfpsAction
import dev.hfps.hoard.designsystem.components.HfpsActionBar
import dev.hfps.hoard.designsystem.components.HfpsDestination
import dev.hfps.hoard.designsystem.components.HfpsMediaScaffold
import dev.hfps.hoard.designsystem.components.HfpsNavigationPill
import dev.hfps.hoard.designsystem.components.HfpsSelectionBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.hfps.hoard.designsystem.components.DestructiveButton
import dev.hfps.hoard.designsystem.components.Eyebrow
import dev.hfps.hoard.designsystem.components.GhostButton
import dev.hfps.hoard.designsystem.components.HfpsChip
import dev.hfps.hoard.designsystem.components.HfpsChoiceRow
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsGroupedScaffold
import dev.hfps.hoard.designsystem.components.HfpsIconButton
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.HfpsScaffold
import dev.hfps.hoard.designsystem.components.HfpsSwitchRow
import dev.hfps.hoard.designsystem.components.HfpsTopBar
import dev.hfps.hoard.designsystem.components.PrimaryButton
import dev.hfps.hoard.designsystem.components.RowMark
import dev.hfps.hoard.designsystem.components.RowTone
import dev.hfps.hoard.designsystem.components.SecondaryButton
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Goldens of the design system under `src/test/screenshots/designsystem/`, phone size, light / dark / 200 % font.
 * Record: `./gradlew :core:designsystem:recordRoborazziDebug`. Verify (CI, `qa`): `verifyRoborazziDebug`.
 * Literal strings are fine here: this is a test fixture, not UI.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class DesignSystemScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun light() = shoot("light", dark = false)

    @Test fun dark() = shoot("dark", dark = true)

    @Test fun lightFontScale200() = shoot("light_font200", dark = false, fontScale = 2f)

    @Test fun groupedLight() = shoot("grouped_light", dark = false) { Grouped() }

    @Test fun groupedDark() = shoot("grouped_dark", dark = true) { Grouped() }

    @Test fun barsLight() = shoot("bars_light", dark = false) { Bars() }

    @Test fun barsDark() = shoot("bars_dark", dark = true) { Bars() }

    @Test fun barsLightFontScale200() = shoot("bars_light_font200", dark = false, fontScale = 2f) { Bars() }

    @Test fun pillLight() = shoot("pill_light", dark = false) { Pill() }

    @Test fun pillDark() = shoot("pill_dark", dark = true) { Pill() }

    @Test fun pillLightFontScale200() = shoot("pill_light_font200", dark = false, fontScale = 2f) { Pill() }

    private fun shoot(name: String, dark: Boolean, fontScale: Float = 1f, sample: @Composable () -> Unit = { Sample() }) {
        composeRule.setContent {
            HfpsTheme(darkTheme = dark) {
                Scaled(fontScale) { sample() }
            }
        }
        composeRule.onRoot().captureRoboImage("src/test/screenshots/designsystem/phone_$name.png")
    }
}

@Composable
private fun Sample() {
    HfpsScaffold(
        topBar = {
            HfpsTopBar(title = "Gallery", onBack = {}) {
                HfpsIconButton(PhosphorRegular.MagnifyingGlass, contentDescription = "Search", onClick = {})
            }
        },
    ) {
        Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Eyebrow("Controls", Modifier.padding(horizontal = 16.dp))
            FlowRow(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HfpsChip(label = "All", selected = true, onClick = {})
                HfpsChip(label = "Recent", selected = false, onClick = {})
            }
            FlowRow(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PrimaryButton(text = "Save", onClick = {})
                SecondaryButton(text = "Share", onClick = {})
                GhostButton(text = "Cancel", onClick = {})
                DestructiveButton(text = "Delete", onClick = {}, icon = PhosphorRegular.Trash)
            }
        }
    }
}

/** The media shell while selecting. */
@Composable
private fun Bars() {
    Column {
        HfpsMediaScaffold(
            topBar = { HfpsSelectionBar("3 selected", onClear = {}, onSelectAll = {}, detail = "48 MB") },
            modifier = Modifier.weight(1f),
        ) { Box(Modifier.fillMaxSize().background(HfpsTheme.colors.muted)) }
        HfpsActionBar(
            listOf(
                HfpsAction("Copy", PhosphorRegular.Copy, {}),
                HfpsAction("Move", PhosphorRegular.FolderSimple, {}, enabled = false),
                HfpsAction("Save to this device", PhosphorRegular.DownloadSimple, {}),
                HfpsAction("Trash", PhosphorRegular.Trash, {}, destructive = true),
            ),
        ) {}
    }
}

/** The navigation pill over a page and over photos (stripes from dark to light), with the pt-BR labels. */
@Composable
private fun Pill() {
    val destinations = listOf(HfpsDestination("Galeria", PhosphorRegular.Images, PhosphorFill.Images), HfpsDestination("Arquivos", PhosphorRegular.Folders, PhosphorFill.Folders))
    Column(Modifier.fillMaxSize().background(HfpsTheme.colors.background)) {
        HfpsNavigationPill(destinations, selected = 0, onSelect = {})
        val c = HfpsTheme.colors
        Box(Modifier.background(Brush.horizontalGradient(listOf(c.foreground, c.primary, c.background)))) { HfpsNavigationPill(destinations, selected = 1, onSelect = {}) }
        // The narrowest phone.
        HfpsNavigationPill(destinations, selected = 0, onSelect = {}, Modifier.width(320.dp))
    }
}

@Composable
private fun Grouped() {
    HfpsGroupedScaffold(
        topBar = { HfpsTopBar(title = "Notifications", onBack = {}) },
        intro = "What this phone is told about while you are away.",
    ) {
        HfpsGroup(title = "Preferences") {
            HfpsListRow(title = "Appearance", icon = PhosphorRegular.CircleHalf, value = "Dark", mark = RowMark.Screen, onClick = {})
            HfpsListRow(title = "Language", icon = PhosphorRegular.Translate, value = "English", mark = RowMark.External, onClick = {})
        }
        HfpsGroup(title = "Notify me when", footnote = "A card notifies once when it enters one of these states.") {
            HfpsSwitchRow(title = "Needs you", subtitle = "A permission or a question waits for you.", checked = true, onCheckedChange = {})
            HfpsSwitchRow(title = "Finished", subtitle = "A chat finished with a message you have not read.", checked = false, onCheckedChange = {})
        }
        HfpsGroup(title = "Theme", cardModifier = Modifier.selectableGroup()) {
            HfpsChoiceRow(label = "System", detail = "Follows the phone", selected = true, onSelect = {})
            HfpsChoiceRow(label = "Light", detail = "Always light", selected = false, onSelect = {})
        }
        HfpsGroup(title = "Saved data", footnote = "Removes what this phone keeps. Settings are not touched.") {
            HfpsListRow(title = "Clear saved data", icon = PhosphorRegular.Trash, tone = RowTone.Danger, onClick = {})
        }
    }
}

@Composable
private fun Scaled(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale), content = content)
}
