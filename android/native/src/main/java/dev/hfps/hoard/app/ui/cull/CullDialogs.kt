package dev.hfps.hoard.app.ui.cull

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import dev.hfps.hoard.app.cull.missingFrom
import dev.hfps.hoard.app.cull.listCopyFolders
import dev.hfps.hoard.app.cull.planTrash
import dev.hfps.hoard.app.cull.AssistFilter
import dev.hfps.hoard.app.cull.CopyFolders
import dev.hfps.hoard.app.cull.CopyJobs
import dev.hfps.hoard.app.cull.CullKey
import dev.hfps.hoard.app.cull.CullSort
import dev.hfps.hoard.app.cull.Shot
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
import dev.hfps.hoard.app.transfers.sameFolder
import dev.hfps.hoard.app.ui.common.ConfirmDialog
import dev.hfps.hoard.app.ui.common.HoardDialog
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
import kotlinx.coroutines.delay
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
import dev.hfps.hoard.designsystem.components.RowPadding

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

// --- Filters ------------------------------------------------------------------------------------------------------

/** What the chips do not hold (ADR 0026 B): stars, analysis, the order and the stacks. Applied as they change. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CullFilterSheet(view: CullView, vm: CullViewModel, onDismiss: () -> Unit) {
    val controls = view.controls
    HfpsBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.testTag("cull-filter-sheet"), title = stringResource(R.string.gallery_filters)) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            @Composable
            fun Section(title: Int, content: @Composable () -> Unit) {
                Eyebrow(stringResource(title), Modifier.padding(start = RowPadding, end = RowPadding, top = 20.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
            }
            Section(R.string.t_cull_filter_stars) {
                HfpsChip(stringResource(R.string.t_cull_filter_any_stars), controls.filter.minStars == 0, { vm.setFilter(controls.filter.copy(minStars = 0)) })
                (1..5).forEach { n ->
                    HfpsChip(if (n < 5) "$n+" else "5", controls.filter.minStars == n, { vm.setFilter(controls.filter.copy(minStars = n)) }, Modifier.testTag("cull-stars-$n"), icon = PhosphorRegular.Star)
                }
            }
            Section(R.string.t_cull_assist_filter_label) {
                AssistFilter.ALL.forEach { f ->
                    val label = stringResource(assistFilterText(f))
                    HfpsChip(if (f == AssistFilter.Any) label else label + " " + formatNumber(view.assistCounts[f] ?: 0, locale()), controls.assistFilter == f, { vm.setAssistFilter(f) })
                }
            }
            Section(R.string.t_cull_assist_sort_label) {
                HfpsChip(stringResource(R.string.t_cull_assist_sort_time), controls.sort == CullSort.Time, { vm.setSort(CullSort.Time) })
                HfpsChip(stringResource(R.string.t_cull_assist_sort_sharpness), controls.sort == CullSort.Sharpness, { vm.setSort(CullSort.Sharpness) })
            }
            // Sorted by sharpness, a burst's frames are apart: nothing to stack.
            if (controls.sort == CullSort.Time) {
                HfpsGroup { HfpsSwitchRow(stringResource(R.string.t_cull_assist_stack), controls.stack, vm::setStack, Modifier.testTag("cull-stack")) }
            }
        }
        HfpsSheetActions {
            SecondaryButton(stringResource(R.string.gallery_filters_clear), {
                vm.setFilter(controls.filter.copy(minStars = 0))
                vm.setAssistFilter(AssistFilter.Any)
            })
            PrimaryButton(stringResource(R.string.gallery_filters_done), onDismiss)
        }
    }
}

// --- Copy picks ---------------------------------------------------------------------------------------------------

/** A chosen destination of "Copy picks" (remembered per source location in `cull_destinations`). */
data class CopyDestination(val place: TransferPlace, val path: String, val label: String)

/** The last copy from a source location: where, which files, the folder's name and the conflict choice. */
data class SavedCopy(val destination: CopyDestination, val options: CopyPicksOptions, val conflict: String?)

/** A chosen folder of another app (SAF tree) is copied into directly: Hoard makes no subfolder there. */
private fun CopyPicksOptions.at(place: TransferPlace?) = if (place?.locationId == TREE_LOCATION_ID) copy(folder = CopyFolder.None) else this

suspend fun savedCopy(container: AppContainer, key: CullKey): SavedCopy? {
    val row = container.database.cull().destination(key.locationId, key.share) ?: return null
    val saved = runCatching { JSONObject(row.options) }.getOrNull() ?: JSONObject()
    return SavedCopy(
        CopyDestination(TransferPlace(row.locationId, row.share.ifEmpty { null }, saved.optString("treeUri").ifEmpty { null }), row.path, row.label ?: row.path),
        CopyPicksOptions(
            files = CopyFiles.entries.firstOrNull { it.id == saved.optString("files") } ?: CopyFiles.Both,
            folder = CopyFolder.entries.firstOrNull { it.id == saved.optString("folder") } ?: CopyFolder.Keep,
            subfolder = saved.optString("subfolder").ifEmpty { null },
        ),
        saved.optString("conflict").ifEmpty { null },
    )
}

/** The folder a copy of [key]'s photos goes into. */
fun copyTarget(key: CullKey, destination: CopyDestination, options: CopyPicksOptions) =
    FolderPlace(destination.place, copyTargetPath(destination.path, key.path, options.at(destination.place)))

/** The transfers into [target] and those that ended, kept up to date; null until known for this [target]. */
@Composable
fun rememberCopyJobs(container: AppContainer, target: FolderPlace?): CopyJobs? {
    val jobs by remember(container, target) { CopyJobs.flow(container.transfers.transfers, target) }.collectAsStateWithLifecycle(null)
    return jobs?.takeIf { it.target == target }
}

/** What the copy sheet asks both folders about: one copy, after [ended] transfers. */
private data class CopyQuestion(val target: FolderPlace, val files: CopyFiles, val ended: Int)

/** Both ends of a copy into [target], listed read-only (ADR 0026 B); null when it cannot be known what is there. */
suspend fun copyFolders(container: AppContainer, vm: CullViewModel, location: BrowseLocation, target: FolderPlace): CopyFolders? {
    val source = TransferPlace(vm.key.locationId, vm.key.share.ifEmpty { null })
    // The culled folder itself holds the photos, not copies of them.
    if (sameFolder(FolderPlace(source, vm.key.path), target)) return CopyFolders(emptyList(), emptyList())
    val destination = destinationLocation(container, target.place) ?: return null
    return listCopyFolders(
        vm.viewModelScope,
        source = { container.files.run(location) { fs, cancel -> fs.list(vm.key.path, cancel) }.entries },
        destination = { container.files.run(destination) { fs, cancel -> fs.list(target.path, cancel) }.entries },
    )
}

/**
 * "Copy picks to…" (ADR 0008) and Copy on a selection ([selection], whatever its marks): what is new at the destination
 * (ADR 0026 B, [CopyPlan.missingFrom]), where (any location, through the transfer engine's destination picker; the last
 * destination of this source is remembered), which files of a pair, and the folder name. The copy is one job of the one
 * transfer engine: its progress, conflicts and retries are the engine's.
 */
@Composable
fun CopyPicksDialog(
    container: AppContainer,
    vm: CullViewModel,
    view: CullView,
    selection: List<Shot>?,
    listFolders: suspend (FolderPlace) -> CopyFolders?,
    onDismiss: () -> Unit,
    onStarted: () -> Unit,
    onTransfers: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val start = rememberStartTransfer(onTransfers)
    val sourcePath = vm.key.path
    var destination by remember { mutableStateOf<CopyDestination?>(null) }
    var conflict by remember { mutableStateOf<String?>(null) }
    var options by remember { mutableStateOf(CopyPicksOptions()) }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // Said in the sheet: a message would be behind it.
    var failed by remember { mutableStateOf<ErrorCode?>(null) }

    LaunchedEffect(Unit) {
        val saved = savedCopy(container, vm.key) ?: return@LaunchedEffect
        destination = saved.destination
        conflict = saved.conflict
        options = saved.options
    }

    val shots = selection ?: view.picks
    val plan = remember(shots, options.files) { planCopy(shots, options.files) }
    val isTree = destination?.place?.locationId == TREE_LOCATION_ID
    val effective = options.at(destination?.place)
    val target = destination?.let { copyTarget(vm.key, it, options) }
    val sourceName = sourcePath.split('/').lastOrNull { it.isNotEmpty() }
    val subfolder = when (effective.folder) {
        CopyFolder.Keep -> sourceName
        CopyFolder.New -> effective.subfolder?.trim()
        CopyFolder.None -> null
    }
    val subfolderInvalid = effective.folder == CopyFolder.New && !isValidName(options.subfolder.orEmpty().trim())

    // What is already there, asked once for each destination and files choice, and again when a transfer ends. An answer
    // is used only for the question it was asked for: until it comes there is nothing to copy yet, and without one
    // everything is new. While a copy into the same folder runs, what it has not copied yet would count as new.
    val jobs = rememberCopyJobs(container, target)
    val copying = jobs?.copying == true
    val question = if (target == null || jobs == null || copying || subfolderInvalid) null else CopyQuestion(target, options.files, jobs.ended)
    var answer by remember { mutableStateOf<Pair<CopyQuestion, CopyFolders?>?>(null) }
    LaunchedEffect(question) {
        question ?: return@LaunchedEffect
        if (effective.folder == CopyFolder.New) delay(400) // The name is being typed.
        answer = question to listFolders(question.target)
    }
    val answered = answer?.takeIf { it.first == question }
    val missing = remember(plan, answered) { plan.missingFrom(answered?.second) }
    var again by remember { mutableStateOf(false) }
    val toCopy = if (again) plan else missing

    fun run() {
        val dest = destination ?: return
        val into = target ?: return
        busy = true
        failed = null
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
                val sub = subfolder?.trim()?.takeIf { it.isNotEmpty() }
                if (sub != null) {
                    // The engine creates the folders it copies, not the one it copies into.
                    val place = destinationLocation(container, dest.place) ?: throw dev.hfps.hoard.smb.HoardSmbException(ErrorCode.NOT_FOUND, "Destination not found")
                    try {
                        container.files.run(place) { fs, _ -> fs.createFolder(dest.path, sub) }
                    } catch (e: Throwable) {
                        if (errorCodeOf(e) != ErrorCode.ALREADY_EXISTS) throw e
                    }
                }
                // 2.2.0: no automatic sidecars with the copies ("Export XMP" writes them on demand, ADR 0011).
                val entries = toCopy.items.map { PickedEntry(it.file.path, it.file.name, false, it.file.size) }
                val label = if (sub != null) "${dest.label} › $sub" else dest.label
                val sourcePlace = TransferPlace(vm.key.locationId, vm.key.share.ifEmpty { null })
                if (start("copy", sourcePlace, entries, into, label, policy)) {
                    if (selection == null) vm.picksCopied()
                    onStarted()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                failed = errorCodeOf(e)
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
        title = stringResource(if (selection == null) R.string.t_cull_copy_title else R.string.cull_copy_title_selection),
        onDismiss = { if (!busy) onDismiss() },
        confirm = {
            PrimaryButton(
                // Nothing left to copy: the button names what it would have copied, and is off.
                (if (toCopy.shots > 0) toCopy.shots else plan.shots).let { pluralStringResource(R.plurals.cull_copy_start, it, formatNumber(it, loc)) },
                ::run,
                Modifier.testTag("copy-start"),
                enabled = answered != null && toCopy.items.isNotEmpty() && !busy,
            )
        },
        dismiss = { SecondaryButton(stringResource(R.string.t_common_cancel), onDismiss, enabled = !busy) },
    ) {
        val there = plan.shots - missing.shots
        Text(
            when {
                there == 0 -> pluralStringResource(if (answered?.second != null) R.plurals.cull_copy_new else R.plurals.cull_photos, plan.shots, formatNumber(plan.shots, loc))
                missing.shots == 0 -> pluralStringResource(R.plurals.cull_copy_all_there, there, formatNumber(there, loc))
                else -> pluralStringResource(R.plurals.cull_copy_new, missing.shots, formatNumber(missing.shots, loc)) + " · " + pluralStringResource(R.plurals.cull_copy_there, there, formatNumber(there, loc))
            },
            style = HfpsTheme.typography.title,
            color = HfpsTheme.colors.foreground,
            modifier = Modifier.padding(horizontal = 2.dp).testTag("copy-result"),
        )
        when {
            copying -> HfpsIntro(stringResource(R.string.cull_copy_running), Modifier.testTag("copy-running"))
            question != null && answered == null -> HfpsIntro(stringResource(R.string.cull_copy_checking))
            toCopy.items.isNotEmpty() -> HfpsIntro(pluralStringResource(R.plurals.cull_copy_files, toCopy.items.size, formatNumber(toCopy.items.size, loc), bytes(toCopy.bytes)))
        }
        failed?.let {
            Text(
                stringResource(R.string.t_transfer_start_failed) + " · " + stringResource(errorTitle(it)),
                style = HfpsTheme.typography.ui,
                color = HfpsTheme.colors.destructive,
                modifier = Modifier.padding(horizontal = 2.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("copy-failed"),
            )
        }
        if (failed == null && answered != null && answered.second == null) HfpsIntro(stringResource(R.string.cull_copy_unchecked), Modifier.testTag("copy-unchecked"))
        HfpsGroup {
            HfpsListRow(
                title = destination?.label ?: stringResource(R.string.t_cull_copy_choose_destination),
                subtitle = target?.let { "/${it.path}" },
                icon = PhosphorRegular.FolderSimple,
                mark = RowMark.Screen,
                onClick = { picking = true },
                modifier = Modifier.testTag("copy-destination"),
            )
            if (missing.items.size < plan.items.size) {
                HfpsSwitchRow(stringResource(R.string.cull_copy_again), again, { again = it }, Modifier.testTag("copy-again"))
            }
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
                    Modifier.testTag("copy-files-${f.id}"),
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

/** The location a destination place names; null for a folder only another app can list (a SAF tree). */
private suspend fun destinationLocation(container: AppContainer, place: TransferPlace): BrowseLocation? {
    val machines = container.database.machines().observeAll().first()
    val volumes = container.volumes.observe().first()
    return FileService.resolve(place.locationId, place.share, machines, volumes, "", "")
}

// --- Move to trash (ADR 0023) ---------------------------------------------------------------------------------------

/**
 * "Move to trash" of the rejects or a selection ([shots]): every file of every shot and its sidecars go to the
 * location's trash after a confirmation that says how many, how much and where ([MoveToTrashDialog]); "Delete
 * permanently" is offered only for shots the trash cannot take. Trashed shots leave the grid but keep their decision rows
 * (a restored shot opens with its decision); shots deleted permanently are forgotten.
 */
@Composable
fun TrashShotsDialog(container: AppContainer, vm: CullViewModel, shots: List<Shot>, location: BrowseLocation, onDismiss: () -> Unit) {
    val plan = remember(shots) { planTrash(shots) }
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
