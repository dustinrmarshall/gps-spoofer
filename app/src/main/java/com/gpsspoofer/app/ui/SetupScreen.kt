package com.gpsspoofer.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gpsspoofer.app.setup.SetupChecks
import com.gpsspoofer.app.setup.SetupStep

@Composable
fun SetupScreen(missing: List<SetupStep>, onRecheck: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { onRecheck() }

    fun fix(step: SetupStep) {
        when (step) {
            SetupStep.LOCATION_PERMISSION -> permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
            SetupStep.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) {
                permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
            else -> SetupChecks.settingsIntent(context, step)?.let {
                runCatching { context.startActivity(it) }
            }
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Set up GPS Spoofer", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Android only lets the app chosen in Developer options feed fake locations. " +
                    "Finish these steps in order, then come back here.",
                style = MaterialTheme.typography.bodyMedium,
            )
            SetupStep.entries.forEach { step ->
                val done = step !in missing
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (done) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                            contentDescription = if (done) "Done" else "To do",
                            tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                step.title + if (step == SetupStep.OVERLAY) " (optional)" else "",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(step.help, style = MaterialTheme.typography.bodySmall)
                        }
                        if (!done) {
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(onClick = { fix(step) }) { Text("Fix") }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onRecheck) { Text("Check again") }
                Button(
                    onClick = onDone,
                    enabled = missing.all { it == SetupStep.OVERLAY || it == SetupStep.DEVELOPER_OPTIONS },
                ) { Text("Continue") }
            }
        }
    }
}
