# YapOn 3.2 — Onion beta / DroidForge

**Talk freely. Stay private**

## Novità 3.2 — Liste, calendario, condivisione e backup

- Liste più compatte con avatar, nome, anteprima, orario, stato e badge
  non letti su due righe, nella palette originale YapOn.
- Separatore giornaliero Oggi / Ieri / data completa, con timezone locale
  e gestione del cambio di anno.
- Condivisione Android da altre app: elenco ricercabile di destinatari,
  avatar, tocco singolo per accodare e aprire la chat.
- Backup e ripristino nelle impostazioni: archivio locale compresso e
  cifrato con chiave dedicata del Keystore, associato all'identità.
  Include gruppi, chat, contatti, foto, media, quarantena e coda.
- Ripristino con verifica integrale prima del cambio di archivio,
  mantenendo chiavi e impostazioni di privacy correnti. Richiede
  riapertura dell'app; non trasferibile a un'altra installazione.
- Protocollo Onion invariato. VersionCode 32, versionName 3.2.

## Novità 3.1 — Chat più semplice e profili dei contatti

- Per un destinatario non raggiungibile: «Box non è disponibile» e
  «Invio in coda · riprovo automaticamente». Se è in corso il backoff
  viene mostrato il conto alla rovescia reale, non una stima di consegna.
  Distinti i casi di connessione locale sospesa, assenza di Internet,
  avvio di Tor, invio effettivo e attesa di conferma. Sia testi sia
  allegati, incluse posizioni e messaggi dei gruppi.
- La diagnostica tecnica resta in Dettagli connessione. Nessuna modifica
  al protocollo, agli ACK, alla coda persistente o ai tempi di retry.
- Rimosse le voci Aggiungi alla chat, Modifica nome locale, Foto locale
  del contatto e Importa invito aggiornato dal menu conversazione.
  La graffetta resta nel composer; toccare avatar/nome mostra le
  informazioni del contatto in sola lettura.
- Rimossi gli override locali da tutti i percorsi, incluso il callback
  media. Un vecchio nome personalizzato può diventare «Contatto XXXX»
  fino alla prima riconnessione autenticata; l'avatar ricevuto prevale.
  Conservati identità, chiavi, chat, gruppi e allegati. I vecchi blob
  degli avatar locali non referenziati vengono rimossi dal normale
  controllo dell'archivio. I profili personali restano modificabili.
- Nuovi inviti QR/link funzionano come prima, compreso il percorso
  protetto di recupero se un indirizzo Onion cambia.

## Novità 3.0 — Ricezione automatica all'avvio

- Receiver Android non esportato per BOOT_COMPLETED e MY_PACKAGE_REPLACED;
  non richiede apertura dell'interfaccia. Dopo il primo sblocco, il servizio
  ripristina l'identità Onion e le code cifrate esistenti, pubblica il servizio
  Onion e riprende la normale ricerca/consegna via Tor.
- Impostazioni → Rete Tor e background → Avvio automatico; stessa voce
  nella configurazione guidata. Abilitato di default per i profili già
  configurati con Tor attivo. La sospensione di Tor prevale sempre; nessuna
  connessione se l'utente disattiva l'avvio automatico. Il servizio continua
  a funzionare quando aperto manualmente anche con autostart disabilitato.
- Nessun accesso in Direct Boot, nessun trasferimento delle chiavi nella
  memoria disponibile prima del PIN, nessun allarme, push, nuovo server,
  apertura forzata della UI o aggiramento dello stato force-stop.
- Android può ritardare o bloccare il boot broadcast con batteria
  in modalità Limitata; occorre autorizzare il background. Dopo
  l'accensione e lo sblocco Tor deve completare bootstrap e pubblicazione.
  I dispositivi spenti/non connessi non possono ricevere.
- Non è ancora verificato un riavvio reale su Android; verificare seguendo
  collaudi/COLLAUDO.txt. Il protocollo e Application ID non cambiano.

## Novità 2.9 — Composer dinamico YapOn

- Nuova barra originale con pulsanti a icone arrotondati, feedback alla
  pressione, transizioni di scala/rotazione/dissolvenza e graffetta che si
  ritrae mentre si digita. Un solo EditText stabile: inviare non chiude
  la tastiera. La graffetta si ripristina quando il testo è vuoto; gli
  allegati sono accessibili con una bozza anche dal menu della chat.
- Con campo vuoto, toccare il pulsante principale alterna audio e video;
  tenerlo premuto in modalità audio avvia una registrazione con timer,
  annullamento e conferma invio integrati. Non si invia al rilascio del dito.
  Il microfono viene fermato se si esce dalla chat o l'app perde il primo piano.
  Il raggiungimento del limite richiede una conferma prima di inviare.
- Tenerlo premuto in modalità video apre la videocamera Android per
  registrare un video (limite richiesto 60 s / 64 MiB, dimensione effettiva
  ricontrollata). Viene inviato come allegato video, non come videomessaggio
  circolare. Il destinatario può aprirlo con un'app compatibile.
- Emoji locale con categorie, recenti in memoria, selezione al cursore e
  cancellazione dei grafemi. Alterna tastiera/pannello senza servizi esterni,
  senza GIF o sticker online. Tema chiaro/scuro con palette YapOn.
- Il protocollo Tor, i dati chat, la coda e gli indicatori 2.8 restano invariati.
- Animazioni rispettano le impostazioni del sistema. Il collaudo visivo,
  tastiera, fotocamera e microfono richiede un telefono reale.

## Novità 2.8 — Indicatori di attività e notifiche

- Impostazioni → Privacy → Indicatori di attività: attivabile anche dal wizard.
  Disattivato per impostazione iniziale e dopo l'aggiornamento. Per vedere e
  condividere gli indicatori, entrambi i dispositivi devono avere YapOn 2.8 e
  abilitare la preferenza.
- Sotto il nome del contatto: «Sta scrivendo…», «Sta registrando un audio…»,
  «Sta inviando un allegato…». Nei gruppi viene mostrato il membro attivo o
  il numero di membri attivi tra quelli collegati. Gli allegati in attesa di
  connessione, gli avatar e la semplice apertura della tastiera non attivano
  l’indicatore. La trasmissione di un allegato può proseguire in background.
- Stati temporanei sulla sessione Tor autenticata esistente, senza testo
  digitato, nome file, nuove notifiche, database o server. La scrittura scade
  dopo 6 secondi di inattività; la visualizzazione remota dopo al massimo
  circa 10 secondi dall'ultimo stato ricevuto in assenza di aggiornamenti.
  Nessun tentativo differito per uno stato scaduto. Il controllo di versione
  preserva chat e trasferimenti con le versioni precedenti.
- Impostazioni → Notifiche: gestione separata dei canali Android per stato
  Tor e messaggi (privati/completi); interruttore avvisi trasferimenti.
  Il canale Tor può essere nascosto nelle impostazioni di Android senza
  cambiare la configurazione di Tor. Il servizio continua a richiedere
  una notifica al sistema; verificare ricezione e comportamento sul telefono.
- Nessun nuovo servizio, permesso, server, directory o push esterno.

## Novità 2.7 — Coda di invio e cancellazioni
- Schermata In coda dalla notifica di servizio, dal menu Home e dalle
  impostazioni rete. Mostra separatamente invii e richieste di cancellazione
  remota (anche quelle senza più avviso nella chat). Annulla singolarmente
  o tutte le operazioni di una sezione, senza attendere il destinatario.
- Il contatore della notifica si aggiorna subito dopo il commit locale.
- Selezionando messaggi in attesa: Annulla invio. Se una trasmissione è
  già iniziata o non è possibile stabilirlo, la rimozione locale non può
  ritirare eventuali copie ricevute; Elimina anche per tutti resta distinta.
- Un invio certamente mai tentato viene eliminato senza generare una
  richiesta di cancellazione remota. Il primo tentativo viene registrato
  in modo durevole prima di accodare il frame. I vecchi messaggi non
  confermati sono trattati prudentemente come potenzialmente trasmessi.
- Annullare la cancellazione remota interrompe i tentativi e rimuove
  l'avviso locale, ma non ripristina dati già cancellati sul destinatario.
  Le richieste annullate non vengono accodate nuovamente.
- Cancella chat annulla anche le richieste remote ancora in attesa, con
  conferma esplicita. Le cancellazioni in coda non bloccano gli altri invii.
- Conserva account, dati, protocollo e chiavi. Nessuna nuova infrastruttura.

## Novità 2.6 — Ricezione diretta in background
- Servizio foreground sticky già presente, mantenuto anche quando si chiude
  la schermata. Nessun server, relay di archiviazione o servizio push.
- Collegamenti periodici bidirezionali a contatti approvati / rotte di gruppo
  autorizzate: intervallo minimo 2 minuti per singolo contatto, 25 secondi
  tra sonde, una sola sonda alla volta, priorità agli invii in coda.
  Con molti contatti o errori l'intervallo effettivo è maggiore.
  Il peer autenticato invia le sue code sulla stessa sessione cifrata.
- Nuova impostazione per disattivare la ricerca attiva; rimangono ascolto,
  invio e riconnessioni delle code. Un contatto connesso può dedurre la
  raggiungibilità anche con stato online nascosto.
- Rilevamento di perdita/ritorno della rete e cambio Wi-Fi/mobile.
  Riconnessione con la stessa identità Onion, senza perdere la coda.
  Watchdog locale con backoff per bootstrap bloccato o pubblicazione
  non confermata; non interrompe un trasferimento attivo.
- Accesso guidato alle impostazioni Android per escludere l'ottimizzazione
  batteria solo con conferma esplicita. Possibile maggiore consumo.
- Nessuna modifica al protocollo, chiavi o archivio. Mittente e destinatario
  devono essere connessi insieme, anche in background: spegnimento, arresto
  forzato e restrizioni di sistema non sono aggirabili.
 
## Novità 2.5 — Allegati e selezione multipla
- Tocco su un file: selettore Android "Apri con", MIME dedicato per APK,
  PDF e altri formati; APK richiede una conferma esplicita e rimane soggetto
  ai permessi/controlli dell'installer Android. Nessuna installazione automatica.
- Il provider privato concede all'app scelta accesso di sola lettura
  temporaneo (15 minuti) con lettura casuale dei blocchi cifrati; nessuna
  copia in chiaro nella cache di YapOn. L'app esterna può creare sue copie.
- Pressione prolungata: selezione multipla; tocco su altre righe per
  selezionare/deselezionare, contatore e azioni coerenti in alto.
- Elimina per me in una sola conferma; Elimina per tutti solo per una
  selezione di messaggi propri non revocati. Commit locale unico con
  ripristino in caso di errore; restano le conferme remote per messaggio.
- Salva allegati dal menu, copia o inoltra più messaggi compatibili.
  Per più file, scegli una cartella tramite il selettore Android.
  Il salvataggio esplicito produce copie in chiaro fuori dalla chat.
- Foto, audio e posizione conservano le anteprime/lettori interni.
  Lo scorrimento automatico si sospende soltanto durante la selezione.
- Stesse chiavi, archivio, applicationId e protocollo Tor.

## Novità 2.4 — Presentazioni e condivisione contatti
- Schermata intera Presentazioni private, con tre sezioni (Da rispondere,
  In attesa, Cronologia), nomi, date, stati, azioni dirette e notifica
  che apre la pagina. Le richieste si aggiornano in tempo reale.
- Presenta un contatto: scegli la persona, scegli il destinatario,
  conferma con entrambi gli avatar. Chiedi un contatto: scegli l'amico
  e conferma. Disponibili anche nel menu chat e nelle info contatto.
- Graffetta > Contatto in chat singola approvata: si apre la lista dei
  contatti YapOn, con un accesso separato alla rubrica del telefono
  (nome e numero). I gruppi continuano a usare la rubrica del telefono.
- La proposta è accodata anche mentre Tor si sta connettendo; il consenso
  per generare una richiesta o un invito firmato richiede Tor pronto.
  Richieste duplicate in corso con lo stesso amico o coppia sono evitate.
- Cronologia: elimina una voce o svuota tutte le concluse. Le richieste
  attive restano separate e si possono annullare; un invito locale non
  ancora utilizzato viene revocato. Cancellazione locale, non delle
  copie degli altri. Le chat e i contatti già aggiunti non cambiano.
- La cancellazione rimuove i token e i contenuti dell'invito; conserva
  un riferimento tecnico cifrato per impedire il ripristino da ritrasmissioni
  e consentire la consegna di eventuali annullamenti. Il mediatore di
  un invito già inoltrato conserva la sola rotta necessaria per inoltrare
  un'eventuale revoca. Questi riferimenti scadono automaticamente dopo
  48 ore dalla cancellazione (più tolleranza 5 minuti).
- Usa gli stessi frame firmati/privati di prima, ampliando la gestione
  del preesistente segnale N di annullamento tra peer 2.4; i client
  precedenti potrebbero non riconoscere tutte le nuove direzioni di
  annullamento. Non garantisce l'eliminazione remota né il ritiro di un
  contatto già aggiunto. Si raccomanda di aggiornare entrambi i telefoni.
- Vecchia cronologia importata automaticamente. Non effettuare downgrade
  dopo l'aggiornamento: lo stato delle voci cancellate è nuovo.

## Novità 2.3 — Menu YapOn
- Componente unico per menu Home, chat singola, gruppi, selezione
  messaggi/allegati e pressione prolungata nella rubrica/lista chat.
- Superficie arrotondata, ombra leggera, icone di linea su riquadri menta,
  separatori discreti, azioni distruttive in rosso, feedback al tocco.
- Tema chiaro/scuro, testo scalabile, navigazione accessibile; ancoraggio
  con margini, apertura sopra/sotto e scorrimento se lo spazio è ridotto.
- Chiusura toccando fuori, con Indietro, al cambio schermata o se la vista
  di origine viene rimossa. Il menu rispetta la protezione screenshot.
- Tutte le azioni preesistenti restano disponibili; conferme di cancellazione
  invariate. Nessuna modifica a rete, cifratura, ID o dati.

## Novità 2.2 — YapOn, nuova identità
- Nuovo nome, logo originale a fumetto con Y in negativo, palette petrolio e menta.
- Icona launcher adattiva e monocromatica per le icone a tema Android 13+;
  icona delle notifiche coordinata; nome aggiornato anche nel menu Condividi,
  nella configurazione guidata, nelle impostazioni e nelle schermate informative.
- La nuova versione mantiene applicationId, chiavi, archivio, preferenze, canali
  di notifica, formato degli allegati e protocollo Tor. Installare in aggiornamento
  con la stessa firma Android: non disinstallare la versione precedente.
- Gli inviti già emessi e i nuovi inviti conservano lo schema tecnico
  veylo:// per interoperare anche con le versioni precedenti.
- Nessuna modifica funzionale alla rete Tor o ai trasferimenti rispetto alla 2.1.

## Novità 2.1 — Collegamento Onion e diagnostica
- La schermata del file distingue ricerca percorso Onion, verifica identità
  e motivo dell'ultimo fallimento; mostra secondi trascorsi o il countdown
  del prossimo tentativo. Non indica falsamente un invio se manca il canale.
- Tor dispone del proprio timeout SOCKS di 120 secondi (client 125 s);
  timeout autenticazione 60 s e limite assoluto tentativo 190 s. Due
  collegamenti in corso al massimo, indipendenti e cancellabili. Retry
  automatico con backoff limitato; la chat visibile con coda ha priorità.
- Tutti i dial sono tracciati fin dall'apertura del socket: riprova, sospendi
  Tor e riavvio chiudono anche le connessioni non ancora negoziate.
- Errori SOCKS Onion estesi: descrittore non trovato/non valido, introduzione,
  rendezvous, autorizzazione, indirizzo, timeout. La causa è mostrata in
  locale, senza salvare log o dati del traffico.
- Menu chat > Dettagli connessione: diagnostica live, attivazione servizio
  locale, pubblicazione Onion confermata in questa sessione (evento
  HS_DESC UPLOADED), motivo del collegamento non riuscito, accesso alle
  impostazioni batteria e riprova. La pubblicazione non prova che l'altro
  telefono sia raggiungibile. Tor può già operare mentre si attende la
  pubblicazione del proprio servizio.
- Nessun cambiamento ai formati degli allegati, alle identità, al protocollo
  di autenticazione o ai percorsi di rete privati. Il destinatario deve
  avere Veylo raggiungibile via Tor; non c'è una consegna asincrona via
  server se il telefono è spento, arrestato o non raggiungibile.
- Collaudo host con proxy simulato, cancellazione socket, eventi di
  pubblicazione e daemon Tor reale locale a rete bloccata. Non verificata
  una connessione Tor pubblica tra due telefoni Android.


## Novità 2.0 — Invio allegati e coda Tor
- La preparazione dei file mostra i byte elaborati. Gli allegati nuovi sono
  cifrati con AES-256-GCM per blocco, chiave derivata per singolo archivio da
  una chiave media casuale protetta dal Vault Android Keystore. Il nuovo
  formato locale è .blob2, il vecchio .blob resta leggibile.
- I vecchi allegati ancora in coda sono ricifrati automaticamente in
  background, sotto un nuovo UUID; l'originale resta integro finché il
  salvataggio dei metadati non è confermato. Se la conversione fallisce,
  l'app conserva l'originale e tenta l'invio con il formato precedente.
  Non effettuare downgrade: le versioni precedenti non leggono .blob2.
- Trasferimenti: finestra di 24 blocchi da 8 KiB, controllo di flusso sulla
  coda di ricezione, retry più rapidi per messaggi pendenti, mantenimento
  della connessione autenticata anche in caso di connessioni duplicate.
  Il protocollo di rete e i limiti dei file restano compatibili con 1.9.
- Indicazioni nella chat: Tor sospeso, connessione Tor, connessione
  al destinatario, destinatario non raggiungibile, coda, trasferimento
  effettivo con byte e percentuale, verifica del destinatario. Riprova invio
  nel menu di un allegato non consegnato. Se il contatto è offline, il file
  resta in coda; una disconnessione può richiedere la ritrasmissione da zero.
- Antivirus: supporto dei GZIP annidati fino a 24 MiB compressi (necessario
  per la cartografia in APK), memoria segmentata e azzerata a fine scansione;
  invariati i limiti complessivi di espansione, profondità e firme. Le
  firme letterali sono registrate in esadecimale per non inserire il
  campione EICAR in chiaro nella DEX dello scanner. La modalità rigorosa
  continua a isolare gli APK. Non è stato aggiunto alcun bypass antivirus.
- Test di trasferimento 33,1 MB con disconnessione e nuovo tentativo,
  verifica integrità, compatibilità del vecchio archivio, scansione di un
  APK di validazione con cartografia e librerie native. La velocità su Tor
  dipende dalla rete e da entrambi i dispositivi; test fisico da effettuare.


## Novità 1.9 — Impostazioni e cartografia integrata
- Impostazioni organizzate per Privacy, Antivirus, Notifiche, Rete Tor e
  background, Mappe offline, Permessi Android, Configurazione guidata,
  Informazioni e diagnostica; accesso rapido dal profilo.
- Mappe vettoriali mondiali già incluse nel pacchetto, senza download, account
  o importazioni manuali. Natural Earth + GeoNames, 172.438 località e 56.329
  elementi stradali principali; circa 18 MB nel pacchetto e 31 MB di database
  locale espanso automaticamente. Copertura regionale, non stradario completo;
  la località vicina è suggerita offline, la via esatta si può inserire a mano.
- Toccare una scheda posizione apre la mappa interna con zoom; la scelta di
  un'app esterna resta volontaria e avverte che essa potrebbe usare Internet.
- Le mappe locali già importate nelle release precedenti restano utilizzabili.
  Le funzioni di importazione manuale sono rimosse dalla nuova interfaccia.
- Vedi MAPPE_OFFLINE.md per fonte, attribuzioni, limiti e procedura di verifica.

## Novità 1.8 — Configurazione guidata
- Cinque pagine native in tema Veylo chiaro/scuro, con indicatore di avanzamento,
  navigazione avanti/indietro e riepilogo finale.
- Profilo: pseudonimo richiesto, nessun numero telefonico, identità esistente
  preservata. La foto profilo si può impostare successivamente.
- Protezione: scelta antivirus (proposto attivo) e modalità rigorosa (proposta
  disattivata). Il motore 1.7 e i suoi limiti sono invariati.
- Privacy: notifiche private, conferme di lettura, stato online, protezione
  screenshot e condivisione avatar. Default nuovi utenti: notifiche private,
  conferme e stato online disattivati, screenshot bloccati, avatar non condiviso.
- Permessi Android su richiesta esplicita per notifiche, microfono, foto e GPS;
  nessuno è obbligatorio per completare il wizard. Android 14+ supporta foto
  selezionate. Fotocamera, contatti e file continuano a usare picker di sistema
  senza nuovi permessi di accesso generico. Le autorizzazioni OS si applicano subito.
  Se saltate, non appare un popup automatico alla conclusione; sono modificabili
  nelle impostazioni Android e su uso della funzione (dove previsto).
- Rete Tor attiva per default proposto; avvio solo dopo la conferma finale su
  nuova installazione. Si può scegliere Tor sospeso. Accesso alle impostazioni
  batteria per la ricezione in background e alla gestione mappe offline.
  Android può comunque sospendere/terminare il servizio.
- Il draft del primo wizard è salvato cifrato nel Vault al cambio passo,
  modifica scelta e pausa dell’Activity; un nuovo avvio può riprenderlo.
  Il profilo viene confermato solo dopo il salvataggio delle preferenze.
  Le preferenze Vault sono salvate in un unico commit; l'antivirus ha un
  archivio locale distinto e viene confermato prima del commit Vault.
- Aggiornamenti da 1.7 e precedenti: profili già confermati saltano il wizard.
  Profilo > Privacy e sicurezza > Configurazione guidata permette di
  rivedere le scelte correnti senza cancellare i dati. Le modifiche applicative
  del riesame sono salvate alla fine; permessi OS sono
  immediati. Se un salvataggio durante il riesame fallisce, ripetere la
  conferma: alcune preferenze potrebbero essere già state applicate.
  Le modifiche non salvate del riesame non vengono ripristinate dopo process death.
- Nessun nuovo permesso nel manifest, nessun cambio di protocollo o applicationId.

## Novità 1.7 — Antivirus locale
- Impostazioni > Privacy e sicurezza > Antivirus locale. Opt-in come nella
  1.6; il motore non richiede nuovi permessi. Funziona nel servizio esistente.
- Ricezione automatica: prima dell'ACK finale e della pubblicazione in chat,
  il file cifrato viene scandito in background (due worker, coda limitata).
  Solo risultati puliti vengono consegnati. Il mittente riceve un rifiuto
  generico per gli altri esiti; non vengono condivisi i dettagli della scansione.
- Hash SHA-256, firme letterali di contenuto (anche tra blocchi), indicatori
  euristici limitati, controllo link e testo. ZIP/GZIP, anche annidati; controllo
  coerenza indice ZIP, nomi, CRC e dimensioni. RAR, 7z, TAR, altri formati
  riconosciuti non ispezionabili, archivi cifrati/danneggiati e limiti superati
  vanno in quarantena. Massimo 3 livelli di archivi, 512 voci, 128 MiB
  complessivi decompressi, 8 MiB per contenitore annidato, 35 s per scansione.
- Quarantena locale cifrata: 64 elementi / 100 MiB, eliminazione singola o
  totale, nessuna apertura, condivisione o ripristino. Se piena/non salvabile,
  il file rifiutato viene eliminato. Nessun contenuto in chiaro su disco.
- Firme pubbliche SI-CERT SHA-256 e domini: tentativo di aggiornamento giornaliero
  via HTTPS su SOCKS Tor isolato, nessun invio di file/hash/link di conversazione.
  In assenza di rete restano le ultime liste valide. Il feed non è un CVD
  ClamAV e non è una lista esaustiva delle minacce.
- Importazione facoltativa e locale di firme .hsb SHA-256 e sottoinsieme .ndb
  (tipo 0, offset *, sequenze esadecimali letterali 12–512 byte). I campi
  dimensione HSB non restringono il blocco per hash esatto. Righe incompatibili
  ignorate e conteggiate; pacchetto massimo 1 MiB, 12000 hash, 256 firme e
  32 KiB di sequenze. Importare esclusivamente firme di una fonte fidata.
- Modalità rigorosa opzionale: blocca estensioni eseguibili/attive e alcuni
  indicatori, anche per software legittimo. Senza modalità rigorosa, un APK
  normale può essere inviato se supera i controlli.
- Motore leggero in Java, non ClamAV/YARA completi e non antivirus dell'intero
  dispositivo. Non analizza semanticamente tutti i formati, non esegue file,
  non rileva tutti gli exploit o malware nuovi/obfuscati, non garantisce
  che un file dichiarato pulito sia sicuro. La scansione di PDF, immagini,
  audio e altri media è statica; non analizza tutti gli stream compressi
  proprietari. Un APK non viene installato né eseguito dalla scansione.
- Le firme e il motore sono locali. Le liste pubbliche transitano su Tor
  (anche attraverso nodi di uscita HTTPS separati dalle chat Onion). Non
  c'è un server di scansione. Tor e la cifratura non eliminano ogni rischio.
- Compatibile con gli stessi frame trasferimento 1.6; nessuna modifica
  dell'ID app, dell'identità o delle chiavi. Verificare su Android il servizio,
  la quarantena dopo riavvio e l'aggiornamento delle liste.

## Novità 1.6 — condivisione Android e interfaccia
- Veylo appare nel menu Condividi di Android (ACTION_SEND / ACTION_SEND_MULTIPLE).
  Testo, link, foto, file, audio e video: scegli un contatto o gruppo, poi conferma.
  I video e le immagini non ricodificabili sono documenti; le foto compatibili
  sono ricodificate JPEG con correzione orientamento e rimozione metadati.
  I documenti originali possono contenere metadati.
- Massimo 20 allegati per singola condivisione, 32 KiB di testo suddiviso
  in messaggi da massimo 4096 byte UTF-8. Restano i limiti esistenti dei file
  e la quota locale. Nessun caricamento prima di una conferma.
- Solo URI content con grant di lettura; i file vengono importati nel vault
  cifrato senza permessi aggiuntivi, poi messi in coda con un salvataggio unico.
  Se l'importazione fallisce nessun nuovo messaggio della condivisione parte.
  Una volta in coda il servizio di background esistente gestisce la consegna.
- La tastiera rimane aperta dopo un invio di testo accodato correttamente. La chat
  scorre all’ultimo messaggio dopo ogni nuovo invio/ricezione, a layout misurato;
  la cronologia resta ferma durante aggiornamenti delle sole spunte.
- Selettore Contatti a pagina intera con ricerca, avatar, selezione multipla
  dei membri senza limite numerico prestabilito. Riutilizzato per inoltro,
  verifica identità e presentazioni; i gruppi sono inclusi quando pertinenti.
- Dialog interni con superfici arrotondate, palette Veylo, tema notte e
  pulsanti leggibili. I selettori e gli avvisi del sistema Android non sono
  modificabili. Verifiche visive, lifecycle Android e Sharesheet da collaudare.

### Prestazioni di invio e conversazione
- Finestra di 8 blocchi da 8192 byte senza attendere la conferma di ciascuno
  prima di inviare il successivo. ACK cumulativi, finestra limitata, retry e
  verifica integrale della dimensione e SHA-256 prima della consegna. Il
  formato dei frame rimane compatibile con 1.5.
- Applica la quota dell'archivio cifrato senza riscannerizzare la directory
  su ogni blocco. Aggiornamenti della progress bar al massimo 8 al secondo
  salvo completamento. Evitata la scansione integrale delle chat su ogni
  blocco. Aggiornamenti UI coalescenti; prestazioni reali da misurare su Tor.

### Reazioni e selezione messaggi
- Pressione prolungata: selezione evidenziata, barra contestuale con copia,
  inoltro, elimina, reazioni e menu altro. Foto/audio/file mantengono tap
  per apertura/riproduzione. Scelta rapida emoji più ulteriori emoji.
- Reazioni aggiornabili o rimovibili, con revisione monotona per mittente,
  ACK, stato persistente e sincronizzazione individuale ai membri dei gruppi.
  Funziona tra versioni 1.6; i peer precedenti non ricevono frame nuovi.
  Nessuna reazione espone un contatto estraneo al gruppo.

### Protezione contenuti opzionale (prima versione)
- Privacy e sicurezza > Protezione contenuti, disattivata finché l'utente
  non la abilita. Controllo degli hash SHA-256 di tutti gli allegati/avatar
  ricevuti e dei domini nei link HTTP(S) dei messaggi. Se identificato,
  il file cifrato viene scartato prima di pubblicarlo in chat; il link
  viene sostituito da un avviso locale. Il test EICAR è già riconoscibile.
- Firme gratuite pubblicate da SI-CERT: https://www.cert.si/informacije-za-zascito-sistemov/
  Scaricate in HTTPS attraverso un SOCKS Tor temporaneo separato, chiuso
  dopo l'aggiornamento. Il SOCKS chat resta OnionTrafficOnly. Non invia
  file, hash di file ricevuti, link ricevuti, identità o rubrica.
- Aggiornamento automatico ogni 24 ore quando Tor e servizio sono attivi,
  retry non aggressivo in caso di errore, mantiene ultimo dataset valido.
  Nessun accesso diretto. Il download ha limiti e verifica TLS; i dataset
  pubblici non sono firmati separatamente. La connessione pubblica a SI-CERT
  deve essere collaudata su Android.
- Non è un antivirus completo: non analizza il comportamento, non estrae
  tutti gli archivi e non può garantire il rilevamento di varianti nuove,
  exploit, malware sconosciuti o phishing non presente nelle liste.

## Novità 1.5 — gruppi scalabili e presentazioni private

### Gruppi
- La selezione non impone più 7 contatti/8 partecipanti. Minimo 3 persone
  totali; i gruppi esistenti VG14 rimangono compatibili, mentre i nuovi
  gruppi con oltre 8 partecipanti usano VG15 (conteggio a 32 bit).
- Roster firmato e aggiornamenti delle decisioni suddivisi in pagine da
  7.000 caratteri; la ricostruzione verifica hash e firma prima di
  accettare il roster. Quote anti-abuso: 2 MiB per roster codificato,
  4 MiB per sync codificata, 32 gruppi salvati come in 1.4. Non esiste un
  nuovo limite numerico prestabilito ai partecipanti, ma la quota in byte
  e la memoria disponibile impongono limiti tecnici. I 300 partecipanti
  verificati nel test host sono identità simulate, non 300 telefoni.
- Per i gruppi estesi si inviano la propria decisione firmata e le
  uscite/rifiuti conosciuti, senza ripetere tutte le adesioni a ogni
  connessione. Conferme e revoche sono salvate come bitmap del roster
  immutabile. Quattro connessioni simultanee come prima, rotazione delle
  sessioni di controllo per evitare che i primi membri monopolizzino
  gli slot; un file in trasferimento mantiene la propria connessione.
- Il creatore non diventa un nodo centrale. I messaggi sono ancora
  replicati dal mittente a ciascun partecipante via Tor, con code locali:
  in gruppi molto grandi il costo aumenta in banda, batteria e ritardi.
  Non è un sistema ad alta scalabilità già collaudato su centinaia di
  dispositivi. Nessun server di memorizzazione o inoltro.
- La lista del gruppo resta fissa, come nella 1.4. Per cambiare la lista
  dei membri occorre creare un nuovo gruppo. I gruppi estesi richiedono
  1.5 su tutti i dispositivi. Non effettuare downgrade a 1.4 dopo aver
  creato un VG15: il formato persistito non è leggibile da 1.4.

### Presentazioni private (menu principale, Nuovo contatto, Info contatto)
1. A chiede una presentazione a B, oppure B seleziona dalla propria
   rubrica due contatti A e C.
2. B propone a A una presentazione: trasmette solo un impegno
   crittografico casualizzato relativo a C, non nome/chiave/Onion di C.
3. A decide se autorizzare. Firma la propria identità, il broker,
   l'identificativo, l'impegno relativo a C e la scadenza.
4. B inoltra la richiesta e il segreto dell'impegno a C. Soltanto C può
   utilizzare questa richiesta per emettere un invito valido. C decide
   se concederlo oppure rifiutarlo.
5. C firma un invito mirato con capability casuale, chiave e Onion di C,
   riferito alla richiesta firmata di A. B inoltra a A l'invito; non può
   utilizzarlo per sé o per una terza identità.
6. A vede il nome e l'impronta di C e sceglie se aggiungerlo. Il contatto
   di A compare sul dispositivo C solo dopo l'handshake autentico di A.
   C può revocare l'invito prima che venga utilizzato.
- Info gruppo: toccare un membro non in rubrica e scegliere **Richiedi
  contatto**. La richiesta usa il collegamento Onion del gruppo, ma
  l'approvazione per la chat privata è separata e volontaria.
- Controlli V15 trasportati soltanto su sessioni autenticate compatibili.
  Richieste, code in uscita, ACK e deduplicazione sono salvati in un
  archivio locale cifrato dal Keystore. Scadenza circa 48h, limite tecnico
  di 128 presentazioni archiviate nel periodo. La richiesta non pubblica
  la rubrica. Il broker conosce i partecipanti autorizzati, ma non può
  contraffare la firma o riscattare il grant indirizzato ad A.
- L'intermediario inoltra solo la presentazione autorizzata; non inoltra
  i messaggi delle nuove chat. Dopo l'aggiunta, A e C comunicano direttamente
  via Tor anche se B non è online. La presentazione richiede incontri
  online successivi fra i dispositivi interessati; non esiste posta server.
- Le presentazioni richiedono la versione 1.5. Riavvio e app in background
  sono gestiti dalla coda/servizio esistente; test Android reali necessari.

## Novità 1.4 — gruppi distribuiti

- **Nuova chat → Chat singola / Nuovo gruppo**. Seleziona 2–7 contatti con
  invito Onion, scegli il nome; ciascun destinatario deve accettare l'invito.
- Una lista membri immutabile è firmata dal creatore. Ogni partecipante firma
  la propria adesione o uscita; gli altri scambiano queste prove via Tor.
  Dopo la ricezione degli inviti e l'adesione, il creatore non è necessario:
  ogni membro comunica con gli altri direttamente attraverso i loro servizi
  Onion. Non esiste un telefono hub né un archivio server dei messaggi.
- Le identità tecniche dei membri non in rubrica sono memorizzate cifrate
  come rotte interne, escluse da contatti, ricerca codice, avatar e inoltro
  privato. Il gruppo mostra i nomi dei membri; non concede implicitamente
  autorizzazione a una chat privata. Un invito personale firmato e
  l'approvazione esplicita sono comunque necessari.
- Testo, foto, vocali, file, posizione offline e schede contatto sono inviati
  a ogni destinatario accettato. Coda locale per ciascuna consegna; conteggio
  consegnati/letti, rispetto delle preferenze di lettura, autore del messaggio,
  notifiche con apertura gruppo, inoltro e revoca per tutti.
- Limiti iniziali: 3–8 partecipanti totali e massimo 32 gruppi inclusi quelli
  archiviati dopo l'uscita. Lista membri fissa: non si possono aggiungere
  membri a un gruppo esistente; creare un nuovo gruppo per una nuova lista.
  Un membro può abbandonare il gruppo; la decisione si propaga alla
  riconnessione. Tutti i dispositivi del gruppo devono usare 1.4 o superiore.
- Se il mittente e il destinatario non sono contemporaneamente raggiungibili
  su Tor, l'invio a quel destinatario resta sul dispositivo mittente. Non
  inoltriamo tramite altri membri: non esiste una coda server o dispositivo
  centrale. Android può sospendere il servizio.
- Gruppo non equivale ad anonimato verso gli altri partecipanti:
  per il mesh servono pseudonimi, chiavi pubbliche e indirizzi Onion.
  Nessuna rubrica globale. Non condividere identità personali indesiderate.
- Compatibilità chat singole con 1.3 verificata a livello handshake/protocollo.
  Prima versione gruppi: il collaudo Android con tre telefoni resta necessario.

## Novità 1.3 — menu messaggi e notifiche

Tieni premuto un fumetto di testo, foto, audio, contatto, posizione o file:
- **Copia**: testo negli appunti; contatto e posizione come testo leggibile.
  Foto, audio e file vengono copiati tramite URI Android temporaneo (5 minuti),
  solo dopo consenso. L'app di destinazione deve supportare l'incolla di
  quel tipo di allegato. Nessuna copia in chiaro nella cache di Veylo.
- **Inoltra**: scegli una delle altre chat/contatti Onion già memorizzati,
  conferma e invia una nuova copia. Ogni inoltro ha un nuovo UUID e usa
  il canale Tor e la cifratura preesistenti. Sul telefono, gli inoltri
  condividono il riferimento al blob cifrato senza duplicarne i byte.
- **Elimina per me**: rimuove il messaggio locale, senza chiedere al
  destinatario di cancellarlo. Se era in fase d'invio, ferma i frame che
  non sono ancora partiti; quelli già inviati possono essere ricevuti.
- **Elimina per tutti**: disponibile soltanto per messaggi propri.
  Il contenuto viene rimosso subito dal database locale e sostituito
  da un avviso. Il client destinatario compatibile riceve una richiesta
  cifrata e autenticata che riguarda esclusivamente i messaggi inviati
  da quel mittente nella stessa conversazione. Il contenuto ricevuto
  viene rimosso e sostituito da "Messaggio eliminato". Le richieste
  restano cifrate in coda, anche dopo riavvio, fino alla conferma.
  Se il destinatario usa una versione precedente, l'avviso richiede
  aggiornamento e permette un nuovo tentativo; una nuova sessione
  compatibile riprende la coda automaticamente.
- Quando un allegato è in corso di trasmissione o ricezione, viene
  annullato soltanto il relativo trasferimento. Le revoche ricevute
  prima del messaggio vengono registrate per impedirne il ritorno.
  Limiti: 2000 revoche pendenti e 4000 ID di revoca ricevuti per contatto;
  al limite massimo le nuove richieste non sono confermate, senza
  rimuovere silenziosamente gli ID precedenti. Rimuovere il contatto
  elimina anche la relativa coda; cancellare la sola chat la conserva.
- Un avviso "Cancellazione in attesa di conferma" non significa che
  l'altro dispositivo abbia ancora cancellato. La conferma attesta la
  risposta dell'app remota, non è una prova forense di cancellazione
  fisica. Copie esterne, appunti, screenshot, inoltri, backup e client
  modificati non sono controllabili. Gli allegati condivisi da più
  messaggi locali restano finché almeno un messaggio li riferisce.

### Notifiche

Profilo > Privacy e sicurezza > Contenuto notifiche:
- **Privata** (predefinita): Veylo / nuovo messaggio privato, senza
  mittente né testo. Il canale privato continua a usare la visibilità
  SECRET sulla schermata di blocco.
- **Completa** (attivazione facoltativa con avviso): nome del mittente e
  testo del messaggio, o tipo/nome dell'allegato. Android decide cosa
  mostrare sul blocco schermo; quando nasconde i dati sensibili
  la versione pubblica è generica, senza nome né corpo.
- Entrambe le modalità usano un PendingIntent immutabile autenticato
  con riferimento al contatto e all'UUID del messaggio. Il tap apre
  la conversazione e scorre fino al messaggio, anche se non è più
  negli ultimi 250. Se non esiste più, apre la chat normalmente.
- Il passaggio in modalità privata rimuove le notifiche dei messaggi
  attive e le ripubblica senza anteprime per le chat non in primo piano.
  Non cancella la cronologia notifiche già registrata da Android o da
  app autorizzate. Permessi, blocco schermo e notifiche restano soggetti
  alle impostazioni Android e al servizio Tor effettivamente attivo.

Aggiornare entrambi i dispositivi alla 1.3 per "Elimina per tutti".
Le chat, i codici utente, gli inviti e le mappe offline della 1.2
rimangono compatibili. Il nuovo protocollo usa lo stesso canale
Onion, senza server aggiuntivi.

## Novità 1.2: cartografia esclusivamente offline e inviti semplici

- Il profilo mostra il codice a 16 cifre con copia rapida. In Nuovo contatto
  il campo numerico inserisce automaticamente i trattini dopo 4, 8 e 12 cifre;
  ricerca nella rubrica privata del dispositivo. Incolla anche link firmati.
- Un codice breve è un'impronta di 53 bit circa della chiave pubblica, non
  un indirizzo Onion. Non è globalmente garantito univoco. Senza directory
  o servizio di rendezvous, **non può trovare uno sconosciuto**. Per aggiungere
  nuovi contatti si condivide il QR oppure il link veylo://invite/...:
  entrambi trasportano lo stesso invito DC6 firmato, con indirizzo Onion,
  chiave pubblica e capability. La firma viene verificata e l'utente
  conferma prima di aggiungere. Se l'app usata per condividere non rende
  cliccabili i link con schema personalizzato, incollare il link in Veylo.
- QR condivisibile come immagine PNG attraverso il pannello Android.
  Il provider non esportato consente solo URI casuali e concessioni
  temporanee di lettura. Il file è in cache privata, scade dopo un'ora
  ed è ripulito agli avvii/condivisioni; può rimanere sul dispositivo
  fino alla pulizia se il processo viene arrestato. Il canale esterno
  scelto dal mittente può conservare il QR/link: condividere in modo
  fidato. La rotazione invalida gli inviti non utilizzati.
- La cartografia non accede ad alcun server: nessun SDK mappe remoto,
  Geocoder Android, API tile, WebView o DNS per gli indirizzi. Il fix
  viene richiesto al provider GPS, solo in primo piano e con permesso
  preciso; il sistema Android può usare proprie funzionalità di assistenza GPS.
- Dalla 1.9: Impostazioni > Mappe offline mostra le informazioni sull'atlante
  incorporato. Non è necessario importare né scaricare alcun file. Gli archivi
  locali precedentemente installati restano compatibili. La cartografia
  integrata suggerisce una località vicina, non garantisce il nome della via.
- La posizione crea una scheda con marker, coordinate, località o via (se
  disponibile) e attribuzione. La cartografia locale viene renderizzata a
  480×288 px. L'istantanea e i dati sono inviati in un unico allegato cifrato di
  massimo circa 388 KiB, validato prima della ricezione. Il destinatario
  non necessita di un proprio archivio per vedere la mappa ricevuta.
- Toccare la scheda apre il visualizzatore interno offline; l'opzione
  volontaria di aprire un'altra app Android richiede conferma esplicita.
  Veylo non controlla il comportamento delle app esterne.
  I contenuti condivisi rivelano comunque il luogo al destinatario.
- Aggiornare entrambi i dispositivi alla 1.2: una versione precedente
  riceve la nuova posizione come allegato generico. Le vecchie posizioni
  testuali continuano ad aprire la scelta app.

## Veylo 1.1: lettura, online, foto e audio

- Testi e allegati validi da contatti già autorizzati vengono ricevuti
  automaticamente, anche quando il servizio Tor lavora in background.
  Nessuna conferma di download. Le nuove richieste di contatto restano
  manuali; limiti di formato, dimensione e quota restano attivi.
- Orologio = accodato; una spunta grigia = invio avviato (accettato
  nella coda della sessione Tor, non ancora confermato dal destinatario);
  due grigie = consegnato e archiviato sul dispositivo destinatario;
  due blu = ricevuta di lettura confermata dal client destinatario.
  Le spunte valgono anche per gli allegati. Non esiste un riscontro
  di lettura umana garantito: la conferma attesta la vista del client.
- I messaggi diventano letti quando la conversazione è in primo piano,
  ha il focus e il fumetto si trova per almeno il 60% della porzione
  visibile (350 ms dopo layout/scroll). Non basta aprire Veylo, la
  notifica o scaricare l'allegato. La lettura non equivale ad aver
  ascoltato l'intero audio o aperto l'intero documento.
- Privacy e sicurezza > Conferme di lettura (attiva inizialmente):
  entrambe le parti devono consentire nuove ricevute. Le ricevute
  locali ammesse rimangono in coda cifrata se il destinatario è offline;
  sono ritentate e confermate tramite ACK dedicato. Disabilitare
  elimina gli invii pendenti; la riattivazione non trasmette le viste
  eseguite mentre l'impostazione era disattivata. Le ricevute già
  inviate non possono essere ritirate.
- Privacy e sicurezza > Mostra stato online (attiva inizialmente):
  online significa Activity in primo piano, non servizio Tor
  attivo. Entrambe le parti devono attivare la visibilità.
  Il pallino e l'indicatore appaiono soltanto dopo uno stato
  autenticato recente; scade dopo 50 s. La schermata contatti
  interroga, con limiti e priorità agli invii, fino a 12 contatti
  elencati e quattro sessioni. Nessun server presenza/ultimo accesso.
  Se lo stato non è disponibile non viene dedotto che l'utente
  sia offline. La propagazione dipende da Tor e Android.
- Il nuovo controllo protocollo è negoziato tramite un marcatore
  firmato nel nonce dell'handshake preesistente, conservando 192
  bit di casualità. Peer precedenti scambiano solo i frame già
  supportati; per online e lettura aggiornare entrambi alla 1.1.
- Foto: gli otto orientamenti EXIF vengono normalizzati prima
  della compressione JPEG, senza includere i metadati originali.
  Fumetti con proporzioni dell'immagine, senza ritaglio centrale e
  con altezza limitata. Immagini già inviate con vecchie versioni e
  EXIF perduto non possono essere autorotate in modo affidabile.
- Galleria: ordinamento locale deterministico per data di scatto,
  fallback data aggiunta/modifica, anche se il provider ignora
  l'ordinamento. Mantiene al massimo 300 risultati in memoria;
  riapertura/aggiornamento parte dalla prima foto recente.
- Player audio integrato: pausa/riprendi, puntatore trascinabile,
  durata e posizione reale, velocità 1x / 1,5x / 2x.
  La forma d'onda viene calcolata in background dal PCM decodificato
  tramite MediaExtractor/MediaCodec (48 picchi), senza valori fittizi.
  Formati non decodificabili, file molto lunghi o analisi oltre
  un limite di tempo mostrano la barra temporale al posto dei picchi.
  MediaPlayer e l'analizzatore leggono dall'archivio cifrato mediante
  MediaDataSource a blocchi; non viene esportata una copia in chiaro
  per la riproduzione. Audio/playback rimane in foreground.
- Stessa firma, package, identità, database e contatti. Campi opzionali
  aggiunti ai messaggi, migrazione del contatore non letti precedente
  senza inviare conferme per vecchie letture. Nome ancora provvisorio.

Riferimenti:
https://developer.android.com/reference/android/media/MediaPlayer
https://developer.android.com/reference/android/media/MediaDataSource
https://developer.android.com/reference/android/media/ExifInterface
https://developer.android.com/reference/android/provider/MediaStore.MediaColumns

## Veylo 1.0: servizio Tor in background

- La connessione Onion, l'ascolto, lo stato dei contatti e le code di
  testo/allegati vivono in un runtime applicativo posseduto da un
  Foreground Service Android, non nella Activity. Chiudere la schermata,
  andare nella Home, cambiare app o rimuovere la scheda dai recenti non
  arresta deliberatamente il servizio. La notifica persistente
  mostra lo stato Tor e il numero di invii ancora in coda.
- Android 13+: concedere POST_NOTIFICATIONS per ricevere avvisi.
  Notifiche locali senza nomi, anteprime testo, coordinate, file
  o immagine, con visibilità SECRET sul blocco schermo. Toccare
  l'avviso apre la chat o la lista delle richieste. Nessuna FCM.
  Il sistema operativo vede comunque attività e timing.
- Fino a quattro sessioni Onion contemporanee: una per contatto,
  con queue, ACK, trasferimenti e timeout indipendenti. Il runtime
  ascolta anche senza conversazione aperta, e tenta di consegnare
  le code senza dover selezionare la chat.
- Nuove richieste autenticate e protette dalla capability vengono
  salvate cifrate (max 16, durata 24 ore); non vengono auto-accettate.
  Toccare la notifica o Richieste ricevute. Dopo l'accettazione
  manuale il contatto potrà riconnettersi. Il rifiuto è conservato
  24 ore, la rigenerazione dell'invito invalida le richieste precedenti.
- Gli allegati dei soli contatti già autorizzati sono ricevuti
  automaticamente, entro i limiti già presenti (senza aprire file
  arbitrari). Il trasferimento termina con conferma dopo la verifica
  dell'hash e il salvataggio locale. Le notifiche di completamento
  indicano consegna o mancata consegna.
- Gli import da file/galleria, registrazioni già confermate e
  fotografie usano un executor applicativo. L'invio inizia dopo
  l'import nell'archivio cifrato. Non continua a registrare audio
  o cercare GPS quando l'utente esce. Un import non ancora
  salvato può andare perso se Android termina il processo.
- Testo e allegati accodati rimangono nel database cifrato anche
  dopo l'arresto. Con una sessione persa il file riparte da zero
  automaticamente; le conferme già salvate impediscono doppioni.
  Nessuna promessa di invio offline quando il destinatario è spento.
- Il servizio è avviato dalla schermata visibile dopo la
  configurazione, è START_STICKY (Android può riavviarlo) e conserva
  un wake lock parziale mentre è attivo. Consuma più batteria.
  Non vengono richieste esenzioni automatiche dal risparmio energetico.
  Dalla 3.0 è previsto un receiver di avvio dopo il primo sblocco;
  Rete Tor e background apre le impostazioni batteria. Android, Doze,
  limitazioni del produttore, mancanza di rete e force-stop possono
  impedire o ritardare la ricezione. Dopo un arresto forzato riaprire
  l'app. Il pulsante Sospendi Tor disattiva il servizio e salva
  l'impostazione anche attraverso il riavvio.
- Android 14+: tipo FGS specialUse, servizio non esportato, non
  arrestato con il task. Per una pubblicazione Play servirà la
  dichiarazione e la verifica di ammissibilità del caso d'uso.
- Aggiornamento con stessa firma e package com.ferra.directchat:
  profilo, identità Onion, chiave, chat, contatti e allegati invariati.
  Il nome Veylo resta provvisorio.

Riferimenti Android:
https://developer.android.com/develop/background-work/services/fgs/service-types
https://developer.android.com/develop/background-work/services/fgs/handle-user-stopping
https://developer.android.com/training/monitoring-device-state/doze-standby
https://developer.android.com/develop/ui/views/notifications/notification-permission

## Veylo 0.9: galleria nel pannello allegati
- Tocca la graffetta: pannello Veylo con le ultime 300 immagini locali,
  miniature in griglia, selezione ordinata fino a 10 immagini e invio
  soltanto dopo aver premuto Invia. Nessuna foto viene importata o
  accodata per il solo fatto di essere visibile o selezionata.
- Quattro azioni sotto la galleria: Fotocamera, File, Posizione, Contatto.
  Registra audio e File audio rimossi. Il microfono rimane nella barra
  chat; da File si possono scegliere audio (MIME audio/*), che usano
  il formato AUDIO già supportato e il suo limite di 32 MiB.
- Alla prima apertura autorizzare l'accesso alla galleria con il tasto
  dedicato; Android 14+ può concedere solo le immagini selezionate.
  Gestisci foto selezionate consente di aggiornare la selezione.
  Android 13 chiede solo immagini; Android 26-32 richiede il vecchio
  permesso di lettura dello storage condiviso, sempre facoltativo.
- Altre foto apre il selettore Android (Photo Picker da API 33 quando
  disponibile, altrimenti ACTION_OPEN_DOCUMENT), anche senza permessi
  di galleria, per scegliere un'immagine oltre le 300 recenti.
- Query e miniature asincrone; cache RAM limitata, svuotata quando
  il pannello viene chiuso o l'activity sospesa. Nessuna copia
  persistente generata dall'app per le anteprime. Le foto confermate
  usano l'importazione cifrata preesistente, ricodificata in JPEG.
- Nessun cambiamento a identità, protocollo, database o rete Tor.
  Installare come aggiornamento della 0.8 conservando la stessa firma.
  Galleria e permessi vanno collaudati sul dispositivo reale.

Documentazione di riferimento Android:
https://developer.android.com/about/versions/14/changes/partial-photo-video-access

## Veylo 0.8: selezione contatti per nuova chat
Premere Nuova chat nella scheda Chat apre la scheda Contatti, con la
rubrica privata Veylo in ordine alfabetico, anche contatti privi di
cronologia. La ricerca è azzerata in ingresso e filtra nome/impronta.
Toccare un contatto esistente apre direttamente la conversazione.
Il pulsante Nuovo contatto (+) apre la schermata di QR e incolla invito.
Indietro dall'importazione torna alla rubrica; indietro dalla rubrica
torna alla lista Chat. Nessuna modifica al protocollo Tor, storage o
formato dell'invito. Aggiornare la 0.7 con la stessa firma e package.

## Veylo 0.7: nuova identità grafica
Questa versione usa il mockup Veylo come specifica: logo V/fumetto,
palette petrolio/menta/blu notte, pagina iniziale con pseudonimo, barra
chat con schede superiori e ricerca, pulsante Nuova chat, chat con
sfondo geometrico, bolle menta, foto, audio con riproduzione inline,
menu allegati 3+4, aggiunta contatto, QR nel profilo e pagina privacy.
Tema chiaro/scuro segue Android. Niente chat, avatar fittizi, QR finti,
spunte o contatori dimostrativi quando l'app è vuota: i contenuti
sono reali. Avatar mancante: iniziali colorate. La scansione QR usa
la fotocamera Android o un'immagine scelta, non un'anteprima live
integrata; il controllo audio mostra l'avanzamento reale, non un'onda
inventata. Il rendering è nativo Android e dipende da font e densità.

### Aggiornamento dalla 0.6
Conservare il package com.ferra.directchat e la stessa firma. Il cambio
di etichetta e icona non modifica i dati già presenti. Non disinstallare
la 0.6. I contatti e inviti DC6 restano compatibili. Il nuovo contatore
dei messaggi non letti è un campo opzionale nello stesso archivio;
un archivio precedente senza il campo parte da zero.
Le chiavi tor6_*, il Vault, i percorsi media, il protocollo, il formato
inviti e il motore Tor sono invariati (nessuna migrazione distruttiva).
La 0.7 mantiene la protezione screenshot inizialmente attiva, ora anche
nelle finestre di conferma definite dall'app.

## Architettura Tor (invariata dalla 0.6)
Veylo usa soltanto la rete Tor. Il motore Tor ufficiale compilato
per Android da Guardian Project (tor-android 0.4.9.17) viene incluso
nella build come libreria nativa eseguibile; Orbot non è necessario.
Il daemon viene avviato dall'app con ProcessBuilder, senza shell, dal
nativeLibraryDir estratto dall'APK. Verificare su dispositivo reale
che il sistema consenta l'esecuzione di libtor.so.

Ogni installazione crea un Onion Service v3 effimero con identità
persistente. La chiave privata del servizio e il token invito vengono
salvati cifrati attraverso Android Keystore; durante il funzionamento
sono necessariamente presenti nella memoria dell'app/Tor.
La chiave applicativa e i dati/chat della 0.5 vengono conservati.

- Nostr, WebRTC, STUN, UDP/mDNS, ricerca pubblica, numero telefonico
  come identificativo e ripiego su Internet diretto sono rimossi.
- Tor ascolta su porta SOCKS locale dinamica con OnionTrafficOnly e
  IsolateDestAddr. Il ControlPort locale usa SAFECOOKIE e TAKEOWNERSHIP.
- I socket Java si collegano esclusivamente al SOCKS/ControlPort
  127.0.0.1. Il listener applicativo è su 127.0.0.1, esposto via Onion
  Service (porta virtuale 9832), non direttamente sulla LAN.
- Il nome .onion viene passato come dominio letterale al SOCKS5,
  senza risoluzione DNS di sistema. Non ci sono exit relay per le
  comunicazioni tra Onion Service. Tor usa comunque i propri relay.
- Se Tor non è pronto o viene sospeso, tutto rimane in attesa;
  non esiste una modalità non-Tor.
- Cifratura applicativa aggiuntiva: identità Schnorr secp256k1,
  handshake firmato e vincolato a entrambe le identità Onion,
  ECDH effimero, HKDF-SHA256, chiavi direzionali, AES-256-GCM,
  sequenze monotone e nonce unici per sessione. Protocollo
  sperimentale, NON audit indipendente o implementazione Signal.

## Compilazione
1. Estrarre lo ZIP; aprire la cartella contenente settings.gradle in DroidForge.
2. JDK 17+ (Java 21 compatibile), Gradle wrapper 8.9, AGP 8.7.3,
   SDK Android 35, build-tools supportati da AGP (verifica manuale con 35.0.0), minSdk 26, targetSdk 34.
3. Sincronizzare Google Maven e Maven Central.
4. Build > assembleDebug oppure ./gradlew :app:assembleDebug.
5. APK: app/build/outputs/apk/debug/app-debug.apk.
6. Installare su entrambi i telefoni senza disinstallare la 0.6,
   mantenendo firma e package com.ferra.directchat.
   Usare la debug solo per collaudo; la release richiede firma propria.

Dipendenze principali:
- info.guardianproject:tor-android:0.4.9.17 (AAR risolto separatamente; task extractTorDaemon verifica SHA-256 ed estrae solo i binari, esclude le classi Java 24 incompatibili; arm64-v8a,
  armeabi-v7a, x86_64; nessun NDK richiesto)
- fr.acinq.secp256k1:secp256k1-kmp-jni-android:0.19.0
- com.google.zxing:core:3.5.3 (QR elaborati localmente)

## Primo test su due telefoni
1. Aprire Veylo su entrambi. Confermare uno pseudonimo, anche
   mantenendo il nome precedente se desiderato. Non è richiesto telefono.
2. Attendere la connessione Tor, che può richiedere più di un minuto.
   Il bootstrap non garantisce che l'indirizzo Onion sia già pubblicato.
3. Telefono A: Profilo > Il tuo invito privato > Condividi invito.
4. Telefono B: Nuova chat > Nuovo contatto > Incolla invito DC6 o fotografa il QR
   attraverso il pulsante Scansiona QR (o seleziona un'immagine QR).
5. B confronta l'impronta con A su un canale fidato e conferma.
   A riceve la richiesta e deve accettarla (da Richieste ricevute o notifica). Dopo un nuovo handshake ciascuno
   conosce il nome dichiarato e l'indirizzo Onion dell'altro.
6. Mandare un testo, quindi foto, audio, contatto, GPS e file. Tutti
   usano Tor. I contatti autorizzati ricevono gli allegati automaticamente, senza apertura automatica.
7. I file grandi possono essere lenti: trasferimento a blocchi con ACK.
   In caso di interruzione ripartono da zero alla prossima sessione.
8. Sospendere Tor da Profilo: nessun traffico messaggistica deve
   proseguire. Riattivare Tor e verificare la consegna in attesa.
9. Aprire entrambi su Wi-Fi diverse o rete 4G/5G. Tor aggira il
   problema della raggiungibilità diretta dietro NAT, se raggiungibile.

### Contatti salvati dalla 0.5
Cronologia, media, contatti e chiave applicativa vengono preservati.
I vecchi contatti non hanno un indirizzo Onion. Importare un loro
nuovo invito 0.6; il contatto viene aggiornato se l'identità corrisponde,
senza perdere cronologia. Il codice di 16 cifre resta un'impronta
da confrontare, non può identificare/raggiungere un contatto in rete.
Il vecchio telefono profilo non è letto/usato dalla 0.6; eventuali
vecchi dati cifrati locali non vengono distrutti automaticamente.

## Inviti e anonimato
L'invito firmato DC6 associa indirizzo Onion v3, chiave pubblica
applicativa e capability privata casuale di 256 bit. Non c'è indice
pubblico o ricerca telefonica. Il QR contiene tutto l'invito.
Non pubblicarlo: chi lo possiede può chiederti di chattare, ma deve
essere approvato. Profilo > Rigenera invito revoca quelli vecchi non
ancora accettati, non i contatti autorizzati. Per verificare l'identità
confrontare chiave completa e indirizzo Onion su un canale fidato.
Se perdi la chiave Onion, occorre un nuovo invito; una modifica
dell'indirizzo non viene accettata automaticamente.

- Avatar personale: condivisione DISATTIVATA di default in 0.6
  perché può rivelare la tua identità. Attivala esplicitamente dal profilo.
- Contatti rubrica, posizione GPS, fotografie originali e file possono
  contenere dati personali identificativi; l'app avvisa per GPS/rubrica.
- Foto in modalità foto e avatar ricodificati senza EXIF; inviare un
  originale come file non rimuove i metadati.
- Screenshot bloccati per default, disattivabili dal profilo per collaudo.
- I file a riposo sono cifrati AES-GCM; cache temporanea privata di
  fotocamera/audio non cifrata durante elaborazione, rimossa appena possibile.
- L'invito può essere copiato o condiviso esplicitamente; il canale esterno,
  tastiera, clipboard, fotocamera/document provider o app mappe possono
  esporre informazioni secondo le loro politiche.

## Limiti
Questa beta mantiene Tor in un servizio foreground Android anche quando
la schermata è chiusa, entro i limiti Android descritti sopra.
Non implementa push o consegna garantita a telefono spento. Quattro contatti
connessi per volta, max 2000 messaggi per conversazione; file 64 MiB,
foto 24 MiB, audio 32 MiB, avatar 256 KiB; quota 300 MiB.
L'operatore può vedere che usi Tor (non è stato integrato il supporto
bridge); correlazione traffico globale, dispositivo compromesso o
destinatario malevolo restano rischi. Il progetto non è invulnerabile
e non è un sostituto già certificato di messaggistica anonima.

Fonti tecniche:
https://github.com/guardianproject/tor-android
https://spec.torproject.org/control-spec/commands.html
https://community.torproject.org/onion-services/overview/
https://support.torproject.org/about-tor/security/attacks-on-onion-routing/
https://mas.owasp.org/MASVS/

Risultati: collaudi/RESULTS.txt, collaudi/TOR_CONTROL_RESULTS.txt,
AUDIT_SICUREZZA.md, collaudi/COLLAUDO.txt. Test riproducibili su Linux con
sh tests/run-host-tests.sh (opzionale: /percorso/tor per test offline).

## Verifica build
Per 0.7: compilazione Java con SDK35 e dipendenze Android effettive,
risorse AAPT2, DEX e assemblaggio manuale APK non firmato di verifica:
riusciti. Test host 63/63 e Tor isolato 5/5 rieseguiti. Verifica visiva
e funzionamento Android reale da collaudare. Il task
Gradle di estrazione Tor è stato testato separatamente offline con
l’AAR ufficiale. La build completa AGP non è stata completata qui
per errore di risoluzione Google Maven nel proxy dell’ambiente.
Non viene fornito un APK firmato con una chiave diversa dalla tua.
