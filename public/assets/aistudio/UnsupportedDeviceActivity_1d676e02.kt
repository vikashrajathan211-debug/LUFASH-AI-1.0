// android/app/src/main/java/com/lufash/ai/UnsupportedDeviceActivity.kt
package com.lufash.ai

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/** Shown when the device has under 6 GB RAM. No crash, no silent slow run — a clear message. */
class UnsupportedDeviceActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_unsupported_device)
        // activity_unsupported_device.xml should show:
        // "LUFASH AI needs a phone with 6 GB RAM or more and Android 10 or later
        //  to run smoothly. This device doesn't meet that, so the app can't continue."
    }
}
