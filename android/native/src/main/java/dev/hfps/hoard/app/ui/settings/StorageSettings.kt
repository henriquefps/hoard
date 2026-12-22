package dev.hfps.hoard.app.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.app.AppContainer
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.files.RevealCopies
import dev.hfps.hoard.app.files.formatBytes
import dev.hfps.hoard.app.gallery.GalleryRepository
import dev.hfps.hoard.app.ui.common.ConfirmDialog
import dev.hfps.hoard.app.ui.common.LocalToaster
import dev.hfps.hoard.app.ui.common.bytes
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.app.ui.server.CACHE_LIMIT_KEY
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsIntro
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.RowMark
import dev.hfps.hoard.smb.handoff.HandoffServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CACHE_CHOICES = listOf(256L, 1024L, 4096L)
private val ORIGINAL_CHOICES = listOf(512L, 2048L, 8192L)

/** What Hoard keeps on this phone: the photo server's caches (ADR 0021), the copies and the links for Reveal (ADR 0010). */
data class Stored(val previews: Long, val thumbs: Long, val thumbCount: Int, val originals: Long, val copies: RevealCopies.Usage, val links: Int) {
    val bytes: Long get() = previews + thumbs + originals + copies.bytes
    val empty: Boolean get() = bytes == 0L && copies.count == 0 && links == 0
}

suspend fun storedNow(container: AppContainer): Stored = withContext(Dispatchers.IO) {
    val repo = container.gallery
    Stored(
        previews = repo.previews.bytes(),
        thumbs = repo.offlineThumbs.bytes(),
        thumbCount = repo.offlineThumbs.count(),
        originals = repo.originals.bytes(),
        copies = runCatching { container.revealCopies.usage() }.getOrDefault(RevealCopies.Usage(0, 0)),
        links = runCatching { HandoffServer.count(container.appContext) }.getOrDefault(0),
    )
}

/** Settings › Cache and storage: a row for each store with something in it and, while paired, what to keep. */
@Composable
fun StorageSettingsScreen(container: AppContainer, onBack: (() -> Unit)?, onCleared: () -> Unit) {
    val repo = container.gallery
    val account by repo.account.collectAsState(initial = null)
    val items by repo.db.items().observeCount().collectAsState(initial = 0)
    val res = LocalResources.current
    val toaster = LocalToaster.current
    // null: counting.
    var stored by remember { mutableStateOf<Stored?>(null) }
    LaunchedEffect(account?.serverId) { stored = storedNow(container) }
    suspend fun reload() {
        stored = storedNow(container)
        onCleared()
    }
    suspend fun clear(cache: () -> Unit) {
        withContext(Dispatchers.IO) { cache() }
        repo.thumbs.clear()
        reload()
        toaster.show(res.getString(R.string.server_cache_cleared))
    }
    StorageContent(
        stored = stored,
        items = items,
        onBack = onBack,
        onClearPreviews = { clear { repo.previews.clear() } },
        onClearThumbs = { clear { repo.offlineThumbs.clear() } },
        onClearOriginals = { clear { repo.originals.clear() } },
        onDeleteCopies = {
            val deleted = runCatching { container.revealCopies.deleteAll() }.getOrNull()
            toaster.show(
                if (deleted == null) res.getString(R.string.reveal_copies_failed)
                else res.getQuantityString(R.plurals.reveal_copies_deleted, deleted.count, deleted.count.toString(), formatBytes(deleted.bytes)),
            )
            reload()
        },
        onRevokeLinks = {
            val revoked = withContext(Dispatchers.IO) { runCatching { HandoffServer.revokeAll(container.appContext) }.getOrNull() }
            toaster.show(
                if (revoked == null) res.getString(R.string.t_reveal_links_failed)
                else res.getQuantityString(R.plurals.t_reveal_links_revoked, revoked, revoked.toString()),
            )
            reload()
        },
        keep = if (account == null) null else ({ KeepRows(container) }),
    )
}

/** The page itself; [keep]: the rows of "What to keep" (null while not paired). */
@Composable
fun StorageContent(
    stored: Stored?,
    items: Int,
    onBack: (() -> Unit)?,
    onClearPreviews: suspend () -> Unit = {},
    onClearThumbs: suspend () -> Unit = {},
    onClearOriginals: suspend () -> Unit = {},
    onDeleteCopies: suspend () -> Unit = {},
    onRevokeLinks: suspend () -> Unit = {},
    keep: (@Composable () -> Unit)? = null,
) {
    val l = locale()
    val clear = stringResource(R.string.settings_clear)
    SettingsPageScaffold(stringResource(R.string.settings_storage_title), onBack) {
        when {
            stored == null -> Unit
            stored.empty -> HfpsIntro(stringResource(R.string.settings_storage_empty), Modifier.padding(top = 16.dp).testTag("storage-empty"))
            else -> HfpsGroup(title = if (keep != null) stringResource(R.string.settings_storage_used) else null) {
                if (stored.previews > 0) {
                    StoreRow(R.string.settings_previews, bytes(stored.previews), stringResource(R.string.settings_previews_clear), clear, onClearPreviews, Modifier.testTag("storage-previews"))
                }
                if (stored.thumbs > 0) {
                    val body = stringResource(R.string.settings_thumbs_clear, formatNumber(stored.thumbCount, l), formatNumber(items, l))
                    StoreRow(R.string.settings_thumbs, bytes(stored.thumbs), body, clear, onClearThumbs, Modifier.testTag("storage-thumbs"))
                }
                if (stored.originals > 0) {
                    StoreRow(R.string.settings_originals, bytes(stored.originals), stringResource(R.string.settings_originals_clear), clear, onClearOriginals, Modifier.testTag("storage-originals"))
                }
                if (stored.copies.count > 0) {
                    StoreRow(
                        title = R.string.reveal_copies_title,
                        value = pluralStringResource(R.plurals.reveal_copies_count, stored.copies.count, formatNumber(stored.copies.count, l), bytes(stored.copies.bytes)),
                        body = stringResource(R.string.reveal_copies_confirm_body),
                        action = stringResource(R.string.reveal_copies_delete),
                        onAction = onDeleteCopies,
                        modifier = Modifier.testTag("storage-reveal-copies"),
                        destructive = true,
                    )
                }
                if (stored.links > 0) {
                    StoreRow(
                        title = R.string.t_reveal_links_title,
                        value = pluralStringResource(R.plurals.settings_links_count, stored.links, formatNumber(stored.links, l)),
                        body = stringResource(R.string.t_reveal_links_confirm_body),
                        action = stringResource(R.string.t_reveal_links_revoke),
                        onAction = onRevokeLinks,
                        modifier = Modifier.testTag("storage-reveal-links"),
                        destructive = true,
                    )
                }
            }
        }
        if (stored != null && keep != null) HfpsGroup(title = stringResource(R.string.settings_storage_keep), content = keep)
    }
}

/** A store and what it takes; its sheet says what clearing it means and clears it. */
@Composable
private fun StoreRow(title: Int, value: String, body: String, action: String, onAction: suspend () -> Unit, modifier: Modifier = Modifier, destructive: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    HfpsListRow(title = stringResource(title), value = value, mark = RowMark.Screen, onClick = { open = true }, modifier = modifier)
    if (open) {
        ConfirmDialog(title = stringResource(title), body = body, confirmLabel = action, destructive = destructive, onDismiss = { open = false }, onConfirm = onAction)
    }
}

/** Whether thumbnails of the whole library are kept, and when they are fetched. */
private enum class KeepThumbs(val label: Int) {
    Wifi(R.string.settings_thumbs_wifi),
    Charging(R.string.settings_thumbs_charging),
    Off(R.string.settings_thumbs_off),
}

/** What the photo server's caches may keep on this phone: offline thumbnails, the limits of previews and originals. */
@Composable
internal fun KeepRows(container: AppContainer) {
    val repo = container.gallery
    val store = container.settingsStore
    val scope = rememberCoroutineScope()
    val thumbsOn by store.observeString(GalleryRepository.KEY_OFFLINE_THUMBS).collectAsState(initial = null)
    val charging by store.observeString(GalleryRepository.KEY_THUMBS_CHARGING).collectAsState(initial = null)
    val limitMb by store.observeString(CACHE_LIMIT_KEY).collectAsState(initial = null)
    val originalsMb by store.observeString(GalleryRepository.KEY_ORIGINALS_MB).collectAsState(initial = null)
    val limit = limitMb?.toLongOrNull() ?: 1024L
    val budget = originalsMb?.toLongOrNull() ?: 2048L
    LaunchedEffect(limit) { repo.previews.maxBytes = limit shl 20 }
    LaunchedEffect(budget) { repo.originals.maxBytes = budget shl 20 }
    ChoiceRow(
        title = stringResource(R.string.settings_thumbs),
        options = KeepThumbs.entries,
        selected = when {
            thumbsOn == "off" -> KeepThumbs.Off
            charging == "on" -> KeepThumbs.Charging
            else -> KeepThumbs.Wifi
        },
        label = { stringResource(it.label) },
        hint = stringResource(R.string.settings_thumbs_hint),
        onSelect = { choice ->
            scope.launch {
                store.putString(GalleryRepository.KEY_OFFLINE_THUMBS, if (choice == KeepThumbs.Off) "off" else "on")
                if (choice != KeepThumbs.Off) store.putString(GalleryRepository.KEY_THUMBS_CHARGING, if (choice == KeepThumbs.Charging) "on" else "off")
                repo.scheduleOfflineThumbs()
            }
        },
        modifier = Modifier.testTag("storage-keep-thumbs"),
    )
    ChoiceRow(
        title = stringResource(R.string.settings_previews),
        options = CACHE_CHOICES,
        selected = limit,
        label = { mb -> stringResource(R.string.settings_up_to, bytes(mb shl 20)) },
        hint = stringResource(R.string.settings_previews_limit),
        onSelect = { mb -> scope.launch { store.putString(CACHE_LIMIT_KEY, mb.toString()) } },
        modifier = Modifier.testTag("storage-keep-previews"),
    )
    ChoiceRow(
        title = stringResource(R.string.settings_originals),
        options = ORIGINAL_CHOICES,
        selected = budget,
        label = { mb -> stringResource(R.string.settings_up_to, bytes(mb shl 20)) },
        hint = stringResource(R.string.settings_originals_limit),
        onSelect = { mb -> scope.launch { store.putString(GalleryRepository.KEY_ORIGINALS_MB, mb.toString()) } },
        modifier = Modifier.testTag("storage-keep-originals"),
    )
}
