import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Trasporto condiviso tra telefono (Android) e computer (desktop JVM):
// handshake autenticato, frame, connessioni onion e protocollo di collegamento.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(libs.eddsa)
    // Su Android org.json è già nel sistema; il desktop lo aggiunge da sé.
    compileOnly(libs.org.json)
    testImplementation(libs.org.json)
    testImplementation(libs.junit)
}
