// android/app/src/main/java/com/lufash/ai/SplashActivity.kt
package com.lufash.ai

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * LUFASH AI is a local app shell: it runs entirely on the phone's own CPU/GPU via WebView,
 * not on a remote app server. Only network calls it makes are to your configured backend API
 * and the video provider — the UI, rendering and animation all run on-device.
 *
 * Android has no OS-level way to block installation by RAM, so this activity checks the
 * device's total RAM at launch and only lets devices with 6 GB+ proceed. Below that, it shows
 * a plain explanation instead of a slow, broken experience.
 */
class SplashActivity : AppCompatActivity() {

    companion object {
        private const val MIN_RAM_BYTES = 6L * 1024 * 1024 * 1024 // 6 GB
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)

        val target = if (info.totalMem >= MIN_RAM_BYTES) MainActivity::class.java
                     else UnsupportedDeviceActivity::class.java

        window.decorView.postDelayed({
            startActivity(Intent(this, target))
            finish()
        }, 700)
    }
}
