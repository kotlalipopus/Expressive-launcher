@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.example.expressivelauncher.ui.settings

import android.content.Context
import android.content.Intent
import android.graphics.RuntimeShader
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expressivelauncher.LauncherViewModel
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.LauncherUiPacks
import com.example.expressivelauncher.data.stringResource
import com.example.expressivelauncher.data.pluralStringResource
import com.example.expressivelauncher.data.uiString
import java.text.NumberFormat
import java.util.Locale
import com.example.expressivelauncher.ai.ExpressiveSupportClient
import com.example.expressivelauncher.ai.SupportQuotaBucket
import com.example.expressivelauncher.data.AiButtonPlacement
import com.example.expressivelauncher.data.AiCharacterStyle
import com.example.expressivelauncher.data.IconShape
import com.example.expressivelauncher.ui.LocalHaptics
import com.example.expressivelauncher.ui.components.HapticGroup
import com.example.expressivelauncher.ui.components.HapticKind
import com.example.expressivelauncher.ui.components.LauncherToast
import com.example.expressivelauncher.ui.components.toComposeShape
import com.materialkolor.hct.Hct
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

// ============================================================================
// БАННЕР «ПОДДЕРЖАТЬ» (В ТОЧЬ-ТОЧЬ КАК В EXPRESSIVE KEYBOARD)
// ============================================================================

private const val SUPPORT_BANNER_NOISE_WAVE_AGSL = """
uniform float2 uSize;
uniform float uRadius;
uniform float4 uColStart;
uniform float4 uColEnd;
uniform float4 uGlowCol;
uniform float2 uTouch;
uniform float uWaveProgress;
uniform float uMaxRadius;
uniform float uInnerOffsetY;
uniform float uInnerBlur;
uniform float uDensity;

float hash21(float2 p) {
    p = fract(p * float2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float smoothGrain(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 sz = max(uSize, float2(1.0, 1.0));
    float2 uv = fragCoord / sz;

    float2 gFrom = float2(0.643, -0.133);
    float2 gTo = float2(-0.647, 4.984);
    float2 gVec = gTo - gFrom;
    float gLen2 = max(dot(gVec, gVec), 0.0001);
    float t = clamp(dot(uv - gFrom, gVec) / gLen2, 0.0, 1.0);
    float tSmooth = smoothstep(0.0, 0.34, t);
    float3 col = mix(uColStart.rgb, uColEnd.rgb, tSmooth);

    float2 noiseCoord = fragCoord;
    float waveCrest = 0.0;
    float waveSlope = 0.0;

    if (uWaveProgress > 0.001 && uWaveProgress < 0.999) {
        float2 delta = fragCoord - uTouch;
        float dist = length(delta);
        float2 dir = delta / max(dist, 0.001);
        float2 perp = float2(-dir.y, dir.x);

        float organic = (smoothGrain(fragCoord / max(36.0 * uDensity, 1.0)) - 0.5) * 9.0 * uDensity;
        float bandW = max(28.0 * uDensity, uMaxRadius * 0.17);
        float waveR = mix(-bandW * 0.35, uMaxRadius + bandW * 0.6, uWaveProgress);
        float x = (dist + organic - waveR) / bandW;

        float env = smoothstep(0.0, 0.12, uWaveProgress) * (1.0 - smoothstep(0.64, 1.0, uWaveProgress));

        waveCrest = exp(-x * x) * env;
        waveSlope = (-x * exp(-x * x)) * env;

        float microDrift = (smoothGrain(fragCoord / max(20.0 * uDensity, 1.0) + float2(uWaveProgress * 1.4, 0.0)) - 0.5) * 2.0;
        noiseCoord = fragCoord + dir * (waveSlope * 3.4 * uDensity) + perp * (microDrift * waveCrest * 2.2 * uDensity);
    }

    float grainScale = max(1.15, uDensity * 0.72);
    float gA = smoothGrain(noiseCoord / grainScale);
    float gB = smoothGrain(noiseCoord / (grainScale * 1.18) + float2(71.3, 19.7));

    float lightSpeck = smoothstep(0.62, 0.94, gA);
    float darkSpeck = smoothstep(0.64, 0.95, gB);

    float lightAmt = lightSpeck * (0.14 + waveCrest * 0.28 + max(0.0, waveSlope) * 0.12);
    float darkAmt = darkSpeck * (0.13 + max(0.0, -waveSlope) * 0.06);

    col = mix(col, uGlowCol.rgb, clamp(lightAmt + waveCrest * 0.07, 0.0, 0.42));
    col *= (1.0 - clamp(darkAmt, 0.0, 0.22));

    float2 halfSz = sz * 0.5;
    float2 pCenter = fragCoord - halfSz;
    float dShifted = sdRoundBox(pCenter - float2(0.0, uInnerOffsetY), halfSz, uRadius);
    float gaussInset = 1.0 / (1.0 + exp(-dShifted / max(uInnerBlur * 0.42, 1.0)));
    float topFade = smoothstep(sz.y * 0.48, 0.0, fragCoord.y);
    float sideSoft = smoothstep(0.0, sz.y * 0.24, fragCoord.x) * smoothstep(sz.x, sz.x - sz.y * 0.24, fragCoord.x);
    float topGlow = gaussInset * topFade * mix(0.65, 1.0, sideSoft) * 0.20;
    col = mix(col, uGlowCol.rgb, clamp(topGlow, 0.0, 0.22));

    return half4(col, 1.0);
}
"""

/** Изолированная обёртка AGSL для Android 13+: на Android < 13 класс RuntimeShader не загружается. */
@RequiresApi(33)
private object SupportAgslApi33 {
    fun createShader(src: String): Any? = runCatching { RuntimeShader(src) }.getOrNull()

    fun drawSupportBanner(
        scope: DrawScope,
        shaderAny: Any,
        width: Float,
        height: Float,
        radiusPx: Float,
        gradStart: Color,
        gradEnd: Color,
        glowColor: Color,
        touchX: Float,
        touchY: Float,
        waveProgress: Float,
        maxR: Float,
        innerOffsetY: Float,
        innerBlur: Float,
        density: Float,
    ): Boolean = runCatching {
        val rs = shaderAny as? RuntimeShader ?: return false
        rs.setFloatUniform("uSize", width, height)
        rs.setFloatUniform("uRadius", radiusPx)
        rs.setFloatUniform("uColStart", gradStart.red, gradStart.green, gradStart.blue, 1f)
        rs.setFloatUniform("uColEnd", gradEnd.red, gradEnd.green, gradEnd.blue, 1f)
        rs.setFloatUniform("uGlowCol", glowColor.red, glowColor.green, glowColor.blue, 1f)
        rs.setFloatUniform("uTouch", touchX, touchY)
        rs.setFloatUniform("uWaveProgress", waveProgress)
        rs.setFloatUniform("uMaxRadius", maxR)
        rs.setFloatUniform("uInnerOffsetY", innerOffsetY)
        rs.setFloatUniform("uInnerBlur", innerBlur)
        rs.setFloatUniform("uDensity", density)
        scope.drawRect(brush = ShaderBrush(rs))
        true
    }.getOrDefault(false)
}

/** Кэшированная текстура зерна (запасной вариант для Android < 13 и тонкий слой поверх сердечек). */
private object SupportBannerNoise {
    val brush: ShaderBrush by lazy {
        val size = 128
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val rng = java.util.Random(44444L)
        for (i in pixels.indices) {
            val r = rng.nextFloat()
            pixels[i] = when {
                r < 0.24f -> android.graphics.Color.argb(30, 255, 255, 255)
                r < 0.50f -> android.graphics.Color.argb(34, 18, 6, 22)
                else -> 0
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    }
}

private fun Color.isAchromaticSupport(): Boolean = Hct.fromInt(toArgb()).chroma < 6.0

private fun buildPlumpHeartPath(width: Float, height: Float): Path {
    val cx = width * 0.5f
    return Path().apply {
        moveTo(cx, height * 0.96f)
        cubicTo(width * 0.14f, height * 0.70f, 0f, height * 0.44f, 0f, height * 0.28f)
        cubicTo(0f, height * 0.10f, width * 0.14f, 0f, width * 0.29f, 0f)
        cubicTo(width * 0.39f, 0f, width * 0.46f, height * 0.06f, cx, height * 0.15f)
        cubicTo(width * 0.54f, height * 0.06f, width * 0.61f, 0f, width * 0.71f, 0f)
        cubicTo(width * 0.86f, 0f, width, height * 0.10f, width, height * 0.28f)
        cubicTo(width, height * 0.44f, width * 0.86f, height * 0.70f, cx, height * 0.96f)
        close()
    }
}

private fun DrawScope.drawDecorHeart(
    centerX: Float,
    centerY: Float,
    widthPx: Float,
    angleDeg: Float,
    fillColor: Color,
    highlightColor: Color,
    alpha: Float,
) {
    val heightPx = widthPx * 0.917f
    val path = buildPlumpHeartPath(widthPx, heightPx)
    rotate(degrees = angleDeg, pivot = Offset(centerX, centerY)) {
        translate(left = centerX - widthPx * 0.5f, top = centerY - heightPx * 0.5f) {
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    0.0f to fillColor.copy(alpha = alpha * 1.10f),
                    0.65f to fillColor.copy(alpha = alpha * 0.82f),
                    1.0f to fillColor.copy(alpha = alpha * 0.55f),
                    startY = 0f,
                    endY = heightPx,
                ),
            )
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    0.0f to highlightColor.copy(alpha = alpha * 0.22f),
                    0.32f to Color.Transparent,
                    startY = 0f,
                    endY = heightPx,
                ),
            )
        }
    }
}

/**
 * Кнопка-баннер «Поддержать» по макету Expressive Keyboard (в палитре Monet / Material 3 Expressive):
 * ровная геометрия, тонкий бархатный градиент, 5 пухлых сердечек справа,
 * мягкий верхний внутренний блик и интерактивная волна по шуму из точки касания.
 */
@Composable
internal fun SupportEntryBanner(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 64.dp,
    cornerRadius: Dp = 24.dp,
    compact: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }

    var touchOrigin by remember { mutableStateOf(Offset.Zero) }
    val waveProgress = remember { Animatable(0f) }
    var waveJob by remember { mutableStateOf<Job?>(null) }

    val lite = com.example.expressivelauncher.ui.LocalFx.current.lite
    val agslShader: Any? = remember(lite) {
        if (!lite && Build.VERSION.SDK_INT >= 33) SupportAgslApi33.createShader(SUPPORT_BANNER_NOISE_WAVE_AGSL)
        else null
    }

    val palette = remember(cs.primary) {
        if (cs.primary.isAchromaticSupport()) {
            arrayOf(
                Color(0xFF141414),
                Color(0xFF262626),
                Color(0xFFF5F5F5),
                Color(0xFF525252),
                Color(0xFFFFFFFF),
            )
        } else {
            val base = Hct.fromInt(cs.primary.toArgb())
            val h = base.hue
            val c = base.chroma.coerceIn(14.0, 52.0)
            val gradStart = Color(Hct.from(h, (c * 0.76).coerceAtLeast(10.0), 30.0).toInt())
            val gradEnd = Color(Hct.from(h, (c * 0.92).coerceAtMost(54.0), 39.0).toInt())
            val fgColor = Color(Hct.from(h, (c * 0.52).coerceAtMost(34.0), 91.0).toInt())
            val clusterColor = Color(Hct.from(h, (c * 0.72).coerceAtMost(44.0), 50.0).toInt())
            val glowColor = Color(Hct.from(h, (c * 0.34).coerceAtMost(22.0), 95.0).toInt())
            arrayOf(gradStart, gradEnd, fgColor, clusterColor, glowColor)
        }
    }
    val gradStart = palette[0]
    val gradEnd = palette[1]
    val fgColor = palette[2]
    val clusterColor = palette[3]
    val glowColor = palette[4]
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touchOrigin = down.position
                    waveJob?.cancel()
                    waveJob = scope.launch {
                        waveProgress.snapTo(0.01f)
                        waveProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 720, easing = CubicBezierEasing(0.20f, 0.88f, 0.34f, 1.0f)),
                        )
                        waveProgress.snapTo(0f)
                    }
                }
            }
            .drawBehind {
                val w = size.width
                val h = size.height
                val wp = waveProgress.value
                val tx = if (touchOrigin == Offset.Zero) w * 0.5f else touchOrigin.x
                val ty = if (touchOrigin == Offset.Zero) h * 0.5f else touchOrigin.y
                val maxR = hypot(maxOf(tx, w - tx).toDouble(), maxOf(ty, h - ty).toDouble())
                    .toFloat().coerceAtLeast(1f) * 1.12f

                val drawnAgsl = Build.VERSION.SDK_INT >= 33 && agslShader != null && SupportAgslApi33.drawSupportBanner(
                    scope = this,
                    shaderAny = agslShader,
                    width = w,
                    height = h,
                    radiusPx = cornerRadius.toPx().coerceAtMost(h * 0.5f),
                    gradStart = gradStart,
                    gradEnd = gradEnd,
                    glowColor = glowColor,
                    touchX = tx,
                    touchY = ty,
                    waveProgress = wp,
                    maxR = maxR,
                    innerOffsetY = 1.5.dp.toPx(),
                    innerBlur = 5.5.dp.toPx(),
                    density = density,
                )
                if (!drawnAgsl) {
                    drawRect(
                        brush = Brush.linearGradient(
                            0.0f to gradStart,
                            1.0f to gradEnd,
                            start = Offset(w * 0.64f, -h * 0.14f),
                            end = Offset(w * 0.05f, h * 1.45f),
                        ),
                    )
                    drawRect(brush = SupportBannerNoise.brush)
                    if (wp in 0.001f..0.999f) {
                        val r = (wp * maxR).coerceAtLeast(1f)
                        val env = sin(wp * PI).toFloat() * (1f - 0.3f * wp)
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.0f to Color.Transparent,
                                0.70f to glowColor.copy(alpha = 0.24f * env),
                                0.88f to glowColor.copy(alpha = 0.36f * env),
                                1.0f to Color.Transparent,
                                center = Offset(tx, ty),
                                radius = r,
                            ),
                            radius = r,
                            center = Offset(tx, ty),
                        )
                    }
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to glowColor.copy(alpha = 0.24f),
                            0.20f to glowColor.copy(alpha = 0.05f),
                            0.40f to Color.Transparent,
                            startY = 0f,
                            endY = h,
                        ),
                    )
                }

                drawDecorHeart(w - 0.263f * h, 0.782f * h, 0.613f * h, 11.6f, clusterColor, glowColor, 0.42f)
                drawDecorHeart(w - 0.753f * h, 0.823f * h, 0.374f * h, -37.1f, clusterColor, glowColor, 0.34f)
                drawDecorHeart(w - 0.117f * h, 0.378f * h, 0.262f * h, 22.8f, clusterColor, glowColor, 0.30f)
                drawDecorHeart(w - 0.662f * h, 0.455f * h, 0.171f * h, -22.2f, clusterColor, glowColor, 0.24f)
                drawDecorHeart(w - 0.418f * h, 0.369f * h, 0.153f * h, 19.4f, clusterColor, glowColor, 0.24f)
                drawRect(brush = SupportBannerNoise.brush, alpha = 0.45f)
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                    onClick()
                },
            )
            .padding(start = if (compact) 16.dp else 18.dp, end = 20.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(if (compact) 23.dp else 26.dp),
            )
            Text(
                text = stringResource(R.string.set_support),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (compact) 17.5.sp else 19.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.15).sp,
                ),
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatSupportCount(n: Int): String {
    val s = n.coerceAtLeast(0).toString()
    val sb = StringBuilder(s.length + s.length / 3)
    for (i in s.indices) {
        if (i > 0 && (s.length - i) % 3 == 0) sb.append(' ')
        sb.append(s[i])
    }
    return sb.toString()
}

private fun formatSupportDuration(context: Context, sec: Int): String {
    val s = sec.coerceAtLeast(0)
    val m = s / 60
    val r = s % 60
    return if (r == 0) (context.uiString(R.string.support_duration_minutes_short, m)) else "$m:${r.toString().padStart(2, '0')}"
}

@Composable
internal fun SupportPage(vm: LauncherViewModel) {
    val context = LocalContext.current
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val isRu = context.resources.configuration.locales[0].language.equals("ru", ignoreCase = true)
    val s by vm.settings.collectAsState()
    val status by ExpressiveSupportClient.status.collectAsState()

    var busy by remember { mutableStateOf(false) }
    var authPolling by remember { mutableStateOf(false) }
    var authPollJob by remember { mutableStateOf<Job?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    var restoreConfirm by remember { mutableStateOf(false) }
    var quotasOpen by remember { mutableStateOf(false) }
    var expandedPerk by remember { mutableStateOf<Int?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var legacyKeyOpen by remember { mutableStateOf(false) }
    var keyInput by remember { mutableStateOf(ExpressiveSupportClient.supporterKey(context)) }
    var workerDialog by remember { mutableStateOf(false) }
    var workerDraft by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        ExpressiveSupportClient.hydrateFromCache(context)
        ExpressiveSupportClient.refreshStatus(context, s.aiWorkerUrl)
    }
    DisposableEffect(Unit) {
        onDispose { authPollJob?.cancel() }
    }

    fun openUrl(url: String): Boolean =
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { statusMessage = (context.uiString(R.string.support_open_telegram_failed)) }.isSuccess

    fun refreshNow() {
        if (busy || authPolling) return
        haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
        busy = true
        refreshing = true
        statusMessage = null
        scope.launch {
            val r = ExpressiveSupportClient.refreshStatus(context, s.aiWorkerUrl)
            busy = false
            refreshing = false
            r.fold(
                onSuccess = {
                    haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                    statusMessage = context.uiString(R.string.support_status_synced)
                },
                onFailure = { statusMessage = context.uiString(R.string.support_connection_failed) },
            )
        }
    }

    fun startTelegramFlow() {
        if (busy || authPolling) return
        haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
        busy = true
        statusMessage = null
        scope.launch {
            val res = ExpressiveSupportClient.startTelegramAuth(context, s.aiWorkerUrl)
            busy = false
            res.fold(
                onSuccess = { sess ->
                    if (sess.deepLink.isNotBlank()) {
                        if (!openUrl(sess.deepLink)) return@fold
                        authPolling = true
                        statusMessage = context.uiString(R.string.support_waiting_bot, sess.botUsername)
                        authPollJob?.cancel()
                        authPollJob = scope.launch {
                            repeat(72) {
                                delay(2500L)
                                val poll = ExpressiveSupportClient.pollTelegramAuth(context, sess.token, s.aiWorkerUrl).getOrNull()
                                if (poll == "approved") {
                                    authPolling = false
                                    haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                                    statusMessage = context.uiString(R.string.support_telegram_connected)
                                    return@launch
                                } else if (poll == "denied" || poll == "expired") {
                                    authPolling = false
                                    statusMessage = context.uiString(R.string.support_signin_expired)
                                    return@launch
                                }
                            }
                            authPolling = false
                            statusMessage = context.uiString(R.string.support_confirmation_timeout)
                        }
                    } else {
                        if (!openUrl("https://t.me/Shahedeer")) return@fold
                        statusMessage = context.uiString(R.string.support_opened_author_contact)
                    }
                },
                onFailure = {
                    statusMessage = context.uiString(R.string.support_connection_failed)
                },
            )
        }
    }

    val proModelOptions = supportModelOptions(isRu)
    val activeModelId = s.aiProModel.ifBlank { "auto" }

    val activeModelName = proModelOptions.firstOrNull { it.first == activeModelId }?.second ?: proModelOptions.first().second
    val supporter = status.isSupporter
    val offer = status.offer
    val offerLocale = LauncherUiPacks.activeTag?.let(Locale::forLanguageTag)
        ?: context.resources.configuration.locales[0]
    val offerCredits = when (offerLocale.language) {
        "ru" -> formatSupportCount(offer.packCredits).replace(' ', '\u202F')
        "en" -> formatSupportCount(offer.packCredits).replace(' ', ',')
        else -> NumberFormat.getIntegerInstance(offerLocale).format(offer.packCredits.coerceAtLeast(0))
    }
    val isPending = busy || authPolling
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(88.dp)
                .background(cs.primaryContainer, IconShape.COOKIE_12.toComposeShape()),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Favorite, null, Modifier.size(44.dp), tint = cs.onPrimaryContainer)
        }
        Text(
            text = if (supporter) {
                stringResource(R.string.support_thanks)
            } else "Expressive Launcher",
            modifier = Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = cs.onSurface
        )
        Text(
            text = if (supporter) {
                stringResource(R.string.support_shared_balance)
            } else {
                stringResource(R.string.support_development_intro)
            },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { startTelegramFlow() },
                enabled = !isPending,
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (isPending && !refreshing) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                } else {
                    SupportTelegramPlaneIcon(LocalContentColor.current, Modifier.size(20.dp, 16.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = when {
                        authPolling -> stringResource(R.string.support_waiting_confirmation)
                        busy && !refreshing -> stringResource(R.string.support_opening_telegram)
                        supporter -> stringResource(R.string.support_top_up)
                        else -> stringResource(R.string.support_from_price, offer.priceRub)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                )
            }
            if (supporter) {
                FilledTonalIconButton(onClick = { refreshNow() }, enabled = !isPending, modifier = Modifier.size(56.dp)) {
                    if (refreshing) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.support_refresh_balance))
                    }
                }
            }
        }
        Text(
            text = if (supporter) {
                stringResource(R.string.support_offer_includes, offer.priceRub, pluralStringResource(R.plurals.support_offer_request_count, offer.packCredits, offerCredits), pluralStringResource(R.plurals.support_offer_minute_count, offer.whisperMinutes, offer.whisperMinutes))
            } else {
                stringResource(R.string.support_one_time_payment)
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            color = cs.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        statusMessage?.let { msg ->
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp)
                    .background(cs.surfaceContainerHigh, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(msg, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                if (authPolling) {
                    TextButton(onClick = {
                        haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
                        authPollJob?.cancel()
                        authPolling = false
                        statusMessage = null
                    }) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }

    val balanceTitle = if (supporter) {
        stringResource(R.string.support_balance_title)
    } else {
        stringResource(R.string.support_for_price, offer.priceRub)
    }
    SettingsSection(balanceTitle) {
        SupportPerkRow(
            icon = Icons.Rounded.AutoAwesome,
            title = if (supporter) {
                stringResource(R.string.support_pro_requests)
            } else {
                pluralStringResource(R.plurals.support_pro_requests_count, offer.packCredits, offerCredits)
            },
            subtitle = if (supporter) activeModelName else proModelOptions
                .filter { it.first != "auto" }
                .joinToString(", ") { it.second },
            amount = if (supporter) {
                if (LauncherUiPacks.activeTag != null) {
                    NumberFormat.getIntegerInstance(offerLocale).format(status.packCredits.coerceAtLeast(0))
                } else formatSupportCount(status.packCredits).replace(' ', '\u202F')
            } else null,
            expanded = expandedPerk == 0,
            onToggle = {
                expandedPerk = if (expandedPerk == 0) null else 0
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.support_choose_kumo_model_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )

            }
        }

        SupportPerkRow(
            icon = Icons.Rounded.Mic,
            title = if (supporter) {
                stringResource(R.string.support_whisper_dictation)
            } else {
                pluralStringResource(R.plurals.support_whisper_minutes_count, offer.whisperMinutes, offer.whisperMinutes)
            },
            subtitle = if (supporter) (stringResource(R.string.support_no_expiry)) else "Whisper",
            amount = if (supporter) {
                formatSupportDuration(context, status.whisperSeconds)
            } else null,
            expanded = expandedPerk == 1,
            onToggle = {
                expandedPerk = if (expandedPerk == 1) null else 1
            },
        ) {
            Text(
                text = stringResource(R.string.support_whisper_shared_balance_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
            )
        }
    }

    val perksTitle = if (supporter) {
        stringResource(R.string.support_your_perks)
    } else {
        stringResource(R.string.support_after_first_contribution)
    }
    SettingsSection(perksTitle) {
        SupportPerkRow(
            icon = Icons.Rounded.CloudUpload,
            title = stringResource(R.string.support_cloud_backup),
            expanded = expandedPerk == 2,
            onToggle = {
                expandedPerk = if (expandedPerk == 2) null else 2
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = when {
                        !status.isSupporter ->
                            stringResource(R.string.support_cloud_backup_hint)
                        status.backupUpdatedAt.isNotBlank() ->
                            stringResource(R.string.support_last_cloud_backup, status.backupUpdatedAt)
                        else ->
                            stringResource(R.string.support_cloud_backup_empty)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
                if (supporter) Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (backupBusy) return@FilledTonalButton
                            haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                            backupBusy = true
                            scope.launch {
                                val json = vm.exportLayout()
                                val r = ExpressiveSupportClient.uploadBackup(context, json, s.aiWorkerUrl)
                                backupBusy = false
                                r.fold(
                                    onSuccess = {
                                        LauncherToast.show(context.uiString(R.string.support_cloud_backup_saved))
                                    },
                                    onFailure = {
                                        LauncherToast.show(it.message ?: context.uiString(R.string.support_cloud_backup_upload_failed))
                                    },
                                )
                            }
                        },
                        enabled = !backupBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.support_save))
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
                            restoreConfirm = true
                        },
                        enabled = !backupBusy && status.backupUpdatedAt.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.support_restore))
                    }
                }
            }
        }

        SupportPerkRow(
            icon = Icons.Rounded.Forum,
            title = stringResource(R.string.support_beta_chat),
            expanded = expandedPerk == 3,
            onToggle = {
                expandedPerk = if (expandedPerk == 3) null else 3
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.support_beta_chat_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
                val botUser = status.botUsername.ifBlank { "ExpressiveSupportBot" }
                FilledTonalButton(
                    onClick = {
                        haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                        openUrl("https://t.me/$botUser")
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    SupportTelegramPlaneIcon(
                        color = cs.onSecondaryContainer,
                        modifier = Modifier.width(16.dp).height(13.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.support_open_bot, botUser))
                }
            }
        }
    }

    SettingsSection(stringResource(R.string.support_kumo_mascot)) {
        val kumoShown = s.aiAssistantEnabled && s.aiButtonPlacement != AiButtonPlacement.HIDDEN
        ToggleItem(
            icon = Icons.Rounded.Visibility,
            title = stringResource(R.string.support_show_kumo),
            subtitle = stringResource(R.string.support_show_kumo_hint),
            checked = kumoShown,
        ) { enabled ->
            haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
            vm.updateSettings {
                if (enabled) {
                    it.copy(
                        aiAssistantEnabled = true,
                        aiButtonPlacement = if (it.aiButtonPlacement == AiButtonPlacement.HIDDEN) AiButtonPlacement.SEARCH_BAR else it.aiButtonPlacement,
                    )
                } else {
                    it.copy(aiButtonPlacement = AiButtonPlacement.HIDDEN)
                }
            }
        }

        ToggleItem(
            icon = Icons.Rounded.Palette,
            title = stringResource(R.string.support_kumo_theme_accent),
            subtitle = stringResource(R.string.support_kumo_theme_accent_hint),
            checked = s.aiCharacterStyle == AiCharacterStyle.DYNAMIC,
        ) { accent ->
            haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
            vm.updateSettings {
                it.copy(aiCharacterStyle = if (accent) AiCharacterStyle.DYNAMIC else AiCharacterStyle.CLASSIC_BLUE)
            }
        }
    }

    SettingsSection(stringResource(R.string.support_more)) {
        if (status.packCredits <= 0) {
            SupportPerkRow(
                icon = Icons.Rounded.Tune,
                title = stringResource(R.string.support_free_daily_limits),
                expanded = quotasOpen,
                onToggle = {
                    haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
                    quotasOpen = !quotasOpen
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SupportQuotaRow(stringResource(R.string.support_quota_launcher), status.launcherAi)
                    SupportQuotaRow(stringResource(R.string.support_quota_text), status.kbText)
                    SupportQuotaRow(stringResource(R.string.support_quota_keyboard), status.kbAssistant)
                    SupportQuotaRow(stringResource(R.string.support_quota_whisper), status.whisperSec, isSeconds = true)
                }
            }
        }
        if (!supporter) {
            ActionItem(
                icon = Icons.Rounded.Refresh,
                title = stringResource(R.string.support_refresh_status),
                subtitle = null,
                onClick = { refreshNow() }
            ) {
                if (refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }

        ActionItem(
            icon = Icons.Rounded.VpnKey,
            title = stringResource(R.string.support_legacy_key),
            subtitle = if (status.keyCode.isNotBlank()) status.keyCode else stringResource(R.string.support_legacy_key_hint),
            onClick = {
                haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
                legacyKeyOpen = !legacyKeyOpen
            },
        )

        AnimatedVisibility(visible = legacyKeyOpen) {
            GroupItem {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it.uppercase() },
                        label = { Text(stringResource(R.string.support_key_input)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            if (isPending) return@Button
                            haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                            busy = true
                            scope.launch {
                                val r = ExpressiveSupportClient.activateSupporter(context, keyInput, s.aiWorkerUrl)
                                busy = false
                                r.fold(
                                    onSuccess = {
                                        keyInput = it.keyCode
                                        LauncherToast.show(context.uiString(R.string.support_key_activated))
                                    },
                                    onFailure = {
                                        LauncherToast.show(it.message ?: context.uiString(R.string.support_error))
                                    },
                                )
                            }
                        },
                        enabled = !isPending && keyInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.support_activate_key))
                    }
                }
            }
        }

        ActionItem(
            icon = Icons.Rounded.Cloud,
            title = stringResource(R.string.support_cloud_url),
            subtitle = ExpressiveSupportClient.resolveBaseUrl(s.aiWorkerUrl),
            onClick = {
                haptics.play(HapticKind.TICK, HapticGroup.TOUCH)
                workerDraft = s.aiWorkerUrl.ifBlank { ExpressiveSupportClient.DEFAULT_CLOUD_URL }
                workerDialog = true
            },
        )
    }

    if (workerDialog) {
        AlertDialog(
            onDismissRequest = { workerDialog = false },
            icon = { Icon(Icons.Rounded.Cloud, null) },
            title = { Text(stringResource(R.string.support_cloud_url)) },
            text = {
                OutlinedTextField(
                    value = workerDraft,
                    onValueChange = { workerDraft = it },
                    placeholder = { Text(ExpressiveSupportClient.DEFAULT_CLOUD_URL) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = workerDraft.trim()
                    vm.updateSettings { it.copy(aiWorkerUrl = if (trimmed == ExpressiveSupportClient.DEFAULT_CLOUD_URL) "" else trimmed) }
                    workerDialog = false
                }) { Text(stringResource(R.string.support_save)) }
            },
            dismissButton = {
                TextButton(onClick = { workerDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (restoreConfirm) {
        AlertDialog(
            onDismissRequest = { restoreConfirm = false },
            icon = { Icon(Icons.Rounded.CloudDownload, null) },
            title = { Text(stringResource(R.string.support_restore_confirm)) },
            text = {
                Text(
                    stringResource(R.string.support_restore_confirm_hint, status.backupUpdatedAt),
                )
            },
            confirmButton = {
                Button(onClick = {
                    restoreConfirm = false
                    haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                    backupBusy = true
                    scope.launch {
                        val r = ExpressiveSupportClient.downloadBackup(context, s.aiWorkerUrl)
                        backupBusy = false
                        r.fold(
                            onSuccess = { json ->
                                val ok = vm.importLayout(json)
                                LauncherToast.show(
                                    if (ok) (context.uiString(R.string.support_cloud_backup_restored))
                                    else (context.uiString(R.string.support_cloud_backup_apply_failed)),
                                )
                            },
                            onFailure = {
                                LauncherToast.show(it.message ?: context.uiString(R.string.support_cloud_backup_download_failed))
                            },
                        )
                    }
                }) { Text(stringResource(R.string.support_restore)) }
            },
            dismissButton = {
                TextButton(onClick = { restoreConfirm = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun SupportPerkRow(
    icon: ImageVector,
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    subtitle: String? = null,
    amount: String? = null,
    expandedContent: @Composable () -> Unit
) {
    val rotation by animateFloatAsState(
        if (expanded) 180f else 0f, tween(180, easing = CubicBezierEasing(.22f, 1f, .36f, 1f)),
        label = "supportChevron"
    )
    ActionItem(icon, title, subtitle, onClick = onToggle) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (amount != null) {
                Text(
                    amount,
                    modifier = Modifier.padding(end = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                Icons.Rounded.KeyboardArrowDown, null,
                Modifier.graphicsLayer { rotationZ = rotation },
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (expanded) {
        GroupItem {
            Box(Modifier.fillMaxWidth().padding(16.dp)) { expandedContent() }
        }
    }
}

/** Официальные векторные логотипы провайдеров моделей (@lobehub/icons-static-svg): DeepSeek, Qwen, Google Gemini, OpenAI, Claude. */
@Composable
internal fun ProModelBrandIcon(
    modelId: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val resId = when {
        modelId.contains("deepseek", ignoreCase = true) -> R.drawable.ic_brand_deepseek
        modelId.contains("qwen", ignoreCase = true) -> R.drawable.ic_brand_qwen
        modelId.contains("gemma", ignoreCase = true) || modelId.contains("gemini", ignoreCase = true) -> R.drawable.ic_brand_gemini
        modelId.contains("gpt", ignoreCase = true) || modelId.contains("openai", ignoreCase = true) -> R.drawable.ic_brand_openai
        modelId.contains("claude", ignoreCase = true) || modelId.contains("anthropic", ignoreCase = true) -> R.drawable.ic_brand_claude
        else -> null
    }
    if (resId != null) {
        Icon(
            painter = painterResource(resId),
            contentDescription = null,
            tint = color,
            modifier = modifier,
        )
    } else {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = color,
            modifier = modifier,
        )
    }
}

@Composable
private fun SupportTelegramPlaneIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 105f
        val sy = size.height / 88f
        val path = Path().apply {
            moveTo(96.5f * sx, 1.0f * sy)
            lineTo(3.5f * sx, 36.9f * sy)
            cubicTo(-0.2f * sx, 38.6f * sy, -1.6f * sx, 41.9f * sy, 2.5f * sx, 43.7f * sy)
            lineTo(26.4f * sx, 51.3f * sy)
            lineTo(84.1f * sx, 15.6f * sy)
            cubicTo(87.3f * sx, 13.4f * sy, 90.5f * sx, 14.0f * sy, 87.7f * sx, 16.5f * sy)
            lineTo(38.2f * sx, 61.4f * sy)
            lineTo(36.6f * sx, 80.4f * sy)
            cubicTo(38.0f * sx, 83.3f * sy, 40.7f * sx, 83.3f * sy, 42.4f * sx, 81.9f * sy)
            lineTo(56.1f * sx, 68.9f * sy)
            lineTo(79.6f * sx, 86.5f * sy)
            cubicTo(85.0f * sx, 89.7f * sy, 88.0f * sx, 87.6f * sy, 89.2f * sx, 81.7f * sy)
            lineTo(104.6f * sx, 8.7f * sy)
            cubicTo(106.2f * sx, 1.4f * sy, 103.4f * sx, -1.8f * sy, 96.5f * sx, 1.0f * sy)
            close()
        }
        drawPath(path = path, color = color)
    }
}

@Composable
internal fun SupportQuotaRow(
    label: String,
    bucket: SupportQuotaBucket,
    isSeconds: Boolean = false,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val limit = bucket.limit.coerceAtLeast(1)
    val rem = (limit - bucket.used).coerceIn(0, limit)
    val remainingFrac = (rem.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
    val valueText = if (isSeconds) {
        "${formatSupportDuration(context, rem)} / ${formatSupportDuration(context, limit)}"
    } else {
        "$rem / $limit"
    }
    val barColor = if (rem == 0) cs.onSurfaceVariant.copy(alpha = 0.45f) else cs.primary

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                valueText,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = cs.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(cs.surfaceContainerHighest),
        ) {
            if (remainingFrac > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(remainingFrac)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(barColor),
                )
            }
        }
    }
}

@Composable
internal fun supportModelOptions(isRu: Boolean): List<Triple<String, String, String>> {
    val status by ExpressiveSupportClient.status.collectAsState()
    return if (status.proModels.isNotEmpty()) {
        status.proModels.map { m ->
            Triple(
                m.id,
                if (isRu) m.name else m.nameEn.ifBlank { m.name },
                if (isRu) m.subtitleRu else m.subtitleEn.ifBlank { m.subtitleRu },
            )
        }
    } else {
        listOf(
            Triple("auto", stringResource(R.string.support_model_auto), "GPT-6 Luna → Qwen 4 35B → DeepSeek V4.1 Flash"),
            Triple("openai/gpt-6-luna", "GPT-6 Luna", stringResource(R.string.support_model_luna_hint)),
            Triple("qwen/qwen4-35b-a3b", "Qwen 4 35B", stringResource(R.string.support_model_qwen_hint)),
            Triple("anthropic/claude-haiku-5.5", "Claude Haiku 5.5", stringResource(R.string.support_model_haiku_hint)),
            Triple("deepseek/deepseek-v4.1-flash-1214", "DeepSeek V4.1 Flash", stringResource(R.string.support_model_deepseek_hint)),
            Triple("openai/gpt-oss-120b", "GPT-OSS 120B", stringResource(R.string.support_model_oss_hint)),
        )
    }
}

@Composable
internal fun SupportModelMenu(vm: LauncherViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val settings by vm.settings.collectAsState()
    val isRu = context.resources.configuration.locales[0].language.equals("ru", ignoreCase = true)
    val status by ExpressiveSupportClient.status.collectAsState()
    val activeId = settings.aiProModel.ifBlank { "auto" }
    val options = supportModelOptions(isRu)
    val activeTitle = (options.firstOrNull { it.first == activeId } ?: options.first()).second
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilledTonalButton(
            onClick = {
                expanded = true
                scope.launch { ExpressiveSupportClient.refreshStatus(context, settings.aiWorkerUrl) }
            },
            modifier = Modifier.widthIn(max = 148.dp),
            contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
            Text(activeTitle, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.support_models), Modifier.size(18.dp))
        }
        val glass = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current.glass
        val dark = com.example.expressivelauncher.ui.theme.isDarkFor(settings)
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = if (glass) RoundedCornerShape(22.dp) else RoundedCornerShape(16.dp),
            containerColor = if (glass) (if (dark) com.example.expressivelauncher.ui.home.LiquidDarkMenuColor else Color(0xFFF6F7FB)).copy(alpha = 0.94f) else cs.surfaceContainer,
            border = if (glass) androidx.compose.foundation.BorderStroke(0.75.dp, if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)) else null,
            tonalElevation = if (glass) 0.dp else 3.dp,
        ) {
            options.forEach { (id, title, _) ->
                val selected = id == activeId
                DropdownMenuItem(
                    text = {
                        Text(
                            title,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) cs.primary else if (status.isSupporter) cs.onSurface else cs.onSurfaceVariant,
                        )
                    },
                    enabled = status.isSupporter || selected,
                    leadingIcon = {
                        ProModelBrandIcon(
                            modelId = id,
                            color = if (selected) cs.primary else cs.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    },
                    trailingIcon = {
                        when {
                            selected -> Icon(Icons.Rounded.Check, null, tint = cs.primary)
                            !status.isSupporter -> Icon(Icons.Rounded.Lock, null)
                        }
                    },
                    onClick = {
                        expanded = false
                        if (status.isSupporter && id != activeId) {
                            vm.updateSettings { it.copy(aiProModel = id) }
                        }
                    },
                )
            }
        }
    }
}
