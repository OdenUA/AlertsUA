package com.alertsua.app.ui

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.alertsua.app.R
import com.alertsua.app.data.AlertsRepository
import com.alertsua.app.data.THEME_MODE_DARK
import com.alertsua.app.data.THEME_MODE_LIGHT
import com.alertsua.app.map.CurrentAlertBannerState
import com.alertsua.app.admob.AdManager
import com.alertsua.app.admob.ConsentManager
import com.alertsua.app.admob.AdMobBanner as AdMobComposableBanner
import com.alertsua.app.map.AlertMapScreen
import com.alertsua.app.rateprompt.RatePromptManager
import com.alertsua.app.ui.faq.DonateDialog
import com.alertsua.app.ui.faq.FaqBottomSheet
import com.alertsua.app.ui.rateprompt.RatePromptCard
import com.alertsua.app.ui.settings.SettingsScreen

// Telegram-каналы — источники угроз. Можно включать/выключать в любой комбинации.
private const val THREAT_CHANNEL_KPSZSU = "@kpszsu"
private const val THREAT_CHANNEL_WAR_MONITOR = "@war_monitor"
private const val THREAT_CHANNEL_ROZVIDKANEBA = "@rozvidkaneba"

private val THREAT_CHANNEL_OPTIONS = listOf(
    ThreatChannelOption(THREAT_CHANNEL_KPSZSU, "Повітряні сили ЗСУ", R.drawable.ic_threat_layers_telegram_active),
    ThreatChannelOption(THREAT_CHANNEL_WAR_MONITOR, "War Monitor", R.drawable.ic_threat_layers_war_monitor),
    ThreatChannelOption(THREAT_CHANNEL_ROZVIDKANEBA, "Розвідка Неба", R.drawable.ic_threat_layers_rozvidkaneba),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsUaApp(
    locationPermissionGranted: Boolean = false,
    requestLocationPermission: (() -> Unit)? = null,
    forceShowRatePrompt: Boolean = false
) {
    val context = LocalContext.current
    val repository = remember(context) { AlertsRepository(context) }
    val activity = context as? Activity
    val view = LocalView.current
    val applicationContext = LocalContext.current.applicationContext

    // Определяем системную тему более надежным способом
    val isSystemDark = when (applicationContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
        Configuration.UI_MODE_NIGHT_YES -> true
        Configuration.UI_MODE_NIGHT_NO -> false
        else -> false
    }
    val configuration = LocalConfiguration.current

    // Режим темы: системная / светлая / тёмная (выбирается в настройках).
    // Старое булево значение мигрирует в light/dark (AlertsRepository.loadThemeMode).
    var themeMode by rememberSaveable { mutableStateOf(repository.loadThemeMode()) }
    val darkMode = when (themeMode) {
        THEME_MODE_DARK -> true
        THEME_MODE_LIGHT -> false
        else -> isSystemDark
    }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    // Выбранные каналы-источники угроз: восстанавливаем из SharedPreferences, при переключении — сохраняем
    var activeThreatChannelsCsv by rememberSaveable { mutableStateOf(repository.loadThreatChannelsCsv()) }
    val activeThreatChannels = remember(activeThreatChannelsCsv) {
        activeThreatChannelsCsv.split(',').filter { it.isNotBlank() }.toSet()
    }
    val toggleThreatChannel: (String) -> Unit = { channel ->
        val current = activeThreatChannelsCsv.split(',').filter { it.isNotBlank() }.toSet()
        val nextCsv = if (channel in current) {
            (current - channel).joinToString(",")
        } else {
            (current + channel).joinToString(",")
        }
        activeThreatChannelsCsv = nextCsv
        repository.saveThreatChannelsCsv(nextCsv)
    }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var showFaqDialog by remember { mutableStateOf(false) }
    var showDonateDialog by rememberSaveable { mutableStateOf(false) }
    var showSettingsScreen by rememberSaveable { mutableStateOf(false) }
    var showLayersSheet by rememberSaveable { mutableStateOf(false) }
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Rate prompt
    val ratePromptManager = remember(context) { RatePromptManager(context) }
    var showRatePrompt by remember { mutableStateOf(false) }

    // Обновляем showRatePrompt при изменении forceShowRatePrompt
    LaunchedEffect(forceShowRatePrompt) {
        showRatePrompt = ratePromptManager.shouldShowPrompt() || forceShowRatePrompt
        Log.d("RatePromptUI", "showRatePrompt=$showRatePrompt (forceShow=$forceShowRatePrompt)")
    }


    DisposableEffect(activity, view, isFullscreen) {
        val window = activity?.window
        if (window != null) {
            val insetsController = WindowCompat.getInsetsController(window, view)
            if (isFullscreen) {
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            val cleanupWindow = activity?.window
            if (cleanupWindow != null) {
                WindowCompat.getInsetsController(cleanupWindow, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    fun openPlayStore() {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=com.alertsua.app")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=com.alertsua.app")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(this)
            }
        } else {
            context.startActivity(intent)
        }
    }

    val colorScheme = remember(darkMode) { if (darkMode) darkColorScheme() else lightColorScheme() }
    // Значки строки состояния и навигации — по теме ПРИЛОЖЕНИЯ. MainActivity
    // выставляет их по системной теме, и при «система тёмная, приложение
    // светлое» белые значки терялись на светлом фоне.
    LaunchedEffect(darkMode, activity) {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkMode
                isAppearanceLightNavigationBars = !darkMode
            }
        }
    }
    // ModalBottomSheet (M3) красит значки строки состояния своего окна по
    // isSystemInDarkTheme(), т.е. по LocalConfiguration.uiMode. Подменяем
    // night-бит на выбранную в приложении тему.
    val themedConfiguration = remember(configuration, darkMode) {
        Configuration(configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (darkMode) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
    }
    CompositionLocalProvider(LocalConfiguration provides themedConfiguration) {
    MaterialTheme(
        colorScheme = colorScheme,
    ) {
        // Настройки — ОВЕРЛЕЙ над картой, а не свап экранов: раньше карта
        // полностью уничтожалась (повторная загрузка стиля по сети, 1.6 МБ
        // geojson-ассетов, перезагрузка AdMob-баннера) на каждый заход.
        Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                if (!isLandscape && !isFullscreen) {
                    androidx.compose.material3.BottomAppBar(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        containerColor = Color.Transparent,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        // 5 кнопок: каналы угроз собраны в лист «Шари», тема —
                        // в настройках, ручное обновление — в листе «Шари».
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MainActionButtons(
                                activeChannelCount = activeThreatChannels.size,
                                isFullscreen = isFullscreen,
                                onLayers = { showLayersSheet = true },
                                onHelp = { showFaqDialog = true },
                                onDonate = { showDonateDialog = true },
                                onSettings = { showSettingsScreen = true },
                                onToggleFullscreen = { isFullscreen = !isFullscreen },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            // Статус тривоги у поточній громаді (по GPS) — первым, над рекламой:
            // это главное, ради чего открывают приложение
            val statusBlock: @Composable () -> Unit = {
                CurrentAlertStatusBanner(
                    darkMode = darkMode,
                    onEnableLocation = { requestLocationPermission?.invoke() },
                    onOpenHromada = { CurrentAlertBannerState.openHromadaRequests++ },
                )
                StaleDataWarning()
            }
            val actionButtons: @Composable () -> Unit = {
                MainActionButtons(
                    activeChannelCount = activeThreatChannels.size,
                    isFullscreen = isFullscreen,
                    onLayers = { showLayersSheet = true },
                    onHelp = { showFaqDialog = true },
                    onDonate = { showDonateDialog = true },
                    onSettings = { showSettingsScreen = true },
                    onToggleFullscreen = { isFullscreen = !isFullscreen },
                )
            }
            // Карта + оверлейные элементы — общая для обеих раскладок
            val mapArea: @Composable (Modifier) -> Unit = { areaModifier ->
                Box(modifier = areaModifier) {
                    AlertMapScreen(
                        modifier = Modifier.fillMaxSize(),
                        darkMode = darkMode,
                        refreshTrigger = refreshTrigger,
                        activeThreatChannels = activeThreatChannels,
                        locationPermissionGranted = locationPermissionGranted,
                        requestLocationPermission = requestLocationPermission,
                        mapTopInsetDp = 0,
                    )

                    if (isFullscreen) {
                        IconButton(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(end = 8.dp, top = 8.dp),
                            onClick = { isFullscreen = false },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FullscreenExit,
                                contentDescription = stringResource(R.string.fullscreen_exit),
                            )
                        }
                    }

                    // Rate Prompt Card - показываем внизу над bottom bar
                    if (showRatePrompt && !isFullscreen) {
                        RatePromptCard(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 80.dp)
                                .navigationBarsPadding(),
                            onRate = {
                                ratePromptManager.onRated()
                                openPlayStore()
                                showRatePrompt = false
                            },
                            onLater = {
                                ratePromptManager.onLaterClicked()
                                showRatePrompt = false
                            },
                            onNever = {
                                ratePromptManager.onNeverClicked()
                                showRatePrompt = false
                            }
                        )
                    }
                }
            }

            if (isLandscape && !isFullscreen) {
                // Альбомная: сверху одна строка — слева статус тревоги, справа
                // реклама (по половине ширины); ниже карта на всю ширину, у правого
                // края — узкая панель с кнопками. Раньше статус и реклама шли двумя
                // полосами на всю ширину и съедали ~40% и без того низкого экрана.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            CurrentAlertStatusBanner(
                                darkMode = darkMode,
                                onEnableLocation = { requestLocationPermission?.invoke() },
                                onOpenHromada = { CurrentAlertBannerState.openHromadaRequests++ },
                            )
                        }
                        // Адаптивный баннер подбирается под фактическую ширину
                        // своей половины (AdView фиксирует размер один раз).
                        // Реклама отключена или нет согласия — статус занимает всю строку.
                        if (!AdManager.areAdsDisabled(context) && ConsentManager.canRequestAds) {
                            BoxWithConstraints(
                                // Отступ справа — как у плашки статуса слева
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                AdMobComposableBanner(
                                    modifier = Modifier.fillMaxWidth(),
                                    widthDp = maxWidth.value.toInt(),
                                )
                            }
                        }
                    }
                    StaleDataWarning()
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        mapArea(Modifier.weight(1f).fillMaxHeight())
                        // Кнопки — столбцом справа от карты. Прокрутка — страховка
                        // для совсем низких экранов, чтобы кнопки не сжимались.
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 4.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            actionButtons()
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    statusBlock()

                    // AdMob Banner — фиксированный блок над картой
                    if (!isFullscreen) {
                        AdMobComposableBanner(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        )
                    }

                    mapArea(Modifier.weight(1f).fillMaxWidth())
                }
            }

            if (showLayersSheet) {
                ThreatLayersSheet(
                    options = THREAT_CHANNEL_OPTIONS,
                    activeChannels = activeThreatChannels,
                    onToggle = toggleThreatChannel,
                    onRefresh = { refreshTrigger++ },
                    onDismiss = { showLayersSheet = false },
                )
            }

            // FAQ Dialog
            if (showFaqDialog) {
                FaqBottomSheet(onDismiss = { showFaqDialog = false })
            }

            // Диалог «Подякувати розробнику» (тот же контент, что в пункті FAQ)
            if (showDonateDialog) {
                DonateDialog(onDismiss = { showDonateDialog = false })
            }
        }

        // Оверлей настроек — в корневом Box ПОСЛЕ Scaffold, а не в его content:
        // Scaffold рисует bottomBar поверх своего контента, и панель
        // перекрывала экран настроек.
        if (showSettingsScreen) {
            SettingsScreen(
                onBack = { showSettingsScreen = false },
                themeMode = themeMode,
                onThemeModeChange = { mode ->
                    themeMode = mode
                    repository.saveThemeMode(mode)
                },
            )
        }
    }
}
}
}

/**
 * Основные действия главного экрана — общие для нижней панели (портрет)
 * и столбца справа (альбомная ориентация). Долгое нажатие показывает подпись.
 */
@Composable
private fun MainActionButtons(
    activeChannelCount: Int,
    isFullscreen: Boolean,
    onLayers: () -> Unit,
    onHelp: () -> Unit,
    onDonate: () -> Unit,
    onSettings: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    val layersLabel = stringResource(R.string.layers_button)
    TooltipIconButton(label = layersLabel, onClick = onLayers) {
        Icon(
            // Все каналы выключены — перечёркнутые слои, чтобы было видно,
            // почему на карте нет позначок угроз
            imageVector = if (activeChannelCount == 0) Icons.Outlined.LayersClear else Icons.Outlined.Layers,
            contentDescription = layersLabel,
        )
    }
    val helpLabel = stringResource(R.string.help_faq)
    TooltipIconButton(label = helpLabel, onClick = onHelp) {
        Icon(imageVector = Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = helpLabel)
    }
    val donateLabel = "Подякувати розробнику"
    TooltipIconButton(label = donateLabel, onClick = onDonate) {
        Icon(
            imageVector = Icons.Outlined.FavoriteBorder,
            contentDescription = donateLabel,
            tint = Color(0xFFE91E63),
        )
    }
    val settingsLabel = stringResource(R.string.settings_title)
    TooltipIconButton(label = settingsLabel, onClick = onSettings) {
        Icon(imageVector = Icons.Outlined.Settings, contentDescription = settingsLabel)
    }
    val fullscreenLabel = stringResource(if (isFullscreen) R.string.fullscreen_exit else R.string.fullscreen_enter)
    TooltipIconButton(label = fullscreenLabel, onClick = onToggleFullscreen) {
        Icon(
            imageVector = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
            contentDescription = fullscreenLabel,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TooltipIconButton(
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onClick, content = content)
    }
}
