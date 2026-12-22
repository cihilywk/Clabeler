package com.utau.otomobile.platform

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.content.pm.ActivityInfo
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.utau.otomobile.MainActivity
import com.utau.otomobile.core.OtoEncoding
import com.utau.otomobile.core.OtoParser
import com.utau.otomobile.data.ClbImportPayload
import com.utau.otomobile.data.ContentSource
import com.utau.otomobile.data.FolderImportPayload
import com.utau.otomobile.data.IncomingSample
import com.utau.otomobile.data.ZipImportPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/** Android implementation of SAF pickers, asset decoding, sharing and external links. */
class AndroidPlatformIo(private val activity: ComponentActivity) : PlatformIo {
    private val app = activity.applicationContext
    private val audioEngine = AndroidAudioEngine(activity)

    override val content: ContentSource = object : ContentSource {
        override fun readBytes(path: String): ByteArray = app.assets.open(path).use { it.readBytes() }
    }

    override val imageLoader: ImageLoader = object : ImageLoader {
        private val cache = object : LruCache<String, ImageBitmap>(28 * 1024) {
            override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4 / 1024).coerceAtLeast(1)
        }

        override suspend fun load(path: String): ImageBitmap? {
            val key = path.trimStart('/')
            cache.get(key)?.let { return it }
            return withContext(Dispatchers.IO) {
                val candidates = listOf("tutorial/$key", key)
                var decoded: ImageBitmap? = null
                for (assetPath in candidates) {
                    decoded = runCatching {
                        app.assets.open(assetPath).use { stream ->
                            val opts = BitmapFactory.Options().apply {
                                inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                            }
                            BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
                        }
                    }.getOrNull()
                    if (decoded != null) break
                }
                decoded?.also { cache.put(key, it) }
            }
        }
    }

    override val audio: AudioEngine = audioEngine

    private var pendingFolder: ((FolderImportPayload?) -> Unit)? = null
    private var pendingFolderError: ((String) -> Unit)? = null
    private var pendingWav: ((List<IncomingSample>) -> Unit)? = null
    private var pendingWavError: ((String) -> Unit)? = null
    private var pendingClb: ((ClbImportPayload) -> Unit)? = null
    private var pendingClbError: ((String) -> Unit)? = null
    private var pendingZip: ((ZipImportPayload) -> Unit)? = null
    private var pendingZipError: ((String) -> Unit)? = null

    private fun failFolder(msg: String) {
        pendingFolderError?.invoke(msg)
        pendingFolder = null
        pendingFolderError = null
    }

    private val folderLauncher = activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val onLoaded = pendingFolder
        val onError = pendingFolderError
        pendingFolder = null
        pendingFolderError = null
        if (uri == null) {
            onLoaded?.invoke(null)
            return@registerForActivityResult
        }
        runCatching {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Thread {
            val result = runCatching { readFolder(uri) }
            activity.runOnUiThread {
                result.onSuccess { onLoaded?.invoke(it) }.onFailure { onError?.invoke(it.message ?: "读取文件夹失败") }
            }
        }.start()
    }

    override fun pickFolder(onLoaded: (FolderImportPayload?) -> Unit, onError: (String) -> Unit) {
        pendingFolder = onLoaded
        pendingFolderError = onError
        runCatching { folderLauncher.launch(null) }.onFailure {
            pendingFolder = null
            pendingFolderError = null
            onError("无法打开系统文件夹选择器：${it.message ?: "未知错误"}")
        }
    }

    private val wavLauncher = activity.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val onLoaded = pendingWav
        val onError = pendingWavError
        pendingWav = null
        pendingWavError = null
        if (uris.isEmpty()) {
            onLoaded?.invoke(emptyList())
            return@registerForActivityResult
        }
        Thread {
            val result = runCatching {
                uris.map { uri ->
                    val name = displayName(uri) ?: "sample.wav"
                    IncomingSample(name) { readUriBytes(uri) }
                }
            }
            activity.runOnUiThread {
                result.onSuccess { onLoaded?.invoke(it) }.onFailure { onError?.invoke(it.message ?: "读取 WAV 失败") }
            }
        }.start()
    }

    override fun pickWavFiles(onLoaded: (List<IncomingSample>) -> Unit, onError: (String) -> Unit) {
        pendingWav = onLoaded
        pendingWavError = onError
        runCatching { wavLauncher.launch(arrayOf("audio/*")) }.onFailure {
            pendingWav = null
            pendingWavError = null
            onError("无法打开文件选择器：${it.message ?: "未知错误"}")
        }
    }

    private val clbLauncher = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val onLoaded = pendingClb
        val onError = pendingClbError
        pendingClb = null
        pendingClbError = null
        if (uri == null) return@registerForActivityResult
        Thread {
            val result = runCatching {
                val name = displayName(uri) ?: "project.clb"
                val tmp = copyUriToTempFile(uri, "clb", ".clb")
                try {
                    if (tmp.length() == 0L) throw IllegalArgumentException("所选文件是空文件")
                    ClbImportPayload(name, file = tmp)
                } catch (e: Exception) {
                    tmp.delete()
                    throw e
                }
            }
            activity.runOnUiThread {
                result.onSuccess { onLoaded?.invoke(it) }.onFailure { onError?.invoke(it.message ?: "读取 CLB 失败") }
            }
        }.start()
    }

    override fun pickClbFile(onLoaded: (ClbImportPayload) -> Unit, onError: (String) -> Unit) {
        pendingClb = onLoaded
        pendingClbError = onError
        runCatching { clbLauncher.launch(arrayOf("*/*")) }.onFailure {
            pendingClb = null
            pendingClbError = null
            onError("无法打开文件选择器：${it.message ?: "未知错误"}")
        }
    }

    private val zipLauncher = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val onLoaded = pendingZip
        val onError = pendingZipError
        pendingZip = null
        pendingZipError = null
        if (uri == null) return@registerForActivityResult
        Thread {
            val result = runCatching {
                val name = displayName(uri) ?: "voicebank.zip"
                val tmp = copyUriToTempFile(uri, "zip", ".zip")
                try {
                    val magicOk = runCatching {
                        tmp.inputStream().use { s ->
                            val h = ByteArray(2)
                            s.read(h) == 2 && h[0] == 'P'.code.toByte() && h[1] == 'K'.code.toByte()
                        }
                    }.getOrDefault(false)
                    if (!magicOk) throw IllegalArgumentException("所选文件不是 ZIP 压缩包")
                    ZipImportPayload(name, file = tmp)
                } catch (e: Exception) {
                    tmp.delete()
                    throw e
                }
            }
            activity.runOnUiThread {
                result.onSuccess { onLoaded?.invoke(it) }.onFailure { onError?.invoke(it.message ?: "读取 ZIP 失败") }
            }
        }.start()
    }

    override fun pickZipFile(onLoaded: (ZipImportPayload) -> Unit, onError: (String) -> Unit) {
        pendingZip = onLoaded
        pendingZipError = onError
        runCatching { zipLauncher.launch(arrayOf("*/*")) }.onFailure {
            pendingZip = null
            pendingZipError = null
            onError("无法打开文件选择器：${it.message ?: "未知错误"}")
        }
    }

    private var pendingBgLoaded: ((String) -> Unit)? = null
    private var pendingBgError: ((String) -> Unit)? = null

    private val bgLauncher = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val onLoaded = pendingBgLoaded
        val onError = pendingBgError
        pendingBgLoaded = null
        pendingBgError = null
        if (uri == null) return@registerForActivityResult
        Thread {
            val result = runCatching {
                val name = displayName(uri) ?: "background.jpg"
                val ext = name.substringAfterLast('.', "jpg").lowercase().takeIf { it in listOf("jpg", "jpeg", "png", "webp") } ?: "jpg"
                copyUriToTempFile(uri, "bg", ".$ext").absolutePath
            }
            activity.runOnUiThread {
                result.onSuccess { onLoaded?.invoke(it) }.onFailure { onError?.invoke(it.message ?: "读取背景图失败") }
            }
        }.start()
    }

    override fun pickBackgroundImage(onLoaded: (String) -> Unit, onError: (String) -> Unit) {
        pendingBgLoaded = onLoaded
        pendingBgError = onError
        runCatching { bgLauncher.launch(arrayOf("image/*")) }.onFailure {
            pendingBgLoaded = null
            pendingBgError = null
            onError("无法打开图片选择器：${it.message ?: "未知错误"}")
        }
    }

    override fun loadImage(path: String): ImageBitmap? = runCatching {
        if (path.isBlank()) return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxSide / sample > 2048) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
    }.getOrNull()

    override fun cropBackgroundImage(
        sourcePath: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        targetWidth: Int,
        targetHeight: Int,
        outFile: File,
        onDone: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        Thread {
            val result = runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(sourcePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) error("无法解析这张图片")
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 4096) sample *= 2
                val src = BitmapFactory.decodeFile(sourcePath, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: error("读取图片失败")
                val w = src.width
                val h = src.height
                val x0 = (left.coerceIn(0f, 1f) * w).toInt().coerceIn(0, w - 1)
                val y0 = (top.coerceIn(0f, 1f) * h).toInt().coerceIn(0, h - 1)
                val x1 = (right.coerceIn(0f, 1f) * w).toInt().coerceIn(x0 + 1, w)
                val y1 = (bottom.coerceIn(0f, 1f) * h).toInt().coerceIn(y0 + 1, h)
                val cropped = Bitmap.createBitmap(src, x0, y0, x1 - x0, y1 - y0)
                val tw = targetWidth.coerceAtLeast(1)
                val th = targetHeight.coerceAtLeast(1)
                // Output is exactly screen-sized so the wallpaper maps 1:1 to the device window.
                val output = if (cropped.width == tw && cropped.height == th) cropped
                else Bitmap.createScaledBitmap(cropped, tw, th, true)
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { out ->
                    if (!output.compress(Bitmap.CompressFormat.PNG, 100, out)) error("保存裁剪图片失败")
                }
                if (output !== cropped && output !== src) output.recycle()
                if (cropped !== src) cropped.recycle()
                src.recycle()
                outFile.absolutePath
            }
            activity.runOnUiThread {
                result.onSuccess { onDone(it) }.onFailure { onError(it.message ?: "裁剪背景图失败") }
            }
        }.start()
    }

    override fun shareFile(file: File, mimeType: String, title: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.files", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(Intent.createChooser(send, title))
        }.onFailure {
            android.widget.Toast.makeText(activity, "无法打开分享面板：${it.message ?: "未知错误"}", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    override fun openUrl(url: String) {
        runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            android.widget.Toast.makeText(activity, "无法打开链接", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    override fun setPortraitLocked(locked: Boolean) {
        activity.requestedOrientation = if (locked) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            // SENSOR ignores the system auto-rotate switch, so unlocking always allows rotation.
            ActivityInfo.SCREEN_ORIENTATION_SENSOR
        }
    }

    override fun onThemeModeChanged(themeMode: Int) {
        (activity as? MainActivity)?.applyThemeMode(themeMode)
    }

    private data class TreeFile(val rel: String, val file: DocumentFile)

    private data class FolderOtoCandidate(
        val rel: String,
        val dir: String,
        val raw: ByteArray,
        val parsedEntries: Int,
        val matchedCount: Int,
        val wavCount: Int,
    )

    private fun listTree(dir: DocumentFile, prefix: String = "", depth: Int = 0): List<TreeFile> {
        // Deeply nested voicebank folders are common; avoid an arbitrary shallow cutoff.
        if (depth > 24) return emptyList()
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return emptyList()
        val out = mutableListOf<TreeFile>()
        for (child in children) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            val rel = if (prefix.isEmpty()) name else "$prefix/$name"
            if (child.isDirectory) {
                out += listTree(child, rel, depth + 1)
            } else {
                out += TreeFile(rel, child)
            }
        }
        return out
    }

    private fun readFolder(uri: Uri): FolderImportPayload {
        val tree = DocumentFile.fromTreeUri(app, uri) ?: throw IllegalStateException("无法访问所选文件夹")
        val files = listTree(tree)
        val wavFiles = files.filter { it.rel.endsWith(".wav", ignoreCase = true) }
        val otoFiles = files.filter { it.rel.substringAfterLast('/').equals("oto.ini", ignoreCase = true) }

        fun dirOf(rel: String): String = rel.substringBeforeLast('/', "")
        fun underDir(rel: String, dir: String): Boolean = dir.isEmpty() || rel.startsWith("$dir/")
        fun matches(wavRel: String, otoDir: String, rawSample: String): Boolean {
            val sample = rawSample.trim().replace('\\', '/').trimStart('/').removePrefix("./")
            if (sample.isEmpty()) return false
            val relativeWav = if (otoDir.isEmpty()) wavRel else wavRel.removePrefix("$otoDir/")
            if (relativeWav.equals(sample, ignoreCase = true) || wavRel.equals(sample, ignoreCase = true)) return true
            return wavRel.substringAfterLast('/').equals(sample.substringAfterLast('/'), ignoreCase = true)
        }

        val projectEntry = files.firstOrNull { it.rel.equals("project.clb", true) }
            ?: files.firstOrNull { it.rel.equals("project.clto", true) }
            ?: files.filter {
                val base = it.rel.substringAfterLast('/').lowercase()
                base == "project.clb" || base == "project.clto" || base.endsWith(".clb") || base.endsWith(".clto")
            }.minByOrNull { it.rel.count { c -> c == '/' } }
        val projectBytes = projectEntry?.let { runCatching { readUriBytes(it.file.uri, maxBytes = 64L * 1024 * 1024) }.getOrNull() }

        val candidates = otoFiles.mapNotNull { oto ->
            val dir = dirOf(oto.rel)
            val raw = runCatching { readUriBytes(oto.file.uri, maxBytes = 32L * 1024 * 1024) }.getOrNull() ?: return@mapNotNull null
            val parsed = OtoParser.parseLines(OtoEncoding.decode(raw, OtoEncoding.AUTO).text)
            val localWavs = wavFiles.filter { underDir(it.rel, dir) }
            val matched = parsed.entries.count { line -> localWavs.any { matches(it.rel, dir, line.sample) } }
            FolderOtoCandidate(oto.rel, dir, raw, parsed.entries.size, matched, localWavs.size)
        }
        val valid = candidates
            .filter { it.parsedEntries > 0 && it.matchedCount > 0 }
            .sortedWith(compareBy({ it.dir.count { c -> c == '/' } }, { it.dir }))

        fun samplesIn(dir: String, exclude: List<String> = emptyList()): List<IncomingSample> =
            wavFiles.filter { wav ->
                underDir(wav.rel, dir) && exclude.none { nested -> nested != dir && underDir(wav.rel, nested) }
            }.map { wav ->
                val name = wav.rel.substringAfterLast('/')
                IncomingSample(name) { readUriBytes(wav.file.uri) }
            }

        fun commonDir(dirs: List<String>): String {
            if (dirs.isEmpty()) return ""
            val split = dirs.map { if (it.isEmpty()) emptyList() else it.split('/') }
            val common = mutableListOf<String>()
            for (i in 0 until split.minOf { it.size }) {
                val part = split.first()[i]
                if (split.all { it[i] == part }) common += part else break
            }
            return common.joinToString("/")
        }

        fun bankLabel(dir: String, common: String): String {
            val rel = when {
                dir.isEmpty() -> ""
                common.isEmpty() -> dir
                dir == common -> ""
                dir.startsWith("$common/") -> dir.removePrefix("$common/")
                else -> dir
            }
            return rel.trim('/').ifBlank { "主音阶" }
        }

        if (valid.size > 1) {
            val common = commonDir(valid.map { it.dir })
            val banks = valid.map { cand ->
                val nested = valid.filter { it !== cand && it.dir != cand.dir && underDir(it.dir, cand.dir) }.map { it.dir }
                FolderImportPayload(
                    folderName = bankLabel(cand.dir, common),
                    samples = samplesIn(cand.dir, nested),
                    otoBytes = cand.raw,
                )
            }
            return FolderImportPayload(
                folderName = tree.name ?: "音源文件夹",
                samples = banks.flatMap { it.samples },
                otoBytes = null,
                projectBytes = projectBytes,
                projectFileName = projectEntry?.rel?.substringAfterLast('/'),
                subBanks = banks,
            )
        }

        val chosen = valid.firstOrNull() ?: candidates.sortedWith(
            compareByDescending<FolderOtoCandidate> { it.parsedEntries > 0 }
                .thenByDescending { it.matchedCount }
                .thenByDescending { it.wavCount }
                .thenBy { it.dir.count { c -> c == '/' } },
        ).firstOrNull()
        val prefix = chosen?.dir ?: ""
        val samples = samplesIn(prefix).ifEmpty { samplesIn("") }.ifEmpty {
            // Also support a self-contained .clb/.clto archive placed inside a folder as the project payload.
            embeddedZipSamples(projectBytes)
        }
        return FolderImportPayload(
            folderName = tree.name ?: "音源文件夹",
            samples = samples,
            otoBytes = chosen?.raw,
            projectBytes = projectBytes,
            projectFileName = projectEntry?.rel?.substringAfterLast('/'),
        )
    }

    private fun embeddedZipSamples(bytes: ByteArray?): List<IncomingSample> {
        if (bytes == null || bytes.size < 4 || bytes[0] != 'P'.code.toByte() || bytes[1] != 'K'.code.toByte()) {
            return emptyList()
        }
        for (charsetName in listOf("UTF-8", "GBK", "Shift_JIS")) {
            val out = linkedMapOf<String, ByteArray>()
            val result = runCatching {
                ZipInputStream(ByteArrayInputStream(bytes), java.nio.charset.Charset.forName(charsetName)).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val clean = entry.name.replace('\\', '/').trimStart('/')
                        if (!clean.lowercase().endsWith(".wav")) continue
                        val buf = ByteArrayOutputStream()
                        val chunk = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val n = zip.read(chunk)
                            if (n < 0) break
                            total += n
                            if (total > 160L * 1024 * 1024) throw IllegalStateException("WAV 过大")
                            buf.write(chunk, 0, n)
                        }
                        val base = clean.substringAfterLast('/')
                        out.putIfAbsent(base, buf.toByteArray())
                    }
                }
            }
            if (result.isSuccess && out.isNotEmpty()) {
                return out.map { (name, data) -> IncomingSample(name) { data } }
            }
        }
        return emptyList()
    }

    private fun displayName(uri: Uri): String? {
        return runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    /** Streams a picked document into app cache instead of buffering a possibly huge ZIP in RAM. */
    private fun copyUriToTempFile(uri: Uri, prefix: String, suffix: String): File {
        val dir = File(app.cacheDir, "imports").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 6L * 60 * 60 * 1000
        dir.listFiles()?.forEach { f -> if (f.lastModified() < cutoff) runCatching { f.delete() } }
        val target = File(dir, "${prefix}_${System.currentTimeMillis()}_${(1000..9999).random()}$suffix")
        val input = app.contentResolver.openInputStream(uri) ?: throw IllegalStateException("无法打开文件流")
        input.use { src ->
            FileOutputStream(target).use { dst ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = src.read(buf)
                    if (n < 0) break
                    dst.write(buf, 0, n)
                }
            }
        }
        return target
    }

    private fun readUriBytes(uri: Uri, maxBytes: Long = 128L * 1024 * 1024): ByteArray {
        val input = app.contentResolver.openInputStream(uri) ?: throw IllegalStateException("无法打开文件流")
        input.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) throw IllegalStateException("单个文件过大（上限 ${maxBytes / 1024 / 1024} MB）")
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }

    override fun createImageBitmap(argb: IntArray, width: Int, height: Int): ImageBitmap? =
        runCatching { Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888).asImageBitmap() }.getOrNull()
}
