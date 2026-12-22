package com.michaellearns.obsidiancore

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.michaellearns.obsidiancore.core.McpPoll
import com.michaellearns.obsidiancore.core.RemoteCommand
import com.michaellearns.obsidiancore.core.UserDecision
import java.util.concurrent.ConcurrentHashMap

/**
 * Foreground service that keeps the MCP bridge polling while Mike is in other
 * apps. It shows a quiet persistent notification ("Obsidian Core MCP is
 * listening"). Polling every 4 seconds uses the same BridgeRunner and the same
 * vault gate as the old on-screen path.
 *
 * Start rules (pure logic in McpPoll.shouldRun): master on, link on and the
 * vault "Background listening" switch on. Any of them off -> the service stops.
 */
class McpPollService : Service(), BridgeHost {

    private lateinit var prefs: Prefs
    private lateinit var executor: ToolExecutor
    private var runner: BridgeRunner? = null
    private val handler = Handler(Looper.getMainLooper())
    private val pendingAnswers = ConcurrentHashMap<String, (UserDecision) -> Unit>()
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var started = false
    private var pollInFlight = false

    private val pollTask = object : Runnable {
        override fun run() {
            if (!started) return
            if (!pollInFlight) {
                pollInFlight = true
                val r = runner
                if (r == null) {
                    pollInFlight = false
                } else {
                    r.poll { pollInFlight = false }
                }
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        executor = ToolExecutor(this, prefs)
        createChannel()
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            handler.post { syncWithPrefs() }
        }
        listener = l
        prefs.registerListener(l)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!runningAllowed()) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIF_ID, buildNotification())
            }
        } catch (e: Exception) {
            // System refused the foreground start. Stop instead of crashing.
            stopSelf()
            return START_NOT_STICKY
        }
        if (!started) {
            started = true
            runner = BridgeRunner(this, prefs, executor)
            handler.post(pollTask)
        }
        return START_STICKY
    }

    /** Android 15 data-sync foreground services have a time limit. Stop cleanly when it hits. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        started = false
        handler.removeCallbacksAndMessages(null)
        listener?.let { prefs.unregisterListener(it) }
        listener = null
        runner?.stop()
        runner = null
        pendingAnswers.clear()
        if (instance === this) instance = null
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (e: Exception) {
            // not in foreground
        }
        super.onDestroy()
    }

    private fun runningAllowed(): Boolean =
        McpPoll.shouldRun(prefs.mcpMaster(), prefs.mcpLink(), prefs.backgroundOn())

    private fun syncWithPrefs() {
        if (!runningAllowed()) stopSelf()
    }

    private fun createChannel() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "MCP background listening",
                NotificationManager.IMPORTANCE_LOW
            )
            ch.description = "Quiet note that Obsidian Core is listening for MCP calls"
            ch.setShowBadge(false)
            ch.enableVibration(false)
            ch.setSound(null, null)
            nm.createNotificationChannel(ch)
        } catch (e: Exception) {
            // no channel; the service still polls
        }
    }

    private fun buildNotification(): Notification {
        val openVault = PendingIntent.getActivity(
            this,
            1,
            Intent(this, VaultActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val b = Notification.Builder(this, CHANNEL_ID)
        return b
            .setSmallIcon(R.drawable.ic_stat_mcp)
            .setContentTitle("Obsidian Core MCP is listening")
            .setContentText("Ready for calls while you use other apps. Tap to open the vault.")
            .setContentIntent(openVault)
            .setOngoing(true)
            .setShowWhen(false)
            .build()
    }

    // ------------------------------------------------------------------ BridgeHost

    override fun onAsk(cmd: RemoteCommand, askText: String, answer: (UserDecision) -> Unit) {
        pendingAnswers[cmd.id] = answer
        try {
            val i = Intent(this, AskActivity::class.java)
            i.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            i.putExtra(AskActivity.EXTRA_CMD_ID, cmd.id)
            i.putExtra(AskActivity.EXTRA_COMMAND, cmd.command)
            i.putExtra(AskActivity.EXTRA_FROM, cmd.from)
            i.putExtra(AskActivity.EXTRA_TEXT, askText)
            startActivity(i)
        } catch (e: Exception) {
            // Could not show the prompt. Leave the command pending for the next poll.
            pendingAnswers.remove(cmd.id)
        }
    }

    override fun onBridgeChanged() {
        try {
            sendBroadcast(Intent(ACTION_CHANGED).setPackage(packageName))
        } catch (e: Exception) {
            // no receiver listening
        }
    }

    override fun isFinishingUi(): Boolean = false

    companion object {
        const val ACTION_CHANGED = "com.michaellearns.obsidiancore.BRIDGE_CHANGED"
        private const val CHANNEL_ID = "mcp_listening"
        private const val NOTIF_ID = 4101
        private const val POLL_MS = 4000L

        @Volatile
        private var instance: McpPollService? = null

        /** Start when master, link and background listening are on. Stop otherwise. Never throws. */
        fun sync(context: Context) {
            val prefs = Prefs(context)
            if (!McpPoll.shouldRun(prefs.mcpMaster(), prefs.mcpLink(), prefs.backgroundOn())) {
                stop(context)
                return
            }
            start(context)
        }

        /** Start the foreground service. Never throws. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, McpPollService::class.java))
            } catch (e: Exception) {
                // System refused the start. The launcher still works while it is open.
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, McpPollService::class.java))
            } catch (e: Exception) {
                // nothing running
            }
        }

        /** Called by AskActivity with Mike's answer. */
        fun answerAsk(cmdId: String, decision: UserDecision) {
            val s = instance ?: return
            val a = s.pendingAnswers.remove(cmdId) ?: return
            a(decision)
        }
    }
}
