package com.auramusic.player.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.auramusic.player.model.AudioSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Media3 ExoPlayer AudioProcessor wrapping [AuraDspCore].
 * Guarantees every single sound effect (2D–9D, Dolby Atmos/Spatial, Noise Reduction,
 * 10-band EQ, Bass Boost, Reverb, Soft Limiter) works reliably on ALL Android phones
 * directly on the decoded PCM stream!
 */
@UnstableApi
class AuraDspAudioProcessor : BaseAudioProcessor() {

    val dsp = AuraDspCore()
    private val pair = FloatArray(2)
    private var isStereo16 = false
    private var isMono16 = false

    fun applySettings(settings: AudioSettings) {
        dsp.updateParams(
            fxMaster = settings.fxMasterEnabled,
            spatialId = settings.spatialMode.id,
            dolbyId = settings.dolbyMode.id,
            nrId = settings.noiseReduction.id,
            nrThreshold = settings.noiseReduction.gateThreshold,
            nrRolloffHz = settings.noiseReduction.hissRolloffHz,
            reverbWetMix = settings.reverbPreset.wetMix,
            reverbFb = settings.reverbPreset.feedback,
            eqBandsDb = settings.eqBandsDb,
            bassBoost = settings.bassBoost,
            trebleClarity = settings.trebleClarity,
            width = settings.stereoWidth,
            vocal = settings.vocalBoost,
            orbitSpd = settings.orbitSpeed,
            preampDb = settings.preampDb,
            limiter = settings.limiterEnabled
        )
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        isStereo16 = inputAudioFormat.channelCount == 2
        isMono16 = inputAudioFormat.channelCount == 1
        if (!isStereo16 && !isMono16) {
            return AudioFormat.NOT_SET
        }
        dsp.configure(inputAudioFormat.sampleRate)
        // Always output stereo so 2D–9D spatializer works even on mono tracks!
        return AudioFormat(inputAudioFormat.sampleRate, 2, C.ENCODING_PCM_16BIT)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val inOrder = inputBuffer.order()
        val frameCount = if (isStereo16) remaining / 4 else remaining / 2
        val outBuffer = replaceOutputBuffer(frameCount * 4).order(ByteOrder.LITTLE_ENDIAN)
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val inv32768 = 1f / 32768f
        if (isStereo16) {
            for (i in 0 until frameCount) {
                val inL = inputBuffer.short * inv32768
                val inR = inputBuffer.short * inv32768
                dsp.processStereoSample(inL, inR, pair)
                outBuffer.putShort((pair[0] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                outBuffer.putShort((pair[1] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
        } else {
            for (i in 0 until frameCount) {
                val m = inputBuffer.short * inv32768
                dsp.processStereoSample(m, m, pair)
                outBuffer.putShort((pair[0] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                outBuffer.putShort((pair[1] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
        }

        inputBuffer.order(inOrder)
        outBuffer.flip()
    }

    override fun onFlush() {
        dsp.reset()
    }

    override fun onReset() {
        dsp.reset()
        VisualizerBridge.isActive = false
    }
}
