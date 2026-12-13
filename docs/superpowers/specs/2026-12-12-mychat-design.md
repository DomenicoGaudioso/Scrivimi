# MyChat — Documento di progettazione

Data: 2026-12-12
Stato: approvato dal proprietario il 2026-12-12

## 1. Intento

MyChat è un'applicazione di messaggistica privata per Android, pensata per conversazioni fra persone che si conoscono. Il progetto nasce per offrire un'esperienza simile a una chat moderna senza affidare contenuti, allegati, cronologie, rubrica o grafo sociale a una piattaforma pubblicitaria.

Il primo risultato concreto sarà una versione completa e installabile che il proprietario del progetto potrà provare con un gruppo di amici. Windows sarà affrontato dopo questa prova.

## 2. Principi

- I contenuti delle conversazioni appartengono agli utenti.
- I messaggi sono cifrati end-to-end sul dispositivo del mittente e decifrati soltanto sui dispositivi destinatari.
- La cronologia è conservata localmente in un database cifrato.
- La messaggistica è peer-to-peer e non usa un server MyChat per conservare o inoltrare messaggi.
- Il numero di telefono è un dato personale, non un identificativo pubblico da mostrare a tutti.
- La rubrica resta sul telefono e la sua integrazione è facoltativa.
- Non sono ammessi analytics pubblicitari, tracker, vendita di dati, scansione automatica delle chat o caricamento indiscriminato della rubrica.
- La protezione dallo spam e dalle truffe avviene con verifica degli account, consenso, limiti, blocco e segnalazioni volontarie.
- La crittografia deve provenire da librerie consolidate e revisionate; MyChat non introduce algoritmi crittografici proprietari.
- Client, protocollo e servizio di identità sono pubblicati con licenza AGPL-3.0.

## 3. Obiettivi della prima versione

La prima versione comprende:

- registrazione Android con numero verificato tramite SMS e username univoco;
- nome e immagine di profilo facoltativi, cifrati e condivisi P2P con i contatti accettati;
- generazione delle chiavi private sul dispositivo;
- numero non visibile pubblicamente e impostazione per limitare la ricerca tramite numero;
- integrazione facoltativa con la rubrica Android;
- aggiunta di contatti tramite numero selezionato, username o QR;
- chat private e gruppi privati su invito;
- messaggi di testo e immagini cifrati end-to-end;
- trasporto Internet P2P tramite servizi onion Tor;
- archivio locale cifrato e chiavi protette tramite Android Keystore;
- stati di consegna locali: in attesa, inviato, consegnato e non riuscito;
- coda persistente dei messaggi quando il destinatario non è raggiungibile;
- codice di sicurezza e QR per verificare l'identità di un contatto;
- richieste di contatto separate dalle conversazioni accettate;
- link e allegati disattivati nelle richieste provenienti da sconosciuti;
- blocco dei contatti e segnalazione volontaria;
- limiti contro SMS, ricerche, richieste e inviti ripetuti;
- accettazione esplicita prima di entrare in un gruppo;
- esportazione e ripristino di un backup cifrato con passphrase;
- APK installabile per la prova con gli amici;
- esperienza mobile completa, semplice e curata, senza configurazioni tecniche visibili;
- codice sorgente del servizio di identità, così che il trattamento dei dati sia ispezionabile.

## 4. Esclusioni della prima versione

Restano fuori:

- chiamate audio e video;
- client Windows, iOS, macOS e Linux;
- backup cloud;
- sincronizzazione multi-dispositivo;
- gruppi pubblici e scoperta pubblica degli utenti;
- storie, stato pubblico temporaneo e bacheche di contenuti;
- canali, bot, agenti AI, assistenti automatici e integrazioni con social esterni;
- pubblicità, contenuti promossi e suggerimenti commerciali;
- messaggi vocali, video e documenti generici;
- Bluetooth e Wi-Fi Direct;
- reazione, risposta citata, modifica e cancellazione remota dei messaggi;
- scoperta automatica privata dell'intera rubrica tramite PSI o secure enclave;
- key transparency pubblica verificabile;
- mailbox personale sempre accesa.

Queste funzioni possono essere aggiunte dopo la prova senza cambiare il principio che i messaggi non vengono archiviati dal servizio di identità.

## 5. Comportamenti da evitare

Il progetto fallirebbe il proprio scopo se introducesse:

- pubblicità in qualsiasi forma, dipendenza da Meta, Google Analytics, Firebase Analytics o SDK pubblicitari;
- bot, agenti AI o account automatici presentati come utenti;
- invio della rubrica completa al server;
- messaggi o allegati in chiaro fuori dai dispositivi;
- conservazione delle chat in log, database o backup del servizio;
- numero di telefono visibile a chi non lo conosce già, salvo scelta esplicita;
- ingresso automatico in gruppi;
- richieste di sconosciuti mescolate alle chat fidate;
- segnalazioni che caricano intere conversazioni senza consenso;
- algoritmi di cifratura implementati da zero;
- promesse di anonimato assoluto o impossibilità tecnica di commettere abusi.

## 6. Alternative considerate

### 6.1 P2P assoluto senza servizio di identità

Offre la massima riduzione dell'infrastruttura, ma non si concilia bene con verifica SMS, username univoci e ricerca tramite numero. Richiederebbe QR o identificativi scambiati manualmente e renderebbe più facile la creazione anonima di account usa e getta.

### 6.2 Architettura ibrida, scelta

Un servizio minimo gestisce verifica del numero, username, chiavi pubbliche, descrittori di contatto e prevenzione degli abusi. I messaggi viaggiano P2P tramite Tor e restano sui dispositivi.

Il servizio conosce i numeri registrati e le singole ricerche effettuate, ma non riceve contenuti, allegati, rubriche o cronologie. Questa scelta combina la messaggistica P2P richiesta con la registrazione telefonica e gli strumenti anti-spam approvati.

### 6.3 Fork di Berty o Quiet

Berty e Quiet forniscono spunti utili, ma introducono una base ampia e complessa. Verifica telefonica, anti-spam, nuova interfaccia e modello dei dati richiederebbero comunque sviluppo proprio. MyChat riprende i concetti, senza derivare da un fork integrale.

## 7. Architettura generale

La repository sarà un monorepo con questi componenti:

- `apps/android`: applicazione Android nativa in Kotlin e Jetpack Compose;
- `core/crypto`: adattatori verso libsignal e librerie crittografiche;
- `core/protocol`: messaggi protobuf versionati, identificativi e validazione;
- `core/storage`: database, migrazioni, allegati e backup;
- `core/p2p`: servizio Tor, connessioni onion, handshake e code di consegna;
- `services/identity`: servizio Kotlin Ktor con PostgreSQL;
- `docs`: architettura, protocollo, privacy, sicurezza e guide;
- `deploy`: configurazione di sviluppo del servizio di identità, senza segreti reali.

Il servizio di identità non espone API per messaggi, allegati o cronologie.

## 8. Stack tecnico

### Android

- Kotlin;
- Jetpack Compose e Material 3;
- minSdk 29, Android 10 o successivo;
- Gradle Kotlin DSL;
- Room con SQLCipher per Android;
- Android Keystore per proteggere la chiave del database;
- `libsignal-android` e `libsignal-client` pubblicati da Signal;
- Guardian Project `tor-android` per il processo Tor integrato;
- libsodium per backup e cifratura degli allegati;
- libphonenumber per normalizzazione E.164;
- ZXing o libreria equivalente per QR.

Le versioni effettive saranno fissate nel lockfile dopo aver verificato compatibilità e avvisi di sicurezza. Le librerie native non saranno sostituite con porting non mantenuti senza una nuova revisione.

### Servizio di identità

- Kotlin e Ktor;
- PostgreSQL;
- migrazioni database versionate;
- Docker Compose per sviluppo locale;
- provider SMS dietro l'interfaccia `SmsSender`;
- provider fittizio disponibile soltanto nel profilo locale di sviluppo;
- segreti tramite variabili d'ambiente o secret manager, mai nella repository.

Il provider SMS reale e il host pubblico saranno scelti al momento della distribuzione. Il provider vedrà il numero al quale invia il codice; questo trattamento dovrà essere dichiarato nell'informativa.

## 9. Identità, numero e username

Alla prima apertura:

1. L'utente legge una sintesi del trattamento dei dati.
2. Inserisce il proprio numero, normalizzato in E.164.
3. Il servizio invia un codice monouso con scadenza e numero limitato di tentativi.
4. Dopo la verifica, il dispositivo genera localmente identità libsignal, signed prekey e one-time prekey.
5. Il dispositivo pubblica soltanto chiavi pubbliche, identificativo del dispositivo, username e descrittore onion firmato.
6. L'utente sceglie se essere trovabile tramite numero. Il valore iniziale è disattivato.
7. Il numero resta visibile a chi lo possiede già in rubrica; gli altri vedono username e nome profilo.

Il servizio conserva il numero registrato, l'username, le chiavi pubbliche e i dati tecnici necessari. Il database usa cifratura applicativa dei campi sensibili e un indice HMAC per le ricerche esatte; la chiave HMAC è separata dal database. Questo riduce il rischio in caso di copia del database, ma non nasconde i numeri al servizio mentre esegue le operazioni.

La perdita del dispositivo e una nuova verifica SMS permettono di recuperare l'account pubblico, ma non decifrano vecchie cronologie senza backup.

### 9.1 Nome e immagine di profilo

Nome e immagine di profilo sono facoltativi e modificabili in qualsiasi momento. L'immagine viene selezionata, ritagliata e ridimensionata sul dispositivo; EXIF e dati di localizzazione sono rimossi. Il file viene cifrato localmente e non caricato sul servizio di identità.

L'immagine aggiornata è inviata P2P con un messaggio cifrato ai contatti accettati e ai gruppi dei quali l'utente fa parte. I destinatari la conservano nel proprio archivio cifrato. Una richiesta da sconosciuto mostra soltanto username e nome testuale fino all'accettazione, evitando di diffondere l'immagine a chi non è stato accettato.

La rimozione dell'immagine genera un aggiornamento cifrato; i contatti eliminano la copia locale quando lo ricevono. Non sono previste storie, immagini temporanee o gallerie pubbliche.

## 10. Rubrica e scoperta dei contatti

Il permesso `READ_CONTACTS` è facoltativo e viene richiesto soltanto quando l'utente attiva l'integrazione.

Con integrazione attiva:

- i contatti e i nomi sono letti e indicizzati localmente;
- nessuna sincronizzazione automatica della rubrica avviene all'avvio;
- l'utente seleziona un contatto e chiede esplicitamente di cercarlo su MyChat;
- soltanto quel numero normalizzato viene inviato al servizio di identità;
- se il contatto non è registrato, MyChat può preparare un invito SMS esterno, senza inviarlo automaticamente;
- il nome della rubrica resta un'etichetta locale e non modifica il profilo MyChat del contatto.

Senza integrazione, l'utente può inserire numero o username manualmente oppure scansire un QR.

La scoperta massiva privata tramite PSI o secure enclave è una fase successiva. Hash semplici o hash con sale pubblico non sono considerati protezione sufficiente per numeri facilmente enumerabili.

## 11. Crittografia e gestione delle chiavi

Per le chat individuali MyChat usa libsignal con sessione avviata tramite prekey bundle e Double Ratchet.

Per i gruppi privati della prima versione:

- ogni messaggio è cifrato separatamente per ciascun dispositivo membro usando la relativa sessione Signal;
- il fan-out è limitato a gruppi di massimo 20 membri;
- soltanto il proprietario del gruppo può modificare nome e composizione;
- ogni operazione di membership è firmata dal dispositivo proprietario;
- i nuovi membri non ricevono la cronologia precedente;
- la rimozione vale per i messaggi successivi e non cancella copie già ricevute;
- non viene introdotto un protocollo Sender Keys proprietario.

Il codice di sicurezza deriva dalle identità pubbliche dei due dispositivi. Il QR contiene i dati minimi per confrontare identità e descrittore. Ogni cambio della chiave identitaria produce un avviso visibile e richiede una nuova verifica.

Il servizio di identità potrebbe tentare di sostituire una chiave pubblica durante il primo contatto. Codici di sicurezza e avvisi aiutano a rilevare il problema, ma la prima versione non dichiara di offrire key transparency completa.

## 12. Trasporto P2P e Tor

Ogni installazione avvia un servizio onion Tor v3 collegato a un listener locale. Il descrittore onion è associato alla chiave del dispositivo e firmato.

Quando un utente invia un messaggio:

1. Il messaggio viene cifrato localmente per ogni dispositivo destinatario.
2. Il client cerca una connessione Tor verso il servizio onion del destinatario.
3. I due dispositivi eseguono un handshake con challenge firmata per associare la connessione alle identità note.
4. Le buste protobuf sono trasmesse con framing, limiti di dimensione e timeout.
5. Il destinatario valida versione, identificativi, sessione e duplicati prima di decifrare.
6. Una ricevuta di consegna cifrata ritorna al mittente.

Non esiste un relay MyChat applicativo e non viene usato TURN. Tor trasporta traffico cifrato attraverso la propria rete, ma MyChat non conserva una copia dei messaggi su un server.

Se Tor o il destinatario non sono raggiungibili, la busta resta nella coda cifrata del mittente. La consegna riprende automaticamente con backoff. La prima versione non promette recapito asincrono quando mittente e destinatario non risultano mai raggiungibili contemporaneamente.

Un foreground service Android mantiene il trasporto attivo e mostra una notifica persistente. L'app spiega l'effetto della batteria e offre controlli per sospendere la ricezione in background. Firebase Cloud Messaging non è incluso nella prima versione.

## 13. Protocollo e sincronizzazione

Le buste usano protobuf e comprendono una versione esplicita. Ogni messaggio ha:

- UUIDv4 casuale;
- identificativo della conversazione;
- identificativo del dispositivo mittente;
- sequenza monotona per dispositivo;
- contatore di Lamport per l'ordinamento distribuito;
- timestamp dichiarato dal mittente, non considerato fonte di fiducia;
- tipo e payload cifrato;
- riferimento crittografico agli allegati, se presente.

Il database impone unicità di conversazione e UUID. Ritrasmissioni e duplicati non creano nuovi messaggi.

Per i gruppi non si assume un ordine temporale globale affidabile. L'ordinamento usa causalità locale, contatore di Lamport e identificativo del mittente come tie-break deterministico.

Le ricevute di lettura non sono incluse; quelle di consegna sì.

## 14. Immagini

Le immagini sono cifrate prima dell'invio con una chiave casuale distinta per file. La chiave e il digest sono nel messaggio Signal cifrato.

Il trasferimento:

- avviene P2P a blocchi con ripresa;
- verifica dimensione massima e digest prima di mostrare il file;
- valida il formato reale e non si fida dell'estensione;
- rimuove EXIF e metadati di localizzazione per impostazione predefinita;
- conserva l'allegato locale in forma cifrata;
- limita la prima versione a immagini JPEG, PNG e WebP di massimo 15 MB.

Le anteprime sono generate dal file decifrato soltanto dopo la verifica.

## 15. Archivio locale e backup

Room e SQLCipher conservano account, contatti, conversazioni, messaggi e stato delle code. La passphrase del database è casuale e protetta tramite Android Keystore.

Il backup:

- è avviato manualmente;
- comprende account, chiavi, contatti MyChat, messaggi e allegati;
- usa un contenitore versionato;
- deriva la chiave dalla passphrase con Argon2id;
- usa XChaCha20-Poly1305 tramite libsodium;
- viene scritto in un file scelto dall'utente;
- è verificato integralmente prima del ripristino;
- non è caricato su cloud da MyChat.

La passphrase non è recuperabile. Senza backup e senza passphrase, il ripristino dei dati non è possibile.

## 16. Richieste, spam, truffe e segnalazioni

Un mittente non accettato può creare soltanto una richiesta di contatto. La richiesta:

- mostra username e eventuale nome profilo;
- contiene al massimo un breve testo;
- non rende cliccabili URL o numeri;
- non consente immagini o altri allegati;
- resta separata dalle chat fino all'accettazione;
- può essere accettata, bloccata o segnalata.

Il servizio applica limiti per numero, dispositivo, IP e intervallo temporale a SMS, registrazioni, ricerche e pubblicazione di nuovi descrittori. I client limitano duplicati, frequenza delle richieste e dimensione delle buste.

I gruppi sono privati. L'invitato vede nome del gruppo e invitante e deve accettare. Il proprietario può rimuovere membri; ogni membro può uscire e bloccare nuovi inviti.

Il blocco è immediato e locale. L'handshake rifiuta le connessioni dell'identità bloccata e le richieste successive sono eliminate senza essere mostrate. Il servizio non conserva l'elenco dei contatti bloccati, evitando di ricostruire il grafo sociale. Una sospensione globale dell'account può essere applicata soltanto dal controllo anti-abuso del servizio.

La segnalazione è volontaria. Una schermata mostra esattamente quali dati saranno inviati: account segnalato, motivo e soltanto i messaggi selezionati dall'utente. Non viene inviata l'intera chat. Le prove sono cifrate con la chiave pubblica del moderatore; il server non esegue scansione delle conversazioni.

La prima versione include una console amministrativa minima per esaminare segnalazioni, limitare account e registrare una motivazione interna. Non include moderazione automatica basata sui contenuti.

## 17. Conservazione dei dati del servizio

Il servizio conserva:

- account e numero registrato fino alla cancellazione;
- username, chiavi pubbliche e descrittore corrente;
- codici OTP trasformati e a scadenza breve;
- eventi di sicurezza necessari a rate limiting e prevenzione abusi;
- segnalazioni volontarie per il tempo necessario alla gestione.

La cancellazione disattiva subito account e descrittori. I dati ordinari dell'account sono eliminati entro 30 giorni. Le sole informazioni minime relative a un abuso accertato possono essere conservate fino a 90 giorni per impedire reimmatricolazioni elusive. Le segnalazioni non confermate sono eliminate entro 30 giorni.

I log applicativi non contengono testo dei messaggi, contenuto delle rubriche, chiavi private o OTP in chiaro. Gli indirizzi IP grezzi dei log di sicurezza hanno retention massima di 72 ore. I valori effettivi della distribuzione devono coincidere con l'informativa pubblicata.

I messaggi presenti sui dispositivi dei destinatari non vengono cancellati quando un account elimina il proprio profilo.

## 18. Minacce considerate

Il modello protegge i contenuti da operatore MyChat, provider SMS, provider di rete e gestore del database del servizio.

Tor riduce l'esposizione dell'indirizzo IP ai contatti e la visibilità della destinazione da parte della rete locale. Non garantisce anonimato contro un avversario globale, contro un dispositivo compromesso o contro un contatto che diffonde volontariamente i messaggi.

Restano esplicitamente fuori dalla garanzia:

- malware o accesso fisico a un telefono sbloccato;
- screenshot e copie effettuate dai destinatari;
- compromissione del provider SMS o SIM swap;
- sostituzione sofisticata delle chiavi da parte del servizio prima della verifica del codice di sicurezza;
- analisi statistica dei tempi e dei volumi di traffico;
- disponibilità continua se i dispositivi non sono online.

L'interfaccia deve descrivere queste condizioni in linguaggio semplice, senza usare espressioni come «anonimato garantito» o «impossibile da intercettare».

## 19. Esperienza utente professionale

L'utente deve poter installare MyChat e iniziare a comunicare senza conoscere Tor, P2P, chiavi pubbliche, onion address, SQLCipher o configurazioni di rete. Questi dettagli restano nella documentazione e in una sezione facoltativa «Come MyChat protegge le chat».

### 19.1 Installazione e avvio

- La distribuzione di prova avviene tramite un collegamento semplice e un pacchetto firmato; se viene usato un canale di test degli store, l'installazione segue il flusso standard dello store.
- L'app contiene già l'endpoint del servizio di identità e avvia automaticamente Tor e i servizi necessari.
- Non vengono chiesti server, porte, chiavi, codici di rete o impostazioni avanzate.
- La prima apertura mostra una schermata di benvenuto con una sola azione principale: «Inizia».
- La sintesi privacy usa linguaggio piano e rimanda ai dettagli completi senza ostacolare il flusso.
- Il servizio Tor si prepara in background mentre l'utente completa la registrazione.
- L'apertura delle chat locali non attende la connessione di rete.

### 19.2 Onboarding guidato

Il flusso normale comprende al massimo quattro passaggi brevi:

1. Numero di telefono e codice SMS.
2. Username, con controllo immediato della disponibilità e suggerimenti validi.
3. Nome e immagine di profilo, entrambi facoltativi e saltabili.
4. Scelta facoltativa di attivare rubrica e notifiche.

Il codice OTP usa gli strumenti Android di autocompletamento quando disponibili, senza richiedere il permesso generale di lettura degli SMS. Resta sempre disponibile l'inserimento manuale.

I permessi sono richiesti nel contesto dell'azione corrispondente. Negare rubrica o notifiche non impedisce l'uso della chat. La rubrica può essere attivata anche successivamente dalle impostazioni.

Una schermata di completamento conferma che MyChat è pronto. Non viene presentato un elenco di impostazioni da configurare.

### 19.3 Navigazione e interazioni quotidiane

- La navigazione principale usa componenti Material 3 familiari agli utenti Android.
- La schermata iniziale mostra direttamente le conversazioni, con ricerca e azione evidente per iniziare una nuova chat.
- La ricerca dei contatti filtra localmente i contatti già aggiunti e non invia query o voci della rubrica a un servizio esterno.
- Le richieste sconosciute hanno un'area separata e un badge discreto.
- Contatti, nuovo gruppo e scansione QR sono raggiungibili dalla stessa azione «Nuova chat».
- Il compositore offre testo, fotocamera e galleria con azioni coerenti e immediate.
- Un pannello emoji integrato inserisce caratteri Unicode nel messaggio senza servizi esterni e senza trasformarli in adesivi pubblici.
- Immagine e nome del profilo sono modificabili con pochi passaggi e ritaglio integrato.
- Le azioni distruttive richiedono conferma; quelle reversibili offrono annullamento quando possibile.
- Le chat e le immagini già disponibili restano consultabili senza connessione.
- Non compaiono storie, contenuti suggeriti, agenti, pubblicità o elementi estranei alle conversazioni.

### 19.4 Stati, errori e connessione

Ogni schermata prevede stati vuoto, caricamento, contenuto, offline ed errore. I messaggi usano linguaggio semplice e propongono un'azione concreta.

Esempi:

- «Nessuna conversazione. Invita un amico o aggiungi un contatto».
- «Connessione sicura in preparazione. Puoi già scrivere il messaggio».
- «In attesa che il contatto sia raggiungibile».
- «Messaggio non consegnato. Riprova».
- «Il codice è scaduto. Invia un nuovo codice».

Errori tecnici, stack trace, indirizzi onion e nomi delle librerie non sono mostrati nell'interfaccia ordinaria. I dettagli diagnostici condivisibili sono separati, cifrati o oscurati e sottoposti a conferma.

### 19.5 Aspetto e accessibilità

- Tema Material 3 sobrio, con colori neutri e un accento distintivo, senza elementi decorativi che ostacolino le attività.
- Modalità chiara, scura e automatica.
- Contrasto almeno WCAG AA e gerarchia leggibile.
- Aree toccabili di almeno 48 dp.
- Supporto TalkBack, descrizioni significative e navigazione senza gesti obbligatori.
- Layout adattati a schermi piccoli, testo lungo e ingrandimento dei caratteri.
- Icone di piattaforma accompagnate da etichette quando il significato non è immediato.
- Lingua iniziale italiana, con testi esterni al codice per future traduzioni.
- Animazioni brevi e riducibili secondo le impostazioni di sistema.

### 19.6 Schermate principali

- benvenuto e sintesi privacy;
- verifica numero;
- creazione username, nome e immagine di profilo;
- impostazioni facoltative di visibilità, rubrica e notifiche;
- elenco conversazioni;
- area richieste;
- chat individuale e di gruppo;
- selezione contatto e ricerca MyChat;
- creazione gruppo e gestione inviti;
- verifica contatto con QR e codice;
- dettaglio privacy della conversazione;
- blocco e segnalazione;
- impostazioni semplici su profilo, numero, rete, batteria e notifiche;
- esportazione e ripristino backup.

Le impostazioni tecniche avanzate non sono necessarie per usare l'app. La coda offline è visibile senza allarmismi e l'utente può sempre scrivere mentre la connessione viene ripristinata.

## 20. Struttura della repository

```text
MyChat/
├── apps/android/
├── core/crypto/
├── core/protocol/
├── core/storage/
├── core/p2p/
├── services/identity/
├── deploy/
├── docs/
│   ├── architecture.md
│   ├── protocol.md
│   ├── privacy.md
│   ├── security.md
│   └── superpowers/specs/2026-12-12-mychat-design.md
├── .github/workflows/
├── LICENSE
├── README.md
└── settings.gradle.kts
```

Il repository GitHub si chiamerà `MyChat`. Il package Android userà un identificativo neutro controllato dal progetto, da fissare prima della prima build pubblica. L'omonimia con prodotti esistenti sarà riesaminata prima della pubblicazione sugli store.

## 21. Verifica della prima versione

La versione sarà considerata pronta per gli amici soltanto dopo una prova reale con almeno tre account e più dispositivi Android, su reti differenti.

Scenari obbligatori:

1. Registrazione con OTP reale e rifiuto di codici errati o scaduti.
2. Visibilità del numero disattivata e ricerca tramite username.
3. Rubrica negata, concessa e usata per una singola ricerca volontaria.
4. Aggiunta tramite QR e verifica del codice di sicurezza.
5. Chat individuale fra due dispositivi con rete mobile e Wi-Fi.
6. Arresto del destinatario, invio dal mittente e consegna quando entrambi tornano raggiungibili.
7. Riavvio dell'app e del telefono senza perdita della coda o della cronologia.
8. Invio di immagini, ripresa di un trasferimento interrotto e assenza di EXIF.
9. Richiesta da sconosciuto senza link o allegati attivi.
10. Blocco e impossibilità di nuove richieste dallo stesso account.
11. Segnalazione con sola evidenza selezionata.
12. Creazione gruppo, accettazione invito, invio concorrente e rimozione membro.
13. Cambio di chiave con avviso e richiesta di nuova verifica.
14. Backup, ripristino su installazione pulita e rifiuto di passphrase errata.
15. Cancellazione account e rimozione del profilo pubblico.
16. Ispezione del database e dei log del servizio per confermare assenza di messaggi, allegati e immagini di profilo.
17. Aggiunta, aggiornamento e rimozione dell'immagine di profilo con sincronizzazione P2P verso un contatto accettato e assenza di condivisione verso una richiesta sconosciuta.
18. Installazione pulita e completamento dell'onboarding senza inserire alcuna configurazione tecnica.
19. Uso completo con rubrica negata, inserimento manuale OTP e permessi di notifica negati.
20. Controllo visivo dei flussi principali e degli stati vuoto, caricamento, offline, errore e completato su schermi piccoli e grandi, temi chiaro e scuro e caratteri ingranditi.
21. Navigazione TalkBack, contrasto, target touch e assenza di azioni accessibili soltanto tramite gesti.

La build Android e i controlli standard del monorepo devono passare sul deliverable. L'APK per gli amici sarà generato in modalità release; la chiave di firma resterà fuori dalla repository e sotto il controllo del proprietario.

## 22. Fasi di lavoro

1. Creare la repository, le convenzioni, il protocollo e il servizio locale di identità.
2. Implementare onboarding, identità, archivio cifrato e integrazione rubrica.
3. Integrare libsignal e verificare una sessione fra due dispositivi.
4. Implementare Tor, handshake, coda persistente e chat individuale.
5. Aggiungere immagini, ricevute e backup.
6. Aggiungere richieste, gruppi, verifica contatti, blocco e segnalazioni.
7. Completare limiti anti-abuso, console minima, privacy, guide e rifinitura dell'esperienza utente.
8. Ispezionare visivamente i flussi su dispositivi reali, correggere problemi di leggibilità e interazione ed eseguire tutti gli scenari prima di produrre l'APK release.

Lo sviluppo può usare emulatori e provider SMS fittizio. La prova con gli amici richiede un servizio di identità raggiungibile, un provider SMS reale e dispositivi fisici. Qualsiasi distribuzione pubblica o servizio a pagamento sarà concordato prima dell'attivazione.

## 23. Decisioni lasciate all'implementazione

Restano liberi, purché coerenti con questo documento:

- scelta delle versioni stabili delle dipendenze;
- struttura interna dei package Kotlin;
- tema grafico, colori e icona iniziale;
- nomi delle tabelle e dettagli delle migrazioni;
- valori numerici dei limiti anti-spam, inizialmente conservativi e configurabili;
- provider SMS e host, da concordare prima della distribuzione;
- identificativo Android definitivo, prima della pubblicazione;
- organizzazione delle pipeline CI.

## 24. Riferimenti studiati

- Berty: https://github.com/berty/berty
- Briar: https://github.com/briar/briar e https://briarproject.org/how-it-works/
- Quiet: https://github.com/TryQuiet/quiet
- Jami Swarm: https://docs.jami.net/en_US/developer/jami-concepts/swarm.html
- qTox: https://github.com/TokTok/qTox
- libsignal: https://github.com/signalapp/libsignal
- Signal, private contact discovery: https://signal.org/blog/private-contact-discovery/
- Signal, numero e username: https://support.signal.org/hc/en-us/articles/6712070553754-Phone-Number-Privacy-and-Usernames
- Tor Android: https://github.com/guardianproject/tor-android
