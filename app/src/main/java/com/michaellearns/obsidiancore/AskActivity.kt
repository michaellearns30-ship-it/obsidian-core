package com.michaellearns.obsidiancore

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import com.michaellearns.obsidiancore.core.UserDecision

/**
 * The Allow once / Always allow / Deny prompt for a background MCP request.
 * It is started by McpPollService when the vault setting is "Ask me".
 * Pressing Back or closing the prompt counts as Deny, so the caller always
 * gets an answer and the command never stays pending forever.
 */
class AskActivity : Activity() {

    private var answered = false
    private var cmdId = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cmdId = intent.getStringExtra(EXTRA_CMD_ID) ?: ""
        val command = intent.getStringExtra(EXTRA_COMMAND) ?: ""
        val from = intent.getStringExtra(EXTRA_FROM) ?: ""
        val askText = intent.getStringExtra(EXTRA_TEXT) ?: ""

        AlertDialog.Builder(this)
            .setTitle("MCP request: $command")
            .setMessage(
                "$askText\n\nTool: $command\nFrom: ${from.ifBlank { "unknown" }}\n\nAllow this tool to run?"
            )
            .setCancelable(false)
            .setPositiveButton("Allow once") { _, _ -> answer(UserDecision.ALLOW_ONCE) }
            .setNeutralButton("Always allow") { _, _ -> answer(UserDecision.ALWAYS_ALLOW) }
            .setNegativeButton("Deny") { _, _ -> answer(UserDecision.DENY) }
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        answer(UserDecision.DENY)
    }

    override fun onDestroy() {
        if (!answered) answer(UserDecision.DENY)
        super.onDestroy()
    }

    private fun answer(d: UserDecision) {
        if (answered) return
        answered = true
        if (cmdId.isNotBlank()) McpPollService.answerAsk(cmdId, d)
        finish()
    }

    companion object {
        const val EXTRA_CMD_ID = "cmdId"
        const val EXTRA_COMMAND = "command"
        const val EXTRA_FROM = "from"
        const val EXTRA_TEXT = "askText"
    }
}
