package dev.hfps.hoard.app.cull

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.app.data.CullSettings
import dev.hfps.hoard.data.CullAnalysisEntity
import dev.hfps.hoard.data.CullDao
import dev.hfps.hoard.data.CullDecisionEntity
import dev.hfps.hoard.data.HoardDatabase
import dev.hfps.hoard.smb.SmbAccess
import dev.hfps.hoard.xmp.XmpFields
import dev.hfps.hoard.xmp.XmpFlag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * The culling folder's behaviour (useCullFolder + useCullAssist): open, decisions saved and written as sidecars, undo,
 * the ADR 0011 import at open and on resume, the read-only folder, analyses from the cache and natively, suggestions
 * that never decide, delete rejects. Room in memory, a fake native side.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@LooperMode(LooperMode.Mode.PAUSED)
class CullViewModelTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: HoardDatabase
    private val key = CullKey("m1", "photos", "shoot")
    private val settings = MutableStateFlow(CullSettings())

    @Before fun setUp() {
        db = HoardDatabase.open(ApplicationProvider.getApplicationContext(), name = null)
    }

    @After fun tearDown() = db.close()

    private fun idle(times: Int = 30) {
        repeat(times) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun vm(backend: FakeCullBackend, appSettings: dev.hfps.hoard.app.data.AppSettings? = null): CullViewModel {
        val store = androidx.lifecycle.ViewModelStore().also { stores += it }
        val factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                CullViewModel(key, backend, db.cull(), settings, compute = Dispatchers.Unconfined, now = { backend.clock + 500 }, appSettings = appSettings) as T
        }
        return androidx.lifecycle.ViewModelProvider(store, factory)[CullViewModel::class.java].also { idle(60) }
    }

    @Test
    fun `copying the picks puts Continue selecting away until the folder is opened again`() = runBlocking {
        val app = dev.hfps.hoard.app.data.AppSettings(dev.hfps.hoard.data.SettingsStore(db.settings()))
        suspend fun offered() = dev.hfps.hoard.app.ui.files.FilesViewModel.resumeOf(db.cull().observeUnfinished().first(), app.resumeDismissedAt.first())
        val vm = vm(FakeCullBackend(tmp.newFolder()), app)
        vm.decide(listOf("dsc00001", "dsc00002")) { d, id -> d.withFlag(if (id == "dsc00001") Flag.Pick else Flag.Reject) }
        idle()
        assertThat(offered()?.marked).isEqualTo(2)
        vm.picksCopied()
        assertThat(offered()).isNull()
        // The rejects go to the trash after the copy: still the same visit.
        Thread.sleep(5)
        vm.hideShots(listOf("dsc00002"))
        assertThat(offered()).isNull()
        vm.close()
        Thread.sleep(5)
        vm(FakeCullBackend(tmp.newFolder()), app)
        assertThat(offered()).isNotNull()
    }

    @Test
    fun `opens the folder in capture order with bursts and analyses, and caches them`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        val vm = vm(backend)
        val view = vm.view.value
        assertThat(view.core.status).isEqualTo(CullStatus.Ready)
        assertThat(view.core.shots).hasSize(24)
        assertThat(view.core.metadataDone).isTrue()
        assertThat(view.members.values.map { it.size }).containsExactly(4, 4, 4)
        assertThat(view.items).hasSize(24 - 9)
        assertThat(view.analysis.done).isEqualTo(24)
        assertThat(db.cull().analyses("m1", "photos", "shoot")).hasSize(24)
        assertThat(db.cull().session("m1", "photos", "shoot")?.shotCount).isEqualTo(24)
        vm.close()
    }

    @Test
    fun `a decision is saved in Hoard only, never as a sidecar, and undone as one step`() = runBlocking {
        // 2.2.0 (ADR 0011 amendment): no automatic sidecar, whatever the stored setting says.
        settings.value = CullSettings(saveXmp = true)
        val backend = FakeCullBackend(tmp.newFolder())
        val vm = vm(backend)
        vm.decide(listOf("dsc00001")) { d, _ -> d.withFlag(Flag.Pick).withRating(3) }
        idle()
        assertThat(db.cull().forFolder("m1", "photos", "shoot").single().flag).isEqualTo("pick")
        assertThat(backend.written).isEmpty()
        assertThat(backend.sidecars["dsc00001"]).isNull()
        val row = db.cull().sidecars("m1", "photos", "shoot").single()
        assertThat(row.synced).isEqualTo(0)
        assertThat(vm.view.value.core.undo).hasSize(1)
        vm.undo()
        idle()
        assertThat(vm.view.value.core.decisions).isEmpty()
        assertThat(db.cull().forFolder("m1", "photos", "shoot")).isEmpty()
        assertThat(backend.written).isEmpty()
        vm.close()
    }

    @Test
    fun `a first read fills only Hoard's default fields, and a sidecar changed while away is read on resume`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        // dsc00001: a reject with 2 stars in Hoard (t=5000); a pick with 5 stars in its sidecar, never read: both kept.
        db.cull().saveDecisions("m1", "photos", "shoot", listOf(Triple("dsc00001", "reject", 2)))
        db.cull().saveSidecars("m1", "photos", "shoot", listOf(CullDao.SidecarUpdate("dsc00001", decidedAt = 5_000, setDecidedAt = true, synced = false)))
        backend.sidecars["dsc00001"] = XmpFields(5, XmpFlag.PICK) to 4_000L
        // dsc00002: all defaults in Hoard → the sidecar comes in whole (Lightroom's rating).
        backend.sidecars["dsc00002"] = XmpFields(4, XmpFlag.NONE) to 3_000L
        val vm = vm(backend)
        val decisions = vm.view.value.core.decisions
        assertThat(decisions["dsc00001"]).isEqualTo(Decision(Flag.Reject, 2))
        assertThat(decisions["dsc00002"]).isEqualTo(Decision(null, 4))
        val imported = db.cull().forFolder("m1", "photos", "shoot").first { it.shotId == "dsc00002" }
        assertThat(imported.rating).isEqualTo(4)
        // ADR 0016 rule 4: the imported decision is dated by the sidecar's mtime, not by the import.
        assertThat(java.time.Instant.parse(imported.updatedAt).toEpochMilli()).isEqualTo(3_000L)
        // Both reads are recorded, with what was read.
        val reads = db.cull().sidecarReads("m1", "photos", "shoot").associateBy { it.shotId }
        assertThat(reads.keys).containsExactly("dsc00001", "dsc00002")
        assertThat(reads.getValue("dsc00001").let { Triple(it.rating, it.flag, it.modifiedMillis) }).isEqualTo(Triple(5, "pick", 4_000L))
        // A sidecar created in Reveal while Hoard was in the background is read on resume.
        backend.sidecars["dsc00003"] = XmpFields(0, XmpFlag.REJECT) to 9_000L
        vm.onResume()
        idle()
        assertThat(vm.view.value.core.decisions["dsc00003"]?.flag).isEqualTo(Flag.Reject)
        assertThat(java.time.Instant.parse(db.cull().forFolder("m1", "photos", "shoot").first { it.shotId == "dsc00003" }.updatedAt).toEpochMilli()).isEqualTo(9_000L)
        vm.close()
    }

    @Test
    fun `Lightroom's Rating=1 on a 4-star shot keeps 4, and a later change of the rating comes in`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        db.cull().saveDecisions("m1", "photos", "shoot", listOf(Triple("dsc00001", null, 4)))
        db.cull().saveSidecars("m1", "photos", "shoot", listOf(CullDao.SidecarUpdate("dsc00001", decidedAt = 5_000, setDecidedAt = true, synced = false)))
        // Created after Hoard's decision, with Lightroom's default of 1 star: its creation is not an edit.
        backend.sidecars["dsc00001"] = XmpFields(1) to 8_000L
        val vm = vm(backend)
        assertThat(vm.view.value.core.decisions["dsc00001"]).isEqualTo(Decision(null, 4))
        // The user then picks it in Lightroom (rating unchanged): only the flag comes in.
        backend.sidecars["dsc00001"] = XmpFields(1, XmpFlag.PICK) to 9_000L
        vm.onResume()
        idle()
        assertThat(vm.view.value.core.decisions["dsc00001"]).isEqualTo(Decision(Flag.Pick, 4))
        // And rates it 2: the stars come in, dated by the sidecar.
        backend.sidecars["dsc00001"] = XmpFields(2, XmpFlag.PICK) to 10_000L
        vm.onResume()
        idle()
        assertThat(vm.view.value.core.decisions["dsc00001"]).isEqualTo(Decision(Flag.Pick, 2))
        assertThat(java.time.Instant.parse(db.cull().forFolder("m1", "photos", "shoot").single().updatedAt).toEpochMilli()).isEqualTo(10_000L)
        vm.close()
    }

    @Test
    fun `fields unchanged in the sidecar never undo Hoard's newer edits`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        backend.sidecars["dsc00001"] = XmpFields(3, XmpFlag.PICK) to 3_000L
        val vm = vm(backend)
        assertThat(vm.view.value.core.decisions["dsc00001"]).isEqualTo(Decision(Flag.Pick, 3))
        // Hoard's edit (now ≈ 1_000_500), then the sidecar is touched later with only its flag changed.
        vm.decide(listOf("dsc00001")) { d, _ -> d.withRating(5) }
        idle()
        backend.sidecars["dsc00001"] = XmpFields(3, XmpFlag.REJECT) to 2_000_000L
        vm.onResume()
        idle()
        assertThat(vm.view.value.core.decisions["dsc00001"]).isEqualTo(Decision(Flag.Reject, 5))
        // Touched again, nothing changed (another tool rewrote it): Hoard's values stay.
        vm.decide(listOf("dsc00001")) { d, _ -> d.withFlag(Flag.Pick) }
        idle()
        backend.sidecars["dsc00001"] = XmpFields(3, XmpFlag.REJECT) to 3_000_000L
        vm.onResume()
        idle()
        assertThat(vm.view.value.core.decisions["dsc00001"]).isEqualTo(Decision(Flag.Pick, 5))
        vm.close()
    }

    @Test
    fun `Hoard's own export is recorded as read and never imported back`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        // Exported as a pick with 3 stars (mtime 5000); the user then cleared the shot in Hoard.
        backend.sidecars["dsc00001"] = XmpFields(3, XmpFlag.PICK) to 5_000L
        val exported = dev.hfps.hoard.app.files.XmpExporter.exportedReads(
            key,
            mapOf("DSC00001" to dev.hfps.hoard.xmp.XmpExport.Written("DSC00001.xmp", 5_000L, FakeCullBackend.SIZE)),
            mapOf("DSC00001" to XmpFields(3, XmpFlag.PICK)),
        )
        db.cull().saveSidecarReads("m1", "photos", "shoot", exported, emptyList())
        db.cull().saveSidecars("m1", "photos", "shoot", listOf(CullDao.SidecarUpdate("dsc00001", decidedAt = 6_000, setDecidedAt = true, synced = false)))
        val vm = vm(backend)
        assertThat(vm.view.value.core.decisions).doesNotContainKey("dsc00001")
        assertThat(db.cull().forFolder("m1", "photos", "shoot")).isEmpty()
        vm.close()
    }

    @Test
    fun `a vanished sidecar is forgotten, and one recreated later is a first read`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        backend.sidecars["dsc00001"] = XmpFields(3, XmpFlag.PICK) to 3_000L
        val vm = vm(backend)
        assertThat(db.cull().sidecarReads("m1", "photos", "shoot").map { it.shotId }).containsExactly("dsc00001")
        backend.sidecars.remove("dsc00001")
        vm.onResume()
        idle()
        assertThat(db.cull().sidecarReads("m1", "photos", "shoot")).isEmpty()
        // Rated 4 in Hoard; a new sidecar from another tool, with 1 star, newer: a first read keeps the 4.
        vm.decide(listOf("dsc00001")) { d, _ -> d.withRating(4) }
        idle()
        backend.sidecars["dsc00001"] = XmpFields(1, XmpFlag.PICK) to 2_000_000L
        vm.onResume()
        idle()
        assertThat(vm.view.value.core.decisions["dsc00001"]).isEqualTo(Decision(Flag.Pick, 4))
        vm.close()
    }

    @Test
    fun `an empty or failed listing forgets nothing`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        backend.sidecars["dsc00001"] = XmpFields(3, XmpFlag.PICK) to 3_000L
        val vm = vm(backend)
        backend.listsNothing = true
        vm.onResume()
        idle()
        assertThat(db.cull().sidecarReads("m1", "photos", "shoot").map { it.shotId }).containsExactly("dsc00001")
        backend.listsNothing = false
        backend.failScans = true
        backend.sidecars.remove("dsc00001")
        vm.onResume()
        idle()
        assertThat(db.cull().sidecarReads("m1", "photos", "shoot").map { it.shotId }).containsExactly("dsc00001")
        vm.close()
    }

    @Test
    fun `a read-only folder keeps decisions in Hoard and never writes`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder(), access = SmbAccess.READ)
        val vm = vm(backend)
        vm.decide(listOf("dsc00002")) { d, _ -> d.withFlag(Flag.Pick) }
        idle()
        assertThat(backend.written).isEmpty()
        assertThat(db.cull().forFolder("m1", "photos", "shoot")).hasSize(1)
        vm.close()
    }

    @Test
    fun `cached analyses are reused and stale ones measured again`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        val shot = backend.shots.first()
        val raw = shot.raw!!
        db.cull().putAnalyses(
            listOf(
                CullAnalysisEntity("m1", "photos", raw.path, "shoot", raw.size, raw.modifiedAt, ANALYSIS_VERSION, AnalysisJson.write(FakeCullBackend.cleanAnalysis(blur = 0.9)), "2026-11-14T00:00:00.000Z"),
                CullAnalysisEntity("m1", "photos", backend.shots[1].raw!!.path, "shoot", 1, null, ANALYSIS_VERSION, AnalysisJson.write(FakeCullBackend.cleanAnalysis(blur = 0.9)), "2026-11-14T00:00:00.000Z"),
            ),
        )
        val vm = vm(backend)
        val view = vm.view.value
        // The first row matches the file: its blur (0.9) is used. The second is stale (size): measured again (0.35).
        assertThat(view.flags[shot.id]).containsExactly(ShotFlag.Blurry)
        assertThat(view.flags[backend.shots[1].id]).isEmpty()
        vm.close()
    }

    @Test
    fun `suggestions never decide, accepting them is one undo step`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        backend.analyses["dsc00006"] = FakeCullBackend.cleanAnalysis(subject = 400.0)
        backend.analyses["dsc00010"] = FakeCullBackend.cleanAnalysis(blur = 0.8)
        val vm = vm(backend)
        vm.setSuggesting(true)
        idle()
        val suggestions = vm.view.value.suggestions
        assertThat(suggestions["dsc00006"]?.action).isEqualTo(SuggestionAction.Keep)
        assertThat(suggestions["dsc00010"]?.action).isEqualTo(SuggestionAction.Reject)
        assertThat(vm.view.value.core.decisions).isEmpty()
        val count = vm.accept(suggestions.keys.toList())
        idle()
        assertThat(count).isEqualTo(suggestions.size)
        assertThat(vm.view.value.core.decisions["dsc00006"]?.flag).isEqualTo(Flag.Pick)
        vm.undo()
        idle()
        assertThat(vm.view.value.core.decisions).isEmpty()
        vm.close()
    }

    @Test
    fun `x on a burst and keep this one go through decide as single undo steps`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        val vm = vm(backend)
        val burst = vm.view.value.members.values.first()
        vm.apply(rejectBurst(vm.view.value.core.decisions, burst, RejectMode.Toggle))
        idle()
        assertThat(burst.map { vm.view.value.core.decisions[it]?.flag }.toSet()).containsExactly(Flag.Reject)
        vm.undo()
        vm.apply(keepThisOne(vm.view.value.core.decisions, burst, burst[2]))
        idle()
        assertThat(burstStatus(burst, vm.view.value.core.decisions)).isEqualTo(BurstStatus(4, 1, 4, true))
        assertThat(db.cull().forFolder("m1", "photos", "shoot").filter { it.shotId in burst }.map { it.flag }).containsExactly("pick", "reject", "reject", "reject")
        assertThat(backend.written).isEmpty()
        vm.close()
    }

    @Test
    fun `filters and stacks follow the controls`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        val vm = vm(backend)
        vm.decide(listOf("dsc00001", "dsc00002")) { d, _ -> d.withFlag(Flag.Pick) }
        vm.setFilter(CullFilter(FlagFilter.Picked))
        idle()
        assertThat(vm.view.value.visible.map { it.id }).containsExactly("dsc00001", "dsc00002")
        assertThat(vm.view.value.collapse).isFalse()
        vm.setFilter(CullFilter())
        vm.setStack(false)
        idle()
        assertThat(vm.view.value.items).hasSize(24)
        vm.setStack(true)
        vm.toggleBurst(vm.view.value.members.keys.first())
        idle()
        assertThat(vm.view.value.items).hasSize(24 - 6)
        vm.close()
    }

    @Test
    fun `removed shots leave the list and the database`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        val vm = vm(backend)
        vm.decide(listOf("dsc00003")) { d, _ -> d.withFlag(Flag.Reject) }
        idle()
        vm.removeShots(listOf("dsc00003"))
        idle()
        assertThat(vm.view.value.core.shots).hasSize(23)
        assertThat(db.cull().forFolder("m1", "photos", "shoot")).isEmpty()
        assertThat(db.cull().session("m1", "photos", "shoot")?.shotCount).isEqualTo(23)
        vm.close()
    }

    @Test
    fun `the last shot is remembered for Continue`() = runBlocking {
        val backend = FakeCullBackend(tmp.newFolder())
        val vm = vm(backend)
        vm.setLastShot("dsc00007")
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(900))
        idle()
        assertThat(db.cull().session("m1", "photos", "shoot")?.lastShotId).isEqualTo("dsc00007")
        vm.close()
    }

    private val stores = ArrayList<androidx.lifecycle.ViewModelStore>()

    /** Clears the view model as leaving the screen would (its store is cleared). */
    private fun CullViewModel.close() {
        stores.forEach { it.clear() }
        stores.clear()
    }

    @Suppress("unused")
    private fun legacy(id: String) = CullDecisionEntity("m1", "photos", "shoot", id, "pick", 0, "2026-11-01T00:00:00.000Z")
}
