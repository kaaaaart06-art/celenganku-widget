package com.rafka.celengankuwidget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

class WidgetGoalPickerActivity : Activity() {

    companion object {
        private const val PREFS_NAME = "celenganku_widget_prefs"
        private const val KEY_PREFIX_GOAL_ID = "widget_goal_id_"
        private const val DB_BASE_URL =
            "https://piggy-bank-together-default-rtdb.asia-southeast1.firebasedatabase.app"

        fun saveSelectedGoalId(context: Context, appWidgetId: Int, goalId: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("$KEY_PREFIX_GOAL_ID$appWidgetId", goalId)
                .apply()
        }

        fun getSelectedGoalId(context: Context, appWidgetId: Int): String? {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString("$KEY_PREFIX_GOAL_ID$appWidgetId", null)
        }
    }

    private data class GoalOption(
        val id: String,
        val name: String,
        val target: Long,
        val collected: Long
    )

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var statusText: TextView
    private lateinit var listContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#110E20"))
            setPadding(24, 36, 24, 24)
        }

        val titleView = TextView(this).apply {
            text = "Pilih Tabungan untuk Widget"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 12)
        }
        root.addView(titleView)

        statusText = TextView(this).apply {
            text = "Memuat daftar tabungan..."
            setTextColor(Color.parseColor("#A49EC4"))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }
        root.addView(statusText)

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView.addView(listContainer)
        root.addView(scrollView)

        setContentView(root)
        loadGoals()
    }

    private fun loadGoals() {
        thread {
            try {
                val goalsStr = httpGet("$DB_BASE_URL/tabungan_solo/goals.json")
                val txStr = httpGet("$DB_BASE_URL/tabungan_solo/transaksi.json")

                val goalsObj = if (!goalsStr.isNullOrBlank() && goalsStr != "null") {
                    JSONObject(goalsStr)
                } else {
                    JSONObject()
                }
                val txObj = if (!txStr.isNullOrBlank() && txStr != "null") {
                    JSONObject(txStr)
                } else {
                    JSONObject()
                }

                val collectedByGoal = HashMap<String, Long>()
                val txKeys = txObj.keys()
                while (txKeys.hasNext()) {
                    val key = txKeys.next()
                    val item = txObj.optJSONObject(key) ?: continue
                    val gId = item.optString("goalId", "")
                    if (gId.isNotBlank()) {
                        collectedByGoal[gId] = (collectedByGoal[gId] ?: 0L) + item.optLong("jumlah", 0L)
                    }
                }

                val options = ArrayList<GoalOption>()
                val goalKeys = goalsObj.keys()
                while (goalKeys.hasNext()) {
                    val id = goalKeys.next()
                    val obj = goalsObj.optJSONObject(id) ?: continue
                    val name = obj.optString("nama", "Tabungan").ifBlank { "Tabungan" }
                    val target = max(1L, obj.optLong("target", 1000000L))
                    val collected = max(0L, collectedByGoal[id] ?: 0L)
                    options.add(GoalOption(id, name, target, collected))
                }

                runOnUiThread {
                    if (options.isEmpty()) {
                        statusText.text = "Belum ada tabungan di mode Solo."
                        val openAppBtn = Button(this).apply {
                            text = "Buka Aplikasi Celenganku"
                            setAllCaps(false)
                            setOnClickListener {
                                startActivity(Intent(this@WidgetGoalPickerActivity, MainActivity::class.java))
                                finish()
                            }
                        }
                        listContainer.addView(openAppBtn)
                    } else {
                        statusText.text = "Ketuk salah satu tabungan yang ingin ditampilkan:"
                        options.forEach { opt ->
                            listContainer.addView(createGoalButton(opt))
                        }
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    statusText.text = "Gagal memuat daftar tabungan. Coba lagi."
                }
            }
        }
    }

    private fun createGoalButton(opt: GoalOption): Button {
        val pct = min(100, ((opt.collected.toDouble() / opt.target.toDouble()) * 100.0).toInt())
        val fmt = NumberFormat.getNumberInstance(Locale("id", "ID"))

        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#221C3E"))
            cornerRadius = 36f
            setStroke(2, Color.parseColor("#6E4EF2"))
        }

        return Button(this).apply {
            text = "${opt.name}  •  Rp${fmt.format(opt.target)} ($pct%)"
            setTextColor(Color.WHITE)
            textSize = 15f
            setAllCaps(false)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            background = bg
            setPadding(36, 32, 36, 32)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 20
            }
            setOnClickListener {
                saveSelectedGoalId(this@WidgetGoalPickerActivity, appWidgetId, opt.id)

                val mgr = AppWidgetManager.getInstance(this@WidgetGoalPickerActivity)
                CampWidgetProvider().onUpdate(
                    this@WidgetGoalPickerActivity,
                    mgr,
                    intArrayOf(appWidgetId)
                )

                val resultValue = Intent().apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                }
                setResult(RESULT_OK, resultValue)
                finish()
            }
        }
    }

    private fun httpGet(urlString: String): String? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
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
}
