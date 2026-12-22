package com.michaellearns.obsidiancore.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class VaultDecision { RUN, ASK, DENY }

/** All inputs the vault check needs for one tool call. Pure data, no Android code. */
data class VaultState(
    val masterOn: Boolean,
    val linkOn: Boolean,
    val toolAllowed: Boolean,
    val toolPausedUntil: Long,
    val allPausedUntil: Long,
    val permission: ToolPermission?,
    val tokenOk: Boolean
)

data class VaultCheck(
    val decision: VaultDecision,
    val reason: String = "",
    val pauseExpired: Boolean = false
)

/**
 * The MCP permissions vault gate. Runs before any tool is executed.
 *
 * Order of checks:
 *  1. Wrong or missing token -> deny.
 *  2. Master switch off -> deny.
 *  3. Link switch off -> deny.
 *  4. Unknown tool -> deny.
 *  5. Active temporary cutoff (tool or all) -> deny until that time.
 *  6. Tool checkbox off or tool blocked -> deny.
 *  7. A cutoff that has run out -> ask Mike again, never silently run.
 *  8. Otherwise follow the tool setting: Allowed runs, Ask asks Mike.
 *
 * Every deny message names the tool and starts with "Denied:".
 */
object McpVault {

    fun check(toolId: String, now: Long, state: VaultState): VaultCheck {
        if (!state.tokenOk) {
            return VaultCheck(VaultDecision.DENY, "Denied: wrong or missing token. Tool: $toolId.")
        }
        if (!state.masterOn) {
            return VaultCheck(VaultDecision.DENY, "Denied: MCP access is off in the MCP Vault. Tool: $toolId.")
        }
        if (!state.linkOn) {
            return VaultCheck(VaultDecision.DENY, "Denied: MCP link is off in the MCP Vault. Tool: $toolId.")
        }
        if (state.permission == null) {
            return VaultCheck(VaultDecision.DENY, "Denied: unknown tool $toolId.")
        }

        val toolPaused = state.toolPausedUntil > now
        val allPaused = state.allPausedUntil > now
        if (toolPaused || allPaused) {
            val until = when {
                toolPaused && allPaused -> maxOf(state.toolPausedUntil, state.allPausedUntil)
                toolPaused -> state.toolPausedUntil
                else -> state.allPausedUntil
            }
            return VaultCheck(
                VaultDecision.DENY,
                "Denied: tool $toolId is paused until ${formatTime(until, now)}."
            )
        }

        val toolExpired = state.toolPausedUntil > 0L && state.toolPausedUntil <= now
        val allExpired = state.allPausedUntil > 0L && state.allPausedUntil <= now
        val pauseExpired = toolExpired || allExpired

        if (!state.toolAllowed || state.permission == ToolPermission.BLOCKED) {
            return VaultCheck(
                VaultDecision.DENY,
                "Denied: tool $toolId is blocked in the MCP Vault.",
                pauseExpired
            )
        }

        // The pause time ran out. Ask Mike again instead of silently re-allowing the tool.
        if (pauseExpired) return VaultCheck(VaultDecision.ASK, "", true)

        return when (state.permission) {
            ToolPermission.ALLOWED -> VaultCheck(VaultDecision.RUN)
            ToolPermission.ASK -> VaultCheck(VaultDecision.ASK)
            ToolPermission.BLOCKED -> VaultCheck(
                VaultDecision.DENY,
                "Denied: tool $toolId is blocked in the MCP Vault."
            )
        }
    }

    /** Short time text for a cutoff: "HH:mm" today, or "dd MMM HH:mm" on another day. */
    fun formatTime(until: Long, now: Long): String {
        val calU = Calendar.getInstance().apply { timeInMillis = until }
        val calN = Calendar.getInstance().apply { timeInMillis = now }
        val sameDay = calU.get(Calendar.YEAR) == calN.get(Calendar.YEAR) &&
            calU.get(Calendar.DAY_OF_YEAR) == calN.get(Calendar.DAY_OF_YEAR)
        val pattern = if (sameDay) "HH:mm" else "dd MMM HH:mm"
        return SimpleDateFormat(pattern, Locale.US).format(Date(until))
    }
}
