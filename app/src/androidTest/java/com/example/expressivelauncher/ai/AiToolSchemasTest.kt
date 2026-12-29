package com.example.expressivelauncher.ai

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AiToolSchemasTest {

    private fun JSONArray.toStrings(): Set<String> = buildSet {
        for (i in 0 until length()) add(optString(i))
    }

    private fun toolMap(): Map<String, JSONObject> {
        val arr = AiToolSchemas.openAiTools()
        return buildMap {
            for (i in 0 until arr.length()) {
                val fn = arr.getJSONObject(i).getJSONObject("function")
                put(fn.getString("name"), fn.getJSONObject("parameters").getJSONObject("properties"))
            }
        }
    }

    @Test
    fun exposesNewToolsAndAllThreeProviderSchemas() {
        assertTrue("configure_power_saver" in AiToolSchemas.validNames)
        assertTrue("configure_tablet" in AiToolSchemas.validNames)

        val openAi = AiToolSchemas.openAiTools().length()
        val gemini = AiToolSchemas.geminiTools().getJSONObject(0).getJSONArray("functionDeclarations").length()
        val anthropic = AiToolSchemas.anthropicTools().length()
        assertTrue(openAi == AiToolSchemas.validNames.size)
        assertTrue(gemini == openAi)
        assertTrue(anthropic == openAi)
    }

    @Test
    fun exposesNewSettingsParameters() {
        val tools = toolMap()

        val icons = tools.getValue("configure_icons")
        assertTrue("IOS" in icons.getJSONObject("shape").getJSONArray("enum").toStrings())
        assertTrue(icons.has("home_scale"))
        assertTrue(icons.has("dock_scale"))
        assertTrue(icons.has("drawer_scale"))
        assertTrue(icons.has("icon_pack"))
        assertTrue(icons.has("icon_theme_mask"))

        val dock = tools.getValue("configure_dock")
        assertTrue(dock.has("glass_dock_auto"))

        val fonts = tools.getValue("configure_fonts")
        val fontEnum = fonts.getJSONObject("font").getJSONArray("enum").toStrings()
        assertTrue("ROUNDED" in fontEnum)
        assertTrue("INTER" in fontEnum)

        val effects = tools.getValue("configure_effects")
        assertTrue(effects.has("glass_fluidity"))
        assertTrue(effects.has("glass_highlight_strength"))
        assertTrue(effects.has("home_open_anim"))
        assertTrue(effects.has("unlock_ripple_origin"))
        assertTrue(effects.has("adaptive_motion"))

        val clockSearch = tools.getValue("configure_clock_and_search")
        assertTrue(clockSearch.has("home_menu_style"))

        val drawer = tools.getValue("configure_drawer")
        assertTrue(drawer.has("show_work_tabs"))

        val gestures = tools.getValue("configure_gestures")
        assertTrue("OPEN_APP" in gestures.getJSONObject("double_tap").getJSONArray("enum").toStrings())
        assertTrue(gestures.has("double_tap_app"))

        val lock = tools.getValue("configure_lockscreen")
        assertTrue("SWIPE_ONLY" in lock.getJSONObject("unlock_style").getJSONArray("enum").toStrings())
        assertTrue(lock.has("unlock_shape"))
        assertTrue(lock.has("auto_auth_on_wake"))
        assertTrue(lock.has("fingerprint_size"))
        assertTrue(lock.has("fingerprint_offset_y"))
        assertTrue(lock.has("notifications_position"))
        assertTrue(lock.has("clock_width"))
        assertTrue(lock.has("clock_height"))
        assertTrue(lock.has("clock_depth"))
        assertTrue(lock.has("clock_roundness"))
        assertTrue(lock.has("clock_color_hex"))
        assertTrue(lock.has("clock_opacity"))
        assertTrue(lock.has("clock_blur"))
        assertTrue(lock.has("clear_video_wallpaper"))

        val power = tools.getValue("configure_power_saver")
        assertTrue(power.has("trigger"))
        assertTrue(power.has("motion"))
        assertTrue(power.has("simplify_graphics"))
        assertTrue(power.has("cap_refresh"))
        assertTrue(power.has("amoled"))
        assertTrue(power.has("pause_background"))
        assertTrue(power.has("adaptive_motion"))

        val tablet = tools.getValue("configure_tablet")
        assertTrue(tablet.has("mode"))
        assertTrue(tablet.has("taskbar"))
        assertTrue(tablet.has("button_style"))
        assertTrue(tablet.has("sidebar_side"))
        assertTrue(tablet.has("clear_floating_widgets"))

        val assistant = tools.getValue("configure_assistant")
        assertTrue(assistant.has("pro_model"))
        assertTrue(assistant.has("share_app_list"))

        val sysAction = tools.getValue("system_action")
        assertTrue("enter_free_layout" in sysAction.getJSONObject("action").getJSONArray("enum").toStrings())

        val openSettings = tools.getValue("open_android_settings")
        val sections = openSettings.getJSONObject("section").getJSONArray("enum").toStrings()
        assertTrue("launcher_tablet" in sections)
        assertTrue("launcher_power_saver" in sections)
        assertTrue("launcher_support" in sections)

        val prompt = AiToolSchemas.buildSystemPrompt("ru", JSONObject(), allowTools = true)
        assertTrue("love" in prompt && "proud" in prompt && "playful" in prompt && "calm" in prompt)
    }
}
