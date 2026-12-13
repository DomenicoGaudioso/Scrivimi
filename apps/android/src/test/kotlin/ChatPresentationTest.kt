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
    fun invitePayloadIsExtractedFromEveryLinkFormat() {
        val payload = "AbC-123_x"
        assertEquals(payload, InviteLink.extractPayload(payload))
        assertEquals(payload, InviteLink.extractPayload("scrivimi://contact?data=$payload"))
        assertEquals(payload, InviteLink.extractPayload("SCRIVIMI:$payload"))
        assertEquals(payload, InviteLink.extractPayload("https://domenicogaudioso.github.io/Scrivimi/invito.html#data=$payload"))
        assertEquals(payload, InviteLink.extractPayload("https://domenicogaudioso.github.io/Scrivimi/invito.html#$payload"))
        assertEquals(payload, InviteLink.extractPayload("  $payload \n"))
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
    fun addressBookMatchesKnownPhoneEvenWithDifferentName() {
        val book = listOf(AddressBookContact("Mario Rossi", "+39 333 123 4567", false))

        val matched = matchAddressBook(book, emptySet(), setOf("3331234567"))

        assertEquals(true, matched.single().hasMyChat)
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
