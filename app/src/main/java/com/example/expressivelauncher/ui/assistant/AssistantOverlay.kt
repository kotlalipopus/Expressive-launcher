@file:OptIn(

    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.example.expressivelauncher.ui.assistant

import com.example.expressivelauncher.data.uiString

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.graphics.RuntimeShader
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.expressivelauncher.R
import com.example.expressivelauncher.ai.AiActionCard
import com.example.expressivelauncher.ai.AssistantController
import com.example.expressivelauncher.ai.ChatMessage
import com.example.expressivelauncher.ai.ChatRole
import com.example.expressivelauncher.ai.MascotActivity
import com.example.expressivelauncher.ai.MascotExpression
import com.example.expressivelauncher.ai.PendingConfirmation
import com.example.expressivelauncher.ui.LocalHaptics
import com.example.expressivelauncher.ui.LocalSettings
import com.example.expressivelauncher.ui.LocalWallpaperLight
import com.example.expressivelauncher.ui.components.GlassPanel
import com.example.expressivelauncher.ui.components.HapticGroup
import com.example.expressivelauncher.ui.components.HapticKind
import com.example.expressivelauncher.ui.components.LauncherToast
import com.example.expressivelauncher.ui.components.LiquidSurface
import com.example.expressivelauncher.ui.components.LocalBackdrop
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import com.example.expressivelauncher.ui.components.accentGlow
import com.example.expressivelauncher.ui.components.bouncyClickable
import com.example.expressivelauncher.ui.components.cornerGlints
import com.example.expressivelauncher.ui.components.liquidPress
import com.example.expressivelauncher.ui.theme.LocalThemeSpec
import com.example.expressivelauncher.ui.theme.accentColors
import kotlin.math.roundToInt

/**
 * Вариант визуального оформления кнопки вызова Кумо на рабочем столе.
 */
internal enum class AiBadgeStyle {
    /** Аккуратная кнопка прямо внутри строки поиска (справа). */
    SEARCH_BAR,
    /** Выразительная круглая кнопка справа над доком. */
    FLOATING,
    /** Компактная кнопка рядом с точками страниц. */
    INDICATOR,
}

/**
 * Кнопка вызова Кумо на рабочем столе.
 * В закрытом состоянии персонаж ВСЕГДА ровный и симметричный (никаких застрявших наклонов/перекосов),
 * а при открытии оверлея кнопка плавно исчезает, чтобы не было дублирования.
 */
@Composable
internal fun AssistantDockBadge(
    controller: AssistantController,
    animateIdle: Boolean,
    onPositioned: (Rect) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeStyle: AiBadgeStyle = AiBadgeStyle.SEARCH_BAR,
) {
    val haptics = LocalHaptics.current
    val settings = LocalSettings.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val spec = LocalThemeSpec.current
    val cs = MaterialTheme.colorScheme
    val ac = accentColors()
    val hiddenAlpha = animateFloatAsState(
        targetValue = if (controller.open) 0f else 1f,
        animationSpec = tween(140),
        label = "aiBadgeAlpha",
    )
    val outerSize = when (badgeStyle) {
        AiBadgeStyle.SEARCH_BAR -> 36.dp
        AiBadgeStyle.FLOATING -> 44.dp
        // Рядом с точками страниц — хорошо заметный чистый маскот БЕЗ круглой подложки!
        AiBadgeStyle.INDICATOR -> if (spec.glass) 32.dp else 34.dp
    }
    val mascotSize = when (badgeStyle) {
        AiBadgeStyle.SEARCH_BAR -> 28.dp
        AiBadgeStyle.FLOATING -> 32.dp
        AiBadgeStyle.INDICATOR -> if (spec.glass) 28.dp else 30.dp
    }
    val neutralExpr = remember { MascotExpression() }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var badgeBounds by remember { mutableStateOf(Rect.Zero) }
    LaunchedEffect(settings.aiWorkerUrl, fx.pauseBackground) {
        com.example.expressivelauncher.ai.ExpressiveSupportClient.hydrateFromCache(ctx)
        if (!fx.pauseBackground) {
            com.example.expressivelauncher.ai.ExpressiveSupportClient.refreshStatus(ctx, settings.aiWorkerUrl)
        }
    }
    val tapMod = if (!controller.open) {
        Modifier.bouncyClickable(
            onClick = {
                haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                onClick()
            },
            onLongClick = {
                haptics.play(HapticKind.HEAVY, HapticGroup.TOUCH)
                com.example.expressivelauncher.ai.ExpressiveSupportClient.hydrateFromCache(ctx)
                controller.longPressMenuAnchor = badgeBounds
                controller.longPressMenuOpen = true
                scope.launch {
                    com.example.expressivelauncher.ai.ExpressiveSupportClient.refreshStatus(ctx, settings.aiWorkerUrl)
                }
            },
        )
    } else Modifier
    val baseMod = modifier
        .size(outerSize)
        .onGloballyPositioned {
            val rect = it.boundsInRoot()
            badgeBounds = rect
            onPositioned(rect)
        }
        .graphicsLayer {
            val a = hiddenAlpha.value
            alpha = a
            val s = 0.80f + 0.20f * a
            scaleX = s
            scaleY = s
        }

    val isDarkUi = cs.surface.luminance() < 0.5f
    // В Liquid Glass плавающий значок справа — прозрачное жидкое стекло, а у точек страниц — чистый маскот без круглой кнопки!
    if (spec.glass && badgeStyle == AiBadgeStyle.FLOATING) {
        LiquidSurface(
            shape = CircleShape,
            color = if (isDarkUi) Color(0xFF14161D) else Color.White,
            alpha = if (isDarkUi) 0.28f else 0.26f,
            frosted = false,
            shadow = true,
            blockTouches = false,
            modifier = baseMod.liquidPress().clip(CircleShape).then(tapMod),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MascotCharacter(
                    expression = neutralExpr,
                    activity = MascotActivity.IDLE,
                    size = mascotSize,
                    style = settings.aiCharacterStyle,
                    compact = true,
                    drawBadgeCircle = false,
                    animateIdle = animateIdle && !controller.open,
                )
            }
        }
        return
    }

    val expressiveBadgeBg = if (isDarkUi) ac.panel else ac.field
    val containerBg = when (badgeStyle) {
        AiBadgeStyle.SEARCH_BAR, AiBadgeStyle.INDICATOR -> Color.Transparent
        AiBadgeStyle.FLOATING -> if (spec.accentChrome) expressiveBadgeBg.copy(alpha = 0.95f) else cs.surfaceContainerHigh.copy(alpha = 0.95f)
    }
    val borderColor = when (badgeStyle) {
        AiBadgeStyle.SEARCH_BAR -> Color.Transparent
        AiBadgeStyle.FLOATING -> cs.outlineVariant.copy(alpha = 0.35f)
        AiBadgeStyle.INDICATOR -> Color.Transparent
    }

    Box(
        modifier = baseMod
            .then(
                if (badgeStyle == AiBadgeStyle.FLOATING && spec.shadows && !fx.lite) {
                    Modifier.shadow(8.dp, CircleShape, clip = false)
                } else Modifier,
            )
            .clip(CircleShape)
            .then(if (containerBg != Color.Transparent) Modifier.background(containerBg) else Modifier)
            .then(if (borderColor != Color.Transparent) Modifier.border(0.75.dp, borderColor, CircleShape) else Modifier)
            .then(tapMod),
        contentAlignment = Alignment.Center,
    ) {
        MascotCharacter(
            expression = neutralExpr,
            activity = MascotActivity.IDLE,
            size = mascotSize,
            style = settings.aiCharacterStyle,
            compact = true,
            drawBadgeCircle = false,
            animateIdle = animateIdle && !controller.open,
        )
    }
}

/**
 * Полноценный оверлей Kumo поверх живого рабочего стола (скриншот 2).
 *
 * - Персонаж плавно вылетает из координат [badgeBounds] в центр над полем ввода Ask AI.
 * - Рабочий стол остаётся видимым за лёгким затемнением и мягким размытием — все изменения темы,
 *   иконок, сетки и обоев видны в реальном времени.
 * - При появлении клавиатуры интерфейс плавно поднимается.
 * - Поддерживает компактный режим (ответ прямо над персонажем) и раскрытие в полноценный чат.
 */
@Composable
internal fun AssistantOverlay(
    controller: AssistantController,
    badgeBoundsProvider: () -> Rect,
    dockTopPx: Float,
    modifier: Modifier = Modifier,
    onFullyClosed: () -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val settings = LocalSettings.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val spec = LocalThemeSpec.current
    val haptics = LocalHaptics.current
    val cs = MaterialTheme.colorScheme
    val ac = accentColors()

    val isDarkUi = cs.surface.luminance() < 0.5f

    // Держим оверлей в композиции во время анимации закрытия, чтобы персонаж вернулся обратно в бейдж
    val openProgress = remember { Animatable(0f) }
    var visibleInTree by remember { mutableStateOf(false) }

    // Плавная пружинная анимация раскрытия/сворачивания полноценного чата (0 рекомпозиций на кадр)
    val expandProgress = remember { Animatable(0f) }
    var chatInTree by remember { mutableStateOf(false) }
    val compactVisible by remember {
        derivedStateOf { openProgress.value > 0.12f && expandProgress.value < 0.5f }
    }
    val compactInteractive = controller.open && !controller.chatExpanded && compactVisible

    LaunchedEffect(controller.open) {
        if (controller.open) {
            visibleInTree = true
            openProgress.animateTo(
                1f,
                when {
                    fx.minimalAnim -> tween(90)
                    fx.lightAnim -> tween(180, easing = com.example.expressivelauncher.ui.motion.Motion.EmphasizedDecelerate)
                    else -> spring(dampingRatio = 0.92f, stiffness = 390f)
                },
            )
        } else if (visibleInTree) {
            openProgress.animateTo(
                0f,
                when {
                    fx.minimalAnim -> tween(70)
                    fx.lightAnim -> tween(140, easing = com.example.expressivelauncher.ui.motion.Motion.EmphasizedAccelerate)
                    else -> spring(dampingRatio = 0.96f, stiffness = 540f)
                },
            )
            visibleInTree = false
            chatInTree = false
            expandProgress.snapTo(0f)
            onFullyClosed()
        }
    }

    LaunchedEffect(controller.chatExpanded) {
        if (controller.chatExpanded) {
            chatInTree = true
            expandProgress.animateTo(
                1f,
                when {
                    fx.minimalAnim -> tween(95)
                    fx.lightAnim -> tween(190, easing = com.example.expressivelauncher.ui.motion.Motion.EmphasizedDecelerate)
                    else -> spring(dampingRatio = 0.84f, stiffness = 360f)
                },
            )
        } else if (chatInTree) {
            expandProgress.animateTo(
                0f,
                when {
                    fx.minimalAnim -> tween(75)
                    fx.lightAnim -> tween(150, easing = com.example.expressivelauncher.ui.motion.Motion.EmphasizedAccelerate)
                    else -> spring(dampingRatio = 0.92f, stiffness = 460f)
                },
            )
            chatInTree = false
        }
    }

    if (!visibleInTree && !controller.open) return

    BackHandler(enabled = controller.open) {
        if (controller.chatExpanded) {
            controller.chatExpanded = false
        } else {
            controller.closeAssistant()
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!controller.open) return@rememberLauncherForActivityResult
        if (granted) {
            controller.startVoiceListening()
        } else {
            com.example.expressivelauncher.ui.components.LauncherToast.show(
                context.uiString(R.string.ai_mic_denied),
            )
        }
    }

    fun requestOrToggleVoice() {
        if (!controller.open) return
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            controller.toggleVoice()
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Автоматически включаем микрофон после основного вылета (220 мс), чтобы binder ASR не дёргал анимацию;
    // при этом поле уже с первого кадра показывает «Слушаю...» через listeningPending!
    var lastHandledListenSeq by remember { mutableStateOf(0) }
    LaunchedEffect(controller.open, controller.autoListenRequestSeq) {
        val seq = controller.autoListenRequestSeq
        if (controller.open && seq > lastHandledListenSeq) {
            lastHandledListenSeq = seq
            kotlinx.coroutines.delay(220L)
            if (!controller.open) {
                controller.clearListeningPending()
                return@LaunchedEffect
            }
            val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                controller.startVoiceListening()
            } else {
                controller.clearListeningPending()
                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val keyboardVisible = imeBottomPx > navBottomPx + with(density) { 16.dp.roundToPx() }

    // Плавные размеры капсулы Ask AI (94dp в Expressive/Lite, компактнее в Liquid Glass и при клавиатуре)
    val restBarHeight = if (spec.glass) 78.dp else 94.dp
    val restHorizPad = if (spec.glass) 26.dp else 36.dp
    val targetBarHeight = if (keyboardVisible) 66.dp else restBarHeight
    val targetBarHorizPad = if (keyboardVisible) 18.dp else restHorizPad
    val targetBarBottomPad = if (keyboardVisible) 10.dp else 14.dp
    val barDpSpec: androidx.compose.animation.core.AnimationSpec<Dp> = if (fx.lightAnim) {
        tween(150, easing = FastOutSlowInEasing)
    } else {
        spring(0.90f, 420f)
    }
    val barHeightDp = if (fx.minimalAnim) targetBarHeight else animateDpAsState(targetBarHeight, barDpSpec, label = "aiBarH").value
    val barHorizPadDp = if (fx.minimalAnim) targetBarHorizPad else animateDpAsState(targetBarHorizPad, barDpSpec, label = "aiBarPadH").value
    val barBottomPadDp = if (fx.minimalAnim) targetBarBottomPad else animateDpAsState(targetBarBottomPad, barDpSpec, label = "aiBarPadB").value
    val compactScrim = when {
        fx.lite -> if (isDarkUi) 0.42f else 0.22f
        spec.glass -> if (isDarkUi) 0.16f else 0.08f
        else -> if (isDarkUi) 0.08f else 0.05f
    }
    val expandedScrim = if (isDarkUi) 0.44f else 0.24f

    val isListeningLive = controller.open && (controller.activity == MascotActivity.LISTENING || controller.listeningPending)
    val smoothListen = animateFloatAsState(
        targetValue = if (isListeningLive) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "smoothListen",
    )
    // Animatable + snapshotFlow: обновления RMS микрофона НЕ рекомпозируют AssistantOverlay ни разу!
    val smoothVoice = remember { Animatable(0f) }
    LaunchedEffect(controller, isListeningLive) {
        if (!isListeningLive) {
            smoothVoice.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 140f))
            return@LaunchedEffect
        }
        androidx.compose.runtime.snapshotFlow { controller.voiceLevel }
            .collectLatest { target ->
                smoothVoice.animateTo(target.coerceIn(0f, 1f), spring(dampingRatio = 0.86f, stiffness = 130f))
            }
    }

    // ВАЖНО: openProgress.value и expandProgress.value читаются ТОЛЬКО в фазе отрисовки (drawBehind / Canvas / graphicsLayer) ->
    // 0 рекомпозиций на кадр во время появления, раскрытия чата и закрытия на 120 Гц!
    val overlayBackdrop = LocalBackdrop.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val cp = openProgress.value.coerceIn(0f, 1f)
                val ep = expandProgress.value.coerceIn(0f, 1f)
                if (cp > 0.001f) {
                    val blurBmp = if (fx.lite) null else overlayBackdrop?.blurredSnapshot
                    if (blurBmp != null && size.width > 1f && size.height > 1f) {
                        val blurAlpha = ((if (spec.glass) 0.24f else 0.36f) + 0.44f * ep) * cp
                        drawImage(
                            image = blurBmp,
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            alpha = blurAlpha.coerceIn(0f, 0.88f),
                        )
                    }
                    val scrim = compactScrim + (expandedScrim - compactScrim) * ep
                    drawRect(Color.Black.copy(alpha = scrim * cp))
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { controller.closeAssistant() },
            ),
    ) {
        // Вращающаяся аура в цвете темы по 4 краям экрана (в энергосбережении отключена: 0 бесконечных перерисовок и AGSL)
        if (!fx.lite && !fx.reducedAnim) {
            EdgeAuraOverlay(
                progressProvider = { openProgress.value.coerceIn(0f, 1f) },
                expandProvider = { expandProgress.value.coerceIn(0f, 1f) },
                voiceLevelProvider = { smoothVoice.value },
                listenProgressProvider = { smoothListen.value },
                isGlass = spec.glass,
                isDarkUi = isDarkUi,
                modifier = Modifier.fillMaxSize(),
            )
        }

        val maxW = maxWidth
        val maxH = maxHeight
        val screenWpx = with(density) { maxW.toPx() }
        val screenHpx = with(density) { maxH.toPx() }
        val heroSizeDp = 106.dp
        val heroSizePx = with(density) { heroSizeDp.toPx() }
        val badgeBounds = badgeBoundsProvider()
        val badgeSizePx = if (badgeBounds.width > 4f) badgeBounds.width else with(density) { 34.dp.toPx() }

        val inputBarHeightPx = with(density) { barHeightDp.toPx() }
        val barBottomPadPx = with(density) { barBottomPadDp.toPx() }
        val heroGapPx = with(density) { 10.5.dp.toPx() }
        val bottomInsetPx = maxOf(imeBottomPx, navBottomPx) + barBottomPadPx
        val heroTargetCenterX = screenWpx / 2f
        val topInsetPx = WindowInsets.statusBars.getTop(density).toFloat()
        val heroTarget = KumoMotion.heroTarget(
            height = screenHpx,
            width = screenWpx,
            topInset = topInsetPx,
            reservedBelow = bottomInsetPx + inputBarHeightPx + heroGapPx,
            nominalSize = heroSizePx,
        )
        val heroTargetCenterY = heroTarget.centerY

        val startCenterX = if (badgeBounds != Rect.Zero) badgeBounds.center.x else screenWpx * 0.5f
        val startCenterY = if (badgeBounds != Rect.Zero) badgeBounds.center.y else screenHpx - with(density) { 48.dp.toPx() }
        val responseBottomDp = with(density) {
            ((screenHpx - (heroTargetCenterY - heroSizePx * heroTarget.scale * 0.5f)).coerceAtLeast(0f) + 14.dp.toPx()).toDp()
        }

        // 1. Компактный слой (карточка ответа + живой персонаж + Ask AI): плавно сжимается и исчезает при раскрытии чата
        val latestAssistant = controller.messages.lastOrNull { it.role == ChatRole.ASSISTANT }
        val latestUser = controller.messages.lastOrNull { it.role == ChatRole.USER }

        if (!controller.chatExpanded || chatInTree) {
            AnimatedVisibility(
                visible = controller.open && !controller.chatExpanded && latestAssistant != null,
                enter = when {
                    fx.minimalAnim -> fadeIn(tween(90))
                    fx.lightAnim -> fadeIn(tween(140)) + slideInVertically(tween(160, easing = com.example.expressivelauncher.ui.motion.Motion.EmphasizedDecelerate)) { it / 8 }
                    else -> fadeIn(tween(180)) + slideInVertically(spring(0.88f, 380f)) { it / 5 }
                },
                exit = when {
                    fx.minimalAnim -> fadeOut(tween(70))
                    fx.lightAnim -> fadeOut(tween(110)) + slideOutVertically(tween(120)) { it / 8 }
                    else -> fadeOut(tween(140)) + slideOutVertically(tween(140)) { it / 6 }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = 18.dp,
                        end = 18.dp,
                        bottom = responseBottomDp,
                    )
                    .graphicsLayer {
                        val ep = expandProgress.value.coerceIn(0f, 1f)
                        alpha = (1f - ep * 2.2f).coerceIn(0f, 1f)
                        translationY = -ep * 24.dp.toPx()
                        val s = 1f - 0.05f * ep
                        scaleX = s
                        scaleY = s
                    },
            ) {
                CompactResponseBubble(
                    controller = controller,
                    userQuery = latestUser?.text.orEmpty(),
                    message = latestAssistant,
                    maxHeight = (maxH * (if (keyboardVisible) 0.28f else 0.42f)).coerceAtLeast(130.dp),
                    onExpand = { controller.chatExpanded = true },
                )
            }

            // 2. Живой персонаж: чистая GPU-трансформация без единой рекомпозиции за весь полёт!
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(heroSizeDp)
                    .graphicsLayer {
                        val p = openProgress.value.coerceIn(0f, 1.03f)
                        val ep = expandProgress.value.coerceIn(0f, 1f)
                        val curX = startCenterX + (heroTargetCenterX - startCenterX) * p
                        val curY = startCenterY + (heroTargetCenterY - startCenterY) * p - ep * 56.dp.toPx()
                        val startScale = (badgeSizePx / heroSizePx).coerceAtLeast(0.24f)
                        val scaleProgress = p.coerceAtMost(1f)
                        val baseScale = startScale + (heroTarget.scale - startScale) * scaleProgress
                        val curScale = baseScale * (1f - 0.30f * ep)
                        translationX = curX - heroSizePx / 2f
                        translationY = curY - heroSizePx / 2f
                        scaleX = curScale
                        scaleY = curScale
                        alpha = ((p * 4f).coerceIn(0f, 1f)) * (1f - ep * 1.9f).coerceIn(0f, 1f)
                    },
                contentAlignment = Alignment.Center,
            ) {
                MascotCharacter(
                    expression = controller.expression,
                    activity = controller.activity,
                    size = heroSizeDp,
                    style = settings.aiCharacterStyle,
                    compact = false,
                    animateIdle = controller.open && !controller.chatExpanded,
                    voiceLevelProvider = { smoothVoice.value },
                    isTyping = controller.inputText.isNotEmpty() || keyboardVisible,
                    typingCursorBias = (controller.inputText.length.coerceAtMost(40) / 40f),
                    onPoke = if (compactInteractive && heroTarget.scale >= 0.4f) {
                        { controller.pokeMascot() }
                    } else null,
                )
            }

            // 3. Нижнее скруглённое парящее поле Ask AI (0 рекомпозиций при вылете и раскрытии)
            AskAiInputBar(
                controller = controller,
                onVoice = ::requestOrToggleVoice,
                compact = keyboardVisible,
                barHeight = barHeightDp,
                interactive = compactInteractive,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPaddingSafe()
                    .padding(
                        start = barHorizPadDp,
                        end = barHorizPadDp,
                        bottom = barBottomPadDp,
                    )
                    .graphicsLayer {
                        val cp = openProgress.value.coerceIn(0f, 1f)
                        val ep = expandProgress.value.coerceIn(0f, 1f)
                        alpha = cp * (1f - ep * 2.0f).coerceIn(0f, 1f)
                        translationY = (1f - cp) * 44.dp.toPx() + ep * 16.dp.toPx()
                        val s = (0.94f + 0.06f * cp) * (1f - 0.04f * ep)
                        scaleX = s
                        scaleY = s
                    },
            )
        }

        // 4. Полноэкранный раскрытый чат: плавное пружинное раскрытие снизу вверх из компактного режима (M3 Expressive)
        if (chatInTree || controller.chatExpanded) {
            ExpandedChatSheet(
                controller = controller,
                onCollapse = { controller.chatExpanded = false },
                onVoice = ::requestOrToggleVoice,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .imePadding()
                    .navigationBarsPaddingSafe()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .graphicsLayer {
                        val cp = openProgress.value.coerceIn(0f, 1f)
                        val ep = expandProgress.value.coerceIn(0f, 1.02f)
                        val epClamped = ep.coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(0.5f, 0.92f)
                        alpha = cp * (epClamped * 1.45f).coerceIn(0f, 1f)
                        scaleX = 0.88f + 0.12f * ep
                        scaleY = 0.56f + 0.44f * ep
                        translationY = (1f - cp) * 44.dp.toPx() + (1f - epClamped) * 52.dp.toPx()
                    },
            )
        }
    }
}

/**
 * Аналитический AGSL-шейдер (API 33+) для идеально мягкого вращающегося свечения краёв экрана и панели ввода:
 * - Ноль BlurMaskFilter и ноль ступенек (экспоненциальный гауссовский спад по SDF скруглённого прямоугольника);
 * - Центр экрана отсекается ранним выходом за 2 инструкции GPU (< 0.4 мс на 120 Гц).
 */
private const val EDGE_GLOW_AGSL = """
uniform float2 uSize;
uniform float uCorner;
uniform float uSpread;
uniform float uRim;
uniform float uAngle;
uniform float uAlpha;
uniform float4 uC0;
uniform float4 uC1;
uniform float4 uC2;
uniform float4 uC3;

float sdRBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSz = uSize * 0.5;
    float2 p = fragCoord - halfSz;
    float d = sdRBox(p, halfSz, uCorner);
    if (d > 1.0) return half4(0.0);
    float inside = max(0.0, -d);
    if (inside > uSpread * 4.6 && inside > uRim * 2.0) return half4(0.0);

    float softGlow = exp(-inside / max(uSpread, 1.0));
    float crispRim = smoothstep(uRim, 0.0, inside);
    float a = clamp(softGlow * 0.72 + crispRim * 0.62, 0.0, 1.0) * uAlpha;
    if (a < 0.002) return half4(0.0);

    float t = fract((atan(p.y, p.x) + uAngle) / 6.2831853);
    float s = t * 4.0;
    float f = smoothstep(0.0, 1.0, fract(s));
    float3 col;
    if (s < 1.0) {
        col = mix(uC0.rgb, uC1.rgb, f);
    } else if (s < 2.0) {
        col = mix(uC1.rgb, uC2.rgb, f);
    } else if (s < 3.0) {
        col = mix(uC2.rgb, uC3.rgb, f);
    } else {
        col = mix(uC3.rgb, uC0.rgb, f);
    }
    return half4(col * a, a);
}
"""

private fun setShaderColor4(shader: RuntimeShader, name: String, argb: Int) {
    shader.setFloatUniform(
        name,
        android.graphics.Color.red(argb) / 255f,
        android.graphics.Color.green(argb) / 255f,
        android.graphics.Color.blue(argb) / 255f,
        1f,
    )
}

@Composable
private fun rememberThemeGlowPalette(primary: Color, isDarkUi: Boolean): IntArray =
    remember(primary, isDarkUi) {
        val hct = com.materialkolor.hct.Hct.fromInt(primary.toArgb())
        val baseHue = hct.hue
        val c = hct.chroma.coerceIn(30.0, 68.0)
        val lDeep = if (isDarkUi) 54.0 else 48.0
        val lMid = if (isDarkUi) 72.0 else 62.0
        val lBright = if (isDarkUi) 88.0 else 76.0
        intArrayOf(
            com.materialkolor.hct.Hct.from(baseHue, c, lMid).toInt(),
            com.materialkolor.hct.Hct.from((baseHue + 18.0) % 360.0, (c * 1.12).coerceAtMost(74.0), lBright).toInt(),
            com.materialkolor.hct.Hct.from((baseHue + 6.0) % 360.0, c, lDeep).toInt(),
            com.materialkolor.hct.Hct.from((baseHue + 342.0) % 360.0, (c * 1.12).coerceAtMost(74.0), lBright).toInt(),
        )
    }

/**
 * Шелковистое переливающееся свечение в цвете текущей темы по всем 4 краям экрана.
 * Плавно проявляется при нажатии «говорить» и мягко дышит в такт громкости голоса.
 * Все анимации читаются только в фазе отрисовки Canvas (0 рекомпозиций на кадр, < 0.4 мс на GPU).
 */
@Composable
private fun EdgeAuraOverlay(
    progressProvider: () -> Float,
    expandProvider: () -> Float,
    voiceLevelProvider: () -> Float,
    listenProgressProvider: () -> Float,
    isGlass: Boolean,
    isDarkUi: Boolean,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val inf = rememberInfiniteTransition(label = "edgeSwirl")
    val swirlRad = inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4600, easing = LinearEasing), RepeatMode.Restart),
        label = "swirlRad",
    )
    val themePalette = rememberThemeGlowPalette(cs.primary, isDarkUi)
    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(EDGE_GLOW_AGSL) }.getOrNull() else null
    }
    val agslPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }

    Canvas(modifier = modifier) {
        val progress = progressProvider()
        if (progress <= 0.005f || size.width <= 1f || size.height <= 1f) return@Canvas
        val ep = expandProvider()
        val listenP = listenProgressProvider().coerceIn(0f, 1f)
        val voiceLvl = voiceLevelProvider().coerceIn(0f, 1f)
        val idleBase = when {
            isGlass -> if (isDarkUi) 0.46f else 0.40f
            else -> if (isDarkUi) 0.58f else 0.48f
        }
        val baseAlpha = (idleBase + listenP * 0.26f + voiceLvl * 0.22f).coerceIn(0f, 1f) * (1f - 0.58f * ep) * progress

        if (Build.VERSION.SDK_INT >= 33 && agslShader != null) {
            val spreadPx = (18f + listenP * 9f + voiceLvl * 20f).dp.toPx()
            val rimPx = (2.6f + listenP * 0.8f + voiceLvl * 1.4f).dp.toPx()
            agslShader.setFloatUniform("uSize", size.width, size.height)
            agslShader.setFloatUniform("uCorner", 42.dp.toPx())
            agslShader.setFloatUniform("uSpread", spreadPx)
            agslShader.setFloatUniform("uRim", rimPx)
            agslShader.setFloatUniform("uAngle", swirlRad.value)
            agslShader.setFloatUniform("uAlpha", baseAlpha)
            setShaderColor4(agslShader, "uC0", themePalette[0])
            setShaderColor4(agslShader, "uC1", themePalette[1])
            setShaderColor4(agslShader, "uC2", themePalette[2])
            setShaderColor4(agslShader, "uC3", themePalette[3])
            agslPaint.shader = agslShader
            // Рисуем только 4 полосы вдоль краёв экрана — 0 лишних пикселей в центре (~4x меньше нагрузки на GPU)!
            val strip = (spreadPx * 4.6f).coerceAtLeast(rimPx * 2.2f)
                .coerceAtMost(minOf(size.width, size.height) * 0.5f)
            val nc = drawContext.canvas.nativeCanvas
            nc.drawRect(0f, 0f, size.width, strip, agslPaint)
            nc.drawRect(0f, size.height - strip, size.width, size.height, agslPaint)
            if (size.height > strip * 2f) {
                nc.drawRect(0f, strip, strip, size.height - strip, agslPaint)
                nc.drawRect(size.width - strip, strip, size.width, size.height - strip, agslPaint)
            }
        } else {
            // Мягкий градиентный фолбэк для Android < 13
            val edge = (44f + listenP * 16f + voiceLvl * 26f).dp.toPx()
            val cEdge = Color(themePalette[0]).copy(alpha = baseAlpha * 0.72f)
            val cMid = Color(themePalette[1]).copy(alpha = baseAlpha * 0.26f)
            val cZero = Color.Transparent
            drawRect(Brush.verticalGradient(0f to cEdge, 0.45f to cMid, 1f to cZero, startY = 0f, endY = edge), Offset.Zero, Size(size.width, edge))
            drawRect(Brush.verticalGradient(0f to cZero, 0.55f to cMid, 1f to cEdge, startY = size.height - edge, endY = size.height), Offset(0f, size.height - edge), Size(size.width, edge))
            drawRect(Brush.horizontalGradient(0f to cEdge, 0.45f to cMid, 1f to cZero, startX = 0f, endX = edge), Offset.Zero, Size(edge, size.height))
            drawRect(Brush.horizontalGradient(0f to cZero, 0.55f to cMid, 1f to cEdge, startX = size.width - edge, endX = size.width), Offset(size.width - edge, 0f), Size(edge, size.height))
        }
    }
}

@Composable
private fun Modifier.navigationBarsPaddingSafe(): Modifier =
    this.windowInsetsPadding(WindowInsets.navigationBars)

/**
 * Рисует точный вырезанный фрагмент размытого снимка рабочего стола (LocalBackdrop.blurredSnapshot)
 * под панелью ИИ — 0 мс на кадр, мягкое матовое стекло на 120 Гц во всех темах.
 */
@Composable
private fun Modifier.frostedAiBackdrop(alpha: Float = 0.96f): Modifier {
    if (com.example.expressivelauncher.ui.LocalFx.current.lite) return this
    val backdrop = LocalBackdrop.current ?: return this
    val winOriginRef = remember {
        object {
            var value = Offset.Zero
        }
    }
    return this
        .onGloballyPositioned { coords ->
            winOriginRef.value = coords.localToWindow(Offset.Zero)
        }
        .drawBehind {
            val bmp = backdrop.blurredSnapshot ?: return@drawBehind
            val snap = backdrop.snapshot
            val fullW = snap?.width?.toFloat() ?: (bmp.width * 5f)
            val fullH = snap?.height?.toFloat() ?: (bmp.height * 5f)
            if (fullW <= 1f || fullH <= 1f || size.width <= 1f || size.height <= 1f) return@drawBehind
            val winOrigin = winOriginRef.value
            val relX = (winOrigin.x - backdrop.origin.x).coerceIn(0f, fullW)
            val relY = (winOrigin.y - backdrop.origin.y).coerceIn(0f, fullH)
            val sx = bmp.width / fullW
            val sy = bmp.height / fullH
            val srcX = (relX * sx).roundToInt().coerceIn(0, (bmp.width - 1).coerceAtLeast(0))
            val srcY = (relY * sy).roundToInt().coerceIn(0, (bmp.height - 1).coerceAtLeast(0))
            val srcW = (size.width * sx).roundToInt().coerceIn(1, (bmp.width - srcX).coerceAtLeast(1))
            val srcH = (size.height * sy).roundToInt().coerceIn(1, (bmp.height - srcY).coerceAtLeast(1))
            drawImage(
                image = bmp,
                srcOffset = IntOffset(srcX, srcY),
                srcSize = IntSize(srcW, srcH),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                alpha = alpha,
            )
        }
}

/** Живой 4-полосный мини-эквалайзер внутри кнопки записи (0 рекомпозиций на кадр). */
@Composable
private fun ListeningEqualizer(
    voiceLevelProvider: () -> Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val inf = rememberInfiniteTransition(label = "eqWave")
    val phaseState = inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(980, easing = LinearEasing), RepeatMode.Restart),
        label = "eqPhase",
    )
    val phases = remember { floatArrayOf(0f, 1.45f, 2.65f, 0.85f) }
    val weights = remember { floatArrayOf(0.72f, 1.0f, 0.90f, 0.68f) }
    Canvas(modifier = modifier) {
        val phase = phaseState.value
        val barW = (size.width * 0.145f).coerceIn(2.8.dp.toPx(), 4.2.dp.toPx())
        val gap = (size.width - barW * 4f) / 3f
        val lvl = voiceLevelProvider().coerceIn(0f, 1f)
        for (i in 0 until 4) {
            val wave = 0.5f + 0.5f * sin(phase + phases[i])
            val frac = (0.24f + 0.18f * wave + 0.58f * lvl * (0.42f + 0.58f * wave)) * weights[i]
            val h = size.height * frac.coerceIn(0.22f, 1f)
            val x = i * (barW + gap)
            val top = (size.height - h) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, top),
                size = Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}

/** Плавный трёхточечный индикатор размышления Кумо (0 рекомпозиций на кадр). */
@Composable
private fun ThinkingDots(color: Color, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "thinkDots")
    val phaseState = inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart),
        label = "thinkPhase",
    )
    Canvas(modifier = modifier.size(width = 26.dp, height = 10.dp)) {
        val phase = phaseState.value
        val r = 2.6.dp.toPx()
        val cy = size.height / 2f
        val step = (size.width - 2f * r) / 2f
        for (i in 0 until 3) {
            val s = 0.5f + 0.5f * sin(phase - i * 1.15f)
            drawCircle(
                color = color.copy(alpha = 0.35f + 0.65f * s),
                radius = r * (0.72f + 0.34f * s),
                center = Offset(r + i * step, cy - s * 1.6.dp.toPx()),
            )
        }
    }
}

/**
 * Крупное скруглённое поле ввода Ask AI с круглой кнопкой микрофона / отправки справа —
 * 1:1 по Untitle3d.figcraft (Node 20: 886×260px градиент #883026→#561E18 @86%,
 * Node 22: круглая кнопка 145px с градиентом #FFD3CC→#975E56 и иконкой #5D2520,
 * Node 34: текст "Ask AI..." 64px с вертикальным градиентом #FFD3CC→#975E56).
 */
@Composable
private fun AskAiInputBar(
    controller: AssistantController,
    onVoice: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    barHeight: androidx.compose.ui.unit.Dp = if (compact) 64.dp else 94.dp,
    interactive: Boolean = true,
) {
    val spec = LocalThemeSpec.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val cs = MaterialTheme.colorScheme
    val ac = accentColors()
    val isDarkUi = cs.surface.luminance() < 0.5f
    val haptics = LocalHaptics.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val shape = CircleShape

    val glassInk = if (isDarkUi) Color.White else Color(0xFF1C1C1E)
    val glassTextShadow = when {
        fx.lite -> null
        isDarkUi -> Shadow(Color.Black.copy(alpha = 0.42f), Offset(0f, 1f), 5f)
        else -> Shadow(Color.White.copy(alpha = 0.55f), Offset(0f, 1f), 3f)
    }

    // Полная адаптация под светлую и тёмную тему во всех 3 стилях (Expressive, Liquid Glass, Material You Lite)
    val pillColors = remember(spec.accentChrome, spec.lite, spec.glass, isDarkUi, cs.primary, cs.surfaceContainerLowest, cs.surfaceContainerHigh, cs.primaryContainer) {
        val hct = com.materialkolor.hct.Hct.fromInt(cs.primary.toArgb())
        val hue = hct.hue
        val darkC = hct.chroma.coerceAtMost(42.0)
        val topC = hct.chroma.coerceAtMost(48.0)
        val lightC = hct.chroma.coerceAtMost(28.0)

        val bgTop = when {
            spec.lite -> (if (isDarkUi) cs.surfaceContainerHighest else cs.surfaceContainerLowest).copy(alpha = 0.80f)
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, topC, 27.0).toInt()).copy(alpha = 0.74f)
            else -> Color(com.materialkolor.hct.Hct.from(hue, lightC * 0.85, 96.0).toInt()).copy(alpha = 0.78f)
        }
        val bgBottom = when {
            spec.lite -> (if (isDarkUi) cs.surfaceContainerHigh else cs.surfaceContainerLow).copy(alpha = 0.86f)
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, darkC, 17.0).toInt()).copy(alpha = 0.82f)
            else -> Color(com.materialkolor.hct.Hct.from(hue, lightC, 91.0).toInt()).copy(alpha = 0.85f)
        }

        val micTop = when {
            spec.glass -> Color.White.copy(alpha = if (isDarkUi) 0.26f else 0.86f)
            spec.lite -> cs.primaryContainer
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, lightC, 88.0).toInt())
            else -> Color(com.materialkolor.hct.Hct.from(hue, darkC, 40.0).toInt())
        }
        val micBottom = when {
            spec.glass -> Color.White.copy(alpha = if (isDarkUi) 0.14f else 0.64f)
            spec.lite -> cs.primaryContainer
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, (lightC * 1.1).coerceAtMost(32.0), 48.0).toInt())
            else -> Color(com.materialkolor.hct.Hct.from(hue, darkC, 30.0).toInt())
        }

        val hintTop = when {
            spec.glass -> glassInk.copy(alpha = 0.86f)
            spec.lite -> cs.onSurface.copy(alpha = 0.80f)
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, lightC, 88.0).toInt())
            else -> Color(com.materialkolor.hct.Hct.from(hue, darkC * 0.9, 24.0).toInt())
        }
        val hintBottom = when {
            spec.glass -> glassInk.copy(alpha = 0.68f)
            spec.lite -> cs.onSurface.copy(alpha = 0.56f)
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, (lightC * 1.05).coerceAtMost(30.0), 60.0).toInt())
            else -> Color(com.materialkolor.hct.Hct.from(hue, darkC * 0.8, 40.0).toInt())
        }

        val iconFgIdle = when {
            spec.glass -> glassInk
            spec.lite -> cs.onPrimaryContainer
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, darkC, 20.0).toInt())
            else -> Color(com.materialkolor.hct.Hct.from(hue, lightC * 0.6, 97.0).toInt())
        }

        val inputText = when {
            spec.glass -> glassInk
            spec.lite -> cs.onSurface
            isDarkUi -> hintTop
            else -> Color(com.materialkolor.hct.Hct.from(hue, darkC * 0.8, 16.0).toInt())
        }
        arrayOf(bgTop, bgBottom, micTop, micBottom, hintTop, hintBottom, iconFgIdle, inputText)
    }
    val bgBrush = remember(pillColors) { Brush.verticalGradient(listOf(pillColors[0], pillColors[1])) }
    val micBrush = remember(pillColors) { Brush.verticalGradient(listOf(pillColors[2], pillColors[3])) }
    val hintBrush = remember(pillColors) { Brush.verticalGradient(listOf(pillColors[4], pillColors[5])) }

    val isThinking = controller.activity == MascotActivity.THINKING
    // Учитываем listeningPending с самого первого кадра открытия И сохраняем последнее состояние во время анимации закрытия,
    // чтобы «Ask AI...» никогда не проскакивало при открытии и закрытии!
    val liveListening = controller.activity == MascotActivity.LISTENING || controller.listeningPending
    var frozenListening by remember { mutableStateOf(liveListening) }
    if (controller.open) {
        frozenListening = liveListening
    }
    val isListening = if (controller.open) liveListening else frozenListening
    // Храним как State + Animatable, чтобы smoothListen и RMS-голос читались ТОЛЬКО в draw/graphicsLayer (0 рекомпозиций!)
    val smoothListenState = animateFloatAsState(
        targetValue = if (isListening) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "barSmoothListen",
    )
    val smoothVoiceState = remember { Animatable(0f) }
    LaunchedEffect(controller, isListening) {
        if (!isListening) {
            smoothVoiceState.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 140f))
            return@LaunchedEffect
        }
        androidx.compose.runtime.snapshotFlow { controller.voiceLevel }
            .collectLatest { target ->
                smoothVoiceState.animateTo(target.coerceIn(0f, 1f), spring(dampingRatio = 0.86f, stiffness = 130f))
            }
    }
    val listeningAccent = cs.primary
    val iconFg = if (isListening) cs.onPrimary else pillColors[6]
    val textColor = pillColors[7]
    val hasText = controller.inputText.isNotBlank()

    // Размеры по Untitle3d.figcraft (в Liquid Glass чуть изящнее, как стеклянные панели iOS 26)
    val startPad = when {
        compact -> 22.dp
        spec.glass -> 26.dp
        else -> 34.dp
    }
    val endPad = when {
        compact -> 11.dp
        spec.glass -> 14.dp
        else -> 20.dp
    }
    val micSize = when {
        compact -> 46.dp
        spec.glass -> 50.dp
        else -> 55.dp
    }
    val micIconSize = when {
        compact -> 25.dp
        spec.glass -> 26.dp
        else -> 31.dp
    }
    val fontSize = when {
        compact -> 19.sp
        spec.glass -> 21.sp
        else -> 24.sp
    }

    val barContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .padding(start = startPad, end = endPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (controller.inputText.isEmpty()) {
                    Text(
                        text = if (isListening) stringResource(R.string.ai_listening_hint) else stringResource(R.string.ai_ask_hint),
                        // Наследуем выбранный пользователем шрифт лаунчера (включая кастомный TTF и поправку базовой линии)
                        style = if (spec.glass) {
                            MaterialTheme.typography.titleLarge.copy(
                                fontSize = fontSize,
                                fontWeight = FontWeight.Normal,
                                color = glassInk.copy(alpha = 0.86f),
                                shadow = glassTextShadow,
                            )
                        } else {
                            MaterialTheme.typography.titleLarge.copy(
                                fontSize = fontSize,
                                fontWeight = FontWeight.Normal,
                                brush = hintBrush,
                            )
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = controller.inputText,
                    onValueChange = { if (interactive) controller.inputText = it },
                    enabled = interactive,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = textColor,
                        fontSize = if (compact) 18.sp else 21.sp,
                        fontWeight = FontWeight.Normal,
                        shadow = if (spec.glass) glassTextShadow else null,
                    ),
                    cursorBrush = SolidColor(if (spec.glass) glassInk else pillColors[2]),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (interactive && controller.inputText.isNotBlank()) {
                                haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                                keyboard?.hide()
                                controller.send()
                            }
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { state ->
                            controller.userTypingFocused = state.isFocused
                            if (state.isFocused) controller.stopVoiceListening(manualPause = false)
                        },
                )
            }

            // Правая круглая кнопка: Микрофон (или Эквалайзер во время записи / Отправить / Стоп) — 0 рекомпозиций на кадр!
            Box(
                modifier = Modifier
                    .size(micSize)
                    .graphicsLayer {
                        val lp = smoothListenState.value
                        val vl = smoothVoiceState.value
                        val ps = 1f + vl * 0.14f * lp
                        scaleX = ps
                        scaleY = ps
                    }
                    .clip(CircleShape)
                    .drawBehind {
                        val lp = smoothListenState.value.coerceIn(0f, 1f)
                        val cTop = lerpColor(pillColors[2], listeningAccent, lp)
                        val cBot = lerpColor(pillColors[3], cs.tertiary, lp)
                        drawRect(Brush.linearGradient(listOf(cTop, cBot)))
                        val rimW = (0.75f + 0.55f * lp).dp.toPx()
                        val rimA = (if (isDarkUi) 0.20f else 0.38f) + 0.28f * lp
                        drawCircle(
                            color = Color.White.copy(alpha = rimA.coerceIn(0f, 0.85f)),
                            radius = (size.minDimension - rimW) / 2f,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = rimW),
                        )
                    }
                    .then(
                        if (spec.glass && !fx.lite && !isListening) Modifier.cornerGlints(CircleShape, strength = 0.7f) else Modifier,
                    )
                    .then(
                        if (interactive) Modifier.bouncyClickable(
                            onClick = {
                                haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                                when {
                                    isThinking -> controller.cancelGeneration()
                                    hasText && !isListening -> {
                                        keyboard?.hide()
                                        controller.send()
                                    }
                                    else -> onVoice()
                                }
                            },
                        ) else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = when {
                        isThinking -> "stop"
                        isListening -> "listening"
                        hasText -> "send"
                        else -> "mic"
                    },
                    transitionSpec = { (fadeIn(tween(180)) + scaleIn(initialScale = 0.82f)) togetherWith (fadeOut(tween(140)) + scaleOut(targetScale = 0.82f)) },
                    label = "aiActionBtn",
                ) { mode ->
                    if (mode == "listening") {
                        ListeningEqualizer(
                            voiceLevelProvider = { smoothVoiceState.value },
                            color = iconFg,
                            modifier = Modifier.size(width = 26.dp, height = 24.dp),
                        )
                    } else {
                        val icon = when (mode) {
                            "stop" -> Icons.Rounded.Stop
                            "send" -> Icons.Rounded.ArrowUpward
                            else -> Icons.Rounded.Mic
                        }
                        Icon(icon, contentDescription = null, tint = iconFg, modifier = Modifier.size(micIconSize))
                    }
                }
            }
        }
    }

    // Поглощаем нажатия только пока поле действительно активно.
    val blockTap = if (interactive) Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {},
    ) else Modifier

    // Шелковистый аналитический AGSL-контур в цвет темы по краям панели ввода (в энергосбережении — статический контур без бесконечной анимации)
    val rimLite = fx.lite || fx.reducedAnim
    val barSwirlRad = if (!rimLite) {
        rememberInfiniteTransition(label = "barRimSwirl").animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
            label = "barSwirlRad",
        )
    } else null
    val barThemePalette = rememberThemeGlowPalette(cs.primary, isDarkUi)
    val barAgslShader = remember(rimLite) {
        if (!rimLite && Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(EDGE_GLOW_AGSL) }.getOrNull() else null
    }
    val barAgslPaint = remember(rimLite) { if (rimLite) null else android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }

    val smoothVoiceRimModifier = Modifier.drawWithContent {
        drawContent()
        val lp = smoothListenState.value.coerceIn(0f, 1f)
        if (lp <= 0.005f || size.width <= 1f || size.height <= 1f) return@drawWithContent
        val vl = smoothVoiceState.value.coerceIn(0f, 1f)
        if (Build.VERSION.SDK_INT >= 33 && barAgslShader != null && barAgslPaint != null && barSwirlRad != null) {
            val spreadPx = (6.5f + vl * 11f).dp.toPx() * lp
            val rimPx = (2.0f + vl * 1.5f).dp.toPx() * lp
            barAgslShader.setFloatUniform("uSize", size.width, size.height)
            barAgslShader.setFloatUniform("uCorner", size.height * 0.5f)
            barAgslShader.setFloatUniform("uSpread", spreadPx.coerceAtLeast(1f))
            barAgslShader.setFloatUniform("uRim", rimPx.coerceAtLeast(0.5f))
            barAgslShader.setFloatUniform("uAngle", barSwirlRad.value)
            barAgslShader.setFloatUniform("uAlpha", ((0.76f + vl * 0.24f) * lp).coerceIn(0f, 1f))
            setShaderColor4(barAgslShader, "uC0", barThemePalette[0])
            setShaderColor4(barAgslShader, "uC1", barThemePalette[1])
            setShaderColor4(barAgslShader, "uC2", barThemePalette[2])
            setShaderColor4(barAgslShader, "uC3", barThemePalette[3])
            barAgslPaint.shader = barAgslShader
            drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, barAgslPaint)
        } else {
            val sw = (1.6f + vl * 1.4f).dp.toPx() * lp
            drawRoundRect(
                color = Color(barThemePalette[1]).copy(alpha = (0.72f * lp).coerceIn(0f, 1f)),
                topLeft = Offset(sw * 0.5f, sw * 0.5f),
                size = Size(size.width - sw, size.height - sw),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.5f, size.height * 0.5f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = sw),
            )
        }
    }

    val idleRim = remember(isDarkUi, cs.outlineVariant) {
        if (isDarkUi) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.28f),
                    Color.White.copy(alpha = 0.06f),
                    Color.White.copy(alpha = 0.14f),
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.82f),
                    cs.outlineVariant.copy(alpha = 0.28f),
                    Color.White.copy(alpha = 0.42f),
                ),
            )
        }
    }

    if (spec.glass) {
        // Настоящее жидкое стекло поверх снимка рабочего стола (LocalBackdrop), адаптированное под светлую/тёмную тему
        GlassPanel(
            shape = shape,
            color = if (isDarkUi) Color(0xFF14161D) else Color.White,
            contentColor = glassInk,
            glassAlpha = if (isDarkUi) 0.44f else 0.40f,
            elevation = 12.dp,
            modifier = modifier
                .then(blockTap)
                .then(smoothVoiceRimModifier)
                .then(if (interactive) Modifier.liquidPress(subtle = true) else Modifier),
        ) {
            barContent()
        }
    } else {
        Box(
            modifier = modifier
                .then(blockTap)
                .then(if (fx.lite) Modifier else Modifier.shadow(if (spec.shadows) 18.dp else 6.dp, shape, clip = false))
                .clip(shape)
                .frostedAiBackdrop(alpha = 0.96f)
                .background(bgBrush)
                .border(0.9.dp, idleRim, shape)
                .then(smoothVoiceRimModifier),
        ) {
            barContent()
        }
    }
}

/**
 * Плавающие компактные пузыри диалога над персонажем (по макету пользователя):
 * - Сверху справа — пузырь запроса пользователя с «хвостиком» справа внизу;
 * - Слева над пузырём Кумо — компактная плавающая таблетка действий (Копировать / Озвучить / Развернуть чат);
 * - Снизу слева — пузырь ответа Кумо с «хвостиком» слева внизу, карточками действий («Отменить») и подтверждениями.
 */
@Composable
private fun CompactResponseBubble(
    controller: AssistantController,
    userQuery: String,
    message: ChatMessage?,
    maxHeight: androidx.compose.ui.unit.Dp,
    onExpand: () -> Unit,
) {
    val context = LocalContext.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val spec = LocalThemeSpec.current
    val cs = MaterialTheme.colorScheme
    val isDarkUi = cs.surface.luminance() < 0.5f
    val glassInk = if (isDarkUi) Color.White else Color(0xFF1C1C1E)
    val errColor = if (isDarkUi) Color(0xFFFFB4AB) else cs.error

    // Цвета пузырей в гармонии с текущей темой (Expressive / Liquid Glass / Material You Lite, светлая и тёмная темы)
    val bubblePalette = remember(spec.lite, spec.glass, isDarkUi, cs.primary, cs.surfaceContainerLowest, cs.surfaceContainerHigh) {
        val hct = com.materialkolor.hct.Hct.fromInt(cs.primary.toArgb())
        val hue = hct.hue
        val darkC = hct.chroma.coerceAtMost(44.0)
        val lightC = hct.chroma.coerceAtMost(26.0)
        // Правый пузырь пользователя: чуть теплее/светлее пузыря Кумо (как на макете)
        val userTop = when {
            spec.lite -> (if (isDarkUi) cs.surfaceContainerHighest else cs.surfaceContainerLowest).copy(alpha = 0.86f)
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, darkC * 0.92, 34.0).toInt()).copy(alpha = 0.82f)
            else -> Color(com.materialkolor.hct.Hct.from(hue, lightC * 0.95, 92.0).toInt()).copy(alpha = 0.86f)
        }
        val userBot = when {
            spec.lite -> (if (isDarkUi) cs.surfaceContainerHigh else cs.surfaceContainerLow).copy(alpha = 0.90f)
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, darkC * 0.85, 25.0).toInt()).copy(alpha = 0.88f)
            else -> Color(com.materialkolor.hct.Hct.from(hue, lightC, 86.0).toInt()).copy(alpha = 0.90f)
        }
        // Левый пузырь Кумо: глубокий насыщенный градиент, как у панели Ask AI
        val aiTop = when {
            spec.lite -> (if (isDarkUi) cs.surfaceContainerHigh else cs.surfaceContainerLowest).copy(alpha = 0.88f)
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, darkC, 27.0).toInt()).copy(alpha = 0.86f)
            else -> Color(com.materialkolor.hct.Hct.from(hue, lightC * 0.85, 97.0).toInt()).copy(alpha = 0.88f)
        }
        val aiBot = when {
            spec.lite -> (if (isDarkUi) cs.surfaceContainer else cs.surfaceContainerLow).copy(alpha = 0.92f)
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, darkC, 17.0).toInt()).copy(alpha = 0.92f)
            else -> Color(com.materialkolor.hct.Hct.from(hue, lightC, 91.0).toInt()).copy(alpha = 0.92f)
        }
        val pillBg = when {
            spec.glass -> (if (isDarkUi) Color(0xFF14161D) else Color.White).copy(alpha = 0.62f)
            isDarkUi -> Color(com.materialkolor.hct.Hct.from(hue, darkC * 0.85, 22.0).toInt()).copy(alpha = 0.82f)
            else -> Color(com.materialkolor.hct.Hct.from(hue, lightC * 0.85, 94.0).toInt()).copy(alpha = 0.88f)
        }
        val textFg = when {
            spec.glass -> glassInk
            isDarkUi -> Color.White.copy(alpha = 0.95f)
            else -> Color(com.materialkolor.hct.Hct.from(hue, darkC * 0.85, 16.0).toInt())
        }
        arrayOf(userTop, userBot, aiTop, aiBot, pillBg, textFg)
    }
    val userBrush = remember(bubblePalette) { Brush.verticalGradient(listOf(bubblePalette[0], bubblePalette[1])) }
    val aiBrush = remember(bubblePalette) { Brush.verticalGradient(listOf(bubblePalette[2], bubblePalette[3])) }
    val pillBg = bubblePalette[4]
    val fg = bubblePalette[5]
    val subFg = fg.copy(alpha = 0.72f)
    val rimBrush = remember(isDarkUi, cs.outlineVariant) {
        if (isDarkUi) {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.12f)))
        } else {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.84f), cs.outlineVariant.copy(alpha = 0.26f), Color.White.copy(alpha = 0.44f)))
        }
    }

    val userShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 24.dp, bottomEnd = 6.dp)
    val aiShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 6.dp, bottomEnd = 26.dp)
    val blockTap = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {},
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 1. Верхний правый пузырь — сообщение пользователя
        if (userQuery.isNotBlank()) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                val userInner: @Composable () -> Unit = {
                    Text(
                        text = userQuery,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 17.5.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = fg,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
                if (spec.glass) {
                    GlassPanel(
                        shape = userShape,
                        color = if (isDarkUi) Color(0xFF1A1D26) else Color.White,
                        contentColor = glassInk,
                        glassAlpha = if (isDarkUi) 0.52f else 0.54f,
                        elevation = 10.dp,
                        modifier = Modifier
                            .widthIn(min = 68.dp, max = 278.dp)
                            .then(blockTap),
                    ) { userInner() }
                } else {
                    Box(
                        modifier = Modifier
                            .widthIn(min = 68.dp, max = 278.dp)
                            .then(blockTap)
                            .then(if (fx.lite) Modifier else Modifier.shadow(if (spec.shadows) 12.dp else 3.dp, userShape, clip = false))
                            .clip(userShape)
                            .frostedAiBackdrop(alpha = 0.94f)
                            .background(userBrush)
                            .border(0.8.dp, rimBrush, userShape),
                    ) { userInner() }
                }
            }
        }

        // 2. Нижний левый блок: мини-таблетка действий прямо над пузырём + пузырь ответа Кумо
        if (message != null) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Мини-таблетка действий [Копировать | Озвучить | Полный чат] прямо над левым пузырём, как на макете
                if (message.text.isNotBlank() || message.cards.isNotEmpty()) {
                    val copiedMsg = stringResource(R.string.ai_copied)
                    Row(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .then(if (fx.lite) Modifier else Modifier.shadow(if (spec.shadows) 6.dp else 1.dp, CircleShape, clip = false))
                            .clip(CircleShape)
                            .frostedAiBackdrop(alpha = 0.92f)
                            .background(pillBg)
                            .border(0.7.dp, rimBrush, CircleShape)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (message.text.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        context.getSystemService(ClipboardManager::class.java)
                                            ?.setPrimaryClip(ClipData.newPlainText("Kumo", message.text))
                                        LauncherToast.show(copiedMsg)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.ai_copy_reply),
                                    tint = fg.copy(alpha = 0.88f),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .clickable { controller.toggleSpeakLast() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (controller.isSpeaking) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.ai_speak),
                                    tint = fg.copy(alpha = 0.90f),
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable { onExpand() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.OpenInFull,
                                contentDescription = stringResource(R.string.ai_expand_chat),
                                tint = fg.copy(alpha = 0.78f),
                                modifier = Modifier.size(13.5.dp),
                            )
                        }
                    }
                }

                // Левый пузырь ответа Кумо
                val aiInner: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (message.text.isNotEmpty()) {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 17.5.sp,
                                    lineHeight = 23.sp,
                                    fontWeight = FontWeight.Normal,
                                ),
                                color = if (message.isError) errColor else fg,
                            )
                        } else if (message.streaming) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ThinkingDots(color = fg.copy(alpha = 0.82f))
                                Text(
                                    text = stringResource(R.string.ai_thinking),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = subFg,
                                )
                            }
                        }

                        for (card in message.cards) {
                            ActionResultCard(
                                card = card,
                                onUndo = { controller.undoCard(message.id, card) },
                            )
                        }

                        for (pending in message.confirmations) {
                            ConfirmationCard(
                                pending = pending,
                                onConfirm = { controller.confirmPending(message.id, pending) },
                                onReject = { controller.rejectPending(message.id, pending) },
                            )
                        }
                    }
                }

                val hasCards = message.cards.isNotEmpty() || message.confirmations.isNotEmpty()
                val aiMaxWidth = if (hasCards) 320.dp else 292.dp
                if (spec.glass) {
                    GlassPanel(
                        shape = aiShape,
                        color = if (isDarkUi) Color(0xFF14161D) else Color.White,
                        contentColor = glassInk,
                        glassAlpha = if (isDarkUi) 0.56f else 0.58f,
                        elevation = 12.dp,
                        modifier = Modifier
                            .widthIn(min = 96.dp, max = aiMaxWidth)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onExpand,
                            ),
                    ) { aiInner() }
                } else {
                    Box(
                        modifier = Modifier
                            .widthIn(min = 96.dp, max = aiMaxWidth)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onExpand,
                            )
                            .then(if (fx.lite) Modifier else Modifier.shadow(if (spec.shadows) 14.dp else 3.dp, aiShape, clip = false))
                            .clip(aiShape)
                            .frostedAiBackdrop(alpha = 0.95f)
                            .background(aiBrush)
                            .border(0.85.dp, rimBrush, aiShape),
                    ) { aiInner() }
                }
            }
        }
    }
}

/**
 * Компактная интерактивная карточка выполненного действия с кнопкой «Отменить».
 */
@Composable
private fun ActionResultCard(
    card: AiActionCard,
    onUndo: () -> Unit,
) {
    val spec = LocalThemeSpec.current
    val cs = MaterialTheme.colorScheme
    val ac = accentColors()
    val isDarkUi = cs.surface.luminance() < 0.5f
    val cardBg = when {
        !card.ok -> cs.errorContainer.copy(alpha = 0.9f)
        spec.glass -> if (isDarkUi) {
            Color.White.copy(alpha = if (card.undone) 0.08f else 0.16f)
        } else {
            Color.Black.copy(alpha = if (card.undone) 0.04f else 0.07f)
        }
        spec.accentChrome -> if (isDarkUi) {
            ac.field.copy(alpha = if (card.undone) 0.55f else 0.92f)
        } else {
            ac.field.copy(alpha = if (card.undone) 0.55f else 0.95f)
        }
        else -> cs.secondaryContainer.copy(alpha = if (card.undone) 0.55f else 0.92f)
    }
    val cardFg = when {
        !card.ok -> cs.onErrorContainer
        spec.glass -> if (isDarkUi) Color.White else Color(0xFF1C1C1E)
        spec.accentChrome -> ac.onField
        else -> cs.onSecondaryContainer
    }
    val cardShape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(cardBg)
            .then(
                if (spec.glass) {
                    Modifier.border(
                        0.6.dp,
                        if (isDarkUi) Color.White.copy(alpha = 0.26f) else Color.Black.copy(alpha = 0.10f),
                        cardShape,
                    )
                } else Modifier,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(cardFg.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (card.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = cardFg,
                modifier = Modifier.size(16.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.labelLarge,
                color = cardFg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (card.subtitle.isNotBlank()) {
                Text(
                    text = card.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = cardFg.copy(alpha = 0.74f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (card.ok && card.snapshotId != null && !card.undone) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(cardFg.copy(alpha = 0.14f))
                    .bouncyClickable(onClick = { onUndo() })
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = stringResource(R.string.ai_undo),
                    tint = cardFg,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.ai_undo),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cardFg,
                )
            }
        }
    }
}

@Composable
private fun ConfirmationCard(
    pending: PendingConfirmation,
    onConfirm: () -> Unit,
    onReject: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cs.tertiaryContainer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = pending.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = cs.onTertiaryContainer,
        )
        Text(
            text = pending.description,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onTertiaryContainer.copy(alpha = 0.85f),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            OutlinedButton(onClick = onReject, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                Text(stringResource(R.string.cancel))
            }
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(stringResource(R.string.confirm))
            }
        }
    }
}

/**
 * Полноценный раскрытый чат Kumo с живым персонажем в шапке и полной историей.
 */
@Composable
private fun ExpandedChatSheet(
    controller: AssistantController,
    onCollapse: () -> Unit,
    onVoice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = LocalSettings.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val spec = LocalThemeSpec.current
    val cs = MaterialTheme.colorScheme
    val ac = accentColors()
    val listState = rememberLazyListState()
    val shape = RoundedCornerShape(32.dp)

    LaunchedEffect(controller.messages.size, controller.messages.lastOrNull()?.text?.length) {
        if (controller.messages.isNotEmpty()) {
            listState.animateScrollToItem(controller.messages.lastIndex)
        }
    }

    val isDarkUi = cs.surface.luminance() < 0.5f
    val glassInk = if (isDarkUi) Color.White else Color(0xFF1C1C1E)
    val lightExpressivePalette = remember(cs.primary) {
        val hct = com.materialkolor.hct.Hct.fromInt(cs.primary.toArgb())
        val hue = hct.hue
        val c = hct.chroma.coerceAtMost(32.0)
        arrayOf(
            Color(com.materialkolor.hct.Hct.from(hue, c * 0.45, 96.0).toInt()).copy(alpha = 0.98f), // sheetBg
            Color(com.materialkolor.hct.Hct.from(hue, c * 0.90, 15.0).toInt()), // sheetFg
            Color(com.materialkolor.hct.Hct.from(hue, c * 0.85, 86.0).toInt()), // userBg
            Color(com.materialkolor.hct.Hct.from(hue, c * 0.95, 16.0).toInt()), // userFg
            Color(com.materialkolor.hct.Hct.from(hue, c * 0.25, 99.0).toInt()), // assistantBg
            Color(com.materialkolor.hct.Hct.from(hue, c * 0.80, 18.0).toInt()), // assistantFg
        )
    }
    val sheetBg = when {
        spec.accentChrome -> if (isDarkUi) ac.sheet.copy(alpha = 0.86f) else lightExpressivePalette[0].copy(alpha = 0.88f)
        else -> (if (isDarkUi) cs.surfaceContainer else cs.surfaceContainerLow).copy(alpha = 0.88f)
    }
    val sheetFg = when {
        spec.glass -> glassInk
        spec.accentChrome -> if (isDarkUi) ac.onSheet else lightExpressivePalette[1]
        else -> cs.onSurface
    }
    val errColor = if (isDarkUi) Color(0xFFFFB4AB) else cs.error

    val sheetBody: @Composable () -> Unit = {
        val ctx = LocalContext.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 340.dp, max = 640.dp)
                .padding(top = 8.dp, bottom = 10.dp),
        ) {
        // Тонкая ручка-индикатор сверху
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 6.dp)
                .size(width = 36.dp, height = 4.dp)
                .clip(CircleShape)
                .background(sheetFg.copy(alpha = 0.22f)),
        )
        // Шапка чата с живым мини-персонажем
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MascotCharacter(
                expression = controller.expression,
                activity = controller.activity,
                size = 48.dp,
                style = settings.aiCharacterStyle,
                compact = false,
                animateIdle = true,
                voiceLevelProvider = { controller.voiceLevel },
                isTyping = controller.inputText.isNotEmpty(),
                onPoke = { controller.pokeMascot() },
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ai_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = sheetFg,
                )
                Text(
                    text = when (controller.activity) {
                        MascotActivity.THINKING -> stringResource(R.string.ai_thinking)
                        MascotActivity.LISTENING -> stringResource(R.string.ai_listening_hint)
                        MascotActivity.SPEAKING -> stringResource(R.string.ai_speaking)
                        else -> stringResource(R.string.ai_subtitle_ready)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = sheetFg.copy(alpha = 0.72f),
                )
            }
            IconButton(onClick = { controller.clearConversation() }) {
                Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.ai_clear_chat), tint = sheetFg)
            }
            IconButton(onClick = onCollapse) {
                Icon(Icons.Rounded.CloseFullscreen, stringResource(R.string.ai_collapse_chat), tint = sheetFg)
            }
            IconButton(onClick = { controller.closeAssistant() }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.cancel), tint = sheetFg)
            }
        }

        // Лента сообщений (или быстрые подсказки, если диалог пуст)
        if (controller.messages.isEmpty()) {
            val suggestions = listOf(
                stringResource(R.string.kumo_suggest_style_home),
                stringResource(R.string.kumo_suggest_dark_theme),
                stringResource(R.string.kumo_suggest_flashlight),
                stringResource(R.string.kumo_suggest_battery),
                stringResource(R.string.kumo_suggest_round_icons),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (chip in suggestions) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(sheetFg.copy(alpha = if (isDarkUi) 0.11f else 0.08f))
                                .border(0.75.dp, sheetFg.copy(alpha = 0.16f), CircleShape)
                                .bouncyClickable(onClick = { controller.send(chip) })
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = chip,
                                style = MaterialTheme.typography.labelLarge,
                                color = sheetFg,
                            )
                        }
                    }
                }
            }
        } else {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(controller.messages, key = { it.id }) { msg ->
                val isUser = msg.role == ChatRole.USER
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (fx.reducedAnim) Modifier else Modifier.animateItem()),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                ) {
                    val bubbleBg = when {
                        spec.glass && isDarkUi -> if (isUser) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.11f)
                        spec.glass -> if (isUser) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.72f)
                        spec.accentChrome && isDarkUi -> if (isUser) ac.field else ac.panel
                        spec.accentChrome -> if (isUser) lightExpressivePalette[2] else lightExpressivePalette[4]
                        else -> if (isUser) cs.primaryContainer else cs.surfaceContainerHigh
                    }
                    val txtColor = when {
                        msg.isError -> errColor
                        spec.glass -> glassInk
                        spec.accentChrome && isDarkUi -> if (isUser) ac.onField else ac.onPanel
                        spec.accentChrome -> if (isUser) lightExpressivePalette[3] else lightExpressivePalette[5]
                        else -> if (isUser) cs.onPrimaryContainer else cs.onSurface
                    }
                    Column(
                        modifier = Modifier
                            .widthIn(max = 310.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 22.dp,
                                    topEnd = 22.dp,
                                    bottomStart = if (isUser) 22.dp else 8.dp,
                                    bottomEnd = if (isUser) 8.dp else 22.dp,
                                ),
                            )
                            .background(bubbleBg)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (msg.text.isNotEmpty()) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = txtColor,
                            )
                        }
                        for (card in msg.cards) {
                            ActionResultCard(
                                card = card,
                                onUndo = { controller.undoCard(msg.id, card) },
                            )
                        }
                        for (pending in msg.confirmations) {
                            ConfirmationCard(
                                pending = pending,
                                onConfirm = { controller.confirmPending(msg.id, pending) },
                                onReject = { controller.rejectPending(msg.id, pending) },
                            )
                        }
                    }
                }
            }
        }
        }

        // Поле ввода внизу развёрнутого чата
        AskAiInputBar(
            controller = controller,
            onVoice = onVoice,
            compact = true,
            barHeight = 62.dp,
            interactive = controller.open && controller.chatExpanded,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        }
    }

    val blockTap = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {},
    )
    if (spec.glass) {
        GlassPanel(
            shape = shape,
            color = if (isDarkUi) Color(0xFF14161D) else Color.White,
            contentColor = glassInk,
            glassAlpha = if (isDarkUi) 0.60f else 0.62f,
            elevation = 14.dp,
            modifier = modifier.fillMaxWidth().then(blockTap),
        ) {
            sheetBody()
        }
    } else {
        val sheetRim = Brush.verticalGradient(
            if (isDarkUi) {
                listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.12f))
            } else {
                listOf(Color.White.copy(alpha = 0.85f), cs.outlineVariant.copy(alpha = 0.30f), Color.White.copy(alpha = 0.45f))
            },
        )
        Box(
            modifier = modifier
                .fillMaxWidth()
                .then(blockTap)
                .then(if (fx.lite) Modifier else Modifier.shadow(18.dp, shape, clip = false))
                .clip(shape)
                .frostedAiBackdrop(alpha = 0.96f)
                .background(sheetBg)
                .border(0.85.dp, sheetRim, shape),
        ) {
            sheetBody()
        }
    }
}

// ============================================================================
// МЕНЮ ПО ДОЛГОМУ ЗАЖАТИЮ НА КУМО (В ТОЧЬ-ТОЧЬ КАК В EXPRESSIVE KEYBOARD)
// ============================================================================

@Composable
private fun KumoAnchoredMenuBox(
    anchor: Rect,
    gapDp: Dp = 14.dp,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val gap = with(density) { gapDp.roundToPx() }
    val margin = with(density) { 16.dp.roundToPx() }
    val topSafe = WindowInsets.statusBars.getTop(density) + margin
    val bottomSafe = WindowInsets.navigationBars.getBottom(density) + margin
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val availH = (constraints.maxHeight - topSafe - bottomSafe).coerceAtLeast(1)
        val placeable = measurables.first().measure(
            Constraints(maxWidth = (constraints.maxWidth - 2 * margin).coerceAtLeast(1), maxHeight = availH),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            val maxX = (constraints.maxWidth - placeable.width - margin).coerceAtLeast(margin)
            val maxY = (constraints.maxHeight - bottomSafe - placeable.height).coerceAtLeast(topSafe)
            val x = if (anchor == Rect.Zero) {
                ((constraints.maxWidth - placeable.width) / 2).coerceIn(margin, maxX)
            } else {
                (anchor.center.x - placeable.width / 2f).roundToInt().coerceIn(margin, maxX)
            }
            val y = if (anchor == Rect.Zero) {
                ((constraints.maxHeight - placeable.height) / 2).coerceIn(topSafe, maxY)
            } else {
                val fitsAbove = anchor.top - gap - placeable.height >= topSafe
                (if (fitsAbove) anchor.top - gap - placeable.height else anchor.bottom + gap).roundToInt()
                    .coerceIn(topSafe, maxY)
            }
            placeable.place(x, y)
        }
    }
}

private data class KumoExpressiveMenuEntry(
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

private fun kumoMenuGroupShape(index: Int, count: Int): RoundedCornerShape {
    val big = 22.dp
    val small = 8.dp
    val top = if (index == 0) big else small
    val bottom = if (index == count - 1) big else small
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

private fun kumoMenuItemShape(index: Int, count: Int): RoundedCornerShape {
    val big = 20.dp
    val small = 8.dp
    val top = if (index == 0) big else small
    val bottom = if (index == count - 1) big else small
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * Меню долгого нажатия на Кумо поверх рабочего стола (вне backdropSource), чтобы LiquidSurface
 * и ThemedSurface(blurPanel) получали живой снимок стола (LocalBackdrop) с настоящим преломлением
 * и размытием иконок/виджетов под собой — точно так же, как при удержании приложения.
 */
@Composable
internal fun KumoLongPressMenuOverlay(controller: AssistantController) {
    if (!controller.longPressMenuOpen) return
    val ctx = LocalContext.current
    val settings = LocalSettings.current
    val haptics = LocalHaptics.current
    val isRu = ctx.resources.configuration.locales[0].language.equals("ru", ignoreCase = true)
    val supportStatus by com.example.expressivelauncher.ai.ExpressiveSupportClient.status.collectAsState()
    val dismiss = { controller.longPressMenuOpen = false }
    BackHandler(onBack = dismiss)
    KumoLongPressMenuPopup(
        anchor = controller.longPressMenuAnchor,
        isRu = isRu,
        isAccentStyle = settings.aiCharacterStyle == com.example.expressivelauncher.data.AiCharacterStyle.DYNAMIC,
        status = supportStatus,
        workerUrl = settings.aiWorkerUrl,
        selectedProModel = settings.aiProModel,
        onDismiss = dismiss,
        onSelectProModel = { id, label ->
            if (supportStatus.isSupporter) {
                controller.setProModel(id)
                dismiss()
                LauncherToast.show(
                    ctx.uiString(R.string.kumo_model_selected, label),
                )
            } else {
                dismiss()
                val price = supportStatus.offer.priceRub
                LauncherToast.show(
                    ctx.uiString(R.string.kumo_pro_model_from_price, price),
                )
                controller.openSupportSettings()
            }
        },
        onToggleAccent = {
            haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
            controller.toggleCharacterStyle()
            dismiss()
        },
        onOpenSupport = {
            dismiss()
            controller.openSupportSettings()
        },
        onOpenKumoSettings = {
            dismiss()
            controller.openKumoSettings()
        },
        onHideKumo = {
            dismiss()
            controller.hideKumoButton()
            LauncherToast.show(
                ctx.uiString(R.string.kumo_hidden_restore_hint),
            )
        },
    )
}

@Composable
private fun KumoLongPressMenuPopup(
    anchor: Rect,
    isRu: Boolean,
    isAccentStyle: Boolean,
    status: com.example.expressivelauncher.ai.LauncherSupportStatus,
    workerUrl: String,
    selectedProModel: String,
    onDismiss: () -> Unit,
    onSelectProModel: (String, String) -> Unit,
    onToggleAccent: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenKumoSettings: () -> Unit,
    onHideKumo: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val spec = LocalThemeSpec.current
    val settings = LocalSettings.current
    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val glass = spec.glass
    val panelBlur = !fx.lite && spec.accentChrome && settings.blurEverywhere
    val dark = cs.surface.luminance() < 0.5f
    val glassBg = if (dark) com.example.expressivelauncher.ui.home.LiquidDarkMenuColor else Color(0xFFF6F7FB)
    val glassInk = if (dark) Color.White else Color(0xFF1C1C1E)
    val glassMuted = glassInk.copy(alpha = 0.68f)
    val glassDanger = if (dark) Color(0xFFFF8B83) else Color(0xFFB2221B)
    val ga = if (glass) com.example.expressivelauncher.ui.theme.glassAccentColors() else null
    val menuInk = if (glass) glassInk else cs.onSurface
    val menuMuted = if (glass) glassMuted else cs.onSurfaceVariant
    val menuAccent = ga?.tint ?: cs.primary
    val menuAccentBg = ga?.softBg ?: cs.primaryContainer.copy(alpha = 0.55f)
    var modelsExpanded by remember { mutableStateOf(false) }
    var quotaLoaded by remember { mutableStateOf(status.loaded) }
    var quotaLoadFailed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val result = com.example.expressivelauncher.ai.ExpressiveSupportClient.refreshStatus(ctx, workerUrl)
        quotaLoaded = result.isSuccess || status.loaded
        quotaLoadFailed = result.isFailure && !status.loaded
    }
    val proModels = com.example.expressivelauncher.ui.settings.supportModelOptions(isRu)
    val activeModel = proModels.firstOrNull { it.first == selectedProModel } ?: proModels.first()
    val groups = listOf(
        listOf(
            KumoExpressiveMenuEntry(
                title = if (isAccentStyle) {
                    stringResource(R.string.kumo_classic_blue)
                } else {
                    stringResource(R.string.kumo_use_accent)
                },
                icon = Icons.Rounded.Palette,
                onClick = onToggleAccent,
            ),
            KumoExpressiveMenuEntry(
                title = stringResource(R.string.kumo_settings_menu),
                icon = Icons.Rounded.AutoAwesome,
                onClick = onOpenKumoSettings,
            ),
        ),
        listOf(
            KumoExpressiveMenuEntry(
                title = stringResource(R.string.kumo_hide_from_screen),
                icon = Icons.Rounded.VisibilityOff,
                destructive = true,
                onClick = onHideKumo,
            ),
        ),
    )

    val popAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        popAnim.animateTo(1f, spring(dampingRatio = 0.76f, stiffness = 460f))
    }

    val totalGroups = groups.size + 1
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.24f * popAnim.value.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
            KumoAnchoredMenuBox(anchor = anchor) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 304.dp)
                        .width(304.dp)
                        .graphicsLayer {
                            val p = popAnim.value
                            alpha = p.coerceIn(0f, 1f)
                            val sc = 0.84f + 0.16f * p
                            scaleX = sc
                            scaleY = sc
                        }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (!status.isSupporter) {
                        KumoFreeLimitsHeroCard(
                            status = status,
                            quotaLoaded = quotaLoaded,
                            quotaLoadFailed = quotaLoadFailed,
                            onClick = onOpenSupport,
                        )
                        Spacer(Modifier.height(3.dp))
                    }

                    com.example.expressivelauncher.ui.settings.SupportEntryBanner(
                        onClick = onOpenSupport,
                        height = 58.dp,
                        cornerRadius = 22.dp,
                        compact = true,
                    )
                    Spacer(Modifier.height(1.dp))

                    val modelGroupShape = kumoMenuGroupShape(0, totalGroups)
                    val modelGroupContent: @Composable () -> Unit = {
                        Column(modifier = Modifier.padding(4.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (glass) Modifier.liquidPress(subtle = true) else Modifier)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { modelsExpanded = !modelsExpanded }
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                com.example.expressivelauncher.ui.settings.ProModelBrandIcon(
                                    modelId = activeModel.first,
                                    color = menuAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.kumo_pro_model_title),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = menuMuted,
                                    )
                                    Text(
                                        activeModel.second,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = menuInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    if (modelsExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = menuMuted,
                                )
                            }
                            if (modelsExpanded) {
                                proModels.forEachIndexed { idx, (id, title, _) ->
                                    val selected = selectedProModel == id || (id == "auto" && selectedProModel.isBlank())
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (glass) Modifier.liquidPress(subtle = true) else Modifier)
                                            .clip(kumoMenuItemShape(idx, proModels.size))
                                            .background(if (selected && status.isSupporter) menuAccentBg else Color.Transparent)
                                            .clickable { onSelectProModel(id, title) }
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        com.example.expressivelauncher.ui.settings.ProModelBrandIcon(
                                            modelId = id,
                                            color = if (selected && status.isSupporter) menuAccent else menuMuted,
                                            modifier = Modifier.size(19.dp),
                                        )
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected && status.isSupporter) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (status.isSupporter) menuInk else menuMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (!status.isSupporter) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = menuMuted.copy(alpha = 0.65f),
                                                modifier = Modifier.size(14.dp),
                                            )
                                        } else if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = menuAccent,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (glass) {
                        LiquidSurface(
                            depth = com.example.expressivelauncher.ui.components.GlassDepth.CONTEXT_MENU,
                            shape = modelGroupShape,
                            color = glassBg,
                            alpha = 0.66f,
                            frosted = true,
                            tintAlphaOverride = if (dark) 0.56f else 0.64f,
                            shadow = true,
                            contentColor = glassInk,
                            modifier = Modifier.fillMaxWidth().liquidPress(draggablePanel = true),
                        ) { modelGroupContent() }
                    } else {
                        com.example.expressivelauncher.ui.components.ThemedSurface(
                            shape = modelGroupShape,
                            color = cs.surfaceContainerLow,
                            contentColor = cs.onSurface,
                            shadowElevation = 3.dp,
                            blurPanel = panelBlur,
                            modifier = Modifier.fillMaxWidth(),
                        ) { modelGroupContent() }
                    }

                    groups.forEachIndexed { gi, entries ->
                        val groupShape = kumoMenuGroupShape(gi + 1, totalGroups)
                        val groupContent: @Composable () -> Unit = {
                            Column(modifier = Modifier.padding(4.dp)) {
                                entries.forEachIndexed { idx, entry ->
                                    if (glass && idx > 0) {
                                        Box(
                                            Modifier.fillMaxWidth()
                                                .padding(start = 46.dp, end = 12.dp)
                                                .height(0.5.dp)
                                                .background(glassInk.copy(alpha = 0.12f)),
                                        )
                                    }
                                    val tint = when {
                                        entry.destructive -> if (glass) glassDanger else cs.error
                                        else -> menuMuted
                                    }
                                    val textColor = when {
                                        entry.destructive -> if (glass) glassDanger else cs.error
                                        else -> menuInk
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (glass) Modifier.liquidPress(subtle = true) else Modifier)
                                            .clip(kumoMenuItemShape(idx, entries.size))
                                            .clickable(onClick = entry.onClick)
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(entry.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = textColor,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                        if (glass) {
                            LiquidSurface(
                                depth = com.example.expressivelauncher.ui.components.GlassDepth.CONTEXT_MENU,
                                shape = groupShape,
                                color = glassBg,
                                alpha = 0.66f,
                                frosted = true,
                                tintAlphaOverride = if (dark) 0.56f else 0.64f,
                                shadow = true,
                                contentColor = glassInk,
                                modifier = Modifier.fillMaxWidth().liquidPress(draggablePanel = true),
                            ) { groupContent() }
                        } else {
                            com.example.expressivelauncher.ui.components.ThemedSurface(
                                shape = groupShape,
                                color = cs.surfaceContainerLow,
                                contentColor = cs.onSurface,
                                shadowElevation = 3.dp,
                                blurPanel = panelBlur,
                                modifier = Modifier.fillMaxWidth(),
                            ) { groupContent() }
                        }
                    }
                }
            }
        }
}

@Composable
private fun KumoFreeLimitsHeroCard(
    status: com.example.expressivelauncher.ai.LauncherSupportStatus,
    quotaLoaded: Boolean,
    quotaLoadFailed: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val glass = LocalThemeSpec.current.glass
    val dark = cs.surface.luminance() < 0.5f
    val glassBg = if (dark) com.example.expressivelauncher.ui.home.LiquidDarkMenuColor else Color(0xFFF6F7FB)
    val glassInk = if (dark) Color.White else Color(0xFF1C1C1E)
    val ga = if (glass) com.example.expressivelauncher.ui.theme.glassAccentColors() else null
    val shape = RoundedCornerShape(22.dp)
    val cardContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = ga?.tint ?: cs.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.kumo_daily_limits),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (glass) glassInk else cs.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = CircleShape,
                    color = ga?.softBg ?: cs.secondaryContainer,
                    contentColor = ga?.tint ?: cs.onSecondaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.kumo_limits_free),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            if (quotaLoaded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    KumoFreeLimitMiniTile(
                        label = stringResource(R.string.kumo_limit_label),
                        bucket = status.launcherAi,
                        isSeconds = false,
                        iconKind = 1,
                        modifier = Modifier.weight(1f),
                    )
                    KumoFreeLimitMiniTile(
                        label = stringResource(R.string.kumo_limit_text),
                        bucket = status.kbText,
                        isSeconds = false,
                        iconKind = 0,
                        modifier = Modifier.weight(1f),
                    )
                    KumoFreeLimitMiniTile(
                        label = "Whisper",
                        bucket = status.whisperSec,
                        isSeconds = true,
                        iconKind = 2,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Text(
                    text = if (quotaLoadFailed) {
                        stringResource(R.string.kumo_limits_failed)
                    } else {
                        stringResource(R.string.kumo_limits_loading)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (glass) glassInk.copy(alpha = 0.68f) else cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                )
            }
        }
    }
    if (glass) {
        LiquidSurface(
            depth = com.example.expressivelauncher.ui.components.GlassDepth.CONTEXT_MENU,
            shape = shape,
            color = glassBg,
            alpha = 0.66f,
            frosted = true,
            tintAlphaOverride = if (dark) 0.56f else 0.64f,
            shadow = true,
            contentColor = glassInk,
            modifier = Modifier.fillMaxWidth().liquidPress(draggablePanel = true),
        ) { cardContent() }
    } else {
        val spec = LocalThemeSpec.current
        val panelBlur = !com.example.expressivelauncher.ui.LocalFx.current.lite && spec.accentChrome && LocalSettings.current.blurEverywhere
        com.example.expressivelauncher.ui.components.ThemedSurface(
            shape = shape,
            color = cs.surfaceContainerLow,
            contentColor = cs.onSurface,
            shadowElevation = 3.dp,
            blurPanel = panelBlur,
            modifier = Modifier.fillMaxWidth(),
        ) { cardContent() }
    }
}

@Composable
private fun KumoFreeLimitMiniTile(
    label: String,
    bucket: com.example.expressivelauncher.ai.SupportQuotaBucket,
    isSeconds: Boolean,
    iconKind: Int,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val glass = LocalThemeSpec.current.glass
    val dark = cs.surface.luminance() < 0.5f
    val glassInk = if (dark) Color.White else Color(0xFF1C1C1E)
    val ga = if (glass) com.example.expressivelauncher.ui.theme.glassAccentColors() else null
    val limit = bucket.limit.coerceAtLeast(1)
    val remaining = (bucket.limit - bucket.used).coerceAtLeast(0)
    val fraction = (remaining.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
    val animatedFrac by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 320f),
        label = "kumoFreeLimitFrac",
    )
    val accent = if (remaining == 0) cs.error else (ga?.tint ?: cs.primary)
    val valueText = if (isSeconds) {
        val totMin = (bucket.limit / 60).coerceAtLeast(1)
        val remMin = kotlin.math.ceil(remaining / 60.0).toInt().coerceAtMost(totMin)
        "$remMin/$totMin"
    } else {
        "$remaining/${bucket.limit}"
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (glass) glassInk.copy(alpha = if (dark) 0.08f else 0.05f) else cs.surfaceContainer)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (iconKind) {
                0 -> Icon(Icons.Rounded.AutoFixHigh, null, tint = accent, modifier = Modifier.size(15.dp))
                1 -> Icon(Icons.Rounded.AutoAwesome, null, tint = accent, modifier = Modifier.size(15.dp))
                else -> Icon(Icons.Rounded.GraphicEq, null, tint = accent, modifier = Modifier.size(15.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (glass) glassInk.copy(alpha = 0.68f) else cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = if (isSeconds) (stringResource(R.string.kumo_limit_minutes_short, valueText)) else valueText,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (remaining == 0) cs.error else if (glass) glassInk else cs.onSurface,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(if (glass) glassInk.copy(alpha = if (dark) 0.14f else 0.10f) else cs.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedFrac)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}
