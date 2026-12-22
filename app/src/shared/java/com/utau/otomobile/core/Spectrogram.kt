package com.utau.otomobile.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Normalised STFT magnitude grid for the editor's spectrum-energy display.
 *
 * [values] is row-major: index = frequencyRow * columns + timeColumn.
 * Row 0 is 0 Hz and the last row is [maxFrequencyHz]; columns run left-to-right over
 * the entire sample duration in [0, 1].
 */
data class SpectrogramData(
    val columns: Int,
    val rows: Int,
    val maxFrequencyHz: Int,
    val values: FloatArray,
) {
    /**
     * Converts the grid to an opaque ARGB image in top-down order (bitmap row 0 = highest
     * frequency) using the supplied grayscale palette.
     */
    fun toArgbPixels(palette: SpectrogramPalette = SpectrogramPalettes.grayscale): IntArray {
        val out = IntArray(columns * rows)
        for (y in 0 until rows) {
            val sourceRow = rows - 1 - y
            val srcOffset = sourceRow * columns
            val dstOffset = y * columns
            for (x in 0 until columns) {
                out[dstOffset + x] = SpectrogramPalettes.colorAt(values[srcOffset + x], palette)
            }
        }
        return out
    }
}

data class SpectrogramPalette(
    val id: String,
    val name: String,
    /** ARGB colours interpolated evenly from low energy (index 0) to high energy (last). */
    val colors: List<Int>,
)

object SpectrogramPalettes {
    const val GRAYSCALE = "grayscale"

    /** Fixed neutral grayscale ramp; quietest/blank areas stay pure black. */
    val grayscale: SpectrogramPalette = SpectrogramPalette(
        id = GRAYSCALE,
        name = "灰度",
        colors = listOf(
            0xFF000000.toInt(),
            0xFF1C1C1C.toInt(),
            0xFF454545.toInt(),
            0xFF777777.toInt(),
            0xFFAEAEAE.toInt(),
            0xFFE2E2E2.toInt(),
        ),
    )

    /** Inverted neutral ramp for light mode: blank stays white, stronger energy darkens. */
    val grayscaleInverted: SpectrogramPalette = SpectrogramPalette(
        id = "grayscale_light",
        name = "灰度反色",
        colors = listOf(
            0xFFFFFFFF.toInt(),
            0xFFF4F4F4.toInt(),
            0xFFD6D6D6.toInt(),
            0xFFAAAAAA.toInt(),
            0xFF737373.toInt(),
            0xFF1E1E1E.toInt(),
        ),
    )

    val presets: List<SpectrogramPalette> = listOf(grayscale, grayscaleInverted)

    fun colorAt(value: Float, palette: SpectrogramPalette = grayscale): Int {
        val colors = palette.colors
        if (colors.isEmpty()) return 0xFF000000.toInt()
        if (colors.size == 1) return colors[0]
        // Quietest 5% (noise floor / blank regions) is pure black for every palette.
        val gated = ((value - 0.05f) / 0.95f).coerceIn(0f, 1f)
        val scaled = gated * (colors.size - 1)
        val i = floor(scaled).toInt().coerceIn(0, colors.size - 2)
        val t = (scaled - i).coerceIn(0f, 1f)
        return lerpArgb(colors[i], colors[i + 1], t)
    }

    fun sampleColors(palette: SpectrogramPalette = grayscale, count: Int = 24): List<Int> =
        List(count) { i -> colorAt(i / (count - 1f), palette) }

    private fun lerpArgb(a: Int, b: Int, t: Float): Int {
        val ar = (a ushr 16) and 0xFF
        val ag = (a ushr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b ushr 16) and 0xFF
        val bg = (b ushr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * t).roundToInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * t).roundToInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * t).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }
}

object Spectrogram {
    private const val FFT_SIZE = 1024
    private const val DYNAMIC_RANGE_DB = 62f

    fun compute(
        samples: ShortArray,
        sampleRate: Int,
        columns: Int = 384,
        rows: Int = 120,
        maxFrequencyHz: Float = 8000f,
    ): SpectrogramData? {
        if (samples.isEmpty() || sampleRate <= 0 || columns <= 1 || rows <= 1) return null
        val cols = columns.coerceAtLeast(2)
        val freqRows = rows.coerceAtLeast(2)
        val usableMaxFreq = maxFrequencyHz.coerceAtMost(sampleRate * 0.5f).coerceAtLeast(1000f)
        val n = FFT_SIZE
        val window = FloatArray(n) { i ->
            0.5f - 0.5f * cos(2.0 * PI * i / (n - 1)).toFloat()
        }
        val re = FloatArray(n)
        val im = FloatArray(n)
        val bins = n / 2 + 1
        val magnitudes = FloatArray(bins)

        // Keep raw dB values first so we can normalise against the loudest frame.
        val dbValues = FloatArray(cols * freqRows)
        var maxDb = -120f
        val total = samples.size

        for (col in 0 until cols) {
            val center = ((col + 0.5f) / cols * total).roundToInt()
            val start = center - n / 2
            for (i in 0 until n) {
                val idx = start + i
                val s = if (idx in 0 until total) samples[idx] / 32768f else 0f
                re[i] = s * window[i]
                im[i] = 0f
            }
            fft(re, im)
            for (b in 0 until bins) {
                magnitudes[b] = hypot(re[b], im[b]) * 2f / (n * 0.5f)
            }
            for (row in 0 until freqRows) {
                val freq = usableMaxFreq * row / (freqRows - 1f)
                val binF = (freq / sampleRate) * n
                val b0 = floor(binF).toInt().coerceIn(0, bins - 1)
                val b1 = (b0 + 1).coerceAtMost(bins - 1)
                val frac = (binF - b0).coerceIn(0f, 1f)
                val mag = magnitudes[b0] * (1f - frac) + magnitudes[b1] * frac
                val db = 20f * log10(mag + 1e-6f)
                dbValues[row * cols + col] = db
                if (db > maxDb) maxDb = db
            }
        }

        val floorDb = maxDb - DYNAMIC_RANGE_DB
        val values = FloatArray(cols * freqRows)
        val invRange = 1f / DYNAMIC_RANGE_DB
        for (i in values.indices) {
            val linear = ((dbValues[i] - floorDb) * invRange).coerceIn(0f, 1f)
            // Slight gamma lifts quiet harmonic detail without changing peaks.
            values[i] = linear.pow(0.82f)
        }
        return SpectrogramData(
            columns = cols,
            rows = freqRows,
            maxFrequencyHz = usableMaxFreq.roundToInt(),
            values = values,
        )
    }

    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wLenRe = cos(angle).toFloat()
            val wLenIm = sin(angle).toFloat()
            val half = len shr 1
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                for (k in 0 until half) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + half] * wRe - im[i + k + half] * wIm
                    val vIm = re[i + k + half] * wIm + im[i + k + half] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + half] = uRe - vRe
                    im[i + k + half] = uIm - vIm
                    val nextRe = wRe * wLenRe - wIm * wLenIm
                    val nextIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextRe
                    wIm = nextIm
                }
                i += len
            }
            len = len shl 1
        }
    }
}