# chatBox

<img src="assets/branding/mychat-logo-512.png" width="96" alt="Logo chatBox">

[Scarica chatBox per Android](https://github.com/DomenicoGaudioso/Scrivimi/releases/latest/download/Scrivimi.apk)

chatBox (già Scrivimi), ispirata a civilBox, è un progetto di messaggistica Android privata, con archivio locale cifrato e consegna peer-to-peer. Il servizio di identità gestisce account e chiavi pubbliche senza ospitare messaggi, allegati, immagini di profilo o cronologie.

## Come si usa

1. Installa l'APK e scegli il tuo nome (il numero di telefono è facoltativo e serve solo a farti riconoscere nella rubrica dei tuoi contatti).
2. Tocca **Nuovo contatto**: puoi scansionare il QR di un amico, mostrare il tuo QR, incollare un codice invito oppure sincronizzare la rubrica.
3. Il QR contiene un link HTTPS che apre direttamente Scrivimi; chi non ha l'app trova nella pagina il download dell'APK. In alternativa si condivide il link di invito con qualsiasi messenger.
4. Le chat sono separate per contatto, con lista verticale, ricerca e anteprima dell'ultimo messaggio. Foto, video e documenti si allegano dal pulsante **+**; la fotocamera si apre dallo stesso menu.
5. Il campo messaggi usa la tastiera di sistema, con cursore e selezione del testo; il pulsante 😀 apre il pannello emoji. Dal menu della chat si programmano messaggi e si attivano risposte automatiche locali.

Non esiste una directory pubblica dei numeri registrati: si aggiunge chi ti invita o chi inviti tu. I messaggi restano sui telefoni e solo l'utente può cancellarli.

## Notifiche ad app chiusa

Il nodo P2P vive in un servizio in primo piano, non nell'interfaccia: i messaggi arrivano anche con l'app chiusa, dopo il riavvio del telefono e dopo un aggiornamento.

- Al primo avvio l'app chiede il permesso per le notifiche (Android 13+) e di escluderla dall'ottimizzazione batteria: senza esenzione, Doze sospende la rete e i messaggi non arrivano.
- Ogni chat ha la sua notifica in stile conversazione, con **Rispondi** direttamente dalla notifica e **Segna come letto**; più chat vengono raggruppate.
- Non arriva notifica per la chat che si sta leggendo.
- Su alcuni telefoni (Xiaomi, Huawei, Oppo, Samsung) può servire anche abilitare l'avvio automatico / "senza restrizioni" nelle impostazioni batteria dell'app.

## Conservazione dei messaggi

Messaggi, allegati e automazioni restano esclusivamente nella memoria privata dell'app, con database SQLCipher e file media cifrati con Android Keystore. Non esistono scadenze automatiche né cancellazione remota. Una pressione prolungata su un messaggio consente all'utente di eliminarlo dal proprio telefono insieme ai media collegati. API e MCP non espongono alcun comando di cancellazione.

## API e MCP

Il controllo da IA e API locali è descritto in [docs/MCP.md](docs/MCP.md). Il server ascolta solo su loopback, richiede un token e non espone chiavi private o file.

## Crediti

Sfondo cosmico: NASA/ESA, Hubble Space Telescope, Arches Cluster. Icona: scatola di civilBox dentro un fumetto di chat.

## Stato

Release pubblica corrente: 0.3.0. La pagina di invito è su [GitHub Pages](https://domenicogaudioso.github.io/Scrivimi/).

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
