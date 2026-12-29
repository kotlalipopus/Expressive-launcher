package com.example.expressivelauncher.ui.home

import android.graphics.CornerPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

private const val DIGIT_WIDTH = 33f
private const val DIGIT_HEIGHT = 132f
private const val SEPARATOR_WIDTH = 13f

private fun clockGlyphs(time: String): String = time.filter { it.isDigit() || it == ':' }

private fun widthFraction(widthSetting: Float): Float = if (widthSetting < 1f) 0.4f + widthSetting * 0.55f else 0.95f + (widthSetting - 1f) * 0.22f

private fun clockTracking(widthSetting: Float, thickness: Float): Float =
    6.2f + (widthSetting - 1f) * 5f + (thickness - 1f).coerceAtLeast(0f) * 4.5f

private fun clockGroupWidth(glyphs: String, tracking: Float): Float =
    glyphs.count { it.isDigit() } * DIGIT_WIDTH + glyphs.count { it == ':' } * SEPARATOR_WIDTH +
        tracking * (glyphs.length - 1)

/**
 * Строит типографически выверенную геометрию цифр часов в стиле SF Pro / SF Rounded (iOS 26):
 * - Плавные кубические кривые Безье (без ломаных углов и «сегментного» вида);
 * - Оптическая компенсация толщины штриха и угла флага «1» на любой высоте (от 82dp до 380dp);
 * - Плавное скругление от 0% (чистый геометрический гротеск) до 100% (округлый SF Rounded);
 * - Гарантированная единая высота всех цифр 0..9 до субпикселя.
 */
internal fun tallClockPath(
    time: String,
    width: Float,
    height: Float,
    widthSetting: Float,
    thickness: Float = 1.15f,
    roundness: Float = 0.75f,
    glassMasks: MutableList<Path>? = null,
    compression: Float = 0f,
    roundedCompact: Boolean = true,
): Path {
    val glyphs = clockGlyphs(time)
    if (glyphs.isEmpty() || width <= 0f || height <= 0f) return Path()
    val thick = thickness.coerceIn(0.5f, 1.9f)
    val rNorm = roundness.coerceIn(0f, 1f)
    // Morph the centre lines continuously, rather than cross-fading two fonts.
    // The full-size master stays unchanged. A narrow 1 needs less advance width
    // or e.g. 11:11 has large gaps on either side of the colon.
    val p = compression.coerceIn(0f, 1f)
    val compact = p * p * (3f - 2f * p)
    val blend = if (roundedCompact) compact else 0f
    fun mix(tall: Float, short: Float) = tall + blend * (short - tall)
    val tracking = clockTracking(widthSetting, thick) - 2.4f * compact + 0.6f * blend
    val narrow = 8f * blend
    val groupWidth = clockGroupWidth(glyphs, tracking) - narrow * glyphs.count { it == '1' }
    val scaleY = height / DIGIT_HEIGHT
    val widthRatio = if (glyphs.length == 4) 0.83f else 1f
    val naturalScale = width * widthRatio * widthFraction(widthSetting) / groupWidth
    val scaleX = minOf(naturalScale, scaleY * (2.45f - 0.26f * compact + 0.83f * blend))
    val strokeScale = minOf(scaleX, scaleY * (1.42f + 0.62f * compact + 0.68f * blend))
    val strokeWidthPx = (8.4f * thick * strokeScale).coerceAtMost(mix(13.6f, 11.6f) * scaleX)
    val hw = strokeWidthPx * 0.5f

    val capInset = 5f * scaleY - hw
    val topCapY = if (blend > 0f) mix(capInset.coerceAtLeast(0f), 0f) else capInset
    val botCapY = height - topCapY
    val targetH = (botCapY - topCapY).coerceAtLeast(1f)
    val left = (width - groupWidth * scaleX) / 2f

    // Оптические радиусы скругления замкнутых овалов (0, 6, 8, 9)
    val cornerRx = (3.2f + 11f * rNorm + 1.2f * compact * rNorm).coerceAtMost(11.5f)
    val aspect = (scaleX / scaleY).coerceIn(0.45f, 2.8f)
    val zeroRy = mix((cornerRx * aspect).coerceIn(5f, 34f), 44f * (0.45f + 0.55f * rNorm))
    val bowlRy = mix((cornerRx * aspect * 0.92f).coerceIn(5f, 26f), 35f * (0.45f + 0.55f * rNorm))

    // At small sizes a corner effect on the expanded stroke may bevel
    // individual terminals. Construct round caps directly on the centre line.
    val roundCaps = rNorm >= 0.95f || blend * rNorm >= 0.52f
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
        strokeCap = if (roundCaps) Paint.Cap.ROUND else Paint.Cap.SQUARE
        strokeJoin = Paint.Join.ROUND
    }
    val endCornerRadius = if (!roundCaps && rNorm > 0.02f) {
        (hw * mix(rNorm * rNorm * rNorm * 0.65f, (1.25f * rNorm).coerceAtMost(1f))).coerceAtLeast(1f)
    } else 0f
    val smoothPaint = if (endCornerRadius > 0.5f) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            pathEffect = CornerPathEffect(endCornerRadius)
        }
    } else null

    val verticalClamp = Path().apply {
        addRect(-width, 5f * scaleY - hw, width * 2f, 127f * scaleY + hw, Path.Direction.CW)
    }

    val result = Path().apply {
        fillType = Path.FillType.EVEN_ODD
    }

    fun normalizeHeight(p: Path) {
        val b = RectF()
        p.computeBounds(b, true)
        if (!b.isEmpty && b.height() > 1f) {
            val sy = targetH / b.height()
            val fix = Matrix().apply {
                postTranslate(0f, -b.top)
                postScale(1f, sy)
                postTranslate(0f, topCapY)
            }
            p.transform(fix)
        }
    }

    var x = 0f
    for (glyph in glyphs) {
        val digit = glyph.digitToIntOrNull()
        if (digit == null) {
            val center = left + (x + SEPARATOR_WIDTH / 2f) * scaleX
            val dotR = (mix(5.4f, 4.55f) * (0.75f + 0.25f * thick) * strokeScale).coerceAtMost(7.2f * scaleX)
            val dotCorner = dotR * (0.6f + rNorm).coerceAtMost(1f)
            fun dot(y: Float) {
                val path = Path().apply {
                    addRoundRect(center - dotR, y - dotR, center + dotR, y + dotR,
                        dotCorner, dotCorner, Path.Direction.CW)
                }
                result.addPath(path)
                glassMasks?.add(path)
            }
            dot(mix(40f, 43f) * scaleY)
            dot(mix(92f, 89f) * scaleY)
            x += SEPARATOR_WIDTH + tracking
        } else {
            val dx = left + (x - if (digit == 1) narrow * 0.27f else 0f) * scaleX

            fun ringOuter(l: Float, t: Float, r: Float, b: Float, rx: Float, ry: Float): Path {
                val pl = dx + l * scaleX - hw
                val pt = t * scaleY - hw
                val pr = dx + r * scaleX + hw
                val pb = b * scaleY + hw
                val maxRx = (pr - pl) * 0.5f
                val maxRy = (pb - pt) * 0.5f
                val extra = hw * (0.35f + 0.65f * rNorm)
                val prx = (rx * scaleX + extra).coerceAtMost(maxRx)
                val pry = (ry * scaleY + extra).coerceAtMost(maxRy)
                return Path().apply { addRoundRect(pl, pt, pr, pb, prx, pry, Path.Direction.CW) }
            }

            fun ringInner(l: Float, t: Float, r: Float, b: Float, rx: Float, ry: Float, dir: Path.Direction): Path? {
                val il = dx + l * scaleX + hw
                val it = t * scaleY + hw
                val ir = dx + r * scaleX - hw
                val ib = b * scaleY - hw
                if (ir <= il + 1.5f || ib <= it + 1.5f) return null
                val maxRx = (ir - il) * 0.5f
                val maxRy = (ib - it) * 0.5f
                val irx = ((rx * scaleX - hw * 0.55f).coerceAtLeast(1.5f) * (0.35f + 0.65f * rNorm)).coerceAtMost(maxRx)
                val iry = ((ry * scaleY - hw * 0.55f).coerceAtLeast(1.5f) * (0.35f + 0.65f * rNorm)).coerceAtMost(maxRy)
                return Path().apply { addRoundRect(il, it, ir, ib, irx, iry, dir) }
            }

            fun strokeOpen(skeleton: Path): Path {
                val raw = Path()
                val defaultWidth = stroke.strokeWidth
                if (digit == 4) stroke.strokeWidth *= 1f - 0.12f * blend
                stroke.getFillPath(skeleton, raw)
                stroke.strokeWidth = defaultWidth
                raw.op(raw, Path.Op.UNION)
                raw.op(verticalClamp, Path.Op.INTERSECT)
                return if (smoothPaint != null) {
                    Path().also { smoothPaint.getFillPath(raw, it) }
                } else raw
            }

            val m = Matrix().apply {
                setScale(scaleX, scaleY)
                postTranslate(dx, 0f)
            }

            val digitPath = when (digit) {
                0 -> {
                    val body = ringOuter(5f, 5f, 28f, 127f, cornerRx, zeroRy)
                    ringInner(5f, 5f, 28f, 127f, cornerRx, zeroRy, Path.Direction.CCW)?.let { body.addPath(it) }
                    body
                }
                1 -> {
                    // Современная стройная «1» в стиле SF Pro / SF Rounded: наклонный верхний клюв, без громоздкой «подошвы»
                    val flagDrop = mix((13f * aspect).coerceIn(5f, 22f), 26f)
                    val skel = Path().apply {
                        moveTo(7.5f, 5f + flagDrop)
                        lineTo(20f, 5f)
                        lineTo(20f, 127f)
                    }.apply { transform(m) }
                    strokeOpen(skel)
                }
                8 -> {
                    val urx = cornerRx * 0.90f
                    val ury = bowlRy * 0.86f
                    val lry = bowlRy * 0.96f
                    val body = ringOuter(6.5f, 5f, 26.5f, 62f, urx, ury)
                    body.op(ringOuter(5f, 61f, 28f, 127f, cornerRx, lry), Path.Op.UNION)
                    ringInner(6.5f, 5f, 26.5f, 62f, urx, ury, Path.Direction.CW)?.let { body.op(it, Path.Op.DIFFERENCE) }
                    ringInner(5f, 61f, 28f, 127f, cornerRx, lry, Path.Direction.CW)?.let { body.op(it, Path.Op.DIFFERENCE) }
                    body
                }
                6, 9 -> {
                    val archDrop = mix((10.5f * aspect).coerceIn(5f, 18f), 37f)
                    val tailSkel = Path().apply {
                        moveTo(mix(27f, 25.5f), mix(27f, 21f))
                        lineTo(mix(27f, 25.5f), mix(5f + archDrop, 20f))
                        cubicTo(mix(27f, 23f), mix(5f + archDrop * 0.45f, 9f), 22.5f, 5f, 16.5f, 5f)
                        cubicTo(10f, 5f, 5f, 5f + archDrop * 0.45f, 5f, 5f + archDrop)
                        lineTo(5f, 92f)
                    }.apply { transform(m) }
                    val tailOut = strokeOpen(tailSkel)
                    val body = ringOuter(5f, 56f, 28f, 127f, cornerRx, bowlRy)
                    body.op(tailOut, Path.Op.UNION)
                    ringInner(5f, 56f, 28f, 127f, cornerRx, bowlRy, Path.Direction.CW)?.let {
                        body.op(it, Path.Op.DIFFERENCE)
                    }
                    if (digit == 9) {
                        val m9 = Matrix().apply {
                            val cx = dx + (DIGIT_WIDTH / 2f) * scaleX
                            val cy = (DIGIT_HEIGHT / 2f) * scaleY
                            setScale(-1f, -1f, cx, cy)
                        }
                        body.transform(m9)
                    }
                    body
                }
                else -> {
                    val skeleton = buildSculptedDigit(digit, aspect, blend).apply { transform(m) }
                    strokeOpen(skeleton)
                }
            }
            normalizeHeight(digitPath)
            result.addPath(digitPath)
            glassMasks?.add(digitPath.apply { fillType = result.fillType })
            x += DIGIT_WIDTH + tracking - if (digit == 1) narrow else 0f
        }
    }
    if (blend > 0f) {
        // Centre the visible ink, including the asymmetric flag on 1.
        val ink = RectF()
        result.computeBounds(ink, true)
        val shift = (width * 0.5f - ink.centerX()) * blend
        result.offset(shift, 0f)
        glassMasks?.forEach { it.offset(shift, 0f) }
    }
    return result
}

/**
 * Скульптурные кубические кривые Безье для открытых цифр 2, 3, 4, 5, 7 (в стиле SF Pro / SF Rounded).
 */
private fun buildSculptedDigit(digit: Int, aspect: Float, blend: Float): Path = Path().apply {
    fun mix(tall: Float, short: Float) = tall + blend * (short - tall)
    when (digit) {
        2 -> {
            // Плавная верхняя дуга и элегантная S-кривая к основанию
            val radius = (11f * aspect).coerceIn(5f, 18f)
            moveTo(5.5f, mix(30f, 32f))
            lineTo(5.5f, mix(5f + radius, 32f))
            cubicTo(mix(5.5f, 6.2f), mix(5f + radius * 0.45f, 16f), 10.5f, 5f, 16.8f, 5f)
            cubicTo(23.5f, 5f, 27.8f, mix(5f + radius * 0.45f, 17f), 27.8f, mix(5f + radius, 35f))
            lineTo(27.8f, mix(31f, 35f))
            cubicTo(27.8f, mix(57f, 63f), mix(5.5f, 12f), mix(90f, 94f), 5.5f, mix(116f, 127f))
            lineTo(5.5f, 127f)
            lineTo(28.2f, 127f)
        }
        3 -> {
            val radius = mix((11f * aspect).coerceIn(5f, 18f), 28f)
            moveTo(6f, mix(27f, 33f))
            lineTo(6f, 5f + radius)
            cubicTo(6f, 5f + radius * 0.45f, 10.5f, 5f, 16.5f, 5f)
            cubicTo(22.5f, 5f, 27f, 5f + radius * 0.45f, 27f, 5f + radius)
            lineTo(27f, 62f - radius)
            cubicTo(27f, 62f - radius * 0.4f, 22f, 62f, 15f, 62f)
            cubicTo(22f, 62f, 28f, 62f + radius * 0.4f, 28f, 62f + radius)
            lineTo(28f, 127f - radius)
            cubicTo(28f, 127f - radius * 0.45f, 23f, 127f, 16.5f, 127f)
            cubicTo(10f, 127f, 5f, 127f - radius * 0.45f, 5f, 127f - radius)
            lineTo(5f, mix(101f, 98f))
        }
        4 -> {
            // Чистая открытая «4» со сбалансированным треугольником
            moveTo(mix(22.8f, 23.8f), 5f)
            lineTo(mix(22.8f, 23.8f), 127f)
            moveTo(mix(21.8f, 23.8f), mix(6.5f, 5f))
            lineTo(mix(5f, 3.8f), mix(86f, 90f))
            lineTo(mix(28.5f, 29f), mix(86f, 90f))
        }
        5 -> {
            val radius = mix((11f * aspect).coerceIn(5f, 18f), 33f)
            moveTo(27f, 5f)
            lineTo(7f, 5f)
            lineTo(6f, 59f)
            cubicTo(8f, 53f, 12f, 52f, 17f, 52f)
            cubicTo(23.5f, 52f, 28f, 52f + radius * 0.45f, 28f, 52f + radius)
            lineTo(28f, 127f - radius)
            cubicTo(28f, 127f - radius * 0.45f, 23f, 127f, 16.5f, 127f)
            cubicTo(10f, 127f, 5f, 127f - radius * 0.45f, 5f, 127f - radius)
            lineTo(5f, mix(105f, 94f))
        }
        7 -> {
            // Уверенная верхняя перекладина и лёгкий изящный изгиб диагонали
            moveTo(4.8f, 5f)
            lineTo(28.2f, 5f)
            cubicTo(mix(28.2f, 21f), mix(20f, 43f), mix(16.5f, 14f), 74f, mix(11.5f, 9f), 127f)
        }
    }
}
