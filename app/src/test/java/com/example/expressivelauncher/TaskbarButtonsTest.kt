package com.example.expressivelauncher

import com.example.expressivelauncher.data.*
import org.junit.Assert.*
import org.junit.Test

class TaskbarButtonsTest {
    @Test fun defaultsFollowThemeAndKeepShortcutsSeparateFromSidebar() {
        val b = TaskbarButtons.decode(null)
        assertTrue(b.grouped(true))
        assertFalse(b.grouped(false))
        assertEquals(BarSlot.APPS, b.slots(true).first())
        assertEquals(BarSlot.SEARCH, b.slots(false)[1])
        assertFalse(BarSlot.SIDEBAR in b.visible(true, false))
        assertTrue(BarSlot.SIDEBAR in b.visible(true, true))
    }

    @Test fun movingAndHidingRoundTripWithStyle() {
        val b = TaskbarButtons(style = BarStyle.CIRCLES).move(true, BarSlot.SEARCH, 0)
            .visibility(BarSlot.SEARCH, false)
        val restored = TaskbarButtons.decode(b.encode())
        assertEquals(b, restored)
        assertFalse(BarSlot.SEARCH in restored.visible(true, true))
        assertEquals(BarSlot.SEARCH, restored.visibility(BarSlot.SEARCH, true).visible(false, true).first())
    }

    @Test fun hidingAllToolsNeverRemovesApplications() {
        val b = BarSlot.entries.fold(TaskbarButtons()) { b, slot -> b.visibility(slot, false) }
        assertEquals(listOf(BarSlot.APPS), b.visible(true, true))
        assertEquals(listOf(BarSlot.APPS), b.visible(false, false))
        assertEquals(BarSlot.entries, TaskbarButtons.decode("??|SPLIT,SPLIT|APPS").visible(false, true))
    }
}
