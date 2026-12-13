package io.github.domenicogaudioso.mychat.chat

import android.content.Context
import android.provider.ContactsContract

data class AddressBookContact(
    val name: String,
    val phone: String,
    val hasMyChat: Boolean,
)

fun matchAddressBook(book: List<AddressBookContact>, knownProfiles: Set<String>): List<AddressBookContact> =
    book.map { entry ->
        entry.copy(hasMyChat = knownProfiles.any { it.equals(entry.name, ignoreCase = true) })
    }

fun readAddressBook(context: Context): List<AddressBookContact> {
    val contacts = linkedMapOf<String, AddressBookContact>()
    context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
        null,
        null,
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC",
    )?.use { cursor ->
        val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val phoneIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
        while (cursor.moveToNext()) {
            val name = cursor.getString(nameIndex)?.trim().orEmpty()
            val phone = cursor.getString(phoneIndex)?.filter { it.isDigit() || it == '+' }.orEmpty()
            if (name.isNotEmpty() && phone.isNotEmpty()) contacts.putIfAbsent(phone, AddressBookContact(name, phone, false))
        }
    }
    return contacts.values.toList()
}