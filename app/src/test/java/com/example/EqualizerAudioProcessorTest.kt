package com.example

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.model.EqualizerState
import com.example.playback.EqualizerAudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

@UnstableApi
class EqualizerAudioProcessorTest {

    private fun generateMonoSinePcm16(
        frequencyHz: Double,
        sampleRate: Int,
        sampleCount: Int,
        amplitude: Double = 0.25
    ): ShortArray {
        return ShortArray(sampleCount) { i ->
            val value = amplitude * sin(2.0 * PI * frequencyHz * i / sampleRate)
            (value * 32767.0).toInt().toShort()
        }
    }

    private fun processPcm16(
        processor: EqualizerAudioProcessor,
        samples: ShortArray,
        sampleRate: Int = 48_000,
        channels: Int = 1
    ): ShortArray {
        val format = AudioProcessor.AudioFormat(sampleRate, channels, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()

        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        for (s in samples) input.putShort(s)
        input.flip()

        processor.queueInput(input)
        val out = processor.output
        val result = ShortArray(out.remaining() / 2)
        for (i in result.indices) {
            result[i] = out.short
        }
        return result
    }

    private fun rms(samples: ShortArray, skipInitial: Int = 512): Double {
        var sumSq = 0.0
        var count = 0
        for (i in skipInitial until samples.size) {
            val norm = samples[i].toDouble() / 32768.0
            sumSq += norm * norm
            count++
        }
        return sqrt(sumSq / count.coerceAtLeast(1))
    }

    @Test
    fun disabledEqualizerIsBitExactPassThrough() {
        val processor = EqualizerAudioProcessor()
        processor.updateSettings(
            EqualizerState(
                enabled = false,
                bandGainsDb = listOf(12f, 12f, 12f, 12f, 12f),
                preampDb = 6f
            )
        )
        val inputSamples = generateMonoSinePcm16(60.0, 48_000, 2048)
        val outputSamples = processPcm16(processor, inputSamples)
        assertArrayEquals(inputSamples, outputSamples)
    }

    @Test
    fun bassBoostAmplifies60HzAndCutAttenuates60Hz() {
        val sampleRate = 48_000
        val inputSamples = generateMonoSinePcm16(60.0, sampleRate, 8192, amplitude = 0.15)
        val inputRms = rms(inputSamples, skipInitial = 1024)

        val boostProcessor = EqualizerAudioProcessor()
        boostProcessor.updateSettings(
            EqualizerState(
                enabled = true,
                bandGainsDb = listOf(10f, 0f, 0f, 0f, 0f),
                preampDb = 0f
            )
        )
        val boostedRms = rms(processPcm16(boostProcessor, inputSamples, sampleRate), skipInitial = 1024)
        assertTrue(
            "Expected 60Hz boost RMS ($boostedRms) to be significantly larger than input RMS ($inputRms)",
            boostedRms > inputRms * 1.5
        )

        val cutProcessor = EqualizerAudioProcessor()
        cutProcessor.updateSettings(
            EqualizerState(
                enabled = true,
                bandGainsDb = listOf(-10f, 0f, 0f, 0f, 0f),
                preampDb = 0f
            )
        )
        val cutRms = rms(processPcm16(cutProcessor, inputSamples, sampleRate), skipInitial = 1024)
        assertTrue(
            "Expected 60Hz cut RMS ($cutRms) to be significantly smaller than input RMS ($inputRms)",
            cutRms < inputRms * 0.65
        )
    }

    @Test
    fun frequencyResponseCurveReflectsFlatAndBoostedBands() {
        val flatCurve = EqualizerAudioProcessor.computeFrequencyResponseCurve(
            bandGainsDb = listOf(0f, 0f, 0f, 0f, 0f),
            preampDb = 0f,
            pointCount = 32
        )
        assertEquals(32, flatCurve.size)
        for ((_, db) in flatCurve) {
            assertEquals(0f, db, 0.05f)
        }

        val bassCurve = EqualizerAudioProcessor.computeFrequencyResponseCurve(
            bandGainsDb = listOf(10f, 0f, 0f, 0f, 0f),
            preampDb = 0f,
            pointCount = 32
        )
        // Lowest frequency point (30 Hz) should show strong positive gain
        assertTrue("Expected positive low-frequency gain, got ${bassCurve.first().second}", bassCurve.first().second > 7f)
        // Highest frequency point (18 kHz) should remain near 0 dB
        assertTrue("Expected near-flat treble, got ${bassCurve.last().second}", kotlin.math.abs(bassCurve.last().second) < 0.5f)
    }
}
