package dev.hfps.hoard.app.ui.server

import android.content.ClipboardManager
import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.app.AppContainer
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.ui.common.ConfirmDialog
import dev.hfps.hoard.app.ui.common.HoardDialog
import dev.hfps.hoard.app.ui.common.LocalToaster
import dev.hfps.hoard.app.ui.common.fieldColors
import dev.hfps.hoard.app.ui.common.formatRelativeTime
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.designsystem.components.GhostButton
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.HfpsScaffold
import dev.hfps.hoard.designsystem.components.HfpsTopBar
import dev.hfps.hoard.designsystem.components.PrimaryButton
import dev.hfps.hoard.designsystem.components.SecondaryButton
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.server.PairingCode
import dev.hfps.hoard.server.api.Candidate
import dev.hfps.hoard.server.api.DeviceView
import dev.hfps.hoard.server.sync.GallerySyncWorker
import dev.hfps.hoard.server.sync.PairingException
import dev.hfps.hoard.server.sync.SyncEngine
import kotlinx.coroutines.launch
import dev.hfps.hoard.app.ui.settings.ChoiceGroup
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsIconButton
import dev.hfps.hoard.designsystem.components.HfpsSwitchRow
import dev.hfps.hoard.designsystem.components.RowMark
import dev.hfps.hoard.designsystem.components.RowTone
import dev.hfps.hoard.designsystem.components.HfpsGroupedScaffold
import dev.hfps.hoard.designsystem.components.HfpsIntro
import dev.hfps.hoard.designsystem.components.HfpsFootnote
import dev.hfps.hoard.designsystem.components.RowPadding


/** Settings key of the preview cache limit, in MiB (ADR 0021). */
const val CACHE_LIMIT_KEY = "galleryCacheMb"
private val CACHE_CHOICES = listOf(256L, 1024L, 4096L)
private val ORIGINAL_CHOICES = listOf(512L, 2048L, 8192L)

/**
 * Settings › Photo server (ADR 0021): pair; once paired, sync now, the server (its address), status, this phone
 * (ADR 0017), "Compress videos" (ADR 0025, with the feature), mapped folders (ADR 0022) and unpair.
 */
@Composable
fun ServerSettingsSection(container: AppContainer, onPair: () -> Unit, onCompress: () -> Unit = {}) {
    val repo = container.gallery
    val account by repo.account.collectAsState(initial = null)
    val status by repo.sync.status.collectAsState()
    val items by repo.db.items().observeCount().collectAsState(initial = 0)
    val pending by repo.db.culling().observePendingCount().collectAsState(initial = 0)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var unpair by remember { mutableStateOf(false) }
    var changeAddress by remember { mutableStateOf(false) }
    var device by remember { mutableStateOf<DeviceView?>(null) }
    LaunchedEffect(account?.serverId) {
        if (account != null) device = runCatching { repo.sync.deviceView() }.getOrNull()
    }

    val a = account
    if (a == null) {
        HfpsGroup {
            HfpsListRow(
                title = stringResource(R.string.server_pair),
                subtitle = stringResource(R.string.server_pair_subtitle),
                icon = PhosphorRegular.QrCode,
                mark = RowMark.Screen,
                onClick = onPair,
                modifier = Modifier.testTag("server-pair"),
            )
        }
        return
    }
    val plain = a.url.startsWith("http://")
    val now = System.currentTimeMillis()
    val lines = listOfNotNull(
        a.lastSyncAt?.let { stringResource(R.string.server_status_synced, formatRelativeTime(it, now, locale())) } ?: stringResource(R.string.server_status_never),
        stringResource(R.string.server_status_items, items),
        if (pending > 0) stringResource(R.string.server_status_pending, pending) else null,
        when (a.lastError) {
            null -> null
            SyncEngine.ERROR_OFFLINE -> stringResource(R.string.server_status_error_offline)
            SyncEngine.ERROR_UNAUTHORIZED -> stringResource(R.string.server_status_error_revoked)
            else -> stringResource(R.string.server_status_error_other, a.lastError!!)
        },
        // The pull went on; refused decisions wait for their backoff (ADR 0021 "Sync passes").
        status.pushError?.let { stringResource(R.string.server_status_push_refused, it) },
    )
    val group = device?.physicalDevice?.devices.orEmpty().filter { it.id != a.deviceId }
    HfpsGroup {
        HfpsListRow(
            title = stringResource(R.string.server_paired, a.serverName ?: "hoard-server"),
            subtitle = stringResource(R.string.server_paired_subtitle, a.serverVersion ?: "?", a.url) +
                if (plain) "\n" + stringResource(R.string.server_plain_http) else "",
            icon = if (plain) PhosphorRegular.Warning else null,
            iconTint = HfpsTheme.colors.destructive,
            modifier = Modifier.testTag("server-paired"),
            trailing = { GhostButton(stringResource(R.string.server_address_change), { changeAddress = true }, modifier = Modifier.testTag("server-address")) },
        )
        HfpsListRow(
            title = stringResource(R.string.server_status),
            subtitle = lines.joinToString("\n"),
            icon = if (a.lastError != null) PhosphorRegular.WarningCircle else null,
            iconTint = HfpsTheme.colors.warning,
            modifier = Modifier.testTag("server-status"),
        )
        HfpsListRow(
            title = stringResource(R.string.server_sync_now),
            icon = PhosphorRegular.ArrowsClockwise,
            tone = if (status.running) RowTone.Normal else RowTone.Action,
            onClick = if (status.running) null else ({ scope.launch { repo.syncNow() } }),
            modifier = Modifier.testTag("server-sync-now"),
        )
        HfpsListRow(
            title = stringResource(R.string.server_this_phone),
            subtitle = if (group.isEmpty()) stringResource(R.string.server_this_phone_alone) else stringResource(R.string.server_this_phone_group, group.joinToString { it.app ?: it.name ?: "?" }),
        )
        // Compress videos (ADR 0025): only when the server has the feature.
        dev.hfps.hoard.app.ui.compress.CompressSettingsRow(container, onCompress)
    }
    MappedFolders(container)
    HfpsGroup(title = stringResource(R.string.server_pairing), footnote = stringResource(R.string.server_unpair_hint)) {
        HfpsListRow(
            title = stringResource(R.string.server_unpair),
            icon = PhosphorRegular.LinkBreak,
            tone = RowTone.Danger,
            onClick = { unpair = true },
            modifier = Modifier.testTag("server-unpair"),
        )
    }

    if (unpair) {
        ConfirmDialog(
            title = stringResource(R.string.server_unpair_title, a.serverName ?: "hoard-server"),
            body = stringResource(R.string.server_unpair_body),
            confirmLabel = stringResource(R.string.server_unpair),
            destructive = true,
            onDismiss = { unpair = false },
            onConfirm = {
                repo.sync.unpair()
                GallerySyncWorker.cancel(context)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.previews.clear() }
                repo.thumbs.clear()
                unpair = false
            },
        )
    }
    if (changeAddress) {
        var url by remember { mutableStateOf(a.url) }
        var failed by remember { mutableStateOf(false) }
        HoardDialog(
            title = stringResource(R.string.server_address_change),
            subtitle = stringResource(R.string.server_address_hint),
            onDismiss = { changeAddress = false },
            confirm = {
                PrimaryButton(stringResource(R.string.server_address_save), {
                    scope.launch {
                        if (repo.sync.changeAddress(url.trim())) changeAddress = false else failed = true
                    }
                })
            },
            dismiss = { SecondaryButton(stringResource(android.R.string.cancel), { changeAddress = false }) },
        ) {
            OutlinedTextField(url, { url = it; failed = false }, singleLine = true, isError = failed,
                supportingText = if (failed) ({ Text(stringResource(R.string.server_address_failed)) }) else null,
                colors = fieldColors(), modifier = Modifier.fillMaxWidth().testTag("server-address-field"))
        }
    }
}

/**
 * Settings › Cache and storage › the photo server's caches on this phone (ADR 0021), shown while paired: previews
 * (and their limit), offline thumbnails, kept originals (and their budget).
 */
@Composable
fun GalleryCacheSection(container: AppContainer) {
    val repo = container.gallery
    val account by repo.account.collectAsState(initial = null)
    if (account == null) return
    val context = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    var cacheBytes by remember { mutableLongStateOf(0L) }
    val limitMb by container.settingsStore.observeString(CACHE_LIMIT_KEY).collectAsState(initial = null)
    val limit = (limitMb?.toLongOrNull() ?: 1024L) shl 20
    LaunchedEffect(account?.serverId) {
        cacheBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.previews.bytes() }
    }
    LaunchedEffect(limit) { repo.previews.maxBytes = limit }

    HfpsGroup(title = stringResource(R.string.server_cache)) {
        HfpsListRow(
            title = stringResource(R.string.server_cache_used),
            value = stringResource(R.string.server_cache_subtitle, Formatter.formatShortFileSize(context, cacheBytes), Formatter.formatShortFileSize(context, limit)),
            modifier = Modifier.testTag("server-cache"),
        )
        HfpsListRow(
            title = stringResource(R.string.server_cache_clear),
            icon = PhosphorRegular.Broom,
            tone = RowTone.Action,
            onClick = {
                scope.launch {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.previews.clear() }
                    repo.thumbs.clear()
                    cacheBytes = 0
                    toaster.show(res.getString(R.string.server_cache_cleared))
                }
            },
        )
    }
    ChoiceGroup(
        title = stringResource(R.string.server_cache_limit),
        options = CACHE_CHOICES,
        selected = limit shr 20,
        label = { mb -> Formatter.formatShortFileSize(context, mb shl 20) },
        onSelect = { mb -> scope.launch { container.settingsStore.putString(CACHE_LIMIT_KEY, mb.toString()) } },
        modifier = Modifier.testTag("server-cache-limit"),
    )
    OfflineStorage(container)
}

/**
 * Settings › Backup and phone folders › Phone folders (ADR 0021): the folders the Gallery shows besides the usual
 * ones, each removable, and "Add a folder".
 */
@Composable
fun PhoneFoldersSection(container: AppContainer) {
    val repo = container.gallery
    val folders by repo.db.device().observeFolders().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var addFolder by remember { mutableStateOf(false) }
    HfpsGroup(title = stringResource(R.string.server_device_folders), footnote = stringResource(R.string.server_device_folders_subtitle)) {
        folders.forEach { f ->
            HfpsListRow(
                title = f.path,
                trailing = {
                    HfpsIconButton(
                        PhosphorRegular.X,
                        contentDescription = stringResource(R.string.server_device_folder_remove, f.path),
                        onClick = { scope.launch { repo.deviceIndex.removeFolder(f.path) } },
                    )
                },
            )
        }
        HfpsListRow(
            title = stringResource(R.string.server_device_folder_add),
            icon = PhosphorRegular.Plus,
            tone = RowTone.Action,
            onClick = { addFolder = true },
            modifier = Modifier.testTag("server-device-folder-add"),
        )
    }
    if (addFolder) {
        var path by remember { mutableStateOf("/storage/emulated/0/") }
        HoardDialog(
            title = stringResource(R.string.server_device_folder_add),
            onDismiss = { addFolder = false },
            confirm = {
                PrimaryButton(stringResource(R.string.server_device_folder_add), {
                    scope.launch { repo.deviceIndex.addFolder(path.trim()) }
                    addFolder = false
                }, enabled = path.trim().length > 1)
            },
            dismiss = { SecondaryButton(stringResource(android.R.string.cancel), { addFolder = false }) },
        ) {
            OutlinedTextField(path, { path = it }, singleLine = true, label = { Text(stringResource(R.string.server_device_folder_add_hint)) }, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun pairErrorText(e: Throwable): Int = when ((e as? PairingException)?.reason) {
    PairingException.Reason.TokenRefused -> R.string.pair_error_refused
    PairingException.Reason.OtherServer -> R.string.pair_error_other
    PairingException.Reason.TooOld -> R.string.pair_error_old
    PairingException.Reason.Insecure -> R.string.pair_error_insecure
    PairingException.Reason.InvalidCode -> R.string.pair_error_code
    else -> R.string.pair_error_unreachable
}

/**
 * Pairing (ADR 0013): the QR code of the server's setup page (Google's code scanner, no camera permission), or its
 * link pasted. Then, when the server proposes it (ADR 0017), the one question "Is this the same phone as Reveal on
 * Pixel 8?".
 */
@Composable
fun PairScreen(container: AppContainer, onBack: () -> Unit) {
    val repo = container.gallery
    val context = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var candidates by remember { mutableStateOf<List<Candidate>>(emptyList()) }

    fun pair(text: String) {
        val code = PairingCode.parse(text)
        if (code == null) {
            error = R.string.pair_error_code
            return
        }
        busy = true
        error = null
        scope.launch {
            try {
                val paired = repo.sync.pair(code)
                GallerySyncWorker.schedule(context)
                toaster.show(res.getString(R.string.pair_done, paired.serverName ?: "hoard-server"))
                launch { repo.syncNow() }
                if (paired.candidates.isEmpty()) onBack() else candidates = paired.candidates
            } catch (e: Throwable) {
                error = pairErrorText(e)
            } finally {
                busy = false
            }
        }
    }

    HfpsGroupedScaffold(
        topBar = { HfpsTopBar(stringResource(R.string.pair_title), onBack = onBack) },
        intro = stringResource(R.string.pair_intro),
    ) {
        if (QrScanner.available(context)) {
            HfpsGroup {
                HfpsListRow(
                    title = stringResource(R.string.pair_scan),
                    icon = PhosphorRegular.QrCode,
                    tone = RowTone.Action,
                    onClick = if (busy) null else ({
                        QrScanner.scan(context, onResult = { text -> link = text; pair(text) }, onFailure = { error = R.string.pair_error_code })
                    }),
                    modifier = Modifier.testTag("pair-scan"),
                )
            }
        }
        HfpsGroup(title = stringResource(R.string.pair_link)) {
            Column(Modifier.padding(start = RowPadding, end = RowPadding, top = 8.dp, bottom = 8.dp)) {
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it; error = null },
                    placeholder = { Text(stringResource(R.string.pair_link_hint)) },
                    singleLine = false,
                    minLines = 2,
                    isError = error != null,
                    supportingText = error?.let { { Text(stringResource(it)) } },
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("pair-link"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                    SecondaryButton(stringResource(R.string.pair_paste), {
                        val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
                        clip?.getItemAt(0)?.coerceToText(context)?.toString()?.let { link = it.trim() }
                    })
                    PrimaryButton(stringResource(if (busy) R.string.pair_working else R.string.pair_action), { pair(link) }, enabled = !busy && link.isNotBlank(), modifier = Modifier.testTag("pair-action"))
                }
            }
        }
    }
    if (candidates.isNotEmpty()) {
        ClaimDialog(candidates, onAnswer = { physicalId ->
            scope.launch {
                runCatching { repo.sync.claim(physicalId, answerOnly = physicalId == null) }
                candidates = emptyList()
                onBack()
            }
        })
    }
}

/** ADR 0017 step 3: one model match → "Same phone" / "Another device"; several → a list and "None of these". */
@Composable
fun ClaimDialog(candidates: List<Candidate>, onAnswer: (String?) -> Unit) {
    val single = candidates.singleOrNull()
    HoardDialog(
        title = stringResource(R.string.claim_title),
        onDismiss = { onAnswer(null) },
        confirm = {
            if (single != null) PrimaryButton(stringResource(R.string.claim_same), { onAnswer(single.physicalDeviceId) }, modifier = Modifier.testTag("claim-same"))
        },
        dismiss = { SecondaryButton(stringResource(if (single != null) R.string.claim_other else R.string.claim_none), { onAnswer(null) }, modifier = Modifier.testTag("claim-other")) },
    ) {
        if (single != null) {
            val app = single.devices.firstOrNull()?.app?.replaceFirstChar { it.uppercase() } ?: "Reveal"
            HfpsIntro(stringResource(R.string.claim_one, app, single.name ?: single.devices.firstOrNull()?.model ?: "?"))
            HfpsFootnote(stringResource(R.string.claim_why))
        } else {
            HfpsIntro(stringResource(R.string.claim_many))
            HfpsGroup(footnote = stringResource(R.string.claim_why)) {
                candidates.forEach { c ->
                    HfpsListRow(
                        title = c.name ?: "?",
                        subtitle = c.devices.joinToString { listOfNotNull(it.app, it.model).joinToString(" · ") },
                        icon = PhosphorRegular.DeviceMobile,
                        onClick = { onAnswer(c.physicalDeviceId) },
                    )
                }
            }
        }
    }
}

/**
 * Settings › Photo server › Mapped folders (ADR 0022): each SMB share folder Hoard learned is one of the server's NAS
 * folders, with "Forget" (it is learned again the next time a folder there opens).
 */
@Composable
private fun MappedFolders(container: AppContainer) {
    val links = container.serverLinks
    val mappings by links.paths.observe().collectAsState(initial = emptyList())
    val machines by container.database.machines().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    HfpsGroup(
        title = stringResource(R.string.server_mapped_folders),
        footnote = if (mappings.isEmpty()) null else stringResource(R.string.server_mapped_folders_hint),
        modifier = Modifier.testTag("server-mapped-folders"),
    ) {
        if (mappings.isEmpty()) HfpsListRow(title = stringResource(R.string.server_mapped_folders_none))
        mappings.forEach { m ->
            val machine = machines.firstOrNull { it.machine.id == m.machineId }?.machine?.name ?: m.machineId
            val smb = listOf(m.share, m.smbPrefix).filter { it.isNotEmpty() }.joinToString("/")
            val nas = listOfNotNull(m.folderName ?: m.folderId.take(8), m.serverPrefix.takeIf { it.isNotEmpty() }).joinToString("/")
            HfpsListRow(
                title = stringResource(R.string.server_mapped_folder, machine, smb),
                subtitle = stringResource(R.string.server_mapped_folder_server, nas),
                modifier = Modifier.testTag("server-mapping"),
                trailing = { GhostButton(stringResource(R.string.server_mapped_folder_forget), { scope.launch { links.paths.forget(m) } }, modifier = Modifier.testTag("server-mapping-forget")) },
            )
        }
    }
}

/** Offline thumbnails (with their Wi-Fi and charging switches) and kept originals (with their budget). */
@Composable
private fun OfflineStorage(container: AppContainer) {
    val repo = container.gallery
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = container.settingsStore
    val thumbsOn by store.observeString(dev.hfps.hoard.app.gallery.GalleryRepository.KEY_OFFLINE_THUMBS).collectAsState(initial = null)
    val charging by store.observeString(dev.hfps.hoard.app.gallery.GalleryRepository.KEY_THUMBS_CHARGING).collectAsState(initial = null)
    val originalsMb by store.observeString(dev.hfps.hoard.app.gallery.GalleryRepository.KEY_ORIGINALS_MB).collectAsState(initial = null)
    val items by repo.db.items().observeCount().collectAsState(initial = 0)
    var thumbs by remember { mutableStateOf(0 to 0L) }
    var originals by remember { mutableLongStateOf(0L) }
    var refresh by remember { mutableStateOf(0) }
    LaunchedEffect(refresh) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            thumbs = repo.offlineThumbs.count() to repo.offlineThumbs.bytes()
            originals = repo.originals.bytes()
        }
    }
    val budget = (originalsMb?.toLongOrNull() ?: 2048L) shl 20
    LaunchedEffect(budget) { repo.originals.maxBytes = budget }
    fun reschedule() = scope.launch { repo.scheduleOfflineThumbs() }

    val g = dev.hfps.hoard.app.gallery.GalleryRepository
    HfpsGroup(
        title = stringResource(R.string.server_offline_thumbs),
        footnote = stringResource(R.string.server_offline_thumbs_subtitle, thumbs.first, items, Formatter.formatShortFileSize(context, thumbs.second)),
        modifier = Modifier.testTag("server-offline-thumbs"),
    ) {
        HfpsSwitchRow(stringResource(R.string.server_offline_thumbs_on), thumbsOn != "off", {
            scope.launch {
                store.putString(g.KEY_OFFLINE_THUMBS, if (thumbsOn != "off") "off" else "on")
                reschedule()
            }
        })
        HfpsSwitchRow(stringResource(R.string.server_offline_thumbs_charging), charging == "on", {
            scope.launch {
                store.putString(g.KEY_THUMBS_CHARGING, if (charging == "on") "off" else "on")
                reschedule()
            }
        })
        HfpsListRow(
            title = stringResource(R.string.server_cache_clear),
            icon = PhosphorRegular.Broom,
            tone = RowTone.Action,
            onClick = {
                scope.launch {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.offlineThumbs.clear() }
                    repo.thumbs.clear()
                    refresh++
                }
            },
        )
    }
    HfpsGroup(
        title = stringResource(R.string.server_originals),
        footnote = stringResource(R.string.server_originals_subtitle, Formatter.formatShortFileSize(context, originals), Formatter.formatShortFileSize(context, budget)),
    ) {
        HfpsListRow(
            title = stringResource(R.string.server_cache_clear),
            icon = PhosphorRegular.Broom,
            tone = RowTone.Action,
            onClick = {
                scope.launch {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.originals.clear() }
                    refresh++
                }
            },
        )
    }
    ChoiceGroup(
        title = stringResource(R.string.server_originals_limit),
        options = ORIGINAL_CHOICES,
        selected = budget shr 20,
        label = { mb -> Formatter.formatShortFileSize(context, mb shl 20) },
        onSelect = { mb -> scope.launch { store.putString(g.KEY_ORIGINALS_MB, mb.toString()) } },
        modifier = Modifier.testTag("server-originals-budget"),
    )
}
