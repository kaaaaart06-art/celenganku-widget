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

class MainActivity : Activity() {

    companion object {
        private const val REQUEST_FILE_CHOOSER = 201
    }

    private val webAppUrl = "https://kaaaaart06-art.github.io/piggy-bank-together/"
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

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
                        startActivityForResult(chooserIntent, REQUEST_FILE_CHOOSER)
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

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_FILE_CHOOSER) {
            val callback = filePathCallback ?: return
            val results: Array<Uri>? = if (resultCode == RESULT_OK && data != null) {
                when {
                    data.clipData != null -> {
                        val count = data.clipData!!.itemCount
                        Array(count) { idx -> data.clipData!!.getItemAt(idx).uri }
                    }
                    data.data != null -> arrayOf(data.data!!)
                    else -> null
                }
            } else {
                null
            }
            callback.onReceiveValue(results)
            filePathCallback = null
        }
    }

    override fun onResume() {
        super.onResume()
        requestCampWidgetRefresh()
    }

    private fun requestCampWidgetRefresh() {
        try {
            val mgr = AppWidgetManager.getInstance(this)
            val ids = mgr.getAppWidgetIds(ComponentName(this, CampWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val intent = Intent(this, CampWidgetProvider::class.java).apply {
                    action = CampWidgetProvider.ACTION_REFRESH_CAMP
                }
                sendBroadcast(intent)
            }
        } catch (_: Exception) {
        }
    }
}
