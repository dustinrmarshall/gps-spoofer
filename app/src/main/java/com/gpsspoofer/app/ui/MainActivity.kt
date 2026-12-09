package com.gpsspoofer.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.osmdroid.config.Configuration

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
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                val missing by vm.missingSteps.collectAsStateWithLifecycle()
                var showSetup by rememberSaveable { mutableStateOf(false) }
                if (showSetup || missing.any { it != com.gpsspoofer.app.setup.SetupStep.OVERLAY }) {
                    SetupScreen(
                        missing = missing,
                        onRecheck = vm::refreshSetup,
                        onDone = { showSetup = false },
                    )
                } else {
                    MapScreen(vm = vm, onOpenSetup = { showSetup = true })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The user may be returning from a settings screen.
        vm.refreshSetup()
    }
}
