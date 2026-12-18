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
import androidx.compose.animation.core.animate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.domenicogaudioso.mychat.R
import io.github.domenicogaudioso.mychat.link.ChatTime
import io.github.domenicogaudioso.mychat.update.AppUpdater
import io.github.domenicogaudioso.mychat.update.UpdateUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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

internal fun filterThreads(threads: List<NodeThread>, query: String): List<NodeThread> {
    val search = query.trim()
    if (search.isEmpty()) return threads
    return threads.filter {
        it.profile.contains(search, ignoreCase = true) || it.lastText.contains(search, ignoreCase = true)
    }
}

private fun formatTime(millis: Long): String {
    if (millis <= 0L) return ""
    val recent = System.currentTimeMillis() - millis < 24 * 3_600_000L
    val format = SimpleDateFormat(if (recent) "HH:mm" else "dd/MM/yy", Locale.ITALY)
    return format.format(Date(millis))
}

@Composable
fun NodeChatScreen() {
    val state by NodeRuntime.state.collectAsState()
    val update by AppUpdater.state.collectAsState()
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
    val qrScanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let(NodeRuntime::importContact)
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
        val link = InviteLink.https(code)
        val text = buildString {
            append("Ciao")
            if (!name.isNullOrBlank()) append(" ").append(name)
            append(", ti invito su chatBox, la chat privata che non usa server.\nInstalla l'app: ")
            append(InviteLink.APK)
            append("\nPoi apri questo link per collegarci:\n")
            append(link)
        }
        context.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                },
                "Invita su chatBox",
            ),
        )
    }
    NodeChatContent(
        state = state,
        onSend = { text -> NodeRuntime.send(text) },
        onSendReply = { text, replyToId -> NodeRuntime.send(text, replyToId) },
        onSelectContact = NodeRuntime::selectContact,
        onBack = NodeRuntime::clearSelection,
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
        onScanQr = {
            qrScanner.launch(
                ScanOptions()
                    .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                    .setPrompt("Inquadra il QR di un contatto chatBox")
                    .setBeepEnabled(false)
                    .setOrientationLocked(true),
            )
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
        onReact = NodeRuntime::react,
        onLinkComputer = {
            qrScanner.launch(
                ScanOptions()
                    .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                    .setPrompt("Inquadra il QR mostrato da chatBox sul computer")
                    .setBeepEnabled(false)
                    .setOrientationLocked(true),
            )
        },
        onUnlinkComputer = NodeRuntime::unlinkComputer,
        onClearLinkMessage = NodeRuntime::clearLinkMessage,
        update = update,
        onCheckUpdate = { AppUpdater.check(context) },
        onInstallUpdate = { AppUpdater.downloadAndInstall(context) },
        onOpenUpdatePage = { url -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
        onClearUpdateMessage = AppUpdater::clearMessage,
    )
}

@Composable
internal fun NodeChatContent(
    state: NodeUiState,
    onSend: (String) -> Unit,
    onSendReply: (text: String, replyToId: String) -> Unit = { text, _ -> onSend(text) },
    onSelectContact: (String) -> Unit = {},
    onBack: () -> Unit = {},
    onPickPhoto: () -> Unit = {},
    onSyncContacts: () -> Unit = {},
    onInvite: (AddressBookContact) -> Unit = {},
    onScanQr: () -> Unit = {},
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
    onReact: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    onLinkComputer: () -> Unit = {},
    onUnlinkComputer: (String) -> Unit = {},
    onClearLinkMessage: () -> Unit = {},
    update: UpdateUiState = UpdateUiState(),
    onCheckUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onOpenUpdatePage: (String) -> Unit = {},
    onClearUpdateMessage: () -> Unit = {},
    backgroundAnimated: Boolean = true,
) {
    var showComputers by remember { mutableStateOf(false) }
    var showUpdate by remember { mutableStateOf(false) }
    var replyingTo by remember { mutableStateOf<NodeMessage?>(null) }
    var draft by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var showEmoji by remember { mutableStateOf(false) }
    var showAttach by remember { mutableStateOf(false) }
    var showChatMenu by remember { mutableStateOf(false) }
    var showNewContact by remember { mutableStateOf(false) }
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
    val pasteIntoDraft: () -> Unit = {
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
        val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val uri = item?.uri
        if (uri != null) {
            NodeRuntime.sendMedia(uri)
        } else {
            val text = item?.coerceToText(context)?.toString().orEmpty().take(20_000)
            if (text.isNotEmpty()) draft += text
        }
    }
    val openInvite: () -> Unit = {
        onCreateInvite()?.let {
            inviteCode = it
            showInvite = true
        }
    }
    val inviteLink = if (inviteCode.isBlank()) "" else InviteLink.https(inviteCode)
    val inviteQr = remember(inviteLink) {
        if (inviteLink.isBlank()) null else generateQrCode(inviteLink, 840)
    }
    val selectedThread = state.threads.firstOrNull { it.deviceId == state.selectedContactId }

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
            if (selectedThread == null) {
                ChatListView(
                    state = state,
                    query = query,
                    onQueryChange = { query = it },
                    onOpenThread = onSelectContact,
                    onNewContact = { showNewContact = true },
                    onComputers = { onClearLinkMessage(); showComputers = true },
                    updateAvailable = update.available?.version,
                    onUpdate = {
                        onClearUpdateMessage()
                        showUpdate = true
                        if (update.available == null) onCheckUpdate()
                    },
                    onSyncContacts = onSyncContacts,
                    onInvite = onInvite,
                    onPickPhoto = onPickPhoto,
                )
            } else {
                ChatView(
                    state = state,
                    thread = selectedThread,
                    draft = draft,
                    onDraftChange = { draft = it },
                    showEmoji = showEmoji,
                    onToggleEmoji = { showEmoji = !showEmoji },
                    onEmojiSelect = { draft += it },
                    showAttach = showAttach,
                    onAttachChange = { showAttach = it },
                    showChatMenu = showChatMenu,
                    onChatMenuChange = { showChatMenu = it },
                    onSend = {
                        val reply = replyingTo
                        if (reply != null) onSendReply(draft, reply.id) else onSend(draft)
                        draft = ""
                        replyingTo = null
                        showEmoji = false
                    },
                    replyingTo = replyingTo,
                    onReply = { replyingTo = it },
                    onCancelReply = { replyingTo = null },
                    onBack = {
                        showEmoji = false
                        showAttach = false
                        replyingTo = null
                        onBack()
                    },
                    onPickMedia = onPickMedia,
                    onPickDocument = onPickDocument,
                    onTakePhoto = onTakePhoto,
                    onRecordVideo = onRecordVideo,
                    onPaste = pasteIntoDraft,
                    onSchedule = {
                        scheduleText = draft
                        showSchedule = true
                    },
                    onShowBot = { showBot = true },
                    onShowApi = { showApi = true },
                    onDeleteMessage = { messageToDelete = it },
                    onReact = onReact,
                )
            }
        }
        if (showUpdate) {
            UpdateDialog(
                update = update,
                onCheck = onCheckUpdate,
                onInstall = onInstallUpdate,
                onOpenPage = onOpenUpdatePage,
                onDismiss = { showUpdate = false },
            )
        }
        if (showComputers) {
            ComputersDialog(
                state = state,
                onLink = onLinkComputer,
                onUnlink = onUnlinkComputer,
                onDismiss = { showComputers = false },
            )
        }
        if (showNewContact) {
            AlertDialog(
                onDismissRequest = { showNewContact = false },
                title = { Text("Nuovo contatto") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Scambia il QR con chi è vicino a te, oppure condividi il link di invito.",
                            color = SecondaryText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(
                            onClick = { showNewContact = false; onScanQr() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = ScreenBackground),
                        ) { Text("Scansiona QR") }
                        Button(
                            onClick = { showNewContact = false; openInvite() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = PanelLight, contentColor = PrimaryText),
                        ) { Text("Mostra il mio QR") }
                        Button(
                            onClick = { showNewContact = false; showImportContact = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = PanelLight, contentColor = PrimaryText),
                        ) { Text("Incolla codice invito") }
                        Button(
                            onClick = { showNewContact = false; onSyncContacts() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = PanelLight, contentColor = PrimaryText),
                        ) { Text("Sincronizza rubrica") }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { showNewContact = false }) { Text("Chiudi", color = Accent) } },
                containerColor = Panel,
                titleContentColor = PrimaryText,
                textContentColor = PrimaryText,
            )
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
                            colors = fieldColors(),
                        )
                        OutlinedTextField(
                            value = scheduleMinutes,
                            onValueChange = { scheduleMinutes = it.filter(Char::isDigit) },
                            label = { Text("Fra quanti minuti") },
                            singleLine = true,
                            colors = fieldColors(),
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
                containerColor = Panel,
                titleContentColor = PrimaryText,
                textContentColor = PrimaryText,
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
                            colors = fieldColors(),
                        )
                        OutlinedTextField(
                            value = botReply,
                            onValueChange = { botReply = it },
                            label = { Text("Risposta") },
                            maxLines = 3,
                            colors = fieldColors(),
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
                containerColor = Panel,
                titleContentColor = PrimaryText,
                textContentColor = PrimaryText,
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
                containerColor = Panel,
                titleContentColor = PrimaryText,
                textContentColor = PrimaryText,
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
                containerColor = Panel,
                titleContentColor = PrimaryText,
                textContentColor = PrimaryText,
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
                                    contentDescription = "QR code invito chatBox",
                                    modifier = Modifier
                                        .padding(10.dp)
                                        .size(280.dp),
                                )
                            }
                            Text(
                                "L'altra persona apre chatBox, tocca Nuovo contatto e Scansiona QR.",
                                color = SecondaryText,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            Text(
                                "QR non disponibile per questo invito: usa Condividi link.",
                                color = SecondaryText,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { onShareInvite(inviteCode) }) { Text("Condividi link") }
                },
                dismissButton = {
                    Button(onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Invito chatBox", inviteLink))
                    }) { Text("Copia link") }
                },
                containerColor = Panel,
                titleContentColor = PrimaryText,
                textContentColor = PrimaryText,
            )
        }
        if (showImportContact) {
            AlertDialog(
                onDismissRequest = { showImportContact = false },
                title = { Text("Aggiungi contatto") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Incolla il link o il codice ricevuto da chatBox:")
                        OutlinedTextField(
                            value = importCode,
                            onValueChange = { importCode = it },
                            label = { Text("Codice invito") },
                            maxLines = 5,
                            colors = fieldColors(),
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
                containerColor = Panel,
                titleContentColor = PrimaryText,
                textContentColor = PrimaryText,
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
                            colors = fieldColors(),
                        )
                        OutlinedTextField(
                            value = profilePhone,
                            onValueChange = { profilePhone = it },
                            label = { Text("Numero di telefono (facoltativo)") },
                            singleLine = true,
                            colors = fieldColors(),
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
                containerColor = Panel,
                titleContentColor = PrimaryText,
                textContentColor = PrimaryText,
            )
        }
    }
}

@Composable
private fun ChatListView(
    state: NodeUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenThread: (String) -> Unit,
    onNewContact: () -> Unit,
    onSyncContacts: () -> Unit,
    onInvite: (AddressBookContact) -> Unit,
    onPickPhoto: () -> Unit,
    onComputers: () -> Unit = {},
    updateAvailable: String? = null,
    onUpdate: () -> Unit = {},
) {
    val visibleThreads = filterThreads(state.threads, query)
    val bookEntries = state.addressBook.filter {
        query.isBlank() || it.name.contains(query, ignoreCase = true) || it.phone.contains(query)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_mychat_mark),
                    contentDescription = "chatBox",
                    modifier = Modifier.size(42.dp),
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
                IconButton(onClick = onUpdate, modifier = Modifier.testTag("update_button")) {
                    Icon(
                        painter = painterResource(R.drawable.ic_update),
                        contentDescription = if (updateAvailable != null) "Aggiornamento disponibile" else "Aggiornamenti",
                        tint = if (updateAvailable != null) Accent else SecondaryText,
                    )
                }
                IconButton(onClick = onComputers, modifier = Modifier.testTag("computers_button")) {
                    Icon(
                        painter = painterResource(R.drawable.ic_desktop),
                        contentDescription = "Computer collegati",
                        tint = if (state.linkedComputers.any { it.connected }) Accent else SecondaryText,
                    )
                }
                ProfilePhotoButton(
                    avatar = state.avatar,
                    profile = state.profile,
                    onClick = onPickPhoto,
                )
            }
            if (updateAvailable != null) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Accent.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onUpdate)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("update_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painter = painterResource(R.drawable.ic_update), contentDescription = null, tint = Accent)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "È disponibile chatBox $updateAvailable",
                        color = PrimaryText,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text("Aggiorna", color = Accent, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(14.dp))
            TextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input"),
                placeholder = { Text("Cerca chat o contatti", color = SecondaryText) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SecondaryText) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancella ricerca", tint = SecondaryText)
                        }
                    }
                },
                shape = RoundedCornerShape(18.dp),
                colors = TextFieldDefaults.colors(
                    focusedTextColor = PrimaryText,
                    unfocusedTextColor = PrimaryText,
                    focusedContainerColor = Panel,
                    unfocusedContainerColor = Panel,
                    cursorColor = Accent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedPlaceholderColor = SecondaryText,
                    unfocusedPlaceholderColor = SecondaryText,
                ),
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onNewContact,
                    modifier = Modifier.testTag("new_contact_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = ScreenBackground),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Nuovo contatto", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(10.dp))
                TextButton(onClick = onSyncContacts) { Text("Rubrica", color = Accent) }
            }
        }
        if (state.threads.isEmpty() && query.isBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(36.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "Nessuna chat",
                    color = PrimaryText,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (state.ready) {
                        "Aggiungi il primo contatto: scansiona il suo QR, mostra il tuo oppure invia un link di invito."
                    } else {
                        state.status
                    },
                    color = SecondaryText,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onNewContact,
                    enabled = state.ready,
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = ScreenBackground),
                ) { Text("Aggiungi il primo contatto") }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                items(visibleThreads, key = { it.deviceId }) { thread ->
                    ThreadRow(thread, onClick = { onOpenThread(thread.deviceId) })
                }
                if (visibleThreads.isEmpty() && query.isNotBlank()) {
                    item {
                        Text(
                            "Nessuna chat trovata",
                            color = SecondaryText,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
                if (bookEntries.isNotEmpty()) {
                    item {
                        Text(
                            "Rubrica · ${state.addressBook.count { it.hasMyChat }} su chatBox",
                            color = SecondaryText,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp),
                        )
                    }
                    items(bookEntries, key = { "book-${it.phone}" }) { entry ->
                        val thread = state.threads.firstOrNull {
                            entry.phone.isNotBlank() && normalizePhone(it.phone) == normalizePhone(entry.phone)
                        }
                        AddressBookRow(
                            entry = entry,
                            onOpen = { thread?.let { onOpenThread(it.deviceId) } },
                            onInvite = { onInvite(entry) },
                            hasThread = thread != null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadRow(thread: NodeThread, onClick: () -> Unit) {
    Surface(
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("thread_${thread.profile}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(thread.profile, avatar = thread.avatar)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    thread.profile,
                    color = PrimaryText,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    thread.lastText.ifBlank { "Nessun messaggio" },
                    color = SecondaryText,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    ChatTime.listLabel(thread.lastTime),
                    color = SecondaryText,
                    style = MaterialTheme.typography.labelSmall,
                )
                if (thread.pending > 0) {
                    Surface(
                        color = Accent,
                        shape = CircleShape,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Text(
                            "${thread.pending}",
                            color = ScreenBackground,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddressBookRow(
    entry: AddressBookContact,
    onOpen: () -> Unit,
    onInvite: () -> Unit,
    hasThread: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = hasThread, onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(entry.name, small = true)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.name, color = PrimaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (entry.hasMyChat) "Su chatBox" else entry.phone,
                color = if (entry.hasMyChat) Accent else SecondaryText,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (hasThread) {
            TextButton(onClick = onOpen) { Text("Apri", color = Accent) }
        } else {
            TextButton(onClick = onInvite) { Text("Invita", color = Accent) }
        }
    }
}

@Composable
private fun ChatView(
    state: NodeUiState,
    thread: NodeThread,
    draft: String,
    onDraftChange: (String) -> Unit,
    showEmoji: Boolean,
    onToggleEmoji: () -> Unit,
    onEmojiSelect: (String) -> Unit,
    showAttach: Boolean,
    onAttachChange: (Boolean) -> Unit,
    showChatMenu: Boolean,
    onChatMenuChange: (Boolean) -> Unit,
    onSend: () -> Unit,
    onBack: () -> Unit,
    onPickMedia: () -> Unit,
    onPickDocument: () -> Unit,
    onTakePhoto: () -> Unit,
    onRecordVideo: () -> Unit,
    onPaste: () -> Unit,
    onSchedule: () -> Unit,
    onShowBot: () -> Unit,
    onShowApi: () -> Unit,
    onDeleteMessage: (NodeMessage) -> Unit,
    replyingTo: NodeMessage? = null,
    onReply: (NodeMessage) -> Unit = {},
    onCancelReply: () -> Unit = {},
    onReact: (messageId: String, emoji: String) -> Unit = { _, _ -> },
) {
    val listState = rememberLazyListState()
    val listScope = rememberCoroutineScope()
    val inputFocus = remember { FocusRequester() }
    var highlighted by remember { mutableStateOf<String?>(null) }
    // Posizione di ogni messaggio nella lista (le etichette dei giorni occupano una riga ciascuna).
    val positions = remember(state.messages) {
        var index = 0
        buildMap {
            state.messages.forEachIndexed { i, message ->
                if (ChatTime.startsNewDay(state.messages.getOrNull(i - 1)?.time, message.time)) index++
                put(message.id, index++)
            }
        }
    }
    LaunchedEffect(replyingTo?.id) {
        if (replyingTo != null) runCatching { inputFocus.requestFocus() }
    }
    LaunchedEffect(highlighted) {
        if (highlighted != null) {
            delay(1_400)
            highlighted = null
        }
    }
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.size + ChatTime.dayBreaks(state.messages.map { it.time }) - 1)
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = Panel, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("back_button")) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Torna alle chat",
                        tint = PrimaryText,
                    )
                }
                ProfileAvatar(thread.profile, small = true, avatar = thread.avatar)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        thread.profile,
                        color = PrimaryText,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (state.pending > 0) "${state.pending} in attesa di invio" else "Chat cifrata end-to-end",
                        color = SecondaryText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Box {
                    IconButton(onClick = { onChatMenuChange(true) }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Opzioni chat", tint = PrimaryText)
                    }
                    DropdownMenu(expanded = showChatMenu, onDismissRequest = { onChatMenuChange(false) }) {
                        DropdownMenuItem(
                            text = { Text("Programma messaggio") },
                            onClick = { onChatMenuChange(false); onSchedule() },
                        )
                        DropdownMenuItem(
                            text = { Text("Risposta automatica") },
                            onClick = { onChatMenuChange(false); onShowBot() },
                        )
                        DropdownMenuItem(
                            text = { Text("API / MCP") },
                            onClick = { onChatMenuChange(false); onShowApi() },
                        )
                    }
                }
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
                    "Scrivi il primo messaggio qui sotto.",
                    color = SecondaryText,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.messages.forEachIndexed { index, message ->
                    val previous = state.messages.getOrNull(index - 1)
                    if (ChatTime.startsNewDay(previous?.time, message.time)) {
                        item(key = "day-${message.id}") { DaySeparator(ChatTime.dayLabel(message.time)) }
                    }
                    item(key = message.id) {
                        MessageBubble(
                            message,
                            onLongClick = { onDeleteMessage(message) },
                            onReply = { onReply(message) },
                            onReact = { emoji -> onReact(message.id, emoji) },
                            highlighted = highlighted == message.id,
                            onQuoteClick = { id ->
                                positions[id]?.let { position ->
                                    listScope.launch { listState.animateScrollToItem(position) }
                                    highlighted = id
                                }
                            },
                        )
                    }
                }
            }
        }
        AnimatedVisibility(visible = showEmoji) {
            EmojiPicker(onSelect = onEmojiSelect)
        }
        replyingTo?.let { ReplyBar(it, onCancel = onCancelReply) }
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Surface(
                color = Panel,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Box {
                        IconButton(onClick = { onAttachChange(true) }) {
                            Icon(Icons.Filled.Add, contentDescription = "Allega", tint = Accent)
                        }
                        DropdownMenu(expanded = showAttach, onDismissRequest = { onAttachChange(false) }) {
                            DropdownMenuItem(
                                text = { Text("Foto o video dalla galleria") },
                                onClick = { onAttachChange(false); onPickMedia() },
                            )
                            DropdownMenuItem(
                                text = { Text("Documento") },
                                onClick = { onAttachChange(false); onPickDocument() },
                            )
                            DropdownMenuItem(
                                text = { Text("Scatta foto") },
                                onClick = { onAttachChange(false); onTakePhoto() },
                            )
                            DropdownMenuItem(
                                text = { Text("Registra video") },
                                onClick = { onAttachChange(false); onRecordVideo() },
                            )
                            DropdownMenuItem(
                                text = { Text("Incolla") },
                                onClick = { onAttachChange(false); onPaste() },
                            )
                        }
                    }
                    IconButton(onClick = onToggleEmoji, modifier = Modifier.testTag("emoji_button")) {
                        Text("😀", fontSize = 21.sp)
                    }
                    TextField(
                        value = draft,
                        onValueChange = onDraftChange,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp, max = 164.dp)
                            .focusRequester(inputFocus)
                            .testTag("message_input"),
                        placeholder = { Text("Messaggio", color = SecondaryText) },
                        maxLines = 6,
                        colors = TextFieldDefaults.colors(
                            focusedTextColor = PrimaryText,
                            unfocusedTextColor = PrimaryText,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            cursorColor = Accent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedPlaceholderColor = SecondaryText,
                            unfocusedPlaceholderColor = SecondaryText,
                        ),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = state.ready && draft.isNotBlank(),
                onClick = onSend,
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
                    IconButton(
                        onClick = { onSelect(emoji) },
                        modifier = Modifier.testTag("emoji_item_$emoji"),
                    ) {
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
private fun ProfileAvatar(profile: String, small: Boolean = false, avatar: ByteArray? = null) {
    val image = remember(avatar) {
        avatar?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() }
    }
    Surface(color = PanelLight, shape = CircleShape, modifier = Modifier.size(if (small) 42.dp else 52.dp)) {
        Box(contentAlignment = Alignment.Center) {
            if (image != null) {
                Image(
                    image,
                    contentDescription = "Foto di $profile",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
                return@Box
            }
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
private fun MessageBubble(
    message: NodeMessage,
    onLongClick: () -> Unit,
    onReply: () -> Unit = {},
    highlighted: Boolean = false,
    onQuoteClick: (String) -> Unit = {},
    onReact: (String) -> Unit = {},
) {
    var menuOpen by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val threshold = with(density) { 64.dp.toPx() }
    val maxDrag = with(density) { 96.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    val swipeScope = rememberCoroutineScope()
    fun release() {
        if (abs(drag) >= threshold) onReply()
        val from = drag
        swipeScope.launch { animate(from, 0f) { value, _ -> drag = value } }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("swipe_${message.id}")
            .pointerInput(message.id) {
                // Scorri il messaggio a destra o a sinistra per rispondere, come su WhatsApp.
                detectHorizontalDragGestures(
                    onDragEnd = { release() },
                    onDragCancel = { release() },
                ) { change, amount ->
                    change.consume()
                    val before = abs(drag) >= threshold
                    drag = (drag + amount).coerceIn(-maxDrag, maxDrag)
                    if (!before && abs(drag) >= threshold) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            },
    ) {
        if (drag != 0f) {
            Icon(
                painter = painterResource(R.drawable.ic_reply),
                contentDescription = null,
                tint = Accent.copy(alpha = (abs(drag) / threshold).coerceIn(0f, 1f)),
                modifier = Modifier
                    .align(if (drag > 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 8.dp)
                    .size(24.dp),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(drag.roundToInt(), 0) },
            horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start,
        ) {
            Box {
                Surface(
                    color = (if (message.mine) Outgoing else PanelLight).let { base ->
                        if (highlighted) lerp(base, Accent, 0.35f) else base
                    },
                    contentColor = PrimaryText,
                    shape = RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (message.mine) 20.dp else 6.dp,
                        bottomEnd = if (message.mine) 6.dp else 20.dp,
                    ),
                    modifier = Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            pickerOpen = true
                        },
                    ),
                ) {
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(IntrinsicSize.Max)) {
                        message.replyTo?.let { quote -> QuoteBlock(quote, onClick = { onQuoteClick(quote.id) }) }
                        if (message.mediaPath != null) {
                            MediaPreview(message)
                        } else {
                            Text(
                                message.text,
                                modifier = Modifier
                                    .align(Alignment.Start)
                                    .padding(start = 15.dp, end = 30.dp, top = 11.dp, bottom = 2.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                        MessageMeta(message)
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
                        ReactionPicker(
                            message,
                            onPick = { emoji ->
                                menuOpen = false
                                onReact(emoji)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Rispondi") },
                            onClick = {
                                menuOpen = false
                                onReply()
                            },
                        )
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
                DropdownMenu(
                    expanded = pickerOpen,
                    onDismissRequest = { pickerOpen = false },
                    modifier = Modifier.testTag("reaction_picker"),
                ) {
                    ReactionPicker(
                        message,
                        onPick = { emoji ->
                            pickerOpen = false
                            onReact(emoji)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Rispondi") },
                        onClick = {
                            pickerOpen = false
                            onReply()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Elimina") },
                        onClick = {
                            pickerOpen = false
                            onLongClick()
                        },
                    )
                }
            }
            if (message.reactions.isNotEmpty()) {
                ReactionChips(message, onReact)
            }
        }
    }
}

/** Riga di emoji rapide: toccarne una aggiunge la reazione (o la toglie se era già la tua). */
@Composable
private fun ReactionPicker(message: NodeMessage, onPick: (String) -> Unit) {
    val mine = message.reactions.firstOrNull { it.mine }?.emoji
    Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        QUICK_REACTIONS.forEach { emoji ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (emoji == mine) Accent.copy(alpha = 0.35f) else Color.Transparent)
                    .testTag("react_$emoji")
                    .clickable { onPick(emoji) },
            ) { Text(emoji, fontSize = 22.sp) }
        }
    }
}

/** Le reazioni sotto il fumetto, come su WhatsApp: emoji + quante persone l'hanno messa. */
@Composable
private fun ReactionChips(message: NodeMessage, onReact: (String) -> Unit) {
    Row(
        modifier = Modifier
            .offset(y = (-6).dp)
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        message.reactions.forEach { reaction ->
            Surface(
                color = if (reaction.mine) Accent.copy(alpha = 0.28f) else Panel,
                contentColor = PrimaryText,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ScreenBackground),
                modifier = Modifier
                    .testTag("reaction_chip_${reaction.emoji}")
                    .clickable { onReact(reaction.emoji) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(reaction.emoji, fontSize = 14.sp)
                    if (reaction.count > 1) {
                        Text(" ${reaction.count}", fontSize = 12.sp, color = SecondaryText)
                    }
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

@Composable
private fun ComputersDialog(
    state: NodeUiState,
    onLink: () -> Unit,
    onUnlink: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Computer collegati") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Usa chatBox anche sul computer, come Telegram Desktop. Apri chatBox sul PC o sul Mac " +
                        "e inquadra il QR che compare. Il computer passa dal telefono: tienilo acceso e connesso.",
                    color = SecondaryText,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (state.linkMessage.isNotBlank()) {
                    Text(state.linkMessage, color = Accent, style = MaterialTheme.typography.bodyMedium)
                }
                state.linkedComputers.forEach { computer ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PanelLight, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_desktop),
                            contentDescription = null,
                            tint = if (computer.connected) Accent else SecondaryText,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(computer.name, color = PrimaryText, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (computer.connected) "Connesso ora" else "Collegato il ${formatTime(computer.linkedAt)}",
                                color = SecondaryText,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        TextButton(onClick = { onUnlink(computer.deviceId) }) { Text("Scollega", color = Color(0xFFFB7185)) }
                    }
                }
                Button(
                    onClick = onLink,
                    modifier = Modifier.fillMaxWidth().testTag("link_computer_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = ScreenBackground),
                ) { Text("Collega un computer") }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Chiudi", color = Accent) } },
        containerColor = Panel,
        titleContentColor = PrimaryText,
        textContentColor = PrimaryText,
    )
}

@Composable
private fun UpdateDialog(
    update: UpdateUiState,
    onCheck: () -> Unit,
    onInstall: () -> Unit,
    onOpenPage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val release = update.available
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (release != null) "Nuova versione ${release.version}" else "Aggiornamenti") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (update.currentVersion.isNotBlank()) {
                    Text("Versione installata: ${update.currentVersion}", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                }
                when {
                    update.checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Controllo in corso…", color = PrimaryText)
                    }
                    release != null -> {
                        val notes = release.notes.lineSequence()
                            .map { it.trim().removePrefix("- ").removePrefix("### ").removePrefix("## ") }
                            .filter { it.isNotBlank() && !it.startsWith("|") }
                            .take(8)
                            .joinToString("\n")
                        if (notes.isNotBlank()) {
                            Text(notes, color = PrimaryText, style = MaterialTheme.typography.bodySmall)
                        }
                        val sizeMb = release.apkSize / (1024 * 1024)
                        if (sizeMb > 0) Text("Download: $sizeMb MB", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                    }
                    update.upToDate -> Text("Hai già l'ultima versione.", color = PrimaryText)
                }
                update.progress?.let { progress ->
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().testTag("update_progress"),
                        color = Accent,
                        trackColor = PanelLight,
                    )
                    Text("Download ${(progress * 100).toInt()}%", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                }
                if (update.message.isNotBlank()) {
                    Text(update.message, color = Accent, style = MaterialTheme.typography.bodyMedium)
                }
                if (release != null) {
                    Button(
                        onClick = onInstall,
                        enabled = update.progress == null,
                        modifier = Modifier.fillMaxWidth().testTag("install_update_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = ScreenBackground),
                    ) { Text("Aggiorna ora") }
                    TextButton(onClick = { onOpenPage(release.pageUrl) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Apri la pagina della versione", color = SecondaryText)
                    }
                } else if (!update.checking) {
                    Button(
                        onClick = onCheck,
                        modifier = Modifier.fillMaxWidth().testTag("check_update_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = PanelLight, contentColor = PrimaryText),
                    ) { Text("Controlla di nuovo") }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Chiudi", color = Accent) } },
        containerColor = Panel,
        titleContentColor = PrimaryText,
        textContentColor = PrimaryText,
    )
}

@Composable
private fun MessageMeta(message: NodeMessage) {
    val clock = ChatTime.clock(message.time)
    if (clock.isEmpty() && !message.mine) return
    val tint = if (message.mine) Color.White.copy(alpha = 0.7f) else SecondaryText
    Row(
        modifier = Modifier
            .padding(start = 15.dp, end = 10.dp, bottom = 6.dp, top = 2.dp)
            .testTag("message_meta"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (clock.isNotEmpty()) Text(clock, color = tint, fontSize = 11.sp)
        if (message.mine) {
            Spacer(Modifier.width(4.dp))
            Text(
                if (message.pending) "🕓" else "✓",
                color = tint,
                fontSize = 11.sp,
                modifier = Modifier.semantics {
                    contentDescription = if (message.pending) "In attesa di consegna" else "Consegnato"
                },
            )
        }
    }
}

@Composable
private fun DaySeparator(label: String) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            label,
            color = SecondaryText,
            fontSize = 12.sp,
            modifier = Modifier
                .background(PanelLight, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("day_separator"),
        )
    }
}

@Composable
private fun QuoteBlock(quote: QuotedMessage, onClick: () -> Unit) {
    val barColor = if (quote.mine) Accent else Color(0xFFF59E0B)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.2f))
            .clickable(onClick = onClick)
            .height(IntrinsicSize.Min)
            .testTag("quote_block"),
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(barColor),
        )
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
            Text(quote.sender, color = barColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                quote.text,
                color = PrimaryText.copy(alpha = 0.8f),
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ReplyBar(message: NodeMessage, onCancel: () -> Unit) {
    val sender = if (message.mine) "Tu" else message.sender
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Panel)
            .height(IntrinsicSize.Min)
            .testTag("reply_bar"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(if (message.mine) Accent else Color(0xFFF59E0B)),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text("Rispondi a $sender", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(
                quotePreview(message.contentType, message.text),
                color = SecondaryText,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onCancel, modifier = Modifier.testTag("cancel_reply")) {
            Icon(Icons.Filled.Close, contentDescription = "Annulla risposta", tint = SecondaryText)
        }
    }
}
