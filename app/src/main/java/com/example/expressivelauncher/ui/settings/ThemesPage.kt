@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.example.expressivelauncher.ui.settings

import com.example.expressivelauncher.ui.LocalSettings
import com.example.expressivelauncher.data.effectiveDockIconScale
import com.example.expressivelauncher.data.effectiveHomeIconScale

import android.os.Build
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.example.expressivelauncher.ui.components.previewGlassDock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import com.example.expressivelauncher.ui.components.GlassSegments
import com.example.expressivelauncher.ui.components.segmentTextStyle
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.expressivelauncher.ui.components.glassDockShape
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expressivelauncher.LauncherViewModel
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.ColorSource
import com.example.expressivelauncher.data.GlassIconStyle
import com.example.expressivelauncher.data.withIconShape
import com.example.expressivelauncher.data.IconHighlight
import com.example.expressivelauncher.data.GLASS_ICON_PACK
import com.example.expressivelauncher.data.LauncherStyle
import com.example.expressivelauncher.data.Settings
import com.example.expressivelauncher.data.ThemeMode
import com.example.expressivelauncher.ui.components.toComposeShape
import com.example.expressivelauncher.ui.theme.LauncherThemes
import com.example.expressivelauncher.ui.theme.SeedColors
import com.example.expressivelauncher.ui.theme.ThemeOption
import com.example.expressivelauncher.ui.theme.ThemeSpec
import com.example.expressivelauncher.ui.theme.accentColors
import com.example.expressivelauncher.ui.theme.rememberThemeSwitch
import kotlin.math.roundToInt

/** Динамические цвета из обоев есть только на Android 12+. */
val dynamicColorSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Страница «Темы»: выбор темы, её собственные настройки и светлый/тёмный режим. */
@Composable
fun ThemesPage(vm: LauncherViewModel) {
    val s by vm.settings.collectAsState()
    ThemeCarousel(LauncherThemes.of(s.style)) { spec ->
        vm.updateSettings {
            it.copy(
                style = spec.style,
                font = if (it.fontCustomized) it.font else com.example.expressivelauncher.data.defaultFontFor(spec.style),
            )
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsSection(if (LauncherThemes.of(s.style).glass) null else stringResource(R.string.appearance_mode)) { ThemeModeItem(vm) }
        ThemeOptionsSection(vm, LauncherThemes.of(s.style))
    }
}

/**
 * Мини-рабочий стол в стиле темы [spec]: реальные обои пользователя (или спокойный студийный фон),
 * часы, ряд значков и док — без пёстрых «нейрослопных» кругов, радужных градиентов и фальшивых полосок.
 */
@Composable
fun MiniDesktop(spec: ThemeSpec, s: Settings, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val wall = if (s.customWallpaper) com.example.expressivelauncher.ui.components.CustomWallpaper.image
        else if (spec.glass) com.example.expressivelauncher.ui.components.WallpaperBlur.clear?.image else null
    val card = remember { androidx.compose.runtime.mutableStateOf(IntSize.Zero) }
    val outer = when {
        spec.uniformCorner != null -> RoundedCornerShape(spec.uniformCorner)
        spec.glass -> RoundedCornerShape(24.dp)
        else -> RoundedCornerShape(20.dp)
    }
    val fallbackBg = when {
        spec.glass -> Brush.verticalGradient(listOf(Color(0xFF132038), Color(0xFF1E3554), Color(0xFF0E1624)))
        spec.lite -> Brush.verticalGradient(listOf(Color(0xFF1F242C), Color(0xFF2B313B)))
        else -> Brush.verticalGradient(listOf(cs.surfaceContainerHighest, cs.surfaceContainerHigh))
    }
    val darkBackdrop = wall != null || spec.glass || spec.lite || cs.surface.luminance() < 0.5f
    Box(
        modifier
            .clip(outer)
            .onSizeChanged { card.value = it }
            .background(fallbackBg)
            .border(0.75.dp, cs.outlineVariant.copy(alpha = 0.35f), outer),
    ) {
        if (wall != null) {
            androidx.compose.foundation.Image(
                wall,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.30f),
                        0.5f to Color.Black.copy(alpha = 0.10f),
                        1f to Color.Black.copy(alpha = 0.38f),
                    ),
                ),
            )
        }
        MiniClock(spec, darkBackdrop, Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 10.dp))
        val columns = s.columns.coerceIn(4, 5)
        val glyphs = listOf(Icons.Rounded.Call, Icons.Rounded.Email, Icons.Rounded.PhotoCamera, Icons.Rounded.MusicNote, Icons.Rounded.Map)
        val iconSize = (26f * s.effectiveHomeIconScale).coerceIn(22f, if (spec.accentChrome) 26f else 30f).dp
        val dockIconSize = (26f * s.effectiveDockIconScale).coerceIn(22f, if (spec.accentChrome) 26f else 30f).dp
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (i in 0 until columns) {
                    MiniIcon(spec, s, i, glyphs[i % glyphs.size], iconSize)
                }
            }
            if (s.showDock) MiniDock(spec, s, columns.coerceAtMost(4), dockIconSize, glyphs, wall, card.value)
        }
    }
}

@Composable
private fun MiniClock(spec: ThemeSpec, onDark: Boolean, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val ink = if (onDark) Color.White else cs.onSurface
    val shadow = if (onDark) androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.4f), androidx.compose.ui.geometry.Offset(0f, 1f), 4f) else null
    when {
        spec.glass -> Text("12:30", modifier, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light, style = MaterialTheme.typography.headlineMedium.copy(shadow = shadow))
        spec.boldHeadlines -> Text(
            "12:30",
            modifier = modifier,
            color = ink,
            style = MaterialTheme.typography.headlineSmallEmphasized.copy(shadow = shadow),
        )
        else -> Text("12:30", modifier, color = ink, fontSize = 24.sp, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.headlineSmall.copy(shadow = shadow))
    }
}

/** Значок превью: стеклянная плашка, единая форма Expressive или стоковый круг — честно повторяет реальный стол. */
@Composable
private fun MiniIcon(spec: ThemeSpec, s: Settings, index: Int, glyph: ImageVector, size: Dp) {
    val cs = MaterialTheme.colorScheme
    val ac = accentColors()
    val shape: Shape
    val bg: Color
    val fg: Color
    when {
        spec.glass -> { shape = s.glassIconShape.toComposeShape(); bg = Color.White.copy(alpha = 0.22f); fg = Color.White }
        // Lite: как значки стокового Pixel — белые круги с цветным рисунком
        spec.lite -> {
            shape = CircleShape; bg = Color.White
            fg = listOf(Color(0xFF4285F4), Color(0xFFEA4335), Color(0xFF34A853), Color(0xFFFBBC05))[index % 4]
        }
        else -> {
            // M3 Expressive: единая форма значков из настроек и спокойная тональная палитра без карнавала
            shape = s.iconShape.toComposeShape()
            bg = if (spec.accentChrome) ac.field else cs.secondaryContainer
            fg = if (spec.accentChrome) ac.onField else cs.onSecondaryContainer
        }
    }
    Box(
        Modifier.size(size).clip(shape).background(bg)
            .then(if (spec.glass) Modifier.border(1.dp, Color.White.copy(alpha = 0.45f * LocalSettings.current.glassHighlightStrength), shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(glyph, null, tint = fg, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
private fun MiniDock(
    spec: ThemeSpec, s: Settings, count: Int, iconSize: Dp, glyphs: List<ImageVector>,
    wallpaper: androidx.compose.ui.graphics.ImageBitmap?, card: IntSize,
) {
    val cs = MaterialTheme.colorScheme
    val ac = accentColors()
    if (spec.accentChrome) {
        // Реальный док M3 Expressive: акцентная тёмная панель со светлой строкой поиска и рядом значков внутри
        val dockShape = RoundedCornerShape(14.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(dockShape)
                .background(ac.panel)
                .padding(horizontal = 7.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(11.dp)
                    .clip(CircleShape)
                    .background(ac.field)
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = ac.onField, modifier = Modifier.size(8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (i in 0 until count) MiniIcon(spec, s, i + 3, glyphs[(i + 3) % glyphs.size], iconSize * 0.75f)
            }
        }
        return
    }
    val shape = when {
        spec.glass && s.glassDockAuto -> s.glassDockShape()
        spec.uniformCorner != null -> RoundedCornerShape(spec.uniformCorner)
        else -> RoundedCornerShape(50)
    }
    val dock = Modifier.fillMaxWidth().clip(shape)
    val background = when {
        spec.glass -> dock.previewGlassDock(s, shape, wallpaper, card, 8.dp)
        spec.lite -> dock
        else -> dock.background(cs.surfaceContainerHigh)
    }
    Row(
        background
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        for (i in 0 until count) MiniIcon(spec, s, i + 3, glyphs[(i + 3) % glyphs.size], if (spec.glass) iconSize else iconSize * 0.85f)
    }
}

/** Светлый / тёмный / как в системе. Меняется с кросс-фейдом. */
@Composable
fun ThemeModeItem(vm: LauncherViewModel) {
    val s by vm.settings.collectAsState()
    val switch = rememberThemeSwitch()
    SegmentChoice(
        Icons.Rounded.Contrast, stringResource(R.string.appearance_mode), null,
        listOf(
            ThemeMode.SYSTEM to stringResource(R.string.theme_system),
            ThemeMode.LIGHT to stringResource(R.string.theme_light),
            ThemeMode.DARK to stringResource(R.string.theme_dark),
        ),
        s.themeMode,
    ) { v -> switch { vm.updateSettings { it.copy(themeMode = v) } } }
}

/** «Динамические цвета из обоев» и свой акцент, если они выключены или недоступны (Android ниже 12). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DynamicColorItems(vm: LauncherViewModel) {
    val s by vm.settings.collectAsState()
    val switch = rememberThemeSwitch()
    if (dynamicColorSupported) {
        ToggleItem(
            Icons.Rounded.Wallpaper, stringResource(R.string.dynamic_colors), stringResource(R.string.dynamic_colors_hint),
            s.colorSource == ColorSource.WALLPAPER,
        ) { on -> switch { vm.updateSettings { it.copy(colorSource = if (on) ColorSource.WALLPAPER else ColorSource.CUSTOM) } } }
    }
    if (s.colorSource == ColorSource.CUSTOM || !dynamicColorSupported) {
        GroupItem {
            Column(Modifier.padding(16.dp)) {
                ItemTitle(Icons.Rounded.Palette, stringResource(R.string.accent_color), null)
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in SeedColors) {
                        ColorDot(Color(c), s.seedColor == c && s.colorSource == ColorSource.CUSTOM, size = 40.dp) {
                            switch { vm.updateSettings { it.copy(seedColor = c, colorSource = ColorSource.CUSTOM) } }
                        }
                    }
                }
            }
        }
    }
}

/** Настройки, которые есть у выбранной темы. */
@Composable
fun ThemeOptionsSection(vm: LauncherViewModel, spec: ThemeSpec) {
    val s by vm.settings.collectAsState()
    fun upd(f: (Settings) -> Settings) = vm.updateSettings(f)
    SettingsSection(stringResource(R.string.theme_preferences)) {
        LauncherWallpaperItems(vm)
        if (ThemeOption.BLUR_STRENGTH in spec.options) {
            SliderItem(Icons.Rounded.BlurOn, stringResource(R.string.blur_strength), s.blurStrength, 0.25f..2f, { "${(it * 100).roundToInt()}%" }, steps = 6) { v ->
                upd { it.copy(blurStrength = v) }
            }
            if (Build.VERSION.SDK_INT < 31) InfoItem(stringResource(R.string.glass_no_blur_old_android))
        }
        if (ThemeOption.GLASS_OPACITY in spec.options) {
            SliderItem(
                Icons.Rounded.BlurOn, stringResource(R.string.glass_fluidity), s.glassFluidity / 1.5f,
                0.2f..2f, { "${(it * 100).roundToInt()}%" }, steps = 17,
            ) { v -> upd { it.copy(glassFluidity = v * 1.5f) } }
            // Показываем прозрачность, храним плотность тонировки
            SliderItem(Icons.Rounded.Opacity, stringResource(R.string.glass_transparency), 1f - s.glassOpacity, 0.2f..0.85f, { "${(it * 100).roundToInt()}%" }, steps = 12) { v ->
                upd { it.copy(glassOpacity = 1f - v) }
            }
            SliderItem(Icons.Rounded.WaterDrop, stringResource(R.string.highlight_strength), s.glassHighlightStrength,
                0.2f..1.2f, { "${(it * 100).roundToInt()}%" }, steps = 9) { v ->
                upd { it.copy(glassHighlightStrength = v) }
            }
        }
        if (ThemeOption.DYNAMIC_COLOR in spec.options || ThemeOption.ACCENT in spec.options) DynamicColorItems(vm)
        if (ThemeOption.GLOW in spec.options) {
            val off = stringResource(R.string.glow_off)
            SliderItem(Icons.Rounded.Lightbulb, stringResource(R.string.glow_strength), s.glowStrength, 0f..1f, { if (it < 0.01f) off else "${(it * 100).roundToInt()}%" }, steps = 9) { v ->
                upd { it.copy(glowStrength = v) }
            }
        }
        if (ThemeOption.BLUR_EVERYWHERE in spec.options) {
            ToggleItem(Icons.Rounded.BlurOn, stringResource(R.string.blur_everywhere), stringResource(R.string.blur_everywhere_hint), s.blurEverywhere) { v ->
                upd { it.copy(blurEverywhere = v) }
            }
        }
        if (ThemeOption.ANIM_INTENSITY in spec.options) {
            SliderItem(Icons.Rounded.Animation, stringResource(R.string.anim_intensity), s.animBounce, 0f..2f, { "${(it * 100).roundToInt()}%" }, steps = 7) { v ->
                upd { it.copy(animBounce = v) }
            }
        }
        if (spec.lite) InfoItem(stringResource(R.string.theme_lite_info))
    }
    if (ThemeOption.GLASS_ICONS in spec.options) {
        // Отдельный раздел «Иконки»: блики, стиль, маска и набор значков
        SettingsSection(stringResource(R.string.glass_icons_section)) {
            GlassIconChoices(vm)
            GroupItem {
                Column(Modifier.padding(top = 12.dp)) {
                    Text(
                        stringResource(R.string.icon_mask), Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                    )
                    ShapePicker(s.glassIconShape) { v -> upd { it.withIconShape(LauncherStyle.LIQUID_GLASS, v) } }
                }
            }
            IconPackPicker(vm)
        }
    }
}

@Composable
internal fun GlassIconChoices(vm: LauncherViewModel) {
    val s by vm.settings.collectAsState()
    fun upd(f: (Settings) -> Settings) = vm.updateSettings(f)
    SegmentChoice(
        Icons.Rounded.Palette, stringResource(R.string.glass_icon_style), null,
        listOf(
            GlassIconStyle.NORMAL to stringResource(R.string.icon_style_normal),
            GlassIconStyle.CLEAR to stringResource(R.string.icon_style_clear),
            GlassIconStyle.TINTED to stringResource(R.string.icon_style_tinted),
        ),
        s.glassIconStyle,
    ) { v -> upd { it.copy(glassIconStyle = v) } }
    SegmentChoice(
        Icons.Rounded.WaterDrop, stringResource(R.string.icon_highlights), stringResource(R.string.icon_highlights_hint),
        listOf(
            IconHighlight.OFF to stringResource(R.string.highlight_off),
            IconHighlight.CORNERS to stringResource(R.string.highlight_corners),
            IconHighlight.FULL to stringResource(R.string.glass_outline),
        ),
        s.glassIconHighlight,
    ) { v -> upd { it.copy(glassIconHighlight = v) } }
}

/** Use the library gesture only for short choices that fit without shrinking the text. */
@Composable
private fun <T> SegmentChoice(
    icon: ImageVector, title: String, hint: String?, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit,
) {
    val index = options.indexOfFirst { it.first == selected }
    if (!com.example.expressivelauncher.ui.theme.LocalThemeSpec.current.glass || index < 0) {
        ChoiceItem(icon, title, hint, options, selected, onSelect)
        return
    }
    val cs = MaterialTheme.colorScheme
    val dark = cs.surface.luminance() < 0.5f
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val slot = (maxWidth - 32.dp) / options.size - 8.dp
        val labels = options.map { it.second }
        if (labels.any { measurer.measure(it, style = segmentTextStyle, softWrap = false).size.width > with(density) { slot.toPx() } }) {
            ChoiceItem(icon, title, hint, options, selected, onSelect)
        } else {
            GroupItem {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                    GlassSegments(
                        labels, index, { onSelect(options[it].first) },
                        surface = if (dark) Color(0xFF303033) else Color(0xFFF0F0F4),
                        ink = cs.onSurface, dark = dark, allowPageScroll = true,
                        modifier = Modifier.fillMaxWidth().height(with(density) { maxOf(54.dp, 18.sp.toDp() + 28.dp) }),
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoItem(text: String) {
    GroupItem { Box(Modifier.padding(12.dp)) { InfoCard(Icons.Rounded.Palette, text) } }
}

/** Встроенный набор Liquid Glass и установленные наборы значков. */
@Composable
fun IconPackPicker(vm: LauncherViewModel) {
    val s by vm.settings.collectAsState()
    val themes by vm.iconThemes.collectAsState()
    val repo = com.example.expressivelauncher.ui.LocalRepo.current
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { repo.refreshThemes() }
    val packs = themes.filter { it.id.startsWith("pack:") || it.id == s.activeIconTheme }
    fun select(id: String) = vm.updateSettings { it.withIconTheme(id) }
    if (s.style == LauncherStyle.LIQUID_GLASS) {
        GroupItem(onClick = { select(GLASS_ICON_PACK) }) {
            PackRow(stringResource(R.string.glass_pack_name), s.activeIconTheme == GLASS_ICON_PACK)
        }
    }
    GroupItem(onClick = { select("") }) {
        PackRow(stringResource(R.string.icon_theme_system), s.activeIconTheme.isEmpty())
    }
    for (p in packs) {
        GroupItem(onClick = { select(p.id) }) { PackRow(p.name, s.activeIconTheme == p.id) }
    }
    ActionItem(
        Icons.Rounded.Search, stringResource(R.string.icon_pack_find), stringResource(R.string.icon_pack_find_hint),
        onClick = {
            val q = android.net.Uri.encode("iOS 26 icon pack")
            val market = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://search?q=$q&c=apps"))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            val web = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/search?q=$q&c=apps"))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(market) }.onFailure { runCatching { context.startActivity(web) } }
        },
    )
}

@Composable
private fun PackRow(name: String, selected: Boolean) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (selected) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = cs.onPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * «Обои лаунчера»: своя картинка, которую лаунчер рисует сам. Только её жидкое стекло может преломлять:
 * пикселей живых обоев приложению система не даёт. Картинка выбирается системным выбором фото —
 * без разрешений на доступ к файлам.
 */
@Composable
fun LauncherWallpaperItems(vm: LauncherViewModel) {
    val s by vm.settings.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val version = com.example.expressivelauncher.ui.components.CustomWallpaper.version
    val hasFile = remember(version) { com.example.expressivelauncher.ui.components.CustomWallpaper.hasFile(context) }
    val failed = stringResource(R.string.custom_wallpaper_failed)
    val applied = stringResource(R.string.wallpaper_applied)
    val handleUri: (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) scope.launch {
            if (com.example.expressivelauncher.ui.components.CustomWallpaper.save(context, uri)) {
                vm.updateSettings { it.copy(customWallpaper = true) }
                com.example.expressivelauncher.ui.components.CustomWallpaper.applyToSystem(context)
                com.example.expressivelauncher.ui.components.LauncherToast.show(applied)
            } else {
                com.example.expressivelauncher.ui.components.LauncherToast.show(failed)
            }
        }
    }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
        onResult = handleUri,
    )
    val fallbackPick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
        onResult = handleUri,
    )
    val launchPicker = {
        runCatching {
            pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure {
            runCatching { fallbackPick.launch(arrayOf("image/*")) }
        }
        Unit
    }
    val needsImage = com.example.expressivelauncher.ui.theme.LocalThemeSpec.current.glass && Build.VERSION.SDK_INT >= 33 &&
        !(s.customWallpaper && hasFile) && com.example.expressivelauncher.ui.components.WallpaperBlur.clear == null
    ToggleItem(
        Icons.Rounded.Wallpaper, stringResource(R.string.custom_wallpaper),
        stringResource(if (needsImage) R.string.dock_wallpaper_hint else R.string.custom_wallpaper_hint),
        s.customWallpaper && hasFile,
    ) { on ->
        if (on && !hasFile) launchPicker() else {
            vm.updateSettings { it.copy(customWallpaper = on) }
            if (on) scope.launch { com.example.expressivelauncher.ui.components.CustomWallpaper.applyToSystem(context) }
        }
    }
    ActionItem(Icons.Rounded.Palette, stringResource(R.string.custom_wallpaper_pick), stringResource(R.string.custom_wallpaper_pick_hint), onClick = launchPicker)
    GroupItem {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.wallpaper_presets), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            com.example.expressivelauncher.ui.home.BuiltinWallpaperStrip { preset ->
                scope.launch {
                    val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { preset.render(1080, 2400) }
                    if (com.example.expressivelauncher.ui.components.CustomWallpaper.saveBitmap(context, bmp)) {
                        vm.updateSettings { it.copy(customWallpaper = true) }
                        com.example.expressivelauncher.ui.components.CustomWallpaper.applyToSystem(context)
                        com.example.expressivelauncher.ui.components.LauncherToast.show(applied)
                    }
                }
            }
        }
    }
    if (hasFile && s.customWallpaper) {
        // Правка своих обоев: затемнение, размытие (запекается в картинку — стекло видит то же), листание
        SliderItem(Icons.Rounded.Opacity, stringResource(R.string.wallpaper_dim), s.wallpaperDim, 0f..0.7f, { "${(it * 100).roundToInt()}%" }) { v ->
            vm.updateSettings { it.copy(wallpaperDim = v) }
        }
        SliderItem(Icons.Rounded.BlurOn, stringResource(R.string.wallpaper_blur), s.wallpaperBlur, 0f..1f, { "${(it * 100).roundToInt()}%" }, steps = 9) { v ->
            vm.updateSettings { it.copy(wallpaperBlur = v) }
        }
        ToggleItem(Icons.Rounded.Wallpaper, stringResource(R.string.wallpaper_parallax), stringResource(R.string.wallpaper_parallax_hint), s.wallpaperParallax) { on ->
            vm.updateSettings { it.copy(wallpaperParallax = on) }
        }
    }
}
