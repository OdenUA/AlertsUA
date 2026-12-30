package com.alertsua.app.admob

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.alertsua.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Согласие на рекламу через Google UMP — CMP, сертифицированную под IAB TCF.
 *
 * AdMob требует TC-строку в запросах из ЕЭЗ, Великобритании и Швейцарии, поэтому
 * рекламный SDK инициализируется и баннер загружается только после того, как
 * UMP разрешит запросы. Вне этих регионов форма не показывается.
 *
 * Само сообщение публикуется в AdMob: «Конфиденциальность и сообщения» →
 * «Европейские нормативные требования». Без него UMP форму не покажет.
 */
object ConsentManager {
    private const val TAG = "AdConsent"

    /** Можно ли запрашивать рекламу. Compose-состояние: баннер появится сам. */
    var canRequestAds by mutableStateOf(false)
        private set

    /** Нужен ли в настройках пункт для изменения выбора (требование GDPR). */
    var privacyOptionsRequired by mutableStateOf(false)
        private set

    private val mobileAdsInitialized = AtomicBoolean(false)

    /** Вызывать при каждом запуске активити: требования и срок согласия меняются. */
    fun gatherConsent(activity: Activity) {
        val appContext = activity.applicationContext
        val consentInfo = UserMessagingPlatform.getConsentInformation(appContext)

        consentInfo.requestConsentInfoUpdate(
            activity,
            buildParameters(activity),
            {
                if (activity.isFinishing || activity.isDestroyed) {
                    refresh(appContext, consentInfo)
                } else {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                        error?.let { Log.w(TAG, "Consent form: ${it.errorCode} ${it.message}") }
                        refresh(appContext, consentInfo)
                    }
                }
            },
            { error ->
                // Нет сети и т.п. — действует решение из прошлой сессии
                Log.w(TAG, "Consent update: ${error.errorCode} ${error.message}")
                refresh(appContext, consentInfo)
            },
        )
        // Согласие из прошлой сессии: не ждём сеть, чтобы не задерживать баннер
        refresh(appContext, consentInfo)
    }

    fun showPrivacyOptions(activity: Activity, onError: () -> Unit) {
        val appContext = activity.applicationContext
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error != null) {
                Log.w(TAG, "Privacy options: ${error.errorCode} ${error.message}")
                onError()
            }
            refresh(appContext, UserMessagingPlatform.getConsentInformation(appContext))
        }
    }

    private fun refresh(appContext: Context, consentInfo: ConsentInformation) {
        val allowed = consentInfo.canRequestAds()
        if (allowed) initializeMobileAds(appContext)
        canRequestAds = allowed
        privacyOptionsRequired = consentInfo.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun initializeMobileAds(appContext: Context) {
        if (!mobileAdsInitialized.compareAndSet(false, true)) return
        // В IO, чтобы не блокировать главный поток
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MobileAds.initialize(appContext) { Log.d(TAG, "MobileAds SDK initialized") }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize MobileAds SDK", e)
            }
        }
    }

    private fun buildParameters(activity: Activity): ConsentRequestParameters {
        val builder = ConsentRequestParameters.Builder()
        if (BuildConfig.DEBUG) {
            // Debug-сборка на эмуляторе ведёт себя как в ЕЭЗ — форму видно из любой
            // страны. На реальном устройстве UMP эту настройку игнорирует.
            builder.setConsentDebugSettings(
                ConsentDebugSettings.Builder(activity)
                    .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
                    .build()
            )
        }
        return builder.build()
    }
}
