package dev.hfps.hoard.app.compress

import dev.hfps.hoard.server.api.Compress
import dev.hfps.hoard.server.api.CompressJob
import dev.hfps.hoard.server.api.CompressSelect
import dev.hfps.hoard.server.api.Item
import dev.hfps.hoard.server.compress.CompressEngine
import dev.hfps.hoard.server.compress.CompressOverview
import dev.hfps.hoard.server.compress.CompressProgress
import dev.hfps.hoard.server.compress.PhoneOverview
import dev.hfps.hoard.server.compress.SpaceWait
import dev.hfps.hoard.server.db.CompressPhoneEntity

/*
 * What the Compress videos page shows (ADR 0026 D), pure and JVM-tested (CompressPageTest): the cards of "Now" and the
 * largest videos left to compress.
 */

/** Where a job stands, one stage at a time. */
sealed interface NowStage {
    data object Paused : NowStage

    /** Videos wait for room (`no_space`): the owner frees it. */
    data class Space(val wait: SpaceWait) : NowStage

    /** The server compresses video [at] of [total]. */
    data class Server(val at: Int, val total: Int) : NowStage

    /** This phone downloads, checks, writes or reports ([phase], [CompressEngine]'s) video [at] of [total]. */
    data class Phone(val phase: String, val at: Int, val total: Int) : NowStage

    /** This phone goes on with [row] later (its state and error say why). */
    data class PhoneWaits(val row: CompressPhoneEntity) : NowStage

    /** Compressed on the server; the phone has not started on it. */
    data object PhoneNext : NowStage
}

/** One card of "Now": a job of the server, or ([job] null) replaces of this phone that belong to no unfinished job. */
data class NowCard(
    val job: CompressJob?,
    val stage: NowStage,
    /** 0..1: how far the stage's videos are. */
    val fraction: Float,
    val etaMs: Long? = null,
)

object NowCards {
    /** Job item states whose video is still to be compressed on the server. */
    private val ENCODE = setOf("queued", "estimating", "encoding", "verifying")

    fun of(overview: CompressOverview?, phone: PhoneOverview, progress: CompressProgress): List<NowCard> {
        val running = progress.takeIf { it.running && it.phase != null && it.phase != CompressEngine.PHASE_LISTING }
        val current = running?.let { p -> phone.active.firstOrNull { it.path.substringAfterLast('/') == p.name } }
        val jobs = overview?.let { o -> o.running + o.automatic.filter { it.progress.toDo > 0 } }.orEmpty()
        val cards = jobs.mapNotNull { job -> card(job, overview?.spaceWaits?.get(job.id), phone, running?.takeIf { current?.jobId == job.id }) }
        val known = jobs.map { it.id }.toSet()
        val others = phone.active.filter { it.jobId !in known }
        val own = running?.takeIf { current == null || current.jobId !in known }
        return cards + listOfNotNull(
            when {
                own != null -> phoneCard(null, own, done = 0, total = others.size.coerceAtLeast(1))
                others.isNotEmpty() -> NowCard(null, NowStage.PhoneWaits(others.first()), 0f)
                else -> null
            },
        )
    }

    /** Null when all that is left of [job] waits for the owner's consent: "Needs you" says it. */
    private fun card(job: CompressJob, wait: SpaceWait?, phone: PhoneOverview, running: CompressProgress?): NowCard? {
        // The server counts what it skipped as done; it is not part of "12 of 28".
        val done = (job.progress.done - job.skipped.values.sum()).coerceAtLeast(0)
        val total = done + job.progress.toDo
        val encode = job.counts.filterKeys { it in ENCODE }.values.sum()
        val part = (job.progress.current?.percent ?: 0) / 100f
        val rows = phone.active.filter { it.jobId == job.id }
        val consent = phone.waiting.count { it.jobId == job.id }
        fun at(stage: NowStage) = NowCard(job, stage, fraction(done, 0f, total), job.progress.etaMs?.takeIf { it > 0 })
        return when {
            // Nothing moves: no time left to say.
            job.paused -> at(NowStage.Paused).copy(etaMs = null)
            wait != null && wait.items > 0 -> at(NowStage.Space(wait)).copy(etaMs = null)
            encode > 0 || job.target != Compress.TARGET_PHONE -> {
                val before = if (encode > 0) (total - encode).coerceAtLeast(0) else done
                at(NowStage.Server((before + 1).coerceAtMost(total), total)).copy(fraction = fraction(before, part, total))
            }
            running != null -> phoneCard(job, running, done, total)
            rows.isNotEmpty() -> at(NowStage.PhoneWaits(rows.first()))
            consent >= job.progress.toDo -> null
            else -> at(NowStage.PhoneNext)
        }
    }

    private fun phoneCard(job: CompressJob?, p: CompressProgress, done: Int, total: Int): NowCard {
        val part = if (p.phase == CompressEngine.PHASE_DOWNLOADING && p.size > 0) p.done.toFloat() / p.size else 0f
        return NowCard(job, NowStage.Phone(p.phase!!, (done + 1).coerceAtMost(total), total), fraction(done, part, total))
    }

    private fun fraction(done: Int, part: Float, total: Int): Float = if (total <= 0) 0f else ((done + part) / total).coerceIn(0f, 1f)
}

/** A video that can be compressed: where it is ([folder], as the Gallery says it) and what would do it ([target]). */
data class LargeVideo(val id: String, val name: String, val folder: String, val size: Long, val target: String)

object LargestVideos {
    const val SHOWN = 20

    /**
     * The videos of [items] (with their Gallery folder) that a usable target ([targets]) takes, the largest first;
     * neither those already compressed nor those in an unfinished job ([busy]).
     */
    fun candidates(items: List<Pair<Item, String>>, busy: Set<String>, targets: Set<String>, physicalId: String?): List<LargeVideo> =
        items.mapNotNull { (item, folder) ->
            if (item.compressed != null || item.id in busy) return@mapNotNull null
            val target = CompressTargets.of(item, physicalId, Compress.TARGET_PHONE in targets)?.takeIf { it in targets } ?: return@mapNotNull null
            val file = item.files.filter { it.role == "video" }.maxByOrNull { it.size } ?: return@mapNotNull null
            LargeVideo(item.id, file.name, folder, file.size, target)
        }.sortedWith(compareByDescending<LargeVideo> { it.size }.thenBy { it.id })

    /** A choice of them as the sheet takes it: one part per target. */
    fun parts(videos: List<LargeVideo>): List<CompressPart> =
        videos.groupBy { it.target }.map { (target, v) -> CompressPart(target, CompressSelect(itemIds = v.map { it.id }), v.size) }
}
