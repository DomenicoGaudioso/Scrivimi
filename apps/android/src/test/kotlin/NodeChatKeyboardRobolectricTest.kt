package io.github.domenicogaudioso.mychat

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import io.github.domenicogaudioso.mychat.chat.LinkedComputer
import io.github.domenicogaudioso.mychat.chat.NodeChatContent
import io.github.domenicogaudioso.mychat.chat.NodeMessage
import io.github.domenicogaudioso.mychat.chat.NodeThread
import io.github.domenicogaudioso.mychat.chat.NodeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import io.github.domenicogaudioso.mychat.update.ReleaseInfo
import io.github.domenicogaudioso.mychat.update.UpdateUiState
import io.github.domenicogaudioso.mychat.link.ChatTime
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import io.github.domenicogaudioso.mychat.chat.QuotedMessage
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeLeft
import org.junit.Test
import androidx.compose.ui.test.longClick
import io.github.domenicogaudioso.mychat.chat.Reaction
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NodeChatKeyboardRobolectricTest {
    @get:Rule
    val compose = createComposeRule()

    private val threads = listOf(
        NodeThread("alice-id", "Alice", "conv-a", lastText = "ciao", lastTime = 2L),
        NodeThread("bob-id", "Bob", "conv-b", lastText = "a dopo", lastTime = 1L),
    )

    private fun chatState(messages: List<NodeMessage> = emptyList()) = NodeUiState(
        profile = "Io",
        ready = true,
        threads = threads,
        selectedContactId = "bob-id",
        messages = messages,
    )

    @Test
    fun chatListSearchFiltersThreads() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true, threads = threads),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("thread_Alice").assertIsDisplayed()
        compose.onNodeWithTag("thread_Bob").assertIsDisplayed()
        compose.onNodeWithTag("search_input").performTextInput("ali")
        compose.onNodeWithTag("thread_Alice").assertIsDisplayed()
        compose.onNodeWithTag("thread_Bob").assertDoesNotExist()
    }

    @Test
    fun composerAcceptsTextAndSendsIt() {
        var sent: String? = null
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = chatState(),
                    onSend = { sent = it },
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("message_input").performTextInput("ciao 😀")
        compose.onNodeWithTag("message_input").assertTextEquals("ciao 😀")
        compose.onNodeWithContentDescription("Invia messaggio").performClick()
        assertEquals("ciao 😀", sent)
    }

    @Test
    fun longMessageExpandsTheComposer() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = chatState(),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("message_input").performTextInput("testo lungo ".repeat(100))
        compose.onNodeWithTag("message_input").assertHeightIsAtLeast(100.dp)
    }

    @Test
    fun emojiPanelAppendsEmojiToDraft() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = chatState(),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("emoji_button").performClick()
        compose.onNodeWithTag("emoji_item_😀").performClick()
        compose.onNodeWithTag("message_input").assertTextEquals("😀")
    }

    @Test
    fun newContactDialogOffersQrScanInviteAndPaste() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("new_contact_button").performClick()
        compose.onNodeWithText("Scansiona QR").assertIsDisplayed()
        compose.onNodeWithText("Mostra il mio QR").assertIsDisplayed()
        compose.onNodeWithText("Incolla codice invito").assertIsDisplayed()
        compose.onNodeWithText("Sincronizza rubrica").assertIsDisplayed()
    }

    @Test
    fun inviteDialogShowsQrCodeAndShareAction() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true),
                    onSend = {},
                    onCreateInvite = { "A".repeat(600) },
                    onShareInvite = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("new_contact_button").performClick()
        compose.onNodeWithText("Mostra il mio QR").performClick()
        compose.onNodeWithContentDescription("QR code invito chatBox").assertIsDisplayed()
        compose.onNodeWithText("Condividi link").assertIsDisplayed()
    }

    @Test
    fun messageMenuOffersCopyAndDelete() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = chatState(listOf(NodeMessage("1", "Io", "testo da copiare", true))),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("message_menu").performClick()
        compose.onNodeWithText("Copia testo").assertIsDisplayed()
        compose.onNodeWithText("Elimina").assertIsDisplayed()
    }

    @Test
    fun backButtonReturnsToChatList() {
        var backCalled = false
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = chatState(),
                    onSend = {},
                    onBack = { backCalled = true },
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("back_button").performClick()
        assertTrue(backCalled)
    }

    @Test
    fun computersDialogListsLinkedComputersAndOffersLinkAndUnlink() {
        var linkRequested = false
        var unlinked: String? = null
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(
                        profile = "Io",
                        ready = true,
                        threads = threads,
                        linkedComputers = listOf(LinkedComputer("pc-1", "PC ufficio · Windows", 1L, connected = true)),
                        linkMessage = "PC ufficio collegato",
                    ),
                    onSend = {},
                    onLinkComputer = { linkRequested = true },
                    onUnlinkComputer = { unlinked = it },
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("computers_button").performClick()
        compose.onNodeWithText("Computer collegati").assertIsDisplayed()
        compose.onNodeWithText("PC ufficio · Windows").assertIsDisplayed()
        compose.onNodeWithText("Connesso ora").assertIsDisplayed()
        compose.onNodeWithText("PC ufficio collegato").assertIsDisplayed()
        compose.onNodeWithTag("link_computer_button").performClick()
        assertTrue(linkRequested)
        compose.onNodeWithText("Scollega").performClick()
        assertEquals("pc-1", unlinked)
    }

    @Test
    fun updateBannerOpensDialogAndStartsInstall() {
        var installRequested = false
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true, threads = threads),
                    onSend = {},
                    update = UpdateUiState(
                        currentVersion = "0.4.0",
                        available = ReleaseInfo("0.4.1", "https://e/apk", 50L * 1024 * 1024, "Notifiche migliori", "https://e/page"),
                    ),
                    onInstallUpdate = { installRequested = true },
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithText("È disponibile chatBox 0.4.1").assertIsDisplayed()
        compose.onNodeWithTag("update_banner").performClick()
        compose.onNodeWithText("Nuova versione 0.4.1").assertIsDisplayed()
        compose.onNodeWithText("Versione installata: 0.4.0").assertIsDisplayed()
        compose.onNodeWithText("Download: 50 MB").assertIsDisplayed()
        compose.onNodeWithTag("install_update_button").performClick()
        assertTrue(installRequested)
    }

    @Test
    fun messagesShowTimeDeliveryAndDaySeparators() {
        val now = System.currentTimeMillis()
        // Le 21:47 di ieri: un orario diverso da quello dei messaggi di oggi.
        val yesterday = java.time.LocalDate.now().minusDays(1).atTime(21, 47)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = chatState(
                        listOf(
                            NodeMessage("1", "Anna", "ciao ieri", false, time = yesterday),
                            NodeMessage("2", "Io", "ciao oggi", true, time = now),
                            NodeMessage("3", "Io", "in viaggio", true, time = now, pending = true),
                        ),
                    ),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithText("Ieri").assertIsDisplayed()
        compose.onNodeWithText("Oggi").assertIsDisplayed()
        compose.onAllNodesWithText(ChatTime.clock(now)).assertCountEquals(2)
        compose.onNodeWithContentDescription("Consegnato").assertIsDisplayed()
        compose.onNodeWithContentDescription("In attesa di consegna").assertIsDisplayed()
    }

    @Test
    fun swipingAMessageRepliesWithQuote() {
        var sentReply: Pair<String, String>? = null
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = chatState(
                        listOf(
                            NodeMessage("1", "Bob", "Domani alle 10?", false, time = System.currentTimeMillis()),
                            NodeMessage(
                                "2", "Io", "Va bene", true, time = System.currentTimeMillis(),
                                replyTo = QuotedMessage("1", "Bob", "Domani alle 10?", false),
                            ),
                        ),
                    ),
                    onSend = {},
                    onSendReply = { text, id -> sentReply = text to id },
                    backgroundAnimated = false,
                )
            }
        }

        // La risposta già inviata mostra la citazione.
        compose.onNodeWithTag("quote_block").assertIsDisplayed()

        // Scorrendo il messaggio di Bob compare la barra "Rispondi a Bob".
        compose.onNodeWithTag("swipe_1").performTouchInput { swipeRight(startX = width * 0.2f, endX = width * 0.8f) }
        compose.onNodeWithTag("reply_bar").assertIsDisplayed()
        compose.onNodeWithText("Rispondi a Bob").assertIsDisplayed()

        compose.onNodeWithTag("message_input").performTextInput("Perfetto")
        compose.onNodeWithContentDescription("Invia messaggio").performClick()
        assertEquals("Perfetto" to "1", sentReply)
        compose.onNodeWithTag("reply_bar").assertDoesNotExist()
    }

    @Test
    fun swipingTheOtherWayAlsoReplies() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = chatState(listOf(NodeMessage("1", "Bob", "Ciao", false, time = System.currentTimeMillis()))),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }
        compose.onNodeWithTag("swipe_1").performTouchInput { swipeLeft(startX = width * 0.8f, endX = width * 0.2f) }
        compose.onNodeWithText("Rispondi a Bob").assertIsDisplayed()
        compose.onNodeWithTag("cancel_reply").performClick()
        compose.onNodeWithTag("reply_bar").assertDoesNotExist()
    }

    @Test
    fun reactionsAreShownAndToggled() {
        val reacted = mutableListOf<Pair<String, String>>()
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = chatState(
                        listOf(
                            NodeMessage(
                                "1", "Bob", "Andiamo al mare?", false,
                                reactions = listOf(Reaction("❤️", 2, true), Reaction("😂", 1, false)),
                            ),
                        ),
                    ),
                    onSend = {},
                    onReact = { id, emoji -> reacted += id to emoji },
                    backgroundAnimated = false,
                )
            }
        }

        compose.onNodeWithTag("reaction_chip_😂").assertIsDisplayed()
        compose.onNodeWithText(" 2").assertIsDisplayed()
        // Tocco la mia reazione per toglierla.
        compose.onNodeWithTag("reaction_chip_❤️").performClick()
        // Tenendo premuto il messaggio compare la barra delle reazioni.
        compose.onNodeWithText("Andiamo al mare?").performTouchInput { longClick() }
        compose.onNodeWithTag("react_👍").performClick()
        // Le reazioni ci sono anche nel menu ⋮.
        compose.onNodeWithTag("message_menu").performClick()
        compose.onNodeWithTag("react_🙏").performClick()
        assertEquals(listOf("1" to "❤️", "1" to "👍", "1" to "🙏"), reacted)
    }

    @Test
    fun longPressStillOffersDelete() {
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = chatState(listOf(NodeMessage("1", "Io", "da eliminare", true))),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }
        compose.onNodeWithText("da eliminare").performTouchInput { longClick() }
        compose.onNodeWithText("Elimina").performClick()
        compose.onNodeWithText("Eliminare il messaggio?").assertIsDisplayed()
    }

    @Test
    fun contactPhotoIsShownInListAndChat() {
        val bitmap = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(230, 120, 40))
        val jpeg = java.io.ByteArrayOutputStream().also { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        val withPhoto = threads.map { if (it.deviceId == "bob-id") it.copy(avatar = jpeg) else it }
        compose.setContent {
            MyChatTheme {
                NodeChatContent(
                    state = NodeUiState(profile = "Io", ready = true, threads = withPhoto),
                    onSend = {},
                    backgroundAnimated = false,
                )
            }
        }
        compose.onNodeWithContentDescription("Foto di Bob").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Foto di Alice").assertCountEquals(0)
    }
}
