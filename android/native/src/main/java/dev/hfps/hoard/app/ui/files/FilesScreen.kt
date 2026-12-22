package dev.hfps.hoard.app.ui.files

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.files.splitPath
import dev.hfps.hoard.app.route.RouteState
import dev.hfps.hoard.app.route.RouteStatus
import dev.hfps.hoard.app.ui.common.DragHandle
import dev.hfps.hoard.app.ui.common.DragReorder
import dev.hfps.hoard.app.ui.common.HideNavigationWith
import dev.hfps.hoard.app.ui.common.MenuItem
import dev.hfps.hoard.app.ui.common.RouteLine
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.app.ui.common.moved
import dev.hfps.hoard.app.ui.common.rememberDragReorder
import dev.hfps.hoard.app.ui.common.reorderable
import dev.hfps.hoard.designsystem.components.GhostButton
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsIconButton
import dev.hfps.hoard.designsystem.components.HfpsLazyGroupedScaffold
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.HfpsTile
import dev.hfps.hoard.designsystem.components.HfpsTopBar
import dev.hfps.hoard.designsystem.components.PrimaryButton
import dev.hfps.hoard.designsystem.components.RowPadding
import dev.hfps.hoard.designsystem.components.RowTone
import dev.hfps.hoard.designsystem.icons.PhosphorRegular
import dev.hfps.hoard.designsystem.theme.HfpsTheme
import dev.hfps.hoard.designsystem.theme.HfpsTileColor

/** What the Files tab's rows do (the shell's navigation and the stores); defaults do nothing (previews, tests). */
class FilesActions(
    val openLocation: (locationId: String, share: String?, path: String) -> Unit = { _, _, _ -> },
    val addMachine: () -> Unit = {},
    val editMachine: (String) -> Unit = {},
    val recheck: (String) -> Unit = {},
    val deleteMachine: (MachineItem) -> Unit = {},
    val transfers: () -> Unit = {},
    val storageAccess: () -> Unit = {},
    val renameFavorite: (FavoriteItem) -> Unit = {},
    val removeFavorite: (FavoriteItem) -> Unit = {},
    val moveFavorite: (FavoriteItem, Int) -> Unit = { _, _ -> },
    /** Drag reorder (Hoard 1's handles): the new order of every favourite / machine. */
    val reorderFavorites: (List<String>) -> Unit = {},
    val reorderMachines: (List<String>) -> Unit = {},
    val moveMachine: (MachineItem, Int) -> Unit = { _, _ -> },
    /** A drive Hoard cannot read by path: pick a folder on it (SAF). */
    val grantVolume: (VolumeItem) -> Unit = {},
    val storageSettings: () -> Unit = {},
    /** "Select photos" on a camera or card. */
    val selectPhotos: (VolumeItem) -> Unit = {},
    val resume: (ResumeCull) -> Unit = {},
    val dismissResume: (ResumeCull) -> Unit = {},
)

/** The group being reordered (ADR 0026): its rows have a drag handle and do not open; the rest of the page waits. */
private enum class Reorder { Favorites, Machines }

/**
 * The Files tab (Hoard 1's home, ADR 0005): the culling session to go on with, this phone (internal storage, USB
 * drives, SD cards), the favourites, then the SMB machines with the route each one uses right now.
 */
@Composable
fun FilesScreen(
    state: FilesUiState,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    actions: FilesActions = FilesActions(),
    /** The trash (ADR 0023); no button when null. */
    onOpenTrash: (() -> Unit)? = null,
    /** Uuid of the drive whose photo folders are being read ("Select photos"). */
    readingDrive: String? = null,
) {
    var reordering by rememberSaveable { mutableStateOf<Reorder?>(null) }
    val favoriteDrag = rememberDragReorder(state.favorites.size) { from, to -> actions.reorderFavorites(moved(state.favorites.map { it.id }, from, to)) }
    val machineDrag = rememberDragReorder(state.machines.size) { from, to -> actions.reorderMachines(moved(state.machines.map { it.id }, from, to)) }
    val mode = reordering?.takeIf { (if (it == Reorder.Favorites) state.favorites.size else state.machines.size) > 1 }
    val idle = mode == null
    BackHandler(enabled = !idle) { reordering = null }

    fun Modifier.waitsUnless(group: Reorder?) = if (idle || mode == group) this else alpha(0.4f)

    val list = rememberLazyListState()
    HideNavigationWith(list)
    HfpsLazyGroupedScaffold(
        modifier = modifier,
        state = list,
        listModifier = Modifier.testTag("files-list"),
        topBar = {
            if (!idle) {
                HfpsTopBar(title = stringResource(R.string.t_favorites_reorder)) {
                    GhostButton(stringResource(R.string.t_common_done), { reordering = null })
                }
            } else {
                HfpsTopBar(title = stringResource(R.string.files_title)) {
                    if (state.transfers.active || state.transfers.failedRecently) TransfersButton(state.transfers, actions.transfers)
                    PlaceMenu(stringResource(R.string.t_common_more), enabled = true) { close ->
                        MenuItem(stringResource(R.string.t_nav_transfers), PhosphorRegular.ArrowsDownUp, { close(); actions.transfers() })
                        if (onOpenTrash != null) MenuItem(stringResource(R.string.trash_title), PhosphorRegular.Trash, { close(); onOpenTrash() })
                        MenuItem(stringResource(R.string.action_settings), PhosphorRegular.Gear, { close(); onOpenSettings() })
                    }
                }
            }
        },
    ) {
        // One item: "Continue selecting" arrives after the first frame and must push the list down, not land above it.
        item(key = "phone") {
            Column {
                state.resume?.let { HfpsGroup(Modifier.waitsUnless(null)) { ResumeRow(it, idle, actions) } }
                HfpsGroup(Modifier.waitsUnless(null), title = stringResource(R.string.files_on_this_phone)) {
                    if (!state.storageGranted) AccessCard(actions.storageAccess, idle)
                    state.phone?.let { VolumeRow(it, actions, idle) }
                    state.removable.forEach { volume -> key(volume.uuid) { VolumeRow(volume, actions, idle, reading = volume.uuid == readingDrive) } }
                }
            }
        }
        if (state.favorites.isNotEmpty()) {
            item(key = "favorites") {
                HfpsGroup(Modifier.waitsUnless(Reorder.Favorites), title = stringResource(R.string.files_favorites)) {
                    state.favorites.forEachIndexed { index, favorite ->
                        key(favorite.id) {
                            FavoriteRow(
                                favorite, state.routes[favorite.machineId], index, state.favorites.size, actions, idle,
                                drag = favoriteDrag.takeIf { mode == Reorder.Favorites },
                                onReorder = { reordering = Reorder.Favorites },
                            )
                        }
                    }
                }
            }
        }
        item(key = "machines") {
            HfpsGroup(Modifier.waitsUnless(Reorder.Machines), title = stringResource(R.string.files_machines)) {
                if (state.machines.isEmpty() && !state.loading) {
                    Onboarding(actions.addMachine)
                } else {
                    state.machines.forEachIndexed { index, machine ->
                        key(machine.id) {
                            MachineRow(
                                machine, state.routes[machine.id] ?: RouteState.IDLE, index, state.machines.size, actions, idle,
                                drag = machineDrag.takeIf { mode == Reorder.Machines },
                                onReorder = { reordering = Reorder.Machines },
                            )
                        }
                    }
                    HfpsListRow(
                        title = stringResource(R.string.t_machines_add),
                        icon = PhosphorRegular.Plus,
                        iconTint = HfpsTheme.colors.primary,
                        leadingWidth = TileSize,
                        tone = RowTone.Action,
                        onClick = actions.addMachine.takeIf { idle },
                    )
                }
            }
        }
    }
}

private val TileSize = 40.dp

/** A place of the hub: its tile, name, [lines] under it and its ⋯ ([menu]) or, while reordering, its drag handle. */
@Composable
private fun PlaceRow(
    icon: ImageVector,
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    color: Color = HfpsTheme.colors.primary,
    trailing: @Composable RowScope.() -> Unit,
    lines: @Composable ColumnScope.() -> Unit,
) {
    HfpsListRow(
        title = title,
        modifier = modifier,
        leading = { HfpsTile(icon, color = color, size = TileSize) },
        leadingWidth = TileSize,
        onClick = onClick,
        trailing = trailing,
        supporting = lines,
    )
}

/** The muted line under a place's name. */
@Composable
private fun PlaceLine(text: String) {
    Text(text, style = HfpsTheme.typography.ui, color = HfpsTheme.colors.mutedForeground, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** ⋯ with its menu; [items] get the function that closes it. */
@Composable
private fun PlaceMenu(label: String, enabled: Boolean, items: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        HfpsIconButton(PhosphorRegular.DotsThreeVertical, label, { open = true }, enabled = enabled)
        DropdownMenu(open, { open = false }, containerColor = HfpsTheme.colors.card) { items { open = false } }
    }
}

/** The dragged row's surface, over the ones it passes. */
@Composable
private fun Modifier.dragged(drag: DragReorder?, index: Int): Modifier =
    if (drag == null) this else reorderable(drag, index).background(HfpsTheme.colors.card)

@Composable
private fun ResumeRow(resume: ResumeCull, enabled: Boolean, actions: FilesActions) {
    val folder = splitPath(resume.path).lastOrNull() ?: resume.share.ifEmpty { stringResource(R.string.files_root) }
    PlaceRow(
        icon = PhosphorRegular.Aperture,
        title = stringResource(R.string.files_resume),
        onClick = { actions.resume(resume) }.takeIf { enabled },
        trailing = { HfpsIconButton(PhosphorRegular.X, stringResource(R.string.files_resume_dismiss), { actions.dismissResume(resume) }, enabled = enabled) },
    ) {
        PlaceLine(stringResource(R.string.files_resume_progress, folder, formatNumber(resume.marked, locale()), formatNumber(resume.total, locale())))
    }
}

@Composable
private fun AccessCard(onAllow: () -> Unit, enabled: Boolean) {
    Column(Modifier.fillMaxWidth().padding(RowPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.t_locations_access_card_title), style = HfpsTheme.typography.body.copy(fontWeight = FontWeight.Medium), color = HfpsTheme.colors.cardForeground)
        Text(stringResource(R.string.t_locations_access_card_body), style = HfpsTheme.typography.ui, color = HfpsTheme.colors.mutedForeground)
        PrimaryButton(stringResource(R.string.t_locations_access_card_action), onAllow, icon = PhosphorRegular.LockSimple, enabled = enabled)
    }
}

@Composable
private fun VolumeRow(volume: VolumeItem, actions: FilesActions, enabled: Boolean, reading: Boolean = false) {
    val needsGrant = volume.readable && volume.uuid != null && volume.access == "none"
    val label = if (volume.uuid == null) stringResource(R.string.t_locations_internal) else volume.label
    PlaceRow(
        icon = when {
            volume.uuid == null -> PhosphorRegular.DeviceMobile
            volume.kind == "usb" -> PhosphorRegular.Usb
            else -> PhosphorRegular.HardDrive
        },
        title = label,
        onClick = when {
            !enabled || !volume.readable -> null
            needsGrant -> ({ actions.grantVolume(volume) })
            else -> ({ actions.openLocation(volume.locationId, null, "") })
        },
        trailing = {
            PlaceMenu(stringResource(R.string.t_locations_actions_for, label), enabled) { close ->
                if (needsGrant) MenuItem(stringResource(R.string.t_locations_permission_picker), PhosphorRegular.FolderSimple, { close(); actions.grantVolume(volume) })
                MenuItem(
                    stringResource(if (volume.uuid != null) R.string.t_locations_eject_in_settings else R.string.t_locations_storage_settings),
                    if (volume.uuid != null) PhosphorRegular.Eject else PhosphorRegular.Gear,
                    { close(); actions.storageSettings() },
                )
            }
        },
    ) {
        PlaceLine(if (needsGrant) stringResource(R.string.t_locations_permission_picker) else volumeSubtitle(volume))
        val total = volume.totalBytes
        val free = volume.freeBytes
        if (volume.readable && total != null && free != null && total > 0) {
            val used = ((total - free).toFloat() / total).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { used },
                modifier = Modifier.padding(top = 4.dp).fillMaxWidth().height(4.dp).clip(CircleShape),
                color = when {
                    used > 0.95f -> HfpsTheme.colors.destructive
                    used > 0.85f -> HfpsTheme.colors.warning
                    else -> HfpsTheme.colors.primary
                },
                trackColor = HfpsTheme.colors.muted,
                drawStopIndicator = {},
            )
        }
        if (volume.camera) {
            PrimaryButton(
                stringResource(R.string.files_select_photos),
                { actions.selectPhotos(volume) },
                Modifier.padding(top = 8.dp).testTag("select-photos"),
                enabled = enabled && !reading,
                icon = PhosphorRegular.Aperture,
            )
        }
    }
}

/** ⋯ › Reorder, Move up, Move down: a group with more than one row. */
@Composable
private fun OrderItems(index: Int, count: Int, close: () -> Unit, onReorder: () -> Unit, onMove: (Int) -> Unit) {
    if (count < 2) return
    MenuItem(stringResource(R.string.t_favorites_reorder), PhosphorRegular.DotsSixVertical, { close(); onReorder() })
    MenuItem(stringResource(R.string.t_common_move_up_short), PhosphorRegular.ArrowUp, { close(); onMove(-1) }, enabled = index > 0)
    MenuItem(stringResource(R.string.t_common_move_down_short), PhosphorRegular.ArrowDown, { close(); onMove(1) }, enabled = index < count - 1)
}

@Composable
private fun FavoriteRow(favorite: FavoriteItem, route: RouteState?, index: Int, count: Int, actions: FilesActions, enabled: Boolean, drag: DragReorder?, onReorder: () -> Unit) {
    val connected = favorite.place !is Place.Drive || favorite.place.label != null
    PlaceRow(
        icon = PhosphorRegular.FolderSimpleStar,
        title = favorite.label,
        onClick = { actions.openLocation(favorite.locationId, favorite.share.ifEmpty { null }, favorite.path) }.takeIf { enabled },
        modifier = Modifier.dragged(drag, index),
        color = HfpsTileColor.of(favorite.color),
        trailing = {
            if (drag != null) {
                DragHandle(drag, index, stringResource(R.string.files_reorder_item, favorite.label))
            } else {
                PlaceMenu(stringResource(R.string.t_favorites_actions_for, favorite.label), enabled) { close ->
                    MenuItem(stringResource(R.string.t_favorites_rename), PhosphorRegular.PencilSimple, { close(); actions.renameFavorite(favorite) })
                    OrderItems(index, count, close, onReorder) { actions.moveFavorite(favorite, it) }
                    HorizontalDivider(color = HfpsTheme.colors.hairline)
                    MenuItem(stringResource(R.string.t_favorites_remove), PhosphorRegular.Trash, { close(); actions.removeFavorite(favorite) }, destructive = true)
                }
            }
        },
    ) {
        PlaceLine(favoriteSubtitle(favorite))
        when {
            route != null -> RouteLine(route, hideHost = true)
            !connected -> PlaceLine(stringResource(R.string.t_locations_not_connected))
        }
    }
}

@Composable
private fun MachineRow(machine: MachineItem, route: RouteState, index: Int, count: Int, actions: FilesActions, enabled: Boolean, drag: DragReorder?, onReorder: () -> Unit) {
    PlaceRow(
        icon = machineIcon(machine.icon),
        title = machine.name,
        onClick = { actions.openLocation(machine.id, null, "") }.takeIf { enabled },
        modifier = Modifier.dragged(drag, index),
        color = HfpsTileColor.of(machine.color),
        trailing = {
            if (drag != null) {
                DragHandle(drag, index, stringResource(R.string.files_reorder_item, machine.name))
            } else {
                PlaceMenu(stringResource(R.string.t_machines_actions_for, machine.name), enabled) { close ->
                    MenuItem(stringResource(R.string.t_common_edit), PhosphorRegular.PencilSimple, { close(); actions.editMachine(machine.id) })
                    MenuItem(stringResource(R.string.t_route_recheck), PhosphorRegular.ArrowsClockwise, { close(); actions.recheck(machine.id) })
                    OrderItems(index, count, close, onReorder) { actions.moveMachine(machine, it) }
                    HorizontalDivider(color = HfpsTheme.colors.hairline)
                    MenuItem(stringResource(R.string.t_common_delete), PhosphorRegular.Trash, { close(); actions.deleteMachine(machine) }, destructive = true)
                }
            }
        },
    ) {
        if (route.status == RouteStatus.Idle) PlaceLine(machineSubtitle(machine.hosts)) else RouteLine(route)
    }
}

/** No machine yet: what one is, and the button. */
@Composable
private fun Onboarding(onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(RowPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.t_onboarding_body), style = HfpsTheme.typography.body, color = HfpsTheme.colors.cardForeground)
        PrimaryButton(stringResource(R.string.t_onboarding_cta), onAdd, icon = PhosphorRegular.Plus)
    }
}

/** The Phosphor icon a machine was given in Hoard 1 (`machines.icon`, src/components/MachineIcon.tsx). */
fun machineIcon(id: String?): ImageVector = when (id) {
    "desktop-tower" -> PhosphorRegular.DesktopTower
    "desktop" -> PhosphorRegular.Desktop
    "laptop" -> PhosphorRegular.Laptop
    "cloud" -> PhosphorRegular.Cloud
    "house" -> PhosphorRegular.House
    "monitor-play" -> PhosphorRegular.MonitorPlay
    "cpu" -> PhosphorRegular.Cpu
    else -> PhosphorRegular.HardDrives
}

/** Machine icon ids Hoard 1 offers, in its order. */
val MACHINE_ICONS = listOf("desktop-tower", "desktop", "laptop", "hard-drives", "cloud", "house", "monitor-play", "cpu")

@Composable
private fun machineSubtitle(hosts: List<String>): String = when (hosts.size) {
    0 -> stringResource(R.string.files_machine_no_address)
    1 -> hosts.first()
    else -> pluralStringResource(R.plurals.files_machine_more_addresses, hosts.size - 1, hosts.first(), hosts.size - 1)
}

@Composable
private fun volumeSubtitle(volume: VolumeItem): String {
    val context = LocalContext.current
    val kind = when (volume.kind) {
        "internal" -> null
        "usb" -> stringResource(R.string.files_volume_usb)
        "sd" -> stringResource(R.string.files_volume_sd)
        else -> stringResource(R.string.files_volume_other)
    }
    val detail = when {
        volume.state != "mounted" && volume.state != "mountedReadOnly" -> stringResource(R.string.files_volume_unavailable)
        // Nothing can be written to it: its free space says nothing.
        volume.state == "mountedReadOnly" -> stringResource(R.string.files_volume_read_only)
        volume.freeBytes != null -> stringResource(R.string.files_volume_free, Formatter.formatShortFileSize(context, volume.freeBytes))
        else -> null
    }
    // "USB drive" is often the volume's own label already: say it once.
    return listOfNotNull(kind?.takeUnless { it.equals(volume.label, ignoreCase = true) }, detail).joinToString(" · ")
}

@Composable
private fun favoriteSubtitle(favorite: FavoriteItem): String {
    val place = when (val p = favorite.place) {
        is Place.Machine -> p.name
        Place.Phone -> stringResource(R.string.files_this_phone)
        is Place.Drive -> p.label ?: stringResource(R.string.files_volume_unknown, p.uuid)
    }
    // As Hoard 1 says it: the machine, its share, then the folder ("NAS · photos · 2026/Lisboa").
    val where = listOf(favorite.share, favorite.path).filter { it.isNotEmpty() }
    return listOf(place).plus(where.ifEmpty { listOf(stringResource(R.string.files_root)) }).joinToString(" · ")
}

/**
 * The Transfers button with Hoard 1's progress ring while jobs run (overall bytes), the count when more than one, and
 * a red dot after a recent failure (TransfersIndicator.tsx). Shown only then; ⋯ › Transfers is always there.
 */
@Composable
fun TransfersButton(indicator: dev.hfps.hoard.app.transfers.TransfersIndicator, onClick: () -> Unit) {
    val label = when {
        indicator.active -> androidx.compose.ui.res.pluralStringResource(R.plurals.t_transfers_indicator, indicator.count, indicator.count.toString(), kotlin.math.floor(indicator.percent).toInt().toString())
        else -> stringResource(R.string.t_transfers_indicator_failed)
    }
    val track = HfpsTheme.colors.muted
    val ring = HfpsTheme.colors.primary
    val sweep by androidx.compose.animation.core.animateFloatAsState((indicator.percent / 100.0).toFloat().coerceIn(0f, 1f), label = "transfers")
    Box(contentAlignment = Alignment.Center, modifier = Modifier.testTag("transfers-indicator")) {
        if (indicator.active) {
            androidx.compose.foundation.Canvas(Modifier.size(36.dp)) {
                val stroke = 2.5.dp.toPx()
                val inset = stroke / 2
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                drawArc(ring, -90f, 360f * sweep, false, topLeft, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
        }
        HfpsIconButton(
            PhosphorRegular.ArrowsDownUp,
            label,
            onClick,
            active = indicator.active,
            tint = if (indicator.failedRecently && !indicator.active) HfpsTheme.colors.destructive else if (indicator.active) HfpsTheme.colors.primary else HfpsTheme.colors.foreground,
        )
        if (indicator.count > 1) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).size(16.dp).clip(CircleShape).background(HfpsTheme.colors.primary),
                contentAlignment = Alignment.Center,
            ) { Text(indicator.count.toString(), style = HfpsTheme.typography.eyebrow, color = HfpsTheme.colors.primaryForeground) }
        } else if (indicator.failedRecently && !indicator.active) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(8.dp).clip(CircleShape).background(HfpsTheme.colors.destructive))
        }
    }
}
