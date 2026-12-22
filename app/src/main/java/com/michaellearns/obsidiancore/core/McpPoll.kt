package com.michaellearns.obsidiancore.core

/**
 * Pure rules for background MCP listening (v0.5.0).
 *
 * The foreground service runs only when the master switch, the MCP link and the
 * background listening switch are all on. The vault gate is the same
 * McpVault.check that the on-screen path uses.
 */
object McpPoll {
    const val BG_KEY = "mcp_background"
    const val NOTIF_ASKED_KEY = "notif_asked"

    /** Background listening runs only when master, link and the background switch are on. */
    fun shouldRun(masterOn: Boolean, linkOn: Boolean, backgroundOn: Boolean): Boolean =
        masterOn && linkOn && backgroundOn

    /** The VaultState a background poll builds for one command. */
    fun vaultState(
        masterOn: Boolean,
        linkOn: Boolean,
        toolAllowed: Boolean,
        toolPausedUntil: Long,
        allPausedUntil: Long,
        permission: ToolPermission?,
        tokenOk: Boolean
    ): VaultState = VaultState(
        masterOn = masterOn,
        linkOn = linkOn,
        toolAllowed = toolAllowed,
        toolPausedUntil = toolPausedUntil,
        allPausedUntil = allPausedUntil,
        permission = permission,
        tokenOk = tokenOk
    )

    /** The vault gate for one command in the background path. */
    fun check(toolId: String, now: Long, state: VaultState): VaultCheck =
        McpVault.check(toolId, now, state)
}
