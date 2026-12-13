package io.github.domenicogaudioso.mychat.chat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import io.github.domenicogaudioso.mychat.R
import java.io.File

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
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(NodeRuntime::updateAvatar)
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) NodeRuntime.syncAddressBook()
    }
    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(NodeRuntime::sendMedia)
    }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(NodeRuntime::sendMedia)
    }
    var cameraPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var cameraVideoUri by remember { mutableStateOf<Uri?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        if (saved) cameraPhotoUri?.let(NodeRuntime::sendMedia)
    }
    val captureVideo = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { saved ->
        if (saved) cameraVideoUri?.let(NodeRuntime::sendMedia)
    }
    fun cameraUri(extension: String): Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        File.createTempFile("scrivimi-", extension, context.cacheDir),
    )
    fun shareInviteCode(code: String, name: String?) {
        val link = "scrivimi://contact?data=$code"
        val text = buildString {
            append("Ciao")
            if (!name.isNullOrBlank()) append(" ").append(name)
            append(", ti invito su Scrivimi. Installa l'app da ")
            append("https://github.com/DomenicoGaudioso/Scrivimi/releases/latest/download/Scrivimi.apk")
            append("\nDopo l'installazione tocca questo collegamento per collegarci:\n")
            append(link)
        }
        context.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                },
                "Invita su Scrivimi",
            ),
        )
    }
    NodeChatContent(
        state = state,
        onSend = NodeRuntime::send,
        onSelectContact = NodeRuntime::selectContact,
        onPickPhoto = { photoPicker.launch("image/*") },
        onSyncContacts = {
            if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                NodeRuntime.syncAddressBook()
            } else {
                contactsPermission.launch(Manifest.permission.READ_CONTACTS)
            }
        },
        onInvite = { contact ->
            NodeRuntime.createContactInvite()?.let { shareInviteCode(it, contact.name) }
        },
        onPickMedia = {
            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        },
        onPickDocument = { documentPicker.launch(arrayOf("*/*")) },
        onTakePhoto = {
            val uri = cameraUri(".jpg")
            cameraPhotoUri = uri
            takePhoto.launch(uri)
        },
        onRecordVideo = {
            val uri = cameraUri(".mp4")
            cameraVideoUri = uri
            captureVideo.launch(uri)
        },
        onSchedule = NodeRuntime::scheduleMessage,
        onAddBot = NodeRuntime::addBotRule,
        onSetProfile = NodeRuntime::setProfile,
        onCreateInvite = NodeRuntime::createContactInvite,
        onShareInvite = { code -> shareInviteCode(code, null) },
        onImportContact = NodeRuntime::importContact,
        onDeleteMessage = NodeRuntime::deleteMessage,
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
    onPickMedia: () -> Unit = {},
    onPickDocument: () -> Unit = {},
    onTakePhoto: () -> Unit = {},
    onRecordVideo: () -> Unit = {},
    onSchedule: (String, Long) -> Unit = { _, _ -> },
    onAddBot: (String, String) -> Unit = { _, _ -> },
    onSetProfile: (String, String) -> Unit = { _, _ -> },
    onCreateInvite: () -> String? = { null },
    onShareInvite: (String) -> Unit = {},
    onImportContact: (String) -> Boolean = { false },
    onDeleteMessage: (String) -> Unit = {},
    backgroundAnimated: Boolean = true,
) {
    var draft by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var showEmoji by remember { mutableStateOf(false) }
    var showAttach by remember { mutableStateOf(false) }
    var showKeyboard by remember { mutableStateOf(false) }
    var keyboardTarget by remember { mutableStateOf("draft") }
    var showSchedule by remember { mutableStateOf(false) }
    var showBot by remember { mutableStateOf(false) }
    var showApi by remember { mutableStateOf(false) }
    var showImportContact by remember { mutableStateOf(false) }
    var showInvite by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    var importCode by remember { mutableStateOf("") }
    var profileName by remember { mutableStateOf("") }
    var profilePhone by remember { mutableStateOf("") }
    var onboardingDismissed by remember { mutableStateOf(false) }
    var messageToDelete by remember { mutableStateOf<NodeMessage?>(null) }
    var scheduleText by remember { mutableStateOf("") }
    var scheduleMinutes by remember { mutableStateOf("30") }
    var botKeyword by remember { mutableStateOf("") }
    var botReply by remember { mutableStateOf("") }
    val context = LocalContext.current
    val pasteIntoActiveField: () -> Unit = {
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
        val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val uri = item?.uri
        if (uri != null) {
            NodeRuntime.sendMedia(uri)
        } else {
            val text = item?.coerceToText(context)?.toString().orEmpty().take(20_000)
            if (text.isNotEmpty()) {
                if (keyboardTarget == "search") {
                    query += text.replace('\n', ' ').replace('\r', ' ')
                } else {
                    draft += text
                }
            }
        }
    }

    val openInvite: () -> Unit = {
        onCreateInvite()?.let {
            inviteCode = it
            showInvite = true
        }
    }
    val inviteLink = if (inviteCode.isBlank()) "" else "scrivimi://contact?data=$inviteCode"
    val inviteQr = remember(inviteLink) {
        if (inviteLink.isBlank()) null else generateQrCode(inviteLink, 720)
    }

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
                .safeDrawingPadding(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_mychat_mark),
                        contentDescription = "Scrivimi",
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
                Surface(
                    color = Panel,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input")
                        .clickable {
                            keyboardTarget = "search"
                            showKeyboard = true
                            showEmoji = false
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = SecondaryText)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            query.ifEmpty { "Cerca contatti" },
                            color = if (query.isEmpty()) SecondaryText else PrimaryText,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("search_value"),
                        )
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Cancella ricerca")
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = query.isNotBlank()) {
                ContactSearchResults(
                    contacts = filterContacts(state.contactList, query),
                    onSelect = {
                        onSelectContact(it)
                        query = ""
                        showKeyboard = false
                    },
                )
            }

            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = openInvite) { Text("Invita QR", color = Accent) }
                    TextButton(onClick = { showImportContact = true }) { Text("Aggiungi", color = Accent) }
                    TextButton(onClick = onSyncContacts) { Text("Rubrica", color = Accent) }
                }
                if (state.addressBook.isNotEmpty()) {
                    Text(
                        "${state.addressBook.count { it.hasMyChat }} su Scrivimi · " +
                            "${state.addressBook.count { !it.hasMyChat }} da invitare",
                        color = SecondaryText,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp),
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
                        MessageBubble(message, onLongClick = { messageToDelete = message })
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
                        Box {
                            IconButton(onClick = { showAttach = true }) {
                                Icon(Icons.Filled.Add, contentDescription = "Allega", tint = Accent)
                            }
                            DropdownMenu(expanded = showAttach, onDismissRequest = { showAttach = false }) {
                                DropdownMenuItem(
                                    text = { Text("Foto o video dalla galleria") },
                                    onClick = { showAttach = false; showKeyboard = false; onPickMedia() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Documento") },
                                    onClick = { showAttach = false; showKeyboard = false; onPickDocument() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Incolla") },
                                    onClick = { showAttach = false; pasteIntoActiveField() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Tastiera") },
                                    onClick = {
                                        showAttach = false
                                        keyboardTarget = "draft"
                                        showKeyboard = true
                                        showEmoji = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Emoji") },
                                    onClick = {
                                        showAttach = false
                                        showKeyboard = false
                                        showEmoji = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Scatta foto") },
                                    onClick = { showAttach = false; showKeyboard = false; onTakePhoto() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Registra video") },
                                    onClick = { showAttach = false; showKeyboard = false; onRecordVideo() },
                                )
                                DropdownMenuItem(
                                    text = { Text("Programma messaggio") },
                                    onClick = {
                                        showAttach = false
                                        scheduleText = draft
                                        showSchedule = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Risposta automatica") },
                                    onClick = { showAttach = false; showBot = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Il mio invito") },
                                    onClick = {
                                        showAttach = false
                                        showKeyboard = false
                                        openInvite()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Aggiungi contatto") },
                                    onClick = { showAttach = false; showKeyboard = false; showImportContact = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("API / MCP") },
                                    onClick = { showAttach = false; showApi = true },
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp, max = 164.dp)
                                .testTag("message_input")
                                .clickable {
                                    keyboardTarget = "draft"
                                    showKeyboard = true
                                    showEmoji = false
                                }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                draft.ifEmpty { "Messaggio" },
                                color = if (draft.isEmpty()) SecondaryText else PrimaryText,
                                maxLines = 6,
                            )
                        }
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
            if (showKeyboard) {
                InAppKeyboard(
                    onText = { text ->
                        if (keyboardTarget == "search") query += text else draft += text
                    },
                    onBackspace = {
                        if (keyboardTarget == "search") query = removeLastCharacter(query) else draft = removeLastCharacter(draft)
                    },
                    onPaste = pasteIntoActiveField,
                    onDone = { showKeyboard = false },
                )
            }
        }
        if (showSchedule) {
            AlertDialog(
                onDismissRequest = { showSchedule = false },
                title = { Text("Programma messaggio") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = scheduleText,
                            onValueChange = { scheduleText = it },
                            label = { Text("Messaggio") },
                            maxLines = 4,
                        )
                        OutlinedTextField(
                            value = scheduleMinutes,
                            onValueChange = { scheduleMinutes = it.filter(Char::isDigit) },
                            label = { Text("Fra quanti minuti") },
                            singleLine = true,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = scheduleText.isNotBlank() && (scheduleMinutes.toLongOrNull() ?: 0) > 0,
                        onClick = {
                            onSchedule(scheduleText, (scheduleMinutes.toLongOrNull() ?: 30) * 60_000)
                            scheduleText = ""
                            showSchedule = false
                        },
                    ) { Text("Programma") }
                },
                dismissButton = { Button(onClick = { showSchedule = false }) { Text("Annulla") } },
            )
        }
        if (showBot) {
            AlertDialog(
                onDismissRequest = { showBot = false },
                title = { Text("Risposta automatica") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Quando ricevo un messaggio che contiene:", color = SecondaryText)
                        OutlinedTextField(
                            value = botKeyword,
                            onValueChange = { botKeyword = it },
                            label = { Text("Parola o frase") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = botReply,
                            onValueChange = { botReply = it },
                            label = { Text("Risposta") },
                            maxLines = 3,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = botKeyword.isNotBlank() && botReply.isNotBlank(),
                        onClick = {
                            onAddBot(botKeyword, botReply)
                            botKeyword = ""
                            botReply = ""
                            showBot = false
                        },
                    ) { Text("Attiva") }
                },
                dismissButton = { Button(onClick = { showBot = false }) { Text("Annulla") } },
            )
        }
        if (showApi) {
            AlertDialog(
                onDismissRequest = { showApi = false },
                title = { Text("API locale e MCP") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Server solo su 127.0.0.1:8769. Da PC crea il ponte con:")
                        Text("adb forward tcp:8769 tcp:8769", style = MaterialTheme.typography.bodySmall)
                        Text("Token:")
                        Text(state.apiToken, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Senza questo token l’API rifiuta ogni richiesta. Il Wi‑Fi non espone direttamente il server.",
                            color = SecondaryText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                confirmButton = { Button(onClick = { showApi = false }) { Text("Chiudi") } },
            )
        }
        messageToDelete?.let { message ->
            AlertDialog(
                onDismissRequest = { messageToDelete = null },
                title = { Text("Eliminare il messaggio?") },
                text = { Text("Il messaggio e i suoi allegati verranno rimossi solo da questo telefono.") },
                confirmButton = {
                    Button(onClick = {
                        onDeleteMessage(message.id)
                        messageToDelete = null
                    }) { Text("Elimina") }
                },
                dismissButton = { Button(onClick = { messageToDelete = null }) { Text("Annulla") } },
            )
        }
        if (showInvite) {
            AlertDialog(
                onDismissRequest = { showInvite = false },
                title = { Text("Il mio invito") },
                text = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (inviteQr != null) {
                            Surface(color = Color.White, shape = RoundedCornerShape(12.dp)) {
                                Image(
                                    bitmap = inviteQr,
                                    contentDescription = "QR code invito Scrivimi",
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .size(250.dp),
                                )
                            }
                        }
                        Text(
                            "L'altra persona può scansionare il QR oppure aprire il link che condividi.",
                            color = SecondaryText,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { onShareInvite(inviteCode) }) { Text("Condividi link") }
                },
                dismissButton = {
                    Button(onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Invito Scrivimi", inviteLink))
                    }) { Text("Copia link") }
                },
            )
        }
        if (showImportContact) {
            AlertDialog(
                onDismissRequest = { showImportContact = false },
                title = { Text("Aggiungi contatto") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Incolla il codice ricevuto da Scrivimi:")
                        OutlinedTextField(
                            value = importCode,
                            onValueChange = { importCode = it },
                            label = { Text("Codice invito") },
                            maxLines = 5,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = importCode.isNotBlank(),
                        onClick = {
                            if (onImportContact(importCode)) {
                                importCode = ""
                                showImportContact = false
                            }
                        },
                    ) { Text("Aggiungi") }
                },
                dismissButton = { Button(onClick = { showImportContact = false }) { Text("Annulla") } },
            )
        }
        if (state.ready && state.profile == "Nodo" && !onboardingDismissed) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Come ti chiami?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Il nome è visibile solo ai contatti che aggiungi.")
                        OutlinedTextField(
                            value = profileName,
                            onValueChange = { profileName = it.take(40) },
                            label = { Text("Nome") },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = profilePhone,
                            onValueChange = { profilePhone = it },
                            label = { Text("Numero di telefono (facoltativo)") },
                            singleLine = true,
                        )
                        Text(
                            "Il numero serve solo a riconoscerti nella rubrica dei tuoi contatti.",
                            color = SecondaryText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = profileName.isNotBlank(),
                        onClick = {
                            onSetProfile(profileName, profilePhone)
                            onboardingDismissed = true
                        },
                    ) { Text("Continua") }
                },
            )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(message: NodeMessage, onLongClick: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start,
    ) {
        Box {
            Surface(
                color = if (message.mine) Outgoing else PanelLight,
                contentColor = PrimaryText,
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = if (message.mine) 20.dp else 6.dp,
                    bottomEnd = if (message.mine) 6.dp else 20.dp,
                ),
                modifier = Modifier.combinedClickable(onClick = {}, onLongClick = onLongClick),
            ) {
                if (message.mediaPath != null) {
                    MediaPreview(message)
                } else {
                    Text(
                        message.text,
                        modifier = Modifier.padding(start = 15.dp, end = 30.dp, top = 11.dp, bottom = 11.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                Text(
                    "⋮",
                    color = if (message.mine) Color.White.copy(alpha = 0.72f) else SecondaryText,
                    fontSize = 17.sp,
                    modifier = Modifier
                        .testTag("message_menu")
                        .clickable { menuOpen = true }
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (message.mediaPath == null) {
                        DropdownMenuItem(
                            text = { Text("Copia testo") },
                            onClick = {
                                clipboard.setText(AnnotatedString(message.text))
                                menuOpen = false
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Elimina") },
                        onClick = {
                            menuOpen = false
                            onLongClick()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaPreview(message: NodeMessage) {
    val file by produceState<File?>(initialValue = null, message.id) {
        value = NodeRuntime.mediaFile(message.id, message.contentType, message.text)
    }
    val current = file
    if (current == null) {
        Box(
            modifier = Modifier
                .width(220.dp)
                .height(160.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Apertura media…", color = SecondaryText) }
        return
    }
    if (message.contentType == "DOCUMENT") {
        val context = LocalContext.current
        Surface(
            color = PanelLight,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .width(240.dp)
                .clickable {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        current,
                    )
                    context.startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/octet-stream")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            },
                            "Apri ${message.text}",
                        ),
                    )
                },
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(message.text, color = PrimaryText, maxLines = 2)
                Text("Documento cifrato · tocca per aprire", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }
    if (message.contentType == "VIDEO") {
        AndroidView(
            factory = { context ->
                VideoView(context).apply {
                    setVideoURI(Uri.fromFile(current))
                    setMediaController(MediaController(context).also { it.setAnchorView(this) })
                    setOnPreparedListener { it.isLooping = false }
                }
            },
            modifier = Modifier
                .width(250.dp)
                .height(180.dp)
                .clip(RoundedCornerShape(16.dp)),
        )
    } else {
        val bitmap = remember(current.path) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(current.path, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 1200) sample *= 2
            BitmapFactory.decodeFile(current.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = message.text,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(250.dp)
                    .height(190.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
        }
    }
}
