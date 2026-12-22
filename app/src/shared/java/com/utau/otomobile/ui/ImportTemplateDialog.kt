package com.utau.otomobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utau.otomobile.core.OtoTemplates
import com.utau.otomobile.core.TemplateLanguage
import com.utau.otomobile.core.TemplateStyle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** How a newly imported voicebank gets its oto annotations. */
enum class ImportAnnotationMode(val label: String) {
    OTO("按 oto 编辑"),
    TEMPLATE("按模板编辑"),
}

/**
 * Content of the "创建标注工程" dialog: choose oto.ini or template mode, then optionally
 * pick one of the 12 templates (中文 / 日本語 / 其他 × CV / CVV / CVVC / VCV).
 * Shared by the app and screenshot harness.
 */
@Composable
fun CreateProjectDialogContent(
    sourceLabel: String,
    folderName: String,
    wavCount: Int,
    hasOtoIni: Boolean,
    nameDraft: String,
    onNameChange: (String) -> Unit,
    importMode: ImportAnnotationMode,
    onImportModeChange: (ImportAnnotationMode) -> Unit,
    templateLanguage: TemplateLanguage,
    templateStyle: TemplateStyle,
    onTemplateLanguageChange: (TemplateLanguage) -> Unit,
    onTemplateStyleChange: (TemplateStyle) -> Unit,
    busy: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    bankCount: Int = 1,
) {
    Text("创建标注工程", fontSize = 19.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(7.dp))
    val summary = "从${sourceLabel}「${folderName}」读取到 ${wavCount} 个 WAV（${if (hasOtoIni) "含 oto.ini" else "无 oto.ini"}）。"
    MutedText(summary, fontSize = 12, modifier = Modifier.fillMaxWidth())
    if (bankCount > 1) {
        Spacer(Modifier.height(4.dp))
        MutedText(
            "检测到 $bankCount 个音阶，导入后会按音阶拆分为 $bankCount 个独立子工程。",
            fontSize = 11,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Spacer(Modifier.height(10.dp))

    Text("标注方式", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ImportAnnotationMode.entries.forEach { mode ->
            val enabled = mode == ImportAnnotationMode.TEMPLATE || hasOtoIni
            SoftPillButton(
                text = mode.label,
                onClick = { if (enabled) onImportModeChange(mode) },
                selected = importMode == mode,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                height = 36.dp,
            )
        }
    }
    Spacer(Modifier.height(5.dp))
    if (!hasOtoIni) {
        MutedText(
            "未检测到 oto.ini，只能按模板编辑生成标注。",
            fontSize = 11,
            modifier = Modifier.fillMaxWidth(),
        )
    } else if (importMode == ImportAnnotationMode.OTO) {
        MutedText(
            "按原 oto.ini 继续编辑，保留已有标注；没有标注的 WAV 会用默认参数补全。",
            fontSize = 11,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        MutedText(
            "按所选模板重新生成标注；检测到原 oto.ini，开始前会再次确认是否覆盖。",
            fontSize = 11,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (importMode == ImportAnnotationMode.TEMPLATE) {
        Spacer(Modifier.height(10.dp))
        Text("标注模板", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TemplateLanguage.entries.forEach { language ->
                SoftPillButton(
                    text = language.label,
                    onClick = { onTemplateLanguageChange(language) },
                    selected = templateLanguage == language,
                    modifier = Modifier.weight(1f),
                    height = 34.dp,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TemplateStyle.entries.forEach { style ->
                SoftPillButton(
                    text = style.label,
                    onClick = { onTemplateStyleChange(style) },
                    selected = templateStyle == style,
                    modifier = Modifier.weight(1f),
                    height = 34.dp,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        val chosenTemplate = OtoTemplates.get(OtoTemplates.idFor(templateLanguage, templateStyle))
        MutedText(
            "已选「${chosenTemplate.displayName}」：${chosenTemplate.description}",
            fontSize = 11,
            modifier = Modifier.fillMaxWidth(),
        )
        if (templateLanguage == TemplateLanguage.OTHER) {
            Spacer(Modifier.height(3.dp))
            MutedText(
                "识别示例：a_ka、a ka 都会拆成 a / ka；按所选拆法生成「- a」「a k」「a ka」「a R」等别名。",
                fontSize = 10,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    Spacer(Modifier.height(10.dp))
    TextField(
        value = TextFieldValue(nameDraft),
        onValueChange = { onNameChange(it.text.take(48)) },
        modifier = Modifier.fillMaxWidth(),
        label = "工程名称",
        singleLine = true,
        insideMargin = DpSize(14.dp, 12.dp),
        cornerRadius = 14.dp,
    )
    Spacer(Modifier.height(16.dp))
    Column {
        PillActionButton(
            text = if (importMode == ImportAnnotationMode.OTO) "按 oto 开始导入" else "按模板开始导入",
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            height = 46.dp,
        )
        Spacer(Modifier.height(8.dp))
        PillActionButton(
            text = "取消",
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            container = MiuixTheme.colorScheme.surfaceContainerHigh,
            contentColor = MiuixTheme.colorScheme.onSurface,
            height = 42.dp,
        )
    }
}

/** Final confirmation before template mode replaces the bundled oto.ini annotations. */
@Composable
fun OtoOverwriteConfirmContent(
    templateName: String,
    busy: Boolean,
    onContinue: () -> Unit,
    onBack: () -> Unit,
) {
    Text("覆盖原 oto 标注？", fontSize = 19.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(10.dp))
    MutedText(
        "接下来可能会覆盖原 oto 文件，确认继续吗？",
        fontSize = 14,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(6.dp))
    MutedText(
        "将按「$templateName」模板重新生成全部标注，原 oto.ini 中的已有设置不会保留。",
        fontSize = 12,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(16.dp))
    Column {
        PillActionButton(
            text = "继续并覆盖",
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            height = 46.dp,
        )
        Spacer(Modifier.height(8.dp))
        PillActionButton(
            text = "返回修改",
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            container = MiuixTheme.colorScheme.surfaceContainerHigh,
            contentColor = MiuixTheme.colorScheme.onSurface,
            height = 42.dp,
        )
    }
}