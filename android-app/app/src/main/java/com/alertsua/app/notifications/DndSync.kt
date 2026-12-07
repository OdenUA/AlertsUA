package com.alertsua.app.notifications

import android.content.Context
import android.util.Log
import com.alertsua.app.data.AlertsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.TimeZone

/**
 * Синхронизация «Не турбувати» с сервером: `PUT /subscriptions/dnd` пишет окно
 * во ВСЕ подписки установки, push-воркер внутри окна пуши не отправляет
 * (`skipped` / `DND_ACTIVE`).
 *
 * Отправленная «подпись» настроек хранится локально — повтор только при
 * изменении. Первая синхронизация (подписи нет) идёт всегда: после
 * переустановки подписки восстанавливаются по android_id вместе со старыми
 * dnd-значениями на сервере. [request] с `force` — после создания подписки
 * (на сервере она создаётся с dnd выкл.). Сбой (сеть, 401, нет токена) —
 * догон на следующем старте (MainActivity).
 *
 * Свой scope процесса: запрос не обрывается при уходе с экрана настроек.
 */
object DndSync {

    private const val TAG = "DndSync"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    fun request(context: Context, force: Boolean = false) {
        val appContext = context.applicationContext
        scope.launch { sync(appContext, force) }
    }

    /** IANA-id пояса устройства; «GMT+03:00»-подобные id сервер не примет — тогда null. */
    private fun deviceTimeZoneId(): String? =
        TimeZone.getDefault().id.takeIf { it.contains('/') }

    private suspend fun sync(context: Context, force: Boolean) = mutex.withLock {
        val settings = NotificationSettingsManager(context)
        val repository = AlertsRepository(context)
        val timeZone = deviceTimeZoneId()
        val signature = settings.dndSignature(timeZone)
        val synced = settings.dndSyncedSignature
        val needed = if (force) {
            settings.isDndEnabled() || signature != synced
        } else {
            signature != synced
        }
        if (!needed) return@withLock
        if (repository.loadInstallationToken() == null) return@withLock
        try {
            repository.updateDndSettings(
                rawApiBaseUrl = repository.loadApiBaseUrl(),
                enabled = settings.isDndEnabled(),
                startMinute = settings.getDndStartMinute(),
                endMinute = settings.getDndEndMinute(),
                timeZone = timeZone,
            )
            settings.dndSyncedSignature = signature
            Log.i(TAG, "DND synced: $signature")
        } catch (e: Exception) {
            Log.w(TAG, "DND sync failed, will retry on next start", e)
        }
    }
}
