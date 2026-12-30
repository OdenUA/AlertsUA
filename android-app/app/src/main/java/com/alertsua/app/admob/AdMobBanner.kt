package com.alertsua.app.admob

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import androidx.compose.ui.viewinterop.AndroidView

/**
 * @param widthDp ширина, под которую подбирается адаптивный баннер. По умолчанию —
 * вся ширина экрана; в альбомной ориентации баннер живёт в боковой панели и
 * получает её ширину. Активити пересоздаётся при повороте, поэтому размер
 * фиксируется один раз на жизнь AdView.
 */
@Composable
fun AdMobBanner(
    modifier: Modifier = Modifier,
    widthDp: Int? = null,
) {
    val context = LocalContext.current

    // Проверяем, отключена ли реклама
    if (AdManager.areAdsDisabled(context)) {
        Log.d("AdMob", "Ads are disabled via Easter egg")
        return
    }

    // До согласия (UMP) рекламу не запрашиваем: в ЕЭЗ запрос ушёл бы без TC-строки
    if (!ConsentManager.canRequestAds) return

    // AdView создаётся один раз и живёт независимо от рекомпозиций:
    // обновление карты, смена темы и т.п. на баннер не влияют.
    // Размер — адаптивный под заданную ширину (по умолчанию — весь экран).
    val adView = remember(widthDp) {
        Log.d("AdMob", "Creating AdView")
        val metrics = context.resources.displayMetrics
        val adWidthDp = widthDp ?: (metrics.widthPixels / metrics.density).toInt()
        val adSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidthDp)
        AdView(context).apply {
            adUnitId = "ca-app-pub-7267693224424927/6615114075"
            setAdSize(adSize)
            loadAd(AdRequest.Builder().build())
        }
    }

    // Уничтожаем AdView только когда баннер реально покидает композицию
    // (полноэкранный режим, закрытие экрана)
    DisposableEffect(adView) {
        onDispose {
            Log.d("AdMob", "Destroying AdView on dispose")
            adView.destroy()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { adView }
    )
}
