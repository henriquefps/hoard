package dev.hfps.hoard.app.compress

import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.server.api.Compress
import dev.hfps.hoard.server.api.CompressCurrent
import dev.hfps.hoard.server.api.CompressJob
import dev.hfps.hoard.server.api.FileLocation
import dev.hfps.hoard.server.api.Item
import dev.hfps.hoard.server.api.ItemCompressed
import dev.hfps.hoard.server.api.ItemFile
import dev.hfps.hoard.server.compress.CompressEngine
import dev.hfps.hoard.server.compress.CompressOverview
import dev.hfps.hoard.server.compress.CompressProgress
import dev.hfps.hoard.server.compress.PhoneError
import dev.hfps.hoard.server.compress.PhoneOverview
import dev.hfps.hoard.server.compress.PhoneReport
import dev.hfps.hoard.server.compress.PhoneState
import dev.hfps.hoard.server.compress.SpaceWait
import dev.hfps.hoard.server.db.CompressPhoneEntity
import org.junit.Test
import dev.hfps.hoard.server.api.CompressProgress as JobProgress

/** ADR 0026 D: the cards of "Now" and the largest videos left to compress. */
class CompressPageTest {
    private val idle = CompressProgress()
    private val noPhone = PhoneOverview.of(emptyList())

    private fun job(id: String, target: String = Compress.TARGET_NAS, done: Int, toDo: Int, counts: Map<String, Int> = emptyMap(), skipped: Int = 0, percent: Int? = null, auto: Boolean = false, paused: Boolean = false) = CompressJob(
        id = id, target = target, auto = auto, paused = paused, counts = counts, skipped = if (skipped > 0) mapOf("efficient" to skipped) else emptyMap(),
        progress = JobProgress(done, toDo, etaMs = 60_000, current = percent?.let { CompressCurrent("1", "i", "encoding", it) }),
    )

    private fun row(id: String, job: String, state: String, error: String? = null, next: Long? = null) = CompressPhoneEntity(
        id = id, jobId = job, volume = "primary", path = "DCIM/Camera/$id.mp4", absolute = "/storage/emulated/0/DCIM/Camera/$id.mp4", direction = Compress.DIRECTION_COMPRESS,
        sourceFingerprint = "a", sourceSha256 = null, sourceSize = 100, targetFingerprint = "b", targetSha256 = "b", targetSize = 10, state = state, error = error, nextAttemptAt = next, report = PhoneReport.REPLACED,
    )

    private fun cards(jobs: List<CompressJob>, rows: List<CompressPhoneEntity> = emptyList(), progress: CompressProgress = idle) =
        NowCards.of(CompressOverview.of(jobs), PhoneOverview.of(rows), progress)

    @Test
    fun theServersStageCountsTheVideoItIsOnWithoutTheSkippedOnes() {
        val card = cards(listOf(job("1", done = 15, toDo = 17, skipped = 4, counts = mapOf("queued" to 16, "encoding" to 1, "replaced" to 11), percent = 50))).single()
        assertThat(card.stage).isEqualTo(NowStage.Server(12, 28))
        assertThat(card.fraction).isWithin(0.001f).of(11.5f / 28)
        assertThat(card.etaMs).isEqualTo(60_000)
    }

    @Test
    fun aPhoneJobGoesFromTheServerToThePhone() {
        // Two of four compressed and downloading would only be half the story: the server's part shows first.
        val encoding = job("p", Compress.TARGET_PHONE, done = 0, toDo = 4, counts = mapOf("ready" to 2, "queued" to 1, "encoding" to 1))
        val rows = listOf(row("a", "p", PhoneState.DOWNLOADING))
        val downloading = CompressProgress(true, CompressEngine.PHASE_DOWNLOADING, "a.mp4", 5, 10)
        assertThat(cards(listOf(encoding), rows, downloading).single().stage).isEqualTo(NowStage.Server(3, 4))
        val ready = encoding.copy(counts = mapOf("ready" to 3, "replaced" to 1), progress = JobProgress(1, 3))
        val card = cards(listOf(ready), rows, downloading).single()
        assertThat(card.stage).isEqualTo(NowStage.Phone(CompressEngine.PHASE_DOWNLOADING, 2, 4))
        assertThat(card.fraction).isWithin(0.001f).of(1.5f / 4)
        // Not started, then waiting to try again.
        assertThat(cards(listOf(ready)).single().stage).isEqualTo(NowStage.PhoneNext)
        val waits = row("a", "p", PhoneState.WRITING, PhoneError.SPACE, next = 9)
        assertThat(cards(listOf(ready), listOf(waits)).single().stage).isEqualTo(NowStage.PhoneWaits(waits))
    }

    @Test
    fun whatOnlyWaitsForTheOwnerIsNotInNow() {
        val ready = job("p", Compress.TARGET_PHONE, done = 0, toDo = 2, counts = mapOf("ready" to 2))
        val consent = listOf(row("a", "p", PhoneState.VERIFIED, PhoneError.PERMISSION), row("b", "p", PhoneState.VERIFIED, PhoneError.PERMISSION))
        assertThat(cards(listOf(ready), consent)).isEmpty()
        // One more still to come: it is.
        assertThat(cards(listOf(ready), consent.take(1)).single().stage).isEqualTo(NowStage.PhoneNext)
    }

    @Test
    fun aPauseAndAWaitForRoomComeFirst() {
        val counts = mapOf("queued" to 3)
        assertThat(cards(listOf(job("1", done = 1, toDo = 3, counts = counts, paused = true))).single()).isEqualTo(NowCard(job("1", done = 1, toDo = 3, counts = counts, paused = true), NowStage.Paused, 0.25f, etaMs = null))
        val full = job("1", done = 1, toDo = 3, counts = counts).copy(failed = mapOf("no_space" to 2))
        assertThat(cards(listOf(full)).single().stage).isEqualTo(NowStage.Space(SpaceWait(2)))
    }

    @Test
    fun automaticFoldersShowWhileTheyWorkAndOrphanReplacesAreThePhones() {
        val idleFolder = job("f1", done = 6, toDo = 0, auto = true)
        val working = job("f2", done = 6, toDo = 1, auto = true, counts = mapOf("encoding" to 1))
        assertThat(cards(listOf(idleFolder, working)).map { it.job?.id }).containsExactly("f2")
        // A restore belongs to a job that ended long ago.
        val restore = row("r", "old", PhoneState.DOWNLOADING)
        assertThat(cards(emptyList(), listOf(restore)).single()).isEqualTo(NowCard(null, NowStage.PhoneWaits(restore), 0f))
        assertThat(cards(emptyList(), listOf(restore), CompressProgress(true, CompressEngine.PHASE_WRITING, "r.mp4")).single().stage).isEqualTo(NowStage.Phone(CompressEngine.PHASE_WRITING, 1, 1))
        // Looking for work is not work.
        assertThat(NowCards.of(null, noPhone, CompressProgress(true, CompressEngine.PHASE_LISTING))).isEmpty()
    }

    private val nas = FileLocation(source = "nas", folderId = "f", path = "2024/a.mp4")
    private val phone = FileLocation(source = "mirror", rootId = "r", path = "DCIM/Camera/a.mp4", onDevice = true, physicalDeviceId = "me")

    private fun video(id: String, size: Long, vararg at: FileLocation, compressed: Boolean = false) =
        Item(id, 1, kind = "video", files = listOf(ItemFile("v1:$id", "video", "$id.mp4", size = size, locations = at.toList())), compressed = if (compressed) ItemCompressed(from = "x") else null) to "folder"

    @Test
    fun theLargestVideosLeaveOutTheCompressedTheBusyAndWhatNoUsableTargetTakes() {
        val items = listOf(video("small", 1, nas), video("big", 9, nas), video("done", 99, nas, compressed = true), video("busy", 50, nas), video("mine", 7, phone), video("upload", 60))
        val all = LargestVideos.candidates(items, setOf("busy"), setOf(Compress.TARGET_NAS, Compress.TARGET_PHONE), "me")
        assertThat(all.map { it.id }).containsExactly("big", "mine", "small").inOrder()
        assertThat(all.first()).isEqualTo(LargeVideo("big", "big.mp4", "folder", 9, Compress.TARGET_NAS))
        // The library cannot be written: only this phone's.
        assertThat(LargestVideos.candidates(items, emptySet(), setOf(Compress.TARGET_PHONE), "me").map { it.id }).containsExactly("mine")
        val parts = LargestVideos.parts(all)
        assertThat(parts.map { it.target to it.select.itemIds }).containsExactly(Compress.TARGET_NAS to listOf("big", "small"), Compress.TARGET_PHONE to listOf("mine"))
    }
}
