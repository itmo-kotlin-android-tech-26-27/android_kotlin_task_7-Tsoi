package com.example.task_3

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.example.task_3.ui.navigation.SportsAnalyticsApp
import com.example.task_3.ui.theme.SportsAnalyticsTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val requestedSchedule = mutableStateOf<String?>(null)

    private fun consumeIntent(intent: Intent) {
        requestedSchedule.value =
            intent.data
                ?.takeIf { it.scheme == "training" && it.authority == "schedule" }
                ?.lastPathSegment
        intent.data = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consumeIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) consumeIntent(intent)
        enableEdgeToEdge(
            statusBarStyle =
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ),
            navigationBarStyle =
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ),
        )
        setContent {
            SportsAnalyticsTheme {
                SportsAnalyticsApp(
                    requestedSchedule = requestedSchedule.value,
                    onConsumed = { requestedSchedule.value = null },
                )
            }
        }
    }
}
