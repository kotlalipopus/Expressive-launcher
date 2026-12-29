package com.example.expressivelauncher.data

internal val ICON_SCALE_RANGE = 0.7f..1.3f

internal fun effectiveIconScale(legacy: Float, override: Float?): Float =
    (override?.takeIf { it.isFinite() } ?: legacy.takeIf { it.isFinite() } ?: 1f)
        .coerceIn(ICON_SCALE_RANGE)

internal val Settings.effectiveHomeIconScale: Float get() = effectiveIconScale(iconScale, homeIconScale)
internal val Settings.effectiveDockIconScale: Float get() = effectiveIconScale(iconScale, dockIconScale)
internal val Settings.effectiveDrawerIconScale: Float get() = effectiveIconScale(iconScale, drawerIconScale)

/**
 * The app's personal multiplier must be applied BEFORE constraining to its surface slot.
 * Layout, label positioning and launch animations all use the same resulting size.
 */
internal fun boundedIconSide(base: Float, available: Float, personal: Float = 1f): Float {
    val safeBase = base.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val safeAvailable = available.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: safeBase
    val safePersonal = (personal.takeIf { it.isFinite() } ?: 1f).coerceIn(0.6f, 1.4f)
    return (safeBase * safePersonal).coerceIn(0f, safeAvailable)
}

/** 42M, Home Screen. Insets refer to cell boundaries, not to the icon artwork.
 * Phone centers 62…340 (pitch 278/3), dock centers 51…317 (pitch 266/3).
 * Tablet centers 195…1015 (pitch 164). Vertical space stretches with the window.
 */
internal object GlassLayout {
    fun unit(width: Float) = (width / 402f).coerceIn(0.7f, 1.25f)
    fun gridInset(width: Float, tablet: Boolean) =
        if (tablet) width * (113f / 1210f) else width * (47f / 1206f)
    fun dockInset(width: Float) = width * (17f / 402f)
    fun dockCellInset(width: Float) = width * (20f / 1206f)
    fun dockHeight(width: Float) = 103f * unit(width)
    fun bottomInset(navBar: Float, target: Float) = if (navBar > 32f) maxOf(navBar, target) else target
}

internal fun glassPhoneSide(widthDp: Int, glass: Boolean, tablet: Boolean, reference: Boolean = false): Float? =
    when {
        !glass || widthDp <= 0 -> null
        tablet -> if (reference) 68f else null
        reference -> 64f * GlassLayout.unit(widthDp.toFloat())
        else -> (widthDp * 0.16f).coerceIn(44f, 80f)
    }

internal fun homeIconSide(
    cellWidth: Float,
    cellHeight: Float,
    scale: Float,
    labels: Boolean,
    labelSpace: Float,
    personal: Float = 1f,
    glassSide: Float? = null,
    tablet: Boolean = false,
): Float {
    val base = if (glassSide != null) minOf(glassSide, cellWidth * 0.84f) * scale
        else minOf(cellWidth * 0.74f, cellHeight * if (labels) 0.62f else 0.78f) * scale
    // Centred cells share this space between the previous label and the next icon.
    // On very short rows, preserve at least 3/4 of the usable height for the artwork.
    val available = (cellHeight - labelSpace).coerceAtLeast(0f)
    val gap = if (tablet && labels) minOf(10f, available * 0.25f) else 0f
    val cap = minOf(cellWidth * 0.96f, available - gap)
    return boundedIconSide(base, cap, personal)
}

internal fun dockIconSide(
    scale: Float,
    slotWidth: Float?,
    rowHeight: Float,
    personal: Float = 1f,
    glassSide: Float? = null,
): Float {
    val wanted = (glassSide ?: 56f) * scale
    val horizontalCap = slotWidth?.let { (it - 8f).coerceIn(0f, it) } ?: Float.MAX_VALUE
    return boundedIconSide(wanted, minOf(horizontalCap, rowHeight - 12f), personal)
}

internal fun dockRowHeight(scale: Float, slotWidth: Float, height: Float, glassSide: Float? = null): Float =
    maxOf(height, dockIconSide(scale, slotWidth, Float.MAX_VALUE, glassSide = glassSide) + 12f)
