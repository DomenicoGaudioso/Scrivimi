package io.github.domenicogaudioso.mychat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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