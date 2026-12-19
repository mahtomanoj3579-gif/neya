package com.neya.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Speaker.init(this)
        UpdateChecker.load(this)
        if (Prefs.onboarded(this)) startAlertService(this)
        val live = intent?.getBooleanExtra("live", false) == true
        setContent { NeyaApp(autoLive = live) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("live", false)) LiveController.start(this)
    }
}

@Composable
fun NeyaApp(autoLive: Boolean) {
    val ctx = LocalContext.current
    var route by remember { mutableStateOf("splash") }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) UpdateChecker.refresh(ctx)
        }
        lifecycle.addObserver(o)
        onDispose { lifecycle.removeObserver(o) }
    }

    // app khula ho tab bhi 25 Dec (IST) paar hote hi lock lag jaye
    LaunchedEffect(Unit) {
        while (true) {
            if (!UpdateState.locked) UpdateChecker.refresh(ctx)
            kotlinx.coroutines.delay(20000)
        }
    }

    LaunchedEffect(route) {
        if (autoLive && route == "home") LiveController.start(ctx)
    }

    Box(Modifier.fillMaxSize()) {
        when (route) {
            "splash" -> SplashScreen { route = if (Prefs.onboarded(ctx)) "home" else "intro" }
            "intro" -> IntroScreen { route = "key" }
            "key" -> KeyScreen { route = "perms" }
            "perms" -> PermScreen {
                Prefs.setOnboarded(ctx, true)
                startAlertService(ctx)
                route = "welcome"
            }
            "welcome" -> WelcomeScreen { route = "home" }
            else -> MainShell(route) { route = it }
        }
        if (UpdateState.locked) UpdateLockScreen()
    }
}
