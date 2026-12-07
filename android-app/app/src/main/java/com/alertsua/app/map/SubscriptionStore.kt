package com.alertsua.app.map

import androidx.compose.runtime.mutableStateListOf
import com.alertsua.app.data.AlertsRepository
import com.alertsua.app.data.SubscriptionPin

/**
 * Единый список подписок для карты (маркеры, карточка региона) и настроек
 * («Мої підписки»). Singleton, как и CurrentAlertBannerState: экран карты
 * в приложении один, а настройки открываются оверлеем поверх него, так что
 * отписка из настроек сразу убирает маркер с карты.
 */
object SubscriptionStore {
    val pins = mutableStateListOf<SubscriptionPin>()
    private var loaded = false

    fun ensureLoaded(repository: AlertsRepository) {
        if (loaded) return
        loaded = true
        pins.clear()
        pins.addAll(repository.loadSubscriptionPins())
    }

    fun replaceAll(repository: AlertsRepository, newPins: List<SubscriptionPin>) {
        pins.clear()
        pins.addAll(newPins)
        repository.saveSubscriptionPins(pins)
    }

    fun add(repository: AlertsRepository, pin: SubscriptionPin) {
        pins.add(pin)
        repository.saveSubscriptionPins(pins)
    }

    /** Отписка на сервере + удаление из списка. Бросает исключение при ошибке сети. */
    suspend fun unsubscribe(repository: AlertsRepository, apiBaseUrl: String, subscriptionId: String) {
        repository.deleteSubscription(apiBaseUrl, subscriptionId)
        pins.removeAll { it.subscriptionId == subscriptionId }
        repository.saveSubscriptionPins(pins)
    }
}

/** Уровень подписки по сохранённой метке ("Громада" / "Район" / "Область"). */
enum class SubscriptionScope(val apiLabel: String) {
    HROMADA("Громада"),
    RAION("Район"),
    OBLAST("Область");

    companion object {
        fun fromLabel(label: String?): SubscriptionScope =
            entries.firstOrNull { it.apiLabel == label } ?: HROMADA
    }
}

val SubscriptionPin.scope: SubscriptionScope get() = SubscriptionScope.fromLabel(levelLabel)

/** Покрывает ли подписка указанный регион (по uid своего уровня). */
fun SubscriptionPin.covers(leafUid: Int, raionUid: Int?, oblastUid: Int?): Boolean = when (scope) {
    SubscriptionScope.HROMADA -> this.leafUid != null && this.leafUid == leafUid
    SubscriptionScope.RAION -> this.raionUid != null && this.raionUid == raionUid
    SubscriptionScope.OBLAST -> this.oblastUid != null && this.oblastUid == oblastUid
}
