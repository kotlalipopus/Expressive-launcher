package com.example.expressivelauncher

import com.example.expressivelauncher.data.*
import org.junit.Assert.*
import org.junit.Test

class PluginRulesTest {
    @Test fun noSilentReplacement() {
        assertEquals("Clock (3)", uniquePluginName(" Clock ", listOf("clock", "Clock (2)")))
    }

    @Test fun onlyRelativeAssetNames() {
        assertTrue(validPluginPath("images/example.png"))
        for (invalid in listOf("", "/root", "dir/../out", "./item", "a//b", "C:/file", "a\\b", "dir/")) {
            assertFalse(invalid, validPluginPath(invalid))
        }
    }

    @Test fun onlyDeclaredGrantsAndDenialWins() {
        val audio = setOf("audio")
        assertTrue(permissionAllowed("audio", audio, audio, emptySet()))
        assertFalse(permissionAllowed("audio", emptySet(), audio, emptySet()))
        assertFalse(permissionAllowed("audio", audio, emptySet(), emptySet()))
        assertFalse(permissionAllowed("audio", audio, audio, audio))
    }
}
