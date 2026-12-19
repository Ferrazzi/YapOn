<div align="center">
  <img src="branding/YapOn_Icon.png" alt="Logo YapOn" width="112" />

  # YapOn

  ### Talk freely. Stay private.

  **La messaggistica privata, senza un server centrale che custodisce le tue conversazioni.**

  **Android 8.0+** · **3.2 Beta** · **Java 17** · **Tor Onion v3**
</div>

> **YapOn** è un'app di messaggistica per Android progettata per comunicare
> liberamente, riducendo la quantità di dati personali affidati a terzi.
> Non utilizza un numero di telefono, un account cloud o un server di
> YapOn per lo scambio e l'archiviazione dei messaggi.

## Cos'è YapOn?

YapOn nasce da un'idea semplice: l'esperienza di una moderna app di chat
dovrebbe essere intuitiva anche quando l'architettura è decentralizzata.

Ogni installazione possiede una propria identità crittografica e un indirizzo
Onion. Due persone si aggiungono volontariamente attraverso un QR o un invito
privato e comunicano tramite la rete Tor. Il contenuto delle conversazioni
viene cifrato a livello applicativo, oltre alle protezioni offerte da Tor.
Messaggi, allegati e code di invio risiedono sui dispositivi partecipanti.

Questo significa **nessun server di messaggistica YapOn**, non assenza di
infrastruttura Internet: Tor utilizza una rete distribuita di relay gestiti
da terzi. L'obiettivo è ridurre l'esposizione dei dati e degli indirizzi IP
tra i partecipanti, non promettere invisibilità assoluta.

## Funzionalità

| Area | Cosa puoi fare |
| --- | --- |
| **Chat** | Conversazioni individuali, liste con avatar, anteprime, orari e badge, data giornaliera, testi, emoji, reazioni, ricerca, copia, inoltro e selezione multipla. |
| **Gruppi** | Conversazioni distribuite: il mittente consegna ai membri senza dipendere da un dispositivo centrale. I membri non vengono aggiunti automaticamente alla rubrica privata. |
| **Multimedia** | Foto dalla galleria o fotocamera, video, messaggi vocali con riproduzione integrata, cursore e velocità, documenti e file. |
| **Condivisione** | Dal menu Condividi di Android scegli YapOn, poi tocca il contatto o gruppo per accodare il contenuto e aprire la chat. Condividi anche contatti e posizione GPS. |
| **Contatti** | Pseudonimo, avatar facoltativo, inviti QR/link, impronta di 16 cifre e verifica dell'identità. Nome e foto appartengono al profilo del contatto. |
| **Presentazioni private** | Chiedi o proponi un nuovo contatto attraverso persone fidate, con approvazione e inviti mirati; nessuna rubrica pubblica. |
| **Background** | Coda persistente, tentativi automatici, notifiche, ricezione a schermo spento e avvio dopo il primo sblocco successivo al riavvio. |
| **Privacy** | Ricevute di lettura, stato online, indicatori di attività e anteprime delle notifiche configurabili. |
| **Protezione allegati** | Scanner locale opzionale, aggiornamento periodico delle firme via Tor, modalità rigorosa e quarantena cifrata. |
| **Backup locale** | Esportazione e ripristino di profilo, contatti, gruppi, conversazioni, allegati e quarantena in un archivio compresso cifrato, vincolato alla stessa installazione. |
| **Mappe** | Atlante vettoriale mondiale già incluso nell'app, visualizzazione della posizione offline senza scaricare mappe. |
| **Interfaccia** | Tema chiaro/scuro, composer dinamico con animazioni, galleria recente, menu coerenti e wizard iniziale ripetibile. |

## Backup e ripristino locale

In **Impostazioni → Backup e ripristino** puoi creare un file
`.yapbackup` in memoria interna o Download e ripristinarlo dalla stessa
installazione di YapOn. Il selettore richiede un documento locale: non è
previsto un provider cloud o un servizio di YapOn.

- Il file include nome e avatar del profilo, contatti e relative foto,
  gruppi, messaggi, ricevute, reazioni, code persistenti, allegati e
  quarantena. Le preferenze di privacy, gli inviti correnti, le chiavi
  dell'identità e le firme antivirus non vengono sostituiti.
- La compressione GZIP avviene prima della cifratura AES-256-GCM in blocchi
  autenticati e numerati. Il contenuto e i nomi dei file sono cifrati; la
  dimensione e il nome esterno dell'archivio restano visibili.
- Una chiave dedicata non esportata tramite l'app viene custodita
  nell'Android Keystore. Il ripristino verifica anche l'identità
  crittografica locale. Nessuna password né trasmissione di rete.
- **Limite importante:** un backup di questa versione non è un metodo di
  migrazione o recupero dopo il reset, la disinstallazione o la
  cancellazione dei dati dell'app. Funziona nella stessa installazione
  per la quale la chiave è ancora disponibile. Conservare il file da
  solo non basta a recuperarlo su un altro dispositivo.
- Il ripristino verifica tutti i blocchi e gli hash degli allegati,
  prepara una nuova generazione dell'archivio media privato e pubblica
  il riferimento insieme ai metadati in un unico salvataggio del Vault.
  I dati correnti vengono sostituiti, non uniti. Dopo il ripristino
  l'app va riaperta; non effettuare downgrade a versioni precedenti.
- Durante la procedura Tor viene temporaneamente sospeso. I messaggi
  ancora in coda nel backup possono essere nuovamente tentati alla
  riapertura. Il backup non recupera contenuti eliminati prima della
  sua creazione e non revoca copie già ricevute da altri dispositivi.

## Come funziona

### 1. Identità e contatti

- Alla prima configurazione scegli un nome o pseudonimo e le preferenze di
  privacy, permessi, protezione e servizio in background.
- L'app genera o recupera localmente una coppia di chiavi e un'identità Onion
  persistente.
- Condividi il tuo QR o link privato. Il destinatario verifica l'impronta e
  la richiesta di contatto; la comunicazione viene autorizzata.
- Il codice di 16 cifre è una rappresentazione abbreviata dell'impronta:
  **non è una directory di ricerca globale e non sostituisce la chiave completa**.
  Per aggiungere nuovi contatti serve un invito o una presentazione autorizzata.

### 2. Collegamento e invio

```mermaid
flowchart LR
    A["Telefono A<br/>Chat e coda cifrate"] <-->|"Sessione applicativa autenticata"| T["Rete Tor<br/>Relay distribuiti"]
    T <-->|"Onion Service v3"| B["Telefono B<br/>Chat e allegati cifrati"]
```

Entrambi i telefoni custodiscono i propri dati. Ogni app avvia il proprio motore
Tor integrato e pubblica il proprio servizio Onion. La sessione applicativa
verifica le identità e cifra le informazioni prima del trasporto. Le chat
Onion-to-Onion non passano attraverso un exit relay verso il web pubblico.

### 3. Quando il destinatario non è disponibile

Un messaggio o un file resta nella coda cifrata del mittente. YapOn ritenta
automaticamente quando può stabilire una connessione; il destinatario può
ricevere anche con la schermata dell'app chiusa, se il servizio è attivo.

Non c'è una casella postale remota. Se il mittente e il destinatario non sono
mai contemporaneamente raggiungibili, la consegna non avviene. Un telefono
spento, senza Internet o con il servizio sospeso non può ricevere.

La versione 3.1 mostra stati semplici, ad esempio:

> Box non è disponibile  
> Invio in coda · riprovo automaticamente

Quando è previsto un nuovo tentativo viene mostrato anche il relativo conto
alla rovescia. I dettagli tecnici restano nella diagnostica.

### 4. Gruppi e rete di fiducia

Nei gruppi ogni mittente invia una copia cifrata del messaggio ai partecipanti
autorizzati. Il creatore non funge da server né deve rimanere online.
Una chat privata con un partecipante richiede un consenso separato.

Le presentazioni private consentono di ampliare la rete dei contatti senza
pubblicare un elenco di utenti; l'intermediario inoltra gli inviti autorizzati,
non i messaggi delle conversazioni che ne derivano.

## Privacy e sicurezza

La sicurezza di YapOn è un obiettivo di progettazione, non una garanzia di
invulnerabilità. Il software è ancora in **beta sperimentale**.

| Misura | Descrizione |
| --- | --- |
| Cifratura delle sessioni | Handshake firmato Schnorr secp256k1, scambio ECDH effimero, HKDF-SHA-256 e AES-256-GCM; chiavi direzionali e controllo delle sequenze. È un protocollo applicativo sperimentale, **non Signal Protocol**. |
| Protezione a riposo | Vault e media cifrati; la chiave del Vault è protetta da Android Keystore. Le chiavi operative devono essere accessibili in memoria durante l'uso. |
| Trasporto | Sessioni di chat esclusivamente tramite Tor Onion v3. Non è previsto un fallback WebRTC, Nostr o diretto in chiaro. |
| Identità | Inviti firmati, impronta da confrontare e autorizzazione dei contatti; nessun numero telefonico obbligatorio. |
| Dati condivisi | Avatar personale opzionale; foto in modalità foto ricodificate senza EXIF. File originali, posizione e contatti possono identificare chi li condivide. |
| Riservatezza | Opzioni per ricevute, presenza, attività e notifiche private; nessun servizio push centrale per le chat. |
| File ricevuti | Scanner locale opzionale che analizza gli allegati prima della consegna. Aggiornamenti delle liste pubbliche SI-CERT via HTTPS su un circuito Tor isolato dalle chat; nessun contenuto di conversazione inviato al feed. |

**Limiti importanti**

- Tor non rende anonimo un dispositivo compromesso e non impedisce ogni
  correlazione del traffico. L'operatore di rete può rilevare l'uso di Tor.
- Il destinatario può conservare, copiare o inoltrare ciò che riceve.
  L'eliminazione per tutti richiede conferma remota e non ritira copie esterne.
- App esterne, tastiere, clipboard, fotocamera o apertura di documenti possono
  esporre dati. Alcune elaborazioni multimediali usano file temporanei privati.
- Lo scanner locale non è un antivirus completo per Android e non può
  garantire il riconoscimento di ogni malware. Apri file e APK solo se ti fidi
  della provenienza; YapOn non li installa automaticamente.
- Il protocollo non ha ricevuto un audit crittografico indipendente.
  I test automatizzati non dimostrano l'assenza di vulnerabilità.

Per dettagli tecnici, verifiche e modello di minaccia consulta
[AUDIT_SICUREZZA.md](AUDIT_SICUREZZA.md).

## Ricezione in background

YapOn utilizza un servizio foreground Android per mantenere Tor attivo e
gestire i trasferimenti. La voce **Impostazioni → Rete Tor e background →
Avvio automatico** permette di riprendere la connessione dopo il primo
sblocco del dispositivo, senza aprire manualmente l'interfaccia.

Android può limitare il processo per risparmio energetico, notifiche negate,
restrizioni del produttore o arresto forzato. La consegna richiede anche il
bootstrap e la pubblicazione del servizio Onion. Il comportamento reale su
dispositivi e versioni Android diversi deve essere collaudato.

## Mappe esclusivamente offline

L'atlante incluso contiene dati Natural Earth e GeoNames: confini, strade
principali/regionali e località nel mondo. L'app non deve scaricare mappe né
contattare un geocoder remoto; la via può essere inserita manualmente.

Nel repository l’archivio compresso è conservato in tre parti binarie in
`app/atlas/`. Gradle le ricompone e verifica dimensione e SHA-256 prima
del packaging. Il file nell’APK è identico, senza download aggiuntivi.

Non è un database completo di OpenStreetMap o un navigatore con tutti
i numeri civici. Se si sceglie un navigatore esterno, quell'app può usare
Internet. Provenienza, attribuzioni e riproducibilità:
[MAPPE_OFFLINE.md](MAPPE_OFFLINE.md).

## Avvio rapido

1. Compila e installa YapOn su due dispositivi Android.
2. Completa il wizard; abilita Tor e, se desiderato, la ricezione in
   background e le notifiche.
3. Attendi **Tor connesso** e la disponibilità dell'invito privato.
4. Dal profilo del primo dispositivo condividi il QR/link.
5. Sul secondo dispositivo apri **Nuovo contatto**, scansiona il QR oppure
   incolla l'invito. Confronta l'impronta tramite un canale fidato e accetta
   la richiesta di contatto sull'altro dispositivo.
6. Invia un testo, una foto e un file; prova anche con il ricevente in
   background e con connessioni Internet differenti.

## Compilazione

### Requisiti

| Componente | Versione |
| --- | --- |
| Android minimo | 8.0 (API 26) |
| Android compile SDK | 35 |
| Target SDK | 34 |
| Java | 17 o superiore |
| Gradle wrapper | 8.9 |
| Android Gradle Plugin | 8.7.3 |
| ABI | arm64-v8a, armeabi-v7a, x86_64 |

Il repository contiene un progetto Gradle Android completo. Non serve un
NDK locale: il task `extractTorDaemon` verifica l'hash del pacchetto Tor e
estrae i binari nativi attesi; Gradle risolve le dipendenze da Google Maven
e Maven Central.

### DroidForge

Clona o scarica il repository privato con le tue credenziali autorizzate,
apri la directory che contiene `settings.gradle` in DroidForge e avvia
`assembleDebug`.

### Android Studio / terminale

```sh
git clone https://github.com/Ferrazzi/YapOn.git
cd YapOn
./gradlew :app:assembleDebug
```

### Windows: aggiorna, compila e installa con un doppio clic

Dopo aver clonato il repository in una cartella locale, apri
**[`YapOn_Aggiorna_Compila_Installa.bat`](YapOn_Aggiorna_Compila_Installa.bat)**.
Il launcher avvia [`tools/YapOn_Build.ps1`](tools/YapOn_Build.ps1), utilizzabile
con Windows PowerShell 5.1 e PowerShell 7.

Occorrono Git per Windows (con accesso al repository privato tramite Git
Credential Manager o SSH), JDK 17+, Android SDK 35 e Platform-Tools.
Lo script cerca l'SDK in `local.properties`, `ANDROID_HOME`,
`ANDROID_SDK_ROOT` e nella posizione standard di Android Studio; cerca
ADB nell'SDK o nel PATH.

1. Aggiorna il branch corrente da `origin` **solo in fast-forward**.
   Se ci sono modifiche locali o commit non pubblicati, si ferma.
   Non esegue reset, stash, clean né sovrascritture forzate.
2. Compila tramite `gradlew.bat :app:assembleDebug`.
3. Mostra i dispositivi ADB autorizzati con nome, seriale e tipo di collegamento
   (USB, rete/Wi-Fi o emulatore). Scegli il numero corrispondente; `R` aggiorna
   l'elenco, `C` connette un indirizzo IP:porta, `P` esegue l'associazione
   tramite codice di Debug wireless e `Q` annulla l'installazione.
4. Installa solo sul dispositivo scelto con `adb -s SERIAL install -r APK`.
   Non disinstalla YapOn, non cancella i dati e non concede permessi in modo
   automatico. Se firma o versione non sono compatibili, segnala l'errore.

Per USB, abilita Debug USB e accetta l'autorizzazione sul telefono.
Per Wi-Fi, abilita Debug wireless nelle opzioni sviluppatore; la porta di
associazione e quella di connessione sono distinte. Usa `P` se necessario
e poi `C` con l'indirizzo di connessione mostrato da Android.

Non occorre clonare nuovamente o sostituire il progetto a ogni versione.
Per compilare soltanto, resta disponibile `gradlew.bat :app:assembleDebug`.

APK generato: `app/build/outputs/apk/debug/app-debug.apk`.

L'Application ID rimane `com.ferra.directchat` per preservare la
compatibilità con le installazioni precedenti. Per aggiornare in-place
usa la stessa firma dell'APK installato; non disinstallare l'app se vuoi
conservare chat e identità. Il repository non contiene chiavi di firma
private. Per la produzione usa una firma release tua.

`materializeBundledAtlas` ricostruisce l’atlante incluso da parti locali e
lo inserisce negli asset generati. Non richiede connessione a servizi di mappe.

### Test

```sh
sh tests/run-host-tests.sh
python3 tools/verify_atlas.py
```

Su Linux è inoltre possibile passare il percorso di un eseguibile Tor
a `tests/run-host-tests.sh` per le prove locali del ControlPort.

**YapOn 3.1:** 639 verifiche PASS registrate nella suite host, nei controlli
dell'atlante, nel test Tor locale, nelle verifiche di integrazione del codice
e nella compilazione Java 17/risorse Android SDK 35/generazione DEX. Non
equivalgono a 639 prove su Android fisico, a un APK release firmato o a un
audit indipendente. Rimangono da eseguire le verifiche di interfaccia,
prestazioni, trasmissione tra dispositivi su Tor pubblico e avvio reale.

Risultati storici: [TEST_3.1_RESULTS.txt](docs/collaudi/TEST_3.1_RESULTS.txt).
Nuovi controlli: [TEST_3.2_RESULTS.txt](docs/collaudi/TEST_3.2_RESULTS.txt).
Procedura su dispositivi: [COLLAUDO.txt](docs/collaudi/COLLAUDO.txt).
Tutti i rapporti: [docs/collaudi/](docs/collaudi/).

## Struttura del progetto

```text
YapOn/
├── app/
│   ├── build.gradle
│   ├── atlas/               # Atlante compresso in parti
│   └── src/main/
│       ├── java/com/ferra/directchat/
│       ├── res/
│       ├── assets/atlas/
│       └── AndroidManifest.xml
├── branding/                # Identità visiva
├── docs/                    # Documentazione e storico
│   └── collaudi/            # Procedure e risultati di tutte le versioni
├── gradle/                  # Wrapper e ricomposizione atlante
├── tests/                   # Sorgenti e runner dei test automatici
├── tools/                   # Atlante offline e script build Windows
├── AUDIT_SICUREZZA.md
├── MAPPE_OFFLINE.md
├── YapOn_Aggiorna_Compila_Installa.bat
└── README.md
```

Principali moduli: `ChatRuntime` e `ChatService` (orchestrazione e background),
`TorTransport`, `TorDaemon`, `TorHandshake` e `TorCipher` (trasporto e sessione),
`Vault`, `ChatStore` e `BlobStore` (dati locali), `TransferEngine` (allegati),
`GroupWire` e `IntroWire` (gruppi e presentazioni), `MalwareProtection`
(protezione), `BuiltinAtlas` (mappe), `MainActivity` e `DynamicComposer` (UI).

## Stato del progetto e prossimi passi

La 3.1 è il punto di partenza del repository privato. YapOn è in evoluzione:
le feature sopra sono presenti nel codice, ma vanno consolidate con test
reali. Priorità proposte:

- [ ] Stabilità dopo riavvio e sui diversi sistemi Android.
- [ ] Affidabilità, velocità ed efficienza energetica dei trasferimenti Tor.
- [ ] Recupero delle trasmissioni interrotte: attualmente possono
      ripartire dall'inizio.
- [ ] Collaudo dei gruppi con più telefoni e misure dei limiti pratici.
- [ ] Revisione indipendente del protocollo, delle dipendenze e della protezione.
- [ ] Rifinitura interfaccia, accessibilità e documentazione per la release.

La beta impone quote di risorse: quattro sessioni simultanee, 2.000 messaggi
per chat, allegati fino a 64 MiB (foto 24 MiB, audio 32 MiB), quota media
locale 300 MiB. I gruppi hanno limiti tecnici di memoria e dimensione del
roster, non una capacità illimitata; modificare la lista richiede un nuovo
gruppo. Non sono previste qui chiamate VoIP o videoconferenze.

## Documentazione e componenti

- [Storico completo delle versioni](docs/STORICO_VERSIONI.md)
- [Design YapOn](DESIGN_YAPON.md)
- [Audit e verifiche di sicurezza](AUDIT_SICUREZZA.md)
- [Atlante offline e attribuzioni](MAPPE_OFFLINE.md)
- [Procedura di collaudo](docs/collaudi/COLLAUDO.txt)

Dipendenze principali:
[Guardian Project · Tor Android](https://github.com/guardianproject/tor-android),
[ACINQ · secp256k1-kmp](https://github.com/ACINQ/secp256k1-kmp),
[ZXing](https://github.com/zxing/zxing).
Riferimenti tecnici: [specifiche Tor](https://spec.torproject.org/) e
[OWASP MASVS](https://mas.owasp.org/MASVS/).

Il repository è privato. Non è stata applicata una licenza open source al
codice YapOn. I componenti e i dati di terze parti mantengono le rispettive
licenze; verificare i relativi obblighi prima di distribuire una release.

---

<div align="center">
  <b>YapOn</b><br/>
  Talk freely. Stay private.
</div>
