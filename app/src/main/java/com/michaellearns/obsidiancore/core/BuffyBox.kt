package com.michaellearns.obsidiancore.core

/** Where the Buffy box sits on the screen. */
enum class BoxPlace {
    TOP, BOTTOM;

    fun id(): String = name.lowercase()

    companion object {
        /** "top" -> TOP, "bottom" -> BOTTOM. Anything else (or null) is BOTTOM. */
        fun parse(raw: String?): BoxPlace =
            if (raw?.trim()?.equals("top", ignoreCase = true) == true) TOP else BOTTOM
    }
}

/** One showing of the Buffy box: the exact text, where it sits and when it times out. */
data class BoxState(
    val text: String,
    val place: BoxPlace,
    val shownAt: Long,
    val timeoutMs: Long
) {
    fun expiresAt(): Long = shownAt + timeoutMs
}

/**
 * Pure rules for the Buffy box (v0.12.0): a small floating text box that only
 * Buffy controls through MCP tools. The box shows a preview and two buttons,
 * Send and Close. It never takes focus, never opens the keyboard, and closes
 * by itself after a timeout so it never stays stuck on the screen.
 *
 * This file has no Android code so the rules are unit tested in CI.
 */
object BuffyBox {
    const val DEFAULT_TIMEOUT_SEC = 90L
    const val MIN_TIMEOUT_SEC = 10L
    const val MAX_TIMEOUT_SEC = 180L
    const val MAX_TEXT = 2000
    const val PREVIEW_CHARS = 160

    data class Show(val state: BoxState? = null, val error: String? = null)

    /**
     * Validate one show request. Empty text is refused and nothing is shown.
     * A missing or bad timeout uses the 90 s default; a given timeout is kept
     * between 10 and 180 seconds. Text longer than 2000 characters is cut.
     */
    fun show(text: String?, placeRaw: String?, timeoutSec: Long?, now: Long): Show {
        val raw = text ?: ""
        if (raw.isBlank()) {
            return Show(error = "bh_box_show needs text. Nothing was shown.")
        }
        val clean = if (raw.length > MAX_TEXT) raw.take(MAX_TEXT) else raw
        return Show(
            state = BoxState(
                text = clean,
                place = BoxPlace.parse(placeRaw),
                shownAt = now,
                timeoutMs = timeoutMs(timeoutSec)
            )
        )
    }

    /** Timeout in ms: default 90 s, kept between 10 and 180 seconds. */
    fun timeoutMs(rawSeconds: Long?): Long {
        val sec = if (rawSeconds == null || rawSeconds <= 0L) DEFAULT_TIMEOUT_SEC else rawSeconds
        return sec.coerceIn(MIN_TIMEOUT_SEC, MAX_TIMEOUT_SEC) * 1000L
    }

    fun isExpired(box: BoxState, now: Long): Boolean = now >= box.expiresAt()

    /** One-line preview for the box: newlines become spaces and long text is cut with an ellipsis. */
    fun preview(text: String, maxChars: Int = PREVIEW_CHARS): String {
        val flat = text.replace('\n', ' ').replace('\r', ' ').trim()
        if (flat.length <= maxChars) return flat
        return flat.take(maxChars - 1) + "\u2026"
    }

    /**
     * Check one send request. Null means send is allowed. Otherwise the text
     * says plainly what is wrong and that nothing was typed. A focused field
     * that belongs to Obsidian Core itself is refused so text never lands in
     * the launcher's own search box.
     */
    fun sendError(
        box: BoxState?,
        now: Long,
        hasField: Boolean,
        fieldPackage: String?,
        ownPackage: String
    ): String? {
        if (box == null) {
            return "The Buffy box is not showing. Call bh_box_show first to put text in the box. Nothing was typed."
        }
        if (isExpired(box, now)) {
            return "The Buffy box timed out and closed. Call bh_box_show again with the text. Nothing was typed."
        }
        if (!hasField) {
            return "No focused text field is visible. Tap the text field in the app under the box first, then call bh_box_send again. Nothing was typed."
        }
        if (fieldPackage != null && fieldPackage == ownPackage) {
            return "The focused text field is in Obsidian Core, not in the app under the box. Open the app and tap its text field first. Nothing was typed."
        }
        return null
    }

    /** Clear answer when the box shows: the exact text, its length, its place and the timeout. */
    fun showMessage(box: BoxState): String {
        val sec = box.timeoutMs / 1000L
        return "Buffy box is showing at the ${box.place.id()}. " +
            "Text (${box.text.length} chars): \"${preview(box.text, 300)}\". " +
            "Tap Close to close it, call bh_box_send to send it, or it closes by itself in $sec s."
    }

    /** Clear answer after a successful send. */
    fun sendMessage(chars: Int, targetPackage: String): String =
        "Sent $chars character(s) into $targetPackage. The box closed. The keyboard was not opened."
}
