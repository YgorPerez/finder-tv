package com.nuvio.tv.finder.subtitles

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.media3.common.C
import com.nuvio.tv.R
import com.nuvio.tv.ui.screens.player.PlayerRuntimeController
import com.nuvio.tv.ui.screens.player.SubtitleSyncCue
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun PlayerRuntimeController.downloadSubtitle() {
    val state = _uiState.value
    val selected = state.selectedAddonSubtitle ?: return
    if (selected.url != activeSidecarSubtitleKey) return
    // Snapshot before leaving the player thread. Both sync paths replace this list
    // with media-time cues. Only the user's renderer offsets remain to be applied.
    val entries = sidecarTimedCues
    val delay = (subtitleDelayUs.get() - audioDelayUs.get()) / 1000
    val name = (state.title.take(80) + "." + selected.lang.take(12))
        .replace(Regex("""[^\p{L}\p{N} ._-]"""), "_").trim(' ', '.').ifEmpty { "Finder" }
    scope.launch {
        val message = withContext(Dispatchers.IO) {
            val cues = entries.mapIndexedNotNull { index, entry ->
                if (entry.startTimeUs == C.TIME_UNSET) return@mapIndexedNotNull null
                val end = if (entry.endTimeUs != C.TIME_UNSET) entry.endTimeUs
                    else entries.getOrNull(index + 1)?.startTimeUs ?: (entry.startTimeUs + 3_000_000)
                val text = entry.cues.mapNotNull { it.text }.joinToString("\n")
                SubtitleSyncCue(entry.startTimeUs / 1000, end / 1000, text)
            }
            try {
                val srt = syncedSrt(cues, delay)
                if (srt.isEmpty()) throw IOException("No text cues")
                context.saveSubtitle(name, srt)
            } catch (_: IOException) {
                context.getString(R.string.finder_download_failed)
            } catch (_: SecurityException) {
                context.getString(R.string.finder_download_failed)
            }
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}

private fun Context.saveSubtitle(name: String, srt: String): String {
    if (Build.VERSION.SDK_INT < 29) {
        // Fire OS and older Android TVs: avoid requesting broad storage access.
        val folder = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
        val file = File.createTempFile("Finder-$name-", ".srt", folder)
        try {
            file.writeText(srt)
        } catch (error: IOException) {
            file.delete()
            throw error
        }
        return getString(R.string.finder_download_saved, file.absolutePath)
    }

    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.srt")
        put(MediaStore.MediaColumns.MIME_TYPE, "application/x-subrip")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw IOException("Cannot create subtitle")
    var published = false
    try {
        val stream = contentResolver.openOutputStream(uri) ?: throw IOException("Cannot write subtitle")
        stream.bufferedWriter().use { it.write(srt) }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        if (contentResolver.update(uri, values, null, null) == 0) throw IOException("Cannot publish subtitle")
        published = true
    } finally {
        if (!published) contentResolver.delete(uri, null, null)
    }
    return getString(R.string.finder_download_saved, Environment.DIRECTORY_DOWNLOADS)
}
