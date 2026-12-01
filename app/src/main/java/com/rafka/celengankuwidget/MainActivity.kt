package com.rafka.celengankuwidget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val webAppUrl = "https://kaaaaart06-art.github.io/piggy-bank-together/"
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = filePathCallback ?: return@registerForActivityResult
            val results: Array<Uri>? = if (result.resultCode == Activity.RESULT_OK) {
                val dataIntent = result.data
                when {
                    dataIntent?.clipData != null -> {
                        val count = dataIntent.clipData!!.itemCount
                        Array(count) { idx -> dataIntent.clipData!!.getItemAt(idx).uri }
                    }
                    dataIntent?.data != null -> arrayOf(dataIntent.data!!)
                    else -> null
                }
            } else {
                null
            }
            callback.onReceiveValue(results)
            filePathCallback = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    this@MainActivity.filePathCallback?.onReceiveValue(null)
                    this@MainActivity.filePathCallback = filePathCallback

                    val chooserIntent = try {
                        fileChooserParams?.createIntent()
                    } catch (_: Exception) {
                        null
                    } ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }

                    return try {
                        fileChooserLauncher.launch(chooserIntent)
                        true
                    } catch (_: Exception) {
                        this@MainActivity.filePathCallback?.onReceiveValue(null)
                        this@MainActivity.filePathCallback = null
                        false
                    }
                }
            }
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
