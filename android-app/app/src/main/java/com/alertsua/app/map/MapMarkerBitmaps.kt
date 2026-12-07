package com.alertsua.app.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.asin
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Значки маркеров карты. Общие для MapLibre-слоёв и легенды, чтобы легенда
 * показывала ровно то, что нарисовано на карте.
 *
 * Местоположение — привычная «синяя точка» с ореолом; подписка — булавка-капля
 * другого цвета с колокольчиком, остриём указывающая на точку. Так их не спутать
 * даже когда они рядом.
 */
internal object MapMarkerBitmaps {
    /** Цвет булавки подписки: фиолетовый не совпадает ни с синей точкой, ни с цветами тревог. */
    const val SUBSCRIPTION_PIN_COLOR: Int = 0xFF6A1B9A.toInt()
    const val USER_LOCATION_COLOR: Int = 0xFF4285F4.toInt()

    fun subscriptionPin(density: Float): Bitmap {
        fun dp(v: Float) = v * density
        val width = dp(30f).roundToInt().coerceAtLeast(1)
        val height = dp(40f).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = width / 2f

        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 0, 0, 0) }
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SUBSCRIPTION_PIN_COLOR }

        // Тень у острия — булавка «стоит» на точке.
        canvas.drawOval(RectF(cx - dp(4f), height - dp(3f), cx + dp(4f), height.toFloat()), shadow)

        val headRadius = dp(14f)
        val headCy = dp(15f)
        val tipY = height - dp(1.5f)
        canvas.drawPath(teardrop(cx, headCy, headRadius, tipY), white)
        canvas.drawPath(teardrop(cx, headCy, headRadius - dp(2f), tipY - dp(3f)), fill)
        drawBell(canvas, cx, headCy, dp(14f), white)
        return bitmap
    }

    fun userLocation(density: Float): Bitmap {
        fun dp(v: Float) = v * density
        val sizePx = dp(26f).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = sizePx / 2f
        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, Color.red(USER_LOCATION_COLOR), Color.green(USER_LOCATION_COLOR), Color.blue(USER_LOCATION_COLOR))
        }
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val blue = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = USER_LOCATION_COLOR }
        canvas.drawCircle(c, c, sizePx / 2f, halo)
        canvas.drawCircle(c, c, dp(7.5f), white)
        canvas.drawCircle(c, c, dp(5.5f), blue)
        return bitmap
    }

    /** Капля: круг радиуса [r] с центром (cx, cy), сужающийся к острию в (cx, tipY). */
    private fun teardrop(cx: Float, cy: Float, r: Float, tipY: Float): Path {
        val d = tipY - cy
        // Угол точки касания касательной из острия к окружности (от вертикали вниз).
        val alpha = Math.toDegrees(asin((r / d).toDouble())).toFloat()
        val tangentSweep = 360f - 2f * (90f - alpha)
        val startAngle = 90f + (90f - alpha) // от правой касательной по часовой стрелке
        return Path().apply {
            moveTo(cx, tipY)
            val tx = r * sqrt(1f - (r / d) * (r / d))
            val ty = r * (r / d)
            lineTo(cx - tx, cy + ty)
            arcTo(RectF(cx - r, cy - r, cx + r, cy + r), startAngle, tangentSweep)
            lineTo(cx, tipY)
            close()
        }
    }

    /** Колокольчик размером ≈[s], центрированный в (cx, cy). */
    private fun drawBell(canvas: Canvas, cx: Float, cy: Float, s: Float, paint: Paint) {
        val halfWidth = s * 0.32f
        val top = cy - s * 0.42f
        val rimY = cy + s * 0.22f
        val flare = s * 0.12f
        val body = Path().apply {
            moveTo(cx - halfWidth, rimY)
            lineTo(cx - halfWidth, top + halfWidth)
            arcTo(RectF(cx - halfWidth, top, cx + halfWidth, top + 2 * halfWidth), 180f, 180f)
            lineTo(cx + halfWidth, rimY)
            lineTo(cx + halfWidth + flare, rimY + s * 0.1f)
            lineTo(cx - halfWidth - flare, rimY + s * 0.1f)
            close()
        }
        canvas.drawPath(body, paint)
        canvas.drawCircle(cx, rimY + s * 0.2f, s * 0.09f, paint) // язычок
        canvas.drawCircle(cx, top - s * 0.02f, s * 0.07f, paint) // ушко
    }
}
