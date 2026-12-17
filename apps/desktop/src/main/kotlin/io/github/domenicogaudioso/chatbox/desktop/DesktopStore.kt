package io.github.domenicogaudioso.chatbox.desktop

import io.github.domenicogaudioso.mychat.link.DescriptorJson
import io.github.domenicogaudioso.mychat.p2p.SignedDescriptor
import io.github.domenicogaudioso.mychat.p2p.TransportCrypto
import io.github.domenicogaudioso.mychat.p2p.TransportIdentity
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.security.KeyPair
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID

/** Cartella dati dell'utente, secondo le convenzioni di ogni sistema. */
object AppPaths {
    val dataDir: File by lazy {
        System.getenv("CHATBOX_HOME")?.let { return@lazy File(it).also(File::mkdirs) }
        val home = System.getProperty("user.home")
        val os = System.getProperty("os.name").lowercase()
        val dir = when {
            os.contains("win") -> File(System.getenv("APPDATA") ?: "$home\\AppData\\Roaming", "chatBox")
            os.contains("mac") -> File(home, "Library/Application Support/chatBox")
            else -> File(System.getenv("XDG_DATA_HOME") ?: "$home/.local/share", "chatbox")
        }
        dir.mkdirs()
        restrict(dir)
        dir
    }

    /** Solo l'utente corrente può leggere i file con le chiavi (dove il sistema lo consente). */
    fun restrict(file: File) {
        runCatching {
            val permissions = if (file.isDirectory) {
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE)
            } else {
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
            }
            Files.setPosixFilePermissions(file.toPath(), permissions)
        }
    }
}

data class PairedPhone(val descriptor: SignedDescriptor, val profile: String)

/** Identità del computer e telefono abbinato, salvati nella cartella dati. */
class DesktopStore(private val dir: File = AppPaths.dataDir) {
    private val identityFile = File(dir, "identity.json")
    private val phoneFile = File(dir, "phone.json")

    @Synchronized
    fun identity(): TransportIdentity {
        if (identityFile.exists()) {
            val json = JSONObject(identityFile.readText())
            val factory = TransportCrypto.keyFactory()
            return TransportIdentity(
                json.getString("deviceId"),
                KeyPair(
                    factory.generatePublic(X509EncodedKeySpec(json.getString("public").decoded())),
                    factory.generatePrivate(PKCS8EncodedKeySpec(json.getString("private").decoded())),
                ),
            )
        }
        val identity = TransportIdentity.generate("desktop-${UUID.randomUUID()}")
        write(
            identityFile,
            JSONObject()
                .put("deviceId", identity.deviceId)
                .put("public", identity.publicKey.encoded.encoded())
                .put("private", identity.keyPair.private.encoded.encoded()),
        )
        return identity
    }

    @Synchronized
    fun phone(): PairedPhone? = runCatching {
        val json = JSONObject(phoneFile.readText())
        PairedPhone(DescriptorJson.fromJson(json.getJSONObject("descriptor")), json.optString("profile", "Telefono"))
    }.getOrNull()

    @Synchronized
    fun savePhone(phone: PairedPhone) {
        write(phoneFile, JSONObject().put("descriptor", DescriptorJson.toJson(phone.descriptor)).put("profile", phone.profile))
    }

    @Synchronized
    fun forgetPhone() {
        phoneFile.delete()
    }

    fun computerName(): String {
        val user = System.getProperty("user.name").orEmpty().replaceFirstChar { it.uppercase() }
        val os = System.getProperty("os.name").orEmpty().let {
            when {
                it.lowercase().contains("win") -> "Windows"
                it.lowercase().contains("mac") -> "Mac"
                else -> "Linux"
            }
        }
        val host = runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()
            ?.substringBefore('.')?.takeIf { it.isNotBlank() && it != "localhost" }
        return listOfNotNull(host ?: user.takeIf { it.isNotBlank() }, os).joinToString(" · ").take(60)
    }

    private fun write(file: File, json: JSONObject) {
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(json.toString())
        AppPaths.restrict(temp)
        if (!temp.renameTo(file)) {
            file.delete()
            temp.renameTo(file)
        }
    }

    private fun ByteArray.encoded() = Base64.getEncoder().encodeToString(this)!!
    private fun String.decoded() = Base64.getDecoder().decode(this)!!
}
