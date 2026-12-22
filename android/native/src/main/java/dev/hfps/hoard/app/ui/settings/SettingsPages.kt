package dev.hfps.hoard.app.ui.settings

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hfps.hoard.app.AppContainer
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.data.AppLanguage
import dev.hfps.hoard.app.data.AppSettings
import dev.hfps.hoard.app.ui.backup.backupState
import dev.hfps.hoard.app.ui.browse.findActivity
import dev.hfps.hoard.app.ui.common.bytes
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.app.ui.cull.AssistSettingsFields
import dev.hfps.hoard.app.ui.server.MappedFolders
import dev.hfps.hoard.app.ui.server.PhoneFoldersSection
import dev.hfps.hoard.app.ui.server.ServerSettingsSection
import dev.hfps.hoard.app.ui.trash.TrashSettingsSection
import dev.hfps.hoard.designsystem.components.DialogMinWidth
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.RowMark
import kotlinx.coroutines.launch

/*
 * Settings bound to the app (ADR 0026 E). Appearance and About are in SettingsScreen.kt, Browsing and transfers in
 * FilesSettingsSection.kt, Cache and storage in StorageSettings.kt.
 */

/** The screens of the app that Settings leads to. */
class SettingsNav(
    val pair: () -> Unit,
    val compress: () -> Unit,
    val backup: () -> Unit,
    val trash: () -> Unit,
    val licences: () -> Unit,
)

/**
 * Settings: on a phone its list ([page] null) or one page; from 840 dp the list next to the page, the first one when
 * none is asked for. [onOpen] opens a page over this one (phones), [onBack] goes back one screen, [onClose] leaves
 * Settings.
 */
@Composable
fun SettingsHost(
    container: AppContainer,
    viewModel: SettingsViewModel,
    page: SettingsPage?,
    nav: SettingsNav,
    onOpen: (SettingsPage) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Counts what the storage page cleared, so the list next to it adds up again.
    var cleared by remember { mutableIntStateOf(0) }
    BoxWithConstraints {
        when {
            maxWidth >= DialogMinWidth -> SettingsPanes(settingsValues(container, state, cleared), page ?: SettingsPage.Server, onClose) { shown, back, open ->
                SettingsPageContent(container, viewModel, state, shown, nav, open, back) { cleared++ }
            }
            page == null -> SettingsScreen(settingsValues(container, state, cleared), onBack, onOpen)
            else -> SettingsPageContent(container, viewModel, state, page, nav, onOpen, onBack) { cleared++ }
        }
    }
}

/** What each page of the list is set to, where one value sums it up. */
@Composable
private fun settingsValues(container: AppContainer, state: SettingsUiState, cleared: Int): Map<SettingsPage, String> {
    val account by container.gallery.account.collectAsState(initial = null)
    val days by container.appSettings.trashAutoEmptyDays.collectAsState(initial = AppSettings.TRASH_AUTO_EMPTY_DEFAULT)
    val stored by produceState<Stored?>(null, cleared) { value = storedNow(container) }
    val backup = backupState(container)
    return buildMap {
        put(SettingsPage.Server, account?.let { it.serverName ?: "hoard-server" } ?: stringResource(R.string.settings_server_none))
        backup?.let { put(SettingsPage.BackupFolders, it) }
        stored?.takeIf { it.bytes > 0 }?.let { put(SettingsPage.Storage, bytes(it.bytes)) }
        put(SettingsPage.Appearance, stringResource(themeName(state.themeMode)))
        put(SettingsPage.Trash, if (days == 0) stringResource(R.string.trash_settings_never) else stringResource(R.string.settings_trash_days, days))
        put(SettingsPage.About, state.version)
    }
}

@Composable
private fun SettingsPageContent(
    container: AppContainer,
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    page: SettingsPage,
    nav: SettingsNav,
    onOpen: (SettingsPage) -> Unit,
    onBack: (() -> Unit)?,
    onCleared: () -> Unit,
) {
    when (page) {
        SettingsPage.Server -> ServerSettingsScreen(container, onBack, nav.pair, nav.compress, onMappedFolders = { onOpen(SettingsPage.MappedFolders) })
        SettingsPage.BackupFolders -> BackupFoldersSettingsScreen(container, onBack, nav.backup, onPhoneFolders = { onOpen(SettingsPage.PhoneFolders) })
        SettingsPage.Storage -> StorageSettingsScreen(container, onBack, onCleared)
        SettingsPage.Appearance -> {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            AppearanceSettingsScreen(
                state = state,
                onBack = onBack,
                onThemeMode = viewModel::setThemeMode,
                onPalette = viewModel::setPalette,
                language = remember { AppLanguage.current(context) },
                onLanguage = { tag ->
                    scope.launch { container.settingsStore.putString("language", tag ?: "") }
                    AppLanguage.set(context.findActivity() ?: context, tag)
                },
            )
        }
        SettingsPage.Browsing -> BrowsingSettingsScreen(container, onBack)
        SettingsPage.Trash -> TrashSettingsScreen(container, onBack, nav.trash)
        SettingsPage.Culling -> CullingSettingsScreen(container, onBack)
        SettingsPage.About -> AboutSettingsScreen(state, onBack, nav.licences)
        SettingsPage.MappedFolders -> MappedFoldersScreen(container, onBack)
        SettingsPage.PhoneFolders -> PhoneFoldersScreen(container, onBack)
    }
}

/** Settings › Photo server. */
@Composable
fun ServerSettingsScreen(container: AppContainer, onBack: (() -> Unit)?, onPair: () -> Unit, onCompress: () -> Unit, onMappedFolders: () -> Unit) {
    SettingsPageScaffold(stringResource(R.string.server_section), onBack) {
        ServerSettingsSection(container, onPair, onCompress, onMappedFolders)
    }
}

/** Settings › Photo server › Mapped folders. */
@Composable
fun MappedFoldersScreen(container: AppContainer, onBack: (() -> Unit)?) {
    SettingsPageScaffold(stringResource(R.string.server_mapped_folders), onBack) { MappedFolders(container) }
}

/** Settings › Backup and phone folders: the phone backup (while paired), phone folders, all files access. */
@Composable
fun BackupFoldersSettingsScreen(container: AppContainer, onBack: (() -> Unit)?, onBackup: () -> Unit, onPhoneFolders: () -> Unit) {
    val backup = backupState(container)
    val folders by container.gallery.db.device().observeFolders().collectAsState(initial = emptyList())
    SettingsPageScaffold(stringResource(R.string.settings_backup_title), onBack) {
        HfpsGroup {
            if (backup != null) {
                HfpsListRow(
                    title = stringResource(R.string.backup_title),
                    value = backup,
                    mark = RowMark.Screen,
                    onClick = onBackup,
                    modifier = Modifier.testTag("settings-backup"),
                )
            }
            HfpsListRow(
                title = stringResource(R.string.server_device_folders),
                value = if (folders.isEmpty()) {
                    stringResource(R.string.settings_folders_default)
                } else {
                    pluralStringResource(R.plurals.settings_folders_added, folders.size, formatNumber(folders.size, locale()))
                },
                mark = RowMark.Screen,
                onClick = onPhoneFolders,
                modifier = Modifier.testTag("settings-phone-folders"),
            )
            StorageAccessRow()
        }
    }
}

/** Settings › Backup and phone folders › Phone folders. */
@Composable
fun PhoneFoldersScreen(container: AppContainer, onBack: (() -> Unit)?) {
    SettingsPageScaffold(stringResource(R.string.server_device_folders), onBack) { PhoneFoldersSection(container) }
}

/** Settings › Trash. */
@Composable
fun TrashSettingsScreen(container: AppContainer, onBack: (() -> Unit)?, onOpenTrash: () -> Unit) {
    SettingsPageScaffold(stringResource(R.string.trash_title), onBack) { TrashSettingsSection(container, onOpenTrash) }
}

/** Settings › Culling: the assist's sensitivities, the burst gap, hidden XMP sidecars. */
@Composable
fun CullingSettingsScreen(container: AppContainer, onBack: (() -> Unit)?) {
    SettingsPageScaffold(stringResource(R.string.t_settings_culling), onBack) { AssistSettingsFields(container) }
}
