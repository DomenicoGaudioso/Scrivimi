package io.github.domenicogaudioso.mychat.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ChatPresentationTest {
    private val contacts = listOf(
        NodeContact("alice-id", "Alice"),
        NodeContact("bob-id", "Bob"),
        NodeContact("carlo-id", "Carlo"),
    )

    @Test
    fun contactSearchMatchesNameIgnoringCase() {
        assertEquals(listOf("Alice"), filterContacts(contacts, "ali").map { it.profile })
    }

    @Test
    fun emptyContactSearchShowsAllContacts() {
        assertEquals(contacts, filterContacts(contacts, "  "))
    }

    @Test
    fun contactSearchDoesNotReturnUnknownPeople() {
        assertEquals(emptyList<NodeContact>(), filterContacts(contacts, "sconosciuto"))
    }

    @Test
    fun keyboardBackspaceRemovesAWholeEmoji() {
        assertEquals("ciao", removeLastCharacter("ciao😀"))
        assertEquals("", removeLastCharacter("😀"))
    }

    @Test
    fun addressBookMarksOnlyKnownMyChatContacts() {
        val book = listOf(
            AddressBookContact("Alice", "+39111", false),
            AddressBookContact("Mario", "+39222", false),
        )

        val matched = matchAddressBook(book, setOf("alice"))

        assertEquals(listOf(true, false), matched.map { it.hasMyChat })
    }

    @Test
    fun eachContactGetsOneStablePrivateConversation() {
        assertEquals(
            privateConversationId("alice-id", "bob-id"),
            privateConversationId("bob-id", "alice-id"),
        )
        assertNotEquals(
            privateConversationId("alice-id", "bob-id"),
            privateConversationId("alice-id", "carlo-id"),
        )
    }
}
