package com.hashira.launcher.addons

import org.json.JSONArray
import org.json.JSONObject
import java.math.RoundingMode
import java.net.URI
import java.text.NumberFormat
import java.util.Locale

/** An add-on is a small JSON file: it reads a value, decides ok or not ok, and shows an indicator. It never runs code. */

/** A condition on a value read by the source, e.g. { "field": "mullvad_exit_ip", "equals": true }. */
data class AddonCondition(val field: String, val op: String, val expected: Any)

sealed interface AddonSource {
    /** GET of an https URL that answers with a JSON object. Fields: whatever the JSON has. */
    data class HttpJson(val url: String) : AddonSource

    /** GET of an https URL, the answer is ignored. Fields: up (true or false), status (HTTP code), ms (response time). */
    data class HttpStatus(val url: String) : AddonSource

    /** Opens a TCP connection to host:port. Fields: up (true or false), ms (connection time). */
    data class Tcp(val host: String, val port: Int) : AddonSource

    /** Fields: online, wifi, cellular, vpn. Read locally, no internet used. */
    data object Network : AddonSource

    /** Fields: level (0 to 100), charging. Read locally, no internet used. */
    data object Battery : AddonSource

    /** Fields: free_percent, free_gb, total_gb of the phone's storage. Read locally. */
    data object Storage : AddonSource

    /** Do Not Disturb. Fields: on (true or false), mode (all, priority, none, alarms). Read locally. */
    data object Dnd : AddonSource

    /** Fields: hour (0 to 23), minute, weekday (1 Monday to 7 Sunday), weekend (true or false). Read locally. */
    data object Time : AddonSource

    /** Fields: playing (true when any app is playing audio), volume (media volume, 0 to 100), ringer (normal, vibrate, silent). Read locally. */
    data object Audio : AddonSource
}

sealed interface AddonAction {
    data class OpenApp(val pkg: String) : AddonAction
    data class OpenUrl(val url: String) : AddonAction
    data class OpenSettings(val panel: String) : AddonAction
    data class Broadcast(val pkg: String, val action: String, val extras: Map<String, String>) : AddonAction

    /** Sets the media volume (music, video) as a percentage. It does not touch the ringer or the alarms. */
    data class SetVolume(val percent: Int) : AddonAction
}

/** [on] is "bad" (it stopped being ok), "ok" (it became ok) or "change". */
data class AddonNotify(val on: String, val title: String?, val text: String)

/**
 * An action that runs by itself when the state is reached, without a tap.
 * [on] is "bad" or "ok" (when it changes to that), "change", or "while_bad" / "while_ok" (every time it is checked in that state).
 * Actions that open apps only run while the launcher is on screen.
 */
data class AddonAuto(val on: String, val action: AddonAction)

/** How a number is shown: fixed decimals (null = as it comes), a prefix and suffix, and thousands separators. */
data class AddonFormat(val decimals: Int?, val prefix: String, val suffix: String, val group: Boolean)

data class Addon(
    val id: String,
    val name: String,
    val hosts: List<String>,
    val everyMinutes: Int,
    val source: AddonSource,
    val label: String,
    val icon: String?,
    val style: String, // "dot", "icon" or "both"
    val okWhen: AddonCondition?,
    val textField: String?,
    val format: AddonFormat?,
    val showTrend: Boolean,
    val okColor: Int,
    val badColor: Int,
    val neutralColor: Int,
    val onTap: AddonAction?,
    val notify: AddonNotify?,
    val auto: AddonAuto?,
    val description: String?
)

const val MAX_ADDON_BYTES = 8 * 1024
internal val ID_RE = Regex("^[a-z0-9][a-z0-9-]{0,39}$")
private val HOST_RE = Regex("^[a-z0-9]([a-z0-9.-]{0,251}[a-z0-9])?$")
private val FIELD_RE = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*$")
private val PKG_RE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
private val NAME_RE = Regex("^[A-Za-z0-9_.]{1,120}$")
private val HEX_RE = Regex("^#[0-9A-Fa-f]{6}$")
private val OPS = listOf("equals", "not_equals", "contains", "gt", "lt")
private val PANELS = setOf("internet", "airplane", "wifi", "vpn", "bluetooth")
private val STYLES = setOf("dot", "icon", "both")
private val AUTO_WHEN = listOf("bad", "ok", "change", "while_bad", "while_ok")
private val COLORS = mapOf(
    "green" to 0xFF4CAF50.toInt(),
    "red" to 0xFFF44336.toInt(),
    "yellow" to 0xFFFFC107.toInt(),
    "blue" to 0xFF2196F3.toInt(),
    "white" to 0xFFFFFFFF.toInt(),
    "gray" to 0xFF9E9E9E.toInt()
)

/** Checking a public website more often than every 5 minutes is not polite; the other sources can be checked every minute. */
fun minEveryMinutes(source: AddonSource): Int = if (source is AddonSource.HttpJson || source is AddonSource.HttpStatus) 5 else 1

/** Where the add-on connects, for the approval dialog (empty if it only reads the phone's own state). */
fun Addon.endpoints(): List<String> = when (val s = source) {
    is AddonSource.HttpJson, is AddonSource.HttpStatus -> hosts
    is AddonSource.Tcp -> listOf("${s.host}:${s.port}")
    AddonSource.Network, AddonSource.Battery, AddonSource.Storage, AddonSource.Dnd, AddonSource.Time, AddonSource.Audio -> emptyList()
}

/** Fails with a helpful message when the file has a key nobody knows: it is almost always a typo. */
private fun checkKeys(o: JSONObject, allowed: Set<String>, where: String) {
    o.keys().forEach { key ->
        require(key in allowed) { "unknown key \"$key\" in $where (allowed: ${allowed.joinToString()})" }
    }
}

/** Parses and validates an add-on file. Throws IllegalArgumentException with a short reason if anything is wrong. */
fun parseAddon(text: String): Addon {
    require(text.toByteArray().size <= MAX_ADDON_BYTES) { "the file is too large" }
    val root = try {
        JSONObject(text)
    } catch (e: Exception) {
        throw IllegalArgumentException("it is not valid JSON (check commas, quotes and braces)")
    }
    checkKeys(root, setOf("name", "id", "description", "hosts", "every_minutes", "source", "show", "on_tap", "notify", "auto"), "the add-on")

    val name = root.optString("name").trim()
    require(name.isNotEmpty() && name.length <= 24) { "name must have 1 to 24 characters" }
    val id = root.optString("id").ifBlank { name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-') }
    require(ID_RE.matches(id)) { "id may only use lowercase letters, digits and dashes" }

    val description = root.optString("description").trim().takeIf { it.isNotEmpty() }
    require(description == null || description.length <= 140) { "description must have up to 140 characters" }

    val declaredHosts = root.optJSONArray("hosts")?.let { arr -> (0 until arr.length()).map { arr.optString(it).lowercase() } } ?: emptyList()
    require(declaredHosts.size <= 5 && declaredHosts.all { HOST_RE.matches(it) }) { "hosts must be up to 5 plain host names, like \"example.com\"" }

    val src = root.optJSONObject("source") ?: throw IllegalArgumentException("source is missing: say where the value comes from")
    checkKeys(src, setOf("type", "url", "host", "port"), "source")
    val source: AddonSource = when (val type = src.optString("type")) {
        "http_json", "http_status" -> {
            val url = src.optString("url")
            require(url.length <= 500) { "source.url is too long" }
            val uri = try {
                URI(url)
            } catch (e: Exception) {
                throw IllegalArgumentException("source.url is not a valid URL")
            }
            require(uri.scheme == "https" && uri.userInfo == null && (uri.port == -1 || uri.port == 443)) {
                "source.url must be a plain https URL"
            }
            val host = uri.host?.lowercase() ?: throw IllegalArgumentException("source.url has no host")
            require(host in declaredHosts) { "the host \"$host\" must be listed in hosts" }
            if (type == "http_json") AddonSource.HttpJson(url) else AddonSource.HttpStatus(url)
        }
        "tcp" -> {
            val host = src.optString("host").lowercase()
            val port = src.optInt("port", 0)
            require(HOST_RE.matches(host)) { "source.host must be a host name or an IP address" }
            require(port in 1..65535) { "source.port must be a number from 1 to 65535" }
            require(host in declaredHosts) { "the host \"$host\" must be listed in hosts" }
            AddonSource.Tcp(host, port)
        }
        "network" -> AddonSource.Network
        "battery" -> AddonSource.Battery
        "storage" -> AddonSource.Storage
        "dnd" -> AddonSource.Dnd
        "time" -> AddonSource.Time
        "audio" -> AddonSource.Audio
        else -> throw IllegalArgumentException("source.type must be http_json, http_status, tcp, network, battery, storage, dnd, time or audio")
    }
    val usesNetwork = source is AddonSource.HttpJson || source is AddonSource.HttpStatus || source is AddonSource.Tcp
    // Only an add-on that connects somewhere has hosts to approve.
    val hosts = if (usesNetwork) declaredHosts else emptyList()
    val everyMinutes = root.optInt("every_minutes", 15).coerceIn(minEveryMinutes(source), 1440)

    val show = root.optJSONObject("show") ?: JSONObject()
    checkKeys(
        show,
        setOf("label", "icon", "style", "ok_when", "text_field", "format", "trend", "ok_color", "bad_color", "neutral_color"),
        "show"
    )
    val label = show.optString("label", name).trim().ifEmpty { name }
    require(label.length <= 12) { "show.label must have up to 12 characters" }
    val icon = show.optString("icon").trim().takeIf { it.isNotEmpty() }
    require(icon == null || (icon.length <= 8 && icon.none { it.isISOControl() })) { "show.icon must be one emoji or a few characters" }
    val style = show.optString("style", if (icon != null) "icon" else "dot")
    require(style in STYLES) { "show.style must be dot, icon or both" }
    require(icon != null || style == "dot") { "show.style \"$style\" needs show.icon" }
    val okWhen = show.optJSONObject("ok_when")?.let { parseCondition(it) }
    val textField = show.optString("text_field").takeIf { it.isNotBlank() }
    require(textField == null || FIELD_RE.matches(textField)) { "show.text_field is not a valid field name" }

    return Addon(
        id = id,
        name = name,
        hosts = hosts,
        everyMinutes = everyMinutes,
        source = source,
        label = label,
        icon = icon,
        style = style,
        okWhen = okWhen,
        textField = textField,
        format = show.optJSONObject("format")?.let { parseFormat(it) },
        showTrend = show.optBoolean("trend", false),
        okColor = parseColor(show.optString("ok_color", "green")),
        badColor = parseColor(show.optString("bad_color", "red")),
        neutralColor = parseColor(show.optString("neutral_color", "white")),
        onTap = root.optJSONObject("on_tap")?.let { parseAction(it, "on_tap") },
        notify = root.optJSONObject("notify")?.let { parseNotify(it) },
        auto = root.optJSONObject("auto")?.let { parseAuto(it) },
        description = description
    )
}

private fun parseColor(value: String): Int {
    COLORS[value.lowercase()]?.let { return it }
    require(HEX_RE.matches(value)) { "colors are green, red, yellow, blue, white, gray or #RRGGBB" }
    return 0xFF000000.toInt() or value.substring(1).toInt(16)
}

private fun parseFormat(o: JSONObject): AddonFormat {
    checkKeys(o, setOf("decimals", "prefix", "suffix", "group"), "show.format")
    val decimals = if (o.has("decimals")) o.optInt("decimals", -1) else null
    require(decimals == null || decimals in 0..8) { "show.format.decimals must be from 0 to 8" }
    val prefix = o.optString("prefix")
    val suffix = o.optString("suffix")
    require(prefix.length <= 6 && suffix.length <= 6) { "show.format.prefix and suffix can have up to 6 characters" }
    return AddonFormat(decimals, prefix, suffix, o.optBoolean("group", false))
}

private fun parseCondition(o: JSONObject): AddonCondition {
    checkKeys(o, setOf("field") + OPS, "show.ok_when")
    val field = o.optString("field")
    require(FIELD_RE.matches(field)) { "show.ok_when.field is not a valid field name" }
    for (op in OPS) {
        if (o.has(op)) {
            val expected = o.get(op)
            require(expected is Boolean || expected is Number || expected is String) { "show.ok_when.$op must be a text, a number or true/false" }
            return AddonCondition(field, op, expected)
        }
    }
    throw IllegalArgumentException("show.ok_when needs one of: ${OPS.joinToString()}")
}

private fun parseAction(o: JSONObject, where: String, extraKeys: Set<String> = emptySet()): AddonAction {
    checkKeys(o, setOf("type", "package", "url", "panel", "action", "extras", "volume") + extraKeys, where)
    return when (o.optString("type")) {
        "open_app" -> {
            val pkg = o.optString("package")
            require(PKG_RE.matches(pkg)) { "$where.package is not a valid package name" }
            AddonAction.OpenApp(pkg)
        }
        "open_url" -> {
            val url = o.optString("url")
            val uri = try {
                URI(url)
            } catch (e: Exception) {
                throw IllegalArgumentException("$where.url is not a valid URL")
            }
            require(url.length <= 500 && uri.scheme == "https" && uri.host != null) { "$where.url must be an https URL" }
            AddonAction.OpenUrl(url)
        }
        "open_settings" -> {
            val panel = o.optString("panel")
            require(panel in PANELS) { "$where.panel must be one of: ${PANELS.joinToString()}" }
            AddonAction.OpenSettings(panel)
        }
        "set_volume" -> {
            require(o.has("volume")) { "$where.volume is required (0 to 100)" }
            val volume = o.optInt("volume", -1)
            require(volume in 0..100) { "$where.volume must be a number from 0 to 100" }
            AddonAction.SetVolume(volume)
        }
        "broadcast" -> {
            val pkg = o.optString("package")
            val action = o.optString("action")
            require(PKG_RE.matches(pkg)) { "$where.package is required for a broadcast" }
            require(NAME_RE.matches(action)) { "$where.action is not valid" }
            val extras = LinkedHashMap<String, String>()
            o.optJSONObject("extras")?.let { e ->
                require(e.length() <= 8) { "$where.extras can have up to 8 entries" }
                e.keys().forEach { key ->
                    require(NAME_RE.matches(key)) { "$where.extras has an invalid name" }
                    val value = e.optString(key)
                    require(value.length <= 200) { "$where.extras values can have up to 200 characters" }
                    extras[key] = value
                }
            }
            AddonAction.Broadcast(pkg, action, extras)
        }
        else -> throw IllegalArgumentException("$where.type must be open_app, open_url, open_settings, set_volume or broadcast")
    }
}

/** An automatic action: `when` plus the same keys as a tap action. Only the safest actions may repeat on every check. */
private fun parseAuto(o: JSONObject): AddonAuto {
    val on = o.optString("when", "bad")
    require(on in AUTO_WHEN) { "auto.when must be one of: ${AUTO_WHEN.joinToString()}" }
    val action = parseAction(o, "auto", setOf("when"))
    require(!on.startsWith("while_") || action is AddonAction.SetVolume) {
        "auto.when \"$on\" repeats on every check, so it only works with set_volume"
    }
    return AddonAuto(on, action)
}

private fun parseNotify(o: JSONObject): AddonNotify {
    checkKeys(o, setOf("when", "title", "text"), "notify")
    val on = o.optString("when", "bad")
    require(on == "bad" || on == "ok" || on == "change") { "notify.when must be bad, ok or change" }
    val text = o.optString("text").trim()
    require(text.isNotEmpty() && text.length <= 120) { "notify.text must have 1 to 120 characters" }
    return AddonNotify(on, o.optString("title").trim().takeIf { it.isNotEmpty() }?.take(60), text)
}

/** Reads a dotted path like "location.city" or "items.0.name" from a JSON value; null if it is not there. */
fun jsonPath(root: Any?, path: String): Any? {
    var current: Any? = root
    for (part in path.split('.')) {
        val node = current
        current = when (node) {
            is JSONObject -> if (node.has(part)) node.get(part) else return null
            is JSONArray -> {
                val index = part.toIntOrNull()
                if (index == null || index !in 0 until node.length()) return null
                node.get(index)
            }
            else -> return null
        }
    }
    return if (current === JSONObject.NULL) null else current
}

/** Every value of a JSON object as "path = value" lines (up to 40), so an author can see the names to use. */
fun flattenJson(node: Any?, prefix: String = "", depth: Int = 0, out: MutableList<String> = ArrayList()): List<String> {
    if (out.size >= 40) return out
    when (node) {
        is JSONObject ->
            if (depth >= 4) out.add("$prefix = {...}")
            else node.keys().forEach { key -> flattenJson(node.get(key), if (prefix.isEmpty()) key else "$prefix.$key", depth + 1, out) }
        is JSONArray ->
            if (depth >= 4) out.add("$prefix = [...]")
            else for (i in 0 until minOf(node.length(), 5)) flattenJson(node.get(i), "$prefix.$i", depth + 1, out)
        else -> out.add("$prefix = ${node.toString().take(60)}")
    }
    return out
}

private fun number(v: Any?): Double? = when (v) {
    is Number -> v.toDouble()
    is String -> v.toDoubleOrNull()
    else -> null
}

private fun same(a: Any, b: Any): Boolean {
    if (a is Boolean || b is Boolean) return a.toString() == b.toString()
    val x = number(a)
    val y = number(b)
    return if (x != null && y != null) x == y else a.toString() == b.toString()
}

/** True if [actual] satisfies the condition. */
fun AddonCondition.test(actual: Any): Boolean = when (op) {
    "equals" -> same(actual, expected)
    "not_equals" -> !same(actual, expected)
    "contains" -> actual.toString().contains(expected.toString(), ignoreCase = true)
    "gt" -> number(actual)?.let { a -> number(expected)?.let { b -> a > b } } ?: false
    "lt" -> number(actual)?.let { a -> number(expected)?.let { b -> a < b } } ?: false
    else -> false
}

/** The text shown next to the indicator: the value (formatted if asked) and, if asked, an arrow for the last change. */
fun Addon.displayText(raw: String?, trend: Int, locale: Locale): String? {
    if (raw == null) return null
    val value = raw.toDoubleOrNull()
    var text = when {
        value != null && format != null -> {
            val nf = NumberFormat.getNumberInstance(locale)
            nf.isGroupingUsed = format.group
            nf.roundingMode = RoundingMode.HALF_UP
            if (format.decimals != null) {
                nf.minimumFractionDigits = format.decimals
                nf.maximumFractionDigits = format.decimals
            }
            format.prefix + nf.format(value) + format.suffix
        }
        format != null -> format.prefix + raw + format.suffix
        // 76975.0 reads better as 76975
        value != null && value == Math.floor(value) && Math.abs(value) < 1e15 -> value.toLong().toString()
        else -> raw
    }
    if (showTrend && trend != 0) text += if (trend > 0) " ▲" else " ▼"
    return text
}
