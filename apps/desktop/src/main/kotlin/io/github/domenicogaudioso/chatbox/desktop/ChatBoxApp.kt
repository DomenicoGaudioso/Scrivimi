package io.github.domenicogaudioso.chatbox.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.github.domenicogaudioso.mychat.link.ChatTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.awt.image.BufferedImage
import java.io.File

// Palette civilBox: blu navy, teal e cartone.
private val Navy = Color(0xFF16212E)
private val NavyPanel = Color(0xFF1F2D3D)
private val NavyLight = Color(0xFF2A3E54)
private val Teal = Color(0xFF3AA3B3)
private val TealDark = Color(0xFF257883)
private val Cardboard = Color(0xFFE9A15A)
private val TextPrimary = Color(0xFFEFF5F8)
private val TextSecondary = Color(0xFF9DB0C2)
private val Danger = Color(0xFFFB7185)

@Composable
fun ChatBoxApp(state: DesktopState, controller: LinkController, frame: Frame?) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Teal,
            background = Navy,
            surface = NavyPanel,
            onSurface = TextPrimary,
            onBackground = TextPrimary,
        ),
    ) {
        Box(Modifier.fillMaxSize().background(Navy)) {
            when {
                state.phase == Phase.ERROR -> CenterCard {
                    Logo(72)
                    Text("chatBox non è riuscito a partire", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(state.error ?: state.status, color = TextSecondary, textAlign = TextAlign.Center)
                }
                state.phase == Phase.STARTING -> CenterCard {
                    Logo(72)
                    Text("chatBox", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(state.status, color = TextSecondary)
                    LinearProgressIndicator(
                        progress = { state.torProgress / 100f },
                        modifier = Modifier.width(280.dp),
                        color = Teal,
                        trackColor = NavyLight,
                    )
                }
                state.phase == Phase.PAIRING -> PairingScreen(state)
                else -> MainScreen(state, controller, frame)
            }
            state.error?.takeIf { state.phase != Phase.ERROR }?.let { message ->
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(18.dp)
                        .background(Color(0xFF3B1F2B), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(message, color = TextPrimary, modifier = Modifier.widthIn(max = 520.dp))
                    IconButton(onClick = controller::dismissError) { Icon(Icons.Filled.Close, "Chiudi", tint = TextSecondary) }
                }
            }
        }
    }
}

@Composable
private fun CenterCard(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.background(NavyPanel, RoundedCornerShape(24.dp)).padding(36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) { content() }
    }
}

@Composable
private fun Logo(size: Int) {
    Image(painterResource("chatbox-icon.png"), contentDescription = "chatBox", modifier = Modifier.size(size.dp))
}

@Composable
private fun PairingScreen(state: DesktopState) {
    val qr = remember(state.linkCode) { state.linkCode?.let { qrBitmap(it, 520) } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier.background(NavyPanel, RoundedCornerShape(28.dp)).padding(40.dp),
            horizontalArrangement = Arrangement.spacedBy(40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(52)
                    Spacer(Modifier.width(12.dp))
                    Text("chatBox", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
                Text("Usa chatBox sul computer", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Step(1, "Apri chatBox sul telefono")
                Step(2, "Tocca l'icona del computer in alto, poi «Collega un computer»")
                Step(3, "Inquadra questo QR")
                Text(
                    "Le chat restano sul telefono e arrivano qui cifrate attraverso Tor. Nessun server.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                )
                if (state.verificationCode.isNotBlank()) {
                    Text(
                        "Codice di verifica: ${state.verificationCode} — deve coincidere con quello mostrato dal telefono.",
                        color = Cardboard,
                        fontSize = 13.sp,
                    )
                }
                Text("Questo computer: ${state.computerName}", color = TextSecondary, fontSize = 12.sp)
            }
            Box(
                modifier = Modifier.size(300.dp).background(Color.White, RoundedCornerShape(20.dp)).padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (qr != null) {
                    Image(qr, "QR di collegamento", modifier = Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
                } else {
                    Text("Preparazione del QR…", color = Navy)
                }
            }
        }
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(Teal, CircleShape), contentAlignment = Alignment.Center) {
            Text("$number", color = Navy, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Text(text, color = TextPrimary)
    }
}

@Composable
private fun MainScreen(state: DesktopState, controller: LinkController, frame: Frame?) {
    Row(Modifier.fillMaxSize()) {
        Sidebar(state, controller, Modifier.width(330.dp).fillMaxHeight())
        Box(Modifier.width(1.dp).fillMaxHeight().background(NavyLight))
        val open = state.threads.firstOrNull { it.id == state.openContact }
        if (open == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Logo(96)
                    Text("Seleziona una chat per iniziare", color = TextSecondary)
                }
            }
        } else {
            Conversation(state, open, controller, frame)
        }
    }
}

@Composable
private fun Sidebar(state: DesktopState, controller: LinkController, modifier: Modifier) {
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var confirmUnlink by remember { mutableStateOf(false) }
    Column(modifier.background(NavyPanel)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(state.phoneProfile, state.avatar, 44)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(state.phoneProfile.ifBlank { "chatBox" }, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val online = state.phase == Phase.ONLINE
                    Box(Modifier.size(8.dp).background(if (online) Color(0xFF4ADE80) else Cardboard, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (online) "Telefono connesso" else state.status,
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Menu", tint = TextSecondary) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Scollega questo computer") }, onClick = { menu = false; confirmUnlink = true })
                }
            }
        }
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            placeholder = { Text("Cerca", color = TextSecondary) },
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = TextSecondary) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors(),
        )
        Spacer(Modifier.height(8.dp))
        val visible = state.threads.filter {
            query.isBlank() || it.name.contains(query, true) || it.lastText.contains(query, true)
        }
        if (visible.isEmpty()) {
            Text(
                if (state.phase == Phase.ONLINE) "Nessuna chat. Aggiungi contatti dal telefono." else "In attesa del telefono…",
                color = TextSecondary,
                modifier = Modifier.padding(20.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(visible, key = { it.id }) { thread ->
                val selected = thread.id == state.openContact
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) TealDark else Color.Transparent)
                        .clickable { controller.openChat(thread.id) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(thread.name, state.images[avatarKey(thread.id)], 46)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                thread.name,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(ChatTime.listLabel(thread.lastTime), color = if (selected) TextPrimary else TextSecondary, fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                thread.lastText,
                                color = if (selected) TextPrimary else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f),
                            )
                            if (thread.pending > 0) {
                                Text("🕓", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmUnlink) {
        AlertDialog(
            onDismissRequest = { confirmUnlink = false },
            title = { Text("Scollegare questo computer?") },
            text = { Text("Le chat restano sul telefono. Per usare di nuovo chatBox qui dovrai inquadrare un nuovo QR.") },
            confirmButton = {
                TextButton(onClick = { confirmUnlink = false; controller.unlink() }) { Text("Scollega", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmUnlink = false }) { Text("Annulla") } },
        )
    }
}

@Composable
private fun Conversation(state: DesktopState, thread: ChatThread, controller: LinkController, frame: Frame?) {
    var draft by remember(thread.id) { mutableStateOf("") }
    var replyingTo by remember(thread.id) { mutableStateOf<ChatMessage?>(null) }
    var highlighted by remember(thread.id) { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val listScope = rememberCoroutineScope()
    // Posizione di ogni messaggio nella lista: 1 per lo spazio in cima, più le etichette dei giorni.
    val positions = remember(state.messages) {
        var index = 1
        buildMap {
            state.messages.forEachIndexed { i, message ->
                if (ChatTime.startsNewDay(state.messages.getOrNull(i - 1)?.time, message.time)) index++
                put(message.id, index++)
            }
        }
    }
    LaunchedEffect(highlighted) {
        if (highlighted != null) {
            delay(1_400)
            highlighted = null
        }
    }
    LaunchedEffect(state.messages.size, thread.id) {
        if (state.messages.isNotEmpty()) {
            // +1 per lo spazio in cima alla lista
            listState.scrollToItem(state.messages.size + ChatTime.dayBreaks(state.messages.map { it.time }))
        }
    }
    fun submit() {
        if (draft.isNotBlank()) {
            controller.send(draft, replyingTo?.id)
            draft = ""
            replyingTo = null
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(NavyPanel).padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(thread.name, state.images[avatarKey(thread.id)], 40)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(thread.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text("Cifrata end-to-end · via ${state.phoneProfile}", color = TextSecondary, fontSize = 12.sp)
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { Spacer(Modifier.height(12.dp)) }
            state.messages.forEachIndexed { index, message ->
                val previous = state.messages.getOrNull(index - 1)
                if (ChatTime.startsNewDay(previous?.time, message.time)) {
                    item(key = "day-${message.id}") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text(
                                ChatTime.dayLabel(message.time),
                                color = TextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.background(NavyLight, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                item(key = message.id) {
                    MessageBubble(
                        message,
                        state.images[message.id],
                        onSave = { chooseSaveFile(frame, message.text)?.let { controller.saveMedia(message.id, it) } },
                        onReply = { replyingTo = message },
                        onReact = { emoji -> controller.react(message.id, emoji) },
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
            item { Spacer(Modifier.height(12.dp)) }
        }
        replyingTo?.let { reply ->
            Row(
                Modifier.fillMaxWidth().background(NavyPanel).padding(start = 14.dp, end = 8.dp, top = 8.dp).height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(4.dp).fillMaxHeight().background(if (reply.mine) Teal else Cardboard))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("Rispondi a ${if (reply.mine) "Tu" else reply.sender}", color = Teal, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(quoteText(reply), color = TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { replyingTo = null }) { Icon(Icons.Filled.Close, "Annulla risposta", tint = TextSecondary) }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(NavyPanel).padding(10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            IconButton(onClick = { chooseFile(frame)?.let(controller::sendFile) }) {
                Icon(Icons.Filled.Add, "Allega file", tint = TextSecondary)
            }
            TextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f).heightIn(min = 52.dp, max = 180.dp).onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Enter && !event.isShiftPressed) {
                        submit()
                        true
                    } else if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && replyingTo != null) {
                        replyingTo = null
                        true
                    } else {
                        false
                    }
                },
                placeholder = { Text("Scrivi un messaggio…", color = TextSecondary) },
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors(),
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = ::submit,
                modifier = Modifier.size(52.dp).background(if (draft.isBlank()) NavyLight else Teal, CircleShape),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, "Invia", tint = if (draft.isBlank()) TextSecondary else Navy)
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    image: ByteArray?,
    onSave: () -> Unit,
    onReply: () -> Unit = {},
    onReact: (String) -> Unit = {},
    highlighted: Boolean = false,
    onQuoteClick: (String) -> Unit = {},
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var picker by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().hoverable(hover),
        horizontalArrangement = if (message.mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Al passaggio del mouse compare "Rispondi", come su WhatsApp Desktop.
        val replyButton = @Composable {
            Row(Modifier.width(64.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (hovered || picker) {
                    Box {
                        Text(
                            "☺",
                            color = TextSecondary,
                            fontSize = 18.sp,
                            modifier = Modifier.clip(CircleShape).clickable { picker = true }.padding(4.dp),
                        )
                        DropdownMenu(expanded = picker, onDismissRequest = { picker = false }) {
                            val mine = message.reactions.firstOrNull { it.mine }?.emoji
                            Row(Modifier.padding(horizontal = 6.dp)) {
                                QUICK_REACTIONS.forEach { emoji ->
                                    Text(
                                        emoji,
                                        fontSize = 22.sp,
                                        modifier = Modifier.clip(CircleShape)
                                            .background(if (emoji == mine) Teal.copy(alpha = 0.3f) else Color.Transparent)
                                            .clickable {
                                                picker = false
                                                onReact(emoji)
                                            }
                                            .padding(6.dp),
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        "↩",
                        color = TextSecondary,
                        fontSize = 18.sp,
                        modifier = Modifier.clip(CircleShape).clickable(onClick = onReply).padding(4.dp),
                    )
                }
            }
        }
        if (message.mine) replyButton()
        Column(horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp).width(IntrinsicSize.Max)
                .background(
                    (if (message.mine) TealDark else NavyLight).let { if (highlighted) lerp(it, Teal, 0.35f) else it },
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (message.mine) 18.dp else 4.dp,
                        bottomEnd = if (message.mine) 4.dp else 18.dp,
                    ),
                )
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            message.replyTo?.let { quote ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.2f)).clickable { onQuoteClick(quote.id) }.height(IntrinsicSize.Min),
                ) {
                    Box(Modifier.width(4.dp).fillMaxHeight().background(if (quote.mine) Teal else Cardboard))
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                        Text(quote.sender, color = if (quote.mine) Teal else Cardboard, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(quote.text, color = TextPrimary.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            when {
                message.type == "IMAGE" && image != null -> {
                    val bitmap = remember(image) { runCatching { org.jetbrains.skia.Image.makeFromEncoded(image).toComposeImageBitmap() }.getOrNull() }
                    if (bitmap != null) {
                        Image(
                            bitmap,
                            message.text,
                            modifier = Modifier.widthIn(max = 360.dp).heightIn(max = 320.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onSave),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Attachment("📷", message.text, onSave)
                    }
                }
                message.type == "IMAGE" -> Attachment("📷", "Caricamento foto…", onSave)
                message.type == "VIDEO" -> Attachment("🎬", message.text, onSave)
                message.type == "DOCUMENT" -> Attachment("📄", message.text, onSave)
                message.type == "CONTACT_REQUEST" -> Text(
                    if (message.mine) "Invito inviato" else message.text.ifBlank { "Invito accettato" },
                    color = TextSecondary,
                    fontSize = 14.sp,
                )
                else -> Text(message.text, color = TextPrimary, fontSize = 15.sp)
            }
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                Text(ChatTime.clock(message.time), color = TextSecondary, fontSize = 11.sp)
                if (message.mine) {
                    Spacer(Modifier.width(4.dp))
                    Text(if (message.pending) "🕓" else "✓", color = TextSecondary, fontSize = 11.sp)
                }
            }
        }
        if (message.reactions.isNotEmpty()) {
            Row(Modifier.offset(y = (-4).dp).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                message.reactions.forEach { reaction ->
                    Text(
                        reaction.emoji + if (reaction.count > 1) " ${reaction.count}" else "",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .background(if (reaction.mine) Teal.copy(alpha = 0.3f) else NavyPanel)
                            .border(1.dp, Navy, RoundedCornerShape(10.dp))
                            .clickable { onReact(reaction.emoji) }
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
        }
        if (!message.mine) replyButton()
    }
}

/** Testo breve del messaggio a cui si risponde. */
internal fun quoteText(message: ChatMessage): String = when (message.type) {
    "IMAGE" -> "📷 Foto"
    "VIDEO" -> "🎬 Video"
    "DOCUMENT" -> "📄 ${message.text}"
    else -> message.text.replace('\n', ' ')
}

@Composable
private fun Attachment(icon: String, name: String, onSave: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onSave)
            .border(1.dp, TextSecondary.copy(alpha = 0.3f), RoundedCornerShape(12.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, fontSize = 22.sp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(name, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Clicca per salvare e aprire", color = TextSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Avatar(name: String, photo: ByteArray?, size: Int) {
    val bitmap = remember(photo) {
        photo?.let { runCatching { org.jetbrains.skia.Image.makeFromEncoded(it).toComposeImageBitmap() }.getOrNull() }
    }
    if (bitmap != null) {
        Image(bitmap, name, modifier = Modifier.size(size.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        return
    }
    val palette = listOf(Teal, Cardboard, Color(0xFF8B9DF7), Color(0xFFF472B6), Color(0xFF4ADE80), Color(0xFFFBBF24))
    val color = palette[(name.hashCode() and 0x7FFFFFFF) % palette.size]
    Box(Modifier.size(size.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Text(
            name.trim().split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" },
            color = Navy,
            fontWeight = FontWeight.Bold,
            fontSize = (size / 2.6).sp,
        )
    }
}

@Composable
private fun fieldColors() = TextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedContainerColor = NavyLight,
    unfocusedContainerColor = NavyLight,
    cursorColor = Teal,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
)

internal fun qrBitmap(text: String, size: Int): ImageBitmap {
    val matrix = QRCodeWriter().encode(
        text,
        BarcodeFormat.QR_CODE,
        size,
        size,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 1),
    )
    val image = BufferedImage(matrix.width, matrix.height, BufferedImage.TYPE_INT_RGB)
    for (x in 0 until matrix.width) for (y in 0 until matrix.height) {
        image.setRGB(x, y, if (matrix[x, y]) 0x16212E else 0xFFFFFF)
    }
    return image.toComposeImageBitmap()
}

private fun chooseFile(frame: Frame?): File? {
    val dialog = FileDialog(frame, "Scegli un file da inviare", FileDialog.LOAD)
    dialog.isVisible = true
    return dialog.file?.let { File(dialog.directory, it) }
}

private fun chooseSaveFile(frame: Frame?, suggested: String): File? {
    val dialog = FileDialog(frame, "Salva allegato", FileDialog.SAVE)
    dialog.file = suggested.ifBlank { "allegato" }
    dialog.isVisible = true
    return dialog.file?.let { File(dialog.directory, it) }
}
