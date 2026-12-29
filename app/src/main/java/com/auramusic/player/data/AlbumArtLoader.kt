package com.auramusic.player.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import android.widget.ImageView
import com.auramusic.player.R
import com.auramusic.player.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ultra-fast, memory-bounded LRU album art loader.
 * Downsamples every image safely to avoid OOM crashes and never decodes on the UI thread.
 */
object AlbumArtLoader {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheSizeKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(4096, 24576)
    private val cache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int = bitmap.byteCount / 1024
    }

    fun coverResForKey(key: String): Int = when (key) {
        "cover_frost" -> R.drawable.cover_frost
        "cover_mint" -> R.drawable.cover_mint
        "cover_violet" -> R.drawable.cover_violet
        "cover_chillout" -> R.drawable.cover_chillout
        "cover_studio" -> R.drawable.cover_studio
        else -> R.drawable.cover_frost
    }

    fun fallbackCoverForSong(song: Song): Int {
        if (song.demoCoverKey.isNotBlank()) return coverResForKey(song.demoCoverKey)
        return when ((kotlin.math.abs(song.id) % 5).toInt()) {
            0 -> R.drawable.cover_frost
            1 -> R.drawable.cover_mint
            2 -> R.drawable.cover_violet
            3 -> R.drawable.cover_chillout
            else -> R.drawable.cover_studio
        }
    }

    fun loadInto(view: ImageView, song: Song?, reqSizePx: Int = 360) {
        if (song == null) {
            view.setImageResource(R.drawable.cover_frost)
            return
        }
        val key = if (song.isDemo) "demo_${song.demoCoverKey}_$reqSizePx" else "song_${song.id}_${song.albumId}_$reqSizePx"
        view.tag = key

        val cached = cache.get(key)
        if (cached != null && !cached.isRecycled) {
            view.setImageBitmap(cached)
            return
        }

        // Immediate crisp placeholder (never blank!)
        view.setImageResource(fallbackCoverForSong(song))
        if (song.isDemo) return

        val appCtx = view.context.applicationContext
        scope.launch {
            val bmp = decodeSongArt(appCtx, song, reqSizePx)
            if (bmp != null) {
                cache.put(key, bmp)
                withContext(Dispatchers.Main) {
                    if (view.tag == key) {
                        view.setImageBitmap(bmp)
                    }
                }
            }
        }
    }

    fun loadCollectionCover(view: ImageView, coverKey: String) {
        view.setImageResource(coverResForKey(coverKey))
    }

    private fun decodeSongArt(context: Context, song: Song, reqSizePx: Int): Bitmap? {
        // 1. Android Q+ native thumbnail API (fastest & respects scoped storage)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val thumb = context.contentResolver.loadThumbnail(
                    song.uri, Size(reqSizePx, reqSizePx), null
                )
                return thumb
            } catch (_: Throwable) {}
        }

        // 2. Embedded MediaMetadataRetriever artwork
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, song.uri)
            val embedded = mmr.embeddedPicture
            if (embedded != null && embedded.isNotEmpty()) {
                return decodeSampledBytes(embedded, reqSizePx)
            }
        } catch (_: Throwable) {
        } finally {
            try { mmr.release() } catch (_: Throwable) {}
        }

        // 3. AlbumArt content URI fallback (Android 7-9)
        if (song.albumId > 0L) {
            try {
                val artUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    song.albumId
                )
                context.contentResolver.openInputStream(artUri)?.use { input ->
                    val bytes = input.readBytes()
                    if (bytes.isNotEmpty()) return decodeSampledBytes(bytes, reqSizePx)
                }
            } catch (_: Throwable) {}
        }
        return null
    }

    private fun decodeSampledBytes(bytes: ByteArray, reqSize: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outHeight / sample > reqSize * 2 || opts.outWidth / sample > reqSize * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565 // Half memory footprint -> zero OOM!
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    fun clearCache() {
        cache.evictAll()
    }
}
