package com.michaellearns.obsidiancore.core

sealed class GateDecision {
    object Run : GateDecision()
    object Ask : GateDecision()
    data class Refuse(val reason: String) : GateDecision()
}

enum class UserDecision {
    ALLOW_ONCE, ALWAYS_ALLOW, DENY
}

/**
 * The permission gate. Pure logic, no Android code.
 *
 * Rules:
 *  - A command with the wrong or missing token is always refused.
 *  - A tool that is not in the catalog is always refused.
 *  - ALLOWED runs at once, ASK asks Mike first, BLOCKED is refused with no prompt.
 */
object Gate {

    fun decide(toolId: String, permission: ToolPermission?, tokenOk: Boolean): GateDecision {
        if (!tokenOk) return GateDecision.Refuse("Wrong or missing token.")
        if (permission == null) return GateDecision.Refuse("Unknown tool: $toolId.")
        return when (permission) {
            ToolPermission.ALLOWED -> GateDecision.Run
            ToolPermission.ASK -> GateDecision.Ask
            ToolPermission.BLOCKED -> GateDecision.Refuse("Blocked in settings.")
        }
    }

    fun afterAsk(decision: UserDecision): GateDecision = when (decision) {
        UserDecision.ALLOW_ONCE -> GateDecision.Run
        UserDecision.ALWAYS_ALLOW -> GateDecision.Run
        UserDecision.DENY -> GateDecision.Refuse("Denied by Mike.")
    }

    fun shouldPersistAllow(decision: UserDecision): Boolean =
        decision == UserDecision.ALWAYS_ALLOW
}
