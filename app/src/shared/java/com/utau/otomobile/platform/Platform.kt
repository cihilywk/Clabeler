package com.utau.otomobile.platform

import androidx.compose.ui.graphics.ImageBitmap
import com.utau.otomobile.data.ClbImportPayload
import com.utau.otomobile.data.ContentSource
import com.utau.otomobile.data.FolderImportPayload
import com.utau.otomobile.data.IncomingSample
import com.utau.otomobile.data.ProjectStore
import com.utau.otomobile.data.SettingsStore
import com.utau.otomobile.data.TutorialLibrary
import com.utau.otomobile.data.TutorialRepository
import com.utau.otomobile.data.ZipImportPayload
import java.io.File

/**
 * Plays a PCM slice. Implementations must be safe to call from the main thread and invoke
 * [onFinished] on the main thread when a non-looping segment ends or is stopped.
 */
interface AudioEngine {
    /**
     * Preloads a PCM slice so the next matching [play] call can start output immediately
     * (pressing play should not need to allocate a track or copy PCM on the press path).
     */
    fun prepare(
        samples: ShortArray,
        sampleRate: Int,
        startFrame: Int,
        endFrame: Int,
        loop: Boolean,
    ) {}
    fun play(
        samples: ShortArray,
        sampleRate: Int,
        startFrame: Int,
        endFrame: Int,
        loop: Boolean,
        onFinished: () -> Unit,
    )
    fun stop()
}

fun interface ImageLoader {
    suspend fun load(path: String): ImageBitmap?
}

interface PlatformIo {
    val content: ContentSource
    val imageLoader: ImageLoader
    val audio: AudioEngine

    fun pickFolder(onLoaded: (FolderImportPayload?) -> Unit, onError: (String) -> Unit) {}
    fun pickWavFiles(onLoaded: (List<IncomingSample>) -> Unit, onError: (String) -> Unit) {}
    fun pickClbFile(onLoaded: (ClbImportPayload) -> Unit, onError: (String) -> Unit) {}
    fun pickZipFile(onLoaded: (ZipImportPayload) -> Unit, onError: (String) -> Unit) {}
    /** Picks a background image and copies it to app cache; returns the temporary local path. */
    fun pickBackgroundImage(onLoaded: (String) -> Unit, onError: (String) -> Unit) {}
    /** Decodes a local image for preview and custom background rendering. */
    fun loadImage(path: String): ImageBitmap? = null
    /** Crops the normalized region from [sourcePath] and scales it to [targetWidth] × [targetHeight], saving a PNG to [outFile]. */
    fun cropBackgroundImage(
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
        onError("当前环境不支持裁剪背景图")
    }

    fun shareFile(file: File, mimeType: String, title: String) {}
    fun openUrl(url: String) {}
    fun onThemeModeChanged(themeMode: Int) {}
    fun setPortraitLocked(locked: Boolean) {}
    /** Builds an opaque ARGB image (e.g. the STFT spectrogram) without per-pixel Canvas calls. */
    fun createImageBitmap(argb: IntArray, width: Int, height: Int): ImageBitmap? = null
}

class AppEnvironment(val baseDir: File, val io: PlatformIo) {
    val store = ProjectStore(baseDir)
    val settingsStore = SettingsStore(File(baseDir, "settings.json"))
    val tutorials: TutorialLibrary by lazy { TutorialRepository.load(io.content) }
}

/** Lets the Android host forward system Back presses to the shared navigation stack. */
class BackController {
    var onBack: (() -> Boolean)? = null
}

/** Shared preview clock/time helpers. */
object TimeFormat {
    fun relative(now: Long, then: Long): String {
        val diff = (now - then).coerceAtLeast(0) / 1000
        return when {
            diff < 60 -> "刚刚"
            diff < 3600 -> "${diff / 60} 分钟前"
            diff < 86400 -> "${diff / 3600} 小时前"
            diff < 86400 * 7 -> "${diff / 86400} 天前"
            else -> {
                val days = diff / 86400
                "${days / 30} 个月前".let { if (days < 30) "${days / 7} 周前" else it }
            }
        }
    }
}