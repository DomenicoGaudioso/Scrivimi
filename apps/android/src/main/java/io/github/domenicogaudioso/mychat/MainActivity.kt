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
        handleTestMessage(intent)
        handleInvite(intent)
        setContent {
            MyChatTheme {
                NodeChatScreen()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTestMessage(intent)
        handleInvite(intent)
    }

    private fun handleInvite(intent: Intent) {
        val code = intent.data?.takeIf { it.scheme == "scrivimi" && it.host == "contact" }
            ?.getQueryParameter("data")
            ?: intent.getStringExtra("contact_code")
            ?: return
        lifecycleScope.launch {
            NodeRuntime.state.first { it.ready }
            NodeRuntime.importContact(code)
        }
    }

    private fun handleTestMessage(intent: Intent) {
        val text = intent.getStringExtra("test_message")
        val contact = intent.getStringExtra("test_contact")
        if (text == null && contact == null) return
        lifecycleScope.launch {
            NodeRuntime.state.first { it.ready }
            if (text == null) NodeRuntime.selectTest(contact!!) else NodeRuntime.sendTest(contact, text)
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
