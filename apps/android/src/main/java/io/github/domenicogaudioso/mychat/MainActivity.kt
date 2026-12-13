package io.github.domenicogaudioso.mychat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import io.github.domenicogaudioso.mychat.chat.NodeChatScreen
import io.github.domenicogaudioso.mychat.chat.NodeRuntime
import io.github.domenicogaudioso.mychat.service.MyChatNetworkService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ContextCompat.startForegroundService(this, Intent(this, MyChatNetworkService::class.java))
        NodeRuntime.start(applicationContext)
        handleInvite(intent)
        setContent {
            MyChatTheme {
                NodeChatScreen()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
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
