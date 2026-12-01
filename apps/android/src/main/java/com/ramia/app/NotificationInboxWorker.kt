package com.ramia.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ramia.app.data.TokenVault
import com.ramia.data.network.ApiException
import com.ramia.data.network.RamApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Polls the persistent server inbox and displays local Android notifications. */
class NotificationInboxWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if(BuildConfig.RAMIA_API_BASE_URL.endsWith(".invalid")) return@withContext Result.success()
        val vault=TokenVault(applicationContext)
        if(vault.read()==null) return@withContext Result.success()
        if(!notificationsAllowed(applicationContext)) return@withContext Result.success()
        try {
            val api=RamApi(BuildConfig.RAMIA_API_BASE_URL,vault)
            val response=api.notifications()
            val items=response.optJSONArray("items") ?: return@withContext Result.success()
            for(index in 0 until items.length()) {
                val item=items.optJSONObject(index) ?: continue
                val id=item.optString("id")
                if(id.isBlank()) continue
                showNotification(applicationContext,id,item.optString("title"),item.optString("body"))
                // Acknowledge only after Android accepted the local notification.
                try { api.acknowledgeNotification(id) }
                catch(error:ApiException) { if(error.status!=404) throw error }
            }
            Result.success()
        } catch(error:ApiException) {
            if(error.status==401) Result.success() else if(error.status>=500) Result.retry() else Result.failure()
        } catch(_:IOException) {
            Result.retry()
        } catch(_:SecurityException) {
            // Keep the server item pending if Android notification permission was revoked.
            Result.success()
        } catch(_:Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val CHANNEL_ID="ramia_server_inbox"
        private const val PERIODIC_NAME="ramia-server-notification-inbox"

        fun schedule(context:Context) {
            val constraints=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val periodic=PeriodicWorkRequestBuilder<NotificationInboxWorker>(15,TimeUnit.MINUTES)
                .setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_NAME,ExistingPeriodicWorkPolicy.KEEP,periodic)
            enqueueNow(context)
        }

        fun enqueueNow(context:Context) {
            val constraints=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request=OneTimeWorkRequestBuilder<NotificationInboxWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork("ramia-server-notification-inbox-now",ExistingWorkPolicy.REPLACE,request)
        }

        private fun notificationsAllowed(context:Context):Boolean {
            if(!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
            return Build.VERSION.SDK_INT<33 || ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED
        }

        private fun showNotification(context:Context,id:String,title:String,body:String) {
            val manager=context.getSystemService(NotificationManager::class.java)
            if(Build.VERSION.SDK_INT>=26 && manager.getNotificationChannel(CHANNEL_ID)==null) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL_ID,"Notifications RAM IA",NotificationManager.IMPORTANCE_DEFAULT))
            }
            val intent=Intent(context,JarvisActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pending=PendingIntent.getActivity(context,id.hashCode(),intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification=NotificationCompat.Builder(context,CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title.ifBlank { "RAM IA" })
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
            NotificationManagerCompat.from(context).notify(id.hashCode(),notification)
        }
    }
}
