# Clabeler v1.1

Clabeler 是一款 Android 端 UTAU 原音设定（oto.ini）标注工具，使用 Kotlin + Jetpack Compose + Miuix 构建。

## 功能概览

- 导入音源文件夹或 ZIP，自动读取 WAV 与 oto.ini
- 波形 + 灰度频谱联动标注：左边界、先行发声、重叠、固定范围、右边界
- 双指缩放、长按拖动参数线、锁定先行发声父级关系
- 支持中文 / 日本語 / 其他（自定拆分）三类语言的 CV / CVV / CVVC / VCV 共 12 套标注模板；「其他」支持 `a_ka`、`a ka` 按空格/下划线拆音
- 历史工程、文件夹归档、标注集合并、拖拽整理
- 随手续听：仅播放左右边界之间的区间
- 导出标准 oto.ini，支持 `.clb` 工程文件与 ZIP 分享
- 主题色冲淡、自定义取色环、深色模式
- 自定义背景图：按当前屏幕尺寸裁剪，直接拖动选位，组件半透明显示
- 音频预缓冲播放：按下播放键即时发声，仅播放左右边界区间
- 手机竖屏锁定；平板 / 大屏自动横屏布局
- 内置自研「UTAU 新手课」图文 + 视频教程、软件使用指南

## 构建

环境要求：JDK 17+（项目使用 JDK 21 构建）、Android SDK Platform 37、Build-Tools 37.0.0。

```bash
./gradlew :app:assembleDebug
```

Debug APK 输出至 `app/build/outputs/apk/debug/app-debug.apk`。

## 截图渲染

项目包含离屏截图渲染模块（JVM Compose Desktop）：

```bash
./gradlew :screenshots:renderScreenshots
```

输出至 `dist/screenshots/`。

## Release 签名

`keystore/` 目录不包含在源码仓库中。在本地放置 `keystore/utau-oto.keystore` 后，通过环境变量提供签名信息：

```bash
export CLABELER_STORE_PASSWORD="your-store-password"
export CLABELER_KEY_ALIAS="utauoto"
export CLABELER_KEY_PASSWORD="your-key-password"
./gradlew :app:assembleRelease
```

如果本地没有 release keystore，`assembleRelease` 会退回使用 debug 签名，方便在 GitHub Actions 或本地验证构建。

## 目录结构

```
app/
  src/main/java/       Android 平台实现（入口、音频、文件 I/O）
  src/shared/java/     共享 Compose UI、核心标注逻辑、数据层
  src/main/res/        字体、图标、资源
  src/main/assets/     离线教程数据与配图
screenshots/           离屏 UI 截图渲染模块
docs/                  项目文档
tools/                 原创教程与配图生成脚本
```

## 说明

- 内置「UTAU 新手课」为项目自研解析教程（5 章 12 篇），配图与视频封面由 `tools/render_course_tutorial.py` 原创生成；视频跳转至作者「鹿群青_滚木版」的 B 站公开视频，不内嵌第三方视频文件。
- 内置「Clabeler 使用指南」的界面截图由本项目自身截图渲染生成。
- 源码包不包含任何从第三方教程站抓取的文字、图片或抓取脚本。
- `local.properties`、构建产物、签名文件（`keystore/`）、`dist/` 不会包含在源码包中。


## 开源许可与致谢

本项目采用 **Apache License 2.0** 开源，许可证全文见 `LICENSE`。

本项目的 UTAU oto 标注核心规则参考并重写自 **vLabeler**（<https://github.com/sdercolin/vlabeler>），其版权归属：

> Copyright 2022 sdercolin，Apache License 2.0

vLabeler 的原始 NOTICE 归属声明保留在本项目根目录的 `NOTICE` 文件中；基于 vLabeler 语义改写过的文件已在文件头注明修改。Clabeler 是独立的 Android 实现，与 vLabeler 原项目无隶属关系，也不代表原作者背书。vLabeler 名称仅用于说明规则来源，不构成对其商标的使用许可。

### 第三方内容与字体许可

- `app/src/main/assets/tutorial/` 内的「UTAU 新手课」教程文字与配图由本项目原创整理/绘制，以 Apache License 2.0 随项目发布；配套视频仅以链接形式跳转 B 站。
- `app/src/main/res/font/` 内的 HarmonyOS Sans SC 字体版权归华为设备有限公司所有，按 **HarmonyOS Sans Fonts License Agreement** 随软件原样内嵌。许可全文见 `app/src/main/assets/fonts/HarmonyOS_Sans_LICENSE.txt`，请勿单独提取、修改或再分发该字体文件。应用「设置 → 关于与数据」中已显著标注所用字体。
- UI 依赖 Miuix（`top.yukonga.miuix.kmp`，Apache License 2.0）及其他 AndroidX / Kotlin 依赖遵循各自的开源许可。
