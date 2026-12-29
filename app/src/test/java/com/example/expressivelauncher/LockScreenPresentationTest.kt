package com.example.expressivelauncher

import com.example.expressivelauncher.data.LockScreenOptions
import com.example.expressivelauncher.data.LockUnlockStyle
import com.example.expressivelauncher.data.forLockScreenPresentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class LockScreenPresentationTest {
    @Test
    fun liveViewWithoutCredentialHasNoUnlockButton() {
        for (style in LockUnlockStyle.entries) {
            val saved = LockScreenOptions(enabled = true, unlockStyle = style, fingerprintSize = 1.4f)
            val actual = saved.forLockScreenPresentation(deviceSecure = false, isPreview = false)
            val expected = if (style.hasButton) LockUnlockStyle.SWIPE_ONLY else style
            assertEquals(saved.copy(unlockStyle = expected), actual)
            assertFalse(actual.unlockStyle.hasButton)
            assertEquals(style, saved.unlockStyle)
        }
    }

    @Test
    fun secureLiveViewKeepsEveryConfiguredStyle() {
        for (style in LockUnlockStyle.entries) {
            val saved = LockScreenOptions(enabled = true, unlockStyle = style)
            assertSame(saved, saved.forLockScreenPresentation(deviceSecure = true, isPreview = false))
        }
    }

    @Test
    fun previewKeepsEveryConfiguredStyleRegardlessOfDeviceCredential() {
        for (style in LockUnlockStyle.entries) {
            val saved = LockScreenOptions(enabled = true, unlockStyle = style)
            for (secure in listOf(false, true)) {
                assertSame(saved, saved.forLockScreenPresentation(deviceSecure = secure, isPreview = true))
            }
        }
    }

    @Test
    fun enablingADeviceCredentialRestoresTheSavedStyleWithoutMigration() {
        val saved = LockScreenOptions(enabled = true, unlockStyle = LockUnlockStyle.FINGERPRINT, fingerprintOffsetY = 36f)
        assertEquals(LockUnlockStyle.SWIPE_ONLY, saved.forLockScreenPresentation(false, false).unlockStyle)
        assertSame(saved, saved.forLockScreenPresentation(true, false))
    }
}
