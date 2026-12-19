// android/app/src/main/java/com/lufash/ai/SplashActivity.kt
package com.lufash.ai

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * LUFASH AI is a local app shell: it runs entirely on the phone's own CPU/GPU via WebView,
 * not on a remote app server. Only network calls it makes are to your configured backend API
 * and the video provider — the UI, rendering and animation all run on-device.
 *
 * No RAM check: this opens on any Android 10+ device, whatever its RAM. On low-RAM phones,
 * generation itself will still depend on your chosen video provider's own response time —
 * that part runs in the cloud, not on the device, so it isn't affected by the phone's RAM.
 */
class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        window.decorView.postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }, 700)
    }
}
