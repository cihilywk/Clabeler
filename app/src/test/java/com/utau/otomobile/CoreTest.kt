package com.utau.otomobile

import com.utau.otomobile.core.DecodedText
import com.utau.otomobile.core.DemoOtoFactory
import com.utau.otomobile.core.OtoEntry
import com.utau.otomobile.core.OtoEncoding
import com.utau.otomobile.core.OtoGeometry
import com.utau.otomobile.core.OtoParam
import com.utau.otomobile.core.OtoParser
import com.utau.otomobile.core.OtoWriter
import com.utau.otomobile.core.WavCodec
import com.utau.otomobile.data.AppSettings
import com.utau.otomobile.data.ClbImportPayload
import com.utau.otomobile.data.FileContentSource
import com.utau.otomobile.data.FolderImportPayload
import com.utau.otomobile.data.IncomingSample
import com.utau.otomobile.data.ProjectStore
import com.utau.otomobile.data.ZipImportPayload
import com.utau.otomobile.data.TutorialBlockType
import com.utau.otomobile.data.TutorialRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class OtoCoreTest {
    private val sampleText = """
        a.wav=a,10.0,30.0,60.0,20.5,8.0
        b.wav=ka,100.0,50.0,-660.0,25.0,-12.0
        broken line
        c.wav=,0,20,10,5,0
    """.trimIndent()

    @Test
    fun parserMatchesVlabelerOtoSemantics() {
        val parsed = OtoParser.parseLines(sampleText)
        assertEquals(3, parsed.entries.size)
        assertEquals(listOf(3), parsed.skippedLines)
        assertEquals("a.wav", parsed.entries[0].sample)
        assertEquals("a", parsed.entries[0].name)
        assertEquals("c", parsed.entries[2].name) // empty alias falls back to sample base name

        val durations = mapOf("a.wav" to 1000f, "b.wav" to 1200f, "c.wav" to 500f)
        val (entries, lost) = OtoParser.toEntries(parsed.entries, durations, allowNegativeOverlap = true)
        assertTrue(lost.isEmpty())

        val a = entries[0]
        assertTrue(a.rightRelative)
        assertEquals(940f, a.cutoffPos, 0.01f) // right >= 0: distance from sample end
        assertEquals(18f, a.ovlPos, 0.01f)
        assertEquals(30.5f, a.preuPos, 0.01f)
        assertEquals(40f, a.fixedPos, 0.01f)
        assertEquals(10f, a.spanStart, 0.01f)

        val b = entries[1]
        assertFalse(b.rightRelative)
        assertEquals(760f, b.cutoffPos, 0.01f) // right < 0: end = left - right
        assertEquals(88f, b.ovlPos, 0.01f) // negative overlap starts before offset
        assertEquals(88f, b.spanStart, 0.01f)
        assertEquals(125f, b.preuPos, 0.01f)
        assertEquals(150f, b.fixedPos, 0.01f)
    }

    @Test
    fun writerRoundTripsVlabelerFixture() {
        assertEquals("0.0", OtoWriter.formatNumber(-0.0f))
        assertEquals("10.0", OtoWriter.formatNumber(10f))
        assertEquals("12.5", OtoWriter.formatNumber(12.5f))
        assertEquals("100.25", OtoWriter.formatNumber(100.254f))

        val parsed = OtoParser.parseLines(sampleText).entries.take(3).filter { it.sample != "c.wav" }
        val durations = mapOf("a.wav" to 1000f, "b.wav" to 1200f)
        val (entries, _) = OtoParser.toEntries(parsed, durations, true)
        val project = com.utau.otomobile.core.OtoProject(
            id = "x", name = "x", createdAt = 0, updatedAt = 0,
            sourceType = com.utau.otomobile.core.ProjectSource.WAV,
            samples = listOf(
                com.utau.otomobile.core.SampleMeta("a.wav", 1000f),
                com.utau.otomobile.core.SampleMeta("b.wav", 1200f),
            ),
            entries = entries,
            encoding = OtoEncoding.SHIFT_JIS,
        )
        val text = OtoWriter.buildText(project)
        assertEquals(
            "a.wav=a,10.0,30.0,60.0,20.5,8.0\nb.wav=ka,100.0,50.0,-660.0,25.0,-12.0",
            text,
        )
    }

    @Test
    fun geometryRespectsOverlapPreutteranceFixedAndCutoffConstraints() {
        val base = DemoOtoFactory.defaultEntry("a.wav", 1000f)
        // preutterance cannot pass fixed end
        val preu = OtoGeometry.moveMarker(base, OtoParam.PREUTTERANCE, 9999f, 1000f, true)
        assertEquals(preu.fixedPos, preu.preuPos, 0.01f)
        // negative overlap allowed only when enabled
        val ovlNeg = OtoGeometry.setRawValue(base, OtoParam.OVERLAP, -30f, 1000f, true)
        assertEquals(base.leftPos - 30f, ovlNeg.ovlPos, 0.01f)
        val ovlNoNeg = OtoGeometry.setRawValue(base, OtoParam.OVERLAP, -30f, 1000f, false)
        assertEquals(base.leftPos, ovlNoNeg.ovlPos, 0.01f)
        // fixed cannot cross overlap marker
        val fixed = OtoGeometry.moveMarker(ovlNeg, OtoParam.FIXED, 0f, 1000f, true)
        assertTrue(fixed.fixedPos >= fixed.ovlPos - 0.01f)
        // cutoff clamps to sample length
        val cut = OtoGeometry.moveMarker(base, OtoParam.CUTOFF, 5000f, 1000f, true)
        assertEquals(1000f, cut.cutoffPos, 0.01f)
        assertFalse(cut.rightRelative)
        // exact right-blank input: positive = distance to end, negative = relative to left
        val positive = OtoGeometry.setRawValue(base, OtoParam.CUTOFF, 120f, 1000f, true)
        assertTrue(positive.rightRelative)
        assertEquals(880f, positive.cutoffPos, 0.01f)
        assertEquals(120f, positive.rawValue(OtoParam.CUTOFF, 1000f), 0.01f)
        val negative = OtoGeometry.setRawValue(base, OtoParam.CUTOFF, -500f, 1000f, true)
        assertFalse(negative.rightRelative)
        assertEquals(580f, negative.cutoffPos, 0.01f)
        assertEquals(-500f, negative.rawValue(OtoParam.CUTOFF, 1000f), 0.01f)
    }

    @Test
    fun normalizeKeepsFieldsOrdered() {
        val broken = DemoOtoFactory.defaultEntry("a.wav", 800f).copy(
            left = 120f, fixed = 10f, preu = 400f, overlap = 500f, cutoff = 500f,
        )
        val n = OtoGeometry.normalize(broken, 800f, true)
        assertTrue(n.leftPos <= n.preuPos)
        assertTrue(n.preuPos <= n.fixedPos)
        assertTrue(n.ovlPos <= n.fixedPos)
        assertTrue(n.fixedPos < n.cutoffPos)
        assertTrue(n.cutoffPos <= 800f)
    }

    @Test
    fun encodingAutoDetectionAndFallback() {
        val ascii = "a.wav=a,0,20,10,5,0".toByteArray(Charsets.US_ASCII)
        assertEquals(OtoEncoding.SHIFT_JIS, OtoEncoding.decode(ascii, OtoEncoding.AUTO).encoding)

        val japanese = "あ.wav=あ,10.0,20.0,30.0,5.0,1.0"
        val sjisBytes = japanese.toByteArray(Charset.forName("Shift_JIS"))
        val decodedSjis = OtoEncoding.decode(sjisBytes, OtoEncoding.AUTO)
        assertEquals(OtoEncoding.SHIFT_JIS, decodedSjis.encoding)
        assertEquals(japanese, decodedSjis.text)

        val chinese = "中文音源.wav=中文,10.0,20.0,30.0,5.0,1.0"
        val utf8 = OtoEncoding.decode(chinese.toByteArray(Charsets.UTF_8), OtoEncoding.AUTO)
        assertEquals(OtoEncoding.UTF8, utf8.encoding)
        assertEquals(chinese, utf8.text)

        val gbkBytes = chinese.toByteArray(Charset.forName("GBK"))
        val gbk = OtoEncoding.decode(gbkBytes, OtoEncoding.AUTO)
        assertEquals(chinese, gbk.text)
        assertEquals(OtoEncoding.GBK, gbk.encoding)

        val forced = OtoEncoding.decode(sjisBytes, OtoEncoding.SHIFT_JIS)
        assertEquals(japanese, forced.text)

        val normal = OtoEncoding.encode(japanese, OtoEncoding.SHIFT_JIS)
        assertFalse(normal.fallback)
        assertEquals(OtoEncoding.SHIFT_JIS, normal.encodingUsed)
        val fallback = OtoEncoding.encode("a=🎤,0,20,10,5,0", OtoEncoding.SHIFT_JIS)
        assertTrue(fallback.fallback)
        assertEquals(OtoEncoding.UTF8, fallback.encodingUsed)
    }
}

class WavAndProjectStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun tone(ms: Int, freq: Double = 220.0, sr: Int = 44100): ByteArray {
        val n = ms * sr / 1000
        val data = ShortArray(n) { (kotlin.math.sin(2 * Math.PI * freq * it / sr) * 12000).toInt().toShort() }
        return WavCodec.encodePcm16(data, sr)
    }

    @Test
    fun wavPcm16RoundTripAndEnvelope() {
        val pcm = ShortArray(2000) { (kotlin.math.sin(it / 12.0) * 16000).toInt().toShort() }
        val wav = WavCodec.encodePcm16(pcm, 22050)
        val info = WavCodec.readInfo(wav)
        assertEquals(22050, info.sampleRate)
        assertEquals(1, info.channels)
        assertEquals(16, info.bits)
        val decoded = WavCodec.decode(wav)
        assertEquals(2000, decoded.samples.size)
        assertTrue(kotlin.math.abs(decoded.samples[50] - pcm[50]) <= 1)
        assertTrue(kotlin.math.abs(decoded.durationMs - 2000f * 1000f / 22050f) < 0.01f)
        val env = WavCodec.buildEnvelope(decoded.samples, 256)
        assertEquals(256, env.buckets)
        assertTrue(env.maxValues.max() > 0.3f)
        assertTrue(env.minValues.min() < -0.3f)
        // Stereo PCM with an extra LIST chunk still decodes cleanly.
        val stereo = wav.clone()
        stereo[22] = 2 // channels
        stereo[32] = 4 // blockAlign
        // Rebuild a minimal stereo file with two interleaved samples per frame.
        val frames = 100
        val data = ByteArray(frames * 4)
        for (i in 0 until frames) {
            val l = (10000).toShort()
            val r = (-10000).toShort()
            data[i * 4] = (l.toInt() and 0xFF).toByte(); data[i * 4 + 1] = ((l.toInt() shr 8) and 0xFF).toByte()
            data[i * 4 + 2] = (r.toInt() and 0xFF).toByte(); data[i * 4 + 3] = ((r.toInt() shr 8) and 0xFF).toByte()
        }
        val out = ByteArray(44 + data.size)
        wav.copyInto(out, 0, 0, 44)
        val bb = java.nio.ByteBuffer.wrap(out).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        bb.putInt(4, 36 + data.size); bb.putShort(22, 2); bb.putInt(28, 44100 * 4); bb.putShort(32, 4); bb.putInt(40, data.size)
        data.copyInto(out, 44)
        val st = WavCodec.decode(out)
        assertEquals(2, st.channels)
        assertEquals(frames, st.samples.size)
        assertTrue(kotlin.math.abs(st.samples[0].toInt()) <= 2) // +10000 and -10000 average to ~0
    }

    @Test
    fun demoProjectPersistsExportsAndImportsAllFormats() {
        val store = ProjectStore(temp.newFolder("store"))
        val settings = AppSettings()
        val demo = store.createDemoProject(settings)
        assertEquals(4, demo.project.samples.size)
        assertEquals(6, demo.project.entries.size)
        assertTrue(File(store.projectsDir, "demo-project/project.clb").exists())
        assertFalse(File(store.projectsDir, "demo-project/project.json").exists())
        assertEquals(1, store.listProjects().size)
        assertEquals(6, store.loadProject(ProjectStore.DEMO_ID)?.entries?.size)

        // Export oto.ini in Shift_JIS and decode it back
        val otoExport = store.exportOto(demo.project)
        assertEquals(OtoEncoding.SHIFT_JIS, otoExport.encodingUsed)
        assertFalse(otoExport.fallback)
        val text = OtoEncoding.decode(otoExport.file.readBytes(), OtoEncoding.SHIFT_JIS).text
        assertEquals(OtoWriter.buildText(demo.project), text)
        assertTrue(text.lines().first().startsWith("a.wav=a,"))

        // Export ZIP contains oto.ini + 4 WAV files
        val zipExport = store.exportZip(demo.project)
        assertEquals(4, zipExport.sampleCount)
        val zipEntries = ZipInputStream(zipExport.file.inputStream().buffered()).use { zin ->
            val names = mutableListOf<String>()
            while (true) {
                val e = zin.nextEntry ?: break
                names += e.name
            }
            names
        }
        assertTrue("oto.ini" in zipEntries)
        assertTrue("ka.wav" in zipEntries)

        // Export CLB then import into a fresh store
        val clbExport = store.exportClb(demo.project)
        assertTrue(clbExport.file.name.endsWith(".clb"))
        val other = ProjectStore(temp.newFolder("other"))
        val imported = other.importClb(ClbImportPayload(clbExport.file.name, clbExport.file.readBytes()), settings)
        assertEquals(4, imported.project.samples.size)
        assertEquals(6, imported.project.entries.size)
        assertEquals(demo.project.name, imported.project.name)
        assertEquals(demo.project.entries.map { it.name }, imported.project.entries.map { it.name })
        assertEquals(4, other.samplesDir(imported.project.id).listFiles()?.size)
        // Original project is unchanged by import
        assertEquals(1, store.listProjects().size)
    }

    @Test
    fun folderImportReadsOtoAddsDefaultsAndHonorsEncoding() {
        val store = ProjectStore(temp.newFolder("folder-store"))
        val a = tone(900)
        val b = tone(1100, 300.0)
        val c = tone(700, 400.0)
        val oto = "a.wav=a,50.5,180.0,120.0,100.0,30.0\nb.wav=ka,30.0,200.0,-650.0,110.0,-20.0\nmissing.wav=zz,0,10,10,5,0\nbad line\n"
        val result = store.importFolder(
            "测试音源",
            FolderImportPayload(
                folderName = "haruru_test",
                samples = listOf(
                    IncomingSample("a.wav") { a },
                    IncomingSample("b.wav") { b },
                    IncomingSample("c.wav") { c },
                ),
                otoBytes = oto.toByteArray(Charset.forName("Shift_JIS")),
            ),
            AppSettings(),
        )
        val p = result.project
        assertEquals(OtoEncoding.SHIFT_JIS, p.encoding)
        assertEquals(3, p.samples.size)
        assertEquals(3, p.entries.size) // missing.wav ignored, c.wav got a default
        val ea = p.entries.first { it.name == "a" }
        assertEquals(900f - 120f, ea.cutoffPos, 0.01f)
        assertTrue(ea.rightRelative)
        val eb = p.entries.first { it.name == "ka" }
        assertEquals(30f - (-650f), eb.cutoffPos, 0.01f)
        assertFalse(eb.rightRelative)
        assertTrue(p.entries.any { it.sample == "c.wav" && it.name == "c" })
        assertTrue(result.notes.any { it.contains("未导入") })
        assertTrue(result.notes.any { it.contains("默认") })

        // UTF-8 oto encoding is preserved for import
        val utf8Result = store.importFolder(
            "UTF8 音源",
            FolderImportPayload(
                folderName = "utf8",
                samples = listOf(IncomingSample("a.wav") { a }),
                otoBytes = "a.wav=あ,10.0,20.0,30.0,5.0,1.0\n".toByteArray(Charsets.UTF_8),
            ),
            AppSettings(),
        )
        assertEquals(OtoEncoding.UTF8, utf8Result.project.encoding)
        assertEquals("あ", utf8Result.project.entries.first().name)
    }

    private fun makeZip(entries: Map<String, ByteArray>, charset: Charset = Charsets.UTF_8): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out, charset).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun zipAndFolderImportsDetectClbAndLegacyCltoProjects() {
        val store = ProjectStore(temp.newFolder("bundle-store"))
        val settings = AppSettings()
        val demo = store.createDemoProject(settings).project
        val clbZip = store.exportClb(demo).file.readBytes()

        // A self-contained CLB package selected through the ZIP entry is recognised.
        val clbInspection = store.inspectZip(ZipImportPayload("demo.clb", clbZip))
        assertNotNull(clbInspection.projectBytes)
        // Self-contained CLB packages can now also be imported as a fresh voicebank.
        assertEquals(4, clbInspection.samples.size)
        val freshClb = store.importFolder(
            "demo-new",
            clbInspection.copy(projectBytes = null, projectFileName = null),
            settings,
        )
        assertEquals(4, freshClb.project.samples.size)
        val restored = store.importProjectBundle("demo", clbInspection, settings)
        assertEquals(4, restored.project.samples.size)
        assertEquals(6, restored.project.entries.size)
        assertEquals(demo.name, restored.project.name)

        // A voicebank ZIP with WAV + oto + legacy .clto project asks to continue from CLB.
        val a = tone(900)
        val b = tone(1100, 300.0)
        val oto = "a.wav=a,50.0,180.0,120.0,100.0,30.0\nb.wav=ka,30.0,200.0,-650.0,110.0,-20.0\n"
        val clto = "# Clabeler Project\nname=旧版音源\ntemplate=日本語 CV\n[oto]\n$oto"
        val bankZip = makeZip(
            mapOf(
                "旧版音源/a.wav" to a,
                "旧版音源/b.wav" to b,
                "旧版音源/oto.ini" to oto.toByteArray(Charsets.UTF_8),
                "旧版音源/project.clto" to clto.toByteArray(Charsets.UTF_8),
            ),
        )
        val bankInspection = store.inspectZip(ZipImportPayload("旧版音源.zip", bankZip))
        assertEquals(2, bankInspection.samples.size)
        assertNotNull(bankInspection.projectBytes)
        assertEquals("project.clto", bankInspection.projectFileName)
        val cltoResult = store.importProjectBundle("fallback", bankInspection, settings)
        assertEquals("旧版音源", cltoResult.project.name)
        assertEquals("日本語 CV", cltoResult.project.folderName)
        assertEquals(2, cltoResult.project.entries.size)
        val ka = cltoResult.project.entries.first { it.name == "ka" }
        assertFalse(ka.rightRelative)
        assertEquals(680f, ka.cutoffPos, 0.01f)

        // Declining CLB in the same ZIP imports it as a fresh voicebank instead.
        val fresh = store.importFolder(
            "重新导入",
            bankInspection.copy(projectBytes = null, projectFileName = null),
            settings,
        )
        assertEquals(2, fresh.project.samples.size)
        assertEquals(2, fresh.project.entries.size)

        // A folder-style payload carrying project JSON beside WAVs also continues from CLB.
        val demoJson = File(store.projectsDir, "demo-project/project.clb").readBytes()
        val synth = WavCodec.synthesizeDemoSamples()
        val folderPayload = FolderImportPayload(
            folderName = "demo-folder",
            samples = synth.map { (n, bytes) -> IncomingSample(n) { bytes } },
            projectBytes = demoJson,
            projectFileName = "project.clb",
        )
        val continued = store.importProjectBundle("ignored", folderPayload, settings)
        assertEquals(demo.entries.map { it.name }, continued.project.entries.map { it.name })
        assertEquals(6, continued.project.entries.size)
    }

    @Test
    fun fileBackedZipAndClbImportsStreamWithoutPayloadBytes() {
        val store = ProjectStore(temp.newFolder("file-zip-store"))
        val settings = AppSettings()
        val demo = store.createDemoProject(settings).project
        val clbFile = temp.newFile("stream-demo.clb")
        store.exportClb(demo).file.copyTo(clbFile, overwrite = true)

        val clbFromFile = store.importClb(ClbImportPayload(clbFile.name, file = clbFile), settings)
        assertEquals(4, clbFromFile.project.samples.size)
        assertEquals(6, clbFromFile.project.entries.size)

        val zipInspection = store.inspectZip(ZipImportPayload(clbFile.name, file = clbFile))
        assertNull(zipInspection.projectBytes)
        assertEquals(clbFile.absolutePath, zipInspection.projectFile?.absolutePath)
        assertEquals(4, zipInspection.samples.size)
        val freshVoicebank = store.importFolder(
            "stream-demo-new",
            zipInspection.copy(projectBytes = null, projectFileName = null, projectFile = null),
            settings,
        )
        assertEquals(4, freshVoicebank.project.samples.size)
        assertTrue(freshVoicebank.project.entries.isNotEmpty())
        val restored = store.importProjectBundle("stream-demo", zipInspection, settings)
        assertEquals(4, restored.project.samples.size)
        assertEquals(6, restored.project.entries.size)

        val a = tone(800)
        val b = tone(1000, 280.0)
        val oto = "a.wav=a,45.0,170.0,110.0,95.0,25.0\nb.wav=ka,30.0,190.0,-650.0,110.0,-20.0\n"
        val bankFile = temp.newFile("stream-bank.zip")
        bankFile.writeBytes(
            makeZip(
                mapOf(
                    "bank/a.wav" to a,
                    "bank/b.wav" to b,
                    "bank/oto.ini" to oto.toByteArray(Charsets.UTF_8),
                ),
            ),
        )
        val inspected = store.inspectZip(ZipImportPayload("stream-bank.zip", file = bankFile))
        assertEquals(2, inspected.samples.size)
        assertEquals(b.size, inspected.samples.first { it.name == "b.wav" }.open().size)
        val imported = store.importFolder("file-zip", inspected, settings)
        assertEquals(2, imported.project.samples.size)
        assertEquals(2, imported.project.entries.size)
    }

    @Test
    fun zipMultiPitchSkipsEmptyRootOtoAndSplitsIntoSubProjects() {
        val store = ProjectStore(temp.newFolder("multi-pitch-store"))
        val settings = AppSettings()
        val a3Wav = tone(800)
        val d4Wav = tone(950, 300.0)
        val a3Oto = "a.wav=a,40,180,120,90,20\na.wav=i h,200,80,80,40,10\n"
        val d4Oto = "a.wav=a,30,160,110,85,18\n"
        val zip = makeZip(
            mapOf(
                "bank/oto.ini" to ByteArray(0),
                "bank/A3/oto.ini" to a3Oto.toByteArray(Charsets.UTF_8),
                "bank/A3/a.wav" to a3Wav,
                "bank/D4/oto.ini" to d4Oto.toByteArray(Charsets.UTF_8),
                "bank/D4/a.wav" to d4Wav,
            ),
        )
        val inspection = store.inspectZip(ZipImportPayload("多音阶.zip", zip))
        assertEquals(listOf("A3", "D4"), inspection.subBanks.map { it.folderName })
        assertTrue(inspection.hasOto)
        assertEquals(2, inspection.samples.size)

        val result = store.importFolder("多音阶声库", inspection, settings)
        assertEquals("多音阶声库 · A3", result.project.name)
        assertEquals("多音阶/A3", result.project.folderName)
        assertEquals(1, result.project.samples.size)
        assertEquals(listOf("a", "i h"), result.project.entries.map { it.name })
        assertEquals(listOf("多音阶声库 · D4"), result.subProjects.map { it.name })
        assertEquals(1, result.subProjects.first().samples.size)
        assertEquals(listOf("a"), result.subProjects.first().entries.map { it.name })
        assertEquals(2, store.listProjects().size)
        assertTrue(result.notes.first().contains("2 个音阶"))
    }

    @Test
    fun zipGbkEntryNamesAndNestedOtoSamplePathsAreRecognized() {
        val store = ProjectStore(temp.newFolder("gbk-zip-store"))
        val settings = AppSettings()
        val wav = tone(700)
        val oto = "子目录/ka.wav=ka,10,50,100,30,10\n子目录/ka.wav=a n,120,40,60,20,5\n"
        val zip = makeZip(
            mapOf(
                "音源/oto.ini" to oto.toByteArray(Charset.forName("GBK")),
                "音源/子目录/ka.wav" to wav,
            ),
            Charset.forName("GBK"),
        )
        val inspection = store.inspectZip(ZipImportPayload("中文CVVC.zip", zip))
        assertEquals(1, inspection.samples.size)
        assertTrue(inspection.hasOto)
        val result = store.importFolder("中文CVVC", inspection, settings)
        assertEquals(OtoEncoding.GBK, result.project.encoding)
        assertEquals(listOf("ka", "a n"), result.project.entries.map { it.name })
        assertTrue(result.project.entries.all { it.sample == "ka.wav" })
        assertTrue(result.notes.any { it.contains("已读取 oto.ini") })
        // Lazy sample reader must use the same GBK archive charset.
        assertEquals(wav.size, inspection.samples.single().open().size)
    }

    @Test
    fun duplicateProjectCopiesSamplesAndRenamesUniquely() {
        val store = ProjectStore(temp.newFolder("dup-store"))
        val demo = store.createDemoProject(AppSettings()).project
        val renamed = store.renameProject(demo, "我的工程")
        assertEquals("我的工程", store.loadProject(demo.id)!!.name)
        val copy1 = store.duplicateProject(renamed.id)!!
        val copy2 = store.duplicateProject(renamed.id)!!
        assertEquals("我的工程 副本", copy1.name)
        assertEquals("我的工程 副本 2", copy2.name)
        assertTrue(copy1.id != renamed.id && copy2.id != copy1.id)
        assertEquals("我的工程", store.loadProject(demo.id)!!.name)
        val sample = store.readSample(copy1, copy1.samples.first().name)
        assertNotNull(sample)
        assertTrue(sample!!.isNotEmpty())
        assertEquals(copy1.entries.size, store.loadProject(copy1.id)!!.entries.size)
    }

    @Test
    fun accentColorPersistsInSettings() {
        val settingsStore = com.utau.otomobile.data.SettingsStore(File(temp.root, "settings.json"))
        assertEquals(0, settingsStore.load().accentColor)
        settingsStore.save(AppSettings(accentColor = 0xFF8B5CF6.toInt()))
        assertEquals(0xFF8B5CF6.toInt(), settingsStore.load().accentColor)
    }

    @Test
    fun jsonSchemaUsesClbFieldsAndRoundTrips() {
        val store = ProjectStore(temp.newFolder("json-store"))
        val demo = store.createDemoProject(AppSettings()).project
        val raw = File(store.projectsDir, "demo-project/project.clb").readText()
        val obj = JSONObject(raw)
        assertEquals(1, obj.getInt("schema"))
        assertEquals("demo-project", obj.getString("id"))
        assertEquals(4, obj.getJSONArray("samples").length())
        assertEquals(6, obj.getJSONArray("entries").length())
        val round = com.utau.otomobile.data.OtoProjectJson.fromJson(raw)
        assertEquals(demo, round)
    }
}

class TutorialPackTest {

    @Test
    fun builtInAppTutorialsComeFirstAndReferenceAnnotatedAssets() {
        val lib = TutorialRepository.appTutorials()
        assertTrue(lib.isApp)
        assertEquals("app_start", lib.categories.first().id)
        assertTrue(lib.articleCount >= 5)
        lib.allArticles.forEach { article ->
            val images = article.blocks.filter { it.type == TutorialBlockType.IMAGE }
            assertTrue("${article.id} should contain a screenshot", images.isNotEmpty())
            images.forEach { block ->
                assertTrue("${article.id} screenshot should have a red-circle caption", block.alt.contains("红圈"))
            }
        }
        val base = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.exists() }
        lib.allArticles.flatMap { a -> a.blocks.filter { it.type == TutorialBlockType.IMAGE }.map { it.src } }
            .forEach { rel -> assertTrue("missing $rel", File(base, "tutorial/$rel").exists()) }
        assertTrue(lib.search("先行发声").isNotEmpty())
    }

    @Test
    fun lockedAnnotationGroupTranslatesEveryMarkerAndClampsAtEdges() {
        val entry = OtoEntry(sample = "a.wav", name = "a", left = 55f, fixed = 260f, preu = 165f, overlap = 65f, cutoff = 445f)
        val shifted = OtoGeometry.translateMarkers(entry, 40f, 1020f, true)
        assertEquals(95f, shifted.leftPos, 0.01f)
        assertEquals(entry.preu, shifted.preu, 0.01f)
        assertEquals(entry.fixed, shifted.fixed, 0.01f)
        assertEquals(entry.overlap, shifted.overlap, 0.01f)
        assertEquals(485f, shifted.cutoffPos, 0.01f)
        assertEquals(entry.preuPos + 40f, shifted.preuPos, 0.01f)
        // Clamp so the right boundary never exceeds the sample duration.
        val clamped = OtoGeometry.translateMarkers(entry, 9999f, 1020f, true)
        assertEquals(1020f, clamped.cutoffPos, 0.01f)
        assertEquals(entry.cutoffPos - entry.leftPos, clamped.cutoffPos - clamped.leftPos, 0.01f)
    }

    @Test
    fun bundledTutorialLibraryLoadsAndSearches() {
        val base = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.exists() }
        val lib = TutorialRepository.load(FileContentSource(base))
        assertEquals("UTAU 新手课 · 自研解析", lib.title)
        assertEquals("鹿群青_滚木版", lib.author)
        assertEquals(5, lib.categories.size)
        assertEquals(12, lib.articleCount)
        // Every article pairs a Bilibili episode card with an original tutorial + artwork.
        val videoCount = lib.allArticles.sumOf { a -> a.blocks.count { it.type == TutorialBlockType.VIDEO } }
        assertEquals(12, videoCount)
        val imageCount = lib.allArticles.sumOf { a -> a.blocks.count { it.type == TutorialBlockType.IMAGE || it.type == TutorialBlockType.VIDEO } }
        assertTrue("Expected bundled course artwork", imageCount >= 16)
        // Every referenced local illustration/poster exists in assets.
        lib.allArticles.flatMap { a ->
            a.blocks.filter { it.type == TutorialBlockType.IMAGE || it.type == TutorialBlockType.VIDEO }
                .map { if (it.type == TutorialBlockType.IMAGE) it.src else it.poster }
        }.forEach { rel -> assertTrue("missing $rel", File(base, "tutorial/$rel").exists()) }
        val hits = lib.search("五条线")
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.first().article.plainText.contains("先行发声"))
        val otoCategory = lib.categories.first { it.id == "course_oto" }
        assertTrue(otoCategory.articles.size >= 3)
        assertNotNull(lib.next(otoCategory.articles.first()))
    }

    @Test
    fun spectrogramComputesNormalisedFrequencyGrid() {
        val sr = 22050
        val samples = ShortArray(sr) { i -> (kotlin.math.sin(2.0 * Math.PI * 1000.0 * i / sr) * 12000).toInt().toShort() }
        val t0 = System.nanoTime()
        val spec = com.utau.otomobile.core.Spectrogram.compute(samples, sr)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("Spectrogram compute took $ms ms")
        assertNotNull(spec)
        assertEquals(384, spec!!.columns)
        assertEquals(120, spec.rows)
        assertEquals(8000, spec.maxFrequencyHz)
        assertTrue(spec.values.all { it in 0f..1f })
        // 1 kHz sine should peak around its frequency row, not at DC.
        val col = spec.columns / 2
        var peakRow = 0
        var peakVal = -1f
        for (row in 0 until spec.rows) {
            val v = spec.values[row * spec.columns + col]
            if (v > peakVal) { peakVal = v; peakRow = row }
        }
        val peakFreq = spec.maxFrequencyHz * peakRow / (spec.rows - 1f)
        assertTrue("peak was $peakFreq Hz", kotlin.math.abs(peakFreq - 1000f) < 180f)
    }

    @Test
    fun spectrogramPaletteIsNeutralGrayscaleWithBlackBlankArea() {
        val palette = com.utau.otomobile.core.SpectrogramPalettes.grayscale
        assertEquals("grayscale", palette.id)
        assertEquals(0xFF000000.toInt(), com.utau.otomobile.core.SpectrogramPalettes.colorAt(0f, palette))
        assertEquals(0xFF000000.toInt(), com.utau.otomobile.core.SpectrogramPalettes.colorAt(0.05f, palette))
        val mid = com.utau.otomobile.core.SpectrogramPalettes.colorAt(0.5f, palette)
        val high = com.utau.otomobile.core.SpectrogramPalettes.colorAt(1f, palette)
        assertTrue(mid in 0xFF303030.toInt()..0xFF909090.toInt())
        assertTrue(high >= 0xFFC0C0C0.toInt())
        com.utau.otomobile.core.SpectrogramPalettes.sampleColors(palette, 24).forEach { argb ->
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            assertTrue("expected neutral gray, got #%06X".format(argb and 0xFFFFFF), r == g && g == b)
        }
        val inverted = com.utau.otomobile.core.SpectrogramPalettes.grayscaleInverted
        assertEquals(0xFFFFFFFF.toInt(), com.utau.otomobile.core.SpectrogramPalettes.colorAt(0f, inverted))
        assertTrue(com.utau.otomobile.core.SpectrogramPalettes.colorAt(1f, inverted) <= 0xFF404040.toInt())
        com.utau.otomobile.core.SpectrogramPalettes.sampleColors(inverted, 24).forEach { argb ->
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            assertTrue("expected neutral gray, got #%06X".format(argb and 0xFFFFFF), r == g && g == b)
        }
    }
}
