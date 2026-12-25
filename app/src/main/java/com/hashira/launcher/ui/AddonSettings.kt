package com.hashira.launcher.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hashira.launcher.AddonView
import com.hashira.launcher.LauncherViewModel
import com.hashira.launcher.R
import com.hashira.launcher.addons.Addon
import com.hashira.launcher.addons.AddonAction
import com.hashira.launcher.addons.AddonPlace
import com.hashira.launcher.addons.endpoints
import com.hashira.launcher.data.AddonDisplay
import com.hashira.launcher.data.LauncherSettings
import java.text.DateFormat
import java.util.Date

/** A starting point for people who write their own: it checks whether a VPN is active, without using the internet. */
private const val STARTER = """{
  "name": "My check",
  "source": { "type": "network" },
  "show": {
    "label": "VPN",
    "ok_when": { "field": "vpn", "equals": true }
  }
}"""

private val EVERY_OPTIONS = listOf(1, 5, 15, 30, 60, 180, 360, 1440)

private fun everyLabel(minutes: Int): String = if (minutes >= 60) "${minutes / 60} h" else "$minutes min"

/** Add-ons section of the settings: where indicators appear, the installed ones, and adding a new one. */
@Composable
internal fun AddonSettings(vm: LauncherViewModel, s: LauncherSettings) {
    val context = LocalContext.current
    val addons by vm.addons.collectAsStateWithLifecycle()
    val pending by vm.pendingAddon.collectAsStateWithLifecycle()
    var detailId by remember { mutableStateOf<String?>(null) }
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    var showRecipes by remember { mutableStateOf(false) }
    var showPaste by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf(STARTER) }
    var pasteError by remember { mutableStateOf<String?>(null) }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.prepareAddon(uri)
    }
    // Only asked when the approved add-on wants to notify about a change
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    ChoiceRow(
        listOf(
            AddonDisplay.HEADER to stringResource(R.string.addon_display_header),
            AddonDisplay.DOTS to stringResource(R.string.addon_display_dots),
            AddonDisplay.BOTH to stringResource(R.string.addon_display_both)
        ),
        s.addonDisplay
    ) { m -> vm.update { it.copy(addonDisplay = m) } }

    if (addons.isEmpty()) {
        Text(stringResource(R.string.addon_none), style = MaterialTheme.typography.bodyMedium)
    } else {
        addons.forEach { a ->
            TextButton(onClick = { detailId = a.id }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(a.name, style = MaterialTheme.typography.bodyLarge)
                    Text(statusLine(a), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    TextButton(onClick = { showRecipes = true }) { Text(stringResource(R.string.addon_recipes)) }
    TextButton(onClick = { showPaste = true }) { Text(stringResource(R.string.addon_paste)) }
    TextButton(onClick = { pickFile.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
        Text(stringResource(R.string.addon_import))
    }
    Text(stringResource(R.string.addon_hint), style = MaterialTheme.typography.bodySmall)

    detailId?.let { id -> AddonDetailDialog(id, vm) { detailId = null } }

    if (showRecipes) {
        AlertDialog(
            onDismissRequest = { showRecipes = false },
            title = { Text(stringResource(R.string.addon_recipes_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.addon_recipes_hint), style = MaterialTheme.typography.bodySmall)
                    recipes.forEach { r ->
                        TextButton(
                            onClick = {
                                vm.prepareAddonText(r.text)
                                showRecipes = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(r.name, style = MaterialTheme.typography.bodyLarge)
                                r.description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showRecipes = false }) { Text(stringResource(R.string.addon_close)) } }
        )
    }

    if (showPaste) {
        AlertDialog(
            onDismissRequest = { showPaste = false },
            title = { Text(stringResource(R.string.addon_paste_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = {
                            pasteText = it
                            pasteError = null
                        },
                        minLines = 8,
                        maxLines = 14,
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    pasteError?.let { Text(stringResource(R.string.addon_invalid, it), color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val problem = vm.prepareAddonText(pasteText)
                    if (problem == null) showPaste = false else pasteError = problem
                }) { Text(stringResource(R.string.addon_paste_check)) }
            },
            dismissButton = { TextButton(onClick = { showPaste = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    pending?.let { p ->
        AlertDialog(
            onDismissRequest = { vm.cancelAddon() },
            title = { Text(stringResource(R.string.addon_confirm_title, p.addon.name)) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { ConfirmLines(p.addon) } },
            confirmButton = {
                TextButton(onClick = {
                    vm.confirmAddon()
                    val needsPermission = p.addon.notify != null &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    if (needsPermission) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text(stringResource(R.string.addon_add)) }
            },
            dismissButton = { TextButton(onClick = { vm.cancelAddon() }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

/** One line with the state of an add-on, for the list. */
@Composable
private fun statusLine(a: AddonView): String {
    if (a.paused) return stringResource(R.string.addon_paused_label)
    val status = stringResource(
        when (a.ok) {
            true -> R.string.addon_ok
            false -> R.string.addon_bad
            null -> R.string.addon_unknown
        }
    )
    return if (a.text != null) "$status · ${a.text}" else status
}

/**
 * Everything about one add-on: its state and last problem, how often it is checked, where it appears,
 * pausing it, and the values it reads (the names to use when writing the JSON).
 * It opens from the settings list and from a long press on the indicator.
 */
@Composable
internal fun AddonDetailDialog(id: String, vm: LauncherViewModel, onDismiss: () -> Unit) {
    val addons by vm.addons.collectAsStateWithLifecycle()
    val a = addons.firstOrNull { it.id == id } ?: return
    val everyOptions = EVERY_OPTIONS.filter { it >= a.minEvery }
    val places = listOf(
        AddonPlace.DEFAULT to R.string.addon_place_default,
        AddonPlace.TOP_LEFT to R.string.addon_place_top_left,
        AddonPlace.TOP_CENTER to R.string.addon_place_top_center,
        AddonPlace.TOP_RIGHT to R.string.addon_place_top_right,
        AddonPlace.BOTTOM_LEFT to R.string.addon_place_bottom_left,
        AddonPlace.BOTTOM_CENTER to R.string.addon_place_bottom_center,
        AddonPlace.BOTTOM_RIGHT to R.string.addon_place_bottom_right,
        AddonPlace.FREE to R.string.addon_place_free
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(a.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(statusLine(a), style = MaterialTheme.typography.bodyLarge)
                if (a.updatedAt > 0L) {
                    Text(
                        stringResource(R.string.addon_updated, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(a.updatedAt))),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                a.error?.let { Text(stringResource(R.string.addon_error, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                Text(
                    if (a.connectsTo.isEmpty()) stringResource(R.string.addon_confirm_local)
                    else stringResource(R.string.addon_confirm_hosts, a.connectsTo.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall
                )

                Text(stringResource(R.string.addon_every), style = MaterialTheme.typography.titleSmall)
                ChoiceRow(everyOptions.map { it to everyLabel(it) }, a.everyMinutes) { vm.setAddonEvery(a.id, it) }

                Text(stringResource(R.string.addon_place), style = MaterialTheme.typography.titleSmall)
                ChoiceRow(places.map { (place, label) -> place to stringResource(label) }, a.place) { vm.setAddonPlace(a.id, it) }

                Text(stringResource(R.string.addon_show), style = MaterialTheme.typography.titleSmall)
                // At least one piece always stays visible: a switch that would hide the last one does nothing
                val visible = listOf(a.showDot, a.hasIcon && a.showIcon, a.showLabel, a.hasValue && a.showValue).count { it }
                fun change(dot: Boolean, icon: Boolean, label: Boolean, value: Boolean) {
                    val remaining = listOf(dot, a.hasIcon && icon, label, a.hasValue && value).count { it }
                    if (remaining >= 1 || visible == 0) vm.setAddonLook(a.id, dot, icon, label, value)
                }
                SwitchRow(stringResource(R.string.addon_show_dot), a.showDot) { change(it, a.showIcon, a.showLabel, a.showValue) }
                if (a.hasIcon) SwitchRow(stringResource(R.string.addon_show_icon), a.showIcon) { change(a.showDot, it, a.showLabel, a.showValue) }
                SwitchRow(stringResource(R.string.addon_show_label), a.showLabel) { change(a.showDot, a.showIcon, it, a.showValue) }
                if (a.hasValue) SwitchRow(stringResource(R.string.addon_show_value), a.showValue) { change(a.showDot, a.showIcon, a.showLabel, it) }

                SwitchRow(stringResource(R.string.addon_pause), a.paused) { vm.setAddonPaused(a.id, it) }

                if (a.data.isNotEmpty()) {
                    Text(stringResource(R.string.addon_data_title), style = MaterialTheme.typography.titleSmall)
                    SelectionContainer {
                        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                            a.data.forEach { line ->
                                Text(line, style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp))
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { vm.checkAddonNow(a.id) }) { Text(stringResource(R.string.addon_check_now)) }
                    TextButton(onClick = {
                        vm.removeAddon(a.id)
                        onDismiss()
                    }) { Text(stringResource(R.string.addon_remove)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.addon_close)) } }
    )
}

/** What the user is approving: where it connects, what a tap does, and whether it can notify. */
@Composable
private fun ConfirmLines(addon: Addon) {
    val endpoints = addon.endpoints()
    Text(
        if (endpoints.isEmpty()) stringResource(R.string.addon_confirm_local)
        else stringResource(R.string.addon_confirm_hosts, endpoints.joinToString(", "))
    )
    addon.onTap?.let { Text(stringResource(R.string.addon_confirm_tap, describe(it))) }
    addon.auto?.let { auto ->
        Text(stringResource(R.string.addon_confirm_auto, stringResource(whenLabel(auto.on)), describe(auto.action)))
    }
    if (addon.notify != null) Text(stringResource(R.string.addon_confirm_notify))
}

private fun whenLabel(on: String): Int = when (on) {
    "bad" -> R.string.addon_when_bad
    "ok" -> R.string.addon_when_ok
    "change" -> R.string.addon_when_change
    "while_bad" -> R.string.addon_when_while_bad
    else -> R.string.addon_when_while_ok
}

@Composable
private fun describe(action: AddonAction): String = when (action) {
    is AddonAction.OpenApp -> stringResource(R.string.addon_tap_app, action.pkg)
    is AddonAction.OpenUrl -> stringResource(R.string.addon_tap_url, action.url)
    is AddonAction.OpenSettings -> stringResource(R.string.addon_tap_settings, action.panel)
    is AddonAction.Broadcast -> stringResource(R.string.addon_tap_broadcast, action.action, action.pkg)
    is AddonAction.SetVolume -> stringResource(R.string.addon_tap_volume, action.percent)
}
