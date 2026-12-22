package dev.hfps.hoard.app.ui.compress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.ui.common.bytes
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.designsystem.components.GhostButton
import dev.hfps.hoard.designsystem.components.PrimaryButton
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.server.api.Compress
import dev.hfps.hoard.server.compress.CompressEngine
import dev.hfps.hoard.server.compress.CompressOffer
import dev.hfps.hoard.server.compress.CompressProgress
import dev.hfps.hoard.server.compress.PhoneError
import dev.hfps.hoard.server.compress.PhoneOverview
import dev.hfps.hoard.server.compress.PhoneReport
import dev.hfps.hoard.server.compress.PhoneState
import dev.hfps.hoard.server.db.CompressPhoneEntity
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.RowPadding
import dev.hfps.hoard.designsystem.components.SecondaryButton

/** What this phone has to do with the compressions (stateless, for goldens). */
data class PhoneCompressUi(
    val overview: PhoneOverview = PhoneOverview(emptyList(), emptyList(), emptyList()),
    val progress: CompressProgress = CompressProgress(),
    val offer: CompressOffer = CompressOffer.Hidden,
    /** The consent step runs (the system dialog may be up). */
    val asking: Boolean = false,
) {
    /** Videos waiting for the owner's consent ("ready to replace": the banner, ADR 0025 Amendment (2.8.1)). */
    val ready: Int get() = overview.waiting.size

    /**
     * A phone file is being written in place, or a started write waits to be redone: the copy that finishes it lives
     * in Hoard's storage, so Settings warns about uninstalling or clearing storage meanwhile.
     */
    val writing: Boolean get() = progress.phase == CompressEngine.PHASE_WRITING ||
        overview.active.any { it.writeStarted && it.state == PhoneState.WRITING }
}

/**
 * "3 compressed videos are ready to replace on this phone" with Continue, which starts the consent step (ADR 0025
 * Amendment (2.8.1)): on the Gallery; the Compress videos page has [NeedsYou]. Not dismissable; it goes when the videos
 * are replaced or kept.
 */
@Composable
fun ReplaceReadyBanner(count: Int, onContinue: () -> Unit, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(HfpsTheme.colors.card).padding(start = 12.dp, end = 4.dp).testTag("compress-ready-banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(PhosphorRegular.ArrowsIn, null, Modifier.size(18.dp), tint = HfpsTheme.colors.primary)
        Text(
            pluralStringResource(R.plurals.compress_phone_ready_banner, count, formatNumber(count, locale())),
            style = HfpsTheme.typography.ui,
            color = HfpsTheme.colors.cardForeground,
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
        )
        GhostButton(stringResource(R.string.compress_phone_ready_continue), onContinue, modifier = Modifier.testTag("compress-ready-continue"))
    }
}

/**
 * "Needs you" (ADR 0026 D): the phone's videos ready to be replaced (or put back), what it does to the phone's space and
 * what Android will ask. The only step of a compression that waits for the owner.
 */
@Composable
fun NeedsYou(waiting: List<CompressPhoneEntity>, enabled: Boolean, onReplace: () -> Unit, onKeep: () -> Unit) {
    val (back, replace) = waiting.partition(::isRestore)
    HfpsGroup(title = stringResource(R.string.compress_needs_you), modifier = Modifier.testTag("compress-phone-consent")) {
        Column(Modifier.fillMaxWidth().padding(horizontal = RowPadding, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            @Composable
            fun Line(text: Int, rows: List<CompressPhoneEntity>, bytes: Long) {
                if (rows.isEmpty()) return
                Text(pluralStringResource(text, rows.size, formatNumber(rows.size, locale()), bytes(bytes)), style = HfpsTheme.typography.body, color = HfpsTheme.colors.cardForeground)
            }
            Line(R.plurals.compress_phone_consent, replace, replace.sumOf { (it.sourceSize - it.targetSize).coerceAtLeast(0) })
            Line(R.plurals.compress_phone_consent_restore, back, back.sumOf { (it.targetSize - it.sourceSize).coerceAtLeast(0) })
            Text(stringResource(R.string.compress_phone_consent_why), style = HfpsTheme.typography.small, color = HfpsTheme.colors.mutedForeground)
            // The words of two buttons side by side break with large fonts: one under the other then.
            FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(stringResource(R.string.compress_phone_keep), onKeep, enabled = enabled, modifier = Modifier.testTag("compress-phone-keep"))
                PrimaryButton(stringResource(if (replace.isEmpty()) R.string.compress_phone_put_back else R.string.compress_phone_allow), onReplace, enabled = enabled, modifier = Modifier.testTag("compress-phone-allow"))
            }
        }
    }
}

/** A row that puts the original back (a restore, or the repair of a failed write). */
private fun isRestore(row: CompressPhoneEntity): Boolean = row.direction == Compress.DIRECTION_RESTORE || row.report == PhoneReport.NONE

/** A row's state in the owner's words ("Downloading", "Replaced · 412 MB saved", "Not replaced: changed on the phone"). */
@Composable
fun rowText(row: CompressPhoneEntity): String {
    val sizes = stringResource(R.string.compress_phone_sizes, bytes(row.sourceSize), bytes(row.targetSize))
    val state = rowState(row)
    return if (row.state == PhoneState.ABANDONED || row.state == PhoneState.ABANDON) state else "$state · $sizes"
}

/** The state alone ("Waiting to try again: not enough free space on the phone"). */
@Composable
fun rowState(row: CompressPhoneEntity): String {
    val restore = isRestore(row)
    return when (row.state) {
        PhoneState.DOWNLOADING -> if (row.nextAttemptAt != null && row.error != null) stringResource(R.string.compress_phone_state_retry) else stringResource(R.string.compress_phone_state_downloading)
        PhoneState.VERIFYING -> stringResource(R.string.compress_phone_state_verifying)
        PhoneState.VERIFIED -> when {
            row.error == PhoneError.PERMISSION && !row.writeStarted -> stringResource(R.string.compress_phone_waiting_permission)
            row.nextAttemptAt != null && row.error != null -> stringResource(R.string.compress_phone_state_waiting, waitText(row.error))
            else -> stringResource(R.string.compress_phone_state_verified)
        }
        // A write that backs off says why (no room, a failed write, MediaStore): Amendment (A2), "Review of #81".
        PhoneState.WRITING -> if (row.nextAttemptAt != null && row.error != null) {
            stringResource(R.string.compress_phone_state_waiting, waitText(row.error))
        } else {
            stringResource(if (restore) R.string.compress_phone_state_restoring else R.string.compress_phone_state_writing)
        }
        PhoneState.WRITTEN -> stringResource(R.string.compress_phone_state_written)
        PhoneState.REPORTED -> stringResource(if (restore) R.string.compress_phone_state_restored else R.string.compress_phone_state_reported)
        PhoneState.ABANDON, PhoneState.ABANDONED -> stringResource(R.string.compress_phone_state_abandoned, abandonText(row.abandonReason ?: row.error))
        else -> row.state
    }
}

@Composable
private fun waitText(reason: String?): String = when (reason) {
    PhoneError.SPACE -> stringResource(R.string.compress_phone_wait_space)
    PhoneError.WRITE -> stringResource(R.string.compress_phone_wait_write)
    PhoneError.PERMISSION -> stringResource(R.string.compress_phone_wait_permission)
    PhoneError.MEDIA -> stringResource(R.string.compress_phone_wait_media)
    PhoneError.VERIFY -> stringResource(R.string.compress_phone_wait_verify)
    else -> stringResource(R.string.compress_phone_reason_other)
}

@Composable
private fun abandonText(reason: String?): String = when (reason) {
    PhoneError.CHANGED -> stringResource(R.string.compress_phone_reason_changed)
    PhoneError.GONE -> stringResource(R.string.compress_phone_reason_gone)
    PhoneError.VERIFY -> stringResource(R.string.compress_phone_reason_verify)
    PhoneError.REFUSED -> stringResource(R.string.compress_phone_reason_refused)
    "not_found" -> stringResource(R.string.compress_phone_reason_cancelled)
    else -> stringResource(R.string.compress_phone_reason_other)
}
