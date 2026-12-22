/*
 * Portions adapted from vLabeler's built-in oto-plus labeler:
 * https://github.com/sdercolin/vlabeler
 * Copyright 2022 sdercolin, licensed under the Apache License, Version 2.0.
 * Rewritten and modified for Clabeler's Android/Kotlin implementation.
 */

package com.utau.otomobile.core

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * UTAU oto model ported from vLabeler's built-in `oto-plus.default` labeler.
 *
 * vLabeler stores an entry as four absolute markers (fixed, preutterance, overlap, left)
 * plus start/end and a `rawRight` extra value. On mobile we keep the same UTAU-facing values
 * (left / fixed / preutterance / overlap) and store the cutoff as an absolute position while
 * remembering whether the raw right-blank should be written relative to the sample end.
 */
data class OtoEntry(
    val sample: String,
    val name: String,
    val left: Float,
    val fixed: Float,
    val preu: Float,
    val overlap: Float,
    val cutoff: Float,
    val rightRelative: Boolean = false,
    val done: Boolean = false,
) {
    val leftPos: Float get() = left
    val ovlPos: Float get() = left + overlap
    val preuPos: Float get() = left + preu
    val fixedPos: Float get() = left + fixed
    val cutoffPos: Float get() = cutoff

    /** Entry start in vLabeler: negative overlap starts before the left/offset marker. */
    val spanStart: Float get() = min(leftPos, ovlPos)
    val spanEnd: Float get() = cutoffPos

    fun markerPosition(param: OtoParam): Float = when (param) {
        OtoParam.LEFT -> leftPos
        OtoParam.OVERLAP -> ovlPos
        OtoParam.PREUTTERANCE -> preuPos
        OtoParam.FIXED -> fixedPos
        OtoParam.CUTOFF -> cutoffPos
    }

    /** Raw numeric value shown in the parameter panel, using the same getter semantics as vLabeler. */
    fun rawValue(param: OtoParam, durationMs: Float): Float = when (param) {
        OtoParam.LEFT -> left
        OtoParam.OVERLAP -> overlap
        OtoParam.PREUTTERANCE -> preu
        OtoParam.FIXED -> fixed
        OtoParam.CUTOFF -> rightBlank(durationMs)
    }

    /** Raw UTAU right-blank: >= 0 means distance from sample end, < 0 means relative to left marker. */
    fun rightBlank(durationMs: Float): Float =
        if (rightRelative) durationMs - cutoff else left - cutoff

    val progressKey: String get() = "$sample\u0000$name"
}

enum class OtoParam(
    val title: String,
    val shortLabel: String,
    val english: String,
    val description: String,
) {
    LEFT("左边界", "左", "Offset", "裁掉发音前的空白，对应 oto 的 offset"),
    OVERLAP("重叠", "重", "Overlap", "与上一音的交叉区域；负值表示提前开始"),
    PREUTTERANCE("先行发声", "先", "Preutterance", "辅音结束、元音开始的节奏基准点"),
    FIXED("固定范围", "固", "Fixed", "先行发声后到固定区结束的不拉伸区域"),
    CUTOFF("右边界", "右", "Cutoff", "原音的结束位置，正值表示距文件末尾的留白"),
}

data class SampleMeta(
    val name: String,
    val durationMs: Float,
    val sampleRate: Int = 44100,
    val channels: Int = 1,
    val bits: Int = 16,
)

enum class ProjectSource(val label: String) {
    DEMO("示例工程"),
    FOLDER("导入音源文件夹"),
    WAV("新建 WAV 工程"),
}

data class OtoProject(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val sourceType: ProjectSource,
    val folderName: String = "",
    val encoding: String = "Shift_JIS",
    val allowNegativeOverlap: Boolean = true,
    val samples: List<SampleMeta> = emptyList(),
    val entries: List<OtoEntry> = emptyList(),
) {
    val doneCount: Int get() = entries.count { it.done }
    val progress: Float get() = if (entries.isEmpty()) 0f else doneCount.toFloat() / entries.size

    fun durationOf(sampleName: String): Float = samples.firstOrNull { it.name == sampleName }?.durationMs ?: 1000f
    fun entriesOf(sampleName: String): List<OtoEntry> = entries.filter { it.sample == sampleName }

    fun replaceEntry(index: Int, entry: OtoEntry, touch: Long = System.currentTimeMillis()): OtoProject =
        copy(entries = entries.toMutableList().also { it[index] = entry }, updatedAt = touch)
}

data class ProjectSummary(
    val id: String,
    val name: String,
    val updatedAt: Long,
    val createdAt: Long,
    val sampleCount: Int,
    val entryCount: Int,
    val doneCount: Int,
    val sourceType: ProjectSource,
    val folderName: String,
) {
    val progress: Float get() = if (entryCount == 0) 0f else doneCount.toFloat() / entryCount
}

/** Geometry and constraints kept in sync with the oto-plus.default labeler. */
object OtoGeometry {
    private const val MIN_GAP = 1f

    fun normalize(entry: OtoEntry, durationMs: Float, allowNegativeOverlap: Boolean): OtoEntry {
        val dur = max(50f, durationMs)
        val fixedLeft = entry.left.coerceIn(0f, max(0f, dur - 20f))
        val cutoff = entry.cutoff.coerceIn(min(dur, fixedLeft + 20f), dur)
        val fixedLimit = max(fixedLeft, cutoff - MIN_GAP)
        val fixedPos = (fixedLeft + entry.fixed).coerceIn(fixedLeft, fixedLimit)
        val ovlMin = if (allowNegativeOverlap) 0f else fixedLeft
        val ovlPos = (fixedLeft + entry.overlap).coerceIn(ovlMin, max(ovlMin, fixedPos))
        val preuPos = (fixedLeft + entry.preu).coerceIn(fixedLeft, max(fixedLeft, fixedPos))
        return entry.copy(
            left = fixedLeft,
            cutoff = cutoff,
            overlap = ovlPos - fixedLeft,
            fixed = fixedPos - fixedLeft,
            preu = preuPos - fixedLeft,
        )
    }

    /** Moves one marker while preserving the other absolute marker positions. */
    fun moveMarker(
        entry: OtoEntry,
        param: OtoParam,
        newPosition: Float,
        durationMs: Float,
        allowNegativeOverlap: Boolean,
    ): OtoEntry {
        val dur = max(50f, durationMs)
        return when (param) {
            OtoParam.LEFT -> {
                val upper = min(
                    min(entry.preuPos, entry.fixedPos),
                    if (allowNegativeOverlap) entry.cutoffPos - MIN_GAP else min(entry.ovlPos, entry.cutoffPos - MIN_GAP),
                ).coerceAtLeast(0f)
                val newLeft = newPosition.coerceIn(0f, upper)
                entry.copy(
                    left = newLeft,
                    preu = (entry.preuPos - newLeft).coerceAtLeast(0f),
                    fixed = (entry.fixedPos - newLeft).coerceAtLeast(0f),
                    overlap = entry.ovlPos - newLeft,
                )
            }

            OtoParam.OVERLAP -> {
                val lo = if (allowNegativeOverlap) 0f else entry.leftPos
                val hi = max(lo, entry.fixedPos)
                val ovlPos = newPosition.coerceIn(lo, hi)
                entry.copy(overlap = ovlPos - entry.leftPos)
            }

            OtoParam.PREUTTERANCE -> {
                val hi = max(entry.leftPos, entry.fixedPos)
                val preuPos = newPosition.coerceIn(entry.leftPos, hi)
                entry.copy(preu = preuPos - entry.leftPos)
            }

            OtoParam.FIXED -> {
                val lo = max(entry.leftPos, max(entry.preuPos, entry.ovlPos))
                val hi = max(lo, entry.cutoffPos - MIN_GAP)
                val fixedPos = newPosition.coerceIn(lo, hi)
                entry.copy(fixed = fixedPos - entry.leftPos)
            }

            OtoParam.CUTOFF -> {
                val lo = min(dur, max(entry.leftPos, max(entry.fixedPos, entry.ovlPos)) + MIN_GAP)
                val cutoff = newPosition.coerceIn(lo, dur)
                entry.copy(cutoff = cutoff, rightRelative = false)
            }
        }
    }

    /**
     * Translates every marker by the same millisecond delta while keeping relative spacing.
     * Used by the editor's "lock all annotation lines to preutterance parent" switch.
     */
    fun translateMarkers(
        entry: OtoEntry,
        deltaMs: Float,
        durationMs: Float,
        allowNegativeOverlap: Boolean,
    ): OtoEntry {
        val dur = max(50f, durationMs)
        val lo = max(-entry.leftPos, if (allowNegativeOverlap) -entry.ovlPos else -entry.leftPos)
        val hi = dur - entry.cutoffPos
        val delta = deltaMs.coerceIn(lo, max(lo, hi))
        if (delta == 0f) return entry
        return entry.copy(
            left = entry.left + delta,
            cutoff = entry.cutoff + delta,
        )
    }

    /** Applies an exact numeric value typed in the parameter editor. */
    fun setRawValue(
        entry: OtoEntry,
        param: OtoParam,
        raw: Float,
        durationMs: Float,
        allowNegativeOverlap: Boolean,
    ): OtoEntry = when (param) {
        OtoParam.LEFT -> moveMarker(entry, param, raw, durationMs, allowNegativeOverlap)
        OtoParam.OVERLAP -> moveMarker(entry, param, entry.leftPos + raw, durationMs, allowNegativeOverlap)
        OtoParam.PREUTTERANCE -> moveMarker(entry, param, entry.leftPos + raw, durationMs, allowNegativeOverlap)
        OtoParam.FIXED -> moveMarker(entry, param, entry.leftPos + raw, durationMs, allowNegativeOverlap)
        OtoParam.CUTOFF -> {
            // vLabeler right-setter: negative value = cutoff relative to left, non-negative = distance to sample end.
            val duration = max(50f, durationMs)
            val target = if (raw < 0f) entry.leftPos - raw else duration - raw
            val lo = min(duration, max(entry.leftPos, max(entry.fixedPos, entry.ovlPos)) + MIN_GAP)
            val cutoff = target.coerceIn(lo, duration)
            if (raw < 0f) entry.copy(cutoff = cutoff, rightRelative = false)
            else entry.copy(cutoff = cutoff, rightRelative = true)
        }
    }

    fun formatMs(value: Float, digits: Int = 1): String {
        val rounded = (value * 10f).roundToInt() / 10f
        val intPart = rounded.toInt()
        val tenth = abs(((rounded - intPart) * 10).roundToInt())
        return if (tenth == 0) "$intPart ms" else "$intPart.$tenth ms"
    }

    fun formatSignedMs(value: Float): String = (if (value > 0f) "+" else "") + formatMs(value)
}

data class ParsedOtoLine(
    val sample: String,
    val name: String,
    val left: Float,
    val fixed: Float,
    val right: Float,
    val preu: Float,
    val overlap: Float,
    val lineNumber: Int,
)

data class OtoParseResult(
    val entries: List<ParsedOtoLine> = emptyList(),
    val skippedLines: List<Int> = emptyList(),
)

object OtoParser {
    // Same extraction pattern and variable order as vLabeler's oto-plus.default labeler.
    private val pattern = Regex("^(.*)=(.*),(.*),(.*),(.*),(.*),(.*)$")

    fun parseLines(text: String): OtoParseResult {
        val entries = mutableListOf<ParsedOtoLine>()
        val skipped = mutableListOf<Int>()
        val lines = text.removePrefix("\uFEFF").split('\n')
        lines.forEachIndexed { index, rawLine ->
            val line = rawLine.trimEnd('\r')
            if (line.isBlank()) return@forEachIndexed
            val match = pattern.matchEntire(line)
            if (match == null) {
                skipped += index + 1
                return@forEachIndexed
            }
            val g = match.groupValues
            val sample = g[1]
            if (sample.isBlank()) {
                skipped += index + 1
                return@forEachIndexed
            }
            val name = g[2].ifEmpty { sample.substringBeforeLast('.') }
            val left = g[3].toFloatOrNull() ?: 0f
            val fixed = (g[4].toFloatOrNull() ?: 0f).coerceAtLeast(0f)
            val right = g[5].toFloatOrNull() ?: 0f
            val preu = (g[6].toFloatOrNull() ?: 0f).coerceAtLeast(0f)
            val overlap = g[7].toFloatOrNull() ?: 0f
            entries += ParsedOtoLine(sample, name, left, fixed, right, preu, overlap, index + 1)
        }
        return OtoParseResult(entries, skipped)
    }

    /**
     * Converts parsed oto lines to mobile entries.
     * Mirrors vLabeler's parser.js:
     *   right < 0  -> end = left - right (absolute cutoff)
     *   right >= 0 -> end relative to sample end (needSync)
     */
    fun toEntries(
        parsed: List<ParsedOtoLine>,
        durations: Map<String, Float>,
        allowNegativeOverlap: Boolean,
    ): Pair<List<OtoEntry>, List<ParsedOtoLine>> {
        val entries = mutableListOf<OtoEntry>()
        val lost = mutableListOf<ParsedOtoLine>()
        parsed.forEach { line ->
            val duration = durations[line.sample]
            if (duration == null) {
                lost += line
                return@forEach
            }
            val rightRelative = line.right >= 0f
            val cutoff = if (rightRelative) duration - line.right else line.left - line.right
            val e = OtoEntry(
                sample = line.sample,
                name = line.name,
                left = line.left,
                fixed = line.fixed,
                preu = line.preu,
                overlap = line.overlap,
                cutoff = cutoff,
                rightRelative = rightRelative,
            )
            entries += OtoGeometry.normalize(e, duration, allowNegativeOverlap)
        }
        return entries to lost
    }
}

object OtoWriter {
    fun formatNumber(value: Float): String {
        val rounded = (value * 100f).roundToInt() / 100f
        if (rounded == 0f) return "0.0"
        var s = java.math.BigDecimal(rounded.toString()).stripTrailingZeros().toPlainString()
        if (!s.contains('.')) s += ".0"
        return s
    }

    fun buildText(project: OtoProject): String {
        val durations = project.samples.associate { it.name to it.durationMs }
        return project.entries.joinToString("\n") { entry ->
            val duration = durations[entry.sample] ?: 1000f
            val right = entry.rightBlank(duration)
            "${entry.sample}=${entry.name},${formatNumber(entry.left)},${formatNumber(entry.fixed)}," +
                "${formatNumber(right)},${formatNumber(entry.preu)},${formatNumber(entry.overlap)}"
        }
    }
}

data class DecodedText(val text: String, val encoding: String)

object OtoEncoding {
    const val AUTO = "自动"
    const val UTF8 = "UTF-8"
    const val SHIFT_JIS = "Shift_JIS"
    const val GBK = "GBK"
    val choices = listOf(AUTO, SHIFT_JIS, UTF8, GBK)

    private fun charsetOf(name: String): Charset = when (name.uppercase()) {
        "UTF-8", "UTF8" -> StandardCharsets.UTF_8
        "GBK", "GB18030" -> Charset.forName("GBK")
        else -> Charset.forName("Shift_JIS")
    }

    private fun strictDecode(bytes: ByteArray, charset: Charset): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun isAscii(bytes: ByteArray): Boolean = bytes.all { it.toInt() and 0xFF < 0x80 }

    private fun score(text: String, shiftJis: Boolean): Int {
        var score = 0
        text.forEach { c ->
            when {
                c == '\uFFFD' -> score -= 20
                c.code in 0xFF61..0xFF9F -> score -= if (shiftJis) 1 else 3 // stray half-width kana
                c.code in 0x3040..0x30FF -> score += if (shiftJis) 4 else -1 // kana strongly suggests SJIS
                c.code in 0x4E00..0x9FFF -> score += 1
                c.code < 0x20 && c != '\n' && c != '\r' && c != '\t' -> score -= 5
            }
        }
        return score
    }

    /** Auto-detection follows vLabeler's default of Shift-JIS, but recognises UTF-8 and GBK files. */
    fun decode(bytes: ByteArray, forced: String = AUTO): DecodedText {
        if (forced != AUTO && forced.isNotBlank()) {
            val cs = charsetOf(forced)
            return DecodedText(strictDecode(bytes, cs) ?: String(bytes, cs), encodingName(cs))
        }
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return DecodedText(String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8), UTF8)
        }
        if (isAscii(bytes)) return DecodedText(String(bytes, StandardCharsets.US_ASCII), SHIFT_JIS)

        val utf8 = strictDecode(bytes, StandardCharsets.UTF_8)
        if (utf8 != null) return DecodedText(utf8, UTF8)

        val sjisCs = charsetOf(SHIFT_JIS)
        val gbkCs = charsetOf(GBK)
        val sjis = strictDecode(bytes, sjisCs)
        val gbk = strictDecode(bytes, gbkCs)
        return when {
            sjis != null && gbk != null -> {
                if (score(gbk, false) > score(sjis, true) + 2) DecodedText(gbk, GBK)
                else DecodedText(sjis, SHIFT_JIS)
            }
            sjis != null -> DecodedText(sjis, SHIFT_JIS)
            gbk != null -> DecodedText(gbk, GBK)
            else -> DecodedText(String(bytes, sjisCs), SHIFT_JIS)
        }
    }

    private fun encodingName(cs: Charset): String = when (cs.name().uppercase()) {
        "UTF-8" -> UTF8
        "GBK" -> GBK
        else -> SHIFT_JIS
    }

    data class EncodedOto(val bytes: ByteArray, val encodingUsed: String, val fallback: Boolean)

    /** Encodes with the requested charset; falls back to UTF-8 if a character cannot be represented. */
    fun encode(text: String, preferred: String): EncodedOto {
        val wanted = if (preferred == AUTO) SHIFT_JIS else preferred
        val cs = charsetOf(wanted)
        return try {
            val encoder = cs.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val buffer = encoder.encode(java.nio.CharBuffer.wrap(text))
            val out = ByteArray(buffer.remaining())
            buffer.get(out)
            EncodedOto(out, encodingName(cs), false)
        } catch (_: CharacterCodingException) {
            EncodedOto(text.toByteArray(StandardCharsets.UTF_8), UTF8, true)
        }
    }
}

object DemoOtoFactory {
    fun defaultEntry(sample: String, durationMs: Float, index: Int = 0): OtoEntry {
        val dur = max(300f, durationMs)
        val left = min(80f, dur * 0.08f)
        val fixedPos = min(dur - 100f, left + 260f).coerceAtLeast(left + 60f)
        // Keep the default right boundary close after the fixed range so a fresh
        // entry starts as a compact, usable region instead of spanning the whole WAV.
        val cutoff = min(dur, fixedPos + 130f)
        val preuPos = min(fixedPos, left + 170f)
        val ovlPos = min(fixedPos, left + 55f)
        return OtoGeometry.normalize(
            OtoEntry(
                sample = sample,
                name = sample.substringBeforeLast('.'),
                left = left,
                fixed = fixedPos - left,
                preu = preuPos - left,
                overlap = ovlPos - left,
                cutoff = cutoff,
                rightRelative = false,
                done = false,
            ),
            dur,
            true,
        )
    }
}