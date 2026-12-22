package com.michaellearns.obsidiancore.core

/** Where a home screen gesture sends you. */
enum class GestureKind(val id: String) {
    OPEN_APP("app"),
    OPEN_DRAWER("drawer"),
    OPEN_SEARCH("search"),
    OPEN_VAULT("vault"),
    OPEN_SETTINGS("settings"),
    OPEN_URL("url");

    companion object {
        fun parse(raw: String?): GestureKind? =
            values().firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
    }
}

/** One gesture action: what to do, plus the app package or link it needs. */
data class GestureAction(val kind: GestureKind, val value: String = "")

/** The three home screen triggers. */
enum class GestureTrigger(val key: String, val label: String) {
    DOUBLE_TAP("double_tap", "Double tap"),
    TWO_FINGER_UP("two_finger_up", "Two-finger swipe up"),
    TWO_FINGER_DOWN("two_finger_down", "Two-finger swipe down");

    companion object {
        fun parse(raw: String?): GestureTrigger? =
            values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
    }
}

/**
 * Home screen gestures (v0.8.0): pure rules, no Android code.
 *
 * Stored on the phone as one short text per trigger under "gesture_<key>":
 * "" for Off, "drawer", "search", "vault", "settings",
 * "app:<package>" or "url:<http or https link>".
 */
object Gestures {
    const val KEY_PREFIX = "gesture_"
    const val HINT_NOT_SET = "Not set"
    const val MIN_SWIPE_DP = 64
    const val SLOPE = 1.4f

    fun key(trigger: GestureTrigger): String = KEY_PREFIX + trigger.key

    /** Storage text for a trigger. Empty means Off. */
    fun encode(action: GestureAction?): String {
        if (action == null) return ""
        return when (action.kind) {
            GestureKind.OPEN_APP -> {
                val pkg = action.value.trim()
                if (pkg.isEmpty()) "" else "${action.kind.id}:$pkg"
            }
            GestureKind.OPEN_URL -> {
                val url = normalizeUrl(action.value)
                if (url == null) "" else "${action.kind.id}:$url"
            }
            else -> action.kind.id
        }
    }

    /** Read back storage text. Null means Off or not usable. */
    fun decode(raw: String?): GestureAction? {
        val text = raw?.trim() ?: return null
        if (text.isEmpty() || text.equals("off", ignoreCase = true)) return null
        val idx = text.indexOf(':')
        val kindRaw = if (idx < 0) text else text.substring(0, idx)
        val value = if (idx < 0) "" else text.substring(idx + 1).trim()
        val kind = GestureKind.parse(kindRaw) ?: return null
        return when (kind) {
            GestureKind.OPEN_APP -> if (value.isEmpty()) null else GestureAction(kind, value)
            GestureKind.OPEN_URL -> normalizeUrl(value)?.let { GestureAction(kind, it) }
            else -> GestureAction(kind)
        }
    }

    /** Accept only http and https links. Returns the trimmed link, or null. */
    fun normalizeUrl(raw: String?): String? {
        val s = raw?.trim() ?: return null
        val lower = s.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
        if (s.any { it.isWhitespace() }) return null
        val after = s.substringAfter("://")
        if (after.isBlank() || after.startsWith("/")) return null
        return s
    }

    /** One-line hint under a gesture row: "Not set" or what the gesture will do. */
    fun hint(action: GestureAction?, appLabel: (String) -> String = { it }): String {
        if (action == null) return HINT_NOT_SET
        return when (action.kind) {
            GestureKind.OPEN_APP -> {
                val label = appLabel(action.value).trim()
                "Open " + (if (label.isEmpty()) action.value else label)
            }
            GestureKind.OPEN_DRAWER -> "Open the app drawer"
            GestureKind.OPEN_SEARCH -> "Open search"
            GestureKind.OPEN_VAULT -> "Open the MCP Vault"
            GestureKind.OPEN_SETTINGS -> "Open Settings"
            GestureKind.OPEN_URL -> "Open " + action.value
        }
    }

    /** A double tap counts only with exactly one finger. */
    fun doubleTapTrigger(fingers: Int): GestureTrigger? =
        if (fingers == 1) GestureTrigger.DOUBLE_TAP else null

    /**
     * Map a two-finger drag to a two-finger trigger. Returns null for a short
     * drag or a mostly sideways drag. Never returns the double tap trigger.
     */
    fun twoFingerSwipe(dy: Float, dx: Float, minDistance: Float): GestureTrigger? {
        if (Math.abs(dy) < minDistance) return null
        if (Math.abs(dy) <= Math.abs(dx) * SLOPE) return null
        return if (dy < 0f) GestureTrigger.TWO_FINGER_UP else GestureTrigger.TWO_FINGER_DOWN
    }
}
