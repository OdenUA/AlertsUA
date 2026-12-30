package com.alertsua.app

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.alertsua.app.admob.ConsentManager
import com.alertsua.app.data.AlertsRepository
import com.alertsua.app.map.MapReadyState
import com.alertsua.app.notifications.DndSync
import com.alertsua.app.rateprompt.RatePromptManager
import com.alertsua.app.ui.AlertsUaApp
import com.alertsua.app.updates.AppUpdateHelper
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        // Страховочный лимит удержания splash (стиль онлайн, офлайн может не загрузиться)
        private const val SPLASH_TIMEOUT_MS = 12_000L
    }
    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            Log.i("AlertsUaFirebase", "POST_NOTIFICATIONS granted=$isGranted")
        }

    // Location permission state - will be observed by Composable
    var locationPermissionGranted by mutableStateOf(false)
        private set

    // Rate prompt manager
    private lateinit var ratePromptManager: RatePromptManager
    var forceShowRatePrompt by mutableStateOf(false)
        private set

    // Google Play In-App Updates
    private lateinit var appUpdateHelper: AppUpdateHelper

    // Callback to request location permission from Composable
    var requestLocationPermissionCallback: (() -> Unit)? = null
        private set

    private val requestLocationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            Log.i("AlertMapScreen", "ACCESS_FINE_LOCATION granted=$isGranted")
            locationPermissionGranted = isGranted
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // SplashScreen API: ставится до super.onCreate/setContent.
        // Держим splash, пока карта не загрузила стиль; страховочный таймаут —
        // чтобы без сети (OpenFreeMap не грузится) экран не висел вечно.
        val splashScreen = installSplashScreen()
        val splashDeadline = SystemClock.elapsedRealtime() + SPLASH_TIMEOUT_MS
        splashScreen.setKeepOnScreenCondition {
            !MapReadyState.isMapReady && SystemClock.elapsedRealtime() < splashDeadline
        }
        super.onCreate(savedInstanceState)

        enableEdgeToEdgeManually()

        // Initialize rate prompt manager
        ratePromptManager = RatePromptManager(applicationContext)
        ratePromptManager.recordAppOpen()
        forceShowRatePrompt = intent.getStringExtra(RatePromptManager.EXTRA_FORCE_SHOW) == "true"

        // In-App Updates: проверка апдейта один раз за процесс
        appUpdateHelper = AppUpdateHelper(applicationContext)

        // Check if we already have location permission
        locationPermissionGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        // Set up callback for requesting location permission
        requestLocationPermissionCallback = {
            Log.i("AlertMapScreen", "Requesting ACCESS_FINE_LOCATION from MainActivity")
            requestLocationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        setContent {
            val updateReady by appUpdateHelper.updateDownloaded.collectAsState()
            // «Пізніше» прячет диалог; onResumed снова поднимет флаг при DOWNLOADED
            var updateDialogDismissed by remember { mutableStateOf(false) }
            val updateScope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                appUpdateHelper.checkForUpdate(this@MainActivity)
            }

            Box {
                AlertsUaApp(
                    locationPermissionGranted = locationPermissionGranted,
                    requestLocationPermission = requestLocationPermissionCallback,
                    forceShowRatePrompt = forceShowRatePrompt
                )

                if (updateReady && !updateDialogDismissed) {
                    AlertDialog(
                        onDismissRequest = { updateDialogDismissed = true },
                        title = {
                            Text(text = stringResource(R.string.app_update_ready_title))
                        },
                        text = {
                            Text(text = stringResource(R.string.app_update_ready_message))
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                updateScope.launch { appUpdateHelper.completeUpdate() }
                            }) {
                                Text(text = stringResource(R.string.app_update_restart))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { updateDialogDismissed = true }) {
                                Text(text = stringResource(R.string.app_update_later))
                            }
                        },
                    )
                }
            }
        }

        ensureNotificationsPermission()

        // Согласие на рекламу (UMP): проверяется при каждом запуске
        ConsentManager.gatherConsent(this)

        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                Log.i("AlertsUaFirebase", "FCM token received (${token.length} chars)")
                val repo = AlertsRepository(applicationContext)
                repo.saveFcmToken(token)
                // Register installation with the backend and update FCM token
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val apiBaseUrl = repo.loadApiBaseUrl()
                        repo.ensureInstallationRegistered(apiBaseUrl)
                        // Always update FCM token to ensure push notifications work
                        repo.updateFcmToken(apiBaseUrl)
                        // «Не турбувати»: догон несинхронизированных настроек
                        DndSync.request(applicationContext)
                    } catch (e: Exception) {
                        Log.w("AlertsUaFirebase", "Installation registration failed", e)
                    }
                }
            } else {
                Log.w("AlertsUaFirebase", "Не вдалося отримати FCM token", task.exception)
            }
        }
    }

    /**
     * Edge-to-edge без deprecated API на Android 15+ (API 35).
     *
     * androidx.activity:1.9.3 `enableEdgeToEdge()` на API 35 вызывает deprecated
     * `Window.setStatusBarColor`/`setNavigationBarColor` и ставит
     * `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`, из-за чего Play Console
     * выдаёт предупреждение об отображении от края до края. Поэтому настройку
     * выполняем вручную: deprecated-вызовы выполняются только на старых API,
     * где они ещё поддерживаются.
     */
    private fun enableEdgeToEdgeManually() {
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val isDarkMode =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES

        if (Build.VERSION.SDK_INT < 35) {
            // Deprecated в API 35; на Android 15+ системные панели прозрачны по умолчанию
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = when {
                Build.VERSION.SDK_INT >= 29 -> Color.TRANSPARENT
                // Скрим для контраста кнопочной навигации на API 26-28 (как в enableEdgeToEdge)
                isDarkMode -> Color.argb(0x80, 0x1b, 0x1b, 0x1b)
                else -> Color.argb(0xe6, 0xff, 0xff, 0xff)
            }
        }

        if (Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = true
        }

        // Рисуем контент под вырезом камеры; SHORT_EDGES deprecated в API 35,
        // поэтому на API 30+ используем ALWAYS
        if (Build.VERSION.SDK_INT >= 30) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= 28) {
            @Suppress("DEPRECATION")
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDarkMode
            isAppearanceLightNavigationBars = !isDarkMode
        }
    }

    private fun ensureNotificationsPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return
        }

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { appUpdateHelper.onResumed(this@MainActivity) }
        // Подхватываем разрешение геолокации, выданное через системные настройки
        locationPermissionGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onDestroy() {
        if (::appUpdateHelper.isInitialized) {
            appUpdateHelper.release()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        forceShowRatePrompt = intent.getStringExtra(RatePromptManager.EXTRA_FORCE_SHOW) == "true"
    }
}
