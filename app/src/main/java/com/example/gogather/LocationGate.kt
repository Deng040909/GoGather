package com.example.gogather

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

private fun hasLocationPermission(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun openAppSettings(ctx: Context) {
    ctx.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
    )
}

@Composable
fun LocationGate(onGranted: () -> Unit, content: @Composable (Boolean, () -> Unit) -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(hasLocationPermission(ctx)) }
    var skipped by remember { mutableStateOf(false) }
    var denials by remember { mutableIntStateOf(0) }
    // null = not asked yet this launch, true = person said use my location, false = "Not now"
    var choice by rememberSaveable { mutableStateOf<Boolean?>(null) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        granted = result.values.any { it }
        if (granted) choice = true else { denials++; skipped = true }
    }
    val ask = {
        launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    LaunchedEffect(Unit) { if (!granted) ask() }
    // After two refusals Android stops showing the popup, so send people to Settings.
    val enable = { if (denials >= 2) openAppSettings(ctx) else ask() }

    // Re-check when the person comes back from Settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val now = hasLocationPermission(ctx)
        if (now && !granted) choice = true
        granted = now
    }
    LaunchedEffect(granted, choice) { if (granted && choice == true) onGranted() }

    when {
        granted && choice == true -> content(true, {})
        granted && choice == null -> {
            content(false, {})
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Use your location?") },
                text = { Text("GoGather uses your current location to show events near you and how far away they are.") },
                confirmButton = { TextButton(onClick = { choice = true }) { Text("Use my location") } },
                dismissButton = { TextButton(onClick = { choice = false }) { Text("Not now") } }
            )
        }
        granted -> content(false, { choice = true })
        !skipped -> WelcomeScreen(onAllow = { ask() }, onSkip = { skipped = true })
        else -> content(false, enable)
    }
}

@Composable
fun WelcomeScreen(onAllow: () -> Unit, onSkip: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("📍", style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(16.dp))
        Text("Find events near you", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "GoGather uses your location to show gatherings close to you and how far away they are. Your location stays on your phone.",
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAllow, Modifier.fillMaxWidth()) { Text("Allow location") }
        TextButton(onClick = onSkip) { Text("Not now") }
    }
}

@Composable
fun LocationBanner(onEnable: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Location is off, so distances aren't accurate.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onEnable) { Text("Turn on") }
        }
    }
}