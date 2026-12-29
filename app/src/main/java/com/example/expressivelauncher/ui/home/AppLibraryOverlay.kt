package com.example.expressivelauncher.ui.home

import com.example.expressivelauncher.ui.components.GlassSegments
import com.example.expressivelauncher.data.effectiveDrawerIconScale
import com.example.expressivelauncher.data.effectiveIconScale

import android.content.pm.ApplicationInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.expressivelauncher.ui.components.menuEdge
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import com.example.expressivelauncher.ui.components.scrollEdgeFade
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.expressivelauncher.ui.components.GlassDepth
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.AppInfo
import com.example.expressivelauncher.data.RecentApps
import com.example.expressivelauncher.data.SearchEngines
import com.example.expressivelauncher.data.SearchLogic
import com.example.expressivelauncher.data.displayLabel
import com.example.expressivelauncher.ui.LocalHaptics
import com.example.expressivelauncher.ui.LocalSettings
import com.example.expressivelauncher.ui.components.AppIconImage
import com.example.expressivelauncher.ui.components.HapticGroup
import com.example.expressivelauncher.ui.components.HapticKind
import android.os.Build
import androidx.compose.runtime.CompositionLocalProvider
import io.github.fletchmckee.liquid.LiquidState
import io.github.fletchmckee.liquid.liquid
import io.github.fletchmckee.liquid.liquefiable
import io.github.fletchmckee.liquid.rememberLiquidState
import com.example.expressivelauncher.ui.components.LocalBackdrop
import com.example.expressivelauncher.ui.components.LocalWallLiquid
import com.example.expressivelauncher.ui.components.liquidPress
import com.example.expressivelauncher.ui.components.LiquidSurface
import com.example.expressivelauncher.ui.components.blurredWallpaperBackground
import com.example.expressivelauncher.ui.components.bouncyClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class LibraryPod(
    val id: String,
    val titleRes: Int,
    val apps: List<AppInfo>,
    /** В «Предложениях» все 4 слота — крупные значки без мини-сетки в 4-м углу (как в iOS App Library). */
    val directFour: Boolean = false,
)

/**
 * Библиотека приложений Liquid Glass.
 * Используется и как основное меню приложений (свайп вверх в теме Liquid Glass),
 * и при зажатии кнопки «Поиск».
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppLibraryOverlay(
    apps: List<AppInfo>,
    workTab: Boolean?,
    onSwitchProfile: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onMenu: (AppInfo, Rect) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
    onWebSearch: ((String) -> Unit)? = null,
    focusSearchSignal: Int = 0,
    autoFocusSearch: Boolean = false,
    active: Boolean,
    menuOpen: Boolean,
) {
    val context = LocalContext.current
    val haptics = LocalHaptics.current
    val settings = LocalSettings.current
    val engine = SearchEngines[settings.searchEngine.coerceIn(SearchEngines.indices)]
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    val gridState = rememberLazyGridState()
    val density = LocalDensity.current
    LaunchedEffect(Unit) { RecentApps.load(context) }
    LaunchedEffect(active, focusSearchSignal, autoFocusSearch) {
        if (!active) {
            query = ""
            expandedId = null
            if (searchFocused) focusManager.clearFocus(force = true)
            gridState.scrollToItem(0)
        } else if (focusSearchSignal > 0 || autoFocusSearch) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val recentKeys = RecentApps.keys
    val initialPods = remember(apps, recentKeys) {
        lastLibraryPods?.takeIf { it.first == apps && it.second == recentKeys }?.third ?: emptyList()
    }
    val pods by androidx.compose.runtime.key(apps) {
        produceState(initialPods, apps, recentKeys) {
            if (value.isNotEmpty()) return@produceState
            val built = withContext(Dispatchers.Default) { buildLibraryPods(apps, recentKeys) }
            lastLibraryPods = Triple(apps, recentKeys, built)
            value = built
        }
    }
    LaunchedEffect(workTab) { gridState.scrollToItem(0) }
    val expandedPod = pods.firstOrNull { it.id == expandedId }
    BackHandler(enabled = active && !menuOpen) {
        when {
            expandedPod != null -> expandedId = null
            query.isNotEmpty() || searchFocused -> {
                query = ""
                focusManager.clearFocus()
            }
            else -> onDismiss()
        }
    }

    val searchResults = remember(query, apps) {
        if (query.isBlank()) emptyList() else SearchLogic.searchApps(apps, query)
    }

    val fx = com.example.expressivelauncher.ui.LocalFx.current
    val screen = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    if (!fx.lite && active) {
        LaunchedEffect(screen, settings.blurStrength, com.example.expressivelauncher.ui.components.WallpaperGlass.key, com.example.expressivelauncher.ui.components.CustomWallpaper.version) {
            com.example.expressivelauncher.ui.components.WallpaperBlur.ensure(context, screen, settings.blurStrength, needClear = false)
        }
    }
    val canProfileLib = Build.VERSION.SDK_INT >= 33 && !fx.lite && active && workTab != null
    // Живой источник только для переключателя «Личные / Рабочие» пока библиотека реально открыта:
    // при закрытой шторке не держим полноэкранные liquefiable-слои в GPU-памяти.
    val profileSource = if (canProfileLib) rememberLiquidState() else null
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val cardTint = if (dark) Color(0xFF202024) else Color(0xFFF9F9FB)
    val cardInk = if (dark) Color.White else Color(0xFF1C1C1E)
    var lastExpandedPod by remember { mutableStateOf<LibraryPod?>(null) }
    LaunchedEffect(expandedPod) {
        if (expandedPod != null) lastExpandedPod = expandedPod else expandedId = null
    }
    val podFocus = when {
        fx.minimalAnim -> null
        fx.lightAnim -> animateFloatAsState(
            targetValue = if (expandedPod != null) 1f else 0f,
            animationSpec = tween(160, easing = com.example.expressivelauncher.ui.motion.Motion.EmphasizedDecelerate),
            label = "libraryPodFocus",
        )
        else -> animateFloatAsState(
            targetValue = if (expandedPod != null) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.84f, stiffness = 380f),
            label = "libraryPodFocus",
        )
    }

    val rootInteraction = remember { MutableInteractionSource() }
    Box(
        modifier
            .fillMaxSize()
            .clickable(enabled = active, interactionSource = rootInteraction, indication = null) {
                if (expandedPod != null) expandedId = null else onDismiss()
            },
    ) {
        // Фоновый слой под библиотекой: лёгкий размытый фон; profileSource пишется только при наличии рабочего профиля
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (fx.lite) {
                        Modifier.background(cardTint.copy(alpha = 0.96f))
                    } else {
                        Modifier
                            .then(if (profileSource != null) Modifier.liquefiable(profileSource) else Modifier)
                            .blurredWallpaperBackground(
                                fallback = cardTint.copy(alpha = 0.88f),
                                scrim = if (dark) 0.52f else 0.61f,
                                scrimColor = if (dark) Color.Black else cardTint,
                            )
                    }
                ),
        )

        CompositionLocalProvider(
            LocalWallLiquid provides null,
            LocalBackdrop provides null,
        ) {
        Column(
            Modifier
                .fillMaxSize()
                .then(
                    when {
                        podFocus == null -> if (expandedPod != null) Modifier.graphicsLayer {
                            alpha = 0.35f
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        } else Modifier
                        // Read the animation in the layer phase. Category lists and glass
                        // surfaces have no reason to recompose on every background scale step.
                        else -> Modifier.graphicsLayer {
                            val focus = podFocus.value
                            val bgScale = 1f - (if (fx.lightAnim) 0.03f else 0.06f) * focus
                            alpha = 1f - (if (fx.lightAnim) 0.56f else 0.62f) * focus
                            scaleX = bgScale
                            scaleY = bgScale
                            if (fx.lightAnim) compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        }
                    }
                )
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .imePadding()
                .padding(horizontal = 18.dp),
        ) {
            Spacer(Modifier.height(10.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidSurface(
                    depth = GlassDepth.MENU,
                    shape = CircleShape,
                    clearTint = cardTint,
                    tintAlphaOverride = if (dark) 0.48f else 0.60f,
                    shadow = false,
                    blockTouches = false,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).liquidPress(),
                ) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = cardInk, fontSize = 17.sp, lineHeight = 22.sp),
                        cursorBrush = SolidColor(cardInk),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            val trimmed = query.trim()
                            val autoMatch = settings.autoLaunchSingle && searchResults.isNotEmpty() &&
                                (searchResults.size == 1 || searchResults.first().sortKey.startsWith(trimmed.lowercase()))
                            when {
                                autoMatch -> onLaunch(searchResults.first(), null)
                                trimmed.isNotEmpty() && onWebSearch != null -> onWebSearch(engine.url(trimmed))
                                else -> searchResults.firstOrNull()?.let { onLaunch(it, null) }
                            }
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                            .onFocusChanged { searchFocused = it.isFocused },
                        decorationBox = { inner ->
                            Row(
                                Modifier.padding(start = 11.dp, end = if (query.isEmpty()) 11.dp else 0.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Search, null, tint = cardInk, modifier = Modifier.size(17.dp))
                                Box(Modifier.weight(1f)) {
                                    if (query.isEmpty()) Text(
                                        stringResource(if (searchFocused) R.string.search_apps else R.string.app_library_title),
                                        color = cardInk.copy(alpha = 0.96f),
                                        fontSize = 17.sp, lineHeight = 22.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    inner()
                                }
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }, modifier = Modifier.size(44.dp)) {
                                        Icon(Icons.Rounded.Close, stringResource(R.string.clear_search), tint = cardInk)
                                    }
                                }
                            }
                        },
                    )
                }
                if (onOpenSettings != null) {
                    LiquidSurface(
                        depth = GlassDepth.MENU,
                        shape = CircleShape,
                        clearTint = cardTint,
                        tintAlphaOverride = if (dark) 0.48f else 0.60f,
                        shadow = false,
                        blockTouches = false,
                        modifier = Modifier.size(44.dp).liquidPress().clip(CircleShape).clickable {
                            haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                            onOpenSettings()
                        },
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Settings, stringResource(R.string.home_settings), tint = cardInk)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            val navInset = WindowInsets.navigationBars.exclude(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
            val barHeight = if (workTab != null) 50.dp else 0.dp
            val bottomSpace = navInset + if (workTab == null) 18.dp else barHeight + 24.dp
            val libraryBody: @Composable (Boolean) -> Unit = { searching ->
            if (searching) {
                val trimmed = query.trim()
                val searchIconSize = (42f * effectiveIconScale(1f, settings.drawerIconScale)).dp
                val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomSpace),
                ) {
                    itemsIndexed(searchResults, key = { _, app -> app.key }) { index, app ->
                        val top = if (index == 0) 24.dp else 0.dp
                        val bottom = if (index == searchResults.lastIndex) 24.dp else 0.dp
                        val shape = RoundedCornerShape(top, top, bottom, bottom)
                        Row(
                            Modifier.fillMaxWidth().clip(shape).background(cardTint.copy(alpha = 0.90f))
                                .bouncyClickable(
                                    { rect ->
                                        haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                                        val inset = with(density) { 16.dp.toPx() }
                                        val side = with(density) { searchIconSize.toPx() }
                                        val start = if (rtl) rect.right - inset - side else rect.left + inset
                                        onLaunch(app, Rect(start, rect.center.y - side / 2, start + side, rect.center.y + side / 2))
                                    },
                                    { rect -> onMenu(app, rect) },
                                )
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            AppIconImage(app, searchIconSize, useGlobalStyle = true)
                            Text(
                                app.displayLabel, color = cardInk, style = MaterialTheme.typography.titleMedium,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (onWebSearch != null && trimmed.isNotEmpty()) {
                        item(key = "web") {
                            val webShape = RoundedCornerShape(24.dp)
                            val divider = cardInk.copy(alpha = 0.10f)
                            Box(Modifier.padding(top = 12.dp).background(cardTint.copy(alpha = 0.90f), webShape)) {
                                Column(Modifier.fillMaxWidth().clip(webShape)) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .liquidPress()
                                            .clickable {
                                                haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                                                onWebSearch(engine.url(trimmed))
                                            }
                                            .padding(horizontal = 18.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        EngineMark(engine, Modifier.size(36.dp))
                                        Text(
                                            stringResource(R.string.search_web, trimmed, engine.name),
                                            color = cardInk,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(0.7.dp).background(divider))
                                    FlowRow(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        for (alt in SearchEngines) {
                                            val isCur = alt.name == engine.name
                                            val chipBg = if (isCur) Color(alt.color).copy(alpha = 0.22f) else cardInk.copy(alpha = 0.08f)
                                            Row(
                                                Modifier
                                                    .clip(CircleShape)
                                                    .background(chipBg)
                                                    .clickable {
                                                        haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                                                        onWebSearch(alt.url(trimmed))
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                EngineMark(alt, Modifier.size(18.dp))
                                                Text(
                                                    alt.name,
                                                    color = cardInk,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (isCur) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Единственный BoxWithConstraints на всю сетку: карточки не запускают субкомпозицию при прокрутке.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val cols = maxOf(1, ((maxWidth + 16.dp) / (132.dp + 16.dp)).toInt())
                    val podWidth = (maxWidth - 16.dp * (cols - 1)) / cols
                    val slotSide = ((podWidth - 28.dp - 10.dp) / 2f).coerceAtLeast(16.dp)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(cols),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomSpace),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(pods, key = { it.id }, contentType = { "pod" }) { pod ->
                            LibraryPodCard(
                                pod = pod,
                                slotSide = slotSide,
                                ink = cardInk,
                                dark = dark,
                                onLaunch = onLaunch,
                                onMenu = onMenu,
                                onExpand = {
                                    haptics.play(HapticKind.CLICK, HapticGroup.TOUCH)
                                    expandedId = pod.id
                                },
                            )
                        }
                    }
                }
            }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val source = if (profileSource == null) Modifier else Modifier.liquefiable(profileSource)
                val edgeTint = if (dark) Color.Black.copy(alpha = 0.72f) else cardTint.copy(alpha = 0.86f)
                Box(Modifier.fillMaxSize().then(source)) {
                    if (fx.minimalAnim) {
                        libraryBody(query.isNotBlank())
                    } else {
                        AnimatedContent(
                            targetState = query.isNotBlank(),
                            transitionSpec = {
                                if (fx.lightAnim) {
                                    fadeIn(tween(130)) togetherWith fadeOut(tween(100))
                                } else {
                                    (fadeIn(tween(180)) + scaleIn(spring(0.84f, 420f), initialScale = 0.96f)) togetherWith
                                        (fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.97f))
                                }
                            },
                            label = "librarySearchSwitch",
                            modifier = Modifier.fillMaxSize().scrollEdgeFade(top = 0.dp, bottom = navInset, tint = edgeTint, enabled = !fx.lite),
                        ) { searching -> libraryBody(searching) }
                    }
                }
                if (workTab != null) {
                    LibraryProfileBar(
                        workTab, onSwitchProfile, cardTint, cardInk, dark, profileSource,
                        Modifier.align(Alignment.BottomCenter).padding(bottom = navInset + 10.dp)
                            .width(if (settings.glassTablet) 284.dp else 244.dp).height(barHeight),
                    )
                }
            }
        }

        // Раскрытая категория поверх библиотеки: фон плавно затемняется, а карточка раскрывается и закрывается
        AnimatedVisibility(
            visible = expandedPod != null,
            enter = fadeIn(tween(if (fx.minimalAnim) 90 else if (fx.lightAnim) 150 else 200)),
            exit = fadeOut(tween(if (fx.minimalAnim) 70 else if (fx.lightAnim) 120 else 180)),
        ) {
            val pod = expandedPod ?: lastExpandedPod ?: return@AnimatedVisibility
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.36f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { expandedId = null }
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                val modalShape = RoundedCornerShape(36.dp)
                val darkModal = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                val modalBg = if (darkModal) Color(0xFF1C1E26) else Color.White
                val modalInk = if (darkModal) Color.White else Color(0xFF1C1C1E)
                LiquidSurface(
                    depth = GlassDepth.MENU,
                    shape = modalShape,
                    color = modalBg,
                    tintAlphaOverride = 0.88f,
                    frosted = true,
                    shadow = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateEnterExit(
                            enter = when {
                                fx.minimalAnim -> fadeIn(tween(90))
                                fx.lightAnim -> fadeIn(tween(140)) + scaleIn(
                                    tween(170, easing = com.example.expressivelauncher.ui.motion.Motion.EmphasizedDecelerate),
                                    initialScale = 0.86f,
                                )
                                else -> fadeIn(tween(170)) + scaleIn(
                                    spring(dampingRatio = 0.78f, stiffness = 360f),
                                    initialScale = 0.62f,
                                )
                            },
                            exit = when {
                                fx.minimalAnim -> fadeOut(tween(70))
                                fx.lightAnim -> fadeOut(tween(110)) + scaleOut(
                                    tween(130, easing = com.example.expressivelauncher.ui.motion.Motion.EmphasizedAccelerate),
                                    targetScale = 0.88f,
                                )
                                else -> fadeOut(tween(150)) + scaleOut(
                                    tween(170),
                                    targetScale = 0.68f,
                                )
                            },
                        ),
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            stringResource(pod.titleRes),
                            color = modalInk,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                        val modalIconSize = (52f * settings.effectiveDrawerIconScale).coerceIn(
                            if (settings.drawerIconScale == null) 40f else 36f, if (settings.drawerIconScale == null) 60f else 64f,
                        ).dp
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(68.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(top = 6.dp, bottom = 8.dp),
                        ) {
                            items(pod.apps, key = { it.key }) { app ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.bouncyClickable(
                                        { r ->
                                            val side = with(density) { modalIconSize.toPx() }
                                            onLaunch(app, Rect(r.center.x - side / 2, r.top, r.center.x + side / 2, r.top + side))
                                        },
                                        { r -> onMenu(app, r) },
                                    ),
                                ) {
                                    AppIconImage(app, modalIconSize, useGlobalStyle = true)
                                    if (settings.drawerLabels) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            app.displayLabel,
                                            color = modalInk,
                                            fontSize = 12.sp,
                                            lineHeight = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

internal fun prewarmLibraryPods(apps: List<AppInfo>, recentKeys: List<String>) {
    if (apps.isEmpty()) return
    val existing = lastLibraryPods
    if (existing != null && existing.first == apps && existing.second == recentKeys) return
    lastLibraryPods = Triple(apps, recentKeys, buildLibraryPods(apps, recentKeys))
}

private val PodShape = RoundedCornerShape(28.dp)
@Volatile
private var lastLibraryPods: Triple<List<AppInfo>, List<String>, List<LibraryPod>>? = null

@Composable
private fun LibraryPodCard(
    pod: LibraryPod,
    slotSide: androidx.compose.ui.unit.Dp,
    ink: Color,
    dark: Boolean,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onMenu: (AppInfo, Rect) -> Unit,
    onExpand: () -> Unit,
) {
    val density = LocalDensity.current
    val title = stringResource(pod.titleRes)
    val gridScale = effectiveIconScale(1f, LocalSettings.current.drawerIconScale)
    val gap = 10.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).liquidPress(subtle = true).clip(PodShape)
                .background(Color.White.copy(alpha = if (dark) 0.14f else 0.42f))
                .then(if (dark) Modifier.menuEdge(PodShape, LocalSettings.current.glassHighlightStrength) else Modifier)
                .clickable(onClickLabel = title, onClick = onExpand),
        ) {
            Box(Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.Center) {
                val showMiniCluster = !pod.directFour && pod.apps.size > 4
                val bigCount = if (showMiniCluster) 3 else minOf(pod.apps.size, 4)

                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    for (row in 0..1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            for (col in 0..1) {
                                val idx = row * 2 + col
                                if (showMiniCluster && idx == 3) {
                                    // Правый нижний угол: мини-сетка 2×2 из 4 значков (тап раскрывает всю категорию)
                                    MiniClusterSlot(
                                        apps = pod.apps.subList(3, minOf(7, pod.apps.size)),
                                        side = slotSide,
                                        onClick = onExpand,
                                    )
                                } else if (idx < bigCount) {
                                    val app = pod.apps[idx]
                                    val iconSide = minOf(slotSide * (0.94f * gridScale), slotSide)
                                    val px = with(density) { iconSide.toPx() }
                                    Box(
                                        Modifier
                                            .size(slotSide)
                                            .semantics { contentDescription = app.displayLabel }
                                            .bouncyClickable(
                                                { r ->
                                                    onLaunch(
                                                        app,
                                                        Rect(r.center.x - px / 2f, r.center.y - px / 2f, r.center.x + px / 2f, r.center.y + px / 2f),
                                                    )
                                                },
                                                { r -> onMenu(app, r) },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        AppIconImage(app, iconSide, useGlobalStyle = true)
                                    }
                                } else {
                                    Spacer(Modifier.size(slotSide))
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        val lite = com.example.expressivelauncher.ui.LocalFx.current.lite
        Text(
            title,
            color = ink,
            style = MaterialTheme.typography.labelMedium.copy(
                shadow = if (!dark || lite) null else androidx.compose.ui.graphics.Shadow(
                    color = Color.Black.copy(alpha = 0.55f),
                    offset = androidx.compose.ui.geometry.Offset(0f, 1.5f),
                    blurRadius = 0f,
                ),
            ),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniClusterSlot(apps: List<AppInfo>, side: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val gap = 4.dp
    val mini = (side - gap) / 2f
    Box(
        Modifier
            .size(side)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (r in 0..1) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0..1) {
                        val a = apps.getOrNull(r * 2 + c)
                        if (a != null) {
                            AppIconImage(a, mini * 0.92f, showBadge = false, useGlobalStyle = true)
                        } else {
                            Spacer(Modifier.size(mini))
                        }
                    }
                }
            }
        }
    }
}

private fun buildLibraryPods(
    apps: List<AppInfo>,
    recentKeys: List<String>,
): List<LibraryPod> {
    if (apps.isEmpty()) return emptyList()
    val suggestions = RecentApps.suggestions(apps, recentKeys, 4)
    val recentAdded = apps.sortedByDescending { it.installTime }.take(8)

    val social = ArrayList<AppInfo>()
    val utilities = ArrayList<AppInfo>()
    val productivity = ArrayList<AppInfo>()
    val creativity = ArrayList<AppInfo>()
    val games = ArrayList<AppInfo>()
    val other = ArrayList<AppInfo>()

    for (app in apps) {
        val pkg = app.packageName.lowercase()
        val cat = app.category
        when {
            cat == ApplicationInfo.CATEGORY_GAME || "game" in pkg -> games += app
            cat == ApplicationInfo.CATEGORY_SOCIAL ||
                pkg.anyOf("telegram", "whatsapp", "viber", "discord", "vkontakte", "instagram", "facebook", "twitter", "threads", "messenger", "messaging", "dialer", "contacts") ->
                social += app
            cat == ApplicationInfo.CATEGORY_IMAGE || cat == ApplicationInfo.CATEGORY_VIDEO || cat == ApplicationInfo.CATEGORY_AUDIO ||
                pkg.anyOf("camera", "photos", "gallery", "music", "spotify", "youtube", "tiktok", "netflix", "player", "video", "editor") ->
                creativity += app
            cat == ApplicationInfo.CATEGORY_PRODUCTIVITY || cat == ApplicationInfo.CATEGORY_NEWS ||
                pkg.anyOf("mail", "gmail", "calendar", "notes", "docs", "sheets", "office", "notion", "bank", "sber", "tinkoff", "wallet", "pay", "finance") ->
                productivity += app
            app.isSystem ||
                pkg.anyOf("settings", "calculator", "clock", "deskclock", "files", "documents", "browser", "chrome", "safari", "vpn", "weather", "maps") ->
                utilities += app
            else -> other += app
        }
    }

    return buildList {
        if (suggestions.isNotEmpty()) add(LibraryPod("suggestions", R.string.cat_suggestions, suggestions, directFour = true))
        if (recentAdded.isNotEmpty()) add(LibraryPod("recent", R.string.cat_recent, recentAdded))
        if (social.isNotEmpty()) add(LibraryPod("social", R.string.cat_social, social))
        if (utilities.isNotEmpty()) add(LibraryPod("utilities", R.string.cat_utilities, utilities))
        if (productivity.isNotEmpty()) add(LibraryPod("productivity", R.string.cat_productivity, productivity))
        if (creativity.isNotEmpty()) add(LibraryPod("creativity", R.string.cat_creativity, creativity))
        if (games.isNotEmpty()) add(LibraryPod("games", R.string.cat_games, games))
        if (other.isNotEmpty()) add(LibraryPod("other", R.string.cat_other_apps, other))
    }
}

private fun String.anyOf(vararg needles: String): Boolean = needles.any { it in this }

@Composable
private fun LibraryProfileBar(
    work: Boolean, onSelect: (Boolean) -> Unit, surface: Color, ink: Color, dark: Boolean,
    source: LiquidState?, modifier: Modifier,
) {
    GlassSegments(
        labels = listOf(stringResource(R.string.profile_personal), stringResource(R.string.profile_work)),
        selected = if (work) 1 else 0,
        onSelect = { onSelect(it == 1) },
        surface = surface, ink = ink, dark = dark, source = source, modifier = modifier,
        icons = listOf(Icons.Rounded.Person, Icons.Rounded.Work),
    )
}
