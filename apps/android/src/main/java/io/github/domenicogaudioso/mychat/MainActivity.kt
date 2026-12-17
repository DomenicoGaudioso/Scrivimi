package io.github.domenicogaudioso.mychat

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import io.github.domenicogaudioso.mychat.chat.NodeChatScreen
import io.github.domenicogaudioso.mychat.chat.NodeRuntime
import io.github.domenicogaudioso.mychat.service.MessageNotifier
import io.github.domenicogaudioso.mychat.service.MyChatNetworkService
import io.github.domenicogaudioso.mychat.update.AppUpdater

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { askBatteryExemption() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MessageNotifier.createChannels(this)
        MyChatNetworkService.ensureRunning(this)
        NodeRuntime.start(applicationContext)
        handleIntent(intent)
        setContent {
            MyChatTheme {
                NodeChatScreen()
            }
        }
        if (savedInstanceState == null) askNotificationPermission()
    }

    override fun onStart() {
        super.onStart()
        NodeRuntime.appInForeground = true
        AppUpdater.checkInBackground(this)
    }

    override fun onStop() {
        NodeRuntime.appInForeground = false
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            askBatteryExemption()
        }
    }

    /**
     * Senza esenzione, Doze sospende la rete dopo pochi minuti a schermo spento e i
     * messaggi P2P non arrivano. Lo chiediamo una sola volta; l'utente può cambiarlo nelle impostazioni.
     */
    @SuppressLint("BatteryLife")
    private fun askBatteryExemption() {
        val prefs = getSharedPreferences("scrivimi_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("battery_asked", false)) return
        val power = getSystemService(PowerManager::class.java)
        if (power.isIgnoringBatteryOptimizations(packageName)) return
        prefs.edit().putBoolean("battery_asked", true).apply()
        runCatching {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
            )
        }
    }

    private fun handleIntent(intent: Intent) {
        intent.getStringExtra(MessageNotifier.EXTRA_OPEN_CHAT)?.let { deviceId ->
            intent.removeExtra(MessageNotifier.EXTRA_OPEN_CHAT)
            lifecycleScope.launch {
                NodeRuntime.state.first { it.ready }
                NodeRuntime.selectContact(deviceId)
            }
            return
        }
        handleInvite(intent)
    }

    private fun handleInvite(intent: Intent) {
        val uri = intent.data
        val code = when {
            uri?.scheme == "scrivimi" && uri.host == "contact" -> uri.getQueryParameter("data")
            uri?.scheme == "https" && uri.host == "domenicogaudioso.github.io" ->
                uri.fragment?.let { it.substringAfter("data=", it).takeIf(String::isNotBlank) }
            else -> null
        } ?: intent.getStringExtra("contact_code") ?: return
        lifecycleScope.launch {
            NodeRuntime.state.first { it.ready }
            NodeRuntime.importContact(code)
        }
    }
}

@Preview
@Composable
private fun MyChatPreview() {
    MyChatTheme {
        NodeChatScreen()
    }
}
