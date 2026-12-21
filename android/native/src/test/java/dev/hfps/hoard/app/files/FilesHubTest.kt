package dev.hfps.hoard.app.files

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.app.Samples
import dev.hfps.hoard.app.ui.files.FilesActions
import dev.hfps.hoard.app.ui.files.FilesScreen
import dev.hfps.hoard.app.ui.files.FilesUiState
import dev.hfps.hoard.app.ui.files.FilesViewModel
import dev.hfps.hoard.app.ui.files.PhotoFolder
import dev.hfps.hoard.app.ui.files.favoriteLabel
import dev.hfps.hoard.app.ui.files.photoFolderOf
import dev.hfps.hoard.data.CullDecisionEntity
import dev.hfps.hoard.data.CullSessionEntity
import dev.hfps.hoard.data.HoardDatabase
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.smb.SmbEntry
import dev.hfps.hoard.smb.location.VolumeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** ADR 0026 C, the Files hub: names of favourites, photo folders, "Continue selecting" and reorder mode. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-port-xhdpi")
class FilesHubTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aTakenFavoriteNameGetsItsPlace() {
        assertThat(favoriteLabel("Downloads", "Studio", listOf("Photos"))).isEqualTo("Downloads")
        assertThat(favoriteLabel("Downloads", "Studio", listOf("downloads"))).isEqualTo("Downloads (Studio)")
        assertThat(favoriteLabel("Downloads", "Studio", listOf("Downloads", "Downloads (Studio)", "Downloads (Studio) 2"))).isEqualTo("Downloads (Studio) 3")
    }

    @Test fun aPhotoFolderCountsShots() {
        fun file(name: String, at: String, hidden: Boolean = false) = SmbEntry(name, "DCIM/100MSDCF/$name", false, 1, at, hidden)
        val entries = listOf(file("DSC1.ARW", "2026-01-01"), file("dsc1.JPG", "2026-01-03"), file("DSC2.JPG", "2026-01-02"), file("clip.MP4", "2026-02-01"), file("._DSC3.JPG", "2026-02-01", true))
        assertThat(photoFolderOf("DCIM/100MSDCF", entries)).isEqualTo(PhotoFolder("DCIM/100MSDCF", 2, "2026-01-03"))
        assertThat(photoFolderOf("DCIM/100MSDCF", entries.takeLast(2))).isNull()
    }

    @Test fun theLastSessionInProgressIsTheOneToContinue() = runBlocking {
        val db = HoardDatabase.open(ApplicationProvider.getApplicationContext<Context>(), name = null)
        val dao = db.cull()
        suspend fun session(path: String, visited: String, shots: Int) = dao.putSession(CullSessionEntity("device", "", path, visited, visited, null, shots))
        suspend fun decide(path: String, shot: String, flag: String?) = dao.putDecision(CullDecisionEntity("device", "", path, shot, flag, 3, "t"))
        assertThat(dao.observeUnfinished().first()).isNull()
        session("old", "2026-01-01T00:00:00.000Z", 9)
        session("current", "2026-01-02T00:00:00.000Z", 3)
        session("finished", "2026-01-03T00:00:00.000Z", 1)
        session("only looked at", "2026-01-04T00:00:00.000Z", 5)
        decide("finished", "a", "reject")
        decide("current", "a", "pick")
        decide("old", "a", "pick")
        decide("current", "b", null) // Stars alone leave a shot unmarked, as in culling.
        val row = dao.observeUnfinished().first()!!
        assertThat(row.session.path to row.marked).isEqualTo("current" to 1)
        db.close()

        val now = java.time.Instant.parse("2026-01-09T00:00:00Z").toEpochMilli() // 7 days after its last visit
        assertThat(FilesViewModel.resumeOf(row, null, now)!!.total).isEqualTo(3)
        assertThat(FilesViewModel.resumeOf(row, null, now + 1)).isNull()
        assertThat(FilesViewModel.resumeOf(row, row.session.lastVisitedAt, now)).isNull()
        assertThat(FilesViewModel.resumeOf(row, "2026-01-01T23:00:00.000Z", now)).isNotNull()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun onlyDrivesWithDcimAndFoldersThatExistAreOffered() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            fun volume(uuid: String, access: String = "path") = VolumeInfo(uuid, uuid, false, true, "sd", "mounted", null, 1, 2, "exfat", access)
            val session = CullSessionEntity("vol-CARD", "", "DCIM/100MSDCF", "t", dev.hfps.hoard.data.legacy.isoNow(), null, 5)
            fun state(existing: Set<String>, done: (FilesUiState) -> Boolean) = runBlocking {
                val vm = FilesViewModel(
                    flowOf(emptyList()), flowOf(emptyList()), flowOf(listOf(volume("CARD"), volume("USB"), volume("LOCKED", "none"))),
                    unfinished = flowOf(dev.hfps.hoard.data.CullSessionProgress(session, 1)),
                    folderExists = { id, path -> "$id/$path" in existing },
                )
                withTimeout(5_000) { vm.state.first(done) }
            }
            val all = state(setOf("vol-CARD/DCIM", "vol-LOCKED/DCIM", "vol-CARD/DCIM/100MSDCF")) { s -> s.resume != null && s.removable.any { it.camera } }
            assertThat(all.removable.filter { it.camera }.map { it.uuid }).containsExactly("CARD")
            // The card was formatted: DCIM is there, the folder is not.
            assertThat(state(setOf("vol-CARD/DCIM")) { s -> s.removable.any { it.camera } }.resume).isNull()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun reorderModeHasTheOnlyHandlesAndOpensNothing() {
        var opened = 0
        var order: List<String>? = null
        compose.setContent {
            HfpsTheme(darkTheme = false) {
                FilesScreen(Samples.files, {}, actions = FilesActions(openLocation = { _, _, _ -> opened++ }, reorderFavorites = { order = it }))
            }
        }
        compose.onNodeWithTag("drag-0").assertDoesNotExist()
        compose.onNodeWithTag("files-list").performScrollToNode(hasText("Lisboa"))
        compose.onNodeWithContentDescription("Actions for Lisboa").performClick()
        compose.onNodeWithText("Reorder").performClick()
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onNodeWithText("Lisboa").performClick()
        assertThat(opened).isEqualTo(0)
        compose.onNodeWithTag("drag-0").performScrollTo().performTouchInput {
            down(center)
            repeat(12) { moveBy(Offset(0f, 20f)) }
            up()
        }
        assertThat(order).isNotNull()
        assertThat(order!!.toSet()).isEqualTo(Samples.files.favorites.map { it.id }.toSet())
        assertThat(order!!.first()).isNotEqualTo("f1")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithTag("drag-0").assertDoesNotExist()
        compose.onNodeWithText("Lisboa").performClick()
        assertThat(opened).isEqualTo(1)
    }

    @Test fun transfersAreAnIconOnlyWhileThereIsSomethingToSay() {
        val state = androidx.compose.runtime.mutableStateOf(Samples.files)
        val opened = mutableListOf<String>()
        compose.setContent {
            HfpsTheme(darkTheme = false) { FilesScreen(state.value, { opened += "settings" }, actions = FilesActions(transfers = { opened += "transfers" }), onOpenTrash = { opened += "trash" }) }
        }
        compose.onNodeWithTag("transfers-indicator").assertDoesNotExist()
        for (item in listOf("Transfers", "Trash", "Settings")) {
            compose.onNodeWithContentDescription("More actions").performClick()
            compose.onNodeWithText(item).performClick()
        }
        assertThat(opened).containsExactly("transfers", "trash", "settings").inOrder()
        state.value = Samples.files.copy(transfers = dev.hfps.hoard.app.transfers.TransfersIndicator(failedRecently = true))
        compose.onNodeWithTag("transfers-indicator").assertIsDisplayed()
        state.value = Samples.files.copy(transfers = dev.hfps.hoard.app.transfers.TransfersIndicator(count = 1, percent = 40.0))
        compose.onNodeWithTag("transfers-indicator").assertIsDisplayed()
    }

    @Test fun continueSelectingIsSeenWhenItArrivesAfterTheList() {
        val state = androidx.compose.runtime.mutableStateOf(Samples.files.copy(resume = null))
        compose.setContent { HfpsTheme(darkTheme = false) { FilesScreen(state.value, {}) } }
        compose.onNodeWithText("Internal storage").assertIsDisplayed()
        state.value = Samples.files
        compose.onNodeWithText("Continue selecting").assertIsDisplayed()
    }

    @Test fun continueSelectingAndSelectPhotosReachTheShell() {
        val calls = mutableListOf<String>()
        compose.setContent {
            HfpsTheme(darkTheme = false) {
                FilesScreen(Samples.files, {}, actions = FilesActions(selectPhotos = { calls += it.locationId }, resume = { calls += it.path }, dismissResume = { calls += it.visitedAt }))
            }
        }
        compose.onNodeWithText("100MSDCF · 24 of 120").assertIsDisplayed()
        compose.onNodeWithText("Continue selecting").performClick()
        compose.onNodeWithContentDescription("Dismiss").performClick()
        compose.onNodeWithText("Select photos").performClick()
        assertThat(calls).containsExactly("DCIM/100MSDCF", "2026-11-14T10:00:00.000Z", "vol-1234-ABCD").inOrder()
    }
}
