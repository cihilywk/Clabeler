package com.utau.otomobile

import com.utau.otomobile.core.OtoTemplates
import com.utau.otomobile.core.SampleMeta
import com.utau.otomobile.core.TemplateLanguage
import com.utau.otomobile.core.TemplateStyle
import com.utau.otomobile.core.WavCodec
import com.utau.otomobile.data.AppSettings
import com.utau.otomobile.data.FolderImportPayload
import com.utau.otomobile.data.IncomingSample
import com.utau.otomobile.data.ProjectStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OtoTemplatesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun tone(ms: Int = 500, freq: Double = 220.0, sr: Int = 44100): ByteArray {
        val n = ms * sr / 1000
        val data = ShortArray(n) { (kotlin.math.sin(2 * Math.PI * freq * it / sr) * 12000).toInt().toShort() }
        return WavCodec.encodePcm16(data, sr)
    }

    @Test
    fun allTemplatesExistAcrossLanguagesAndStyles() {
        assertEquals(12, OtoTemplates.all.size)
        assertEquals(12, OtoTemplates.all.map { it.id }.distinct().size)
        TemplateLanguage.entries.forEach { lang ->
            TemplateStyle.entries.forEach { style ->
                val id = OtoTemplates.idFor(lang, style)
                val tpl = OtoTemplates.get(id)
                assertEquals(lang, tpl.language)
                assertEquals(style, tpl.style)
                assertTrue(tpl.description.isNotBlank())
            }
        }
    }

    @Test
    fun japaneseCvConvertsRomajiAndAddsPrefixSuffixAliases() {
        val entries = OtoTemplates.generateEntries(
            listOf(SampleMeta("ka.wav", 480f), SampleMeta("kyo.wav", 520f)),
            "jp_cv",
            allowNegativeOverlap = false,
        )
        assertEquals(listOf("か", "- か", "* か", "きょ", "- きょ", "* きょ"), entries.map { it.name })
        assertTrue(entries.all { it.sample == "ka.wav" || it.sample == "kyo.wav" })
        // Default CV region stays a compact slice near the start of each sample.
        val first = entries.first()
        assertTrue(first.leftPos >= 0f && first.fixedPos > first.leftPos && first.cutoffPos <= 480f)
    }

    @Test
    fun japaneseVcvSplitsContinuousFileAndGeneratesTransitionAliases() {
        val entries = OtoTemplates.generateEntries(
            listOf(SampleMeta("_ああいあうあ.wav", 1200f)),
            "jp_vcv",
            allowNegativeOverlap = false,
        )
        assertEquals(
            listOf("- あ", "a あ", "a い", "i あ", "a う", "u あ", "a R"),
            entries.map { it.name },
        )
        // Each alias belongs to its own token segment, so fixed markers move forward.
        assertTrue(entries.first { it.name == "- あ" }.fixedPos < entries.first { it.name == "a い" }.fixedPos)
        assertTrue(entries.first { it.name == "a い" }.fixedPos < entries.last().fixedPos)
        assertTrue(entries.all { it.cutoffPos <= 1200f && it.leftPos >= 0f })
    }

    @Test
    fun chineseCvvAndCvvcCoverFinalsAndTransitions() {
        val cvv = OtoTemplates.generateEntries(
            listOf(SampleMeta("hao.wav", 620f)),
            "zh_cvv",
            allowNegativeOverlap = false,
        )
        assertEquals(listOf("hao", "- hao", "* hao", "ao R"), cvv.map { it.name })

        val cvvc = OtoTemplates.generateEntries(
            listOf(SampleMeta("zhong_guo.wav", 1000f)),
            "zh_cvvc",
            allowNegativeOverlap = false,
        )
        assertEquals(
            listOf("zhong", "guo", "- zhong", "ong g", "uo R"),
            cvvc.map { it.name },
        )
        assertTrue(cvvc.first { it.name == "guo" }.fixedPos > cvvc.first { it.name == "zhong" }.fixedPos)

        // Chinese CVVC: VC is previous final + next initial, not the whole next syllable.
        val niHao = OtoTemplates.generateEntries(
            listOf(SampleMeta("ni_hao.wav", 900f)),
            "zh_cvvc",
            allowNegativeOverlap = false,
        )
        assertEquals(listOf("ni", "hao", "- ni", "i h", "ao R"), niHao.map { it.name })

        val sinophone = OtoTemplates.generateEntries(
            listOf(SampleMeta("nv_xiao_yuan.wav", 1200f)),
            "zh_cvvc",
            allowNegativeOverlap = false,
        )
        // ü is written as v in CVVC aliases; xiao -> iao + x, yuan -> van + y.
        assertEquals(
            listOf("nv", "xiao", "yuan", "- nv", "v x", "iao y", "van R"),
            sinophone.map { it.name },
        )

        // A single-syllable recording is only a CV part; no bogus self VC alias.
        val single = OtoTemplates.generateEntries(
            listOf(SampleMeta("hao.wav", 600f)),
            "zh_cvvc",
            allowNegativeOverlap = false,
        )
        assertEquals(listOf("hao", "- hao", "* hao", "ao R"), single.map { it.name })
    }

    @Test
    fun customLanguageSplitsUnderscoreAndSpaceAndSupportsAllFourStyles() {
        // Both a_ka and "a ka" tokenize to [a, ka] and keep the literal aliases.
        val cv = OtoTemplates.generateEntries(
            listOf(SampleMeta("a_ka.wav", 800f), SampleMeta("a ka.wav", 800f)),
            "other_cv",
            allowNegativeOverlap = false,
        )
        assertEquals(listOf("a", "ka", "a", "ka"), cv.map { it.name })

        val cvv = OtoTemplates.generateEntries(
            listOf(SampleMeta("a_ka.wav", 800f)),
            "other_cvv",
            allowNegativeOverlap = false,
        )
        assertEquals(listOf("a", "ka", "- a", "a R"), cvv.map { it.name })

        val cvvc = OtoTemplates.generateEntries(
            listOf(SampleMeta("a ka.wav", 800f)),
            "other_cvvc",
            allowNegativeOverlap = false,
        )
        assertEquals(listOf("a", "ka", "- a", "a k", "a R"), cvvc.map { it.name })

        val vcv = OtoTemplates.generateEntries(
            listOf(SampleMeta("a_ka.wav", 800f)),
            "other_vcv",
            allowNegativeOverlap = false,
        )
        assertEquals(listOf("- a", "a ka", "a R"), vcv.map { it.name })
        assertTrue(vcv.first { it.name == "a ka" }.fixedPos > vcv.first { it.name == "- a" }.fixedPos)
    }

    @Test
    fun detectsLanguageFromSampleNames() {
        assertEquals(TemplateLanguage.JA, OtoTemplates.detectLanguage(listOf("_あ_い.wav", "ka.wav")))
        assertEquals(TemplateLanguage.ZH, OtoTemplates.detectLanguage(listOf("nihao.wav", "zhong_guo.wav")))
        assertEquals(TemplateLanguage.JA, OtoTemplates.detectLanguage(listOf("a.wav", "ka.wav", "sa.wav")))
    }

    @Test
    fun folderImportUsesSelectedTemplateAndKeepsExistingOtoEntries() {
        val store = ProjectStore(temp.newFolder("store"))
        val settings = AppSettings()
        val payload = FolderImportPayload(
            folderName = "jp_bank",
            samples = listOf(
                IncomingSample("ka.wav") { tone(500) },
                IncomingSample("_ああい.wav") { tone(900) },
            ),
        )
        val result = store.importFolder("模板测试", payload, settings, templateId = "jp_vcv")
        assertEquals(2, result.project.samples.size)
        val names = result.project.entries.map { it.name }
        assertTrue("- か" in names)
        assertTrue("- あ" in names)
        assertTrue("a あ" in names)
        assertTrue("a R" in names)
        assertTrue(result.notes.any { it.contains("日本語 VCV") })

        // With an existing oto.ini, template entries only fill samples that have no annotation yet.
        val oto = "ka.wav=か,10,80,120,60,20".toByteArray(Charsets.UTF_8)
        val partialPayload = FolderImportPayload(
            folderName = "mixed",
            samples = listOf(
                IncomingSample("ka.wav") { tone(500) },
                IncomingSample("sa.wav") { tone(500) },
            ),
            otoBytes = oto,
        )
        val partial = store.importFolder("补全测试", partialPayload, settings, templateId = "jp_cv")
        assertEquals(1, partial.project.entries.count { it.sample == "ka.wav" })
        assertEquals(listOf("さ", "- さ", "* さ"), partial.project.entries.filter { it.sample == "sa.wav" }.map { it.name })
    }

    @Test
    fun templateOverwriteReplacesBundledOtoAnnotationsAfterConfirmation() {
        val store = ProjectStore(temp.newFolder("store"))
        val settings = AppSettings()
        val oto = "ka.wav=か,10,80,120,60,20".toByteArray(Charsets.UTF_8)
        val payload = FolderImportPayload(
            folderName = "oto_bank",
            samples = listOf(
                IncomingSample("ka.wav") { tone(500) },
                IncomingSample("sa.wav") { tone(500) },
            ),
            otoBytes = oto,
        )

        // Default/oto mode keeps the bundled oto.ini entry exactly as-is.
        val otoMode = store.importFolder("按oto", payload, settings, templateId = null, overwriteOtoWithTemplate = false)
        assertEquals(1, otoMode.project.entries.count { it.sample == "ka.wav" })
        assertEquals("か", otoMode.project.entries.first { it.sample == "ka.wav" }.name)
        assertTrue(otoMode.notes.any { it.contains("已读取 oto.ini") })

        // Template mode with overwrite confirmed regenerates every sample from the template.
        val templateMode = store.importFolder("按模板覆盖", payload, settings, templateId = "jp_cv", overwriteOtoWithTemplate = true)
        val kaEntries = templateMode.project.entries.filter { it.sample == "ka.wav" }
        assertEquals(listOf("か", "- か", "* か"), kaEntries.map { it.name })
        assertEquals(listOf("さ", "- さ", "* さ"), templateMode.project.entries.filter { it.sample == "sa.wav" }.map { it.name })
        assertTrue(templateMode.notes.any { it.contains("覆盖") })
        assertTrue(templateMode.notes.none { it.contains("已读取 oto.ini") })
    }
}
