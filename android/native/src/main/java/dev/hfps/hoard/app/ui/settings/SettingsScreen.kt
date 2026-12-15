package dev.hfps.hoard.app.ui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.hfps.hoard.app.R
import dev.hfps.hoard.designsystem.components.HfpsChoiceRow
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsGroupedScaffold
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.HfpsTopBar
import dev.hfps.hoard.designsystem.components.RowMark
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsPalette
import dev.hfps.hoard.designsystem.theme.ThemeMode

/**
 * The parts of Settings (Hoard 2.9.0, docs/design/settings-2026-11): the Settings screen lists them, each opens its
 * own screen. [id] is the navigation argument (`SettingsPageRoute`).
 */
enum class SettingsPage(val id: String, val title: Int, val summary: Int?, val icon: () -> ImageVector) {
    Server("server", R.string.server_section, R.string.settings_server_summary, { PhosphorRegular.LockSimple }),
    BackupFolders("backup", R.string.settings_backup_title, R.string.settings_backup_summary, { PhosphorRegular.UploadSimple }),
    Storage("storage", R.string.settings_storage_title, R.string.settings_storage_summary, { PhosphorRegular.Database }),
    Appearance("appearance", R.string.settings_appearance_title, R.string.settings_appearance_summary, { PhosphorRegular.Palette }),
    Browsing("browsing", R.string.settings_browsing_title, R.string.settings_browsing_summary, { PhosphorRegular.FolderSimple }),
    Trash("trash", R.string.trash_title, null, { PhosphorRegular.Trash }),
    Culling("culling", R.string.t_settings_culling, R.string.settings_culling_summary, { PhosphorRegular.Images }),
    About("about", R.string.settings_about, R.string.settings_about_summary, { PhosphorRegular.ShieldCheck }),
    ;

    companion object {
        fun of(id: String): SettingsPage = entries.firstOrNull { it.id == id } ?: Server
    }
}

/** The groups of the Settings list: each a few of its parts under an eyebrow. */
private val SETTINGS_GROUPS = listOf(
    R.string.settings_group_library to listOf(SettingsPage.Server, SettingsPage.BackupFolders, SettingsPage.Storage),
    R.string.settings_group_app to listOf(SettingsPage.Appearance, SettingsPage.Browsing, SettingsPage.Trash, SettingsPage.Culling),
    null to listOf(SettingsPage.About),
)

/** Settings: the list of its parts in groups, each opening its own screen ([onOpen]). */
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpen: (SettingsPage) -> Unit, modifier: Modifier = Modifier) {
    SettingsPageScaffold(stringResource(R.string.settings_title), onBack, modifier, intro = stringResource(R.string.settings_intro)) {
        SETTINGS_GROUPS.forEach { (title, pages) ->
            HfpsGroup(title = title?.let { stringResource(it) }) {
                pages.forEach { page ->
                    HfpsListRow(
                        title = stringResource(page.title),
                        subtitle = page.summary?.let { stringResource(it) },
                        icon = page.icon(),
                        mark = RowMark.Screen,
                        onClick = { onOpen(page) },
                        modifier = Modifier.testTag("settings-page-${page.id}"),
                    )
                }
            }
        }
    }
}

/** One Settings screen: the top bar with back, the page's [intro] and its groups in a scrolling column. */
@Composable
fun SettingsPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    intro: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    HfpsGroupedScaffold(topBar = { HfpsTopBar(title = title, onBack = onBack) }, modifier = modifier, intro = intro, content = content)
}

/**
 * A single choice as its own group: the eyebrow [title], one [HfpsChoiceRow] per option (the check on [selected])
 * and an optional [footnote].
 */
@Composable
fun <T> ChoiceGroup(
    title: String?,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    footnote: String? = null,
    detail: @Composable (T) -> String? = { null },
    enabled: Boolean = true,
) {
    HfpsGroup(modifier = modifier, title = title, footnote = footnote, cardModifier = Modifier.selectableGroup()) {
        options.forEach { option ->
            HfpsChoiceRow(
                label = label(option),
                detail = detail(option),
                selected = option == selected,
                onSelect = { if (enabled) onSelect(option) },
            )
        }
    }
}

/** Settings › Appearance and language: theme, palette and the in-app language, each a group of choices. */
@Composable
fun AppearanceSettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onPalette: (HfpsPalette) -> Unit,
    /** The in-app language (null = the system's), and its setter; the language shows when [onLanguage] is given. */
    language: String? = null,
    onLanguage: ((String?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    SettingsPageScaffold(stringResource(R.string.settings_appearance_title), onBack, modifier, intro = stringResource(R.string.settings_appearance_intro)) {
        ChoiceGroup(
            title = stringResource(R.string.settings_theme),
            options = listOf(ThemeMode.System, ThemeMode.Light, ThemeMode.Dark),
            selected = state.themeMode,
            label = { stringResource(themeName(it)) },
            onSelect = onThemeMode,
            modifier = Modifier.testTag("settings-theme"),
        )
        ChoiceGroup(
            title = stringResource(R.string.settings_palette),
            options = HfpsPalette.entries,
            selected = state.palette,
            label = { stringResource(paletteName(it)) },
            onSelect = onPalette,
            modifier = Modifier.testTag("settings-palette"),
        )
        if (onLanguage != null) {
            ChoiceGroup(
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

/** Settings › About: the version, the licence and its links, the open source licences. */
@Composable
fun AboutSettingsScreen(state: SettingsUiState, onBack: () -> Unit, onOpenLicences: () -> Unit, modifier: Modifier = Modifier) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    SettingsPageScaffold(stringResource(R.string.settings_about), onBack, modifier, intro = stringResource(R.string.settings_about_intro)) {
        HfpsGroup {
            HfpsListRow(title = stringResource(R.string.settings_version), value = state.version)
        }
        HfpsGroup(title = stringResource(R.string.settings_licence_group), footnote = stringResource(R.string.t_settings_about_body)) {
            HfpsListRow(
                title = stringResource(R.string.t_settings_source_code),
                subtitle = REPOSITORY.removePrefix("https://"),
                icon = PhosphorRegular.FileCode,
                mark = RowMark.External,
                onClick = { runCatching { uriHandler.openUri(REPOSITORY) } },
            )
            HfpsListRow(
                title = stringResource(R.string.t_settings_license),
                icon = PhosphorRegular.ShieldCheck,
                mark = RowMark.External,
                onClick = { runCatching { uriHandler.openUri("$REPOSITORY/blob/main/LICENSE") } },
            )
            HfpsListRow(
                title = stringResource(R.string.settings_licences),
                subtitle = stringResource(R.string.settings_licences_subtitle),
                icon = PhosphorRegular.Scroll,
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
