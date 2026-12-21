package dev.hfps.hoard.app.gallery

import dev.hfps.hoard.app.Shots
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.app.Samples2b
import dev.hfps.hoard.app.ShellScreenshotTest
import dev.hfps.hoard.app.ui.gallery.GalleryContent
import dev.hfps.hoard.app.ui.gallery.GalleryUi
import dev.hfps.hoard.app.ui.server.ClaimDialog
import dev.hfps.hoard.app.ui.settings.ServerSettingsScreen
import dev.hfps.hoard.app.ui.shell.Tab
import dev.hfps.hoard.app.ui.shell.TabbedLayout
import dev.hfps.hoard.app.FixedNowTheme
import dev.hfps.hoard.server.api.Candidate
import dev.hfps.hoard.server.api.CandidateDevice
import dev.hfps.hoard.server.db.ServerAccountEntity
import dev.hfps.hoard.server.sync.SyncStatus
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Thumbnails drawn in the test: a gradient per shot (no files, no network). */
object FakeThumbs : ThumbSource {
    private val cache = HashMap<String, ImageBitmap>()
    override fun key(entry: GalleryEntry, px: Int) = entry.key
    override fun peek(entry: GalleryEntry, px: Int): ImageBitmap = cache.getOrPut(entry.key) {
        val h = entry.key.hashCode()
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val hue = ((h ushr 1) % 360).toFloat()
        val a = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.45f, 0.85f))
        val b = android.graphics.Color.HSVToColor(floatArrayOf((hue + 40) % 360, 0.6f, 0.45f))
        Canvas(bitmap).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 96f, 96f, a, b, Shader.TileMode.CLAMP) })
        bitmap.asImageBitmap()
    }
    override suspend fun load(entry: GalleryEntry, px: Int) = peek(entry, px)
}

/**
 * The Gallery tab (ADR 0021): behaviour under Robolectric and goldens under `src/test/screenshots/` (copied to
 * docs/testing/gallery/): the grid with every badge, month headers at the densest zoom, filters and search, empty and
 * permission states, the banners, Settings › Photo server and the "same phone" question; phone portrait and
 * landscape, tablet, light and dark. Record with `./gradlew :native:recordRoborazziDebug`.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class GalleryScreenTest {
    @get:Rule val compose = createComposeRule()

    private val account = ServerAccountEntity(
        url = "http://192.168.1.20:3071", serverId = "srv", serverName = "Hoard server", serverVersion = "0.9.0", deviceId = "dev",
        physicalDeviceId = "dev", app = "hoard", features = "items,previews,culling,device-identity,edits", cursor = "x:i9", caughtUp = true,
        pairedAt = 1, lastSyncAt = System.currentTimeMillis() - 120_000,
    )

    private fun ui(entries: List<GalleryEntry> = GallerySamples.entries(), columns: Int = 4, filter: GalleryFilter = GalleryFilter(), account: ServerAccountEntity? = this.account, status: SyncStatus = SyncStatus()) =
        GalleryUi(layout(entries.filter(filter::matches), byMonth = columns >= 7), filter, columns, true, account, status, entries.size)

    private fun settle() {
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        compose.waitForIdle()
    }

    private fun shoot(name: String, qualifiers: String, dark: Boolean, content: @Composable () -> Unit) {
        Shots.setQualifiers("+$qualifiers")
        compose.setContent { FixedNowTheme(darkTheme = dark) { content() } }
        settle()
        captureScreenRoboImage(Shots.path(name))
    }

    private fun grid(ui: GalleryUi): @Composable () -> Unit = { TabbedLayout(selected = Tab.Gallery, onSelect = {}) { GalleryContent(ui, FakeThumbs) } }

    // ADR 0023, A4: the selection (long press, a day header, Select all) with its actions in the navigation bar's place (ADR 0026).
    private fun selecting(dark: Boolean): @Composable () -> Unit = {
        val u = ui()
        val keys = u.layout!!.entries.run { take(3) + first { it.itemId == "video-1" } }.map { it.key }
        TabbedLayout(selected = Tab.Gallery, onSelect = {}) { GalleryContent(u.copy(compressSelection = true), FakeThumbs, selection = GallerySelection(keys.toSet()), onSaveToDevice = {}) }
    }

    @Test fun selectionPhoneLight() = shoot("gallery_selection_phone_light", ShellScreenshotTest.PHONE, false, selecting(false))
    @Test fun selectionPhoneDark() = shoot("gallery_selection_phone_dark", ShellScreenshotTest.PHONE, true, selecting(true))

    @Test fun selectionTabletLight() = shoot("gallery_selection_tablet_light", ShellScreenshotTest.TABLET, false, selecting(false))
    @Test fun selectionTabletDark() = shoot("gallery_selection_tablet_dark", ShellScreenshotTest.TABLET, true, selecting(true))
    @Test fun gridPhonePt() = shoot("gallery_grid_phone_pt", PT + ShellScreenshotTest.PHONE, false, grid(ui()))
    @Test fun gridTabletPt() = shoot("gallery_grid_tablet_pt", PT + ShellScreenshotTest.TABLET, true, grid(ui()))
    @Test fun selectionPhonePt() = shoot("gallery_selection_phone_pt", PT + ShellScreenshotTest.PHONE, false, selecting(false))
    @Test fun selectionPhonePtFont200() {
        RuntimeEnvironment.setFontScale(2f)
        shoot("gallery_selection_phone_pt_font200", PT + ShellScreenshotTest.PHONE, false, selecting(false))
    }

    @Test
    fun menuPhonePt() {
        Shots.setQualifiers("+" + PT + ShellScreenshotTest.PHONE)
        compose.setContent {
            FixedNowTheme(darkTheme = false) {
                TabbedLayout(selected = Tab.Gallery, onSelect = {}) {
                    GalleryContent(ui().copy(devices = listOf(BackupDevice("p", "Pixel 8", mine = false, volumes = emptyList(), shots = 14, offPhone = 0, active = true, lastReportAt = null))), FakeThumbs, onOpenTrash = {}, onOpenCompress = {})
                }
            }
        }
        compose.onNodeWithTag("gallery-more").performClick()
        settle()
        captureScreenRoboImage(Shots.path("gallery_menu_phone_pt"))
    }

    @Test fun gridPhoneLight() = shoot("gallery_grid_phone_light", ShellScreenshotTest.PHONE, false, grid(ui()))
    @Test fun gridPhoneDark() = shoot("gallery_grid_phone_dark", ShellScreenshotTest.PHONE, true, grid(ui()))
    @Test fun gridLandscapeLight() = shoot("gallery_grid_landscape_light", ShellScreenshotTest.LANDSCAPE, false, grid(ui()))
    @Test fun gridLandscapeDark() = shoot("gallery_grid_landscape_dark", ShellScreenshotTest.LANDSCAPE, true, grid(ui()))
    @Test fun gridTabletLight() = shoot("gallery_grid_tablet_light", ShellScreenshotTest.TABLET, false, grid(ui()))
    @Test fun gridTabletDark() = shoot("gallery_grid_tablet_dark", ShellScreenshotTest.TABLET, true, grid(ui()))
    @Test fun gridBigPhoneTwoColumns() = shoot("gallery_grid_phone_2col_light", ShellScreenshotTest.PHONE, false, grid(ui(columns = 2)))
    @Test fun gridDenseMonths() = shoot("gallery_grid_phone_months_dark", ShellScreenshotTest.PHONE, true, grid(ui(GallerySamples.big(2000), columns = 8)))
    @Test fun gridFiltered() = shoot("gallery_grid_filtered_phone_light", ShellScreenshotTest.PHONE, false, grid(ui(filter = GalleryFilter(kind = KindFilter.RawPairs, minRating = 4, query = "trip"))))
    @Test fun noMatch() = shoot("gallery_no_match_phone_light", ShellScreenshotTest.PHONE, false, grid(ui(filter = GalleryFilter(camera = "Leica M11"))))
    @Test fun unpaired() = shoot("gallery_unpaired_phone_light", ShellScreenshotTest.PHONE, false, grid(ui(account = null)))
    // ADR 0025 Amendment (2.8.1): compressed videos wait for the owner's consent.
    @Test fun replaceReadyPhoneLight() = shoot("gallery_replace_ready_phone_light", ShellScreenshotTest.PHONE, false, grid(ui().copy(replaceReady = 3)))
    @Test fun replaceReadyPhoneDark() = shoot("gallery_replace_ready_phone_dark", ShellScreenshotTest.PHONE, true, grid(ui().copy(replaceReady = 1)))

    @Test
    fun theReplaceReadyBannerLeadsToTheConsentStep() {
        var continued = 0
        var ready by androidx.compose.runtime.mutableStateOf(3)
        compose.setContent { FixedNowTheme(darkTheme = false) { GalleryContent(ui().copy(replaceReady = ready), FakeThumbs, onReplaceReady = { continued++ }) } }
        compose.onNodeWithText("3 compressed videos are ready to replace on this phone").assertExists()
        compose.onNodeWithTag("compress-ready-continue").performClick()
        assertThat(continued).isEqualTo(1)
        // Replaced or kept: the banner goes.
        ready = 0
        compose.waitForIdle()
        compose.onNodeWithTag("compress-ready-banner").assertDoesNotExist()
    }

    @Test fun syncing() = shoot("gallery_syncing_phone_dark", ShellScreenshotTest.PHONE, true, grid(ui(status = SyncStatus(running = true))))
    @Test fun permission() = shoot("gallery_permission_phone_light", ShellScreenshotTest.PHONE, false) {
        TabbedLayout(selected = Tab.Gallery, onSelect = {}) { GalleryContent(GalleryUi(layout(emptyList(), false), permission = false, account = null), FakeThumbs) }
    }

    @Test fun claimQuestion() = shoot("gallery_claim_phone_light", ShellScreenshotTest.PHONE, false) {
        ClaimDialog(listOf(Candidate("phys", "Pixel 8", "model", listOf(CandidateDevice("phys", "Pixel 8", "reveal", "android", "Google", "Pixel 8"))))) {}
    }

    private fun settings(paired: Boolean): @Composable () -> Unit {
        val container = Samples2b.container
        runBlocking { if (paired) container.gallery.db.account().put(account) else container.gallery.db.account().clear() }
        return {
            Samples2b.Toasts { ServerSettingsScreen(container, onBack = {}, onPair = {}, onCompress = {}) }
        }
    }

    @Test fun settingsUnpaired() = shoot("gallery_settings_unpaired_phone_light", ShellScreenshotTest.PHONE, false, settings(false))
    @Test fun settingsPaired() = shoot("gallery_settings_paired_phone_dark", ShellScreenshotTest.PHONE, true, settings(true))

    @Test
    fun badgesShowWhereAndWhatEachShotIs() {
        Shots.setQualifiers("+${ShellScreenshotTest.TABLET}")
        var opened: String? = null
        compose.setContent { FixedNowTheme(darkTheme = false) { GalleryContent(ui(), FakeThumbs, onOpen = { opened = it }) } }
        settle()
        // The pair on the phone and the server shows once, with no mark: that is the normal state. It is still said.
        compose.onAllNodesWithTag("badge-server", useUnmergedTree = true).assertCountEquals(4)
        compose.onAllNodesWithTag("badge-device", useUnmergedTree = true).assertCountEquals(5)
        compose.onNodeWithContentDescription("DSC01000.ARW, Backed up: on this phone and on the server, RAW + JPEG, 4 ★, Picked").assertExists()
        compose.onAllNodesWithTag("badge-pair", useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodesWithTag("badge-video", useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodesWithTag("badge-motion", useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodesWithTag("badge-edited", useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithTag("badge-pick", useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodesWithTag("badge-reject", useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithTag("badge-rating", useUnmergedTree = true).assertCountEquals(3)
        // The grid is described by a string resource (en / pt-BR), not a hard-coded word.
        val described = RuntimeEnvironment.getApplication().getString(dev.hfps.hoard.app.R.string.gallery_grid_description)
        assertThat(described).isEqualTo("Photo grid")
        compose.onNodeWithContentDescription(described).assertExists()
        compose.onAllNodesWithTag("gallery-cell").onFirst().performClick()
        assertThat(opened).isEqualTo("d:device/Pictures/Screenshots/screenshot_1")
    }

    @Test
    fun withoutAServerNoCellHasASourceMark() {
        Shots.setQualifiers("+${ShellScreenshotTest.TABLET}")
        compose.setContent { FixedNowTheme(darkTheme = false) { GalleryContent(ui(account = null), FakeThumbs) } }
        settle()
        for (tag in listOf("badge-server", "badge-device")) compose.onAllNodesWithTag(tag, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun aRunningStateReplacesTheSourceMark() {
        val waiting = ui().layout!!.entries.first { it.source == Source.Device }.copy(backup = BackupBadge.Waiting)
        compose.setContent { FixedNowTheme(darkTheme = false) { GalleryContent(ui(entries = listOf(waiting)), FakeThumbs) } }
        settle()
        compose.onAllNodesWithTag("badge-backup-waiting", useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithTag("badge-device", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun theActionsAreTheOnesThatApplyToTheSelection() {
        Shots.setQualifiers("+${ShellScreenshotTest.PHONE}")
        val u = ui().copy(compressSelection = true)
        var selection by androidx.compose.runtime.mutableStateOf(GallerySelection())
        var trashed = 0
        compose.setContent {
            FixedNowTheme(darkTheme = false) {
                TabbedLayout(selected = Tab.Gallery, onSelect = {}) {
                    GalleryContent(u, FakeThumbs, selection = selection, onSelection = { selection = it }, onSaveToDevice = {}, onMoveToTrash = { trashed++ })
                }
            }
        }
        compose.onNodeWithText("Files").assertExists()
        fun select(match: (GalleryEntry) -> Boolean) {
            selection = GallerySelection(setOf(u.layout!!.entries.first(match).key))
            settle()
        }
        select { it.source == Source.Device }
        // The actions are in the navigation's place.
        compose.onNodeWithText("Files").assertDoesNotExist()
        compose.onNodeWithTag("gallery-save-device").assertDoesNotExist()
        compose.onNodeWithTag("gallery-compress").assertDoesNotExist()
        select { it.itemId == "video-1" }
        compose.onNodeWithTag("gallery-save-device").assertExists()
        compose.onNodeWithTag("gallery-compress").assertExists()
        compose.onNodeWithTag("gallery-move-to-trash").performClick()
        assertThat(trashed).isEqualTo(1)
        compose.onNodeWithTag("select-all").performClick()
        assertThat(selection.keys).hasSize(u.total)
        compose.onNodeWithTag("selection-clear").performClick()
        settle()
        compose.onNodeWithText("Files").assertExists()
    }

    @Test
    fun theUnpairedBannerOffersSetup() {
        var paired = false
        compose.setContent { FixedNowTheme(darkTheme = false) { GalleryContent(ui(account = null), FakeThumbs, onPair = { paired = true }) } }
        settle()
        compose.onNodeWithTag("gallery-banner-unpaired").assertExists()
        compose.onNodeWithTag("gallery-search").performClick()
        compose.onNodeWithTag("gallery-search-field").assertExists()
        assertThat(paired).isFalse()
    }

    private companion object {
        const val PT = "pt-rBR-"
    }
}
