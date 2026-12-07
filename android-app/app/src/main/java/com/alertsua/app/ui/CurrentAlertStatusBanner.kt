package com.alertsua.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.runtime.mutableLongStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.alertsua.app.R
import com.alertsua.app.map.AlertStatusInfo
import com.alertsua.app.map.CurrentAlertBannerState

/**
 * Фіксована полоса під AdMob-банером: статус тривоги у громаді користувача
 * (по GPS). Стан — у CurrentAlertBannerState (наполняется из AlertMapScreen):
 * resolve-point даёт громаду/uid, AlertLayersManager — актуальный статус/рівень.
 *
 * Раскладка: [значок статуса] [громада (до 2 строк) / статус · длительность].
 * Название громады получает всю оставшуюся ширину — раньше её съедала
 * однострочная «пилюля» с длинным текстом, и громада обрезалась до «м. Дніпр…».
 */
@Composable
fun CurrentAlertStatusBanner(
    darkMode: Boolean,
    onEnableLocation: () -> Unit,
    onOpenHromada: () -> Unit,
) {
    val permissionGranted = CurrentAlertBannerState.locationPermissionGranted
    val hromadaTitle = CurrentAlertBannerState.hromadaTitle
    val alertStatus = CurrentAlertBannerState.alertStatus
    val neutralAccent = MaterialTheme.colorScheme.onSurfaceVariant

    when {
        !permissionGranted -> BannerCard(
            accent = MaterialTheme.colorScheme.primary,
            darkMode = darkMode,
            onClick = onEnableLocation,
            leading = { StatusBadge(Icons.Filled.LocationOn, MaterialTheme.colorScheme.primary, pulse = false) },
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
        ) {
            Text(
                text = stringResource(R.string.banner_enable_location),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        hromadaTitle == null -> BannerCard(
            accent = neutralAccent,
            darkMode = darkMode,
            leading = {
                Box(modifier = Modifier.size(BADGE_SIZE), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = neutralAccent,
                    )
                }
            },
        ) {
            Text(
                text = stringResource(R.string.banner_resolving_location),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        else -> HromadaStatusCard(
            hromadaTitle = hromadaTitle,
            alertStatus = alertStatus,
            activeFrom = CurrentAlertBannerState.activeFrom,
            darkMode = darkMode,
            onClick = onOpenHromada,
        )
    }
}

private enum class BannerLevel { RED, YELLOW, NONE }

private val BADGE_SIZE = 36.dp

@Composable
private fun HromadaStatusCard(
    hromadaTitle: String,
    alertStatus: AlertStatusInfo?,
    activeFrom: String?,
    darkMode: Boolean,
    onClick: () -> Unit,
) {
    val isActive = alertStatus?.status == "A"
    val level = when {
        isActive && alertStatus.alertLevel == "yellow" -> BannerLevel.YELLOW
        isActive -> BannerLevel.RED
        else -> BannerLevel.NONE
    }
    val accent = levelColor(level, darkMode)

    // Тикающие часы: длительность пересчитывается раз в 30 с, пока тревога активна
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isActive, activeFrom) {
        if (!isActive) return@LaunchedEffect
        nowMs = System.currentTimeMillis()
        while (true) {
            kotlinx.coroutines.delay(30_000)
            nowMs = System.currentTimeMillis()
        }
    }

    val statusText = stringResource(
        when (level) {
            BannerLevel.YELLOW -> R.string.banner_status_yellow
            BannerLevel.RED -> R.string.banner_status_red
            BannerLevel.NONE -> R.string.banner_status_none
        }
    )
    val durationText = if (isActive) {
        val duration = formatAlertDuration(activeFrom, nowMs)
        if (duration != null) {
            stringResource(R.string.banner_duration_active, duration)
        } else {
            stringResource(R.string.banner_duration_just_now)
        }
    } else {
        null
    }

    BannerCard(
        accent = accent,
        darkMode = darkMode,
        // Нажатие — центрировать карту на громаде и открыть её карточку
        onClick = onClick,
        trailing = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        leading = {
            StatusBadge(
                icon = when (level) {
                    BannerLevel.RED -> Icons.Filled.NotificationsActive
                    BannerLevel.YELLOW -> Icons.Filled.Warning
                    BannerLevel.NONE -> Icons.Filled.CheckCircle
                },
                color = accent,
                pulse = isActive,
            )
        },
    ) {
        Text(
            text = hromadaTitle,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) {
                    append(statusText)
                }
                if (durationText != null) {
                    withStyle(SpanStyle(color = secondaryColor)) {
                        append(" · ")
                        append(durationText)
                    }
                }
            },
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Общая оболочка всех состояний: карточка, подкрашенная цветом статуса,
 * с цветной полосой слева.
 */
@Composable
private fun BannerCard(
    accent: Color,
    darkMode: Boolean,
    onClick: (() -> Unit)? = null,
    leading: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val surface = MaterialTheme.colorScheme.surface
    val container = accent.copy(alpha = if (darkMode) 0.16f else 0.08f).compositeOver(surface)
    val border = accent.copy(alpha = if (darkMode) 0.45f else 0.30f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .height(IntrinsicSize.Min)
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(container)
            .border(1.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Цветная полоса слева — читается даже боковым зрением
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(accent),
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leading()
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                content()
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun StatusBadge(icon: ImageVector, color: Color, pulse: Boolean) {
    val scale = if (pulse) {
        val transition = rememberInfiniteTransition(label = "statusPulse")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "statusPulseScale",
        ).value
    } else {
        1f
    }
    Box(
        modifier = Modifier
            .size(BADGE_SIZE)
            .scale(scale)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(20.dp),
        )
    }
}

// Цвета согласованы с заливкой карты (красный D7263D, жёлтый B6994F);
// в тёмной теме — светлее, чтобы текст статуса оставался читаемым.
private fun levelColor(level: BannerLevel, darkMode: Boolean): Color = when (level) {
    BannerLevel.RED -> if (darkMode) Color(0xFFFF6B7A) else Color(0xFFD7263D)
    BannerLevel.YELLOW -> if (darkMode) Color(0xFFE3C878) else Color(0xFF9C7A22)
    BannerLevel.NONE -> if (darkMode) Color(0xFF81C784) else Color(0xFF2E7D32)
}

private const val STALE_AFTER_MS = 2 * 60_000L

/**
 * Предупреждение «Немає зв'язку з сервером. Дані від 13:40»: статусы не
 * сверялись с сервером дольше 2 минут (опрос — раз в 30 с). Отсчёт идёт
 * от последнего возврата в приложение, чтобы после долгого фона не мигать
 * предупреждением, пока первый запрос ещё в пути.
 */
@Composable
fun StaleDataWarning() {
    val updatedAt = CurrentAlertBannerState.statusesUpdatedAtMs
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var resumedAtMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        resumedAtMs = System.currentTimeMillis()
        nowMs = resumedAtMs
    }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(15_000)
            nowMs = System.currentTimeMillis()
        }
    }
    val reference = maxOf(updatedAt ?: 0L, resumedAtMs)
    if (nowMs - reference < STALE_AFTER_MS) return

    val text = if (updatedAt != null) {
        stringResource(
            R.string.stale_data_warning,
            java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(updatedAt)),
        )
    } else {
        stringResource(R.string.stale_data_never)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

// active_from из бэкенда: "2024-05-01 14:32:00+03" / "+0300" / ISO
private val TZ_OFFSET_HOURS_ONLY = Regex("([+-]\\d{2})$")
private val TZ_OFFSET_COMPACT = Regex("([+-]\\d{2})(\\d{2})$")

private fun parseBackendInstantMs(raw: String): Long? {
    return try {
        val normalized = raw.trim()
            .replace(' ', 'T')
            .replace(TZ_OFFSET_HOURS_ONLY, "$1:00")
            .replace(TZ_OFFSET_COMPACT, "$1:$2")
        java.time.OffsetDateTime.parse(normalized).toInstant().toEpochMilli()
    } catch (_: Exception) {
        null
    }
}

// «23 хвилини» / «2 год 17 хв» / «1 день, 4 год 12 хв» — как в истории тревог.
// Внутри длительности только неразрывные пробелы: в узкой боковой панели
// (альбомная ориентация) она переносится целиком, а не «3 год / 53 хв».
private const val NBSP = ' '

private fun formatAlertDuration(activeFrom: String?, nowMs: Long): String? {
    if (activeFrom.isNullOrBlank()) return null
    val startMs = parseBackendInstantMs(activeFrom) ?: return null
    val totalMinutes = ((nowMs - startMs) / 60_000L).coerceAtLeast(0L)
    if (totalMinutes < 1L) return null
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes / 60) % 24
    val minutes = totalMinutes % 60
    return buildString {
        if (days > 0) append(pluralUk(days, "день", "дні", "днів")).append(',').append(NBSP)
        if (hours > 0) append(hours).append(NBSP).append("год").append(NBSP)
        if (minutes > 0 || (days == 0L && hours == 0L)) {
            if (days == 0L && hours == 0L) {
                append(pluralUk(minutes, "хвилина", "хвилини", "хвилин"))
            } else {
                append(minutes).append(NBSP).append("хв")
            }
        }
    }.trim(' ', NBSP).trimEnd(',')
}

// Український множинний: 1 хвилина, 2–4 хвилини, 5+ хвилин (11–14 — множина)
private fun pluralUk(n: Long, one: String, few: String, many: String): String {
    val mod100 = (n % 100).toInt()
    val mod10 = (n % 10).toInt()
    val word = when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
    return "$n$NBSP$word"
}
