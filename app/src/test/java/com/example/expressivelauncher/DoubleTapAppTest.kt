package com.example.expressivelauncher

import com.example.expressivelauncher.data.GestureAction
import com.example.expressivelauncher.data.Settings
import com.example.expressivelauncher.data.handleDoubleTapApp
import com.example.expressivelauncher.data.withBuiltInDoubleTapAction
import com.example.expressivelauncher.data.withDoubleTapApp
import org.junit.Assert.*
import org.junit.Test

class DoubleTapAppTest {
    private val appKey = "example.app/example.app.MainActivity#0"

    @Test fun defaultRemainsLockAndDoesNotUseCustomDispatch() {
        val settings = Settings()
        assertEquals(GestureAction.LOCK, settings.doubleTap)
        assertFalse(settings.handleDoubleTapApp(
            open = { error("Built-in gesture must not launch an app") },
            unavailable = { error("Built-in gesture must not show a missing-app notice") },
        ))
    }

    @Test fun selectionStoresExactComponentAndDoesNotChangeOtherGestures() {
        val old = Settings(swipeUp = GestureAction.SEARCH, swipeDown = GestureAction.RECENTS)
        val chosen = old.withDoubleTapApp(appKey)
        assertEquals(GestureAction.OPEN_APP, chosen.doubleTap)
        assertEquals(appKey, chosen.doubleTapAppKey)
        assertEquals(old.swipeUp, chosen.swipeUp)
        assertEquals(old.swipeDown, chosen.swipeDown)
        assertTrue(chosen.handleDoubleTapApp(
            open = { key -> assertEquals(appKey, key); true },
            unavailable = { error("Available app must not show a missing-app notice") },
        ))
    }

    @Test fun cancellingPickerRetainsCurrentActionAndSelection() {
        val old = Settings(doubleTap = GestureAction.SEARCH)
        assertSame(old, old.withDoubleTapApp(null))
        val chosen = old.withDoubleTapApp(appKey)
        assertSame(chosen, chosen.withDoubleTapApp(null))
    }

    @Test fun removedAppShowsNoticeAndDoesNotFallBackToLock() {
        val chosen = Settings().withDoubleTapApp(appKey)
        var notices = 0
        assertTrue(chosen.handleDoubleTapApp(open = { false }, unavailable = { notices++ }))
        assertEquals(1, notices)
        assertEquals(appKey, chosen.doubleTapAppKey)
    }

    @Test fun missingRestoredTargetIsNotLaunchedOrTreatedAsLock() {
        val restored = Settings(doubleTap = GestureAction.OPEN_APP)
        var notices = 0
        assertTrue(restored.handleDoubleTapApp(
            open = { error("No saved target") },
            unavailable = { notices++ },
        ))
        assertEquals(1, notices)
    }

    @Test fun choosingBuiltInActionDropsTheOldTarget() {
        val chosen = Settings().withDoubleTapApp(appKey)
        val updated = chosen.withBuiltInDoubleTapAction(GestureAction.LOCK)
        assertEquals(GestureAction.LOCK, updated.doubleTap)
        assertNull(updated.doubleTapAppKey)
    }
}
