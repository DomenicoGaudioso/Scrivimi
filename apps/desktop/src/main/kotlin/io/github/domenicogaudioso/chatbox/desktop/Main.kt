package io.github.domenicogaudioso.chatbox.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    val controller = remember { LinkController() }
    val state by controller.state.collectAsState()
    val windowState = rememberWindowState(size = DpSize(1100.dp, 740.dp))
    val trayState = rememberTrayState()
    val icon = painterResource("chatbox-icon.png")
    val focused = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
    var visible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        controller.onIncoming = { notice ->
            // Notifica di sistema se la finestra non è in primo piano o la chat non è quella aperta.
            if (!focused.get() || controller.state.value.openContact != notice.contactId) {
                val title = notice.name.ifBlank { "chatBox" }
                if (isTraySupported) {
                    trayState.sendNotification(Notification(title, notice.text, Notification.Type.None))
                } else {
                    // Desktop Linux senza area di notifica (es. GNOME): notifica di sistema via notify-send.
                    runCatching { ProcessBuilder("notify-send", "-a", "chatBox", title, notice.text).start() }
                }
            }
        }
        controller.start()
    }

    if (isTraySupported) Tray(
        icon = icon,
        state = trayState,
        tooltip = "chatBox",
        onAction = { visible = true; windowState.isMinimized = false },
        menu = {
            Item("Apri chatBox", onClick = { visible = true; windowState.isMinimized = false })
            Item("Esci", onClick = {
                controller.close()
                exitApplication()
            })
        },
    )

    Window(
        onCloseRequest = {
            // Come Telegram: con l'area di notifica disponibile la chiusura nasconde la finestra
            // e chatBox continua a ricevere messaggi; si esce dal menu "Esci".
            if (isTraySupported) {
                visible = false
            } else {
                controller.close()
                exitApplication()
            }
        },
        visible = visible,
        state = windowState,
        title = if (state.phoneProfile.isNotBlank()) "chatBox · ${state.phoneProfile}" else "chatBox",
        icon = icon,
    ) {
        LaunchedEffect(window) {
            window.minimumSize = java.awt.Dimension(760, 520)
            window.addWindowFocusListener(object : java.awt.event.WindowFocusListener {
                override fun windowGainedFocus(e: java.awt.event.WindowEvent?) = focused.set(true)
                override fun windowLostFocus(e: java.awt.event.WindowEvent?) = focused.set(false)
            })
        }
        ChatBoxApp(state, controller, window)
    }
}
