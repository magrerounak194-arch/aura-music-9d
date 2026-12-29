package com.auramusic.player.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.auramusic.player.AuraApp
import com.auramusic.player.R
import com.auramusic.player.model.CollectionItem
import com.auramusic.player.model.LyricLine
import com.auramusic.player.model.Song
import com.auramusic.player.model.SortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Fast background audio scanner supporting all common Android formats (MP3, FLAC,
 * WAV, AAC, M4A, OGG, Opus, WebM) plus 3 lush bundled demo tracks so the app works
 * beautifully right after installation!
 */
class MusicRepository(private val context: Context) {

    fun getDemoSongs(): List<Song> {
        val pkg = context.packageName
        return listOf(
            Song(
                id = DEMO_ID_FROST,
                title = "Midnight Pulse",
                artist = "Aura Spatial Lab",
                album = "Glass Frost Sessions",
                durationMs = 16_000L,
                uriString = "android.resource://$pkg/${R.raw.demo_midnight_pulse}",
                albumId = DEMO_ID_FROST,
                folderName = "Aura Studio",
                dateAddedSec = System.currentTimeMillis() / 1000L,
                sizeBytes = 1_411_000L,
                isDemo = true,
                demoCoverKey = "cover_frost"
            ),
            Song(
                id = DEMO_ID_MINT,
                title = "Mint Breeze",
                artist = "Neumorph Collective",
                album = "Calm Horizons",
                durationMs = 16_000L,
                uriString = "android.resource://$pkg/${R.raw.demo_mint_breeze}",
                albumId = DEMO_ID_MINT,
                folderName = "Aura Studio",
                dateAddedSec = (System.currentTimeMillis() / 1000L) - 10,
                sizeBytes = 1_411_000L,
                isDemo = true,
                demoCoverKey = "cover_mint"
            ),
            Song(
                id = DEMO_ID_VIOLET,
                title = "Violet Dreams",
                artist = "9D Orbit Engine",
                album = "Electric Synthwave",
                durationMs = 16_000L,
                uriString = "android.resource://$pkg/${R.raw.demo_violet_dreams}",
                albumId = DEMO_ID_VIOLET,
                folderName = "Aura Studio",
                dateAddedSec = (System.currentTimeMillis() / 1000L) - 20,
                sizeBytes = 1_411_000L,
                isDemo = true,
                demoCoverKey = "cover_violet"
            )
        )
    }

    suspend fun loadAllSongs(sortOrder: SortOrder = SortOrder.TITLE): List<Song> =
        withContext(Dispatchers.IO) {
            val result = mutableListOf<Song>()
            try {
                val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.ALBUM_ID,
                    MediaStore.Audio.Media.DATA,
                    MediaStore.Audio.Media.DATE_ADDED,
                    MediaStore.Audio.Media.SIZE
                )
                val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 1000"
                context.contentResolver.query(
                    collection,
                    projection,
                    selection,
                    null,
                    "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                    val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Untitled Track"
                        val artistRaw = cursor.getString(artistCol)
                        val artist = if (artistRaw.isNullOrBlank() || artistRaw == "<unknown>") "Unknown Artist" else artistRaw
                        val albumRaw = cursor.getString(albumCol)
                        val album = if (albumRaw.isNullOrBlank() || albumRaw == "<unknown>") "Single" else albumRaw
                        val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                        val albumId = cursor.getLong(albumIdCol)
                        val path = cursor.getString(dataCol) ?: ""
                        val folder = if (path.isNotBlank()) File(path).parentFile?.name ?: "Music" else "Music"
                        val dateAdded = cursor.getLong(dateCol)
                        val size = cursor.getLong(sizeCol)
                        val uri = ContentUris.withAppendedId(collection, id)
                        result.add(
                            Song(
                                id = id,
                                title = title,
                                artist = artist,
                                album = album,
                                durationMs = duration,
                                uriString = uri.toString(),
                                albumId = albumId,
                                path = path,
                                folderName = folder,
                                dateAddedSec = dateAdded,
                                sizeBytes = size
                            )
                        )
                    }
                }
            } catch (_: Throwable) {
                // Permission not granted yet or scoped storage quirk — fall back smoothly to demo tracks
            }

            // Include bundled demo studio tracks when enabled or when device has zero local songs
            if (AuraApp.instance.prefs.showDemoTracks || result.isEmpty()) {
                result.addAll(getDemoSongs())
            }

            when (sortOrder) {
                SortOrder.TITLE -> result.sortedBy { it.title.lowercase() }
                SortOrder.ARTIST -> result.sortedBy { it.artist.lowercase() }
                SortOrder.DATE_ADDED -> result.sortedByDescending { it.dateAddedSec }
                SortOrder.DURATION -> result.sortedByDescending { it.durationMs }
            }
        }

    fun buildCollections(songs: List<Song>): List<CollectionItem> {
        val favIds = AuraApp.instance.prefs.getFavorites()
        val favSongs = songs.filter { favIds.contains(it.id) }
        val recentIds = AuraApp.instance.prefs.getRecentHistory()
        val songMap = songs.associateBy { it.id }
        val recentSongs = recentIds.mapNotNull { songMap[it] }
        val studioDemo = songs.filter { it.isDemo }

        val list = mutableListOf<CollectionItem>()
        list.add(
            CollectionItem("chill", "Chillout", "${songs.size} songs", "cover_chillout", songs.size, songs)
        )
        list.add(
            CollectionItem("work", "Work & Focus", "${studioDemo.ifEmpty { songs }.size} songs", "cover_studio", studioDemo.ifEmpty { songs }.size, studioDemo.ifEmpty { songs })
        )
        list.add(
            CollectionItem("fav", "Favourites", "${favSongs.size} songs", "cover_frost", favSongs.size, favSongs)
        )
        list.add(
            CollectionItem("recent", "Recent Play", "${recentSongs.size} songs", "cover_mint", recentSongs.size, recentSongs)
        )
        list.add(
            CollectionItem("violet", "9D Spatial", "${songs.size} songs", "cover_violet", songs.size, songs)
        )
        return list
    }

    suspend fun loadLyricsForSong(song: Song): List<LyricLine> = withContext(Dispatchers.IO) {
        // 1. User-saved custom lyrics
        val custom = AuraApp.instance.prefs.getCustomLyrics(song.id)
        if (!custom.isNullOrBlank()) {
            return@withContext parseLyricsText(custom)
        }

        // 2. Sidecar .lrc file next to local MP3/FLAC
        if (song.path.isNotBlank()) {
            try {
                val base = File(song.path)
                val lrc = File(base.parentFile, "${base.nameWithoutExtension}.lrc")
                if (lrc.exists() && lrc.canRead() && lrc.length() < 256_000L) {
                    return@withContext parseLyricsText(lrc.readText())
                }
            } catch (_: Throwable) {}
        }

        // 3. Built-in synced lyrics for demo studio tracks
        if (song.isDemo) {
            return@withContext when (song.id) {
                DEMO_ID_FROST -> listOf(
                    LyricLine(0L, "♪ Aura Spatial Lab — Glass Frost"),
                    LyricLine(2500L, "Floating through translucent lavender skies"),
                    LyricLine(5500L, "Feel the bass anchor right in the center"),
                    LyricLine(8500L, "Switch to 8D or 9D to hear it orbit around you"),
                    LyricLine(11500L, "Crystal clarity • Soft-limited zero distortion"),
                    LyricLine(14000L, "Tap the FX icon to customize Dolby & EQ ♪")
                )
                DEMO_ID_MINT -> listOf(
                    LyricLine(0L, "♪ Neumorph Collective — Mint Breeze"),
                    LyricLine(2500L, "Soft emerald waves drifting effortlessly"),
                    LyricLine(5500L, "Noise reduction keeps every shimmer pure"),
                    LyricLine(8500L, "Slide the 3D ribbon wave to seek smoothly"),
                    LyricLine(11500L, "Open the side menu for all themes & folders"),
                    LyricLine(14000L, "Pure relaxation in 3D surround ♪")
                )
                else -> listOf(
                    LyricLine(0L, "♪ 9D Orbit Engine — Violet Dreams"),
                    LyricLine(2500L, "Electric violet synth pulse across the sphere"),
                    LyricLine(5500L, "Put on headphones for full 360° immersion"),
                    LyricLine(8500L, "Sub-bass locked deep while highs soar wide"),
                    LyricLine(11500L, "Try Slowed + Reverb or Desi Bass preset"),
                    LyricLine(14000L, "Zero lag • Zero crash • Pure Hi-Res sound ♪")
                )
            }
        }

        emptyList()
    }

    fun parseLyricsText(raw: String): List<LyricLine> {
        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")
        val lines = mutableListOf<LyricLine>()
        var hasTimestamp = false
        for (line in raw.lines()) {
            val m = regex.find(line.trim())
            if (m != null) {
                hasTimestamp = true
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val msStr = m.groupValues[3].padEnd(3, '0').take(3)
                val ms = msStr.toLongOrNull() ?: 0L
                val text = m.groupValues[4].trim()
                if (text.isNotEmpty()) lines.add(LyricLine(min * 60_000L + sec * 1000L + ms, text))
            }
        }
        return if (hasTimestamp) {
            lines.sortedBy { it.timeMs }
        } else {
            raw.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapIndexed { idx, txt ->
                LyricLine(idx * 4000L, txt)
            }
        }
    }

    companion object {
        const val DEMO_ID_FROST = -1001L
        const val DEMO_ID_MINT = -1002L
        const val DEMO_ID_VIOLET = -1003L
    }
}
