package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.CinematicStudioBackground
import com.example.ui.components.GlassEntrance
import com.example.ui.components.GlassLogoHalo
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.GlassMistLavender
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * Splash entry point for Lufash AI. No RAM gate is applied: the app opens on any supported
 * device, since video generation runs on the configured cloud provider rather than on-device RAM.
 */
class SplashActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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
                LaunchedEffect(Unit) {
                    delay(700L)
                    val nextIntent = Intent(this@SplashActivity, MainActivity::class.java).apply {
                        // Preserve launch extras (including App Check debug token when provided).
                        intent?.extras?.let { putExtras(it) }
                    }
                    startActivity(nextIntent)
                    finish()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    CinematicStudioBackground(modifier = Modifier.fillMaxSize())
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassEntrance {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    com.example.ui.components.WaterDropletAccent(
                                        dropletCount = 4,
                                        modifier = Modifier.size(176.dp)
                                    )
                                    GlassLogoHalo(
                                        size = 128.dp,
                                        animatedRing = true
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.ic_studio_emblem),
                                            contentDescription = "Lufash AI Logo",
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(20.dp))
                                Text(
                                    text = "Lufash AI",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "AI Video Creation Studio",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Spacer(modifier = Modifier.height(28.dp))
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = AccentViolet,
                                    trackColor = GlassMistLavender,
                                    strokeWidth = 2.5.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
