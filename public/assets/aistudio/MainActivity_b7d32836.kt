// android/app/src/main/java/com/lufash/ai/MainActivity.kt
package com.lufash.ai

import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity

/**
 * Runs lufash-ai.html entirely on-device: the WebView engine is the phone's own system
 * component (not a remote server render), so all UI work happens on the device's processor.
 * Place lufash-ai.html in android/app/src/main/assets/ before building.
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val webView = WebView(this)
        setContentView(webView)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.webViewClient = WebViewClient()
        webView.loadUrl("file:///android_asset/lufash-ai.html")
    }

    override fun onBackPressed() {
        // Let the in-app screens handle back where relevant; otherwise default behaviour.
        super.onBackPressed()
    }
}
