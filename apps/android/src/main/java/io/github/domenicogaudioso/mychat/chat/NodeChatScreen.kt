package io.github.domenicogaudioso.mychat.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.domenicogaudioso.mychat.R

private val ScreenBackground = Color(0xFF07161E)
private val Panel = Color(0xFF102832)
private val PanelLight = Color(0xFF173641)
private val Accent = Color(0xFF2DD4BF)
private val Outgoing = Color(0xFF0F766E)
private val PrimaryText = Color(0xFFF0FDFA)
private val SecondaryText = Color(0xFF9CB7C0)

internal fun filterContacts(contacts: List<NodeContact>, query: String): List<NodeContact> {
    val search = query.trim()
    if (search.isEmpty()) return contacts
    return contacts.filter { it.profile.contains(search, ignoreCase = true) }
}

@Composable
fun NodeChatScreen() {
    val state by NodeRuntime.state.collectAsState()
    val context = LocalContext.current
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(NodeRuntime::updateAvatar)
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) NodeRuntime.syncAddressBook()
    }
    NodeChatContent(
        state = state,
        onSend = NodeRuntime::send,
        onSelectContact = NodeRuntime::selectContact,
        onPickPhoto = {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onSyncContacts = {
            if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                NodeRuntime.syncAddressBook()
            } else {
                contactsPermission.launch(Manifest.permission.READ_CONTACTS)
            }
        },
        onInvite = { contact ->
            val message = "Ti invito su MyChat, la chat privata che conserva i messaggi sui telefoni. " +
                "Scrivimi e ti passo il link per installarla."
            context.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, message)
                    },
                    "Invita ${contact.name}",
                ),
            )
        },
    )
}

@Composable
internal fun NodeChatContent(
    state: NodeUiState,
    onSend: (String) -> Unit,
    onSelectContact: (String) -> Unit = {},
    onPickPhoto: () -> Unit = {},
    onSyncContacts: () -> Unit = {},
    onInvite: (AddressBookContact) -> Unit = {},
    backgroundAnimated: Boolean = true,
) {
    var draft by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var showEmoji by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(ScreenBackground)) {
        ThreeBodyBackground(animate = backgroundAnimated)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x18030B12),
                        0.55f to Color(0x59030B12),
                        1f to Color(0xE607161E),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_mychat_mark),
                        contentDescription = "MyChat",
                        modifier = Modifier.size(46.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            state.profile,
                            color = PrimaryText,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (state.ready) "${state.contacts} contatti · Spazio privato attivo" else state.status,
                            color = SecondaryText,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    ProfilePhotoButton(
                        avatar = state.avatar,
                        profile = state.profile,
                        onClick = onPickPhoto,
                    )
                }
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Cerca contatti") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Cancella ricerca")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = fieldColors(),
                )
            }

            AnimatedVisibility(visible = query.isNotBlank()) {
                ContactSearchResults(
                    contacts = filterContacts(state.contactList, query),
                    onSelect = {
                        onSelectContact(it)
                        query = ""
                    },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onSyncContacts) { Text("Sincronizza rubrica", color = Accent) }
                if (state.addressBook.isNotEmpty()) {
                    Text(
                        "${state.addressBook.count { it.hasMyChat }} su MyChat · " +
                            "${state.addressBook.count { !it.hasMyChat }} da invitare",
                        color = SecondaryText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (state.addressBook.any { !it.hasMyChat }) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.addressBook.filter { !it.hasMyChat }.take(12)) { contact ->
                        Surface(color = Panel, shape = RoundedCornerShape(14.dp)) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(contact.name, color = PrimaryText, style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { onInvite(contact) }) {
                                    Text("Invita", color = Accent)
                                }
                            }
                        }
                    }
                }
            }

            if (state.threads.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.threads, key = { it.deviceId }) { thread ->
                        val selected = thread.deviceId == state.selectedContactId
                        Surface(
                            color = if (selected) Accent else Panel,
                            contentColor = if (selected) ScreenBackground else PrimaryText,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.clickable { onSelectContact(thread.deviceId) },
                        ) {
                            Text(
                                thread.profile,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val selectedProfile = state.threads.firstOrNull { it.deviceId == state.selectedContactId }?.profile
                    Text(
                        selectedProfile?.let { "Chat con $it" } ?: "Scegli un contatto",
                        color = PrimaryText,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${state.pending} in attesa · Chat privata cifrata",
                        color = SecondaryText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (state.messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(36.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Nessun messaggio",
                        color = PrimaryText,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.ready) "Scrivi il primo messaggio o scegli un'emoji." else state.status,
                        color = SecondaryText,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.messages, key = { it.id }) { message ->
                        MessageBubble(message)
                    }
                }
            }

            AnimatedVisibility(visible = showEmoji) {
                EmojiPicker(onSelect = { draft += it })
            }

            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(color = Panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showEmoji = !showEmoji }) {
                            Icon(
                                if (showEmoji) Icons.Filled.Close else Icons.Filled.Face,
                                contentDescription = if (showEmoji) "Chiudi emoji" else "Apri emoji",
                                tint = Accent,
                            )
                        }
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("message_input"),
                            placeholder = { Text("Messaggio") },
                            maxLines = 4,
                            shape = RoundedCornerShape(20.dp),
                            colors = fieldColors(),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = state.ready && draft.isNotBlank(),
                    onClick = {
                        onSend(draft)
                        draft = ""
                        showEmoji = false
                    },
                    modifier = Modifier.size(52.dp),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = ScreenBackground),
                ) {
                    Icon(Icons.Filled.Send, contentDescription = "Invia messaggio")
                }
            }
        }
    }
}

@Composable
private fun ContactSearchResults(contacts: List<NodeContact>, onSelect: (String) -> Unit) {
    Surface(
        color = Panel,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .heightIn(max = 240.dp),
    ) {
        if (contacts.isEmpty()) {
            Text(
                "Nessun contatto trovato",
                color = SecondaryText,
                modifier = Modifier.padding(20.dp),
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(8.dp)) {
                items(contacts, key = { it.deviceId }) { contact ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(contact.deviceId) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProfileAvatar(contact.profile, small = true)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(contact.profile, color = PrimaryText, fontWeight = FontWeight.Medium)
                            Text("Contatto sul dispositivo", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmojiPicker(onSelect: (String) -> Unit) {
    var selectedCategory by remember { mutableIntStateOf(0) }
    Surface(
        color = Panel,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(emojiCategories.indices.toList()) { index ->
                    val selected = index == selectedCategory
                    Surface(
                        color = if (selected) Accent else PanelLight,
                        contentColor = if (selected) ScreenBackground else PrimaryText,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.clickable { selectedCategory = index },
                    ) {
                        Text(
                            emojiCategories[index].label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        )
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(8),
                modifier = Modifier.height(210.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                items(emojiCategories[selectedCategory].emojis) { emoji ->
                    IconButton(onClick = { onSelect(emoji) }) {
                        Text(emoji, fontSize = 24.sp)
                    }
                }
            }
        }
    }
}

private data class EmojiCategory(val label: String, val emojis: List<String>)

private val emojiCategories = listOf(
    EmojiCategory(
        "Volti",
        listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "🥲", "🥹",
            "😊", "😇", "🙂", "🙃", "😉", "😌", "😍", "🥰", "😘", "😗",
            "😙", "😚", "😋", "😛", "😜", "🤪", "😝", "🤑", "🤗", "🤭",
            "🫢", "🫣", "🤫", "🤔", "🫡", "🤐", "🤨", "😐", "😑", "😶",
            "😏", "😒", "🙄", "😬", "😮‍💨", "🤥", "😴", "🤤", "😪", "😵",
            "🤯", "🥳", "🥺", "😢", "😭", "😤", "😠", "😡", "🤬", "😱",
            "😨", "😰", "😥", "😓", "🫠", "🤗", "🤭", "🫥", "😶‍🌫️", "🤡",
        ),
    ),
    EmojiCategory(
        "Gesti",
        listOf(
            "👍", "👎", "👌", "🤌", "🤏", "✌️", "🤞", "🫰", "🤟", "🤘",
            "🤙", "👈", "👉", "👆", "👇", "☝️", "👏", "🙌", "👐", "🤲",
            "🤝", "🙏", "✍️", "💅", "🤳", "💪", "🦾", "🫵", "🫱", "🫲",
            "👋", "🤚", "🖐️", "✋", "🖖", "🫷", "🫸", "👊", "✊", "🤛",
            "🤜", "👏", "🙏", "💪", "🦵", "🦶", "👀", "👁️", "🫀", "🧠",
        ),
    ),
    EmojiCategory(
        "Amore",
        listOf(
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💔",
            "❤️‍🔥", "❤️‍🩹", "💕", "💞", "💓", "💗", "💖", "💘", "💝", "💟",
            "♥️", "💌", "💋", "🫶", "😻", "😽", "🫂", "👩‍❤️‍👨", "👨‍❤️‍👨", "👩‍❤️‍👩",
            "🌹", "🌷", "💐", "🎁", "💍", "💎", "✨", "💫", "⭐", "🌟",
        ),
    ),
    EmojiCategory(
        "Natura",
        listOf(
            "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯",
            "🦁", "🐮", "🐷", "🐸", "🐵", "🐔", "🐧", "🐦", "🦆", "🦅",
            "🦉", "🦄", "🐝", "🦋", "🐌", "🐞", "🐢", "🐍", "🦎", "🐙",
            "🦑", "🐬", "🐳", "🦈", "🐊", "🌵", "🌲", "🌳", "🌴", "🌱",
            "🌿", "☘️", "🍀", "🍁", "🍂", "🌻", "🌼", "🌸", "🌈", "🌞",
        ),
    ),
    EmojiCategory(
        "Cibo",
        listOf(
            "🍏", "🍎", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇", "🍓", "🫐",
            "🍈", "🍒", "🍑", "🥭", "🍍", "🥥", "🥝", "🍅", "🥑", "🍆",
            "🥕", "🌽", "🌶️", "🫑", "🥒", "🥬", "🥦", "🧄", "🧅", "🍄",
            "🥐", "🥖", "🍞", "🥨", "🧀", "🥚", "🍳", "🧇", "🥞", "🍔",
            "🍟", "🍕", "🌭", "🥪", "🌮", "🌯", "🍝", "🍜", "🍣", "🍱",
            "🍤", "🍚", "🍦", "🍰", "🎂", "🍫", "🍿", "☕", "🍵", "🥤",
        ),
    ),
    EmojiCategory(
        "Viaggi",
        listOf(
            "🚗", "🚕", "🚙", "🚌", "🚎", "🏎️", "🚓", "🚑", "🚒", "🚐",
            "🛻", "🚚", "🚛", "🚜", "🛵", "🏍️", "🚲", "🛴", "🚶", "🏃",
            "✈️", "🛫", "🛬", "🚁", "🚀", "🛸", "⛵", "🚤", "🛳️", "🚢",
            "🏔️", "⛰️", "🌋", "🏕️", "🏖️", "🏝️", "🏠", "🏢", "🗼", "🗽",
            "🌍", "🌎", "🌏", "🗺️", "🧭", "🏁", "🚦", "🛑", "🅿️", "⛽",
        ),
    ),
    EmojiCategory(
        "Oggetti",
        listOf(
            "⌚", "📱", "💻", "⌨️", "🖥️", "🖨️", "🖱️", "💾", "💿", "📷",
            "📸", "🎥", "📺", "📻", "🎙️", "⏰", "⌛", "🔋", "🔌", "💡",
            "🔦", "🕯️", "🧯", "🛠️", "🔧", "🔨", "⚙️", "🧰", "🔩", "📏",
            "📐", "✏️", "🖊️", "📝", "📚", "📖", "🔖", "📌", "📎", "🔐",
            "🔑", "🗝️", "💰", "💳", "🧲", "🔬", "🔭", "🩺", "💊", "🧬",
        ),
    ),
    EmojiCategory(
        "Simboli",
        listOf(
            "✅", "☑️", "✔️", "❌", "❎", "⭕", "🚫", "❗", "❓", "‼️",
            "⁉️", "💯", "🔥", "⚡", "💥", "💫", "🎉", "🎊", "🏆", "🥇",
            "🥈", "🥉", "🎯", "🎵", "🎶", "🎧", "🎤", "🎸", "🎹", "🥁",
            "⚽", "🏀", "🏈", "⚾", "🎾", "🏐", "🏓", "🏸", "🥊", "🎮",
            "♻️", "🔒", "🔓", "🛡️", "⚠️", "ℹ️", "🆗", "🆕", "🔴", "🟢",
        ),
    ),
)

@Composable
private fun ProfilePhotoButton(avatar: ByteArray?, profile: String, onClick: () -> Unit) {
    val bitmap = remember(avatar) {
        avatar?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size).asImageBitmap() }.getOrNull() }
    }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "Cambia immagine di profilo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Surface(color = PanelLight, shape = CircleShape, modifier = Modifier.fillMaxSize()) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        profile.firstOrNull()?.uppercase() ?: "M",
                        color = Accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                    )
                }
            }
        }
        Surface(
            color = Accent,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(18.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("+", color = ScreenBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ProfileAvatar(profile: String, small: Boolean = false) {
    Surface(color = PanelLight, shape = CircleShape, modifier = Modifier.size(if (small) 42.dp else 52.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                profile.firstOrNull()?.uppercase() ?: "M",
                color = Accent,
                fontWeight = FontWeight.Bold,
                fontSize = if (small) 17.sp else 21.sp,
            )
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = PrimaryText,
    unfocusedTextColor = PrimaryText,
    focusedContainerColor = Panel,
    unfocusedContainerColor = Panel,
    focusedBorderColor = Accent,
    unfocusedBorderColor = Color.Transparent,
    focusedPlaceholderColor = SecondaryText,
    unfocusedPlaceholderColor = SecondaryText,
    focusedLeadingIconColor = Accent,
    unfocusedLeadingIconColor = SecondaryText,
    focusedTrailingIconColor = Accent,
    unfocusedTrailingIconColor = SecondaryText,
    cursorColor = Accent,
)

@Composable
private fun MessageBubble(message: NodeMessage) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start,
    ) {
        Surface(
            color = if (message.mine) Outgoing else PanelLight,
            contentColor = PrimaryText,
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (message.mine) 20.dp else 6.dp,
                bottomEnd = if (message.mine) 6.dp else 20.dp,
            ),
        ) {
            Text(
                message.text,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
