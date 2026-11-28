package com.example.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.model.EqualizerState
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time 5-band parametric biquad AudioProcessor for Media3 ExoPlayer.
 *
 * Uses RBJ Audio EQ Cookbook filters:
 * - Band 0 (60 Hz): Low Shelf
 * - Band 1 (230 Hz): Peaking EQ
 * - Band 2 (910 Hz): Peaking EQ
 * - Band 3 (3.6 kHz): Peaking EQ
 * - Band 4 (14 kHz): High Shelf
 *
 * Keeps the processor seamlessly attached so enabling/disabling or dragging bands
 * updates audio in real time without glitches or rebuffering.
 */
@UnstableApi
class EqualizerAudioProcessor : BaseAudioProcessor() {

    private data class BiquadCoeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double
    ) {
        companion object {
            val IDENTITY = BiquadCoeffs(1.0, 0.0, 0.0, 0.0, 0.0)
        }
    }

    @Volatile
    private var enabled: Boolean = false

    @Volatile
    private var bandGainsDb: FloatArray = FloatArray(BAND_COUNT)

    @Volatile
    private var preampDb: Float = 0f

    private val settingsVersion = AtomicInteger(0)
    private var appliedVersion = -1

    // Per-band coefficients updated on the audio thread
    private var bandCoeffs: Array<BiquadCoeffs> = Array(BAND_COUNT) { BiquadCoeffs.IDENTITY }
    private var preampLinear: Double = 1.0

    // Direct Form II Transposed filter states: [band][channel]
    private var z1: Array<DoubleArray> = Array(BAND_COUNT) { DoubleArray(0) }
    private var z2: Array<DoubleArray> = Array(BAND_COUNT) { DoubleArray(0) }

    fun updateSettings(state: EqualizerState) {
        val safe = state.normalized()
        enabled = safe.enabled
        bandGainsDb = FloatArray(BAND_COUNT) { idx -> safe.bandGainsDb[idx] }
        preampDb = safe.preampDb
        settingsVersion.incrementAndGet()
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supportedEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supportedEncoding || inputAudioFormat.sampleRate <= 0 || inputAudioFormat.channelCount <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        allocateFilterState(channels)
        appliedVersion = -1
    }

    override fun onReset() {
        z1 = Array(BAND_COUNT) { DoubleArray(0) }
        z2 = Array(BAND_COUNT) { DoubleArray(0) }
        appliedVersion = -1
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)

        if (!enabled) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        if (z1[0].size != channels) {
            allocateFilterState(channels)
        }

        val currentVersion = settingsVersion.get()
        if (appliedVersion != currentVersion) {
            recomputeCoefficients(inputAudioFormat.sampleRate.toDouble())
            appliedVersion = currentVersion
        }

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> processPcm16(inputBuffer, outputBuffer, channels)
            C.ENCODING_PCM_FLOAT -> processPcmFloat(inputBuffer, outputBuffer, channels)
            else -> outputBuffer.put(inputBuffer)
        }
        outputBuffer.flip()
    }

    private fun processPcm16(input: ByteBuffer, output: ByteBuffer, channels: Int) {
        val totalSamples = input.remaining() / 2
        var channel = 0
        for (i in 0 until totalSamples) {
            val rawSample = input.short.toDouble() / 32768.0
            val processed = applyBiquadChain(rawSample, channel)
            val clamped = (softClip(processed) * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
            output.putShort(clamped)
            channel++
            if (channel == channels) channel = 0
        }
    }

    private fun processPcmFloat(input: ByteBuffer, output: ByteBuffer, channels: Int) {
        val totalSamples = input.remaining() / 4
        var channel = 0
        for (i in 0 until totalSamples) {
            val rawSample = input.float.toDouble()
            val processed = applyBiquadChain(rawSample, channel)
            output.putFloat(softClip(processed).toFloat())
            channel++
            if (channel == channels) channel = 0
        }
    }

    private fun applyBiquadChain(sample: Double, channel: Int): Double {
        var x = sample * preampLinear
        for (band in 0 until BAND_COUNT) {
            val c = bandCoeffs[band]
            val y = c.b0 * x + z1[band][channel]
            z1[band][channel] = c.b1 * x - c.a1 * y + z2[band][channel]
            z2[band][channel] = c.b2 * x - c.a2 * y
            x = y
        }
        return x
    }

    /**
     * Gentle soft-clipping limiter above ±0.90 full-scale so heavy bass boosts stay warm and musical
     * instead of harsh digital clipping.
     */
    private fun softClip(sample: Double): Double {
        return when {
            sample > 0.90 -> 0.90 + 0.10 * tanh((sample - 0.90) / 0.10)
            sample < -0.90 -> -0.90 + 0.10 * tanh((sample + 0.90) / 0.10)
            else -> sample
        }
    }

    private fun allocateFilterState(channels: Int) {
        z1 = Array(BAND_COUNT) { DoubleArray(channels) }
        z2 = Array(BAND_COUNT) { DoubleArray(channels) }
    }

    private fun recomputeCoefficients(sampleRate: Double) {
        val gains = bandGainsDb.copyOf()
        preampLinear = 10.0.pow(preampDb.toDouble() / 20.0)
        bandCoeffs = buildCoefficientsForGains(gains, sampleRate)
    }

    companion object {
        const val BAND_COUNT = 5

        private fun buildCoefficientsForGains(gainsDb: FloatArray, sampleRate: Double): Array<BiquadCoeffs> {
            val nyquistSafeMax = (sampleRate * 0.45).coerceAtLeast(1000.0)
            return Array(BAND_COUNT) { idx ->
                val gainDb = gainsDb.getOrElse(idx) { 0f }.toDouble()
                if (kotlin.math.abs(gainDb) < 0.05) {
                    BiquadCoeffs.IDENTITY
                } else {
                    val freq = EqualizerState.BAND_SPECS[idx].centerFrequencyHz
                        .toDouble()
                        .coerceIn(20.0, nyquistSafeMax)
                    when (idx) {
                        0 -> designLowShelf(freq, sampleRate, gainDb, q = 0.707)
                        BAND_COUNT - 1 -> designHighShelf(freq, sampleRate, gainDb, q = 0.707)
                        else -> designPeakingEq(freq, sampleRate, gainDb, q = 1.05)
                    }
                }
            }
        }

        private fun designPeakingEq(freqHz: Double, sampleRate: Double, gainDb: Double, q: Double): BiquadCoeffs {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val b0 = 1.0 + alpha * a
            val b1 = -2.0 * cosW0
            val b2 = 1.0 - alpha * a
            val a0 = 1.0 + alpha / a
            val a1 = -2.0 * cosW0
            val a2 = 1.0 - alpha / a

            return BiquadCoeffs(
                b0 = b0 / a0,
                b1 = b1 / a0,
                b2 = b2 / a0,
                a1 = a1 / a0,
                a2 = a2 / a0
            )
        }

        private fun designLowShelf(freqHz: Double, sampleRate: Double, gainDb: Double, q: Double): BiquadCoeffs {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            val b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            val a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha

            return BiquadCoeffs(
                b0 = b0 / a0,
                b1 = b1 / a0,
                b2 = b2 / a0,
                a1 = a1 / a0,
                a2 = a2 / a0
            )
        }

        private fun designHighShelf(freqHz: Double, sampleRate: Double, gainDb: Double, q: Double): BiquadCoeffs {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
            val b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
            val a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha

            return BiquadCoeffs(
                b0 = b0 / a0,
                b1 = b1 / a0,
                b2 = b2 / a0,
                a1 = a1 / a0,
                a2 = a2 / a0
            )
        }

        /**
         * Computes the analytical composite frequency response (in dB) across logarithmically spaced
         * frequencies from 30 Hz to 18 kHz for rendering the real-time EQ curve in the UI.
         */
        fun computeFrequencyResponseCurve(
            bandGainsDb: List<Float>,
            preampDb: Float = 0f,
            pointCount: Int = 64,
            sampleRate: Double = 48_000.0
        ): List<Pair<Float, Float>> {
            val gains = FloatArray(BAND_COUNT) { idx -> bandGainsDb.getOrElse(idx) { 0f } }
            val coeffs = buildCoefficientsForGains(gains, sampleRate)
            val minLog = ln(30.0)
            val maxLog = ln(18_000.0)

            return List(pointCount) { i ->
                val t = i.toDouble() / (pointCount - 1).coerceAtLeast(1).toDouble()
                val freqHz = kotlin.math.exp(minLog + t * (maxLog - minLog))
                val w = 2.0 * PI * freqHz / sampleRate
                val cosW = cos(w)
                val sinW = sin(w)
                val cos2W = cos(2.0 * w)
                val sin2W = sin(2.0 * w)

                var totalMagnitude = 10.0.pow(preampDb.toDouble() / 20.0)
                for (c in coeffs) {
                    val numReal = c.b0 + c.b1 * cosW + c.b2 * cos2W
                    val numImag = -c.b1 * sinW - c.b2 * sin2W
                    val denReal = 1.0 + c.a1 * cosW + c.a2 * cos2W
                    val denImag = -c.a1 * sinW - c.a2 * sin2W

                    val numMagSq = numReal * numReal + numImag * numImag
                    val denMagSq = (denReal * denReal + denImag * denImag).coerceAtLeast(1e-12)
                    totalMagnitude *= sqrt(numMagSq / denMagSq)
                }
                val responseDb = (20.0 * log10(totalMagnitude.coerceAtLeast(1e-6)))
                    .toFloat()
                    .coerceIn(-16f, 16f)
                t.toFloat() to responseDb
            }
        }
    }
}
