package dev.hfps.hoard.app.ui.compress

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.app.AppContainer
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.compress.CompressTargets
import dev.hfps.hoard.app.compress.LargeVideo
import dev.hfps.hoard.app.compress.LargestVideos
import dev.hfps.hoard.app.compress.NowCard
import dev.hfps.hoard.app.compress.NowCards
import dev.hfps.hoard.app.compress.NowStage
import dev.hfps.hoard.app.ui.common.ConfirmDialog
import dev.hfps.hoard.app.ui.common.LocalToaster
import dev.hfps.hoard.app.ui.common.ScreenBottomBar
import dev.hfps.hoard.app.ui.common.bytes
import dev.hfps.hoard.app.ui.common.dragCells
import dev.hfps.hoard.app.ui.common.dragToSelect
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.app.ui.settings.SettingsWarning
import dev.hfps.hoard.designsystem.components.GhostButton
import dev.hfps.hoard.designsystem.components.HfpsBottomSheet
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsIconButton
import dev.hfps.hoard.designsystem.components.HfpsLazyGroupedScaffold
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.HfpsSelectionBar
import dev.hfps.hoard.designsystem.components.HfpsSwitchRow
import dev.hfps.hoard.designsystem.components.HfpsTopBar
import dev.hfps.hoard.designsystem.components.PrimaryButton
import dev.hfps.hoard.designsystem.components.RowIconSize
import dev.hfps.hoard.designsystem.components.RowMark
import dev.hfps.hoard.designsystem.components.RowPadding
import dev.hfps.hoard.designsystem.components.hfpsGroupItems
import dev.hfps.hoard.designsystem.icons.PhosphorFill
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.server.api.Compress
import dev.hfps.hoard.server.api.CompressInfo
import dev.hfps.hoard.server.api.CompressJob
import dev.hfps.hoard.server.compress.CompressEngine
import dev.hfps.hoard.server.compress.CompressOffer
import dev.hfps.hoard.server.compress.CompressOverview
import dev.hfps.hoard.server.compress.PhoneError
import dev.hfps.hoard.server.compress.PhoneOverview
import dev.hfps.hoard.server.compress.PhoneState
import dev.hfps.hoard.server.compress.SpaceWait
import dev.hfps.hoard.server.db.CompressPhoneEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** What the Compress videos page shows (stateless, for goldens). */
data class CompressSettingsUi(
    val overview: CompressOverview? = null,
    val info: CompressInfo? = null,
    val nas: CompressOffer = CompressOffer.Hidden,
    val loading: Boolean = true,
    val failed: Boolean = false,
    /** This phone's replaces (ADR 0025 A2). */
    val phone: PhoneCompressUi = PhoneCompressUi(),
    /** The largest videos left to compress. */
    val largest: List<LargeVideo> = emptyList(),
)

/**
 * Compress videos (ADR 0026 D), from the Gallery's ⋯ and Settings › Photo server: what needs the owner, what runs now,
 * the largest videos left, the folders compressed automatically and the history.
 */
@Composable
fun CompressSettingsScreen(container: AppContainer, onBack: () -> Unit, onOpenTrash: () -> Unit) {
    val compress = container.compress
    val info by compress.info.collectAsState()
    val nas by compress.nasOffer.collectAsState()
    val backupOffer by compress.backupOffer.collectAsState()
    val phoneOffer by compress.phoneOffer.collectAsState()
    val busy by compress.busy.collectAsState()
    val phoneRows by container.phoneCompress.rows.collectAsState(emptyList())
    val phoneProgress by container.phoneCompress.progress.collectAsState()
    var asking by remember { mutableStateOf(false) }
    var overview by remember { mutableStateOf<CompressOverview?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var cancelling by remember { mutableStateOf<CompressJob?>(null) }
    var tick by remember { mutableStateOf(0) }
    var refreshed by remember { mutableStateOf(false) }
    var largest by remember { mutableStateOf(emptyList<LargeVideo>()) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var request by remember { mutableStateOf<CompressRequest?>(null) }
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val res = LocalResources.current

    suspend fun load() {
        loading = true
        try {
            overview = compress.overview()
            failed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            failed = true
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) {
        compress.recheckPhone()
        container.phoneCompress.onScreen()
        compress.refresh()
        refreshed = true
    }
    // Once the targets and the unfinished jobs are known, and again when they change (a job started or ended).
    LaunchedEffect(refreshed, busy, nas, backupOffer, phoneOffer) {
        if (!refreshed) return@LaunchedEffect
        largest = compress.largest()
        selected = selected intersect largest.map { it.id }.toSet()
    }
    LaunchedEffect(tick) {
        // Progress moves on the server: read it again while something runs.
        while (true) {
            load()
            if (overview?.running.isNullOrEmpty()) break
            delay(REFRESH_MS)
        }
    }
    fun act(block: suspend () -> Unit) {
        scope.launch {
            runCatching { block() }.onFailure { if (it is CancellationException) throw it else toaster.show(res.getString(R.string.compress_load_failed)) }
            tick++
        }
    }
    fun allow() {
        if (asking) return
        asking = true
        scope.launch {
            runCatching { container.phoneCompress.allow() }
                .onSuccess { r -> if (r.replaced > 0) toaster.show(res.getQuantityString(R.plurals.compress_phone_replaced_toast, r.replaced, r.replaced.toString())) }
                .onFailure { if (it is CancellationException) throw it else toaster.show(res.getString(R.string.compress_load_failed)) }
            asking = false
        }
    }
    // The Gallery's "ready to replace" banner opens this screen and starts the consent step (ADR 0025 2.8.1).
    val consentAsked by dev.hfps.hoard.app.ui.shell.ShellRequests.compressConsent.collectAsState()
    LaunchedEffect(consentAsked) {
        if (consentAsked) {
            dev.hfps.hoard.app.ui.shell.ShellRequests.compressConsent.value = false
            allow()
        }
    }
    CompressSettingsContent(
        ui = CompressSettingsUi(overview, info, nas, loading, failed, PhoneCompressUi(PhoneOverview.of(phoneRows), phoneProgress, phoneOffer, asking), largest),
        onBack = onBack,
        onAllow = ::allow,
        onKeep = { act { container.phoneCompress.keepOriginals(phoneRows.filter { it.error == PhoneError.PERMISSION }.map { it.id }) } },
        onReplaceNow = { container.phoneCompress.kick() },
        onRefresh = { tick++ },
        onOpenTrash = onOpenTrash,
        onPause = { job -> act { compress.pause(job, !job.paused) } },
        onCancel = { cancelling = it },
        onAutoOff = { job -> act { compress.autoOff(job) } },
        selected = selected,
        onSelected = { selected = it },
        onCompress = { videos -> request = CompressRequest(LargestVideos.parts(videos)) },
    )
    request?.let {
        CompressSheet(container, it, onDismiss = { request = null }, onStarted = {
            selected = emptySet()
            tick++
        })
    }
    cancelling?.let { job ->
        ConfirmDialog(
            title = stringResource(R.string.compress_cancel_confirm_title),
            body = stringResource(R.string.compress_cancel_confirm_body),
            confirmLabel = stringResource(R.string.compress_cancel),
            destructive = true,
            onDismiss = { cancelling = null },
            onConfirm = { act { compress.cancel(job) } },
        )
    }
}

private const val REFRESH_MS = 5_000L

/** Lazy items before the first of the largest videos: the notices, "Needs you", "Now" and the group's title. */
private const val FIRST_VIDEO = 4

@Composable
fun CompressSettingsContent(
    ui: CompressSettingsUi,
    onBack: () -> Unit,
    onRefresh: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onPause: (CompressJob) -> Unit = {},
    onCancel: (CompressJob) -> Unit = {},
    onAutoOff: (CompressJob) -> Unit = {},
    onAllow: () -> Unit = {},
    onKeep: () -> Unit = {},
    onReplaceNow: () -> Unit = {},
    selected: Set<String> = emptySet(),
    onSelected: (Set<String>) -> Unit = {},
    onCompress: (List<LargeVideo>) -> Unit = {},
) {
    var details by remember { mutableStateOf<CompressJob?>(null) }
    val list = rememberLazyListState()
    val videos = ui.largest
    val chosen = videos.filter { it.id in selected }
    val cards = remember(ui.overview, ui.phone.overview, ui.phone.progress) { NowCards.of(ui.overview, ui.phone.overview, ui.phone.progress) }
    val largestTitle = stringResource(R.string.compress_largest_title)
    BackHandler(chosen.isNotEmpty()) { onSelected(emptySet()) }
    ScreenBottomBar(chosen.isNotEmpty()) { SelectedBar(chosen.sumOf { it.size }, onCompress = { onCompress(chosen) }) }
    HfpsLazyGroupedScaffold(
        modifier = Modifier.testTag("compress-settings"),
        state = list,
        listModifier = Modifier.testTag("compress-list").dragToSelect(
            list,
            cells = { list.dragCells { it - FIRST_VIDEO in videos.indices } },
            keys = remember(videos) { List(FIRST_VIDEO) { null } + videos.map { it.id } },
            selected = selected,
            onSelected = onSelected,
        ),
        topBar = {
            if (chosen.isNotEmpty()) {
                HfpsSelectionBar(
                    title = pluralStringResource(R.plurals.compress_videos, chosen.size, formatNumber(chosen.size, locale())),
                    onClear = { onSelected(emptySet()) },
                    onSelectAll = { onSelected(videos.map { it.id }.toSet()) },
                )
            } else {
                HfpsTopBar(title = stringResource(R.string.compress_title), onBack = onBack) {
                    HfpsIconButton(PhosphorRegular.ArrowsClockwise, stringResource(R.string.t_browse_refresh), onRefresh, enabled = !ui.loading)
                    HfpsIconButton(PhosphorRegular.Trash, stringResource(R.string.trash_title), onOpenTrash)
                }
            }
        },
    ) {
        item("notices") { Notices(ui) }
        item("needs") { if (ui.phone.ready > 0) NeedsYou(ui.phone.overview.waiting, enabled = !ui.phone.asking, onReplace = onAllow, onKeep = onKeep) }
        item("now") {
            Column {
                cards.forEachIndexed { i, card ->
                    HfpsGroup(title = if (i == 0) stringResource(R.string.compress_running_title) else null, modifier = Modifier.testTag("compress-now")) {
                        NowRow(card, onPause, onCancel, onOpenTrash, onReplaceNow)
                    }
                }
                // A write in place is redone from the copy in Hoard's storage after a kill; an uninstall or "Clear
                // storage" takes that copy with it (ADR 0025 Amendment (2.8.1)).
                if (ui.phone.writing) SettingsWarning(stringResource(R.string.compress_phone_writing_warning), Modifier.testTag("compress-phone-writing-warning"))
            }
        }
        hfpsGroupItems(videos, key = { it.id }, title = largestTitle, dividerInset = RowPadding + RowIconSize + 12.dp) { video ->
            val on = video.id in selected
            fun toggle() = onSelected(if (on) selected - video.id else selected + video.id)
            HfpsListRow(
                title = video.name,
                subtitle = placeText(video),
                value = bytes(video.size),
                icon = if (on) PhosphorFill.CheckCircle else PhosphorRegular.Circle,
                iconTint = if (on) HfpsTheme.colors.primary else null,
                onClick = ::toggle,
                // The touch's long press is the list's (dragToSelect); this one is for accessibility services.
                modifier = Modifier.semantics { this.selected = on; onLongClick { toggle(); true } }.testTag("compress-video-${video.id}"),
            )
        }
        val o = ui.overview ?: return@HfpsLazyGroupedScaffold
        item("automatic") {
            HfpsGroup(title = stringResource(R.string.compress_auto_folders_title)) {
                if (o.automatic.isEmpty()) HfpsListRow(title = stringResource(R.string.compress_auto_none))
                o.automatic.forEach { job ->
                    HfpsSwitchRow(
                        title = job.name?.ifEmpty { null } ?: CompressTargets.folderLabel(job) ?: job.id,
                        subtitle = failuresText(job),
                        checked = true,
                        onCheckedChange = { onAutoOff(job) },
                        modifier = Modifier.testTag("compress-auto-row"),
                    )
                }
            }
        }
        item("history") { History(ui, onOpenTrash, onOpen = { details = it }) }
    }
    details?.let { job -> JobDetails(job, ui.phone.overview.recent.filter { it.jobId == job.id }, onDismiss = { details = null }) }
}

/** What is wrong, each in a sentence: a target the server or this phone cannot use, jobs that are stuck, no answer. */
@Composable
private fun Notices(ui: CompressSettingsUi) {
    Column(Modifier.fillMaxWidth()) {
        if (ui.loading && ui.overview == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp), color = HfpsTheme.colors.primary, trackColor = HfpsTheme.colors.muted)
        val line = Modifier.padding(start = RowPadding, end = RowPadding, top = 12.dp)
        (ui.nas as? CompressOffer.Unavailable)?.let { n ->
            // With this phone's own replace working, the library's reason is said as the library's (ADR 0025 A2).
            val reason = unavailableText(n.reason)
            val shown = if (ui.phone.offer == CompressOffer.Ready) reason.copy(text = stringResource(R.string.compress_unavailable_library, reason.text)) else reason
            ReasonLine(shown, HfpsTheme.typography.ui, HfpsTheme.colors.warning, line.testTag("compress-unavailable"))
        }
        (ui.phone.offer as? CompressOffer.Unavailable)?.takeIf { it != ui.nas }?.let { u ->
            ReasonLine(unavailableText(u.reason), HfpsTheme.typography.ui, HfpsTheme.colors.warning, line.testTag("compress-phone-unavailable"))
        }
        ui.info?.attention?.stalled?.takeIf { it > 0 }?.let { n ->
            Text(pluralStringResource(R.plurals.compress_attention, n, formatNumber(n, locale())), line, style = HfpsTheme.typography.ui, color = HfpsTheme.colors.warning)
        }
        if (ui.failed) Text(stringResource(R.string.compress_load_failed), line, style = HfpsTheme.typography.ui, color = HfpsTheme.colors.destructive)
    }
}

/** One card of "Now": the job, its stage in words, one bar, the time left, and what can be done with it. */
@Composable
private fun NowRow(card: NowCard, onPause: (CompressJob) -> Unit, onCancel: (CompressJob) -> Unit, onOpenTrash: () -> Unit, onReplaceNow: () -> Unit) {
    val job = card.job
    val stage = card.stage
    Column(Modifier.fillMaxWidth().padding(start = RowPadding, end = RowPadding, top = 12.dp, bottom = 4.dp).testTag("compress-running-row"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(job?.let { jobTitle(it) } ?: stringResource(R.string.compress_job_phone), style = HfpsTheme.typography.body, color = HfpsTheme.colors.cardForeground)
        val waits = stage is NowStage.Space || (stage as? NowStage.PhoneWaits)?.row?.error != null
        Text(stageText(stage), Modifier.testTag("compress-stage"), style = HfpsTheme.typography.ui, color = if (waits) HfpsTheme.colors.warning else HfpsTheme.colors.mutedForeground)
        job?.let { failuresText(it) }?.let { Text(it, style = HfpsTheme.typography.ui, color = HfpsTheme.colors.warning) }
        LinearProgressIndicator(
            progress = { card.fraction },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            color = HfpsTheme.colors.primary,
            trackColor = HfpsTheme.colors.muted,
        )
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(card.etaMs?.let { stringResource(R.string.compress_eta, minutesText(it)) }.orEmpty(), Modifier.weight(1f), style = HfpsTheme.typography.ui, color = HfpsTheme.colors.mutedForeground)
            if ((stage as? NowStage.Space)?.wait?.where == SpaceWait.WHERE_NAS) GhostButton(stringResource(R.string.trash_title), onOpenTrash, modifier = Modifier.testTag("compress-space-wait-trash"))
            if (stage is NowStage.PhoneWaits) GhostButton(stringResource(R.string.compress_phone_replace_now), onReplaceNow, modifier = Modifier.testTag("compress-phone-now"))
            // A folder's standing job is turned off by its switch.
            if (job != null && !job.auto) {
                GhostButton(stringResource(if (job.paused) R.string.compress_resume else R.string.compress_pause), { onPause(job) }, modifier = Modifier.testTag("compress-pause"))
                GhostButton(stringResource(R.string.compress_cancel), { onCancel(job) }, modifier = Modifier.testTag("compress-cancel"))
            }
        }
    }
}

@Composable
private fun stageText(stage: NowStage): String = when (stage) {
    NowStage.Paused -> stringResource(R.string.compress_job_paused)
    NowStage.PhoneNext -> stringResource(R.string.compress_now_phone_next)
    is NowStage.Space -> spaceWaitText(stage.wait)
    is NowStage.PhoneWaits -> rowState(stage.row)
    is NowStage.Server -> stringResource(R.string.compress_now_server, formatNumber(stage.at, locale()), formatNumber(stage.total, locale()))
    is NowStage.Phone -> stringResource(
        when (stage.phase) {
            CompressEngine.PHASE_DOWNLOADING -> R.string.compress_now_downloading
            CompressEngine.PHASE_VERIFYING -> R.string.compress_now_checking
            CompressEngine.PHASE_WRITING -> R.string.compress_now_replacing
            else -> R.string.compress_now_reporting
        },
        formatNumber(stage.at, locale()),
        formatNumber(stage.total, locale()),
    )
}

/** "Waiting for free space on the NAS: empty the trash" (the web's words, hoard-server 0.14.0), with what is free when known. */
@Composable
fun spaceWaitText(wait: SpaceWait): String = when {
    wait.where == SpaceWait.WHERE_WORK -> stringResource(R.string.compress_wait_space_work)
    wait.free != null -> stringResource(R.string.compress_wait_space_nas_free, bytes(wait.free!!))
    else -> stringResource(R.string.compress_wait_space_nas)
}

/** A job's failures by reason ("1 failed: the encoder failed"); null when nothing failed. Waits for room are not failures. */
@Composable
private fun failuresText(job: CompressJob): String? {
    val res = LocalResources.current
    val l = locale()
    return SpaceWait.failures(job).filterValues { it > 0 }.entries.sortedByDescending { it.value }.map { (reason, n) ->
        res.getQuantityString(R.plurals.compress_failed_count, n, formatNumber(n, l), CompressReasonTexts.inline(res, CompressReasonTexts.failed(res, reason)))
    }.joinToString("\n").ifEmpty { null }
}

/** Where a video is, and whose copy would be replaced: "This phone · DCIM/Camera". */
@Composable
private fun placeText(video: LargeVideo): String = when (video.target) {
    Compress.TARGET_PHONE -> stringResource(R.string.compress_job_phone) + " · " + video.folder
    Compress.TARGET_BACKUP -> stringResource(R.string.compress_place_backup) + " · " + video.folder
    else -> video.folder.ifEmpty { "/" }
}

/** Under the list while videos are chosen: their total and the next step (ADR 0026, principle 1). */
@Composable
private fun SelectedBar(total: Long, onCompress: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(HfpsTheme.colors.background), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalDivider(color = HfpsTheme.colors.hairline)
        Row(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.compress_selected_total, bytes(total)), Modifier.weight(1f).testTag("compress-selected-total"), style = HfpsTheme.typography.body, color = HfpsTheme.colors.foreground)
            PrimaryButton(stringResource(R.string.gallery_action_compress), onCompress, modifier = Modifier.testTag("compress-selected"))
        }
    }
}

/** What was saved in all, then one line per job; its details one tap away. */
@Composable
private fun History(ui: CompressSettingsUi, onOpenTrash: () -> Unit, onOpen: (CompressJob) -> Unit) {
    val o = ui.overview ?: return
    HfpsGroup(title = stringResource(R.string.compress_history_title)) {
        if (o.history.isEmpty() && o.running.isEmpty() && o.automatic.isEmpty()) {
            HfpsListRow(title = stringResource(R.string.compress_no_jobs))
            return@HfpsGroup
        }
        HfpsListRow(title = stringResource(R.string.compress_total_saved), value = bytes(o.saved), modifier = Modifier.testTag("compress-totals"))
        if (o.inTrash > 0) HfpsListRow(title = stringResource(R.string.compress_total_in_trash), value = bytes(o.inTrash), mark = RowMark.Screen, onClick = onOpenTrash)
        if (ui.phone.overview.saved > 0) HfpsListRow(title = stringResource(R.string.compress_total_phone), value = bytes(ui.phone.overview.saved))
        o.history.forEach { job ->
            val failed = SpaceWait.failures(job).values.sum() > 0
            val smaller = job.bytes.original - job.bytes.output
            HfpsListRow(
                title = jobTitle(job),
                value = when {
                    smaller > 0 -> "−" + bytes(smaller)
                    job.state == CompressJob.STATE_CANCELLED -> stringResource(R.string.compress_job_cancelled)
                    else -> null
                },
                icon = if (failed) PhosphorRegular.WarningCircle else null,
                iconTint = HfpsTheme.colors.warning,
                mark = RowMark.Screen,
                onClick = { onOpen(job) },
                modifier = Modifier.testTag("compress-history-row"),
            )
        }
    }
}

/** A past job: what it did, what it left out and why, and what this phone did with it ([phone]). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JobDetails(job: CompressJob, phone: List<CompressPhoneEntity>, onDismiss: () -> Unit) {
    val state = stringResource(
        when {
            job.state == CompressJob.STATE_CANCELLED -> R.string.compress_job_cancelled
            job.paused -> R.string.compress_job_paused
            else -> R.string.compress_job_done
        },
    )
    HfpsBottomSheet(onDismissRequest = onDismiss, title = jobTitle(job), subtitle = listOfNotNull(state, jobDate(job).takeIf { !job.name.isNullOrEmpty() }).joinToString(" · ")) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).semantics { testTagsAsResourceId = true }.testTag("compress-job-details")) {
            JobDetailsContent(job, phone)
        }
    }
}

@Composable
fun JobDetailsContent(job: CompressJob, phone: List<CompressPhoneEntity>) {
    val l = locale()
    // Replaced, with the original in the trash or emptied from it since.
    val compressed = (job.counts["replaced"] ?: 0) + (job.counts["purged"] ?: 0)
    HfpsGroup(footnote = stringResource(R.string.compress_restore_desc).takeIf { job.bytes.inTrash > 0 }) {
        HfpsListRow(title = stringResource(R.string.compress_badge_compressed), value = pluralStringResource(R.plurals.compress_videos, compressed, formatNumber(compressed, l)))
        if (job.bytes.original > 0) HfpsListRow(title = stringResource(R.string.compress_details_size), value = stringResource(R.string.compress_phone_sizes, bytes(job.bytes.original), bytes(job.bytes.output)))
        if (job.bytes.saved > 0) HfpsListRow(title = stringResource(R.string.compress_details_saved), value = bytes(job.bytes.saved))
        if (job.bytes.inTrash > 0) HfpsListRow(title = stringResource(R.string.compress_total_in_trash), value = bytes(job.bytes.inTrash))
    }
    val failures = failuresText(job)
    val skipped = job.skipped.filterValues { it > 0 }.entries.sortedByDescending { it.value }
    if (failures != null || skipped.isNotEmpty()) {
        HfpsGroup(title = stringResource(R.string.compress_details_left_out)) {
            failures?.let { HfpsListRow(title = it, icon = PhosphorRegular.WarningCircle, iconTint = HfpsTheme.colors.warning) }
            val res = LocalResources.current
            skipped.forEach { (reason, n) -> HfpsListRow(title = CompressReasonTexts.inline(res, CompressReasonTexts.skip(res, reason, n, formatNumber(n, l)))) }
        }
    }
    if (phone.isNotEmpty()) {
        HfpsGroup(title = stringResource(R.string.compress_job_phone)) {
            phone.forEach { row ->
                HfpsListRow(
                    title = row.path.substringAfterLast('/'),
                    subtitle = rowText(row),
                    icon = if (row.state == PhoneState.ABANDONED) PhosphorRegular.WarningCircle else null,
                    iconTint = HfpsTheme.colors.warning,
                    modifier = Modifier.testTag("compress-phone-row"),
                )
            }
        }
    }
}

@Composable
private fun jobDate(job: CompressJob): String = DateFormat.getDateInstance(DateFormat.MEDIUM, locale()).format(Date(job.createdAt))

/** A job's folder, or the day it was started when it was a selection. */
@Composable
private fun jobTitle(job: CompressJob): String = job.name?.ifEmpty { null } ?: jobDate(job)
