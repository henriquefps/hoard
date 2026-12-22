package dev.hfps.hoard.app.ui.server

import android.content.ClipboardManager
import android.content.Context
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
import dev.hfps.hoard.server.PairingCode
import dev.hfps.hoard.server.api.Candidate
import dev.hfps.hoard.server.api.DeviceView
import dev.hfps.hoard.server.sync.GallerySyncWorker
import dev.hfps.hoard.server.sync.PairingException
import dev.hfps.hoard.server.sync.SyncEngine
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.settings.SettingsWarning
import dev.hfps.hoard.designsystem.components.HfpsBottomSheet
import dev.hfps.hoard.server.db.ServerAccountEntity
import dev.hfps.hoard.smb.DestinationFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsIconButton
import dev.hfps.hoard.designsystem.components.RowMark
import dev.hfps.hoard.designsystem.components.RowTone
import dev.hfps.hoard.designsystem.components.HfpsGroupedScaffold
import dev.hfps.hoard.designsystem.components.HfpsIntro
import dev.hfps.hoard.designsystem.components.HfpsFootnote
import dev.hfps.hoard.designsystem.components.RowPadding


/** Settings key of the preview cache limit, in MiB (ADR 0021). */
const val CACHE_LIMIT_KEY = "galleryCacheMb"

/**
 * Settings › Photo server (ADR 0021): pair; once paired, the server (its details in a sheet), the last sync, its address,
 * "Compress videos" (ADR 0025, with the feature), mapped folders (ADR 0022) and unpair.
 */
@Composable
fun ServerSettingsSection(container: AppContainer, onPair: () -> Unit, onCompress: () -> Unit, onMappedFolders: () -> Unit) {
    val repo = container.gallery
    val account by repo.account.collectAsState(initial = null)
    val status by repo.sync.status.collectAsState()
    val mappings by container.serverLinks.paths.observe().collectAsState(initial = emptyList())
    val compress by container.compress.settingsVisible.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf(false) }
    var unpair by remember { mutableStateOf(false) }
    var changeAddress by remember { mutableStateOf(false) }

    val a = account
    if (a == null) {
        HfpsIntro(stringResource(R.string.server_section_hint), Modifier.padding(top = 16.dp))
        HfpsGroup {
            HfpsListRow(
                title = stringResource(R.string.server_pair),
                icon = PhosphorRegular.QrCode,
                mark = RowMark.Screen,
                onClick = onPair,
                modifier = Modifier.testTag("server-pair"),
            )
        }
        return
    }
    val problem = when (val error = a.lastError) {
        // The pull went on; refused decisions wait for their backoff (ADR 0021 "Sync passes").
        null -> status.pushError?.let { stringResource(R.string.server_status_push_refused, it) }
        SyncEngine.ERROR_OFFLINE -> stringResource(R.string.server_status_error_offline)
        SyncEngine.ERROR_UNAUTHORIZED -> stringResource(R.string.server_status_error_revoked)
        else -> stringResource(R.string.server_status_error_other, error)
    }
    HfpsGroup {
        HfpsListRow(
            title = stringResource(R.string.settings_server_name),
            value = a.serverName ?: "hoard-server",
            mark = RowMark.Screen,
            onClick = { details = true },
            modifier = Modifier.testTag("server-paired"),
        )
        HfpsListRow(
            title = stringResource(R.string.settings_server_synced),
            value = a.lastSyncAt?.let { formatRelativeTime(it, System.currentTimeMillis(), locale()) } ?: stringResource(R.string.server_status_never),
            modifier = Modifier.testTag("server-status"),
        )
        HfpsListRow(
            title = stringResource(R.string.server_sync_now),
            tone = if (status.running) RowTone.Normal else RowTone.Action,
            onClick = if (status.running) null else ({ scope.launch { repo.syncNow() } }),
            modifier = Modifier.testTag("server-sync-now"),
        )
    }
    if (problem != null) SettingsWarning(problem, Modifier.testTag("server-problem"))
    HfpsGroup {
        HfpsListRow(
            title = stringResource(R.string.server_address_change),
            value = a.url.removePrefix("https://"),
            mark = RowMark.Screen,
            onClick = { changeAddress = true },
            modifier = Modifier.testTag("server-address"),
        )
    }
    if (a.url.startsWith("http://")) SettingsWarning(stringResource(R.string.server_plain_http), Modifier.testTag("server-plain-http"))
    HfpsGroup {
        // Compress videos (ADR 0025): only when the server has the feature, or while it reports compression.
        if (compress) {
            HfpsListRow(title = stringResource(R.string.compress_title), mark = RowMark.Screen, onClick = onCompress, modifier = Modifier.testTag("settings-compress"))
        }
        HfpsListRow(
            title = stringResource(R.string.server_mapped_folders),
            value = if (mappings.isEmpty()) stringResource(R.string.settings_none) else formatNumber(mappings.size, locale()),
            mark = RowMark.Screen,
            onClick = onMappedFolders,
            modifier = Modifier.testTag("server-mapped-folders"),
        )
    }
    HfpsGroup(footnote = stringResource(R.string.server_unpair_hint)) {
        HfpsListRow(
            title = stringResource(R.string.server_unpair),
            tone = RowTone.Danger,
            onClick = { unpair = true },
            modifier = Modifier.testTag("server-unpair"),
        )
    }

    if (details) ServerDetails(container, a, onDismiss = { details = false })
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
                withContext(Dispatchers.IO) { repo.previews.clear() }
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

/** The server's version, what it holds, what waits to be sent and the other apps of this phone (ADR 0017). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ServerDetails(container: AppContainer, account: ServerAccountEntity, onDismiss: () -> Unit) {
    val repo = container.gallery
    val items by repo.db.items().observeCount().collectAsState(initial = 0)
    val pending by repo.db.culling().observePendingCount().collectAsState(initial = 0)
    var device by remember { mutableStateOf<DeviceView?>(null) }
    LaunchedEffect(account.serverId) { device = runCatching { repo.sync.deviceView() }.getOrNull() }
    val group = device?.physicalDevice?.devices.orEmpty().filter { it.id != account.deviceId }
    HfpsBottomSheet(onDismissRequest = onDismiss, title = account.serverName ?: "hoard-server") {
        HfpsGroup {
            HfpsListRow(title = stringResource(R.string.settings_version), value = account.serverVersion ?: "?")
            HfpsListRow(title = stringResource(R.string.settings_server_items), value = formatNumber(items, locale()))
            if (pending > 0) HfpsListRow(title = stringResource(R.string.settings_server_pending), value = formatNumber(pending, locale()))
            HfpsListRow(
                title = stringResource(R.string.server_this_phone),
                value = if (group.isEmpty()) stringResource(R.string.settings_server_alone) else stringResource(R.string.settings_server_with, group.joinToString { it.app ?: it.name ?: "?" }),
            )
        }
    }
}

/**
 * Settings › Backup and phone folders › Phone folders (ADR 0021): the folders the Gallery shows besides the usual ones,
 * each removable, and "Add a folder"; then the folders Android gave Hoard to save to, when there are any.
 */
@Composable
fun PhoneFoldersSection(container: AppContainer) {
    val repo = container.gallery
    val folders by repo.db.device().observeFolders().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var addFolder by remember { mutableStateOf(false) }
    var trees by remember { mutableStateOf(emptyList<DestinationFolder>()) }
    suspend fun loadTrees() {
        trees = withContext(Dispatchers.IO) { runCatching { container.destinations.list() }.getOrDefault(emptyList()) }
    }
    LaunchedEffect(Unit) { loadTrees() }
    HfpsGroup(
        title = if (trees.isEmpty()) null else stringResource(R.string.settings_folders_gallery),
        footnote = stringResource(R.string.server_device_folders_subtitle),
    ) {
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
    if (trees.isNotEmpty()) {
        val res = androidx.compose.ui.platform.LocalResources.current
        val toaster = LocalToaster.current
        HfpsGroup(title = stringResource(R.string.t_settings_destinations), footnote = stringResource(R.string.t_settings_destinations_hint)) {
            trees.forEach { tree ->
                HfpsListRow(title = tree.name, trailing = {
                    GhostButton(stringResource(R.string.t_settings_release), {
                        scope.launch {
                            withContext(Dispatchers.IO) { runCatching { container.destinations.release(tree.uri) } }
                            toaster.show(res.getString(R.string.t_settings_released, tree.name))
                            loadTrees()
                        }
                    })
                })
            }
        }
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
fun MappedFolders(container: AppContainer) {
    val links = container.serverLinks
    val mappings by links.paths.observe().collectAsState(initial = emptyList())
    val machines by container.database.machines().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    if (mappings.isEmpty()) {
        HfpsIntro(stringResource(R.string.server_mapped_folders_none), Modifier.padding(top = 16.dp))
        return
    }
    HfpsGroup(footnote = stringResource(R.string.server_mapped_folders_hint)) {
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
