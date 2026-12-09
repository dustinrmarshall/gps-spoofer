package com.gpsspoofer.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

@Suppress("DEPRECATION")
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, onOpenSetup: () -> Unit) {
    BackHandler(onBack = onBack)
    val s by vm.settings.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back") }
                Text("Settings", style = MaterialTheme.typography.headlineSmall)
            }

            Section("Movement")
            Toggle("Realistic GPS jitter", "The reported point wanders a few metres, like a real receiver.", s.jitter) {
                vm.updateSettings { st -> st.copy(jitter = it) }
            }
            Toggle("Smooth speed changes", "Speed up and slow down gradually instead of instantly.", s.smoothSpeed) {
                vm.updateSettings { st -> st.copy(smoothSpeed = it) }
            }
            Toggle("Teleport cooldown timer", "After a long jump, show how long a real trip would take.", s.showCooldown) {
                vm.updateSettings { st -> st.copy(showCooldown = it) }
            }

            Section("Joystick")
            Toggle("Auto-walk", "Let go and keep walking in the same direction. Tap the stick to stop.", s.autoWalk) {
                vm.updateSettings { st -> st.copy(autoWalk = it) }
            }
            Toggle("Compact joystick", "Hide the speed bar. Hold the stick still for a moment, then drag to move it.", s.compactJoystick) {
                vm.updateSettings { st -> st.copy(compactJoystick = it) }
            }
            Text("Size: ${s.joystickSizeDp} dp", Modifier.padding(top = 8.dp))
            Slider(
                value = s.joystickSizeDp.toFloat(), valueRange = 80f..260f,
                onValueChange = { v -> vm.updateSettings { it.copy(joystickSizeDp = v.roundToInt()) } },
            )
            Text("Opacity: ${(s.joystickOpacity * 100).roundToInt()}%")
            Slider(
                value = s.joystickOpacity, valueRange = 0.3f..1f,
                onValueChange = { v -> vm.updateSettings { it.copy(joystickOpacity = v) } },
            )

            Section("Reliability")
            Toggle(
                "Resume after restart",
                "If Android kills the app while spoofing, pick up where it left off.",
                s.resumeAfterRestart,
            ) { vm.updateSettings { st -> st.copy(resumeAfterRestart = it) } }
            Text(
                "Tip: set battery usage for GPS Spoofer to Unrestricted so Android doesn't stop it.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            OutlinedButton(onClick = onOpenSetup, modifier = Modifier.padding(vertical = 8.dp)) {
                Text("Open setup checklist")
            }
            Text(
                "Add the GPS Spoofer tile to Quick Settings to start and stop without opening the app.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun Toggle(title: String, help: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(help, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
