# Scrivimi

[Scarica Scrivimi per Android](https://github.com/DomenicoGaudioso/Scrivimi/releases/latest/download/Scrivimi.apk)

Scrivimi è un progetto di messaggistica Android privata, con archivio locale cifrato e consegna peer-to-peer. Il servizio di identità gestisce account e chiavi pubbliche senza ospitare messaggi, allegati, immagini di profilo o cronologie.

## Conservazione dei messaggi

Messaggi, allegati e automazioni restano esclusivamente nella memoria privata dell'app, con database SQLCipher e file media cifrati con Android Keystore. Non esistono scadenze automatiche né cancellazione remota. Una pressione prolungata su un messaggio consente all'utente di eliminarlo dal proprio telefono insieme ai media collegati. API e MCP non espongono alcun comando di cancellazione.

## API e MCP

Il controllo da IA e API locali è descritto in [docs/MCP.md](docs/MCP.md). Il server ascolta solo su loopback, richiede un token e non espone chiavi private o file.

## Crediti

Sfondo cosmico: NASA/ESA, Hubble Space Telescope, Arches Cluster.

## Stato

Sviluppo iniziale. La repository non contiene ancora una release pronta per gli utenti.

## Moduli

- `apps/android`: applicazione Android nativa in Kotlin e Jetpack Compose.
- `core/protocol`: protocollo protobuf versionato.
- `core/crypto`: integrazione con libsignal.
- `core/storage`: archivio SQLCipher e backup.
- `core/p2p`: trasporto Tor e connessioni peer-to-peer.
- `services/identity`: servizio Kotlin/Ktor per identità e verifica telefonica.

## Prerequisiti

- JDK 17.
- Android SDK Platform 36.
- Android Build Tools 36.0.0.

Il percorso SDK va in `local.properties` nella forma `sdk.dir=...`. Quel file, gli SDK locali, le chiavi di firma e i segreti non vengono versionati.

## Verifica

```bash
./gradlew testDebugUnitTest :services:identity:test
./gradlew :apps:android:assembleDebug
```

I test Android su emulatore per storage e crittografia vengono eseguiti anche dalla CI:

```bash
./gradlew :core:storage:connectedDebugAndroidTest :core:crypto:connectedDebugAndroidTest
```

L'APK di sviluppo viene generato in `apps/android/build/outputs/apk/debug/`.

## Documenti

- [Progettazione approvata](docs/superpowers/specs/2026-12-12-mychat-design.md)
- [Piano della prima release](docs/superpowers/plans/2026-12-12-mychat-first-release.md)

## Licenza

AGPL-3.0. Vedere `LICENSE`.
