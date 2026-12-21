package dev.hfps.hoard.app.ui.files

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.hfps.hoard.app.AppContainer
import dev.hfps.hoard.app.files.engineMachine
import dev.hfps.hoard.app.files.BrowseLocation
import dev.hfps.hoard.app.files.LocationKind
import dev.hfps.hoard.app.route.RouteState
import dev.hfps.hoard.app.route.RouteStatus
import dev.hfps.hoard.app.transfers.DEVICE_LOCATION_ID
import dev.hfps.hoard.app.transfers.LocationId
import dev.hfps.hoard.app.transfers.VOLUME_PREFIX
import dev.hfps.hoard.data.CullSessionProgress
import dev.hfps.hoard.data.FavoriteEntity
import dev.hfps.hoard.data.MachineWithAddresses
import dev.hfps.hoard.data.legacy.isoOf
import dev.hfps.hoard.smb.HoardSmbException
import dev.hfps.hoard.smb.location.VolumeInfo
import dev.hfps.hoard.smb.location.VolumeMapping
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A saved machine as the Files tab lists it: its addresses in priority order. */
data class MachineItem(val id: String, val name: String, val icon: String?, val hosts: List<String>, val color: String? = null)

/** A storage volume: the phone's own (`kind` internal) or a USB drive / SD card. */
data class VolumeItem(
    val uuid: String?,
    val label: String,
    /** `internal`, `usb`, `sd` or `other` (VolumeMapping.kind). */
    val kind: String,
    /** `mounted`, `mountedReadOnly`, `checking`, … (VolumeMapping.state). */
    val state: String,
    val freeBytes: Long?,
    val totalBytes: Long?,
    /** How Hoard reaches it: `path`, `saf` or `none` (no access yet: grant a folder). */
    val access: String = "path",
    /** A camera or card: a removable drive with a DCIM folder (ADR 0026). */
    val camera: Boolean = false,
) {
    val readable: Boolean get() = state == "mounted" || state == "mountedReadOnly"

    val locationId: String get() = if (uuid == null) DEVICE_LOCATION_ID else VOLUME_PREFIX + uuid
}

/**
 * A favorite folder; [place] says where (machine name, this phone, a drive), [share] is the SMB share ('' on the phone
 * and drives), [path] is '' for the share's or the volume's root.
 */
data class FavoriteItem(
    val id: String,
    val label: String,
    val place: Place,
    val path: String,
    val share: String = "",
    val locationId: String = "",
    val machineId: String? = null,
    /** Its machine's colour. */
    val color: String? = null,
)

/** "Continue selecting" (ADR 0026): the culling session to go on with, [marked] of its [total] shots decided. */
data class ResumeCull(val locationId: String, val share: String, val path: String, val marked: Int, val total: Int, val visitedAt: String)

sealed interface Place {
    data class Machine(val name: String) : Place
    data object Phone : Place
    data class Drive(val label: String?, val uuid: String) : Place
}

data class FilesUiState(
    val loading: Boolean = true,
    val machines: List<MachineItem> = emptyList(),
    val phone: VolumeItem? = null,
    val removable: List<VolumeItem> = emptyList(),
    val favorites: List<FavoriteItem> = emptyList(),
    /** Live route per machine id (ADR 0002). */
    val routes: Map<String, RouteState> = emptyMap(),
    /** All files access (ADR 0005); off shows the "Allow access" card. */
    val storageGranted: Boolean = true,
    val activeTransfers: Int = 0,
    /** The ring on the Transfers button (overall progress of the running jobs, a recent failure). */
    val transfers: dev.hfps.hoard.app.transfers.TransfersIndicator = dev.hfps.hoard.app.transfers.TransfersIndicator(),
    val resume: ResumeCull? = null,
)

/** The Files tab: machines with their live route, this phone, USB drives / SD cards attached now, favourites. */
@OptIn(ExperimentalCoroutinesApi::class)
class FilesViewModel(
    machines: Flow<List<MachineWithAddresses>>,
    favorites: Flow<List<FavoriteEntity>>,
    volumes: Flow<List<VolumeInfo>>,
    routes: Flow<Map<String, RouteState>> = flowOf(emptyMap()),
    transfers: Flow<dev.hfps.hoard.app.transfers.TransfersIndicator> = flowOf(dev.hfps.hoard.app.transfers.TransfersIndicator()),
    /** The culling in progress visited last, and the visit "Continue selecting" was dismissed at. */
    unfinished: Flow<CullSessionProgress?> = flowOf(null),
    dismissedAt: Flow<String?> = flowOf(null),
    /** True when that folder exists on the phone or a drive (location id, path). */
    private val folderExists: suspend (String, String) -> Boolean = { _, _ -> false },
    private val onMachines: (List<MachineWithAddresses>) -> Unit = {},
) : ViewModel() {
    val storageGranted = MutableStateFlow(true)

    private val attached = volumes.onStart { emit(emptyList()) }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    private val base = combine(machines, favorites, attached) { m, f, v ->
        onMachines(m)
        filesState(m, f, v)
    }

    /** Uuids of the attached drives with a DCIM folder. */
    private val cameras: Flow<Set<String>> = combine(attached, storageGranted) { v, _ -> v }.mapLatest { list ->
        list.filter { it.uuid != null && !it.primary && VolumeMapping.isReadable(it.state) && it.access != "none" }
            .mapNotNull { it.uuid }.filter { folderExists(VOLUME_PREFIX + it, DCIM) }.toSet()
    }.onStart { emit(emptySet()) }

    private val resume: Flow<ResumeCull?> = combine(unfinished, dismissedAt, attached, storageGranted) { row, dismissed, _, _ -> resumeOf(row, dismissed) }
        .mapLatest { r -> r?.takeIf { LocationId.parse(it.locationId) is LocationId.Machine || folderExists(it.locationId, it.path) } }
        .onStart { emit(null) }

    val state: StateFlow<FilesUiState> = combine(
        combine(base, cameras, resume, ::Triple),
        routes,
        storageGranted,
        transfers,
    ) { (s, dcim, next), r, granted, indicator ->
        s.copy(
            routes = r,
            storageGranted = granted,
            activeTransfers = indicator.count,
            transfers = indicator,
            removable = s.removable.map { it.copy(camera = it.uuid in dcim) },
            // A machine's session only while its route answers.
            resume = next?.takeIf { LocationId.parse(it.locationId) !is LocationId.Machine || r[it.locationId]?.status == RouteStatus.Online },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FilesUiState())

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                FilesViewModel(
                    container.database.machines().observeAll(),
                    container.database.favorites().observeAll(),
                    container.volumes.observe(),
                    container.routes.states,
                    container.transfers.transfers.map { list -> dev.hfps.hoard.app.transfers.TransfersIndicator.of(list) },
                    container.database.cull().observeUnfinished(),
                    container.appSettings.resumeDismissedAt,
                    folderExists = { id, path ->
                        val location = BrowseLocation(id, if (id == DEVICE_LOCATION_ID) LocationKind.Device else LocationKind.Volume, id)
                        try {
                            container.files.run(location) { fs, _ -> fs.stat(path).isDirectory }
                        } catch (_: HoardSmbException) {
                            false
                        }
                    },
                    // A machine shown is a machine whose route is checked (Hoard 1's useMachineRoute).
                    onMachines = { list -> container.scope.launch { list.forEach { container.routes.ensure(it.engineMachine()) } } },
                )
            }
        }

        /** "Continue selecting" offers a session for this long after its last visit. */
        private const val RESUME_MS = 7 * 24 * 60 * 60_000L

        /** Pure: the session to go on with: visited in the last 7 days, and not dismissed since. */
        fun resumeOf(row: CullSessionProgress?, dismissedAt: String?, now: Long = System.currentTimeMillis()): ResumeCull? = row
            ?.takeIf { it.session.lastVisitedAt >= isoOf(now - RESUME_MS) && (dismissedAt == null || it.session.lastVisitedAt > dismissedAt) }
            ?.let { ResumeCull(it.session.locationId, it.session.share, it.session.path, it.marked, it.session.shotCount, it.session.lastVisitedAt) }

        /** Pure: the screen's state from the rows and the volumes (JVM-tested). */
        fun filesState(
            machines: List<MachineWithAddresses>,
            favorites: List<FavoriteEntity>,
            volumes: List<VolumeInfo>,
        ): FilesUiState {
            val byId = machines.associate { it.machine.id to it.machine }
            val items = volumes.map {
                VolumeItem(it.uuid, it.label, it.kind, it.state, it.freeBytes, it.totalBytes, it.access)
            }
            return FilesUiState(
                loading = false,
                machines = machines.map { m ->
                    MachineItem(m.machine.id, m.machine.name, m.machine.icon, m.ordered.map { it.host }, m.machine.color)
                },
                phone = items.firstOrNull { it.kind == "internal" && it.uuid == null },
                removable = items.filter { it.uuid != null },
                favorites = favorites.map { f ->
                    val place = when {
                        f.machineId != null -> Place.Machine(byId[f.machineId]?.name ?: f.locationId)
                        f.locationId == DEVICE_LOCATION_ID -> Place.Phone
                        else -> {
                            val uuid = f.locationId.removePrefix(VOLUME_PREFIX)
                            Place.Drive(items.firstOrNull { it.uuid.equals(uuid, ignoreCase = true) }?.label, uuid)
                        }
                    }
                    FavoriteItem(f.id, f.label, place, f.path, f.share, f.locationId, f.machineId, byId[f.machineId]?.color)
                },
            )
        }
    }
}
