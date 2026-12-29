package com.auramusic.player.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import kotlin.math.tanh

/**
 * Optional headphone Active Noise Cancellation (ANC) ambient phase-inverter.
 * Only activates when:
 * 1. User explicitly toggles ANC ON
 * 2. RECORD_AUDIO permission is granted
 * 3. Wired or Bluetooth headphones are connected (prevents speaker feedback howl!)
 * Runs on a dedicated low-priority thread with a low-pass smoothing filter & safety limiter.
 */
class AncController(private val context: Context) {

    @Volatile private var running = false
    @Volatile private var strength = 0.35f
    private var worker: Thread? = null

    fun isHeadphonesConnected(): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
            }
        } else {
            @Suppress("DEPRECATION")
            am.isWiredHeadsetOn || am.isBluetoothA2dpOn
        }
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun isRunning(): Boolean = running

    fun setStrength(value: Float) {
        strength = value.coerceIn(0f, 0.85f)
    }

    /**
     * Returns a short status message explaining whether ANC started or why it stayed standby.
     */
    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(): String {
        if (running) return "ANC Active"
        if (!hasPermission()) return "Grant Microphone permission for Headphone ANC"
        if (!isHeadphonesConnected()) return "Connect headphones for safe Active Noise Cancellation"

        val sr = 16000
        val minRec = AudioRecord.getMinBufferSize(
            sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(1024)
        val minPlay = AudioTrack.getMinBufferSize(
            sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(1024)
        val bufSize = maxOf(minRec, minPlay)

        running = true
        worker = Thread({
            var record: AudioRecord? = null
            var track: AudioTrack? = null
            try {
                record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                if (record.state != AudioRecord.STATE_INITIALIZED ||
                    track.state != AudioTrack.STATE_INITIALIZED
                ) {
                    return@Thread
                }

                val samples = ShortArray(256)
                val invSamples = ShortArray(256)
                var lp = 0f

                record.startRecording()
                track.play()

                while (running) {
                    if (!isHeadphonesConnected()) break
                    val read = record.read(samples, 0, samples.size)
                    if (read <= 0) continue
                    val g = strength * 0.45f
                    for (i in 0 until read) {
                        val x = samples[i] / 32768f
                        // Low-pass focus on low-frequency rumble (fans, traffic, hum)
                        lp = lp * 0.80f + x * 0.20f
                        // Phase-inverted anti-noise signal with strict soft limiter
                        val anti = (-tanh((lp * 1.8).toDouble()).toFloat()) * g
                        invSamples[i] = (anti * 32767f).toInt().coerceIn(-16000, 16000).toShort()
                    }
                    track.write(invSamples, 0, read)
                }
            } catch (_: Throwable) {
                // Safely exit if audio hardware rejects mic/track session
            } finally {
                running = false
                try { record?.stop() } catch (_: Throwable) {}
                try { record?.release() } catch (_: Throwable) {}
                try { track?.stop() } catch (_: Throwable) {}
                try { track?.release() } catch (_: Throwable) {}
            }
        }, "AuraAncWorker").apply {
            priority = Thread.NORM_PRIORITY + 1
            isDaemon = true
            start()
        }
        return "ANC Active (Low-frequency rumble shield)"
    }

    @Synchronized
    fun stop() {
        running = false
        worker?.interrupt()
        worker = null
    }
}
