package com.example.expressivelauncher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.example.expressivelauncher.ui.home.FreePose
import org.junit.Assert.*
import org.junit.Test

class FreePoseTest {
    private val screen = Size(400f, 800f)
    private val tile = Rect(50f, 100f, 150f, 300f)

    @Test fun rotatedHitTargetMovesWithTheTile() {
        val p = FreePose().moved(tile, screen, tile.center, Offset(150f, 160f), 1f, 90f)
        assertTrue(p.contains(Offset(340f, 360f), tile, screen))
        assertFalse(p.contains(tile.center, tile, screen))
        assertFalse(p.contains(Offset(250f, 450f), tile, screen))
        assertEquals(200f, p.bounds(tile, screen).width, 0.001f)
    }

    @Test fun zoomAroundMovingFingerKeepsGrabPoint() {
        val pivot = Offset(110f, 220f)
        val pan = Offset(5f, 18f)
        val p = FreePose().moved(tile, screen, pivot, pan, 2f, -60f)
        assertTrue((p.inverse(pivot + pan, tile, screen) - pivot).getDistance() < 0.001f)
    }
}
