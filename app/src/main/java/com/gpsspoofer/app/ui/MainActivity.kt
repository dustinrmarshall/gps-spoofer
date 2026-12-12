package com.gpsspoofer.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gpsspoofer.app.setup.SetupStep
import org.osmdroid.config.Configuration

private enum class Screen { MAP, SETUP, PLACES, SETTINGS }

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().apply {
            load(applicationContext, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = packageName
        }
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            val colors = when {
                // Match the phone's wallpaper colours on Android 12+.
                android.os.Build.VERSION.SDK_INT >= 31 ->
                    if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = colors) {
                val missing by vm.missingSteps.collectAsStateWithLifecycle()
                var screen by rememberSaveable { mutableStateOf(Screen.MAP) }
                val blocked = missing.any { it != SetupStep.OVERLAY && it != SetupStep.DEVELOPER_OPTIONS }
                when {
                    screen == Screen.SETUP || blocked -> SetupScreen(
                        missing = missing,
                        onRecheck = vm::refreshSetup,
                        onDone = { screen = Screen.MAP },
                    )
                    screen == Screen.PLACES -> PlacesScreen(vm, onBack = { screen = Screen.MAP })
                    screen == Screen.SETTINGS -> SettingsScreen(
                        vm,
                        onBack = { screen = Screen.MAP },
                        onOpenSetup = { screen = Screen.SETUP },
                    )
                    else -> MapScreen(
                        vm = vm,
                        onOpenSetup = { screen = Screen.SETUP },
                        onOpenPlaces = { screen = Screen.PLACES },
                        onOpenSettings = { screen = Screen.SETTINGS },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Other phones can only find this one while the app is on screen.
        vm.setShareReceiving(true)
    }

    override fun onStop() {
        vm.setShareReceiving(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // The user may be returning from a settings screen.
        vm.refreshSetup()
    }
}
