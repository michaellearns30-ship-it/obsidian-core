package com.michaellearns.obsidiancore.core

/** The keys Buffy Hands can press. */
enum class HandsKey {
    BACK, HOME, ENTER, DELETE, RECENTS;

    companion object {
        fun parse(raw: String?): HandsKey? =
            values().firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

/**
 * Pure rules for Buffy Hands (v0.6.0): the accessibility tools that tap, swipe,
 * type, press keys, show a pointer ring and read the screen.
 *
 * Every hands tool passes the same vault gate as the other tools, and then the
 * Buffy Hands switch and the enabled accessibility service.
 */
object BuffyHands {
    const val SWITCH_KEY = "buffy_hands_on"

    val toolIds: List<String> = listOf(
        "bh_tap", "bh_swipe", "bh_type", "bh_key", "bh_pointer", "bh_screen",
        "bh_box_show", "bh_box_send", "bh_box_tap"
    )

    fun isHandsTool(toolId: String?): Boolean = toolId != null && toolId in toolIds

    /**
     * Clear message that says which switch or setting is missing. Null when
     * hands may run. The message starts with "Denied:" and names the tool.
     */
    fun availabilityError(toolId: String, switchOn: Boolean, serviceEnabled: Boolean): String? {
        if (switchOn && serviceEnabled) return null
        val what = when {
            !switchOn && !serviceEnabled ->
                "the Buffy Hands switch is off in the MCP Vault and the accessibility service is not enabled in phone settings"
            !switchOn -> "the Buffy Hands switch is off in the MCP Vault"
            else -> "the Buffy Hands accessibility service is not enabled in phone settings"
        }
        return "Denied: Buffy Hands cannot run: $what. Tool: $toolId."
    }

    /**
     * Full check for one hands tool: the same vault gate as every tool, then
     * the Buffy Hands switch and the accessibility service.
     */
    fun check(
        toolId: String,
        now: Long,
        switchOn: Boolean,
        serviceEnabled: Boolean,
        state: VaultState
    ): VaultCheck {
        val gate = McpVault.check(toolId, now, state)
        if (gate.decision == VaultDecision.DENY) return gate
        val err = availabilityError(toolId, switchOn, serviceEnabled)
        if (err != null) return VaultCheck(VaultDecision.DENY, err)
        return gate
    }

    /** Swipe duration in ms: default 300, kept between 50 and 5000. */
    fun swipeMs(raw: Long?): Long {
        if (raw == null || raw <= 0L) return 300L
        return raw.coerceIn(50L, 5000L)
    }

    /** True when the point is inside the screen in pixels. */
    fun inScreen(x: Int, y: Int, width: Int, height: Int): Boolean =
        x >= 0 && y >= 0 && x < width && y < height
}
