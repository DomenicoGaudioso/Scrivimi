# chatBox

<img src="assets/branding/mychat-logo-512.png" width="96" alt="Logo chatBox">

[Scarica chatBox per Android](https://github.com/DomenicoGaudioso/Scrivimi/releases/latest/download/Scrivimi.apk)

chatBox (già Scrivimi), ispirata a civilBox, è un progetto di messaggistica Android privata, con archivio locale cifrato e consegna peer-to-peer. Il servizio di identità gestisce account e chiavi pubbliche senza ospitare messaggi, allegati, immagini di profilo o cronologie.

## Come si usa

1. Installa l'APK e scegli il tuo nome (il numero di telefono è facoltativo e serve solo a farti riconoscere nella rubrica dei tuoi contatti).
2. Tocca **Nuovo contatto**: puoi scansionare il QR di un amico, mostrare il tuo QR, incollare un codice invito oppure sincronizzare la rubrica.
3. Il QR contiene un link HTTPS che apre direttamente Scrivimi; chi non ha l'app trova nella pagina il download dell'APK. In alternativa si condivide il link di invito con qualsiasi messenger.
4. Le chat sono separate per contatto, con lista verticale, ricerca e anteprima dell'ultimo messaggio. Foto, video e documenti si allegano dal pulsante **+**; la fotocamera si apre dallo stesso menu.
5. Per rispondere a un messaggio preciso scorrilo a destra o a sinistra (oppure ⋮ → Rispondi): la risposta mostra il messaggio citato. Ogni messaggio ha l'ora di invio e la spunta di consegna; tra un giorno e l'altro compaiono "Oggi", "Ieri" o la data.
6. Per reagire tieni premuto un messaggio (o ⋮) e scegli un'emoji; toccare di nuovo la tua reazione la toglie. La tua foto profilo viene inviata in automatico ai tuoi contatti, cifrata come i messaggi.
6. Il campo messaggi usa la tastiera di sistema, con cursore e selezione del testo; il pulsante 😀 apre il pannello emoji. Dal menu della chat si programmano messaggi e si attivano risposte automatiche locali.

Non esiste una directory pubblica dei numeri registrati: si aggiunge chi ti invita o chi inviti tu. I messaggi restano sui telefoni e solo l'utente può cancellarli.

## Notifiche ad app chiusa

Il nodo P2P vive in un servizio in primo piano, non nell'interfaccia: i messaggi arrivano anche con l'app chiusa, dopo il riavvio del telefono e dopo un aggiornamento.

- Al primo avvio l'app chiede il permesso per le notifiche (Android 13+) e di escluderla dall'ottimizzazione batteria: senza esenzione, Doze sospende la rete e i messaggi non arrivano.
- Ogni chat ha la sua notifica in stile conversazione, con **Rispondi** direttamente dalla notifica e **Segna come letto**; più chat vengono raggruppate.
- Non arriva notifica per la chat che si sta leggendo.
- Su alcuni telefoni (Xiaomi, Huawei, Oppo, Samsung) può servire anche abilitare l'avvio automatico / "senza restrizioni" nelle impostazioni batteria dell'app.

## Aggiornamenti

Dalla versione 0.4.1 chatBox controlla da solo, all'apertura, se su GitHub c'è una versione nuova. In quel caso compare l'avviso "È disponibile chatBox …" in cima alla lista chat; il pulsante con la freccia permette anche di controllare a mano. "Aggiorna ora" scarica l'APK, verifica che sia firmato con la stessa chiave dell'app installata e apre l'installer di Android: chat e contatti restano. La prima volta Android chiede di consentire a chatBox l'installazione di app.

## chatBox sul computer (Windows, macOS, Linux)

Come Telegram Desktop: si collega al telefono con un QR e mostra le stesse chat.

1. Scarica l'installer dalla pagina [Releases](https://github.com/DomenicoGaudioso/Scrivimi/releases) (`.msi`/`.exe` per Windows, `.dmg` per Mac con Apple Silicon, `.deb`/`.rpm` per Linux).
2. Apri chatBox sul computer: compare un QR.
3. Sul telefono tocca l'icona del computer in alto nella lista chat, poi **Collega un computer**, e inquadra il QR. Il codice di verifica mostrato dal telefono deve coincidere con quello sul computer.

Come funziona: il computer non ha un account proprio e non conserva le chat. Si connette al telefono attraverso Tor (il Tor ufficiale è incluso nell'app) con l'handshake Ed25519 reciproco già usato tra i contatti; il telefono accetta solo i computer abbinati. Messaggi, foto e documenti si leggono e si inviano dal computer, con le notifiche di sistema. Chiudendo la finestra chatBox resta nell'area di notifica; si esce dal menu **Esci**.

Limiti di questa versione:

- il telefono deve essere acceso e connesso a Internet, come nella prima versione di WhatsApp Web;
- su macOS l'app non è ancora firmata da Apple: al primo avvio clic destro → **Apri**;
- su Windows SmartScreen può chiedere conferma per lo stesso motivo;
- nessun installer per Mac Intel: le macchine di compilazione di GitHub sono Apple Silicon.

Dal telefono si vede quale computer è connesso e lo si può scollegare in ogni momento: il computer torna allo schermo del QR.

Sviluppo:

```bash
./gradlew :apps:desktop:run
./gradlew :apps:desktop:packageDeb   # oppure packageMsi, packageExe, packageDmg, packageRpm
```

Il workflow `Desktop` di GitHub Actions crea gli installer per i tre sistemi e li allega alla release quando si pubblica un tag `v*`.

## iPhone

Il codice di trasporto e il protocollo (`core/transport`) sono già condivisi tra telefono e computer e saranno la base della versione iOS. Due vincoli di Apple restano da risolvere prima di pubblicarla:

- serve un account Apple Developer (99 €/anno) per installare l'app su iPhone diversi dal proprio e per usare le notifiche;
- iOS non lascia un'app in ascolto su Tor quando è chiusa: per notificare i messaggi in tempo reale l'unica strada affidabile è il servizio di notifiche Apple (APNs), con un piccolo server che inoltra solo un "risveglio" senza contenuti.

## Conservazione dei messaggi

Messaggi, allegati e automazioni restano esclusivamente nella memoria privata dell'app, con database SQLCipher e file media cifrati con Android Keystore. Non esistono scadenze automatiche né cancellazione remota. Una pressione prolungata su un messaggio consente all'utente di eliminarlo dal proprio telefono insieme ai media collegati. API e MCP non espongono alcun comando di cancellazione.

## API e MCP

Il controllo da IA e API locali è descritto in [docs/MCP.md](docs/MCP.md). Il server ascolta solo su loopback, richiede un token e non espone chiavi private o file.

## Crediti

Sfondo cosmico: NASA/ESA, Hubble Space Telescope, Arches Cluster. Icona: scatola di civilBox dentro un fumetto di chat.

## Stato

Release pubblica corrente: 0.4.4 (Android) e 1.0.3 (desktop). La pagina di invito è su [GitHub Pages](https://domenicogaudioso.github.io/Scrivimi/).

## Moduli

- `apps/android`: applicazione Android nativa in Kotlin e Jetpack Compose.
- `apps/desktop`: chatBox per Windows, macOS e Linux (Compose Multiplatform), collegata al telefono.
- `core/transport`: trasporto condiviso (handshake, frame, connessioni onion) e protocollo telefono ↔ computer.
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
./gradlew testDebugUnitTest :core:transport:test :apps:desktop:test :services:identity:test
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
