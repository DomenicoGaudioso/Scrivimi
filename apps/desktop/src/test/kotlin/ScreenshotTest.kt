package io.github.domenicogaudioso.chatbox.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Genera anteprime dell'interfaccia: ./gradlew :apps:desktop:test -Dchatbox.screenshots=DIR */
class ScreenshotTest {
    @Test
    fun renderScreens() {
        val out = System.getProperty("chatbox.screenshots")
        assumeTrue(out != null)
        val dir = File(out!!).apply { mkdirs() }
        val controller = LinkController(DesktopStore(Files.createTempDirectory("shot").toFile()))
        val now = System.currentTimeMillis()
        val threads = listOf(
            ChatThread("anna", "Anna Rossi", "Perfetto, ci vediamo in cantiere", now - 60_000, 0),
            ChatThread("marco", "Marco Bianchi", "📄 Relazione_calcolo.pdf", now - 3_600_000, 0),
            ChatThread("lucia", "Lucia Verdi", "Grazie mille!", now - 90_000_000, 1),
        )
        val messages = listOf(
            ChatMessage("1", false, "Anna", "Ciao! Hai visto le tavole aggiornate del ponte?", "TEXT", now - 600_000, false,
                reactions = listOf(ReactionChip("❤️", 1, true))),
            ChatMessage(
                "2", true, "Domenico", "Sì, le ho appena controllate dal computer 👍", "TEXT", now - 540_000, false,
                reactions = listOf(ReactionChip("👍", 1, false)),
                replyTo = Quote("1", "Anna", "Ciao! Hai visto le tavole aggiornate del ponte?", false),
            ),
            ChatMessage("3", false, "Anna", "Relazione_calcolo.pdf", "DOCUMENT", now - 300_000, false),
            ChatMessage("4", true, "Domenico", "Perfetto, ci vediamo in cantiere alle 9", "TEXT", now - 60_000, true),
        )
        // Foto finta per Anna: un cerchio arancione con una "A", come se arrivasse dal suo telefono.
        val photo = java.awt.image.BufferedImage(96, 96, java.awt.image.BufferedImage.TYPE_INT_RGB).let { img ->
            val g = img.createGraphics()
            g.color = java.awt.Color(232, 121, 52); g.fillRect(0, 0, 96, 96)
            g.color = java.awt.Color(255, 236, 210); g.fillOval(28, 14, 40, 40); g.fillOval(14, 58, 68, 60)
            g.dispose()
            java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(img, "png", it) }.toByteArray()
        }
        val states = mapOf(
            "desktop-avvio" to DesktopState(phase = Phase.STARTING, status = "Connessione a Tor 45% · Loading relay descriptors", torProgress = 45),
            "desktop-abbinamento" to DesktopState(
                phase = Phase.PAIRING,
                linkCode = "chatbox-link:H4sIAAAAAAAA_esempio_di_codice_di_collegamento_per_anteprima_0123456789",
                verificationCode = "482915",
                computerName = "PC-UFFICIO · Windows",
            ),
            "desktop-chat" to DesktopState(
                phase = Phase.ONLINE, phoneProfile = "Domenico", threads = threads, openContact = "anna", messages = messages,
                images = mapOf(avatarKey("anna") to photo),
            ),
        )
        states.forEach { (name, state) ->
            ImageComposeScene(1100, 720, Density(1f)) { ChatBoxApp(state, controller, null) }.use { scene ->
                scene.render()
                val image = scene.render(500_000_000)
                File(dir, "$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        }
    }
}
