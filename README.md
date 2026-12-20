<div align="center">
  <img src="branding/YapOn_Icon.png" alt="YapOn" width="120" />

  # YapOn

  ### Talk freely. Stay private.

  [![Download APK](https://img.shields.io/github/v/release/Ferrazzi/YapOn?label=Download%20APK&color=007D81&style=for-the-badge)](https://github.com/Ferrazzi/YapOn/releases/latest)

  **Android 8.0+** · **v3.4** · **Java 17** · **Tor Onion v3**

  🇮🇹 [Italiano](#-italiano) · 🇬🇧 [English](#-english)
</div>

---

# 🇮🇹 Italiano

## Cos'è YapOn?

YapOn è un'app di messaggistica per Android completamente decentralizzata. Non esiste un server centrale: ogni messaggio, ogni allegato e ogni chiamata viaggia direttamente tra i dispositivi dei partecipanti attraverso la rete Tor.

Non serve un numero di telefono, un indirizzo email o un account cloud. All'installazione l'app genera una coppia di chiavi crittografiche e un indirizzo Onion v3 univoco che diventa la tua identità. Per comunicare con qualcuno basta scambiare un invito tramite QR code o link privato.

Tutti i dati rimangono esclusivamente sui dispositivi. Se disinstalli l'app, i tuoi messaggi spariscono — non sono salvati da nessun'altra parte.

## Come funziona

### Architettura peer-to-peer

```
┌──────────┐                                      ┌──────────┐
│ Device A │──── Tor Hidden Service (Onion v3) ────│ Device B │
│          │                                        │          │
│ Tor Engine│    Nessun server intermedio            │Tor Engine│
│ Vault     │    Solo relay Tor anonimi              │ Vault    │
│ Keystore  │                                        │ Keystore │
└──────────┘                                      └──────────┘
```

Ogni dispositivo avvia il proprio motore Tor integrato e pubblica un **Tor Hidden Service** (servizio Onion v3). Quando due contatti si connettono:

1. **Handshake crittografico**: scambio di chiavi Schnorr su curva secp256k1
2. **Derivazione sessione**: ECDH effimero → HKDF-SHA-256 per derivare le chiavi di sessione
3. **Cifratura**: ogni messaggio è cifrato con AES-256-GCM prima di essere inviato
4. **Trasporto**: i dati viaggiano esclusivamente attraverso i relay Tor, mai in chiaro

I relay Tor instradano i pacchetti ma non possono leggerne il contenuto (è cifrato end-to-end) né sapere chi sta comunicando con chi (grazie al routing Onion a tre strati).

### Archiviazione locale sicura

Tutti i dati dell'app (messaggi, contatti, chiavi, impostazioni) sono conservati in un **Vault cifrato** protetto da Android Keystore. La chiave di cifratura è legata all'hardware del dispositivo e non è estraibile. Se il dispositivo è protetto da PIN/impronta, anche i dati di YapOn lo sono.

## Funzionalità nel dettaglio

### Messaggistica

- **Chat individuali** — Conversazioni uno a uno con testo, emoji ed emoticon. Puoi cercare nei messaggi, copiare, inoltrare e selezionare più messaggi contemporaneamente.
- **Reazioni** — Rispondi a un messaggio con una reazione emoji rapida, visibile sotto la bolla del messaggio.
- **Modifica messaggi** — Puoi modificare un messaggio già inviato (solo i tuoi). Il destinatario vede la versione aggiornata.
- **Cancellazione remota** — Cancella un messaggio per te e per il destinatario. Se la cancellazione non va a buon fine, puoi ritentare.
- **Indicatore di digitazione** — Vedi quando il contatto sta scrivendo, direttamente nella lista chat della schermata principale.
- **Ultimo accesso** — Visualizza l'ultimo accesso del contatto nella barra superiore della chat.
- **Ricevute di lettura** — Doppia spunta verde quando il messaggio è stato letto. Disattivabile dalle impostazioni.

### Gruppi

- **Chat di gruppo** — Conversazioni con più partecipanti, distribuite senza un dispositivo centrale. Ogni membro comunica direttamente con gli altri.
- **Gestione membri** — Aggiungi e rimuovi partecipanti. Visualizza le informazioni del gruppo.

### Chiamate vocali

- **Chiamate peer-to-peer** — Audio bidirezionale in tempo reale tramite WebRTC.
- **Relay audio Tor** — Quando una connessione diretta non è possibile (firewall, NAT simmetrico), l'audio viene codificato in µ-law (8 kHz mono, 100 ms per pacchetto) e trasmesso attraverso la connessione Tor esistente.
- **NAT traversal automatico** — L'app tenta in ordine: mappatura porte UPnP, scoperta indirizzo pubblico via STUN (9 server), e UDP hole punching per stabilire una connessione diretta senza passare da Tor.
- **ICE restart** — Se la connessione cade, l'app ritenta automaticamente fino a 2 volte.
- **Sensore di prossimità** — Lo schermo si spegne quando avvicini il telefono all'orecchio, sia durante la chiamata che durante lo squillo.
- **Tono di chiamata** — Tono udibile durante l'attesa della risposta.

### Messaggi effimeri

- **Timer di autodistruzione** — Imposta un timer (da 30 secondi a 24 ore) per ogni chat. I messaggi si autodistruggono dopo la lettura, sia sul tuo dispositivo che su quello del destinatario.
- **Configurazione per chat** — Ogni conversazione può avere il proprio timer, oppure nessuno.
- **Indicatore visivo** — I messaggi effimeri sono contrassegnati con un'icona timer nella chat.

### Multimedia

- **Foto e video** — Invia foto dalla galleria o scattate al momento. I video vengono compressi e inviati come allegati.
- **Messaggi vocali** — Registra e invia note vocali con riproduzione integrata direttamente nella bolla del messaggio.
- **Documenti e file** — Invia qualsiasi tipo di file. Il trasferimento avviene peer-to-peer attraverso Tor.
- **Visualizzatore multimediale** — Apri foto e video a schermo intero con gesti di zoom e swipe.
- **Avvisi trasferimenti** — Notifiche opzionali per monitorare lo stato dei trasferimenti file.

### Posizione e mappe

- **Condivisione posizione** — Invia la tua posizione GPS come scheda interattiva nella chat.
- **Mappa OpenStreetMap** — La scheda posizione mostra una mappa con tile OpenStreetMap e un segnaposto.
- **Reverse geocoding** — L'indirizzo viene risolto automaticamente dalle coordinate tramite il servizio Nominatim di OpenStreetMap.
- **Atlante offline** — L'app include un atlante vettoriale mondiale compresso. Le mappe base sono disponibili anche senza connessione internet.

### Contatti e identità

- **Identità crittografica** — Ogni utente è identificato da una coppia di chiavi, non da un numero telefonico. L'identità non può essere falsificata.
- **Inviti QR/link** — Aggiungi contatti scansionando un QR code o condividendo un link di invito tramite qualsiasi app.
- **Impronta di verifica** — Ogni contatto ha un'impronta a 16 cifre che puoi confrontare di persona per verificare l'identità.
- **Presentazioni private** — Un contatto fidato può presentarti a un'altra persona: ricevi la richiesta e decidi se accettare.
- **Profilo** — Nome, pseudonimo e avatar personalizzabili. La condivisione dell'avatar è opzionale.
- **Condivisione profilo** — Condividi il tuo profilo YapOn via SMS, WhatsApp o qualsiasi altra app.

### Privacy e impostazioni

- **Stato online** — Mostra o nascondi il tuo stato online agli altri contatti.
- **Indicatori di attività** — Scegli se far sapere agli altri quando stai digitando.
- **Condivisione avatar** — Decidi se inviare il tuo avatar ai contatti.
- **Ricevute di lettura** — Attivabili o disattivabili globalmente.
- **Protezione allegati** — Scanner locale opzionale che verifica i file ricevuti con firme aggiornate automaticamente via Tor.

### Backup e ripristino

- **Backup cifrato** — Esporta tutti i dati dell'app (messaggi, contatti, chiavi) in un file cifrato con AES-256-GCM.
- **Ripristino locale** — Importa un backup precedente per ripristinare tutto su un nuovo dispositivo o dopo una reinstallazione.
- **Nessun cloud** — Il backup resta sul dispositivo. Sta a te copiarlo in un posto sicuro.

### Personalizzazione

- **Tema chiaro/scuro** — Segue il tema di sistema o selezionabile manualmente.
- **Colore bolla** — Scegli il colore delle bolle dei messaggi inviati con un selettore colore dedicato.
- **Sfondo chat** — Imposta un'immagine di sfondo personalizzata per le conversazioni.
- **Collegamento launcher** — Aggiungi un contatto o gruppo come collegamento rapido sulla schermata home del dispositivo.

### Aggiornamenti

- **Controllo automatico** — All'avvio l'app verifica se è disponibile una nuova versione su GitHub.
- **Installazione diretta** — Scarica e installa l'aggiornamento direttamente dall'app, senza passare da un browser.
- **Changelog integrato** — Visualizza le novità prima di aggiornare.

### Rete e connessione

- **Tor integrato** — Il motore Tor è incluso nell'app. Non serve installare Orbot o altre app esterne.
- **Avvio automatico** — L'app può avviarsi automaticamente al boot del dispositivo.
- **Ricerca messaggi in background** — Controlla periodicamente se ci sono messaggi in arrivo anche quando l'app non è in primo piano.
- **Diagnostica connessione** — Visualizza lo stato della connessione Tor e i dettagli di connessione per ogni contatto.
- **Riprova connessione** — Forza un nuovo tentativo di connessione verso un contatto.

## Sicurezza

| Misura | Dettaglio |
| --- | --- |
| Cifratura sessioni | Handshake Schnorr secp256k1, ECDH effimero, HKDF-SHA-256, AES-256-GCM |
| Dati a riposo | Vault cifrato con chiave hardware protetta da Android Keystore |
| Trasporto | Esclusivamente Tor Onion v3, nessun fallback in chiaro |
| Identità | Chiave pubblica firmata, impronta verificabile, nessun numero telefonico |
| Allegati | Trasferimento cifrato peer-to-peer, scanner locale opzionale |
| Backup | AES-256-GCM, file locale, nessun upload cloud |

> **Nota:** Il protocollo è sperimentale e non ha ricevuto un audit crittografico indipendente. Per dettagli: [AUDIT_SICUREZZA.md](AUDIT_SICUREZZA.md)

## Installazione

### Download diretto
Scarica l'APK dalla pagina [**Releases**](https://github.com/Ferrazzi/YapOn/releases/latest). Abilita "Origini sconosciute" nelle impostazioni del dispositivo e installa.

### Compilazione da sorgente
```sh
git clone https://github.com/Ferrazzi/YapOn.git
cd YapOn
./gradlew :app:assembleDebug
```
**Requisiti:** Java 17+, Android SDK 35, Gradle 8.9

### Windows: compila con un doppio clic
Apri [`YapOn_Aggiorna_Compila_Installa.bat`](YapOn_Aggiorna_Compila_Installa.bat) per aggiornare il repo, compilare e installare su un dispositivo connesso via USB.

## Avvio rapido

1. Installa YapOn su due dispositivi Android
2. Completa il wizard iniziale: abilita Tor e le notifiche
3. Attendi che compaia **Tor connesso** nella schermata principale
4. Sul primo dispositivo, apri il menu e tocca **Nuovo contatto** per mostrare il QR o copiare il link di invito
5. Sul secondo dispositivo, scansiona il QR o incolla il link
6. Confronta le impronte a 16 cifre di persona e accetta il contatto
7. Inizia a chattare!

## Struttura del progetto

```
YapOn/
├── app/src/main/java/com/ferra/directchat/   # Sorgenti Java dell'app
│   ├── MainActivity.java                       # Interfaccia principale, chat, contatti
│   ├── ChatRuntime.java                        # Motore messaggistica, Tor, sessioni
│   ├── CallManager.java                        # Gestione chiamate WebRTC
│   ├── CallActivity.java                       # Interfaccia chiamata
│   ├── NatTraversal.java                       # UPnP, STUN, hole punching
│   ├── AppUpdater.java                         # Aggiornamenti in-app da GitHub
│   └── ...                                      # Vault, SignalCrypto, contatti, gruppi
├── app/atlas/                                   # Atlante offline mondiale compresso
├── branding/                                    # Icona, palette colori, identità visiva
├── update/                                      # version.json per aggiornamenti in-app
├── docs/                                        # Documentazione e storico modifiche
├── tests/                                       # Test automatici
└── tools/                                       # Script di build e utilità
```

---

# 🇬🇧 English

## What is YapOn?

YapOn is a fully decentralized messaging app for Android. There is no central server: every message, attachment and call travels directly between participants' devices through the Tor network.

No phone number, email address or cloud account required. At installation the app generates a cryptographic key pair and a unique Onion v3 address that becomes your identity. To communicate with someone you just exchange an invite via QR code or private link.

All data stays exclusively on the devices. If you uninstall the app, your messages are gone — they are not stored anywhere else.

## How it works

### Peer-to-peer architecture

```
┌──────────┐                                      ┌──────────┐
│ Device A │──── Tor Hidden Service (Onion v3) ────│ Device B │
│          │                                        │          │
│ Tor Engine│    No intermediate server              │Tor Engine│
│ Vault     │    Only anonymous Tor relays           │ Vault    │
│ Keystore  │                                        │ Keystore │
└──────────┘                                      └──────────┘
```

Each device runs its own built-in Tor engine and publishes a **Tor Hidden Service** (Onion v3 service). When two contacts connect:

1. **Cryptographic handshake**: Schnorr key exchange over secp256k1 curve
2. **Session derivation**: ephemeral ECDH → HKDF-SHA-256 to derive session keys
3. **Encryption**: every message is encrypted with AES-256-GCM before sending
4. **Transport**: data travels exclusively through Tor relays, never in cleartext

Tor relays route packets but cannot read the content (it's end-to-end encrypted) or know who is communicating with whom (thanks to three-layer Onion routing).

### Secure local storage

All app data (messages, contacts, keys, settings) is stored in an **encrypted Vault** protected by Android Keystore. The encryption key is bound to the device hardware and cannot be extracted. If the device is protected by PIN/fingerprint, YapOn data is too.

## Features in detail

### Messaging

- **One-on-one chats** — Text conversations with emoji and emoticons. Search through messages, copy, forward and multi-select.
- **Reactions** — React to a message with a quick emoji reaction, visible below the message bubble.
- **Edit messages** — Edit a message you already sent. The recipient sees the updated version.
- **Remote deletion** — Delete a message for yourself and the recipient. If deletion fails, you can retry.
- **Typing indicator** — See when a contact is typing, directly in the chat list on the home screen.
- **Last seen** — View a contact's last seen time in the top bar of the chat.
- **Read receipts** — Double green checkmark when a message has been read. Can be disabled in settings.

### Groups

- **Group chats** — Conversations with multiple participants, distributed without a central device. Each member communicates directly with the others.
- **Member management** — Add and remove participants. View group information.

### Voice calls

- **Peer-to-peer calls** — Real-time bidirectional audio via WebRTC.
- **Tor audio relay** — When a direct connection isn't possible (firewall, symmetric NAT), audio is encoded in µ-law (8 kHz mono, 100 ms per packet) and transmitted through the existing Tor connection.
- **Automatic NAT traversal** — The app tries in order: UPnP port mapping, public address discovery via STUN (9 servers), and UDP hole punching to establish a direct connection without going through Tor.
- **ICE restart** — If the connection drops, the app automatically retries up to 2 times.
- **Proximity sensor** — The screen turns off when you bring the phone to your ear, both during the call and while ringing.
- **Call tone** — Audible tone while waiting for the other party to answer.

### Ephemeral messages

- **Self-destruct timer** — Set a timer (from 30 seconds to 24 hours) per chat. Messages self-destruct after being read, on both your device and the recipient's.
- **Per-chat configuration** — Each conversation can have its own timer, or none.
- **Visual indicator** — Ephemeral messages are marked with a timer icon in the chat.

### Media

- **Photos and videos** — Send photos from the gallery or taken on the spot. Videos are compressed and sent as attachments.
- **Voice messages** — Record and send voice notes with built-in playback directly in the message bubble.
- **Documents and files** — Send any type of file. Transfer happens peer-to-peer through Tor.
- **Media viewer** — Open photos and videos fullscreen with zoom and swipe gestures.
- **Transfer alerts** — Optional notifications to monitor file transfer status.

### Location and maps

- **Location sharing** — Send your GPS location as an interactive card in the chat.
- **OpenStreetMap** — The location card shows a map with OpenStreetMap tiles and a pin marker.
- **Reverse geocoding** — The address is automatically resolved from coordinates via OpenStreetMap's Nominatim service.
- **Offline atlas** — The app includes a compressed world vector atlas. Base maps are available even without internet.

### Contacts and identity

- **Cryptographic identity** — Each user is identified by a key pair, not a phone number. The identity cannot be forged.
- **QR/link invites** — Add contacts by scanning a QR code or sharing an invite link through any app.
- **Verification fingerprint** — Each contact has a 16-digit fingerprint you can compare in person to verify identity.
- **Private introductions** — A trusted contact can introduce you to someone else: you receive the request and decide whether to accept.
- **Profile** — Customizable name, nickname and avatar. Avatar sharing is optional.
- **Profile sharing** — Share your YapOn profile via SMS, WhatsApp or any other app.

### Privacy and settings

- **Online status** — Show or hide your online status from other contacts.
- **Activity indicators** — Choose whether to let others know when you're typing.
- **Avatar sharing** — Decide whether to send your avatar to contacts.
- **Read receipts** — Globally toggle on or off.
- **Attachment protection** — Optional local scanner that checks received files with signatures auto-updated via Tor.

### Backup and restore

- **Encrypted backup** — Export all app data (messages, contacts, keys) to an AES-256-GCM encrypted file.
- **Local restore** — Import a previous backup to restore everything on a new device or after a reinstallation.
- **No cloud** — The backup stays on the device. It's up to you to copy it somewhere safe.

### Customization

- **Light/dark theme** — Follows system theme or manually selectable.
- **Bubble color** — Choose the color of sent message bubbles with a dedicated color picker.
- **Chat wallpaper** — Set a custom background image for conversations.
- **Launcher shortcut** — Add a contact or group as a quick shortcut on the device home screen.

### Updates

- **Automatic check** — At startup the app checks if a new version is available on GitHub.
- **Direct install** — Download and install the update directly from the app, no browser needed.
- **Built-in changelog** — View what's new before updating.

### Network and connectivity

- **Built-in Tor** — The Tor engine is included in the app. No need to install Orbot or other external apps.
- **Auto-start** — The app can start automatically at device boot.
- **Background message pull** — Periodically checks for incoming messages even when the app is not in the foreground.
- **Connection diagnostics** — View Tor connection status and connection details for each contact.
- **Retry connection** — Force a new connection attempt to a contact.

## Security

| Measure | Detail |
| --- | --- |
| Session encryption | Schnorr secp256k1 handshake, ephemeral ECDH, HKDF-SHA-256, AES-256-GCM |
| Data at rest | Encrypted vault with hardware key protected by Android Keystore |
| Transport | Tor Onion v3 only, no cleartext fallback |
| Identity | Signed public key, verifiable fingerprint, no phone number |
| Attachments | Encrypted peer-to-peer transfer, optional local scanner |
| Backup | AES-256-GCM, local file, no cloud upload |

> **Note:** The protocol is experimental and has not undergone an independent cryptographic audit. See: [AUDIT_SICUREZZA.md](AUDIT_SICUREZZA.md)

## Installation

### Direct download
Download the APK from the [**Releases**](https://github.com/Ferrazzi/YapOn/releases/latest) page. Enable "Unknown sources" in your device settings and install.

### Build from source
```sh
git clone https://github.com/Ferrazzi/YapOn.git
cd YapOn
./gradlew :app:assembleDebug
```
**Requirements:** Java 17+, Android SDK 35, Gradle 8.9

### Windows: build with a double-click
Open [`YapOn_Aggiorna_Compila_Installa.bat`](YapOn_Aggiorna_Compila_Installa.bat) to update the repo, build and install on a device connected via USB.

## Quick start

1. Install YapOn on two Android devices
2. Complete the initial wizard: enable Tor and notifications
3. Wait for **Tor connected** to appear on the home screen
4. On the first device, open the menu and tap **New contact** to show the QR or copy the invite link
5. On the second device, scan the QR or paste the link
6. Compare the 16-digit fingerprints in person and accept the contact
7. Start chatting!

## Project structure

```
YapOn/
├── app/src/main/java/com/ferra/directchat/   # App Java sources
│   ├── MainActivity.java                       # Main UI, chat, contacts
│   ├── ChatRuntime.java                        # Messaging engine, Tor, sessions
│   ├── CallManager.java                        # WebRTC call management
│   ├── CallActivity.java                       # Call UI
│   ├── NatTraversal.java                       # UPnP, STUN, hole punching
│   ├── AppUpdater.java                         # In-app updates from GitHub
│   └── ...                                      # Vault, SignalCrypto, contacts, groups
├── app/atlas/                                   # Compressed offline world atlas
├── branding/                                    # Icon, color palette, visual identity
├── update/                                      # version.json for in-app updates
├── docs/                                        # Documentation and changelog
├── tests/                                       # Automated tests
└── tools/                                       # Build scripts and utilities
```

---

## Dependencies

| Library | Purpose |
| --- | --- |
| [Tor Android](https://github.com/guardianproject/tor-android) | Tor engine and hidden service |
| [secp256k1-kmp](https://github.com/ACINQ/secp256k1-kmp) | Schnorr signatures, ECDH key exchange |
| [ZXing](https://github.com/zxing/zxing) | QR code generation and scanning |
| [WebRTC](https://webrtc.org/) | Voice calls, ICE, NAT traversal |

## License

YapOn source code is provided as-is for educational and personal use. Third-party components retain their respective licenses.

---

<div align="center">
  <b>YapOn</b> — Talk freely. Stay private.<br/>
  Made with ❤️ by <a href="https://github.com/Ferrazzi">Ferrazzi</a>
</div>
