package com.hashira.launcher.ui

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hashira.launcher.LauncherViewModel
import com.hashira.launcher.R
import com.hashira.launcher.data.AlignMode
import com.hashira.launcher.data.AllAppsTrigger
import com.hashira.launcher.data.AppLanguage
import com.hashira.launcher.data.HapticLevel
import com.hashira.launcher.data.LabelMode
import com.hashira.launcher.data.LauncherSettings
import com.hashira.launcher.data.VerticalAlign
import com.hashira.launcher.data.WallpaperMode
import kotlin.math.roundToInt

/** Version name of the installed app, so the footer always matches hashira.versionName in gradle.properties. */
@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0)).versionName
        }.getOrNull().orEmpty()
    }
}

@Composable
fun SettingsScreen(vm: LauncherViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val addons by vm.addons.collectAsStateWithLifecycle()
    var pageName by rememberSaveable { mutableStateOf(Page.MAIN.name) }
    val page = Page.valueOf(pageName)
    var query by rememberSaveable { mutableStateOf("") }
    val scroll = rememberScrollState()
    LaunchedEffect(page) { scroll.scrollTo(0) }
    // Back goes from a category to the menu, and from the menu to the home screen
    BackHandler {
        if (page == Page.MAIN) vm.goHome() else pageName = Page.MAIN.name
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setWallpaper(uri)
    }
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportSettings(uri)
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importSettings(uri)
    }
    // The location permission is not part of a backup: after restoring a "phone location" weather, ask for it again.
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.refreshWeather(force = true)
    }
    LaunchedEffect(Unit) {
        vm.locationPermissionRequests.collect { locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
    }

    Surface(
        Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            if (page == Page.MAIN) {
                TextButton(onClick = { vm.goHome() }) { Text(stringResource(R.string.back_home)) }
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
                SettingsMenu(s, addons.size, query, { query = it }) { target ->
                    query = ""
                    pageName = target.name
                }
            } else {
                TextButton(onClick = { pageName = Page.MAIN.name }) { Text(stringResource(R.string.back_settings)) }
                Text(stringResource(page.title), style = MaterialTheme.typography.headlineMedium)
            }

            when (page) {
                Page.MAIN -> Unit
                Page.HOME -> {
                    Section(R.string.sec_favorites)
                    SwitchRow(stringResource(R.string.fav_only), s.onlyFavorites) { v -> vm.update { it.copy(onlyFavorites = v) } }
                    TextButton(onClick = { vm.openFavorites() }) { Text(stringResource(R.string.fav_pick, s.favorites.size)) }
                    if (s.onlyFavorites && s.allAppsTrigger == AllAppsTrigger.OFF && !s.swipeOpensList) {
                        Text(
                            stringResource(R.string.warn_no_access),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    SwitchRow(stringResource(R.string.show_dots), s.showSettingsDots) { v -> vm.update { it.copy(showSettingsDots = v) } }
                    TextButton(onClick = { vm.openHidden() }) { Text(stringResource(R.string.hidden_open, s.hidden.size)) }

                    Section(R.string.sec_position)
                    Text(stringResource(R.string.side_label), style = MaterialTheme.typography.bodySmall)
                    ChoiceRow(
                        listOf(AlignMode.START to stringResource(R.string.left), AlignMode.END to stringResource(R.string.right)),
                        s.alignment
                    ) { m -> vm.update { it.copy(alignment = m) } }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.vertical_label), style = MaterialTheme.typography.bodySmall)
                    ChoiceRow(
                        listOf(
                            VerticalAlign.TOP to stringResource(R.string.top),
                            VerticalAlign.CENTER to stringResource(R.string.center),
                            VerticalAlign.BOTTOM to stringResource(R.string.bottom)
                        ),
                        s.verticalAlign
                    ) { m -> vm.update { it.copy(verticalAlign = m) } }
                    SliderRow(stringResource(R.string.margin), s.edgeMarginDp.toFloat(), 0f..120f, { "${it.roundToInt()} dp" }) { v ->
                        vm.update { it.copy(edgeMarginDp = v.roundToInt()) }
                    }
                    SwitchRow(stringResource(R.string.avoid_gestures), s.avoidGestureZone) { v -> vm.update { it.copy(avoidGestureZone = v) } }
                    SliderRow(stringResource(R.string.icon_hit_extra), s.iconHitExtraDp.toFloat(), 0f..96f, { "${it.roundToInt()} dp" }) { v ->
                        vm.update { it.copy(iconHitExtraDp = v.roundToInt()) }
                    }
                    SliderRow(stringResource(R.string.icon_tap_margin), s.iconTapMarginDp.toFloat(), 0f..120f, { "${it.roundToInt()} dp" }) { v ->
                        vm.update { it.copy(iconTapMarginDp = v.roundToInt()) }
                    }

                    Section(R.string.sec_appearance)
                    ChoiceRow(
                        listOf(
                            LabelMode.ICON_ONLY to stringResource(R.string.icon_only),
                            LabelMode.ICON_AND_NAME to stringResource(R.string.icon_name)
                        ),
                        s.labelMode
                    ) { m -> vm.update { it.copy(labelMode = m) } }
                    SliderRow(stringResource(R.string.icon_size), s.iconSizeDp.toFloat(), 32f..72f, { "${it.roundToInt()} dp" }) { v ->
                        vm.update { it.copy(iconSizeDp = v.roundToInt()) }
                    }
                    SliderRow(stringResource(R.string.spacing), s.spacingDp.toFloat(), 0f..28f, { "${it.roundToInt()} dp" }) { v ->
                        vm.update { it.copy(spacingDp = v.roundToInt()) }
                    }
                    SwitchRow(stringResource(R.string.notif_dots), s.notificationDots) { v -> vm.update { it.copy(notificationDots = v) } }
                    if (s.notificationDots) NotificationAccessSettings()
                }
                Page.LIST -> {
                    Text(stringResource(R.string.trigger_label), style = MaterialTheme.typography.bodySmall)
                    ChoiceRow(
                        listOf(
                            AllAppsTrigger.TOUCH to stringResource(R.string.trigger_touch),
                            AllAppsTrigger.HOLD to stringResource(R.string.trigger_hold),
                            AllAppsTrigger.OFF to stringResource(R.string.trigger_off)
                        ),
                        s.allAppsTrigger
                    ) { m -> vm.update { it.copy(allAppsTrigger = m) } }
                    when (s.allAppsTrigger) {
                        AllAppsTrigger.TOUCH -> Text(stringResource(R.string.touch_hint), style = MaterialTheme.typography.bodySmall)
                        AllAppsTrigger.HOLD -> Text(stringResource(R.string.hold_hint), style = MaterialTheme.typography.bodySmall)
                        AllAppsTrigger.OFF -> Unit
                    }
                    SwitchRow(stringResource(R.string.swipe_opens), s.swipeOpensList) { v -> vm.update { it.copy(swipeOpensList = v) } }
                    SwitchRow(stringResource(R.string.scrub_natural), s.scrubNatural) { v -> vm.update { it.copy(scrubNatural = v) } }
                    SliderRow(stringResource(R.string.edge_zone), s.edgeZoneDp.toFloat(), 0f..120f, { "${it.roundToInt()} dp" }) { v ->
                        vm.update { it.copy(edgeZoneDp = v.roundToInt()) }
                    }
                    SliderRow(stringResource(R.string.scrub_reach), s.scrubReachPct.toFloat(), 40f..100f, { "${it.roundToInt()} %" }) { v ->
                        vm.update { it.copy(scrubReachPct = v.roundToInt()) }
                    }
                    SwitchRow(stringResource(R.string.show_private), s.showPrivateSpace) { v ->
                        vm.update { it.copy(showPrivateSpace = v) }
                    }
                    SwitchRow(stringResource(R.string.frequent_show), s.showFrequent) { v -> vm.update { it.copy(showFrequent = v) } }
                    if (s.showFrequent) {
                        SliderRow(stringResource(R.string.frequent_count), s.frequentCount.toFloat(), 3f..8f, { "${it.roundToInt()}" }, steps = 4) { v ->
                            vm.update { it.copy(frequentCount = v.roundToInt()) }
                        }
                        TextButton(onClick = { vm.resetUsage() }) { Text(stringResource(R.string.frequent_reset)) }
                    }
                }
                Page.HEADER -> {
                    HeaderEditor(stringResource(R.string.clock), s.clock, 16..96) { c -> vm.update { it.copy(clock = c) } }
                    HeaderEditor(stringResource(R.string.weekday), s.weekday, 10..48) { c -> vm.update { it.copy(weekday = c) } }
                    HeaderEditor(stringResource(R.string.date), s.date, 10..48) { c -> vm.update { it.copy(date = c) } }
                    HeaderEditor(stringResource(R.string.battery), s.battery, 10..48) { c -> vm.update { it.copy(battery = c) } }
                    HeaderEditor(stringResource(R.string.alarm), s.alarm, 10..48) { c -> vm.update { it.copy(alarm = c) } }
                    HeaderEditor(stringResource(R.string.weather), s.weather, 10..32) { c ->
                        val toggled = c.show != s.weather.show
                        vm.update { it.copy(weather = c) }
                        if (toggled) {
                            vm.applyWeatherSchedule()
                            vm.refreshWeather(force = true)
                        }
                    }
                    if (s.weather.show) {
                        SliderRow(stringResource(R.string.weather_icon_size), s.weatherIconDp.toFloat(), 32f..96f, { "${it.roundToInt()} dp" }) { v ->
                            vm.update { it.copy(weatherIconDp = v.roundToInt()) }
                        }
                        WeatherSettings(vm, s)
                    }
                }
                Page.LOOK -> {
                    Section(R.string.sec_background)
                    ChoiceRow(
                        listOf(
                            WallpaperMode.DARK to stringResource(R.string.bg_dark),
                            WallpaperMode.SYSTEM to stringResource(R.string.bg_system),
                            WallpaperMode.IMAGE to stringResource(R.string.bg_image)
                        ),
                        s.wallpaperMode
                    ) { m -> vm.update { it.copy(wallpaperMode = m) } }
                    TextButton(onClick = {
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(stringResource(R.string.pick_image)) }
                    SliderRow(stringResource(R.string.dim), s.scrimAlpha, 0f..0.9f, { "${(it * 100).roundToInt()} %" }) { v ->
                        vm.update { it.copy(scrimAlpha = v) }
                    }
                    SliderRow(stringResource(R.string.ui_opacity), s.uiOpacity, 0.3f..1f, { "${(it * 100).roundToInt()} %" }) { v ->
                        vm.update { it.copy(uiOpacity = v) }
                    }

                    Section(R.string.sec_icons)
                    TextButton(onClick = { vm.openIconPacks() }) {
                        Text(
                            if (s.iconPack == null) stringResource(R.string.icons_none)
                            else stringResource(R.string.icons_pack, s.iconPack ?: "")
                        )
                    }
                }
                Page.GESTURES -> {
                    Section(R.string.sec_gestures)
                    SwitchRow(stringResource(R.string.double_tap_lock), s.doubleTapLock) { v -> vm.update { it.copy(doubleTapLock = v) } }
                    if (s.doubleTapLock) LockAdminSettings(vm)

                    Section(R.string.sec_haptics)
                    Text(stringResource(R.string.haptic_label), style = MaterialTheme.typography.bodySmall)
                    ChoiceRow(
                        listOf(
                            HapticLevel.OFF to stringResource(R.string.haptic_off),
                            HapticLevel.LIGHT to stringResource(R.string.haptic_light),
                            HapticLevel.MEDIUM to stringResource(R.string.haptic_medium),
                            HapticLevel.STRONG to stringResource(R.string.haptic_strong)
                        ),
                        s.hapticLevel
                    ) { l -> vm.update { it.copy(hapticLevel = l) } }
                    Text(stringResource(R.string.haptic_hint), style = MaterialTheme.typography.bodySmall)
                }
                Page.ADDONS -> {
                    AddonSettings(vm, s)
                }
                Page.GENERAL -> {
                    Section(R.string.sec_language)
                    ChoiceRow(
                        listOf(
                            AppLanguage.EN to "English",
                            AppLanguage.ES to "Español",
                            AppLanguage.JA to "日本語"
                        ),
                        s.language
                    ) { l -> vm.update { it.copy(language = l) } }

                    Section(R.string.sec_backup)
                    TextButton(onClick = { exportFile.launch("hashira-settings.json") }) { Text(stringResource(R.string.backup_export)) }
                    TextButton(onClick = { importFile.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                        Text(stringResource(R.string.backup_import))
                    }
                    Text(stringResource(R.string.backup_hint), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(24.dp))
                    Text(stringResource(R.string.footer, appVersion()), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** The categories of the settings. Each one is a screen of its own; MAIN is the menu. */
private enum class Page(@StringRes val title: Int) {
    MAIN(R.string.settings_title),
    HOME(R.string.page_home),
    LIST(R.string.page_list),
    HEADER(R.string.page_header),
    LOOK(R.string.page_look),
    GESTURES(R.string.page_gestures),
    ADDONS(R.string.page_addons),
    GENERAL(R.string.page_general)
}

/** Every setting that can be found with the search box, and the category where it lives. */
private val SEARCH_INDEX: List<Pair<Int, Page>> = listOf(
    R.string.fav_only to Page.HOME, R.string.show_dots to Page.HOME, R.string.side_label to Page.HOME,
    R.string.vertical_label to Page.HOME, R.string.margin to Page.HOME, R.string.avoid_gestures to Page.HOME,
    R.string.icon_hit_extra to Page.HOME, R.string.icon_tap_margin to Page.HOME, R.string.icon_size to Page.HOME,
    R.string.spacing to Page.HOME, R.string.notif_dots to Page.HOME, R.string.icon_only to Page.HOME,
    R.string.icon_name to Page.HOME,
    R.string.trigger_label to Page.LIST, R.string.swipe_opens to Page.LIST, R.string.scrub_natural to Page.LIST,
    R.string.edge_zone to Page.LIST, R.string.scrub_reach to Page.LIST, R.string.show_private to Page.LIST,
    R.string.frequent_show to Page.LIST, R.string.frequent_count to Page.LIST, R.string.frequent_reset to Page.LIST,
    R.string.clock to Page.HEADER, R.string.weekday to Page.HEADER, R.string.date to Page.HEADER,
    R.string.battery to Page.HEADER, R.string.alarm to Page.HEADER, R.string.weather to Page.HEADER,
    R.string.weather_icon_size to Page.HEADER,
    R.string.sec_background to Page.LOOK, R.string.pick_image to Page.LOOK, R.string.dim to Page.LOOK,
    R.string.ui_opacity to Page.LOOK, R.string.sec_icons to Page.LOOK,
    R.string.double_tap_lock to Page.GESTURES, R.string.sec_haptics to Page.GESTURES, R.string.haptic_label to Page.GESTURES,
    R.string.sec_addons to Page.ADDONS, R.string.addon_import to Page.ADDONS, R.string.addon_paste to Page.ADDONS,
    R.string.addon_recipes to Page.ADDONS,
    R.string.sec_language to Page.GENERAL, R.string.sec_backup to Page.GENERAL, R.string.backup_export to Page.GENERAL,
    R.string.backup_import to Page.GENERAL
)

/** The menu: a search box and the categories, each with a line that says how it is set now. */
@Composable
private fun SettingsMenu(
    s: LauncherSettings,
    addonCount: Int,
    query: String,
    onQuery: (String) -> Unit,
    onOpen: (Page) -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.settings_search)) },
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
    )
    val text = query.trim().lowercase()
    if (text.isNotEmpty()) {
        val results = SEARCH_INDEX.map { (label, page) -> stringResource(label) to page }
            .filter { it.first.lowercase().contains(text) }
        if (results.isEmpty()) Text(stringResource(R.string.settings_no_results), style = MaterialTheme.typography.bodyMedium)
        results.forEach { (label, page) ->
            MenuRow(label, stringResource(page.title)) { onOpen(page) }
        }
        return
    }
    Page.entries.filter { it != Page.MAIN }.forEach { page ->
        MenuRow(stringResource(page.title), summary(page, s, addonCount)) { onOpen(page) }
    }
}

@Composable
private fun MenuRow(title: String, summary: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall)
    }
}

/** A short line that tells how a category is set at the moment. */
@Composable
private fun summary(page: Page, s: LauncherSettings, addonCount: Int): String = when (page) {
    Page.MAIN -> ""
    Page.HOME -> stringResource(
        R.string.summary_home,
        s.favorites.size,
        stringResource(if (s.alignment == AlignMode.START) R.string.left else R.string.right)
    )
    Page.LIST -> stringResource(
        R.string.summary_list,
        stringResource(
            when (s.allAppsTrigger) {
                AllAppsTrigger.TOUCH -> R.string.trigger_touch
                AllAppsTrigger.HOLD -> R.string.trigger_hold
                AllAppsTrigger.OFF -> R.string.trigger_off
            }
        )
    )
    Page.HEADER -> {
        val shown = listOf(
            s.clock to R.string.clock, s.weekday to R.string.weekday, s.date to R.string.date,
            s.battery to R.string.battery, s.alarm to R.string.alarm, s.weather to R.string.weather
        ).filter { it.first.show }.map { stringResource(it.second) }
        if (shown.isEmpty()) stringResource(R.string.summary_header_none) else shown.joinToString(", ")
    }
    Page.LOOK -> stringResource(
        R.string.summary_look,
        stringResource(
            when (s.wallpaperMode) {
                WallpaperMode.DARK -> R.string.bg_dark
                WallpaperMode.SYSTEM -> R.string.bg_system
                WallpaperMode.IMAGE -> R.string.bg_image
            }
        )
    )
    Page.GESTURES -> stringResource(
        R.string.summary_gestures,
        stringResource(
            when (s.hapticLevel) {
                HapticLevel.OFF -> R.string.haptic_off
                HapticLevel.LIGHT -> R.string.haptic_light
                HapticLevel.MEDIUM -> R.string.haptic_medium
                HapticLevel.STRONG -> R.string.haptic_strong
            }
        ),
        stringResource(if (s.doubleTapLock) R.string.state_on else R.string.state_off)
    )
    Page.ADDONS -> stringResource(R.string.summary_addons, addonCount)
    Page.GENERAL -> stringResource(
        R.string.summary_general,
        when (s.language) {
            AppLanguage.EN -> "English"
            AppLanguage.ES -> "Español"
            AppLanguage.JA -> "日本語"
        },
        appVersion()
    )
}

/** State of a system grant that is re-checked when returning from the permissions screen. */
@Composable
private fun rememberResumeTick(): Int {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return tick
}

@Composable
private fun LockAdminSettings(vm: LauncherViewModel) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val resume = rememberResumeTick()
    val active = remember(tick, resume) { vm.isLockAdminActive() }

    if (active) {
        Text(stringResource(R.string.admin_active), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { vm.removeLockAdmin(); tick++ }) { Text(stringResource(R.string.admin_remove)) }
    } else {
        Text(
            stringResource(R.string.admin_inactive),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )
        TextButton(onClick = {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, vm.lockAdminComponent)
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.admin_explanation))
            context.startActivity(intent)
        }) { Text(stringResource(R.string.admin_grant)) }
    }
}

/** Notification dots need the user to grant "notification access" in Android. */
@Composable
private fun NotificationAccessSettings() {
    val context = LocalContext.current
    val resume = rememberResumeTick()
    val granted = remember(resume) {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }
    Text(
        stringResource(R.string.notif_hint),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 4.dp)
    )
    if (granted) {
        Text(stringResource(R.string.notif_granted), style = MaterialTheme.typography.bodySmall)
    } else {
        TextButton(onClick = {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }) { Text(stringResource(R.string.notif_grant)) }
    }
}
