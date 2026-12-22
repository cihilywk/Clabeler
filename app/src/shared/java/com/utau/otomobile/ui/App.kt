package com.utau.otomobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utau.otomobile.core.OtoProject
import com.utau.otomobile.core.OtoTemplates
import com.utau.otomobile.core.TemplateLanguage
import com.utau.otomobile.core.TemplateStyle
import com.utau.otomobile.core.ProjectSummary
import com.utau.otomobile.data.AppSettings
import com.utau.otomobile.data.FolderImportPayload
import com.utau.otomobile.data.ProjectCollection
import com.utau.otomobile.data.TutorialArticle
import com.utau.otomobile.data.TutorialLibrary
import com.utau.otomobile.data.TutorialRepository
import com.utau.otomobile.data.ZipImportPayload
import com.utau.otomobile.platform.AppEnvironment
import com.utau.otomobile.platform.BackController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.io.File

private sealed interface PendingImport {
    val suggestion: String
    val sourceLabel: String
    val inspected: FolderImportPayload
    data class Folder(override val inspected: FolderImportPayload, override val suggestion: String) : PendingImport {
        override val sourceLabel: String get() = "文件夹"
    }
    data class Zip(val raw: ZipImportPayload, override val inspected: FolderImportPayload, override val suggestion: String) : PendingImport {
        override val sourceLabel: String get() = "ZIP 压缩包"
    }
}

private val readerScales = listOf(0.9f, 1.0f, 1.15f, 1.3f)

/** Pure accent palette: the chosen colour is used as-is (never darkened); dilution is applied by the caller. */
fun accentBaseColors(accent: Color, dark: Boolean): Colors {
    val onAccent = if (accent.luminance() > 0.56f) Color(0xFF1B1C20) else Color.White
    val container = lerp(accent, if (dark) Color(0xFF2B2D33) else Color.White, 0.80f)
    val onContainer = if (dark) lerp(accent, Color.White, 0.78f) else lerp(accent, Color.Black, 0.58f)
    val disabled = accent.copy(alpha = 0.38f)
    val onDisabled = onAccent.copy(alpha = 0.65f)
    return if (dark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryVariant = accent,
            onPrimaryVariant = onAccent,
            disabledPrimary = disabled,
            disabledOnPrimary = onDisabled,
            disabledPrimaryButton = disabled,
            disabledOnPrimaryButton = onDisabled,
            disabledPrimarySlider = disabled,
            primaryContainer = container,
            onPrimaryContainer = onContainer,
            secondary = accent,
            onSecondary = onAccent,
            secondaryVariant = accent,
            onSecondaryVariant = onAccent,
            disabledSecondary = disabled,
            disabledOnSecondary = onDisabled,
            disabledSecondaryVariant = disabled,
            disabledOnSecondaryVariant = onDisabled,
            secondaryContainer = container,
            onSecondaryContainer = onContainer,
            secondaryContainerVariant = lerp(accent, Color(0xFF2B2D33), 0.62f),
            onSecondaryContainerVariant = onContainer,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryVariant = accent,
            onPrimaryVariant = onAccent,
            disabledPrimary = disabled,
            disabledOnPrimary = onDisabled,
            disabledPrimaryButton = disabled,
            disabledOnPrimaryButton = onDisabled,
            disabledPrimarySlider = disabled,
            primaryContainer = container,
            onPrimaryContainer = onContainer,
            secondary = accent,
            onSecondary = onAccent,
            secondaryVariant = accent,
            onSecondaryVariant = onAccent,
            disabledSecondary = disabled,
            disabledOnSecondary = onDisabled,
            disabledSecondaryVariant = disabled,
            disabledOnSecondaryVariant = onDisabled,
            secondaryContainer = container,
            onSecondaryContainer = onContainer,
            secondaryContainerVariant = lerp(accent, Color.White, 0.62f),
            onSecondaryContainerVariant = onContainer,
        )
    }
}

/** Soft charcoal dark palette: no pure-black page and no pure-white text, with lower-brightness cards. */
fun softDarkColors(base: Colors): Colors = darkColorScheme(
    primary = lerp(base.primary, Color.Black, 0.14f),
    onPrimary = if (lerp(base.primary, Color.Black, 0.14f).luminance() > 0.56f) Color(0xFF1B1C20) else Color.White,
    primaryVariant = lerp(base.primary, Color.Black, 0.14f),
    onPrimaryVariant = if (lerp(base.primary, Color.Black, 0.14f).luminance() > 0.56f) Color(0xFF1B1C20) else Color.White,
    error = base.error,
    onError = base.onError,
    errorContainer = base.errorContainer,
    onErrorContainer = base.onErrorContainer,
    disabledPrimary = base.disabledPrimary,
    disabledOnPrimary = base.disabledOnPrimary,
    disabledPrimaryButton = base.disabledPrimaryButton,
    disabledOnPrimaryButton = base.disabledOnPrimaryButton,
    disabledPrimarySlider = base.disabledPrimarySlider,
    primaryContainer = base.primaryContainer,
    onPrimaryContainer = base.onPrimaryContainer,
    secondary = lerp(base.secondary, Color.Black, 0.14f),
    onSecondary = if (lerp(base.secondary, Color.Black, 0.14f).luminance() > 0.56f) Color(0xFF1B1C20) else Color.White,
    secondaryVariant = lerp(base.secondaryVariant, Color.Black, 0.14f),
    onSecondaryVariant = if (lerp(base.secondaryVariant, Color.Black, 0.14f).luminance() > 0.56f) Color(0xFF1B1C20) else Color.White,
    disabledSecondary = base.disabledSecondary,
    disabledOnSecondary = base.disabledOnSecondary,
    disabledSecondaryVariant = base.disabledSecondaryVariant,
    disabledOnSecondaryVariant = base.disabledOnSecondaryVariant,
    secondaryContainer = base.secondaryContainer,
    onSecondaryContainer = base.onSecondaryContainer,
    secondaryContainerVariant = base.secondaryContainerVariant,
    onSecondaryContainerVariant = base.onSecondaryContainerVariant,
    tertiaryContainer = base.tertiaryContainer,
    onTertiaryContainer = base.onTertiaryContainer,
    tertiaryContainerVariant = base.tertiaryContainerVariant,
    background = Color(0xFF262626),
    onBackground = Color(0xFFC9C9C9),
    onBackgroundVariant = Color(0xFFB0B0B0),
    surface = Color(0xFF262626),
    onSurface = Color(0xFFD0D0D0),
    surfaceVariant = Color(0xFF343434),
    onSurfaceSecondary = Color(0xFFAEAEAE),
    onSurfaceVariantSummary = Color(0xFF9B9B9B),
    onSurfaceVariantActions = Color(0xFFA6A6A6),
    disabledOnSurface = Color(0xFF6C6C6C),
    surfaceContainer = Color(0xFF2D2D2D),
    onSurfaceContainer = Color(0xFFCACACA),
    onSurfaceContainerVariant = Color(0xFFA6A6A6),
    surfaceContainerHigh = Color(0xFF343434),
    onSurfaceContainerHigh = Color(0xFFCACACA),
    surfaceContainerHighest = Color(0xFF3D3D3D),
    onSurfaceContainerHighest = Color(0xFFCACACA),
    outline = Color(0xFF4C4C4C),
    dividerLine = Color(0xFF3B3B3B),
    windowDimming = base.windowDimming,
    sliderKeyPoint = base.sliderKeyPoint,
    sliderKeyPointForeground = base.sliderKeyPointForeground,
    sliderBackground = base.sliderBackground,
)

/** Makes page and card surfaces semi-transparent so a custom background stays visible. */
fun backgroundTranslucentColors(colors: Colors): Colors = colors.copy(
    // Page-level surfaces stay clear in wallpaper mode; only cards/panels carry a translucent fill.
    // This avoids a white translucent page layer stacking on top of the wallpaper and fighting the nav bar.
    background = colors.background.copy(alpha = 0f),
    surface = colors.surface.copy(alpha = 0.05f),
    surfaceContainer = colors.surfaceContainer.copy(alpha = 0.88f),
    surfaceContainerHigh = colors.surfaceContainerHigh.copy(alpha = 0.80f),
    surfaceContainerHighest = colors.surfaceContainerHighest.copy(alpha = 0.72f),
)

@Composable
fun UtauOtoApp(
    env: AppEnvironment,
    backController: BackController = remember { BackController() },
    fontFamily: FontFamily = FontFamily.Default,
    brandIcon: Painter? = null,
) {
    var settings by remember { mutableStateOf(env.settingsStore.load()) }
    var backgroundCropPath by remember { mutableStateOf<String?>(null) }
    var backgroundCropBusy by remember { mutableStateOf(false) }
    val backgroundBitmap = remember(settings.backgroundImage) {
        if (settings.backgroundImage.isBlank()) null
        else runCatching { env.io.loadImage(settings.backgroundImage) }.getOrNull()
    }
    val effectiveAccent = settings.accentColor.takeIf { it != 0 }?.let {
        diluteColor(Color(it), settings.accentDilution)
    }
    val themeController = remember(settings.themeMode, settings.accentColor, settings.accentDilution) {
        val custom = settings.accentColor != 0
        if (custom) {
            val accent = effectiveAccent ?: Color(0xFF2F6BFF)
            // Use the chosen colour directly as the actionable colour; no Monet darkening,
            // while light/dark mode still switches between the two palettes.
            ThemeController(
                colorSchemeMode = when (settings.themeMode) {
                    1 -> ColorSchemeMode.Light
                    2 -> ColorSchemeMode.Dark
                    else -> ColorSchemeMode.System
                },
                lightColors = accentBaseColors(accent, dark = false),
                darkColors = accentBaseColors(accent, dark = true),
                keyColor = accent,
            )
        } else {
            ThemeController(
                colorSchemeMode = when (settings.themeMode) {
                    1 -> ColorSchemeMode.Light
                    2 -> ColorSchemeMode.Dark
                    else -> ColorSchemeMode.System
                },
            )
        }
    }
    val library = remember(env) {
        runCatching { env.tutorials }.getOrElse {
            TutorialLibrary("UTAU 新手课", "https://www.bilibili.com/video/BV1pjCZzfEZF", "鹿群青_滚木版", "", emptyList())
        }
    }
    val appLibrary = remember { TutorialRepository.appTutorials() }

    val textStyles = remember(fontFamily) { otoTextStyles(fontFamily) }
    MiuixTheme(controller = themeController, textStyles = textStyles) {
        val scope = rememberCoroutineScope()
        var projects by remember { mutableStateOf<List<ProjectSummary>>(emptyList()) }
        var tab by remember { mutableIntStateOf(0) }
        var historyOpen by remember { mutableStateOf(false) }
        var openProject by remember { mutableStateOf<OtoProject?>(null) }
        var readerArticle by remember { mutableStateOf<TutorialArticle?>(null) }
        var pendingImport by remember { mutableStateOf<PendingImport?>(null) }
        var showImportSourceDialog by remember { mutableStateOf(false) }
        var askClb by remember { mutableStateOf(false) }
        var nameDraft by remember { mutableStateOf("") }
        var templateLanguage by remember { mutableStateOf(TemplateLanguage.JA) }
        var templateStyle by remember { mutableStateOf(TemplateStyle.CV) }
        var importMode by remember { mutableStateOf(ImportAnnotationMode.OTO) }
        var showOverwriteConfirm by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var busyLabel by remember { mutableStateOf("正在读取音源并生成工程…") }
        var toast by remember { mutableStateOf<String?>(null) }
        var toastToken by remember { mutableIntStateOf(0) }
        var saveJob by remember { mutableStateOf<Job?>(null) }
        var collections by remember { mutableStateOf<List<ProjectCollection>>(emptyList()) }

        fun refreshProjects() {
            scope.launch {
                val pair = withContext(Dispatchers.IO) { env.store.listProjects() to env.store.loadCollections() }
                projects = pair.first
                collections = pair.second
            }
        }

        fun showToast(message: String) {
            toast = message
            toastToken++
            val token = toastToken
            scope.launch {
                delay(3400L)
                if (toastToken == token) toast = null
            }
        }

        fun saveCollections(next: List<ProjectCollection>) {
            val cleaned = next.filter { it.isFolder || it.projectIds.isNotEmpty() }
            collections = cleaned
            scope.launch(Dispatchers.IO) { env.store.saveCollections(cleaned) }
        }

        fun createFolder(name: String) {
            val clean = name.trim().take(32)
            if (clean.isBlank()) return
            val now = System.currentTimeMillis()
            saveCollections(
                collections + ProjectCollection(
                    id = "folder_" + now.toString(36),
                    name = clean,
                    projectIds = emptyList(),
                    isFolder = true,
                    createdAt = now,
                ),
            )
            showToast("已新建文件夹「$clean」")
        }

        fun mergeProjectsInto(sourceIds: List<String>, targetId: String) {
            val sources = sourceIds.filter { it != targetId }.distinct()
            if (sources.isEmpty()) return
            val sourceSet = sources.toSet()
            val targetSet = collections.firstOrNull { !it.isFolder && targetId in it.projectIds }
            val targetName = projects.firstOrNull { it.id == targetId }?.name ?: "工程"
            val next = collections.map { c ->
                if (targetSet != null && c.id == targetSet.id) c
                else c.copy(
                    projectIds = c.projectIds.filterNot {
                        it in sourceSet || (targetSet == null && it == targetId)
                    },
                )
            }.toMutableList()
            if (targetSet != null) {
                val idx = next.indexOfFirst { it.id == targetSet.id }
                if (idx >= 0) next[idx] = next[idx].copy(projectIds = (next[idx].projectIds + sources).distinct())
            } else {
                val now = System.currentTimeMillis()
                next.add(
                    ProjectCollection(
                        id = "set_" + now.toString(36),
                        name = "$targetName 标注集",
                        projectIds = (listOf(targetId) + sources).distinct(),
                        isFolder = false,
                        createdAt = now,
                    ),
                )
            }
            saveCollections(next)
            showToast("已合并为标注集")
        }

        fun mergeProjects(sourceId: String, targetId: String) {
            mergeProjectsInto(listOf(sourceId), targetId)
        }

        fun moveProjectsToFolder(projectIds: List<String>, folderId: String) {
            val folder = collections.firstOrNull { it.id == folderId && it.isFolder } ?: return
            val moving = projectIds.distinct()
            if (moving.isEmpty()) return
            val movingSet = moving.toSet()
            val next = collections.map { c ->
                when {
                    c.id == folderId -> c.copy(projectIds = (c.projectIds + moving).distinct())
                    c.projectIds.any { it in movingSet } -> c.copy(projectIds = c.projectIds.filterNot { it in movingSet })
                    else -> c
                }
            }
            saveCollections(next)
            showToast("已移入文件夹「${folder.name}」")
        }

        fun moveToFolder(projectId: String, folderId: String) {
            moveProjectsToFolder(listOf(projectId), folderId)
        }

        fun removeProjectsFromCollections(projectIds: List<String>) {
            val ids = projectIds.toSet()
            if (ids.isEmpty()) return
            val changed = collections.any { c -> c.projectIds.any { it in ids } }
            if (!changed) return
            val next = collections.map { c -> c.copy(projectIds = c.projectIds.filterNot { it in ids }) }
            saveCollections(next)
            showToast("已移出文件夹")
        }

        fun removeProjectsFromSet(setId: String, projectIds: List<String>) {
            val ids = projectIds.toSet()
            if (ids.isEmpty()) return
            val changed = collections.any { c -> c.id == setId && !c.isFolder && c.projectIds.any { it in ids } }
            if (!changed) return
            val next = collections.map { c ->
                if (c.id == setId && !c.isFolder) c.copy(projectIds = c.projectIds.filterNot { it in ids }) else c
            }
            saveCollections(next)
            showToast("已移出标注集")
        }

        fun deleteProjectEverywhere(id: String) {
            scope.launch {
                val cols = withContext(Dispatchers.IO) {
                    env.store.deleteProject(id)
                    env.store.loadCollections().map { c ->
                        c.copy(projectIds = c.projectIds.filterNot { it == id })
                    }.also { env.store.saveCollections(it) }
                }
                val list = withContext(Dispatchers.IO) { env.store.listProjects() }
                projects = list
                collections = cols
                showToast("已删除工程")
            }
        }

        fun updateSettings(newSettings: AppSettings) {
            settings = newSettings
            scope.launch(Dispatchers.IO) { env.settingsStore.save(newSettings) }
        }

        fun updateOpenProject(updated: OtoProject) {
            openProject = updated
            saveJob?.cancel()
            saveJob = scope.launch {
                delay(220L)
                val list = withContext(Dispatchers.IO) {
                    env.store.saveProject(updated)
                    env.store.listProjects()
                }
                projects = list
            }
        }

        fun closeEditor() {
            val p = openProject
            openProject = null
            saveJob?.cancel()
            if (p != null) {
                scope.launch {
                    val list = withContext(Dispatchers.IO) {
                        env.store.saveProject(p)
                        env.store.listProjects()
                    }
                    projects = list
                }
            }
        }

        fun openProjectById(id: String) {
            scope.launch {
                val p = withContext(Dispatchers.IO) { env.store.loadProject(id) }
                if (p != null) {
                    historyOpen = false
                    openProject = p
                } else {
                    showToast("工程文件无法读取，可能已被删除")
                    refreshProjects()
                }
            }
        }

        fun queueImport(pending: PendingImport) {
            pendingImport = pending
            askClb = pending.inspected.projectBytes != null || pending.inspected.projectFile != null
            nameDraft = pending.suggestion
            templateLanguage = OtoTemplates.detectLanguage(pending.inspected.samples.map { it.name })
            templateStyle = TemplateStyle.CV
            val hasOto = pending.inspected.hasOto
            importMode = if (hasOto) ImportAnnotationMode.OTO else ImportAnnotationMode.TEMPLATE
            showOverwriteConfirm = false
        }

        fun importFolderRequest() {
            env.io.pickFolder(
                onLoaded = { payload ->
                    if (payload == null) {
                        showToast("未选择文件夹")
                    } else if (payload.samples.isEmpty() && payload.projectBytes == null) {
                        showToast("所选文件夹里没有 WAV 或 CLB 工程文件")
                    } else {
                        val suggestion = (payload.folderName.ifBlank { "音源工程" }) + "_oto"
                        queueImport(PendingImport.Folder(payload, suggestion))
                    }
                },
                onError = { showToast(it) },
            )
        }

        fun pickZipRequest() {
            env.io.pickZipFile(
                onLoaded = { zip ->
                    scope.launch {
                        busyLabel = "正在读取 ZIP 压缩包…"
                        busy = true
                        val result = runCatching {
                            withContext(Dispatchers.IO) { env.store.inspectZip(zip) }
                        }
                        busy = false
                        result.onSuccess { payload ->
                            if (payload.samples.isEmpty() && payload.projectBytes == null) {
                                showToast("ZIP 里没有找到 WAV 或 CLB 工程文件")
                            } else {
                                val suggestion = payload.folderName.ifBlank { "音源ZIP" } + "_oto"
                                queueImport(PendingImport.Zip(zip, payload, suggestion))
                            }
                        }.onFailure { e ->
                            showToast(e.message ?: "ZIP 读取失败")
                        }
                    }
                },
                onError = { showToast(it) },
            )
        }

        fun pickClbRequest() {
            env.io.pickClbFile(
                onLoaded = { payload ->
                    scope.launch {
                        busyLabel = "正在读取 CLB 工程…"
                        busy = true
                        val zipPayload = ZipImportPayload(payload.fileName, payload.bytes, payload.file)
                        val asZip = payload.fileName.lowercase().endsWith(".zip")
                        val result = runCatching {
                            withContext(Dispatchers.IO) {
                                if (asZip) {
                                    null to env.store.inspectZip(zipPayload)
                                } else {
                                    env.store.importClb(payload, settings) to null
                                }
                            }
                        }
                        busy = false
                        result.onSuccess { (imported, inspection) ->
                            if (imported != null) {
                                refreshProjects()
                                historyOpen = false
                                openProject = imported.project
                                showToast(imported.notes.joinToString("；"))
                            } else if (inspection != null) {
                                if (inspection.samples.isEmpty() && inspection.projectBytes == null) {
                                    showToast("ZIP 里没有找到 WAV 或 CLB 工程文件")
                                } else {
                                    val suggestion = inspection.folderName.ifBlank { "音源ZIP" } + "_oto"
                                    queueImport(PendingImport.Zip(zipPayload, inspection, suggestion))
                                }
                            }
                        }.onFailure { e ->
                            showToast(e.message ?: "CLB 导入失败")
                        }
                    }
                },
                onError = { showToast(it) },
            )
        }

        fun confirmPendingImport(useClb: Boolean) {
            val pending = pendingImport ?: return
            if (busy) return
            val chosenName = nameDraft.trim().ifBlank { pending.suggestion }
            val useTemplate = importMode == ImportAnnotationMode.TEMPLATE
            val chosenTemplateId = if (useTemplate) OtoTemplates.idFor(templateLanguage, templateStyle) else null
            scope.launch {
                busyLabel = if (useClb) "正在按 CLB 恢复工程…" else "正在导入音源并生成波形…"
                busy = true
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        if (useClb) {
                            env.store.importProjectBundle(chosenName, pending.inspected, settings)
                        } else {
                            env.store.importFolder(
                                chosenName,
                                pending.inspected.copy(projectBytes = null, projectFileName = null, projectFile = null),
                                settings,
                                templateId = chosenTemplateId,
                                overwriteOtoWithTemplate = useTemplate,
                            )
                        }
                    }
                }
                busy = false
                result.onSuccess { res ->
                    pendingImport = null
                    askClb = false
                    showOverwriteConfirm = false
                    refreshProjects()
                    historyOpen = false
                    openProject = res.project
                    showToast(res.notes.joinToString("；"))
                }.onFailure { e ->
                    showToast(e.message ?: "导入失败")
                }
            }
        }

        fun openDemo() {
            if (busy) return
            scope.launch {
                busyLabel = "正在生成示例音源…"
                busy = true
                val result = runCatching {
                    withContext(Dispatchers.IO) { env.store.createDemoProject(settings) }
                }
                busy = false
                result.onSuccess { res ->
                    refreshProjects()
                    historyOpen = false
                    openProject = res.project
                    showToast(res.notes.joinToString("；"))
                }.onFailure { e ->
                    showToast("示例创建失败：${e.message ?: "未知错误"}")
                }
            }
        }

        LaunchedEffect(env) {
            val pair = withContext(Dispatchers.IO) { env.store.listProjects() to env.store.loadCollections() }
            projects = pair.first
            collections = pair.second
        }
        LaunchedEffect(settings.themeMode) {
            env.io.onThemeModeChanged(settings.themeMode)
        }
        backController.onBack = back@{
            when {
                pendingImport != null -> {
                    if (!busy) {
                        pendingImport = null
                        askClb = false
                    }
                    true
                }
                openProject != null -> {
                    closeEditor()
                    true
                }
                readerArticle != null -> {
                    readerArticle = null
                    true
                }
                historyOpen -> {
                    historyOpen = false
                    true
                }
                tab != 0 -> {
                    tab = 0
                    true
                }
                else -> false
            }
        }

        val baseScheme = MiuixTheme.colorScheme
        val softDark = baseScheme.surface.luminance() < 0.45f
        val displayColors = remember(baseScheme.primary, baseScheme.surface, softDark, backgroundBitmap != null) {
            val base = if (softDark) softDarkColors(baseScheme) else baseScheme
            if (backgroundBitmap != null) backgroundTranslucentColors(base) else base
        }
        MiuixTheme(colors = displayColors, textStyles = textStyles) {
        CompositionLocalProvider(
            LocalThemeAccent provides effectiveAccent,
            LocalBackgroundBitmap provides backgroundBitmap,
        ) {
        BrandBackground {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val windowDensity = LocalDensity.current
                val screenCropWidth = with(windowDensity) { maxWidth.roundToPx() }.coerceAtLeast(1)
                val screenCropHeight = with(windowDensity) { maxHeight.roundToPx() }.coerceAtLeast(1)
                val article = readerArticle
                val editorProject = openProject
                when {
                    editorProject != null -> key(editorProject.id) {
                        EditorScreen(
                            project = editorProject,
                            settings = settings,
                            env = env,
                            onProjectChange = { updateOpenProject(it) },
                            onClose = { closeEditor() },
                            notify = { showToast(it) },
                        )
                    }

                    article != null -> TutorialReaderScreen(
                        library = if (article.categoryId.startsWith("app_")) appLibrary else library,
                        article = article,
                        imageLoader = env.io.imageLoader,
                        textScale = settings.readerTextScale,
                        onBack = { readerArticle = null },
                        onOpenArticle = { readerArticle = it },
                        onCycleTextScale = {
                            val idx = readerScales.indexOfFirst { kotlin.math.abs(it - settings.readerTextScale) < 0.03f }.let { if (it < 0) 1 else it }
                            updateSettings(settings.copy(readerTextScale = readerScales[(idx + 1) % readerScales.size]))
                        },
                        onOpenUrl = { env.io.openUrl(it) },
                    )

                    historyOpen -> HistoryScreen(
                        projects = projects,
                        collections = collections,
                        onImportRequest = { showImportSourceDialog = true },
                        onBack = { historyOpen = false },
                        onOpenProject = { openProjectById(it) },
                        onDeleteProject = { id -> deleteProjectEverywhere(id) },
                        onImportFolder = { importFolderRequest() },
                        onPickZip = { pickZipRequest() },
                        onOpenClb = { pickClbRequest() },
                        onMergeProjects = { source, target -> mergeProjects(source, target) },
                        onMergeProjectsGroup = { sources, target -> mergeProjectsInto(sources, target) },
                        onMoveToFolder = { projectId, folderId -> moveToFolder(projectId, folderId) },
                        onMoveProjectsToFolder = { ids, folderId -> moveProjectsToFolder(ids, folderId) },
                        onRemoveProjectsFromFolder = { ids -> removeProjectsFromCollections(ids) },
                        onRemoveProjectsFromSet = { setId, ids -> removeProjectsFromSet(setId, ids) },
                        onCreateFolder = { name -> createFolder(name) },
                        onDuplicateProject = { id ->
                            scope.launch {
                                val copy = withContext(Dispatchers.IO) { env.store.duplicateProject(id) }
                                refreshProjects()
                                showToast(if (copy != null) "已复制工程：${copy.name}" else "复制工程失败")
                            }
                        },
                        onRenameProject = { id, newName ->
                            scope.launch {
                                val updated = withContext(Dispatchers.IO) {
                                    val p = env.store.loadProject(id) ?: return@withContext null
                                    env.store.renameProject(p, newName)
                                }
                                refreshProjects()
                                showToast(if (updated != null) "已重命名为：${updated.name}" else "重命名失败")
                            }
                        },
                    )

                    else -> {
                        PillNavScaffold(
                            selectedIndex = tab,
                            onSelect = { tab = it },
                        ) {
                            when (tab) {
                                0 -> HomeScreen(
                                    projects = projects,
                                    onImportFolder = { importFolderRequest() },
                                    onPickZip = { pickZipRequest() },
                                    onImportRequest = { showImportSourceDialog = true },
                                    onOpenClb = { pickClbRequest() },
                                    onOpenDemo = { openDemo() },
                                    onOpenProject = { openProjectById(it) },
                                    onOpenHistory = { historyOpen = true },
                                    onOpenTutorial = { tab = 2 },
                                    brandIcon = brandIcon,
                                )

                                1 -> HistoryScreen(
                                    projects = projects,
                                    collections = collections,
                                    onImportRequest = { showImportSourceDialog = true },
                                    onBack = { tab = 0 },
                                    onOpenProject = { openProjectById(it) },
                                    onDeleteProject = { id -> deleteProjectEverywhere(id) },
                                    onImportFolder = { importFolderRequest() },
                                    onPickZip = { pickZipRequest() },
                                    onOpenClb = { pickClbRequest() },
                                    onMergeProjects = { source, target -> mergeProjects(source, target) },
                                    onMergeProjectsGroup = { sources, target -> mergeProjectsInto(sources, target) },
                                    onMoveToFolder = { projectId, folderId -> moveToFolder(projectId, folderId) },
                                    onMoveProjectsToFolder = { ids, folderId -> moveProjectsToFolder(ids, folderId) },
                                    onRemoveProjectsFromFolder = { ids -> removeProjectsFromCollections(ids) },
                                    onRemoveProjectsFromSet = { setId, ids -> removeProjectsFromSet(setId, ids) },
                                    onCreateFolder = { name -> createFolder(name) },
                                    embedded = true,
                                    onDuplicateProject = { id ->
                                        scope.launch {
                                            val copy = withContext(Dispatchers.IO) { env.store.duplicateProject(id) }
                                            refreshProjects()
                                            showToast(if (copy != null) "已复制工程：${copy.name}" else "复制工程失败")
                                        }
                                    },
                                    onRenameProject = { id, newName ->
                                        scope.launch {
                                            val updated = withContext(Dispatchers.IO) {
                                                val p = env.store.loadProject(id) ?: return@withContext null
                                                env.store.renameProject(p, newName)
                                            }
                                            refreshProjects()
                                            showToast(if (updated != null) "已重命名为：${updated.name}" else "重命名失败")
                                        }
                                    },
                                )

                                2 -> TutorialLibraryScreen(
                                    library = library,
                                    appLibrary = appLibrary,
                                    onOpenArticle = { readerArticle = it },
                                )

                                else -> SettingsScreen(
                                    settings = settings,
                                    projectCount = projects.size,
                                    onSettingsChange = { updateSettings(it) },
                                    onOpenUrl = { env.io.openUrl(it) },
                                    onPickBackground = {
                                        if (!backgroundCropBusy) {
                                            env.io.pickBackgroundImage(
                                                onLoaded = { path -> backgroundCropPath = path },
                                                onError = { showToast(it) },
                                            )
                                        }
                                    },
                                    onClearBackground = {
                                        updateSettings(settings.copy(backgroundImage = ""))
                                        showToast("已恢复默认背景")
                                    },
                                )
                            }
                        }
                    }
                }

                val cropPath = backgroundCropPath
                if (cropPath != null) {
                    val cropBitmap = remember(cropPath) {
                        runCatching { env.io.loadImage(cropPath) }.getOrNull()
                    }
                    BackgroundCropDialog(
                        image = cropBitmap,
                        targetWidth = screenCropWidth,
                        targetHeight = screenCropHeight,
                        busy = backgroundCropBusy,
                        onCancel = { if (!backgroundCropBusy) backgroundCropPath = null },
                        onApply = { crop ->
                            backgroundCropBusy = true
                            val out = File(env.baseDir, "custom_background_${System.currentTimeMillis()}.png")
                            env.io.cropBackgroundImage(
                                sourcePath = cropPath,
                                left = crop.left,
                                top = crop.top,
                                right = crop.right,
                                bottom = crop.bottom,
                                targetWidth = screenCropWidth,
                                targetHeight = screenCropHeight,
                                outFile = out,
                                onDone = { saved ->
                                    backgroundCropBusy = false
                                    backgroundCropPath = null
                                    updateSettings(settings.copy(backgroundImage = saved))
                                    showToast("背景图已应用")
                                },
                                onError = { message ->
                                    backgroundCropBusy = false
                                    showToast(message)
                                },
                            )
                        },
                    )
                }

                toast?.let { message ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                start = 22.dp,
                                end = 22.dp,
                                bottom = if (editorProject != null || article != null) 86.dp else 98.dp,
                            )
                            .navigationBarsPadding(),
                    ) {
                        Text(
                            text = message,
                            color = Color.White,
                            fontSize = 12.5f.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF141B2A).copy(alpha = 0.95f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { toast = null }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }

                if (showImportSourceDialog) {
                    ModalOverlay(onDismiss = { showImportSourceDialog = false }) {
                        Text("导入工程", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        MutedText(
                            "请选择导入来源。CLB / CLTO 直接放进音源文件夹或 ZIP 即可，系统会自动识别并在导入前再次确认。",
                            fontSize = 13,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(16.dp))
                        Column {
                            PillActionButton(
                                text = "导入音源文件夹",
                                onClick = {
                                    showImportSourceDialog = false
                                    importFolderRequest()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                height = 46.dp,
                            )
                            Spacer(Modifier.height(8.dp))
                            PillActionButton(
                                text = "导入 ZIP",
                                onClick = {
                                    showImportSourceDialog = false
                                    pickZipRequest()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                container = MiuixTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MiuixTheme.colorScheme.onSurface,
                                height = 44.dp,
                            )
                            Spacer(Modifier.height(8.dp))
                            PillActionButton(
                                text = "取消",
                                onClick = { showImportSourceDialog = false },
                                modifier = Modifier.fillMaxWidth(),
                                container = Color.Transparent,
                                contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                height = 38.dp,
                            )
                        }
                    }
                }

                pendingImport?.let { pending ->
                    if (askClb) {
                        ModalOverlay(onDismiss = { if (!busy) { pendingImport = null; askClb = false } }) {
                            Text("检测到 CLB 工程", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            MutedText(
                                "所选${pending.sourceLabel}中包含 CLB 工程（${pending.inspected.projectFileName ?: "project.clb"}），是否按 CLB 继续编辑？",
                                fontSize = 13,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                            MutedText(
                                "按 CLB 继续：保留已有标注与完成状态。作为新音源导入：忽略工程文件，下一步选择标注模板重新生成标注。",
                                fontSize = 12,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(16.dp))
                            Column {
                                PillActionButton(
                                    text = "按 CLB 继续编辑",
                                    onClick = { confirmPendingImport(useClb = true) },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !busy,
                                    height = 46.dp,
                                )
                                Spacer(Modifier.height(8.dp))
                                PillActionButton(
                                    text = "作为新音源导入",
                                    onClick = { askClb = false },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !busy && pending.inspected.samples.isNotEmpty(),
                                    container = MiuixTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MiuixTheme.colorScheme.onSurface,
                                    height = 42.dp,
                                )
                                Spacer(Modifier.height(8.dp))
                                PillActionButton(
                                    text = "取消",
                                    onClick = { if (!busy) { pendingImport = null; askClb = false } },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !busy,
                                    container = Color.Transparent,
                                    contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    height = 38.dp,
                                )
                            }
                        }
                    } else if (showOverwriteConfirm) {
                        val chosenTemplate = OtoTemplates.get(OtoTemplates.idFor(templateLanguage, templateStyle))
                        ModalOverlay(onDismiss = { if (!busy) showOverwriteConfirm = false }) {
                            OtoOverwriteConfirmContent(
                                templateName = chosenTemplate.displayName,
                                busy = busy,
                                onContinue = {
                                    showOverwriteConfirm = false
                                    confirmPendingImport(useClb = false)
                                },
                                onBack = { if (!busy) showOverwriteConfirm = false },
                            )
                        }
                    } else {
                        val hasOto = pending.inspected.hasOto
                        ModalOverlay(onDismiss = { if (!busy) pendingImport = null }) {
                            CreateProjectDialogContent(
                                sourceLabel = pending.sourceLabel,
                                folderName = pending.inspected.folderName,
                                wavCount = pending.inspected.samples.size,
                                hasOtoIni = hasOto,
                                nameDraft = nameDraft,
                                onNameChange = { nameDraft = it },
                                importMode = importMode,
                                onImportModeChange = { importMode = it },
                                templateLanguage = templateLanguage,
                                templateStyle = templateStyle,
                                onTemplateLanguageChange = { templateLanguage = it },
                                onTemplateStyleChange = { templateStyle = it },
                                busy = busy,
                                onConfirm = {
                                    if (importMode == ImportAnnotationMode.TEMPLATE && hasOto) {
                                        showOverwriteConfirm = true
                                    } else {
                                        confirmPendingImport(useClb = false)
                                    }
                                },
                                onCancel = { if (!busy) pendingImport = null },
                                bankCount = pending.inspected.subBanks.size.coerceAtLeast(1),
                            )
                        }
                    }
                }

                if (busy) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppCard(insidePadding = 20.dp) {
                            Text(busyLabel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            MutedText("音频只在本机处理，请稍候。", fontSize = 12)
                        }
                    }
                }
            }
        }
        }
        }
    }
}