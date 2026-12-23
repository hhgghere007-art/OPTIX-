package com.nexora.optix

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OptixTheme { Box(Modifier.fillMaxSize()) { PermissionGate() } }
        }
    }
}

@Composable
private fun Screens() {
    val context = LocalContext.current
    val settings = remember { Settings(context) }
    val holder = rememberSaveableStateHolder()
    var screen by rememberSaveable { mutableStateOf("camera") }
    val back = { screen = "camera" }
    BackHandler(screen != "camera", back)
    CompositionLocalProvider(LocalGlass provides settings.glass) {
    when (screen) {
        "gallery" -> GalleryScreen(back)
        "vision" -> VisionScreen(settings.front, back)
        "pose" -> PoseScreen(back)
        "settings" -> SettingsScreen(settings) { holder.removeState("camera"); back() }
        else -> holder.SaveableStateProvider("camera") { CameraScreen(settings) { screen = it } }
    }
    }
    // Returning from settings, including with the system back button, applies the new defaults.
    LaunchedEffect(screen) { if (screen == "settings") holder.removeState("camera") }
}

@Composable
private fun BoxScope.PermissionGate() {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (granted) Screens() else Column(
        Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Camera access is needed to take photos.", color = Color.White)
        Button(onClick = { request.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
        Text("If nothing happens, enable it in system settings.", color = Color.Gray)
    }
}
