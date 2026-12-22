package dev.hfps.hoard.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.hfps.hoard.app.AppContainer
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.data.AppSettings
import dev.hfps.hoard.app.data.FilesSettings
import dev.hfps.hoard.app.files.SortKey
import dev.hfps.hoard.app.files.SortOrder
import dev.hfps.hoard.app.transfers.CONFLICT_POLICIES
import dev.hfps.hoard.app.ui.common.conflictText
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.app.ui.storage.StorageAccessIntents
import dev.hfps.hoard.app.ui.storage.rememberStoragePermission
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsSwitchRow
import kotlinx.coroutines.launch

/*
 * Hoard 1's Settings for the Files side (SettingsPage.tsx), on the same `settings` rows: browsing and transfers, and the
 * phone's storage access (Settings › Backup and phone folders).
 */

/** Settings › Browsing and transfers, bound to the app's settings. */
@Composable
fun BrowsingSettingsScreen(container: AppContainer, onBack: (() -> Unit)?) {
    val settings by container.appSettings.files.collectAsState(initial = FilesSettings())
    SettingsPageScaffold(stringResource(R.string.settings_browsing_title), onBack) {
        BrowsingSettingsContent(settings, container.appSettings)
    }
}

/** Field and direction are one choice ("Name, A to Z"). */
private val SORT_ORDERS = SortKey.entries.flatMap { listOf(SortOrder(it, true), SortOrder(it, false)) }

private fun sortOrderText(order: SortOrder): Int = when (order.key) {
    SortKey.Name -> if (order.ascending) R.string.settings_sort_name_asc else R.string.settings_sort_name_desc
    SortKey.Size -> if (order.ascending) R.string.settings_sort_size_asc else R.string.settings_sort_size_desc
    SortKey.Modified -> if (order.ascending) R.string.settings_sort_modified_asc else R.string.settings_sort_modified_desc
}

/** Hidden files, the default sort, the conflict default and the address timeout. */
@Composable
fun BrowsingSettingsContent(settings: FilesSettings, store: AppSettings?) {
    val scope = rememberCoroutineScope()
    HfpsGroup {
        HfpsSwitchRow(
            title = stringResource(R.string.t_settings_show_hidden),
            checked = settings.showHiddenFiles,
            onCheckedChange = { v -> scope.launch { store?.setShowHidden(v) } },
        )
        ChoiceRow(
            title = stringResource(R.string.t_settings_default_sort),
            options = SORT_ORDERS,
            selected = settings.defaultSort,
            label = { stringResource(sortOrderText(it)) },
            hint = stringResource(R.string.t_settings_folders_first),
            onSelect = { order -> scope.launch { store?.setDefaultSort(order) } },
            modifier = Modifier.testTag("settings-sort"),
        )
        ChoiceRow(
            title = stringResource(R.string.t_settings_default_conflict),
            options = CONFLICT_POLICIES,
            selected = settings.defaultConflict,
            label = { stringResource(conflictText(it)) },
            detail = { if (it == "rename") stringResource(R.string.t_conflict_rename_hint) else null },
            onSelect = { policy -> scope.launch { store?.setDefaultConflict(policy) } },
            modifier = Modifier.testTag("settings-conflict"),
        )
        ChoiceRow(
            title = stringResource(R.string.t_settings_probe_timeout),
            options = AppSettings.PROBE_TIMEOUTS,
            selected = settings.probeTimeoutMs,
            label = { ms -> stringResource(R.string.t_settings_seconds, formatNumber(ms / 1000.0, locale())) },
            hint = stringResource(R.string.t_settings_probe_timeout_hint),
            onSelect = { ms -> scope.launch { store?.setProbeTimeout(ms) } },
            modifier = Modifier.testTag("settings-probe-timeout"),
        )
    }
}

/** All files access: its state, read again when the user comes back from Android's settings. */
@Composable
fun StorageAccessRow() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(StorageAccessIntents.granted(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = StorageAccessIntents.granted(context) }
    val ask = rememberStoragePermission { granted = StorageAccessIntents.granted(context) }
    AccessRow(
        title = stringResource(R.string.t_settings_storage_access),
        allowed = granted,
        explanation = stringResource(if (granted) R.string.t_settings_storage_granted else R.string.t_settings_storage_denied),
        onOpen = ask,
        modifier = Modifier.testTag("settings-storage-access"),
    )
}
