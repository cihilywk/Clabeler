import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.utau.otomobile.core.ProjectSource
import com.utau.otomobile.core.ProjectSummary
import com.utau.otomobile.core.TemplateLanguage
import com.utau.otomobile.core.TemplateStyle
import com.utau.otomobile.core.WavCodec
import com.utau.otomobile.data.AppSettings
import com.utau.otomobile.data.ClbImportPayload
import com.utau.otomobile.data.FileContentSource
import com.utau.otomobile.data.FolderImportPayload
import com.utau.otomobile.data.IncomingSample
import com.utau.otomobile.data.ProjectCollection
import com.utau.otomobile.data.TutorialRepository
import com.utau.otomobile.platform.AppEnvironment
import com.utau.otomobile.platform.AudioEngine
import com.utau.otomobile.platform.ImageLoader
import com.utau.otomobile.platform.PlatformIo
import com.utau.otomobile.ui.BackgroundCropDialog
import com.utau.otomobile.ui.BrandBackground
import com.utau.otomobile.ui.LocalBackgroundBitmap
import com.utau.otomobile.ui.backgroundTranslucentColors
import com.utau.otomobile.ui.CreateProjectDialogContent
import com.utau.otomobile.ui.EditorScreen
import com.utau.otomobile.ui.HistoryScreen
import com.utau.otomobile.ui.HomeScreen
import com.utau.otomobile.ui.ImportAnnotationMode
import com.utau.otomobile.ui.ModalOverlay
import com.utau.otomobile.ui.OtoOverwriteConfirmContent
import com.utau.otomobile.ui.otoTextStyles
import com.utau.otomobile.ui.PillNavScaffold
import com.utau.otomobile.ui.SettingsScreen
import com.utau.otomobile.ui.TutorialLibraryScreen
import com.utau.otomobile.ui.TutorialReaderScreen
import com.utau.otomobile.ui.accentBaseColors
import com.utau.otomobile.ui.softDarkColors
import com.utau.otomobile.ui.diluteColor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import java.util.concurrent.ConcurrentLinkedQueue
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.io.File

/**
 * Headless screenshot generator. Renders the shared Compose/Miuix screens offscreen using
 * Skiko software rendering — no emulator or display server required.
 */
private class PreviewAudio : AudioEngine {
    override fun play(samples: ShortArray, sampleRate: Int, startFrame: Int, endFrame: Int, loop: Boolean, onFinished: () -> Unit) {}
    override fun stop() {}
}

private class DesktopImageLoader(private val assetsDir: File) : ImageLoader {
    private val cache = mutableMapOf<String, ImageBitmap>()
    override suspend fun load(path: String): ImageBitmap? = withContext(Dispatchers.IO) {
        cache[path] ?: runCatching {
            val bytes = File(assetsDir, "tutorial/$path").readBytes()
            org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
        }.getOrNull()?.also { cache[path] = it }
    }
}

private class PreviewIo(assetsDir: File) : PlatformIo {
    override val content = FileContentSource(assetsDir)
    override val imageLoader: ImageLoader = DesktopImageLoader(assetsDir)
    override val audio: AudioEngine = PreviewAudio()

    override fun loadImage(path: String): ImageBitmap? = runCatching {
        org.jetbrains.skia.Image.makeFromEncoded(File(path).readBytes()).toComposeImageBitmap()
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
        val result = runCatching {
            val img = org.jetbrains.skia.Image.makeFromEncoded(File(sourcePath).readBytes())
            val w = img.width
            val h = img.height
            val x0 = (left.coerceIn(0f, 1f) * w).toInt().coerceIn(0, w - 1)
            val y0 = (top.coerceIn(0f, 1f) * h).toInt().coerceIn(0, h - 1)
            val x1 = (right.coerceIn(0f, 1f) * w).toInt().coerceIn(x0 + 1, w)
            val y1 = (bottom.coerceIn(0f, 1f) * h).toInt().coerceIn(y0 + 1, h)
            val tw = targetWidth.coerceAtLeast(1)
            val th = targetHeight.coerceAtLeast(1)
            val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(tw, th)
            surface.canvas.drawImageRect(
                img,
                org.jetbrains.skia.Rect.makeLTRB(x0.toFloat(), y0.toFloat(), x1.toFloat(), y1.toFloat()),
                org.jetbrains.skia.Rect.makeWH(tw.toFloat(), th.toFloat()),
            )
            val data = surface.makeImageSnapshot().encodeToData()
                ?: error("无法编码裁剪后的图片")
            outFile.parentFile?.mkdirs()
            outFile.writeBytes(data.bytes)
            outFile.absolutePath
        }
        result.onSuccess(onDone).onFailure { onError(it.message ?: "裁剪失败") }
    }

    override fun createImageBitmap(argb: IntArray, width: Int, height: Int): ImageBitmap? = runCatching {
        val rgba = ByteArray(width * height * 4)
        for (i in argb.indices) {
            val c = argb[i]
            val o = i * 4
            rgba[o] = (c ushr 16 and 0xFF).toByte()
            rgba[o + 1] = (c ushr 8 and 0xFF).toByte()
            rgba[o + 2] = (c and 0xFF).toByte()
            rgba[o + 3] = (c ushr 24 and 0xFF).toByte()
        }
        org.jetbrains.skia.Image.makeRaster(
            org.jetbrains.skia.ImageInfo(
                width,
                height,
                org.jetbrains.skia.ColorType.RGBA_8888,
                org.jetbrains.skia.ColorAlphaType.PREMUL,
            ),
            rgba,
            width * 4,
        ).toComposeImageBitmap()
    }.getOrNull()
}

private val sceneWidth = 1080
private val sceneHeight = 2400
private val sceneDensity = 2.75f

@OptIn(ExperimentalComposeUiApi::class)
private fun renderScene(
    outDir: File,
    name: String,
    settleMs: Long = 900,
    width: Int = sceneWidth,
    height: Int = sceneHeight,
    density: Float = sceneDensity,
    content: @Composable () -> Unit,
) {
    // Like Android's main dispatcher: work resumed from background threads is queued and
    // drained on the render loop thread so Compose state changes are visible before a frame.
    val pending = ConcurrentLinkedQueue<Runnable>()
    val sceneDispatcher = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            pending.add(block)
        }
    }
    fun pump() {
        while (true) pending.poll()?.run() ?: break
    }
    val scene = ImageComposeScene(
        width = width,
        height = height,
        density = Density(density),
        layoutDirection = LayoutDirection.Ltr,
        coroutineContext = sceneDispatcher,
    ) {
        content()
    }
    try {
        pump()
        var frame = scene.render(0L)
        val deadline = System.currentTimeMillis() + settleMs
        var t = 16_000_000L
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(90)
            pump()
            t += 50_000_000L
            frame = scene.render(t)
        }
        Thread.sleep(80)
        pump()
        frame = scene.render(t + 16_000_000L)
        val png = frame.encodeToData(EncodedImageFormat.PNG) ?: error("PNG encode failed for $name")
        val file = File(outDir, name)
        file.writeBytes(png.bytes)
        println("screenshot -> ${file.absolutePath} (${png.bytes.size / 1024} KB)")
    } finally {
        scene.close()
    }
}

@Composable
private fun LightTheme(fontFamily: FontFamily, keyColor: Color? = null, dilution: Float = 0f, content: @Composable () -> Unit) {
    val effectiveKey = keyColor?.let { diluteColor(it, dilution) }
    val controller = remember(keyColor, dilution) {
        if (effectiveKey != null) {
            ThemeController(
                colorSchemeMode = ColorSchemeMode.Light,
                lightColors = accentBaseColors(effectiveKey, dark = false),
                darkColors = softDarkColors(accentBaseColors(effectiveKey, dark = true)),
                keyColor = effectiveKey,
            )
        } else {
            ThemeController(colorSchemeMode = ColorSchemeMode.Light)
        }
    }
    val textStyles = remember(fontFamily) { otoTextStyles(fontFamily) }
    MiuixTheme(controller = controller, textStyles = textStyles) { content() }
}

@Composable
private fun CustomBackgroundTheme(
    fontFamily: FontFamily,
    image: ImageBitmap,
    content: @Composable () -> Unit,
) {
    val controller = remember { ThemeController(ColorSchemeMode.Light) }
    val textStyles = remember(fontFamily) { otoTextStyles(fontFamily) }
    MiuixTheme(controller = controller, textStyles = textStyles) {
        val base = MiuixTheme.colorScheme
        val display = remember(base) { backgroundTranslucentColors(base) }
        MiuixTheme(colors = display, textStyles = textStyles) {
            CompositionLocalProvider(LocalBackgroundBitmap provides image) { content() }
        }
    }
}

@Composable
private fun DarkTheme(fontFamily: FontFamily, content: @Composable () -> Unit) {
    val controller = remember { ThemeController(ColorSchemeMode.Dark) }
    val textStyles = remember(fontFamily) { otoTextStyles(fontFamily) }
    MiuixTheme(controller = controller, textStyles = textStyles) {
        val base = MiuixTheme.colorScheme
        val display = remember(base) { softDarkColors(base) }
        MiuixTheme(colors = display, textStyles = textStyles) { content() }
    }
}

fun main(args: Array<String>) = runBlocking {
    val root = File(System.getProperty("user.dir")).absoluteFile
    val outDir = File(args.firstOrNull() ?: "dist/screenshots").let { if (it.isAbsolute) it else File(root, it.path) }
    outDir.mkdirs()
    val assetsDir = listOf(
        File(root, "app/src/main/assets"),
        File(root, "../app/src/main/assets"),
        File("app/src/main/assets"),
    ).firstOrNull { it.exists() } ?: error("assets directory not found (cwd=$root)")

    val workDir = File(root, "screenshots/build/preview-data").also {
        it.deleteRecursively()
        it.mkdirs()
    }
    val harmonyFontFamily = runCatching {
        val fontDir = File(root, "app/src/main/res/font")
        FontFamily(
            Font(File(fontDir, "harmonyos_sans_sc_regular.ttf"), FontWeight.Normal),
            Font(File(fontDir, "harmonyos_sans_sc_medium.ttf"), FontWeight.Medium),
            Font(File(fontDir, "harmonyos_sans_sc_bold.ttf"), FontWeight.Bold),
        )
    }.getOrDefault(FontFamily.Default)
    val env = AppEnvironment(workDir, PreviewIo(assetsDir))
    val settings = AppSettings()
    val demo = env.store.createDemoProject(settings).project

    // A second project makes the History screen look like a real workspace.
    val synth = WavCodec.synthesizeDemoSamples()
    val oto = """
        a.wav=a,45.5,250.0,110.0,160.0,55.0
        ka.wav=ka,28.0,190.0,95.0,105.0,30.0
        sa.wav=sa,24.0,210.0,-820.0,150.0,-12.0
    """.trimIndent()
    env.store.importFolder(
        "星尘 CV · 手机录音",
        FolderImportPayload(
            folderName = "xingchen_cv",
            samples = synth.map { (n, b) -> IncomingSample(n) { b } },
            otoBytes = oto.toByteArray(Charsets.UTF_8),
        ),
        settings.copy(defaultEncoding = "UTF-8"),
    )
    val projects = env.store.listProjects()
    val library = env.tutorials
    val appLibrary = TutorialRepository.appTutorials()
    val readerArticle = library.article("lesson_01_five_lines") ?: library.allArticles.first()

    // 1. Home + pill navigation
    renderScene(outDir, "01_home.png") {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 0, onSelect = {}) {
                    HomeScreen(
                        projects = projects,
                        onImportFolder = {},
                        onPickZip = {},
                        onOpenClb = {},
                        onOpenDemo = {},
                        onOpenProject = {},
                        onOpenHistory = {},
                        brandIcon = launcherBrandPainter(),
                    )
                }
            }
        }
    }

    // 2. History projects as a bottom-nav tab (right of Home)
    renderScene(outDir, "02_history.png") {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 1, onSelect = {}) {
                    HistoryScreen(
                        projects = projects,
                        onBack = {},
                        onOpenProject = {},
                        onDeleteProject = {},
                        onImportFolder = {},
                        onPickZip = {},
                        onOpenClb = {},
                        embedded = true,
                    )
                }
            }
        }
    }

    // 3. Tutorial library
    renderScene(outDir, "03_tutorial_library.png") {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 2, onSelect = {}) {
                    TutorialLibraryScreen(library = library, appLibrary = appLibrary, onOpenArticle = {})
                }
            }
        }
    }

    // 4. Tutorial reader (with offline illustrations)
    renderScene(outDir, "04_tutorial_reader.png", settleMs = 1800) {
        LightTheme(harmonyFontFamily) {
            TutorialReaderScreen(
                library = library,
                article = readerArticle,
                imageLoader = env.io.imageLoader,
                textScale = 1.0f,
                onBack = {},
                onOpenArticle = {},
                onCycleTextScale = {},
                onOpenUrl = {},
            )
        }
    }

    // 5. Settings + pill navigation
    renderScene(outDir, "05_settings.png") {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 3, onSelect = {}) {
                    SettingsScreen(
                        settings = settings,
                        projectCount = projects.size,
                        onSettingsChange = {},
                        onOpenUrl = {},
                    )
                }
            }
        }
    }

    // 6. Editor with real decoded demo waveform
    renderScene(outDir, "06_editor.png", settleMs = 1800) {
        LightTheme(harmonyFontFamily) {
            EditorScreen(
                project = demo,
                settings = settings,
                env = env,
                initialEntryIndex = 2,
                onProjectChange = {},
                onClose = {},
                notify = {},
            )
        }
    }

    // 7. Editor in dark mode (black waveform + grayscale spectrum panel)
    renderScene(outDir, "07_editor_dark.png", settleMs = 1800) {
        DarkTheme(harmonyFontFamily) {
            EditorScreen(
                project = demo,
                settings = settings.copy(themeMode = 2),
                env = env,
                initialEntryIndex = 2,
                onProjectChange = {},
                onClose = {},
                notify = {},
            )
        }
    }

    // 8. Settings in dark mode (spectrum colour card removed)
    renderScene(outDir, "08_settings_dark.png") {
        DarkTheme(harmonyFontFamily) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 3, onSelect = {}) {
                    SettingsScreen(
                        settings = settings.copy(themeMode = 2),
                        projectCount = projects.size,
                        onSettingsChange = {},
                        onOpenUrl = {},
                    )
                }
            }
        }
    }

    // 11. Import dialog with the 12-template picker (中文 / 日本語 / 其他 × CV / CVV / CVVC / VCV)
    renderScene(outDir, "11_import_template.png") {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                Box(Modifier.fillMaxSize()) {
                    ModalOverlay(onDismiss = {}) {
                        CreateProjectDialogContent(
                            sourceLabel = "ZIP 压缩包",
                            folderName = "xingchen_cv",
                            wavCount = 42,
                            hasOtoIni = true,
                            nameDraft = "xingchen_cv_oto",
                            onNameChange = {},
                            importMode = ImportAnnotationMode.TEMPLATE,
                            onImportModeChange = {},
                            templateLanguage = TemplateLanguage.OTHER,
                            templateStyle = TemplateStyle.CVVC,
                            onTemplateLanguageChange = {},
                            onTemplateStyleChange = {},
                            busy = false,
                            onConfirm = {},
                            onCancel = {},
                        )
                    }
                }
            }
        }
    }

    // 12. Final confirmation before template mode overwrites the bundled oto.ini
    renderScene(outDir, "12_oto_overwrite_confirm.png") {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                Box(Modifier.fillMaxSize()) {
                    ModalOverlay(onDismiss = {}) {
                        OtoOverwriteConfirmContent(
                            templateName = "中文 CVVC",
                            busy = false,
                            onContinue = {},
                            onBack = {},
                        )
                    }
                }
            }
        }
    }

    // 13. Entry menu with icons for all six row actions
    renderScene(outDir, "13_entry_menu_icons.png", settleMs = 1800) {
        LightTheme(harmonyFontFamily) {
            EditorScreen(
                project = demo,
                settings = settings,
                env = env,
                initialEntryIndex = 2,
                initialShowEntryMenu = true,
                onProjectChange = {},
                onClose = {},
                notify = {},
            )
        }
    }

    // 14. Oto mode selected + multi-pitch split hint in import dialog
    renderScene(outDir, "14_import_oto_multipitch.png") {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                Box(Modifier.fillMaxSize()) {
                    ModalOverlay(onDismiss = {}) {
                        CreateProjectDialogContent(
                            sourceLabel = "ZIP 压缩包",
                            folderName = "中文CVVC_多音阶",
                            wavCount = 186,
                            hasOtoIni = true,
                            nameDraft = "中文CVVC_多音阶_oto",
                            onNameChange = {},
                            importMode = ImportAnnotationMode.OTO,
                            onImportModeChange = {},
                            templateLanguage = TemplateLanguage.ZH,
                            templateStyle = TemplateStyle.CVVC,
                            onTemplateLanguageChange = {},
                            onTemplateStyleChange = {},
                            busy = false,
                            onConfirm = {},
                            onCancel = {},
                            bankCount = 2,
                        )
                    }
                }
            }
        }
    }

    // 15. History stacked multi-pitch sub-projects
    val stackNow = System.currentTimeMillis()
    val multiPitch = listOf(
        ProjectSummary("multi-a3", "中文CVVC_多音阶 · A3", stackNow, stackNow - 40_000, 46, 186, 74, ProjectSource.FOLDER, "中文CVVC_多音阶/A3"),
        ProjectSummary("multi-d4", "中文CVVC_多音阶 · D4", stackNow - 1000, stackNow - 40_000, 46, 184, 62, ProjectSource.FOLDER, "中文CVVC_多音阶/D4"),
        ProjectSummary("multi-e4", "中文CVVC_多音阶 · E4", stackNow - 2000, stackNow - 40_000, 44, 180, 45, ProjectSource.FOLDER, "中文CVVC_多音阶/E4"),
    ) + projects.take(1)
    val demoCollections = listOf(
        ProjectCollection(
            id = "folder-cvvc",
            name = "CVVC 多音阶归档",
            projectIds = listOf("multi-e4"),
            isFolder = true,
            createdAt = stackNow,
        ),
        ProjectCollection(
            id = "set-a3",
            name = "A3 标注集",
            projectIds = listOf("multi-a3", "multi-d4"),
            isFolder = false,
            createdAt = stackNow,
        ),
    )
    renderScene(outDir, "15_history_stacked.png") {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 1, onSelect = {}) {
                    HistoryScreen(
                        projects = multiPitch,
                        onBack = {},
                        onOpenProject = {},
                        onDeleteProject = {},
                        onImportFolder = {},
                        onPickZip = {},
                        onOpenClb = {},
                        embedded = true,
                        collections = demoCollections,
                        onMergeProjects = { _, _ -> },
                        onMoveToFolder = { _, _ -> },
                        onCreateFolder = {},
                    )
                }
            }
        }
    }

    // 16. Settings with a custom theme key color
    renderScene(outDir, "16_settings_custom_theme.png") {
        LightTheme(harmonyFontFamily, keyColor = Color(0xFF8B5CF6.toInt()), dilution = 0.35f) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 3, onSelect = {}) {
                    SettingsScreen(
                        settings = AppSettings(accentColor = 0xFF8B5CF6.toInt(), accentDilution = 0.35f),
                        projectCount = 3,
                        onSettingsChange = {},
                        onOpenUrl = {},
                    )
                }
            }
        }
    }

    // 17. Landscape responsive editor with annotation parent lock
    renderScene(outDir, "17_editor_landscape.png", settleMs = 1800, width = 2400, height = 1080) {
        LightTheme(harmonyFontFamily) {
            EditorScreen(
                project = demo,
                settings = settings,
                env = env,
                initialEntryIndex = 2,
                onProjectChange = {},
                onClose = {},
                notify = {},
            )
        }
    }

    // 18. Built-in app tutorial reader with annotated red-circle screenshots
    val appReaderArticle = appLibrary.article("app_editor_lock") ?: appLibrary.allArticles.first()
    renderScene(outDir, "18_tutorial_app_reader.png", settleMs = 1800) {
        LightTheme(harmonyFontFamily) {
            TutorialReaderScreen(
                library = appLibrary,
                article = appReaderArticle,
                imageLoader = env.io.imageLoader,
                textScale = 1.0f,
                onBack = {},
                onOpenArticle = {},
                onCycleTextScale = {},
                onOpenUrl = {},
            )
        }
    }

    // 19. Tablet-landscape home: bottom nav is left aligned instead of centered
    renderScene(outDir, "19_tablet_home_leftnav.png", width = 2560, height = 1600) {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 0, onSelect = {}) {
                    HomeScreen(
                        projects = projects,
                        onImportFolder = {},
                        onPickZip = {},
                        onOpenClb = {},
                        onOpenDemo = {},
                        onOpenProject = {},
                        onOpenHistory = {},
                        brandIcon = launcherBrandPainter(),
                    )
                }
            }
        }
    }

    // 20. Tablet-landscape editor: annotation card on top, toolbar + params below, persistent directory on right, text lock button
    renderScene(outDir, "20_tablet_editor_landscape.png", settleMs = 1800, width = 2560, height = 1600) {
        LightTheme(harmonyFontFamily) {
            EditorScreen(
                project = demo,
                settings = settings,
                env = env,
                initialEntryIndex = 2,
                onProjectChange = {},
                onClose = {},
                notify = {},
            )
        }
    }

    // 21. Tablet-landscape tutorial reader: dedicated landscape template, left-aligned title, side summary column
    renderScene(outDir, "21_tablet_tutorial_landscape.png", settleMs = 1800, width = 2560, height = 1600) {
        LightTheme(harmonyFontFamily) {
            TutorialReaderScreen(
                library = library,
                article = readerArticle,
                imageLoader = env.io.imageLoader,
                textScale = 1.0f,
                onBack = {},
                onOpenArticle = {},
                onCycleTextScale = {},
                onOpenUrl = {},
            )
        }
    }

    // 22. Tablet portrait (large screen): editor automatically uses the landscape template
    renderScene(outDir, "22_tablet_editor_auto_landscape.png", settleMs = 1800, width = 1600, height = 2560, density = 2.0f) {
        LightTheme(harmonyFontFamily) {
            EditorScreen(
                project = demo,
                settings = settings,
                env = env,
                initialEntryIndex = 2,
                onProjectChange = {},
                onClose = {},
                notify = {},
            )
        }
    }

    // 23. Phone portrait editor after full-width stretch (matches phone aspect ratio)
    renderScene(outDir, "23_phone_editor_stretched.png", settleMs = 1800, width = 1080, height = 2400) {
        LightTheme(harmonyFontFamily) {
            EditorScreen(
                project = demo,
                settings = settings,
                env = env,
                initialEntryIndex = 2,
                onProjectChange = {},
                onClose = {},
                notify = {},
            )
        }
    }

    // 24. Phone portrait home with the new simplified content
    renderScene(outDir, "24_phone_home_simplified.png", width = 1080, height = 2400) {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 0, onSelect = {}) {
                    HomeScreen(
                        projects = projects,
                        onImportFolder = {},
                        onPickZip = {},
                        onOpenClb = {},
                        onOpenDemo = {},
                        onOpenProject = {},
                        onOpenHistory = {},
                        brandIcon = launcherBrandPainter(),
                    )
                }
            }
        }
    }

    val demoBackgroundFile = File(assetsDir, "tutorial/images/course/five_lines.png")
    val demoBackground = env.io.loadImage(demoBackgroundFile.absolutePath)!!

    // 25. Settings with custom background applied: cards and panels become translucent
    renderScene(outDir, "25_settings_custom_background.png", settleMs = 1500) {
        CustomBackgroundTheme(harmonyFontFamily, demoBackground) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 3, onSelect = {}) {
                    SettingsScreen(
                        settings = settings.copy(backgroundImage = demoBackgroundFile.absolutePath),
                        projectCount = projects.size,
                        onSettingsChange = {},
                        onOpenUrl = {},
                        onPickBackground = {},
                        onClearBackground = {},
                    )
                }
            }
        }
    }

    // 26. Screen-ratio crop dialog shown right after importing a background image (phone portrait)
    renderScene(outDir, "26_background_crop.png", settleMs = 1500) {
        LightTheme(harmonyFontFamily) {
            Box(Modifier.fillMaxSize()) {
                BrandBackground {}
                BackgroundCropDialog(
                    image = demoBackground,
                    targetWidth = 1080,
                    targetHeight = 2400,
                    busy = false,
                    onCancel = {},
                    onApply = {},
                )
            }
        }
    }

    // 27. Tablet landscape wallpaper crop: the crop window follows the landscape window ratio
    renderScene(outDir, "27_tablet_background_crop.png", settleMs = 1500, width = 2560, height = 1600, density = 2f) {
        LightTheme(harmonyFontFamily) {
            Box(Modifier.fillMaxSize()) {
                BrandBackground {}
                BackgroundCropDialog(
                    image = demoBackground,
                    targetWidth = 2560,
                    targetHeight = 1600,
                    busy = false,
                    onCancel = {},
                    onApply = {},
                )
            }
        }
    }


    // 28. History with custom background (checks translucent page background vs bottom nav)
    renderScene(outDir, "28_history_custom_background.png", settleMs = 1500) {
        CustomBackgroundTheme(harmonyFontFamily, demoBackground) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 1, onSelect = {}) {
                    HistoryScreen(
                        projects = projects,
                        onBack = {},
                        onOpenProject = {},
                        onDeleteProject = {},
                        onImportFolder = {},
                        onPickZip = {},
                        onOpenClb = {},
                        embedded = true,
                    )
                }
            }
        }
    }

    // 29. Tutorial library with custom background
    renderScene(outDir, "29_tutorial_custom_background.png", settleMs = 1500) {
        CustomBackgroundTheme(harmonyFontFamily, demoBackground) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 2, onSelect = {}) {
                    TutorialLibraryScreen(library = library, appLibrary = appLibrary, onOpenArticle = {})
                }
            }
        }
    }

    // 30. Tablet settings: left category list, right active settings card
    renderScene(outDir, "30_tablet_settings.png", width = 2560, height = 1600, density = 2f) {
        LightTheme(harmonyFontFamily) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 3, onSelect = {}) {
                    SettingsScreen(
                        settings = settings,
                        projectCount = projects.size,
                        onSettingsChange = {},
                        onOpenUrl = {},
                    )
                }
            }
        }
    }

    // 31. Tablet settings with custom background + readability veil
    renderScene(outDir, "31_tablet_settings_custom_background.png", settleMs = 1500, width = 2560, height = 1600, density = 2f) {
        CustomBackgroundTheme(harmonyFontFamily, demoBackground) {
            BrandBackground {
                PillNavScaffold(selectedIndex = 3, onSelect = {}) {
                    SettingsScreen(
                        settings = settings.copy(backgroundImage = demoBackgroundFile.absolutePath),
                        projectCount = projects.size,
                        onSettingsChange = {},
                        onOpenUrl = {},
                        onPickBackground = {},
                        onClearBackground = {},
                    )
                }
            }
        }
    }

    println("Screenshots complete: ${outDir.absolutePath}")
}


@Composable
private fun launcherBrandPainter(): Painter {
    val bitmap = remember {
        val file = java.io.File("app/src/main/res/mipmap-xxxhdpi/ic_launcher.png")
        org.jetbrains.skia.Image.makeFromEncoded(file.readBytes()).toComposeImageBitmap()
    }
    return remember(bitmap) { BitmapPainter(bitmap) }
}
