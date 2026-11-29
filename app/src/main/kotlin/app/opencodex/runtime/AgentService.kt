package app.opencodex.runtime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import app.opencodex.MainActivity

/**
 * Foreground Service que mantém o app (e o processo Linux proot/codex que ele
 * hospeda) vivo enquanto está em uso — sem ele, o Android 12+ mata os filhos
 * ociosos do app ("phantom process killer") e o app-server cai no meio da
 * conversa.
 *
 * Dois modos, uma única notificação:
 *  - KEEP-ALIVE (padrão): "Ambiente Linux ativo" — sem wake lock, só eleva a
 *    prioridade do processo para que o proot não seja morto em background.
 *  - TURNO: "O agente está trabalhando…" — adicionalmente segura um
 *    PARTIAL_WAKE_LOCK enquanto o agente executa (comandos podem demorar).
 */
class AgentService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Agente", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Indica que o ambiente Linux e o agente estão ativos"
                setShowBadge(false)
            },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when {
            intent?.getBooleanExtra(EXTRA_STOP, false) == true -> {
                releaseWake()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            intent?.getBooleanExtra(EXTRA_TURN, false) == true -> {
                startForeground(NOTIF_ID, buildNotification("O agente está trabalhando…"))
                acquireWake()
            }
            else -> {
                // keep-alive (também cobre restart via START_STICKY com intent nula)
                startForeground(NOTIF_ID, buildNotification("Ambiente Linux ativo — toque para voltar"))
                releaseWake()
            }
        }
        return START_STICKY
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("OpenCodex")
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(mainIntent())
            .build()

    /** Tocar na notificação reabre o app. */
    private fun mainIntent(): PendingIntent {
        val i = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return PendingIntent.getActivity(
            this,
            0,
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun acquireWake() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "opencodex:agent").apply {
            setReferenceCounted(false)
            acquire(30 * 60 * 1000L)
        }
    }

    private fun releaseWake() {
        try { wakeLock?.release() } catch (_: Exception) {}
        wakeLock = null
    }

    override fun onBind(intent: Intent?) = null

    override fun onDestroy() {
        releaseWake()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "agent"
        private const val NOTIF_ID = 41
        const val EXTRA_STOP = "stop"
        const val EXTRA_TURN = "turn"

        /** Modo TURNO: notificação de trabalho + wake lock durante o turno. */
        fun start(context: Context) {
            runCatching {
                val i = Intent(context, AgentService::class.java)
                i.putExtra(EXTRA_TURN, true)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
            }
        }

        /** Modo KEEP-ALIVE: mantém o processo do app priorizado, sem wake lock. */
        fun keepAlive(context: Context) {
            runCatching {
                val i = Intent(context, AgentService::class.java)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val i = Intent(context, AgentService::class.java)
                i.putExtra(EXTRA_STOP, true)
                context.startService(i)
            }
        }
    }
}
