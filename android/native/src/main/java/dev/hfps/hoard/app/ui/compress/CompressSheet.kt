package dev.hfps.hoard.app.ui.compress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.app.AppContainer
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.compress.CompressFolder
import dev.hfps.hoard.app.compress.CompressPart
import dev.hfps.hoard.app.ui.common.LocalToaster
import dev.hfps.hoard.app.ui.common.bytes
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.designsystem.components.HfpsBottomSheet
import dev.hfps.hoard.designsystem.components.HfpsChoiceRow
import dev.hfps.hoard.designsystem.components.PrimaryButton
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.server.api.Compress
import dev.hfps.hoard.server.api.CompressJob
import dev.hfps.hoard.server.api.ServerException
import dev.hfps.hoard.server.compress.CompressGate
import dev.hfps.hoard.server.compress.CompressOffer
import dev.hfps.hoard.server.compress.CompressSheetState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.HfpsSwitchRow
import dev.hfps.hoard.designsystem.components.HfpsSheetActions
import dev.hfps.hoard.designsystem.components.SecondaryButton

/**
 * What a compression sheet is about: a selection or a folder ([parts], one per target), or a folder's "Compress
 * automatically" ([autoFolder]: the switch's sheet, with "Also compress the N videos already there").
 */
data class CompressRequest(
    val parts: List<CompressPart>,
    /** Videos of the selection no target takes (on this phone only, uploads). */
    val leftOut: Int = 0,
    val autoFolder: CompressFolder? = null,
)

/**
 * "Compress videos" (ADR 0026 D): the outcome first (the server's estimate: "3.1 GB → about 1.2 GB", "about 14 min"),
 * then the quality, what is left out and why, where the originals go, and Start. The automatic variant turns a folder's
 * standing job on (or off).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CompressSheet(container: AppContainer, request: CompressRequest, onDismiss: () -> Unit, onStarted: () -> Unit = {}) {
    val compress = container.compress
    val info by compress.info.collectAsState()
    val nas by compress.nasOffer.collectAsState()
    val backup by compress.backupOffer.collectAsState()
    val phone by compress.phoneOffer.collectAsState()
    val res = LocalResources.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val auto = request.autoFolder != null
    var state by remember { mutableStateOf(CompressSheetState(request.parts.firstOrNull()?.target ?: Compress.TARGET_NAS, CompressGate.profiles(info, auto), auto = auto)) }
    var autoJob by remember { mutableStateOf<CompressJob?>(null) }
    var autoChecked by remember { mutableStateOf(!auto) }

    LaunchedEffect(Unit) {
        compress.recheckPhone()
        compress.refresh()
    }
    if (auto) {
        LaunchedEffect(request.autoFolder) {
            autoJob = runCatching { compress.automaticJob(request.autoFolder!!) }.getOrNull()
            autoChecked = true
        }
    }
    // The offer of every part's target: a part whose target is not usable shows the server's reason instead.
    val blocked = request.parts.mapNotNull { p ->
        when (val o = when (p.target) { Compress.TARGET_BACKUP -> backup; Compress.TARGET_PHONE -> phone; else -> nas }) {
            is CompressOffer.Unavailable -> o.reason
            CompressOffer.Hidden -> CompressGate.REASON_UNKNOWN
            CompressOffer.Ready -> null
        }
    }.firstOrNull()

    LaunchedEffect(state.profile, blocked) {
        if (blocked != null || request.parts.isEmpty()) {
            state = state.copy(loading = false)
            return@LaunchedEffect
        }
        state = state.copy(loading = true, estimate = null, error = null)
        try {
            compress.estimate(request.parts, state.profile) { summary -> state = state.withEstimate(summary) }
            state = state.copy(loading = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            state = state.failed((e as? ServerException)?.let { it.reason ?: it.code } ?: "offline")
        }
    }

    HfpsBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("compress-sheet"),
        title = stringResource(if (auto) R.string.compress_auto_title else R.string.compress_title),
        subtitle = request.autoFolder?.label,
    ) {
        CompressSheetContent(
            state = state,
            targets = request.parts.map { it.target }.distinct(),
            leftOut = request.leftOut,
            trashDays = info?.trashDays ?: 30,
            unavailable = blocked,
            autoFolder = request.autoFolder?.label,
            autoOn = autoJob,
            autoKnown = autoChecked,
            onProfile = { state = state.withProfile(it) },
            onAlsoExisting = { state = state.copy(alsoExisting = it) },
            onCancel = onDismiss,
            onTurnOff = {
                val job = autoJob ?: return@CompressSheetContent
                scope.launch {
                    runCatching { compress.autoOff(job) }
                        .onSuccess { toaster.show(res.getString(R.string.compress_auto_off)); onDismiss() }
                        .onFailure { toaster.show(res.getString(R.string.compress_load_failed)) }
                }
            },
            onStart = {
                state = state.copy(starting = true)
                scope.launch {
                    try {
                        var queued = 0
                        if (auto) {
                            compress.start(request.parts, state.profile, auto = true, name = request.autoFolder?.label)
                            if (state.alsoExisting) queued += compress.start(request.parts, state.profile).sumOf { it.queued ?: 0 }
                            toaster.show(res.getString(R.string.compress_auto_on))
                        } else {
                            queued = compress.start(request.parts, state.profile).sumOf { it.queued ?: 0 }
                            toaster.show(res.getQuantityString(R.plurals.compress_started, queued, formatNumberPlain(queued)))
                        }
                        onStarted()
                        onDismiss()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        val s = e as? ServerException
                        toaster.show(CompressReasonTexts.inline(res, CompressReasonTexts.start(res, s?.reason ?: s?.code ?: "offline")))
                        state = state.copy(starting = false)
                    }
                }
            },
        )
    }
}

private fun formatNumberPlain(n: Int): String = java.text.NumberFormat.getIntegerInstance().format(n)

/** The sheet without its data (goldens). */
@Composable
fun CompressSheetContent(
    state: CompressSheetState,
    targets: List<String>,
    leftOut: Int,
    trashDays: Int,
    unavailable: String?,
    autoFolder: String? = null,
    autoOn: CompressJob? = null,
    autoKnown: Boolean = true,
    onProfile: (String) -> Unit = {},
    onAlsoExisting: (Boolean) -> Unit = {},
    onCancel: () -> Unit = {},
    onStart: () -> Unit = {},
    onTurnOff: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        @Composable
        fun Line(text: String, modifier: Modifier = Modifier, color: Color = HfpsTheme.colors.mutedForeground) {
            Text(text, style = HfpsTheme.typography.small, color = color, modifier = modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp))
        }
        if (autoFolder != null) Line(stringResource(R.string.compress_auto_desc))
        if (unavailable != null || targets.isEmpty()) {
            if (unavailable != null) {
                ReasonLine(unavailableText(unavailable), HfpsTheme.typography.body, HfpsTheme.colors.warning, Modifier.padding(start = 2.dp, end = 2.dp, top = 12.dp).testTag("compress-unavailable"))
            } else {
                Line(stringResource(R.string.compress_none_in_selection))
            }
            HfpsSheetActions { SecondaryButton(stringResource(R.string.t_common_close), onCancel) }
            return@Column
        }
        if (autoOn != null) {
            // The folder is compressed automatically already: the sheet turns it off.
            HfpsGroup { HfpsListRow(title = stringResource(R.string.compress_auto_on)) }
            HfpsSheetActions {
                SecondaryButton(stringResource(R.string.t_common_close), onCancel)
                PrimaryButton(stringResource(R.string.compress_auto_turn_off), onTurnOff, modifier = Modifier.testTag("compress-auto-off"))
            }
            return@Column
        }
        val e = state.estimate
        Outcome(state)
        // What the compressed copies lose is said before the choice.
        if (e?.hdr10Plus == true) Line(stringResource(R.string.compress_warn_hdr10plus), color = HfpsTheme.colors.warning)
        if (state.profiles.size > 1) {
            HfpsGroup(title = stringResource(R.string.compress_profile_label), cardModifier = Modifier.selectableGroup()) {
                for (id in state.profiles) {
                    val (name, desc) = profileText(id)
                    HfpsChoiceRow(name, state.profile == id, { onProfile(id) }, detail = desc, modifier = Modifier.testTag("compress-profile-$id"))
                }
            }
        }
        if (autoFolder != null && e != null && e.encode > 0) {
            HfpsGroup {
                HfpsSwitchRow(
                    title = pluralStringResource(R.plurals.compress_auto_existing, e.encode, formatNumber(e.encode, locale())),
                    checked = state.alsoExisting,
                    onCheckedChange = onAlsoExisting,
                    modifier = Modifier.testTag("compress-also-existing"),
                )
            }
        }
        LeftOut(e?.skipped.orEmpty(), leftOut)
        // Where the originals go, for how long, and what else happens to the files.
        Line(stringResource(R.string.compress_originals_to_trash, trashDays.toString()), Modifier.padding(top = 8.dp).testTag("compress-originals"))
        for (t in targets) {
            val text = when (t) {
                Compress.TARGET_BACKUP -> stringResource(R.string.compress_target_backup)
                // ADR 0025 "What else sees it": a cloud app may upload the file again.
                Compress.TARGET_PHONE -> stringResource(R.string.compress_target_phone) + " " + stringResource(R.string.compress_warn_other_backup_apps)
                else -> stringResource(R.string.compress_target_nas)
            }
            Line(text, Modifier.testTag("compress-target-$t"))
        }
        if (e?.metaSaved == true) Line(stringResource(R.string.compress_meta_saved))
        HfpsSheetActions {
            SecondaryButton(stringResource(android.R.string.cancel), onCancel)
            PrimaryButton(
                if (autoFolder != null) stringResource(R.string.compress_auto_switch) else stringResource(R.string.compress_start),
                onStart,
                enabled = state.canStart && autoKnown,
                modifier = Modifier.testTag("compress-start"),
            )
        }
    }
}

/** What the sheet leads with (ADR 0026 D): "3.1 GB → about 1.2 GB" in large type, then how many videos and how long. */
@Composable
private fun Outcome(state: CompressSheetState) {
    val e = state.estimate
    val l = locale()
    val muted = HfpsTheme.colors.mutedForeground
    Column(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 12.dp).testTag("compress-estimate"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            state.error != null -> ReasonLine(CompressReasonTexts.start(LocalResources.current, state.error.orEmpty()), HfpsTheme.typography.body, HfpsTheme.colors.destructive)
            e == null -> Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), color = HfpsTheme.colors.primary, strokeWidth = 2.dp)
                Text(stringResource(R.string.compress_estimating), style = HfpsTheme.typography.body, color = muted)
            }
            else -> {
                if (e.encode > 0) {
                    Text(stringResource(R.string.compress_outcome, bytes(e.size), bytes(e.estSize)), style = HfpsTheme.typography.numberLarge, color = HfpsTheme.colors.foreground)
                    val videos = pluralStringResource(R.plurals.compress_progress, e.videos, formatNumber(e.encode, l), formatNumber(e.videos, l))
                    Text(
                        (if (e.subfolders > 0) pluralStringResource(R.plurals.compress_estimate_with_subfolders, e.subfolders, videos, formatNumber(e.subfolders, l)) else videos) +
                            " · " + stringResource(R.string.compress_outcome_time, minutesText(e.estMs)),
                        style = HfpsTheme.typography.body,
                        color = muted,
                    )
                } else if (e.pending == 0) {
                    Text(stringResource(R.string.compress_estimate_nothing), style = HfpsTheme.typography.body, color = muted)
                }
                if (e.pending > 0) Text(stringResource(R.string.compress_estimate_pending), style = HfpsTheme.typography.small, color = muted)
            }
        }
    }
}

/** "4 videos are left out", closed; a tap says why ([skipped] by reason, and [elsewhere] that no target takes). */
@Composable
private fun LeftOut(skipped: List<Pair<String, Int>>, elsewhere: Int) {
    val n = skipped.sumOf { it.second } + elsewhere
    if (n <= 0) return
    var open by remember { mutableStateOf(false) }
    HfpsGroup {
        HfpsListRow(
            title = pluralStringResource(R.plurals.compress_left_out_title, n, formatNumber(n, locale())),
            onClick = { open = !open },
            onClickLabel = stringResource(R.string.compress_left_out_why),
            modifier = Modifier.testTag("compress-left-out"),
            trailing = { Icon(if (open) PhosphorRegular.CaretUp else PhosphorRegular.CaretDown, null, Modifier.size(16.dp), tint = HfpsTheme.colors.mutedForeground) },
            supporting = if (open) {
                {
                    for ((reason, count) in skipped) ReasonLine(skipText(reason, count), HfpsTheme.typography.small, HfpsTheme.colors.mutedForeground)
                    if (elsewhere > 0) Text(pluralStringResource(R.plurals.compress_left_out, elsewhere, formatNumber(elsewhere, locale())), style = HfpsTheme.typography.small, color = HfpsTheme.colors.mutedForeground)
                }
            } else {
                null
            },
        )
    }
}
