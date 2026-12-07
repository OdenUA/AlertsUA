package com.alertsua.app.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.alertsua.app.R

/**
 * «Позначення на мапі»: что значат заливки, контуры и значки. Цвета взяты
 * из тех же выражений, что и слои карты (AlertLayersManager / MapController).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapLegendSheet(darkMode: Boolean, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.legend_title),
                style = MaterialTheme.typography.titleLarge,
            )

            LegendSection(stringResource(R.string.legend_section_alerts))
            LegendRow(
                swatch = { FillSwatch(Color(0xFFD7263D), 0.25f, Color(0xFFD7263D)) },
                title = stringResource(R.string.legend_red_title),
                description = stringResource(R.string.legend_red_desc),
            )
            LegendRow(
                swatch = { FillSwatch(Color(0xFFECEA50), 0.45f, Color(0xFF997F3E)) },
                title = stringResource(R.string.legend_yellow_title),
                description = stringResource(R.string.legend_yellow_desc),
            )
            LegendRow(
                swatch = { FillSwatch(Color(0xFFFFB347), 0.45f, Color(0xFFF08C00)) },
                title = stringResource(R.string.legend_artillery_title),
                description = null,
            )
            LegendRow(
                swatch = { FillSwatch(Color(0xFFB47AEA), 0.45f, Color(0xFF7B2CBF)) },
                title = stringResource(R.string.legend_urban_title),
                description = null,
            )
            LegendRow(
                swatch = { OutlineSwatch(Color(0xFFD7263D)) },
                title = stringResource(R.string.legend_partial_title),
                description = stringResource(R.string.legend_partial_desc),
            )
            LegendRow(
                swatch = { HatchSwatch(Color(0xFFDC2626)) },
                title = stringResource(R.string.legend_occupied_title),
                description = null,
            )

            LegendSection(stringResource(R.string.legend_section_threats))
            LegendRow(
                swatch = { AssetSwatch(if (darkMode) "map/icons/shahed-dark.png" else "map/icons/shahed-light.png") },
                title = stringResource(R.string.legend_uav_title),
                description = stringResource(R.string.legend_uav_desc),
            )
            LegendRow(
                swatch = { AssetSwatch(if (darkMode) "map/icons/missile-grey.png" else "map/icons/missile-black.png") },
                title = stringResource(R.string.legend_missile_title),
                description = null,
            )
            LegendRow(
                swatch = { AssetSwatch(if (darkMode) "map/icons/kab-grey.png" else "map/icons/kab-black.png") },
                title = stringResource(R.string.legend_kab_title),
                description = null,
            )
            LegendRow(
                swatch = {
                    Icon(
                        imageVector = Icons.Outlined.TouchApp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                },
                title = stringResource(R.string.legend_tap_threat_title),
                description = stringResource(R.string.legend_tap_threat_desc),
            )
            LegendRow(
                swatch = {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = Color(0xFFFF3B4E),
                        modifier = Modifier.size(28.dp),
                    )
                },
                title = stringResource(R.string.legend_critical_title),
                description = stringResource(R.string.legend_critical_desc),
            )
            LegendRow(
                swatch = { AssetSwatch("map/icons/artillery-shelling.png") },
                title = stringResource(R.string.legend_artillery_icon_title),
                description = null,
            )

            LegendSection(stringResource(R.string.legend_section_markers))
            LegendRow(
                swatch = { MarkerSwatch(MapMarkerBitmaps::userLocation) },
                title = stringResource(R.string.legend_my_location),
                description = null,
            )
            LegendRow(
                swatch = { MarkerSwatch(MapMarkerBitmaps::subscriptionPin) },
                title = stringResource(R.string.legend_subscription_pin),
                description = null,
            )
        }
    }
}

@Composable
private fun LegendSection(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun LegendRow(
    swatch: @Composable () -> Unit,
    title: String,
    description: String?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) { swatch() }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FillSwatch(fill: Color, fillAlpha: Float, border: Color) {
    Canvas(modifier = Modifier.size(32.dp, 24.dp)) {
        val radius = CornerRadius(4.dp.toPx())
        drawRoundRect(color = fill.copy(alpha = fillAlpha), cornerRadius = radius)
        drawRoundRect(color = border, cornerRadius = radius, style = Stroke(width = 2.dp.toPx()))
    }
}

@Composable
private fun OutlineSwatch(border: Color) {
    Canvas(modifier = Modifier.size(32.dp, 24.dp)) {
        drawRoundRect(
            color = border,
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

@Composable
private fun HatchSwatch(color: Color) {
    Canvas(modifier = Modifier.size(32.dp, 24.dp).clipToBounds()) {
        drawRect(color = color.copy(alpha = 0.08f))
        val step = 6.dp.toPx()
        var x = -size.height
        while (x < size.width) {
            drawLine(
                color = color.copy(alpha = 0.7f),
                start = Offset(x, size.height),
                end = Offset(x + size.height, 0f),
                strokeWidth = 1.5.dp.toPx(),
            )
            x += step
        }
        drawRoundRect(
            color = color,
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

/** Тот же битмап, что рисуется на карте, — легенда не расходится с картой. */
@Composable
private fun MarkerSwatch(factory: (density: Float) -> android.graphics.Bitmap) {
    val density = LocalDensity.current.density
    val bitmap = remember(density) { factory(density).asImageBitmap() }
    Image(bitmap = bitmap, contentDescription = null, contentScale = ContentScale.Fit)
}

@Composable
private fun AssetSwatch(assetPath: String) {
    AsyncImage(
        model = "file:///android_asset/$assetPath",
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.size(28.dp),
    )
}
