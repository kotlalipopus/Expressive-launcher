package com.example.expressivelauncher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process

/** Passing null means the picker was cancelled; the existing action stays in effect. */
internal fun Settings.withDoubleTapApp(appKey: String?): Settings =
    if (appKey.isNullOrBlank()) this else copy(doubleTap = GestureAction.OPEN_APP, doubleTapAppKey = appKey)

internal fun Settings.withBuiltInDoubleTapAction(action: GestureAction): Settings =
    if (action == GestureAction.OPEN_APP) this else copy(doubleTap = action, doubleTapAppKey = null)

/** Returns true for the custom app action even when its target is no longer available. */
internal fun Settings.handleDoubleTapApp(open: (String) -> Boolean, unavailable: () -> Unit): Boolean {
    if (doubleTap != GestureAction.OPEN_APP) return false
    val key = doubleTapAppKey
    if (key.isNullOrBlank() || !open(key)) unavailable()
    return true
}

/** LauncherApps may list synthetic Settings entries. Only offer real launcher activities. */
@Suppress("DEPRECATION")
internal fun doubleTapLauncherComponents(context: Context): Set<ComponentName> = runCatching {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    context.packageManager.queryIntentActivities(intent, 0).mapNotNullTo(HashSet()) { info ->
        val activity = info.activityInfo ?: return@mapNotNullTo null
        if (!activity.exported || !activity.enabled || activity.applicationInfo?.enabled != true ||
            activity.packageName == context.packageName
        ) null else ComponentName(activity.packageName, activity.name)
    }
}.getOrDefault(emptySet())

/** Launch the exact chosen activity, without a package fallback or Accessibility. */
internal fun launchDoubleTapApp(context: Context, app: AppInfo): Boolean {
    if (app.user != Process.myUserHandle() || app.packageName == context.packageName) return false
    return runCatching {
        val launcher = context.getSystemService(LauncherApps::class.java) ?: return false
        if (!launcher.isActivityEnabled(app.component, app.user)) return false
        launcher.startMainActivity(app.component, app.user, null, null)
    }.isSuccess
}
