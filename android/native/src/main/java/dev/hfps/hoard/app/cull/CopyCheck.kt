package dev.hfps.hoard.app.cull

import dev.hfps.hoard.app.transfers.FolderPlace
import dev.hfps.hoard.app.transfers.TransferPlace
import dev.hfps.hoard.app.transfers.TransferView
import dev.hfps.hoard.app.transfers.sameFolder
import dev.hfps.hoard.smb.ErrorCode
import dev.hfps.hoard.smb.HoardSmbException
import dev.hfps.hoard.smb.IsoTime
import dev.hfps.hoard.smb.SmbEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs

/*
 * Copying only what is new (ADR 0026 B): which files of a copy are already in its destination folder, from one
 * read-only listing of the source folder and one of the destination. The owner may format the card after a copy, so any
 * doubt means "not there". This only shortens a copy: it never marks, hides or deletes a photo, and nothing that
 * deletes may use it.
 */

/** FAT keeps modified times to 2 s. */
private const val TIME_TOLERANCE_MS = 2_000L

/** 1980-01-02 UTC. FAT's "no time" is 1980-01-01 in some time zone: two files without a time are not the same file. */
private const val FIRST_KNOWN_TIME_MS = 315_619_200_000L

/** How long both folders may take to answer; later, nothing counts as there. */
private const val LIST_TIMEOUT_MS = 10_000L

/** Both ends of a copy as they are now (culling's own list of the source is as old as its opening). */
data class CopyFolders(val source: List<SmbEntry>, val destination: List<SmbEntry>)

private fun knownTime(entry: SmbEntry): Long? = IsoTime.parse(entry.modifiedAt)?.takeIf { it >= FIRST_KNOWN_TIME_MS }

/** Same name ignoring case, same size, and same modified time within 2 s, all of them known. */
fun isCopyOf(source: SmbEntry, entry: SmbEntry): Boolean {
    if (source.isDirectory || entry.isDirectory) return false
    if (!entry.name.equals(source.name, ignoreCase = true)) return false
    if (source.size <= 0 || entry.size != source.size) return false
    val from = knownTime(source) ?: return false
    val to = knownTime(entry) ?: return false
    return abs(from - to) <= TIME_TOLERANCE_MS
}

/**
 * What is left of this plan with both [folders] listed (null: not known, so everything is). A shot counts as copied
 * only when every file it would copy is there; of the others, only the missing files are left.
 */
fun CopyPlan.missingFrom(folders: CopyFolders?): CopyPlan {
    if (folders == null) return this
    val source = folders.source.associateBy { it.name }
    val destination = folders.destination.groupBy { it.name.lowercase(Locale.ROOT) }
    return copyPlanOf(
        items.filterNot { item ->
            val now = source[item.file.name]
            now != null && destination[now.name.lowercase(Locale.ROOT)].orEmpty().any { isCopyOf(now, it) }
        },
    )
}

/**
 * The transfers that matter to a copy into [target]: whether one is on its way there ([copying]; also one waiting for a
 * conflict answer: it goes on as soon as it has it), and how many ended ([ended]: when it changes, what is there may have
 * changed). A failed or cancelled one does not count as copying.
 */
data class CopyJobs(val target: FolderPlace?, val copying: Boolean, val ended: Int) {
    companion object {
        fun of(transfers: List<TransferView>, target: FolderPlace?) = CopyJobs(
            target,
            copying = target != null && transfers.any { t ->
                t.active && sameFolder(target, FolderPlace(TransferPlace(t.row.destLocationId, t.row.destShare.ifEmpty { null }, t.row.destTreeUri), t.row.destPath))
            },
            ended = transfers.count { !it.active },
        )

        fun flow(transfers: Flow<List<TransferView>>, target: FolderPlace?): Flow<CopyJobs> = transfers.map { of(it, target) }.distinctUntilChanged()
    }
}

/**
 * Lists both ends of a copy, or null when either fails or they take longer than [timeoutMs] together. A destination
 * folder that does not exist yet is an empty one.
 */
suspend fun listCopyFolders(
    scope: CoroutineScope,
    source: suspend () -> List<SmbEntry>,
    destination: suspend () -> List<SmbEntry>,
    timeoutMs: Long = LIST_TIMEOUT_MS,
): CopyFolders? {
    // A job of its own: a call blocked on a hung share does not end with the timeout.
    val listing = scope.async {
        runCatching {
            val there = try {
                destination()
            } catch (e: HoardSmbException) {
                if (e.code == ErrorCode.NOT_FOUND) emptyList() else throw e
            }
            CopyFolders(source(), there)
        }.getOrNull()
    }
    return try {
        withTimeoutOrNull(timeoutMs) { listing.await() }
    } finally {
        listing.cancel()
    }
}
