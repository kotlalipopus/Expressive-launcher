package com.example.expressivelauncher

import android.content.Context
import android.content.ContextWrapper
import com.example.expressivelauncher.data.AiButtonPlacement
import com.example.expressivelauncher.data.ClockStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.expressivelauncher.data.GestureAction
import com.example.expressivelauncher.data.IconShape
import com.example.expressivelauncher.data.LauncherStyle
import com.example.expressivelauncher.data.withIconShape
import com.example.expressivelauncher.data.SettingsStore
import com.example.expressivelauncher.data.withDoubleTapApp
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DoubleTapAppPersistenceTest {
    private val appContext = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefsName = "double_tap_test_${UUID.randomUUID()}"
    private val profile = object : ContextWrapper(appContext) {
        override fun getSharedPreferences(name: String?, mode: Int) =
            appContext.getSharedPreferences(prefsName, mode)
    }
    private val appKey = "example.app/example.app.MainActivity#0"

    @After fun deleteFixture() {
        appContext.deleteSharedPreferences(prefsName)
    }

    @Test fun bottomNotificationsOnlyByDefaultOnFreshProfiles() {
        assertEquals(1f, SettingsStore(profile).state.value.lockScreen.notificationsPosition, 0f)
        val prefs = profile.getSharedPreferences("settings", 0)
        prefs.edit().putInt("columns", 5).commit()
        assertEquals(0f, SettingsStore(profile).state.value.lockScreen.notificationsPosition, 0f)
        prefs.edit().putFloat("lockNotifPos", 0.42f).commit()
        assertEquals(0.42f, SettingsStore(profile).state.value.lockScreen.notificationsPosition, 0f)
    }

    @Test fun newPhoneGridDoesNotChangeSavedOrTabletLayouts() {
        val store = SettingsStore(profile)
        val tablet = profile.resources.configuration.smallestScreenWidthDp >= 600
        val defaults = store.state.value
        assertEquals(if (tablet) 6 else 4, defaults.columns)
        assertEquals(if (tablet) 7 else 4, defaults.dockCount)
        assertEquals(if (tablet) 5 else 6, defaults.rows)
        store.update { it.copy(columns = 5, dockCount = 5) }
        val old = SettingsStore(profile).state.value
        assertEquals(5, old.columns)
        assertEquals(5, old.dockCount)
    }

    @Test fun newGlassDefaultsAndOldProfilesAreIndependent() {
        val store = SettingsStore(profile)
        val fresh = store.state.value
        assertEquals("IOS", fresh.glassIconShape.name)
        assertTrue(fresh.glassDockAuto)
        store.update { it.copy(dockRadius = 41) }
        val backup = store.exportJson()
        assertTrue(SettingsStore(profile).state.value.glassDockAuto)
        val legacy = JSONObject(backup.toString()).apply {
            remove("glassDockAuto")
            getJSONObject("glassIconShape").put("s", "CONTINUOUS")
        }
        assertTrue(store.importJson(legacy))
        val old = SettingsStore(profile).state.value
        assertFalse(old.glassDockAuto)
        assertEquals(41, old.dockRadius)
        assertEquals("CONTINUOUS", old.glassIconShape.name)
        assertTrue(store.importJson(backup))
        assertEquals("IOS", store.state.value.glassIconShape.name)
        assertTrue(store.state.value.glassDockAuto)
    }

    @Test fun initialLayoutChangesSurviveImmediateOnboardingObserver() = runBlocking {
        val store = SettingsStore(profile)
        val observer = launch(Dispatchers.Unconfined) {
            store.state.first { it.onboardingVersion > 0 }
            store.update { it.copy(clockStyle = ClockStyle.OFF, aiButtonPlacement = AiButtonPlacement.HIDDEN) }
        }
        store.update { it.copy(style = LauncherStyle.LIQUID_GLASS, onboardingVersion = 1) }
        observer.join()
        val saved = SettingsStore(profile).state.value
        assertEquals(1, saved.onboardingVersion)
        assertEquals(ClockStyle.OFF, saved.clockStyle)
        assertEquals(AiButtonPlacement.HIDDEN, saved.aiButtonPlacement)
    }

    @Test fun glassUpgradeAndLegacyRestoreKeepStrengthAndSizes() {
        val store = SettingsStore(profile)
        assertTrue(store.state.value.glassReferenceLayout)
        store.update { it.copy(glassDockHeight = 111) }
        assertEquals(111, SettingsStore(profile).state.value.glassDockHeight)
        val old = store.exportJson().apply {
            remove("glassReferenceLayout")
            remove("glassDockHeight")
            getJSONObject("glassHighlightStrength").put("f", 0.4)
            getJSONObject("dockHeight").put("i", 79)
            getJSONObject("dockCount").put("i", 5)
        }
        assertTrue(store.importJson(old))
        val reloaded = SettingsStore(profile).state.value
        assertFalse(reloaded.glassReferenceLayout)
        assertNull(reloaded.glassDockHeight)
        assertEquals(0.4f, reloaded.glassHighlightStrength, 0.0001f)
        assertEquals(79, reloaded.dockHeight)
        assertEquals(5, reloaded.dockCount)
    }

    @Test fun glassShapesSurviveRepeatedChangesAndReloads() {
        val original = SettingsStore(profile).state.value
        for (shape in listOf(IconShape.CONTINUOUS, IconShape.SQUIRCLE, IconShape.IOS, IconShape.SQUIRCLE)) {
            SettingsStore(profile).update { it.withIconShape(LauncherStyle.LIQUID_GLASS, shape) }
            val saved = SettingsStore(profile).state.value
            assertEquals(shape, saved.glassIconShape)
            assertEquals(original.iconShape, saved.iconShape)
            assertEquals(original.liteIconShape, saved.liteIconShape)
        }
    }

    @Test fun exactSelectedActivitySurvivesReloadAndBackup() {
        val store = SettingsStore(profile)
        assertEquals(GestureAction.LOCK, store.state.value.doubleTap)
        store.update { it.withDoubleTapApp(appKey) }
        val fresh = SettingsStore(profile)
        assertEquals(GestureAction.OPEN_APP, fresh.state.value.doubleTap)
        assertEquals(appKey, fresh.state.value.doubleTapAppKey)
        val backup = fresh.exportJson()
        assertTrue(fresh.importJson(JSONObject().put("doubleTap", JSONObject().put("s", "LOCK"))))
        assertNull(fresh.state.value.doubleTapAppKey)
        assertTrue(fresh.importJson(backup))
        assertEquals(GestureAction.OPEN_APP, fresh.state.value.doubleTap)
        assertEquals(appKey, fresh.state.value.doubleTapAppKey)
    }
}
