import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.URI
import java.security.MessageDigest

// chatBox desktop (Windows, macOS, Linux): client collegato al telefono, come Telegram Desktop.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core:transport"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.compose.material:material-icons-core:1.7.3")
    implementation(libs.org.json)
    implementation(libs.zxing.core)
    implementation(libs.kotlinx.coroutines.swing)
    testImplementation(libs.junit)
}

// ---- Tor ufficiale (Tor Expert Bundle), scaricato e verificato con SHA-256 ----
val torVersion = "16.0.4"
val torBundles = mapOf(
    "linux-x64" to ("linux-x86_64" to "a5ac5838df392c793e98170ff86b4de01d85e9ac11a6471e5c8b6b60c83fc6c7"),
    "linux-arm64" to ("linux-aarch64" to "e0d3c391e5e94a9052e2a88c3d37548923b6f4a1b6011645d399a0ee7932ce98"),
    "macos-arm64" to ("macos-aarch64" to "cad68d130daeaa24a10a6dd3c42174f5c20cbc0a91e84a9e0a88422fafebf0c8"),
    "macos-x64" to ("macos-x86_64" to "ef8d2b4e251b4649816caccac4b1006c0b44aa1d61ee7f08f3e10bb7724a6fd0"),
    "windows-x64" to ("windows-x86_64" to "a604c095282582fb7a466a47c945715f0ea148cbe8bbfe71a070970c702dbbd9"),
)

fun hostPlatform(): String {
    val os = System.getProperty("os.name").lowercase()
    val arm = System.getProperty("os.arch").lowercase().let { it.contains("aarch64") || it.contains("arm64") }
    return when {
        os.contains("win") -> "windows-x64"
        os.contains("mac") -> if (arm) "macos-arm64" else "macos-x64"
        else -> if (arm) "linux-arm64" else "linux-x64"
    }
}

val torResourcesDir = layout.buildDirectory.dir("tor-resources")

val downloadTor by tasks.registering {
    description = "Scarica il Tor Expert Bundle per il sistema corrente e lo prepara come risorsa dell'app."
    val platform = hostPlatform()
    val (bundleName, expectedSha) = torBundles.getValue(platform)
    val outputDir = torResourcesDir.map { it.dir(platform) }
    inputs.property("torVersion", torVersion)
    inputs.property("platform", platform)
    outputs.dir(outputDir)
    doLast {
        val archive = temporaryDir.resolve("tor-$bundleName-$torVersion.tar.gz")
        if (!archive.exists() || sha256(archive) != expectedSha) {
            val url = "https://dist.torproject.org/torbrowser/$torVersion/tor-expert-bundle-$bundleName-$torVersion.tar.gz"
            logger.lifecycle("Scarico $url")
            URI(url).toURL().openStream().use { input -> archive.outputStream().use { input.copyTo(it) } }
        }
        val actual = sha256(archive)
        check(actual == expectedSha) { "Checksum di Tor non valido per $bundleName: $actual" }
        val target = outputDir.get().asFile
        target.deleteRecursively()
        project.copy {
            from(project.tarTree(project.resources.gzip(archive))) {
                include("tor/**", "data/geoip", "data/geoip6")
                exclude("tor/pluggable_transports/**")
            }
            into(target)
        }
        target.resolve("tor").listFiles()?.forEach { it.setExecutable(true, false) }
    }
}

fun sha256(file: File): String = MessageDigest.getInstance("SHA-256")
    .digest(file.readBytes()).joinToString("") { "%02x".format(it) }

compose.desktop {
    application {
        mainClass = "io.github.domenicogaudioso.chatbox.desktop.MainKt"
        jvmArgs += listOf("-Dfile.encoding=UTF-8")

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg, TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "chatBox"
            packageVersion = "1.0.1"
            description = "chatBox - chat privata P2P collegata al telefono"
            vendor = "Domenico Gaudioso"
            copyright = "AGPL-3.0"
            licenseFile.set(rootProject.file("LICENSE"))
            appResourcesRootDir.set(torResourcesDir)
            modules("java.naming", "jdk.crypto.ec", "jdk.unsupported")

            linux {
                iconFile.set(project.file("packaging/chatbox.png"))
                packageName = "chatbox"
                debMaintainer = "noreply@users.noreply.github.com"
                menuGroup = "Network"
                shortcut = true
            }
            windows {
                iconFile.set(project.file("packaging/chatbox.ico"))
                menuGroup = "chatBox"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "7f3c2a6e-5b1d-4c8e-9a2f-1e6d4b8c0a93"
            }
            macOS {
                iconFile.set(project.file("packaging/chatbox.icns"))
                bundleID = "io.github.domenicogaudioso.chatbox"
                appCategory = "public.app-category.social-networking"
            }
        }
    }
}

tasks.matching { it.name in setOf("prepareAppResources", "run", "createDistributable") }.configureEach {
    dependsOn(downloadTor)
}

tasks.withType<Test>().configureEach {
    // Anteprime dell'interfaccia: ./gradlew :apps:desktop:test -Dchatbox.screenshots=cartella
    System.getProperty("chatbox.screenshots")?.let { systemProperty("chatbox.screenshots", it) }
}
