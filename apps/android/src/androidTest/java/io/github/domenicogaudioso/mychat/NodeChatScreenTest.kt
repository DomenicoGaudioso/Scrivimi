package io.github.domenicogaudioso.mychat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.domenicogaudioso.mychat.chat.NodeChatContent
import io.github.domenicogaudioso.mychat.chat.NodeContact
import io.github.domenicogaudioso.mychat.chat.NodeUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NodeChatScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun contactSearchFiltersOnlyMatchingLocalContacts() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(
                        profile = "Io",
                        ready = true,
                        contacts = 2,
                        contactList = listOf(
                            NodeContact("alice-id", "Alice"),
                            NodeContact("bob-id", "Bob"),
                        ),
                    ),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithText("Cerca contatti").performTextInput("Ali")

        compose.onNodeWithText("Alice").assertIsDisplayed()
        compose.onNodeWithText("Bob").assertDoesNotExist()
    }

    @Test
    fun inAppKeyboardWritesSearchAndBackspaceClearsIt() {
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
    fun selectedEmojiIsInsertedAndSent() {
        var sent = ""
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true),
                    onSend = { sent = it },
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithContentDescription("Allega").performClick()
        compose.onNodeWithText("Emoji").performClick()
        compose.onNodeWithText("😀").performClick()
        compose.onNodeWithTag("message_input").assertTextEquals("😀")
        compose.onNodeWithContentDescription("Invia messaggio").performClick()

        assertEquals("😀", sent)
    }
}
