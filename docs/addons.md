# hashira add-ons

**English** · [Español](addons.es.md) · [日本語](addons.ja.md)

An add-on is a small JSON file that **checks something** and shows an indicator on the home screen: a colored dot, an emoji, a value. Is my VPN on? Is my site up? Is my home server running? What is the price of Bitcoin?

An add-on is only data. It **cannot run code**: hashira reads a value, compares it and draws it.

## Your first add-on in two minutes

1. Open Settings → Add-ons → **Write or paste an add-on**. The box already has a working example.
2. Tap **Check**. hashira tells you if something is wrong, with the exact name of the problem. Then it shows what the add-on will do, and nothing is installed until you tap **Add**.
3. A dot appears under the header: green if a VPN is active, red if not.

That example uses the `network` source, so it needs no internet. Everything below builds on it.

Prefer not to write anything? **Browse ready-made add-ons** has the recipes below and a few more. Tap one to see what it does, then add it.

## Build one step by step

Start with the smallest add-on that does something. Add one piece at a time and use **Check** after each change.

**Step 1: where the value comes from.** Only `name` and `source` are required.

```json
{ "name": "My check", "source": { "type": "network" } }
```

**Step 2: what to show.** `show.label` is the text next to the dot. `ok_when` decides when the dot is green.

```json
{
  "name": "My check",
  "source": { "type": "network" },
  "show": { "label": "VPN", "ok_when": { "field": "vpn", "equals": true } }
}
```

**Step 3: see which values you can use.** Tap the add-on in Settings (or long press its indicator). At the bottom, **Values it reads** lists every name and value it found, for example `vpn = true`. Those are the names you can use in `field` and `text_field`. This is the fastest way to write an add-on for any web API.

**Step 4: show a value instead of only a color.** `text_field` shows a value next to the label. Without `ok_when`, the indicator has no good or bad state, it only shows the value.

**Step 5: make it yours.** Add an emoji with `icon`, format numbers with `format`, choose what a tap does with `on_tap`, and ask for a notification with `notify`. Everything is explained below.

If the dot is gray, the check could not be done. Open the add-on's details: **Last problem** says why (no network, the API answered with an error, a field was not found...).

## Recipes

Copy any of these into **Write or paste an add-on**. They are also in [`examples/addons`](../examples/addons).

### Is my traffic going through Mullvad?

```json
{
  "name": "Mullvad",
  "hosts": ["am.i.mullvad.net"],
  "source": { "type": "http_json", "url": "https://am.i.mullvad.net/json" },
  "show": {
    "label": "VPN",
    "text_field": "country",
    "ok_when": { "field": "mullvad_exit_ip", "equals": true }
  },
  "on_tap": { "type": "open_settings", "panel": "vpn" },
  "notify": { "when": "bad", "title": "Mullvad", "text": "Your traffic is not going through Mullvad" }
}
```

### Is my website up? (and how fast)

`http_status` only asks for the HTTP status and measures the time. It never reads the page.

```json
{
  "name": "My site",
  "hosts": ["example.com"],
  "every_minutes": 5,
  "source": { "type": "http_status", "url": "https://example.com/" },
  "show": {
    "label": "Site",
    "icon": "🌐",
    "style": "both",
    "text_field": "ms",
    "format": { "suffix": " ms" },
    "ok_when": { "field": "up", "equals": true }
  },
  "notify": { "when": "bad", "text": "The site is down" }
}
```

### Is my home server running?

`tcp` opens a connection to a port and closes it right away, so you can check any service (here 2283, for example Immich). The host must also be listed in `hosts`.

```json
{
  "name": "Home server",
  "hosts": ["192.168.1.20"],
  "source": { "type": "tcp", "host": "192.168.1.20", "port": 2283 },
  "show": { "label": "Server", "icon": "🖥️", "ok_when": { "field": "up", "equals": true } },
  "notify": { "when": "change", "text": "The home server changed state" }
}
```

### The price of Bitcoin, with an arrow when it moves

A value with no `ok_when`. `format` writes `$76,975`, and `trend` adds ▲ or ▼ for the direction of the last change.

```json
{
  "name": "Bitcoin",
  "hosts": ["api.coingecko.com"],
  "every_minutes": 15,
  "source": {
    "type": "http_json",
    "url": "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=usd"
  },
  "show": {
    "label": "BTC",
    "icon": "₿",
    "text_field": "bitcoin.usd",
    "trend": true,
    "format": { "decimals": 0, "prefix": "$", "group": true }
  }
}
```

To be told when it goes above a price, add `"ok_when": { "field": "bitcoin.usd", "gt": 100000 }` and `"notify": { "when": "ok", "text": "Bitcoin went above $100,000" }` (see `bitcoin-alert.json`).

### More ideas

- **Airplane mode shortcut:** `network` source, `ok_when` `online` equals `true`, `on_tap` `open_settings` with `airplane`.
- **Low battery:** `battery` source, `ok_when` `level` greater than `20`, `notify` when `bad`.
- **Low storage:** `storage` source, `ok_when` `free_percent` greater than `15`, `notify` when `bad`.
- **Do Not Disturb:** `dnd` source, no `ok_when`, `text_field` `mode`.
- **Something only on weekends:** `time` source, `ok_when` `weekend` equals `true`.
- **Silence the media volume when nothing is playing:** `audio` source and an `auto` action (see below).
- **Any API that returns JSON:** `http_json`, then look at **Values it reads** to find the field.

## Reference

### Top level

| Key | Meaning |
| --- | --- |
| `name` | Name, 1 to 24 characters. |
| `description` | Optional. A short sentence (up to 140 characters) shown in the list of ready-made add-ons. |
| `id` | Optional. Lowercase letters, digits and dashes. By default it comes from the name. Installing another add-on with the same `id` replaces it. |
| `hosts` | Sites or servers the add-on connects to (up to 5). Required when the source uses the internet. |
| `every_minutes` | How often to check, while the launcher is visible. Default 15. You can change it later in the add-on's details. Minimum 5 for `http_json` and `http_status`, 1 for the others. |
| `source` | Where the value comes from. |
| `show` | How it looks. |
| `on_tap` | What a tap does. |
| `notify` | A notification when the state changes. |
| `auto` | An action that runs by itself (see below). |

hashira rejects keys it does not know and tells you the allowed ones, so a typo never goes unnoticed.

### Sources

| `source.type` | Extra keys | Values you can use | Internet |
| --- | --- | --- | --- |
| `http_json` | `url` (https) | Any value of the JSON object the URL returns. Nested values with dots: `location.city`, `items.0.name`. | Yes, only the hosts you list |
| `http_status` | `url` (https) | `up` (true or false), `status` (HTTP code), `ms` (response time) | Yes |
| `tcp` | `host`, `port` | `up` (true or false), `ms` | Yes (the host you list) |
| `network` | none | `online`, `wifi`, `cellular`, `vpn` (true or false) | No |
| `battery` | none | `level` (0 to 100), `charging` (true or false) | No |
| `storage` | none | `free_percent`, `free_gb`, `total_gb` of the phone's storage | No |
| `dnd` | none | `on` (true or false), `mode` (`all`, `priority`, `none`, `alarms`) | No |
| `time` | none | `hour` (0 to 23), `minute`, `weekday` (1 Monday to 7 Sunday), `weekend` (true or false) | No |
| `audio` | none | `playing` (true if any app is playing audio), `volume` (media volume, 0 to 100), `ringer` (`normal`, `vibrate`, `silent`) | No |

If the phone has no network at all, add-ons that use the internet show gray instead of red, because the problem is not the site or the server.

### Show

| Key | Meaning |
| --- | --- |
| `label` | Short text, up to 12 characters. |
| `icon` | An emoji or a few characters. |
| `style` | `dot` (default), `icon` (only the emoji, the color of the text shows the state) or `both`. With an `icon`, the default is `icon`. |
| `ok_when` | The condition that makes it green. Use `field` and exactly one of `equals`, `not_equals`, `contains` (text), `gt` (greater than), `lt` (less than). Without it, the indicator only shows a value. |
| `text_field` | A value to show next to the label. |
| `format` | For numbers: `decimals` (0 to 8), `prefix`, `suffix` (up to 6 characters), `group` (thousands separators). |
| `trend` | `true` adds ▲ or ▼ for the direction of the last change of the value. |
| `ok_color`, `bad_color`, `neutral_color` | `green`, `red`, `yellow`, `blue`, `white`, `gray` or `#RRGGBB`. Defaults: green, red, white. |

The indicator is gray when the check could not be done.

### Tap actions (`on_tap`)

| `type` | Extra keys | What it does |
| --- | --- | --- |
| `open_app` | `package` | Opens an installed app. |
| `open_url` | `url` (https) | Opens a link in your browser. |
| `open_settings` | `panel`: `internet`, `airplane`, `wifi`, `vpn`, `bluetooth` | Opens that Android settings screen. |
| `set_volume` | `volume` (0 to 100) | Sets the media volume (music, video). It does not touch the ringer or the alarms. |
| `broadcast` | `package`, `action`, optional `extras` (text, up to 8) | Sends one signal to one app, for example to run a Tasker task. |

Without `on_tap`, a tap shows the current status.

### Notifications (`notify`)

`{ "when": "bad", "title": "optional", "text": "message" }`. `when` is `bad` (it stopped being OK), `ok` (it became OK) or `change`. The first check never notifies. hashira asks for the notification permission when you approve an add-on that uses this. Add-ons with `notify` are also checked in the background, about every 15 minutes.

### Automatic actions (`auto`)

`auto` runs an action by itself, with no tap. It has `when` plus the same keys as a tap action.

```json
{
  "name": "Silence when idle",
  "source": { "type": "audio" },
  "show": { "label": "Audio", "ok_when": { "field": "playing", "equals": true } },
  "auto": { "when": "while_bad", "type": "set_volume", "volume": 0 }
}
```

| `when` | It runs |
| --- | --- |
| `bad` or `ok` | Once, when the state changes to that one. |
| `change` | Once, whenever the state changes. |
| `while_bad` or `while_ok` | Every time it is checked while in that state. Only allowed with `set_volume`, so it can never repeat anything annoying. |

Rules that keep it safe:

- The first check never triggers anything, only a later change does.
- Add-ons with `auto` are checked every time you come back to the launcher, and then at their own interval while it stays on screen. They are **not** checked in the background (only add-ons with `notify` are).
- Actions that open an app or a screen only run while the launcher is on screen.
- You see what it will do by itself in the approval dialog, before anything is installed.

The example above is "when you return to the launcher and nothing is playing, set the media volume to 0".

## Moving, pausing and changing the interval

Tap an add-on in Settings, or **long press** its indicator on the home screen:

- **Check every:** how often it is checked.
- **Where it appears:** default, top or bottom (left, center, right), or **free**: then drag the indicator anywhere and it stays there.
- **What to show:** switch the colored dot, the icon, the label and the value on or off, one by one. At least one always stays visible. Without the dot, the color of the text shows the state.
- **Pause:** stops checking and hides it, without deleting it.
- **Check now**, **Remove**.

Under Settings → Add-ons you also choose whether default indicators show under the header, as a row of dots, or both.

## Backup

Add-ons are saved in the settings backup together with your choices for each one (interval, pause, position). When you restore a backup, hashira shows each add-on again for approval, one at a time, and you can skip any of them.

## Security

- An add-on **cannot run code**. hashira reads a value, compares it and draws it.
- It can only connect to the hosts it declares, over **https** (`tcp` aside), without cookies, extra headers or redirects, with short timeouts and a size limit (64 KB). `http_status` and `tcp` read nothing.
- You see and approve the hosts, the tap action and the notifications before anything is installed.
- Imported files stay in the app's private storage. They are part of the settings backup, but restoring a backup never installs an add-on silently: each one asks for approval again.
- Checking a site or a server tells it your IP address, as any request does. Install only add-ons you understand.

## What add-ons cannot do

- **Turn airplane mode on or off.** Android only allows that to system apps. A tap can open the airplane mode screen, or signal an automation app that has the access.
- **Turn the microphone or camera switch on or off.** Those are system privacy switches that Android keeps for itself. An add-on can only open a screen or signal an automation app that has the access.
- **Read the name of the Wi-Fi network (SSID).** Android requires the location permission for that, and hashira does not ask for it. `network.wifi` only says you are on Wi-Fi.
- **Check plain `http://` addresses.** Only https is allowed. For a service in your own network, use `tcp`.

## Tasker

`broadcast` can ask Tasker to run a task:

```json
"on_tap": {
  "type": "broadcast",
  "package": "<Tasker package name on your phone>",
  "action": "net.dinglisch.android.tasker.ACTION_TASK",
  "extras": { "task_name": "MyTask" }
}
```

Tasker only accepts it if "Allow External Access" is on in its preferences, and hashira must hold Tasker's `PERMISSION_RUN_TASKS` permission. hashira declares it, but Android grants it only if Tasker was installed **before** hashira (otherwise reinstall hashira). If you never use Tasker, you can remove that line from `AndroidManifest.xml` when building.
