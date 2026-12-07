package com.alertsua.app.notifications

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.alertsua.app.R
import com.alertsua.app.data.AlertsRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlertFirebaseService : FirebaseMessagingService() {

    companion object {
        private const val DEDUPE_PREFS = "alert_push_dedupe"
        private const val RECENT_DISPATCH_KEYS = "recent_dispatch_keys"
        private const val MAX_RECENT_DISPATCH_KEYS = 100

        private var largeIconBitmap: Bitmap? = null
        private val dedupeLock = Any()

        private const val TAG = "AlertsUaFirebase"

        // Внутренний контракт FCM SDK (NotificationParams.isNotification):
        // сообщение SDK показывает сам, если `gcm.n.e == "1"` (старый префикс
        // `gcm.notification.`). Ключи сняты javap-ом с firebase-messaging 24.1.2.
        private const val ACTION_FCM_RECEIVE = "com.google.android.c2dm.intent.RECEIVE"
        private val NOTIFICATION_FLAG_KEYS = listOf("gcm.n.e", "gcm.notification.e")
        private val NOTIFICATION_TITLE_KEYS = listOf("gcm.n.title", "gcm.notification.title")
        private val NOTIFICATION_BODY_KEYS = listOf("gcm.n.body", "gcm.notification.body")
        private const val DATA_TITLE = "title"
        private const val DATA_BODY = "body"
    }

    /**
     * Все пуши — через наш [onMessageReceived], и в фоне тоже (фикс звука).
     *
     * Сервер шлёт notification+data. Для такого сообщения в фоне FCM SDK
     * рисует карточку сам, мимо [onMessageReceived], в fallback-канале
     * «Miscellaneous» с системным звуком — выбранный звук/вибрация и
     * дедупликация не применялись. Снимаем флаг `gcm.n.e` и переносим
     * title/body в data: SDK считает сообщение data-only и отдаёт его в
     * [onMessageReceived] (канал по настройкам, tag `alert_<subscription_id>`).
     * Без извлечённого заголовка или при любом сбое интент уходит в SDK как есть.
     */
    override fun handleIntent(intent: Intent) {
        runCatching {
            if (intent.action == ACTION_FCM_RECEIVE) stripNotificationPayload(intent)
        }.onFailure { Log.w(TAG, "notification payload rewrite failed", it) }
        super.handleIntent(intent)
    }

    private fun stripNotificationPayload(intent: Intent) {
        val extras = intent.extras ?: return
        if (NOTIFICATION_FLAG_KEYS.none { extras.getString(it) == "1" }) return
        val title = NOTIFICATION_TITLE_KEYS.firstNotNullOfOrNull { extras.getString(it) }
        val body = NOTIFICATION_BODY_KEYS.firstNotNullOfOrNull { extras.getString(it) }
        if (title == null && extras.getString(DATA_TITLE) == null) return
        NOTIFICATION_FLAG_KEYS.forEach(intent::removeExtra)
        if (title != null && !extras.containsKey(DATA_TITLE)) intent.putExtra(DATA_TITLE, title)
        if (body != null && !extras.containsKey(DATA_BODY)) intent.putExtra(DATA_BODY, body)
    }

    private fun shouldShowNotification(
        context: Context,
        dispatchId: String?,
        subscriptionId: String?,
        stateVersion: String?,
        dispatchKind: String,
    ): Boolean {
        val dedupeKey = when {
            dispatchId != null -> "dispatch:$dispatchId"
            stateVersion != null -> "state:$stateVersion:${subscriptionId.orEmpty()}:$dispatchKind"
            else -> return true
        }

        synchronized(dedupeLock) {
            val prefs = context.applicationContext.getSharedPreferences(DEDUPE_PREFS, Context.MODE_PRIVATE)
            val recentKeys = LinkedHashSet<String>()
            prefs.getString(RECENT_DISPATCH_KEYS, null)
                ?.lineSequence()
                ?.filter { it.isNotEmpty() }
                ?.forEach(recentKeys::add)

            if (!recentKeys.add(dedupeKey)) {
                return false
            }

            while (recentKeys.size > MAX_RECENT_DISPATCH_KEYS) {
                val iterator = recentKeys.iterator()
                iterator.next()
                iterator.remove()
            }
            prefs.edit()
                .putString(RECENT_DISPATCH_KEYS, recentKeys.joinToString("\n"))
                .apply()
            return true
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i("AlertsUaFirebase", "Новий FCM token (${token.length} chars)")
        val repo = AlertsRepository(applicationContext)
        repo.saveFcmToken(token)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val apiBaseUrl = repo.loadApiBaseUrl()
                repo.ensureInstallationRegistered(apiBaseUrl)
                // Update the token on server to ensure push notifications continue working
                repo.updateFcmToken(apiBaseUrl)
            } catch (e: Exception) {
                Log.w("AlertsUaFirebase", "Re-registration after token refresh failed", e)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val settingsManager = NotificationSettingsManager(this)
        settingsManager.ensureNotificationChannel()

        // После handleIntent title/body лежат в data (notification == null).
        val title = message.notification?.title
            ?: message.data[DATA_TITLE]
            ?: getString(R.string.push_title_start)
        val body = message.notification?.body
            ?: message.data[DATA_BODY]
            ?: getString(R.string.push_body_start)
        val dispatchId = message.data["dispatch_id"]?.trim()?.takeIf { it.isNotEmpty() }
        val subscriptionId = message.data["subscription_id"]?.trim()?.takeIf { it.isNotEmpty() }
        val stateVersion = message.data["state_version"]?.trim()?.takeIf { it.isNotEmpty() }
        val dispatchKind = message.data["dispatch_kind"] ?: "start"
        val isStart = dispatchKind == "start"

        if (!shouldShowNotification(this, dispatchId, subscriptionId, stateVersion, dispatchKind)) {
            AlertUpdateBus.notifyUpdate()
            return
        }

        val color = if (isStart) 0xFFD32F2F.toInt() else 0xFF388E3C.toInt()
        // largeIcon декодируем один раз за процесс, а не на каждый push
        val largeIcon = largeIconBitmap
            ?: BitmapFactory.decodeResource(resources, R.drawable.ic_notification_large)?.also { largeIconBitmap = it }

        val builder = NotificationCompat.Builder(this, settingsManager.getNotificationChannelId())
            .setSmallIcon(R.drawable.ic_notification_small)
            .setLargeIcon(largeIcon)
            .setColor(color)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        settingsManager.applyToBuilder(builder)

        val notificationManager = NotificationManagerCompat.from(this)
        val notification = builder.build()
        when {
            subscriptionId != null -> notificationManager.notify("alert_$subscriptionId", 0, notification)
            dispatchId != null -> notificationManager.notify(dispatchId, 0, notification)
            else -> notificationManager.notify(
                (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
                notification,
            )
        }

        // Будим карту: свежие статусы/угрозы подтянутся немедленно
        AlertUpdateBus.notifyUpdate()
    }
}

