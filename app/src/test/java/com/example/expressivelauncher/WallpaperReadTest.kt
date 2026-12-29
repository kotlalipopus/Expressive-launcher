package com.example.expressivelauncher

import com.example.expressivelauncher.ui.components.readStaticWallpaper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WallpaperReadTest {
    @Test fun staticImageBecomesAvailableAfterUpdate() = runBlocking {
        var calls = 0
        val waits = mutableListOf<Long>()
        val image = readStaticWallpaper({ false }, {
            when (++calls) {
                1 -> throw IllegalStateException()
                2 -> null
                else -> "ready"
            }
        }, { waits.add(it) })
        assertEquals("ready", image)
        assertEquals(listOf(300L, 1200L), waits)
    }

    @Test fun stopWhenWallpaperBecomesLive() = runBlocking {
        var calls = 0
        assertNull(readStaticWallpaper<String>({ calls > 0 }, { calls++; null }, {}))
        assertEquals(1, calls)
        assertNull(readStaticWallpaper<String>({ true }, { error("Live wallpaper read") }, { error("Retry") }))
    }

    @Test fun noRetryOnDeniedAccessOrSuccess() = runBlocking {
        assertNull(readStaticWallpaper<String>({ false }, { throw SecurityException() }, { error("Retry") }))
        assertEquals("image", readStaticWallpaper({ false }, { "image" }, { error("Retry") }))
    }

    @Test fun missingImageIsBounded() = runBlocking {
        var calls = 0
        var misses = 0
        assertNull(readStaticWallpaper<String>({ false }, { calls++; null }, {}, { misses++ }))
        assertEquals(3, calls)
        assertEquals(1, misses)
    }
}
