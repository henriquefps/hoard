package dev.hfps.hoard.app.trash

import android.app.PendingIntent
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume

/**
 * MediaStore's consent dialogs need an activity: [MainActivity][dev.hfps.hoard.app.MainActivity] serves [launcher]
 * while it exists. A request without one is declined (the trash then refuses, nothing is changed).
 */
object MediaConsent {
    /** Starts the PendingIntent's sender and completes with whether the user approved (RESULT_OK). */
    @Volatile
    var launcher: ((PendingIntent, CompletableDeferred<Boolean>) -> Unit)? = null

    suspend fun ask(intent: PendingIntent): Boolean {
        val launch = launcher ?: return false
        val result = CompletableDeferred<Boolean>()
        withContext(Dispatchers.Main) { launch(intent, result) }
        return result.await()
    }
}

/**
 * [MediaStoreOps] over the phone's primary volume (Android 11+). Paths are relative to `/storage/emulated/0`; rows
 * are found by `RELATIVE_PATH` + `DISPLAY_NAME`, typed by `MEDIA_TYPE` (a consent request takes images, videos and
 * audio by their own collections; sidecars and other files go by `MediaStore.Files`).
 */
@RequiresApi(Build.VERSION_CODES.R)
class AndroidMediaStoreOps(private val context: Context) : MediaStoreOps {
    private val resolver = context.contentResolver
    private val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
    private val files: Uri = MediaStore.Files.getContentUri(volume)
    private val root: File = Environment.getExternalStorageDirectory()

    private val columns = arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.Files.FileColumns.MEDIA_TYPE,
        MediaStore.MediaColumns.RELATIVE_PATH,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.OWNER_PACKAGE_NAME,
        MediaStore.MediaColumns.IS_TRASHED,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.DATE_MODIFIED,
        MediaStore.MediaColumns.DATE_EXPIRES,
        MediaStore.MediaColumns.DATA,
    )

    private fun typed(id: Long, mediaType: Int): Uri = when (mediaType) {
        MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(volume), id)
        MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> ContentUris.withAppendedId(MediaStore.Video.Media.getContentUri(volume), id)
        MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> ContentUris.withAppendedId(MediaStore.Audio.Media.getContentUri(volume), id)
        else -> ContentUris.withAppendedId(files, id)
    }

    /** The rows of `MediaStore.Files` matching [selection], by id. A provider that gives no cursor is a failed read. */
    private fun query(selection: String, args: List<String>, includeTrashed: Boolean): List<Pair<Long, MediaRow>> {
        val extras = Bundle().apply {
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args.toTypedArray())
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, if (includeTrashed) MediaStore.MATCH_INCLUDE else MediaStore.MATCH_EXCLUDE)
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
        }
        val cursor = resolver.query(files, columns, extras, null) ?: throw IOException("MediaStore gave no cursor")
        return cursor.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val relative = c.getString(2).orEmpty()
                    val name = c.getString(3).orEmpty()
                    val trashed = c.getInt(5) == 1
                    // A trashed row's name is `.trashed-<expiry>-<name>`: the original path is the index's (kept by the caller).
                    val display = if (trashed && name.startsWith(TRASHED_PREFIX_MARK)) originalName(name.removePrefix(TRASHED_PREFIX_MARK)) else name
                    add(
                        id to MediaRow(
                            uri = typed(id, c.getInt(1)).toString(),
                            path = (relative + display).trimStart('/'),
                            owned = c.getString(4) == context.packageName,
                            trashed = trashed,
                            size = c.getLong(6),
                            modifiedMillis = c.getLong(7).takeIf { it > 0 }?.times(1000),
                            expiresAt = if (c.isNull(8)) null else c.getLong(8) * 1000,
                            isMedia = c.getInt(1) in MEDIA_TYPES,
                        ),
                    )
                }
            }
        }
    }

    private fun marks(n: Int) = List(n) { "?" }.joinToString()

    /** One query per folder for up to [SQL_ARGS] names: the same match as one query per file. */
    override fun find(paths: List<String>): Map<String, MediaRow> {
        val clean = paths.associateWith { it.trim('/') }
        val rows = HashMap<String, MediaRow>()
        for ((relative, inFolder) in clean.values.distinct().groupBy { it.substringBeforeLast('/', "").let { f -> if (f.isEmpty()) "" else "$f/" } }) {
            for (names in inFolder.map { it.substringAfterLast('/') }.chunked(SQL_ARGS)) {
                query(
                    "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} IN (${marks(names.size)})",
                    listOf(relative) + names,
                    includeTrashed = false,
                ).forEach { (_, row) -> rows.putIfAbsent(row.path, row) }
            }
        }
        return buildMap { clean.forEach { (asked, path) -> rows[path]?.let { put(asked, it) } } }
    }

    override suspend fun scan(path: String): MediaRow? {
        val file = File(root, path.trim('/'))
        if (!file.isFile) return null
        suspendCancellableCoroutine { cont ->
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null) { _, _ -> if (cont.isActive) cont.resume(Unit) }
        }
        return withContext(Dispatchers.IO) { find(listOf(path))[path] }
    }

    /** Read by id from `MediaStore.Files` (a typed collection has no `MEDIA_TYPE` column). */
    override fun get(uris: List<String>): Map<String, MediaRow> {
        val ids = uris.associateWith { ContentUris.parseId(Uri.parse(it)) }
        val rows = HashMap<Long, MediaRow>()
        for (chunk in ids.values.distinct().chunked(SQL_ARGS)) {
            query("${MediaStore.MediaColumns._ID} IN (${marks(chunk.size)})", chunk.map { it.toString() }, includeTrashed = true)
                .forEach { (id, row) -> rows[id] = row }
        }
        return buildMap { ids.forEach { (uri, id) -> rows[id]?.let { put(uri, it) } } }
    }

    override fun exists(path: String): Boolean = File(root, path.trim('/')).exists()

    override fun updateTrashed(uris: List<String>, trashed: Boolean): Boolean = try {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, if (trashed) 1 else 0) }
        batch(uris, { ContentProviderOperation.newUpdate(it).withValues(values) }) { resolver.update(it, values, null, null) }
        true
    } catch (e: SecurityException) {
        Log.i(TAG, "direct ${if (trashed) "trash" else "restore"} refused: ${e.javaClass.simpleName}")
        false
    }

    override fun delete(uris: List<String>): Boolean = try {
        batch(uris, ContentProviderOperation::newDelete) { resolver.delete(it, null, null) }
        true
    } catch (e: SecurityException) {
        Log.i(TAG, "direct delete refused: ${e.javaClass.simpleName}")
        false
    }

    /**
     * One `applyBatch` for [uris], quicker than a call each. What it could not do is done again one by one, which throws
     * a refusal as the [SecurityException] it is (the type can be lost on the way out of a batch).
     */
    private fun batch(uris: List<String>, op: (Uri) -> ContentProviderOperation.Builder, one: (Uri) -> Unit) {
        for (chunk in uris.map(Uri::parse).chunked(SQL_ARGS)) {
            val results = resolver.applyBatch(MediaStore.AUTHORITY, ArrayList(chunk.map { op(it).withExceptionAllowed(true).build() }))
            chunk.forEachIndexed { i, uri -> if (results[i].exception != null) one(uri) }
        }
    }

    /**
     * Rows Hoard does not own are tried directly first while All files access is granted (checked on the emulator,
     * docs/testing/trash.md), except in a debug build with the file `trash-force-consent` in the app's external files
     * folder (to test the consent dialogs).
     */
    override val tryDirect: Boolean
        get() {
            if (!Environment.isExternalStorageManager()) return false
            val force = dev.hfps.hoard.app.BuildConfig.DEBUG && context.getExternalFilesDir(null)?.let { File(it, "trash-force-consent").exists() } == true
            return !force
        }

    override suspend fun request(kind: MediaRequest, uris: List<String>): Boolean {
        val list = uris.map(Uri::parse)
        val intent = try {
            when (kind) {
                MediaRequest.TRASH -> MediaStore.createTrashRequest(resolver, list, true)
                MediaRequest.RESTORE -> MediaStore.createTrashRequest(resolver, list, false)
                MediaRequest.DELETE -> MediaStore.createDeleteRequest(resolver, list)
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "consent $kind ${uris.size} could not be made", e)
            throw e
        }
        return MediaConsent.ask(intent).also { Log.i(TAG, "consent $kind ${uris.size}: $it") }
    }

    companion object {
        private const val TAG = "HoardTrash"
        private const val TRASHED_PREFIX_MARK = ".trashed-"

        /** `?` per query (under SQLite's 999 of older Androids) and operations per batch (one binder transaction). */
        private const val SQL_ARGS = 500
        private val MEDIA_TYPES = setOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE,
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO,
            MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO,
        )

        /** `1700000000-IMG_1.JPG` (after `.trashed-`) → `IMG_1.JPG`. */
        fun originalName(name: String): String = name.substringAfter('-', name)

        /** Media management (Android 12+): MediaStore's requests no longer ask the user. */
        fun canManageMedia(context: Context): Boolean = Build.VERSION.SDK_INT >= 31 && MediaStore.canManageMedia(context)
    }
}
