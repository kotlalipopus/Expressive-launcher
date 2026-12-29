package com.example.expressivelauncher

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.expressivelauncher.data.*
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PluginPlatformTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefix = UUID.randomUUID().toString()
    private val profile = object : ContextWrapper(app) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String?, mode: Int) = app.getSharedPreferences(prefix + name, mode)
    }
    private val store = DesktopPlugins(profile)
    private val js = "// @name Clock\n// @permissions system\n// @requires sdk>=3\nvoid 0;"

    @After fun cleanup() {
        store.current().forEach { store.remove(it.id) }
        app.deleteSharedPreferences(prefix + "desktop_plugin")
        app.deleteSharedPreferences(prefix + "plugin_storage")
    }

    @Test fun duplicateNamesDoNotInheritAccess() {
        val one = store.install("clock.js", js.byteInputStream())
        assertFalse(one.enabled)
        store.setPermissionMode(one.id, "system", "allow")
        store.setPermissionMode(one.id, "apps", "allow")
        val two = store.install("second.js", js.byteInputStream())
        assertNotEquals(one.id, two.id)
        assertEquals("Clock (2)", two.name)
        assertEquals(setOf("system"), store.current().first().granted)
        assertTrue(two.granted.isEmpty())
    }

    @Test fun restoreDoesNotReplaceOrGrant() {
        val original = store.install("clock.js", js.byteInputStream())
        assertTrue(original.granted.isEmpty())
        store.setPermissionMode(original.id, "system", "allow")
        store.linkSource(original.id, "content://example/source", 42)
        store.setHotReload(original.id, true)
        val storage = PluginStorage(profile)
        assertTrue(storage.set(original.id, "key", "saved"))
        PluginAssets.write(profile, original.id, mapOf("note.txt" to "ok".toByteArray()))
        val out = ByteArrayOutputStream()
        PluginBackup.export(profile, store, out)
        assertEquals(1, PluginBackup.restore(profile, store, out.toByteArray().inputStream()))
        val list = store.current()
        assertEquals(2, list.size)
        val restored = list.last()
        assertFalse(restored.enabled || restored.hotReload || restored.interactive)
        assertTrue(restored.sourceUri.isEmpty() && restored.granted.isEmpty())
        assertNotEquals(original.id, restored.id)
        assertEquals("saved", storage.get(restored.id, "key"))
        assertEquals("ok", PluginAssets.read(profile, restored.id, "note.txt")?.decodeToString())
        assertTrue(list.first().systemAccess)
    }

    @Test fun hotReloadResetsAccessButPreservesState() {
        val one = store.install("clock.js", js.byteInputStream())
        store.setPermissionMode(one.id, "system", "allow")
        store.setEnabled(one.id, true)
        store.setHotReload(one.id, true)
        val data = PluginStorage(profile)
        data.set(one.id, "key", "hello")
        store.installPackage("clock.js", (js + " void 1;").byteInputStream(), targetId = one.id)
        val updated = store.current().single()
        assertTrue(updated.granted.isEmpty())
        assertEquals("hello", data.get(updated.id, "key"))
        store.rollback(updated.id)
        assertEquals(js, store.current().single().script)
        assertFalse(store.current().single().hotReload)
    }

    @Test fun packagesDependenciesAndInvalidPaths() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("main.js"))
            zip.write(js.toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("assets/../file"))
            zip.write(byteArrayOf(1))
            zip.closeEntry()
        }
        assertTrue(runCatching { store.install("bad.zip", out.toByteArray().inputStream()) }.isFailure)
        assertTrue(store.current().isEmpty())
        val one = store.install("clock.js", js.byteInputStream())
        assertTrue(PluginDeps.check(profile, one, store.current()).isEmpty())
        assertTrue(PluginDeps.check(profile, one.copy(requires = "sdk>=999"), store.current()).isNotEmpty())
        val copy = store.install("test.zip", PluginPackage.exportZip(profile, one).inputStream())
        assertEquals(js.trim(), copy.script.trim())
        assertEquals(one.requested, copy.requested)
    }

    @Test fun editorRequiresConsentAndNoBundledWidgets() {
        assertTrue(app.assets.list("plugins").orEmpty().isEmpty())
        val spec = """{"layers":[{"type":"button","action":"torch"}]}"""
        val saved = store.saveDeclarative("Light", spec, 120, null)
        assertTrue("torch" in saved.requested && saved.granted.isEmpty())
        assertEquals(15, PluginPerf.fpsCap(15, false, 0, 0))
        assertTrue(PluginPerf.fpsCap(60, true, 0, 0) <= 20)
        assertFalse(TabletPrefs.active(599))
        assertTrue(TabletPrefs.active(600))
    }
}
