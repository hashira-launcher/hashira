package com.hashira.launcher.addons

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.hashira.launcher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Last result of an add-on. [ok] is null when it could not be checked (no network, bad answer...).
 * [neutral] means there is no condition: the indicator only shows a value. [trend] is the direction of the last change
 * of a numeric value (1 up, -1 down). [data] lists the values it read, so an author can see which names to use.
 */
data class AddonState(
    val ok: Boolean?,
    val neutral: Boolean,
    val text: String?,
    val at: Long,
    val trend: Int,
    val error: String?,
    val data: List<String>
)

/** Where an add-on indicator is drawn. DEFAULT follows the global setting; FREE is placed by dragging it. */
enum class AddonPlace { DEFAULT, TOP_LEFT, TOP_CENTER, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT, FREE }

/** A ready-made add-on bundled with the app (an asset), shown in the recipe list. */
data class AddonRecipe(val name: String, val description: String?, val text: String)

private const val MAX_RESPONSE = 64 * 1024
private const val CHANNEL = "hashira_addons"
private val KEYS = listOf(
    "ok", "text", "at", "num", "trend", "err", "data", "every", "paused", "place", "px", "py",
    "show_dot", "show_icon", "show_label", "show_value"
)

/** Which parts of an indicator are drawn: the colored dot, the emoji, the label and the value. */
data class AddonLookChoice(val dot: Boolean, val icon: Boolean, val label: Boolean, val value: Boolean)

/**
 * Installed add-ons live as plain files in the app's private storage. Their last results and the user's choices for each one
 * (interval, pause, position) live in a small preferences file. A file that no longer validates is ignored.
 */
class AddonRepository(private val context: Context) {
    private val dir = File(context.filesDir, "addons")
    private val prefs = context.getSharedPreferences("hashira_addons", Context.MODE_PRIVATE)

    fun list(): List<Addon> =
        (dir.listFiles { f -> f.extension == "json" } ?: emptyArray())
            .sortedBy { it.name }
            .mapNotNull { runCatching { parseAddon(it.readText()) }.getOrNull() }

    fun install(addon: Addon, text: String) {
        dir.mkdirs()
        File(dir, "${addon.id}.json").writeText(text)
    }

    /** The file of an installed add-on, as the user approved it. */
    fun rawText(id: String): String? = if (ID_RE.matches(id)) File(dir, "$id.json").takeIf { it.isFile }?.readText() else null

    /** Add-ons for the backup: the file plus the user's own choices (only the ones that were set). */
    fun exportAll(): JSONArray {
        val out = JSONArray()
        for (addon in list()) {
            val text = rawText(addon.id) ?: continue
            val choices = JSONObject()
            if (prefs.contains("${addon.id}.every")) choices.put("every", everyMinutes(addon))
            if (prefs.contains("${addon.id}.paused")) choices.put("paused", isPaused(addon.id))
            if (prefs.contains("${addon.id}.place")) {
                choices.put("place", place(addon.id).name).put("x", placeX(addon.id).toDouble()).put("y", placeY(addon.id).toDouble())
            }
            if (prefs.contains("${addon.id}.show_dot")) {
                val look = lookChoice(addon)
                choices.put("look", JSONObject().put("dot", look.dot).put("icon", look.icon).put("label", look.label).put("value", look.value))
            }
            out.put(JSONObject().put("text", text).put("choices", choices))
        }
        return out
    }

    /** Applies the choices saved in a backup to an add-on that the user has just approved. */
    fun applyChoices(addon: Addon, choices: JSONObject) {
        if (choices.has("every")) setEvery(addon, choices.optInt("every", addon.everyMinutes))
        if (choices.has("paused")) setPaused(addon.id, choices.optBoolean("paused", false))
        choices.optJSONObject("look")?.let { look ->
            setLook(
                addon.id,
                AddonLookChoice(look.optBoolean("dot", true), look.optBoolean("icon", true), look.optBoolean("label", true), look.optBoolean("value", true))
            )
        }
        val place = runCatching { AddonPlace.valueOf(choices.optString("place")) }.getOrNull()
        if (place != null) setPlace(addon.id, place, choices.optDouble("x", 0.1).toFloat(), choices.optDouble("y", 0.3).toFloat())
    }

    /** The ready-made add-ons that come with the app. */
    fun recipes(): List<AddonRecipe> =
        (context.assets.list("addons") ?: emptyArray()).filter { it.endsWith(".json") }.sorted().mapNotNull { file ->
            runCatching {
                val text = context.assets.open("addons/$file").use { String(it.readBytes(), Charsets.UTF_8) }
                val addon = parseAddon(text)
                AddonRecipe(addon.name, addon.description, text)
            }.getOrNull()
        }

    fun remove(id: String) {
        if (!ID_RE.matches(id)) return
        File(dir, "$id.json").delete()
        prefs.edit { KEYS.forEach { remove("$id.$it") } }
    }

    // ---- the user's choices for each add-on ----
    fun everyMinutes(addon: Addon): Int = prefs.getInt("${addon.id}.every", addon.everyMinutes).coerceIn(minEveryMinutes(addon.source), 1440)

    fun setEvery(addon: Addon, minutes: Int) = prefs.edit { putInt("${addon.id}.every", minutes.coerceIn(minEveryMinutes(addon.source), 1440)) }

    fun isPaused(id: String): Boolean = prefs.getBoolean("$id.paused", false)

    fun setPaused(id: String, paused: Boolean) = prefs.edit { putBoolean("$id.paused", paused) }

    fun place(id: String): AddonPlace = runCatching { AddonPlace.valueOf(prefs.getString("$id.place", null) ?: "") }.getOrDefault(AddonPlace.DEFAULT)

    /** Position of a FREE indicator, as fractions (0 to 1) of the home screen. */
    fun placeX(id: String): Float = prefs.getFloat("$id.px", 0.1f)

    fun placeY(id: String): Float = prefs.getFloat("$id.py", 0.3f)

    fun setPlace(id: String, place: AddonPlace, x: Float = placeX(id), y: Float = placeY(id)) = prefs.edit {
        putString("$id.place", place.name)
        putFloat("$id.px", x.coerceIn(0f, 1f))
        putFloat("$id.py", y.coerceIn(0f, 1f))
    }

    /** What to draw for an add-on: the user's choice, or what the add-on's own `style` says. */
    fun lookChoice(addon: Addon): AddonLookChoice = AddonLookChoice(
        dot = prefs.getBoolean("${addon.id}.show_dot", addon.icon == null || addon.style != "icon"),
        icon = addon.icon != null && prefs.getBoolean("${addon.id}.show_icon", addon.style != "dot"),
        label = prefs.getBoolean("${addon.id}.show_label", true),
        value = prefs.getBoolean("${addon.id}.show_value", true)
    )

    fun setLook(id: String, look: AddonLookChoice) = prefs.edit {
        putBoolean("$id.show_dot", look.dot)
        putBoolean("$id.show_icon", look.icon)
        putBoolean("$id.show_label", look.label)
        putBoolean("$id.show_value", look.value)
    }

    // ---- results ----
    fun state(id: String): AddonState? {
        val at = prefs.getLong("$id.at", 0L)
        if (at == 0L) return null
        val code = prefs.getInt("$id.ok", -1)
        return AddonState(
            ok = when (code) {
                1, 2 -> true
                0 -> false
                else -> null
            },
            neutral = code == 2,
            text = prefs.getString("$id.text", null),
            at = at,
            trend = prefs.getInt("$id.trend", 0),
            error = prefs.getString("$id.err", null),
            data = prefs.getString("$id.data", null)?.split('\n')?.filter { it.isNotEmpty() } ?: emptyList()
        )
    }

    /**
     * Reads the source, decides ok or not ok, stores the result and, if the add-on asks for it, notifies about a change
     * or runs its automatic action. [foreground] tells whether the launcher is on screen.
     */
    suspend fun run(addon: Addon, foreground: Boolean): AddonState = withContext(Dispatchers.IO) {
        val previous = state(addon.id)
        var error: String? = null
        val fields: JSONObject? = try {
            read(addon.source)
        } catch (e: Exception) {
            error = (e.message ?: e.javaClass.simpleName).take(80)
            null
        }

        val condition = addon.okWhen
        val neutral = fields != null && condition == null
        val ok: Boolean? = when {
            fields == null -> null
            condition == null -> true
            else -> {
                val value = jsonPath(fields, condition.field)
                if (value == null) error = "the field \"${condition.field}\" was not found in the data"
                value?.let { condition.test(it) }
            }
        }
        val text = if (fields == null) null else addon.textField?.let { jsonPath(fields, it) }?.toString()?.take(40)

        // Direction of the last change of a numeric value (it stays until the value changes again)
        val newNumber = text?.toDoubleOrNull()
        val oldNumber = prefs.getString("${addon.id}.num", null)?.toDoubleOrNull()
        val oldTrend = prefs.getInt("${addon.id}.trend", 0)
        val trend = when {
            newNumber == null || oldNumber == null -> oldTrend
            newNumber > oldNumber -> 1
            newNumber < oldNumber -> -1
            else -> oldTrend
        }

        val now = System.currentTimeMillis()
        prefs.edit {
            putInt("${addon.id}.ok", when { ok == null -> -1; !ok -> 0; neutral -> 2; else -> 1 })
            if (text != null) putString("${addon.id}.text", text) else remove("${addon.id}.text")
            if (newNumber != null) putString("${addon.id}.num", newNumber.toString())
            putInt("${addon.id}.trend", trend)
            if (error != null) putString("${addon.id}.err", error) else remove("${addon.id}.err")
            if (fields != null) putString("${addon.id}.data", flattenJson(fields).joinToString("\n"))
            putLong("${addon.id}.at", now)
        }
        notifyIfNeeded(addon, previous?.ok, ok)
        automate(addon, previous?.ok, ok, foreground)
        state(addon.id)!!
    }

    private fun read(source: AddonSource): JSONObject = when (source) {
        is AddonSource.HttpJson -> {
            requireNetwork()
            fetch(source.url)
        }
        is AddonSource.HttpStatus -> {
            requireNetwork()
            checkStatus(source.url)
        }
        is AddonSource.Tcp -> {
            requireNetwork()
            checkTcp(source.host, source.port)
        }
        AddonSource.Network -> networkFields()
        AddonSource.Battery -> batteryFields()
        AddonSource.Storage -> storageFields()
        AddonSource.Dnd -> dndFields()
        AddonSource.Time -> timeFields()
        AddonSource.Audio -> audioFields()
    }

    /** Without any network the phone itself is offline: that is "unknown", not a problem of the site or the server. */
    private fun requireNetwork() {
        check(context.getSystemService(ConnectivityManager::class.java).activeNetwork != null) { "the phone has no network" }
    }

    /** Plain GET: no cookies, no extra headers, no redirects, short timeouts and a size limit. */
    private fun fetch(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            val bytes = connection.inputStream.use { it.readNBytes(MAX_RESPONSE + 1) }
            check(bytes.size <= MAX_RESPONSE) { "the answer is too large" }
            return JSONObject(String(bytes, Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }

    /** Only the HTTP status and the time it took; the page itself is never read. */
    private fun checkStatus(url: String): JSONObject {
        val start = System.nanoTime()
        val status = try {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.responseCode
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            0
        }
        val ms = if (status == 0) -1 else ((System.nanoTime() - start) / 1_000_000).toInt()
        return JSONObject().put("up", status in 200..399).put("status", status).put("ms", ms)
    }

    /** Opens a connection and closes it right away; nothing is sent. */
    private fun checkTcp(host: String, port: Int): JSONObject {
        val start = System.nanoTime()
        val up = try {
            Socket().use { it.connect(InetSocketAddress(host, port), 5_000) }
            true
        } catch (e: IOException) {
            false
        }
        val ms = if (up) ((System.nanoTime() - start) / 1_000_000).toInt() else -1
        return JSONObject().put("up", up).put("ms", ms)
    }

    private fun networkFields(): JSONObject {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val network = cm.activeNetwork
        val caps = if (network == null) null else cm.getNetworkCapabilities(network)
        return JSONObject()
            .put("online", caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true)
            .put("wifi", caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true)
            .put("cellular", caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true)
            .put("vpn", caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true)
    }

    private fun batteryFields(): JSONObject {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return JSONObject()
            .put("level", if (level >= 0 && scale > 0) level * 100 / scale else -1)
            .put("charging", status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
    }

    private fun storageFields(): JSONObject {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes
        val free = stat.availableBytes
        return JSONObject()
            .put("free_percent", if (total > 0) (free * 100 / total).toInt() else -1)
            .put("free_gb", Math.round(free / 1e8) / 10.0)
            .put("total_gb", Math.round(total / 1e8) / 10.0)
    }

    private fun dndFields(): JSONObject {
        val filter = context.getSystemService(NotificationManager::class.java).currentInterruptionFilter
        val mode = when (filter) {
            NotificationManager.INTERRUPTION_FILTER_ALL -> "all"
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "priority"
            NotificationManager.INTERRUPTION_FILTER_NONE -> "none"
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> "alarms"
            else -> "unknown"
        }
        return JSONObject().put("on", mode != "all" && mode != "unknown").put("mode", mode)
    }

    private fun timeFields(): JSONObject {
        val now = Calendar.getInstance()
        // Calendar counts Sunday as 1; here Monday is 1 and Sunday is 7
        val weekday = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
        return JSONObject()
            .put("hour", now.get(Calendar.HOUR_OF_DAY))
            .put("minute", now.get(Calendar.MINUTE))
            .put("weekday", weekday)
            .put("weekend", weekday >= 6)
    }

    private fun audioFields(): JSONObject {
        val audio = context.getSystemService(AudioManager::class.java)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return JSONObject()
            .put("playing", audio.isMusicActive)
            .put("volume", audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max)
            .put(
                "ringer",
                when (audio.ringerMode) {
                    AudioManager.RINGER_MODE_NORMAL -> "normal"
                    AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
                    else -> "silent"
                }
            )
    }

    /** Runs the add-on's automatic action when the state matches its `when`. The first check never triggers a change. */
    private fun automate(addon: Addon, before: Boolean?, after: Boolean?, foreground: Boolean) {
        val auto = addon.auto ?: return
        if (after == null) return
        val changed = before != null && before != after
        val fire = when (auto.on) {
            "bad" -> changed && !after
            "ok" -> changed && after
            "change" -> changed
            "while_bad" -> !after
            "while_ok" -> after
            else -> false
        }
        if (fire) perform(auto.action, foreground)
    }

    private fun notifyIfNeeded(addon: Addon, before: Boolean?, after: Boolean?) {
        val notify = addon.notify ?: return
        if (before == null || after == null || before == after) return
        val fire = when (notify.on) {
            "bad" -> !after
            "ok" -> after
            else -> true
        }
        if (!fire) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.addons_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_addon)
            .setContentTitle(notify.title ?: addon.name)
            .setContentText(notify.text)
            .setAutoCancel(true)
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            builder.setContentIntent(PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE))
        }
        manager.notify(addon.id.hashCode(), builder.build())
    }

    /**
     * Runs an action of an add-on (a tap or an automatic one). Nothing else is ever executed.
     * Actions that open screens or apps only run while the launcher is on screen ([foreground]).
     */
    fun perform(action: AddonAction, foreground: Boolean = true) {
        val opensScreen = action is AddonAction.OpenApp || action is AddonAction.OpenUrl || action is AddonAction.OpenSettings
        if (opensScreen && !foreground) return
        val intent: Intent = when (action) {
            is AddonAction.OpenApp -> context.packageManager.getLaunchIntentForPackage(action.pkg) ?: return
            is AddonAction.OpenUrl -> Intent(Intent.ACTION_VIEW, Uri.parse(action.url))
            is AddonAction.OpenSettings -> Intent(
                when (action.panel) {
                    "internet" -> Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                    "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
                    "wifi" -> Settings.ACTION_WIFI_SETTINGS
                    "vpn" -> Settings.ACTION_VPN_SETTINGS
                    else -> Settings.ACTION_BLUETOOTH_SETTINGS
                }
            )
            is AddonAction.SetVolume -> {
                val audio = context.getSystemService(AudioManager::class.java)
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (action.percent * max / 100f).roundToInt().coerceIn(0, max), 0)
                return
            }
            is AddonAction.Broadcast -> {
                // Always addressed to one package, never to every app
                val broadcast = Intent(action.action).setPackage(action.pkg)
                action.extras.forEach { (key, value) -> broadcast.putExtra(key, value) }
                context.sendBroadcast(broadcast)
                return
            }
        }
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
