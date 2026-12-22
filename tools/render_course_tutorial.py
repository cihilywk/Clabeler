#!/usr/bin/env python3
"""Generate the self-authored Clabeler course library and its local artwork.

Run from the project root:
    python3 tools/render_course_tutorial.py

Outputs:
    app/src/main/assets/tutorial/tutorial.json
    app/src/main/assets/tutorial/images/course/*.png
"""
from __future__ import annotations

import json
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "app" / "src" / "main" / "assets" / "tutorial"
IMG = OUT / "images" / "course"
FONT_BOLD = ROOT / "app" / "src" / "main" / "res" / "font" / "harmonyos_sans_sc_bold.ttf"
FONT_MED = ROOT / "app" / "src" / "main" / "res" / "font" / "harmonyos_sans_sc_medium.ttf"
FONT_REG = ROOT / "app" / "src" / "main" / "res" / "font" / "harmonyos_sans_sc_regular.ttf"

CREAM = (248, 245, 238)
INK = (28, 31, 38)
MUTED = (105, 108, 120)
BLUE = (47, 107, 255)
ORANGE = (232, 121, 28)
RED = (255, 59, 48)
GREEN = (18, 165, 148)
PURPLE = (124, 92, 255)

PALETTES = {
    "basics": ((226, 239, 255), (247, 250, 255), BLUE),
    "oto": ((255, 238, 221), (255, 249, 242), ORANGE),
    "desktop": ((224, 246, 242), (245, 253, 251), GREEN),
    "advanced": ((239, 232, 255), (249, 246, 255), PURPLE),
    "diffsinger": ((255, 231, 240), (255, 247, 250), (217, 72, 122)),
}


def font(size: int, weight: str = "bold") -> ImageFont.FreeTypeFont:
    path = {"bold": FONT_BOLD, "med": FONT_MED, "reg": FONT_REG}[weight]
    return ImageFont.truetype(str(path), size)


def wrap(text: str, fnt: ImageFont.FreeTypeFont, max_width: int) -> list[str]:
    lines: list[str] = []
    for para in text.split("\n"):
        cur = ""
        for ch in para:
            trial = cur + ch
            if cur and fnt.getlength(trial) > max_width:
                lines.append(cur)
                cur = ch
            else:
                cur = trial
        lines.append(cur)
    return lines


def rounded(draw: ImageDraw.ImageDraw, xy, radius: int, fill, outline=None, width: int = 1):
    draw.rounded_rectangle(xy, radius=radius, fill=fill, outline=outline, width=width)


def make_poster(name: str, chip: str, title: str, subtitle: str, palette_key: str, motif: str, index: int):
    w, h = 1280, 720
    c1, c2, accent = PALETTES[palette_key]
    img = Image.new("RGB", (w, h), c2)
    d = ImageDraw.Draw(img)
    for y in range(h):
        t = y / max(1, h - 1)
        col = tuple(int(c1[i] * (1 - t) + c2[i] * t) for i in range(3))
        d.line([(0, y), (w, y)], fill=col)
    # soft decorative circles
    d.ellipse((870, -230, 1500, 400), fill=tuple(min(255, c + 8) for c in accent))
    d.ellipse((980, 430, 1320, 770), fill=(255, 255, 255))
    rounded(d, (64, 58, 378, 116), 29, (255, 255, 255), accent, 2)
    d.text((94, 73), chip, font=font(27, "med"), fill=accent)
    d.text((64, 160), title, font=font(66, "bold"), fill=INK)
    # Subtitle wrapped
    d.text((66, 350), subtitle, font=font(30, "reg"), fill=MUTED)
    d.text((66, 626), "鹿群青_滚木版 · UTAU 新手课", font=font(27, "med"), fill=INK)
    d.text((1052, 637), f"{index:02d} / 12", font=font(24, "med"), fill=accent)

    # Small motif card on the right
    rounded(d, (824, 196, 1196, 552), 38, (255, 255, 255), tuple(min(255, c + 20) for c in accent), 2)
    cx, cy = 1010, 374
    if motif == "wave":
        for i in range(27):
            x = 870 + i * 11
            amp = 28 + int(56 * abs((i % 9) - 4) / 4)
            d.line([(x, cy - amp), (x, cy + amp)], fill=accent, width=5)
    elif motif == "lines":
        cols = [ORANGE, RED, GREEN, BLUE, PURPLE]
        for i, c in enumerate(cols):
            x = 890 + i * 58
            d.line([(x, 270), (x, 486)], fill=c, width=7)
            d.ellipse((x - 12, 254, x + 12, 278), fill=c)
            d.ellipse((x - 12, 478, x + 12, 502), fill=c)
    elif motif == "phone":
        rounded(d, (943, 246, 1077, 508), 27, (28, 32, 42))
        rounded(d, (954, 260, 1066, 486), 17, (247, 250, 255))
        d.line([(968, 330), (990, 318), (1012, 348), (1038, 326), (1054, 340)], fill=accent, width=5)
        rounded(d, (982, 492, 1038, 500), 4, (180, 185, 196))
    elif motif == "folder":
        rounded(d, (882, 274, 1050, 356), 20, accent)
        rounded(d, (902, 300, 1156, 492), 24, (255, 255, 255), accent, 3)
        for i, t in enumerate(["character.txt", "oto.ini", "*.wav", "readme.txt"]):
            d.text((930, 326 + i * 37), t, font=font(22, "med"), fill=INK)
    elif motif == "curve":
        pts = [(880, 410), (930, 370), (980, 390), (1030, 312), (1080, 348), (1130, 288), (1160, 318)]
        d.line(pts, fill=accent, width=7, joint="curve")
        d.line([(870, 470), (1160, 470)], fill=(220, 220, 225), width=2)
        d.line([(870, 282), (870, 480)], fill=(220, 220, 225), width=2)
    else:
        d.ellipse((938, 292, 1084, 438), fill=tuple(min(255, c + 12) for c in accent))
        d.polygon([(986, 332), (986, 404), (1046, 368)], fill=(255, 255, 255))

    img.save(IMG / name, optimize=True)


def make_lines_diagram():
    w, h = 1600, 900
    img = Image.new("RGB", (w, h), CREAM)
    d = ImageDraw.Draw(img)
    d.text((70, 56), "五条线，各管一件事", font=font(56), fill=INK)
    d.text((72, 135), "所有值都从「左边界」开始量；改左边界，其余四条会跟着平移。", font=font(27, "reg"), fill=MUTED)
    rounded(d, (60, 206, 1540, 826), 34, (20, 24, 34))
    # waveform
    base_y = 544
    for i in range(84):
        x = 140 + i * 16
        amp = 28 + int(92 * abs((i % 11) - 5) / 5)
        d.line([(x, base_y - amp), (x, base_y + amp)], fill=(216, 224, 240), width=4)
    d.line([(120, base_y), (1470, base_y)], fill=(76, 86, 106), width=2)
    marks = [
        (250, ORANGE, "左边界", "offset", "切掉发音前的空白"),
        (430, RED, "先行发声", "preutterance", "节奏基准点"),
        (570, GREEN, "重叠", "overlap", "与上一音交叉"),
        (780, BLUE, "固定范围", "fixed", "不拉伸区结束"),
        (1110, PURPLE, "右边界", "cutoff", "切掉尾部空白"),
    ]
    for x, col, label, en, note in marks:
        d.line([(x, 282), (x, 742)], fill=col, width=8)
        d.ellipse((x - 14, 262, x + 14, 290), fill=col)
        rounded(d, (x - 52, 762, x + 52, 808), 16, (255, 255, 255))
        d.text((x - 40, 765), label, font=font(23, "bold"), fill=INK)
        d.text((x - 48, 214), en, font=font(20, "reg"), fill=(200, 208, 224))
        d.text((x - 80, 672), note, font=font(19, "reg"), fill=(210, 216, 230))
    # fixed band highlight
    d.rectangle((250, 500, 780, 742), fill=None, outline=BLUE, width=4)
    d.text((70, 842), "Clabeler 里：橙 = 左边界，红 = 先行发声，绿 = 重叠，蓝 = 固定范围，紫 = 右边界。", font=font(24, "med"), fill=INK)
    img.save(IMG / "five_lines.png", optimize=True)


def make_workflow_diagram():
    w, h = 1600, 900
    img = Image.new("RGB", (w, h), (247, 250, 255))
    d = ImageDraw.Draw(img)
    d.text((70, 58), "从一条录音，到能唱的 oto", font=font(56), fill=INK)
    d.text((72, 136), "Clabeler 负责第 3–4 步；前面的录音与命名越整齐，后面越省力。", font=font(27, "reg"), fill=MUTED)
    steps = [
        ("1", "准备录音表", "CV / CVV / CVVC / VCV\n或其他 a_ka、a ka"),
        ("2", "RecStar 录音", "逐行提示，保留前后余白\n固定嘴距与增益"),
        ("3", "导入音源", "文件夹 / ZIP 都可\n自动识别多音阶"),
        ("4", "手机标 oto", "模板生成 → 放频谱 → 拖线\n试听左右边界"),
        ("5", "打包交付", "核对文件层级与编码\n配音源说明和 readme"),
    ]
    x0, y0, gap = 64, 250, 300
    for i, (num, title, desc) in enumerate(steps):
        x = x0 + i * gap
        accent = [BLUE, (88, 86, 214), ORANGE, GREEN, PURPLE][i]
        rounded(d, (x, y0, x + 252, y0 + 400), 28, (255, 255, 255), accent, 3)
        rounded(d, (x + 22, y0 + 24, x + 82, y0 + 84), 18, accent)
        d.text((x + 40, y0 + 31), num, font=font(32), fill=(255, 255, 255))
        d.text((x + 22, y0 + 118), title, font=font(29), fill=INK)
        for j, line in enumerate(desc.split("\n")):
            d.text((x + 22, y0 + 184 + j * 39), line, font=font(21, "reg"), fill=MUTED)
        if i < 4:
            ax = x + 262
            d.line([(ax, y0 + 200), (ax + 24, y0 + 200)], fill=(160, 168, 184), width=4)
            d.polygon([(ax + 24, y0 + 190), (ax + 24, y0 + 210), (ax + 38, y0 + 200)], fill=(160, 168, 184))
    d.text((70, 770), "提示：模板生成不是终点，先全量听一遍，再逐条微调左边界与先行发声。", font=font(26, "med"), fill=INK)
    img.save(IMG / "workflow.png", optimize=True)


def make_package_diagram():
    w, h = 1600, 900
    img = Image.new("RGB", (w, h), (246, 252, 250))
    d = ImageDraw.Draw(img)
    d.text((70, 58), "打包前，先看这一层", font=font(56), fill=INK)
    d.text((72, 136), "压缩包双击进去应该直接看到音源根目录，而不是再多套一层同名文件夹。", font=font(27, "reg"), fill=MUTED)
    rounded(d, (70, 230, 770, 800), 30, (255, 255, 255), GREEN, 3)
    d.text((104, 264), "星尘_CV/  ← 直接压缩这一层", font=font(30), fill=INK)
    tree = [
        ("├─ character.txt", "角色名、读法、作者"),
        ("├─ readme.txt", "使用规约与署名"),
        ("├─ oto.ini", "UTF-8 / Shift_JIS 按引擎要求"),
        ("├─ a.wav", "每个音节的采样"),
        ("├─ ka.wav", ""),
        ("├─ prefix.map", "可选：多音阶映射"),
        ("└─ presamp.ini", "可选：拆音配置"),
    ]
    for i, (name, note) in enumerate(tree):
        d.text((112, 332 + i * 57), name, font=font(25, "med"), fill=INK)
        if note:
            d.text((442, 335 + i * 57), note, font=font(19, "reg"), fill=MUTED)
    rounded(d, (830, 230, 1530, 800), 30, (255, 255, 255), ORANGE, 3)
    d.text((866, 264), "交付前 4 项自检", font=font(30), fill=INK)
    checks = [
        ("1", "层级", "解压后没有多余嵌套目录"),
        ("2", "完整", "oto.ini 引用的 wav 都存在"),
        ("3", "试听", "至少抽查 5 条，左右边界正确"),
        ("4", "规约", "readme 写明再配布、商用与署名"),
    ]
    for i, (n, title, body) in enumerate(checks):
        y = 344 + i * 105
        rounded(d, (866, y, 922, y + 56), 16, ORANGE)
        d.text((883, y + 8), n, font=font(25), fill=(255, 255, 255))
        d.text((942, y - 2), title, font=font(27), fill=INK)
        d.text((942, y + 38), body, font=font(21, "reg"), fill=MUTED)
    img.save(IMG / "package_tree.png", optimize=True)


def make_community_diagram():
    w, h = 1600, 900
    img = Image.new("RGB", (w, h), (249, 246, 255))
    d = ImageDraw.Draw(img)
    d.text((70, 58), "社区规矩：先看规约，再动手", font=font(56), fill=INK)
    d.text((72, 136), "不同作者的条款不一样；拿不准时，直接去问作者，别靠默认。", font=font(27, "reg"), fill=MUTED)
    rounded(d, (70, 232, 770, 788), 30, (255, 255, 255), PURPLE, 3)
    d.text((108, 268), "先取得作者同意", font=font(34), fill=PURPLE)
    asks = ["二次配布声库或改过的 oto", "商用、接入服务或 AI 训练", "搬运教程、立绘、试听素材", "在不熟悉的平台转载下载链接"]
    for i, t in enumerate(asks):
        y = 360 + i * 88
        d.ellipse((108, y + 8, 128, y + 28), fill=PURPLE)
        d.text((146, y), t, font=font(27, "reg"), fill=INK)
    rounded(d, (830, 232, 1530, 788), 30, (255, 255, 255), GREEN, 3)
    d.text((868, 268), "通常可以直接做", font=font(34), fill=GREEN)
    oks = ["先读 readme，按署名格式标注", "保留 original 文件，不覆盖原包", "按作者允许的音域和用途使用", "遇到条款冲突，以作者最新回复为准"]
    for i, t in enumerate(oks):
        y = 360 + i * 88
        d.ellipse((868, y + 8, 888, y + 28), fill=GREEN)
        d.text((906, y), t, font=font(27, "reg"), fill=INK)
    d.text((70, 836), "记住：免费 ≠ 无版权；能下载 ≠ 能再配布。", font=font(27, "med"), fill=INK)
    img.save(IMG / "community_rules.png", optimize=True)


def block(kind: str, **kwargs):
    return {"type": kind, **kwargs}


def heading(text: str, level: int = 2):
    return block("heading", text=text, level=level)


def para(text: str):
    return block("paragraph", text=text)


def items(*lines: str, ordered: bool = False):
    return block("list", items=list(lines), ordered=ordered)


def image(src: str, alt: str):
    return block("image", src=f"images/course/{src}", alt=alt)


def video(p: int, title: str, meta: str, poster: str):
    return block(
        "video",
        text=title,
        alt=meta,
        src=f"https://www.bilibili.com/video/BV1pjCZzfEZF?p={p}",
        poster=f"images/course/{poster}",
    )


def quote(text: str):
    return block("quote", text=text)


def build_dataset():
    articles = []

    def article(aid, title, category, blocks, p, chip, subtitle, palette, motif):
        poster = f"poster_{aid}.png"
        img_title = title
        if len(img_title) > 18:
            img_title = img_title[:18]
        make_poster(poster, chip, img_title, subtitle, palette, motif, p)
        # Put the video card immediately after the opening paragraph, before longer notes.
        if len(blocks) >= 1 and blocks[0]["type"] == "paragraph":
            blocks.insert(1, video(p, title, subtitle, poster))
        else:
            blocks.insert(0, video(p, title, subtitle, poster))
        articles.append({
            "id": aid,
            "title": title,
            "date": "2026-12",
            "url": f"https://www.bilibili.com/video/BV1pjCZzfEZF?p={p}",
            "categoryId": category,
            "blocks": blocks,
        })

    # 1
    article(
        "lesson_00_recording", "0.5 录音篇：录音表、RecStar 与清浊音", "course_basics",
        [
            para("录音不是把麦克风打开逐字念。先确定录音表，再让每个音节保持同样的嘴距、增益和前后余白，后面的 oto 才有稳定的波形可以对齐。"),
            heading("录音表从哪里来"),
            items(
                "声库作者随包提供的录音表：直接照表录，不要擅自加减行。",
                "B 碗与公开配布页：确认规约允许该录音表用于自制音源。",
                "OpenUtau 官方推荐清单：适合日语 CV、VCV、CVVC 入门。",
                "自建录音表时，先用 a_ka、a ka 这类可拆分的音节测试，再扩展整表。",
            ),
            heading("RecStar 怎么用"),
            items(
                "新建录音表并检查每行提示：列表里通常是假名或罗马音，录错哪一行就单独重录。",
                "每个文件前留一小段静音、尾巴多留 100–200 ms，方便之后设置左边界和右边界。",
                "全程别调增益和麦克风距离；一口气录完再回听，比边录边修更稳。",
            ),
            heading("清音、浊音、拗音"),
            items(
                "清音：声带不明显振动，如 ka、sa、ta；波形更细、更干净。",
                "浊音：声带振动，如 ga、za、da、ba；注意不要和清音混得一样。",
                "拗音：きゃ、しゅ、ちょ 这类由小假名组成的拍，录音表里通常是一个整体，不要拆成两行。",
            ),
            quote("判断标准：同一条录音表里，每个文件的起点、音高和音量应尽量一致；宁可多录一遍，不要靠后期硬拉。"),
        ],
        1, "UTAU 新手课 0.5", "录音表怎么找 · RecStar · 清浊音与拗音", "basics", "wave",
    )

    # 2
    article(
        "lesson_02_phone_bank", "第 02 期：手机上装声库", "course_basics",
        [
            para("手机端用 OpenUtau 或标注工具时，最常见的问题不是声库坏了，而是压缩包解压后多套了一层文件夹，导致软件找不到 character.txt 与 oto.ini。"),
            heading("安装顺序"),
            items(
                "先看压缩包里有没有一个明确的音源根目录；根目录里应直接看到 character.txt、oto.ini 和 wav 文件。",
                "用文件管理器选择「解压到当前目录」，不要解压完再手动套一层同名文件夹。",
                "在 OpenUtau 里导入声库或把文件夹放进它提示的声库目录，重启后再选歌手。",
                "只是检查或改 oto 时，可以直接把 ZIP 交给 Clabeler，不需要先解压。",
            ),
            heading("装不上时先查这三项"),
            items(
                "压缩包是否带密码、是否分卷；分卷要全部放在同一目录。",
                "是否把 macOS 的 __MACOSX、.DS_Store 一起打包或解压出来。",
                "oto.ini 的编码是否匹配引擎要求；旧版 UTAU 对 Shift_JIS 更敏感，OpenUtau 多以 UTF-8 为主。",
            ),
            quote("别在聊天软件里直接点开压缩包再另存单个文件，那样很容易丢掉目录结构。"),
        ],
        3, "第 02 期", "手机装声库 · 目录层级 · 导入排查", "basics", "folder",
    )

    # 3
    article(
        "lesson_files", "补篇：文件放哪，软件才找得到", "course_basics",
        [
            para("一个 UTAU 音源不是只有 wav。把每个文件的职责分清楚，打包、换电脑和手机导入都会少踩很多坑。"),
            heading("根目录里常见的文件"),
            items(
                "character.txt：角色名、读音、作者等基础信息；有些引擎靠它识别歌手。",
                "oto.ini：每条 wav 对应的别名和五条线参数，是本软件主要编辑的文件。",
                "wav：原声采样；文件名与 oto 里的 sample 列必须对得上。",
                "readme.txt：使用规约、署名与再配布条件，不要删除。",
                "prefix.map / presamp.ini：多音阶与拆音配置，按需求保留。",
            ),
            heading("Clabeler 的目录习惯"),
            para("Clabeler 导入后会把工程放在应用私有目录，原文件夹和 ZIP 不会被修改；需要交给别人时，导出 .clb 或回写 oto.ini 再打包。"),
            quote("旧版 UTAU 路径尽量用英文和数字；虽然 Clabeler 支持中文名，给旧引擎用时仍要避免特殊符号。"),
        ],
        4, "补篇", "文件放哪 · 每个文件的作用", "basics", "folder",
    )

    # 4
    article(
        "lesson_01_five_lines", "01 五条线：一行 oto.ini 在决定什么", "course_oto",
        [
            para("oto.ini 的一行不是一个时间点，而是五个互相牵连的边界。先理解每条线在听感上负责什么，再拖动会快很多。"),
            image("five_lines.png", "五条线从「左边界」开始量：左边界、先行发声、重叠、固定范围、右边界。"),
            heading("从左到右看五条线"),
            items(
                "左边界 / offset：切掉发音前的空白与噪声；向右拖太多会切掉辅音开头。",
                "先行发声 / preutterance：子音结束、元音真正开始的位置；太小会晚，太大会抢拍。",
                "重叠 / overlap：和上一个音的交叉量；太小发硬，太大容易糊掉辅音。",
                "固定范围 / fixed：这一区不拉伸；太短会让辅音被拉长，太长会减少可拉伸的元音。",
                "右边界 / cutoff：从哪里截断尾部；切得太早会让长音突然消失。",
            ),
            heading("在 Clabeler 里对应哪里"),
            items(
                "橙线 = 左边界，红线 = 先行发声，绿线 = 重叠，蓝线 = 固定范围，紫线 = 右边界。",
                "数值都以左边界为起点；拖动左边界时，其余四条会保持相对位置一起移动。",
                "先放大看波形与频谱，再用双指缩放；不确定时先听，不要只盯数字。",
            ),
            quote("常见误区：五条线不是越整齐越好，而是要让「辅音完整、元音可拉、衔接不糊」。"),
        ],
        2, "第 01 期", "五条线分别决定什么 · 波形与拖动顺序", "oto", "lines",
    )

    # 5
    article(
        "lesson_03_phone_oto", "第 03 期：手机标 oto", "course_oto",
        [
            para("手机标 oto 的关键是：先用模板把大部分默认值铺好，再集中修正少数明显不对的行。Clabeler 的放大、锁定和左右边界试听就是为这一步准备的。"),
            image("workflow.png", "从录音表到打包的 5 步流程；Clabeler 覆盖导入、模板生成、拖线与试听。"),
            heading("推荐操作顺序"),
            items(
                "导入文件夹或 ZIP，按音源选择模板；没有 oto.ini 时直接按模板生成。",
                "中文 / 日本語 / 其他 × CV / CVV / CVVC / VCV 共 12 套模板；其他会把 a_ka、a ka 拆成 a、ka，再按所选拆法补别名。",
                "先全量抽查：左边界是否切到辅音、先行发声是否贴近元音起点、右边界是否截掉尾音。",
                "打开「锁定父级」后拖先行发声，其余四条会一起平移；需要单独微调再解锁。",
                "播放只走左右边界之间，确认这一条没有问题后再点完成。",
            ),
            heading("容易漏掉的两件事"),
            items(
                "别名：CVVC/VCV 的过渡别名（如 a k、a ka）是否和拆音方案一致。",
                "重叠为负：部分连续音或声库需要负 overlap，先在设置里允许负重叠。",
            ),
            quote("先在模板上求「全部能唱」，再求「每个都好听」；顺序反了会在手机上来回返工。"),
        ],
        5, "第 03 期", "模板生成 · 放大拖线 · 左右边界试听", "oto", "phone",
    )

    # 6
    article(
        "lesson_pack", "补篇 2：怎么打包才不返工", "course_oto",
        [
            para("打包不是把文件夹右键压缩就结束。先确认根目录、文件完整性和说明文档，再生成压缩包，能避免对方解压后看不到声库。"),
            image("package_tree.png", "打包层级与 4 项自检：根目录、完整性、试听、使用规约。"),
            heading("建议的检查顺序"),
            items(
                "进入音源文件夹，确认 character.txt、oto.ini、readme.txt 与 wav 在同一层。",
                "随机抽查 5 条标注，在 Clabeler 里播放左右边界，确认没有被截断或穿到下一个音。",
                "确认 oto.ini 的编码与目标引擎匹配；Clabeler 写回前会保留原编码。",
                "回到上一级目录，压缩音源文件夹本身；不要在压缩包里混入 __MACOSX 或缓存目录。",
                "解压到另一个空目录再试一次，确认没有「套娃」目录。",
            ),
            heading("readme 里至少要写"),
            items(
                "音源名称、作者与录音者署名格式。",
                "允许的用途、是否允许商用、是否允许改声与二次配布。",
                "原始采样来自谁、是否包含第三方素材或字体。",
            ),
            quote("给别人测试前，先自己从一个全新的空文件夹解压并导入一次；九成打包问题都会在这步暴露。"),
        ],
        6, "补篇 2", "根目录层级 · 完整性检查 · readme", "oto", "folder",
    )

    # 7
    article(
        "lesson_04_desktop_ou", "第 04 期：电脑版 OpenUtau 用起来", "course_desktop",
        [
            para("电脑端用来做整体验证最快：把标好的声库放进 OpenUtau，导入一段简单旋律，听听辅音、长音和连音是否成立。"),
            heading("最小可用流程"),
            items(
                "安装 OpenUtau 后，在歌手页导入音源文件夹，确认歌手与音素器被识别。",
                "新建工程，把 tempo 设成适合试听的值；先写 4–8 个音，不要一上来就整首。",
                "分别测试短音、长音、连续同音和跨音高，听是否有辅音延迟或尾音被截。",
                "选择需要的渲染器 / 重采样器；不同渲染器会放大不同问题，至少用默认设置复核一次。",
                "确认没问题再导出 wav；发现异常就回到 Clabeler 修对应行，而不是在工程里硬改。",
            ),
            heading("用 OpenUtau 反查 oto 问题"),
            items(
                "辅音晚了：先看先行发声是否太小。",
                "长音中途突变：看固定范围和右边界是否切进了不稳定波形。",
                "两个字黏在一起：看重叠是否过大，或 VC 过渡别名缺失。",
            ),
            quote("试听时只改一个变量：一次只动一条线，才知道是哪条线带来的变化。"),
        ],
        7, "第 04 期", "导入歌手 · 基础工程 · 导出前的试听", "desktop", "curve",
    )

    # 8
    article(
        "lesson_05_project_source", "第 05 期：工程文件从哪来", "course_desktop",
        [
            para("调声用的 UST、MIDI 与工程文件不是软件自带的。先用合法来源拿到旋律，再确认作者对二次填词、配布与署名的要求。"),
            heading("常见来源"),
            items(
                "自己扒谱或自己写旋律：最自由，也最清楚授权边界。",
                "B 站 / YouTube 公开的 UST 配布：先看简介与 readme 的署名、改编和再配布条款。",
                "MIDI 资源：注意是否只允许个人练习；不要把它们当成可随意再分发的素材。",
                "商业曲：翻唱与投稿前确认词曲版权和平台规则，不要只看出处有没有视频。",
            ),
            heading("整理工程"),
            items(
                "把 UST、伴奏、人声轨放到同一个工程目录，文件名写清楚来源。",
                "打开后先核对 BPM、拍号和音高基准，别急着填词。",
                "需要改调或拆轨时保留原文件副本；导出时按平台要求选择采样率。",
            ),
            quote("找不到来源的工程，不要直接拿来投稿；先补授权信息，或换成自己扒的旋律。"),
        ],
        8, "第 05 期", "UST 来源 · 授权检查 · 工程整理", "desktop", "folder",
    )

    # 9
    article(
        "lesson_06_community", "第 06 期：社区规矩", "course_advanced",
        [
            para("UTAU 社区靠作者与使用者的默契运转。每个音源、教程、模型都有自己的规约；免费下载不等于可以再次上传。"),
            image("community_rules.png", "社区规矩速查：哪些要先问作者，哪些通常可以直接做。"),
            heading("发布前先问自己"),
            items(
                "二次配布：是否把别人的声库、oto、立绘或教程重新打包发给别人？先取得授权。",
                "商用与 AI：广告、付费服务、模型训练通常需要单独确认，不要只看「免费商用」四个字。",
                "署名：按作者要求的名字和格式写，不要改作者名或把原创说成自制。",
                "争议：条款冲突或看不懂时，直接问作者并保留回复；不要拿别人的规约套。",
            ),
            heading("最稳妥的做法"),
            items(
                "保留原包的 readme 和版权声明，不删除、不改写。",
                "引用教程或配图时只放链接和必要短引，不整站复制。",
                "发布作品时写清音源名、作者、UST 来源和翻唱授权。",
            ),
            quote("不能确定时，先别发；问一句通常比事后删稿更省事。"),
        ],
        9, "第 06 期", "声库规约 · 署名 · 商用与转载边界", "advanced", "curve",
    )

    # 10
    article(
        "lesson_07_breath", "第 07 期：调声有呼吸", "course_advanced",
        [
            para("调声不是把每个音都拉满。留白、换气与音量起伏决定一句话像不像「有人在唱」，而不是机器在念音高。"),
            heading("三个优先检查"),
            items(
                "换气：句间是否留了足够空隙；呼吸声不要裁在左右边界之外，否则会突然消失。",
                "音量：主歌不要全程顶满，辅音和长音之间要有层次。",
                "音高线：颤音与滑音不要从头铺到尾，先定住起音，再在尾部做波动。",
            ),
            heading("在 oto 阶段的对应处理"),
            items(
                "呼吸音单独作为一行，左边界包住吸气开头，固定范围把整段呼吸纳入不拉伸区。",
                "尾音较长的音，确认右边界没有把自然衰减切掉。",
                "连贯的句子优先检查重叠与 VC 过渡，别只靠后期压缩硬糊。",
            ),
            quote("先让一句话听起来自然，再追求每个音都完美；耳朵比曲线更早发现问题。"),
        ],
        10, "第 07 期", "换气 · 音量层次 · 颤音与留白", "advanced", "wave",
    )

    # 11
    article(
        "lesson_ds_curves", "DiffSinger 附篇：训练曲线怎么看", "course_diffsinger",
        [
            para("训练曲线只是体检报告，不是成绩单。训练损失下降、验证损失抬头，通常说明开始背训练集；但最终仍要导出试听。"),
            heading("先看哪几条"),
            items(
                "train loss：持续下降是好现象，但下降很慢不等于失败，先确认步数与学习率。",
                "val loss：长期不降或上升要警惕过拟合；不要只看某一个点。",
                "步数与音质：每到一个检查点就导出同一句试听，把曲线和听感对应起来。",
            ),
            heading("常见误判"),
            items(
                "loss 很低但发音糊：可能是数据对齐或音素分布有问题，不是继续叠步数能解决。",
                "val loss 波动：小验证集波动正常，看趋势和连续几个检查点。",
                "只盯总 loss：分词表、音高、时长等分项更早暴露问题。",
            ),
            quote("每次保存 checkpoint 时同步记一段固定试听；之后比较曲线和试听，不要只保存一张图。"),
        ],
        11, "DiffSinger 附篇", "train / val · 过拟合 · 用试听校验曲线", "diffsinger", "curve",
    )

    # 12
    article(
        "lesson_ds_basics", "DiffSinger 基础篇：它和 UTAU 有什么不同", "course_diffsinger",
        [
            para("UTAU 是波形拼接，oto 决定每个采样怎么切、怎么拉；DiffSinger 用声学模型直接生成频谱，再合成波形。理解了这条差别，就不会拿 oto 的思路去套模型。"),
            heading("一条最小认知链路"),
            items(
                "数据：干声切片 + 文本标注 + 音高/时长信息，先保证对齐与授权。",
                "声学模型：从音素与旋律生成声学特征；方差模型负责duration / pitch 等变化。",
                "推理与试听：先跑固定几句话，确认音素覆盖与发音，再谈风格和细节。",
                "UTAU 与 DiffSinger 可以并存：前者适合逐音精修，后者适合批量生成与快速试听。",
            ),
            heading("开始前先确认"),
            items(
                "数据集里每个音素都有足够样本，标注重音与多音字规则统一。",
                "训练环境、显卡和显存够不够；显存不足先减 batch 或切片长度。",
                "导出后按与 UTAU 相同的标准试听：辅音、长音、换气和清晰度。",
            ),
            quote("不要跳过试听只看 loss；能稳定唱清楚一句话，比曲线漂亮更重要。"),
        ],
        12, "DiffSinger 基础篇", "声学模型 · 数据标注 · 与 UTAU 的差别", "diffsinger", "phone",
    )

    categories = [
        ("course_basics", "先导与录音"),
        ("course_oto", "原音设定"),
        ("course_desktop", "电脑与工程"),
        ("course_advanced", "调声与社区"),
        ("course_diffsinger", "DiffSinger 扩展"),
    ]
    cat_list = []
    for cid, cname in categories:
        cat_list.append({
            "id": cid,
            "name": cname,
            "articles": [
                {k: v for k, v in a.items() if k != "categoryId"}
                for a in articles if a["categoryId"] == cid
            ],
        })
    return {
        "title": "UTAU 新手课 · 自研解析",
        "source": "https://www.bilibili.com/video/BV1pjCZzfEZF",
        "author": "鹿群青_滚木版",
        "description": "按「UTAU 新手课」视频逐期整理的自研解析教程：录音表、五条线、手机标 oto、打包、OpenUtau、社区规矩与 DiffSinger 扩展。",
        "categories": cat_list,
    }


def main():
    IMG.mkdir(parents=True, exist_ok=True)
    for p in IMG.glob("*"):
        if p.is_file():
            p.unlink()
    make_lines_diagram()
    make_workflow_diagram()
    make_package_diagram()
    make_community_diagram()
    data = build_dataset()
    (OUT / "tutorial.json").write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(f"Wrote {OUT / 'tutorial.json'}")
    print(f"Articles: {sum(len(c['articles']) for c in data['categories'])}")
    print(f"Images: {len(list(IMG.glob('*.png')))}")


if __name__ == "__main__":
    main()