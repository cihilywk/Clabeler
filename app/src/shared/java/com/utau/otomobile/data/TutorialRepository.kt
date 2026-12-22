package com.utau.otomobile.data

import org.json.JSONObject

enum class TutorialBlockType { HEADING, PARAGRAPH, LIST, IMAGE, QUOTE, VIDEO }

data class TutorialBlock(
    val type: TutorialBlockType,
    val text: String = "",
    val level: Int = 2,
    val ordered: Boolean = false,
    val items: List<String> = emptyList(),
    val src: String = "",
    val alt: String = "",
    val poster: String = "",
)

data class TutorialArticle(
    val id: String,
    val title: String,
    val date: String,
    val url: String,
    val categoryId: String,
    val categoryName: String,
    val blocks: List<TutorialBlock>,
) {
    val plainText: String by lazy {
        buildString {
            append(title).append('\n')
            blocks.forEach { b ->
                when (b.type) {
                    TutorialBlockType.HEADING, TutorialBlockType.PARAGRAPH, TutorialBlockType.QUOTE -> append(b.text).append('\n')
                    TutorialBlockType.VIDEO -> append(b.text).append('\n').append(b.alt).append('\n')
                    TutorialBlockType.LIST -> b.items.forEach { append(it).append('\n') }
                    TutorialBlockType.IMAGE -> {}
                }
            }
        }
    }
    val readingMinutes: Int get() = (plainText.length / 420).coerceAtLeast(1)
}

data class TutorialCategory(
    val id: String,
    val name: String,
    val articles: List<TutorialArticle>,
)

data class TutorialLibrary(
    val title: String,
    val source: String,
    val author: String,
    val description: String,
    val categories: List<TutorialCategory>,
    val isApp: Boolean = false,
) {
    val allArticles: List<TutorialArticle> by lazy { categories.flatMap { it.articles } }
    val articleCount: Int get() = allArticles.size
    fun article(id: String): TutorialArticle? = allArticles.firstOrNull { it.id == id }
    fun indexOf(article: TutorialArticle): Int = allArticles.indexOfFirst { it.id == article.id }
    fun previous(article: TutorialArticle): TutorialArticle? = allArticles.getOrNull(indexOf(article) - 1)
    fun next(article: TutorialArticle): TutorialArticle? = allArticles.getOrNull(indexOf(article) + 1)

    fun search(rawQuery: String): List<TutorialSearchHit> {
        val q = rawQuery.trim()
        if (q.isEmpty()) return emptyList()
        return allArticles.mapNotNull { article ->
            val plain = article.plainText
            val titleHit = article.title.contains(q, ignoreCase = true)
            val bodyIndex = plain.indexOf(q, ignoreCase = true)
            if (!titleHit && bodyIndex < 0) return@mapNotNull null
            val snippet = if (bodyIndex >= 0) {
                val start = (bodyIndex - 24).coerceAtLeast(0)
                val end = (bodyIndex + q.length + 52).coerceAtMost(plain.length)
                val raw = plain.substring(start, end).replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
                (if (start > 0) "…" else "") + raw + (if (end < plain.length) "…" else "")
            } else {
                plain.lineSequence().drop(1).firstOrNull { it.isNotBlank() }?.take(72).orEmpty()
            }
            TutorialSearchHit(article, snippet, if (titleHit) 100 else 10)
        }.sortedByDescending { it.score }
    }
}

data class TutorialSearchHit(
    val article: TutorialArticle,
    val snippet: String,
    val score: Int,
)

fun interface ContentSource {
    fun readBytes(path: String): ByteArray
}

class FileContentSource(private val baseDir: java.io.File) : ContentSource {
    override fun readBytes(path: String): ByteArray = java.io.File(baseDir, path).readBytes()
}

object TutorialRepository {
    fun load(source: ContentSource, path: String = "tutorial/tutorial.json"): TutorialLibrary {
        val root = JSONObject(String(source.readBytes(path), Charsets.UTF_8))
        val cats = mutableListOf<TutorialCategory>()
        val ca = root.optJSONArray("categories") ?: return TutorialLibrary(
            root.optString("title", "UTAU 新手课"),
            root.optString("source", "https://www.bilibili.com/video/BV1pjCZzfEZF"),
            root.optString("author", "鹿群青_滚木版"),
            root.optString("description", ""),
            emptyList(),
        )
        for (ci in 0 until ca.length()) {
            val c = ca.getJSONObject(ci)
            val cid = c.getString("id")
            val cname = c.getString("name")
            val articles = mutableListOf<TutorialArticle>()
            val aa = c.optJSONArray("articles") ?: continue
            for (ai in 0 until aa.length()) {
                val a = aa.getJSONObject(ai)
                val blocks = mutableListOf<TutorialBlock>()
                val ba = a.optJSONArray("blocks") ?: continue
                for (bi in 0 until ba.length()) {
                    val b = ba.getJSONObject(bi)
                    val type = when (b.optString("type")) {
                        "heading" -> TutorialBlockType.HEADING
                        "paragraph" -> TutorialBlockType.PARAGRAPH
                        "list" -> TutorialBlockType.LIST
                        "image" -> TutorialBlockType.IMAGE
                        "video" -> TutorialBlockType.VIDEO
                        "quote" -> TutorialBlockType.QUOTE
                        else -> continue
                    }
                    val items = mutableListOf<String>()
                    b.optJSONArray("items")?.let { ia ->
                        for (ii in 0 until ia.length()) items += ia.optString(ii)
                    }
                    blocks += TutorialBlock(
                        type = type,
                        text = b.optString("text", ""),
                        level = b.optInt("level", 2),
                        ordered = b.optBoolean("ordered", false),
                        items = items,
                        src = b.optString("src", ""),
                        alt = b.optString("alt", ""),
                        poster = b.optString("poster", ""),
                    )
                }
                articles += TutorialArticle(
                    id = a.getString("id"),
                    title = a.getString("title"),
                    date = a.optString("date", ""),
                    url = a.optString("url", ""),
                    categoryId = cid,
                    categoryName = cname,
                    blocks = blocks,
                )
            }
            cats += TutorialCategory(cid, cname, articles)
        }
        return TutorialLibrary(
            title = root.optString("title", "UTAU 新手课"),
            source = root.optString("source", "https://www.bilibili.com/video/BV1pjCZzfEZF"),
            author = root.optString("author", "鹿群青_滚木版"),
            description = root.optString("description", ""),
            categories = cats,
        )
    }

    /** Built-in Clabeler guide. Kept first in the tutorial page with higher priority than external docs. */
    fun appTutorials(): TutorialLibrary {
        fun heading(text: String) = TutorialBlock(type = TutorialBlockType.HEADING, text = text, level = 2)
        fun p(text: String) = TutorialBlock(type = TutorialBlockType.PARAGRAPH, text = text)
        fun list(vararg items: String) = TutorialBlock(type = TutorialBlockType.LIST, items = items.toList())
        fun quote(text: String) = TutorialBlock(type = TutorialBlockType.QUOTE, text = text)
        fun img(src: String, caption: String) = TutorialBlock(type = TutorialBlockType.IMAGE, src = src, alt = caption)
        fun article(
            id: String,
            title: String,
            categoryId: String,
            categoryName: String,
            date: String,
            blocks: List<TutorialBlock>,
        ) = TutorialArticle(
            id = id,
            title = title,
            date = date,
            url = "",
            categoryId = categoryId,
            categoryName = categoryName,
            blocks = blocks,
        )

        val start = "本软件 · 快速上手"
        val editor = "本软件 · 标注编辑"
        val manage = "本软件 · 工程与外观"
        val importArticle = article(
            id = "app_import",
            title = "导入音源：文件夹、ZIP 与 CLB / 旧版 CLTO",
            categoryId = "app_start",
            categoryName = start,
            date = "2026-12",
            blocks = listOf(
                p("主界面只保留「导入音源文件夹」和「导入 ZIP」两个入口。CLB 与旧版 .clto 文件不需要单独导入，直接放进音源文件夹或压缩包里即可。"),
                img(
                    "images/app_home_import.png",
                    "红圈 1：导入音源文件夹；红圈 2：导入 ZIP；红圈 3：试用示例工程，可先熟悉界面。",
                ),
                heading("放在哪里都能识别"),
                list(
                    "CLB / CLTO 放在音源根目录、子文件夹或压缩包任意一层都可以，扫描会递归查找。",
                    "如果同时存在 WAV 与 oto.ini，会按 oto.ini 自动匹配并拆分多个音阶子工程。",
                    "旧版 CLTO 只有文字标注、没有独立 oto.ini 时也能解析，系统会为未标注的 WAV 补默认条目。",
                ),
                heading("识别到工程文件后怎么选"),
                list(
                    "按 CLB / CLTO 继续编辑：保留原有别名、参数和完成状态，适合接着上次的工程做。",
                    "作为新音源导入：忽略工程文件，重新选择模板生成一套新的标注；旧版 CLTO 也能走这个入口。",
                ),
                quote("提示：ZIP 里如果有多套音阶，会分别创建子工程，并在历史工程里按堆叠卡片显示。"),
            ),
        )
        val editorBasic = article(
            id = "app_editor_basics",
            title = "认识标注编辑页：五条线、频谱与参数面板",
            categoryId = "app_editor",
            categoryName = editor,
            date = "2026-12",
            blocks = listOf(
                p("编辑页上方是可缩放波形与频谱，中间是播放与完成按钮，下方是四条操作按钮和五条原音设定参数。"),
                img(
                    "images/app_editor_overview.png",
                    "红圈 1：标注锁定开关；红圈 2：波形与频谱，可双指缩放、单指平移；红圈 3：上一条 / 下一条 / 条目 / 目录；红圈 4：五条参数线。",
                ),
                heading("五条彩色标注线"),
                list(
                    "左边界（橙）：裁掉发音前的空白，对应 offset。",
                    "先行发声（红）：节奏基准点；拖动时红色线会吸附到当前步进。",
                    "重叠（绿）：与上一音的交叉区域，负值表示提前开始。",
                    "固定范围（蓝）：先行发声后到固定区结束的不拉伸区域。",
                    "右边界（紫）：原音结束位置，正值表示距离 WAV 末尾的留白。",
                ),
                heading("参数与数值输入"),
                list(
                    "点按任一行可选中该参数，波形中的对应标注线会变粗并显示当前数值。",
                    "点按数值框可以用键盘精确输入；左右两侧的 － / ＋ 按步进微调。",
                    "双击彩色圆点可把当前参数重置为 0。",
                ),
                quote("工具条的「条目」集中了编辑别名、复制条目、新增条目、删除等操作；「目录」查看全部条目。"),
            ),
        )
        val editorLock = article(
            id = "app_editor_lock",
            title = "锁定、频谱缩放与横屏自适应",
            categoryId = "app_editor",
            categoryName = editor,
            date = "2026-12",
            blocks = listOf(
                p("编辑页的锁定按钮不是旋转屏幕开关，而是「标注线锁定」：打开后，先行发声作为父级，其余四条线作为子级一起移动。竖屏时在右上角用锁形图标，横屏时在工具条最后一格用文字「锁定父级 / 解锁父级」显示。"),
                img(
                    "images/app_editor_lock.png",
                    "红圈 1：顶部锁定按钮，点亮表示已进入父级锁定；红圈 2：先行发声父级；红圈 3：频谱区域，可在频谱区拖动或双指缩放。",
                ),
                heading("锁定后的行为"),
                list(
                    "拖动先行发声线时，左边界、重叠、固定范围、右边界会按相同毫秒偏移整体平移，相对距离保持不变。",
                    "子级线条不能单独拖动或微调，避免误操作；需要单独修改时请先点锁按钮解锁。",
                    "锁定状态下数值输入与重置也遵循先行发声父级规则。",
                ),
                heading("频谱平移与缩放"),
                list(
                    "双指在波形或频谱区域捏合可缩放 1×–6×；放大后单指左右拖动可平移视口。",
                    "频谱按当前视口做亚像素平移，拖动时不再逐列闪烁或抖动。",
                    "锁定时顶部会显示「已锁定 · 先行发声父级」，波形标题处也能确认状态。",
                ),
                heading("横屏排版"),
                p("手机横屏或平板/大屏设备会自动切换横屏模板：左侧上方是标注卡片（波形与频谱），工具条和原音设定参数排在标注卡片下方；右侧是常驻目录卡片，点按任意条目即可切换。原「目录」按钮的位置改为文字版的「锁定父级 / 解锁父级」开关。竖屏按屏幕宽度自适应铺满左右，不再留固定比例边框。"),
                p("教程阅读页在横屏/平板下也会切换横屏文档模板：左侧是概要卡片和「当前教程集目录」，可直接点按切换同教程集中的其他文章；右侧是随滚动阅读的正文。"),
            ),
        )
        val historyArticle = article(
            id = "app_history",
            title = "历史工程：子工程堆叠、复制与重命名",
            categoryId = "app_manage",
            categoryName = manage,
            date = "2026-12",
            blocks = listOf(
                p("历史工程页集中管理所有本地工程。多音阶 ZIP 拆分出的子工程会堆叠成一组，末尾有可展开的卡片提示。"),
                img(
                    "images/app_history_stack.png",
                    "红圈 1：展开 / 收起多音阶子工程；红圈 2：堆叠卡片，点击主卡片仍按原方式继续标注；红圈 3：复制与重命名等工程操作按钮。",
                ),
                heading("堆叠子工程"),
                list(
                    "一个主卡片代表一组同源音源，底部叠影表示还有子工程。",
                    "点击「展开」查看每一层子工程并分别进入；再次点击收起，减少列表占用。",
                ),
                heading("复制与重命名"),
                list(
                    "复制工程会连同 WAV 样本一起复制一份，名称自动追加「副本」「副本 2」，方便做对比实验。",
                    "点铅笔按钮可编辑工程名，名称会自动去重并立即刷新列表与顶部统计。",
                    "删除按钮只删除应用内工程副本，不会删除原始文件。",
                ),
            ),
        )
        val themeArticle = article(
            id = "app_theme",
            title = "自定义主题色与外观设置",
            categoryId = "app_manage",
            categoryName = manage,
            date = "2026-12",
            blocks = listOf(
                p("设置页可以切换系统 / 浅色 / 深色主题，并在预设主题色之外自定义 RGB 主题色。"),
                img(
                    "images/app_theme_color.png",
                    "红圈 1：主题色预设色板与「自定义」按钮；红圈 2：主题模式切换，跟随系统时自动适配浅色与深色。",
                ),
                heading("自定义主题色"),
                list(
                    "点预设色会立即改变按钮、进度条、选中态与导航指示块颜色。",
                    "点「自定义」可输入 RGB 并实时预览，保存后下次启动仍会保留。",
                    "主题色与浅色 / 深色模式互不冲突，可以分别组合。",
                ),
                heading("其他阅读与编辑设置"),
                list(
                    "教程正文字号可在设置页选择小 / 标准 / 大 / 特大，阅读页也能用右上角 Aa 快速切换。",
                    "拖动步进决定波形标注线的吸附精度；允许负重叠适合部分 VCV / 连续音。",
                ),
            ),
        )
        return TutorialLibrary(
            title = "Clabeler 本软件教程",
            source = "",
            author = "Clabeler",
            description = "本软件内置使用指南：导入、标注编辑、频谱缩放、工程管理与主题外观。",
            categories = listOf(
                TutorialCategory("app_start", start, listOf(importArticle)),
                TutorialCategory("app_editor", editor, listOf(editorBasic, editorLock)),
                TutorialCategory("app_manage", manage, listOf(historyArticle, themeArticle)),
            ),
            isApp = true,
        )
    }
}
