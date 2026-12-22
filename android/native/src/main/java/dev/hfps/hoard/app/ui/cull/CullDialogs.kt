package dev.hfps.hoard.app.ui.cull

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import dev.hfps.hoard.app.AppContainer
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.cull.BURST_GAPS_MS
import dev.hfps.hoard.app.cull.CopyFiles
import dev.hfps.hoard.app.cull.CopyFolder
import dev.hfps.hoard.app.cull.CopyPicksOptions
import dev.hfps.hoard.app.cull.CullView
import dev.hfps.hoard.app.cull.CullViewModel
import dev.hfps.hoard.app.cull.Sensitivity
import dev.hfps.hoard.app.cull.copyTargetPath
import dev.hfps.hoard.app.cull.files
import dev.hfps.hoard.app.cull.planCopy
import dev.hfps.hoard.app.cull.planTrashRejects
import dev.hfps.hoard.app.ui.trash.MoveToTrashDialog
import dev.hfps.hoard.app.ui.trash.TrashRequest
import dev.hfps.hoard.app.data.CullSettings
import dev.hfps.hoard.app.files.BrowseLocation
import dev.hfps.hoard.app.files.FileService
import dev.hfps.hoard.app.files.LocationKind
import dev.hfps.hoard.app.files.isValidName
import dev.hfps.hoard.app.route.errorCodeOf
import dev.hfps.hoard.app.transfers.FolderPlace
import dev.hfps.hoard.app.transfers.PickedEntry
import dev.hfps.hoard.app.transfers.TREE_LOCATION_ID
import dev.hfps.hoard.app.transfers.TransferPlace
import dev.hfps.hoard.app.ui.common.ConfirmDialog
import dev.hfps.hoard.app.ui.common.HoardDialog
import dev.hfps.hoard.app.ui.common.LocalToaster
import dev.hfps.hoard.app.ui.common.bytes
import dev.hfps.hoard.app.ui.common.errorTitle
import dev.hfps.hoard.app.ui.common.fieldColors
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.app.ui.transfers.DestinationPicker
import dev.hfps.hoard.app.ui.transfers.TransferIntent
import dev.hfps.hoard.app.ui.transfers.rememberStartTransfer
import dev.hfps.hoard.data.CullDestinationEntity
import dev.hfps.hoard.data.legacy.isoNow
import dev.hfps.hoard.designsystem.components.Eyebrow
import dev.hfps.hoard.designsystem.components.HfpsBottomSheet
import dev.hfps.hoard.designsystem.components.HfpsChip
import dev.hfps.hoard.designsystem.components.HfpsChoiceRow
import dev.hfps.hoard.designsystem.components.PrimaryButton
import dev.hfps.hoard.designsystem.components.SecondaryButton
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.smb.ErrorCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import dev.hfps.hoard.app.ui.settings.ChoiceRow
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsSwitchRow
import dev.hfps.hoard.designsystem.components.HfpsSheetActions
import androidx.compose.foundation.selection.selectableGroup
import dev.hfps.hoard.designsystem.components.HfpsIntro
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.RowMark

// --- Assist settings ----------------------------------------------------------------------------------------------

/** Blur and eyes sensitivity, the burst gap and the sidecars (the culling page's sheet and Settings › Culling). */
@Composable
fun AssistSettingsFields(container: AppContainer) {
    val settings by container.appSettings.cull.collectAsState(initial = CullSettings())
    val scope = rememberCoroutineScope()
    val s = container.appSettings
    HfpsGroup {
        ChoiceRow(
            title = stringResource(R.string.t_cull_assist_blur_setting),
            options = Sensitivity.entries,
            selected = settings.blur,
            label = { stringResource(sensitivityText(it)) },
            hint = stringResource(R.string.t_cull_assist_blur_hint),
            onSelect = { scope.launch { s.setCullBlur(it) } },
            modifier = Modifier.testTag("assist-blur"),
        )
        ChoiceRow(
            title = stringResource(R.string.t_cull_assist_eyes_setting),
            options = Sensitivity.entries,
            selected = settings.eyes,
            label = { stringResource(sensitivityText(it)) },
            hint = stringResource(R.string.t_cull_assist_eyes_hint),
            onSelect = { scope.launch { s.setCullEyes(it) } },
            modifier = Modifier.testTag("assist-eyes"),
        )
        ChoiceRow(
            title = stringResource(R.string.t_cull_assist_burst_gap),
            options = BURST_GAPS_MS,
            selected = settings.burstGapMs,
            label = { ms -> stringResource(R.string.t_cull_assist_seconds, formatNumber(ms / 1000.0, locale())) },
            hint = stringResource(R.string.t_cull_assist_burst_gap_hint),
            onSelect = { scope.launch { s.setCullBurstGap(it) } },
            modifier = Modifier.testTag("assist-burst-gap"),
        )
        // Only "Export XMP" writes sidecars (ADR 0011 amendment); this names the ones it creates.
        HfpsSwitchRow(
            title = stringResource(R.string.t_cull_xmp_hidden),
            subtitle = if (settings.xmpHidden) stringResource(R.string.settings_xmp_hidden_warning) else null,
            checked = settings.xmpHidden,
            onCheckedChange = { scope.launch { s.setCullXmpHidden(it) } },
            modifier = Modifier.testTag("cull-xmp-hidden"),
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AssistSettingsSheet(container: AppContainer, onDismiss: () -> Unit) {
    HfpsBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.t_cull_assist_settings_title),
        subtitle = stringResource(R.string.t_cull_assist_settings_hint),
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { AssistSettingsFields(container) }
        HfpsSheetActions { PrimaryButton(stringResource(R.string.t_common_done), onDismiss) }
    }
}

// --- Copy picks ---------------------------------------------------------------------------------------------------

/** A chosen destination of "Copy picks" (remembered per source location in `cull_destinations`). */
private data class CopyDestination(val place: TransferPlace, val path: String, val label: String)

/**
 * "Copy picks to…" (ADR 0008, CopyPicksDialog.tsx): where (any location, through the transfer engine's destination
 * picker; the last destination of this source is remembered), which files of a pair, and the folder name. With "Save
 * ratings next to photos" on, each copied shot's sidecar carries its stars and pick at the destination (ADR 0011).
 * The copy is one job of the one transfer engine (copyPicks.ts): its progress, conflicts and retries are the engine's.
 */
@Composable
fun CopyPicksDialog(container: AppContainer, vm: CullViewModel, view: CullView, location: BrowseLocation, onDismiss: () -> Unit, onTransfers: () -> Unit) {
    val res = androidx.compose.ui.platform.LocalResources.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val start = rememberStartTransfer(onTransfers)
    val sourcePath = vm.key.path
    var destination by remember { mutableStateOf<CopyDestination?>(null) }
    var conflict by remember { mutableStateOf<String?>(null) }
    var options by remember { mutableStateOf(CopyPicksOptions()) }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val row = container.database.cull().destination(vm.key.locationId, vm.key.share) ?: return@LaunchedEffect
        val saved = runCatching { JSONObject(row.options) }.getOrNull() ?: JSONObject()
        destination = CopyDestination(TransferPlace(row.locationId, row.share.ifEmpty { null }, saved.optString("treeUri").ifEmpty { null }), row.path, row.label ?: row.path)
        conflict = saved.optString("conflict").ifEmpty { null }
        options = CopyPicksOptions(
            files = CopyFiles.entries.firstOrNull { it.id == saved.optString("files") } ?: CopyFiles.Both,
            folder = CopyFolder.entries.firstOrNull { it.id == saved.optString("folder") } ?: CopyFolder.Keep,
            subfolder = saved.optString("subfolder").ifEmpty { null },
        )
    }

    val plan = remember(view.core.shots, view.core.decisions, options.files) { planCopy(view.core.shots, view.core.decisions, options.files) }
    val isTree = destination?.place?.locationId == TREE_LOCATION_ID
    val effective = if (isTree) options.copy(folder = CopyFolder.None) else options
    val targetPath = destination?.let { copyTargetPath(it.path, sourcePath, effective) }.orEmpty()
    val sourceName = sourcePath.split('/').lastOrNull { it.isNotEmpty() }
    val subfolder = when (effective.folder) {
        CopyFolder.Keep -> sourceName
        CopyFolder.New -> effective.subfolder?.trim()
        CopyFolder.None -> null
    }
    val subfolderInvalid = effective.folder == CopyFolder.New && !isValidName(options.subfolder.orEmpty().trim())

    fun run() {
        val dest = destination ?: return
        busy = true
        scope.launch {
            try {
                val policy = conflict ?: container.appSettings.files.first().defaultConflict
                container.database.cull().putDestination(
                    CullDestinationEntity(
                        sourceLocationId = vm.key.locationId,
                        sourceShare = vm.key.share,
                        locationId = dest.place.locationId,
                        share = dest.place.share.orEmpty(),
                        path = dest.path,
                        label = dest.label,
                        options = JSONObject().apply {
                            put("files", options.files.id)
                            put("folder", options.folder.id)
                            options.subfolder?.let { put("subfolder", it) }
                            dest.place.treeUri?.let { put("treeUri", it) }
                            put("conflict", policy)
                        }.toString(),
                        updatedAt = isoNow(),
                    ),
                )
                var path = dest.path
                val sub = subfolder?.trim()?.takeIf { it.isNotEmpty() }
                if (sub != null && !isTree) {
                    // The engine creates the folders it copies, not the one it copies into.
                    val target = destinationLocation(container, dest.place) ?: throw dev.hfps.hoard.smb.HoardSmbException(ErrorCode.NOT_FOUND, "Destination not found")
                    try {
                        container.files.run(target) { fs, _ -> fs.createFolder(dest.path, sub) }
                    } catch (e: Throwable) {
                        if (errorCodeOf(e) != ErrorCode.ALREADY_EXISTS) throw e
                    }
                    path = if (dest.path.isEmpty()) sub else "${dest.path}/$sub"
                }
                // 2.2.0: no automatic sidecars with the copies ("Export XMP" writes them on demand, ADR 0011).
                val entries = plan.items.map { PickedEntry(it.file.path, it.file.name, false, it.file.size) }
                val label = if (sub != null) "${dest.label} › $sub" else dest.label
                val sourcePlace = TransferPlace(vm.key.locationId, vm.key.share.ifEmpty { null })
                if (start("copy", sourcePlace, entries, FolderPlace(dest.place, path), label, policy)) onDismiss()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                toaster.show(res.getString(R.string.t_transfer_start_failed) + "\n" + res.getString(errorTitle(errorCodeOf(e))), long = true)
            } finally {
                busy = false
            }
        }
    }

    if (picking) {
        DestinationPicker(
            intent = TransferIntent.Copy,
            count = plan.items.size,
            source = FolderPlace(TransferPlace(vm.key.locationId, vm.key.share.ifEmpty { null }), sourcePath),
            entries = plan.items.map { PickedEntry(it.file.path, it.file.name, false, it.file.size) },
            onDismiss = { picking = false },
            onPick = { place, label, policy ->
                destination = CopyDestination(place.place, place.path, label)
                conflict = policy
                picking = false
            },
            titleText = stringResource(R.string.t_cull_copy_destination),
            actionText = stringResource(R.string.t_cull_copy_use_folder),
        )
        return
    }

    val loc = locale()
    HoardDialog(
        title = stringResource(R.string.t_cull_copy_title),
        onDismiss = { if (!busy) onDismiss() },
        confirm = {
            PrimaryButton(
                pluralStringResource(R.plurals.t_cull_copy_start, plan.items.size, plan.items.size.toString()),
                ::run,
                Modifier.testTag("copy-start"),
                enabled = destination != null && plan.items.isNotEmpty() && !subfolderInvalid && !busy,
            )
        },
        dismiss = { SecondaryButton(stringResource(R.string.t_common_cancel), onDismiss, enabled = !busy) },
    ) {
        HfpsIntro(pluralStringResource(R.plurals.t_cull_copy_summary, plan.items.size, formatNumber(plan.shots, loc), formatNumber(plan.items.size, loc), bytes(plan.bytes)))
        HfpsGroup(title = stringResource(R.string.t_cull_copy_destination)) {
            HfpsListRow(
                title = destination?.label ?: stringResource(R.string.t_cull_copy_choose_destination),
                subtitle = destination?.let { "/$targetPath" },
                icon = PhosphorRegular.FolderSimple,
                mark = RowMark.Screen,
                onClick = { picking = true },
                modifier = Modifier.testTag("copy-destination"),
            )
        }
        HfpsGroup(
            title = stringResource(R.string.t_cull_copy_files),
            footnote = if (plan.fallbacks > 0) pluralStringResource(if (options.files == CopyFiles.Raw) R.plurals.t_cull_copy_fallback_raw else R.plurals.t_cull_copy_fallback_jpeg, plan.fallbacks, plan.fallbacks.toString()) else null,
            cardModifier = Modifier.selectableGroup(),
        ) {
            CopyFiles.entries.forEach { f ->
                HfpsChoiceRow(
                    stringResource(
                        when (f) {
                            CopyFiles.Both -> R.string.t_cull_copy_files_both
                            CopyFiles.Raw -> R.string.t_cull_copy_files_raw
                            CopyFiles.Jpeg -> R.string.t_cull_copy_files_jpeg
                        },
                    ),
                    options.files == f,
                    { options = options.copy(files = f) },
                )
            }
        }
        HfpsGroup(title = stringResource(R.string.t_cull_copy_folder), cardModifier = Modifier.selectableGroup()) {
            CopyFolder.entries.forEach { f ->
                HfpsChoiceRow(
                    when (f) {
                        CopyFolder.Keep -> stringResource(R.string.t_cull_copy_folder_keep, sourceName ?: "/")
                        CopyFolder.New -> stringResource(R.string.t_cull_copy_folder_new)
                        CopyFolder.None -> stringResource(R.string.t_cull_copy_folder_none)
                    },
                    effective.folder == f,
                    { if (!isTree) options = options.copy(folder = f) },
                )
            }
        }
        if (options.folder == CopyFolder.New && !isTree) {
            OutlinedTextField(
                value = options.subfolder.orEmpty(),
                onValueChange = { options = options.copy(subfolder = it) },
                label = { Text(stringResource(R.string.t_cull_copy_subfolder_name)) },
                singleLine = true,
                isError = subfolderInvalid && options.subfolder.orEmpty().isNotEmpty(),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

/** The location a destination place names (for making the subfolder). */
private suspend fun destinationLocation(container: AppContainer, place: TransferPlace): BrowseLocation? {
    val machines = container.database.machines().observeAll().first()
    val volumes = container.volumes.observe().first()
    return FileService.resolve(place.locationId, place.share, machines, volumes, "", "")
}

// --- Move rejects to trash (ADR 0023) ---------------------------------------------------------------------------

/**
 * "Move rejects to trash": every file of every rejected shot and its sidecars go to the location's trash after a
 * confirmation that says how many, how much and where ([MoveToTrashDialog]); "Delete permanently" is offered only for
 * shots the trash cannot take. Trashed shots leave the grid but keep their decision rows (a restored shot opens with
 * its decision); shots deleted permanently are forgotten, as before.
 */
@Composable
fun TrashRejectsDialog(container: AppContainer, vm: CullViewModel, view: CullView, location: BrowseLocation, onDismiss: () -> Unit) {
    val plan = remember(view.core.shots, view.core.decisions) { planTrashRejects(view.core.shots, view.core.decisions) }
    val request = remember(plan) { TrashRequest(location, vm.key.path, plan.paths) }
    MoveToTrashDialog(container, request, onDismiss = onDismiss, onDone = { done ->
        val ids = { units: List<dev.hfps.hoard.app.trash.TrashUnit> -> units.mapNotNull { it.stem }.filter { it in plan.shots } }
        // The view model's scope: the dialog leaves the composition right after.
        vm.viewModelScope.launch {
            vm.hideShots(ids(done.trashed))
            vm.removeShots(ids(done.deleted))
        }
    })
}
