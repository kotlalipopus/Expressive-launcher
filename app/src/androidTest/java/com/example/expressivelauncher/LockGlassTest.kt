package com.example.expressivelauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import com.example.expressivelauncher.ui.home.LockWidgetStrip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.performClick
import com.example.expressivelauncher.ui.home.collapseLockWidgets
import com.example.expressivelauncher.ui.home.lockWidgetHeight
import com.example.expressivelauncher.data.LockAppWidget
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.example.expressivelauncher.data.LauncherStyle
import com.example.expressivelauncher.data.LockNotificationItem
import com.example.expressivelauncher.data.LockScreenOptions
import com.example.expressivelauncher.data.LockClockFace
import com.example.expressivelauncher.data.Settings
import com.example.expressivelauncher.ui.Fx
import com.example.expressivelauncher.ui.LocalFx
import com.example.expressivelauncher.ui.LocalHaptics
import com.example.expressivelauncher.ui.LocalHostView
import com.example.expressivelauncher.ui.LocalSettings
import com.example.expressivelauncher.ui.components.Haptics
import com.example.expressivelauncher.ui.home.LockScreenViewStage
import com.example.expressivelauncher.ui.home.tallClockPath
import com.example.expressivelauncher.ui.theme.LauncherTheme
import com.example.expressivelauncher.ui.theme.LauncherThemes
import com.example.expressivelauncher.ui.theme.LocalThemeSpec
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 33)
class LockGlassTest {
    @get:Rule val compose = createComposeRule()

    @Test fun wakeArrivingWhileHomeIsAbsentPlaysOnce() {
        val visible = mutableStateOf(true)
        val signal = androidx.compose.runtime.mutableIntStateOf(0)
        var plays = 0
        compose.setContent {
            val shown = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
            if (visible.value) {
                val fresh = com.example.expressivelauncher.ui.home.rememberFreshWake(signal.intValue, shown)
                androidx.compose.runtime.LaunchedEffect(signal.intValue) { if (fresh) plays++ }
            }
        }
        compose.runOnIdle { visible.value = false }
        compose.runOnIdle { signal.intValue++; visible.value = true }
        compose.runOnIdle { org.junit.Assert.assertEquals(1, plays); visible.value = false }
        compose.runOnIdle { visible.value = true }
        compose.runOnIdle { org.junit.Assert.assertEquals(1, plays); signal.intValue++ }
        compose.runOnIdle { org.junit.Assert.assertEquals(2, plays) }
    }

    @Test fun separateLensesKeepDigitHolesAndBothColonDots() {
        // Compare binary coverage. Skia uses different AA precision for a
        // full clock and an isolated small path, even with identical curves.
        val paint = Paint(0).apply { color = Color.WHITE; isAntiAlias = false }
        for (time in listOf("18:08", "06:49", "23:57", "12:00")) {
            val masks = mutableListOf<android.graphics.Path>()
            val path = tallClockPath(time, 480f, 520f, 1f, glassMasks = masks)
            org.junit.Assert.assertEquals(time, 6, masks.size)
            val expected = Bitmap.createBitmap(480, 520, Bitmap.Config.ARGB_8888)
            val actual = Bitmap.createBitmap(480, 520, Bitmap.Config.ARGB_8888)
            Canvas(expected).drawPath(path, paint)
            Canvas(actual).apply { masks.forEach { drawPath(it, paint) } }
            val a = IntArray(480 * 520)
            val b = IntArray(a.size)
            expected.getPixels(a, 0, 480, 0, 0, 480, 520)
            actual.getPixels(b, 0, 480, 0, 0, 480, 520)
            // Rasterizing contours separately can round a few edge pixels differently.
            val changed = a.indices.count { a[it] != b[it] }
            val interior = (481 until a.size - 481).count { i ->
                a[i] != b[i] && a[i] == a[i-1] && a[i] == a[i+1] && a[i] == a[i-480] && a[i] == a[i+480]
            }
            assertTrue("$time changed $changed pixels ($interior interior)", changed < 100 && interior == 0)
        }
    }

    @Test fun compactClockGlyphsFitAndKeepTheirCountersSeparate() {
        val samples = listOf("11:11", "19:14", "04:28", "8:08", "06:39", "23:57", "12:00")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val bitmap = Bitmap.createBitmap(1200, 170 * samples.size, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(26, 34, 54))
        val canvas = Canvas(bitmap)
        for ((row, time) in samples.withIndex()) {
            for (step in 0..10) {
                val p = step / 10f
                val masks = mutableListOf<android.graphics.Path>()
                val height = 560f - 430f * p
                val path = tallClockPath(time, 550f, height, 1f, glassMasks = masks, compression = p)
                val b = android.graphics.RectF()
                path.computeBounds(b, true)
                assertTrue("$time at $p, bounds $b", b.left >= -1f && b.top >= -1f &&
                    b.right <= 551f && b.bottom <= height + 1f)
                org.junit.Assert.assertEquals(time, time.length + 1, masks.size)
                for ((i, mask) in masks.withIndex()) {
                    assertTrue(!mask.isEmpty)
                    for (j in 0 until i) {
                        val overlap = android.graphics.Path(mask)
                        overlap.op(masks[j], android.graphics.Path.Op.INTERSECT)
                        assertTrue("$time at $p, overlapping masks $i and $j", overlap.isEmpty)
                    }
                }
            }
            for (newStyle in listOf(false, true)) {
                canvas.save()
                canvas.translate(if (newStyle) 625f else 25f, row * 170f + if (newStyle) 20f else 8f)
                canvas.drawPath(tallClockPath(time, 550f, if (newStyle) 130f else 157f, 1f,
                    compression = 1f, roundedCompact = newStyle), paint)
                canvas.restore()
            }
        }
        if (InstrumentationRegistry.getArguments().getString("saveLockShots") == "true") {
            InstrumentationRegistry.getInstrumentation().targetContext.openFileOutput("digits65.png", 0).use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        bitmap.recycle()
    }

    @Test fun clockRefractsWallpaperAndSaverCollapsesTheDeck() =
        exerciseDeck(LauncherStyle.LIQUID_GLASS, LockClockFace.LIQUID)

    @Test fun expressiveDeck() = exerciseDeck(LauncherStyle.EXPRESSIVE, LockClockFace.EXPRESSIVE)

    @Test fun liteDeck() = exerciseDeck(LauncherStyle.LITE, LockClockFace.BOLD)

    @Test fun twoWidgetsShareOneSlot() {
        val first = LockAppWidget(1, 112)
        val pair = listOf(first, LockAppWidget(2, 240))
        val widgets = mutableStateOf(listOf(first))
        compose.setContent {
            androidx.compose.foundation.layout.Column(Modifier.width(320.dp)) {
                LockWidgetStrip(widgets.value, Modifier.fillMaxWidth()) { w ->
                    androidx.compose.ui.viewinterop.AndroidView(
                        modifier = Modifier.fillMaxSize().testTag("widget" + w.id),
                        factory = { ctx ->
                            android.widget.TextView(ctx).apply {
                                gravity = android.view.Gravity.CENTER
                                text = if (w.id == 1) "Monday" else "18 °C"
                                setTextColor(Color.WHITE)
                                setBackgroundColor(if (w.id == 1) Color.rgb(53, 89, 143) else Color.rgb(44, 99, 102))
                            }
                        },
                    )
                }
                androidx.compose.material3.Text("Notifications")
            }
        }
        fun rect(id: Int) = compose.onNodeWithTag("widget$id").fetchSemanticsNode().boundsInRoot
        fun nextTop() = compose.onNodeWithText("Notifications").fetchSemanticsNode().boundsInRoot.top
        val original = rect(1)
        val y = nextTop()
        compose.runOnIdle { widgets.value = pair }
        val a = rect(1)
        val b = rect(2)
        assertTrue(a.right < b.left && a.left == original.left && b.right == original.right)
        assertTrue(kotlin.math.abs(a.width - b.width) <= 1f)
        assertTrue(a.top == b.top && a.height == original.height && b.height == a.height && nextTop() == y)
        org.junit.Assert.assertEquals(lockWidgetHeight(listOf(first), 360f), lockWidgetHeight(pair, 360f))
        if (InstrumentationRegistry.getArguments().getString("saveLockShots") == "true") {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            val shot = compose.onRoot().captureToImage().asAndroidBitmap()
            ctx.openFileOutput("row70.png", 0).use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        compose.runOnIdle { widgets.value = listOf(first) }
        org.junit.Assert.assertEquals(original, rect(1))
    }

    @Test fun widgetExitsWithoutResizingTheHost() {
        val widget = LockAppWidget(1, 112)
        org.junit.Assert.assertEquals(122f, lockWidgetHeight(listOf(widget), 360f))
        org.junit.Assert.assertEquals(104f, lockWidgetHeight(listOf(widget, widget.copy(id = 2)), 200f))
        org.junit.Assert.assertEquals(0f, lockWidgetHeight(emptyList(), 200f))
        val progress = mutableStateOf(0f)
        lateinit var native: android.widget.TextView
        compose.setContent {
            androidx.compose.foundation.layout.Column {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        android.widget.TextView(ctx).apply {
                            native = this
                            gravity = android.view.Gravity.CENTER
                            setBackgroundColor(Color.rgb(53, 89, 143))
                            setTextColor(Color.WHITE)
                            text = "Widget"
                        }
                    },
                    modifier = Modifier.fillMaxWidth().collapseLockWidgets { progress.value }.height(112.dp)
                )
                androidx.compose.material3.Text("After")
            }
        }
        fun bottom() = compose.onNodeWithText("After").fetchSemanticsNode().boundsInRoot.top
        val initial = bottom()
        val nativeHeight = compose.runOnIdle { native.height }
        assertTrue(nativeHeight > 0)
        compose.runOnIdle { progress.value = 0.30f }
        assertTrue(bottom() in (initial * 0.65f)..(initial * 0.95f))
        compose.runOnIdle { org.junit.Assert.assertEquals(nativeHeight, native.height); progress.value = 1f }
        assertTrue(bottom() < 1f)
        compose.runOnIdle { progress.value = 0f }
        org.junit.Assert.assertEquals(initial, bottom())
    }

    @Test fun groupedDeck() = exerciseDeck(LauncherStyle.LIQUID_GLASS, LockClockFace.LIQUID, grouped = true)

    private fun exerciseDeck(style: LauncherStyle, face: LockClockFace, grouped: Boolean = false) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val wall = Bitmap.createBitmap(480, 1080, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { color = Color.rgb(70, 113, 190); strokeWidth = 19f }
        wall.eraseColor(Color.rgb(22, 38, 76))
        Canvas(wall).apply {
            for (x in -600..500 step 50) drawLine(x.toFloat(), 0f, x + 540f, 1080f, paint)
        }
        val photo = wall.asImageBitmap()
        val cards = (1..18).map {
            val pkg = when {
                !grouped -> if (it == 1) context.packageName else "test.app$it"
                it == 2 -> "com.android.settings"
                else -> context.packageName
            }
            LockNotificationItem(it.toString(), pkg, "Message $it", "Hello", System.currentTimeMillis(), null,
                if (grouped && it == 4) android.os.UserHandle.getUserHandleForUid(1000000) else null)
        }
        val count = mutableStateOf(if (grouped) cards.size else 3)
        var unlocks = 0
        val settings = mutableStateOf(Settings(style = style, glassFluidity = if (style == LauncherStyle.LIQUID_GLASS) 0.3f else 1.5f))
        val fx = mutableStateOf(Fx())
        val haptics = Haptics(context) { settings.value }
        compose.setContent {
            val theme = LauncherThemes.of(style)
            LauncherTheme(settings.value, fx.value, theme) {
                CompositionLocalProvider(
                    LocalSettings provides settings.value, LocalFx provides fx.value, LocalThemeSpec provides theme,
                    LocalHostView provides LocalView.current, LocalHaptics provides haptics,
                ) {
                    LockScreenViewStage(
                        onWallLight = { _, _ -> }, options = LockScreenOptions(face = face), wallImage = photo,
                        lockVideo = null, videoRevision = 0, notifications = cards.take(count.value), accent = MaterialTheme.colorScheme.primary,
                        onUnlock = { unlocks++ }, authenticating = false, onLongPress = null, onEditClock = null,
                    )
                }
            }
        }
        fun capture(name: String): Bitmap {
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            if (InstrumentationRegistry.getArguments().getString("saveLockShots") == "true") {
                val prefix = if (style == LauncherStyle.LIQUID_GLASS) "" else style.name
                context.openFileOutput("$prefix$name.png", 0).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            // Retain only the sampled pixels between captures on memory-limited test devices.
            val sample = Bitmap.createScaledBitmap(bitmap, bitmap.width / 3, bitmap.height / 3, true)
            bitmap.recycle()
            if (sample.config != Bitmap.Config.HARDWARE) return sample
            return sample.copy(Bitmap.Config.ARGB_8888, false).also { sample.recycle() }
        }
        compose.onNodeWithText("Message 1").assertIsDisplayed()
        if (grouped) {
            compose.onNodeWithText("+17").assertIsDisplayed()
            compose.onNodeWithText("Message 1").performClick()
            capture("groups67")
            compose.onNodeWithText("16").assertIsDisplayed()
            compose.onNodeWithText("Message 2").assertIsDisplayed()
            compose.onNodeWithText("Message 4").assertIsDisplayed()
            compose.onNodeWithText("Message 3").assertDoesNotExist()
            compose.onNodeWithText("Message 1").performClick()
            compose.onNodeWithText("Message 3").assertIsDisplayed()
            capture("unfold67")
            compose.onNodeWithContentDescription(context.getString(R.string.lock_group_collapse)).performClick()
            compose.onNodeWithText("Message 3").assertDoesNotExist()
            compose.onNodeWithText("Message 2").assertIsDisplayed()
            org.junit.Assert.assertEquals(0, unlocks)
            return
        }
        if (style == LauncherStyle.LIQUID_GLASS) {
            val low = capture("low56")
            val title = compose.onNodeWithText("Message 1").fetchSemanticsNode().boundsInRoot
            compose.runOnIdle { settings.value = settings.value.copy(glassFluidity = 1.5f) }
            val normal = capture("normal56")
            compose.runOnIdle { settings.value = settings.value.copy(glassFluidity = 3f) }
            val high = capture("high56")
            fun checkLens(label: String, from: Bitmap, to: Bitmap, top: Int, bottom: Int) {
                var changed = 0
                for (y in top until bottom) {
                    for (x in 0 until to.width) {
                        val difference = Color.blue(to.getPixel(x, y)) - Color.blue(from.getPixel(x, y))
                        if (kotlin.math.abs(difference) > 15) changed++
                    }
                }
                assertTrue("No optical change in $label", changed > to.width * (bottom - top) / 500)
            }
            for ((from, to) in listOf(low to normal, normal to high)) {
                checkLens("clock", from, to, high.height / 9, high.height / 3)
                checkLens("notification", from, to, title.top.toInt() / 3, title.bottom.toInt() / 3)
                checkLens("quick controls", from, to, high.height * 4 / 5, high.height)
            }
            compose.runOnIdle { fx.value = Fx(powerSave = true, lite = true, blur = false) }
            compose.onNodeWithText("+2").assertIsDisplayed()
            compose.onNodeWithText("Message 2").assertDoesNotExist()
            capture("saver56")
        } else {
            compose.runOnIdle { fx.value = Fx(lite = style == LauncherStyle.LITE) }
            compose.onNodeWithText("+2").assertIsDisplayed()
            capture("normal56")
        }
        val sensor = compose.onNodeWithContentDescription(context.getString(R.string.lock_system_authenticate))
        sensor.assertIsDisplayed()
        val root = compose.onRoot()
        val h = root.fetchSemanticsNode().boundsInRoot.height
        val start = compose.onNodeWithText("Message 1").fetchSemanticsNode().boundsInRoot.center
        assertTrue("Collapsed card should sit above the sensor", start.y > h * 0.6f &&
            start.y < sensor.fetchSemanticsNode().boundsInRoot.top)
        compose.runOnIdle { fx.value = Fx(lite = style == LauncherStyle.LITE); count.value = cards.size }
        compose.waitForIdle()
        root.performTouchInput {
            down(start)
            moveTo(start - Offset(0f, h * 0.04f), 48L)
            moveTo(start - Offset(0f, h * 0.15f), 80L)
        }
        capture("half63")
        root.performTouchInput {
            moveTo(start - Offset(0f, h * 0.32f), 100L)
            up()
        }
        compose.onNodeWithText("Message 2").assertIsDisplayed()
        sensor.assertIsNotDisplayed()
        capture("open63")
        val expandedY = compose.onNodeWithText("Message 1").fetchSemanticsNode().boundsInRoot.center.y
        assertTrue("Expanded cards should move up", expandedY < start.y - h * 0.15f)
        root.performTouchInput {
            swipe(Offset(center.x, h * 0.68f), Offset(center.x, h * 0.27f), 620)
        }
        capture("scroll63")
        compose.onNodeWithText("Message 1").assertIsNotDisplayed()
        for (i in 1..3) {
            root.performTouchInput {
                // Start within the list even after the clock has returned.
                swipe(Offset(center.x, h * 0.42f), Offset(center.x, h * 0.79f), 480)
            }
            compose.waitForIdle()
            if (InstrumentationRegistry.getArguments().getString("saveLockShots") == "true") capture("back63$i")
            if (runCatching { sensor.assertIsDisplayed() }.isSuccess) break
        }
        sensor.assertIsDisplayed()
        compose.onNodeWithText("Message 1").assertIsDisplayed()
        compose.onNodeWithText("Message 2").assertDoesNotExist()
        assertTrue("Scrolling must not unlock", unlocks == 0)
    }
}
