package dev.hfps.hoard.app.settings

import android.os.Looper
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.common.truth.Truth.assertThat
import dev.hfps.hoard.app.FixedNowTheme
import dev.hfps.hoard.app.Samples2b
import dev.hfps.hoard.app.ShellScreenshotTest
import dev.hfps.hoard.app.Shots
import dev.hfps.hoard.app.files.RevealCopies
import dev.hfps.hoard.app.files.SortKey
import dev.hfps.hoard.app.files.SortOrder
import dev.hfps.hoard.app.ui.settings.AccessRow
import dev.hfps.hoard.app.ui.settings.KeepRows
import dev.hfps.hoard.app.ui.settings.SettingsHost
import dev.hfps.hoard.app.ui.settings.SettingsNav
import dev.hfps.hoard.app.ui.settings.SettingsPage
import dev.hfps.hoard.app.ui.settings.SettingsPanes
import dev.hfps.hoard.app.ui.settings.SettingsViewModel
import dev.hfps.hoard.app.ui.settings.StorageContent
import dev.hfps.hoard.app.ui.settings.Stored
import dev.hfps.hoard.app.ui.trash.MediaManagement
import dev.hfps.hoard.app.ui.trash.TrashSettingsContent
import dev.hfps.hoard.server.db.ServerAccountEntity
import dev.hfps.hoard.server.sync.SyncEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Settings (ADR 0026 E): the list, each page and the sheets where the user decides, through [SettingsHost] as the app
 * shows them: one page on a phone, the list next to the page on a tablet. Goldens under
 * `src/test/screenshots/settings_*`, in pt-BR. Record with `./gradlew :native:recordRoborazziDebug`.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SettingsScreensTest {
    @get:Rule val compose = createComposeRule()

    private val container get() = Samples2b.container

    private val https = ServerAccountEntity(
        url = "https://hoard.example.ts.net", serverId = "srv", serverName = "hoard-server", serverVersion = "0.13.0", deviceId = "dev",
        physicalDeviceId = "dev", app = "hoard", features = "items,previews,culling,device-identity,edits,backup,compress", cursor = "x:i9", caughtUp = true,
        pairedAt = 1, lastSyncAt = System.currentTimeMillis() - 120_000,
    )
    private val stored = Stored(previews = 412_000_000, thumbs = 49_000_000, thumbCount = 6_249, originals = 1_288_000_000, copies = RevealCopies.Usage(3, 74_700_000), links = 2)

    private val opened = mutableListOf<SettingsPage>()
    private val left = mutableListOf<String>()

    private fun settle() {
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        compose.waitForIdle()
    }

    private fun pair(account: ServerAccountEntity?) = runBlocking {
        val db = container.gallery.db.account()
        if (account == null) db.clear() else db.put(account)
    }

    private fun host(page: SettingsPage?): @Composable () -> Unit {
        val viewModel = SettingsViewModel(container, "2.11.0")
        val nav = SettingsNav({ left += "pair" }, { left += "compress" }, { left += "backup" }, { left += "trash" }, { left += "licences" })
        return { SettingsHost(container, viewModel, page, nav, onOpen = { opened += it }, onBack = { left += "back" }, onClose = { left += "close" }) }
    }

    private fun show(qualifiers: String = ShellScreenshotTest.PHONE, dark: Boolean = false, content: @Composable () -> Unit) {
        Shots.setQualifiers("+$qualifiers")
        compose.setContent { FixedNowTheme(darkTheme = dark) { Samples2b.Toasts { content() } } }
        settle()
    }

    /** `settings_<name>_<phone|tablet>_<light|dark>`, in pt-BR. */
    private fun shoot(name: String, tablet: Boolean, dark: Boolean, content: @Composable () -> Unit) {
        show("pt-rBR-" + if (tablet) ShellScreenshotTest.TABLET else ShellScreenshotTest.PHONE, dark, content)
        compose.onRoot().captureRoboImage(Shots.path("settings_${name}_${if (tablet) "tablet" else "phone"}_${if (dark) "dark" else "light"}"))
    }

    // --- The pages, phone and tablet, light and dark ---

    private fun page(name: String, page: SettingsPage?, tablet: Boolean, dark: Boolean, account: ServerAccountEntity? = https) {
        pair(account)
        shoot(name, tablet, dark, host(page))
    }

    @Test fun listPhoneLight() = page("list", null, tablet = false, dark = false)
    @Test fun listPhoneDark() = page("list", null, tablet = false, dark = true)
    @Test fun serverPhoneLight() = page("server", SettingsPage.Server, tablet = false, dark = false)
    @Test fun serverPhoneDark() = page("server", SettingsPage.Server, tablet = false, dark = true)
    @Test fun serverTabletLight() = page("server", null, tablet = true, dark = false)
    @Test fun serverTabletDark() = page("server", null, tablet = true, dark = true)
    @Test fun backupPhoneLight() = page("backup", SettingsPage.BackupFolders, tablet = false, dark = false)
    @Test fun backupPhoneDark() = page("backup", SettingsPage.BackupFolders, tablet = false, dark = true)
    @Test fun backupTabletLight() = page("backup", SettingsPage.BackupFolders, tablet = true, dark = false)
    @Test fun backupTabletDark() = page("backup", SettingsPage.BackupFolders, tablet = true, dark = true)
    @Test fun appearancePhoneLight() = page("appearance", SettingsPage.Appearance, tablet = false, dark = false)
    @Test fun appearancePhoneDark() = page("appearance", SettingsPage.Appearance, tablet = false, dark = true)
    @Test fun appearanceTabletLight() = page("appearance", SettingsPage.Appearance, tablet = true, dark = false)
    @Test fun appearanceTabletDark() = page("appearance", SettingsPage.Appearance, tablet = true, dark = true)
    @Test fun browsingPhoneLight() = page("browsing", SettingsPage.Browsing, tablet = false, dark = false)
    @Test fun browsingPhoneDark() = page("browsing", SettingsPage.Browsing, tablet = false, dark = true)
    @Test fun browsingTabletLight() = page("browsing", SettingsPage.Browsing, tablet = true, dark = false)
    @Test fun browsingTabletDark() = page("browsing", SettingsPage.Browsing, tablet = true, dark = true)
    @Test fun trashPhoneLight() = page("trash", SettingsPage.Trash, tablet = false, dark = false)
    @Test fun trashPhoneDark() = page("trash", SettingsPage.Trash, tablet = false, dark = true)
    @Test fun trashTabletLight() = page("trash", SettingsPage.Trash, tablet = true, dark = false)
    @Test fun trashTabletDark() = page("trash", SettingsPage.Trash, tablet = true, dark = true)
    @Test fun cullingPhoneLight() = page("culling", SettingsPage.Culling, tablet = false, dark = false)
    @Test fun cullingPhoneDark() = page("culling", SettingsPage.Culling, tablet = false, dark = true)
    @Test fun cullingTabletLight() = page("culling", SettingsPage.Culling, tablet = true, dark = false)
    @Test fun cullingTabletDark() = page("culling", SettingsPage.Culling, tablet = true, dark = true)
    @Test fun aboutPhoneLight() = page("about", SettingsPage.About, tablet = false, dark = false)
    @Test fun aboutPhoneDark() = page("about", SettingsPage.About, tablet = false, dark = true)
    @Test fun aboutTabletLight() = page("about", SettingsPage.About, tablet = true, dark = false)
    @Test fun aboutTabletDark() = page("about", SettingsPage.About, tablet = true, dark = true)
    @Test fun phoneFoldersPhoneLight() = page("phone_folders", SettingsPage.PhoneFolders, tablet = false, dark = false)
    @Test fun phoneFoldersTabletDark() = page("phone_folders", SettingsPage.PhoneFolders, tablet = true, dark = true)
    @Test fun mappedFoldersPhoneLight() = page("mapped_folders", SettingsPage.MappedFolders, tablet = false, dark = false)
    @Test fun mappedFoldersTabletDark() = page("mapped_folders", SettingsPage.MappedFolders, tablet = true, dark = true)

    private fun storagePage(tablet: Boolean, dark: Boolean) {
        pair(https)
        val content: @Composable ((() -> Unit)?) -> Unit = { back -> StorageContent(stored, items = 10_000, onBack = back, keep = { KeepRows(container) }) }
        shoot("storage", tablet, dark) {
            if (tablet) SettingsPanes(mapOf(SettingsPage.Storage to "1,7 GB"), SettingsPage.Storage, onClose = {}) { _, back, _ -> content(back) } else content {}
        }
    }

    @Test fun storagePhoneLight() = storagePage(tablet = false, dark = false)
    @Test fun storagePhoneDark() = storagePage(tablet = false, dark = true)
    @Test fun storageTabletLight() = storagePage(tablet = true, dark = false)
    @Test fun storageTabletDark() = storagePage(tablet = true, dark = true)
    @Test fun storageUnpairedLight() = page("storage_empty", SettingsPage.Storage, tablet = false, dark = false, account = null)

    // --- What a page says in words: unpaired, plain HTTP, a sync that failed ---

    @Test fun serverUnpairedLight() = page("server_unpaired", SettingsPage.Server, tablet = false, dark = false, account = null)
    @Test fun serverUnpairedDark() = page("server_unpaired", SettingsPage.Server, tablet = false, dark = true, account = null)
    @Test fun serverHttpErrorLight() =
        page("server_http_error", SettingsPage.Server, tablet = false, dark = false, account = https.copy(url = "http://192.168.1.20:3071", lastError = SyncEngine.ERROR_OFFLINE))

    // --- 200 % font ---

    private fun large(name: String, page: SettingsPage?) {
        RuntimeEnvironment.setFontScale(2f)
        try {
            page("${name}_font200", page, tablet = false, dark = false)
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    @Test fun listFont200() = large("list", null)
    @Test fun serverFont200() = large("server", SettingsPage.Server)
    @Test fun appearanceFont200() = large("appearance", SettingsPage.Appearance)
    @Test fun browsingFont200() = large("browsing", SettingsPage.Browsing)

    // --- The sheets ---

    private fun sheet(name: String, tag: String, tablet: Boolean = false, dark: Boolean = false, content: @Composable () -> Unit) {
        pair(https)
        show("pt-rBR-" + if (tablet) ShellScreenshotTest.TABLET else ShellScreenshotTest.PHONE, dark, content)
        compose.onNodeWithTag(tag).performClick()
        settle()
        captureScreenRoboImage(Shots.path("settings_sheet_${name}_${if (tablet) "tablet" else "phone"}_${if (dark) "dark" else "light"}"))
    }

    private val storage: @Composable () -> Unit = { StorageContent(stored, items = 10_000, onBack = {}, keep = { KeepRows(container) }) }

    @Test fun sortSheet() = sheet("sort", "settings-sort", content = host(SettingsPage.Browsing))
    @Test fun sortSheetDark() = sheet("sort", "settings-sort", dark = true, content = host(SettingsPage.Browsing))
    @Test fun sortSheetTablet() = sheet("sort", "settings-sort", tablet = true, content = host(SettingsPage.Browsing))
    @Test fun conflictSheet() = sheet("conflict", "settings-conflict", content = host(SettingsPage.Browsing))
    @Test fun blurSheet() = sheet("blur", "assist-blur", content = host(SettingsPage.Culling))
    @Test fun thumbsSheet() = sheet("keep_thumbs", "storage-keep-thumbs", content = storage)
    @Test fun clearSheet() = sheet("clear_previews", "storage-previews", content = storage)
    @Test fun copiesSheetTabletDark() = sheet("reveal_copies", "storage-reveal-copies", tablet = true, dark = true, content = storage)
    @Test fun serverSheet() = sheet("server", "server-paired", content = host(SettingsPage.Server))
    @Test fun trashSheet() = sheet("trash_days", "settings-trash-days") { TrashSettingsContent(30, onDays = {}, onOpenTrash = {}, serverDays = 30) }
    @Test fun mediaSheet() = sheet("media", "settings-media-management") { TrashSettingsContent(30, onDays = {}, onOpenTrash = {}, media = MediaManagement.NotAllowed) }

    // --- Behaviour ---

    @Test fun theListOpensEachPage() {
        pair(https)
        show(content = host(null))
        val listed = SettingsPage.entries.filter { it.parent == null }
        listed.forEach { compose.onNodeWithTag("settings-page-${it.id}").performScrollTo().performClick() }
        assertThat(opened).containsExactlyElementsIn(listed).inOrder()
    }

    @Test fun theListShowsWhatIsSet() {
        pair(https)
        show(content = host(null))
        compose.onNodeWithTag("settings-page-server").assertTextContains("hoard-server")
        compose.onNodeWithTag("settings-page-backup").assertTextContains("Off")
        compose.onNodeWithTag("settings-page-appearance").assertTextContains("System")
        compose.onNodeWithTag("settings-page-trash").assertTextContains("30 days")
        pair(null)
        settle()
        compose.onNodeWithTag("settings-page-server").assertTextContains("Not paired")
    }

    @Test fun aWideWindowShowsTheListNextToThePage() {
        pair(https)
        lateinit var back: OnBackPressedDispatcher
        val content = host(null)
        show(ShellScreenshotTest.TABLET) {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            content()
        }
        compose.onNodeWithTag("settings-page-server").assertIsSelected()
        compose.onNodeWithTag("server-sync-now").assertIsDisplayed()
        compose.onNodeWithTag("settings-page-backup").performClick()
        compose.onNodeWithTag("settings-phone-folders").performClick()
        settle()
        // A page of a page: its parent stays selected, and back returns to it before leaving Settings.
        compose.onNodeWithTag("server-device-folder-add").assertIsDisplayed()
        compose.onNodeWithTag("settings-page-backup").assertIsSelected()
        compose.runOnUiThread { back.onBackPressed() }
        settle()
        compose.onNodeWithTag("settings-phone-folders").assertIsDisplayed()
        assertThat(opened).isEmpty()
        assertThat(left).isEmpty()
        compose.runOnUiThread { back.onBackPressed() }
        settle()
        assertThat(left).containsExactly("close")
    }

    @Test fun theCompressRowNeedsTheFeature() {
        pair(https.copy(features = "items,previews,culling"))
        show(content = host(SettingsPage.Server))
        compose.onNodeWithTag("server-sync-now").assertIsDisplayed()
        compose.onNodeWithTag("settings-compress").assertDoesNotExist()
        pair(https)
        settle()
        compose.onNodeWithTag("settings-compress").assertExists()
    }

    @Test fun unpairedServerOffersOnlyPairing() {
        pair(null)
        show(content = host(SettingsPage.Server))
        compose.onNodeWithTag("server-sync-now").assertDoesNotExist()
        compose.onNodeWithTag("server-unpair").assertDoesNotExist()
        compose.onNodeWithTag("server-pair").performClick()
        assertThat(left).containsExactly("pair")
    }

    @Test fun plainHttpAndASyncErrorAreSaidOnThePage() {
        pair(https)
        show(content = host(SettingsPage.Server))
        compose.onNodeWithTag("server-plain-http").assertDoesNotExist()
        compose.onNodeWithTag("server-problem").assertDoesNotExist()
        pair(https.copy(url = "http://192.168.1.20:3071", lastError = SyncEngine.ERROR_UNAUTHORIZED))
        settle()
        compose.onNodeWithText("plain HTTP", substring = true, ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("no longer accepts this phone", substring = true, ignoreCase = true).assertIsDisplayed()
    }

    @Test fun onlyStoresWithSomethingInThemAreListed() {
        pair(null)
        var cleared = 0
        val some = stored.copy(thumbs = 0, thumbCount = 0, copies = RevealCopies.Usage(0, 0), links = 0)
        show { StorageContent(some, items = 0, onBack = {}, onClearPreviews = { cleared++ }) }
        listOf("storage-thumbs", "storage-reveal-copies", "storage-reveal-links", "storage-keep-thumbs", "storage-empty").forEach { compose.onNodeWithTag(it).assertDoesNotExist() }
        compose.onNodeWithTag("storage-originals").assertExists()
        compose.onNodeWithTag("storage-previews").performClick()
        compose.onNodeWithText("Clear").performClick()
        settle()
        assertThat(cleared).isEqualTo(1)
        compose.onNodeWithText("Clear").assertDoesNotExist()
    }

    @Test fun clearingAStoreUpdatesTheListNextToIt() {
        pair(null)
        java.io.File(container.appContext.noBackupFilesDir, "gallery-originals").apply { mkdirs() }.resolve("x").writeBytes(ByteArray(3 shl 20))
        show(ShellScreenshotTest.TABLET, content = host(SettingsPage.Storage))
        compose.onNodeWithTag("settings-page-storage").assertTextContains("3 MB")
        compose.onNodeWithTag("storage-originals").performClick()
        compose.onNodeWithText("Clear").performClick()
        settle()
        compose.onNodeWithTag("storage-empty").assertExists()
        compose.onAllNodesWithText("3 MB").assertCountEquals(0)
    }

    /** Thumbnails turned off and cleared can be turned on again: what to keep stays while paired, with nothing stored. */
    @Test fun whatToKeepIsThereWithNothingStored() {
        // Turning thumbnails off or on schedules their worker.
        if (!WorkManager.isInitialized()) WorkManager.initialize(container.appContext, Configuration.Builder().build())
        pair(https)
        show(content = host(SettingsPage.Storage))
        compose.onNodeWithTag("storage-empty").assertExists()
        compose.onNodeWithTag("storage-keep-thumbs").performClick()
        compose.onNodeWithText("Do not keep").performClick()
        settle()
        compose.onNodeWithTag("storage-keep-thumbs").assertTextContains("Do not keep").performClick()
        compose.onNodeWithText("On Wi-Fi, charging").performClick()
        settle()
        val store = container.settingsStore
        val g = dev.hfps.hoard.app.gallery.GalleryRepository
        runBlocking {
            assertThat(store.getString(g.KEY_OFFLINE_THUMBS)).isEqualTo("on")
            assertThat(store.getString(g.KEY_THUMBS_CHARGING)).isEqualTo("on")
        }
    }

    @Test fun aChoiceIsAppliedOnTapAndTheSheetCloses() {
        show(content = host(SettingsPage.Browsing))
        compose.onNodeWithTag("settings-sort").assertTextContains("Name, A to Z").performClick()
        compose.onNodeWithText("Date, newest first").performClick()
        settle()
        assertThat(runBlocking { container.appSettings.files.first() }.defaultSort).isEqualTo(SortOrder(SortKey.Modified, false))
        compose.onNodeWithTag("settings-sort").assertTextContains("Date, newest first")
        compose.onAllNodesWithText("Size, largest first").assertCountEquals(0)
    }

    @Test fun themeAndPaletteApplyInPlace() {
        show(content = host(SettingsPage.Appearance))
        compose.onNodeWithText("Dark").performClick()
        compose.onNodeWithContentDescription("Olive").performClick()
        settle()
        compose.onNodeWithText("Dark").assertIsSelected()
        compose.onNodeWithContentDescription("Olive").assertIsSelected()
    }

    @Test fun anAccessExplainsBeforeOpeningAndroid() {
        var asked = 0
        show { AccessRow("All files access", allowed = false, explanation = "Without it", onOpen = { asked++ }) }
        compose.onNodeWithText("Not allowed").performClick()
        compose.onNodeWithText("Without it").assertIsDisplayed()
        assertThat(asked).isEqualTo(0)
        compose.onNodeWithText("Open settings").performClick()
        settle()
        assertThat(asked).isEqualTo(1)
    }
}
