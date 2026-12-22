package com.utau.otomobile.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utau.otomobile.core.ProjectSummary
import com.utau.otomobile.data.ProjectCollection
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.Recent
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class HistoryFilter(val label: String) {
    ALL("全部"),
    ACTIVE("进行中"),
    DONE("已完成"),
}

private enum class HistoryGroupKind { SINGLE, STACK, FOLDER, SET }

private data class HistoryGroup(
    val key: String,
    val title: String,
    val items: List<ProjectSummary>,
    val kind: HistoryGroupKind = HistoryGroupKind.SINGLE,
    val folderId: String? = null,
)

private fun groupHistoryProjects(
    projects: List<ProjectSummary>,
    collections: List<ProjectCollection>,
    query: String,
): List<HistoryGroup> {
    val byId = projects.associateBy { it.id }
    val assigned = mutableSetOf<String>()
    val groups = mutableListOf<HistoryGroup>()
    val q = query.trim()
    // User folders first so empty folders stay visible as drag targets.
    collections.filter { it.isFolder }.forEach { c ->
        val items = c.projectIds.mapNotNull { byId[it] }
        if (q.isBlank() || c.name.contains(q, ignoreCase = true) || items.isNotEmpty()) {
            items.forEach { assigned += it.id }
            groups += HistoryGroup(
                key = "folder:${c.id}",
                title = c.name,
                items = items,
                kind = HistoryGroupKind.FOLDER,
                folderId = c.id,
            )
        }
    }
    // Merged annotation sets.
    collections.filter { !it.isFolder }.forEach { c ->
        val items = c.projectIds.mapNotNull { byId[it] }
        if (items.isNotEmpty()) {
            items.forEach { assigned += it.id }
            groups += HistoryGroup(
                key = "set:${c.id}",
                title = c.name,
                items = items,
                kind = HistoryGroupKind.SET,
            )
        }
    }
    // Automatic multi-pitch stacks from ZIP imports.
    val buckets = LinkedHashMap<String, MutableList<ProjectSummary>>()
    val singles = mutableListOf<ProjectSummary>()
    for (p in projects) {
        if (p.id in assigned) continue
        val isSubBank = p.name.contains(" · ") && p.folderName.contains('/')
        if (isSubBank) {
            val key = p.folderName.substringBeforeLast('/')
            buckets.getOrPut(key) { mutableListOf() }.add(p)
        } else {
            singles += p
        }
    }
    buckets.forEach { (key, items) ->
        if (items.size > 1) {
            groups += HistoryGroup(
                key = "stack:$key",
                title = key,
                items = items,
                kind = HistoryGroupKind.STACK,
            )
        } else {
            items.forEach { p -> groups += HistoryGroup(p.id, p.name, listOf(p), HistoryGroupKind.SINGLE) }
        }
    }
    singles.forEach { p -> groups += HistoryGroup(p.id, p.name, listOf(p), HistoryGroupKind.SINGLE) }
    return groups
}

private class HistoryDragState {
    val cardBounds = mutableStateMapOf<String, Rect>()
    val folderBounds = mutableStateMapOf<String, Rect>()
    val folderContainerBounds = mutableStateMapOf<String, Rect>()
    val setContainerBounds = mutableStateMapOf<String, Rect>()
    var dragging by mutableStateOf<ProjectSummary?>(null)
    var dragIds by mutableStateOf<List<String>>(emptyList())
    var sourceFolderId by mutableStateOf<String?>(null)
    var sourceSetId by mutableStateOf<String?>(null)
    var startRoot by mutableStateOf(Offset.Zero)
    var pointer by mutableStateOf(Offset.Zero)
    var overFolderId by mutableStateOf<String?>(null)
    var overProjectId by mutableStateOf<String?>(null)

    fun start(
        summary: ProjectSummary,
        root: Offset,
        ids: List<String>,
        fromFolderId: String?,
        fromSetId: String? = null,
    ) {
        dragging = summary
        dragIds = ids
        sourceFolderId = fromFolderId
        sourceSetId = fromSetId
        startRoot = root
        overFolderId = null
        overProjectId = null
        updateTargets(root)
    }

    fun updateTargets(root: Offset) {
        pointer = root
        overFolderId = folderBounds.entries.firstOrNull { it.value.contains(root) }?.key
        overProjectId = cardBounds.entries.firstOrNull { entry ->
            entry.key !in dragIds && entry.value.contains(root)
        }?.key
    }

    fun clear() {
        dragging = null
        dragIds = emptyList()
        sourceFolderId = null
        sourceSetId = null
        startRoot = Offset.Zero
        overFolderId = null
        overProjectId = null
    }
}

@Composable
fun HistoryScreen(
    projects: List<ProjectSummary>,
    onBack: () -> Unit,
    onOpenProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onImportFolder: () -> Unit,
    onPickZip: () -> Unit,
    onOpenClb: () -> Unit,
    modifier: Modifier = Modifier,
    onImportRequest: (() -> Unit)? = null,
    embedded: Boolean = false,
    onDuplicateProject: (String) -> Unit = {},
    onRenameProject: (String, String) -> Unit = { _, _ -> },
    collections: List<ProjectCollection> = emptyList(),
    onMergeProjects: (String, String) -> Unit = { _, _ -> },
    onMergeProjectsGroup: (List<String>, String) -> Unit = { ids, target -> ids.forEach { onMergeProjects(it, target) } },
    onMoveToFolder: (String, String) -> Unit = { _, _ -> },
    onMoveProjectsToFolder: (List<String>, String) -> Unit = { ids, folderId -> ids.forEach { onMoveToFolder(it, folderId) } },
    onRemoveProjectsFromFolder: (List<String>) -> Unit = {},
    onRemoveProjectsFromSet: (String, List<String>) -> Unit = { _, _ -> },
    onCreateFolder: (String) -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    var pendingDelete by remember { mutableStateOf<ProjectSummary?>(null) }
    var pendingRename by remember { mutableStateOf<ProjectSummary?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var showCreateFolder by remember { mutableStateOf(false) }
    var folderDraft by remember { mutableStateOf("") }
    val dragState = remember { HistoryDragState() }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val filtered = remember(projects, query, filter) {
        projects.filter { p ->
            val matchQuery = query.isBlank() || p.name.contains(query.trim(), ignoreCase = true) ||
                p.folderName.contains(query.trim(), ignoreCase = true)
            val matchFilter = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.ACTIVE -> p.entryCount > 0 && p.doneCount < p.entryCount
                HistoryFilter.DONE -> p.entryCount > 0 && p.doneCount == p.entryCount
            }
            matchQuery && matchFilter
        }
    }
    val groups = remember(filtered, collections, query) { groupHistoryProjects(filtered, collections, query) }
    val now = System.currentTimeMillis()

    Box(modifier.fillMaxSize().onGloballyPositioned { rootOrigin = it.positionInRoot() }) {
        Scaffold(
            containerColor = MiuixTheme.colorScheme.background,
            topBar = {
                if (!embedded) {
                    SmallTopAppBar(
                        title = "历史工程",
                        subtitle = "${projects.size} 个工程 · 原生格式 .clb",
                        navigationIcon = { BackIconButton(onBack) },
                    )
                }
            },
        ) { inner ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(inner),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = if (embedded) 14.dp else 8.dp,
                    bottom = if (embedded) 118.dp else 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (embedded) {
                    item(key = "history_embedded_header") {
                        PageTitle(
                            title = "历史工程",
                            subtitle = "${projects.size} 个工程 · 原生格式 .clb · CLB 可直接放进文件夹或压缩包导入",
                            icon = MiuixIcons.Symbol.Recent.toImageVector(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item(key = "search") {
                    SearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "搜索工程或音源文件夹",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item(key = "filters") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        HistoryFilter.entries.forEach { f ->
                            SoftPillButton(
                                text = f.label,
                                onClick = { filter = f },
                                selected = filter == f,
                                height = 36.dp,
                                accent = MiuixTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${filtered.size} 个",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 12.sp,
                        )
                    }
                }
                item(key = "quick_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SoftPillButton(
                            text = "导入",
                            onClick = { (onImportRequest ?: onImportFolder)() },
                            modifier = Modifier.weight(1f),
                            height = 40.dp,
                            leading = {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Folder.toImageVector(),
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = MiuixTheme.colorScheme.primary,
                                )
                            },
                        )
                        SoftPillButton(
                            text = "新建文件夹",
                            onClick = { folderDraft = ""; showCreateFolder = true },
                            modifier = Modifier.weight(1f),
                            height = 40.dp,
                            leading = {
                                Icon(
                                    imageVector = MiuixIcons.Symbol.Add.toImageVector(),
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = MiuixTheme.colorScheme.primary,
                                )
                            },
                        )
                    }
                }
                if (filtered.isEmpty() && groups.isEmpty()) {
                    item(key = "empty") {
                        AppCard(Modifier.fillMaxWidth(), insidePadding = 8.dp) {
                            EmptyHint(
                                title = if (projects.isEmpty()) "还没有历史工程" else "没有符合条件的工程",
                                description = if (projects.isEmpty()) "导入音源文件夹、导入 ZIP 或打开 CLB 工程后会出现在这里。"
                                else "换个关键词，或切换上方的筛选条件。",
                            )
                        }
                    }
                } else {
                    items(groups, key = { it.key }) { group ->
                        HistoryGroupCard(
                            group = group,
                            now = now,
                            dragState = dragState,
                            onOpenProject = onOpenProject,
                            onRename = { p ->
                                renameDraft = p.name
                                pendingRename = p
                            },
                            onDuplicate = { p -> onDuplicateProject(p.id) },
                            onDelete = { p -> pendingDelete = p },
                            onMergeProjects = onMergeProjects,
                            onMergeProjectsGroup = onMergeProjectsGroup,
                            onMoveToFolder = onMoveToFolder,
                            onMoveProjectsToFolder = onMoveProjectsToFolder,
                            onRemoveProjectsFromFolder = onRemoveProjectsFromFolder,
                            onRemoveProjectsFromSet = onRemoveProjectsFromSet,
                        )
                    }
                }
            }
        }

        if (showCreateFolder) {
            ModalOverlay(onDismiss = { showCreateFolder = false }) {
                Text("新建文件夹", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                MutedText("创建后把历史工程卡片长按拖进文件夹即可归类。", fontSize = 12)
                Spacer(Modifier.height(14.dp))
                TextField(
                    value = TextFieldValue(folderDraft),
                    onValueChange = { folderDraft = it.text },
                    modifier = Modifier.fillMaxWidth(),
                    label = "文件夹名称",
                    singleLine = true,
                    insideMargin = DpSize(14.dp, 12.dp),
                    cornerRadius = 14.dp,
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillActionButton(
                        text = "取消",
                        onClick = { showCreateFolder = false },
                        modifier = Modifier.weight(1f),
                        container = MiuixTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MiuixTheme.colorScheme.onSurface,
                    )
                    PillActionButton(
                        text = "创建",
                        onClick = {
                            onCreateFolder(folderDraft)
                            showCreateFolder = false
                        },
                        modifier = Modifier.weight(1f),
                        enabled = folderDraft.isNotBlank(),
                    )
                }
            }
        }

        pendingDelete?.let { target ->
            ModalOverlay(onDismiss = { pendingDelete = null }) {
                Text("删除这个工程？", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text(
                    "「${target.name}」的标注记录和本机 WAV 缓存会被移除，已经导出的文件不受影响。",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillActionButton(
                        text = "取消",
                        onClick = { pendingDelete = null },
                        modifier = Modifier.weight(1f),
                        container = MiuixTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MiuixTheme.colorScheme.onSurface,
                    )
                    PillActionButton(
                        text = "删除工程",
                        onClick = {
                            onDeleteProject(target.id)
                            pendingDelete = null
                        },
                        modifier = Modifier.weight(1f),
                        container = MiuixTheme.colorScheme.error,
                        contentColor = MiuixTheme.colorScheme.onError,
                    )
                }
            }
        }

        pendingRename?.let { target ->
            ModalOverlay(onDismiss = { pendingRename = null }) {
                Text("编辑工程名", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                MutedText("修改后只影响显示名称和导出文件名，不会改动标注数据。", fontSize = 12)
                Spacer(Modifier.height(16.dp))
                TextField(
                    value = TextFieldValue(renameDraft),
                    onValueChange = { renameDraft = it.text },
                    modifier = Modifier.fillMaxWidth(),
                    label = "工程名",
                    singleLine = true,
                    insideMargin = DpSize(14.dp, 12.dp),
                    cornerRadius = 14.dp,
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillActionButton(
                        text = "取消",
                        onClick = { pendingRename = null },
                        modifier = Modifier.weight(1f),
                        container = MiuixTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MiuixTheme.colorScheme.onSurface,
                    )
                    PillActionButton(
                        text = "保存",
                        onClick = {
                            onRenameProject(target.id, renameDraft)
                            pendingRename = null
                        },
                        modifier = Modifier.weight(1f),
                        enabled = renameDraft.isNotBlank(),
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryGroupCard(
    group: HistoryGroup,
    now: Long,
    dragState: HistoryDragState,
    onOpenProject: (String) -> Unit,
    onRename: (ProjectSummary) -> Unit,
    onDuplicate: (ProjectSummary) -> Unit,
    onDelete: (ProjectSummary) -> Unit,
    onMergeProjects: (String, String) -> Unit,
    onMergeProjectsGroup: (List<String>, String) -> Unit,
    onMoveToFolder: (String, String) -> Unit,
    onMoveProjectsToFolder: (List<String>, String) -> Unit,
    onRemoveProjectsFromFolder: (List<String>) -> Unit,
    onRemoveProjectsFromSet: (String, List<String>) -> Unit,
) {
    if (group.kind == HistoryGroupKind.FOLDER && group.folderId != null) {
        FolderGroupCard(
            group = group,
            folderId = group.folderId,
            now = now,
            dragState = dragState,
            onOpenProject = onOpenProject,
            onRename = onRename,
            onDuplicate = onDuplicate,
            onDelete = onDelete,
            onMergeProjects = onMergeProjects,
            onMoveToFolder = onMoveToFolder,
            onRemoveProjectsFromFolder = onRemoveProjectsFromFolder,
        )
        return
    }
    var expanded by remember(group.key) { mutableStateOf(false) }
    if (group.items.size == 1) {
        val p = group.items.first()
        DraggableHistoryProject(
            summary = p,
            now = now,
            dragState = dragState,
            onClick = { onOpenProject(p.id) },
            modifier = Modifier.fillMaxWidth(),
            highlight = dragState.overProjectId == p.id,
            onMergeProjects = onMergeProjects,
            onMoveToFolder = onMoveToFolder,
            onRemoveProjectsFromFolder = onRemoveProjectsFromFolder,
            trailing = {
                ProjectCardActions(
                    summary = p,
                    onRename = onRename,
                    onDuplicate = onDuplicate,
                    onDelete = onDelete,
                )
            },
        )
        return
    }

    // Fan-out progress drives the stacked layers while they leave/enter around the expand transition.
    val fan by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f),
        label = "stackFanOut",
    )
    val isSet = group.kind == HistoryGroupKind.SET

    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            if (targetState) {
                (
                    fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(440, easing = FastOutSlowInEasing)) { it / 7 } +
                        scaleIn(tween(440, easing = FastOutSlowInEasing), initialScale = 0.94f)
                    ).togetherWith(
                    fadeOut(tween(170, easing = FastOutLinearInEasing)) +
                        slideOutVertically(tween(220, easing = FastOutLinearInEasing)) { -it / 12 } +
                        scaleOut(tween(230, easing = FastOutLinearInEasing), targetScale = 0.97f),
                )
            } else {
                (
                    fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        scaleIn(tween(380, easing = FastOutSlowInEasing), initialScale = 0.97f)
                    ).togetherWith(
                    fadeOut(tween(170, easing = FastOutLinearInEasing)) +
                        slideOutVertically(tween(220, easing = FastOutLinearInEasing)) { it / 8 } +
                        scaleOut(tween(230, easing = FastOutLinearInEasing), targetScale = 0.95f),
                )
            }
        },
        label = "historyStackExpand",
    ) { isExpanded ->
        if (!isExpanded) {
            val first = group.items.first()
            val summary = first.copy(
                name = group.title,
                folderName = "",
                sampleCount = group.items.sumOf { it.sampleCount },
                entryCount = group.items.sumOf { it.entryCount },
                doneCount = group.items.sumOf { it.doneCount },
                updatedAt = group.items.maxOf { it.updatedAt },
                createdAt = group.items.minOf { it.createdAt },
            )
            val latestMergeGroup by rememberUpdatedState(onMergeProjectsGroup)
            val latestMoveGroup by rememberUpdatedState(onMoveProjectsToFolder)
            var dragOffset by remember(group.key) { mutableStateOf(Offset.Zero) }
            var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
            val isDragging = dragState.dragging?.id == summary.id
            Box(
                Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 20f else 0f)
                    .graphicsLayer {
                        translationX = if (isDragging) dragOffset.x else 0f
                        translationY = if (isDragging) dragOffset.y else 0f
                        val s = if (isDragging) 1.02f else 1f
                        scaleX = s
                        scaleY = s
                        shape = RoundedCornerShape(28.dp)
                        clip = false
                        shadowElevation = if (isDragging) 16.dp.toPx() else 0f
                    }
                    .onGloballyPositioned { c ->
                        coords = c
                        dragState.cardBounds[summary.id] = c.boundsInRoot()
                    }
                    .pointerInput(group.key) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { pos ->
                                val c = coords
                                val root = c?.localToRoot(pos) ?: pos
                                dragOffset = Offset.Zero
                                dragState.start(summary, root, group.items.map { it.id }, null)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffset += dragAmount
                                dragState.updateTargets(dragState.startRoot + dragOffset)
                            },
                            onDragEnd = {
                                val ids = dragState.dragIds
                                val folderId = dragState.overFolderId
                                val targetId = dragState.overProjectId
                                dragState.clear()
                                if (ids.isNotEmpty()) {
                                    if (folderId != null) latestMoveGroup(ids, folderId)
                                    else if (targetId != null) latestMergeGroup(ids, targetId)
                                }
                            },
                            onDragCancel = { dragState.clear() },
                        )
                    },
            ) {
                val layerShape = RoundedCornerShape(24.dp)
                val layerShadow = Color.Black.copy(alpha = 0.05f)
                Box(
                    Modifier
                        .matchParentSize()
                        .padding(
                            start = (24f - 10f * fan).dp,
                            end = (24f - 10f * fan).dp,
                            top = (12f + 9f * fan).dp,
                            bottom = 4.dp,
                        )
                        .shadow(2.dp, layerShape, clip = false, ambientColor = layerShadow, spotColor = layerShadow)
                        .clip(layerShape)
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = (0.75f - 0.48f * fan).coerceAtLeast(0.18f)))
                        .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.25f), layerShape),
                )
                Box(
                    Modifier
                        .matchParentSize()
                        .padding(
                            start = (12f - 4f * fan).dp,
                            end = (12f - 4f * fan).dp,
                            top = (6f + 5f * fan).dp,
                            bottom = 10.dp,
                        )
                        .shadow(2.dp, layerShape, clip = false, ambientColor = layerShadow, spotColor = layerShadow)
                        .clip(layerShape)
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = (1f - 0.28f * fan).coerceAtLeast(0.55f)))
                        .border(1.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.3f), layerShape),
                )
                ProjectCard(
                    summary = summary,
                    now = now,
                    onClick = { expanded = true },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CountBadge(
                                if (isSet) "标注集 · ${group.items.size}" else "${group.items.size} 个音阶",
                                MiuixTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                "展开",
                                color = MiuixTheme.colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    },
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().onGloballyPositioned { c ->
                    if (isSet) dragState.setContainerBounds[group.key] = c.boundsInRoot()
                },
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = group.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        MutedText(
                            if (isSet) "${group.items.size} 个工程 · 长按卡片可拖出标注集，拖到另一张卡片可合并"
                            else "${group.items.size} 个音阶子工程 · 长按卡片可拖到文件夹或另一张卡片",
                            fontSize = 11,
                        )
                    }
                    Text(
                        text = "收起",
                        color = MiuixTheme.colorScheme.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { expanded = false }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
                group.items.forEach { p ->
                    DraggableHistoryProject(
                        summary = p,
                        now = now,
                        dragState = dragState,
                        onClick = { onOpenProject(p.id) },
                        modifier = Modifier.fillMaxWidth(),
                        highlight = dragState.overProjectId == p.id,
                        onMergeProjects = onMergeProjects,
                        onMoveToFolder = onMoveToFolder,
                        onRemoveProjectsFromFolder = onRemoveProjectsFromFolder,
                        onRemoveProjectsFromSet = { ids -> onRemoveProjectsFromSet(group.key.removePrefix("set:"), ids) },
                        sourceSetId = if (isSet) group.key else null,
                        trailing = {
                            ProjectCardActions(
                                summary = p,
                                onRename = onRename,
                                onDuplicate = onDuplicate,
                                onDelete = onDelete,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderGroupCard(
    group: HistoryGroup,
    folderId: String,
    now: Long,
    dragState: HistoryDragState,
    onOpenProject: (String) -> Unit,
    onRename: (ProjectSummary) -> Unit,
    onDuplicate: (ProjectSummary) -> Unit,
    onDelete: (ProjectSummary) -> Unit,
    onMergeProjects: (String, String) -> Unit,
    onMoveToFolder: (String, String) -> Unit,
    onRemoveProjectsFromFolder: (List<String>) -> Unit,
) {
    var expanded by remember(folderId) { mutableStateOf(true) }
    val highlight = dragState.overFolderId == folderId
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { c -> dragState.folderContainerBounds[folderId] = c.boundsInRoot() },
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        AppCard(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { c ->
                    coords = c
                    dragState.folderBounds[folderId] = c.boundsInRoot()
                }
                .then(
                    if (highlight) Modifier
                        .shadow(8.dp, shape, clip = false, ambientColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.25f), spotColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.35f))
                        .border(2.dp, MiuixTheme.colorScheme.primary, shape)
                        .padding(2.dp)
                    else Modifier,
                ),
            onClick = { expanded = !expanded },
            insidePadding = 14.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Folder.toImageVector(),
                        contentDescription = "文件夹",
                        modifier = Modifier.size(19.dp),
                        tint = MiuixTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        group.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    MutedText(
                        if (group.items.isEmpty()) "空文件夹 · 把工程卡片拖进来"
                        else "${group.items.size} 个项目 · 拖动其他卡片到这里归档",
                        fontSize = 11,
                    )
                }
                CountBadge(if (highlight) "松手放入" else "文件夹", MiuixTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (expanded) "收起" else "展开",
                    color = MiuixTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (expanded) {
            if (group.items.isEmpty()) {
                AppCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                    insidePadding = 14.dp,
                ) {
                    MutedText("长按工程卡片可拖出文件夹，拖到文件夹卡片即可移入。", fontSize = 12)
                }
            } else {
                group.items.forEach { p ->
                    DraggableHistoryProject(
                        summary = p,
                        now = now,
                        dragState = dragState,
                        onClick = { onOpenProject(p.id) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        highlight = dragState.overProjectId == p.id,
                        onMergeProjects = onMergeProjects,
                        onMoveToFolder = onMoveToFolder,
                        onRemoveProjectsFromFolder = onRemoveProjectsFromFolder,
                        sourceFolderId = folderId,
                        trailing = {
                            ProjectCardActions(
                                summary = p,
                                onRename = onRename,
                                onDuplicate = onDuplicate,
                                onDelete = onDelete,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DraggableHistoryProject(
    summary: ProjectSummary,
    now: Long,
    dragState: HistoryDragState,
    onClick: () -> Unit,
    onMergeProjects: (String, String) -> Unit,
    onMoveToFolder: (String, String) -> Unit,
    onRemoveProjectsFromFolder: (List<String>) -> Unit,
    onRemoveProjectsFromSet: (List<String>) -> Unit = {},
    sourceFolderId: String? = null,
    sourceSetId: String? = null,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dragOffset by remember(summary.id) { mutableStateOf(Offset.Zero) }
    val latestMerge by rememberUpdatedState(onMergeProjects)
    val latestMove by rememberUpdatedState(onMoveToFolder)
    val latestRemove by rememberUpdatedState(onRemoveProjectsFromFolder)
    val latestRemoveSet by rememberUpdatedState(onRemoveProjectsFromSet)
    val currentSummary by rememberUpdatedState(summary)
    val borderShape = RoundedCornerShape(28.dp)
    val isDragging = dragState.dragging?.id == summary.id
    Box(
        modifier = modifier
            .zIndex(if (isDragging) 20f else 0f)
            .graphicsLayer {
                translationX = if (isDragging) dragOffset.x else 0f
                translationY = if (isDragging) dragOffset.y else 0f
                val s = if (isDragging) 1.02f else 1f
                scaleX = s
                scaleY = s
                shape = RoundedCornerShape(28.dp)
                clip = false
                shadowElevation = if (isDragging) 16.dp.toPx() else 0f
            }
            .onGloballyPositioned { c ->
                coords = c
                dragState.cardBounds[summary.id] = c.boundsInRoot()
            }
            .then(
                if (highlight) Modifier.border(2.dp, MiuixTheme.colorScheme.primary.copy(alpha = 0.75f), borderShape)
                else Modifier,
            )
            .pointerInput(summary.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { pos ->
                        val c = coords
                        val root = c?.localToRoot(pos) ?: pos
                        dragOffset = Offset.Zero
                        dragState.start(currentSummary, root, listOf(summary.id), sourceFolderId, sourceSetId)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffset += dragAmount
                        dragState.updateTargets(dragState.startRoot + dragOffset)
                    },
                    onDragEnd = {
                        val src = dragState.dragging
                        val ids = dragState.dragIds
                        val folderId = dragState.overFolderId
                        val targetId = dragState.overProjectId
                        val pointerNow = dragState.pointer
                        val fromFolder = dragState.sourceFolderId
                        val fromSet = dragState.sourceSetId
                        val stillInsideSource = fromFolder != null && (
                            dragState.folderContainerBounds[fromFolder]?.contains(pointerNow) == true ||
                                dragState.folderBounds[fromFolder]?.contains(pointerNow) == true
                            )
                        val stillInsideSet = fromSet != null && dragState.setContainerBounds[fromSet]?.contains(pointerNow) == true
                        dragState.clear()
                        dragOffset = Offset.Zero
                        if (src != null) {
                            when {
                                folderId != null && folderId != fromFolder -> latestMove(src.id, folderId)
                                targetId != null && targetId != src.id -> latestMerge(src.id, targetId)
                                fromFolder != null && !stillInsideSource -> latestRemove(ids)
                                fromSet != null && !stillInsideSet -> latestRemoveSet(ids)
                            }
                        }
                    },
                    onDragCancel = {
                        dragOffset = Offset.Zero
                        dragState.clear()
                    },
                )
            },
    ) {
        ProjectCard(
            summary = summary,
            now = now,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            trailing = trailing,
        )
    }
}

@Composable
private fun ProjectCardActions(
    summary: ProjectSummary,
    onRename: (ProjectSummary) -> Unit,
    onDuplicate: (ProjectSummary) -> Unit,
    onDelete: (ProjectSummary) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { onRename(summary) },
            modifier = Modifier.size(30.dp),
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.Edit.toImageVector(),
                contentDescription = "编辑 ${summary.name} 的工程名",
                modifier = Modifier.size(17.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        IconButton(
            onClick = { onDuplicate(summary) },
            modifier = Modifier.size(30.dp),
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.Copy.toImageVector(),
                contentDescription = "复制 ${summary.name}",
                modifier = Modifier.size(17.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        IconButton(
            onClick = { onDelete(summary) },
            modifier = Modifier.size(30.dp),
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.Delete.toImageVector(),
                contentDescription = "删除 ${summary.name}",
                modifier = Modifier.size(17.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}