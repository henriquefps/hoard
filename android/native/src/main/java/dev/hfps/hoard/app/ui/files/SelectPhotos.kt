package dev.hfps.hoard.app.ui.files

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.hfps.hoard.app.AppContainer
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.files.BrowseLocation
import dev.hfps.hoard.app.files.LocationKind
import dev.hfps.hoard.app.files.photoKind
import dev.hfps.hoard.app.files.photoStem
import dev.hfps.hoard.app.route.errorCodeOf
import dev.hfps.hoard.app.ui.common.LocalToaster
import dev.hfps.hoard.app.ui.common.errorTitle
import dev.hfps.hoard.app.ui.common.formatNumber
import dev.hfps.hoard.app.ui.common.locale
import dev.hfps.hoard.designsystem.components.HfpsBottomSheet
import dev.hfps.hoard.designsystem.components.HfpsGroup
import dev.hfps.hoard.designsystem.components.HfpsListRow
import dev.hfps.hoard.designsystem.components.RowMark
import dev.hfps.hoard.smb.Cancellation
import dev.hfps.hoard.smb.SmbEntry
import dev.hfps.hoard.smb.location.HoardFs
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Where cameras keep their photos. */
const val DCIM = "DCIM"

/** A folder with photos on a camera or card: how many shots (a RAW and its JPEG are one, as in culling). */
data class PhotoFolder(val path: String, val shots: Int, val newest: String) {
    val name: String get() = path.substringAfterLast('/')
}

/** Pure: the folder at [path] as a [PhotoFolder], or null without photos. */
fun photoFolderOf(path: String, entries: List<SmbEntry>): PhotoFolder? {
    val photos = entries.filter { !it.isDirectory && !it.isHidden && photoKind(it.name) != null }
    if (photos.isEmpty()) return null
    return PhotoFolder(path, photos.distinctBy { photoStem(it.name).lowercase(Locale.ROOT) }.size, photos.maxOf { it.modifiedAt.orEmpty() })
}

/** DCIM and the folders in it that have photos, newest first. */
fun photoFolders(fs: HoardFs, cancellation: Cancellation = Cancellation.NONE): List<PhotoFolder> {
    val root = fs.list(DCIM, cancellation).entries
    val inside = root.filter { it.isDirectory && !it.isHidden && !it.restricted }.mapNotNull { photoFolderOf(it.path, fs.list(it.path, cancellation).entries) }
    return (listOfNotNull(photoFolderOf(DCIM, root)) + inside).sortedByDescending { it.newest }
}

/** "Select photos" on a camera or card (ADR 0026): straight to culling with one photo folder, a chooser with several. */
@Stable
class SelectPhotos(private val scope: CoroutineScope, private val list: suspend (VolumeItem) -> Unit) {
    /** The drive being read now. */
    var reading by mutableStateOf<String?>(null)
        private set
    internal var choice by mutableStateOf<Pair<VolumeItem, List<PhotoFolder>>?>(null)

    fun open(volume: VolumeItem) {
        if (reading != null) return
        reading = volume.uuid
        scope.launch {
            try {
                list(volume)
            } finally {
                reading = null
            }
        }
    }
}

/** [onCull]: opens culling on a folder of a location. */
@Composable
fun rememberSelectPhotos(container: AppContainer, onCull: (locationId: String, path: String) -> Unit): SelectPhotos {
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val res = LocalResources.current
    val cull by rememberUpdatedState(onCull)
    val state = remember {
        lateinit var select: SelectPhotos
        select = SelectPhotos(scope) { volume ->
            try {
                val folders = container.files.run(BrowseLocation(volume.locationId, LocationKind.Volume, volume.label)) { fs, cancel -> photoFolders(fs, cancel) }
                when (folders.size) {
                    0 -> toaster.show(res.getString(R.string.files_no_photos, volume.label))
                    1 -> cull(volume.locationId, folders.single().path)
                    else -> select.choice = volume to folders
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toaster.show(res.getString(errorTitle(errorCodeOf(e))))
            }
        }
        select
    }
    state.choice?.let { (volume, folders) ->
        PhotoFolderSheet(folders, onDismiss = { state.choice = null }) { folder ->
            state.choice = null
            cull(volume.locationId, folder.path)
        }
    }
    return state
}

/** The chooser: one row per photo folder with its count, newest first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoFolderSheet(folders: List<PhotoFolder>, onDismiss: () -> Unit, onPick: (PhotoFolder) -> Unit) {
    HfpsBottomSheet(onDismissRequest = onDismiss, title = stringResource(R.string.files_select_photos)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            HfpsGroup {
                folders.forEach { folder ->
                    HfpsListRow(
                        title = folder.name,
                        value = pluralStringResource(R.plurals.files_photos, folder.shots, formatNumber(folder.shots, locale())),
                        mark = RowMark.Screen,
                        onClick = { onPick(folder) },
                    )
                }
            }
        }
    }
}
