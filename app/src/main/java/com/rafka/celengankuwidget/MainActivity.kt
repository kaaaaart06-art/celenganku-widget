package com.rafka.celengankuwidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val webAppUrl = "https://kaaaaart06-art.github.io/piggy-bank-together/"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = WebViewClient()
            loadUrl(webAppUrl)
        }

        setContentView(webView)
        requestCampWidgetRefresh()
    }

    override fun onResume() {
        super.onResume()
        requestCampWidgetRefresh()
    }

    private fun requestCampWidgetRefresh() {
        val mgr = AppWidgetManager.getInstance(this)
        val ids = mgr.getAppWidgetIds(ComponentName(this, CampWidgetProvider::class.java))
        if (ids.isNotEmpty()) {
            val intent = Intent(this, CampWidgetProvider::class.java).apply {
                action = CampWidgetProvider.ACTION_REFRESH_CAMP
            }
            sendBroadcast(intent)
        }
    }
}
