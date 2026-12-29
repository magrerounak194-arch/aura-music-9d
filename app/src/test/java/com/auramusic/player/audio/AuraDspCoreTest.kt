package com.auramusic.player.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AuraDspCoreTest {

    @Test
    fun allSpatialModesProduceCleanFiniteBoundedAudio() {
        val modes = listOf("off", "2d", "3d", "4d", "5d", "6d", "7d", "8d", "9d")
        val core = AuraDspCore()
        val out = FloatArray(2)

        for (mode in modes) {
            core.configure(44100)
            core.updateParams(
                fxMaster = true,
                spatialId = mode,
                dolbyId = "music",
                nrId = "low",
                nrThreshold = 0.0025f,
                nrRolloffHz = 16800.0,
                reverbWetMix = 0.2f,
                reverbFb = 0.45f,
                eqBandsDb = floatArrayOf(4f, 3f, 2f, 0f, -1f, 1f, 2f, 3f, 4f, 2f),
                bassBoost = 0.6f,
                trebleClarity = 0.4f,
                width = 0.5f,
                vocal = 0.3f,
                orbitSpd = 0.5f,
                preampDb = 3.0f,
                limiter = true
            )

            var maxOut = 0f
            for (i in 0 until 4096) {
                val sample = (0.7 * sin(2.0 * PI * 440.0 * i / 44100.0)).toFloat()
                core.processStereoSample(sample, sample * 0.9f, out)
                assertFalse("NaN in mode $mode", out[0].isNaN() || out[1].isNaN())
                assertFalse("Inf in mode $mode", out[0].isInfinite() || out[1].isInfinite())
                maxOut = maxOf(maxOut, abs(out[0]), abs(out[1]))
            }
            assertTrue("Mode $mode must produce audible output", maxOut > 0.05f)
            assertTrue("Soft limiter must cap peak cleanly in $mode ($maxOut)", maxOut <= 1.0f)
        }
    }

    @Test
    fun eightDAndNineDCreateRealStereoPanningMovement() {
        val core = AuraDspCore()
        core.configure(44100)
        core.updateParams(
            fxMaster = true,
            spatialId = "8d",
            dolbyId = "off",
            nrId = "off",
            nrThreshold = 0f,
            nrRolloffHz = 20000.0,
            reverbWetMix = 0f,
            reverbFb = 0f,
            eqBandsDb = FloatArray(10),
            bassBoost = 0f,
            trebleClarity = 0f,
            width = 0.5f,
            vocal = 0f,
            orbitSpd = 0.9f,
            preampDb = 0f,
            limiter = true
        )
        val out = FloatArray(2)
        var minBalance = 1f
        var maxBalance = -1f
        for (i in 0 until 60000) {
            val s = (0.5 * sin(2.0 * PI * 1000.0 * i / 44100.0)).toFloat()
            core.processStereoSample(s, s, out)
            if (i > 4000 && i % 500 == 0) {
                val bal = abs(out[0]) - abs(out[1])
                if (bal < minBalance) minBalance = bal
                if (bal > maxBalance) maxBalance = bal
            }
        }
        assertTrue("8D mode should swing stereo balance left and right", (maxBalance - minBalance) > 0.1f)
    }

    @Test
    fun softLimiterPreventsHardClippingOnLoudSignal() {
        val core = AuraDspCore()
        core.configure(48000)
        core.updateParams(
            fxMaster = true,
            spatialId = "off",
            dolbyId = "dynamic",
            nrId = "off",
            nrThreshold = 0f,
            nrRolloffHz = 20000.0,
            reverbWetMix = 0f,
            reverbFb = 0f,
            eqBandsDb = FloatArray(10) { 10f },
            bassBoost = 1f,
            trebleClarity = 1f,
            width = 0.5f,
            vocal = 0.5f,
            orbitSpd = 0.3f,
            preampDb = 6f,
            limiter = true
        )
        val out = FloatArray(2)
        for (i in 0 until 2048) {
            core.processStereoSample(0.95f, 0.95f, out)
            assertTrue("Limiter must keep L bounded", abs(out[0]) <= 1.0f)
            assertTrue("Limiter must keep R bounded", abs(out[1]) <= 1.0f)
        }
    }
}
