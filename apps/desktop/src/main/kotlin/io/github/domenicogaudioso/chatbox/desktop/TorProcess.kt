package io.github.domenicogaudioso.chatbox.desktop

import java.io.File
import java.net.ServerSocket
import java.util.concurrent.TimeUnit

class TorRuntime(val socksPort: Int, val onionHostname: String, private val process: Process) : AutoCloseable {
    val isAlive: Boolean get() = process.isAlive
    override fun close() {
        process.destroy()
        if (!process.waitFor(5, TimeUnit.SECONDS)) process.destroyForcibly()
    }
}

/**
 * Avvia il Tor ufficiale incluso nell'app (Tor Expert Bundle) come processo figlio.
 * Pubblica anche un piccolo servizio onion, usato solo per ricevere l'abbinamento dal telefono.
 */
class TorProcess(private val dataDir: File) {
    private val windows = System.getProperty("os.name").lowercase().contains("win")
    private val mac = System.getProperty("os.name").lowercase().contains("mac")

    fun start(pairingPort: Int, onProgress: (Int, String) -> Unit): TorRuntime {
        val binary = locateTor() ?: error(
            "Tor non trovato. Reinstalla chatBox oppure indica il percorso con la variabile CHATBOX_TOR.",
        )
        val torData = File(dataDir, "tor").apply { mkdirs(); AppPaths.restrict(this) }
        val serviceDir = File(dataDir, "pairing-onion").apply { mkdirs(); AppPaths.restrict(this) }
        val socksPort = freePort()
        val command = mutableListOf(
            binary.absolutePath,
            "--ignore-missing-torrc", "-f", File(torData, "torrc-none").absolutePath,
            "--SocksPort", "127.0.0.1:$socksPort",
            "--DataDirectory", torData.absolutePath,
            "--HiddenServiceDir", serviceDir.absolutePath,
            "--HiddenServicePort", "80 127.0.0.1:$pairingPort",
            "--ClientOnly", "1",
            "--Log", "notice stdout",
            "--__OwningControllerProcess", ProcessHandle.current().pid().toString(),
        )
        listOfNotNull(
            System.getProperty("compose.application.resources.dir")?.let { File(it, "data/geoip") },
            File(binary.parentFile.parentFile, "data/geoip"),
        ).firstOrNull { it.exists() }?.let {
            command += listOf("--GeoIPFile", it.absolutePath, "--GeoIPv6File", File(it.parentFile, "geoip6").absolutePath)
        }
        // Reti aziendali: proxy HTTPS opzionale (es. CHATBOX_TOR_HTTPS_PROXY=127.0.0.1:3128).
        System.getenv("CHATBOX_TOR_HTTPS_PROXY")?.takeIf { it.isNotBlank() }?.let { command += listOf("--HTTPSProxy", it) }
        val builder = ProcessBuilder(command).redirectErrorStream(true)
        val libraryPath = binary.parentFile.absolutePath
        when {
            mac -> builder.environment()["DYLD_LIBRARY_PATH"] = libraryPath
            !windows -> builder.environment()["LD_LIBRARY_PATH"] = libraryPath
        }
        val process = builder.start()
        Runtime.getRuntime().addShutdownHook(Thread { process.destroy() })
        val bootstrap = Regex("Bootstrapped (\\d+)%[^:]*: ?(.*)")
        var progress = 0
        val log = ArrayDeque<String>()
        process.inputStream.bufferedReader().let { reader ->
            while (progress < 100) {
                val line = reader.readLine() ?: break
                log.addLast(line)
                if (log.size > 20) log.removeFirst()
                bootstrap.find(line)?.let { match ->
                    progress = match.groupValues[1].toInt()
                    onProgress(progress, match.groupValues[2])
                }
            }
            // Continua a svuotare l'output, altrimenti Tor si blocca quando il buffer si riempie.
            Thread({ runCatching { reader.forEachLine { } } }, "tor-log").apply { isDaemon = true }.start()
        }
        if (progress < 100) {
            process.destroyForcibly()
            error("Tor non è partito: ${log.lastOrNull() ?: "nessun output"}")
        }
        val hostnameFile = File(serviceDir, "hostname")
        val deadline = System.currentTimeMillis() + 30_000
        while (!hostnameFile.exists() && System.currentTimeMillis() < deadline) Thread.sleep(200)
        check(hostnameFile.exists()) { "Il servizio onion di abbinamento non è stato creato" }
        return TorRuntime(socksPort, hostnameFile.readText().trim(), process)
    }

    private fun locateTor(): File? {
        val exe = if (windows) "tor.exe" else "tor"
        val candidates = buildList {
            System.getenv("CHATBOX_TOR")?.let { add(File(it)) }
            System.getProperty("compose.application.resources.dir")?.let { add(File(it, "tor/$exe")) }
            System.getenv("PATH")?.split(File.pathSeparator)?.forEach { add(File(it, exe)) }
        }
        val found = candidates.firstOrNull { it.isFile } ?: return null
        if (found.canExecute()) return found
        // Alcuni pacchetti perdono il permesso di esecuzione: copiamo Tor nella cartella dati.
        val copy = File(dataDir, "tor-bin").apply { deleteRecursively(); mkdirs() }
        found.parentFile.listFiles()?.filter { it.isFile }?.forEach { source ->
            source.copyTo(File(copy, source.name), overwrite = true).setExecutable(true, true)
        }
        return File(copy, exe)
    }

    companion object {
        fun freePort(): Int = ServerSocket(0).use { it.localPort }
    }
}
