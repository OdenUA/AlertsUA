package com.alertsua.app.ui.settings

import android.Manifest
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import com.alertsua.app.data.AlertsRepository
import com.alertsua.app.data.SubscriptionPin
import com.alertsua.app.data.THEME_MODE_DARK
import com.alertsua.app.data.THEME_MODE_LIGHT
import com.alertsua.app.data.THEME_MODE_SYSTEM
import com.alertsua.app.map.SubscriptionStore
import com.alertsua.app.map.SubscriptionScope
import com.alertsua.app.map.scope
import kotlinx.coroutines.launch
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.alertsua.app.R
import com.alertsua.app.admob.ConsentManager
import com.alertsua.app.notifications.DndSync
import com.alertsua.app.notifications.NotificationSettingsManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val settingsManager = remember { NotificationSettingsManager(context) }

    // Системная кнопка «назад» возвращает на главный экран, а не закрывает приложение
    BackHandler(onBack = onBack)

    var currentSoundKey by rememberSaveable {
        mutableStateOf(settingsManager.getSelectedSoundKey())
    }
    var customSoundName by rememberSaveable {
        mutableStateOf(settingsManager.getCustomSoundDisplayName())
    }
    var vibrationEnabled by rememberSaveable {
        mutableStateOf(settingsManager.isVibrationEnabled())
    }
    var dndEnabled by rememberSaveable { mutableStateOf(settingsManager.isDndEnabled()) }
    var dndStart by rememberSaveable { mutableStateOf(settingsManager.getDndStartMinute()) }
    var dndEnd by rememberSaveable { mutableStateOf(settingsManager.getDndEndMinute()) }
    var showSoundDialog by remember { mutableStateOf(false) }
    val repository = remember(context) { AlertsRepository(context) }
    val coroutineScope = rememberCoroutineScope()
    var pendingUnsubscribe by remember { mutableStateOf<SubscriptionPin?>(null) }
    var unsubscribing by remember { mutableStateOf(false) }

    var notificationsGranted by remember { mutableStateOf(context.hasNotificationsPermission()) }
    var locationGranted by remember {
        mutableStateOf(context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION))
    }

    // Обновляем статусы при возврате на экран (в т.ч. из системных настроек)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsGranted = context.hasNotificationsPermission()
        locationGranted = context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    val notificationsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted
        if (!granted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(
                activity, Manifest.permission.POST_NOTIFICATIONS
            )
        ) {
            // Отклонено навсегда — ведём в системные настройки приложения
            context.openAppSettings()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        locationGranted = granted
        if (!granted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(
                activity, Manifest.permission.ACCESS_FINE_LOCATION
            )
        ) {
            context.openAppSettings()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(text = stringResource(R.string.settings_title))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back),
                        )
                    }
                },
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            // Единый ритм: заголовок секции → карточки с шагом 8dp → 24dp до
            // следующей секции (раньше Spacer + spacedBy давали разные зазоры)
            SettingsSection(title = stringResource(R.string.settings_subscriptions_section)) {
                SubscriptionsList(
                    onUnsubscribeRequest = { pendingUnsubscribe = it },
                )
            }

            SettingsSection(title = "Сповіщення") {
                NotificationSoundItem(
                    currentSoundKey = currentSoundKey,
                    customSoundName = customSoundName,
                    onSoundSelected = {
                        showSoundDialog = true
                    },
                )
                VibrationSettingItem(
                    vibrationEnabled = vibrationEnabled,
                    onVibrationChanged = { enabled ->
                        vibrationEnabled = enabled
                        settingsManager.setVibrationEnabled(enabled)
                    },
                )
                // «Не турбувати»: сохраняем локально и сразу отправляем на сервер
                // (DndSync) — сервер в окне пуши не отправляет.
                DndSettingItem(
                    enabled = dndEnabled,
                    startMinute = dndStart,
                    endMinute = dndEnd,
                    onEnabledChange = { value ->
                        dndEnabled = value
                        settingsManager.setDndEnabled(value)
                        DndSync.request(context)
                    },
                    onStartChange = { value ->
                        dndStart = value
                        settingsManager.setDndStartMinute(value)
                        DndSync.request(context)
                    },
                    onEndChange = { value ->
                        dndEnd = value
                        settingsManager.setDndEndMinute(value)
                        DndSync.request(context)
                    },
                )
            }

            SettingsSection(title = stringResource(R.string.settings_appearance_section)) {
                ThemeModeItem(themeMode = themeMode, onThemeModeChange = onThemeModeChange)
            }

            SettingsSection(title = stringResource(R.string.permissions_section_title)) {
                PermissionSettingItem(
                    title = stringResource(R.string.permission_notifications_title),
                    granted = notificationsGranted,
                    onRequestClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationsPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
                PermissionSettingItem(
                    title = stringResource(R.string.permission_location_title),
                    granted = locationGranted,
                    onRequestClick = {
                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    },
                )
            }

            // Только там, где UMP требует дать возможность изменить выбор (ЕЭЗ и др.)
            if (activity != null && ConsentManager.privacyOptionsRequired) {
                SettingsSection(title = stringResource(R.string.settings_privacy_section)) {
                    val errorText = stringResource(R.string.settings_ad_privacy_error)
                    AdPrivacyItem(
                        onClick = {
                            ConsentManager.showPrivacyOptions(activity) {
                                Toast.makeText(context, errorText, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }

            SettingsSection(title = "Подякувати розробнику") {
                DonateCard(onOpen = { openDonateUrl(context) })
            }
        }
    }

    pendingUnsubscribe?.let { pin ->
        val place = pin.leafTitleUk ?: stringResource(R.string.settings_subscription_unknown_place)
        val errorText = stringResource(R.string.settings_unsubscribe_error)
        AlertDialog(
            onDismissRequest = { if (!unsubscribing) pendingUnsubscribe = null },
            text = { Text(stringResource(R.string.settings_unsubscribe_confirm, place)) },
            confirmButton = {
                TextButton(
                    enabled = !unsubscribing,
                    onClick = {
                        unsubscribing = true
                        coroutineScope.launch {
                            try {
                                SubscriptionStore.unsubscribe(repository, repository.loadApiBaseUrl(), pin.subscriptionId)
                            } catch (_: Exception) {
                                Toast.makeText(context, errorText, Toast.LENGTH_SHORT).show()
                            } finally {
                                unsubscribing = false
                                pendingUnsubscribe = null
                            }
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.settings_unsubscribe),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(enabled = !unsubscribing, onClick = { pendingUnsubscribe = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showSoundDialog) {
        SoundSelectionDialog(
            currentSoundKey = currentSoundKey,
            onDismiss = {
                showSoundDialog = false
            },
            onSoundSelected = { soundKey ->
                currentSoundKey = soundKey
                customSoundName = settingsManager.getCustomSoundDisplayName()
            },
        )
    }
}

private fun Context.hasPermission(permission: String): Boolean {
    return ContextCompat.checkSelfPermission(
        this,
        permission,
    ) == PackageManager.PERMISSION_GRANTED
}

private fun Context.hasNotificationsPermission(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return true
    }
    return hasPermission(Manifest.permission.POST_NOTIFICATIONS)
}

private fun Context.openAppSettings() {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    startActivity(intent)
}

private fun openDonateUrl(context: Context) {
    val intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://send.monobank.ua/jar/L8aAoUYy2")
    )
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        android.widget.Toast.makeText(
            context,
            "Не вдалося відкрити посилання",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.padding(top = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
        )
        content()
    }
}

@Composable
private fun SubscriptionsList(onUnsubscribeRequest: (SubscriptionPin) -> Unit) {
    val pins = SubscriptionStore.pins
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (pins.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_subscriptions_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            return@Card
        }
        pins.forEachIndexed { index, pin ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                ) {
                    Text(
                        text = pin.leafTitleUk ?: stringResource(R.string.settings_subscription_unknown_place),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(
                            when (pin.scope) {
                                SubscriptionScope.HROMADA -> R.string.subscribed_scope_hromada
                                SubscriptionScope.RAION -> R.string.subscribed_scope_raion
                                SubscriptionScope.OBLAST -> R.string.subscribed_scope_oblast
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onUnsubscribeRequest(pin) }) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.settings_unsubscribe),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeModeItem(themeMode: String, onThemeModeChange: (String) -> Unit) {
    val options = listOf(
        THEME_MODE_SYSTEM to R.string.settings_theme_system,
        THEME_MODE_LIGHT to R.string.settings_theme_light,
        THEME_MODE_DARK to R.string.settings_theme_dark,
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text = stringResource(R.string.settings_theme), style = MaterialTheme.typography.bodyLarge)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, (mode, labelRes) ->
                    SegmentedButton(
                        selected = themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    ) {
                        Text(stringResource(labelRes))
                    }
                }
            }
        }
    }
}

@Composable
private fun AdPrivacyItem(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.settings_ad_privacy_title),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.settings_ad_privacy_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DonateCard(onOpen: () -> Unit) {
    var showQr by rememberSaveable { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = Color(0xFFE91E63),
                )
                Text(
                    text = stringResource(R.string.settings_donate_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.settings_donate_open))
            }
            TextButton(onClick = { showQr = !showQr }) {
                Text(stringResource(if (showQr) R.string.settings_donate_qr_hide else R.string.settings_donate_qr))
            }
            if (showQr) {
                Image(
                    painter = painterResource(R.drawable.qr_mono_jar),
                    contentDescription = "QR-код для поповнення банки monobank",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpen),
                )
            }
        }
    }
}
