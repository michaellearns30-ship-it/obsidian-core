package com.michaellearns.obsidiancore

import com.michaellearns.obsidiancore.core.BuffyHands
import com.michaellearns.obsidiancore.core.Gate
import com.michaellearns.obsidiancore.core.GateDecision
import com.michaellearns.obsidiancore.core.McpVault
import com.michaellearns.obsidiancore.core.RemoteCommand
import com.michaellearns.obsidiancore.core.RowCodec
import com.michaellearns.obsidiancore.core.ToolCatalog
import com.michaellearns.obsidiancore.core.ToolPermission
import com.michaellearns.obsidiancore.core.UserDecision
import com.michaellearns.obsidiancore.core.VaultDecision
import com.michaellearns.obsidiancore.core.VaultState
import org.json.JSONObject
import java.util.concurrent.Executors

interface BridgeHost {
    /** Called from a bridge thread. The host shows the prompt on the UI thread. */
    fun onAsk(cmd: RemoteCommand, askText: String, answer: (UserDecision) -> Unit)

    /** Called from a bridge thread when UI state may have changed. */
    fun onBridgeChanged()

    fun isFinishingUi(): Boolean
}

/**
 * Polls the row, gates each pending command, runs or asks, and writes results back.
 * All row writes run on one background thread so they never race each other inside the app.
 */
class BridgeRunner(
    private val host: BridgeHost,
    private val prefs: Prefs,
    private val executor: ToolExecutor
) {
    private val client = BridgeClient(prefs)
    private val queue = Executors.newSingleThreadExecutor()
    private val inflight = HashSet<String>()

    @Volatile
    private var stopped = false

    fun stop() {
        stopped = true
        queue.shutdown()
    }

    /** Safe to call from any thread. onDone runs after the poll finishes or is skipped. */
    fun poll(onDone: (() -> Unit)? = null) {
        if (stopped) {
            onDone?.invoke()
            return
        }
        try {
            queue.execute {
                try {
                    if (!stopped) {
                        try {
                            doPoll()
                        } catch (e: Exception) {
                            prefs.setBridgeError(e.message ?: e.javaClass.simpleName)
                        }
                        host.onBridgeChanged()
                    }
                } finally {
                    onDone?.invoke()
                }
            }
        } catch (e: Exception) {
            // executor already shut down
            onDone?.invoke()
        }
    }

    private fun doPoll() {
        val row = client.fetch()
        val data = row.data
        val pending = RowCodec.pending(data)
        val results = ArrayList<Triple<String, String, JSONObject>>()

        for (cmd in pending) {
            if (stopped) break
            if (cmd.id in inflight) continue

            // A pause that ran out turns into "ask me again" before we check this command.
            val checkNow = System.currentTimeMillis()
            prefs.expirePauses(checkNow)

            val spec = ToolCatalog.find(cmd.command)
            val tokenOk = cmd.token != null && cmd.token == RowCodec.ROOM_TOKEN
            val permission = if (spec != null) prefs.permission(cmd.command) else null
            val state = VaultState(
                masterOn = prefs.mcpMaster(),
                linkOn = prefs.mcpLink(),
                toolAllowed = prefs.toolAllowed(cmd.command),
                toolPausedUntil = prefs.pauseUntil(cmd.command),
                allPausedUntil = prefs.pauseAllUntil(),
                permission = permission,
                tokenOk = tokenOk
            )
            val check = if (BuffyHands.isHandsTool(cmd.command)) {
                // Same vault gate, then the Buffy Hands switch and accessibility service.
                BuffyHands.check(cmd.command, checkNow, prefs.handsOn(), BuffyHandsService.isEnabled(), state)
            } else {
                McpVault.check(cmd.command, checkNow, state)
            }

            when (check.decision) {
                VaultDecision.RUN -> {
                    val outcome = runTool(cmd)
                    results.add(Triple(cmd.id, outcome.first, outcome.second))
                }
                VaultDecision.ASK -> {
                    inflight.add(cmd.id)
                    if (host.isFinishingUi()) {
                        // App is closing. Leave the command pending so it is asked next time.
                        inflight.remove(cmd.id)
                        continue
                    }
                    val askText = executor.askText(cmd.command, cmd.args)
                    host.onAsk(cmd, askText) { userDecision ->
                        if (!stopped) {
                            try {
                                queue.execute {
                                    if (!stopped) {
                                        try {
                                            finishAsk(cmd, userDecision)
                                        } catch (e: Exception) {
                                            prefs.setBridgeError(e.message ?: e.javaClass.simpleName)
                                        }
                                        host.onBridgeChanged()
                                    }
                                }
                            } catch (e: Exception) {
                                // executor shut down while the prompt was open
                            }
                        }
                    }
                }
                VaultDecision.DENY -> {
                    val res = RowCodec.makeResult("denied", check.reason, null, checkNow, 0)
                    results.add(Triple(cmd.id, "error", res))
                    prefs.addLog(LogEntry(checkNow, cmd.command, argsSummary(cmd.args), "denied", check.reason, cmd.from))
                }
            }
        }

        val now = System.currentTimeMillis()
        client.update { latest ->
            for ((id, status, res) in results) {
                RowCodec.applyResult(latest, id, status, res, now)
            }
        }
        prefs.setLastPoll(now)
        prefs.setBridgeError("")
    }

    private fun finishAsk(cmd: RemoteCommand, decision: UserDecision) {
        inflight.remove(cmd.id)
        val started = System.currentTimeMillis()
        val gate = Gate.afterAsk(decision)
        if (Gate.shouldPersistAllow(decision)) {
            prefs.setPermission(cmd.command, ToolPermission.ALLOWED)
        }
        val now = System.currentTimeMillis()
        val commandStatus: String
        val result: JSONObject
        if (gate is GateDecision.Run) {
            // Re-check Buffy Hands in case the switch or service changed while the prompt was open.
            val handsErr = if (BuffyHands.isHandsTool(cmd.command)) {
                BuffyHands.availabilityError(cmd.command, prefs.handsOn(), BuffyHandsService.isEnabled())
            } else {
                null
            }
            if (handsErr != null) {
                commandStatus = "error"
                result = RowCodec.makeResult("denied", handsErr, null, now, 0)
                prefs.addLog(LogEntry(started, cmd.command, argsSummary(cmd.args), "denied", handsErr, cmd.from))
            } else {
                val (status, res) = runTool(cmd)
                commandStatus = status
                result = res
            }
        } else {
            val reason = (gate as GateDecision.Refuse).reason
            commandStatus = "done"
            result = RowCodec.makeResult("denied", "Refused: $reason", null, now, 0)
            prefs.addLog(LogEntry(started, cmd.command, argsSummary(cmd.args), "denied", reason, cmd.from))
        }
        client.update { latest ->
            RowCodec.applyResult(latest, cmd.id, commandStatus, result, now)
        }
        prefs.setLastPoll(now)
    }

    private fun runTool(cmd: RemoteCommand): Pair<String, JSONObject> {
        val started = System.currentTimeMillis()
        val r = executor.execute(cmd.command, cmd.args)
        val now = System.currentTimeMillis()
        val res = RowCodec.makeResult(r.status, r.text, r.data, now, now - started)
        prefs.addLog(LogEntry(started, cmd.command, argsSummary(cmd.args), r.status, r.text, cmd.from))
        return Pair(r.status, res)
    }

    private fun argsSummary(args: JSONObject): String {
        if (args.length() == 0) return ""
        val parts = ArrayList<String>()
        val keys = args.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = args.opt(k)?.toString() ?: ""
            parts.add("$k=" + v.take(80))
        }
        return parts.joinToString(", ")
    }
}
