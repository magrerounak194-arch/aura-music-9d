package com.auramusic.player.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Lock-free bridge pushing real-time audio waveform, band energy, stereo RMS,
 * and 8D/9D orbital angle from the DSP thread directly to the 60fps UI visualizers.
 * Never throws and never requires RECORD_AUDIO permission.
 */
object VisualizerBridge {
    const val WAVE_POINTS = 64
    const val BAND_COUNT = 24

    val waveform = FloatArray(WAVE_POINTS)
    val bands = FloatArray(BAND_COUNT)

    @Volatile var rmsLeft: Float = 0f
    @Volatile var rmsRight: Float = 0f
    @Volatile var bassEnergy: Float = 0f
    @Volatile var midEnergy: Float = 0f
    @Volatile var highEnergy: Float = 0f
    @Volatile var orbitPhaseRad: Float = 0f
    @Volatile var counterOrbitRad: Float = 0f
    @Volatile var isActive: Boolean = false
    @Volatile var frameStamp: Long = 0L

    fun decay() {
        rmsLeft *= 0.86f
        rmsRight *= 0.86f
        bassEnergy *= 0.86f
        midEnergy *= 0.86f
        highEnergy *= 0.86f
        for (i in 0 until WAVE_POINTS) waveform[i] *= 0.85f
        for (i in 0 until BAND_COUNT) bands[i] *= 0.84f
    }
}

/**
 * Double-precision Direct Form II Transposed Biquad Filter (RBJ Audio EQ Cookbook).
 * Guarantees zero quantization hiss and stable coefficients across all sample rates.
 */
class BiquadFilter {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1L = 0.0
    private var z2L = 0.0
    private var z1R = 0.0
    private var z2R = 0.0

    fun resetState() {
        z1L = 0.0; z2L = 0.0; z1R = 0.0; z2R = 0.0
    }

    fun setPeaking(sampleRate: Double, freq: Double, gainDb: Double, q: Double = 1.41) {
        val f = freq.coerceIn(20.0, sampleRate * 0.45)
        if (abs(gainDb) < 0.05) {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val invA0 = 1.0 / (1.0 + alpha / a)
        b0 = (1.0 + alpha * a) * invA0
        b1 = (-2.0 * cosW0) * invA0
        b2 = (1.0 - alpha * a) * invA0
        a1 = (-2.0 * cosW0) * invA0
        a2 = (1.0 - alpha / a) * invA0
    }

    fun setLowShelf(sampleRate: Double, freq: Double, gainDb: Double, slope: Double = 0.9) {
        val f = freq.coerceIn(20.0, sampleRate * 0.45)
        if (abs(gainDb) < 0.05) {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
        val invA0 = 1.0 / a0
        b0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)) * invA0
        b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)) * invA0
        b2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)) * invA0
        a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0)) * invA0
        a2 = ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) * invA0
    }

    fun setHighShelf(sampleRate: Double, freq: Double, gainDb: Double, slope: Double = 0.9) {
        val f = freq.coerceIn(20.0, sampleRate * 0.45)
        if (abs(gainDb) < 0.05) {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            return
        }
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
        val invA0 = 1.0 / a0
        b0 = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)) * invA0
        b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)) * invA0
        b2 = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)) * invA0
        a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0)) * invA0
        a2 = ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) * invA0
    }

    fun setLowPass(sampleRate: Double, freq: Double, q: Double = 0.707) {
        val f = freq.coerceIn(100.0, sampleRate * 0.48)
        val w0 = 2.0 * PI * f / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val invA0 = 1.0 / (1.0 + alpha)
        b0 = ((1.0 - cosW0) * 0.5) * invA0
        b1 = (1.0 - cosW0) * invA0
        b2 = ((1.0 - cosW0) * 0.5) * invA0
        a1 = (-2.0 * cosW0) * invA0
        a2 = (1.0 - alpha) * invA0
    }

    fun setHighPass(sampleRate: Double, freq: Double, q: Double = 0.707) {
        val f = freq.coerceIn(20.0, sampleRate * 0.45)
        val w0 = 2.0 * PI * f / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val invA0 = 1.0 / (1.0 + alpha)
        b0 = ((1.0 + cosW0) * 0.5) * invA0
        b1 = (-(1.0 + cosW0)) * invA0
        b2 = ((1.0 + cosW0) * 0.5) * invA0
        a1 = (-2.0 * cosW0) * invA0
        a2 = (1.0 - alpha) * invA0
    }

    fun processLeft(x: Double): Double {
        val y = b0 * x + z1L
        z1L = b1 * x - a1 * y + z2L
        z2L = b2 * x - a2 * y
        return y
    }

    fun processRight(x: Double): Double {
        val y = b0 * x + z1R
        z1R = b1 * x - a1 * y + z2R
        z2R = b2 * x - a2 * y
        return y
    }
}

/**
 * Pure Kotlin real-time stereo DSP core (independent of Media3 so it can be
 * thoroughly JUnit-tested on the JVM). Zero heap allocations per sample!
 */
class AuraDspCore {
    var sampleRate: Double = 44100.0
        private set

    // Preallocated filter banks
    private val eqFilters = Array(10) { BiquadFilter() }
    private val bassShelf = BiquadFilter()
    private val trebleShelf = BiquadFilter()
    private val vocalPeak = BiquadFilter()
    private val humFilter = BiquadFilter()
    private val hissFilter = BiquadFilter()
    private val bassSplitLp = BiquadFilter()

    // Spatial Haas + multi-tap delay buffer (power of 2 for fast bitmask wrap)
    private val delayMask = 32767 // 32768 samples (~740ms @ 44.1kHz)
    private val delayL = FloatArray(delayMask + 1)
    private val delayR = FloatArray(delayMask + 1)
    private var delayWriteIdx = 0

    // Schroeder reverb comb buffers
    private val combLengths = intArrayOf(1557, 1617, 1491, 1422)
    private val combL = Array(4) { FloatArray(combLengths[it]) }
    private val combR = Array(4) { FloatArray(combLengths[it] + 23) }
    private val combIdxL = IntArray(4)
    private val combIdxR = IntArray(4)
    private val combLpL = FloatArray(4)
    private val combLpR = FloatArray(4)

    // Smooth envelopes & LFO phases
    private var gateEnv = 1.0
    private var orbitPhase = 0.0
    private var counterPhase = 0.0
    private var depthPhase = 0.0
    private var visWritePos = 0
    private var visDecimCounter = 0

    // Cached parameters updated safely when AudioSettings changes
    @Volatile var fxMasterEnabled: Boolean = true
    @Volatile var spatialModeId: String = "3d"
    @Volatile var dolbyModeId: String = "music"
    @Volatile var noiseReductionId: String = "low"
    @Volatile var gateThreshold: Double = 0.0025
    @Volatile var reverbWet: Double = 0.0
    @Volatile var reverbFeedback: Double = 0.0
    @Volatile var stereoWidth: Double = 0.35
    @Volatile var vocalBoost: Double = 0.0
    @Volatile var orbitSpeed: Double = 0.35
    @Volatile var preampGain: Double = 1.12
    @Volatile var limiterEnabled: Boolean = true

    private var eqBandGains = DoubleArray(10)
    private var bassBoostDb = 2.0
    private var trebleClarityDb = 1.5
    private var hissRolloffHz = 16800.0
    private var dirtyFilters = true

    fun configure(sr: Int) {
        sampleRate = sr.coerceAtLeast(8000).toDouble()
        reset()
        dirtyFilters = true
    }

    fun reset() {
        eqFilters.forEach { it.resetState() }
        bassShelf.resetState()
        trebleShelf.resetState()
        vocalPeak.resetState()
        humFilter.resetState()
        hissFilter.resetState()
        bassSplitLp.resetState()
        delayL.fill(0f)
        delayR.fill(0f)
        for (i in 0 until 4) {
            combL[i].fill(0f)
            combR[i].fill(0f)
            combIdxL[i] = 0
            combIdxR[i] = 0
            combLpL[i] = 0f
            combLpR[i] = 0f
        }
        gateEnv = 1.0
        delayWriteIdx = 0
    }

    fun updateParams(
        fxMaster: Boolean,
        spatialId: String,
        dolbyId: String,
        nrId: String,
        nrThreshold: Float,
        nrRolloffHz: Double,
        reverbWetMix: Float,
        reverbFb: Float,
        eqBandsDb: FloatArray,
        bassBoost: Float,
        trebleClarity: Float,
        width: Float,
        vocal: Float,
        orbitSpd: Float,
        preampDb: Float,
        limiter: Boolean
    ) {
        fxMasterEnabled = fxMaster
        spatialModeId = spatialId
        dolbyModeId = dolbyId
        noiseReductionId = nrId
        gateThreshold = nrThreshold.toDouble()
        hissRolloffHz = nrRolloffHz
        reverbWet = reverbWetMix.toDouble()
        reverbFeedback = reverbFb.toDouble()
        for (i in 0 until min(10, eqBandsDb.size)) {
            eqBandGains[i] = eqBandsDb[i].toDouble().coerceIn(-12.0, 12.0)
        }
        bassBoostDb = bassBoost.toDouble().coerceIn(0.0, 1.0) * 9.5
        trebleClarityDb = trebleClarity.toDouble().coerceIn(0.0, 1.0) * 7.5
        stereoWidth = width.toDouble().coerceIn(0.0, 1.0)
        vocalBoost = vocal.toDouble().coerceIn(0.0, 1.0)
        orbitSpeed = orbitSpd.toDouble().coerceIn(0.0, 1.0)
        preampGain = 10.0.pow(preampDb.toDouble().coerceIn(-6.0, 6.0) / 20.0)
        limiterEnabled = limiter
        dirtyFilters = true
    }

    private fun rebuildFiltersIfNeeded() {
        if (!dirtyFilters) return
        dirtyFilters = false

        val freqs = doubleArrayOf(
            31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0
        )
        // Dolby Atmos preset tonal shaping layered subtly on top of user EQ
        val dolbyLow = when (dolbyModeId) {
            "music" -> 1.8; "movie" -> 3.8; "dynamic" -> 3.2; "voice" -> -1.5; "concert" -> 2.4; else -> 0.0
        }
        val dolbyMid = when (dolbyModeId) {
            "voice" -> 4.2; "music" -> 0.6; "dynamic" -> 1.4; else -> 0.0
        }
        val dolbyHigh = when (dolbyModeId) {
            "music" -> 1.8; "movie" -> 2.2; "dynamic" -> 3.0; "voice" -> 2.8; "concert" -> 3.2; else -> 0.0
        }

        for (i in 0 until 10) {
            eqFilters[i].setPeaking(sampleRate, freqs[i], eqBandGains[i], q = 1.35)
        }
        bassShelf.setLowShelf(sampleRate, 92.0, bassBoostDb + dolbyLow)
        trebleShelf.setHighShelf(sampleRate, 6200.0, trebleClarityDb + dolbyHigh)
        vocalPeak.setPeaking(sampleRate, 2100.0, vocalBoost * 6.5 + dolbyMid, q = 1.05)
        humFilter.setHighPass(sampleRate, if (noiseReductionId == "off") 20.0 else 48.0, q = 0.707)
        hissFilter.setLowPass(sampleRate, hissRolloffHz, q = 0.707)
        bassSplitLp.setLowPass(sampleRate, 150.0, q = 0.707)
    }

    /**
     * Process an interleaved stereo pair in-place and write directly to [outPair].
     * Also returns left/right output in [outPair] (size >= 2).
     */
    fun processStereoSample(inL: Float, inR: Float, outPair: FloatArray) {
        if (!fxMasterEnabled) {
            outPair[0] = inL
            outPair[1] = inR
            tapVisualizer(inL, inR)
            return
        }

        rebuildFiltersIfNeeded()

        var l = inL.toDouble()
        var r = inR.toDouble()

        // 1. Noise Reduction: gentle sub-hum highpass + ultrasonic hiss rolloff + smooth gate
        if (noiseReductionId != "off") {
            l = humFilter.processLeft(l)
            r = humFilter.processRight(r)
            l = hissFilter.processLeft(l)
            r = hissFilter.processRight(r)
            val peak = max(abs(l), abs(r))
            val target = if (peak < gateThreshold) 0.18 else 1.0
            val coeff = if (target > gateEnv) 0.015 else 0.0008
            gateEnv += (target - gateEnv) * coeff
            l *= gateEnv
            r *= gateEnv
        }

        // 2. 10-band EQ + Bass Boost + Treble Crystal Clarity + Vocal Presence
        for (i in 0 until 10) {
            l = eqFilters[i].processLeft(l)
            r = eqFilters[i].processRight(r)
        }
        l = bassShelf.processLeft(l)
        r = bassShelf.processRight(r)
        l = trebleShelf.processLeft(l)
        r = trebleShelf.processRight(r)
        if (vocalBoost > 0.01 || dolbyModeId == "voice") {
            l = vocalPeak.processLeft(l)
            r = vocalPeak.processRight(r)
        }

        // Save into spatial delay ring buffer
        delayL[delayWriteIdx] = l.toFloat()
        delayR[delayWriteIdx] = r.toFloat()

        // Compute effective Dolby + user stereo width
        val dolbyWidthBoost = when (dolbyModeId) {
            "music" -> 0.22; "movie" -> 0.45; "dynamic" -> 0.30; "voice" -> -0.10; "concert" -> 0.50; else -> 0.0
        }
        val widthFactor = (1.0 + stereoWidth * 0.95 + dolbyWidthBoost).coerceIn(0.65, 2.25)

        // 3. Spatial Dimension Engine: 2D / 3D / 4D / 5D / 6D / 7D / 8D / 9D
        val orbitHz = 0.07 + orbitSpeed * 0.30
        val stepRad = 2.0 * PI * orbitHz / sampleRate
        orbitPhase = (orbitPhase + stepRad) % (2.0 * PI)
        counterPhase = (counterPhase - stepRad * 1.45 + 2.0 * PI) % (2.0 * PI)
        depthPhase = (depthPhase + stepRad * 0.42) % (2.0 * PI)

        // Extract anchored mono bass for clean club/cinema punch during wide/orbit modes
        val subL = bassSplitLp.processLeft(l)
        val subR = bassSplitLp.processRight(r)
        val subMono = (subL + subR) * 0.5
        val hiL = l - subL
        val hiR = r - subR

        when (spatialModeId) {
            "2d" -> {
                val mid = (l + r) * 0.5
                val side = (l - r) * 0.5 * widthFactor.coerceAtLeast(1.25)
                l = mid + side
                r = mid - side
            }
            "3d" -> {
                val mid = (l + r) * 0.5
                val side = (l - r) * 0.5 * (widthFactor * 1.15)
                val haas = readDelayR(msToSamples(11.0)) * 0.22
                val haasR = readDelayL(msToSamples(15.0)) * 0.22
                l = mid + side + haas
                r = mid - side + haasR
            }
            "4d" -> {
                val breathe = 0.5 + 0.5 * sin(depthPhase)
                val mid = (l + r) * 0.5
                val side = (l - r) * 0.5 * (1.1 + breathe * 0.95)
                val d1 = readDelayL(msToSamples(18.0)) * (0.16 + 0.14 * breathe)
                val d2 = readDelayR(msToSamples(24.0)) * (0.16 + 0.14 * (1.0 - breathe))
                l = mid + side + d2
                r = mid - side + d1
            }
            "5d" -> {
                // 5 virtual speaker taps (L, R, C, SL, SR)
                val mid = (l + r) * 0.5 * (1.0 + vocalBoost * 0.25)
                val side = (l - r) * 0.5 * (widthFactor * 1.35)
                val sl = readDelayL(msToSamples(21.0)) * 0.28 + readDelayR(msToSamples(37.0)) * 0.16
                val sr = readDelayR(msToSamples(25.0)) * 0.28 + readDelayL(msToSamples(41.0)) * 0.16
                l = mid + side + sl
                r = mid - side + sr
            }
            "6d" -> {
                val sway = sin(depthPhase)
                val mid = (l + r) * 0.5
                val side = (l - r) * 0.5 * (1.3 + 0.5 * widthFactor)
                val tapL = readDelayR(msToSamples(17.0)) * 0.26 + readDelayL(msToSamples(43.0)) * 0.20
                val tapR = readDelayL(msToSamples(23.0)) * 0.26 + readDelayR(msToSamples(51.0)) * 0.20
                l = subMono + (hiL * 0.72 + mid * 0.18 + side * 0.35 + tapL * (0.85 + 0.25 * sway))
                r = subMono + (hiR * 0.72 + mid * 0.18 - side * 0.35 + tapR * (0.85 - 0.25 * sway))
            }
            "7d" -> {
                val mid = (l + r) * 0.5
                val side = (l - r) * 0.5 * (1.45 + 0.45 * widthFactor)
                val hallL = readDelayR(msToSamples(33.0)) * 0.24 + readDelayL(msToSamples(67.0)) * 0.19 + readDelayR(msToSamples(111.0)) * 0.12
                val hallR = readDelayL(msToSamples(39.0)) * 0.24 + readDelayR(msToSamples(73.0)) * 0.19 + readDelayL(msToSamples(123.0)) * 0.12
                l = mid + side + hallL
                r = mid - side + hallR
            }
            "8d" -> {
                // Iconic smooth 360° circular orbital audio around the head!
                val angle = orbitPhase
                val pan = sin(angle) // -1 (Left) .. +1 (Right)
                val depth = 0.78 + 0.22 * cos(angle) // front/back proximity
                val gainL = sqrt(0.5 * (1.0 - pan * 0.88)) * depth
                val gainR = sqrt(0.5 * (1.0 + pan * 0.88)) * depth
                val monoMix = (hiL + hiR) * 0.65
                val roomL = readDelayR(msToSamples(42.0)) * 0.24 + readDelayL(msToSamples(89.0)) * 0.16
                val roomR = readDelayL(msToSamples(48.0)) * 0.24 + readDelayR(msToSamples(97.0)) * 0.16
                // Keep sub-bass warm and centered so headphones feel MASSIVE, never dizzying
                l = subMono * 1.05 + monoMix * gainL + hiL * 0.22 + roomL
                r = subMono * 1.05 + monoMix * gainR + hiR * 0.22 + roomR
            }
            "9d" -> {
                // Counter-rotating 3D sphere matrix: lows anchored, mids orbit clockwise, highs counter-orbit!
                val p1 = sin(orbitPhase)
                val d1 = 0.80 + 0.20 * cos(orbitPhase)
                val p2 = sin(counterPhase)
                val d2 = 0.82 + 0.18 * cos(counterPhase)

                val gL1 = sqrt(0.5 * (1.0 - p1 * 0.85)) * d1
                val gR1 = sqrt(0.5 * (1.0 + p1 * 0.85)) * d1
                val gL2 = sqrt(0.5 * (1.0 - p2 * 0.90)) * d2
                val gR2 = sqrt(0.5 * (1.0 + p2 * 0.90)) * d2

                val sphereTapL = readDelayR(msToSamples(29.0)) * 0.25 + readDelayL(msToSamples(71.0)) * 0.18 + readDelayR(msToSamples(131.0)) * 0.12
                val sphereTapR = readDelayL(msToSamples(35.0)) * 0.25 + readDelayR(msToSamples(79.0)) * 0.18 + readDelayL(msToSamples(139.0)) * 0.12

                val body = (hiL + hiR) * 0.55
                val air = (hiL - hiR) * 0.45
                l = subMono * 1.10 + body * gL1 + (hiL * 0.45 + air) * gL2 + sphereTapL
                r = subMono * 1.10 + body * gR1 + (hiR * 0.45 - air) * gR2 + sphereTapR
            }
            else -> {
                if (dolbyModeId != "off" || stereoWidth > 0.05) {
                    val mid = (l + r) * 0.5
                    val side = (l - r) * 0.5 * widthFactor
                    l = mid + side
                    r = mid - side
                }
            }
        }

        // 4. Stereo Schroeder Comb Reverb (combined with subtle Dolby Concert/Movie room)
        val effWet = max(
            reverbWet,
            when (dolbyModeId) {
                "concert" -> 0.24; "movie" -> 0.12; "music" -> 0.06; else -> 0.0
            }
        ).coerceIn(0.0, 0.55)
        val effFb = max(
            reverbFeedback,
            when (dolbyModeId) {
                "concert" -> 0.58; "movie" -> 0.40; "music" -> 0.30; else -> 0.0
            }
        ).coerceIn(0.0, 0.80)

        if (effWet > 0.01) {
            var revL = 0f
            var revR = 0f
            val inLF = l.toFloat()
            val inRF = r.toFloat()
            val damp = 0.28f
            val fb = effFb.toFloat()
            for (c in 0 until 4) {
                val bL = combL[c]
                val iL = combIdxL[c]
                val outCL = bL[iL]
                combLpL[c] = outCL * (1f - damp) + combLpL[c] * damp
                bL[iL] = inLF + combLpL[c] * fb
                combIdxL[c] = if (iL + 1 >= bL.size) 0 else iL + 1
                revL += outCL

                val bR = combR[c]
                val iR = combIdxR[c]
                val outCR = bR[iR]
                combLpR[c] = outCR * (1f - damp) + combLpR[c] * damp
                bR[iR] = inRF + combLpR[c] * fb
                combIdxR[c] = if (iR + 1 >= bR.size) 0 else iR + 1
                revR += outCR
            }
            val dry = 1.0 - effWet * 0.38
            l = l * dry + revL * 0.25 * effWet
            r = r * dry + revR * 0.25 * effWet
        }

        // Advance spatial delay ring buffer pointer
        delayWriteIdx = (delayWriteIdx + 1) and delayMask

        // 5. Preamp Gain + True-Peak Soft Limiter (eliminates distortion/crackling!)
        l *= preampGain
        r *= preampGain
        if (limiterEnabled) {
            l = softLimit(l)
            r = softLimit(r)
        } else {
            l = l.coerceIn(-1.0, 1.0)
            r = r.coerceIn(-1.0, 1.0)
        }

        val fl = l.toFloat()
        val fr = r.toFloat()
        outPair[0] = fl
        outPair[1] = fr
        tapVisualizer(fl, fr, abs(subMono).toFloat())
    }

    private fun softLimit(x: Double): Double {
        val ax = abs(x)
        if (ax <= 0.85) return x
        return tanh(x * 0.96) * 0.985
    }

    private fun msToSamples(ms: Double): Int {
        return (sampleRate * ms * 0.001).toInt().coerceIn(1, delayMask - 1)
    }

    private fun readDelayL(offset: Int): Double {
        return delayL[(delayWriteIdx - offset) and delayMask].toDouble()
    }

    private fun readDelayR(offset: Int): Double {
        return delayR[(delayWriteIdx - offset) and delayMask].toDouble()
    }

    private fun tapVisualizer(fl: Float, fr: Float, bassHint: Float = abs((fl + fr) * 0.5f)) {
        visDecimCounter++
        if (visDecimCounter < 64) return
        visDecimCounter = 0

        val mono = ((fl + fr) * 0.5f).coerceIn(-1f, 1f)
        VisualizerBridge.waveform[visWritePos] = mono
        visWritePos = (visWritePos + 1) % VisualizerBridge.WAVE_POINTS

        val absL = abs(fl)
        val absR = abs(fr)
        VisualizerBridge.rmsLeft = VisualizerBridge.rmsLeft * 0.82f + absL * 0.18f
        VisualizerBridge.rmsRight = VisualizerBridge.rmsRight * 0.82f + absR * 0.18f
        val energy = (absL + absR) * 0.5f
        VisualizerBridge.bassEnergy = VisualizerBridge.bassEnergy * 0.80f + (bassHint.coerceIn(0f, 1f)) * 0.20f
        VisualizerBridge.midEnergy = VisualizerBridge.midEnergy * 0.82f + (energy.coerceIn(0f, 1f)) * 0.18f
        VisualizerBridge.highEnergy = VisualizerBridge.highEnergy * 0.84f + (abs(fl - fr).coerceIn(0f, 1f) * 1.4f + energy * 0.3f).coerceIn(0f, 1f) * 0.16f

        // Smooth 24-band spectrum proxy driven by real waveform differences & RMS
        val bIdx = visWritePos % VisualizerBridge.BAND_COUNT
        val delta = abs(mono - VisualizerBridge.waveform[(visWritePos - 1 + VisualizerBridge.WAVE_POINTS) % VisualizerBridge.WAVE_POINTS])
        val bandVal = when {
            bIdx < 7 -> VisualizerBridge.bassEnergy * (0.95f - bIdx * 0.04f)
            bIdx < 16 -> VisualizerBridge.midEnergy * (0.9f + (delta * 0.45f))
            else -> VisualizerBridge.highEnergy * (0.85f + delta * 0.6f)
        }.coerceIn(0.02f, 1f)
        VisualizerBridge.bands[bIdx] = VisualizerBridge.bands[bIdx] * 0.70f + bandVal * 0.30f

        VisualizerBridge.orbitPhaseRad = orbitPhase.toFloat()
        VisualizerBridge.counterOrbitRad = counterPhase.toFloat()
        VisualizerBridge.isActive = true
        VisualizerBridge.frameStamp++
    }
}
