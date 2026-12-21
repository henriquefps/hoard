package dev.hfps.hoard.app.ui.files

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import dev.hfps.hoard.app.R
import dev.hfps.hoard.app.ui.common.NameDialog
import dev.hfps.hoard.app.ui.common.Toaster
import dev.hfps.hoard.data.FavoriteDao
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Pure: the label of a new favourite (ADR 0026): the folder's [name]; "[name] ([place])" when another favourite has it
 * ([taken], in any case), then "[name] ([place]) 2"…
 */
fun favoriteLabel(name: String, place: String, taken: Collection<String>): String {
    fun free(label: String) = taken.none { it.equals(label, ignoreCase = true) }
    if (free(name)) return name
    val withPlace = "$name ($place)"
    return if (free(withPlace)) withPlace else generateSequence(2) { it + 1 }.map { "$withPlace $it" }.first(::free)
}

/** A favourite whose name is being edited: asked from its ⋯ or from the message after adding it, on any Files screen. */
data class FavoriteRename(val id: String, val label: String) {
    companion object {
        val request = MutableStateFlow<FavoriteRename?>(null)
    }
}

/** "“Downloads” added to favorites", with "Rename". */
fun Toaster.favoriteAdded(res: Resources, favorite: FavoriteRename) = show(
    res.getString(R.string.t_favorites_added, favorite.label),
    action = res.getString(R.string.t_browse_rename),
    onAction = { FavoriteRename.request.value = favorite },
)

/** The rename dialog of [FavoriteRename.request]; the Files hub and every folder have it. */
@Composable
fun FavoriteRenameDialog(favorites: FavoriteDao) {
    val favorite by FavoriteRename.request.collectAsState()
    val res = LocalResources.current
    favorite?.let { f ->
        NameDialog(
            title = stringResource(R.string.t_favorites_rename),
            label = stringResource(R.string.t_favorites_label),
            initialValue = f.label,
            submitLabel = stringResource(R.string.t_common_save),
            onDismiss = { FavoriteRename.request.value = null },
            validate = { if (it.isBlank()) res.getString(R.string.t_favorites_label_required) else null },
            onSubmit = { label ->
                favorites.rename(f.id, label)
                null
            },
        )
    }
}
