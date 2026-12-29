package com.example.expressivelauncher

import com.example.expressivelauncher.data.GlassLayout
import com.example.expressivelauncher.data.Settings
import com.example.expressivelauncher.data.boundedIconSide
import com.example.expressivelauncher.data.dockIconSide
import com.example.expressivelauncher.data.dockRowHeight
import com.example.expressivelauncher.data.effectiveDockIconScale
import com.example.expressivelauncher.data.effectiveDrawerIconScale
import com.example.expressivelauncher.data.effectiveHomeIconScale
import com.example.expressivelauncher.data.effectiveIconScale
import com.example.expressivelauncher.data.homeIconSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.geometry.Rect
import com.example.expressivelauncher.ui.home.squareFolderBounds
import com.example.expressivelauncher.ui.home.homeTileBounds
import androidx.compose.ui.unit.Density
import com.example.expressivelauncher.data.HomeItem
import com.example.expressivelauncher.data.ItemType
import com.example.expressivelauncher.data.glassPhoneSide

class IconSizingTest {
    @Test fun shortTabletRowsKeepSpaceBetweenCaptionsAndIcons() {
        for (caption in listOf(22.5f, 36.5f)) {
            val side = homeIconSide(164f, 86f, 1.3f, true, caption, 1.4f, 68f, tablet = true)
            assertSize(10f, 86f - side - caption)
            assertSize(86f - caption, homeIconSide(164f, 86f, 1.3f, true, caption, 1.4f, 68f))
        }
        assertSize(68f, homeIconSide(164f, 120f, 1f, true, 22.5f, glassSide = 68f, tablet = true))
        assertSize(29.925f, homeIconSide(164f, 99.9f, 1f, true, 60f, glassSide = 68f, tablet = true))
        assertSize(30.1f, homeIconSide(164f, 100.1f, 1f, true, 60f, glassSide = 68f, tablet = true))
        assertSize(24f, homeIconSide(164f, 52f, 1f, true, 20f, glassSide = 68f, tablet = true))
        assertSize(0f, homeIconSide(164f, 32f, 1f, true, 34f, glassSide = 68f, tablet = true))
    }

    @Test fun singleRowWidgetKeepsFullBannerHeightRegardlessOfAppCaptions() {
        val widget = HomeItem(id = "row", type = ItemType.WIDGET, page = 0, x = 0, y = 0, w = 2, h = 1)
        val s = Settings(showHomeLabels = true, glassPhoneIconDp = 76f, homeIconScale = 1f, labelLines = 1)
        val cell = Rect(42f, 220f, 540f, 504f)
        val bounds = homeTileBounds(cell, 249f, 284f, Density(2.625f), s, widget)
        assertSize(cell.center.y, bounds.center.y)
        assertSize(cell.center.x, bounds.center.x)
        assertSize(227.2f, bounds.height)
        assertSize(471.75f, bounds.width)
        val small = homeTileBounds(cell, 249f, 284f, Density(2.625f),
            s.copy(showHomeLabels = false, homeIconScale = 0.7f), widget)
        assertEquals(bounds, small)
    }

    @Test fun multiRowWidgetsStayCentredRegardlessOfAppLabelsAndIconScale() {
        for (rows in 2..3) for (labels in listOf(false, true)) for (scale in listOf(0.7f, 1.3f)) {
            val widget = HomeItem(id = "widget", type = ItemType.WIDGET, page = 0, x = 0, y = 0, w = 2, h = rows)
            val cell = Rect(25f, 47f, 209f, 47f + rows * 115f)
            val tile = homeTileBounds(cell, 92f, 115f, Density(1f),
                Settings(showHomeLabels = labels, homeIconScale = scale, labelLines = 2), widget)
            assertSize(cell.center.x, tile.center.x)
            assertSize(cell.center.y, tile.center.y)
            assertSize(2f, tile.top - cell.top)
            assertSize(2f, cell.bottom - tile.bottom)
            assertSize(2f, tile.left - cell.left)
        }
    }

    @Test fun stretchedFolderUsesTheFullSpanWhenItsCaptionIsHidden() {
        val folder = HomeItem(id = "two", type = ItemType.FOLDER, page = 1, x = 1, y = 3,
            w = 2, h = 1, children = listOf("first", "second"), folderLabel = false)
        val cell = Rect(25f, 47f, 209f, 162f)
        for (style in com.example.expressivelauncher.data.LauncherStyle.entries) {
            val settings = Settings(style = style, showHomeLabels = true)
            val bounds = homeTileBounds(cell, 92f, 115f, Density(1f), settings, folder)
            assertEquals(Rect(29f, 51f, 205f, 158f), bounds)
            val captioned = homeTileBounds(cell, 92f, 115f, Density(1f), settings, folder.copy(folderLabel = true))
            assertSize(bounds.height - 20f, captioned.height)
            val square = homeTileBounds(Rect(0f, 0f, 498f, 568f), 249f, 284f, Density(2.625f),
                settings.copy(glassPhoneIconDp = 76f, homeIconScale = 1f), folder.copy(h = 2))
            assertSize(483.5f, square.height)
            assertSize(284f, square.center.y)
            assertSize(249f, square.center.x)
            assertSize(square.width, square.height)
        }
    }

    @Test fun squareFolderMatchesBothRowsAndTheirCaptionBaseline() {
        for (pitch in listOf(94f, 102f, 110f)) for (label in listOf(0f, 19f, 30f)) {
            val cell = Rect(25f, 47f, 213f, 47f + 2f * pitch)
            val tile = squareFolderBounds(cell, pitch, 64f, label, 6f)
            val first = cell.top + (pitch - label - 64f) / 2f
            assertSize(first, tile.top)
            assertSize(first + pitch + 64f, tile.bottom)
            assertSize(tile.width, tile.height)
            assertSize(cell.center.x, tile.center.x)
        }
    }

    @Test fun veryTallGridSharesExcessSpaceBetweenBothRows() {
        val cell = Rect(0f, 0f, 160f, 300f)
        val tile = squareFolderBounds(cell, 150f, 60f, 20f, 6f)
        assertSize(148f, tile.width)
        assertSize(tile.width, tile.height)
        assertSize(140f, tile.center.y)
    }

    private fun assertSize(expected: Float, actual: Float) = assertEquals(expected, actual, 0.0001f)

    @Test fun glassReferenceCentersAndInsetsMatch42M() {
        val width = 402f
        val inset = GlassLayout.gridInset(width, false)
        val pitch = (width - 2 * inset) / 4
        assertSize(62f, inset + pitch / 2)
        assertSize(340f, inset + 3.5f * pitch)
        assertSize(64f, glassPhoneSide(402, true, false, reference = true)!!)
        val dock = width - 2 * GlassLayout.dockInset(width)
        val slotInset = GlassLayout.dockCellInset(width)
        val slot = (dock - 2 * slotInset) / 4
        assertSize(368f, dock)
        assertSize(103f, GlassLayout.dockHeight(width))
        assertSize(51f, slotInset + slot / 2)
        assertSize(317f, slotInset + 3.5f * slot)
        assertSize(17f, GlassLayout.bottomInset(24f, 17f))
        assertSize(48f, GlassLayout.bottomInset(48f, 17f))
        assertSize(113f, GlassLayout.gridInset(1210f, true))
        assertSize(68f, glassPhoneSide(1210, true, true, reference = true)!!)
        assertTrue(glassPhoneSide(402, false, false, reference = true) == null)
    }

    @Test fun glassPhoneSharesOnePhysicalSizeAcrossHomeAndDock() {
        for (width in listOf(320, 360, 393, 412, 430, 480)) {
            val side = glassPhoneSide(width, true, false)!!
            val slot = (width - 40f) / 4
            val row = dockRowHeight(1f, slot, 84f, side)
            val home = homeIconSide(width * 0.95f / 4, 110f, 1f, true, 20f, glassSide = side)
            assertSize(width * 0.16f, home)
            assertSize(home, dockIconSide(1f, slot, row, glassSide = side))
            assertSize(home * 0.8f, dockIconSide(0.8f, slot, row, glassSide = side))
            assertTrue(dockIconSide(1.3f, slot, row, 1.4f, side) <= slot - 8f)
        }
    }

    @Test fun glassPhoneLeavesOtherThemesAndTabletUnchanged() {
        assertTrue(glassPhoneSide(412, false, false) == null)
        assertTrue(glassPhoneSide(800, true, true) == null)
        assertSize(42f, homeIconSide(54f, 66f, 1.3f, true, 24f, 1.4f, 66f))
        assertSize(43f, dockIconSide(1f, 51f, 84f, glassSide = 66f))
    }

    @Test fun legacySizeIsTheDefaultForEverySurface() {
        val settings = Settings(iconScale = 1.15f)
        assertSize(1.15f, settings.effectiveHomeIconScale)
        assertSize(1.15f, settings.effectiveDockIconScale)
        assertSize(1.15f, settings.effectiveDrawerIconScale)
    }

    @Test fun changingOneSurfaceLeavesTheOthersAlone() {
        val settings = Settings(iconScale = 1.1f, homeIconScale = 0.8f, dockIconScale = 0.9f, drawerIconScale = 1.2f)
        val changeHome = settings.copy(homeIconScale = 1.3f)
        assertSize(1.3f, changeHome.effectiveHomeIconScale)
        assertSize(0.9f, changeHome.effectiveDockIconScale)
        assertSize(1.2f, changeHome.effectiveDrawerIconScale)
        assertSize(0.8f, settings.copy(dockIconScale = 1.3f).effectiveHomeIconScale)
        assertSize(0.9f, settings.copy(drawerIconScale = 0.7f).effectiveDockIconScale)
    }

    @Test fun unreadableOrOutOfRangeScaleIsSafe() {
        assertSize(1.1f, effectiveIconScale(1.1f, Float.NaN))
        assertSize(1f, effectiveIconScale(Float.NaN, null))
        assertSize(1.3f, effectiveIconScale(1f, 4f))
        assertSize(0.7f, effectiveIconScale(1f, 0.1f))
    }

    @Test fun personalSizeIsAppliedOnlyOnceAndBoundedByCell() {
        assertSize(56f, boundedIconSide(40f, 70f, 1.4f))
        assertSize(50f, boundedIconSide(40f, 50f, 1.4f))
        assertSize(24f, boundedIconSide(40f, 50f, 0.6f))
    }

    @Test fun denseDesktopStillHasRoomForLabelsWithEnlargedIcon() {
        val side = homeIconSide(48f, 64f, 1.3f, true, 28f, 1.4f)
        assertSize(36f, side)
        assertTrue(side + 28f <= 64f)
        assertTrue(side < 48f)
        assertTrue(homeIconSide(80f, 96f, 1f, true, 20f, 1.4f) > homeIconSide(80f, 96f, 1f, true, 20f))
    }

    @Test fun enlargedAppInDenseDockDoesNotOverflowOrChangeRowHeight() {
        val narrowHeight = dockRowHeight(1.3f, 46f, 84f)
        assertSize(84f, narrowHeight)
        assertSize(38f, dockIconSide(1.3f, 46f, narrowHeight, 1.4f))
        assertSize(38f, dockIconSide(1.3f, 46f, narrowHeight))
        val roomyHeight = dockRowHeight(1f, 75f, 84f)
        assertSize(67f, dockIconSide(1f, 75f, roomyHeight, 1.4f))
        assertSize(56f, dockIconSide(1f, 75f, roomyHeight))
    }
}
