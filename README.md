# Obsidian Core

Mike's own Android launcher (working name, easy to rename later) with its own MCP tools.
Package id: `com.michaellearns.obsidiancore`. Kotlin, plain Android Views, no AndroidX,
no ads, no analytics, no paid APIs. Free build on GitHub Actions.

- Download the latest APK from the Releases page:
  `https://github.com/michaellearns30-ship-it/obsidian-core/releases/latest`
- It does **not** change your home screen by itself. It is a normal HOME-capable app.
  Pick it as Home yourself when you are ready (steps below).

## What v0.10.0 has

### Look

- True black AMOLED background (`#000000`), obsidian slate cards (`#141418`),
  muted crimson (`#9E2A2B`) only for active/selected states.
- Hero ring at the top, drawn in code as an Aztec-style dial (no bitmap, no timer,
  it does not rotate and redraws only when the clock or battery changes).
  Layers from outside in: 24 starburst points, a ring of 24 small square glyph
  cells (four cardinal cells are dim crimson), 60 minute ticks, an inner ring of
  12 etched glyph panels, and a warm halo ring around the centre. All structure is
  dim slate grey; the one bright accent on the structure is the crimson pointer
  at the top.
- Centre kept exactly as in v0.1.0, not shrunk: warm white numerals (`#FFF8EC`
  time, `#F4EBDC` date, `#EDE3D2` battery and temperature) are the brightest
  thing on the ring.
- Real data only: real time, real date (`MON 21 DEC`), real battery % (with `CHG`
  when charging) and real battery temperature in °C from `BatteryManager`.
  CPU % is **not** shown: a normal app cannot read it reliably. Temperature shown is
  battery temperature, not air temperature. No decorative numbers on the ring.

### Icon size (v0.10.0)

Settings has a **LOOK** section with an **Icon size** row and five steps:
**Small, Normal, Large, Bigger, Biggest**. **Normal** is the size used in v0.9.0
and is the default.

- One choice changes the icon and its label in the home grid, the dock, the
  drawer rows and the hidden apps list together.
- Tap a step and the LOOK section redraws at once, no restart. A short sample row
  of three cells under the buttons shows the chosen icon and label size in place.
- The home screen updates as soon as you go back to it.
- Size math (5-column grid, 24 dp side padding, 4 dp gaps): on a 360 dp wide
  screen each cell is 64 dp, so the Biggest icon (62 dp) still fits with the gaps.
  Normal keeps today's sizes (grid icon 46 dp, label 11 sp; drawer icon 44 dp,
  label 10.5 sp; hidden list icon 38 dp, label 15 sp).
- Stored in `Prefs` (`icon_size`, one of `small`, `normal`, `large`, `bigger`,
  `biggest`; a missing or bad value reads as Normal). Included in the backup
  export and import under `settings.iconSize`. An old backup without it restores
  with Normal and nothing skipped. A bad value is skipped and named and falls back
  to Normal. No new permission, no new library.

### Home screen

- Mode strip with three modes: **BAY**, **FORGE**, **HOME**. Tap a mode or swipe
  left/right anywhere on the home screen to switch. Each mode has its own pinned
  grid (up to 12 apps) and its own dock (up to 5 apps).
- Icons and dock sit in the lower half for one-hand use.
- Command bar opens search: type an app name or package id, or type math
  (`2+3*4`, `(5+5)/2`, `2^8`) or a conversion (`10 km to mi`, `20 c to f`,
  `1 gb to mb`, `1.5 h to min`). No AI query yet (later pass).
- With empty search you see all installed apps. Tap to open. Long-press any app
  to pin it to the current mode's grid or dock. Long-press a pinned icon to
  remove it.
- Pinned apps are chosen by you; the launcher never pins or changes anything by itself.

### App drawer

- Open it with the **APPS ▲** handle under the mode strip, or with a swipe up on
  the home screen. Swipe down on the drawer header or list, tap the footer, or
  press Back to close it. It opens without the keyboard so the whole grid is visible.
- Search field at the top filters installed apps by name or package id.
- Category chips: **ALL, DEV, AI, 3D & AUDIO, SHOP, FAMILY**. Categories are not
  guessed: every app starts as None, and you assign it yourself. Long-press any
  app (in the drawer or in search) and pick **Category** to assign DEV, AI,
  3D & AUDIO, SHOP, FAMILY or None. A chip shows only apps assigned to it.
- Apps are grouped in A to Z sections under small crimson tags (`[ A ]`) with a
  thin etched divider line. Real installed apps only, 4-column grid, real icons
  and names. A small crimson dot under an icon means the app is pinned in the
  current mode.
- A to Z strip on the right jumps to a letter. Letters with no apps are dim.
- Tap an app to open it. Long-press to pin it or change its category.

### MCP Vault

Open the vault from the drawer's **[ MCP VAULT ]** button, from the small MCP status
chip next to the **APPS ▲** handle on the home screen (`MCP ON`, `MCP OFF`, `LINK OFF`,
`MCP PAUSED`), or from the Settings screen. The vault has:

- **Master switch** (`MCP access`): off blocks every MCP tool.
- **Link switch** (`MCP link`): off refuses every call from other chats.
- **Background listening** section: a quiet notification line and a switch. On (default):
  a foreground service keeps polling the MCP row every 4 seconds while you use other
  apps. Off: the launcher still listens while it is open on screen. On Android 13+ it
  also shows a line about the notification and a one-time **ALLOW NOTIFICATIONS** request.
- **Buffy Hands** section: a line that explains the accessibility service, a **Buffy Hands** switch (default off), a line that says whether the switch and the service are on, and an **OPEN ACCESSIBILITY SETTINGS** button.
- **Pause all**: blocks all tools for 5 minutes, 15 minutes, 1 hour or 8 hours.
- **One checkbox line per tool**: plain name (for example `Set mode`), the MCP tool id
  under it (`set_mode`), and its state: `Allowed`, `Blocked`, `Paused until HH:mm`.
  A blocked tool returns a denied answer to the caller and does nothing.
- **Pause per tool**: blocks only that tool for the chosen time. When the time runs
  out, the phone asks you again (Allow once / Always allow / Deny); it is not silently
  allowed again.

Enforcement runs in the app's MCP path before any tool runs: token, master switch,
link switch, active pause, tool checkbox, tool setting, then the pause-expired check.
A blocked call writes back a `denied` result whose text starts with `Denied:` and
names the tool (for example `Denied: tool set_mode is paused until 14:30.`), and
the tool does nothing. When everything is allowed, the 6 tools behave as before.

### Buffy Hands

Buffy Hands is an Android accessibility service (`BuffyHandsService`) that lets MCP calls
work other apps for you. It does no work until you turn on the **Buffy Hands** switch in
the MCP Vault (default off) AND enable **Obsidian Core Buffy Hands** in phone
Accessibility settings. The vault has an **OPEN ACCESSIBILITY SETTINGS** button.

Tools (same row, same gate as the other tools, results written back the same way):

| Tool | Args | Default | What it does |
| --- | --- | --- | --- |
| `bh_tap` | `x`, `y` in pixels | Ask me | Taps that point. Shows the pointer ring there. |
| `bh_swipe` | `x1`, `y1`, `x2`, `y2`, `ms` optional | Ask me | Swipes from point 1 to point 2 (default 300 ms, kept 50 to 5000 ms). Shows the ring at the end point. |
| `bh_type` | `text` | Ask me | Uses `ACTION_SET_TEXT` on the focused text field. If the field refuses, the answer says so and nothing is typed. |
| `bh_key` | `key`: `BACK`, `HOME`, `ENTER`, `DELETE`, `RECENTS` | Ask me | Sends the matching global action or key action. |
| `bh_pointer` | `x`, `y`, `show` | Ask me | Draws or hides the small pointer ring at that point. |
| `bh_screen` | none | Allowed | Returns `width`, `height` in pixels and the foreground app `package`. |

Every hands tool passes the same vault gate first: token, master, link, pause all,
per-tool checkbox and setting, pause expiry. Then the Buffy Hands switch and the
accessibility service are checked. If either is missing, the answer starts with
`Denied:` and names the tool and the missing part (for example
`Denied: Buffy Hands cannot run: the Buffy Hands switch is off in the MCP Vault. Tool: bh_tap.`),
and nothing runs. The pointer ring is a small crimson ring (40 dp) drawn as an
accessibility overlay, so it needs no extra permission and exists only while the
service is on. Taps and swipes flash the ring for 900 ms; `bh_pointer` keeps it
until hidden.

### Floating MCP button

A small round dot (48 dp) sits over any app, near the top-left edge.

- **Green** (`#4C9A62`) means the MCP link is on (connected). **Gray** (`#4A4A4E`)
  means the MCP link is off. No red.
- **Short tap** flips the MCP link on or off. It opens no screen, drawer or vault.
- **Long-press** opens the MCP Vault.
- **Drag** moves the dot. The place is saved on the phone and restored after a
  restart.
- It reads and writes the same stored value as the vault's **MCP link** switch
  (`Prefs.mcpLink` / `setMcpLink`, key `mcp_link`), so the dot, the vault switch and
  the home chip always agree. There is no separate setting for the dot.
- The dot starts when the launcher runs and the overlay permission is granted.
  The vault's **FLOATING BUTTON** section has a **Floating button** on/off switch
  (default on when the permission is granted).
- If the overlay permission is not granted, the vault shows a line about it and an
  **OPEN DISPLAY OVER OTHER APPS SETTING** button. The dot appears after that is
  granted. Without it the launcher works exactly as in v0.3.0.

### Background listening

The MCP bridge polling runs in a foreground service (`McpPollService`) with a quiet
persistent notification: **Obsidian Core MCP is listening**. It polls the same
`obsidian-core-room` row about every 4 seconds, also when Brave or another app is on
screen. The vault gate is unchanged and runs before every tool in the background too:
token, master, link, pause all, per-tool checkbox and setting, and pause expiry.
Denied calls write the same `denied` answer to the row. "Ask me" tools show the same
Allow once / Always allow / Deny prompt over the app you are using (press Back counts
as Deny).

- Starts when the launcher runs, if MCP access, MCP link and Background listening are on.
- Stops as soon as MCP access or MCP link is switched off in the vault.
- Starts again after a reboot only if it was on before (the switches are stored on the phone).
- Restarts after the system kills it (`START_STICKY`). On Android 15 the system stops
  data-sync foreground services after 6 hours; the service then stops cleanly.
- If you turn Background listening off, the launcher still polls while its screen is open.
- The floating MCP dot is separate and works the same as in v0.4.0.

### Settings

Settings (gear button on the command bar) has seven parts:

1. **MCP tools**: each tool has a three-state switch.
   - **Allowed**: the AI can run it without asking.
   - **Ask me**: the tool is off until the AI asks. The phone shows a prompt with
     the tool name and what it wants to do. You tap **Allow once**, **Always allow**
     or **Deny**. The answer goes back as the tool result.
   - **Blocked**: refused every time, no prompt.
   - Any tool not in the list is refused. Any command with a wrong or missing
     token is refused.
2. **Recent tool requests**: a log of the last 40 requests and results (time, tool,
   args, status, result text).
3. **LOOK**: the **Icon size** row with five steps and a sample row (see Icon size above).
4. **Gestures**: three rows, one picker each (see Home screen gestures below).
5. **Hidden apps**: PIN buttons, the hidden list button, and a searchable app list with a checkbox each (see Hidden apps with a PIN below).
6. **Backup**: EXPORT BACKUP and IMPORT BACKUP buttons (see Backup and restore below).
7. **MCP bridge**: row id, table, base URL, token, last poll and last error.

Defaults: `launcher_status` and `read_notes` are Allowed; `set_mode`,
`launch_app`, `open_url` and `write_note` are Ask me. Nothing is Blocked by default.

### Hidden apps with a PIN (v0.9.0)

The Settings screen has a **HIDDEN APPS** section. This hides apps from this launcher and asks for a PIN before the hidden list opens. **It is not encryption and not a system app lock.** Other apps and Android Settings still show the app.

- **CHOOSE HIDDEN APPS**: a searchable list of installed apps with a checkbox each (`[x]` means hidden). Checked apps disappear from the app drawer, search results, the home grid and dock, and the app picker used by gestures. They open only from the hidden list. A gesture set to a hidden app shows "That app is hidden. Open it from the hidden list." Pins and categories are kept; the app shows again when you uncheck it.
- **SET PIN**: 4 to 8 digits, typed twice. Only a salted hash (PBKDF2 with HMAC-SHA256) and its salt are stored in `Prefs`, never the digits. No outside library is used.
- **CHANGE PIN** and **REMOVE PIN** ask for the current PIN first. Removing the PIN keeps apps hidden; the hidden list opens freely again.
- **OPEN HIDDEN APPS** opens the hidden list. With a PIN set it shows a numeric pad first. A wrong PIN shows "Wrong PIN." After five wrong tries in a row there is a short wait (5 s, then 10 s, 20 s, 40 s, and 60 s at most). It is never a permanent lockout, and a correct PIN resets the tries. With no PIN set the list opens without a prompt and says "No PIN set. Anyone can open this list." Tapping an app opens it and leaves the list.

The hidden app list and the salted PIN hash + salt are part of the backup export and import under `settings.hidden`. An old backup without hidden settings restores normally with nothing hidden and nothing skipped. A bad PIN hash or salt in a file is skipped and named (`hidden.pinHash`, `hidden.pinSalt`); the hidden app list still restores. No new permission.

### Home screen gestures (v0.8.0)

Settings has a **GESTURES** section with three rows. Tap a row to pick its action:

- **Double tap**: double tap on empty home screen space.
- **Two-finger swipe up**: swipe up with two fingers on the home screen.
- **Two-finger swipe down**: swipe down with two fingers on the home screen.

Each row can be set to: **Off** (default), **Open an app** (installed app list with a search box), **Open the app drawer**, **Open search** (the command bar), **Open the MCP Vault**, **Open Settings**, or **Open a link** (a link that starts with `http://` or `https://`). A one-line hint under each row says `Not set` or what it will do, for example `Open Brave`.

Gestures work only on empty home screen space. Taps on icons, the dock, the mode strip and the **APPS ▲** handle keep working as before. The one-finger swipes still work: left or right changes mode, swipe up opens the drawer. Two-finger touches are tracked separately and never reach the one-finger swipe detector, so a two-finger swipe does not change mode or open the drawer by accident.

Choices are stored on the phone in `Prefs` (`gesture_double_tap`, `gesture_two_finger_up`, `gesture_two_finger_down` as short text such as `app:com.brave.browser`, `search`, `url:https://example.com`) and are part of the backup export and import under `settings.gestures`. An old v0.7.0 backup with no gestures restores normally and keeps the Off defaults. Unknown gesture keys or bad values are skipped and named. No new permission, no extra service.

### Backup and restore (v0.7.0)

The Settings screen has a **BACKUP** section with two buttons. A status line under them says what happened last.

- **EXPORT BACKUP** opens the phone's own save picker (`ACTION_CREATE_DOCUMENT`). Pick Drive, Downloads or any folder. The launcher writes one JSON file named `obsidian-core-backup-YYYYMMDD-HHmm.json`. The file holds: the app version, current mode, the three modes with their pinned apps and dock apps, app categories, all MCP vault settings (master, link, per-tool checkbox and setting, active pauses), the floating button on/off and its saved position, background listening on/off, Buffy Hands on/off, icon size, gestures, and hidden apps with the salted PIN hash and its salt. It does **not** hold the MCP token or the PIN digits. Notes are **not** included, and the file says so in its `notes` part.
- **IMPORT BACKUP** opens the phone's own open picker (`ACTION_OPEN_DOCUMENT`). It checks the file is an Obsidian Core backup with a version field. Then it asks one question: **"This replaces your current settings. Continue?"** On Continue it applies every known setting, syncs the dot and background services to the restored switches, and shows **"Restored 3 modes, 27 pins, 12 categories, vault settings."** (pins counts grid pins plus dock apps). If the file has unknown keys, unknown tool ids or a wrong value type, those parts are skipped and named after the count, for example `Skipped unknown settings: futureSetting.` Nothing crashes.
- On a bad, empty or foreign file it shows **"That file is not an Obsidian Core backup."** and changes nothing.
- No new permission, no paid service; the phone's own picker and storage access are used.

### Permissions

- `INTERNET`: needed for polling the MCP row.
- `SYSTEM_ALERT_WINDOW` (Display over other apps): needed for the floating MCP dot.
  It is asked once from the MCP Vault; without it the dot does not show and the
  rest of the launcher works as before.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_DATA_SYNC`: needed for the background
  listening service on Android 14+.
- `POST_NOTIFICATIONS`: needed on Android 13+ to show the quiet listening notification.
  It is asked once from the MCP Vault, with a clear line. Without it the service still
  listens, but the notification is hidden; the vault shows a button to open the setting.
- `RECEIVE_BOOT_COMPLETED`: needed to start background listening again after a reboot
  only if it was on before.
- `BIND_ACCESSIBILITY_SERVICE` is declared on the Buffy Hands accessibility service
  (not a `uses-permission`). Android allows only the system to bind it, and it does
  nothing until you enable it in Accessibility settings.

No notification reading, SMS, files, contacts, screen capture, force-stop, private
DNS or Alert Slider control.

## Install on the OnePlus 12 (phone only)

1. On the phone, open
   `https://github.com/michaellearns30-ship-it/obsidian-core/releases/latest`
   and tap `obsidian-core-v0.10.0-debug.apk`.
   This build uses a new debug key. If the install is refused, uninstall v0.9.0
   first (export your settings from Settings > BACKUP before you uninstall). After this build, export your settings from Settings > BACKUP before
   every future uninstall, then import them after the new build installs. Uninstalling clears the vault settings and the dot's saved place.
2. If Android asks, allow your browser (Brave) to install unknown apps.
3. Open the APK and install. Keep your current launcher.
4. To try it as Home: press Home, choose **Obsidian Core** in the launcher picker
   and tap **Always** (Android Settings > Apps > Default apps > Home app also works).
   Your old launcher stays installed; switch back any time in the same setting.

## MCP bridge (cloud, no port or tunnel)

The app polls one row in the existing Supabase project. Same pattern as Blend Mobile's MCP.

- Project URL: `https://tlkvwteyhlplrnszjhqv.supabase.co`
- Table: `public.workshop_ledger`
- Row id: `obsidian-core-room`
- Publishable key: `sb_publishable_rqTZkbcMU_wDP2Gx3bAlGA_93DZvSr8`
- Shared token: `oc-7f3a9c2e1b6d4f80` (kept in row `data.token` and inside the app;
  every command must carry `"token": "oc-7f3a9c2e1b6d4f80"`)
- Poll interval: every 4 seconds, run by the foreground service while Background
  listening is on (MCP access and link on), also when another app is on screen. With
  Background listening off, polling runs only while an Obsidian Core screen is visible.

### Row shape

The table has columns `id` (text, primary key), `version` (int), `data` (jsonb),
`updated_at` (timestamptz). The app reads and writes `data` and bumps `version`.

```json
{
  "id": "obsidian-core-room",
  "version": 1,
  "data": {
    "page": { "clientId": "page-xxxxxxxxxxxx", "connectedAt": 1790000000000, "lastSeen": 1790000004000 },
    "room": "obsidian-core-room",
    "token": "oc-7f3a9c2e1b6d4f80",
    "commands": [
      {
        "id": "cmd-1790000000000-a1b2c3d4",
        "command": "set_mode",
        "args": { "mode": "FORGE" },
        "token": "oc-7f3a9c2e1b6d4f80",
        "from": "Buffy",
        "status": "pending",
        "ts": 1790000000000
      }
    ],
    "createdAt": "2026-12-22T00:00:00.000Z",
    "updatedAt": "2026-12-22T00:00:04.000Z"
  }
}
```

When the app finishes a command it writes back onto that command:

```json
{
  "id": "cmd-1790000000000-a1b2c3d4",
  "status": "done",
  "doneAt": 1790000001200,
  "result": {
    "text": "Mode switched to FORGE.",
    "status": "done",
    "ts": 1790000001200,
    "ms": 4,
    "data": { "mode": "FORGE" }
  }
}
```

- `status` is `pending`, `done` or `error`. The app only reads `pending` commands.
- `result.status` is `done`, `error`, `denied` or `refused`.
  - `error`: the tool ran but failed (for example app not found).
  - `refused` (command `status: "error"`): wrong or missing token, unknown tool,
    or the tool is Blocked. No prompt.
  - `denied` (command `status: "done"`): Mike tapped Deny.
- The app keeps at most 30 commands in the row (oldest are dropped).
- Writes use `PATCH ...?id=eq.obsidian-core-room&version=eq.<version>` with
  `Prefer: return=representation`; on a version clash the app re-reads and retries.
- The app creates the row itself if it is missing, using the same shape.

### MCP server side (Buffy)

To call a tool, read the row with the publishable key, add a command object to
`data.commands` (with a unique `id`, `command`, `args`, `token`, `from`,
`status: "pending"`, `ts`), bump `version`, and `PATCH` the row. Then poll the row
until that command's `status` is not `pending`, and read `result.text` /
`result.status` / `result.data`.

Example REST calls (key = publishable key):

```sh
# read the row
curl "https://tlkvwteyhlplrnszjhqv.supabase.co/rest/v1/workshop_ledger?id=eq.obsidian-core-room&select=*" \
  -H "apikey: sb_publishable_rqTZkbcMU_wDP2Gx3bAlGA_93DZvSr8" \
  -H "Authorization: Bearer sb_publishable_rqTZkbcMU_wDP2Gx3bAlGA_93DZvSr8"

# write a command (send the whole data object with the new command added and version+1)
curl -X PATCH "https://tlkvwteyhlplrnszjhqv.supabase.co/rest/v1/workshop_ledger?id=eq.obsidian-core-room&version=eq.1" \
  -H "apikey: sb_publishable_rqTZkbcMU_wDP2Gx3bAlGA_93DZvSr8" \
  -H "Authorization: Bearer sb_publishable_rqTZkbcMU_wDP2Gx3bAlGA_93DZvSr8" \
  -H "Content-Type: application/json" \
  -H "Prefer: return=representation" \
  -d '{"version":2,"data":{ "...full data...": "with the new pending command in commands" }}'
```

### Exact tool list and args (v1)

| Tool | Args | Default | What it does |
| --- | --- | --- | --- |
| `launcher_status` | none | Allowed | Returns `mode`, `batteryPct`, `charging`, `batteryTempC`, `time`, `date`, `tools` (each tool's setting). |
| `set_mode` | `mode`: `BAY` or `FORGE` or `HOME` | Ask me | Switches the launcher mode. |
| `launch_app` | `name`: app name or package id (keys `name`, `package`, `app` or `id` accepted) | Ask me | Opens an installed app the launcher can see. Not found returns an error that says so. |
| `open_url` | `url`: http or https link | Ask me | Opens the link in the default browser. Other schemes are refused. |
| `write_note` | `text`: short note text (key `note` accepted) | Ask me | Saves a note in the launcher's local notes list. |
| `read_notes` | none | Allowed | Lists the saved notes; `data.notes` is a list of `{ "text", "at" }`. |

`read_notes` is the companion of `write_note` (item 5 of the spec). These six are
the v1 list. v0.6.0 adds the six Buffy Hands tools (`bh_tap`, `bh_swipe`, `bh_type`,
`bh_key`, `bh_pointer`, `bh_screen`) with the same gate and the Buffy Hands switch
plus accessibility service check. Out of scope for now: notification reading, SMS,
files, contacts, screen capture, force-stop, private DNS, Alert Slider.

Notes are kept in the app's private storage on the phone, not in the cloud.
Tool settings, pinned apps, dock and the log are also stored on the phone only.

## Build

Needs JDK 17 and Android SDK platform 35, build-tools 35.0.0. Gradle 8.7 (installed by
`gradle/actions/setup-gradle` in CI), AGP 8.6.1, Kotlin 2.0.21, minSdk 26, targetSdk 35. Only test dependencies are
JUnit 4 and org.json (JVM test only).

```sh
gradle testDebugUnitTest
gradle assembleDebug
```

GitHub Actions (`.github/workflows/release.yml`) runs both jobs on push to `main`,
then uploads `obsidian-core-v<version>-debug.apk` and its `.sha256` as an artifact
and attaches them to the GitHub Release for that version. The APK is debug-signed.
Free tier only: public repo, standard `ubuntu-latest` runner, no paid services.

## Tested and not tested (v0.10.0)

Tested on GitHub Actions (JVM unit tests, no phone):
- Permission gate: Allowed runs, Ask asks, Blocked refuses, wrong/missing token
  refuses even for Allowed tools, unknown tool refuses, Allow once / Always allow /
  Deny answers, only Always allow persists.
- MCP Vault logic: each of the 6 tools blocked by its checkbox or setting is denied
  with a message naming the tool; master off denies every tool by name; link off
  denies by name; active per-tool pause and pause-all deny with `paused until HH:mm`;
  an expired tool pause or pause-all asks Mike again instead of running; an expired
  pause stays blocked when the checkbox is off; wrong token and unknown tool deny;
  everything allowed keeps the old behavior (Allowed runs, Ask asks).
- Row codec: row shape, pending parsing, missing token, missing args, apply result,
  command cap, full server-to-app round trip.
- Math and unit conversions, app search and launch matching, tool catalog contents.
- Drawer index: A to Z sorting, category filter, query filter inside a category,
  first-letter tags with `#` last, category parsing.
- Floating MCP dot logic: the dot and the vault switch use the same link key
  (`mcp_link`); a short tap flips the link; the vault switch sees the new value at
  once and the dot sees the vault switch; the dot position is clamped on screen;
  the saved position keys round-trip.
- Background listening logic: the service runs only when master, link and the
  Background listening switch are on; it stops when master, link or the switch is
  off; the background gate still denies for master off, link off, checkbox off,
  blocked tool, active pause and pause-all, asks again on expired pause, asks for
  Ask tools, runs Allowed tools and denies a bad token.
- Buffy Hands logic: all six hands tools are in the catalog with plain names;
  allowed tools run and Ask tools ask when the switch and service are on; the switch
  off denies each tool and says the switch is off; the service not enabled denies
  each tool and says the service is not enabled; both missing names both; master
  off, link off, checkbox off, blocked setting, active pause and pause-all deny with
  `Denied:` and the tool id; an expired pause asks again; a bad token denies first;
  key names parse; swipe duration defaults and clamps; points must be inside the
  screen.
- Backup and restore logic: a full round trip (export, read back, every value the
  same); the file has the app id, backup flag, version, app version and time; the
  file never contains the MCP token or notes, and says notes are not included; the
  restore message counts modes, pins and categories; a bad, foreign, empty or
  blank file is rejected; a missing, zero or text version is rejected; an unknown
  setting key is skipped and named while known settings still restore; unknown
  tool ids, an unknown permission and wrong value types are skipped; a newer file
  version still restores known settings; a minimal file uses defaults.
- Home screen gestures logic: action encode and decode round trip for every kind
  (app, drawer, search, vault, settings, link); Off and bad values decode to Off;
  only http and https links are accepted; hints (`Not set`, `Open Brave`, and the
  rest); storage round trip through the `gesture_<key>` names; a two-finger drag
  maps only to the two-finger up/down triggers and never to the double tap, and
  short or sideways drags do nothing; a double tap counts only with one finger;
  backup round trip with gestures included; an old v0.7.0 backup without gestures
  restores with no skipped names and keeps the Off defaults; unknown gesture keys
  and bad action values are skipped and named while good ones restore; the file
  has no MCP token.
- Hidden apps and PIN logic: right PIN passes and wrong PIN fails; 4 and 8
  digits accepted; short (3), long (9), blank, text and spaced PINs refused; salt
  differs each time and the hash differs with it; same PIN and salt gives the same
  hash; only a hash and a salt are in the record, not the digits; a bad record
  (empty, wrong length, not hex, wrong salt, mismatched hash) is refused; the wait
  is 0 for fewer than five wrong tries, then 5, 10, 20, 40 and 60 s, never shrinks
  and never passes one minute; wrong tries lock after the fifth and grow with time;
  hidden apps are filtered from the drawer list, drawer search, search results and
  the gesture app picker and are not found for launch; the hidden list shows only
  hidden installed apps, A to Z; nothing hidden keeps every app visible; backup
  round trip with hidden apps and the PIN hash; the file has plain `hidden.apps`,
  `pinHash` and `pinSalt` and never the PIN digits; an old v0.8.0 backup without
  hidden settings restores with nothing hidden and nothing skipped; a bad PIN
  hash, missing salt or text hash is skipped and named while hidden apps restore;
  an unknown hidden key, a non-list `apps` or a bad `apps` entry is skipped; a
  non-object `hidden` is skipped; the file has no MCP token.
- Icon size logic: the five steps exist in order with Normal as the default;
  parsing accepts the id or the label in any case; a bad or missing value falls
  back to Normal; storage round trip for all five steps; sizes for the grid icon
  and label, drawer icon and label, and hidden list icon and label grow strictly
  in order; Normal keeps v0.9.0's sizes; a 5-column grid at Biggest fits a 360 dp
  screen with the 24 dp padding and 4 dp gaps; honest limit: Biggest does not fit
  a 5-column grid on a 280 dp screen, but every step fits 4 columns at 300 dp;
  hidden list sizes stay in range; backup round trip keeps each icon size; the
  file writes plain `"iconSize":"bigger"`; an old backup without icon size (and
  without gestures or hidden) restores with Normal and nothing skipped; a bad
  icon size in a file (text or number) is skipped and named and falls back to
  Normal; a label in another case is accepted; the file has no MCP token.
- Debug APK builds and the manifest has the `HOME` category, exactly six
  permissions (`INTERNET`, `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`),
  the `BuffyHandsService` accessibility service, and `BIND_ACCESSIBILITY_SERVICE`
  declared on that service.

Tested on the OnePlus 12 by Mike (v0.1.0): install, Home picker, ring with real
20:34 / BAT 82% / TEMP 31.0°C, mode strip and command bar.

Not tested on a phone in v0.3.0:
- The MCP Vault screen: master switch, link switch, checkboxes, pause dialogs,
  and the `MCP ON` / `MCP OFF` / `LINK OFF` chip on the home screen.
- That a blocked tool really returns a `denied` answer to the caller.
- That a pause that runs out brings up the Allow once / Always allow / Deny prompt.
- The v0.2.0 ring drawing and drawer on screen (still not phone-tested).

Not tested on a phone in v0.4.0:
- Granting the overlay permission from the vault button and the dot appearing.
- That the dot sits over other apps, turns gray on a tap and green on the next tap.
- That the vault **MCP link** switch and the home chip follow the dot.
- Long-press to open the vault, drag to move, and that the position stays after
  a restart.

Not tested on a phone in v0.5.0:
- The notification permission request, and the quiet listening notification showing.
- That a test call reaches the phone while Brave or another app is on screen.
- That switching MCP access or MCP link off stops listening, and that a reboot starts
  it again only when it was on before.
- The Allow once / Always allow / Deny prompt over another app.
- The v0.4.0 floating dot, the vault switches and pauses (still not phone-tested).
- The v0.2.0 ring drawing and drawer on screen (still not phone-tested).

Not tested on a phone in v0.6.0:
- Enabling Obsidian Core Buffy Hands in Accessibility settings from the vault button.
- The real tap, swipe, typing (ACTION_SET_TEXT), key actions and pointer ring on a phone.
  These need a real screen and a real accessibility connection, so they cannot be tested here.
- The vault Buffy Hands section and the hands tool lines in the vault list.

Not tested on a phone in v0.7.0:
- The BACKUP section on screen: the export and import buttons, the phone file
  picker, saving to Drive or Downloads, and the confirm dialog.
- A real export file written to storage and read back from the picker.
- That a restored backup really changes the modes, pins, categories, vault
  switches and services on the phone.
- The v0.6.0 Buffy Hands service and its tools (still not phone-tested); the real
  tap, swipe, typing, key actions and pointer ring.

Not tested on a phone in v0.8.0:
- Real touch on the phone: double tap on empty home space, two-finger swipe up and
  two-finger swipe down.
- That two-finger detection on the real screen does not fire the one-finger mode
  switch or drawer swipe, and that icons, the dock, the mode strip, the APPS handle
  and the one-finger swipes still work as before.
- The GESTURES section on screen: the picker dialog, the app list with search, the
  link dialog, and the hint lines.
- That each gesture action really opens its target (app, drawer, search, vault,
  Settings, link).
- Backup export and import on a phone (still not phone-tested); Buffy Hands real
  tap, swipe, typing, keys and pointer ring (still not phone-tested).

Not tested on a phone in v0.9.0:
- The HIDDEN APPS section on screen: the searchable list, the checkboxes, the Set
  PIN / Change PIN / Remove PIN dialogs, and the hint lines.
- The PIN pad on the hidden list: typing digits, backspace, OK, the wrong PIN
  message, the wait after five wrong tries, and that the wait counts down and ends.
- Real hiding on the phone: that a hidden app is gone from the drawer, search,
  the home grid and dock, and the gesture app picker, and that it opens only from
  the hidden list and leaves the list after launch.
- That a backup exported on the phone carries hidden apps and the PIN hash, and
  that importing it on the phone restores them and the PIN still works.
- The v0.8.0 gesture touch behaviour on the real screen (still not phone-tested).

Not tested on a phone in v0.10.0:
- The LOOK section on screen: the five-button Icon size row, the active highlight
  and the hint line.
- The sample row on the LOOK section and that it changes at once when a step is
  tapped.
- How each size really looks and fits on the OnePlus 12: the home grid, the dock,
  the drawer rows and the hidden apps list at Small, Normal, Large, Bigger and
  Biggest, and that labels do not clip or overlap.
- That the ring does not cover a bigger icon, and that the grid scrolls cleanly at
  Bigger and Biggest.
- The home screen updating at once after returning from Settings.
- A backup exported on the phone carries `iconSize`, importing it restores the
  size, and an old backup without it restores as Normal with nothing skipped.
- The v0.9.0 hidden apps and PIN screens (still not phone-tested); the v0.8.0
  gesture touch behaviour (still not phone-tested).

Mike should check those on the OnePlus 12 and report anything that fails.
