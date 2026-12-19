package com.gymfit.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymfit.app.core.Notifications
import com.gymfit.app.data.settings.AppSettings
import com.gymfit.app.ui.GymFitApp
import com.gymfit.app.ui.theme.GymFitTheme
import com.gymfit.app.update.UpdateIntents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /** Set by notification taps; consumed by the navigation host. */
    private val openUpdateRequest = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as GymFitApplication).container
        if (savedInstanceState == null) {
            handleIntent(intent)
            container.updater.onFreshLaunch()
        }

        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val s = settings ?: return@setContent
            CompositionLocalProvider(LocalAppContainer provides container) {
                GymFitTheme(themeMode = s.theme) {
                    NotificationPermissionOnce(s)
                    GymFitApp(openUpdateRequest)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val updater = (application as GymFitApplication).container.updater
        when (intent.action) {
            UpdateIntents.ACTION_OPEN_UPDATE -> openUpdateRequest.value = true
            UpdateIntents.ACTION_INSTALL_UPDATE -> {
                updater.install()
                openUpdateRequest.value = true
            }
        }
    }
}

/** A browser return link can only bring GymFit forward. Never forward its data or extras. */
class OpenRouterReturnActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }
}

/** Android 13+: ask once for notification permission so update alerts can be shown. */
@Composable
private fun NotificationPermissionOnce(settings: AppSettings) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        container.appScope.launch { container.settings.update { it.copy(notificationPermissionAsked = true) } }
    }
    LaunchedEffect(Unit) {
        if (!settings.notificationPermissionAsked && container.updater.supported && !Notifications.canPost(context)) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
