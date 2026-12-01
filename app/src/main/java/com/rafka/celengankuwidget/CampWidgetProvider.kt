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
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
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
        const val ACTION_SWITCH_GOAL = "com.rafka.celengankuwidget.ACTION_SWITCH_GOAL"
        private const val EXTRA_TARGET_WIDGET_ID = "extra_target_widget_id"
        private const val PREFS_NAME = "celenganku_widget_prefs"
        private const val KEY_PREFIX_GOAL_ID = "widget_goal_id_"
        private const val DB_BASE_URL =
            "https://piggy-bank-together-default-rtdb.asia-southeast1.firebasedatabase.app"

        private fun saveSelectedGoalId(context: Context, appWidgetId: Int, goalId: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("$KEY_PREFIX_GOAL_ID$appWidgetId", goalId)
                .apply()
        }

        private fun getSelectedGoalId(context: Context, appWidgetId: Int): String? {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString("$KEY_PREFIX_GOAL_ID$appWidgetId", null)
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

        private fun buildSwitchGoalPendingIntent(context: Context, appWidgetId: Int): PendingIntent {
            val intent = Intent(context, CampWidgetProvider::class.java).apply {
                action = ACTION_SWITCH_GOAL
                putExtra(EXTRA_TARGET_WIDGET_ID, appWidgetId)
            }
            return PendingIntent.getBroadcast(
                context,
                2000 + appWidgetId,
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
                views.setImageViewBitmap(
                    R.id.ivCardGradient,
                    createBannerGradientBitmap("banner-default", null)
                )
                views.setOnClickPendingIntent(R.id.btnRefresh, buildRefreshPendingIntent(context))
                views.setOnClickPendingIntent(
                    R.id.btnSwitchGoal,
                    buildSwitchGoalPendingIntent(context, appWidgetId)
                )
                views.setOnClickPendingIntent(R.id.widgetRoot, buildOpenAppPendingIntent(context))
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (_: Exception) {
            }
        }

        private fun fetchAndRenderCamp(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
            cycleWidgetId: Int? = null
        ) {
            thread {
                try {
                    val goalsJsonStr = httpGetJson("$DB_BASE_URL/tabungan_solo/goals.json")
                    val txJsonStr = httpGetJson("$DB_BASE_URL/tabungan_solo/transaksi.json")
                    val activeBannerRaw = httpGetJson("$DB_BASE_URL/tabungan_bersama/cosmetics/activeBanner.json")

                    val activeBanner = activeBannerRaw
                        ?.trim()
                        ?.removeSurrounding("\"")
                        ?.takeIf { it.isNotBlank() && it != "null" }
                        ?: "banner-default"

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

                    val goalIds = ArrayList<String>()
                    val allKeys = goalsObj.keys()
                    while (allKeys.hasNext()) {
                        val k = allKeys.next()
                        if (goalsObj.optJSONObject(k) != null) {
                            goalIds.add(k)
                        }
                    }

                    if (cycleWidgetId != null && goalIds.isNotEmpty()) {
                        val currentId = getSelectedGoalId(context, cycleWidgetId)
                        val currentIndex = goalIds.indexOf(currentId)
                        val nextIndex = if (currentIndex >= 0) {
                            (currentIndex + 1) % goalIds.size
                        } else {
                            0
                        }
                        saveSelectedGoalId(context, cycleWidgetId, goalIds[nextIndex])
                    }

                    for (appWidgetId in appWidgetIds) {
                        val preferredGoalId = getSelectedGoalId(context, appWidgetId)
                        var selectedGoalId: String? = null
                        var selectedGoalJson: JSONObject? = null

                        if (!preferredGoalId.isNullOrBlank() && goalsObj.has(preferredGoalId)) {
                            selectedGoalId = preferredGoalId
                            selectedGoalJson = goalsObj.optJSONObject(preferredGoalId)
                        }

                        if (selectedGoalJson == null) {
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
                            if (selectedGoalId != null) {
                                saveSelectedGoalId(context, appWidgetId, selectedGoalId)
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
                        val bannerBitmap = rawBitmap?.let { getRoundedBannerBitmap(it, 42f) }
                        val gradientCardBitmap = createBannerGradientBitmap(activeBanner, rawBitmap)

                        val views = RemoteViews(context.packageName, R.layout.widget_camp)
                        views.setTextViewText(R.id.tvPct, "$pct%")
                        views.setTextViewText(R.id.tvTarget, formatRp(target))
                        views.setTextViewText(R.id.tvPlan, "${formatRp(plan)} $freqLabel")
                        views.setTextViewText(R.id.tvCreatedDate, createdDateText)
                        views.setTextViewText(R.id.tvEstimate, etaText)
                        views.setTextViewText(R.id.btnRefresh, "↻")
                        views.setTextViewText(R.id.btnSwitchGoal, "⇄")

                        views.setImageViewBitmap(R.id.ivCardGradient, gradientCardBitmap)
                        if (bannerBitmap != null) {
                            views.setImageViewBitmap(R.id.ivGoalPhoto, bannerBitmap)
                        }

                        views.setOnClickPendingIntent(R.id.btnRefresh, buildRefreshPendingIntent(context))
                        views.setOnClickPendingIntent(
                            R.id.btnSwitchGoal,
                            buildSwitchGoalPendingIntent(context, appWidgetId)
                        )
                        views.setOnClickPendingIntent(R.id.widgetRoot, buildOpenAppPendingIntent(context))
                        appWidgetManager.updateAppWidget(appWidgetId, views)
                    }
                } catch (_: Exception) {
                    for (appWidgetId in appWidgetIds) {
                        try {
                            val views = RemoteViews(context.packageName, R.layout.widget_camp)
                            views.setTextViewText(R.id.btnRefresh, "↻")
                            views.setTextViewText(R.id.btnSwitchGoal, "⇄")
                            views.setOnClickPendingIntent(R.id.btnRefresh, buildRefreshPendingIntent(context))
                            views.setOnClickPendingIntent(
                                R.id.btnSwitchGoal,
                                buildSwitchGoalPendingIntent(context, appWidgetId)
                            )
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

        private fun createBannerGradientBitmap(bannerId: String, fallbackBitmap: Bitmap?): Bitmap {
            val w = 480
            val h = 380
            val radiusPx = 48f

            val colors: IntArray = when (bannerId) {
                "banner-sakura" -> intArrayOf(
                    Color.parseColor("#FBCFE8"),
                    Color.parseColor("#EC4899")
                )
                "banner-ninja" -> intArrayOf(
                    Color.parseColor("#0F172A"),
                    Color.parseColor("#334155")
                )
                "banner-galaxy" -> intArrayOf(
                    Color.parseColor("#4F46E5"),
                    Color.parseColor("#C026D3")
                )
                "banner-emperor" -> intArrayOf(
                    Color.parseColor("#18181B"),
                    Color.parseColor("#701A75"),
                    Color.parseColor("#B91C1C"),
                    Color.parseColor("#1E3A8A")
                )
                "banner-default" -> intArrayOf(
                    Color.parseColor("#2E2554"),
                    Color.parseColor("#1B1536")
                )
                else -> {
                    val (c1, c2) = fallbackBitmap?.let { extractFallbackColors(it) }
                        ?: (Color.parseColor("#4F46E5") to Color.parseColor("#C026D3"))
                    intArrayOf(c1, c2)
                }
            }

            val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())

            val clipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            canvas.drawRoundRect(rect, radiusPx, radiusPx, clipPaint)

            val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    colors,
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect, gradPaint)
            return output
        }

        private fun extractFallbackColors(bitmap: Bitmap): Pair<Int, Int> {
            val sampleW = 12
            val sampleH = 12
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

            if (count == 0) {
                return Color.parseColor("#4F46E5") to Color.parseColor("#C026D3")
            }

            val hsv = FloatArray(3)
            Color.RGBToHSV((sumR / count).toInt(), (sumG / count).toInt(), (sumB / count).toInt(), hsv)
            val c1 = Color.HSVToColor(floatArrayOf(hsv[0], max(0.45f, min(0.8f, hsv[1])), max(0.45f, min(0.85f, hsv[2]))))
            val c2 = Color.HSVToColor(floatArrayOf((hsv[0] + 35f) % 360f, max(0.45f, min(0.85f, hsv[1])), max(0.35f, min(0.75f, hsv[2]))))
            return c1 to c2
        }

        private fun getRoundedBannerBitmap(source: Bitmap, radiusPx: Float): Bitmap {
            val targetW = 480
            val targetH = 240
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
        val mgr = AppWidgetManager.getInstance(context)
        when (intent.action) {
            ACTION_REFRESH_CAMP -> {
                val ids = mgr.getAppWidgetIds(ComponentName(context, CampWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    for (id in ids) {
                        updateWidgetLoading(context, mgr, id)
                    }
                    fetchAndRenderCamp(context, mgr, ids)
                }
            }
            ACTION_SWITCH_GOAL -> {
                val targetId = intent.getIntExtra(
                    EXTRA_TARGET_WIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID
                )
                if (targetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    updateWidgetLoading(context, mgr, targetId)
                    fetchAndRenderCamp(context, mgr, intArrayOf(targetId), cycleWidgetId = targetId)
                }
            }
        }
    }
}
