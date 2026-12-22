package com.utau.otomobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utau.otomobile.core.OtoEncoding
import com.utau.otomobile.data.AppSettings
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SettingsScreen(
    settings: AppSettings,
    projectCount: Int,
    onSettingsChange: (AppSettings) -> Unit,
    onOpenUrl: (String) -> Unit,
    onPickBackground: () -> Unit = {},
    onClearBackground: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    var showColorPicker by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxSize()) {
    val wideLayout = useLandscapeLayout(maxWidth, maxHeight)
    var activeCategory by remember { mutableIntStateOf(0) }
    val tabletCategories = listOf(
        "外观与阅读" to "主题、字体与背景图",
        "标注编辑" to "拖动步进与播放行为",
        "oto.ini 与编码" to "导出与导入编码",
        "关于与数据" to "版本、字体与开源许可",
    )
    Row(modifier = Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 14.dp)) {
        if (wideLayout) {
            // Tablet / landscape: category list stays on the left (above the docked bottom-left nav).
            Column(
                modifier = Modifier.width(240.dp).fillMaxHeight().padding(bottom = 116.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PageTitle(
                    title = "设置",
                    subtitle = "左侧分类 · 右侧调整",
                    icon = FilledSettingsIcon,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(2.dp))
                tabletCategories.forEachIndexed { index, (title, subtitle) ->
                    val selected = activeCategory == index
                    val shape = RoundedCornerShape(16.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(if (selected) colors.primary.copy(alpha = 0.14f) else colors.surfaceContainerHigh)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) colors.primary.copy(alpha = 0.55f) else colors.outline.copy(alpha = 0.35f),
                                shape = shape,
                            )
                            .clickable { activeCategory = index }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Column {
                            Text(
                                title,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (selected) colors.primary else colors.onSurface,
                            )
                            Spacer(Modifier.height(2.dp))
                            MutedText(subtitle, fontSize = 11)
                        }
                    }
                }
            }
            Spacer(Modifier.width(18.dp))
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(start = 0.dp, end = 0.dp, top = 0.dp, bottom = if (wideLayout) 32.dp else 118.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        if (!wideLayout) {
            item(key = "settings_header") {
                PageTitle(
                    title = "设置",
                    subtitle = "调整工作台外观、标注编辑、导出兼容性与教程阅读体验",
                    icon = FilledSettingsIcon,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (!wideLayout || activeCategory == 0) {
        item(key = "appearance") {
            Column {
                Text("外观与阅读", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurfaceVariantSummary)
                Spacer(Modifier.height(8.dp))
                AppCard(Modifier.fillMaxWidth(), insidePadding = 16.dp) {
                    SettingBlockTitle("主题模式", "跟随系统时会自动切换浅色与深色 Miuix 配色")
                    Spacer(Modifier.height(10.dp))
                    OptionChips(
                        options = listOf("系统", "浅色", "深色"),
                        selectedIndex = settings.themeMode,
                        onSelect = { onSettingsChange(settings.copy(themeMode = it)) },
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.dividerLine))
                    Spacer(Modifier.height(14.dp))
                    SettingBlockTitle("主题色", "选择预设色，或自定义 HSV 主题色；按钮、进度条与选中态会同步换色")
                    Spacer(Modifier.height(10.dp))
                    val presets = listOf(
                        0,
                        0xFF3B82F6.toInt(),
                        0xFF8B5CF6.toInt(),
                        0xFFEC4899.toInt(),
                        0xFF10B981.toInt(),
                        0xFFF59E0B.toInt(),
                        0xFFEF4444.toInt(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            presets.forEach { argb ->
                                val swatch = if (argb == 0) Color(0xFF2F6BFF) else Color(argb)
                                val selected = settings.accentColor == argb
                                Box(
                                    Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) colors.onSurface else colors.outline.copy(alpha = 0.35f),
                                            shape = CircleShape,
                                        )
                                        .clickable { onSettingsChange(settings.copy(accentColor = argb)) },
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        val isCustom = settings.accentColor != 0 && settings.accentColor !in presets
                        SoftPillButton(
                            text = "自定义",
                            onClick = { showColorPicker = true },
                            selected = isCustom,
                            height = 34.dp,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("冲淡指数", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${(settings.accentDilution * 100f).roundToInt()}%",
                            fontSize = 12.sp,
                            color = colors.onSurfaceVariantSummary,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    MutedText("纯色不会被降明度；数值越大越向白色冲淡、颜色越淡，越小越接近所选原色。", fontSize = 11)
                    Slider(
                        settings.accentDilution,
                        { onSettingsChange(settings.copy(accentDilution = it.coerceIn(0f, 1f))) },
                        Modifier.fillMaxWidth(),
                        true,
                        0f..1f,
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.dividerLine))
                    Spacer(Modifier.height(14.dp))
                    SettingBlockTitle("自定义背景图", "导入后可先裁剪再应用；卡片、输入框与面板会自动变成半透明")
                    Spacer(Modifier.height(10.dp))
                    val backgroundImage = LocalBackgroundBitmap.current
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(68.dp)
                                .height(88.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceContainerHigh)
                                .border(1.dp, colors.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (backgroundImage != null) {
                                Image(
                                    bitmap = backgroundImage,
                                    contentDescription = "当前背景图预览",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                MutedText("无背景", fontSize = 10)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            MutedText(
                                if (backgroundImage != null) "已应用自定义背景 · 组件已半透明显示"
                                else "当前使用默认背景；支持 JPG、PNG、WebP",
                                fontSize = 11,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SoftPillButton(
                                    text = if (backgroundImage != null) "更换图片" else "选择图片",
                                    onClick = onPickBackground,
                                    modifier = Modifier.weight(1f),
                                    height = 34.dp,
                                )
                                if (backgroundImage != null) {
                                    SoftPillButton(
                                        text = "移除",
                                        onClick = onClearBackground,
                                        modifier = Modifier.weight(1f),
                                        height = 34.dp,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.dividerLine))
                    Spacer(Modifier.height(14.dp))
                    SettingBlockTitle("教程正文字号", "阅读教程页时也可以用右上角「Aa」快速切换")
                    Spacer(Modifier.height(10.dp))
                    val scales = listOf(0.9f, 1.0f, 1.15f, 1.3f)
                    OptionChips(
                        options = listOf("小", "标准", "大", "特大"),
                        selectedIndex = scales.indexOfFirst { kotlin.math.abs(it - settings.readerTextScale) < 0.03f }.coerceAtLeast(1),
                        onSelect = { onSettingsChange(settings.copy(readerTextScale = scales[it])) },
                    )
                }
            }
        }

        }

        if (!wideLayout || activeCategory == 1) {
        item(key = "editing") {
            Column {
                Text("标注编辑", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurfaceVariantSummary)
                Spacer(Modifier.height(8.dp))
                AppCard(Modifier.fillMaxWidth(), insidePadding = 16.dp) {
                    SettingBlockTitle("拖动步进", "在波形上拖动参数线时的吸附精度")
                    Spacer(Modifier.height(10.dp))
                    val steps = listOf(1, 5, 10)
                    OptionChips(
                        options = listOf("1 ms", "5 ms", "10 ms"),
                        selectedIndex = steps.indexOf(settings.dragStepMs).coerceAtLeast(0),
                        onSelect = { onSettingsChange(settings.copy(dragStepMs = steps[it])) },
                    )
                    Spacer(Modifier.height(8.dp))
                    ToggleRow(
                        title = "允许负重叠",
                        summary = "对应 oto 中 overlap < 0；条目会从 offset 左侧开始，适合部分 VCV / 连续音",
                        checked = settings.allowNegativeOverlap,
                        onCheckedChange = { onSettingsChange(settings.copy(allowNegativeOverlap = it)) },
                    )
                    ToggleRow(
                        title = "试听循环",
                        summary = "进入编辑器后默认循环播放当前条目的截取片段",
                        checked = settings.loopPlayback,
                        onCheckedChange = { onSettingsChange(settings.copy(loopPlayback = it)) },
                    )
                    ToggleRow(
                        title = "自动标记完成",
                        summary = "切换条目时，自动把刚调整过的条目记为已完成",
                        checked = settings.autoMarkDone,
                        onCheckedChange = { onSettingsChange(settings.copy(autoMarkDone = it)) },
                        last = true,
                    )
                }
            }
        }

        }

        if (!wideLayout || activeCategory == 2) {
        item(key = "encoding") {
            Column {
                Text("oto.ini 与编码", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurfaceVariantSummary)
                Spacer(Modifier.height(8.dp))
                AppCard(Modifier.fillMaxWidth(), insidePadding = 16.dp) {
                    SettingBlockTitle("默认导出编码", "导入新工程时使用；Shift_JIS 对 Windows 版 UTAU 兼容最好")
                    Spacer(Modifier.height(10.dp))
                    val encs = listOf(OtoEncoding.SHIFT_JIS, OtoEncoding.UTF8, OtoEncoding.GBK)
                    OptionChips(
                        options = listOf("Shift_JIS", "UTF-8", "GBK"),
                        selectedIndex = encs.indexOf(settings.defaultEncoding).coerceAtLeast(0),
                        onSelect = { onSettingsChange(settings.copy(defaultEncoding = encs[it])) },
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.dividerLine))
                    Spacer(Modifier.height(14.dp))
                    SettingBlockTitle("导入 oto.ini 编码", "导入已有音源文件夹时使用；自动识别支持 UTF-8 / Shift_JIS / GBK")
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OtoEncoding.choices.forEach { enc ->
                            SoftPillButton(
                                text = enc,
                                onClick = { onSettingsChange(settings.copy(importEncoding = enc)) },
                                selected = settings.importEncoding == enc,
                                height = 34.dp,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    MutedText("导入已有 oto.ini 时保留原文件编码；其余情况使用这里的默认导出编码。", fontSize = 11)
                }
            }
        }

        }

        if (!wideLayout || activeCategory == 3) {
        item(key = "about") {
            Column {
                Text("关于与数据", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurfaceVariantSummary)
                Spacer(Modifier.height(8.dp))
                AppCard(Modifier.fillMaxWidth(), insidePadding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.width(4.dp).height(44.dp).clip(RoundedCornerShape(2.dp)).background(colors.primary),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Clabeler", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(2.dp))
                            MutedText("v1.1 · 手机端 UTAU 原音设定工作台", fontSize = 11)
                        }
                        CountBadge("$projectCount 个工程", colors.primary)
                    }
                    Spacer(Modifier.height(14.dp))
                    AboutLine("工程格式", "CLB（project.clb + samples，可导入/导出单文件 .clb 包）")
                    AboutLine("标注核心", "按 vLabeler 的 oto-plus.default 规则用 Kotlin 重写")
                    AboutLine("界面组件", "Miuix 0.9.5-rc06 · HyperOS 风格 Compose 组件")
                    AboutLine("界面字体", "HarmonyOS Sans SC · 华为 · 遵循 HarmonyOS Sans 字体许可")
                    AboutLine("教程全文", "UTAU 新手课 · 5 章 12 篇自研解析（配视频，作者 鹿群青_滚木版）")
                    AboutLine("开源许可", "Apache License 2.0 · 见仓库 LICENSE 与 NOTICE")
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftPillButton(
                            text = "vLabeler 源码",
                            onClick = { onOpenUrl("https://github.com/sdercolin/vlabeler") },
                            modifier = Modifier.weight(1f),
                            height = 36.dp,
                        )
                        SoftPillButton(
                            text = "UTAU 新手课",
                            onClick = { onOpenUrl("https://www.bilibili.com/video/BV1pjCZzfEZF") },
                            modifier = Modifier.weight(1f),
                            height = 36.dp,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    MutedText("所有工程、音频与标注都保存在应用私有目录，不上传网络。卸载应用会清除本地工程，请先导出 .clb 或 ZIP。", fontSize = 11)
                }
            }
        }
        }
    }
    }
    if (showColorPicker) {
        ColorPickerDialog(
            initialColor = Color(if (settings.accentColor != 0) settings.accentColor else colors.primary.toArgb()),
            onDismiss = { showColorPicker = false },
            onConfirm = { picked ->
                onSettingsChange(settings.copy(accentColor = picked.toArgb()))
                showColorPicker = false
            },
        )
    }
    }
}

@Composable
private fun BoxScope.ColorPickerDialog(
    initialColor: Color,
    onDismiss: () -> Unit,
    onConfirm: (Color) -> Unit,
) {
    val (h0, s0, v0) = colorToHsv(initialColor)
    var hue by remember { mutableFloatStateOf(h0) }
    var sat by remember { mutableFloatStateOf(s0) }
    var value by remember { mutableFloatStateOf(v0) }
    val picked = hsvColor(hue, sat, value)
    val outline = MiuixTheme.colorScheme.outline.copy(alpha = 0.32f)
    val previewShape = RoundedCornerShape(8.dp)

    ModalOverlay(onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("颜色", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(58.dp, 30.dp)
                    .clip(previewShape)
                    .background(picked)
                    .border(1.dp, outline, previewShape),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(34.dp, 30.dp)
                    .clip(previewShape)
                    .background(Color.White)
                    .border(1.dp, outline, previewShape),
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(226.dp)) {
                // Hue ring (red left, green top, cyan right, purple bottom), matching the reference picker.
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            fun updateHue(pos: Offset) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val dx = pos.x - cx
                                val dy = pos.y - cy
                                if (dx * dx + dy * dy < 1f) return
                                val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                hue = ((deg - 180f) % 360f + 360f) % 360f
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                updateHue(down.position)
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    updateHue(change.position)
                                    change.consume()
                                }
                            }
                        },
                ) {
                    val stroke = 34.dp.toPx()
                    val radius = (size.minDimension - stroke) / 2f
                    val c = center
                    drawArc(
                        // Canvas angle = hue + 180°: left red, top green, right cyan, bottom purple.
                        brush = Brush.sweepGradient(hueRingSweepColors()),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Butt),
                    )
                    val rad = Math.toRadians((180f + hue).toDouble())
                    val px = c.x + radius * cos(rad).toFloat()
                    val py = c.y + radius * sin(rad).toFloat()
                    drawCircle(Color.Black.copy(alpha = 0.25f), radius = stroke * 0.46f, center = Offset(px, py))
                    drawCircle(Color.White, radius = stroke * 0.43f, center = Offset(px, py))
                    drawCircle(hsvColor(hue, 1f, 1f), radius = stroke * 0.31f, center = Offset(px, py))
                }
                // Inner saturation/value square; horizontal = saturation, vertical = value.
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(106.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.White, hsvColor(hue, 1f, 1f)),
                            ),
                        )
                        .pointerInput(Unit) {
                            fun updateSv(pos: Offset) {
                                sat = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                value = (1f - pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                updateSv(down.position)
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    updateSv(change.position)
                                    change.consume()
                                }
                            }
                        },
                ) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))),
                    )
                    Canvas(Modifier.fillMaxSize()) {
                        val cx = sat * size.width
                        val cy = (1f - value) * size.height
                        val point = Offset(cx, cy)
                        drawCircle(Color.Black.copy(alpha = 0.35f), radius = 8.5.dp.toPx(), center = point)
                        drawCircle(Color.White, radius = 7.5.dp.toPx(), center = point)
                        drawCircle(Color.White.copy(alpha = 0.25f), radius = 5.5.dp.toPx(), center = point, style = Stroke(1.dp.toPx()))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        HsvChannelRow(
            label = "H",
            valueText = "${hue.roundToInt()}",
            fraction = hue / 360f,
            trackBrush = Brush.horizontalGradient(hueRingColors()),
            thumbColor = picked,
            onChange = { hue = (it * 360f).coerceIn(0f, 359.9f) },
        )
        HsvChannelRow(
            label = "S",
            valueText = "${(sat * 100f).roundToInt()}",
            fraction = sat,
            trackBrush = Brush.horizontalGradient(listOf(hsvColor(hue, 0f, value), hsvColor(hue, 1f, value))),
            thumbColor = picked,
            onChange = { sat = it.coerceIn(0f, 1f) },
        )
        HsvChannelRow(
            label = "V",
            valueText = "${(value * 100f).roundToInt()}",
            fraction = value,
            trackBrush = Brush.horizontalGradient(listOf(Color.Black, hsvColor(hue, sat, 1f))),
            thumbColor = picked,
            onChange = { value = it.coerceIn(0f, 1f) },
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillActionButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                container = MiuixTheme.colorScheme.surfaceContainerHigh,
                contentColor = MiuixTheme.colorScheme.onSurface,
            )
            PillActionButton(
                text = "应用主题色",
                onClick = { onConfirm(picked) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HsvChannelRow(
    label: String,
    valueText: String,
    fraction: Float,
    trackBrush: Brush,
    thumbColor: Color,
    onChange: (Float) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = colors.onSurfaceVariantSummary,
            modifier = Modifier.width(22.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
                .pointerInput(Unit) {
                    fun update(pos: Offset) {
                        onChange((pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        update(down.position)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            update(change.position)
                            change.consume()
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(trackBrush),
            )
            Canvas(Modifier.matchParentSize()) {
                val inset = 9.dp.toPx()
                val usable = (size.width - inset * 2f).coerceAtLeast(1f)
                val cx = inset + usable * fraction.coerceIn(0f, 1f)
                val cy = size.height / 2f
                val center = Offset(cx, cy)
                drawCircle(Color.Black.copy(alpha = 0.20f), radius = 9.dp.toPx(), center = Offset(cx, cy + 1.dp.toPx()))
                drawCircle(Color.White, radius = 9.dp.toPx(), center = center)
                drawCircle(thumbColor, radius = 6.5.dp.toPx(), center = center)
                drawCircle(Color.Black.copy(alpha = 0.12f), radius = 9.dp.toPx(), center = center, style = Stroke(1.dp.toPx()))
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = valueText,
            fontSize = 12.sp,
            color = colors.onSurfaceVariantSummary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(32.dp),
        )
    }
}

private fun colorToHsv(color: Color): Triple<Float, Float, Float> {
    val argb = color.toArgb()
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val mx = maxOf(r, g, b)
    val mn = minOf(r, g, b)
    val d = mx - mn
    val h = when {
        d == 0f -> 0f
        mx == r -> 60f * (((g - b) / d) % 6f)
        mx == g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }
    return Triple(((h % 360f) + 360f) % 360f, if (mx == 0f) 0f else d / mx, mx)
}

private fun hsvColor(h: Float, s: Float, v: Float): Color {
    val hue = ((h % 360f) + 360f) % 360f
    val hh = hue / 60f
    val c = v * s
    val x = c * (1f - abs(hh % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when (hh.toInt()) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(r1 + m, g1 + m, b1 + m, 1f)
}

private fun hueRingColors(): List<Color> = listOf(
    hsvColor(0f, 1f, 1f),
    hsvColor(60f, 1f, 1f),
    hsvColor(120f, 1f, 1f),
    hsvColor(180f, 1f, 1f),
    hsvColor(240f, 1f, 1f),
    hsvColor(300f, 1f, 1f),
    hsvColor(360f, 1f, 1f),
)

/** Sweep gradient ordered for the ring's -180° hue offset (red at left, cyan at right). */
private fun hueRingSweepColors(): List<Color> = listOf(
    hsvColor(180f, 1f, 1f),
    hsvColor(240f, 1f, 1f),
    hsvColor(300f, 1f, 1f),
    hsvColor(360f, 1f, 1f),
    hsvColor(60f, 1f, 1f),
    hsvColor(120f, 1f, 1f),
    hsvColor(180f, 1f, 1f),
)

@Composable
private fun SettingBlockTitle(title: String, summary: String) {
    Text(title, fontSize = 14.5f.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(3.dp))
    MutedText(summary, fontSize = 11)
}

@Composable
private fun OptionChips(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEachIndexed { i, label ->
            SoftPillButton(
                text = label,
                onClick = { onSelect(i) },
                selected = i == selectedIndex,
                modifier = Modifier.weight(1f),
                height = 36.dp,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    last: Boolean = false,
) {
    Column {
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(MiuixTheme.colorScheme.dividerLine))
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 14.5f.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                MutedText(summary, fontSize = 11)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
        if (last) Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun AboutLine(label: String, value: String) {
    Row(Modifier.padding(vertical = 5.dp)) {
        Text(label, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.width(68.dp))
        Text(value, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), lineHeight = 18.sp)
    }
}