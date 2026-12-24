package com.andrerinas.openheadunit.moto.media

import android.content.Context
import android.net.Uri
import android.media.MediaMetadataRetriever
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.andrerinas.openheadunit.R
import java.util.Locale

/**
 * User-selected local music tree. Storage access is limited to the folder URI granted via SAF;
 * no broad storage permission or filesystem path assumptions are used.
 */
internal object MotoMusicLibrary {
    private const val PREFS_NAME = "moto_music_library"
    private const val KEY_TREE_URI = "tree_uri"
    private const val MAX_TRACKS = 2_000
    private const val MAX_DEPTH = 10
    private const val MAX_TITLE_LENGTH = 160
    private const val MAX_ARTIST_LENGTH = 120
    private const val MAX_ALBUM_LENGTH = 120

    data class ScanResult(
        val tracks: List<MediaItem>,
        val folderName: String?,
        val error: String? = null
    )

    fun saveSelectedTree(context: Context, uri: Uri): Boolean {
        return try {
            val prefs = preferences(context)
            val previousUri = prefs.getString(KEY_TREE_URI, null)?.let(Uri::parse)
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            val selectionSaved = prefs.edit().putString(KEY_TREE_URI, uri.toString()).commit()
            if (!selectionSaved) {
                if (previousUri != uri) {
                    try {
                        context.contentResolver.releasePersistableUriPermission(
                            uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: Exception) {
                        // The newly acquired grant may already have been revoked.
                    }
                }
                return false
            }

            // This library stores a single selected folder. Release the old grant only after the
            // replacement grant and preference have succeeded, so a failed change keeps access.
            if (previousUri != null && previousUri != uri) {
                try {
                    context.contentResolver.releasePersistableUriPermission(
                        previousUri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {
                    // A previously selected folder may already have been revoked by Android.
                }
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun selectedTreeUri(context: Context): Uri? =
        preferences(context).getString(KEY_TREE_URI, null)?.let(Uri::parse)

    fun clearSelectedTree(context: Context) {
        val uri = selectedTreeUri(context)
        // Remove the stored selection first. If persistence fails, retain the permission rather
        // than leaving a selected URI that Android can no longer read.
        if (!preferences(context).edit().remove(KEY_TREE_URI).commit()) return
        if (uri != null) {
            try {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // A user may already have revoked this folder permission in Android Settings.
            }
        }
    }

    fun scan(context: Context): ScanResult {
        val uri = selectedTreeUri(context) ?: return ScanResult(emptyList(), null, context.getString(R.string.moto_player_no_folder))
        val root = try {
            DocumentFile.fromTreeUri(context, uri)
        } catch (_: Exception) {
            null
        } ?: return ScanResult(emptyList(), null, context.getString(R.string.moto_player_folder_unavailable))

        val canRead = try {
            root.canRead()
        } catch (_: SecurityException) {
            false
        }
        if (!canRead) {
            return ScanResult(emptyList(), root.name, context.getString(R.string.moto_player_folder_no_read_access))
        }

        val files = mutableListOf<DocumentFile>()
        try {
            ensureScanNotInterrupted()
            collectAudioFiles(root, 0, files)
        } catch (interrupted: InterruptedException) {
            throw interrupted
        } catch (_: SecurityException) {
            return ScanResult(emptyList(), root.name, context.getString(R.string.moto_player_folder_permission_revoked))
        } catch (_: Exception) {
            return ScanResult(emptyList(), root.name, context.getString(R.string.moto_player_folder_read_error))
        }

        val items = try {
            // collectAudioFiles already traverses every directory in stable sorted order;
            // avoid querying provider-backed names a second time during result construction.
            files.mapNotNull { file ->
                    ensureScanNotInterrupted()
                    try {
                        val uriForFile = file.uri
                        val fileName = file.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val titleFallback = fallbackTitle(fileName)
                        val tags = readTags(context, uriForFile, titleFallback)
                        MediaItem.Builder()
                            .setMediaId(uriForFile.toString())
                            .setUri(uriForFile)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(tags.title)
                                    .setArtist(tags.artist)
                                    .setAlbumTitle(tags.album)
                                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                                    .build()
                            )
                            .build()
                    } catch (interrupted: InterruptedException) {
                        throw interrupted
                    } catch (denied: SecurityException) {
                        throw denied
                    } catch (_: Exception) {
                        // One provider entry can disappear between enumeration and metadata
                        // access. Keep the remaining tracks instead of failing the whole scan.
                        null
                    }
                }
        } catch (interrupted: InterruptedException) {
            throw interrupted
        } catch (_: SecurityException) {
            return ScanResult(emptyList(), root.name, context.getString(R.string.moto_player_folder_permission_revoked))
        } catch (_: Exception) {
            return ScanResult(emptyList(), root.name, context.getString(R.string.moto_player_folder_read_error))
        }

        return ScanResult(items, root.name)
    }

    private data class AudioTags(
        val title: String,
        val artist: String?,
        val album: String?
    )

    internal fun fallbackTitle(fileName: String): String =
        fileName.substringBeforeLast('.', fileName)
            .ifBlank { fileName }
            .take(MAX_TITLE_LENGTH)

    private fun readTags(context: Context, uri: Uri, fallbackTitle: String): AudioTags {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            AudioTags(
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?.take(MAX_TITLE_LENGTH) ?: fallbackTitle.take(MAX_TITLE_LENGTH),
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }
                    ?.take(MAX_ARTIST_LENGTH),
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }
                    ?.take(MAX_ALBUM_LENGTH)
            )
        } catch (interrupted: InterruptedException) {
            throw interrupted
        } catch (denied: SecurityException) {
            throw denied
        } catch (_: Exception) {
            AudioTags(fallbackTitle, null, null)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Metadata extraction is best-effort; decoding is handled later by Media3.
            }
        }
    }

    private fun collectAudioFiles(
        directory: DocumentFile,
        depth: Int,
        output: MutableList<DocumentFile>
    ) {
        ensureScanNotInterrupted()
        if (depth > MAX_DEPTH || output.size >= MAX_TRACKS || !directory.isDirectory) return

        // Providers do not guarantee listFiles() order. Sort before applying the global
        // track cap so repeated scans choose the same first MAX_TRACKS files.
        directory.listFiles()
            .sortedWith(documentFileOrder)
            .forEach { child ->
                ensureScanNotInterrupted()
                if (output.size >= MAX_TRACKS) return
                try {
                    when {
                        child.isDirectory -> collectAudioFiles(child, depth + 1, output)
                        child.isFile && isSupportedAudio(child) -> output.add(child)
                    }
                } catch (interrupted: InterruptedException) {
                    throw interrupted
                } catch (_: Exception) {
                    // A removable or cloud-backed provider can revoke one child while the
                    // rest of the tree remains readable. Skip that entry/subtree, not the
                    // entire library; failure to list the current directory still propagates.
                }
            }
    }

    // Tie-break case-colliding names by exact name and URI for stable ordering.
    private val documentFileOrder = compareBy<DocumentFile> {
        it.name.orEmpty().lowercase(Locale.ROOT)
    }.thenBy {
        it.name.orEmpty()
    }.thenBy {
        it.uri.toString()
    }

    private fun ensureScanNotInterrupted() {
        if (Thread.currentThread().isInterrupted) {
            throw InterruptedException("Moto music library scan cancelled")
        }
    }

    private fun isSupportedAudio(file: DocumentFile): Boolean =
        isSupportedAudioMetadata(file.name, file.type)

    /**
     * Some providers label playlist files with a broad audio MIME type (notably M3U and PLS).
     * Exclude playlist formats before the broad MIME fallback so they are not offered as tracks.
     */
    internal fun isSupportedAudioMetadata(fileName: String?, mimeType: String?): Boolean {
        val name = fileName?.takeIf { it.isNotBlank() } ?: return false
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension in PLAYLIST_EXTENSIONS) return false
        if (extension in SUPPORTED_EXTENSIONS) return true
        val normalizedMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        if (normalizedMime in PLAYLIST_MIME_TYPES) return false
        return normalizedMime?.startsWith("audio/") == true
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val PLAYLIST_EXTENSIONS = setOf(
        "m3u", "m3u8", "pls", "xspf", "cue", "asx", "wax", "wvx", "wpl", "ram"
    )
    private val PLAYLIST_MIME_TYPES = setOf(
        "audio/x-mpegurl",
        "audio/mpegurl",
        "audio/x-scpls",
        "application/vnd.apple.mpegurl",
        "application/x-mpegurl",
        "application/vnd.ms-wpl",
        "application/xspf+xml",
        "application/pls+xml"
    )

    private val SUPPORTED_EXTENSIONS = setOf(
        "mp3", "m4a", "m4b", "aac", "flac", "wav", "ogg", "oga", "opus",
        "3gp", "amr", "mid", "midi", "mka", "mp4", "webm"
    )
}
