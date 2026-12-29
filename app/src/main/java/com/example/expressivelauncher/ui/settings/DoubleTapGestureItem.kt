package com.example.expressivelauncher.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.expressivelauncher.data.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.expressivelauncher.LauncherViewModel
import com.example.expressivelauncher.R
import com.example.expressivelauncher.data.AppInfo
import com.example.expressivelauncher.data.GestureAction
import com.example.expressivelauncher.data.Settings
import com.example.expressivelauncher.data.doubleTapLauncherComponents
import com.example.expressivelauncher.data.withBuiltInDoubleTapAction
import com.example.expressivelauncher.data.withDoubleTapApp
import com.example.expressivelauncher.ui.components.AppIconImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun DoubleTapGestureItem(
    vm: LauncherViewModel,
    settings: Settings,
    builtInActions: List<Pair<GestureAction, String>>,
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val apps by vm.allApps.collectAsState()
    val openApp = stringResource(R.string.double_tap_open_app)

    ChoiceItem(
        Icons.Rounded.TouchApp,
        stringResource(R.string.double_tap),
        null,
        builtInActions + (GestureAction.OPEN_APP to openApp),
        settings.doubleTap,
    ) { action ->
        if (action == GestureAction.OPEN_APP) showPicker = true
        else vm.updateSettings { it.withBuiltInDoubleTapAction(action) }
    }
    if (settings.doubleTap == GestureAction.OPEN_APP) {
        val selected = apps.firstOrNull {
            !it.isWork && it.key == settings.doubleTapAppKey && it.key !in settings.hiddenApps
        }
        ActionItem(
            Icons.Rounded.Apps,
            stringResource(R.string.double_tap_choose_app),
            selected?.label ?: stringResource(R.string.double_tap_app_not_selected),
            { showPicker = true },
        )
    }

    if (showPicker) DoubleTapAppPicker(apps, settings, onDismiss = { showPicker = false }) { key ->
        vm.updateSettings { it.withDoubleTapApp(key) }
        showPicker = false
    }
}

@Composable
private fun DoubleTapAppPicker(
    apps: List<AppInfo>,
    settings: Settings,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val components by produceState<Set<android.content.ComponentName>?>(null, context, apps) {
        value = withContext(Dispatchers.IO) { doubleTapLauncherComponents(context) }
    }
    val choices = remember(apps, settings.hiddenApps, components, query) {
        val launchable = components.orEmpty()
        val needle = query.trim()
        apps.filter { app ->
            !app.isWork && app.key !in settings.hiddenApps && app.component in launchable &&
                (needle.isEmpty() || app.label.contains(needle, ignoreCase = true) ||
                    app.packageName.contains(needle, ignoreCase = true))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.double_tap_choose_app)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.double_tap_app_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.search_apps)) },
                    singleLine = true,
                )
                if (components == null) {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (choices.isEmpty()) {
                    Text(
                        stringResource(R.string.double_tap_no_apps),
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp).padding(top = 8.dp)) {
                        items(choices, key = { it.key }) { app ->
                            ListItem(
                                headlineContent = {
                                    Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                                supportingContent = {
                                    Text(app.packageName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                                leadingContent = {
                                    AppIconImage(app, 36.dp, showBadge = false, useGlobalStyle = true)
                                },
                                trailingContent = {
                                    if (app.key == settings.doubleTapAppKey) Icon(Icons.Rounded.Check, null)
                                },
                                modifier = Modifier.clickable(role = Role.Button) { onPick(app.key) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
