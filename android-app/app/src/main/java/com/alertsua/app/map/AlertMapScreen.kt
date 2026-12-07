package com.alertsua.app.map

import android.Manifest
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.EaseInOut
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.alertsua.app.R
import com.alertsua.app.data.AlertsRepository
import com.alertsua.app.data.OblastAlertHistory
import com.alertsua.app.data.OblastAlertHistoryItem
import com.alertsua.app.data.ResolvedPoint
import com.alertsua.app.data.ResolvedRegion
import com.alertsua.app.data.SubscriptionPin
import com.alertsua.app.location.getCurrentLocation
import com.alertsua.app.location.locationUpdates
import com.alertsua.app.ui.faq.FaqBottomSheet
import coil.compose.AsyncImage
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ─── Subscription level ──────────────────────────────────────────────────────

private enum class SubscriptionLevel(val labelRes: Int, val apiLabel: String) {
    HROMADA(R.string.subscribe_level_hromada, "Громада"),
    RAION(R.string.subscribe_level_raion, "Район"),
    OBLAST(R.string.subscribe_level_oblast, "Область"),
}

private enum class SheetActionMode {
    SUBSCRIBE,
    UNSUBSCRIBE,
}

// Сдвиг GPS, при котором баннер перепроверяет громаду (ON_RESUME)
private const val HROMADA_RESOLVE_MOVE_METERS = 1500f

private data class RegionHierarchyDisplay(
    val hromadaTitleUk: String,
    val hromadaStatus: String,
    val raionTitleUk: String?,
    val raionStatus: String?,
    val oblastTitleUk: String?,
    val oblastStatus: String?,
)

// ─── Screen ──────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertMapScreen(
    modifier: Modifier = Modifier,
    darkMode: Boolean = false,
    refreshTrigger: Int = 0,
    activeThreatChannels: Set<String> = setOf(ThreatLayersManager.CHANNEL_DEFAULT),
    locationPermissionGranted: Boolean = false,
    requestLocationPermission: (() -> Unit)? = null,
    mapTopInsetDp: Int = 0,
) {
    val context = LocalContext.current
    val repository = remember(context) { AlertsRepository(context) }
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val activeApiBaseUrl = remember { repository.loadApiBaseUrl() }

    // ── Subscribe sheet state ────────────────────────────────────────────────
    var selectedLat by remember { mutableStateOf(0.0) }
    var selectedLon by remember { mutableStateOf(0.0) }
    var resolvedPoint by remember { mutableStateOf<ResolvedPoint?>(null) }
    var isResolvingPoint by remember { mutableStateOf(false) }
    var resolveError by remember { mutableStateOf<String?>(null) }
    var showBottomSheet by rememberSaveable { mutableStateOf(false) }
    var selectedLevel by rememberSaveable { mutableStateOf(SubscriptionLevel.HROMADA) }
    var actionMode by remember { mutableStateOf(SheetActionMode.SUBSCRIBE) }
    var activeSubscriptionId by remember { mutableStateOf<String?>(null) }
    var isActionInProgress by remember { mutableStateOf(false) }
    var retrySubscribeAfterPermissionGrant by remember { mutableStateOf(false) }

    // ── Threat popup state ──────────────────────────────────────────────────
    var selectedThreat by remember { mutableStateOf<List<ThreatInfo>?>(null) }

    // ── Critical threat indicator state (ballistic / tactical aviation) ────
    var criticalThreats by remember { mutableStateOf<List<ThreatInfo>>(emptyList()) }

    // ── Legend sheet ────────────────────────────────────────────────────────
    var showLegend by rememberSaveable { mutableStateOf(false) }

    // ── Subscription pin list (persisted) ────────────────────────────────────
    // Общий с настройками список (SubscriptionStore): отписка в «Мої підписки»
    // сразу убирает маркер с карты.
    val subscriptionPins = remember {
        SubscriptionStore.ensureLoaded(repository)
        android.util.Log.d("AlertMapScreen", "Loaded ${SubscriptionStore.pins.size} subscription pins from repository")
        SubscriptionStore.pins
    }

    // ── Map controller ───────────────────────────────────────────────────────
    val mapController = remember { MapController() }

    suspend fun runSubscribeAction() {
        isActionInProgress = true
        try {
            repository.ensureInstallationRegistered(activeApiBaseUrl)
            val subscriptionId = repository.subscribeToPoint(
                rawApiBaseUrl = activeApiBaseUrl,
                latitude = selectedLat,
                longitude = selectedLon,
                levelLabel = selectedLevel.apiLabel,
            )
            val region = resolvedPoint?.resolvedRegion
            val pin = SubscriptionPin(
                subscriptionId = subscriptionId,
                lat = selectedLat,
                lon = selectedLon,
                levelLabel = selectedLevel.apiLabel,
                leafUid = region?.leafUid,
                raionUid = region?.raionUid,
                oblastUid = region?.oblastUid,
                leafTitleUk = region?.hromadaTitleUk,
            )
            SubscriptionStore.add(repository, pin)
            mapController.addSubscriptionMarker(pin.lat, pin.lon, pin.subscriptionId)
            snackbarHostState.showSnackbar(context.getString(R.string.subscribe_success))
            showBottomSheet = false
        } catch (e: Exception) {
            val msg = if (e.message == "NO_INSTALLATION_TOKEN") {
                context.getString(R.string.subscribe_no_token)
            } else {
                context.getString(R.string.subscribe_error)
            }
            snackbarHostState.showSnackbar(msg)
        } finally {
            isActionInProgress = false
        }
    }

    suspend fun runUnsubscribeAction() {
        isActionInProgress = true
        try {
            val subscriptionId = activeSubscriptionId
                ?: throw IllegalStateException("NO_ACTIVE_SUBSCRIPTION")
            SubscriptionStore.unsubscribe(repository, activeApiBaseUrl, subscriptionId)
            mapController.removeSubscriptionMarker(subscriptionId)
            snackbarHostState.showSnackbar(context.getString(R.string.unsubscribe_success))
            showBottomSheet = false
        } catch (e: Exception) {
            snackbarHostState.showSnackbar(context.getString(R.string.unsubscribe_error))
        } finally {
            isActionInProgress = false
        }
    }

    val requestNotificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        val shouldRetrySubscribe = retrySubscribeAfterPermissionGrant
        retrySubscribeAfterPermissionGrant = false
        if (isGranted && shouldRetrySubscribe) {
            coroutineScope.launch {
                runSubscribeAction()
            }
        } else if (!isGranted) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.subscribe_permission_required))
            }
        }
    }

    // ── Location-based subscription prompt ─────────────────────────────────
    var showLocationPrompt by remember { mutableStateOf(false) }
    var resolvedHromada by remember { mutableStateOf<String?>(null) }
    var resolvedLocationPoint by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var isResolvingLocation by remember { mutableStateOf(false) }
    var subscriptionsLoaded by remember { mutableStateOf(false) }
    var locateAfterPermissionGrant by remember { mutableStateOf(false) }
    // Защита от параллельных вызовов resolveLocationAndPrompt: при старте его
    // могут одновременно запустить оба LaunchedEffect (по subscriptionsLoaded
    // и по locationPermissionGranted), что дублирует запросы к API.
    var locationResolveInFlight by remember { mutableStateOf(false) }
    // Время последнего успешного резолва громады (для баннера)
    var lastHromadaResolveAtMs by remember { mutableStateOf(0L) }

    fun locateUserOnMap() {
        coroutineScope.launch {
            val location = getCurrentLocation(context)
            if (location != null) {
                mapController.setUserLocation(location.latitude, location.longitude, center = true)
            } else {
                snackbarHostState.showSnackbar(context.getString(R.string.location_loading_failed))
            }
        }
    }

    // Пассивное обновление маркера текущего местоположения (без центрирования,
    // без снекбара при ошибке) — маркер должен быть на карте всегда.
    fun refreshUserLocationMarker() {
        val hasLocationPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasLocationPermission) return
        coroutineScope.launch {
            val location = getCurrentLocation(context)
            if (location != null) {
                mapController.setUserLocation(location.latitude, location.longitude)
            }
        }
    }

    // Check if user chose "don't ask again"
    val dontAskForLocation = rememberSaveable {
        val prefs = context.getSharedPreferences("location_prefs", Context.MODE_PRIVATE)
        val value = prefs.getBoolean("dont_ask_location", false)
        android.util.Log.d("AlertMapScreen", "dont_ask_location from prefs: $value")
        value
    }

    // Обновляет статус-пилюлю баннера из AlertLayersManager (null = нет тривоги).
    // Вызывается при смене leafUid и после каждого применения статусов бандлом.
    // Лямбда вместо локальной функции: updateBannerAlertStatus и
    // resolveCurrentHromada вызывают друг друга, а локальные функции
    // не умеют в forward reference. Присваивается ниже, при композиции.
    var updateBannerAlertStatus: (() -> Unit)? = null
    // Предыдущий активный статус баннера: при смене тревоги activeFrom из
    // прошлого резолва протухает (новая тревога унаследовала бы старт старой).
    var bannerWasActive by remember { mutableStateOf<Boolean?>(null) }

    // Резолв текущей громады по GPS: обновляет CurrentAlertBannerState и локальный
    // кеш экрана. Сетевой запрос делается только если громада ещё не определена
    // либо вызов с force=true (GPS сдвинулся — перепроверка). knownLocation —
    // уже полученная геолокация (из потока обновлений), чтобы не дёргать fused повторно.
    suspend fun resolveCurrentHromada(
        force: Boolean = false,
        knownLocation: android.location.Location? = null,
    ): ResolvedPoint? {
        if (locationResolveInFlight) return null
        if (!force && resolvedHromada != null) return null
        locationResolveInFlight = true
        android.util.Log.d("AlertMapScreen", "Getting current location...")
        isResolvingLocation = true
        try {
            val location = knownLocation ?: getCurrentLocation(context) ?: return null
            android.util.Log.d("AlertMapScreen", "Location acquired: ${location.latitude}, ${location.longitude}")
            val resolvedLocation = repository.resolvePoint(
                rawApiBaseUrl = activeApiBaseUrl,
                latitude = location.latitude,
                longitude = location.longitude
            )
            val region = resolvedLocation.resolvedRegion
            lastHromadaResolveAtMs = System.currentTimeMillis()
            resolvedLocationPoint = location.latitude to location.longitude
            android.util.Log.d("AlertMapScreen", "Resolved region: hromada=${region.hromadaTitleUk}")
            if (region.hromadaTitleUk.isNotEmpty()) {
                resolvedHromada = region.hromadaTitleUk
                CurrentAlertBannerState.hromadaTitle = region.hromadaTitleUk
                CurrentAlertBannerState.leafUid = region.leafUid
                CurrentAlertBannerState.activeFrom = region.leafActiveFrom
                updateBannerAlertStatus?.invoke()
            }
            return resolvedLocation
        } catch (e: Exception) {
            // Нет сети / таймаут / ошибка сервера: баннер сохраняет прежнее
            // состояние, повторный резолв будет на следующем флипе статуса
            // или сдвиге GPS. Без catch IOException уходил в coroutineScope.launch
            // (флип статуса, GPS-поток) и крашил приложение.
            android.util.Log.e("AlertMapScreen", "Failed to resolve current hromada", e)
            return null
        } finally {
            isResolvingLocation = false
            locationResolveInFlight = false
        }
    }

    // При смене тревоги activeFrom из прошлого резолва протухает (новая
    // унаследовала бы старт старой): A→N — сбрасываем время, N→A —
    // перерезолвливаем точку за started_at именно новой тревоги (leafActiveFrom).
    updateBannerAlertStatus = bannerStatus@{
        val uid = CurrentAlertBannerState.leafUid ?: return@bannerStatus
        val status = mapController.alertLayersManager?.statusForUid(uid.toString())
        CurrentAlertBannerState.alertStatus = status
        val isActive = status?.status == "A"
        val wasActive = bannerWasActive
        bannerWasActive = isActive
        if (wasActive != null && wasActive != isActive &&
            CurrentAlertBannerState.hromadaTitle != null
        ) {
            if (!isActive) {
                CurrentAlertBannerState.activeFrom = null
            }
            coroutineScope.launch { resolveCurrentHromada(force = true) }
        }
    }

    // ON_RESUME: перепроверяем громаду, только если GPS заметно уехал
    // (громада границами велика; без сдвига повторный резолв не нужен).
    fun refreshHromadaIfMoved() {
        if (!CurrentAlertBannerState.locationPermissionGranted) return
        coroutineScope.launch {
            if (locationResolveInFlight) return@launch
            val location = getCurrentLocation(context) ?: return@launch
            val cached = resolvedLocationPoint
            val moved = if (cached == null) {
                true
            } else {
                val dist = FloatArray(1)
                android.location.Location.distanceBetween(
                    cached.first, cached.second,
                    location.latitude, location.longitude, dist,
                )
                dist[0] > HROMADA_RESOLVE_MOVE_METERS
            }
            if (moved) resolveCurrentHromada(force = true, knownLocation = location)
        }
    }

    suspend fun resolveLocationAndPrompt() {
        // Пропускаем повторный вызов, пока идёт текущий, или если промпт уже показан
        if (locationResolveInFlight || resolvedHromada != null) return
        android.util.Log.d("AlertMapScreen", "resolveLocationAndPrompt called")
        try {
            val resolvedLocation = resolveCurrentHromada()
            if (resolvedLocation == null) {
                android.util.Log.d("AlertMapScreen", "Location is null")
                snackbarHostState.showSnackbar(context.getString(R.string.location_loading_failed))
                return
            }
            val region = resolvedLocation.resolvedRegion
            if (region.hromadaTitleUk.isNotEmpty()) {
                showLocationPrompt = true
                android.util.Log.d("AlertMapScreen", "Showing location prompt for: ${region.hromadaTitleUk}")
            }
        } catch (e: Exception) {
            android.util.Log.e("AlertMapScreen", "Error resolving location", e)
            snackbarHostState.showSnackbar(context.getString(R.string.location_loading_failed))
        }
    }

    fun subscribeToCurrentHromada() {
        showLocationPrompt = false
        if (resolvedHromada == null) return

        coroutineScope.launch {
            try {
                // Используем координаты, полученные при resolve; геолокацию
                // запрашиваем повторно, только если их нет
                val cachedPoint = resolvedLocationPoint
                val freshLocation = if (cachedPoint == null) getCurrentLocation(context) else null
                val lat = cachedPoint?.first ?: freshLocation?.latitude
                val lon = cachedPoint?.second ?: freshLocation?.longitude
                if (lat == null || lon == null) {
                    snackbarHostState.showSnackbar(context.getString(R.string.location_error))
                    return@launch
                }

                repository.ensureInstallationRegistered(activeApiBaseUrl)
                val subscriptionId = repository.subscribeToPoint(
                    rawApiBaseUrl = activeApiBaseUrl,
                    latitude = lat,
                    longitude = lon,
                    levelLabel = "hromada",
                )
                val pin = SubscriptionPin(
                    subscriptionId = subscriptionId,
                    lat = lat,
                    lon = lon,
                    levelLabel = "hromada",
                    leafUid = CurrentAlertBannerState.leafUid,
                    leafTitleUk = resolvedHromada,
                )
                SubscriptionStore.add(repository, pin)
                mapController.addSubscriptionMarker(pin.lat, pin.lon, pin.subscriptionId)
                snackbarHostState.showSnackbar(context.getString(R.string.subscribe_success))
            } catch (e: Exception) {
                val msg = if (e.message == "NO_INSTALLATION_TOKEN") {
                    context.getString(R.string.subscribe_no_token)
                } else {
                    context.getString(R.string.subscribe_error)
                }
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    fun dismissLocationPrompt(shouldSubscribe: Boolean, dontAsk: Boolean) {
        showLocationPrompt = false
        if (dontAsk) {
            context.getSharedPreferences("location_prefs", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("dont_ask_location", true)
                .apply()
        }
        if (shouldSubscribe) {
            subscribeToCurrentHromada()
        }
    }

    // Show location prompt on startup if conditions are met
    // IMPORTANT: This runs AFTER subscriptions are loaded (see subscriptionsLoaded flag)
    LaunchedEffect(subscriptionsLoaded) {
        if (!subscriptionsLoaded) return@LaunchedEffect

        coroutineScope.launch {
            android.util.Log.d("AlertMapScreen", "Location prompt check: pins=${subscriptionPins.size}, dontAsk=$dontAskForLocation")
            // Only prompt if: no subscriptions, not in "don't ask" mode, and location permission granted
            if (subscriptionPins.isEmpty() && !dontAskForLocation) {
                android.util.Log.d("AlertMapScreen", "Conditions met, checking permission...")
                // Check if we already have location permission
                val hasLocationPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

                android.util.Log.d("AlertMapScreen", "Has location permission: $hasLocationPermission (from param: $locationPermissionGranted)")
                if (hasLocationPermission) {
                    resolveLocationAndPrompt()
                }
                // Если разрешения нет — запрос покажет стартап-эффект выше;
                // после выдачи сработает LaunchedEffect(locationPermissionGranted, ...)
            } else {
                android.util.Log.d("AlertMapScreen", "Conditions not met: pins empty=${subscriptionPins.isEmpty()}, dontAsk=$dontAskForLocation")
            }
        }
    }

    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger > 0) {
            android.widget.Toast.makeText(context, "Оновлення...", android.widget.Toast.LENGTH_SHORT).show()
            mapController.refreshAlerts()
        }
    }

    LaunchedEffect(activeThreatChannels) {
        mapController.setThreatChannels(activeThreatChannels)
    }

    // Watch for location permission grant from MainActivity
    LaunchedEffect(locationPermissionGranted, subscriptionsLoaded) {
        android.util.Log.d("AlertMapScreen", "Location permission changed: $locationPermissionGranted")
        if (locationPermissionGranted && subscriptionsLoaded && subscriptionPins.isEmpty() && !dontAskForLocation && resolvedHromada == null) {
            android.util.Log.d("AlertMapScreen", "Permission granted and subscriptions loaded, resolving location...")
            resolveLocationAndPrompt()
        }
    }

    // Баннер громады: резолвим при любой выдаче разрешения (независимо от
    // подписок/промпта). Идёт после промпт-эффекта: in-flight guard и кеш
    // в resolveCurrentHromada предотвращают дублирующий сетевой запрос.
    val bannerLifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(locationPermissionGranted) {
        CurrentAlertBannerState.locationPermissionGranted = locationPermissionGranted
        if (locationPermissionGranted) {
            resolveCurrentHromada()
            updateBannerAlertStatus?.invoke()
            // Живой трекинг: маркер на карте и перепроверка громады баннера
            // при заметном сдвиге GPS (эмиссия от locationUpdates каждые 250 м/30 с).
            // repeatOnLifecycle: LaunchedEffect живёт, пока существует композиция, —
            // без него в свёрнутом приложении callbackFlow держал
            // requestLocationUpdates зарегистрированным и будил устройство
            // каждые 30 с до смерти процесса.
            bannerLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                locationUpdates(context).collect { location ->
                    mapController.setUserLocation(location.latitude, location.longitude)
                    val cached = resolvedLocationPoint
                    val moved = if (cached == null) {
                        true
                    } else {
                        val dist = FloatArray(1)
                        android.location.Location.distanceBetween(
                            cached.first, cached.second,
                            location.latitude, location.longitude, dist,
                        )
                        dist[0] > HROMADA_RESOLVE_MOVE_METERS
                    }
                    if (moved) {
                        resolveCurrentHromada(force = true, knownLocation = location)
                    }
                }
            }
        }
    }

    // Запрос разрешения на геолокацию при старте: нужен и баннеру, и промпту
    // подписки. Не спрашиваем, если пользователь отключил запросы в диалоге
    // громады (dont_ask_location) или разрешение уже выдано.
    var startupPermissionRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(locationPermissionGranted) {
        if (!locationPermissionGranted && !dontAskForLocation && !startupPermissionRequested) {
            startupPermissionRequested = true
            // Небольшая задержка, чтобы Activity гарантированно была готова
            kotlinx.coroutines.delay(500)
            android.util.Log.d("AlertMapScreen", "Startup: requesting location permission...")
            requestLocationPermission?.invoke()
        }
    }

    // Центрирование по кнопке локации после выдачи разрешения
    LaunchedEffect(locationPermissionGranted) {
        if (locationPermissionGranted && locateAfterPermissionGrant) {
            locateAfterPermissionGrant = false
            locateUserOnMap()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mapController.refreshAlerts()
                refreshUserLocationMarker()
                refreshHromadaIfMoved()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Track when the native map is ready so we can place markers reactively
    var mapPageReady by remember { mutableStateOf(false) }
    DisposableEffect(mapController) {
        mapController.onMapPageReady = { mapPageReady = true }
        // Статусы применились (poll / FCM / ручной refresh) — обновляем пилюлю
        val layersManager = mapController.alertLayersManager
        layersManager?.onStatusesApplied = { updateBannerAlertStatus?.invoke() }
        onDispose {
            mapController.onMapPageReady = null
            layersManager?.onStatusesApplied = null
        }
    }

    // ── Sync subscriptions from server on startup (with one retry on failure) ─
    LaunchedEffect(activeApiBaseUrl) {
        android.util.Log.d("AlertMapScreen", "Loading subscriptions from server...")
        // Ensure installation is registered before fetching subscriptions
        try {
            repository.ensureInstallationRegistered(activeApiBaseUrl)
            android.util.Log.d("AlertMapScreen", "Installation registration checked")
        } catch (e: Exception) {
            android.util.Log.w("AlertMapScreen", "Installation registration failed", e)
        }

        var remotePins = runCatching { repository.fetchSubscriptions(activeApiBaseUrl) }.getOrNull()
        if (remotePins == null) {
            // Retry once after a short delay to handle transient network issues
            delay(8_000L)
            remotePins = runCatching { repository.fetchSubscriptions(activeApiBaseUrl) }.getOrNull()
        }
        if (!remotePins.isNullOrEmpty()) {
            SubscriptionStore.replaceAll(repository, remotePins)
            android.util.Log.d("AlertMapScreen", "Loaded ${remotePins.size} subscriptions from server")
        } else {
            android.util.Log.d("AlertMapScreen", "No subscriptions found on server")
        }
        subscriptionsLoaded = true
    }

    // Place / replace all markers whenever the pin list or map readiness changes.
    // Маркеры восстанавливаются одним JS-вызовом вместо IPC-вызова на каждый пин.
    // Ключ — набор id: так маркеры обновляются и при отписке из настроек
    // (в т.ч. когда список становится пустым).
    val subscriptionIds = subscriptionPins.map { it.subscriptionId }
    LaunchedEffect(subscriptionIds, mapPageReady) {
        if (mapPageReady) {
            mapController.restoreSubscriptionMarkers(subscriptionPins.toList())
        }
    }

    // Маркер текущего местоположения показываем сразу, как только карта готова
    LaunchedEffect(mapPageReady, locationPermissionGranted) {
        if (mapPageReady && locationPermissionGranted) {
            refreshUserLocationMarker()
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Обработчики карты назначаются один раз, а не при каждой рекомпозиции
    DisposableEffect(mapController) {
        mapController.onPointSelected = { latitude, longitude ->
            selectedLat = latitude
            selectedLon = longitude
            retrySubscribeAfterPermissionGrant = false
            actionMode = SheetActionMode.SUBSCRIBE
            activeSubscriptionId = null
            resolvedPoint = null
            resolveError = null
            showBottomSheet = true
            coroutineScope.launch {
                isResolvingPoint = true
                try {
                    android.util.Log.d("AlertMap", "Resolving point: lat=$latitude, lon=$longitude")
                    resolvedPoint = repository.resolvePoint(activeApiBaseUrl, latitude, longitude)
                    val region = resolvedPoint?.resolvedRegion
                    android.util.Log.d("AlertMap", "Resolved: hromada=${region?.hromadaTitleUk}, oblastUid=${region?.oblastUid}")
                    // Регион уже покрыт подпиской — показываем её и «Відписатися»,
                    // а не повторное предложение подписаться
                    val existing = region?.let { r ->
                        subscriptionPins.firstOrNull { it.covers(r.leafUid, r.raionUid, r.oblastUid) }
                    }
                    if (existing != null) {
                        actionMode = SheetActionMode.UNSUBSCRIBE
                        activeSubscriptionId = existing.subscriptionId
                        selectedLevel = levelFromApiLabel(existing.levelLabel) ?: SubscriptionLevel.HROMADA
                    }
                    android.util.Log.d("AlertMap", "History: active=${region?.oblastHistory?.active?.size}, today=${region?.oblastHistory?.today?.size}")
                } catch (error: Exception) {
                    android.util.Log.e("AlertMap", "Error: ${error.message}", error)
                    resolveError = error.message ?: context.getString(R.string.resolve_point_error_fallback)
                } finally {
                    isResolvingPoint = false
                }
            }
        }

        mapController.onSubscriptionMarkerTapped = { markerId ->
            val tappedPin = subscriptionPins.find { it.subscriptionId == markerId }
            if (tappedPin == null) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.unsubscribe_error))
                }
            } else {
                selectedLat = tappedPin.lat
                selectedLon = tappedPin.lon
                retrySubscribeAfterPermissionGrant = false
                actionMode = SheetActionMode.UNSUBSCRIBE
                activeSubscriptionId = tappedPin.subscriptionId
                selectedLevel = levelFromApiLabel(tappedPin.levelLabel) ?: selectedLevel
                resolvedPoint = null
                resolveError = null
                showBottomSheet = true

                coroutineScope.launch {
                    isResolvingPoint = true
                    try {
                        resolvedPoint = repository.resolvePoint(activeApiBaseUrl, tappedPin.lat, tappedPin.lon)
                    } catch (error: Exception) {
                        resolveError = error.message ?: context.getString(R.string.resolve_point_error_fallback)
                    } finally {
                        isResolvingPoint = false
                    }
                }
            }
        }

        mapController.onLocateButtonTapped = {
            val hasLocationPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasLocationPermission) {
                locateUserOnMap()
            } else {
                locateAfterPermissionGrant = true
                requestLocationPermission?.invoke()
            }
        }

        // Тосты из автообновления статусов — уже на главном потоке
        mapController.onToast = { message ->
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
        }

        // Тап по иконке угрозы → Compose-попап (вместо Leaflet popup)
        mapController.onThreatTapped = { threats ->
            selectedThreat = threats
        }

        // Критические угрозы (баллистика / тактическая авіація)
        mapController.onCriticalThreatsChanged = { threats ->
            criticalThreats = threats
        }

        onDispose {
            mapController.onPointSelected = { _, _ -> }
            mapController.onSubscriptionMarkerTapped = { _ -> }
            mapController.onLocateButtonTapped = {}
            mapController.onToast = {}
            mapController.onThreatTapped = {}
            mapController.onCriticalThreatsChanged = {}
        }
    }

    // Нажатие на баннер статуса: центрируем карту на своей громаде и открываем
    // её карточку (как тап по карте в этой точке)
    LaunchedEffect(CurrentAlertBannerState.openHromadaRequests) {
        if (CurrentAlertBannerState.openHromadaRequests == 0) return@LaunchedEffect
        val point = resolvedLocationPoint ?: return@LaunchedEffect
        mapController.setUserLocation(point.first, point.second, center = true)
        mapController.onPointSelected(point.first, point.second)
    }

    // ── Location subscription dialog ────────────────────────────────────────────
    if (showLocationPrompt && resolvedHromada != null) {
        val hromada = resolvedHromada!!
        LocationSubscriptionDialog(
            hromadaName = hromada,
            onSubscribe = { dismissLocationPrompt(shouldSubscribe = true, dontAsk = false) },
            onDecline = { dismissLocationPrompt(shouldSubscribe = false, dontAsk = false) },
            onDontAsk = { dismissLocationPrompt(shouldSubscribe = false, dontAsk = true) },
            onDismiss = { showLocationPrompt = false },
        )
    }

    // ── Threat popup dialog ─────────────────────────────────────────────────
    // AlertDialog рендерится в отдельном окне поверх карты: пока он открыт,
    // тапы не достаются MapView и onPointSelected не вызывается
    // (аналог isThreatPopupOpen/suppressNextClick из Leaflet-версии).
    selectedThreat?.let { threats ->
        ThreatPopupDialog(
            threats = threats,
            onDismiss = { selectedThreat = null },
        )
    }

    // ─── Map ───────────────────────────────────────────────────────────────────
    Box(modifier = modifier.fillMaxSize()) {
        NativeMapView(
            modifier = Modifier.fillMaxSize(),
            mapController = mapController,
            apiBaseUrl = activeApiBaseUrl,
            darkMode = darkMode,
            mapTopInsetDp = mapTopInsetDp,
        )

        // Пульсирующая иконка критической угрозы (баллистика / тактическая авіація)
        if (criticalThreats.isNotEmpty()) {
            CriticalThreatIndicator(
                modifier = Modifier.align(Alignment.TopStart),
                onTap = { selectedThreat = criticalThreats },
            )
        }

        MapControlsOverlay(
            onZoomIn = { mapController.zoomIn() },
            onZoomOut = { mapController.zoomOut() },
            onLocate = { mapController.onLocateButtonTapped() },
            onLegend = { showLegend = true },
        )

        if (showLegend) {
            MapLegendSheet(darkMode = darkMode, onDismiss = { showLegend = false })
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) { data -> Snackbar(snackbarData = data) }

        // ── Subscribe sheet ──────────────────────────────────────────────────
        if (showBottomSheet) {
            ModalBottomSheet(
                onDismissRequest = {
                    retrySubscribeAfterPermissionGrant = false
                    showBottomSheet = false
                },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                val isSubscribeMode = actionMode == SheetActionMode.SUBSCRIBE
                AlertBottomSheetContent(
                    resolvedPoint = resolvedPoint,
                    isResolvingPoint = isResolvingPoint,
                    resolveError = resolveError,
                    selectedLevel = selectedLevel,
                    onLevelSelected = { selectedLevel = it },
                    isLevelSelectionEnabled = isSubscribeMode,
                    actionLabelRes = if (isSubscribeMode) R.string.subscribe_confirm else R.string.unsubscribe_confirm,
                    isActionInProgress = isActionInProgress,
                    isActionDestructive = !isSubscribeMode,
                    onPrimaryAction = {
                        if (isSubscribeMode && !context.hasNotificationPermission()) {
                            retrySubscribeAfterPermissionGrant = true
                            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            coroutineScope.launch {
                                if (isSubscribeMode) {
                                    runSubscribeAction()
                                } else {
                                    runUnsubscribeAction()
                                }
                            }
                        }
                    },
                )
            }
        }

    }
}

// ─── Map controls (zoom / locate) ─────────────────────────────────────────────

@Composable
private fun MapControlsOverlay(
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onLocate: () -> Unit,
    onLegend: () -> Unit,
) {
    // Material-кнопки вместо веб-стиля Leaflet. Отступ снизу — чтобы не
    // перекрывать логотип/атрибуцию MapLibre в левом нижнем углу.
    Box(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 32.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 3.dp,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onZoomIn) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.map_zoom_in))
                }
                HorizontalDivider(
                    modifier = Modifier.width(28.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                IconButton(onClick = onZoomOut) {
                    Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.map_zoom_out))
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmallFloatingActionButton(
                onClick = onLegend,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.legend_title))
            }
            SmallFloatingActionButton(
                onClick = onLocate,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = stringResource(R.string.map_my_location))
            }
        }
    }
}

@Composable
private fun CriticalThreatIndicator(
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "critical-pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse-scale",
    )
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse-alpha",
    )

    Box(
        modifier = modifier
            .padding(start = 12.dp, top = 56.dp)
            .size(52.dp)
            .clickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = "file:///android_asset/map/icons/exclamation.png",
            contentDescription = "Critical threat",
            modifier = Modifier
                .size(46.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                },
        )
    }
}

// ─── Bottom sheet content ─────────────────────────────────────────────────────

@Composable
private fun AlertBottomSheetContent(
    resolvedPoint: ResolvedPoint?,
    isResolvingPoint: Boolean,
    resolveError: String?,
    selectedLevel: SubscriptionLevel,
    onLevelSelected: (SubscriptionLevel) -> Unit,
    isLevelSelectionEnabled: Boolean,
    actionLabelRes: Int,
    isActionInProgress: Boolean,
    isActionDestructive: Boolean,
    onPrimaryAction: () -> Unit,
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (isResolvingPoint) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.resolve_point_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return
        }

        if (resolveError != null) {
            Text(
                text = resolveError,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            return
        }

        if (resolvedPoint == null) {
            Text(
                text = stringResource(R.string.selected_point_pending),
                style = MaterialTheme.typography.bodyMedium,
            )
            return
        }

        val region = resolvedPoint.resolvedRegion

        // ── Region hierarchy ─────────────────────────────────────────────────
        RegionHierarchySection(region = region)

        // ── Alert duration ───────────────────────────────────────────────────
        region.leafActiveFrom?.let { AlertDurationRow(activeFrom = it) }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // ── Subscription section ─────────────────────────────────────────────
        // isActionDestructive == режим отписки: регион уже покрыт подпиской
        // (тап по маркеру или по любой точке внутри подписанного региона)
        if (isActionDestructive) {
            ExistingSubscriptionCard(level = selectedLevel)
            OutlinedButton(
                onClick = onPrimaryAction,
                enabled = !isActionInProgress,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
            ) {
                if (isActionInProgress) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(text = stringResource(actionLabelRes))
                }
            }
        } else {
            Text(
                text = stringResource(R.string.subscribe_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Column(Modifier.selectableGroup()) {
                SubscriptionLevel.entries.forEach { level ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = (selectedLevel == level),
                                onClick = { onLevelSelected(level) },
                                enabled = isLevelSelectionEnabled,
                                role = Role.RadioButton,
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = (selectedLevel == level),
                            onClick = null,
                            enabled = isLevelSelectionEnabled,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(level.labelRes),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            Button(
                onClick = onPrimaryAction,
                enabled = !isActionInProgress,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isActionInProgress) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(text = stringResource(actionLabelRes))
                }
            }
        }

        // ── Oblast history (today / yesterday) ──────────────────────────────
        if (region.oblastUid != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OblastHistorySection(history = region.oblastHistory)
        }
    }
}

@Composable
private fun ExistingSubscriptionCard(level: SubscriptionLevel) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.10f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.NotificationsActive,
            contentDescription = null,
            tint = accent,
        )
        Column {
            Text(
                text = stringResource(R.string.subscribed_title),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(
                    when (level) {
                        SubscriptionLevel.HROMADA -> R.string.subscribed_scope_hromada
                        SubscriptionLevel.RAION -> R.string.subscribed_scope_raion
                        SubscriptionLevel.OBLAST -> R.string.subscribed_scope_oblast
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun levelFromApiLabel(label: String?): SubscriptionLevel? {
    return when (label) {
        SubscriptionLevel.HROMADA.apiLabel -> SubscriptionLevel.HROMADA
        SubscriptionLevel.RAION.apiLabel -> SubscriptionLevel.RAION
        SubscriptionLevel.OBLAST.apiLabel -> SubscriptionLevel.OBLAST
        else -> null
    }
}

private fun Context.hasNotificationPermission(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return true
    }

    return ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}

// ─── Region hierarchy rows ────────────────────────────────────────────────────

@Composable
private fun RegionHierarchySection(region: ResolvedRegion) {
    val display = region.toHierarchyDisplay()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RegionRow(labelRes = R.string.region_label_hromada, title = display.hromadaTitleUk, status = display.hromadaStatus)
        if (display.raionTitleUk != null && display.raionStatus != null) {
            RegionRow(labelRes = R.string.region_label_raion, title = display.raionTitleUk, status = display.raionStatus)
        }
        if (display.oblastTitleUk != null && display.oblastStatus != null) {
            RegionRow(labelRes = R.string.region_label_oblast, title = display.oblastTitleUk, status = display.oblastStatus)
        }
    }
}

private fun ResolvedRegion.toHierarchyDisplay(): RegionHierarchyDisplay {
    if (!isKyivCityRegion()) {
        return RegionHierarchyDisplay(
            hromadaTitleUk = hromadaTitleUk,
            hromadaStatus = hromadaStatus,
            raionTitleUk = raionTitleUk,
            raionStatus = raionStatus,
            oblastTitleUk = oblastTitleUk,
            oblastStatus = oblastStatus,
        )
    }

    val oblastStatusForDisplay = oblastStatus ?: hromadaStatus

    return RegionHierarchyDisplay(
        hromadaTitleUk = "м. Київ",
        hromadaStatus = oblastStatusForDisplay,
        raionTitleUk = "м. Київ",
        raionStatus = oblastStatusForDisplay,
        oblastTitleUk = oblastTitleUk ?: "Київська область",
        oblastStatus = oblastStatusForDisplay,
    )
}

private fun ResolvedRegion.isKyivCityRegion(): Boolean {
    if (leafType != "city") {
        return false
    }

    val normalizedTitle = hromadaTitleUk
        .lowercase(Locale.ROOT)
        .replace(".", "")
        .replace("м ", "")
        .trim()

    return normalizedTitle == "київ"
}

@Composable
private fun RegionRow(labelRes: Int, title: String, status: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(labelRes) + ":",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(72.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        StatusChip(status = status)
    }
}

@Composable
private fun StatusChip(status: String) {
    val color = statusColor(status)
    val label = when (status) {
        "A" -> "Тривога"
        "P" -> "Частково"
        "N" -> "Немає"
        else -> "–"
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.SemiBold,
    )
}

// ─── Alert duration ───────────────────────────────────────────────────────────

@Composable
private fun AlertDurationRow(activeFrom: String) {
    val formatted = remember(activeFrom) { formatAlertTiming(activeFrom) }
    Text(
        text = formatted,
        style = MaterialTheme.typography.bodySmall,
        color = Color(0xFFD7263D),
        fontWeight = FontWeight.Medium,
    )
}

private fun formatAlertTiming(isoTimestamp: String): String {
    return try {
        val instant = parseBackendInstant(isoTimestamp)
        val zone = ZoneId.of("Europe/Kyiv")
        val start = instant.atZone(zone)
        val now = Instant.now().atZone(zone)
        val startPart = formatAlertStartLabel(start, now)
        val durationPart = formatDurationCompact(start.toInstant(), null)
        "$startPart · триває $durationPart"
    } catch (_: Exception) {
        isoTimestamp
    }
}

@Composable
private fun OblastHistorySection(history: OblastAlertHistory) {
    if (history.active.isEmpty() && history.today.isEmpty() && history.yesterday.isEmpty()) {
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Історія тривог по області",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Разделяем активные на длящиеся < 24h и >= 24h
        val longLastingActive = mutableListOf<OblastAlertHistoryItem>()
        val shortActiveItems = mutableListOf<OblastAlertHistoryItem>()

        for (item in history.active) {
            if (isAlertUnder24h(item.startedAt)) {
                shortActiveItems.add(item)
            } else {
                longLastingActive.add(item)
            }
        }

        // Объединяем краткие активные с сегодняшними завершёнными
        val todayItems = shortActiveItems + history.today

        HistoryGroup(title = "Довготривалі тривоги", items = longLastingActive)
        HistoryGroup(title = "Сьогодні", items = todayItems)
        HistoryGroup(title = "Вчора", items = history.yesterday)
    }
}

private fun isAlertUnder24h(startedAt: String): Boolean {
    return try {
        val start = parseBackendInstant(startedAt)
        val duration = Duration.between(start, Instant.now())
        duration.toHours() < 24
    } catch (_: Exception) {
        true
    }
}

@Composable
private fun HistoryGroup(
    title: String,
    items: List<OblastAlertHistoryItem>,
) {
    if (items.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )

        items.forEach { item ->
            AggregatedRaionCard(item = item)
        }
    }
}

// Акцент карточки по типу тривоги — те же оттенки, что у заливок карты
private fun alertTypeAccent(alertType: String?): Color = when (alertType) {
    "artillery_shelling" -> Color(0xFFE07B00)
    "urban_fights"       -> Color(0xFF7B2CBF)
    else                  -> Color(0xFFD7263D)
}

@Composable
private fun AggregatedRaionCard(
    item: OblastAlertHistoryItem,
) {
    // Стиль как у баннера статуса: светлая подложка с оттенком типа тревоги
    // и цветная полоса слева. Завершённые — нейтральные.
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val accent = if (item.isActive) alertTypeAccent(item.alertType) else MaterialTheme.colorScheme.outline
    val container = if (item.isActive) {
        accent.copy(alpha = if (isDark) 0.18f else 0.08f).compositeOver(MaterialTheme.colorScheme.surface)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }

    val timeDesc = formatHistoryPointInTime(item.startedAt)
    val timeLabel = if (item.isActive) {
        "$timeDesc · триває ${formatDurationCompact(item.startedAt, null)}"
    } else {
        "$timeDesc · тривала ${formatDurationCompact(item.startedAt, item.endedAt)}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(12.dp))
            .background(container),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(accent),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = item.regionTitleUk,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (item.alertType != null) {
                AlertTypeIcon(alertType = item.alertType, isActive = item.isActive)
            }
        }
    }
}

@Composable
private fun AlertTypeIcon(alertType: String, isActive: Boolean) {
    val assetPath = when (alertType) {
        "air_raid"           -> "map/icons/air-raid.png"
        "artillery_shelling" -> "map/icons/artillery-shelling.png"
        "urban_fights"       -> "map/icons/urban-fights.png"
        else                  -> "map/icons/air-raid.png"
    }
    val label = when (alertType) {
        "air_raid"           -> "Повітряна тривога"
        "artillery_shelling" -> "Загроза артобстрілу"
        "urban_fights"       -> "Загроза вуличних боїв"
        else                  -> "Тривога"
    }
    val accent = alertTypeAccent(alertType)

    Row(
        modifier = Modifier.padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = "file:///android_asset/$assetPath",
            contentDescription = null,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer { alpha = if (isActive) 1f else 0.6f },
            contentScale = ContentScale.Fit,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isActive) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun formatHistoryPointInTime(startedAt: String): String {
    return try {
        val zone = ZoneId.of("Europe/Kyiv")
        val start = parseBackendInstant(startedAt).atZone(zone)
        val now = Instant.now().atZone(zone)
        formatAlertStartLabel(start, now)
    } catch (_: Exception) {
        startedAt
    }
}

private fun formatDurationCompact(startedAt: String, endedAt: String?): String {
    return try {
        val startInstant = parseBackendInstant(startedAt)
        val endInstant = endedAt?.let { parseBackendInstant(it) }
        formatDurationCompact(startInstant, endInstant)
    } catch (_: Exception) {
        "—"
    }
}

private fun formatDurationCompact(startInstant: Instant, endInstant: Instant?): String {
    val finish = endInstant ?: Instant.now()
    val safeDuration = if (startInstant.isAfter(finish)) Duration.ZERO else Duration.between(startInstant, finish)
    val totalMinutes = safeDuration.toMinutes().coerceAtLeast(0L)
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes / 60) % 24
    val minutes = totalMinutes % 60

    return buildString {
        // «1 день, 3 год 5 хв» / «14 хв» — с пробелами, как в баннере статуса
        if (days > 0) {
            append(days).append(' ').append(dayWord(days))
            if (hours > 0 || minutes > 0) append(", ")
        }
        if (hours > 0) {
            append(hours).append(" год")
            if (minutes > 0) append(' ')
        }
        if (minutes > 0 || (days == 0L && hours == 0L)) {
            append(minutes).append(" хв")
        }
    }
}

private fun dayWord(days: Long): String {
    val mod10 = days % 10
    val mod100 = days % 100
    return when {
        mod10 == 1L && mod100 != 11L -> "день"
        mod10 in 2L..4L && mod100 !in 12L..14L -> "дні"
        else -> "днів"
    }
}

private fun formatAlertStartLabel(start: java.time.ZonedDateTime, now: java.time.ZonedDateTime): String {
    val locale = Locale.forLanguageTag("uk-UA")
    val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", locale)
    val dateFormatter = DateTimeFormatter.ofPattern("d MMMM HH:mm", locale)

    return when {
        start.toLocalDate() == now.toLocalDate() -> "Сьогодні, ${start.format(timeFormatter)}"
        start.toLocalDate() == now.toLocalDate().minusDays(1) -> "Вчора, ${start.format(timeFormatter)}"
        else -> start.format(dateFormatter)
    }
}

private val TZ_OFFSET_HOURS_ONLY = Regex("([+-]\\d{2})$")
private val TZ_OFFSET_COMPACT = Regex("([+-]\\d{2})(\\d{2})$")

private fun parseBackendInstant(rawTimestamp: String): Instant {
    val normalized = rawTimestamp.trim()
        .replace(' ', 'T')
        .replace(TZ_OFFSET_HOURS_ONLY, "$1:00")
        .replace(TZ_OFFSET_COMPACT, "$1:$2")
    return java.time.OffsetDateTime.parse(normalized).toInstant()
}

// ─── Location subscription dialog ────────────────────────────────────────────

@Composable
private fun LocationSubscriptionDialog(
    hromadaName: String,
    onSubscribe: () -> Unit,
    onDecline: () -> Unit,
    onDontAsk: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onDismiss() },
        modifier = Modifier.fillMaxWidth(0.92f),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = stringResource(R.string.location_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(
                        R.string.location_dialog_message,
                        hromadaName
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    stringResource(R.string.location_dialog_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Кнопки Да/Нет на одной строке
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Отказ кнопка слева
                    Button(
                        onClick = onDecline,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp), // Фиксированная высота для выравнивания
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFF5F5F5), // Светло-серый фон
                            contentColor = Color(0xFF1976D2) // Синий текст
                        ),
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 1.dp,
                            pressedElevation = 2.dp
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(stringResource(R.string.location_dialog_decline))
                        }
                    }

                    // Подписаться кнопка справа
                    Button(
                        onClick = onSubscribe,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp), // Фиксированная высота для выравнивания
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 2.dp,
                            pressedElevation = 4.dp
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(stringResource(R.string.location_dialog_subscribe))
                        }
                    }
                }

                // Не напоминать кнопка внизу
                Button(
                    onClick = onDontAsk,
                    modifier = Modifier
                        .fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF5F5F5), // Светло-серый фон
                        contentColor = Color(0xFF757575) // Темно-серый текст
                    ),
                    shape = RoundedCornerShape(12.dp),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 1.dp,
                        pressedElevation = 2.dp
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Default.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(stringResource(R.string.location_dialog_never_ask))
                    }
                }
            }
        },
        dismissButton = null
    )
}

// ─── Threat popup dialog (порт buildThreatPopupContent из utils.js) ──────────

@Composable
private fun ThreatPopupDialog(
    threats: List<ThreatInfo>,
    onDismiss: () -> Unit,
) {
    // Первый элемент — самый свежий (hitTest сортирует по occurredAtMs desc)
    val primary = threats.first()
    // Аватар канала: @kpszsu — векторный порт THREAT_LAYER_TELEGRAM_ICON_MARKUP,
    // @war_monitor — PNG из assets, @rozvidkaneba — JPG из assets (Coil кэширует).
    val channelAvatarUrl = when (primary.channelRef) {
        ThreatLayersManager.CHANNEL_WAR_MONITOR -> "file:///android_asset/map/icons/war-monitor.png"
        ThreatLayersManager.CHANNEL_ROZVIDKANEBA -> "file:///android_asset/map/icons/rozvidkaneba.jpg"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(0.92f),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val avatarModifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                if (channelAvatarUrl != null) {
                    AsyncImage(
                        model = channelAvatarUrl,
                        contentDescription = null,
                        modifier = avatarModifier,
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Image(
                        painter = painterResource(R.drawable.ic_threat_channel_kpszsu),
                        contentDescription = null,
                        modifier = avatarModifier,
                        contentScale = ContentScale.Fit,
                    )
                }
                Column {
                    Text(
                        text = primary.sender,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.threat_popup_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                threats.forEachIndexed { index, threat ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 2.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                    // Текст сообщения
                    if (threat.messageText.isNotBlank()) {
                        Text(
                            text = threat.messageText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    // Footer: жизненный цикл слева, источник + время справа
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val elapsedMs = (System.currentTimeMillis() - threat.occurredAtMs).coerceAtLeast(0L)
                        val fraction = if (threat.totalLifetimeMs > 0) {
                            (elapsedMs.toFloat() / threat.totalLifetimeMs).coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                        ThreatLifetimeIcon(fraction = fraction)
                        Text(
                            text = formatThreatLifetimeText(elapsedMs),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.weight(1f))
                        val timeLabel = formatThreatPopupTime(threat.messageTimeMs)
                        Text(
                            text = if (timeLabel.isNotEmpty()) "Telegram · $timeLabel" else "Telegram",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.threat_popup_close))
            }
        },
    )
}

// Порт buildThreatLifetimeMarkup: круг с затемнённым сектором по доле
// прожитого времени угрозы.
@Composable
private fun ThreatLifetimeIcon(fraction: Float) {
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val sectorColor = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = Modifier.size(12.dp)) {
        val strokeWidth = 1.dp.toPx()
        val radius = (size.minDimension - strokeWidth) / 2f
        drawCircle(color = trackColor, radius = radius, style = Stroke(width = strokeWidth))
        when {
            fraction >= 0.999f -> drawCircle(color = sectorColor, radius = radius)
            fraction > 0.001f -> drawArc(
                color = sectorColor,
                startAngle = -90f,
                sweepAngle = 360f * fraction,
                useCenter = true,
                topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                size = Size(size.width - strokeWidth, size.height - strokeWidth),
            )
        }
    }
}

// Порт formatThreatPopupTime: всегда Europe/Kyiv, uk-UA, HH:mm
private fun formatThreatPopupTime(epochMs: Long): String {
    if (epochMs <= 0) return ""
    return try {
        DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("uk-UA"))
            .withZone(ZoneId.of("Europe/Kyiv"))
            .format(Instant.ofEpochMilli(epochMs))
    } catch (_: Exception) {
        ""
    }
}

// Порт formatThreatLifetimeText: "45хв" / "1год 20хв"
private fun formatThreatLifetimeText(elapsedMs: Long): String {
    val totalMinutes = maxOf(1L, Math.round(elapsedMs / 60000.0))
    if (totalMinutes < 60) return "${totalMinutes}хв"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (minutes > 0) "${hours}год ${minutes}хв" else "${hours}год"
}

// ─── Helpers ──────────────────────────────────────────────────────────────────

@Composable
private fun statusColor(status: String): Color = when (status) {
    "A" -> Color(0xFFD7263D)
    "P" -> Color(0xFFF4A259)
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}
