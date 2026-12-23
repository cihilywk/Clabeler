package com.utau.otomobile.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.utau.otomobile.core.OtoParam
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.IconButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Recent
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

// Accent palette for the five oto markers (vivid versions of vLabeler's field colours).
val LeftColor = Color(0xFFFF9500)
val OverlapColor = Color(0xFF34C759)
val PreuColor = Color(0xFFFF3B30)
val FixedColor = Color(0xFF007AFF)
val CutoffColor = Color(0xFFAF52DE)
val SuccessColor = Color(0xFF34C759)
val WarningColor = Color(0xFFFF9F1C)

fun paramColor(param: OtoParam): Color = when (param) {
    OtoParam.LEFT -> LeftColor
    OtoParam.OVERLAP -> OverlapColor
    OtoParam.PREUTTERANCE -> PreuColor
    OtoParam.FIXED -> FixedColor
    OtoParam.CUTOFF -> CutoffColor
}

val LocalBackgroundBitmap = compositionLocalOf<ImageBitmap?> { null }

@Composable
fun BrandBackground(content: @Composable BoxScope.() -> Unit) {
    val colors = MiuixTheme.colorScheme
    val backgroundImage = LocalBackgroundBitmap.current
    val dark = colors.surface.luminance() < 0.45f
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        if (backgroundImage != null) {
            Image(
                bitmap = backgroundImage,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            // Readability veil: light mode washes the artwork toward white, dark mode toward the
            // charcoal page colour (#262626), while cards stay translucent so the image still shows.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (dark) Color(0xFF262626).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.70f),
                    ),
            )
        }
        content()
    }
}

@Composable
fun MiuixSymbolIcon(
    symbol: VariableSymbol,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = MiuixTheme.colorScheme.onSurface,
) {
    Icon(
        imageVector = symbol.toImageVector(),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}

@Composable
fun BackIconButton(onClick: () -> Unit, contentDescription: String = "返回") {
    IconButton(onClick = onClick) {
        MiuixSymbolIcon(
            symbol = MiuixIcons.Symbol.Back,
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun PillActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    container: Color = MiuixTheme.colorScheme.primary,
    contentColor: Color = MiuixTheme.colorScheme.onPrimary,
    height: Dp = 44.dp,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(height),
        enabled = enabled,
        cornerRadius = 22.dp,
        minHeight = height,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            color = container,
            disabledColor = container.copy(alpha = 0.35f),
            contentColor = contentColor,
            disabledContentColor = contentColor.copy(alpha = 0.6f),
        ),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = contentColor,
            )
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun SoftPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    accent: Color = MiuixTheme.colorScheme.primary,
    height: Dp = 40.dp,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val bg by animateColorAsState(if (selected) accent else colors.surfaceContainerHigh, label = "softPillBg")
    val fg = if (selected) Color.White else colors.onSurface
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = text,
                color = if (enabled) fg else fg.copy(alpha = 0.45f),
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                color = MiuixTheme.colorScheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
fun LinearProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
    track: Color = MiuixTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 6.dp,
) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), label = "progress")
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(track),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(p)
                .height(height)
                .clip(RoundedCornerShape(height / 2))
                .background(color),
        )
    }
}

@Composable
fun CountBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text = text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun EmptyHint(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = MiuixTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(description, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp)
    }
}

/** In-tree modal overlay so it also renders in the headless desktop screenshot harness. */
@Composable
fun BoxScope.ModalOverlay(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, animationSpec = tween(240, easing = FastOutSlowInEasing))
    }
    val p = appear.value
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f * p))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = p
                    val s = 0.92f + 0.08f * p
                    scaleX = s
                    scaleY = s
                    translationY = (1f - p) * 22.dp.toPx()
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            cornerRadius = 24.dp,
            insideMargin = PaddingValues(20.dp),
        ) {
            content()
        }
    }
}

/** Single-line search input: icon stays inside the pill and long text/placeholders never wrap. */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val fontFamily = MiuixTheme.textStyles.main.fontFamily
    val inputStyle = TextStyle(
        color = colors.onSurface,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontFamily = fontFamily,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainerHigh)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MiuixIcons.Symbol.Search.toImageVector(),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.onSurfaceVariantSummary,
        )
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = inputStyle,
            cursorBrush = SolidColor(colors.primary),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = colors.onSurfaceVariantSummary,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontFamily = fontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

val LocalThemeAccent = staticCompositionLocalOf<Color?> { null }

/** Landscape layout turns on for wide phones and automatically for tablets / large screens (even in portrait). */
fun useLandscapeLayout(width: Dp, height: Dp): Boolean =
    (width > height && width >= 480.dp) || minOf(width, height) >= 600.dp

/** Mixes a pure theme colour toward white. Larger [dilution] is lighter/softer, 0 keeps the original colour. */
fun diluteColor(color: Color, dilution: Float): Color =
    lerp(color, Color.White, dilution.coerceIn(0f, 1f))

internal val FilledSettingsIcon: ImageVector by lazy {
    val nodes = PathParser().parsePathString(
        "M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94c0,-0.33 -0.02,-0.64 -0.06,-0.94l2.03,-1.58c0.18,-0.14 0.23,-0.41 0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87C2.62,9.08 2.66,9.34 2.86,9.48l2.03,1.58C4.84,11.36 4.8,11.69 4.8,12c0,0.31 0.04,0.64 0.06,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48,0.41h3.84c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32c0.12,-0.22 0.07,-0.47 -0.12,-0.61L19.14,12.94zM12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6s3.6,1.62 3.6,3.6S13.98,15.6 12,15.6z"
    ).toNodes()
    ImageVector.Builder(
        name = "FilledSettings",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = nodes,
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
    ).build()
}

@Composable
fun PillNavScaffold(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        // On tablets / large landscape screens the pill docks to the left instead of stretching across the bottom.
        val leftDockedNav = useLandscapeLayout(maxWidth, maxHeight)
        val hasCustomBackground = LocalBackgroundBitmap.current != null
        // Match the tablet home layout's left column (22dp side padding, 22dp gaps, 1dp divider; weights 1.06 / 0.94).
        val tabletNavWidth = ((maxWidth - 44.dp - 44.dp - 1.dp) * 0.53f).coerceAtLeast(0.dp)
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                content()
            }
            if (!leftDockedNav) {
                // Progressive opaque scrim under the bottom pill bar so scrolling content fades out cleanly.
                // Restored for wallpaper mode as well, with a softer tint so it blends into the photo
                // instead of forming a hard white band behind the floating pill bar.
                val surface = MiuixTheme.colorScheme.surface
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(if (hasCustomBackground) 132.dp else 124.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                (if (hasCustomBackground) 0.44f else 0.52f) to surface.copy(
                                    alpha = if (hasCustomBackground) 0.34f else 0.62f,
                                ),
                                1f to surface.copy(alpha = if (hasCustomBackground) 0.88f else 0.98f),
                            ),
                        ),
                )
            }
            Box(
                modifier = Modifier
                    .align(if (leftDockedNav) Alignment.BottomStart else Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        start = if (leftDockedNav) 22.dp else 18.dp,
                        end = if (leftDockedNav) 0.dp else 18.dp,
                        top = 8.dp,
                        bottom = 8.dp,
                    )
                    .then(
                        if (leftDockedNav) Modifier.width(tabletNavWidth)
                        else Modifier.fillMaxWidth(),
                    ),
            ) {
                PillNavigationBar(
                    selectedIndex = selectedIndex,
                    onSelect = onSelect,
                    docked = leftDockedNav,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Softly blurs the bottom [height] of the page content with a progressive radius gradient. */
@Composable
fun BottomProgressiveBlur(
    layer: GraphicsLayer,
    modifier: Modifier = Modifier,
    bands: Int = 24,
    maxBlur: Dp = 46.dp,
) {
    val density = LocalDensity.current
    val maxBlurPx = with(density) { maxBlur.toPx() }
    val surface = MiuixTheme.colorScheme.surface
    Canvas(modifier) {
        if (layer.size.width == 0 || layer.size.height == 0) return@Canvas
        val h = size.height
        for (i in 0 until bands) {
            val t0 = i.toFloat() / bands
            val t1 = (i + 1f) / bands
            val tm = (t0 + t1) / 2f
            // Stronger progressive falloff: crisp top edge, much deeper blur near the bar.
            val curved = tm * tm * tm * tm
            val radius = maxBlurPx * curved
            layer.renderEffect = if (radius >= 0.5f) BlurEffect(radius, radius, TileMode.Clamp) else null
            clipRect(0f, h * t0, size.width, h * t1 + 0.75f) {
                drawLayer(layer)
            }
        }
        layer.renderEffect = null
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.45f to surface.copy(alpha = 0.18f),
                1f to surface.copy(alpha = 0.80f),
            ),
            size = Size(size.width, h),
        )
    }
}

@Composable
fun PillNavigationBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    docked: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    val hasCustomBackground = LocalBackgroundBitmap.current != null
    val shape = RoundedCornerShape(32.dp)
    val gearIcon = remember { FilledSettingsIcon }
    val items = listOf(
        MiuixIcons.Symbol.HomeScreen.toImageVector() to "主页",
        MiuixIcons.Symbol.Recent.toImageVector() to "历史工程",
        MiuixIcons.Symbol.Book.toImageVector() to "UTAU 新手课",
        gearIcon to "设置",
    )
    val latestOnSelect by rememberUpdatedState(onSelect)
    // pointerInput's gesture block captures values for its lifetime; keep the latest selected slot
    // so tapping back to the previously selected page (especially Home) still calls onSelect.
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)
    var barWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val cellPx = if (barWidthPx > 0) barWidthPx.toFloat() / items.size else 0f
    val itemWidth = with(density) { cellPx.toDp() }
    // Animatable index: touches stop the animation and drags update it directly, so it never snaps backwards.
    val indicator = remember { Animatable(selectedIndex.toFloat()) }
    var pointerActive by remember { mutableStateOf(false) }
    var dragFloat by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    var dragVisualIndex by remember { mutableIntStateOf(selectedIndex) }
    var suppressNextEffect by remember { mutableStateOf(false) }
    val navSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 520f)
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedIndex) {
        if (suppressNextEffect) {
            suppressNextEffect = false
        } else if (!pointerActive) {
            indicator.animateTo(selectedIndex.toFloat(), animationSpec = navSpring)
            dragVisualIndex = selectedIndex
        }
    }
    val activeIndex = if (pointerActive) dragVisualIndex else selectedIndex
    val displayIndex = if (pointerActive) dragFloat else indicator.value

    Box(
        modifier = modifier
            .shadow(
                if (docked) 10.dp else 16.dp,
                shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (docked) 0.14f else 0.16f),
                spotColor = Color.Black.copy(alpha = if (docked) 0.18f else 0.20f),
            )
            .clip(shape)
            .background(
                colors.surfaceContainerHigh.copy(
                    alpha = when {
                        hasCustomBackground -> 0.98f
                        docked -> 0.98f
                        else -> 0.94f
                    },
                ),
            )
            .border(1.dp, colors.outline.copy(alpha = if (docked) 0.55f else 0.45f), shape)
            .padding(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { barWidthPx = it.width }
                .pointerInput(items.size) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val cell = size.width.toFloat() / items.size
                        fun indexAt(x: Float): Float =
                            ((x - cell / 2f) / cell).coerceIn(0f, items.lastIndex.toFloat())
                        pointerActive = true
                        dragFloat = indicator.value
                        dragVisualIndex = dragFloat.roundToInt().coerceIn(0, items.lastIndex)
                        scope.launch { indicator.stop() }
                        var dragged = false
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            if (!dragged && abs(change.position.x - down.position.x) > touchSlop) {
                                dragged = true
                            }
                            if (dragged) {
                                val value = indexAt(change.position.x)
                                dragFloat = value
                                val rounded = value.roundToInt().coerceIn(0, items.lastIndex)
                                if (rounded != dragVisualIndex) dragVisualIndex = rounded
                            }
                            change.consume()
                        }
                        val releaseValue = dragFloat
                        pointerActive = false
                        val target = if (dragged) {
                            releaseValue.roundToInt().coerceIn(0, items.lastIndex)
                        } else {
                            indexAt(down.position.x).roundToInt().coerceIn(0, items.lastIndex)
                        }
                        if (dragged) {
                            if (target != latestSelectedIndex) suppressNextEffect = true
                            scope.launch {
                                indicator.snapTo(releaseValue)
                                indicator.animateTo(target.toFloat(), animationSpec = navSpring)
                                dragVisualIndex = target
                            }
                            if (target != latestSelectedIndex) latestOnSelect(target)
                        } else if (target != latestSelectedIndex) {
                            // Let LaunchedEffect animate from the previous selected slot to the tapped slot.
                            latestOnSelect(target)
                        } else {
                            scope.launch {
                                indicator.animateTo(target.toFloat(), animationSpec = navSpring)
                                dragVisualIndex = target
                            }
                        }
                    }
                },
        ) {
            if (cellPx > 0f) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset((displayIndex * cellPx).roundToInt(), 0) }
                        .width(itemWidth)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(colors.primary),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, (imageVector, a11y) ->
                    val isActive = index == activeIndex
                    val fg by animateColorAsState(
                        if (isActive) colors.onPrimary else colors.onSurfaceVariantSummary,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "navFg",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .semantics {
                                contentDescription = a11y
                                role = Role.Tab
                                selected = selectedIndex == index
                                onClick(label = "切换") {
                                    latestOnSelect(index)
                                    true
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = imageVector,
                            contentDescription = null,
                            modifier = Modifier.size(23.dp),
                            tint = fg,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SmallRoundIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    background: Color = MiuixTheme.colorScheme.surfaceContainerHigh,
    tint: Color = MiuixTheme.colorScheme.onSurface,
    size: Dp = 38.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
fun RotatedNextIcon(tint: Color = MiuixTheme.colorScheme.onSurface) {
    MiuixSymbolIcon(
        symbol = MiuixIcons.Symbol.Back,
        contentDescription = "下一条",
        modifier = Modifier.size(22.dp).rotate(180f),
        tint = tint,
    )
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    insidePadding: Dp = 16.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(CardDefaults.CornerRadius)
    val isDark = colors.surface.luminance() < 0.5f
    // Light lift shadow; dark mode gets a deeper soft shadow plus a faint highlight edge
    // so cards stay clearly separated from the charcoal page background.
    val cardShadow = Modifier
        .shadow(
            elevation = if (isDark) 8.dp else 4.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (isDark) 0.38f else 0.055f),
            spotColor = Color.Black.copy(alpha = if (isDark) 0.46f else 0.075f),
        )
        .border(
            1.dp,
            lerp(colors.surface, colors.onSurface, if (isDark) 0.16f else 0.10f),
            shape,
        )
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 680f),
        label = "cardPressScale",
    )
    val pressModifier = if (onClick != null) {
        Modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        pressed = false
                    }
                }
            }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
    } else {
        Modifier
    }
    Card(
        modifier = modifier.then(cardShadow).then(pressModifier),
        cornerRadius = CardDefaults.CornerRadius,
        insideMargin = PaddingValues(insidePadding),
        colors = CardDefaults.defaultColors(),
        onClick = onClick,
        content = content,
    )
}

/** Hero gradient derived from the active theme colour; pure accents are diluted with white instead of darkened. */
fun heroPalette(primary: Color): List<Color> = listOf(
    lerp(primary, Color.White, 0.24f),
    lerp(primary, Color.White, 0.08f),
    primary,
)

@Composable
fun PageTitle(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.primary.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(21.dp),
                tint = colors.primary,
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 27.sp)
            Spacer(Modifier.height(2.dp))
            MutedText(subtitle, fontSize = 12)
        }
    }
}

@Composable
fun RowScope.StatBlock(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        Text(value, color = MiuixTheme.colorScheme.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 11.sp)
    }
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier, fontSize: Int = 12) {
    Text(
        text = text,
        modifier = modifier,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        fontSize = fontSize.sp,
    )
}