package com.michaellearns.obsidiancore

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.michaellearns.obsidiancore.core.McpPoll

/**
 * After a reboot, start the background MCP listening service again only if it
 * was on before. The master, link and background switches are stored on the
 * phone, so the same check decides it.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = Prefs(context)
        if (McpPoll.shouldRun(prefs.mcpMaster(), prefs.mcpLink(), prefs.backgroundOn())) {
            McpPollService.start(context)
        }
    }
}
