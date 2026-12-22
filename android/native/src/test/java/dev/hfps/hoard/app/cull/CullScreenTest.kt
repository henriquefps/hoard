package dev.hfps.hoard.app.cull

import dev.hfps.hoard.app.ui.cull.ViewerStart
import dev.hfps.hoard.app.ui.cull.ViewerExtras
import dev.hfps.hoard.app.ui.cull.CullViewer
import dev.hfps.hoard.app.Shots
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.app.Samples2b
import dev.hfps.hoard.app.ShellScreenshotTest
import dev.hfps.hoard.app.data.CullSettings
import dev.hfps.hoard.app.ui.cull.AssistSettingsFields
import dev.hfps.hoard.app.ui.cull.CullFolderScreen
import dev.hfps.hoard.app.ui.common.LocalToaster
import dev.hfps.hoard.app.ui.common.MessageHost
import dev.hfps.hoard.app.ui.shell.TabbedLayout
import dev.hfps.hoard.data.CullDestinationEntity
import dev.hfps.hoard.data.HoardDatabase
import dev.hfps.hoard.data.TransferEntity
import dev.hfps.hoard.app.FixedNowTheme
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.smb.SmbAccess
import dev.hfps.hoard.smb.SmbEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ViewRootForTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 2c's culling screens (ADR 0019): behaviour under Robolectric with a fake native side, and goldens under
 * `src/test/screenshots/` (copied to docs/testing/native-2c/): the grid, suggestions, the viewer (folder and burst
 * mode), the details, compare, the read-only note and the culling settings; phone portrait and landscape, tablet,
 * light and dark. Record with `./gradlew :native:recordRoborazziDebug`.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CullScreenTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var db: HoardDatabase
    private val store = ViewModelStore()
    private val settings = MutableStateFlow(CullSettings())

    @Before fun setUp() {
        CullImages.forceSoftware = true
        CullImages.decodeDispatcher = Dispatchers.Unconfined
        db = HoardDatabase.open(ApplicationProvider.getApplicationContext(), name = null)
    }

    @After fun tearDown() {
        CullImages.decodeDispatcher = Dispatchers.IO
        store.clear()
        db.close()
    }

    private fun vm(backend: FakeCullBackend): CullViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                CullViewModel(CullKey("m1", "media", "shoot"), backend, db.cull(), settings, compute = Dispatchers.Unconfined) as T
        }
        return ViewModelProvider(store, factory)[CullViewModel::class.java]
    }

    private var transfersOpened = 0

    private fun settle() {
        repeat(40) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        compose.waitForIdle()
    }

    private fun show(
        backend: FakeCullBackend,
        qualifiers: String = ShellScreenshotTest.PHONE,
        dark: Boolean = true,
        /** What a copy finds at its two ends; null: it cannot be known. */
        folders: CopyFolders? = null,
        before: (CullViewModel) -> Unit = {},
    ): CullViewModel {
        Shots.setQualifiers("+$qualifiers")
        val vm = vm(backend)
        settle()
        before(vm)
        compose.setContent {
            FixedNowTheme(darkTheme = dark) {
                Samples2b.Toasts {
                    TabbedLayout(null, {}) {
                        Box {
                            CullFolderScreen(Samples2b.container, vm, Samples2b.location, "shoot", {}, { transfersOpened++ }, {}, listFolders = { folders })
                            MessageHost(LocalToaster.current, Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
            }
        }
        settle()
        return vm
    }

    private fun capture(name: String) {
        settle()
        compose.onRoot().captureRoboImage(Shots.path(name))
    }

    private fun analysed(): FakeCullBackend = FakeCullBackend(tmp.newFolder()).apply {
        analyses["dsc00006"] = FakeCullBackend.cleanAnalysis(subject = 400.0, faces = listOf(Face(0.4, 0.2, 0.1, 0.15, 0.9, 0.9)))
        analyses["dsc00010"] = FakeCullBackend.cleanAnalysis(blur = 0.8)
        analyses["dsc00011"] = FakeCullBackend.cleanAnalysis(mean = 0.15)
        analyses["dsc00012"] = FakeCullBackend.cleanAnalysis(faces = listOf(Face(0.3, 0.2, 0.2, 0.25, 0.05, 0.08)))
    }

    // --- Behaviour ------------------------------------------------------------------------------------------------

    @Test
    fun `the grid shows progress, filters, stacks and opens the viewer`() {
        val vm = show(analysed())
        compose.onNodeWithContentDescription("0 of 24 decided · 0 picked · 0 rejected").assertIsDisplayed()
        compose.onNodeWithText("24 photos").assertIsDisplayed()
        compose.onNodeWithText("Unmarked 24").assertIsDisplayed()
        // Analysed: nothing to say about it. One kind of shot: no badge says so.
        compose.onNodeWithTag("cull-analysis").assertDoesNotExist()
        compose.onAllNodesWithText("RAW+JPG").assertCountEquals(0)
        compose.onNodeWithTag("cull-copy").assertDoesNotExist()
        compose.onNodeWithTag("stack-dsc00005").assertIsDisplayed()
        compose.onNodeWithTag("cull-start").performClick()
        settle()
        compose.onNodeWithTag("cull-viewer").assertIsDisplayed()
        compose.onNodeWithTag("viewer-stem").assertIsDisplayed()
        compose.onNodeWithTag("decide-pick").performClick()
        settle()
        assertThat(vm.view.value.core.decisions.values.single().flag).isEqualTo(Flag.Pick)
        compose.onNodeWithContentDescription("Undo").performClick()
        settle()
        assertThat(vm.view.value.core.decisions).isEmpty()
    }

    @Test
    fun `a burst step rejects the whole burst and View burst opens burst mode`() {
        val vm = show(analysed())
        compose.onNodeWithTag("cell-dsc00006").performClick()
        settle()
        compose.onNodeWithTag("burst-actions").assertIsDisplayed()
        compose.onNodeWithTag("keep-this-one").performClick()
        settle()
        val burst = vm.view.value.members.getValue("dsc00005")
        assertThat(burstStatus(burst, vm.view.value.core.decisions)).isEqualTo(BurstStatus(4, 1, 4, true))
        assertThat(vm.view.value.core.decisions["dsc00006"]?.flag).isEqualTo(Flag.Pick)
    }

    @Test
    fun `suggestions show and Accept all decides as one step`() {
        val vm = show(analysed())
        compose.onNodeWithTag("cull-more").performClick()
        compose.onNodeWithTag("cull-suggest").performClick()
        settle()
        compose.onNodeWithTag("cull-suggestions").assertIsDisplayed()
        assertThat(vm.view.value.core.decisions).isEmpty()
        compose.onNodeWithText("Accept all", substring = true).performClick()
        settle()
        assertThat(vm.view.value.core.decisions).isNotEmpty()
        assertThat(vm.view.value.core.undo).hasSize(1)
    }

    @Test
    fun `the menu offers Export XMP of the decided shots`() {
        show(FakeCullBackend(tmp.newFolder())) { it.decide(listOf("dsc00001")) { d, _ -> d.withFlag(Flag.Pick) } }
        compose.onNodeWithTag("cull-more").performClick()
        compose.onNodeWithText("Export XMP of decided shots").assertIsDisplayed()
    }

    @Test
    fun `the menu lists only what has something to act on`() {
        val vm = show(FakeCullBackend(tmp.newFolder()))
        compose.onNodeWithTag("cull-more").performClick()
        compose.onNodeWithText("Export XMP of decided shots").assertDoesNotExist()
        compose.onNodeWithText("trash", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Reveal", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("cull-suggest").assertIsDisplayed()
        vm.decide(listOf("dsc00001")) { d, _ -> d.withFlag(Flag.Reject) }
        settle()
        compose.onNodeWithText("Export XMP of decided shots").assertIsDisplayed()
        compose.onNodeWithText("trash", substring = true).assertIsDisplayed()
    }

    @Test
    fun `while selecting, the accent is only the selection's`() {
        show(FakeCullBackend(tmp.newFolder())) { it.decide(listOf("dsc00001")) { d, _ -> d.withFlag(Flag.Pick) } }
        // The disc of the pick mark, above its check.
        fun disc(): Color {
            val node = compose.onNodeWithContentDescription("Picked", useUnmergedTree = true).fetchSemanticsNode()
            val view = (node.root as ViewRootForTest).view
            val screen = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
            return Color(screen.getPixel(node.boundsInRoot.center.x.toInt(), (node.boundsInRoot.top + node.size.height / 8).toInt()))
        }
        val accent = disc()
        assertThat(accent.blue - accent.red).isGreaterThan(0.3f)
        drag("dsc00002", "dsc00003")
        val quiet = disc()
        assertThat(kotlin.math.abs(quiet.blue - quiet.red)).isLessThan(0.15f)
    }

    /** The middle of a cell, in the grid. */
    private fun cell(id: String): Offset = compose.onNodeWithTag("cell-$id").fetchSemanticsNode().boundsInRoot.center - compose.onNodeWithTag("cull-grid").fetchSemanticsNode().boundsInRoot.topLeft

    private fun drag(from: String, to: String) {
        val (a, b) = cell(from) to cell(to)
        compose.onNodeWithTag("cull-grid").performTouchInput {
            down(a)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            move()
            moveTo(b)
            up()
        }
        settle()
    }

    @Test
    fun `a drag selects shots and the frames of a stack, and Pick is one undo step`() {
        val vm = show(analysed())
        // 1 2 3 / 4 [5-8] 9: from 2 to the stack, which shows its best frame, 6.
        drag("dsc00002", "dsc00006")
        compose.onNodeWithText("7 photos").assertIsDisplayed()
        compose.onNodeWithTag("cull-start").assertDoesNotExist()
        // The burst still opens by its badge, and its frames stay selected.
        compose.onNodeWithTag("stack-dsc00005").performClick()
        settle()
        compose.onNodeWithTag("cell-dsc00006").assertIsSelected()
        compose.onNodeWithText("7 photos").assertIsDisplayed()
        // While selecting a tap takes one out.
        compose.onNodeWithTag("cell-dsc00002").performClick()
        settle()
        compose.onNodeWithTag("selection-pick").performClick()
        settle()
        assertThat(vm.view.value.picks.map { it.stem }).containsExactly("DSC00003", "DSC00004", "DSC00005", "DSC00006", "DSC00007", "DSC00008").inOrder()
        assertThat(vm.view.value.core.undo).hasSize(1)
        compose.onNodeWithTag("selection-pick").assertDoesNotExist()
        compose.onNodeWithText("6 photos picked").assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()
        settle()
        assertThat(vm.view.value.core.decisions).isEmpty()
    }

    @Test
    fun `clearing the marks of a selection takes the stars too, as one step`() {
        val vm = show(FakeCullBackend(tmp.newFolder())) { it.decide(listOf("dsc00001", "dsc00002")) { d, _ -> d.withFlag(Flag.Pick).withRating(3) } }
        drag("dsc00001", "dsc00003")
        compose.onNodeWithTag("action-more").performClick()
        compose.onNodeWithTag("selection-clear-marks").performClick()
        settle()
        assertThat(vm.view.value.core.decisions).isEmpty()
        vm.undo()
        assertThat(vm.view.value.core.decisions).hasSize(2)
    }

    @Test
    fun `the filter sheet filters by stars and the button counts it`() {
        val vm = show(FakeCullBackend(tmp.newFolder())) { it.decide(listOf("dsc00001")) { d, _ -> d.withRating(4) } }
        compose.onNodeWithTag("cull-filters").performClick()
        settle()
        compose.onNodeWithTag("cull-stars-3").performClick()
        settle()
        assertThat(vm.view.value.visible.map { it.stem }).containsExactly("DSC00001")
        compose.onNodeWithText("Show results").performClick()
        settle()
        assertThat(vm.view.value.controls.filterCount).isEqualTo(1)
    }

    // --- Copying only what is new (ADR 0026 B) ---

    private fun FakeCullBackend.entries(files: List<ShotFile>) = files.map { SmbEntry(it.name, it.path, false, it.size, it.modifiedAt, false) }

    /** The last copy of this folder went to "Studio › Photos", which has [there] of the folder's first shots. */
    private fun copiedBefore(backend: FakeCullBackend, there: Int): CopyFolders {
        runBlocking { Samples2b.container.database.cull().putDestination(CullDestinationEntity("m1", "media", "m2", "photos", "Shoots", "Studio › Shoots", "{}", "2026-12-20T00:00:00.000Z")) }
        return CopyFolders(backend.entries(backend.shots.flatMap { it.files }), backend.entries(backend.shots.take(there).flatMap { it.files }))
    }

    private fun pick(n: Int): (CullViewModel) -> Unit = { vm -> vm.decide(vm.view.value.core.shots.take(n).map { it.id }) { d, _ -> d.withFlag(Flag.Pick) } }

    @Test
    fun `the button and the sheet count the new picks`() {
        val backend = analysed()
        show(backend, folders = copiedBefore(backend, 13), before = pick(18))
        compose.onNodeWithTag("cull-copy").assertTextEquals("Copy 5 new picks")
        compose.onNodeWithTag("cull-copy").performClick()
        settle()
        compose.onNodeWithTag("copy-result").assertTextEquals("5 new photos · 13 already there")
        compose.onNodeWithTag("copy-start").assertTextEquals("Copy 5 photos").assertIsEnabled()
        compose.onNodeWithTag("copy-again").performClick()
        settle()
        compose.onNodeWithTag("copy-start").assertTextEquals("Copy 18 photos")
    }

    @Test
    fun `with every pick there the button says so and still opens the sheet`() {
        val backend = analysed()
        show(backend, folders = copiedBefore(backend, 24), before = pick(18))
        compose.onNodeWithTag("cull-copy").assertTextEquals("Picks copied")
        compose.onNodeWithTag("cull-copy").performClick()
        settle()
        compose.onNodeWithTag("copy-result").assertTextEquals("All 18 photos are already there")
        compose.onNodeWithTag("copy-start").assertIsNotEnabled()
    }

    @Test
    fun `without an answer from the destination everything is copied`() {
        val backend = analysed()
        copiedBefore(backend, 24)
        show(backend, folders = null, before = pick(18))
        compose.onNodeWithTag("cull-copy").assertTextEquals("Copy 18 picks")
        compose.onNodeWithTag("cull-copy").performClick()
        settle()
        compose.onNodeWithTag("copy-result").assertTextEquals("18 photos")
        compose.onNodeWithTag("copy-unchecked").assertExists()
        compose.onNodeWithTag("copy-again").assertDoesNotExist()
        compose.onNodeWithTag("copy-start").assertTextEquals("Copy 18 photos").assertIsEnabled()
        // The machine is not there: the sheet stays open and says so itself, and no transfer starts.
        compose.onNodeWithTag("copy-start").performClick()
        settle()
        compose.onNodeWithTag("copy-failed").assertExists()
        compose.onNodeWithTag("copy-start").assertIsEnabled()
        assertThat(runBlocking { Samples2b.container.database.transfers().all() }).isEmpty()
    }

    /** A transfer into "Studio › Shoots/shoot", where [copiedBefore] says the picks go. */
    private fun transfer(state: String) = runBlocking {
        val dao = Samples2b.container.database.transfers()
        dao.delete("t")
        dao.insert(TransferEntity("t", "copy", "m1", null, "media", "[]", "m2", null, "photos", "Shoots/shoot", null, "DSC00001.ARW", "ask", 1, 0, 1, 0, 0, 0, state, null, null, "2026-12-21T00:00:00Z", null))
    }

    @Test
    fun `while a copy goes there the button leads to it and the sheet copies nothing`() {
        val backend = analysed()
        val folders = copiedBefore(backend, 13)
        show(backend, folders = folders, before = pick(18))
        compose.onNodeWithTag("cull-copy").performClick()
        settle()
        compose.onNodeWithTag("copy-start").assertIsEnabled()
        transfer("running")
        settle()
        compose.onNodeWithTag("copy-running").assertExists()
        compose.onNodeWithTag("copy-result").assertTextEquals("18 photos")
        compose.onNodeWithTag("copy-start").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performClick()
        settle()
        assertThat(transfersOpened).isEqualTo(0)
        compose.onNodeWithTag("cull-copy").assertTextEquals("Copying…").performClick()
        settle()
        assertThat(transfersOpened).isEqualTo(1)
        compose.onNodeWithTag("copy-start").assertDoesNotExist()
        // It ends: the count is asked again.
        transfer("completed")
        settle()
        compose.onNodeWithTag("cull-copy").assertTextEquals("Copy 5 new picks")
    }

    @Test
    fun `a failed copy does not block the next one`() {
        val backend = analysed()
        transfer("failed")
        show(backend, folders = copiedBefore(backend, 13), before = pick(18))
        compose.onNodeWithTag("cull-copy").assertTextEquals("Copy 5 new picks").performClick()
        settle()
        compose.onNodeWithTag("copy-running").assertDoesNotExist()
        compose.onNodeWithTag("copy-start").assertIsEnabled()
    }

    @Test
    fun `a selection is copied whatever its marks`() {
        val backend = analysed()
        show(backend, folders = copiedBefore(backend, 2)) { it.decide(listOf("dsc00003")) { d, _ -> d.withFlag(Flag.Reject) } }
        drag("dsc00001", "dsc00003")
        compose.onNodeWithTag("selection-copy").performClick()
        settle()
        compose.onNodeWithTag("copy-result").assertTextEquals("1 new photo · 2 already there")
    }

    @Test
    fun `the Gallery's details say where the shot is`() {
        Shots.setQualifiers("+${ShellScreenshotTest.TABLET}")
        val vm = vm(analysed())
        settle()
        val view = vm.view.value
        compose.setContent {
            FixedNowTheme(darkTheme = true) {
                Samples2b.Toasts {
                    CullViewer(
                        vm = vm,
                        view = view,
                        images = vm.images(1280),
                        steps = viewerSteps(view.visible.map { it.id }, view.bursts, view.members, collapse = false),
                        start = ViewerStart(0),
                        onEditInReveal = null,
                        onAccept = { _, _ -> 0 },
                        onClose = {},
                        extras = ViewerExtras(place = { "On the server" }),
                    )
                }
            }
        }
        settle()
        compose.onNodeWithText("Where").assertExists()
        compose.onNodeWithText("On the server").assertExists()
    }

    // --- Goldens ---------------------------------------------------------------------------------------------------

    @Test fun gridPhoneDark() {
        show(analysed()) { it.decide(listOf("dsc00001", "dsc00003")) { d, id -> d.withFlag(if (id == "dsc00001") Flag.Pick else Flag.Reject).withRating(if (id == "dsc00001") 4 else 0) } }
        capture("cull_grid_phone_dark")
    }

    @Test fun gridPhoneLight() {
        show(analysed(), dark = false)
        capture("cull_grid_phone_light")
    }

    /** Picks, rejects, stars, a resolved burst: what a folder looks like half way. */
    private val halfWay: (CullViewModel) -> Unit = { vm ->
        vm.decide(listOf("dsc00001", "dsc00002", "dsc00006", "dsc00012", "dsc00013")) { d, id -> d.withFlag(Flag.Pick).withRating(if (id == "dsc00001") 4 else 0) }
        vm.decide(listOf("dsc00003", "dsc00005", "dsc00007", "dsc00008")) { d, _ -> d.withFlag(Flag.Reject) }
    }

    private fun gridPt(name: String, qualifiers: String, dark: Boolean) {
        show(analysed(), "pt-rBR-$qualifiers", dark, before = halfWay)
        capture(name)
    }

    @Test fun gridPicksPhonePtLight() = gridPt("cull_picks_phone_light_pt", ShellScreenshotTest.PHONE, dark = false)
    @Test fun gridPicksTabletPtDark() = gridPt("cull_picks_tablet_dark_pt", ShellScreenshotTest.TABLET, dark = true)
    @Test fun gridPicksPhonePtFont200() {
        RuntimeEnvironment.setFontScale(2f)
        gridPt("cull_picks_phone_pt_font200", ShellScreenshotTest.PHONE, dark = false)
    }

    private fun selectionPt(name: String, qualifiers: String, dark: Boolean) {
        show(analysed(), "pt-rBR-$qualifiers", dark, before = halfWay)
        drag("dsc00001", "dsc00006")
        capture(name)
    }

    @Test fun selectionPhonePtLight() = selectionPt("cull_selection_phone_light_pt", ShellScreenshotTest.PHONE, dark = false)
    @Test fun selectionPhonePtDark() = selectionPt("cull_selection_phone_dark_pt", ShellScreenshotTest.PHONE, dark = true)
    @Test fun selectionTabletPtLight() = selectionPt("cull_selection_tablet_light_pt", ShellScreenshotTest.TABLET, dark = false)
    @Test fun selectionPhonePtFont200() {
        RuntimeEnvironment.setFontScale(2f)
        selectionPt("cull_selection_phone_pt_font200", ShellScreenshotTest.PHONE, dark = false)
    }

    private fun copyPt(name: String, qualifiers: String, dark: Boolean, there: Int = 13) {
        val backend = analysed()
        show(backend, "pt-rBR-$qualifiers", dark, copiedBefore(backend, there), pick(18))
        compose.onNodeWithTag("cull-copy").performClick()
        settle()
        captureScreenRoboImage(Shots.path(name))
    }

    @Test fun copyPhonePtLight() = copyPt("cull_copy_phone_light_pt", ShellScreenshotTest.PHONE, dark = false)
    @Test fun copyPhonePtDark() = copyPt("cull_copy_phone_dark_pt", ShellScreenshotTest.PHONE, dark = true)
    @Test fun copyTabletPtLight() = copyPt("cull_copy_tablet_light_pt", ShellScreenshotTest.TABLET, dark = false)
    @Test fun copyAllTherePhonePtLight() = copyPt("cull_copy_all_there_phone_light_pt", ShellScreenshotTest.PHONE, dark = false, there = 24)
    @Test fun copyPhonePtFont200() {
        RuntimeEnvironment.setFontScale(2f)
        copyPt("cull_copy_phone_pt_font200", ShellScreenshotTest.PHONE, dark = false)
    }

    private fun filtersPt(name: String, qualifiers: String, dark: Boolean) {
        show(analysed(), "pt-rBR-$qualifiers", dark)
        compose.onNodeWithTag("cull-filters").performClick()
        settle()
        captureScreenRoboImage(Shots.path(name))
    }

    @Test fun filtersPhonePtLight() = filtersPt("cull_filters_phone_light_pt", ShellScreenshotTest.PHONE, dark = false)
    @Test fun filtersTabletPtDark() = filtersPt("cull_filters_tablet_dark_pt", ShellScreenshotTest.TABLET, dark = true)

    @Test fun gridLandscapeDark() {
        show(analysed(), ShellScreenshotTest.LANDSCAPE)
        capture("cull_grid_landscape_dark")
    }

    @Test fun gridTabletLight() {
        show(analysed(), ShellScreenshotTest.TABLET, dark = false)
        capture("cull_grid_tablet_light")
    }

    @Test fun suggestionsPhoneDark() {
        show(analysed()) { it.setSuggesting(true) }
        capture("cull_suggestions_phone_dark")
    }

    @Test fun readOnlyPhoneLight() {
        show(FakeCullBackend(tmp.newFolder(), access = SmbAccess.READ), dark = false)
        capture("cull_read_only_phone_light")
    }

    @Test fun viewerPhone() {
        show(analysed())
        compose.onNodeWithTag("cell-dsc00012").performClick()
        capture("cull_viewer_phone")
    }

    @Test fun viewerBurstPhone() {
        show(analysed())
        compose.onNodeWithTag("cell-dsc00006").performClick()
        capture("cull_viewer_burst_phone")
    }

    /** A decision's message is a pill under the top bar: every control of the viewer stays free (ADR 0026 A). */
    private fun messageIn(name: String, qualifiers: String) {
        show(analysed(), qualifiers)
        compose.onNodeWithTag("cell-dsc00006").performClick()
        settle()
        compose.onNodeWithTag("keep-this-one").performClick()
        settle()
        val pill = compose.onNodeWithTag("message-pill").getBoundsInRoot()
        assertThat(pill.top).isAtLeast(compose.onNodeWithTag("viewer-stem").getBoundsInRoot().bottom)
        assertThat(pill.bottom).isLessThan(compose.onNodeWithTag("decide-pick").getBoundsInRoot().top)
        capture(name)
        compose.mainClock.advanceTimeBy(6_000)
        settle()
        compose.onNodeWithTag("message-pill").assertDoesNotExist()
    }

    @Test fun viewerMessagePhone() = messageIn("cull_viewer_message_phone", ShellScreenshotTest.PHONE)
    @Test fun viewerMessagePhonePt() = messageIn("cull_viewer_message_phone_pt", "pt-rBR-" + ShellScreenshotTest.PHONE)
    @Test fun viewerMessageTablet() = messageIn("cull_viewer_message_tablet", ShellScreenshotTest.TABLET)

    @Test fun viewerLandscape() {
        show(analysed(), ShellScreenshotTest.LANDSCAPE)
        compose.onNodeWithTag("cell-dsc00002").performClick()
        capture("cull_viewer_landscape")
    }

    @Test fun viewerDetailsTablet() {
        show(analysed(), ShellScreenshotTest.TABLET)
        compose.onNodeWithTag("cell-dsc00012").performClick()
        capture("cull_viewer_details_tablet")
    }

    @Test fun viewerDetailsPhone() {
        show(analysed())
        compose.onNodeWithTag("cell-dsc00011").performClick()
        settle()
        compose.onNodeWithContentDescription("Details").performClick()
        capture("cull_viewer_details_phone")
    }

    @Test fun compareLandscape() {
        show(analysed(), ShellScreenshotTest.LANDSCAPE)
        compose.onNodeWithTag("cell-dsc00002").performClick()
        settle()
        compose.onAllNodesWithContentDescription("More actions").onLast().performClick()
        compose.onNodeWithText("Compare").performClick()
        capture("cull_compare_landscape")
    }

    @Test fun settingsPhoneLight() {
        Shots.setQualifiers("+${ShellScreenshotTest.PHONE}")
        compose.setContent { FixedNowTheme(darkTheme = false) { Samples2b.Toasts { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(HfpsTheme.colors.card).padding(16.dp)) { AssistSettingsFields(Samples2b.container) } } } }
        capture("cull_settings_phone_light")
    }
}
