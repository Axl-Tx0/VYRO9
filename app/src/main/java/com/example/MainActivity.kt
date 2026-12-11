package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.firebase.configureAppCheck
import com.example.data.local.VyroPreferences
import com.example.data.local.VyroUserSettings
import com.example.ui.VyroAppRoot
import com.example.ui.theme.VYRO9Theme

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        // Initialize Firebase App Check BEFORE Firebase AI / Firestore usage
        configureAppCheck(this, intent)

        setContent {
            val preferences = remember { VyroPreferences(applicationContext) }
            val userSettings by preferences.settingsFlow.collectAsStateWithLifecycle(
                initialValue = VyroUserSettings()
            )
            val windowSizeClass = calculateWindowSizeClass(this)

            VYRO9Theme(themeType = userSettings.theme) {
                VyroAppRoot(
                    preferences = preferences,
                    widthSizeClass = windowSizeClass.widthSizeClass
                )
            }
        }
    }
}
