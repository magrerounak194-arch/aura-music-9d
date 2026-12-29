package com.auramusic.player.model

import android.net.Uri

enum class AppTheme(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    GLASS_FROST("glass_frost", "Glass Frost", "Frosted Lavender Glass"),
    MINT_NEO("mint_neo", "Mint Neo", "Soft Mint Neumorphic"),
    ELECTRIC_VIOLET("electric_violet", "Electric Violet", "Neon Purple Studio");

    companion object {
        fun fromId(id: String?): AppTheme = values().firstOrNull { it.id == id } ?: GLASS_FROST
    }
}

enum class SpatialMode(
    val id: String,
    val label: String,
    val title: String,
    val description: String
) {
    OFF("off", "Off", "Studio Pure", "Direct bit-clean stereo output"),
    D2("2d", "2D", "2D Stereo Wide", "Expanded crystal stereo field"),
    D3("3d", "3D", "3D Surround", "Binaural Haas room depth"),
    D4("4d", "4D", "4D Dynamic", "Breathing front-back elevation"),
    D5("5d", "5D", "5D Cinema", "5-point virtual speaker array"),
    D6("6d", "6D", "6D Immersive", "Multi-tap directional ambience"),
    D7("7d", "7D", "7D Concert Hall", "Lush hall air & stage depth"),
    D8("8d", "8D", "8D Orbital Audio", "Smooth 360° orbiting sound"),
    D9("9d", "9D", "9D Sphere Matrix", "Counter-rotating 3D sound sphere");

    companion object {
        fun fromId(id: String?): SpatialMode = values().firstOrNull { it.id == id } ?: D3
    }
}

enum class DolbyMode(
    val id: String,
    val label: String,
    val description: String
) {
    OFF("off", "Off", "Spatializer bypassed"),
    MUSIC("music", "Music", "Balanced clarity & rich warmth"),
    MOVIE("movie", "Movie", "Wide cinema soundstage & deep punch"),
    DYNAMIC("dynamic", "Dynamic", "Auto-balanced punchy highs & lows"),
    VOICE("voice", "Voice", "Crystal foreground vocals & presence"),
    CONCERT("concert", "Concert", "Expansive live arena acoustics");

    companion object {
        fun fromId(id: String?): DolbyMode = values().firstOrNull { it.id == id } ?: MUSIC
    }
}

enum class NoiseReductionLevel(
    val id: String,
    val label: String,
    val gateThreshold: Float,
    val hissRolloffHz: Double
) {
    OFF("off", "Off", 0f, 20000.0),
    LOW("low", "Low", 0.0025f, 16800.0),
    MEDIUM("med", "Medium", 0.0055f, 14800.0),
    HIGH("high", "High", 0.0095f, 12800.0);

    companion object {
        fun fromId(id: String?): NoiseReductionLevel = values().firstOrNull { it.id == id } ?: LOW
    }
}

enum class ReverbPreset(
    val id: String,
    val label: String,
    val wetMix: Float,
    val feedback: Float
) {
    OFF("off", "Off", 0f, 0f),
    ROOM("room", "Room", 0.14f, 0.32f),
    STUDIO("studio", "Studio", 0.20f, 0.42f),
    HALL("hall", "Hall", 0.28f, 0.56f),
    STADIUM("stadium", "Stadium", 0.36f, 0.68f),
    CATHEDRAL("cathedral", "Cathedral", 0.44f, 0.76f);

    companion object {
        fun fromId(id: String?): ReverbPreset = values().firstOrNull { it.id == id } ?: OFF
    }
}

enum class EqPreset(val label: String, val bandsDb: FloatArray) {
    FLAT("Flat", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    BASS_EXTREME("Bass+", floatArrayOf(8f, 7f, 5f, 2f, 0f, 0f, 1f, 2f, 3f, 2f)),
    VOCAL_CLEAR("Vocal", floatArrayOf(-2f, -1f, 0f, 2f, 4f, 5f, 4f, 2f, 1f, 0f)),
    CRYSTAL_HD("Crystal HD", floatArrayOf(3f, 2f, 1f, 0f, 1f, 2f, 4f, 5f, 6f, 5f)),
    DESI_BASS("Desi Bass", floatArrayOf(9f, 8f, 5f, 1f, 0f, 1f, 3f, 4f, 5f, 3f)),
    POP("Pop", floatArrayOf(-1f, 2f, 4f, 4f, 1f, -1f, 0f, 2f, 3f, 3f)),
    ROCK("Rock", floatArrayOf(5f, 4f, 2f, -1f, -2f, 0f, 3f, 5f, 6f, 5f)),
    EDM("EDM", floatArrayOf(7f, 6f, 3f, -1f, 0f, 2f, 4f, 5f, 6f, 4f)),
    HIP_HOP("Hip-Hop", floatArrayOf(6f, 5f, 3f, 1f, -1f, -1f, 1f, 2f, 3f, 3f)),
    CLASSICAL("Classical", floatArrayOf(4f, 3f, 2f, 0f, -1f, 0f, 2f, 3f, 4f, 4f)),
    JAZZ("Jazz", floatArrayOf(3f, 2f, 1f, 2f, -1f, -1f, 1f, 2f, 3f, 4f)),
    ACOUSTIC("Acoustic", floatArrayOf(3f, 2f, 1f, 1f, 2f, 2f, 3f, 4f, 3f, 2f)),
    LOFI("Lo-Fi", floatArrayOf(4f, 3f, 2f, 1f, 0f, -2f, -3f, -4f, -5f, -6f)),
    NIGHT("Night", floatArrayOf(2f, 1f, 0f, 2f, 3f, 2f, 0f, -1f, -2f, -3f));

    companion object {
        val BAND_LABELS = arrayOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
        val BAND_FREQS = doubleArrayOf(
            31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0
        )
    }
}

enum class PerformanceMode(val id: String, val label: String, val frameDelayMs: Long) {
    ULTRA("ultra", "Ultra 60fps", 16L),
    AUTO("auto", "Smooth 40fps", 25L),
    SAVER("saver", "Battery Saver", 50L);

    companion object {
        fun fromId(id: String?): PerformanceMode = values().firstOrNull { it.id == id } ?: AUTO
    }
}

enum class SortOrder(val id: String, val label: String) {
    TITLE("title", "Title A–Z"),
    ARTIST("artist", "Artist"),
    DATE_ADDED("date", "Recently Added"),
    DURATION("duration", "Duration");

    companion object {
        fun fromId(id: String?): SortOrder = values().firstOrNull { it.id == id } ?: TITLE
    }
}

data class AudioSettings(
    val spatialMode: SpatialMode = SpatialMode.D3,
    val dolbyMode: DolbyMode = DolbyMode.MUSIC,
    val noiseReduction: NoiseReductionLevel = NoiseReductionLevel.LOW,
    val ancEnabled: Boolean = false,
    val ancStrength: Float = 0.35f,
    val reverbPreset: ReverbPreset = ReverbPreset.OFF,
    val eqBandsDb: FloatArray = FloatArray(10) { 0f },
    val eqPresetName: String = "Flat",
    val bassBoost: Float = 0.25f,        // 0f..1f
    val trebleClarity: Float = 0.20f,    // 0f..1f
    val stereoWidth: Float = 0.35f,      // 0f..1f
    val vocalBoost: Float = 0.0f,        // 0f..1f
    val orbitSpeed: Float = 0.35f,       // 0f..1f (8D/9D rotation speed)
    val preampDb: Float = 1.0f,          // -6f..+6f
    val speed: Float = 1.0f,             // 0.5f..2.0f
    val pitch: Float = 1.0f,             // 0.7f..1.5f
    val limiterEnabled: Boolean = true,
    val fxMasterEnabled: Boolean = true
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioSettings) return false
        return spatialMode == other.spatialMode &&
            dolbyMode == other.dolbyMode &&
            noiseReduction == other.noiseReduction &&
            ancEnabled == other.ancEnabled &&
            ancStrength == other.ancStrength &&
            reverbPreset == other.reverbPreset &&
            eqBandsDb.contentEquals(other.eqBandsDb) &&
            eqPresetName == other.eqPresetName &&
            bassBoost == other.bassBoost &&
            trebleClarity == other.trebleClarity &&
            stereoWidth == other.stereoWidth &&
            vocalBoost == other.vocalBoost &&
            orbitSpeed == other.orbitSpeed &&
            preampDb == other.preampDb &&
            speed == other.speed &&
            pitch == other.pitch &&
            limiterEnabled == other.limiterEnabled &&
            fxMasterEnabled == other.fxMasterEnabled
    }

    override fun hashCode(): Int {
        var result = spatialMode.hashCode()
        result = 31 * result + eqBandsDb.contentHashCode()
        result = 31 * result + dolbyMode.hashCode()
        result = 31 * result + noiseReduction.hashCode()
        result = 31 * result + reverbPreset.hashCode()
        return result
    }
}

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uriString: String,
    val albumId: Long = -1L,
    val path: String = "",
    val folderName: String = "Music",
    val dateAddedSec: Long = 0L,
    val sizeBytes: Long = 0L,
    val isDemo: Boolean = false,
    val demoCoverKey: String = ""
) {
    val uri: Uri get() = Uri.parse(uriString)
}

data class Playlist(
    val id: String,
    val name: String,
    val songIds: MutableList<Long> = mutableListOf()
)

data class CollectionItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val coverKey: String,
    val songCount: Int,
    val songs: List<Song>
)

data class LyricLine(
    val timeMs: Long,
    val text: String
)

enum class DrawerSection(val label: String) {
    SONGS("Songs"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    FAVOURITES("Favourites"),
    RECENT("Recent History"),
    PLAYLISTS("Playlists"),
    FOLDERS("Folders"),
    AUDIO_FX("Sound & 9D FX"),
    THEMES("Themes"),
    SETTINGS("Settings")
}
