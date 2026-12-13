package io.github.domenicogaudioso.mychat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.domenicogaudioso.mychat.chat.NodeChatContent
import io.github.domenicogaudioso.mychat.chat.NodeMessage
import io.github.domenicogaudioso.mychat.chat.NodeUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NodeChatKeyboardRobolectricTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun inAppKeyboardWritesSearchAndCancClearsIt() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("search_input").performClick()
        compose.onNodeWithText("a").performClick()
        compose.onNodeWithTag("search_value", useUnmergedTree = true).assertTextEquals("a")

        compose.onNodeWithText("⌫").performClick()
        compose.onNodeWithTag("search_value", useUnmergedTree = true).assertTextEquals("Cerca contatti")
    }

    @Test
    fun inAppKeyboardWritesIntoMessageComposer() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("message_input").performClick()
        compose.onNodeWithText("a").performClick()
        compose.onNodeWithTag("message_input").assertTextEquals("a")
    }

    @Test
    fun inAppKeyboardPastesClipboardTextIntoSearch() {
        val clipboard = RuntimeEnvironment.getApplication()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("test", "testo incollato"))
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("search_input").performClick()
        compose.onNodeWithText("Incolla").performClick()
        compose.onNodeWithTag("search_value", useUnmergedTree = true).assertTextEquals("testo incollato")
    }

    @Test
    fun longMessageExpandsTheComposer() {
        val clipboard = RuntimeEnvironment.getApplication()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("test", "testo lungo ".repeat(100)))
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("message_input").performClick()
        compose.onNodeWithText("Incolla").performClick()
        compose.onNodeWithTag("message_input").assertHeightIsAtLeast(100.dp)
    }

    @Test
    fun inviteDialogShowsQrCodeAndShareAction() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true),
                    onSend = {},
                    onCreateInvite = { "A".repeat(1200) },
                    onShareInvite = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithContentDescription("Allega").performClick()
        compose.onNodeWithText("Il mio invito").performClick()
        compose.onNodeWithContentDescription("QR code invito Scrivimi").assertIsDisplayed()
        compose.onNodeWithText("Condividi link").assertIsDisplayed()
    }

    @Test
    fun messageMenuOffersCopyAndDelete() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(
                        profile = "Io",
                        ready = true,
                        messages = listOf(NodeMessage("1", "Io", "testo da copiare", true)),
                    ),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("message_menu").performClick()
        compose.onNodeWithText("Copia testo").assertIsDisplayed()
        compose.onNodeWithText("Elimina").assertIsDisplayed()
    }
}