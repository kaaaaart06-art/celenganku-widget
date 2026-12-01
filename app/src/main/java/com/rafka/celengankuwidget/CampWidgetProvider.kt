package com.rafka.celengankuwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.util.Base64
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

class CampWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_CAMP = "com.rafka.celengankuwidget.ACTION_REFRESH_CAMP"
        private const val DB_BASE_URL =
            "https://piggy-bank-together-default-rtdb.asia-southeast1.firebasedatabase.app"
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidgetLoading(context, appWidgetManager, appWidgetId)
        }
        fetchAndRenderCamp(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_CAMP) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, CampWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateWidgetLoading(context, mgr, id)
                }
                fetchAndRenderCamp(context, mgr, ids)
            }
        }
    }

    private fun buildRefreshPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, CampWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_CAMP
        }
        return PendingIntent.getBroadcast(
            context,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildOpenAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
        return PendingIntent.getActivity(
            context,
            102,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun updateWidgetLoading(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        try {
            val views = RemoteViews(context.packageName, R.layout.widget_camp)
            views.setTextViewText(R.id.btnRefresh, "…")
            views.setOnClickPendingIntent(R.id.btnRefresh, buildRefreshPendingIntent(context))
            views.setOnClickPendingIntent(R.id.widgetRoot, buildOpenAppPendingIntent(context))
            appWidgetManager.updateAppWidget(appWidgetId, views)
        } catch (_: Exception) {
        }
    }

    private fun fetchAndRenderCamp(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        thread {
            try {
                val goalsJsonStr = httpGetJson("$DB_BASE_URL/tabungan_solo/goals.json")
                val txJsonStr = httpGetJson("$DB_BASE_URL/tabungan_solo/transaksi.json")

                val goalsObj = if (!goalsJsonStr.isNullOrBlank() && goalsJsonStr != "null") {
                    JSONObject(goalsJsonStr)
                } else {
                    JSONObject()
                }

                val txObj = if (!txJsonStr.isNullOrBlank() && txJsonStr != "null") {
                    JSONObject(txJsonStr)
                } else {
                    JSONObject()
                }

                var selectedGoalId: String? = null
                var selectedGoalJson: JSONObject? = null

                val goalKeys = goalsObj.keys()
                while (goalKeys.hasNext()) {
                    val key = goalKeys.next()
                    val item = goalsObj.optJSONObject(key) ?: continue
                    val nama = item.optString("nama", "")
                    if (selectedGoalJson == null) {
                        selectedGoalId = key
                        selectedGoalJson = item
                    }
                    if (nama.equals("Camp", ignoreCase = true)) {
                        selectedGoalId = key
                        selectedGoalJson = item
                        break
                    }
                }

                val target = max(1L, selectedGoalJson?.optLong("target", 1000000L) ?: 1000000L)
                val plan = max(1L, selectedGoalJson?.optLong("nominalRencana", 10000L) ?: 10000L)
                val freq = selectedGoalJson?.optString("frekuensi", "harian") ?: "harian"
                val photoData = selectedGoalJson?.optString("photo", "") ?: ""
                val createdDateText = extractCreatedDate(selectedGoalJson)

                var collected = 0L
                if (selectedGoalId != null) {
                    val txKeys = txObj.keys()
                    while (txKeys.hasNext()) {
                        val tKey = txKeys.next()
                        val txItem = txObj.optJSONObject(tKey) ?: continue
                        if (txItem.optString("goalId", "") == selectedGoalId) {
                            collected += txItem.optLong("jumlah", 0L)
                        }
                    }
                }
                collected = max(0L, collected)
                val remaining = max(0L, target - collected)
                val pct = min(100, ((collected.toDouble() / target.toDouble()) * 100.0).toInt())

                val freqDays = when (freq) {
                    "mingguan" -> 7L
                    "bulanan" -> 30L
                    else -> 1L
                }
                val freqLabel = when (freq) {
                    "mingguan" -> "Perminggu"
                    "bulanan" -> "Perbulan"
                    else -> "Perhari"
                }

                val periodsLeft = if (remaining == 0L) 0L else ceil(remaining.toDouble() / plan.toDouble()).toLong()
                val daysLeft = periodsLeft * freqDays
                val etaText = if (remaining == 0L) {
                    "Tercapai"
                } else {
                    "${formatNumber(daysLeft)} Hari Lagi"
                }

                val rawBitmap = decodeBase64ToBitmap(photoData)
                val bannerBitmap = rawBitmap?.let { getRoundedBannerBitmap(context, it, 18f) }
                val cardColor = rawBitmap?.let { extractAdaptiveCardColor(it) } ?: Color.parseColor("#E98BB0")
                val badgeColor = darkenColor(cardColor, 0.42f)

                for (appWidgetId in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_camp)
                    views.setTextViewText(R.id.tvPct, "$pct%")
                    views.setTextViewText(R.id.tvTarget, formatRp(target))
                    views.setTextViewText(R.id.tvPlan, "${formatRp(plan)} $freqLabel")
                    views.setTextViewText(R.id.tvCreatedDate, createdDateText)
                    views.setTextViewText(R.id.tvEstimate, etaText)
                    views.setTextViewText(R.id.btnRefresh, "↻")

                    views.setInt(R.id.widgetCard, "setColorFilter", cardColor)
                    views.setInt(R.id.widgetCard, "setPorterDuffMode", PorterDuff.Mode.SRC_IN.ordinal)

                    views.setInt(R.id.tvPct, "setColorFilter", badgeColor)
                    views.setInt(R.id.tvPct, "setPorterDuffMode", PorterDuff.Mode.SRC_IN.ordinal)

                    views.setInt(R.id.btnRefresh, "setColorFilter", badgeColor)
                    views.setInt(R.id.btnRefresh, "setPorterDuffMode", PorterDuff.Mode.SRC_IN.ordinal)

                    if (bannerBitmap != null) {
                        views.setImageViewBitmap(R.id.ivGoalPhoto, bannerBitmap)
                    }

                    views.setOnClickPendingIntent(R.id.btnRefresh, buildRefreshPendingIntent(context))
                    views.setOnClickPendingIntent(R.id.widgetRoot, buildOpenAppPendingIntent(context))
                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            } catch (_: Exception) {
                for (appWidgetId in appWidgetIds) {
                    try {
                        val views = RemoteViews(context.packageName, R.layout.widget_camp)
                        views.setTextViewText(R.id.btnRefresh, "↻")
                        views.setOnClickPendingIntent(R.id.btnRefresh, buildRefreshPendingIntent(context))
                        views.setOnClickPendingIntent(R.id.widgetRoot, buildOpenAppPendingIntent(context))
                        appWidgetManager.updateAppWidget(appWidgetId, views)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun extractCreatedDate(goalJson: JSONObject?): String {
        if (goalJson == null) return "01 Des 2026"
        val candidateKeys = listOf("tanggalDibuat", "createdAt", "tanggal", "dibuatPada", "date")
        for (k in candidateKeys) {
            if (goalJson.has(k) && !goalJson.isNull(k)) {
                val rawVal = goalJson.opt(k)
                if (rawVal is Number) {
                    val millis = rawVal.toLong()
                    if (millis > 0L) {
                        val sdf = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))
                        return sdf.format(Date(millis))
                    }
                } else if (rawVal is String && rawVal.isNotBlank()) {
                    return rawVal
                }
            }
        }
        return "01 Des 2026"
    }

    private fun extractAdaptiveCardColor(bitmap: Bitmap): Int {
        val sampleW = 16
        val sampleH = 16
        val scaled = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0

        for (y in 0 until sampleH) {
            for (x in 0 until sampleW) {
                val p = scaled.getPixel(x, y)
                if (Color.alpha(p) < 128) continue
                sumR += Color.red(p)
                sumG += Color.green(p)
                sumB += Color.blue(p)
                count++
            }
        }

        if (count == 0) return Color.parseColor("#E98BB0")

        val avgR = (sumR / count).toInt()
        val avgG = (sumG / count).toInt()
        val avgB = (sumB / count).toInt()

        val hsv = FloatArray(3)
        Color.RGBToHSV(avgR, avgG, avgB, hsv)
        hsv[1] = max(0.32f, min(0.62f, hsv[1] * 1.15f))
        hsv[2] = max(0.56f, min(0.86f, hsv[2] * 1.05f))
        return Color.HSVToColor(hsv)
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val r = max(0, (Color.red(color) * factor).toInt())
        val g = max(0, (Color.green(color) * factor).toInt())
        val b = max(0, (Color.blue(color) * factor).toInt())
        return Color.rgb(r, g, b)
    }

    private fun getRoundedBannerBitmap(context: Context, source: Bitmap, radiusDp: Float): Bitmap {
        val density = context.resources.displayMetrics.density
        val radiusPx = radiusDp * density
        val targetW = max(1, (320 * density).toInt())
        val targetH = max(1, (136 * density).toInt())
        val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)

        val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, targetW, targetH)
        val rectF = RectF(rect)

        canvas.drawRoundRect(rectF, radiusPx, radiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, rect, rect, paint)
        return output
    }

    private fun httpGetJson(urlString: String): String? {
        val url = URL(urlString)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun decodeBase64ToBitmap(rawPhoto: String): Bitmap? {
        if (rawPhoto.isBlank()) return null
        return try {
            val base64Part = if (rawPhoto.contains(",")) {
                rawPhoto.substringAfter(",")
            } else {
                rawPhoto
            }
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun formatNumber(value: Long): String {
        val formatter = NumberFormat.getNumberInstance(Locale("id", "ID"))
        return formatter.format(value)
    }

    private fun formatRp(value: Long): String {
        return "Rp${formatNumber(value)}"
    }
}
