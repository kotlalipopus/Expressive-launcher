package com.example.expressivelauncher.data

import android.app.KeyguardManager
import android.content.Context

/** Android distinguishes configured credentials from the currently displayed keyguard. */
internal fun readLockDeviceSecure(context: Context): Boolean = runCatching {
    // isDeviceSecure is available since API 23 (launcher minSdk is 27).
    context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure ?: true
}.getOrDefault(true)

/**
 * Presentation only. Never persist this result or use it to decide whether authentication is needed.
 * The activities still ask Android to dismiss the keyguard, including on swipe-only devices.
 */
internal fun LockScreenOptions.forLockScreenPresentation(
    deviceSecure: Boolean,
    isPreview: Boolean,
): LockScreenOptions =
    if (!isPreview && !deviceSecure && unlockStyle.hasButton) {
        copy(unlockStyle = LockUnlockStyle.SWIPE_ONLY)
    } else {
        this
    }
