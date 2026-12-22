package com.utau.otomobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utau.otomobile.core.ProjectSource
import com.utau.otomobile.core.ProjectSummary
import com.utau.otomobile.platform.TimeFormat
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.sin

fun sourceColor(source: ProjectSource): Color = when (source) {
    ProjectSource.DEMO -> Color(0xFF7C5CFF)
    ProjectSource.FOLDER -> Color(0xFF2F6BFF)
    ProjectSource.WAV -> Color(0xFF12A594)
}

@Composable
fun HomeScreen(
    projects: List<ProjectSummary>,
    onImportFolder: () -> Unit,
    onPickZip: () -> Unit,
    onOpenClb: () -> Unit,
    onOpenDemo: () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenTutorial: () -> Unit = {},
    onImportRequest: (() -> Unit)? = null,
    brandIcon: Painter? = null,
) {
    val totalEntries = projects.sumOf { it.entryCount }
    val doneEntries = projects.sumOf { it.doneCount }
    val now = System.currentTimeMillis()
    BoxWithConstraints(modifier.fillMaxSize()) {
    if (useLandscapeLayout(maxWidth, maxHeight)) {
        HomeTabletLayout(
            projects = projects,
            now = now,
            onImportFolder = onImportFolder,
            onPickZip = onPickZip,
            onOpenDemo = onOpenDemo,
            onImportRequest = onImportRequest,
            onOpenProject = onOpenProject,
            onOpenHistory = onOpenHistory,
            onOpenTutorial = onOpenTutorial,
            brandIcon = brandIcon,
        )
    } else {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 14.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "brand") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandAppIcon(Modifier.size(34.dp), painter = brandIcon)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Clabeler", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2f.sp)
                    Text("UTAU 手机标注工作台", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                CountBadge("v1.1 · CLB", MiuixTheme.colorScheme.primary)
            }
        }

        item(key = "hero") {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.linearGradient(
                                heroPalette(LocalThemeAccent.current ?: MiuixTheme.colorScheme.primary),
                                start = Offset.Zero,
                                end = Offset.Infinite,
                            ),
                        ),
                ) {
                    HeroWaveBackdrop(Modifier.matchParentSize())
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                            ) {
                                Text("UTAU oto · 原音设定", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "把每个音素，\n放在该在的位置。",
                            color = Color.White,
                            fontSize = 27.sp,
                            lineHeight = 35.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.height(9.dp))
                        Text(
                            "在波形上拖动五条参数线，随手续听，导出标准 oto.ini。",
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.fillMaxWidth(0.88f),
                        )
                        Spacer(Modifier.height(20.dp))
                        PillActionButton(
                            text = "导入",
                            onClick = { (onImportRequest ?: onImportFolder)() },
                            modifier = Modifier.fillMaxWidth(),
                            icon = MiuixIcons.Symbol.Folder.toImageVector(),
                            container = Color.White,
                            contentColor = MiuixTheme.colorScheme.primary,
                            height = 44.dp,
                        )
                    }
                }
                Spacer(Modifier.height(11.dp))
                SoftPillButton(
                    text = "试用示例工程",
                    onClick = onOpenDemo,
                    modifier = Modifier.fillMaxWidth(),
                    leading = { MiuixSymbolIcon(MiuixIcons.Symbol.Folder, null, Modifier.size(15.dp)) },
                )
            }
        }

        item(key = "history_header") {
            SectionHeader(
                title = "历史工程",
                subtitle = if (projects.isEmpty()) "打开的工程会自动保存在这里" else "最近编辑的 ${minOf(projects.size, 3)} 个工程",
                actionLabel = if (projects.isNotEmpty()) "全部历史" else null,
                onAction = onOpenHistory,
            )
        }

        if (projects.isEmpty()) {
            item(key = "history_empty") {
                AppCard(
                    modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                    onClick = onOpenDemo,
                    insidePadding = 20.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(46.dp).clip(CircleShape).background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixSymbolIcon(MiuixIcons.Symbol.Folder, null, Modifier.size(22.dp), MiuixTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("从示例音源开始", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(3.dp))
                            MutedText("4 个合成 WAV、6 条标注，点一下就能体验完整流程。")
                        }
                        Text("→", color = MiuixTheme.colorScheme.primary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            items(projects.take(3).size, key = { "recent_${projects[it].id}" }) { index ->
                val p = projects[index]
                ProjectCard(
                    summary = p,
                    now = now,
                    onClick = { onOpenProject(p.id) },
                    modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                )
            }
        }


    }
    }
    }
}

@Composable
private fun HomeTabletLayout(
    projects: List<ProjectSummary>,
    now: Long,
    onImportFolder: () -> Unit,
    onPickZip: () -> Unit,
    onOpenDemo: () -> Unit,
    onImportRequest: (() -> Unit)? = null,
    onOpenProject: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenTutorial: () -> Unit,
    brandIcon: Painter? = null,
) {
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Left: brand + main hero action card.
        Column(
            modifier = Modifier
                .weight(1.06f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 96.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BrandAppIcon(Modifier.size(36.dp), painter = brandIcon)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Clabeler", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2f.sp)
                    Text("UTAU 手机标注工作台", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                CountBadge("v1.1 · CLB", MiuixTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            heroPalette(LocalThemeAccent.current ?: MiuixTheme.colorScheme.primary),
                            start = Offset.Zero,
                            end = Offset.Infinite,
                        ),
                    ),
            ) {
                HeroWaveBackdrop(Modifier.matchParentSize())
                Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 22.dp)) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text("UTAU oto · 原音设定", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "把每个音素，\n放在该在的位置。",
                        color = Color.White,
                        fontSize = 29.sp,
                        lineHeight = 37.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(9.dp))
                    Text(
                        "在波形上拖动五条参数线，随手续听，导出标准 oto.ini。",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.fillMaxWidth(0.9f),
                    )
                    Spacer(Modifier.height(22.dp))
                    PillActionButton(
                        text = "导入",
                        onClick = { (onImportRequest ?: onImportFolder)() },
                        modifier = Modifier.fillMaxWidth(),
                        icon = MiuixIcons.Symbol.Folder.toImageVector(),
                        container = Color.White,
                        contentColor = MiuixTheme.colorScheme.primary,
                        height = 44.dp,
                    )
                }
            }
            Spacer(Modifier.height(11.dp))
            SoftPillButton(
                text = "试用示例工程",
                onClick = onOpenDemo,
                modifier = Modifier.fillMaxWidth(),
                leading = { MiuixSymbolIcon(MiuixIcons.Symbol.Folder, null, Modifier.size(15.dp)) },
            )
            Spacer(Modifier.height(14.dp))
            // Tablet-only quick tutorial hint under the left main card.
            QuickTutorialHint(onOpenTutorial)
        }

        // Light vertical divider separating the left hero area from the recent projects column.
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
        )

        // Right: compact/coarse project overview cards.
        Column(
            modifier = Modifier.weight(0.94f).fillMaxHeight().padding(bottom = 24.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "最近工程",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    MutedText(
                        if (projects.isEmpty()) "打开的工程会自动保存在这里" else "最近编辑的 ${minOf(projects.size, 3)} 个工程 · 工程概览",
                        fontSize = 11,
                    )
                }
                if (projects.isNotEmpty()) {
                    Text(
                        "全部历史 →",
                        color = MiuixTheme.colorScheme.primary,
                        fontSize = 12.5f.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpenHistory).padding(8.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (projects.isEmpty()) {
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenDemo,
                    insidePadding = 18.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            MiuixSymbolIcon(MiuixIcons.Symbol.Folder, null, Modifier.size(20.dp), MiuixTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("从示例音源开始", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            MutedText("4 个合成 WAV、6 条标注，点一下就能体验完整流程。", fontSize = 11)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    items(projects.take(3), key = { "tablet_recent_${it.id}" }) { summary ->
                        OverviewProjectCard(
                            summary = summary,
                            now = now,
                            onClick = { onOpenProject(summary.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTutorialHint(onOpenTutorial: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenTutorial,
        insidePadding = 15.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(colors.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Symbol.Book.toImageVector(),
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = colors.primary,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("快捷教程 · 三步完成原音设定", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                Spacer(Modifier.height(2.dp))
                MutedText("第一次使用？跟着示例走一遍就会了。", fontSize = 11)
            }
            Spacer(Modifier.width(8.dp))
            Text("查看 →", color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(11.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            QuickStepChip("1", "导入音源", Modifier.weight(1f))
            QuickStepChip("2", "拖动五条标注线", Modifier.weight(1.25f))
            QuickStepChip("3", "导出 oto.ini", Modifier.weight(1f))
        }
    }
}

@Composable
private fun QuickStepChip(step: String, label: String, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(colors.surfaceContainerHigh)
            .padding(horizontal = 7.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(19.dp).clip(CircleShape).background(colors.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(step, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.primary)
        }
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OverviewProjectCard(
    summary: ProjectSummary,
    now: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = sourceColor(summary.sourceType)
    AppCard(modifier = modifier.fillMaxWidth(), onClick = onClick, insidePadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(19.dp)) {
                    for (i in 0..3) {
                        val x = size.width * (0.14f + i * 0.24f)
                        val half = size.height * (0.16f + (i % 2) * 0.22f)
                        drawLine(accent, Offset(x, size.height / 2 - half), Offset(x, size.height / 2 + half), strokeWidth = 2.4f.dp.toPx())
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        summary.name,
                        fontSize = 14.5f.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    CountBadge(summary.sourceType.label, accent)
                }
                Spacer(Modifier.height(3.dp))
                MutedText(
                    "${summary.sampleCount} 个 WAV · ${summary.entryCount} 条标注 · 已完成 ${summary.doneCount} 条",
                    fontSize = 11,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinearProgressBar(summary.progress, Modifier.weight(1f), color = accent)
            Spacer(Modifier.width(9.dp))
            Text(
                "${(summary.progress * 100).toInt()}%",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MutedText(TimeFormat.relative(now, summary.updatedAt), fontSize = 10)
            Spacer(Modifier.weight(1f))
            Text("继续标注 →", color = accent, fontSize = 11.5f.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StatDivider() {
    Box(
        Modifier
            .padding(horizontal = 12.dp)
            .width(1.dp)
            .height(30.dp)
            .background(MiuixTheme.colorScheme.dividerLine),
    )
}

@Composable
private fun HeroWaveBackdrop(modifier: Modifier = Modifier) {
    val accent = MiuixTheme.colorScheme.primary
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.4f.dp.toPx())
        for (layer in 0..3) {
            val path = Path()
            val baseY = h * (0.24f + layer * 0.14f)
            val amp = h * (0.06f + layer * 0.016f)
            var x = 0f
            while (x <= w) {
                val t = x / w
                val y = (baseY + sin(t * PI * 5.2 + layer * 1.15) * amp * (0.45f + t * 0.7f)).toFloat()
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 5.dp.toPx()
            }
            drawPath(path, Color.White.copy(alpha = 0.07f + layer * 0.012f), style = stroke)
        }
        drawCircle(Color.White.copy(alpha = 0.06f), radius = w * 0.32f, center = Offset(w * 0.95f, h * 0.12f))
        drawCircle(lerp(accent, Color.White, 0.32f).copy(alpha = 0.14f), radius = w * 0.20f, center = Offset(w * 0.84f, h * 0.90f))
    }
}

@Composable
fun ProjectCard(
    summary: ProjectSummary,
    now: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val accent = sourceColor(summary.sourceType)
    AppCard(
        modifier = modifier,
        onClick = onClick,
        insidePadding = 16.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CountBadge(summary.sourceType.label, accent)
            Spacer(Modifier.width(8.dp))
            Text(
                text = TimeFormat.relative(now, summary.updatedAt),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) trailing() else Text("继续标注 →", color = MiuixTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(11.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(22.dp)) {
                    val c = accent
                    for (i in 0..3) {
                        val x = size.width * (0.14f + i * 0.24f)
                        val half = size.height * (0.16f + (i % 2) * 0.22f)
                        drawLine(c, Offset(x, size.height / 2 - half), Offset(x, size.height / 2 + half), strokeWidth = 2.6f.dp.toPx())
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(summary.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                MutedText(
                    "${summary.sampleCount} 个 WAV · ${summary.entryCount} 条标注" +
                        if (summary.sourceType == ProjectSource.FOLDER && summary.folderName.isNotBlank()) " · ${summary.folderName}" else "",
                    fontSize = 11,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinearProgressBar(summary.progress, Modifier.weight(1f), color = accent)
            Spacer(Modifier.width(10.dp))
            Text("${(summary.progress * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = accent)
        }
        Spacer(Modifier.height(6.dp))
        MutedText("已完成 ${summary.doneCount} / ${summary.entryCount} 条", fontSize = 11)
    }
}

/** Title-bar brand mark rendered from the actual launcher icon asset. */
@Composable
fun BrandAppIcon(modifier: Modifier = Modifier, painter: Painter? = null) {
    if (painter != null) {
        Image(
            painter = painter,
            contentDescription = "Clabeler 图标",
            modifier = modifier.clip(RoundedCornerShape(11.dp)),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(modifier.clip(RoundedCornerShape(11.dp)).background(Color(0xFF202020)))
    }
}
