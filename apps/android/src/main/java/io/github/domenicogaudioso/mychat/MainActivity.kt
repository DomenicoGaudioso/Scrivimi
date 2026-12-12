package io.github.domenicogaudioso.mychat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import io.github.domenicogaudioso.mychat.service.MyChatNetworkService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ContextCompat.startForegroundService(this, Intent(this, MyChatNetworkService::class.java))
        setContent {
            MaterialTheme {
                WelcomeScreen()
            }
        }
    }
}

@Preview
@Composable
private fun MyChatPreview() {
    MaterialTheme {
        WelcomeScreen()
    }
}
