package com.unh.fitnesstracker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.unh.fitnesstracker.ui.navigation.AppNavHost
import com.unh.fitnesstracker.ui.theme.FitnessTrackerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleStartExtra(intent)
        val container = (application as FitnessApp).container
        setContent {
            FitnessTrackerTheme {
                AppNavHost(container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleStartExtra(intent)
    }

    private fun handleStartExtra(intent: Intent?) {
        val templateId = intent?.getStringExtra(EXTRA_START_TEMPLATE).orEmpty()
        if (templateId.isNotEmpty()) {
            (application as FitnessApp).container.pendingStartTemplateId.value = templateId
        }
    }

    companion object {
        const val EXTRA_START_TEMPLATE = "start_template"
    }
}
