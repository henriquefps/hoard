package dev.hfps.hoard.app.ui.cull

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.hfps.hoard.app.AppContainer
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.cull.BurstPosition
import dev.hfps.hoard.app.cull.BurstStatus
import dev.hfps.hoard.app.cull.CopyFolders
import dev.hfps.hoard.app.cull.CullBackend
import dev.hfps.hoard.app.cull.CullEvent
import dev.hfps.hoard.app.cull.CullImages
import dev.hfps.hoard.app.cull.CullKey
import dev.hfps.hoard.app.cull.CullStatus
import dev.hfps.hoard.app.cull.CullView
import dev.hfps.hoard.app.cull.CullViewModel
import dev.hfps.hoard.app.cull.Decision
import dev.hfps.hoard.app.cull.Flag
import dev.hfps.hoard.app.cull.FlagFilter
import dev.hfps.hoard.app.cull.GridItem
import dev.hfps.hoard.app.cull.NativeCullBackend
import dev.hfps.hoard.app.cull.Shot
import dev.hfps.hoard.app.cull.SuggestionAction
import dev.hfps.hoard.app.cull.ViewerStep
import dev.hfps.hoard.app.cull.burstStatus
import dev.hfps.hoard.app.cull.files
import dev.hfps.hoard.app.cull.missingFrom
import dev.hfps.hoard.app.cull.nextUnmarked
import dev.hfps.hoard.app.cull.of
import dev.hfps.hoard.app.cull.planCopy
import dev.hfps.hoard.app.cull.selectCells
import dev.hfps.hoard.app.cull.shotIds
import dev.hfps.hoard.app.cull.stepOf
import dev.hfps.hoard.app.cull.viewerSteps
import dev.hfps.hoard.app.cull.withFlag
import dev.hfps.hoard.app.files.BrowseLocation
import dev.hfps.hoard.app.files.FileActions
import dev.hfps.hoard.app.files.FileService
import dev.hfps.hoard.app.files.revealOrder
import dev.hfps.hoard.app.transfers.FolderPlace
import dev.hfps.hoard.app.ui.common.FilterButton
import dev.hfps.hoard.app.ui.common.LocalToaster
import dev.hfps.hoard.app.ui.common.MenuItem
import dev.hfps.hoard.app.ui.common.ScreenBottomBar
import dev.hfps.hoard.app.ui.common.StateMessage
import dev.hfps.hoard.app.ui.common.bytes
import dev.hfps.hoard.app.ui.common.dragCells
import dev.hfps.hoard.app.ui.common.dragToSelect
import dev.hfps.hoard.app.ui.common.errorBody
import dev.hfps.hoard.app.ui.common.errorTitle
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.app.ui.files.XmpExportRequest
import dev.hfps.hoard.app.ui.files.rememberXmpExport
import dev.hfps.hoard.app.ui.reveal.rememberReveal
import dev.hfps.hoard.designsystem.components.HfpsAction
import dev.hfps.hoard.designsystem.components.HfpsActionBar
import dev.hfps.hoard.designsystem.components.HfpsChip
import dev.hfps.hoard.designsystem.components.HfpsIconButton
import dev.hfps.hoard.designsystem.components.HfpsMediaScaffold
import dev.hfps.hoard.designsystem.components.HfpsSelectionBar
import dev.hfps.hoard.designsystem.components.HfpsTopBar
import dev.hfps.hoard.designsystem.components.PrimaryButton
import dev.hfps.hoard.designsystem.components.SecondaryButton
import dev.hfps.hoard.designsystem.icons.PhosphorFill
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.smb.ErrorCode
import kotlinx.coroutines.launch

/** Where the viewer opens: a folder step, optionally straight into that burst at one frame. */
data class ViewerStart(val step: Int, val burst: BurstStart? = null)

data class BurstStart(val burst: String, val shotIds: List<String>, val shotId: String)

/**
 * `CullRoute` (ADR 0008, 0009, 0026 B): a folder of any location as shots (RAW + JPEG pairs collapsed), a dense grid in
 * capture order with bursts stacked, analysis marks and suggestions, filters, progress and the full-screen viewer. The
 * next step (go on, copy the picks) is the bottom bar; a selection takes its place with its own actions.
 */
@Composable
fun CullScreen(container: AppContainer, locationId: String, share: String?, path: String, onBack: () -> Unit, onTransfers: () -> Unit, onOpenSettings: () -> Unit) {
    val machines by container.database.machines().observeAll().collectAsState(initial = null)
    val volumes by container.volumes.observe().collectAsState(initial = null)
    val phone = stringResource(R.string.t_locations_internal)
    val drive = stringResource(R.string.t_locations_drive)
    val location = remember(machines, volumes) {
        if (machines == null || volumes == null) null else FileService.resolve(locationId, share, machines!!, volumes!!, phone, drive)
    }
    val title = path.split('/').lastOrNull { it.isNotEmpty() } ?: share ?: location?.name.orEmpty()
    // A USB drive or SD card pulled out while culling it: say so and leave (Hoard 1's useLeaveWhenUnplugged).
    val toaster = LocalToaster.current
    val res = androidx.compose.ui.platform.LocalResources.current
    var seenVolume by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(location?.volume?.state, location?.kind) {
        val loc = location ?: return@LaunchedEffect
        if (loc.kind != dev.hfps.hoard.app.files.LocationKind.Volume) return@LaunchedEffect
        val readable = loc.volume?.state.let { it == "mounted" || it == "mountedReadOnly" }
        if (readable) {
            seenVolume = loc.name
        } else if (seenVolume != null) {
            toaster.show(res.getString(R.string.t_locations_unplugged, seenVolume))
            onBack()
        }
    }
    when {
        machines == null || volumes == null -> HfpsMediaScaffold(topBar = { HfpsTopBar(title, onBack = onBack) }) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = HfpsTheme.colors.primary, strokeWidth = 2.dp)
        }
        location == null -> HfpsMediaScaffold(topBar = { HfpsTopBar(stringResource(R.string.t_errors_not_found_title), onBack = onBack) }) {
            StateMessage(PhosphorRegular.WarningCircle, stringResource(errorTitle(ErrorCode.NOT_FOUND)), Modifier.align(Alignment.Center), body = stringResource(errorBody(ErrorCode.NOT_FOUND)), tint = HfpsTheme.colors.destructive)
        }
        else -> {
            val key = CullKey(location.id, if (location.isSmb) location.share.orEmpty() else "", path)
            val vm: CullViewModel = viewModel(key = "cull:${key}", factory = CullViewModelFactory(container, location, key))
            CullFolderScreen(container, vm, location, title, onBack, onTransfers, onOpenSettings)
        }
    }
}

class CullViewModelFactory(
    private val container: AppContainer,
    private val location: BrowseLocation,
    private val key: CullKey,
    private val backend: (() -> CullBackend)? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val b = backend?.invoke() ?: NativeCullBackend(
            container.cullService(), container.routes, container.gateway, container.volumeRegistry, location, key.path,
            onDeleted = { if (location.isSmb) container.serverLinks.invalidate(location, key.path) },
        )
        val dao = container.database.cull()
        if (location.isSmb && backend == null) {
            // ADR 0022: on a mapped SMB folder, decisions also go to the server's culling of the same items.
            val links = container.serverLinks
            val store = dev.hfps.hoard.app.cull.MappedCullStore(
                container.appContext, dev.hfps.hoard.app.cull.FolderCullStore(dao, key), dao, key, container.gallery,
                items = { links.shotItems(links.resolveFolder(location, key.path)) },
            )
            return CullViewModel(key, b, store, container.appSettings.cull, appSettings = container.appSettings) as T
        }
        return CullViewModel(key, b, dao, container.appSettings.cull, appSettings = container.appSettings) as T
    }
}

/** The sheets of the grid. */
private sealed interface CullDialog {
    data object Settings : CullDialog
    data object Filters : CullDialog

    /** [selection] null: the picks. */
    data class Copy(val selection: List<Shot>?) : CullDialog

    /** The shots as they were when it opened: they leave the grid while it runs. */
    data class Trash(val shots: List<Shot>) : CullDialog
}

@Composable
fun CullFolderScreen(
    container: AppContainer,
    vm: CullViewModel,
    location: BrowseLocation,
    title: String,
    onBack: () -> Unit,
    onTransfers: () -> Unit,
    onOpenSettings: () -> Unit,
    /** Both ends of a copy into a folder, as they are now ([copyFolders]). */
    listFolders: suspend (FolderPlace) -> CopyFolders? = { copyFolders(container, vm, location, it) },
) {
    // Shots of this folder moved to the trash leave the grid, also when the run ended after its dialog was left.
    LaunchedEffect(vm, location) {
        val share = if (location.isSmb) location.share.orEmpty() else ""
        container.trash.hidden.collect { rows ->
            val trashed = rows.filter {
                it.state == dev.hfps.hoard.data.TrashStates.TRASHED && it.locationId == location.id && it.share.equals(share, ignoreCase = true) &&
                    dev.hfps.hoard.server.paths.SharePaths.parent(it.originalPath).equals(vm.key.path, ignoreCase = true)
            }.map { it.originalPath.lowercase() }.toHashSet()
            if (trashed.isEmpty()) return@collect
            // Only shots whose every file is in the trash (a Files delete of a JPEG leaves its RAW's shot here).
            val gone = vm.view.value.core.shots.filter { shot -> shot.files.isNotEmpty() && shot.files.all { it.path.lowercase() in trashed } }.map { it.id }
            if (gone.isNotEmpty()) vm.hideShots(gone)
        }
    }
    val view by vm.view.collectAsStateWithLifecycle()
    val serverShots by vm.serverShots.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val locale = locale()
    val actions = remember { FileActions(container) }
    val reveal = rememberReveal(actions)
    val xmpExport = rememberXmpExport()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val longSide = remember(configuration) {
        with(density) { CullImages.screenLongSide(configuration.screenWidthDp.dp.roundToPx(), configuration.screenHeightDp.dp.roundToPx()) }
    }
    val images = remember(vm) { vm.images(longSide) }
    var viewer by remember { mutableStateOf<Pair<List<ViewerStep>, ViewerStart>?>(null) }
    var dialog by remember { mutableStateOf<CullDialog?>(null) }
    var revealShot by remember { mutableStateOf<String?>(null) }
    val grid = rememberLazyGridState()

    // The selected shots. Only those the filters show count, and are acted on.
    var selected by remember(vm) { mutableStateOf(emptySet<String>()) }
    val chosen = remember(view.visible, selected) { if (selected.isEmpty()) emptyList() else view.visible.filter { it.id in selected } }
    BackHandler(chosen.isNotEmpty()) { selected = emptySet() }

    // The bottom button counts what is new at the remembered destination, once it answers (ADR 0026 B). Asked again when
    // the app comes back, a transfer ends or a sheet closes.
    var remembered by remember(vm) { mutableStateOf<Pair<SavedCopy, CopyFolders?>?>(null) }
    val jobs = rememberCopyJobs(container, remembered?.first?.let { copyTarget(vm.key, it.destination, it.options) })
    val ended = jobs?.ended
    var resumes by remember { mutableIntStateOf(0) }
    val hasPicks = view.picks.isNotEmpty()
    LaunchedEffect(vm, hasPicks, ended, resumes, dialog == null) {
        if (!hasPicks || ended == null || dialog != null) return@LaunchedEffect
        val saved = savedCopy(container, vm.key)
        // Its transfers show at once, its count when it answers.
        if (saved != remembered?.first) remembered = saved?.let { it to null }
        if (saved != null) remembered = saved to listFolders(copyTarget(vm.key, saved.destination, saved.options))
    }
    val newPicks = remember(view.picks, remembered) {
        remembered?.let { (saved, folders) -> folders?.let { planCopy(view.picks, saved.options.files).missingFrom(it).shots } }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.onResume()
        resumes++
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.onPause() }
    LaunchedEffect(vm) {
        vm.messages.collect { event ->
            when (event) {
                CullEvent.SaveFailed -> toaster.show(res.getString(R.string.t_cull_save_failed))
            }
        }
    }

    /** "Edit in Reveal" (ADR 0010): shots with every file (RAW + JPEG), titled by the folder, with CULLING. */
    fun editInReveal(shots: List<Shot>, initial: Shot?) {
        scope.launch {
            vm.settle()
            reveal.edit(location, vm.key.path, revealOrder(shots.flatMap { s -> s.files.map { it.path } }), title, initial?.let { (it.raw ?: it.rendered)?.path })
        }
    }

    /** "Export XMP" of the decided ones of [shots] (ADR 0011 amendment "2.2.0"): the decisions saved first. */
    fun exportXmp(shots: List<Shot>) {
        scope.launch {
            vm.settle()
            val paths = shots.filter { view.core.decisions[it.id] != null }.flatMap { s -> s.files.map { it.path } }
            if (paths.isEmpty()) {
                toaster.show(res.getString(R.string.xmp_export_nothing))
                return@launch
            }
            xmpExport.export(XmpExportRequest(location.place, vm.key.path, paths))
        }
    }

    /** Opens the viewer on [shotId]; a frame of a burst (a stack, an expanded frame) opens burst mode on it. */
    fun openShot(shotId: String, intoBurst: Boolean) {
        val steps = viewerSteps(view.visible.map { it.id }, view.bursts, view.members, view.collapse)
        val step = stepOf(steps, shotId).coerceAtLeast(0)
        val burst = view.bursts[shotId]?.burst
        val members = burst?.let { view.members[it] }
        viewer = steps to ViewerStart(step, if (intoBurst && burst != null && members != null && members.size >= 2) BurstStart(burst, members, shotId) else null)
    }

    fun resume() {
        val visible = view.visible
        if (visible.isEmpty()) return
        val ids = visible.map { it.id }
        val last = view.core.session?.lastShotId?.let { ids.indexOf(it) } ?: -1
        val next = nextUnmarked(visible, view.core.decisions, if (last >= 0) last - 1 else -1)
        val at = if (next >= 0) next else last.coerceAtLeast(0)
        openShot(ids[at], view.collapse && next >= 0)
    }

    /** Pick, Reject or Clear on the selection: one undo step, and the selection is done. */
    fun mark(message: Int, next: (Decision) -> Decision) {
        val count = chosen.size
        val change = vm.decide(chosen.map { it.id }) { d, _ -> next(d) }
        selected = emptySet()
        if (change != null) toaster.show(res.getQuantityString(message, count, formatNumber(count, locale)), action = res.getString(R.string.t_cull_undo)) { vm.undo() }
    }

    val ready = view.core.status == CullStatus.Ready && view.core.shots.isNotEmpty()
    ScreenBottomBar(ready && viewer == null) {
        if (chosen.isNotEmpty()) {
            HfpsActionBar(
                listOf(
                    HfpsAction(stringResource(R.string.t_cull_pick), PhosphorRegular.Check, { mark(R.plurals.cull_marked_picked) { it.withFlag(Flag.Pick) } }, tag = "selection-pick"),
                    HfpsAction(stringResource(R.string.t_cull_reject), PhosphorRegular.X, { mark(R.plurals.cull_marked_rejected) { it.withFlag(Flag.Reject) } }, tag = "selection-reject"),
                    HfpsAction(stringResource(R.string.t_transfer_copy), PhosphorRegular.Copy, { dialog = CullDialog.Copy(chosen) }, tag = "selection-copy"),
                ),
            ) { close ->
                MenuItem(stringResource(R.string.cull_clear_marks), PhosphorRegular.ArrowCounterClockwise, { close(); mark(R.plurals.cull_marked_cleared) { Decision.UNMARKED } }, modifier = Modifier.testTag("selection-clear-marks"))
                if (reveal.available) MenuItem(stringResource(R.string.t_reveal_edit), PhosphorRegular.SlidersHorizontal, { close(); editInReveal(chosen, null) })
                MenuItem(stringResource(R.string.xmp_export), PhosphorRegular.FileText, { close(); exportXmp(chosen) })
                MenuItem(stringResource(R.string.trash_confirm_action), PhosphorRegular.Trash, { close(); dialog = CullDialog.Trash(chosen) }, enabled = !view.readOnly, destructive = true)
            }
        } else {
            CullBar(view, newPicks, copying = jobs?.copying == true, onResume = ::resume, onCopy = { dialog = CullDialog.Copy(null) }, onTransfers = onTransfers)
        }
    }
    HfpsMediaScaffold(
        topBar = {
            Column {
                if (chosen.isNotEmpty()) {
                    HfpsSelectionBar(
                        title = pluralStringResource(R.plurals.cull_photos, chosen.size, formatNumber(chosen.size, locale)),
                        detail = bytes(chosen.sumOf { s -> s.files.sumOf { it.size } }),
                        onClear = { selected = emptySet() },
                        onSelectAll = { selected = view.visible.map { it.id }.toSet() },
                    )
                } else {
                    HfpsTopBar(title = title, subtitle = if (ready) countText(view) else null, onBack = onBack, titleIsFileName = true) {
                        if (ready) {
                            FilterButton(view.controls.filterCount, { dialog = CullDialog.Filters }, Modifier.testTag("cull-filters"))
                            CullMenu(
                                view,
                                revealAvailable = reveal.available,
                                onSuggest = { vm.setSuggesting(!view.controls.suggesting) },
                                onReveal = { shots -> editInReveal(shots, null) },
                                onExportXmp = { exportXmp(view.core.shots) },
                                onTrash = { dialog = CullDialog.Trash(view.rejects) },
                                onSettings = { dialog = CullDialog.Settings },
                            )
                        }
                    }
                }
                if (ready) ProgressLine(view)
            }
        },
    ) { bottom ->
        when {
            view.core.status == CullStatus.Loading -> GridSkeleton()
            view.core.status == CullStatus.Error -> {
                val code = view.core.errorCode ?: ErrorCode.UNKNOWN
                StateMessage(
                    PhosphorRegular.WarningCircle,
                    stringResource(errorTitle(code)),
                    Modifier.align(Alignment.Center),
                    body = stringResource(errorBody(code)),
                    tint = HfpsTheme.colors.destructive,
                ) { PrimaryButton(stringResource(R.string.t_common_retry), vm::reload) }
            }
            view.core.shots.isEmpty() -> StateMessage(PhosphorRegular.Images, stringResource(R.string.t_cull_empty_title), Modifier.align(Alignment.Center), body = stringResource(R.string.t_cull_empty_body))
            else -> {
                // Closing the viewer keeps the shot that was last viewed in view.
                LaunchedEffect(revealShot) {
                    val id = revealShot ?: return@LaunchedEffect
                    var index = view.items.indexOfFirst { it.shotId == id }
                    val burst = view.bursts[id]?.burst
                    if (index < 0 && burst != null) index = view.items.indexOfFirst { it is GridItem.Stack && it.burst == burst }
                    if (index >= 0) grid.animateScrollToItem(index + 1)
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    state = grid,
                    modifier = Modifier.fillMaxSize().testTag("cull-grid").dragToSelect(
                        grid,
                        // The header is item 0.
                        cells = { grid.dragCells { it in 1..view.items.size } },
                        keys = remember(view.items) { listOf(null) + view.items.map { it.key } },
                        selected = view.items.filter { selected.containsAll(it.shotIds(view.members)) }.mapTo(HashSet()) { it.key },
                        onSelected = { selected = selectCells(view.items, view.members, selected, it) },
                    ),
                    contentPadding = bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            FlagChips(view, vm)
                            AnalysisStatus(view)
                            if (view.controls.suggesting) SuggestionBar(view, onAcceptAll = { accept(vm, view.suggestions.keys.toList(), null, toaster, res) }, onHide = { vm.setSuggesting(false) })
                        }
                    }
                    if (view.visible.isEmpty()) {
                        item(key = "nomatch", span = { GridItemSpan(maxLineSpan) }) {
                            StateMessage(PhosphorRegular.Funnel, stringResource(R.string.t_cull_no_match_title), body = stringResource(R.string.t_cull_no_match_body))
                        }
                    }
                    items(view.items, key = { it.key }) { item ->
                        val shots = item.shotIds(view.members)
                        val on = selected.containsAll(shots)
                        fun toggle() {
                            selected = if (on) selected - shots.toSet() else selected + shots
                        }
                        GridCell(
                            view, images, item,
                            selected = on,
                            onClick = { intoBurst -> if (chosen.isNotEmpty()) toggle() else openShot(item.shotId, intoBurst) },
                            onSelect = ::toggle,
                            onToggleBurst = vm::toggleBurst,
                            onServer = item.shotId in serverShots,
                            selecting = chosen.isNotEmpty(),
                        )
                    }
                }
            }
        }
    }

    viewer?.let { (steps, start) ->
        CullViewer(
            vm = vm,
            view = view,
            images = images,
            steps = steps,
            start = start,
            onEditInReveal = if (reveal.available) ({ shot -> editInReveal(listOf(shot), shot) }) else null,
            onAccept = { ids, from -> accept(vm, ids, from, toaster, res) },
            onClose = { last ->
                vm.focus(null)
                viewer = null
                revealShot = last
            },
        )
    }
    when (val open = dialog) {
        CullDialog.Settings -> AssistSettingsSheet(container, onDismiss = { dialog = null })
        CullDialog.Filters -> CullFilterSheet(view, vm, onDismiss = { dialog = null })
        is CullDialog.Copy -> CopyPicksDialog(
            container, vm, view, open.selection, listFolders,
            onDismiss = { dialog = null },
            onStarted = {
                dialog = null
                selected = emptySet()
            },
            onTransfers = onTransfers,
        )
        is CullDialog.Trash -> TrashShotsDialog(container, vm, open.shots, location, onDismiss = { dialog = null })
        null -> Unit
    }
    reveal.Dialogs()
    xmpExport.Dialogs()
}

/** Accepts suggestions as one undo step, with "Undo" on the toast. */
fun accept(vm: CullViewModel, ids: List<String>, from: Collection<dev.hfps.hoard.app.cull.Suggestion>?, toaster: dev.hfps.hoard.app.ui.common.Toaster, res: android.content.res.Resources): Int {
    val count = vm.accept(ids, from)
    if (count > 0) toaster.show(res.getQuantityString(R.plurals.t_cull_assist_accepted, count, count.toString()), action = res.getString(R.string.t_cull_undo)) { vm.undo() }
    return count
}

@Composable
private fun GridSkeleton() {
    LazyVerticalGrid(GridCells.Adaptive(112.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp), userScrollEnabled = false) {
        items(18) { Box(Modifier.aspectRatio(1f).background(HfpsTheme.colors.muted)) }
    }
}

// --- Bars -----------------------------------------------------------------------------------------------------------

/** "120 photos · 18 picked". */
@Composable
private fun countText(view: CullView): String {
    val p = view.progress
    val loc = locale()
    return listOfNotNull(
        pluralStringResource(R.plurals.cull_photos, p.total, formatNumber(p.total, loc)),
        if (p.picked > 0) pluralStringResource(R.plurals.cull_picked, p.picked, formatNumber(p.picked, loc)) else null,
    ).joinToString(" · ")
}

/** How much of the folder is decided, as a thin line under the top bar. */
@Composable
private fun ProgressLine(view: CullView) {
    val p = view.progress
    val loc = locale()
    val label = stringResource(R.string.t_cull_progress, formatNumber(p.decided, loc), formatNumber(p.total, loc), formatNumber(p.picked, loc), formatNumber(p.rejected, loc))
    LinearProgressIndicator(
        progress = { if (p.total > 0) p.decided.toFloat() / p.total else 0f },
        modifier = Modifier.fillMaxWidth().height(3.dp).semantics { contentDescription = label }.testTag("cull-progress"),
        color = HfpsTheme.colors.primary,
        trackColor = HfpsTheme.colors.muted,
        strokeCap = StrokeCap.Butt,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

/**
 * The next step (ADR 0026 B): start or go on, and with picks copy them. [newPicks]: how many are not at the remembered
 * destination yet, null while that is not known. While a copy goes there ([copying]) the button leads to it.
 */
@Composable
private fun CullBar(view: CullView, newPicks: Int?, copying: Boolean, onResume: () -> Unit, onCopy: () -> Unit, onTransfers: () -> Unit) {
    val p = view.progress
    val loc = locale()
    val resume = stringResource(if (p.decided > 0) R.string.t_cull_resume else R.string.t_cull_start)
    val canResume = view.visible.isNotEmpty()
    val buttons: List<@Composable (Modifier) -> Unit> = if (p.picked == 0) {
        listOf({ m -> PrimaryButton(resume, onResume, m.testTag("cull-start"), enabled = canResume) })
    } else {
        listOfNotNull(
            if (p.unmarked > 0) ({ m -> SecondaryButton(resume, onResume, m.testTag("cull-start"), enabled = canResume) }) else null,
            { m ->
                val copied = !copying && newPicks == 0
                val text = when {
                    copying -> stringResource(R.string.cull_copying)
                    copied -> stringResource(R.string.cull_picks_copied)
                    newPicks == null || newPicks == p.picked -> pluralStringResource(R.plurals.cull_copy_picks, p.picked, formatNumber(p.picked, loc))
                    else -> pluralStringResource(R.plurals.cull_copy_new_picks, newPicks, formatNumber(newPicks, loc))
                }
                PrimaryButton(text, if (copying) onTransfers else onCopy, m.testTag("cull-copy"), icon = if (copied) PhosphorRegular.Check else null)
            },
        )
    }
    Column(Modifier.fillMaxWidth().background(HfpsTheme.colors.background), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalDivider(color = HfpsTheme.colors.hairline)
        val frame = Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .widthIn(max = 480.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp)
        // With large fonts two buttons side by side would break their words.
        if (LocalDensity.current.fontScale > 1.3f) {
            Column(frame, verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons.asReversed().forEach { it(Modifier.fillMaxWidth()) } }
        } else {
            Row(frame, horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons.forEachIndexed { i, button -> button(Modifier.weight(if (i == buttons.lastIndex) 1.4f else 1f)) } }
        }
    }
}

/** The grid's ⋯: what is used now and then. An action with nothing to act on is not listed. */
@Composable
private fun CullMenu(
    view: CullView,
    revealAvailable: Boolean,
    onSuggest: () -> Unit,
    onReveal: (List<Shot>) -> Unit,
    onExportXmp: () -> Unit,
    onTrash: () -> Unit,
    onSettings: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        HfpsIconButton(PhosphorRegular.DotsThreeVertical, stringResource(R.string.t_common_more), { open = true }, Modifier.testTag("cull-more"))
        DropdownMenu(open, { open = false }, containerColor = HfpsTheme.colors.card) {
            val p = view.progress
            MenuItem(
                stringResource(R.string.t_cull_assist_suggest),
                PhosphorRegular.Sparkle,
                { open = false; onSuggest() },
                trailing = { if (view.controls.suggesting) Icon(PhosphorRegular.Check, null, Modifier.size(18.dp), tint = HfpsTheme.colors.primary) },
                modifier = Modifier.testTag("cull-suggest"),
            )
            if (revealAvailable) {
                val picks = view.picks
                if (picks.isNotEmpty()) MenuItem(pluralStringResource(R.plurals.t_reveal_edit_picks, picks.size, picks.size.toString()), PhosphorRegular.SlidersHorizontal, { open = false; onReveal(picks) })
                if (view.visible.isNotEmpty()) MenuItem(pluralStringResource(R.plurals.t_reveal_edit_shown, view.visible.size, view.visible.size.toString()), PhosphorRegular.SlidersHorizontal, { open = false; onReveal(view.visible) })
            }
            if (p.decided > 0) MenuItem(stringResource(R.string.xmp_export_decided), PhosphorRegular.FileText, { open = false; onExportXmp() })
            if (p.rejected > 0) {
                MenuItem(
                    if (view.readOnly) stringResource(R.string.trash_rejects_read_only) else pluralStringResource(R.plurals.trash_rejects_menu, p.rejected, p.rejected.toString()),
                    PhosphorRegular.Trash,
                    { open = false; onTrash() },
                    enabled = !view.readOnly,
                )
            }
            MenuItem(stringResource(R.string.t_cull_assist_settings), PhosphorRegular.Gear, { open = false; onSettings() })
        }
    }
}

// --- Header -------------------------------------------------------------------------------------------------------

/** All / Unmarked / Picked / Rejected with their counts, in one row (they scroll away with the grid). */
@Composable
private fun FlagChips(view: CullView, vm: CullViewModel) {
    val p = view.progress
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FlagFilter.entries.forEach { f ->
            val count = when (f) {
                FlagFilter.All -> p.total
                FlagFilter.Unmarked -> p.unmarked
                FlagFilter.Picked -> p.picked
                FlagFilter.Rejected -> p.rejected
            }
            HfpsChip(
                stringResource(flagFilterText(f)) + " " + formatNumber(count, locale()),
                view.controls.filter.flag == f,
                { vm.setFilter(view.controls.filter.copy(flag = f)) },
                Modifier.testTag("cull-filter-${f.id}"),
            )
        }
    }
}

/** The analysis, only while it runs or when it failed for some shots. */
@Composable
private fun AnalysisStatus(view: CullView) {
    val a = view.analysis
    val loc = locale()
    val text = when {
        !view.core.metadataDone -> stringResource(R.string.t_cull_reading_exif)
        a.analysing -> stringResource(R.string.t_cull_assist_analysing, formatNumber(a.done, loc), formatNumber(a.total, loc))
        a.failed > 0 -> pluralStringResource(R.plurals.t_cull_assist_failed, a.failed, a.failed.toString())
        else -> return
    }
    Text(text, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp).testTag("cull-analysis"), style = HfpsTheme.typography.ui, color = HfpsTheme.colors.mutedForeground)
}

/** Under the chips while suggestions show: what they would do, Accept all, Hide. */
@Composable
private fun SuggestionBar(view: CullView, onAcceptAll: () -> Unit, onHide: () -> Unit) {
    val keep = view.suggestions.values.count { it.action == SuggestionAction.Keep }
    val reject = view.suggestions.size - keep
    val loc = locale()
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 4.dp, bottom = 10.dp).testTag("cull-suggestions"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(PhosphorFill.Sparkle, null, Modifier.size(20.dp), tint = HfpsTheme.colors.primary)
            Column(Modifier.weight(1f)) {
                Text(
                    if (view.suggestions.isEmpty()) stringResource(R.string.t_cull_assist_suggest_none) else stringResource(R.string.t_cull_assist_suggest_summary, formatNumber(keep, loc), formatNumber(reject, loc)),
                    style = HfpsTheme.typography.uiMedium,
                    color = HfpsTheme.colors.foreground,
                )
                Text(
                    stringResource(if (view.analysis.analysing) R.string.t_cull_assist_suggest_partial else R.string.t_cull_assist_suggest_hint),
                    style = HfpsTheme.typography.ui,
                    color = HfpsTheme.colors.mutedForeground,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(pluralStringResource(R.plurals.t_cull_assist_accept_all, view.suggestions.size, view.suggestions.size.toString()), onAcceptAll, Modifier.weight(1f), enabled = view.suggestions.isNotEmpty())
            SecondaryButton(stringResource(R.string.t_cull_assist_dismiss), onHide)
        }
    }
}

// --- Grid ---------------------------------------------------------------------------------------------------------

@Composable
private fun GridCell(
    view: CullView,
    images: CullImages,
    item: GridItem,
    selected: Boolean,
    /** True on a burst (its stack, or a frame of an opened one): the viewer opens inside it. */
    onClick: (Boolean) -> Unit,
    /** The long click of accessibility services (a finger's is the grid's, [dragToSelect]). */
    onSelect: () -> Unit,
    onToggleBurst: (String) -> Unit,
    onServer: Boolean = false,
    /** Something is selected: the accent is only the selection's tick, the other marks step back to the scrim. */
    selecting: Boolean = false,
) {
    val shot = view.byId[item.shotId] ?: return
    val serverLabel = stringResource(R.string.gallery_badge_server)
    val decision = view.core.decisions.of(shot.id)
    val burst = view.bursts[shot.id]
    val suggestion = if (view.controls.suggesting) view.suggestions[shot.id] else null
    val stack = item as? GridItem.Stack
    val status = stack?.let { burstStatus(view.members[it.burst].orEmpty(), view.core.decisions) }
    val expanded = burst != null && burst.burst in view.controls.expanded
    val label = stringResource(
        R.string.t_cull_cell_label,
        shot.stem,
        stringResource(kindText(shot.kind)),
        stringResource(
            when (decision.flag) {
                Flag.Pick -> R.string.t_cull_flag_picked
                Flag.Reject -> R.string.t_cull_flag_rejected
                null -> R.string.t_cull_flag_unmarked
            },
        ),
    )
    val alpha = when {
        decision.flag == Flag.Reject -> 0.4f
        suggestion?.action == SuggestionAction.Reject && decision.flag == null -> 0.6f
        else -> 1f
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .background(if (selected) HfpsTheme.colors.accent else HfpsTheme.colors.muted)
            .testTag("cell-${shot.id}")
            .clickable { onClick(stack != null || (view.collapse && expanded)) }
            .semantics {
                contentDescription = label
                this.selected = selected
                onLongClick { onSelect(); true }
            },
    ) {
        // A selected photo steps back inside its cell; its marks stay on it, the check takes the corner (as in the Gallery).
        Box(if (selected) Modifier.fillMaxSize().padding(10.dp).clip(RoundedCornerShape(8.dp)) else Modifier.fillMaxSize()) {
            ShotThumb(images, shot, Modifier.fillMaxSize(), alpha)
            if (status?.resolved == true && !selecting) Box(Modifier.fillMaxSize().outline(HfpsTheme.colors.primary))
            if (suggestion != null) Box(Modifier.fillMaxSize().dashedBorder(if (suggestion.action == SuggestionAction.Keep) (if (selecting) ViewerColors.foreground else HfpsTheme.colors.primary) else HfpsTheme.colors.destructive, 0.dp))
            Column(Modifier.align(Alignment.TopEnd).padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End) {
                FlagMark(decision, quietPick = selecting)
                FlagMarks(view.flags[shot.id], burst != null && shot.id in view.bestShots)
            }
            if (suggestion != null) SuggestionMark(suggestion, Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 28.dp), quiet = selecting)
            Row(Modifier.align(Alignment.BottomStart).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (view.mixedKinds) KindBadge(shot)
                // ADR 0022: the paired server holds this shot (a mapped SMB folder).
                if (onServer) Badge("", Modifier.testTag("badge-server").semantics { contentDescription = serverLabel }, icon = PhosphorRegular.Cloud)
            }
            StarsMark(decision.rating, Modifier.align(Alignment.BottomEnd).padding(4.dp))
            // Beside the check of a selected cell.
            BurstBadge(view, item, burst, status, expanded, selected, selecting, onToggleBurst, Modifier.align(Alignment.TopStart).padding(start = if (selected) 18.dp else 4.dp, top = 4.dp))
        }
        if (selected) {
            Icon(
                PhosphorFill.CheckCircle,
                null,
                Modifier.align(Alignment.TopStart).padding(2.dp).size(22.dp).clip(CircleShape).background(HfpsTheme.colors.primaryForeground),
                tint = HfpsTheme.colors.primary,
            )
        }
    }
}

/** A burst's place in the grid: its count while stacked (a tap opens it), a frame's position; the first one stacks it again. */
@Composable
private fun BurstBadge(view: CullView, item: GridItem, burst: BurstPosition?, status: BurstStatus?, expanded: Boolean, selected: Boolean, quiet: Boolean, onToggleBurst: (String) -> Unit, modifier: Modifier) {
    val stack = item as? GridItem.Stack
    when {
        stack != null && status != null -> {
            val resolved = status.resolved
            val bg = if (resolved && !quiet) HfpsTheme.colors.primary else ViewerColors.scrim
            val fg = if (resolved && !quiet) HfpsTheme.colors.primaryForeground else ViewerColors.foreground
            val text = if (resolved) stringResource(R.string.t_cull_burst_mode_resolved_short, status.kept.toString(), stack.size.toString()) else stack.size.toString()
            val description = pluralStringResource(R.plurals.t_cull_assist_expand, stack.size, stack.size.toString()) + " · " +
                if (resolved) stringResource(R.string.t_cull_burst_mode_resolved, status.kept.toString(), stack.size.toString()) else stringResource(R.string.t_cull_burst_mode_pending, status.decided.toString(), stack.size.toString())
            Row(
                modifier
                    .heightIn(min = 28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(bg)
                    .clickable { onToggleBurst(stack.burst) }
                    .padding(horizontal = 6.dp)
                    .semantics { contentDescription = description }
                    .testTag("stack-${stack.burst}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(if (resolved) PhosphorRegular.Check else PhosphorFill.Stack, null, Modifier.size(14.dp), tint = fg)
                Text(text, style = HfpsTheme.typography.uiMedium, color = fg)
                // No room for it next to the check of a selected cell.
                if (!selected) Icon(PhosphorRegular.CaretDown, null, Modifier.size(12.dp), tint = fg)
            }
        }
        burst != null && view.collapse && burst.index == 0 && expanded -> {
            val collapseLabel = stringResource(R.string.t_cull_assist_collapse)
            Box(modifier.clickable { onToggleBurst(burst.burst) }.semantics { contentDescription = collapseLabel }.testTag("collapse-${burst.burst}")) {
                if (quiet) BurstMark(burst) else BurstMark(burst, background = HfpsTheme.colors.primary, foreground = HfpsTheme.colors.primaryForeground)
            }
        }
        burst != null -> BurstMark(burst, modifier)
    }
}
