package io.github.domenicogaudioso.mychat

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class WelcomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsBrandPrivacyAndConnectionStatus() {
        compose.setContent {
            MaterialTheme {
                WelcomeScreen()
            }
        }

        compose.onNodeWithContentDescription("Logo Scrivimi").assertIsDisplayed()
        compose.onNodeWithText("Messaggi privati. Solo sui tuoi dispositivi.").assertIsDisplayed()
        compose.onNodeWithText("Preparazione della connessione sicura…").assertIsDisplayed()
        compose.onNodeWithText("Versione di prova").assertIsDisplayed()
    }
}
