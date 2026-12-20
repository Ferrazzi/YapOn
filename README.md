<div align="center">
  <img src="branding/YapOn_Icon.png" alt="YapOn" width="112" />

  # YapOn

  ### Talk freely. Stay private.

  [![Download APK](https://img.shields.io/github/v/release/Ferrazzi/YapOn?label=Download%20APK&color=007D81&style=for-the-badge)](https://github.com/Ferrazzi/YapOn/releases/latest)

  **Android 8.0+** · **v3.4** · **Java 17** · **Tor Onion v3**

  🇮🇹 [Italiano](#-italiano) · 🇬🇧 [English](#-english)
</div>

---

# 🇮🇹 Italiano

## Cos'è YapOn?

YapOn è un'app di messaggistica per Android che non usa server centrali.
Le conversazioni viaggiano direttamente tra i dispositivi attraverso la rete Tor.
Non serve un numero di telefono, un account cloud o un server di YapOn.

Ogni installazione genera la propria identità crittografica e un indirizzo Onion.
Due persone si aggiungono tramite QR code o invito privato. I messaggi, gli allegati e i dati risiedono esclusivamente sui dispositivi dei partecipanti.

## Funzionalità

- **Chat** — Conversazioni individuali con emoji, reazioni, ricerca, copia, inoltro e selezione multipla
- **Gruppi** — Conversazioni distribuite senza un dispositivo centrale
- **Chiamate vocali** — Chiamate audio peer-to-peer con relay Tor automatico e NAT traversal (UPnP + STUN + hole punching)
- **Multimedia** — Foto, video, messaggi vocali con riproduzione integrata, documenti e file
- **Messaggi effimeri** — Timer di autodistruzione configurabile per ogni chat
- **Condivisione** — Dal menu Condividi di Android, contatti e posizione GPS
- **Mappe offline** — Atlante vettoriale mondiale incluso nell'app, nessun download di mappe
- **Posizione** — Scheda con mappa OpenStreetMap e indirizzo via reverse geocoding
- **Contatti** — Pseudonimo, avatar, inviti QR/link, impronta di verifica a 16 cifre
- **Presentazioni private** — Aggiungi contatti tramite persone fidate
- **Privacy** — Ricevute di lettura, stato online, indicatori di attività configurabili
- **Protezione allegati** — Scanner locale opzionale con firme aggiornate via Tor
- **Backup locale** — Esportazione e ripristino cifrato (AES-256-GCM) su dispositivo
- **Aggiornamenti in-app** — Controllo automatico e installazione diretta da GitHub
- **Tema** — Chiaro/scuro, colore bolla personalizzabile, sfondo chat

## Come funziona

```
Telefono A ←→ Rete Tor (relay distribuiti) ←→ Telefono B
```

Entrambi i telefoni custodiscono i propri dati. Ogni app avvia il proprio motore Tor integrato e pubblica un servizio Onion. Le sessioni verificano le identità e cifrano le informazioni prima del trasporto. Nessun messaggio passa attraverso un server di YapOn.

## Privacy e sicurezza

| Misura | Descrizione |
| --- | --- |
| Cifratura sessioni | Handshake Schnorr secp256k1, ECDH effimero, HKDF-SHA-256, AES-256-GCM |
| Dati a riposo | Vault cifrato con chiave protetta da Android Keystore |
| Trasporto | Esclusivamente Tor Onion v3, nessun fallback in chiaro |
| Identità | Inviti firmati, impronta verificabile, nessun numero telefonico |

> **Nota:** Il protocollo è sperimentale e non ha ricevuto un audit crittografico indipendente. Per dettagli: [AUDIT_SICUREZZA.md](AUDIT_SICUREZZA.md)

## Installazione

### Download diretto
Scarica l'ultima versione dalla pagina [**Releases**](https://github.com/Ferrazzi/YapOn/releases/latest). Installa l'APK abilitando "Origini sconosciute" nelle impostazioni del dispositivo.

### Compilazione da sorgente
```sh
git clone https://github.com/Ferrazzi/YapOn.git
cd YapOn
./gradlew :app:assembleDebug
```

**Requisiti:** Java 17+, Android SDK 35, Gradle 8.9

### Windows: compila con un doppio clic
Apri [`YapOn_Aggiorna_Compila_Installa.bat`](YapOn_Aggiorna_Compila_Installa.bat) per aggiornare, compilare e installare su un dispositivo connesso.

## Avvio rapido

1. Installa YapOn su due dispositivi Android
2. Completa il wizard, abilita Tor e le notifiche
3. Attendi **Tor connesso** e la disponibilità dell'invito
4. Condividi il QR/link dal primo dispositivo
5. Scansiona o incolla l'invito sul secondo dispositivo
6. Confronta l'impronta e accetta il contatto
7. Inizia a chattare!

## Struttura del progetto

```
YapOn/
├── app/src/main/java/com/ferra/directchat/   # Sorgenti principali
├── app/atlas/                                  # Atlante offline compresso
├── branding/                                   # Identità visiva
├── docs/                                       # Documentazione e storico
├── tests/                                      # Test automatici
└── tools/                                      # Script di build
```

---

# 🇬🇧 English

## What is YapOn?

YapOn is an Android messaging app that doesn't use central servers.
Conversations travel directly between devices through the Tor network.
No phone number, cloud account, or YapOn server required.

Each installation generates its own cryptographic identity and an Onion address.
Two people connect via QR code or private invite. Messages, attachments, and data reside exclusively on participants' devices.

## Features

- **Chat** — One-on-one conversations with emoji, reactions, search, copy, forward, and multi-select
- **Groups** — Distributed conversations without a central device
- **Voice calls** — Peer-to-peer audio calls with automatic Tor relay and NAT traversal (UPnP + STUN + hole punching)
- **Media** — Photos, videos, voice messages with built-in player, documents, and files
- **Ephemeral messages** — Configurable self-destruct timer per chat
- **Sharing** — From Android's Share menu, contacts and GPS location
- **Offline maps** — Built-in world vector atlas, no map downloads needed
- **Location** — Map card with OpenStreetMap tiles and reverse geocoding
- **Contacts** — Nickname, avatar, QR/link invites, 16-digit verification fingerprint
- **Private introductions** — Add contacts through trusted people
- **Privacy** — Configurable read receipts, online status, and activity indicators
- **Attachment protection** — Optional local scanner with Tor-updated signatures
- **Local backup** — Encrypted export and restore (AES-256-GCM) on device
- **In-app updates** — Automatic check and direct install from GitHub
- **Theme** — Light/dark mode, custom bubble color, chat wallpaper

## How it works

```
Phone A ←→ Tor Network (distributed relays) ←→ Phone B
```

Both phones store their own data. Each app runs its own built-in Tor engine and publishes an Onion service. Sessions verify identities and encrypt information before transport. No message goes through a YapOn server.

## Privacy & security

| Measure | Description |
| --- | --- |
| Session encryption | Schnorr secp256k1 handshake, ephemeral ECDH, HKDF-SHA-256, AES-256-GCM |
| Data at rest | Encrypted vault with Android Keystore-protected key |
| Transport | Tor Onion v3 only, no cleartext fallback |
| Identity | Signed invites, verifiable fingerprint, no phone number |

> **Note:** The protocol is experimental and has not undergone an independent cryptographic audit. See: [AUDIT_SICUREZZA.md](AUDIT_SICUREZZA.md)

## Installation

### Direct download
Download the latest version from the [**Releases**](https://github.com/Ferrazzi/YapOn/releases/latest) page. Install the APK by enabling "Unknown sources" in your device settings.

### Build from source
```sh
git clone https://github.com/Ferrazzi/YapOn.git
cd YapOn
./gradlew :app:assembleDebug
```

**Requirements:** Java 17+, Android SDK 35, Gradle 8.9

### Windows: build with a double-click
Open [`YapOn_Aggiorna_Compila_Installa.bat`](YapOn_Aggiorna_Compila_Installa.bat) to update, build, and install on a connected device.

## Quick start

1. Install YapOn on two Android devices
2. Complete the wizard, enable Tor and notifications
3. Wait for **Tor connected** and invite availability
4. Share the QR/link from the first device
5. Scan or paste the invite on the second device
6. Verify the fingerprint and accept the contact
7. Start chatting!

## Project structure

```
YapOn/
├── app/src/main/java/com/ferra/directchat/   # Main sources
├── app/atlas/                                  # Compressed offline atlas
├── branding/                                   # Visual identity
├── docs/                                       # Documentation and history
├── tests/                                      # Automated tests
└── tools/                                      # Build scripts
```

---

## Dependencies

- [Guardian Project · Tor Android](https://github.com/guardianproject/tor-android)
- [ACINQ · secp256k1-kmp](https://github.com/ACINQ/secp256k1-kmp)
- [ZXing](https://github.com/zxing/zxing)
- [WebRTC](https://webrtc.org/) (voice calls)

## License

YapOn source code is provided as-is. Third-party components retain their respective licenses.

---

<div align="center">
  <b>YapOn</b> — Talk freely. Stay private.<br/>
  Made with ❤️ by <a href="https://github.com/Ferrazzi">Ferrazzi</a>
</div>
