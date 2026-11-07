package com.ramia.app.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ramia.app.BuildConfig
import com.ramia.app.data.TokenVault
import com.ramia.core.domain.*
import com.ramia.data.network.ApiException
import com.ramia.data.network.RamApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Exact alarm for user-facing reminder times, with durable WorkManager fallback. */
object AutomationScheduler {
    private const val EXTRA_ID = "automation_id"
    private fun pendingIntent(context: Context, id: String): PendingIntent {
        val intent = Intent(context, AutomationAlarmReceiver::class.java).setData(Uri.parse("ramia-automation://run/$id")).putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(context, id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(context: Context, automation: Automation) {
        if (automation.status != AutomationStatus.ACTIVE || automation.nextRun == null) return
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val delay = (automation.nextRun - System.currentTimeMillis()).coerceAtLeast(0)
        if (Build.VERSION.SDK_INT >= 31 && alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, automation.nextRun, pendingIntent(context, automation.id))
        } else {
            enqueueWork(context, automation.id, delay)
        }
    }

    fun cancel(context: Context, id: String) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context, id))
        WorkManager.getInstance(context).cancelUniqueWork("automation-$id")
    }

    internal fun enqueueWork(context: Context, id: String, delayMillis: Long = 0) {
        val request = OneTimeWorkRequestBuilder<AutomationExecutionWorker>()
            .setInputData(workDataOf(EXTRA_ID to id))
            .setInitialDelay(delayMillis.coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("automation-$id", ExistingWorkPolicy.REPLACE, request)
    }

    suspend fun rescheduleAll(context: Context, userId: String) {
        AutomationRoomStore.get(context).activeForUser(userId).forEach { schedule(context, it) }
    }
}

class AutomationAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra("automation_id")?.let { AutomationScheduler.enqueueWork(context, it) }
    }
}

class AutomationBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            try {
                val api = RamApi(BuildConfig.RAMIA_API_BASE_URL, TokenVault(context))
                val profile = api.profile()
                AutomationRoomStore.get(context).recoverInterruptedRuns(System.currentTimeMillis())
                AutomationScheduler.rescheduleAll(context, profile.optString("id"))
            } catch (_: Exception) {
                // Keep the local records; the next app start can reconcile them with the server.
            } finally { pending.finish() }
        }
    }
}

class AutomationExecutionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val id = inputData.getString("automation_id") ?: return@withContext Result.failure()
        val store = AutomationRoomStore.get(applicationContext)
        val automation = store.find(id) ?: return@withContext Result.failure()
        if (automation.status != AutomationStatus.ACTIVE) return@withContext Result.success()
        val localRunId = UUID.randomUUID().toString()
        val beganAt = System.currentTimeMillis()
        val localRun = AutomationRun(localRunId, id, beganAt, status = AutomationRunStatus.RUNNING)
        if (!store.startRun(localRun)) return@withContext Result.retry()
        val api = RamApi(BuildConfig.RAMIA_API_BASE_URL, TokenVault(applicationContext))
        var serverRunId: String? = null
        var serverFinished = false
        try {
            // This endpoint rechecks ULTRA/AGENT and atomically claims the run before any action.
            val start = api.startAutomationRun(id)
            serverRunId = start.getString("run_id")
            val actions = start.getJSONArray("actions")
            val logs = mutableListOf<AutomationStepLog>()
            var summary: String? = null
            for (index in 0 until actions.length()) {
                val action = api.authorizeAutomationStep(id, serverRunId!!, index).getJSONObject("action")
                require(action.getString("tool") == "notification.remind") { "Outil non pris en charge sur cet appareil." }
                val text = action.getJSONObject("arguments").optString("text").trim()
                require(text.isNotEmpty() && text.length <= 500) { "Texte de rappel invalide." }
                require(androidx.core.content.ContextCompat.checkSelfPermission(applicationContext, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < 33) {
                    "Autorisez les notifications dans Android pour recevoir ce rappel."
                }
                NotificationDelivery.show(applicationContext, id, automation.name, text)
                summary = "Rappel affiché : $text"
                logs += AutomationStepLog(index + 1, action.getString("tool"), "SUCCEEDED", summary)
            }
            api.finishAutomationRun(id, serverRunId!!, JSONObject().put("status", "SUCCEEDED").put("steps", logs.toJson()).put("result_summary", summary))
            serverFinished = true
            store.finishRun(localRun.copy(endedAt = System.currentTimeMillis(), status = AutomationRunStatus.SUCCEEDED, steps = logs, resultSummary = summary))
            try {
                val remote = api.automation(id)
                val status = runCatching { AutomationStatus.valueOf(remote.optString("status")) }.getOrDefault(AutomationStatus.ERROR)
                store.setStatus(id, status)
                val nextRun = remote.optString("next_run").takeIf(String::isNotBlank)?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                store.updateSchedule(id, nextRun)
                remoteToDomain(automation, remote, nextRun)?.let { AutomationScheduler.schedule(applicationContext, it) }
            } catch (_: Exception) {
                store.setStatus(id, AutomationStatus.PAUSED)
            }
            Result.success()
        } catch (error: Exception) {
            if (serverFinished) {
                runCatching { store.finishRun(localRun.copy(endedAt = System.currentTimeMillis(), status = AutomationRunStatus.SUCCEEDED, resultSummary = "Exécution terminée ; synchronisation à rétablir.")) }
                store.setStatus(id, AutomationStatus.PAUSED)
                return@withContext Result.success()
            }
            val detail = error.message ?: "L’exécution du rappel a échoué."
            if (serverRunId != null) runCatching {
                api.finishAutomationRun(id, serverRunId!!, JSONObject().put("status", "FAILED").put("error", detail.take(2000)))
            }
            runCatching { store.finishRun(localRun.copy(endedAt = System.currentTimeMillis(), status = AutomationRunStatus.FAILED, error = detail.take(2000))) }
            if (error is ApiException && error.status == 403) {
                store.setStatus(id, AutomationStatus.PAUSED)
                Result.success()
            } else if (runAttemptCount < 3 && (error is java.io.IOException || error is ApiException && error.status >= 500)) {
                Result.retry()
            } else {
                if (serverRunId != null) store.setStatus(id, AutomationStatus.ERROR)
                Result.failure()
            }
        }
    }

    private fun remoteToDomain(base: Automation, json: JSONObject, nextRun: Long?): Automation? = runCatching {
        base.copy(
            status = AutomationStatus.valueOf(json.getString("status")),
            lastRun = json.optString("last_run").takeIf(String::isNotBlank)?.let { Instant.parse(it).toEpochMilli() },
            nextRun = nextRun,
            lastResult = json.optString("last_result").takeIf(String::isNotBlank),
            runCount = json.optInt("run_count"),
        )
    }.getOrNull()
}

private object NotificationDelivery {
    private const val CHANNEL = "ramia_automation_reminders"
    fun show(context: Context, id: String, title: String, text: String) {
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(android.app.NotificationChannel(CHANNEL, "Rappels RAM IA", android.app.NotificationManager.IMPORTANCE_DEFAULT))
        }
        val notification = androidx.core.app.NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title.ifBlank { "RAM IA · Rappel" })
            .setContentText(text)
            .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        androidx.core.app.NotificationManagerCompat.from(context).notify(id.hashCode(), notification)
    }
}

private fun List<AutomationStepLog>.toJson(): org.json.JSONArray = org.json.JSONArray().also { array -> forEach { step ->
    array.put(JSONObject().put("index", step.index).put("tool", step.tool).put("status", step.status).put("message", step.message))
} }
