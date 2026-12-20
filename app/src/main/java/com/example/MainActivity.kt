package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.data.firebase.configureAppCheck
import com.example.data.notifications.RenderNotificationHelper
import com.example.ui.navigation.AppNavigation
import com.example.ui.theme.GlassPearlBase
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private val pendingOpenJobId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)
        pendingOpenJobId.value = intent?.getStringExtra(RenderNotificationHelper.EXTRA_OPEN_JOB_ID)
            ?.takeIf { it.isNotBlank() }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.Transparent.toArgb(),
                Color.Transparent.toArgb()
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.Transparent.toArgb(),
                Color.Transparent.toArgb()
            )
        )

        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = GlassPearlBase
                ) {
                    AppNavigation(
                        pendingOpenJobId = pendingOpenJobId.value,
                        onOpenJobHandled = { pendingOpenJobId.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val jobId = intent.getStringExtra(RenderNotificationHelper.EXTRA_OPEN_JOB_ID)
        if (!jobId.isNullOrBlank()) {
            pendingOpenJobId.value = jobId
        }
    }
}
