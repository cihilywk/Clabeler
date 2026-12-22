package com.utau.otomobile.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class WaveEnvelope(val minValues: FloatArray, val maxValues: FloatArray) {
    val buckets: Int get() = minValues.size
    fun minAt(fraction: Float): Float = minValues[(fraction.coerceIn(0f, 0.9999f) * buckets).toInt()]
    fun maxAt(fraction: Float): Float = maxValues[(fraction.coerceIn(0f, 0.9999f) * buckets).toInt()]
}

data class WavInfo(
    val sampleRate: Int,
    val channels: Int,
    val bits: Int,
    val frames: Int,
) {
    val durationMs: Float get() = if (sampleRate <= 0) 0f else frames * 1000f / sampleRate
}

class DecodedWav(
    val sampleRate: Int,
    val samples: ShortArray,
    val channels: Int,
    val bits: Int,
) {
    val durationMs: Float get() = if (sampleRate <= 0) 0f else samples.size * 1000f / sampleRate
    val frames: Int get() = samples.size
}

/** Small WAV reader/writer supporting PCM 8/16/24/32-bit and IEEE float 32-bit, mono or multi-channel. */
object WavCodec {
    class WavFormatException(message: String) : Exception(message)

    private fun readLe32(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun readLe16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun tag(bytes: ByteArray, offset: Int): String =
        String(bytes, offset, 4, Charsets.US_ASCII)

    private data class Layout(
        val audioFormat: Int,
        val channels: Int,
        val sampleRate: Int,
        val blockAlign: Int,
        val bits: Int,
        val dataOffset: Int,
        val dataSize: Int,
    )

    private fun layout(bytes: ByteArray): Layout {
        if (bytes.size < 44) throw WavFormatException("文件过短，不是有效的 WAV")
        if (tag(bytes, 0) != "RIFF" || tag(bytes, 8) != "WAVE") throw WavFormatException("缺少 RIFF/WAVE 头")
        var pos = 12
        var fmtOffset = -1
        var fmtSize = 0
        var dataOffset = -1
        var dataSize = 0
        while (pos + 8 <= bytes.size) {
            val id = tag(bytes, pos)
            val size = readLe32(bytes, pos + 4)
            val body = pos + 8
            if (size < 0) break
            if (id == "fmt " && body + 16 <= bytes.size) {
                fmtOffset = body
                fmtSize = min(size, bytes.size - body)
            } else if (id == "data") {
                dataOffset = body
                dataSize = min(size, bytes.size - body)
                if (fmtOffset >= 0) break
            }
            val next = body.toLong() + size.toLong() + (size and 1)
            if (next <= pos || next > bytes.size) break
            pos = next.toInt()
        }
        if (fmtOffset < 0) throw WavFormatException("WAV 缺少 fmt 块")
        if (dataOffset < 0) throw WavFormatException("WAV 缺少 data 块")
        var format = readLe16(bytes, fmtOffset)
        val channels = readLe16(bytes, fmtOffset + 2).coerceAtLeast(1)
        val sampleRate = readLe32(bytes, fmtOffset + 4).let { if (it <= 0) 44100 else it }
        var blockAlign = readLe16(bytes, fmtOffset + 12)
        var bits = readLe16(bytes, fmtOffset + 14).coerceAtLeast(8)
        if (format == 0xFFFE && fmtSize >= 26) {
            format = readLe16(bytes, fmtOffset + 24)
        }
        if (blockAlign <= 0) blockAlign = channels * ((bits + 7) / 8)
        if (blockAlign <= 0) throw WavFormatException("无效的 blockAlign")
        if (dataSize <= 0) throw WavFormatException("WAV 没有音频数据")
        return Layout(format, channels, sampleRate, blockAlign, bits, dataOffset, dataSize)
    }

    fun readInfo(bytes: ByteArray): WavInfo {
        val l = layout(bytes)
        return WavInfo(l.sampleRate, l.channels, l.bits, l.dataSize / l.blockAlign)
    }

    fun decode(bytes: ByteArray): DecodedWav {
        val l = layout(bytes)
        if (l.audioFormat != 1 && l.audioFormat != 3) {
            throw WavFormatException("暂不支持此 WAV 编码（format=${l.audioFormat}）")
        }
        val bytesPerSample = max(1, (l.bits + 7) / 8)
        val frameBytes = max(l.blockAlign, bytesPerSample * l.channels)
        val frames = l.dataSize / frameBytes
        if (frames <= 0) throw WavFormatException("WAV 没有可读取的采样")
        val out = ShortArray(frames)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val base = l.dataOffset
        for (f in 0 until frames) {
            var sum = 0.0
            val frameStart = base + f * frameBytes
            for (c in 0 until l.channels) {
                val p = frameStart + c * bytesPerSample
                if (p + bytesPerSample > bytes.size) break
                val v = when {
                    l.audioFormat == 3 && l.bits == 32 -> {
                        val fv = buf.getFloat(p)
                        if (fv.isFinite()) fv.coerceIn(-1f, 1f).toDouble() else 0.0
                    }
                    l.bits == 8 -> ((bytes[p].toInt() and 0xFF) - 128) / 128.0
                    l.bits == 16 -> readLe16(bytes, p).toShort().toDouble() / 32768.0
                    l.bits == 24 -> {
                        var v24 = (bytes[p].toInt() and 0xFF) or
                            ((bytes[p + 1].toInt() and 0xFF) shl 8) or
                            ((bytes[p + 2].toInt() and 0xFF) shl 16)
                        if (v24 and 0x800000 != 0) v24 = v24 or -0x1000000
                        v24 / 8388608.0
                    }
                    l.bits >= 32 -> buf.getInt(p).toDouble() / 2147483648.0
                    else -> readLe16(bytes, p).toShort().toDouble() / 32768.0
                }
                sum += v
            }
            val avg = sum / l.channels
            out[f] = (avg * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return DecodedWav(l.sampleRate, out, l.channels, l.bits)
    }

    /** Converts mono 16-bit PCM to a minimal canonical 44-byte-header WAV. */
    fun encodePcm16(samples: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = samples.size * 2
        val out = ByteArray(44 + dataSize)
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        out[0] = 'R'.code.toByte(); out[1] = 'I'.code.toByte(); out[2] = 'F'.code.toByte(); out[3] = 'F'.code.toByte()
        buf.putInt(4, 36 + dataSize)
        out[8] = 'W'.code.toByte(); out[9] = 'A'.code.toByte(); out[10] = 'V'.code.toByte(); out[11] = 'E'.code.toByte()
        out[12] = 'f'.code.toByte(); out[13] = 'm'.code.toByte(); out[14] = 't'.code.toByte(); out[15] = ' '.code.toByte()
        buf.putInt(16, 16)
        buf.putShort(20, 1)
        buf.putShort(22, 1)
        buf.putInt(24, sampleRate)
        buf.putInt(28, sampleRate * 2)
        buf.putShort(32, 2)
        buf.putShort(34, 16)
        out[36] = 'd'.code.toByte(); out[37] = 'a'.code.toByte(); out[38] = 't'.code.toByte(); out[39] = 'a'.code.toByte()
        buf.putInt(40, dataSize)
        var p = 44
        samples.forEach {
            out[p++] = (it.toInt() and 0xFF).toByte()
            out[p++] = ((it.toInt() shr 8) and 0xFF).toByte()
        }
        return out
    }

    fun encodeFloatMono(samples: FloatArray, sampleRate: Int): ByteArray {
        val pcm = ShortArray(samples.size) { (samples[it].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort() }
        return encodePcm16(pcm, sampleRate)
    }

    fun buildEnvelope(samples: ShortArray, bucketCount: Int = 2048): WaveEnvelope {
        val buckets = max(1, bucketCount)
        val mins = FloatArray(buckets)
        val maxs = FloatArray(buckets)
        if (samples.isEmpty()) return WaveEnvelope(mins, maxs)
        for (b in 0 until buckets) {
            val from = (b.toLong() * samples.size / buckets).toInt()
            val to = max(from + 1, ((b + 1).toLong() * samples.size / buckets).toInt()).coerceAtMost(samples.size)
            var lo = 0f
            var hi = 0f
            var i = from
            while (i < to) {
                val v = samples[i] / 32768f
                if (v < lo) lo = v
                if (v > hi) hi = v
                i++
            }
            mins[b] = lo
            maxs[b] = hi
        }
        return WaveEnvelope(mins, maxs)
    }

    // ---------------------------------------------------------------------
    // Deterministic demo voicebank (synthesised locally, no third-party audio)
    // ---------------------------------------------------------------------

    private fun formantGain(freq: Double, f1: Double, f2: Double): Double {
        fun band(center: Double, width: Double): Double {
            val d = (freq - center) / width
            return exp(-0.5 * d * d)
        }
        return band(f1, 110.0) + 0.65 * band(f2, 150.0) + 0.05 * band(2700.0, 380.0) + 0.015
    }

    private fun synthesizeDemoSample(kind: String, sampleRate: Int = 44100): ShortArray {
        val random = Random(kind.hashCode())
        val totalMs = when (kind) {
            "sa" -> 1180
            "ra" -> 1080
            "ka" -> 1120
            else -> 1020
        }
        val n = totalMs * sampleRate / 1000
        val out = ShortArray(n)
        val f0Base = if (kind == "ra") 205.0 else 220.0
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val ms = t * 1000.0
            val vowelStart = when (kind) {
                "ka" -> 110.0
                "sa" -> 160.0
                "ra" -> 95.0
                else -> 18.0
            }
            val vowelEnd = totalMs - 120.0
            var value = 0.0
            if (ms >= vowelStart) {
                val attack = ((ms - vowelStart) / 22.0).coerceIn(0.0, 1.0)
                val release = ((totalMs - 55.0 - ms) / 100.0).coerceIn(0.0, 1.0)
                val env = (if (kind == "ra" && ms < vowelStart + 80) 0.72 else 1.0) * attack * release
                val vibrato = 1.0 + 0.012 * sin(2 * PI * 5.6 * (ms - vowelStart) / 1000.0)
                phase += 2 * PI * f0Base * vibrato / sampleRate
                var harmonic = 1
                while (harmonic <= 22) {
                    val freq = f0Base * harmonic
                    if (freq > sampleRate * 0.45) break
                    val gain = formantGain(freq, 820.0, 1250.0) / harmonic.toDouble().pow(0.72)
                    value += sin(phase * harmonic) * gain
                    harmonic++
                }
                value *= env * 0.42
            }
            // Consonant bursts
            when (kind) {
                "ka" -> if (ms in 28.0..112.0) {
                    val env = sin(PI * ((ms - 28.0) / 84.0)).coerceIn(0.0, 1.0)
                    value += (random.nextDouble(-1.0, 1.0) * 0.34 + sin(2 * PI * 1700 * t) * 0.10) * env
                }
                "sa" -> if (ms in 24.0..168.0) {
                    val env = sin(PI * ((ms - 24.0) / 144.0)).coerceIn(0.0, 1.0)
                    val noise = random.nextDouble(-1.0, 1.0)
                    val hp = noise - 0.72 * random.nextDouble(-1.0, 1.0)
                    value += hp * 0.27 * env
                }
                "ra" -> if (ms in 18.0..98.0) {
                    val env = sin(PI * ((ms - 18.0) / 80.0)).coerceIn(0.0, 1.0)
                    value += sin(2 * PI * f0Base * 0.5 * t) * 0.24 * env
                    value += random.nextDouble(-1.0, 1.0) * 0.035 * env
                }
                else -> if (ms < 20.0) value *= (ms / 20.0).coerceIn(0.0, 1.0)
            }
            // Gentle fade at both ends
            val edge = min(1.0, min(ms, totalMs - ms) / 8.0).coerceIn(0.0, 1.0)
            out[i] = (value * edge * 0.92).coerceIn(-1.0, 1.0).times(32767.0).roundToInt().toShort()
        }
        return out
    }

    fun synthesizeDemoSamples(): List<Pair<String, ByteArray>> {
        val sr = 44100
        return listOf("a" to "a.wav", "ka" to "ka.wav", "sa" to "sa.wav", "ra" to "ra.wav")
            .map { (kind, name) -> name to encodePcm16(synthesizeDemoSample(kind, sr), sr) }
    }
}