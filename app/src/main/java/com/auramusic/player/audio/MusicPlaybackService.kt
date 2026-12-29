package com.auramusic.player.audio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.auramusic.player.AuraApp
import com.auramusic.player.model.AudioSettings
import com.auramusic.player.ui.MainActivity

/**
 * Rock-solid foreground Media3 playback service hosting ExoPlayer wired directly to
 * [AuraDspAudioProcessor] so EVERY sound effect works seamlessly in foreground,
 * background, screen-off, lock-screen, and Bluetooth headset modes.
 */
@UnstableApi
class MusicPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private lateinit var ancController: AncController
    private val mainHandler = Handler(Looper.getMainLooper())
    private var consecutiveErrors = 0

    private var sleepTimerRunnable: Runnable? = null
    @Volatile private var sleepTimerEndMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        val dspProcessor = AuraDspAudioProcessor()
        dspProcessorRef = dspProcessor
        ancController = AncController(this)

        val settings = AuraApp.instance.prefs.loadAudioSettings()
        dspProcessor.applySettings(settings)

        // Custom RenderersFactory injecting AuraDspAudioProcessor into the audio pipeline
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf<AudioProcessor>(dspProcessor))
                    .setEnableFloatOutput(false) // Guaranteed 16-bit PCM compatibility for DSP across all SoCs
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true) // Auto audio focus handling (calls/alarms!)
            .setHandleAudioBecomingNoisy(true)          // Auto pause on headphone unplug!
            .setWakeMode(C.WAKE_MODE_LOCAL)             // Zero stutter when screen turns off!
            .build()

        player.playbackParameters = PlaybackParameters(settings.speed, settings.pitch)

        // Restore shuffle/repeat prefs
        val prefs = AuraApp.instance.prefs
        player.shuffleModeEnabled = prefs.shuffleEnabled
        player.repeatMode = when (prefs.repeatMode) {
            1 -> Player.REPEAT_MODE_ALL
            2 -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }

        // Crash-proof error recovery: skip corrupt/missing track automatically
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                consecutiveErrors++
                if (consecutiveErrors <= 3 && player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                } else {
                    consecutiveErrors = 0
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    consecutiveErrors = 0
                    val current = AuraApp.instance.prefs.loadAudioSettings()
                    if (current.ancEnabled && !ancController.isRunning()) {
                        ancController.setStrength(current.ancStrength)
                        ancController.start()
                    }
                } else {
                    VisualizerBridge.isActive = false
                    if (ancController.isRunning()) {
                        ancController.stop()
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                val id = mediaItem?.mediaId?.toLongOrNull() ?: return
                AuraApp.instance.prefs.lastSongId = id
                AuraApp.instance.prefs.recordPlayed(id)
                if (sleepAfterTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    sleepAfterTrack = false
                    player.pause()
                }
            }
        })

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .build()
    }

    fun applyAudioSettings(settings: AudioSettings): String {
        dspProcessorRef?.applySettings(settings)
        try {
            player.playbackParameters = PlaybackParameters(
                settings.speed.coerceIn(0.5f, 2.0f),
                settings.pitch.coerceIn(0.7f, 1.5f)
            )
        } catch (_: Throwable) {
            // Keep running smoothly on devices limiting pitch range
        }
        return if (settings.ancEnabled) {
            ancController.setStrength(settings.ancStrength)
            ancController.start()
        } else {
            ancController.stop()
            "ANC Off"
        }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        val delayMs = minutes * 60_000L
        sleepTimerEndMs = System.currentTimeMillis() + delayMs
        val runnable = Runnable {
            try {
                player.pause()
            } catch (_: Throwable) {}
            sleepTimerEndMs = 0L
        }
        sleepTimerRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    fun setSleepEndOfTrack(enabled: Boolean) {
        cancelSleepTimer()
        sleepAfterTrack = enabled
    }

    fun cancelSleepTimer() {
        sleepTimerRunnable?.let { mainHandler.removeCallbacks(it) }
        sleepTimerRunnable = null
        sleepTimerEndMs = 0L
        sleepAfterTrack = false
    }

    fun getSleepRemainingMs(): Long {
        val rem = sleepTimerEndMs - System.currentTimeMillis()
        return if (rem > 0) rem else 0L
    }

    var sleepAfterTrack: Boolean = false
        private set

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing if music is active; stop cleanly if paused
        val p = mediaSession?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        cancelSleepTimer()
        ancController.stop()
        mediaSession?.run {
            try {
                player.release()
                release()
            } catch (_: Throwable) {}
        }
        mediaSession = null
        dspProcessorRef = null
        activeInstance = null
        VisualizerBridge.isActive = false
        super.onDestroy()
    }

    companion object {
        @Volatile var dspProcessorRef: AuraDspAudioProcessor? = null
        @Volatile var activeInstance: MusicPlaybackService? = null
    }
}
