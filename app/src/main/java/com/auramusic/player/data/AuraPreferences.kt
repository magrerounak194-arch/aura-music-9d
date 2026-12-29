package com.auramusic.player.data

import android.content.Context
import com.auramusic.player.model.AppTheme
import com.auramusic.player.model.AudioSettings
import com.auramusic.player.model.DolbyMode
import com.auramusic.player.model.NoiseReductionLevel
import com.auramusic.player.model.PerformanceMode
import com.auramusic.player.model.Playlist
import com.auramusic.player.model.ReverbPreset
import com.auramusic.player.model.SortOrder
import com.auramusic.player.model.SpatialMode
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Lightweight, crash-proof SharedPreferences + JSON persistence for themes,
 * favorites, play history, playlists, custom lyrics, and full DSP audio settings.
 */
class AuraPreferences(context: Context) {

    private val sp = context.getSharedPreferences("aura_music_prefs", Context.MODE_PRIVATE)

    var theme: AppTheme
        get() = AppTheme.fromId(sp.getString("theme", AppTheme.GLASS_FROST.id))
        set(value) = sp.edit().putString("theme", value.id).apply()

    var performanceMode: PerformanceMode
        get() = PerformanceMode.fromId(sp.getString("perf_mode", PerformanceMode.AUTO.id))
        set(value) = sp.edit().putString("perf_mode", value.id).apply()

    var sortOrder: SortOrder
        get() = SortOrder.fromId(sp.getString("sort_order", SortOrder.TITLE.id))
        set(value) = sp.edit().putString("sort_order", value.id).apply()

    var shuffleEnabled: Boolean
        get() = sp.getBoolean("shuffle", false)
        set(value) = sp.edit().putBoolean("shuffle", value).apply()

    var repeatMode: Int
        get() = sp.getInt("repeat_mode", 0) // 0=Off, 1=All, 2=One
        set(value) = sp.edit().putInt("repeat_mode", value).apply()

    var lastSongId: Long
        get() = sp.getLong("last_song_id", -1L)
        set(value) = sp.edit().putLong("last_song_id", value).apply()

    var lastPositionMs: Long
        get() = sp.getLong("last_pos_ms", 0L)
        set(value) = sp.edit().putLong("last_pos_ms", value).apply()

    var showDemoTracks: Boolean
        get() = sp.getBoolean("show_demo_tracks", true)
        set(value) = sp.edit().putBoolean("show_demo_tracks", value).apply()

    var liveBackgroundEffects: Boolean
        get() = sp.getBoolean("live_bg_fx", true)
        set(value) = sp.edit().putBoolean("live_bg_fx", value).apply()

    var userName: String
        get() = sp.getString("user_name", "Aura Listener") ?: "Aura Listener"
        set(value) = sp.edit().putString("user_name", value.ifBlank { "Aura Listener" }).apply()

    fun getFavorites(): MutableSet<Long> {
        val raw = sp.getStringSet("favorites", emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toLongOrNull() }.toMutableSet()
    }

    fun toggleFavorite(songId: Long): Boolean {
        val favs = getFavorites()
        val added = if (favs.contains(songId)) {
            favs.remove(songId)
            false
        } else {
            favs.add(songId)
            true
        }
        sp.edit().putStringSet("favorites", favs.map { it.toString() }.toSet()).apply()
        return added
    }

    fun getRecentHistory(): List<Long> {
        return try {
            val arr = JSONArray(sp.getString("recent_history", "[]"))
            List(arr.length()) { arr.optLong(it, -1L) }.filter { it != -1L }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun recordPlayed(songId: Long) {
        val updated = mutableListOf(songId)
        for (id in getRecentHistory()) {
            if (id != songId && updated.size < 60) updated.add(id)
        }
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        val counts = getPlayCountsJson()
        val key = songId.toString()
        counts.put(key, counts.optInt(key, 0) + 1)
        sp.edit()
            .putString("recent_history", arr.toString())
            .putString("play_counts", counts.toString())
            .apply()
    }

    private fun getPlayCountsJson(): JSONObject {
        return try {
            JSONObject(sp.getString("play_counts", "{}") ?: "{}")
        } catch (_: Throwable) {
            JSONObject()
        }
    }

    fun getPlayCount(songId: Long): Int = getPlayCountsJson().optInt(songId.toString(), 0)

    fun getPlaylists(): MutableList<Playlist> {
        val list = mutableListOf<Playlist>()
        try {
            val arr = JSONArray(sp.getString("playlists", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                val name = obj.optString("name").ifBlank { "Playlist" }
                val songsArr = obj.optJSONArray("songs") ?: JSONArray()
                val songIds = mutableListOf<Long>()
                for (j in 0 until songsArr.length()) {
                    val sid = songsArr.optLong(j, -1L)
                    if (sid != -1L) songIds.add(sid)
                }
                list.add(Playlist(id, name, songIds))
            }
        } catch (_: Throwable) {
            // Return empty safely
        }
        return list
    }

    fun savePlaylists(playlists: List<Playlist>) {
        val arr = JSONArray()
        for (p in playlists) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            val sArr = JSONArray()
            p.songIds.forEach { sArr.put(it) }
            obj.put("songs", sArr)
            arr.put(obj)
        }
        sp.edit().putString("playlists", arr.toString()).apply()
    }

    fun getCustomLyrics(songId: Long): String? = sp.getString("lyrics_$songId", null)

    fun saveCustomLyrics(songId: Long, text: String) {
        if (text.isBlank()) sp.edit().remove("lyrics_$songId").apply()
        else sp.edit().putString("lyrics_$songId", text).apply()
    }

    fun loadAudioSettings(): AudioSettings {
        return try {
            val raw = sp.getString("audio_settings", null) ?: return AudioSettings()
            val obj = JSONObject(raw)
            val bandsArr = obj.optJSONArray("eqBands")
            val bands = FloatArray(10) { i ->
                bandsArr?.optDouble(i, 0.0)?.toFloat()?.coerceIn(-12f, 12f) ?: 0f
            }
            AudioSettings(
                spatialMode = SpatialMode.fromId(obj.optString("spatialMode")),
                dolbyMode = DolbyMode.fromId(obj.optString("dolbyMode")),
                noiseReduction = NoiseReductionLevel.fromId(obj.optString("noiseReduction")),
                ancEnabled = obj.optBoolean("ancEnabled", false),
                ancStrength = obj.optDouble("ancStrength", 0.35).toFloat().coerceIn(0f, 1f),
                reverbPreset = ReverbPreset.fromId(obj.optString("reverbPreset")),
                eqBandsDb = bands,
                eqPresetName = obj.optString("eqPresetName", "Flat"),
                bassBoost = obj.optDouble("bassBoost", 0.25).toFloat().coerceIn(0f, 1f),
                trebleClarity = obj.optDouble("trebleClarity", 0.20).toFloat().coerceIn(0f, 1f),
                stereoWidth = obj.optDouble("stereoWidth", 0.35).toFloat().coerceIn(0f, 1f),
                vocalBoost = obj.optDouble("vocalBoost", 0.0).toFloat().coerceIn(0f, 1f),
                orbitSpeed = obj.optDouble("orbitSpeed", 0.35).toFloat().coerceIn(0f, 1f),
                preampDb = obj.optDouble("preampDb", 1.0).toFloat().coerceIn(-6f, 6f),
                speed = obj.optDouble("speed", 1.0).toFloat().coerceIn(0.5f, 2.0f),
                pitch = obj.optDouble("pitch", 1.0).toFloat().coerceIn(0.7f, 1.5f),
                limiterEnabled = obj.optBoolean("limiterEnabled", true),
                fxMasterEnabled = obj.optBoolean("fxMasterEnabled", true)
            )
        } catch (_: Throwable) {
            AudioSettings()
        }
    }

    fun saveAudioSettings(settings: AudioSettings) {
        val obj = JSONObject()
        obj.put("spatialMode", settings.spatialMode.id)
        obj.put("dolbyMode", settings.dolbyMode.id)
        obj.put("noiseReduction", settings.noiseReduction.id)
        obj.put("ancEnabled", settings.ancEnabled)
        obj.put("ancStrength", settings.ancStrength.toDouble())
        obj.put("reverbPreset", settings.reverbPreset.id)
        val bandsArr = JSONArray()
        settings.eqBandsDb.forEach { bandsArr.put(it.toDouble()) }
        obj.put("eqBands", bandsArr)
        obj.put("eqPresetName", settings.eqPresetName)
        obj.put("bassBoost", settings.bassBoost.toDouble())
        obj.put("trebleClarity", settings.trebleClarity.toDouble())
        obj.put("stereoWidth", settings.stereoWidth.toDouble())
        obj.put("vocalBoost", settings.vocalBoost.toDouble())
        obj.put("orbitSpeed", settings.orbitSpeed.toDouble())
        obj.put("preampDb", settings.preampDb.toDouble())
        obj.put("speed", settings.speed.toDouble())
        obj.put("pitch", settings.pitch.toDouble())
        obj.put("limiterEnabled", settings.limiterEnabled)
        obj.put("fxMasterEnabled", settings.fxMasterEnabled)
        sp.edit().putString("audio_settings", obj.toString()).apply()
    }
}
