package dev.hfps.hoard.app.cull

import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.app.transfers.FolderPlace
import dev.hfps.hoard.app.transfers.TransferPlace
import dev.hfps.hoard.app.transfers.TransferView
import dev.hfps.hoard.data.TransferEntity
import dev.hfps.hoard.smb.ErrorCode
import dev.hfps.hoard.smb.HoardSmbException
import dev.hfps.hoard.smb.IsoTime
import dev.hfps.hoard.smb.SmbEntry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.IOException

/** Copying only what is new (ADR 0026 B): a false "already there" loses photos, so every doubt must be "not there". */
class CopyCheckTest {
    private val taken = IsoTime.parse("2026-12-20T15:04:06.000Z")!!

    private fun entry(name: String, size: Long = 25_000_000, modified: Long? = taken, folder: Boolean = false) =
        SmbEntry(name, "x/$name", folder, size, modified?.let(IsoTime::format), false)

    private fun file(name: String) = ShotFile(name, "DCIM/$name", 25_000_000, IsoTime.format(taken), taken)
    private fun pair(stem: String) = Shot(stem.lowercase(), stem, file("$stem.ARW"), file("$stem.JPG"), emptyList())
    private fun raw(stem: String) = Shot(stem.lowercase(), stem, file("$stem.ARW"), null, emptyList())

    /** Whether one RAW, listed at the source as [source], counts as copied with [there] at the destination. */
    private fun copied(vararg there: SmbEntry, source: SmbEntry = entry("DSC1.ARW")): Boolean =
        planCopy(listOf(raw("DSC1")), CopyFiles.Both).missingFrom(CopyFolders(listOf(source), there.toList())).items.isEmpty()

    @Test fun `the same name, size and time is there`() = assertThat(copied(entry("DSC1.ARW"))).isTrue()

    @Test
    fun `another name is not there, another case is`() {
        assertThat(copied()).isFalse()
        assertThat(copied(entry("DSC2.ARW"))).isFalse()
        assertThat(copied(entry("DSC1.ARW.part"), entry("DSC1 (1).ARW"))).isFalse()
        assertThat(copied(entry("dsc1.arw"))).isTrue()
    }

    @Test
    fun `another size is not there`() {
        assertThat(copied(entry("DSC1.ARW", size = 24_999_999))).isFalse()
        assertThat(copied(entry("DSC1.ARW", size = 0))).isFalse()
        // A size that cannot be read is listed as 0 on both sides.
        assertThat(copied(entry("DSC1.ARW", size = 0), source = entry("DSC1.ARW", size = 0))).isFalse()
    }

    @Test
    fun `the time may differ by 2 seconds and no more`() {
        assertThat(copied(entry("DSC1.ARW", modified = taken + 2_000))).isTrue()
        assertThat(copied(entry("DSC1.ARW", modified = taken - 2_000))).isTrue()
        assertThat(copied(entry("DSC1.ARW", modified = taken + 2_001))).isFalse()
        assertThat(copied(entry("DSC1.ARW", modified = taken - 2_001))).isFalse()
        // A card written in another time zone.
        assertThat(copied(entry("DSC1.ARW", modified = taken + 3_600_000))).isFalse()
    }

    @Test
    fun `an unknown time on either side is not there`() {
        assertThat(copied(entry("DSC1.ARW", modified = null))).isFalse()
        assertThat(copied(entry("DSC1.ARW"), source = entry("DSC1.ARW", modified = null))).isFalse()
        assertThat(copied(entry("DSC1.ARW", modified = null), source = entry("DSC1.ARW", modified = null))).isFalse()
        // FAT's "no time": uncompressed RAWs of two shoots have the same name and size, and would have the same time.
        val none = IsoTime.parse("1980-01-01T03:00:00.000Z")
        assertThat(copied(entry("DSC1.ARW", modified = none), source = entry("DSC1.ARW", modified = none))).isFalse()
    }

    @Test fun `a folder with the photo's name is not the photo`() = assertThat(copied(entry("DSC1.ARW", folder = true))).isFalse()

    @Test
    fun `the source is compared as it is now, not as culling opened it`() {
        val edited = entry("DSC1.ARW", size = 26_000_000, modified = taken + 60_000)
        assertThat(copied(entry("DSC1.ARW"), source = edited)).isFalse()
        assertThat(copied(edited, source = edited)).isTrue()
    }

    @Test
    fun `a file missing from the source listing is not there`() {
        val plan = planCopy(listOf(raw("DSC1")), CopyFiles.Both)
        assertThat(plan.missingFrom(CopyFolders(emptyList(), listOf(entry("DSC1.ARW"))))).isEqualTo(plan)
    }

    @Test
    fun `without the listings everything is new`() {
        val plan = planCopy(listOf(pair("DSC1"), raw("DSC2")), CopyFiles.Both)
        assertThat(plan.missingFrom(null)).isEqualTo(plan)
    }

    @Test
    fun `a pair is copied only with both files, and only the missing one is left`() {
        val shots = listOf(pair("DSC1"), pair("DSC2"), pair("DSC3"))
        val source = shots.flatMap { s -> s.files.map { entry(it.name) } }
        val folders = CopyFolders(source, listOf(entry("DSC1.ARW"), entry("DSC1.JPG"), entry("DSC2.ARW")))
        val left = planCopy(shots, CopyFiles.Both).missingFrom(folders)
        assertThat(left.items.map { it.file.name }).containsExactly("DSC2.JPG", "DSC3.ARW", "DSC3.JPG").inOrder()
        assertThat(left.shots).isEqualTo(2)
        assertThat(left.bytes).isEqualTo(75_000_000)
        // Copying only the RAWs, DSC2 has all it needs there.
        assertThat(planCopy(shots, CopyFiles.Raw).missingFrom(folders).items.map { it.file.name }).containsExactly("DSC3.ARW")
    }

    // --- Transfers into the same folder -----------------------------------------------------------------------------

    private fun transfer(state: String, path: String = "Shoots/100MSDCF", machine: String = "m2") = TransferView.of(
        TransferEntity("t", "copy", "vol-1", null, "", "[]", machine, machine, "photos", path, null, "DSC1.ARW", "ask", 1, 0, 1, 0, 0, 0, state, null, null, "2026-12-21T00:00:00Z", null),
        null,
    )

    private val target = FolderPlace(TransferPlace("m2", "Photos"), "Shoots/100msdcf")

    @Test
    fun `a transfer on its way into the same folder is a copy running there`() {
        for (state in listOf("queued", "scanning", "running", "retrying", "conflict")) {
            assertThat(CopyJobs.of(listOf(transfer(state)), target)).isEqualTo(CopyJobs(target, copying = true, ended = 0))
        }
        assertThat(CopyJobs.of(listOf(transfer("running", path = "Shoots")), target).copying).isFalse()
        assertThat(CopyJobs.of(listOf(transfer("running", machine = "m3")), target).copying).isFalse()
        assertThat(CopyJobs.of(listOf(transfer("running")), null).copying).isFalse()
    }

    @Test
    fun `an ended transfer is not running, and asks for the count again`() {
        for (state in listOf("failed", "cancelled", "completed", "skipped")) {
            assertThat(CopyJobs.of(listOf(transfer(state)), target)).isEqualTo(CopyJobs(target, copying = false, ended = 1))
        }
    }

    // --- Listing ---------------------------------------------------------------------------------------------------

    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private val some = listOf(entry("DSC1.ARW"))

    private fun list(source: suspend () -> List<SmbEntry>, destination: suspend () -> List<SmbEntry>, timeoutMs: Long = 5_000) =
        runBlocking { listCopyFolders(scope, source, destination, timeoutMs) }

    @Test fun `lists both ends`() = assertThat(list({ some }, { emptyList() })).isEqualTo(CopyFolders(some, emptyList()))

    @Test
    fun `a listing that fails on either side is not known`() {
        assertThat(list({ some }, { throw IOException("dropped") })).isNull()
        assertThat(list({ some }, { throw HoardSmbException(ErrorCode.ACCESS_DENIED, "no") })).isNull()
        assertThat(list({ throw IOException("card pulled out") }, { some })).isNull()
        assertThat(list({ throw HoardSmbException(ErrorCode.NOT_FOUND, "gone") }, { some })).isNull()
    }

    @Test
    fun `a destination folder not made yet has nothing`() {
        assertThat(list({ some }, { throw HoardSmbException(ErrorCode.NOT_FOUND, "no folder") })).isEqualTo(CopyFolders(some, emptyList()))
    }

    @Test
    fun `a listing that does not answer in time is not known, even when its thread is stuck`() {
        assertThat(list({ some }, { CompletableDeferred<List<SmbEntry>>().await() }, timeoutMs = 50)).isNull()
        val started = System.nanoTime()
        assertThat(list({ some }, { Thread.sleep(3_000); some }, timeoutMs = 50)).isNull()
        assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(2_000)
    }
}
