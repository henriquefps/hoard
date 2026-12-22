package dev.hfps.hoard.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.app.R
import dev.hfps.hoard.designsystem.components.GroupedMaxWidth
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsGroupedScaffold
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.HfpsTopBar
import dev.hfps.hoard.designsystem.components.RowMark
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsPalette
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.designsystem.theme.ThemeMode
import dev.hfps.hoard.designsystem.theme.hfpsColors

/**
 * The pages of Settings (ADR 0026 E). The Settings screen lists those without a [parent]; the others open from their
 * parent. [id] is the navigation argument (`SettingsPageRoute`).
 */
enum class SettingsPage(val id: String, val title: Int, val icon: ImageVector, val parent: SettingsPage? = null) {
    Server("server", R.string.server_section, PhosphorRegular.HardDrives),
    BackupFolders("backup", R.string.settings_backup_title, PhosphorRegular.UploadSimple),
    Storage("storage", R.string.settings_storage_title, PhosphorRegular.Database),
    Appearance("appearance", R.string.settings_appearance_title, PhosphorRegular.Palette),
    Browsing("browsing", R.string.settings_browsing_title, PhosphorRegular.FolderSimple),
    Trash("trash", R.string.trash_title, PhosphorRegular.Trash),
    Culling("culling", R.string.t_settings_culling, PhosphorRegular.Images),
    About("about", R.string.settings_about, PhosphorRegular.ShieldCheck),
    MappedFolders("mapped-folders", R.string.server_mapped_folders, PhosphorRegular.FolderSimple, Server),
    PhoneFolders("phone-folders", R.string.server_device_folders, PhosphorRegular.FolderSimple, BackupFolders),
    ;

    companion object {
        fun of(id: String): SettingsPage = entries.firstOrNull { it.id == id } ?: Server
    }
}

/** The groups of the Settings list; the rows name themselves, so the groups have no heading. */
private val SETTINGS_GROUPS = listOf(
    listOf(SettingsPage.Server, SettingsPage.BackupFolders, SettingsPage.Storage),
    listOf(SettingsPage.Appearance, SettingsPage.Browsing, SettingsPage.Trash, SettingsPage.Culling),
    listOf(SettingsPage.About),
)

/** Settings: the list of its pages, each with its value in [values]. [selected]: the page open next to the list. */
@Composable
fun SettingsScreen(
    values: Map<SettingsPage, String>,
    onBack: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
    modifier: Modifier = Modifier,
    selected: SettingsPage? = null,
) {
    SettingsPageScaffold(stringResource(R.string.settings_title), onBack, modifier) {
        SETTINGS_GROUPS.forEach { pages ->
            HfpsGroup {
                pages.forEach { page ->
                    val open = page == selected
                    HfpsListRow(
                        title = stringResource(page.title),
                        icon = page.icon,
                        value = values[page],
                        mark = if (selected == null) RowMark.Screen else null,
                        onClick = { onOpen(page) },
                        modifier = Modifier
                            .testTag("settings-page-${page.id}")
                            .then(if (open) Modifier.background(HfpsTheme.colors.muted) else Modifier)
                            .then(if (selected != null) Modifier.semantics { this.selected = open } else Modifier),
                    )
                }
            }
        }
    }
}

private val ListPaneWidth = 360.dp

/**
 * Settings on a wide window: the list and, next to it, the open page, [initial] first. [detail] draws a page with its
 * back (null on the pages of the list) and what opens another one. Back leaves through [onClose].
 */
@Composable
fun SettingsPanes(
    values: Map<SettingsPage, String>,
    initial: SettingsPage,
    onClose: () -> Unit,
    detail: @Composable (page: SettingsPage, onBack: (() -> Unit)?, onOpen: (SettingsPage) -> Unit) -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(initial) }
    val up = page.parent?.let { parent -> { page = parent } }
    BackHandler { if (up != null) up() else onClose() }
    Row(Modifier.fillMaxSize().background(HfpsTheme.colors.background)) {
        SettingsScreen(
            values = values,
            onBack = onClose,
            onOpen = { page = it },
            selected = page.parent ?: page,
            modifier = Modifier.width(ListPaneWidth).consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End)),
        )
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))) {
            // As wide as its groups, so the title starts where they do.
            Box(Modifier.widthIn(max = GroupedMaxWidth)) { key(page) { detail(page, up) { page = it } } }
        }
    }
}

/** One Settings page: the top bar (with back, unless the list is next to it) and its groups in a scrolling column. */
@Composable
fun SettingsPageScaffold(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    HfpsGroupedScaffold(topBar = { HfpsTopBar(title = title, onBack = onBack) }, modifier = modifier, content = content)
}

/** Settings › Appearance and language. */
@Composable
fun AppearanceSettingsScreen(
    state: SettingsUiState,
    onBack: (() -> Unit)?,
    onThemeMode: (ThemeMode) -> Unit,
    onPalette: (HfpsPalette) -> Unit,
    /** The in-app language (null = the system's), and its setter; the language shows when [onLanguage] is given. */
    language: String? = null,
    onLanguage: ((String?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    SettingsPageScaffold(stringResource(R.string.settings_appearance_title), onBack, modifier) {
        HfpsGroup {
            HfpsListRow(title = stringResource(R.string.settings_theme), supporting = { ThemeSegments(state.themeMode, onThemeMode) })
            HfpsListRow(title = stringResource(R.string.settings_palette), supporting = { PaletteSwatches(state.palette, onPalette) })
            if (onLanguage != null) {
                ChoiceRow(
                    title = stringResource(R.string.t_settings_language),
                    options = listOf(null, "en", "pt-BR"),
                    selected = language,
                    label = {
                        stringResource(
                            when (it) {
                                null -> R.string.language_system
                                "en" -> R.string.t_language_en
                                else -> R.string.t_language_pt_br
                            },
                        )
                    },
                    onSelect = onLanguage,
                    modifier = Modifier.testTag("settings-language"),
                )
            }
        }
    }
}

/** The theme as a three-part segmented control; one under the other with large fonts. */
@Composable
private fun ThemeSegments(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val c = HfpsTheme.colors
    val shape = HfpsTheme.shapes.control
    val segment: @Composable (ThemeMode, Modifier) -> Unit = { mode, modifier ->
        val on = mode == selected
        Box(
            modifier
                .heightIn(min = 48.dp)
                .clip(shape)
                .background(if (on) c.primary else c.card)
                .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(mode) }),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(themeName(mode)), style = HfpsTheme.typography.uiMedium, color = if (on) c.primaryForeground else c.cardForeground, textAlign = TextAlign.Center)
        }
    }
    val modes = listOf(ThemeMode.System, ThemeMode.Light, ThemeMode.Dark)
    val frame = Modifier.fillMaxWidth().padding(vertical = 8.dp).border(1.dp, c.hairline, shape).selectableGroup().testTag("settings-theme")
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(frame) { modes.forEach { segment(it, Modifier.fillMaxWidth()) } }
    } else {
        Row(frame) { modes.forEach { segment(it, Modifier.weight(1f)) } }
    }
}

/** The five palettes as swatches of their accent, a check on the chosen one; TalkBack reads their names. */
@Composable
private fun PaletteSwatches(selected: HfpsPalette, onSelect: (HfpsPalette) -> Unit) {
    val dark = HfpsTheme.colors.isDark
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).selectableGroup().testTag("settings-palette"), horizontalArrangement = Arrangement.SpaceBetween) {
        HfpsPalette.entries.forEach { palette ->
            val on = palette == selected
            val name = stringResource(paletteName(palette))
            val colors = hfpsColors(palette, dark, wideGamut = false)
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(palette) })
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(36.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                    if (on) Icon(PhosphorRegular.Check, contentDescription = null, tint = colors.primaryForeground, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** Settings › About. */
@Composable
fun AboutSettingsScreen(state: SettingsUiState, onBack: (() -> Unit)?, onOpenLicences: () -> Unit, modifier: Modifier = Modifier) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    SettingsPageScaffold(stringResource(R.string.settings_about), onBack, modifier) {
        HfpsGroup {
            HfpsListRow(title = stringResource(R.string.settings_version), value = state.version)
            HfpsListRow(
                title = stringResource(R.string.t_settings_source_code),
                mark = RowMark.External,
                onClick = { runCatching { uriHandler.openUri(REPOSITORY) } },
            )
            HfpsListRow(
                title = stringResource(R.string.settings_licence_group),
                value = stringResource(R.string.licence_agpl3),
                mark = RowMark.External,
                onClick = { runCatching { uriHandler.openUri("$REPOSITORY/blob/main/LICENSE") } },
            )
            HfpsListRow(
                title = stringResource(R.string.settings_licences),
                mark = RowMark.Screen,
                onClick = onOpenLicences,
                modifier = Modifier.testTag("settings-licences"),
            )
        }
    }
}

/** Hoard's repository (Hoard 1's Settings › About links). */
const val REPOSITORY = "https://github.com/henriquefps/hoard"

fun themeName(mode: ThemeMode): Int = when (mode) {
    ThemeMode.System -> R.string.theme_system
    ThemeMode.Light -> R.string.theme_light
    ThemeMode.Dark -> R.string.theme_dark
}

fun paletteName(palette: HfpsPalette): Int = when (palette) {
    HfpsPalette.Blue -> R.string.palette_blue
    HfpsPalette.Olive -> R.string.palette_olive
    HfpsPalette.Violet -> R.string.palette_violet
    HfpsPalette.Rose -> R.string.palette_rose
    HfpsPalette.Graphite -> R.string.palette_graphite
}
