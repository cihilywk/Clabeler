package com.utau.otomobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.max

data class BackgroundCrop(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * Screen-sized wallpaper cropper. The crop window has exactly the current window's aspect ratio
 * (portrait phone / landscape tablet), the image is scaled to cover it, and dragging the image
 * moves the visible region. No ratio chips or sliders are needed.
 */
@Composable
fun BoxScope.BackgroundCropDialog(
    image: ImageBitmap?,
    targetWidth: Int,
    targetHeight: Int,
    busy: Boolean,
    onCancel: () -> Unit,
    onApply: (BackgroundCrop) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val density = LocalDensity.current
    val safeW = targetWidth.coerceAtLeast(1)
    val safeH = targetHeight.coerceAtLeast(1)
    val targetAspect = safeW.toFloat() / safeH.toFloat()
    val orientationLabel = if (safeW > safeH) "横屏壁纸" else "竖屏壁纸"
    var dragOffset by remember(image, safeW, safeH) { mutableStateOf(Offset.Zero) }

    ModalOverlay(onDismiss = { if (!busy) onCancel() }) {
        Text("裁剪背景图", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
        Spacer(Modifier.height(4.dp))
        MutedText(
            "已按当前屏幕 ${safeW}×${safeH} 创建${orientationLabel}裁剪框，直接拖动图片调整位置。",
            fontSize = 12,
        )
        Spacer(Modifier.height(10.dp))

        if (image == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                MutedText("无法读取这张图片，请换一张试试", fontSize = 12)
            }
            Spacer(Modifier.height(12.dp))
            PillActionButton(
                text = "关闭",
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth(),
                height = 40.dp,
            )
        } else {
            val iw = image.width.toFloat()
            val ih = image.height.toFloat()
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val previewH = 310.dp
                val pad = 14.dp
                val availW = (maxWidth - pad * 2).coerceAtLeast(1.dp)
                val availH = previewH - pad * 2
                val frameW = if (availW / availH > targetAspect) availH * targetAspect else availW
                val frameH = frameW / targetAspect
                val frameWpx = with(density) { frameW.toPx() }
                val frameHpx = with(density) { frameH.toPx() }
                // Cover-fit: one axis may overflow, and dragging reveals the overflow along it.
                val scale = max(frameWpx / iw, frameHpx / ih)
                val drawWpx = iw * scale
                val drawHpx = ih * scale
                val extraX = (drawWpx - frameWpx).coerceAtLeast(0f)
                val extraY = (drawHpx - frameHpx).coerceAtLeast(0f)
                val maxShiftX = extraX / 2f
                val maxShiftY = extraY / 2f
                val shape = RoundedCornerShape(18.dp)

                // Visible region in normalized image coordinates.
                val startXImg = (extraX / 2f - dragOffset.x) / scale
                val startYImg = (extraY / 2f - dragOffset.y) / scale
                val cropLeft = (startXImg / iw).coerceIn(0f, 1f)
                val cropTop = (startYImg / ih).coerceIn(0f, 1f)
                val cropRight = ((startXImg + frameWpx / scale) / iw).coerceIn(cropLeft, 1f)
                val cropBottom = ((startYImg + frameHpx / scale) / ih).coerceIn(cropTop, 1f)

                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewH)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF14161C)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(frameW, frameH)
                                .clip(shape)
                                .background(Color(0xFF101216))
                                .pointerInput(image, frameWpx, frameHpx) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        dragOffset = Offset(
                                            (dragOffset.x + dragAmount.x).coerceIn(-maxShiftX, maxShiftX),
                                            (dragOffset.y + dragAmount.y).coerceIn(-maxShiftY, maxShiftY),
                                        )
                                    }
                                },
                        ) {
                            Image(
                                bitmap = image,
                                contentDescription = "拖动调整背景图位置",
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .requiredSize(
                                        width = with(density) { drawWpx.toDp() },
                                        height = with(density) { drawHpx.toDp() },
                                    )
                                    .graphicsLayer {
                                        translationX = dragOffset.x
                                        translationY = dragOffset.y
                                    },
                                contentScale = ContentScale.FillBounds,
                            )
                            // Rule-of-thirds guides over the fixed screen frame.
                            Canvas(Modifier.fillMaxSize()) {
                                val guide = Color.White.copy(alpha = 0.42f)
                                for (i in 1..2) {
                                    val gx = size.width * i / 3f
                                    val gy = size.height * i / 3f
                                    drawLine(guide, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1.dp.toPx())
                                    drawLine(guide, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.dp.toPx())
                                }
                                drawRect(
                                    color = Color.White.copy(alpha = 0.9f),
                                    size = Size(size.width, size.height),
                                    style = Stroke(width = 1.6.dp.toPx()),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    MutedText("直接拖动图片，选择要显示在屏幕里的部分", fontSize = 11)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        PillActionButton(
                            text = "取消",
                            onClick = onCancel,
                            modifier = Modifier.weight(1f),
                            enabled = !busy,
                            container = colors.surfaceContainerHigh,
                            contentColor = colors.onSurface,
                            height = 40.dp,
                        )
                        PillActionButton(
                            text = if (busy) "正在应用…" else "应用壁纸",
                            onClick = { onApply(BackgroundCrop(cropLeft, cropTop, cropRight, cropBottom)) },
                            modifier = Modifier.weight(1.25f),
                            enabled = !busy,
                            height = 40.dp,
                        )
                    }
                }
            }
        }
    }
}