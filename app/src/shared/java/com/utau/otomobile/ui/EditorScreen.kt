package com.utau.otomobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utau.otomobile.core.DecodedWav
import com.utau.otomobile.core.DemoOtoFactory
import com.utau.otomobile.core.OtoEntry
import com.utau.otomobile.core.OtoGeometry
import com.utau.otomobile.core.SpectrogramPalettes
import com.utau.otomobile.core.OtoParam
import com.utau.otomobile.core.OtoProject
import com.utau.otomobile.core.OtoWriter
import com.utau.otomobile.core.Spectrogram
import com.utau.otomobile.core.SpectrogramData
import com.utau.otomobile.core.WaveEnvelope
import com.utau.otomobile.core.WavCodec
import com.utau.otomobile.data.AppSettings
import com.utau.otomobile.platform.AppEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Lock
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Undo
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class ExportKind { OTO, CLB, ZIP }

private data class LoadedSample(
    val wav: DecodedWav,
    val envelope: WaveEnvelope,
    val spectrogram: SpectrogramData?,
)

@Composable
fun EditorScreen(
    project: OtoProject,
    settings: AppSettings,
    env: AppEnvironment,
    initialEntryIndex: Int = 0,
    initialShowEntryMenu: Boolean = false,
    onProjectChange: (OtoProject) -> Unit,
    onClose: () -> Unit,
    notify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    // Light mode uses the inverted plot style (white canvas, dark waveform, inverted grayscale spectrum).
    val isDarkPlot = colors.surface.luminance() < 0.5f
    val scope = rememberCoroutineScope()

    if (project.entries.isEmpty() || project.samples.isEmpty()) {
        Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("这个工程还没有标注条目", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            MutedText("返回主页后重新导入 WAV 或 CLB 工程。")
            Spacer(Modifier.height(18.dp))
            PillActionButton(text = "返回主页", onClick = onClose)
        }
        return
    }

    var selectedIndex by remember(project.id) { mutableIntStateOf(initialEntryIndex.coerceIn(0, project.entries.size - 1)) }
    var selectedParam by remember(project.id) { mutableStateOf(OtoParam.PREUTTERANCE) }
    // Annotation lock is an editing constraint, not a screen-rotation switch:
    // when enabled, preutterance acts as the parent and dragging it translates every guide line together.
    var annotationLocked by remember(project.id) { mutableStateOf(false) }
    // Tablet/landscape parameter panel starts collapsed and can be expanded with its header button.
    var paramCollapsed by remember(project.id) { mutableStateOf(true) }
    var entryDirty by remember(selectedIndex) { mutableStateOf(false) }
    var undoStack = remember(project.id) { mutableStateListOf<OtoProject>() }
    val currentProject = rememberUpdatedState(project)
    val currentIndex = rememberUpdatedState(selectedIndex)

    val entry = project.entries.getOrElse(selectedIndex) { project.entries.first() }
    val duration = project.durationOf(entry.sample)

    // Sample decoding and waveform envelope
    var decoded by remember(project.id) { mutableStateOf<DecodedWav?>(null) }
    var envelope by remember(project.id) { mutableStateOf<WaveEnvelope?>(null) }
    var spectrogram by remember(project.id) { mutableStateOf<SpectrogramData?>(null) }
    var spectrogramBitmap by remember(project.id) { mutableStateOf<ImageBitmap?>(null) }
    var loadingSample by remember(project.id) { mutableStateOf(true) }
    var sampleError by remember(project.id) { mutableStateOf<String?>(null) }

    // Playback
    var isPlaying by remember(project.id) { mutableStateOf(false) }
    var playheadMs by remember(project.id) { mutableStateOf<Float?>(null) }
    var playToken by remember(project.id) { mutableIntStateOf(0) }
    var loopPlayback by remember(project.id) { mutableStateOf(settings.loopPlayback) }

    // Dialogs
    var showEntryList by remember { mutableStateOf(false) }
    var showEntryMenu by remember(project.id) { mutableStateOf(initialShowEntryMenu) }
    var showDirectory by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var showNumberInput by remember { mutableStateOf(false) }
    var showAliasEditor by remember { mutableStateOf(false) }
    var aliasDraft by remember { mutableStateOf("") }
    var numberDraft by remember { mutableStateOf("") }
    var numberError by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf<ExportKind?>(null) }

    fun stopPlayback() {
        playToken++
        env.io.audio.stop()
        isPlaying = false
        playheadMs = null
    }

    LaunchedEffect(project.id, selectedIndex) {
        playToken++
        env.io.audio.stop()
        isPlaying = false
        playheadMs = null
    }

    // Preload the current oto slice into the audio engine once boundaries settle after a drag.
    // The press path then only starts the already-filled buffer, so playback begins immediately.
    LaunchedEffect(decoded, entry.sample, entry.leftPos, entry.cutoffPos, loopPlayback) {
        val wav = decoded ?: return@LaunchedEffect
        val startMs = entry.leftPos.coerceIn(0f, wav.durationMs)
        val endMs = entry.cutoffPos.coerceIn(0f, wav.durationMs)
        if (endMs - startMs < 15f) return@LaunchedEffect
        val sf = (startMs * wav.sampleRate / 1000f).toInt().coerceIn(0, wav.samples.size - 1)
        val ef = (endMs * wav.sampleRate / 1000f).toInt().coerceIn(sf + 1, wav.samples.size)
        delay(45L)
        env.io.audio.prepare(
            samples = wav.samples,
            sampleRate = wav.sampleRate,
            startFrame = sf,
            endFrame = ef,
            loop = loopPlayback,
        )
    }

    LaunchedEffect(project.id, entry.sample) {
        loadingSample = true
        sampleError = null
        decoded = null
        envelope = null
        spectrogram = null
        spectrogramBitmap = null
        val bytes = withContext(Dispatchers.IO) { env.store.readSample(project, entry.sample) }
        if (bytes == null) {
            sampleError = "找不到样本文件 ${entry.sample}"
            loadingSample = false
        } else {
            runCatching {
                withContext(Dispatchers.Default) {
                    val wav = WavCodec.decode(bytes)
                    val envl = WavCodec.buildEnvelope(wav.samples)
                    val spec = Spectrogram.compute(wav.samples, wav.sampleRate)
                    LoadedSample(wav, envl, spec)
                }
            }.onSuccess { loaded ->
                decoded = loaded.wav
                envelope = loaded.envelope
                spectrogram = loaded.spectrogram
                spectrogramBitmap = null
                loadingSample = false
            }.onFailure { e ->
                sampleError = "WAV 读取失败：${e.message ?: "格式不支持"}"
                loadingSample = false
            }
        }
    }

    LaunchedEffect(spectrogram, isDarkPlot) {
        val spec = spectrogram
        if (spec == null) {
            spectrogramBitmap = null
        } else {
            val palette = if (isDarkPlot) SpectrogramPalettes.grayscale else SpectrogramPalettes.grayscaleInverted
            // Pixel array → Bitmap/ImageBitmap in one native call (fast on both Android & Desktop).
            spectrogramBitmap = withContext(Dispatchers.Default) {
                env.io.createImageBitmap(spec.toArgbPixels(palette), spec.columns, spec.rows)
            }
        }
    }

    DisposableEffect(project.id) {
        onDispose { env.io.audio.stop() }
    }

    fun pushUndo() {
        undoStack.add(currentProject.value)
        if (undoStack.size > 40) undoStack.removeAt(0)
    }

    fun updateEntry(newEntry: OtoEntry, recordUndo: Boolean = false) {
        if (recordUndo) pushUndo()
        val p = currentProject.value
        val idx = currentIndex.value
        if (idx !in p.entries.indices) return
        onProjectChange(p.replaceEntry(idx, newEntry))
        entryDirty = true
    }

    fun handleMove(param: OtoParam, markerPosition: Float) {
        val p = currentProject.value
        val idx = currentIndex.value
        val e = p.entries.getOrNull(idx) ?: return
        val dur = p.durationOf(e.sample)
        val moved = if (annotationLocked) {
            if (param != OtoParam.PREUTTERANCE) return
            // Preutterance is the parent marker: translate the entire annotation group by the same delta.
            OtoGeometry.translateMarkers(
                entry = e,
                deltaMs = markerPosition - e.preuPos,
                durationMs = dur,
                allowNegativeOverlap = p.allowNegativeOverlap,
            )
        } else {
            OtoGeometry.moveMarker(e, param, markerPosition, dur, p.allowNegativeOverlap)
        }
        updateEntry(moved)
    }

    fun stepParamFor(param: OtoParam, delta: Float) {
        val p = currentProject.value
        val idx = currentIndex.value
        val e = p.entries.getOrNull(idx) ?: return
        val dur = p.durationOf(e.sample)
        if (annotationLocked && param != OtoParam.PREUTTERANCE) {
            selectedParam = param
            notify("标注线已锁定：请调整先行发声，其余线条会作为子级同步移动")
            return
        }
        val raw = e.rawValue(param, dur)
        val updated = if (annotationLocked) {
            val targetPreuPos = e.leftPos + raw + delta
            OtoGeometry.translateMarkers(
                entry = e,
                deltaMs = targetPreuPos - e.preuPos,
                durationMs = dur,
                allowNegativeOverlap = p.allowNegativeOverlap,
            )
        } else {
            OtoGeometry.setRawValue(e, param, raw + delta, dur, p.allowNegativeOverlap)
        }
        selectedParam = param
        updateEntry(updated, recordUndo = true)
    }

    fun uniqueAlias(base: String, p: OtoProject, exceptIndex: Int? = null): String {
        val existing = p.entries.filterIndexed { i, _ -> i != exceptIndex }.map { it.name }.toSet()
        val root = base.ifBlank { "entry" }
        if (root !in existing) return root
        var n = 2
        while ("${root}_$n" in existing) n++
        return "${root}_$n"
    }

    fun addEntryForSample(sample: String, copyFrom: OtoEntry? = null) {
        val p = currentProject.value
        val dur = p.durationOf(sample)
        val alias = if (copyFrom != null) {
            uniqueAlias("${copyFrom.name}_copy", p)
        } else {
            uniqueAlias(sample.substringBeforeLast('.'), p)
        }
        val created = if (copyFrom != null) {
            copyFrom.copy(sample = sample, name = alias, done = false)
        } else {
            DemoOtoFactory.defaultEntry(sample, dur, p.entriesOf(sample).size).copy(name = alias)
        }
        pushUndo()
        val list = p.entries.toMutableList()
        val insertAt = (currentIndex.value + 1).coerceIn(0, list.size)
        list.add(insertAt, created)
        onProjectChange(p.copy(entries = list, updatedAt = System.currentTimeMillis()))
        selectedIndex = insertAt
        entryDirty = false
        notify("已新增条目 $alias")
    }

    fun deleteCurrentEntry() {
        val p = currentProject.value
        val idx = currentIndex.value
        if (p.entries.size <= 1) {
            notify("至少保留一条标注条目")
            return
        }
        val removed = p.entries.getOrNull(idx) ?: return
        pushUndo()
        val list = p.entries.toMutableList().also { it.removeAt(idx) }
        onProjectChange(p.copy(entries = list, updatedAt = System.currentTimeMillis()))
        selectedIndex = (idx - 1).coerceIn(0, list.lastIndex)
        entryDirty = false
        notify("已删除条目 ${removed.name}")
    }

    fun toggleDone() {
        val p = currentProject.value
        val idx = currentIndex.value
        val e = p.entries.getOrNull(idx) ?: return
        updateEntry(e.copy(done = !e.done), recordUndo = true)
        entryDirty = false
    }

    fun goToEntry(target: Int) {
        if (target !in project.entries.indices || target == selectedIndex) return
        stopPlayback()
        if (settings.autoMarkDone && entryDirty) {
            val p = currentProject.value
            val idx = currentIndex.value
            val e = p.entries.getOrNull(idx)
            if (e != null && !e.done) {
                onProjectChange(p.replaceEntry(idx, e.copy(done = true)))
            }
        }
        selectedIndex = target
        entryDirty = false
    }

    fun startPlayback() {
        val wav = decoded ?: return
        val p = currentProject.value
        val idx = currentIndex.value
        val e = p.entries.getOrNull(idx) ?: return
        val startMs = e.leftPos.coerceIn(0f, wav.durationMs)
        val endMs = e.cutoffPos.coerceIn(0f, wav.durationMs)
        if (endMs - startMs < 15f) {
            notify("当前截取区间太短，先把右边界向右拖一些")
            return
        }
        val sf = (startMs * wav.sampleRate / 1000f).toInt().coerceIn(0, wav.samples.size - 1)
        val ef = (endMs * wav.sampleRate / 1000f).toInt().coerceIn(sf + 1, wav.samples.size)
        val loop = loopPlayback
        playToken++
        val token = playToken
        isPlaying = true
        playheadMs = startMs
        env.io.audio.play(
            samples = wav.samples,
            sampleRate = wav.sampleRate,
            startFrame = sf,
            endFrame = ef,
            loop = loop,
            onFinished = {
                if (playToken == token) {
                    isPlaying = false
                    playheadMs = null
                }
            },
        )
        scope.launch {
            val begin = System.nanoTime()
            val segLen = endMs - startMs
            while (isActive && playToken == token && isPlaying) {
                val elapsed = (System.nanoTime() - begin) / 1_000_000f
                if (!loop && elapsed >= segLen) {
                    isPlaying = false
                    playheadMs = null
                    env.io.audio.stop()
                    break
                }
                playheadMs = if (loop) startMs + (elapsed % segLen) else min(endMs, startMs + elapsed)
                delay(16L)
            }
        }
    }

    fun performExport(kind: ExportKind) {
        if (exporting != null) return
        exporting = kind
        val p = currentProject.value
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    when (kind) {
                        ExportKind.OTO -> env.store.exportOto(p)
                        ExportKind.CLB -> env.store.exportClb(p)
                        ExportKind.ZIP -> env.store.exportZip(p)
                    }
                }
            }
            exporting = null
            result.onSuccess { res ->
                showExport = false
                val mime = when (kind) {
                    ExportKind.OTO -> "text/plain"
                    ExportKind.CLB -> "application/octet-stream"
                    ExportKind.ZIP -> "application/zip"
                }
                env.io.shareFile(res.file, mime, "分享 ${res.file.name}")
                val msg = when (kind) {
                    ExportKind.OTO -> "已生成 oto.ini（${res.encodingUsed}）" + if (res.fallback) "；部分字符无法用原编码表示，已改用 UTF-8" else ""
                    ExportKind.CLB -> "已生成 CLB 工程包（含 ${res.sampleCount} 个 WAV）"
                    ExportKind.ZIP -> "已打包音源 ZIP（含 ${res.sampleCount} 个 WAV）"
                }
                notify(msg)
            }.onFailure { e ->
                notify("导出失败：${e.message ?: "未知错误"}")
            }
        }
    }

    Box(modifier.fillMaxSize().background(colors.surface)) {
        // Portrait keeps the fixed design frame scaled uniformly to every phone.
        // Landscape switches to a responsive two-column editor that uses the real screen size.
        val designWidth = 392.7f
        val designHeight = 872.7f
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        ) {
            val useLandscape = useLandscapeLayout(maxWidth, maxHeight)
            // Portrait is width-driven so the whole editor stretches to fill the phone width on every aspect ratio.
            val fitScale = (maxWidth.value / designWidth).coerceAtLeast(0.1f)
            val baseDensity = LocalDensity.current
            val sideWidth = (maxWidth * 0.34f).coerceIn(250.dp, 340.dp)

            val topBarContent: @Composable () -> Unit = {
                val sampleBase = entry.sample.let { if ('.' in it) it.substringBeforeLast('.') else it }
                // Compact custom title area: alias (17sp) + short subtitle stay within the 36dp icon buttons.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .padding(start = 4.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BackIconButton(onClose)
                        Column(
                            modifier = Modifier.weight(1f).padding(start = 2.dp, end = 6.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                "别名：${entry.name}",
                                fontSize = 17.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "$sampleBase · ${project.encoding}",
                                fontSize = 10.5f.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceContainerHigh)
                                .clickable(enabled = undoStack.isNotEmpty()) {
                                    val prev = undoStack.removeLastOrNull()
                                    if (prev != null) {
                                        onProjectChange(prev)
                                        notify("已撤销上一步")
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixSymbolIcon(
                                symbol = MiuixIcons.Symbol.Undo,
                                contentDescription = "撤销上一步",
                                modifier = Modifier.size(18.dp),
                                tint = if (undoStack.isNotEmpty()) colors.onSurface else colors.onSurfaceVariantSummary.copy(alpha = 0.4f),
                            )
                        }
                        if (!useLandscape) {
                            Box(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (annotationLocked) colors.primary.copy(alpha = 0.14f) else colors.surfaceContainerHigh)
                                    .clickable {
                                        annotationLocked = !annotationLocked
                                        notify(
                                            if (annotationLocked) {
                                                "已锁定：先行发声为父级，拖动它会同步移动全部标注线"
                                            } else {
                                                "已解锁：可单独调整每条标注线"
                                            },
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                MiuixSymbolIcon(
                                    symbol = MiuixIcons.Symbol.Lock,
                                    contentDescription = if (annotationLocked) "解锁全部标注线" else "锁定全部标注线（先行发声为父级）",
                                    modifier = Modifier.size(18.dp),
                                    tint = if (annotationLocked) colors.primary else colors.onSurfaceVariantSummary,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceContainerHigh)
                                .clickable { showExport = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixSymbolIcon(
                                symbol = MiuixIcons.Symbol.Share,
                                contentDescription = "导出与分享",
                                modifier = Modifier.size(18.dp),
                                tint = colors.onSurface,
                            )
                        }
                    }
                }
            }

            val waveformContent: @Composable (Modifier) -> Unit = { panelModifier ->
                WaveformPanel(
                    envelope = envelope,
                    spectrogram = spectrogram,
                    spectrogramBitmap = spectrogramBitmap,
                    durationMs = duration,
                    entry = entry,
                    selectedParam = selectedParam,
                    stepMs = settings.dragStepMs,
                    allowNegativeOverlap = project.allowNegativeOverlap,
                    annotationLocked = annotationLocked,
                    playheadMs = playheadMs,
                    loading = loadingSample,
                    error = sampleError,
                    sampleLabel = "${entry.sample} · ${OtoGeometry.formatMs(duration, 0)}",
                    isPlaying = isPlaying,
                    loopPlayback = loopPlayback,
                    hasAudio = decoded != null && sampleError == null,
                    onSelectParam = { selectedParam = it },
                    onGestureStart = { pushUndo() },
                    onMoveParam = { param, position -> handleMove(param, position) },
                    onPlayOrStop = { if (isPlaying) stopPlayback() else startPlayback() },
                    onToggleLoop = {
                        val newLoop = !loopPlayback
                        loopPlayback = newLoop
                        if (isPlaying) stopPlayback()
                    },
                    onToggleDone = { toggleDone() },
                    modifier = panelModifier,
                )
            }

            val toggleAnnotationLock = {
                annotationLocked = !annotationLocked
                notify(
                    if (annotationLocked) {
                        "已锁定：先行发声为父级，拖动它会同步移动全部标注线"
                    } else {
                        "已解锁：可单独调整每条标注线"
                    },
                )
            }
            val toolbarContent: @Composable (Modifier, Dp, Boolean) -> Unit = { toolbarModifier, buttonHeight, lockInToolbar ->
                Row(
                    modifier = toolbarModifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegacyPillButton("上一条", { goToEntry(selectedIndex - 1) }, enabled = selectedIndex > 0, primary = true, height = buttonHeight, modifier = Modifier.weight(1f))
                    LegacyPillButton("下一条", { goToEntry(selectedIndex + 1) }, enabled = selectedIndex < project.entries.lastIndex, primary = true, height = buttonHeight, modifier = Modifier.weight(1f))
                    LegacyPillButton("条目", { showEntryMenu = true }, height = buttonHeight, modifier = Modifier.weight(1f))
                    if (lockInToolbar) {
                        // In landscape the directory is always visible on the right, so this slot becomes the text lock switch.
                        LegacyPillButton(
                            if (annotationLocked) "解锁父级" else "锁定父级",
                            toggleAnnotationLock,
                            height = buttonHeight,
                            primary = annotationLocked,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        LegacyPillButton("目录", { showEntryList = true }, height = buttonHeight, modifier = Modifier.weight(1f), outlined = true)
                    }
                }
            }

            val paramContent: @Composable (Modifier, Boolean, Boolean, Boolean, (() -> Unit)?) -> Unit = { panelModifier, compact, fillHeight, collapsible, onCollapse ->
                LegacyParamPanel(
                    entry = entry,
                    durationMs = duration,
                    selected = selectedParam,
                    stepMs = settings.dragStepMs,
                    locked = annotationLocked,
                    compact = compact,
                    fillHeight = fillHeight,
                    onCollapse = onCollapse,
                    onSelect = { selectedParam = it },
                    onStepParam = { param, delta -> stepParamFor(param, delta) },
                    onExactInput = { param ->
                        if (annotationLocked && param != OtoParam.PREUTTERANCE) {
                            notify("标注线已锁定：请先解锁，或调整先行发声同步移动全部线条")
                        } else {
                            selectedParam = param
                            numberDraft = OtoWriter.formatNumber(entry.rawValue(param, duration))
                            numberError = null
                            showNumberInput = true
                        }
                    },
                    onReset = { param ->
                        if (annotationLocked && param != OtoParam.PREUTTERANCE) {
                            notify("标注线已锁定：请先解锁再重置子级参数")
                        } else {
                            val p = currentProject.value
                            val idx = currentIndex.value
                            val e = p.entries.getOrNull(idx)
                            if (e != null) {
                                val dur = p.durationOf(e.sample)
                                selectedParam = param
                                val reset = if (annotationLocked && param == OtoParam.PREUTTERANCE) {
                                    OtoGeometry.translateMarkers(e, -e.preu, dur, p.allowNegativeOverlap)
                                } else {
                                    OtoGeometry.setRawValue(e, param, 0f, dur, p.allowNegativeOverlap)
                                }
                                updateEntry(reset, recordUndo = true)
                                notify("已重置${param.title}")
                            }
                        }
                    },
                    modifier = panelModifier,
                )
            }

            CompositionLocalProvider(
                LocalDensity provides Density(
                    baseDensity.density * (if (useLandscape) 1f else fitScale),
                    fontScale = 1f,
                ),
            ) {
                if (useLandscape) {
                    Box(Modifier.fillMaxSize()) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = colors.surface,
                            topBar = topBarContent,
                        ) { inner ->
                            Row(
                                modifier = Modifier.fillMaxSize().padding(inner)
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                // Main column: annotation card on top, toolbar + parameters remain underneath it.
                                Column(Modifier.weight(1f).fillMaxHeight()) {
                                    if (paramCollapsed) {
                                        waveformContent(Modifier.fillMaxWidth().weight(1f))
                                        Spacer(Modifier.height(5.dp))
                                        toolbarContent(Modifier.fillMaxWidth(), 36.dp, true)
                                        Spacer(Modifier.height(5.dp))
                                        CollapsedParamCard(
                                            onExpand = { paramCollapsed = false },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    } else {
                                        waveformContent(Modifier.fillMaxWidth().weight(0.88f))
                                        Spacer(Modifier.height(5.dp))
                                        toolbarContent(Modifier.fillMaxWidth(), 36.dp, true)
                                        Spacer(Modifier.height(5.dp))
                                        paramContent(
                                            Modifier.fillMaxWidth().weight(1.12f),
                                            true,
                                            true,
                                            true,
                                            { paramCollapsed = true },
                                        )
                                    }
                                }
                                // Persistent directory card on the right.
                                val dirShape = RoundedCornerShape(24.dp)
                                val dirDark = colors.surface.luminance() < 0.5f
                                Column(
                                    modifier = Modifier
                                        .width(sideWidth)
                                        .fillMaxHeight()
                                        .shadow(
                                            if (dirDark) 8.dp else 4.dp,
                                            dirShape,
                                            clip = false,
                                            ambientColor = Color.Black.copy(alpha = if (dirDark) 0.38f else 0.055f),
                                            spotColor = Color.Black.copy(alpha = if (dirDark) 0.46f else 0.075f),
                                        )
                                        .clip(dirShape)
                                        .background(colors.surfaceContainer)
                                        .border(
                                            1.5.dp,
                                            if (dirDark) Color.White.copy(alpha = 0.22f) else colors.outline.copy(alpha = 0.55f),
                                            dirShape,
                                        )
                                        .padding(10.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("目录", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                                            Text(
                                                "${project.entries.size} 条 · 已完成 ${project.doneCount} 条",
                                                fontSize = 10.sp,
                                                color = colors.onSurfaceVariantSummary,
                                                maxLines = 1,
                                            )
                                        }
                                        CountBadge("${selectedIndex + 1}/${project.entries.size}", colors.primary)
                                    }
                                    Spacer(Modifier.height(7.dp))
                                    LazyColumn(
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        itemsIndexed(project.entries, key = { idx, _ -> "landscape_entry_$idx" }) { idx, item ->
                                            val active = idx == selectedIndex
                                            val itemShape = RoundedCornerShape(12.dp)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(itemShape)
                                                    .background(if (active) colors.primary.copy(alpha = 0.10f) else colors.surfaceContainerHigh)
                                                    .border(1.dp, if (active) colors.primary.copy(alpha = 0.55f) else Color.Transparent, itemShape)
                                                    .clickable {
                                                        if (idx != selectedIndex) goToEntry(idx)
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Box(
                                                    Modifier
                                                        .size(24.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (item.done) SuccessColor.copy(alpha = 0.15f) else colors.surfaceContainerHigh),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (item.done) {
                                                        Icon(
                                                            imageVector = MiuixIcons.Symbol.Ok.toImageVector(),
                                                            contentDescription = "已完成",
                                                            modifier = Modifier.size(15.dp),
                                                            tint = SuccessColor,
                                                        )
                                                    } else {
                                                        Text(
                                                            "${idx + 1}",
                                                            color = colors.onSurfaceVariantSummary,
                                                            fontSize = 10.5f.sp,
                                                            fontWeight = FontWeight.Bold,
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(7.dp))
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        item.name,
                                                        fontSize = 12.5f.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        item.sample,
                                                        fontSize = 9.5f.sp,
                                                        color = colors.onSurfaceVariantSummary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize()) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = colors.surface,
                            topBar = topBarContent,
                        ) { inner ->
                            Column(
                                modifier = Modifier.fillMaxSize().padding(inner),
                            ) {
                                Spacer(Modifier.height(6.dp))
                                waveformContent(
                                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
                                )
                                Spacer(Modifier.height(8.dp))
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    toolbarContent(
                                        Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                                        42.dp,
                                        false,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    paramContent(
                                        Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                                        false,
                                        false,
                                        false,
                                        null,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }
        }

        if (showEntryList) {
            ModalOverlay(onDismiss = { showEntryList = false }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("目录", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(3.dp))
                        MutedText("全部条目 · ${project.entries.size} 条 · 已完成 ${project.doneCount} 条 · 点按切换", fontSize = 12)
                    }
                    Text(
                        "关闭",
                        color = colors.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { showEntryList = false }.padding(8.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    itemsIndexed(project.entries, key = { idx, _ -> "entry_$idx" }) { idx, item ->
                        val active = idx == selectedIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) colors.primary.copy(alpha = 0.10f) else colors.surfaceContainer)
                                .border(1.dp, if (active) colors.primary.copy(alpha = 0.55f) else Color.Transparent, RoundedCornerShape(14.dp))
                                .clickable { selectedIndex = idx; entryDirty = false; showEntryList = false }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(if (item.done) SuccessColor.copy(alpha = 0.15f) else colors.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item.done) {
                                    Icon(
                                        imageVector = MiuixIcons.Symbol.Ok.toImageVector(),
                                        contentDescription = "已完成",
                                        modifier = Modifier.size(17.dp),
                                        tint = SuccessColor,
                                    )
                                } else {
                                    Text("${idx + 1}", color = colors.onSurfaceVariantSummary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.name, fontSize = 14.5f.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                MutedText("${item.sample} · 截点 ${OtoGeometry.formatMs(item.cutoffPos, 0)}", fontSize = 11, modifier = Modifier)
                            }
                            CountBadge(if (item.done) "完成" else "待细调", if (item.done) SuccessColor else colors.primary)
                        }
                    }
                }
            }
        }

        if (showEntryMenu) {
            ModalOverlay(onDismiss = { showEntryMenu = false }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("条目", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                        Spacer(Modifier.height(2.dp))
                        Text("${entry.name} · ${selectedIndex + 1}/${project.entries.size} · ${entry.sample}", fontSize = 11.5f.sp, color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        "关闭",
                        color = colors.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { showEntryMenu = false }.padding(8.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                LegacyMenuRow("编辑别名", "修改 oto.ini 等号后面的别名，例如 a、_a、- sa", colors.primary, symbol = MiuixIcons.Symbol.Edit) {
                    showEntryMenu = false
                    aliasDraft = entry.name
                    showAliasEditor = true
                }
                Spacer(Modifier.height(7.dp))
                LegacyMenuRow("复制当前条目", "保留全部参数，复制为同一采样的新别名", colors.primary, symbol = MiuixIcons.Symbol.Copy) {
                    showEntryMenu = false
                    addEntryForSample(entry.sample, entry)
                }
                Spacer(Modifier.height(7.dp))
                LegacyMenuRow("新增条目", "用默认参数为当前采样再建一条", OverlapColor, symbol = MiuixIcons.Symbol.Add) {
                    showEntryMenu = false
                    addEntryForSample(entry.sample, null)
                }
                Spacer(Modifier.height(7.dp))
                LegacyMenuRow("采样中新建", "打开目录，选一个 WAV 新建条目", CutoffColor, symbol = MiuixIcons.Symbol.Folder) {
                    showEntryMenu = false
                    showDirectory = true
                }
                Spacer(Modifier.height(7.dp))
                LegacyMenuRow("查看全部条目", "共 ${project.entries.size} 条 · 已完成 ${project.doneCount} 条", colors.onSurfaceVariantSummary, symbol = MiuixIcons.Symbol.ListView) {
                    showEntryMenu = false
                    showEntryList = true
                }
                Spacer(Modifier.height(7.dp))
                LegacyMenuRow(
                    title = "删除当前条目",
                    summary = if (project.entries.size <= 1) "至少保留一条标注条目" else "只删除当前别名，不删除 WAV 文件",
                    accent = Color(0xFFFF3B30),
                    enabled = project.entries.size > 1,
                    symbol = MiuixIcons.Symbol.Delete,
                ) {
                    showEntryMenu = false
                    deleteCurrentEntry()
                }
                Spacer(Modifier.height(12.dp))
                LegacyPillButton("取消", { showEntryMenu = false }, modifier = Modifier.fillMaxWidth(), height = 42.dp)
            }
        }

        if (showDirectory) {
            ModalOverlay(onDismiss = { showDirectory = false }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("目录", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                        Spacer(Modifier.height(2.dp))
                        Text("${project.samples.size} 个采样 · 点按采样，用默认值新建条目", fontSize = 11.5f.sp, color = colors.onSurfaceVariantSummary)
                    }
                    Text(
                        "关闭",
                        color = colors.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { showDirectory = false }.padding(8.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    itemsIndexed(project.samples, key = { idx, item -> "dir_${item.name}_$idx" }) { _, sample ->
                        val count = project.entriesOf(sample.name).size
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(13.dp))
                                .background(colors.surfaceContainerHigh)
                                .clickable {
                                    showDirectory = false
                                    addEntryForSample(sample.name, null)
                                }
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(colors.primary))
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(sample.name, fontSize = 13.5f.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(1.dp))
                                Text("${OtoGeometry.formatMs(sample.durationMs, 0)} · 已有 $count 条", fontSize = 10.5f.sp, color = colors.onSurfaceVariantSummary)
                            }
                            Text("＋ 新建", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LegacyPillButton("取消", { showDirectory = false }, modifier = Modifier.fillMaxWidth(), height = 42.dp)
            }
        }

        if (showExport) {
            ModalOverlay(onDismiss = { if (exporting == null) showExport = false }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("导出与分享", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(3.dp))
                        MutedText("${project.entries.size} 条标注 · ${project.samples.size} 个 WAV · 工程编码 ${project.encoding}", fontSize = 12)
                    }
                }
                Spacer(Modifier.height(14.dp))
                ExportOptionRow(
                    title = "导出 oto.ini",
                    summary = "只生成标注文件，按工程编码（${project.encoding}）回写，UTAU 可直接读取",
                    accent = FixedColor,
                    busy = exporting == ExportKind.OTO,
                    enabled = exporting == null,
                    onClick = { performExport(ExportKind.OTO) },
                )
                Spacer(Modifier.height(9.dp))
                ExportOptionRow(
                    title = "分享 CLB 工程",
                    summary = "自包含工程包：project.json + 全部 WAV，换手机也能接着标",
                    accent = Color(0xFF7C5CFF),
                    busy = exporting == ExportKind.CLB,
                    enabled = exporting == null,
                    onClick = { performExport(ExportKind.CLB) },
                )
                Spacer(Modifier.height(9.dp))
                ExportOptionRow(
                    title = "打包音源 ZIP",
                    summary = "oto.ini + 全部 WAV 压成一个包，解压后就是可用的音源文件夹",
                    accent = Color(0xFF12A594),
                    busy = exporting == ExportKind.ZIP,
                    enabled = exporting == null,
                    onClick = { performExport(ExportKind.ZIP) },
                )
                Spacer(Modifier.height(14.dp))
                MutedText("导出后会打开系统分享面板，可保存到文件、网盘或发给其他应用。", fontSize = 11)
                Spacer(Modifier.height(12.dp))
                PillActionButton(
                    text = "取消",
                    onClick = { showExport = false },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = exporting == null,
                    container = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface,
                )
            }
        }

        if (showAliasEditor) {
            ModalOverlay(onDismiss = { showAliasEditor = false }) {
                Text("编辑别名", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                MutedText("别名是 oto.ini 等号后面的名称，例如 a、_a、- sa；同一个 WAV 可以有多条不同别名的标注。", fontSize = 12)
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = TextFieldValue(aliasDraft),
                    onValueChange = { aliasDraft = it.text },
                    modifier = Modifier.fillMaxWidth(),
                    label = "别名",
                    singleLine = true,
                    insideMargin = DpSize(14.dp, 12.dp),
                    cornerRadius = 14.dp,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillActionButton(
                        text = "取消",
                        onClick = { showAliasEditor = false },
                        modifier = Modifier.weight(1f),
                        container = colors.surfaceContainerHigh,
                        contentColor = colors.onSurface,
                    )
                    PillActionButton(
                        text = "保存别名",
                        onClick = {
                            val cleaned = aliasDraft.trim()
                            if (cleaned.isNotEmpty()) {
                                updateEntry(entry.copy(name = cleaned), recordUndo = true)
                            }
                            showAliasEditor = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (showNumberInput) {
            ModalOverlay(onDismiss = { showNumberInput = false }) {
                Text("${selectedParam.title} · 精确输入", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                MutedText(
                    when (selectedParam) {
                        OtoParam.LEFT -> "输入 offset：从音频开头算起的毫秒数。"
                        OtoParam.OVERLAP -> "输入 overlap：相对左边界的毫秒数；负数表示从左侧提前开始。"
                        OtoParam.PREUTTERANCE -> "输入 preutterance：相对左边界的毫秒数。"
                        OtoParam.FIXED -> "输入 fixed（固定范围）：相对左边界的毫秒数。"
                        OtoParam.CUTOFF -> "输入 oto 原始右边界：正数 = 距文件末尾的留白；负数 = 相对左边界，例如 -620 表示截点在 offset 右侧 620 ms。"
                    },
                    fontSize = 12,
                    modifier = Modifier,
                )
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = TextFieldValue(numberDraft),
                    onValueChange = {
                        numberDraft = it.text
                        numberError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = "数值（毫秒）",
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    insideMargin = DpSize(14.dp, 12.dp),
                    cornerRadius = 14.dp,
                )
                if (numberError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(numberError!!, color = colors.error, fontSize = 12.sp)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillActionButton(
                        text = "取消",
                        onClick = { showNumberInput = false },
                        modifier = Modifier.weight(1f),
                        container = colors.surfaceContainerHigh,
                        contentColor = colors.onSurface,
                    )
                    PillActionButton(
                        text = "应用",
                        onClick = {
                            val value = numberDraft.trim().replace("，", ".").toFloatOrNull()
                            if (value == null || value.isNaN() || value.isInfinite()) {
                                numberError = "请输入有效数字，例如 165 或 -620.5"
                            } else {
                                val p = currentProject.value
                                val idx = currentIndex.value
                                val e = p.entries.getOrNull(idx)
                                if (e != null) {
                                    val dur = p.durationOf(e.sample)
                                    val updated = if (annotationLocked) {
                                        if (selectedParam != OtoParam.PREUTTERANCE) {
                                            notify("标注线已锁定：请先解锁，或调整先行发声同步移动全部线条")
                                            e
                                        } else {
                                            val targetPreuPos = e.leftPos + value
                                            OtoGeometry.translateMarkers(e, targetPreuPos - e.preuPos, dur, p.allowNegativeOverlap)
                                        }
                                    } else {
                                        OtoGeometry.setRawValue(e, selectedParam, value, dur, p.allowNegativeOverlap)
                                    }
                                    updateEntry(updated, recordUndo = true)
                                }
                                showNumberInput = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun LegacyPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    height: Dp = 42.dp,
    outlined: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    val container = when {
        primary && enabled -> colors.primary.copy(alpha = 0.11f)
        !enabled -> colors.surfaceContainerHigh.copy(alpha = 0.45f)
        else -> colors.surfaceContainerHigh
    }
    val content = when {
        primary -> colors.primary.copy(alpha = if (enabled) 1f else 0.36f)
        else -> colors.onSurface.copy(alpha = if (enabled) 1f else 0.36f)
    }
    val pillShape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .height(height)
            .clip(pillShape)
            .background(container)
            .then(
                if (outlined) {
                    Modifier.border(1.2.dp, colors.outline.copy(alpha = 0.62f), pillShape)
                } else {
                    Modifier
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
        )
    }
}

@Composable
private fun LegacyMenuRow(
    title: String,
    summary: String,
    accent: Color,
    symbol: VariableSymbol? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (enabled) colors.surfaceContainerHigh else colors.surfaceContainerHigh.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent.copy(alpha = if (enabled) 1f else 0.35f)),
        )
        Spacer(Modifier.width(8.dp))
        if (symbol != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = if (enabled) 0.13f else 0.06f)),
                contentAlignment = Alignment.Center,
            ) {
                MiuixSymbolIcon(
                    symbol = symbol,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = accent.copy(alpha = if (enabled) 1f else 0.35f),
                )
            }
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariantSummary.copy(alpha = 0.65f),
            )
            Spacer(Modifier.height(2.dp))
            Text(summary, fontSize = 11.5f.sp, color = colors.onSurfaceVariantSummary)
        }
        Text(
            "›",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = accent.copy(alpha = if (enabled) 0.85f else 0.3f),
        )
    }
}

@Composable
private fun LegacyStepButton(
    symbol: String,
    enabled: Boolean = true,
    size: Dp = 32.dp,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            fontSize = if (size < 32.dp) 14.sp else 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface.copy(alpha = if (enabled) 1f else 0.34f),
            maxLines = 1,
        )
    }
}

@Composable
private fun WaveformPanel(
    envelope: WaveEnvelope?,
    spectrogram: SpectrogramData?,
    spectrogramBitmap: ImageBitmap?,
    durationMs: Float,
    entry: OtoEntry,
    selectedParam: OtoParam,
    stepMs: Int,
    allowNegativeOverlap: Boolean,
    annotationLocked: Boolean,
    playheadMs: Float?,
    loading: Boolean,
    error: String?,
    sampleLabel: String,
    isPlaying: Boolean,
    loopPlayback: Boolean,
    hasAudio: Boolean,
    onSelectParam: (OtoParam) -> Unit,
    onGestureStart: () -> Unit,
    onMoveParam: (OtoParam, Float) -> Unit,
    onPlayOrStop: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val fontFamily = MiuixTheme.textStyles.main.fontFamily
    val primary = colors.primary
    val ink = colors.onSurface
    val muted = colors.onSurfaceVariantSummary
    val currentEntry by rememberUpdatedState(entry)
    val currentStep by rememberUpdatedState(stepMs)
    val currentAllowNeg by rememberUpdatedState(allowNegativeOverlap)
    val currentLocked by rememberUpdatedState(annotationLocked)
    val currentSelected by rememberUpdatedState(selectedParam)
    val latestOnSelect by rememberUpdatedState(onSelectParam)
    val latestOnGestureStart by rememberUpdatedState(onGestureStart)
    val latestOnMove by rememberUpdatedState(onMoveParam)
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val textMeasurer = rememberTextMeasurer()

    val zoomState = remember(entry.sample) { mutableStateOf(2f) }
    val zoom = zoomState.value

    val dur = durationMs.coerceAtLeast(1f)
    val initialCenter = ((entry.spanStart + entry.cutoffPos) / 2f).coerceIn(0f, dur)
    val centerState = remember(entry.sample) { mutableStateOf(initialCenter) }
    val currentDur by rememberUpdatedState(dur)

    // Unified display: light mode is the inverted style of dark mode.
    // Dark: black canvas + light waveform + grayscale spectrum (black → white).
    // Light: white canvas + dark waveform + inverted grayscale spectrum (white → dark).
    val isDarkPlot = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val panelBg = if (isDarkPlot) Color(0xFF232323) else Color.White
    val waveColor = if (isDarkPlot) Color(0xFFCED2D8).copy(alpha = 0.84f) else Color(0xFF1B2430).copy(alpha = 0.88f)
    val gridColor = if (isDarkPlot) Color(0xFF232830) else Color(0xFFDCE3EC)
    val zeroLineColor = if (isDarkPlot) Color(0xFF3A414D) else Color(0xFFB3BFCD)
    val tickColor = if (isDarkPlot) Color(0xFF9BA4B2) else Color(0xFF5E6A7A)
    val freqLabelColor = if (isDarkPlot) Color(0xFF8E98A8) else Color(0xFF667282)
    val specBorderColor = if (isDarkPlot) Color(0xFF2A303A) else Color(0xFFD3DCE7)
    val chipBgColor = if (isDarkPlot) Color(0xFF2B2E35) else Color.White
    val panelShape = RoundedCornerShape(18.dp)

    AppCard(modifier = modifier, insidePadding = 0.dp) {
        // Header: sample chip + duration
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(SuccessColor))
            Spacer(Modifier.width(7.dp))
            Text(
                sampleLabel,
                modifier = Modifier.weight(1f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "双指缩放 · ${"%.1f".format(zoom)}×",
                    fontSize = 10.5f.sp,
                    fontWeight = FontWeight.Medium,
                    color = muted,
                )
                if (annotationLocked) {
                    Text(
                        "已锁定 · 先行发声父级",
                        fontSize = 9.5f.sp,
                        fontWeight = FontWeight.Bold,
                        color = primary,
                        maxLines = 1,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .clip(panelShape)
                .background(panelBg)
                .then(
                    if (isDarkPlot) Modifier else Modifier.border(1.dp, specBorderColor, panelShape),
                ),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(entry.sample) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val width = canvasSize.width.toFloat()
                            val height = canvasSize.height.toFloat()
                            if (width <= 0f || height <= 0f) return@awaitEachGesture
                            val padLeft = 30.dp.toPx()
                            val padRight = 12.dp.toPx()
                            val waveW = (width - padLeft - padRight).coerceAtLeast(1f)
                            val topY = 26.dp.toPx()
                            val specBottom = (height - 8.dp.toPx()).coerceAtLeast(topY + 30.dp.toPx())
                            val specAvailable = (specBottom - topY - 46.dp.toPx()).coerceAtLeast(30.dp.toPx())
                            val specH = 104.dp.toPx().coerceAtMost(specAvailable).coerceAtLeast(30.dp.toPx())
                            val waveBottom = specBottom - specH
                            val durNow = currentDur.coerceAtLeast(1f)
                            val vDur = (durNow / zoomState.value.coerceAtLeast(1f))
                                .coerceAtLeast(40f)
                                .coerceAtMost(durNow)
                            val halfVis = vDur / 2f
                            val centerNow = centerState.value.coerceIn(halfVis, (durNow - halfVis).coerceAtLeast(halfVis))
                            val vStart = (centerNow - halfVis).coerceIn(0f, (durNow - vDur).coerceAtLeast(0f))
                            fun xOf(ms: Float): Float = padLeft + ((ms - vStart) / vDur).coerceIn(0f, 1f) * waveW
                            fun msOf(x: Float): Float = vStart + ((x - padLeft) / waveW).coerceIn(0f, 1f) * vDur

                            val e = currentEntry
                            val tolerance = 42.dp.toPx()
                            var hit: OtoParam? = null
                            var bestDist = Float.MAX_VALUE
                            // Marker hit area belongs to the waveform region only; the spectrum region
                            // below stays free for pinch zoom and horizontal panning.
                            if (down.position.y in topY..waveBottom) {
                                val candidates = if (currentLocked) listOf(OtoParam.PREUTTERANCE) else OtoParam.entries
                                candidates.forEach { p ->
                                    val markerMs = e.markerPosition(p)
                                    // Off-screen guide lines must not remain tappable at the card edge.
                                    if (markerMs < vStart || markerMs > vStart + vDur) return@forEach
                                    var dist = abs(xOf(markerMs) - down.position.x)
                                    if (p == currentSelected) dist -= 0.5f
                                    if (dist < bestDist && dist <= tolerance) {
                                        bestDist = dist
                                        hit = p
                                    }
                                }
                            }
                            val param = hit
                            if (param != null) latestOnSelect(param)
                            val offsetMs = if (param != null) e.markerPosition(param) - msOf(down.position.x) else 0f
                            var started = false
                            var pinching = false
                            var initialSpan = 1f
                            var initialZoom = zoomState.value
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size >= 2) {
                                    // Two fingers anywhere on the waveform / spectrum panel: pinch to zoom.
                                    val p1 = pressed[0]
                                    val p2 = pressed[1]
                                    if (!pinching) {
                                        pinching = true
                                        initialSpan = (p1.position - p2.position).getDistance().coerceAtLeast(1f)
                                        initialZoom = zoomState.value
                                    }
                                    val span = (p1.position - p2.position).getDistance()
                                    if (span > 0f) {
                                        zoomState.value = (initialZoom * span / initialSpan).coerceIn(1f, 6f)
                                    }
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                    continue
                                }
                                // Once a pinch starts, ignore single-finger marker edits until all fingers lift.
                                if (pinching) continue
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                if (param != null && change.position != change.previousPosition) {
                                    if (!started) {
                                        latestOnGestureStart()
                                        started = true
                                    }
                                    change.consume()
                                    val candidate = msOf(change.position.x) + offsetMs
                                    val step = currentStep.coerceAtLeast(1).toFloat()
                                    val quantized = (candidate / step).roundToInt() * step
                                    latestOnMove(param, quantized)
                                } else if (param == null && zoomState.value > 1.001f) {
                                    // Zoomed-in plot: single-finger horizontal drag pans the viewport.
                                    // Markers are drawn from the same viewStart, so all lines move together.
                                    val dx = change.position.x - change.previousPosition.x
                                    if (dx != 0f) {
                                        change.consume()
                                        val panMs = dx / waveW * vDur
                                        val half = vDur / 2f
                                        val full = currentDur.coerceAtLeast(40f)
                                        val maxCenter = (full - half).coerceAtLeast(half)
                                        centerState.value = (centerState.value - panMs).coerceIn(half, maxCenter)
                                    }
                                }
                            }
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val durNow = durationMs.coerceAtLeast(1f)
                val visibleDur = (durNow / zoomState.value.coerceAtLeast(1f))
                    .coerceAtLeast(40f)
                    .coerceAtMost(durNow)
                val halfVisible = visibleDur / 2f
                val centerNow = centerState.value.coerceIn(halfVisible, (durNow - halfVisible).coerceAtLeast(halfVisible))
                val viewStart = (centerNow - halfVisible).coerceIn(0f, (durNow - visibleDur).coerceAtLeast(0f))
                val padLeft = 30.dp.toPx()
                val padRight = 12.dp.toPx()
                val leftX = padLeft
                val rightX = (w - padRight).coerceAtLeast(leftX + 1f)
                val waveW = rightX - leftX
                fun xOf(ms: Float): Float = leftX + ((ms - viewStart) / visibleDur).coerceIn(0f, 1f) * waveW

                val topY = 26.dp.toPx()
                val specBottom = (h - 8.dp.toPx()).coerceAtLeast(topY + 30.dp.toPx())
                val specAvailable = (specBottom - topY - 46.dp.toPx()).coerceAtLeast(30.dp.toPx())
                val specH = 104.dp.toPx().coerceAtMost(specAvailable).coerceAtLeast(30.dp.toPx())
                val specTop = specBottom - specH
                val waveBottom = specTop
                val midY = (topY + waveBottom) / 2f
                val halfAmp = (waveBottom - topY) * 0.41f

                // Ruler grid + labels
                val interval = listOf(20f, 50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f, 20000f)
                    .firstOrNull { visibleDur / it <= 6.2f } ?: 20000f
                var tick = (kotlin.math.floor(viewStart / interval) * interval).coerceAtLeast(0f)
                while (tick <= viewStart + visibleDur + 0.01f) {
                    if (tick <= dur + 0.01f) {
                        val x = xOf(tick)
                        drawLine(gridColor, Offset(x, topY), Offset(x, waveBottom), strokeWidth = 0.9f.dp.toPx())
                        val label = when {
                            tick >= 1000f -> {
                                val tenths = (tick / 100f).roundToInt()
                                if (tenths % 10 == 0) "${tenths / 10}s" else "${tenths / 10}.${tenths % 10}s"
                            }
                            else -> tick.toInt().toString()
                        }
                        val layout = textMeasurer.measure(
                            label,
                            TextStyle(color = tickColor, fontSize = 10.sp, fontWeight = FontWeight.Medium, fontFamily = fontFamily),
                        )
                        val lx = (x + 3.dp.toPx()).coerceAtMost(rightX - layout.size.width)
                        drawText(layout, topLeft = Offset(lx, 4.dp.toPx()))
                    }
                    tick += interval
                }
                drawLine(zeroLineColor, Offset(leftX, midY), Offset(rightX, midY), strokeWidth = 0.9f.dp.toPx())

                // Region masks: neutral before left boundary, purple after right boundary,
                // and a tall blue fixed-range band starting at the left boundary and hugging the bottom.
                val waveHeight = waveBottom - topY
                val leftMaskEnd = xOf(entry.leftPos).coerceIn(leftX, rightX)
                if (leftMaskEnd > leftX) {
                    drawRect(
                        color = LeftColor.copy(alpha = if (isDarkPlot) 0.24f else 0.18f),
                        topLeft = Offset(leftX, topY),
                        size = Size(leftMaskEnd - leftX, waveHeight),
                    )
                }
                // Fixed-range band starts at the left boundary and hugs the bottom edge.
                val fixedStart = xOf(entry.leftPos).coerceIn(leftX, rightX)
                val fixedEnd = xOf(entry.fixedPos).coerceIn(leftX, rightX)
                if (fixedEnd > fixedStart) {
                    val bandHeight = waveHeight * 0.70f
                    drawRect(
                        color = Color(0xFF007AFF).copy(alpha = if (isDarkPlot) 0.24f else 0.16f),
                        topLeft = Offset(fixedStart, waveBottom - bandHeight),
                        size = Size(fixedEnd - fixedStart, bandHeight),
                    )
                }
                val rightMaskStart = xOf(entry.cutoffPos).coerceIn(leftX, rightX)
                if (rightMaskStart < rightX) {
                    drawRect(
                        color = Color(0xFFAF52DE).copy(alpha = if (isDarkPlot) 0.30f else 0.20f),
                        topLeft = Offset(rightMaskStart, topY),
                        size = Size(rightX - rightMaskStart, waveHeight),
                    )
                }

                // Waveform (light trace on the shared black display)
                val envl = envelope
                if (envl != null) {
                    val strokeW = 1.15f.dp.toPx()
                    val stepPx = 1.3f.dp.toPx()
                    var x = leftX
                    while (x <= rightX) {
                        val ms = viewStart + ((x - leftX) / waveW).coerceIn(0f, 1f) * visibleDur
                        val t = (ms / dur).coerceIn(0f, 0.9999f)
                        val lo = envl.minAt(t)
                        val hi = envl.maxAt(t)
                        drawLine(
                            color = waveColor,
                            start = Offset(x, midY - hi * halfAmp),
                            end = Offset(x, midY - lo * halfAmp),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round,
                        )
                        x += stepPx
                    }
                }

                // Grayscale STFT spectrum merged directly below the waveform (shared canvas)
                drawRect(panelBg, topLeft = Offset(leftX, specTop), size = Size(waveW, specH))
                if (spectrogramBitmap != null) {
                    // Draw the whole spectrogram at its full-duration width and translate it by a
                    // fractional offset inside a clip rect. Cropping integer source columns during
                    // drags made the image snap column-by-column and shimmer/flicker.
                    val fullWidth = waveW * (durNow / visibleDur)
                    val shiftX = leftX - (viewStart / durNow) * fullWidth
                    clipRect(left = leftX, top = specTop, right = rightX, bottom = specBottom) {
                        translate(left = shiftX, top = specTop) {
                            drawImage(
                                image = spectrogramBitmap,
                                srcOffset = IntOffset.Zero,
                                srcSize = IntSize(spectrogramBitmap.width, spectrogramBitmap.height),
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(fullWidth.roundToInt().coerceAtLeast(1), specH.roundToInt().coerceAtLeast(1)),
                                filterQuality = FilterQuality.Low,
                            )
                        }
                    }
                } else {
                    val waitLayout = textMeasurer.measure(
                        "频谱计算中…",
                        TextStyle(color = freqLabelColor, fontSize = 10.sp, fontFamily = fontFamily),
                    )
                    drawText(
                        waitLayout,
                        topLeft = Offset(leftX + (waveW - waitLayout.size.width) / 2f, specTop + (specH - waitLayout.size.height) / 2f),
                    )
                }
                drawLine(specBorderColor, Offset(leftX, specTop), Offset(rightX, specTop), strokeWidth = 1.dp.toPx())
                drawRect(
                    color = specBorderColor,
                    topLeft = Offset(leftX, specTop),
                    size = Size(waveW, specH),
                    style = Stroke(width = 0.7f.dp.toPx()),
                )
                val maxFreq = spectrogram?.maxFrequencyHz ?: 8000
                val freqLabels = listOf(
                    "${maxFreq / 1000}k" to specTop,
                    "${(maxFreq / 2000f).roundToInt()}k" to (specTop + specBottom) / 2f,
                    "0" to specBottom,
                )
                freqLabels.forEachIndexed { idx, (text, cy) ->
                    val layout = textMeasurer.measure(
                        text,
                        TextStyle(color = freqLabelColor, fontSize = 8.5f.sp, fontWeight = FontWeight.Medium, fontFamily = fontFamily),
                    )
                    val ty = when (idx) {
                        0 -> cy
                        2 -> cy - layout.size.height
                        else -> cy - layout.size.height / 2f
                    }
                    drawText(layout, topLeft = Offset((leftX - 4.dp.toPx() - layout.size.width).coerceAtLeast(0f), ty))
                }

                // Played segment glow + playhead
                val ph = playheadMs
                if (ph != null && ph >= viewStart && ph <= viewStart + visibleDur) {
                    val px = xOf(ph)
                    val startX = xOf(entry.leftPos)
                    drawRect(
                        primary.copy(alpha = if (isDarkPlot) 0.18f else 0.11f),
                        topLeft = Offset(startX, topY),
                        size = Size((px - startX).coerceAtLeast(0f), waveBottom - topY),
                    )
                    drawLine(primary, Offset(px, topY), Offset(px, waveBottom), strokeWidth = 1.8f.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(if (isDarkPlot) Color(0xFFCFD3DA) else Color(0xFF1B2430), radius = 4.5f.dp.toPx(), center = Offset(px, topY))
                    drawCircle(primary, radius = 3.dp.toPx(), center = Offset(px, topY))
                }

                // Five colored guide lines
                val ordered = OtoParam.entries.sortedBy { if (it == selectedParam) 1 else 0 }
                ordered.forEach { p ->
                    val selected = p == selectedParam
                    val isParent = annotationLocked && p == OtoParam.PREUTTERANCE
                    val color = paramColor(p)
                    val markerMs = entry.markerPosition(p)
                    // If zoom + pan moved a marker outside the viewport, omit it instead of pinning it to the edge.
                    if (markerMs < viewStart || markerMs > viewStart + visibleDur) return@forEach
                    val x = leftX + ((markerMs - viewStart) / visibleDur) * waveW
                    drawLine(
                        color = color.copy(alpha = if (selected || isParent) 1f else 0.9f),
                        start = Offset(x, topY),
                        end = Offset(x, waveBottom),
                        strokeWidth = (if (selected || isParent) 2.8f.dp else 1.4f.dp).toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color,
                        radius = (if (selected || isParent) 4.6f.dp else 2.7f.dp).toPx(),
                        center = Offset(x, topY),
                    )
                }

                // Legacy short-label chips: 左 / 先 / 重 / 固 / 右. Selected shows value too.
                val chips = OtoParam.entries.sortedBy { if (it == selectedParam) 1 else 0 }
                val occupied = mutableListOf<Rect>()
                val rowStep = 22.dp.toPx()
                val collisionPad = 2.dp.toPx()
                chips.forEach { p ->
                    val selected = p == selectedParam
                    val color = paramColor(p)
                    val markerMs = entry.markerPosition(p)
                    if (markerMs < viewStart || markerMs > viewStart + visibleDur) return@forEach
                    val x = leftX + ((markerMs - viewStart) / visibleDur) * waveW
                    val raw = entry.rawValue(p, dur)
                    val rawText = when (p) {
                        OtoParam.OVERLAP, OtoParam.CUTOFF -> OtoGeometry.formatSignedMs(raw).removeSuffix(" ms")
                        else -> OtoGeometry.formatMs(raw).removeSuffix(" ms")
                    }
                    val label = if (selected) "${p.shortLabel} $rawText" else p.shortLabel
                    val layout = textMeasurer.measure(
                        label,
                        TextStyle(
                            color = if (selected) Color.White else color,
                            fontSize = if (selected) 10.5f.sp else 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily,
                        ),
                    )
                    val padX = 6.dp.toPx()
                    val padY = 3.dp.toPx()
                    val chipW = layout.size.width + padX * 2f
                    val chipH = layout.size.height + padY * 2f
                    val cx = (x - chipW / 2f).coerceIn(leftX, (rightX - chipW).coerceAtLeast(leftX))
                    var row = 0
                    var cy = topY + 4.dp.toPx()
                    while (row < 2) {
                        val test = Rect(cx - collisionPad, cy - collisionPad, cx + chipW + collisionPad, cy + chipH + collisionPad)
                        if (occupied.none { it.overlaps(test) }) break
                        row++
                        cy = topY + 4.dp.toPx() + row * rowStep
                    }
                    occupied.add(Rect(cx, cy, cx + chipW, cy + chipH))
                    drawRoundRect(
                        color = if (selected) color else chipBgColor,
                        topLeft = Offset(cx, cy),
                        size = Size(chipW, chipH),
                        cornerRadius = CornerRadius(7.dp.toPx()),
                    )
                    if (!selected) {
                        drawRoundRect(
                            color = color.copy(alpha = 0.65f),
                            topLeft = Offset(cx, cy),
                            size = Size(chipW, chipH),
                            cornerRadius = CornerRadius(7.dp.toPx()),
                            style = Stroke(width = 0.9f.dp.toPx()),
                        )
                    }
                    drawText(layout, topLeft = Offset(cx + padX, cy + padY))
                }
            }

            if (loading || error != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDarkPlot) Color(0xE61A1E24) else Color(0xF2FFFFFF))
                        .border(1.dp, specBorderColor.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        if (loading) "读取 WAV 波形…" else error ?: "无法显示波形",
                        color = if (error != null) {
                            if (isDarkPlot) Color(0xFFFF8A80) else Color(0xFFC62828)
                        } else {
                            if (isDarkPlot) Color(0xFFCED2D8) else Color(0xFF1B2430)
                        },
                        fontSize = 12.sp,
                    )
                }
            }
        }

        // Transport row: play on the left | loop + done on the right (pinch the plot to zoom)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (hasAudio) primary else primary.copy(alpha = 0.38f))
                    .clickable(enabled = hasAudio, onClick = onPlayOrStop),
                contentAlignment = Alignment.Center,
            ) {
                MiuixSymbolIcon(
                    symbol = if (isPlaying) MiuixIcons.Symbol.Pause else MiuixIcons.Symbol.Play,
                    contentDescription = if (isPlaying) "暂停" else "播放",
                    modifier = Modifier.size(if (isPlaying) 16.dp else 18.dp),
                    tint = Color.White,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (loopPlayback) primary.copy(alpha = 0.11f) else colors.surfaceContainerHigh)
                        .clickable(enabled = hasAudio, onClick = onToggleLoop)
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (loopPlayback) "循环开" else "循环关",
                        fontSize = 12.5f.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (loopPlayback) primary else muted.copy(alpha = if (hasAudio) 1f else 0.45f),
                    )
                }
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (entry.done) primary else colors.surfaceContainerHigh)
                        .clickable(onClick = onToggleDone)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (entry.done) "已完成" else "完成",
                        fontSize = 12.5f.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (entry.done) Color.White else ink,
                    )
                }
            }
        }
    }
}

@Composable
private fun CollapsedParamCard(
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    AppCard(modifier = modifier, insidePadding = 10.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onExpand)
                .padding(horizontal = 2.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "原音设定参数",
                fontSize = 13.5f.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
            )
            Spacer(Modifier.weight(1f))
            Text("已折叠", fontSize = 10.sp, color = colors.onSurfaceVariantSummary)
            Spacer(Modifier.width(6.dp))
            Text(
                "展开 ▾",
                color = colors.primary,
                fontSize = 11.5f.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun LegacyParamPanel(
    entry: OtoEntry,
    durationMs: Float,
    selected: OtoParam,
    stepMs: Int,
    onSelect: (OtoParam) -> Unit,
    onStepParam: (OtoParam, Float) -> Unit,
    onExactInput: (OtoParam) -> Unit,
    onReset: (OtoParam) -> Unit,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    compact: Boolean = false,
    fillHeight: Boolean = false,
    onCollapse: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val ink = colors.onSurface
    val muted = colors.onSurfaceVariantSummary
    val order = listOf(OtoParam.LEFT, OtoParam.PREUTTERANCE, OtoParam.OVERLAP, OtoParam.FIXED, OtoParam.CUTOFF)
    AppCard(modifier = modifier, insidePadding = if (compact) 10.dp else 15.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = if (compact) 0.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "原音设定参数",
                fontSize = if (compact) 13.5f.sp else 15.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
            )
            Spacer(Modifier.weight(1f))
            if (onCollapse != null) {
                Text(
                    "收起 ▴",
                    color = colors.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primary.copy(alpha = 0.10f))
                        .clickable(onClick = onCollapse)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                if (locked) "锁定 · 先行发声父级" else "步进 ${stepMs} ms",
                fontSize = if (compact) 10.sp else 11.sp,
                fontWeight = if (locked) FontWeight.Bold else FontWeight.Normal,
                color = if (locked) colors.primary else muted,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(if (compact) 5.dp else 8.dp))
        order.forEachIndexed { idx, p ->
            val active = p == selected
            val editable = !locked || p == OtoParam.PREUTTERANCE
            val color = paramColor(p)
            val raw = entry.rawValue(p, durationMs)
            val rawText = when (p) {
                OtoParam.OVERLAP, OtoParam.CUTOFF -> OtoGeometry.formatSignedMs(raw).removeSuffix(" ms")
                else -> OtoGeometry.formatMs(raw).removeSuffix(" ms")
            }
            val rowShape = RoundedCornerShape(if (compact) 12.dp else 14.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillHeight) Modifier.weight(1f) else Modifier.height(if (compact) 34.dp else 42.dp))
                    .clip(rowShape)
                    .background(if (active) color.copy(alpha = 0.08f) else Color.Transparent)
                    .border(1.dp, if (active) color.copy(alpha = 0.42f) else Color.Transparent, rowShape)
                    .clickable { onSelect(p) }
                    .padding(horizontal = if (compact) 6.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 24.dp else 28.dp)
                        .pointerInput(p) {
                            detectTapGestures(
                                onTap = { onSelect(p) },
                                onDoubleTap = { onReset(p) },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(if (compact) 8.dp else 10.dp)
                            .clip(CircleShape)
                            .background(color.copy(alpha = if (editable) 1f else 0.35f)),
                    )
                }
                Spacer(Modifier.width(1.dp))
                Text(
                    p.title,
                    modifier = Modifier.width(if (compact) 52.dp else 56.dp),
                    fontSize = if (compact) 12.5f.sp else 14.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (editable) ink else muted.copy(alpha = 0.55f),
                    maxLines = 1,
                )
                Spacer(Modifier.width(if (compact) 2.dp else 4.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(if (compact) 28.dp else 32.dp)
                        .clip(RoundedCornerShape(if (compact) 8.dp else 10.dp))
                        .background(colors.surfaceContainerHigh)
                        .border(
                            1.dp,
                            if (active && editable) color.copy(alpha = 0.5f) else Color.Transparent,
                            RoundedCornerShape(if (compact) 8.dp else 10.dp),
                        )
                        .clickable(enabled = editable) { onExactInput(p) }
                        .padding(horizontal = if (compact) 8.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        rawText,
                        fontSize = if (compact) 13.5f.sp else 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (active && editable) color else ink.copy(alpha = if (editable) 1f else 0.5f),
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(if (compact) 3.dp else 5.dp))
                Text(
                    "ms",
                    modifier = Modifier.width(if (compact) 20.dp else 22.dp),
                    fontSize = if (compact) 10.sp else 11.sp,
                    color = muted.copy(alpha = if (editable) 1f else 0.5f),
                )
                Spacer(Modifier.width(if (compact) 2.dp else 3.dp))
                LegacyStepButton("－", enabled = editable, size = if (compact) 28.dp else 32.dp) { onStepParam(p, -1f) }
                Spacer(Modifier.width(if (compact) 3.dp else 5.dp))
                LegacyStepButton("＋", enabled = editable, size = if (compact) 28.dp else 32.dp) { onStepParam(p, 1f) }
            }
            if (idx != order.lastIndex) Spacer(Modifier.height(if (compact) 3.dp else 4.dp))
        }
    }
}

@Composable
private fun ExportOptionRow(
    title: String,
    summary: String,
    accent: Color,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainer)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                Text("…", color = accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            } else {
                Icon(
                    imageVector = MiuixIcons.Symbol.Share.toImageVector(),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = accent,
                )
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(if (busy) "正在生成…" else title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(summary, fontSize = 11.sp, lineHeight = 15.sp, color = colors.onSurfaceVariantSummary)
        }
        Spacer(Modifier.width(6.dp))
        Text("→", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}