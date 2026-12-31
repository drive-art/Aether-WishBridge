package com.aether.app.tools

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.aether.app.AppContainer
import com.aether.app.R
import com.aether.app.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap
import java.util.UUID

/**
 * Confirms dangerous tool actions at the execution level (not in prompt).
 * Runs in background with notification-based confirmation.
 */
class DangerousActionConfirmation(
    private val context: Context,
    private val settings: SettingsRepository,
    private val container: AppContainer,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val pendingConfirmations = Channel<ConfirmationRequest>(capacity = 50)
    private val activeConfirmations = ConcurrentHashMap<String, ConfirmationRequest>()
    private val confirmationResults = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val confirmationResultsFlow = confirmationResults.asStateFlow()

    private val CHANNEL_ID = "dangerous_action_confirmation"
    private val NOTIFICATION_ID_BASE = 10000

    init {
        createNotificationChannel()
        startProcessor()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.dangerous_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.dangerous_channel_description)
                enableVibration(true)
                setShowBadge(true)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    /** Request confirmation for a dangerous action. */
    suspend fun requestConfirmation(
        toolName: String,
        toolArgs: String,
        reason: String,
        taskId: String?,
    ): Boolean {
        val currentSettings = settings.settings.first()
        val shellDangerous = ShellPolicy.isShellTool(toolName) &&
            ShellPolicy.requiresDangerousConfirmation(toolArgs)
        if (!shellDangerous && !currentSettings.dangerousToolActions.contains(toolName)) {
            return true // Not a dangerous action
        }

        val requestId = UUID.randomUUID().toString()
        val request = ConfirmationRequest(
            id = requestId,
            toolName = toolName,
            toolArgs = toolArgs,
            reason = reason,
            taskId = taskId,
            timestamp = System.currentTimeMillis(),
        )

        activeConfirmations[requestId] = request
        pendingConfirmations.send(request)

        // Show notification for background confirmation
        showNotification(request)

        // Wait for result with timeout
        return withTimeoutOrNull(30_000) {
            confirmationResultsFlow.first { it.containsKey(requestId) }[requestId] ?: false
        } ?: false // Timeout = deny
    }

    /** Process confirmation requests. */
    private fun startProcessor() {
        scope.launch {
            for (request in pendingConfirmations) {
                // In foreground, we could show a dialog
                // In background, notification handles it
                // The result comes from notification actions
            }
        }
    }

    /** Handle user response from notification. */
    fun handleResponse(requestId: String, approved: Boolean) {
        activeConfirmations.remove(requestId)
        confirmationResults.value = confirmationResults.value + (requestId to approved)

        // Cancel notification
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(NOTIFICATION_ID_BASE + requestId.hashCode())
    }

    private fun showNotification(request: ConfirmationRequest) {
        val approveIntent = Intent(context, ConfirmationReceiver::class.java).apply {
            action = "APPROVE"
            putExtra("request_id", request.id)
        }
        val denyIntent = Intent(context, ConfirmationReceiver::class.java).apply {
            action = "DENY"
            putExtra("request_id", request.id)
        }

        val approvePending = PendingIntent.getBroadcast(
            context, request.id.hashCode(), approveIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val denyPending = PendingIntent.getBroadcast(
            context, request.id.hashCode() + 1, denyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(context.getString(R.string.ui_approval_needed))
            .setContentText(request.toolArgs.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "${request.toolName}\n${request.toolArgs.take(200)}\n${if (request.reason == "Run shell command on device") context.getString(R.string.dangerous_reason_shell) else request.reason}"
            ))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .addAction(NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_save, context.getString(R.string.ui_approve), approvePending
            ).build())
            .addAction(NotificationCompat.Action.Builder(
                android.R.drawable.ic_delete, context.getString(R.string.ui_deny), denyPending
            ).build())
            .build()

        val manager = NotificationManagerCompat.from(context)
        manager.notify(NOTIFICATION_ID_BASE + request.id.hashCode(), notification)
    }
}

/** Confirmation request for dangerous action. */
@Serializable
data class ConfirmationRequest(
    val id: String,
    val toolName: String,
    val toolArgs: String,
    val reason: String,
    val taskId: String?,
    val timestamp: Long,
)

/** Broadcast receiver for notification actions. */
class ConfirmationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val requestId = intent.getStringExtra("request_id") ?: return
        val action = intent.action ?: return
        val approved = action == "APPROVE"

        // Get the confirmation manager from container
        val app = context.applicationContext as? com.aether.app.AetherApp
        app?.container?.dangerousActionConfirmation?.handleResponse(requestId, approved)
    }
}
