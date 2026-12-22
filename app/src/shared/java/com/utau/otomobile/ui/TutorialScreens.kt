package com.utau.otomobile.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utau.otomobile.data.TutorialArticle
import com.utau.otomobile.data.TutorialBlock
import com.utau.otomobile.data.TutorialBlockType
import com.utau.otomobile.data.TutorialCategory
import com.utau.otomobile.data.TutorialLibrary
import com.utau.otomobile.data.TutorialRepository
import com.utau.otomobile.data.TutorialSearchHit
import com.utau.otomobile.platform.ImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val categoryColors = listOf(
    Color(0xFF2F6BFF),
    Color(0xFFE8791C),
    Color(0xFF12A594),
    Color(0xFF7C5CFF),
    Color(0xFFD9487A),
    Color(0xFF3A8E3F),
)

fun categoryColor(categoryId: String, categories: List<TutorialCategory>): Color {
    val idx = categories.indexOfFirst { it.id == categoryId }.coerceAtLeast(0)
    return categoryColors[idx % categoryColors.size]
}

@Composable
fun TutorialLibraryScreen(
    library: TutorialLibrary,
    onOpenArticle: (TutorialArticle) -> Unit,
    modifier: Modifier = Modifier,
    appLibrary: TutorialLibrary = TutorialRepository.appTutorials(),
) {
    var sourceTab by remember { mutableStateOf("app") }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("all") }
    val activeLibrary = if (sourceTab == "app") appLibrary else library
    val hits = remember(activeLibrary, query) { activeLibrary.search(query) }
    val showingSearch = query.isNotBlank()
    val visibleCategories = if (selectedCategory == "all") activeLibrary.categories else activeLibrary.categories.filter { it.id == selectedCategory }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 14.dp, bottom = 118.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "tutorial_source_tabs") {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SourceTabButton(
                        title = "本软件教程",
                        subtitle = "优先 · ${appLibrary.articleCount} 篇",
                        selected = sourceTab == "app",
                        modifier = Modifier.weight(1f),
                    ) {
                        sourceTab = "app"
                        query = ""
                        selectedCategory = "all"
                    }
                    SourceTabButton(
                        title = "UTAU 新手课",
                        subtitle = "自研解析 · ${library.articleCount} 篇",
                        selected = sourceTab == "haruru",
                        modifier = Modifier.weight(1f),
                    ) {
                        sourceTab = "haruru"
                        query = ""
                        selectedCategory = "all"
                    }
                }
            }
        }
        item(key = "tutorial_header") {
            PageTitle(
                title = activeLibrary.title,
                subtitle = "${activeLibrary.author} · ${if (activeLibrary.isApp) "内置教程" else "自研解析"} · " +
                    "${activeLibrary.categories.size} 章 ${activeLibrary.articleCount} 篇",
                icon = MiuixIcons.Symbol.Book.toImageVector(),
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
            )
        }
        item(key = "tutorial_hero") {
            val heroColors = heroPalette(LocalThemeAccent.current ?: MiuixTheme.colorScheme.primary)
            Box(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(heroColors)),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color.White.copy(alpha = 0.13f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Book.toImageVector(),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = Color.White.copy(alpha = 0.92f),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (activeLibrary.isApp) "Clabeler 使用指南" else "UTAU 新手课",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (activeLibrary.isApp) "截图配红圈编号 · 按本软件当前界面编写" else "鹿群青_滚木版 · 逐期解析 + 视频",
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 11.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (activeLibrary.isApp) {
                            activeLibrary.description.ifBlank {
                                "从导入、标注编辑到工程管理，按本软件实际界面整理；" +
                                    "教程截图里的红圈编号标出重点操作位置。"
                            }
                        } else {
                            "跟着「UTAU 新手课」从录音表、五条线到手机标 oto 与打包，" +
                                "每篇都配对应视频，把操作顺序、判断标准与常见坑一次讲清。"
                        },
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroStat("${activeLibrary.categories.size} 大章节", Modifier.weight(1f))
                        HeroStat("${activeLibrary.articleCount} 篇教程", Modifier.weight(1f))
                        HeroStat(if (activeLibrary.isApp) "配图含红圈" else "配视频讲解", Modifier.weight(1f))
                    }
                }
            }
        }
        item(key = "tutorial_search") {
            SearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = if (activeLibrary.isApp) "搜索本软件教程关键词" else "搜索 UTAU 新手课关键词",
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        if (!showingSearch) {
            item(key = "category_chips") {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SoftPillButton(
                        text = "全部 ${activeLibrary.articleCount}",
                        onClick = { selectedCategory = "all" },
                        selected = selectedCategory == "all",
                        height = 36.dp,
                    )
                    activeLibrary.categories.forEach { c ->
                        val color = categoryColor(c.id, activeLibrary.categories)
                        Box {
                            SoftPillButton(
                                text = "${c.name} ${c.articles.size}",
                                onClick = { selectedCategory = c.id },
                                selected = selectedCategory == c.id,
                                height = 36.dp,
                                accent = color,
                            )
                        }
                    }
                }
            }
            visibleCategories.forEach { category ->
                val color = categoryColor(category.id, activeLibrary.categories)
                item(key = "cat_${category.id}") {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp).padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
                        Spacer(Modifier.width(8.dp))
                        Text(category.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${category.articles.size} 篇", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
                itemsIndexed(category.articles, key = { _, a -> "art_${a.id}" }) { idx, article ->
                    ArticleRow(
                        index = idx + 1,
                        article = article,
                        accent = color,
                        onClick = { onOpenArticle(article) },
                        modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                    )
                }
            }
        } else {
            item(key = "search_count") {
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("找到 ${hits.size} 篇相关教程", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (hits.isNotEmpty()) {
                        MutedText("按相关度排序", fontSize = 11)
                    }
                }
            }
            if (hits.isEmpty()) {
                item(key = "search_empty") {
                    AppCard(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), insidePadding = 8.dp) {
                        EmptyHint("没有找到相关教程", "换一个更短的关键词试试，例如「重叠」「录音」或「oto」。")
                    }
                }
            } else {
                items(hits, key = { "hit_${it.article.id}" }) { hit ->
                    SearchHitRow(
                        hit = hit,
                        color = categoryColor(hit.article.categoryId, activeLibrary.categories),
                        onClick = { onOpenArticle(hit.article) },
                        modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                    )
                }
            }
        }
        item(key = "tutorial_source") {
            Text(
                text = if (activeLibrary.isApp) {
                    "本软件内置教程 · 截图红圈编号为重点操作位置 · 随版本更新"
                } else {
                    "内容来源：${library.title}（${library.author}）· 逐期解析，视频跳转 B 站观看"
                },
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun SourceTabButton(
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val tabBg by animateColorAsState(
        targetValue = if (selected) colors.surface else Color.Transparent,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "tutorialTabBg",
    )
    val titleColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurface,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "tutorialTabTitle",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tabBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title,
            fontSize = 13.5f.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            subtitle,
            fontSize = 10.sp,
            color = if (selected) colors.primary.copy(alpha = 0.8f) else colors.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HeroStat(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.10f)).padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 11.5f.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ArticleRow(
    index: Int,
    article: TutorialArticle,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier = modifier, onClick = onClick, insidePadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(index.toString().padStart(2, '0'), color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    article.title,
                    fontSize = 14.5f.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 20.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                MutedText(
                    buildString {
                        append("约 ${article.readingMinutes} 分钟")
                        if (article.date.isNotBlank()) append(" · ${article.date}")
                        val images = article.blocks.count { it.type == TutorialBlockType.IMAGE }
                        if (images > 0) append(" · ${images} 张图")
                    },
                    fontSize = 11,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("→", color = accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SearchHitRow(
    hit: TutorialSearchHit,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier = modifier, onClick = onClick, insidePadding = 15.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CountBadge(hit.article.categoryName, color)
            Spacer(Modifier.width(8.dp))
            Text("约 ${hit.article.readingMinutes} 分钟", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.weight(1f))
            Text("→", color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(9.dp))
        Text(hit.article.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 21.sp)
        if (hit.snippet.isNotBlank()) {
            Spacer(Modifier.height(5.dp))
            Text(
                hit.snippet,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TutorialReaderScreen(
    library: TutorialLibrary,
    article: TutorialArticle,
    imageLoader: ImageLoader,
    textScale: Float,
    onBack: () -> Unit,
    onOpenArticle: (TutorialArticle) -> Unit,
    onCycleTextScale: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val index = library.indexOf(article)
    val previous = library.previous(article)
    val next = library.next(article)
    val accent = categoryColor(article.categoryId, library.categories)
    val readerSubtitle = if (library.isApp) {
        "本软件教程 · 第 ${index + 1} / ${library.articleCount} 篇"
    } else {
        "自研解析 · 第 ${index + 1} / ${library.articleCount} 篇"
    }
    val scaleButton: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClick = onCycleTextScale)
                .padding(horizontal = 11.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Aa", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val landscapeReader = useLandscapeLayout(maxWidth, maxHeight)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MiuixTheme.colorScheme.background,
        topBar = {
            if (landscapeReader) {
                Row(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 10.dp, top = 6.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BackIconButton(onBack)
                    Column(Modifier.weight(1f).padding(start = 4.dp), horizontalAlignment = Alignment.Start) {
                        Text(
                            article.categoryName,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            readerSubtitle,
                            fontSize = 11.5f.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                        )
                    }
                    scaleButton()
                }
            } else {
                SmallTopAppBar(
                    title = article.categoryName,
                    subtitle = readerSubtitle,
                    navigationIcon = { BackIconButton(onBack) },
                    actions = {
                        Box(Modifier.padding(end = 10.dp)) { scaleButton() }
                    },
                )
            }
        },
    ) { inner ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(inner)) {
        if (useLandscapeLayout(maxWidth, maxHeight)) {
            // Landscape / tablet document template: fixed summary column on the left, scrollable article body on the right.
            val safeScale = textScale.coerceIn(0.9f, 1.15f)
            val panelWidth = (maxWidth * 0.36f).coerceIn(230.dp, 360.dp)
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(
                    modifier = Modifier
                        .width(panelWidth)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppCard(Modifier.fillMaxWidth(), insidePadding = 16.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CountBadge(article.categoryName, accent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (library.isApp) "Clabeler · 内置教程" else library.author,
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        SelectionContainer {
                            Text(
                                article.title,
                                fontSize = (21 * safeScale).sp,
                                lineHeight = (28 * safeScale).sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        MutedText(
                            buildString {
                                if (article.date.isNotBlank()) append("${article.date} · ")
                                append("约 ${article.readingMinutes} 分钟")
                                val images = article.blocks.count { it.type == TutorialBlockType.IMAGE }
                                val videos = article.blocks.count { it.type == TutorialBlockType.VIDEO }
                                if (images > 0) append(" · ${images} 张配图")
                                if (videos > 0) append(" · ${videos} 段视频")
                            },
                            fontSize = 12,
                        )
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(MiuixTheme.colorScheme.dividerLine))
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillActionButton(
                                text = "← 上一篇",
                                onClick = { if (previous != null) onOpenArticle(previous) },
                                modifier = Modifier.weight(1f),
                                enabled = previous != null,
                                container = MiuixTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MiuixTheme.colorScheme.onSurface,
                                height = 38.dp,
                            )
                            PillActionButton(
                                text = "下一篇 →",
                                onClick = { if (next != null) onOpenArticle(next) },
                                modifier = Modifier.weight(1f),
                                enabled = next != null,
                                height = 38.dp,
                            )
                        }
                    }
                    AppCard(Modifier.fillMaxWidth(), insidePadding = 14.dp) {
                        MutedText(
                            if (library.isApp) "本软件教程 · 第 ${index + 1} / ${library.articleCount} 篇 · 截图红圈为重点操作位置"
                            else "自研解析 · 第 ${index + 1} / ${library.articleCount} 篇 · 配视频讲解",
                            fontSize = 11,
                        )
                        if (!library.isApp) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "查看原视频 ↗",
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onOpenUrl(article.url) }.padding(vertical = 4.dp),
                            )
                        }
                    }
                    // Tablet / landscape document template: full directory of the current tutorial set on the left.
                    AppCard(Modifier.fillMaxWidth(), insidePadding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Book.toImageVector(),
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = accent,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "当前教程集目录",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${library.articleCount} 篇",
                                fontSize = 10.5f.sp,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        var tocIndex = 0
                        library.categories.forEach { category ->
                            if (category.articles.isNotEmpty()) {
                                Text(
                                    category.name,
                                    fontSize = 10.5f.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier.padding(start = 2.dp, top = 6.dp, bottom = 4.dp),
                                )
                                category.articles.forEach { item ->
                                    tocIndex += 1
                                    val active = item.id == article.id
                                    val rowShape = RoundedCornerShape(10.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 3.dp)
                                            .clip(rowShape)
                                            .background(
                                                if (active) accent.copy(alpha = 0.13f)
                                                else MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                                            )
                                            .border(
                                                1.dp,
                                                if (active) accent.copy(alpha = 0.45f) else Color.Transparent,
                                                rowShape,
                                            )
                                            .clickable { if (!active) onOpenArticle(item) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "${tocIndex}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (active) accent else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier.width(18.dp),
                                        )
                                        Text(
                                            item.title,
                                            fontSize = 11.5f.sp,
                                            lineHeight = 15.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            color = if (active) accent else MiuixTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    article.blocks.forEachIndexed { idx, block ->
                        item(key = "landscape_block_$idx") {
                            TutorialBlockView(block = block, accent = accent, imageLoader = imageLoader, textScale = textScale, onOpenUrl = onOpenUrl)
                        }
                    }
                    item(key = "landscape_article_source") {
                        Column(Modifier.padding(top = 8.dp)) {
                            AppCard(Modifier.fillMaxWidth(), insidePadding = 14.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier.size(32.dp).clip(CircleShape).background(accent.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (library.isApp) MiuixIcons.Symbol.Book.toImageVector() else MiuixIcons.Symbol.Link.toImageVector(),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = accent,
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    MutedText(
                                        if (library.isApp) "本软件内置教程 · 随应用版本更新" else "视频作者 · ${library.author}",
                                        fontSize = 12,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            item(key = "article_head") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CountBadge(article.categoryName, accent)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (library.isApp) "Clabeler · 本软件使用教程" else library.author,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    SelectionContainer {
                        Text(
                            article.title,
                            fontSize = (24 * textScale.coerceIn(0.95f, 1.2f)).sp,
                            lineHeight = (32 * textScale.coerceIn(0.95f, 1.2f)).sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    MutedText(
                        buildString {
                            if (article.date.isNotBlank()) append("${article.date} · ")
                            append("约 ${article.readingMinutes} 分钟")
                            val images = article.blocks.count { it.type == TutorialBlockType.IMAGE }
                            val videos = article.blocks.count { it.type == TutorialBlockType.VIDEO }
                            if (images > 0) append(" · ${images} 张配图")
                            if (videos > 0) append(" · ${videos} 段视频")
                        },
                        fontSize = 12,
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(MiuixTheme.colorScheme.dividerLine))
                }
            }
            article.blocks.forEachIndexed { idx, block ->
                item(key = "block_$idx") {
                    TutorialBlockView(block = block, accent = accent, imageLoader = imageLoader, textScale = textScale, onOpenUrl = onOpenUrl)
                }
            }
            item(key = "article_source") {
                Column(Modifier.padding(top = 8.dp)) {
                    AppCard(Modifier.fillMaxWidth(), insidePadding = 15.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(34.dp).clip(CircleShape).background(accent.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (library.isApp) MiuixIcons.Symbol.Book.toImageVector() else MiuixIcons.Symbol.Link.toImageVector(),
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                    tint = accent,
                                )
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (library.isApp) "本软件内置教程" else "原文出处", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                MutedText(
                                    if (library.isApp) "随应用版本更新 · 截图红圈为重点操作位置" else "视频作者 · ${library.author} · 配视频讲解",
                                    fontSize = 11,
                                )
                            }
                            if (!library.isApp) {
                                Text(
                                    "查看原视频",
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onOpenUrl(article.url) }.padding(8.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillActionButton(
                            text = "← 上一篇",
                            onClick = { if (previous != null) onOpenArticle(previous) },
                            modifier = Modifier.weight(1f),
                            enabled = previous != null,
                            container = MiuixTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MiuixTheme.colorScheme.onSurface,
                        )
                        PillActionButton(
                            text = "下一篇 →",
                            onClick = { if (next != null) onOpenArticle(next) },
                            modifier = Modifier.weight(1f),
                            enabled = next != null,
                        )
                    }
                }
            }
        }
        }
        }
    }
    }
}

@Composable
private fun TutorialBlockView(
    block: TutorialBlock,
    accent: Color,
    imageLoader: ImageLoader,
    textScale: Float,
    onOpenUrl: (String) -> Unit,
) {
    val scale = textScale.coerceIn(0.85f, 1.35f)
    when (block.type) {
        TutorialBlockType.HEADING -> {
            val titleSize = if (block.level <= 2) 19f else 16.5f
            Column(Modifier.padding(top = 10.dp)) {
                Text(
                    block.text,
                    fontSize = (titleSize * minOf(scale, 1.2f)).sp,
                    lineHeight = ((titleSize + 7) * minOf(scale, 1.2f)).sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .width(26.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent),
                )
            }
        }

        TutorialBlockType.PARAGRAPH -> {
            SelectionContainer {
                Text(
                    block.text,
                    fontSize = (15f * scale).sp,
                    lineHeight = (25f * scale).sp,
                    color = MiuixTheme.colorScheme.onSurface,
                    letterSpacing = 0.15f.sp,
                )
            }
        }

        TutorialBlockType.LIST -> {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                block.items.forEachIndexed { i, item ->
                    Row(Modifier.fillMaxWidth()) {
                        Box(
                            Modifier
                                .padding(top = 5.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (block.ordered) "${i + 1}" else "•",
                                color = accent,
                                fontSize = if (block.ordered) 10.sp else 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(9.dp))
                        SelectionContainer(Modifier.weight(1f)) {
                            Text(
                                item,
                                fontSize = (14.5f * scale).sp,
                                lineHeight = (23f * scale).sp,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        TutorialBlockType.QUOTE -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.08f))
                    .padding(13.dp),
            ) {
                Box(Modifier.width(3.dp).heightIn(min = 28.dp).clip(RoundedCornerShape(2.dp)).background(accent))
                Spacer(Modifier.width(10.dp))
                SelectionContainer(Modifier.weight(1f)) {
                    Text(
                        block.text,
                        fontSize = (14f * scale).sp,
                        lineHeight = (22f * scale).sp,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        TutorialBlockType.IMAGE -> {
            TutorialRemoteImage(path = block.src, alt = block.alt, imageLoader = imageLoader)
        }

        TutorialBlockType.VIDEO -> {
            TutorialVideoCard(block = block, accent = accent, imageLoader = imageLoader, onOpenUrl = onOpenUrl)
        }
    }
}

@Composable
private fun TutorialVideoCard(
    block: TutorialBlock,
    accent: Color,
    imageLoader: ImageLoader,
    onOpenUrl: (String) -> Unit,
) {
    if (block.src.isBlank()) return
    var poster by remember(block.poster) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(block.poster) {
        if (block.poster.isNotBlank()) {
            poster = withContext(Dispatchers.IO) { runCatching { imageLoader.load(block.poster) }.getOrNull() }
        }
    }
    val colors = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, accent.copy(alpha = 0.22f), shape)
            .clickable { onOpenUrl(block.src) }
            .padding(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.75f), Color(0xFF1A1A1A)))),
            contentAlignment = Alignment.Center,
        ) {
            poster?.let { bmp ->
                Image(
                    bitmap = bmp,
                    contentDescription = block.text,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.34f))),
                    ),
                )
            }
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.93f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Symbol.Play.toImageVector(),
                    contentDescription = "播放视频",
                    tint = Color(0xFF161616),
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    block.text.ifBlank { "视频讲解" },
                    fontSize = 14.5f.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                )
                if (block.alt.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(block.alt, fontSize = 11.5f.sp, lineHeight = 17.sp, color = colors.onSurfaceVariantSummary)
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
            ) {
                Text("B 站播放 ↗", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TutorialRemoteImage(path: String, alt: String, imageLoader: ImageLoader) {
    if (path.isBlank()) return
    var loading by remember(path) { mutableStateOf(true) }
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        loading = true
        bitmap = withContext(Dispatchers.IO) { runCatching { imageLoader.load(path) }.getOrNull() }
        loading = false
    }
    val colors = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 150.dp)
                .clip(shape)
                .background(colors.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = alt.ifBlank { "教程配图" },
                    modifier = Modifier.fillMaxWidth().clip(shape),
                    contentScale = ContentScale.FillWidth,
                )
            } else {
                Text(
                    if (loading) "配图加载中…" else "配图暂不可用",
                    color = colors.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                )
            }
        }
        if (alt.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFFF3B30).copy(alpha = 0.06f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.padding(top = 5.dp).size(6.dp).clip(CircleShape).background(Color(0xFFFF3B30)))
                Spacer(Modifier.width(7.dp))
                Text(
                    alt,
                    fontSize = 11.5f.sp,
                    lineHeight = 17.sp,
                    color = colors.onSurfaceVariantSummary,
                )
            }
        }
    }
}