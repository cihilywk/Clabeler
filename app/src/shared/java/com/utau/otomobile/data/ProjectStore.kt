package com.utau.otomobile.data

import com.utau.otomobile.core.DemoOtoFactory
import com.utau.otomobile.core.OtoEncoding
import com.utau.otomobile.core.OtoEntry
import com.utau.otomobile.core.OtoGeometry
import com.utau.otomobile.core.OtoParser
import com.utau.otomobile.core.OtoTemplates
import com.utau.otomobile.core.OtoProject
import com.utau.otomobile.core.OtoWriter
import com.utau.otomobile.core.ProjectSource
import com.utau.otomobile.core.ProjectSummary
import com.utau.otomobile.core.SampleMeta
import com.utau.otomobile.core.WavCodec
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A sample queued for import. Bytes are read lazily so large folders can be streamed one by one. */
class IncomingSample(val name: String, val open: () -> ByteArray)

data class FolderImportPayload(
    val folderName: String,
    val samples: List<IncomingSample>,
    val otoBytes: ByteArray? = null,
    /** Optional CLB/CLTO project found beside the WAV files (or inside a ZIP). */
    val projectBytes: ByteArray? = null,
    val projectFileName: String? = null,
    /** Disk-backed CLB/ZIP container (used for large files so we never buffer the archive on heap). */
    val projectFile: File? = null,
    /** Multi-pitch archives: each entry is one pitch bank that becomes its own sub-project. */
    val subBanks: List<FolderImportPayload> = emptyList(),
) {
    val hasOto: Boolean get() = otoBytes?.isNotEmpty() == true || subBanks.isNotEmpty()
}

/** A user-selected ZIP archive, which may be a voicebank or contain a CLB project. */
data class ZipImportPayload(
    val fileName: String,
    /** In-memory archive (tests / small archives); prefer [file] for large ZIPs. */
    val bytes: ByteArray? = null,
    /** Temp file copied from the picked content URI; streamed via ZipFile. */
    val file: File? = null,
)

/** A user-selected .clb project file. Our CLB container is a ZIP holding project.json + samples. */
data class ClbImportPayload(
    val fileName: String,
    val bytes: ByteArray? = null,
    val file: File? = null,
)

data class ImportResult(
    val project: OtoProject,
    val notes: List<String>,
    val entryCount: Int = project.entries.size,
    /** Sibling projects created when a multi-pitch source is split into several sub-projects. */
    val subProjects: List<OtoProject> = emptyList(),
) {
    val allProjects: List<OtoProject> get() = listOf(project) + subProjects
}

data class ExportResult(
    val file: File,
    val encodingUsed: String,
    val fallback: Boolean,
    val entryCount: Int,
    val sampleCount: Int,
)

data class AppSettings(
    val themeMode: Int = 0, // 0 system, 1 light, 2 dark
    val dragStepMs: Int = 5, // 1, 5, 10
    val allowNegativeOverlap: Boolean = true,
    val loopPlayback: Boolean = false,
    val autoMarkDone: Boolean = false,
    val importEncoding: String = OtoEncoding.AUTO,
    val defaultEncoding: String = OtoEncoding.SHIFT_JIS,
    val readerTextScale: Float = 1.0f,
    val lockPortrait: Boolean = true,
    val accentColor: Int = 0, // 0 = Miuix 默认主题色，否则为 ARGB
    val accentDilution: Float = 0f, // 0 = 原色，越大越向白色冲淡、越淡
    val backgroundImage: String = "", // 裁剪后的本地背景图绝对路径；空 = 默认背景
)

class SettingsStore(private val file: File) {
    fun load(): AppSettings {
        if (!file.exists()) return AppSettings()
        return runCatching {
            val o = JSONObject(file.readText())
            AppSettings(
                themeMode = o.optInt("themeMode", 0).coerceIn(0, 2),
                dragStepMs = o.optInt("dragStepMs", 5).let { if (it in listOf(1, 5, 10)) it else 5 },
                allowNegativeOverlap = o.optBoolean("allowNegativeOverlap", true),
                loopPlayback = o.optBoolean("loopPlayback", false),
                autoMarkDone = o.optBoolean("autoMarkDone", false),
                importEncoding = o.optString("importEncoding", OtoEncoding.AUTO).takeIf { it in OtoEncoding.choices } ?: OtoEncoding.AUTO,
                defaultEncoding = o.optString("defaultEncoding", OtoEncoding.SHIFT_JIS).let {
                    if (it == OtoEncoding.UTF8 || it == OtoEncoding.GBK) it else OtoEncoding.SHIFT_JIS
                },
                readerTextScale = o.optDouble("readerTextScale", 1.0).toFloat().coerceIn(0.85f, 1.35f),
                lockPortrait = o.optBoolean("lockPortrait", true),
                accentColor = o.optInt("accentColor", 0),
                accentDilution = o.optDouble("accentDilution", 0.0).toFloat().coerceIn(0f, 1f),
                backgroundImage = o.optString("backgroundImage", ""),
            )
        }.getOrDefault(AppSettings())
    }

    fun save(settings: AppSettings) {
        file.parentFile?.mkdirs()
        val o = JSONObject()
            .put("themeMode", settings.themeMode)
            .put("dragStepMs", settings.dragStepMs)
            .put("allowNegativeOverlap", settings.allowNegativeOverlap)
            .put("loopPlayback", settings.loopPlayback)
            .put("autoMarkDone", settings.autoMarkDone)
            .put("importEncoding", settings.importEncoding)
            .put("defaultEncoding", settings.defaultEncoding)
            .put("readerTextScale", settings.readerTextScale.toDouble())
            .put("lockPortrait", settings.lockPortrait)
            .put("accentColor", settings.accentColor)
            .put("accentDilution", settings.accentDilution.toDouble())
            .put("backgroundImage", settings.backgroundImage)
        writeAtomically(file, o.toString(2).toByteArray(Charsets.UTF_8))
    }

    companion object {
        fun writeAtomically(target: File, bytes: ByteArray) {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".tmp")
            FileOutputStream(tmp).use { it.write(bytes) }
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
        }
    }
}

object OtoProjectJson {
    fun toJson(p: OtoProject): String {
        val root = JSONObject()
            .put("schema", 1)
            .put("id", p.id)
            .put("name", p.name)
            .put("createdAt", p.createdAt)
            .put("updatedAt", p.updatedAt)
            .put("sourceType", p.sourceType.name)
            .put("folderName", p.folderName)
            .put("encoding", p.encoding)
            .put("allowNegativeOverlap", p.allowNegativeOverlap)
        val samples = JSONArray()
        p.samples.forEach { s ->
            samples.put(
                JSONObject()
                    .put("name", s.name)
                    .put("durationMs", s.durationMs.toDouble())
                    .put("sampleRate", s.sampleRate)
                    .put("channels", s.channels)
                    .put("bits", s.bits),
            )
        }
        root.put("samples", samples)
        val entries = JSONArray()
        p.entries.forEach { e ->
            entries.put(
                JSONObject()
                    .put("sample", e.sample)
                    .put("name", e.name)
                    .put("left", e.left.toDouble())
                    .put("fixed", e.fixed.toDouble())
                    .put("preu", e.preu.toDouble())
                    .put("overlap", e.overlap.toDouble())
                    .put("cutoff", e.cutoff.toDouble())
                    .put("rightRelative", e.rightRelative)
                    .put("done", e.done),
            )
        }
        root.put("entries", entries)
        return root.toString(2)
    }

    fun fromJson(text: String): OtoProject {
        val o = JSONObject(text)
        val sources = ProjectSource.entries
        val source = runCatching { ProjectSource.valueOf(o.optString("sourceType", "WAV")) }.getOrDefault(ProjectSource.WAV)
        val samples = mutableListOf<SampleMeta>()
        val sa = o.optJSONArray("samples") ?: JSONArray()
        for (i in 0 until sa.length()) {
            val s = sa.getJSONObject(i)
            samples += SampleMeta(
                name = s.optString("name", s.optString("file", s.optString("sample", ""))),
                durationMs = s.optDouble("durationMs", 1000.0).toFloat(),
                sampleRate = s.optInt("sampleRate", 44100),
                channels = s.optInt("channels", 1),
                bits = s.optInt("bits", 16),
            )
        }
        val entries = mutableListOf<OtoEntry>()
        val ea = o.optJSONArray("entries") ?: JSONArray()
        for (i in 0 until ea.length()) {
            val e = ea.getJSONObject(i)
            val sampleName = e.optString("sample", e.optString("file", ""))
            if (sampleName.isBlank()) continue
            entries += OtoEntry(
                sample = sampleName,
                name = e.optString("name", sampleName.substringBeforeLast('.')),
                left = e.optDouble("left", 0.0).toFloat(),
                fixed = e.optDouble("fixed", 0.0).toFloat(),
                preu = e.optDouble("preu", 0.0).toFloat(),
                overlap = e.optDouble("overlap", 0.0).toFloat(),
                cutoff = e.optDouble("cutoff", 500.0).toFloat(),
                rightRelative = e.optBoolean("rightRelative", false),
                done = e.optBoolean("done", false),
            )
        }
        return OtoProject(
            id = o.optString("id", "imported-" + System.currentTimeMillis()),
            name = o.optString("name", "未命名工程"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            sourceType = source.takeIf { it in sources } ?: ProjectSource.WAV,
            folderName = o.optString("folderName", ""),
            encoding = o.optString("encoding", OtoEncoding.SHIFT_JIS),
            allowNegativeOverlap = o.optBoolean("allowNegativeOverlap", true),
            samples = samples,
            entries = entries,
        )
    }
}

/** User-created history folder or merged annotation set. */
data class ProjectCollection(
    val id: String,
    val name: String,
    val projectIds: List<String> = emptyList(),
    val isFolder: Boolean = false,
    val createdAt: Long = 0L,
)

class ProjectStore(val baseDir: File) {
    val projectsDir: File = File(baseDir, "projects").also { it.mkdirs() }
    val exportsDir: File = File(baseDir, "exports").also { it.mkdirs() }
    private val collectionsFile: File = File(baseDir, "collections.json")

    private fun projectDir(id: String) = File(projectsDir, id)
    /** Native project file for each project is project.clb (UTF-8 JSON, schema 1). */
    private fun projectFile(id: String) = File(projectDir(id), "project.clb")
    fun samplesDir(id: String) = File(projectDir(id), "samples")
    private fun newId(): String = "p_" + System.currentTimeMillis().toString(36) + "_" + UUID.randomUUID().toString().take(6)

    @Synchronized
    fun listProjects(): List<ProjectSummary> {
        val list = projectsDir.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
            runCatching {
                val p = OtoProjectJson.fromJson(File(dir, "project.clb").readText())
                ProjectSummary(
                    id = p.id,
                    name = p.name,
                    updatedAt = p.updatedAt,
                    createdAt = p.createdAt,
                    sampleCount = p.samples.size,
                    entryCount = p.entries.size,
                    doneCount = p.doneCount,
                    sourceType = p.sourceType,
                    folderName = p.folderName,
                )
            }.getOrNull()
        } ?: emptyList()
        return list.sortedByDescending { it.updatedAt }
    }

    @Synchronized
    fun loadCollections(): List<ProjectCollection> {
        if (!collectionsFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(collectionsFile.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val idsArr = o.optJSONArray("projectIds") ?: JSONArray()
                val ids = (0 until idsArr.length()).mapNotNull { j -> idsArr.optString(j).takeIf { it.isNotBlank() } }
                ProjectCollection(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    projectIds = ids.distinct(),
                    isFolder = o.optBoolean("isFolder", false),
                    createdAt = o.optLong("createdAt", 0L),
                )
            }.filter { it.id.isNotBlank() && it.name.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveCollections(collections: List<ProjectCollection>) {
        val arr = JSONArray()
        collections.forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("isFolder", c.isFolder)
                    .put("createdAt", c.createdAt)
                    .put("projectIds", JSONArray(c.projectIds)),
            )
        }
        SettingsStore.writeAtomically(collectionsFile, arr.toString(2).toByteArray(Charsets.UTF_8))
    }

    @Synchronized
    fun loadProject(id: String): OtoProject? = runCatching {
        OtoProjectJson.fromJson(projectFile(id).readText())
    }.getOrNull()

    @Synchronized
    fun saveProject(project: OtoProject) {
        val bytes = OtoProjectJson.toJson(project).toByteArray(Charsets.UTF_8)
        SettingsStore.writeAtomically(projectFile(project.id), bytes)
    }

    @Synchronized
    fun deleteProject(id: String): Boolean = projectDir(id).deleteRecursively()

    @Synchronized
    fun renameProject(project: OtoProject, newName: String): OtoProject {
        val cleaned = cleanProjectName(newName)
        val updated = project.copy(name = cleaned, updatedAt = System.currentTimeMillis()).let { p ->
            p.copy(entries = p.entries)
        }
        saveProject(updated)
        return updated
    }

    @Synchronized
    fun duplicateProject(id: String): OtoProject? {
        val source = loadProject(id) ?: return null
        val existing = listProjects().map { it.name }.toMutableSet()
        val baseName = cleanProjectName("${source.name} 副本")
        var candidate = baseName
        var index = 2
        while (candidate in existing) {
            candidate = cleanProjectName("${source.name} 副本 $index")
            index++
        }
        val newId = newId()
        val dstDir = projectDir(newId).also { it.mkdirs() }
        val srcSamples = File(projectDir(id), "samples")
        if (srcSamples.exists()) {
            srcSamples.copyRecursively(File(dstDir, "samples"), overwrite = true)
        }
        val now = System.currentTimeMillis()
        val copy = source.copy(
            id = newId,
            name = candidate,
            createdAt = now,
            updatedAt = now,
        )
        saveProject(copy)
        return copy
    }

    @Synchronized
    fun toggleEntryDone(project: OtoProject, index: Int): OtoProject {
        val entry = project.entries.getOrNull(index) ?: return project
        return project.replaceEntry(index, entry.copy(done = !entry.done)).also { saveProject(it) }
    }

    @Synchronized
    fun readSample(project: OtoProject, sampleName: String): ByteArray? {
        val f = File(samplesDir(project.id), sampleName)
        return if (f.exists()) f.readBytes() else null
    }

    private data class LoadedSample(val name: String, val bytes: ByteArray, val meta: SampleMeta)

    private fun prepareSamples(rawSamples: List<IncomingSample>): List<LoadedSample> {
        val names = uniqueNames(rawSamples.map { sanitizeSampleName(it.name) })
        val loaded = mutableListOf<LoadedSample>()
        rawSamples.forEachIndexed { idx, incoming ->
            val name = names[idx]
            val bytes: ByteArray
            try {
                bytes = incoming.open()
            } catch (e: Exception) {
                throw IllegalArgumentException("读取 ${incoming.name} 失败：${e.message ?: "未知错误"}")
            }
            val info = try {
                WavCodec.decode(bytes)
            } catch (e: Exception) {
                throw IllegalArgumentException("${name} 不是可读取的 WAV：${e.message ?: "格式不支持"}")
            }
            loaded += LoadedSample(
                name = name,
                bytes = bytes,
                meta = SampleMeta(name, info.durationMs, info.sampleRate, info.channels, info.bits),
            )
        }
        if (loaded.isEmpty()) throw IllegalArgumentException("没有找到可导入的 WAV 文件")
        return loaded
    }

    private fun writeSamples(id: String, samples: List<LoadedSample>) {
        val dir = samplesDir(id).also { it.mkdirs() }
        samples.forEach { File(dir, it.name).writeBytes(it.bytes) }
    }

    /** Validates one WAV at a time and writes it straight to disk so huge voicebanks stay out of heap. */
    private fun prepareAndWriteSamples(id: String, rawSamples: List<IncomingSample>): List<SampleMeta> {
        val names = uniqueNames(rawSamples.map { sanitizeSampleName(it.name) })
        val dir = samplesDir(id).also { it.mkdirs() }
        val metas = mutableListOf<SampleMeta>()
        try {
            rawSamples.forEachIndexed { idx, incoming ->
                val name = names[idx]
                val bytes = try {
                    incoming.open()
                } catch (e: Exception) {
                    throw IllegalArgumentException("读取 ${incoming.name} 失败：${e.message ?: "未知错误"}")
                }
                val info = try {
                    WavCodec.decode(bytes)
                } catch (e: Exception) {
                    throw IllegalArgumentException("$name 不是可读取的 WAV：${e.message ?: "格式不支持"}")
                }
                File(dir, name).writeBytes(bytes)
                metas += SampleMeta(name, info.durationMs, info.sampleRate, info.channels, info.bits)
            }
            if (metas.isEmpty()) throw IllegalArgumentException("没有找到可导入的 WAV 文件")
            return metas
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    /** Resolves oto sample paths (subfolders, "./", backslashes, casing) to an imported sample name. */
    private fun resolveSampleName(raw: String, names: List<String>): String? {
        val norm = normalizeZipName(raw.trim()).removePrefix("./")
        if (norm.isEmpty()) return null
        if (norm in names) return norm
        val base = norm.substringAfterLast('/')
        names.firstOrNull { it == base }?.let { return it }
        return names.firstOrNull { it.equals(base, ignoreCase = true) || it.equals(norm, ignoreCase = true) }
    }

    private fun defaultsForMetas(metas: List<SampleMeta>, allowNegativeOverlap: Boolean): List<OtoEntry> =
        metas.flatMap { meta ->
            val e = DemoOtoFactory.defaultEntry(meta.name, meta.durationMs)
            listOf(OtoGeometry.normalize(e, meta.durationMs, allowNegativeOverlap))
        }

    private fun defaultsForSamples(samples: List<LoadedSample>, allowNegativeOverlap: Boolean): List<OtoEntry> =
        samples.flatMap { s ->
            val e = DemoOtoFactory.defaultEntry(s.name, s.meta.durationMs)
            listOf(OtoGeometry.normalize(e, s.meta.durationMs, allowNegativeOverlap))
        }

    @Synchronized
    fun createFromSamples(
        rawName: String,
        rawSamples: List<IncomingSample>,
        settings: AppSettings,
        templateId: String? = null,
    ): ImportResult {
        val now = System.currentTimeMillis()
        val id = newId()
        val metas = prepareAndWriteSamples(id, rawSamples)
        val name = cleanProjectName(rawName)
        val encoding = if (settings.defaultEncoding == OtoEncoding.GBK) OtoEncoding.GBK else settings.defaultEncoding
        val entries = if (templateId != null) {
            OtoTemplates.generateEntries(metas, templateId, settings.allowNegativeOverlap)
        } else {
            defaultsForMetas(metas, settings.allowNegativeOverlap)
        }
        val project = OtoProject(
            id = id,
            name = name,
            createdAt = now,
            updatedAt = now,
            sourceType = ProjectSource.WAV,
            folderName = "",
            encoding = encoding,
            allowNegativeOverlap = settings.allowNegativeOverlap,
            samples = metas,
            entries = entries,
        )
        saveProject(project)
        val note = if (templateId != null) {
            "已按「${OtoTemplates.get(templateId).displayName}」模板为 ${metas.size} 个 WAV 生成 ${entries.size} 条标注，可直接拖动微调。"
        } else {
            "已为 ${metas.size} 个 WAV 生成 ${entries.size} 条默认标注，可直接拖动微调。"
        }
        return ImportResult(project, listOf(note))
    }

    @Synchronized
    fun importFolder(
        rawName: String,
        payload: FolderImportPayload,
        settings: AppSettings,
        templateId: String? = null,
        overwriteOtoWithTemplate: Boolean = false,
    ): ImportResult {
        if (payload.subBanks.isNotEmpty()) {
            return importSubBanks(rawName, payload, settings, templateId, overwriteOtoWithTemplate)
        }
        return importSingleFolder(rawName, payload, settings, templateId, overwriteOtoWithTemplate)
    }

    /** A multi-pitch archive is split into one sub-project per detected oto.ini bank. */
    private fun importSubBanks(
        rawName: String,
        payload: FolderImportPayload,
        settings: AppSettings,
        templateId: String?,
        overwriteOtoWithTemplate: Boolean,
    ): ImportResult {
        val base = cleanProjectName(rawName)
        val results = mutableListOf<ImportResult>()
        payload.subBanks.forEach { bank ->
            val label = bank.folderName.ifBlank { "主音阶" }
            val subName = "$base · $label"
            val single = bank.copy(
                folderName = listOf(payload.folderName, bank.folderName).filter { it.isNotBlank() }.joinToString("/"),
                projectBytes = null,
                projectFileName = null,
                projectFile = null,
                subBanks = emptyList(),
            )
            results += importSingleFolder(subName, single, settings, templateId, overwriteOtoWithTemplate)
        }
        if (results.isEmpty()) throw IllegalArgumentException("没有可导入的音阶")
        val totalWav = results.sumOf { it.project.samples.size }
        val totalEntries = results.sumOf { it.project.entries.size }
        val labels = payload.subBanks.map { it.folderName.ifBlank { "主音阶" } }
        val notes = mutableListOf(
            "检测到 ${results.size} 个音阶，已拆分为 ${results.size} 个子工程：${labels.joinToString("、")}（共 $totalWav 个 WAV、$totalEntries 条标注）",
        )
        results.forEachIndexed { idx, res ->
            res.notes.filter { it.contains("跳过") || it.contains("未导入") || it.contains("没有 oto.ini") }.forEach { note ->
                notes += "${labels[idx]}：$note"
            }
        }
        return ImportResult(
            project = results.first().project,
            notes = notes,
            entryCount = totalEntries,
            subProjects = results.drop(1).map { it.project },
        )
    }

    private fun importSingleFolder(
        rawName: String,
        payload: FolderImportPayload,
        settings: AppSettings,
        templateId: String?,
        overwriteOtoWithTemplate: Boolean,
    ): ImportResult {
        val now = System.currentTimeMillis()
        val id = newId()
        val metas = prepareAndWriteSamples(id, payload.samples)
        val name = cleanProjectName(rawName)
        val notes = mutableListOf<String>()
        val durations = metas.associate { it.name to it.durationMs }
        var encoding = if (settings.defaultEncoding == OtoEncoding.AUTO) OtoEncoding.SHIFT_JIS else settings.defaultEncoding
        val imported = mutableListOf<OtoEntry>()
        val hasOto = payload.otoBytes != null && payload.otoBytes.isNotEmpty()
        val overwriteOto = templateId != null && hasOto && overwriteOtoWithTemplate
        if (hasOto) {
            val decoded = OtoEncoding.decode(payload.otoBytes, settings.importEncoding)
            encoding = decoded.encoding
            val parsed = OtoParser.parseLines(decoded.text)
            if (overwriteOto) {
                // Template mode was explicitly confirmed: ignore the bundled oto.ini entries.
                notes += "已按「${OtoTemplates.get(templateId).displayName}」模板重新生成标注，原 oto.ini 的 ${parsed.entries.size} 条记录已覆盖"
            } else {
                // UTAU oto lines may carry relative folders, "./" prefixes or Windows casing;
                // map them onto the flattened imported sample names before conversion.
                val resolvedLines = parsed.entries.map { line ->
                    resolveSampleName(line.sample, metas.map { it.name })?.let { line.copy(sample = it) } ?: line
                }
                val (entries, lost) = OtoParser.toEntries(resolvedLines, durations, settings.allowNegativeOverlap)
                // Only keep entries which refer to an imported sample; duplicates are allowed like UTAU/vLabeler.
                val valid = entries.filter { it.sample in durations }
                imported += valid
                if (parsed.skippedLines.isNotEmpty()) notes += "跳过 ${parsed.skippedLines.size} 行无法解析的内容"
                if (lost.isNotEmpty()) notes += "${lost.size} 条标注引用了未导入的 WAV，已忽略"
                notes += "已读取 oto.ini（${decoded.encoding}，${parsed.entries.size} 条记录）"
            }
        } else if (templateId != null) {
            notes += "没有 oto.ini，将按「${OtoTemplates.get(templateId).displayName}」模板生成标注"
        } else {
            notes += "所选文件夹没有 oto.ini，已按默认参数生成标注"
        }
        val covered = imported.map { it.sample }.toSet()
        val remaining = metas.filter { it.name !in covered }
        val defaults = if (templateId != null) {
            OtoTemplates.generateEntries(remaining, templateId, settings.allowNegativeOverlap)
        } else {
            defaultsForMetas(remaining, settings.allowNegativeOverlap)
        }
        if (defaults.isNotEmpty() && imported.isNotEmpty()) {
            notes += if (templateId != null) {
                "按「${OtoTemplates.get(templateId).displayName}」模板为 ${remaining.size} 个未标注 WAV 补全了 ${defaults.size} 条标注"
            } else {
                "为 ${defaults.size} 个未标注 WAV 补全了默认条目"
            }
        }
        val entries = imported + defaults
        val project = OtoProject(
            id = id,
            name = name,
            createdAt = now,
            updatedAt = now,
            sourceType = ProjectSource.FOLDER,
            folderName = payload.folderName,
            encoding = encoding,
            allowNegativeOverlap = settings.allowNegativeOverlap,
            samples = metas,
            entries = entries,
        )
        saveProject(project)
        return ImportResult(project, notes)
    }

    @Synchronized
    fun createDemoProject(settings: AppSettings): ImportResult {
        val existing = loadProject(DEMO_ID)
        if (existing != null) return ImportResult(existing, listOf("已打开示例工程，之前的修改会保留。"))
        val now = System.currentTimeMillis()
        val id = DEMO_ID
        val raw = WavCodec.synthesizeDemoSamples()
        val samples = prepareSamples(raw.map { (name, bytes) -> IncomingSample(name) { bytes } })
        writeSamples(id, samples)
        val dur = samples.associate { it.name to it.meta.durationMs }
        fun entry(sample: String, name: String, left: Float, fixed: Float, preu: Float, ovl: Float, cutoff: Float, done: Boolean = false): OtoEntry =
            OtoGeometry.normalize(
                OtoEntry(sample, name, left, fixed, preu, ovl, cutoff, rightRelative = false, done = done),
                dur.getValue(sample),
                true,
            )
        val entries = listOf(
            entry("a.wav", "a", 55f, 260f, 165f, 65f, 445f, done = true),
            entry("a.wav", "_a", 20f, 220f, 110f, 40f, 370f),
            entry("ka.wav", "ka", 30f, 190f, 110f, 35f, 350f, done = true),
            entry("sa.wav", "sa", 25f, 220f, 155f, 45f, 375f),
            entry("sa.wav", "- sa", 10f, 230f, 150f, 60f, 370f),
            entry("ra.wav", "ra", 20f, 190f, 95f, 30f, 340f),
        )
        val project = OtoProject(
            id = id,
            name = "示例音源 · はる",
            createdAt = now,
            updatedAt = now,
            sourceType = ProjectSource.DEMO,
            folderName = "haruru-demo",
            encoding = OtoEncoding.SHIFT_JIS,
            allowNegativeOverlap = settings.allowNegativeOverlap,
            samples = samples.map { it.meta },
            entries = entries,
        )
        saveProject(project)
        return ImportResult(project, listOf("示例音源已生成：4 个 WAV、6 条标注，可直接拖线、试听与导出。"))
    }

    private data class ZipOtoCandidate(
        val entry: String,
        val dir: String,
        val bytes: ByteArray,
        val decoded: com.utau.otomobile.core.DecodedText,
        val parsedEntries: Int,
        val matchedCount: Int,
        val wavCount: Int,
    )

    /** Inspects a ZIP archive and returns its WAV/oto payload plus any CLB/CLTO project it contains. */
    @Synchronized
    fun inspectZip(payload: ZipImportPayload): FolderImportPayload {
        if (!hasZipMagic(payload.file, payload.bytes)) throw IllegalArgumentException("所选文件不是 ZIP 压缩包")
        val zipCharset = detectZipCharset(payload.file, payload.bytes)
        val entries = zipEntryNames(payload.file, payload.bytes, zipCharset)
        if (entries.isEmpty()) throw IllegalArgumentException("ZIP 压缩包里没有文件")
        val archiveName = payload.fileName.substringBeforeLast('.').ifBlank { "音源ZIP" }
        val wavEntries = entries.filter { it.lowercase().endsWith(".wav") }
        val otoCandidates = entries.filter { it.substringAfterLast('/').trim().equals("oto.ini", true) }
        fun dirOf(path: String): String = path.substringBeforeLast('/', "")
        fun underDir(path: String, dir: String): Boolean = dir.isEmpty() || path.startsWith("$dir/")
        fun samplesFor(paths: List<String>): List<IncomingSample> = paths.map { entry ->
            val baseName = entry.substringAfterLast('/')
            IncomingSample(baseName) {
                readZipEntry(payload.file, payload.bytes, entry, charset = zipCharset)
                    ?: throw IllegalStateException("压缩包中缺少 $baseName")
            }
        }

        // Self-contained CLB package: project.json (+ project.clb) together with samples/.
        val projectJsonEntry = entries.firstOrNull { it == "project.json" || it.endsWith("/project.json") }
        if (projectJsonEntry != null) {
            return FolderImportPayload(
                folderName = archiveName,
                // Expose packaged WAVs so "import as new voicebank" is available directly from a CLB package.
                samples = samplesFor(wavEntries),
                projectBytes = if (payload.file == null) payload.bytes else null,
                projectFileName = payload.fileName.ifBlank { "project.clb" },
                projectFile = payload.file,
            )
        }

        val projectCandidates = entries.filter { name ->
            val base = name.substringAfterLast('/').lowercase()
            base == "project.clb" || base == "project.clto" || base.endsWith(".clb") || base.endsWith(".clto")
        }
        val projectEntry = projectCandidates.firstOrNull { it.substringAfterLast('/').equals("project.clb", true) }
            ?: projectCandidates.firstOrNull { it.substringAfterLast('/').equals("project.clto", true) }
            ?: projectCandidates.minByOrNull { entry -> entry.count { it == '/' } }
        val projectBytes = projectEntry?.let {
            readZipEntry(payload.file, payload.bytes, it, charset = zipCharset, maxBytes = 64L * 1024 * 1024)
        }
        val projectFileName = projectEntry?.substringAfterLast('/')
        // A nested self-contained .clb/.clto archive inside a folder/ZIP may hold the WAV samples itself.
        val embeddedProjectSamples = if (projectBytes != null && isZip(projectBytes)) {
            samplesFromZipBytes(projectBytes, projectFileName ?: "project.clb")
        } else {
            emptyList()
        }

        // Parse every oto.ini and score it by how many entries actually match nearby WAVs.
        // This avoids an empty root oto.ini shadowing real pitch oto files in subfolders.
        val candidates = otoCandidates.mapNotNull { entry ->
            val dir = dirOf(entry)
            val raw = runCatching {
                readZipEntry(payload.file, payload.bytes, entry, charset = zipCharset, maxBytes = 32L * 1024 * 1024)
            }.getOrNull() ?: return@mapNotNull null
            val decoded = OtoEncoding.decode(raw, OtoEncoding.AUTO)
            val parsed = OtoParser.parseLines(decoded.text)
            val localWavs = wavEntries.filter { underDir(it, dir) }
            val matched = parsed.entries.count { line ->
                localWavs.any { wav -> zipWavMatchesOtoSample(wav, dir, line.sample) }
            }
            ZipOtoCandidate(entry, dir, raw, decoded, parsed.entries.size, matched, localWavs.size)
        }
        val valid = candidates
            .filter { it.parsedEntries > 0 && it.matchedCount > 0 }
            .sortedWith(compareBy({ it.dir.count { c -> c == '/' } }, { it.dir }))

        // Multiple pitch banks -> split into separate sub-projects, one per oto.ini.
        if (valid.size > 1) {
            val common = commonZipDir(valid.map { it.dir })
            val banks = valid.map { cand ->
                val nestedOtherDirs = valid
                    .filter { it !== cand && it.dir.isNotEmpty() && it.dir != cand.dir && underDir(it.dir, cand.dir) }
                    .map { it.dir }
                val ownWavs = wavEntries.filter { wav ->
                    underDir(wav, cand.dir) && nestedOtherDirs.none { nested -> underDir(wav, nested) }
                }.ifEmpty { wavEntries.filter { underDir(it, cand.dir) } }
                FolderImportPayload(
                    folderName = relativeBankLabel(cand.dir, common),
                    samples = samplesFor(ownWavs),
                    otoBytes = cand.bytes,
                )
            }
            return FolderImportPayload(
                folderName = archiveName,
                samples = banks.flatMap { it.samples },
                otoBytes = null,
                projectBytes = projectBytes,
                projectFileName = projectFileName,
                projectFile = payload.file,
                subBanks = banks,
            )
        }

        // Single bank: take the valid oto even if it lives in a nested folder.
        if (valid.size == 1) {
            val bank = valid.first()
            val bankWavs = wavEntries.filter { underDir(it, bank.dir) }.ifEmpty { wavEntries }
            return FolderImportPayload(
                folderName = archiveName,
                samples = samplesFor(bankWavs),
                otoBytes = bank.bytes,
                projectBytes = projectBytes,
                projectFileName = projectFileName,
            )
        }

        // No oto with matching entries: fall back to the most promising candidate (or plain WAVs).
        val fallback = candidates.sortedWith(
            compareByDescending<ZipOtoCandidate> { it.parsedEntries > 0 }
                .thenByDescending { it.matchedCount }
                .thenByDescending { it.wavCount }
                .thenBy { it.dir.count { c -> c == '/' } },
        ).firstOrNull()
        val prefix = fallback?.dir ?: ""
        val selectedWavs = wavEntries.filter { underDir(it, prefix) }.ifEmpty { wavEntries }
        // Read WAV entries lazily from the ZIP when a sample is actually imported, so large
        // voicebank archives no longer need hundreds of MB of heap.
        val selectedSamples = if (selectedWavs.isNotEmpty()) samplesFor(selectedWavs) else embeddedProjectSamples
        return FolderImportPayload(
            folderName = archiveName,
            samples = selectedSamples,
            otoBytes = fallback?.bytes,
            projectBytes = projectBytes,
            projectFileName = projectFileName,
        )
    }

    private fun samplesFromZipBytes(bytes: ByteArray, label: String): List<IncomingSample> {
        if (!isZip(bytes)) return emptyList()
        val charset = runCatching { detectZipCharset(null, bytes) }.getOrDefault(Charsets.UTF_8)
        val names = runCatching { zipEntryNames(null, bytes, charset) }.getOrDefault(emptyList())
        val wavNames = names.filter { it.lowercase().endsWith(".wav") }
        return wavNames.map { entry ->
            val baseName = entry.substringAfterLast('/')
            IncomingSample(baseName) {
                readZipEntry(null, bytes, entry, charset = charset, maxBytes = 160L * 1024 * 1024)
                    ?: throw IllegalStateException("$label 中缺少 $baseName")
            }
        }
    }

    private fun zipWavMatchesOtoSample(wavEntry: String, otoDir: String, rawSample: String): Boolean {
        val sample = normalizeZipName(rawSample.trim()).removePrefix("./")
        if (sample.isEmpty()) return false
        val relativeWav = if (otoDir.isEmpty()) wavEntry else wavEntry.removePrefix("$otoDir/")
        if (relativeWav.equals(sample, ignoreCase = true) || wavEntry.equals(sample, ignoreCase = true)) return true
        return wavEntry.substringAfterLast('/').equals(sample.substringAfterLast('/'), ignoreCase = true)
    }

    private fun commonZipDir(dirs: List<String>): String {
        if (dirs.isEmpty()) return ""
        val split = dirs.map { if (it.isEmpty()) emptyList() else it.split('/') }
        val common = mutableListOf<String>()
        val minSize = split.minOf { it.size }
        for (i in 0 until minSize) {
            val part = split.first()[i]
            if (split.all { it[i] == part }) common += part else break
        }
        return common.joinToString("/")
    }

    private fun relativeBankLabel(dir: String, commonDir: String): String {
        val rel = when {
            dir.isEmpty() -> ""
            commonDir.isEmpty() -> dir
            dir == commonDir -> ""
            dir.startsWith("$commonDir/") -> dir.removePrefix("$commonDir/")
            else -> dir
        }
        return rel.trim('/').ifBlank { "主音阶" }
    }

    private fun normalizeZipName(raw: String): String = raw.replace('\\', '/').trimStart('/')

    private fun isJunkZipEntry(name: String): Boolean {
        val base = name.substringAfterLast('/')
        return name.startsWith("__MACOSX/") || name.contains("/__MACOSX/") || base.startsWith(".")
    }

    private fun isZipBytes(bytes: ByteArray?): Boolean =
        bytes != null && bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    private fun hasZipMagic(file: File?, bytes: ByteArray?): Boolean {
        if (file != null) {
            return runCatching {
                FileInputStream(file).use { stream ->
                    val head = ByteArray(2)
                    stream.read(head) == 2 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
                }
            }.getOrDefault(false)
        }
        return isZipBytes(bytes)
    }

    private val zipCharsetCandidates: List<Charset> = listOf(
        Charsets.UTF_8,
        Charset.forName("GBK"),
        Charset.forName("Shift_JIS"),
    )

    private fun rawZipEntryNames(file: File?, bytes: ByteArray?, charset: Charset): List<String> {
        if (file != null) {
            return runCatching {
                ZipFile(file, charset).use { zip ->
                    zip.entries().asSequence().map { it.name }.toList()
                }
            }.getOrDefault(emptyList())
        }
        val raw = bytes ?: return emptyList()
        return runCatching {
            val names = mutableListOf<String>()
            ZipInputStream(ByteArrayInputStream(raw), charset).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    names += entry.name
                }
            }
            names
        }.getOrDefault(emptyList())
    }

    private fun zipNameScore(names: List<String>): Int {
        var score = 0
        names.forEach { name ->
            name.forEach { c ->
                when {
                    c == '\uFFFD' -> score -= 50
                    c.code < 0x20 -> score -= 20
                    c.code in 0xE000..0xF8FF -> score -= 20
                    c.code in 0x0080..0x009F -> score -= 10
                    c.code in 0xFF61..0xFF9F -> score -= 4 // half-width kana noise from mis-decoded GBK
                    c.code in 0x3040..0x30FF -> score += 4 // kana strongly suggests Shift_JIS
                    c.code in 0x4E00..0x9FFF -> score += 1
                }
            }
        }
        return score
    }

    /** Windows ZIPs often store GBK entry names without the UTF-8 flag; Japanese banks use Shift_JIS. */
    private fun detectZipCharset(file: File?, bytes: ByteArray?): Charset {
        var best = Charsets.UTF_8
        var bestScore = Int.MIN_VALUE
        zipCharsetCandidates.forEach { cs ->
            val names = rawZipEntryNames(file, bytes, cs)
            if (names.isNotEmpty()) {
                val score = zipNameScore(names)
                if (score > bestScore) {
                    best = cs
                    bestScore = score
                }
            }
        }
        return best
    }

    private fun zipEntryNames(file: File?, bytes: ByteArray?, charset: Charset = Charsets.UTF_8): List<String> {
        if (file != null) {
            ZipFile(file, charset).use { zip ->
                return zip.entries().asSequence()
                    .filter { !it.isDirectory }
                    .map { normalizeZipName(it.name) }
                    .filterNot { isJunkZipEntry(it) }
                    .toList()
            }
        }
        val raw = bytes ?: return emptyList()
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(raw), charset).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val clean = normalizeZipName(entry.name)
                if (!isJunkZipEntry(clean)) names += clean
            }
        }
        return names
    }

    private fun readZipEntry(
        file: File?,
        bytes: ByteArray?,
        wanted: String,
        maxBytes: Long = 160L * 1024 * 1024,
        charset: Charset = Charsets.UTF_8,
    ): ByteArray? {
        val target = normalizeZipName(wanted)
        if (file != null) {
            ZipFile(file, charset).use { zip ->
                val entry = zip.entries().asSequence()
                    .firstOrNull { !it.isDirectory && normalizeZipName(it.name) == target }
                    ?: return null
                return zip.getInputStream(entry).use { readStreamLimited(it, maxBytes, target) }
            }
        }
        val raw = bytes ?: return null
        ZipInputStream(ByteArrayInputStream(raw), charset).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && normalizeZipName(entry.name) == target) {
                    return readStreamLimited(zip, maxBytes, target)
                }
            }
        }
        return null
    }

    private fun readStreamLimited(input: InputStream, maxBytes: Long, label: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) {
                throw IllegalArgumentException("${label.substringAfterLast('/')} 过大（单个文件上限 ${maxBytes / 1024 / 1024} MB）")
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** Continues editing a CLB/CLTO project discovered in a folder or ZIP, pairing it with nearby WAVs. */
    @Synchronized
    fun importProjectBundle(rawName: String, payload: FolderImportPayload, settings: AppSettings): ImportResult {
        payload.projectFile?.let { file ->
            return importClb(
                ClbImportPayload(payload.projectFileName ?: "project.clb", file = file),
                settings,
            )
        }
        val bytes = payload.projectBytes ?: throw IllegalArgumentException("没有找到 CLB 工程文件")
        if (isZip(bytes)) {
            return importClb(ClbImportPayload(payload.projectFileName ?: "project.clb", bytes), settings)
        }
        val text = decodeProjectText(bytes).trim()
        if (text.startsWith("{")) {
            val parsed = runCatching { OtoProjectJson.fromJson(text) }.getOrElse {
                throw IllegalArgumentException("CLB 工程内容无法解析：${it.message ?: "格式错误"}")
            }
            return importTextProject(rawName, payload, parsed, settings)
        }
        if (looksLikeLegacyClto(text)) {
            return importLegacyClto(rawName, payload, text, settings)
        }
        throw IllegalArgumentException("无法识别的 CLB 工程格式")
    }

    private fun importTextProject(
        rawName: String,
        payload: FolderImportPayload,
        parsed: OtoProject,
        settings: AppSettings,
    ): ImportResult {
        if (payload.samples.isEmpty()) {
            throw IllegalArgumentException("这个 CLB 只包含工程数据，请把它放进装有 WAV 的文件夹或 ZIP 后再导入")
        }
        val now = System.currentTimeMillis()
        val id = newId()
        val metas = prepareAndWriteSamples(id, payload.samples)
        val durations = metas.associate { it.name to it.durationMs }
        val notes = mutableListOf<String>()
        val matched = parsed.entries.filter { it.sample in durations }
        val entries = matched.map { OtoGeometry.normalize(it, durations.getValue(it.sample), settings.allowNegativeOverlap) }.toMutableList()
        val covered = entries.map { it.sample }.toSet()
        val defaults = defaultsForMetas(metas.filter { it.name !in covered }, settings.allowNegativeOverlap)
        entries += defaults
        val lost = parsed.entries.size - matched.size
        if (lost > 0) notes += "$lost 条标注引用了不存在的 WAV，已忽略"
        if (defaults.isNotEmpty() && matched.isNotEmpty()) notes += "为 ${defaults.size} 个未标注 WAV 补全了默认条目"
        if (entries.isEmpty()) {
            samplesDir(id).deleteRecursively()
            throw IllegalArgumentException("CLB 中的条目与所选文件夹里的 WAV 不匹配")
        }
        val enc = parsed.encoding.takeIf { it == OtoEncoding.UTF8 || it == OtoEncoding.SHIFT_JIS || it == OtoEncoding.GBK } ?: settings.defaultEncoding
        val project = parsed.copy(
            id = id,
            name = cleanProjectName(parsed.name.ifBlank { rawName }),
            createdAt = now,
            updatedAt = now,
            allowNegativeOverlap = settings.allowNegativeOverlap,
            samples = metas,
            entries = entries,
        )
        saveProject(project)
        notes.add(0, "已按 CLB 继续编辑「${project.name}」：${metas.size} 个 WAV、${entries.size} 条标注。")
        return ImportResult(project, notes)
    }

    private fun importLegacyClto(
        rawName: String,
        payload: FolderImportPayload,
        text: String,
        settings: AppSettings,
    ): ImportResult {
        if (payload.samples.isEmpty()) {
            throw IllegalArgumentException("旧版 CLTO 工程需要和 WAV 采样放在同一个文件夹或 ZIP 中")
        }
        val now = System.currentTimeMillis()
        val id = newId()
        val metas = prepareAndWriteSamples(id, payload.samples)
        val durations = metas.associate { it.name to it.durationMs }
        val notes = mutableListOf<String>()
        var projectName = rawName
        var template = ""
        var section = ""
        val otoLines = mutableListOf<String>()
        // Legacy CLTO files vary between versions: metadata may appear before or after [oto],
        // and some builds omit the section header entirely and store raw oto.ini lines.
        text.lines().forEach { raw ->
            val line = raw.trim().trimEnd('\r')
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) return@forEach
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.trim('[', ']').trim().lowercase()
                return@forEach
            }
            val commaCount = line.count { it == ',' }
            val inOtoSection = section == "oto" || section == "annotation" || section == "labels"
            val looksLikeOtoLine = commaCount >= 6 && !line.substringBefore(',').contains('=')
            if (inOtoSection || looksLikeOtoLine || (section.isEmpty() && commaCount >= 6)) {
                otoLines += line
            } else if (line.contains('=')) {
                val key = line.substringBefore('=').trim().lowercase()
                val value = line.substringAfter('=').trim()
                when (key) {
                    "name", "projectname", "project_name", "title" -> if (value.isNotBlank()) projectName = value
                    "template", "style", "labeler" -> if (value.isNotBlank()) template = value
                }
            }
        }
        val parsed = OtoParser.parseLines(otoLines.joinToString("\n"))
        val normalized = parsed.entries.map { line ->
            if (line.sample in durations) line else line.copy(sample = line.sample.replace('\\', '/').substringAfterLast('/'))
        }
        val (rawEntries, lost) = OtoParser.toEntries(normalized, durations, settings.allowNegativeOverlap)
        val matched = rawEntries.filter { it.sample in durations }
        val entries = matched.toMutableList()
        val covered = entries.map { it.sample }.toSet()
        val defaults = defaultsForMetas(metas.filter { it.name !in covered }, settings.allowNegativeOverlap)
        entries += defaults
        if (lost.isNotEmpty()) notes += "${lost.size} 条标注引用了不存在的 WAV，已忽略"
        if (defaults.isNotEmpty() && matched.isNotEmpty()) notes += "为 ${defaults.size} 个未标注 WAV 补全了默认条目"
        if (entries.isEmpty()) {
            samplesDir(id).deleteRecursively()
            throw IllegalArgumentException("工程里没有可用的标注条目")
        }
        val encoding = if (settings.defaultEncoding == OtoEncoding.AUTO) OtoEncoding.SHIFT_JIS else settings.defaultEncoding
        val project = OtoProject(
            id = id,
            name = cleanProjectName(projectName),
            createdAt = now,
            updatedAt = now,
            sourceType = ProjectSource.FOLDER,
            folderName = template.ifBlank { payload.folderName },
            encoding = encoding,
            allowNegativeOverlap = settings.allowNegativeOverlap,
            samples = metas,
            entries = entries,
        )
        saveProject(project)
        notes.add(0, "已按旧版 CLB/CLTO 工程继续编辑「${project.name}」：${metas.size} 个 WAV、${entries.size} 条标注。")
        if (parsed.skippedLines.isNotEmpty()) notes += "跳过 ${parsed.skippedLines.size} 行无法解析的内容"
        return ImportResult(project, notes)
    }

    private fun decodeProjectText(bytes: ByteArray): String {
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val noBom = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) bytes.copyOfRange(3, bytes.size) else bytes
        for (charset in listOf(Charsets.UTF_8, Charset.forName("Shift_JIS"), Charset.forName("GBK"))) {
            val decoded = runCatching {
                charset.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(noBom))
                    .toString()
            }.getOrNull()
            if (decoded != null) return decoded
        }
        return String(noBom, Charsets.UTF_8)
    }

    private fun looksLikeLegacyClto(text: String): Boolean {
        if (text.contains("[oto]", ignoreCase = true) || text.contains("# Clabeler Project", ignoreCase = true)) return true
        // Old exports without a section header: recognize raw oto lines (7 comma-separated fields).
        return text.lineSequence().any { raw ->
            val line = raw.trim()
            line.isNotEmpty() && !line.startsWith("#") && line.count { it == ',' } >= 6 &&
                !line.substringBefore(',').contains('=')
        }
    }

    private fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    /** Exports a self-contained CLB package (project.json + samples) for moving between devices. */
    @Synchronized
    fun exportClb(project: OtoProject): ExportResult {
        exportsDir.mkdirs()
        val file = File(exportsDir, safeFileName(project.name) + ".clb")
        val sampleDir = samplesDir(project.id)
        var added = 0
        ZipOutputStream(FileOutputStream(file).buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(OtoProjectJson.toJson(project).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            project.samples.forEach { meta ->
                val f = File(sampleDir, meta.name)
                if (f.exists()) {
                    zip.putNextEntry(ZipEntry("samples/${meta.name}"))
                    f.inputStream().buffered().use { it.copyTo(zip) }
                    zip.closeEntry()
                    added++
                }
            }
        }
        return ExportResult(file, "CLB", false, project.entries.size, added)
    }

    /** Imports a CLB produced by [exportClb] as a new project, leaving the original untouched. */
    @Synchronized
    fun importClb(payload: ClbImportPayload, settings: AppSettings): ImportResult {
        if (payload.file == null) {
            val bytes = payload.bytes
            if (bytes != null && bytes.isNotEmpty() && bytes[0] == '{'.code.toByte()) {
                throw IllegalArgumentException("这是纯文本 CLB 工程，请将它和 WAV 放在同一个文件夹或 ZIP 中导入")
            }
            if (!isZipBytes(bytes)) {
                throw IllegalArgumentException("不是可识别的 CLB 工程包（应为包含 project.json 的 CLB 容器）")
            }
        } else {
            val first = runCatching {
                FileInputStream(payload.file).use { it.read().toChar() }
            }.getOrNull()
            if (first == '{') {
                throw IllegalArgumentException("这是纯文本 CLB 工程，请将它和 WAV 放在同一个文件夹或 ZIP 中导入")
            }
            if (!hasZipMagic(payload.file, payload.bytes)) {
                throw IllegalArgumentException("不是可识别的 CLB 工程包（应为包含 project.json 的 CLB 容器）")
            }
        }
        val zipCharset = detectZipCharset(payload.file, payload.bytes)
        val entries = zipEntryNames(payload.file, payload.bytes, zipCharset)
        val projectKey = entries.firstOrNull { it == "project.json" }
            ?: entries.firstOrNull { it.endsWith("/project.json") }
            ?: entries.firstOrNull { it == "project.clb" }
            ?: entries.firstOrNull { it.endsWith("/project.clb") }
            ?: throw IllegalArgumentException("CLB 中缺少 project.json")
        val prefix = projectKey.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        val projectJson = readZipEntry(payload.file, payload.bytes, projectKey, maxBytes = 16L * 1024 * 1024, charset = zipCharset)
            ?: throw IllegalArgumentException("CLB 中的 project.json 读取失败")
        val parsed = OtoProjectJson.fromJson(String(projectJson, Charsets.UTF_8))
        val sampleEntries = entries
            .filter { it.startsWith(prefix + "samples/") }
            .associateBy { it.removePrefix(prefix + "samples/") }

        val now = System.currentTimeMillis()
        val id = newId()
        var missingSamples = 0
        val dir = samplesDir(id)
        val loadedMetas = mutableListOf<SampleMeta>()
        val renamed = mutableMapOf<String, String>()
        try {
            dir.mkdirs()
            // Stream one WAV at a time: decode, write to disk, release the byte array.
            parsed.samples.forEach { meta ->
                val diskName = meta.name.replace('\\', '/').substringAfterLast('/').ifBlank { "sample.wav" }
                val entryName = sampleEntries[meta.name] ?: sampleEntries[diskName]
                val data = entryName?.let {
                    runCatching { readZipEntry(payload.file, payload.bytes, it) }.getOrNull()
                }
                if (data == null) {
                    missingSamples++
                    return@forEach
                }
                val info = runCatching { WavCodec.decode(data) }.getOrNull()
                if (info == null) {
                    missingSamples++
                    return@forEach
                }
                File(dir, diskName).writeBytes(data)
                renamed[meta.name] = diskName
                loadedMetas += SampleMeta(diskName, info.durationMs, info.sampleRate, info.channels, info.bits)
            }
            if (loadedMetas.isEmpty()) throw IllegalArgumentException("CLB 中没有可用的 WAV 样本")
            val durationMap = loadedMetas.associate { it.name to it.durationMs }
            val entriesOut = parsed.entries.mapNotNull { rawEntry ->
                val mappedName = renamed[rawEntry.sample] ?: rawEntry.sample
                val duration = durationMap[mappedName] ?: return@mapNotNull null
                val mappedEntry = if (mappedName != rawEntry.sample) rawEntry.copy(sample = mappedName) else rawEntry
                OtoGeometry.normalize(mappedEntry, duration, settings.allowNegativeOverlap)
            }
            val fallbackName = payload.fileName.substringBeforeLast('.', payload.fileName).ifBlank { parsed.name }
            val project = parsed.copy(
                id = id,
                name = cleanProjectName(parsed.name.ifBlank { fallbackName }),
                createdAt = now,
                updatedAt = now,
                allowNegativeOverlap = settings.allowNegativeOverlap,
                samples = loadedMetas,
                entries = entriesOut,
            )
            saveProject(project)
            val notes = mutableListOf("已从 CLB 恢复「${project.name}」：${loadedMetas.size} 个 WAV、${entriesOut.size} 条标注。")
            if (missingSamples > 0) notes += "$missingSamples 个缺失样本已跳过"
            return ImportResult(project, notes)
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    @Synchronized
    fun exportOto(project: OtoProject): ExportResult {
        val text = OtoWriter.buildText(project)
        val encoded = OtoEncoding.encode(text, project.encoding)
        exportsDir.mkdirs()
        val file = File(exportsDir, safeFileName(project.name) + "_oto.ini")
        file.writeBytes(encoded.bytes)
        return ExportResult(file, encoded.encodingUsed, encoded.fallback, project.entries.size, project.samples.size)
    }

    @Synchronized
    fun exportZip(project: OtoProject): ExportResult {
        val text = OtoWriter.buildText(project)
        val encoded = OtoEncoding.encode(text, project.encoding)
        exportsDir.mkdirs()
        val file = File(exportsDir, safeFileName(project.name) + "_voicebank.zip")
        val sampleDir = samplesDir(project.id)
        var added = 0
        ZipOutputStream(FileOutputStream(file).buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("oto.ini"))
            zip.write(encoded.bytes)
            zip.closeEntry()
            project.samples.forEach { meta ->
                val f = File(sampleDir, meta.name)
                if (f.exists()) {
                    zip.putNextEntry(ZipEntry(meta.name))
                    f.inputStream().buffered().use { it.copyTo(zip) }
                    zip.closeEntry()
                    added++
                }
            }
        }
        return ExportResult(file, encoded.encodingUsed, encoded.fallback, project.entries.size, added)
    }

    companion object {
        const val DEMO_ID = "demo-project"

        fun cleanProjectName(raw: String): String {
            val s = raw.trim().replace(Regex("\\s+"), " ")
            return s.ifBlank { "未命名工程" }.take(48)
        }

        fun sanitizeSampleName(raw: String): String {
            val base = raw.replace('\\', '/').substringAfterLast('/').trim()
            val cleaned = base.replace(Regex("[\\u0000-\\u001F<>:\"/\\\\|?*]"), "_")
            val safe = cleaned.ifBlank { "sample.wav" }.take(120)
            return if (safe.contains('.')) safe else "$safe.wav"
        }

        fun safeFileName(raw: String): String {
            val cleaned = raw.trim().replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_").trimEnd('.', ' ')
            return cleaned.ifBlank { "utau_project" }.take(60)
        }

        fun uniqueNames(names: List<String>): List<String> {
            val count = mutableMapOf<String, Int>()
            val used = mutableSetOf<String>()
            return names.map { name ->
                var candidate = name
                val lower = name.lowercase()
                if (candidate in used) {
                    val dot = name.lastIndexOf('.')
                    val stem = if (dot > 0) name.substring(0, dot) else name
                    val ext = if (dot > 0) name.substring(dot) else ""
                    var n = (count[lower] ?: 1) + 1
                    do {
                        candidate = "${stem}_$n$ext"
                        n++
                    } while (candidate in used)
                    count[lower] = n - 1
                } else {
                    count[lower] = 1
                }
                used += candidate
                candidate
            }
        }
    }
}