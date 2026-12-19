## Veylo 2.1 — collegamenti e diagnostica

- Timeout locale più lungo del SOCKS Tor configurato (120 s), timeout
  autenticazione 60 s e deadline complessiva 190 s. Massimo due dial
  contemporanei, pool di rete limitato, chiusura socket durante
  annullamento, riprova e stop. Backoff locale limitato.
- ExtendedErrors abilitato sul solo SOCKS delle chat, anche al ripristino
  dopo l'aggiornamento delle firme. Nessun percorso diretto, nessuna
  risoluzione DNS di indirizzi Onion e nessuna modifica alle verifiche
  crittografiche. Handshake e formato locale allegati invariati.
- Gli eventi HS_DESC UPLOADED sono ricevuti sulla connessione ControlPort
  autenticata; venuta meno la rete, il servizio risulta non connesso.
  La conferma è informativa, non un test di raggiungibilità del destinatario.
- Cause di fallimento tradotte da categorie/protocolli, non da messaggi
  di eccezione grezzi. Nessuna raccolta o persistenza dei log. Le
  impostazioni batterie rimangono un'azione esplicita dell'utente.
- Test: 11 nuove asserzioni di diagnostica, Tor reale locale con rete
  bloccata, suite preesistente. Non è stato testato il collegamento fra
  due dispositivi Android attraverso Tor pubblico.
- Specifiche usate: https://spec.torproject.org/socks-extensions
  e https://spec.torproject.org/control-spec/replies.html.

## Veylo 2.0 — allegati ad alto volume

- Nuova chiave media casuale AES-256 conservata esclusivamente come record
  cifrato dal Keystore nel Vault; derivazione HMAC-SHA-256 con UUID per blob,
  AES-GCM con IV casuali e AAD di dominio dedicato per blocco. Hash SHA-256
  end-to-end invariato. La chiave media operativa risiede nella memoria
  dell'app durante l'uso (compromesso prestazioni/protezione in caso di
  compromissione del processo); la chiave Keystore originale rimane non
  esportata dal codice. I vecchi file mantengono il proprio formato.
- Migrazione solo dei vecchi file non consegnati, con UUID nuovo e verifica
  dell'hash. Originale preservato fino al commit atomico dei metadati; se
  fallisce si conserva la vecchia versione. Nessuna copia in chiaro su disco.
- Controllo di flusso limitato a 48 callback di ricezione per connessione
  anziché chiudere per saturazione. Coda in uscita limitata a 96 frame,
  finestra dei dati 24 blocchi. Protocollo e autenticazione Onion invariati.
- Nessun server chat, nessun accesso in chiaro o fallback verso Internet.
  La diagnosi distingue mancato collegamento al peer da mancato bootstrap Tor.
- Il motore antivirus conserva il matching delle firme, incluso EICAR:
  definizioni decodificate da rappresentazione esadecimale. Aumento limitato
  ai GZIP annidati con buffer segmentati (24 MiB); massimi complessivi e
  quarantena invariati. Nessun bypass o whitelist degli APK Veylo.
- Test host: integrità 33,1 MB, reset e retry, chiave errata e alterazione
  ciphertext, conversione legacy, scansione APK di validazione e blocco in
  modalità rigorosa. Non provata velocità Tor su rete reale o keystore Android.
  Una disconnessione può richiedere ritrasmissione dall'inizio.

## Veylo 1.9 — atlante e impostazioni

- L'atlante viene estratto dall'asset applicativo in directory privata esclusa
  dal backup; controllo SHA-256 e limite di dimensione prima dell'uso.
  SQLite in sola lettura, riferimenti geografici senza query di rete.
- Nessun download cartografico, SDK esterno, GPS in background o geocoder
  remoto aggiunto. Nessuna posizione registrata nell'atlante; la posizione
  scelta resta parte del messaggio condiviso secondo il flusso esistente.
- La mappa è regionale e la località suggerita è approssimativa.
- Eventuali vecchi archivi locali restano utilizzabili; le immagini e le
  coordinate condivise restano dati sensibili. L'opzione app esterna avvisa
  che il destinatario potrebbe usare un'app di navigazione online.
- Nessuna modifica al protocollo Tor, cifratura o flusso delle ricevute.
- Verificati asset, integrità SQLite, geometrie e suite host. Non è stato
  eseguito un collaudo di interfaccia e permessi su telefono reale.

## Veylo 1.8 — primo avvio e consenso

- Nessuna richiesta automatica a cascata: ciascun permesso Android facoltativo
  è richiesto solo tramite la relativa azione del wizard, con motivazione.
- Callback distinti da quelli in MediaActions: concedere microfono o GPS
  durante configurazione non avvia registrazioni né localizzazione.
- Il profilo non viene confermato prima della scrittura delle scelte. Su nuova
  installazione, il servizio Tor è subordinato al profilo confermato e alla
  scelta di rete Tor. Il draft iniziale è nel Vault cifrato, non in bundle.
- Le preferenze del Vault relativi al primo setup vengono committate insieme
  usando nuovi ciphertext autenticati per singola chiave. L'antivirus mantiene
  il proprio archivio distinto e deve essere salvato prima del commit Vault.
- Scelte private raccomandate: niente anteprima notifiche, online e ricevute,
  condivisione avatar off, blocco screenshot e antivirus on. Scelte modificabili.
- Gli utenti esistenti non vengono migrati a nuove preferenze; il wizard di
  riesame usa le impostazioni correnti e i setter esistenti per rispettare
  cancellazione delle anteprime e delle ricevute pendenti. In caso di errore
  in questo riesame possono rimanere preferenze già applicate; mostra errore.
- Permessi e impostazioni batteria sono controllati da Android. Non si
  forza alcuna esenzione né si richiedono permessi di posizione in background,
  accesso generale alla rubrica o nuovi privilegi. Nessun cambio alla rete.
- Test di modello wizard e regressione host; UX, lifecycle reale, permessi,
  Android Keystore e ricezione in background richiedono collaudo fisico.

## Veylo 1.7 — scanner e quarantena

- I dati in entrata sono già verificati con SHA-256 e cifrati a blocchi; lo
  scanner legge il blob autenticato, non crea file in chiaro, non usa app esterne.
- L'ACK finale è ritardato fino a scansione e salvataggio; END duplicati durante
  scansione non confermano consegna. Reset e cancellazioni invalidano il callback
  e rimuovono il blob in staging. Esiti non puliti non raggiungono il renderer.
- Quarantena cifrata con metadati in Vault e blob AES-GCM; prune conserva i blob
  isolati. Nessun rilascio, solo eliminazione. Limiti di CPU, spazio, coda,
  annidamento e decompressione: fallimento chiuso. Timeout è cooperativo.
- Motore statico, non una sandbox: nessuna emulazione, analisi antivirus completa
  di tutti i formati o protezione zero-day. Firme pubbliche non firmate a livello
  applicativo: TLS con verifica hostname e Tor per i download, non autenticità
  indipendente del dataset. Un servizio di feed compromesso può dare falsi positivi.
- Test host automatizzati con contenuti innocui (EICAR), alterazioni di archivio,
  cancellazione concorrente alla scansione, firme personalizzate. Persistenza Android
  Keystore, servizio, performance e UI richiedono collaudo su dispositivo fisico.
- Nessuna telemetria di file, hash locali o messaggi. Non garantisce anonimato
  assoluto né sicurezza contro un dispositivo compromesso o un contatto ostile.

## Veylo 1.6 — ingresso Sharesheet
- Nuova Activity esportata limitata a SEND e SEND_MULTIPLE. Non instrada
  automaticamente link/inviti o contenuti speciali interni e non recupera
  URL remoti.
- URI ammessi soltanto content con grant di lettura, nessun accesso ai
  provider propri, nessuna autorità cross-user, nessuna concessione di scrittura.
- Conferma esplicita, controllo di destinatario nuovamente al commit,
  importazione in blob cifrati con rollback in caso di fallimento, senza
  salvataggio temporaneo in chiaro; file originali possono avere metadati.
- Limiti sul numero di URI, byte di testo e file. I messaggi di testo
  lunghi vengono segmentati senza spezzare un carattere Unicode.
- Test host delle regole; verifica di grant Android, UI/lifecycle e test
  dinamico indipendente ancora da svolgere su dispositivi reali.

# Veylo 1.5 — audit di integrazione

VG15 rimuove il limite numerico del roster precedente, ma mantiene quote
di byte anti-abuso, conteggio coerente con i byte disponibili, chunk
sequenziali con limiti e digest del documento intero, firma del creatore,
decisioni dei membri firmate, verifica della chiave e dell'Onion. Il formato
legacy rimane invariato. Le conferme compatte sono indicizzate dalla lista
firmata immutabile. Reject di indice oltre il roster o codifica non canonica.

Presentazioni: il broker propone un commitment SHA256(id, chiave C,
sale casuale). A firma la richiesta vincolata al commitment, alla propria
chiave/Onion, al broker e alla scadenza. La prova del commitment può
essere utilizzata soltanto dal soggetto C già selezionato. Il grant
firmato da C contiene hash richiesta, sale e capability casuale mirata;
la capability è verificata insieme alla chiave pubblica e Onion del
richiedente autenticato. Il broker non ha la chiave privata di A e non
può riscattare il grant. C può revocare prima dell'utilizzo; non è una
revoca di un contatto già approvato. Le richieste tra membri del gruppo
richiedono membership accettata comune, mentre il broker deve essere un
contatto privato già approvato. Le decisioni vengono salvate prima di
inviare ACK. Il protocollo non espone una ricerca o rubrica globale.

Limiti: verifiche host di firme, hash, framing, replay state, scope,
revoca e interoperabilità, non una certificazione o audit indipendente.
La rete Tor può esporre metadati temporali/volumi a osservatori capaci,
i membri autorizzati vedono i contenuti e possono copiarli, il
compromesso del telefono non è neutralizzato. Un broker disonesto può
rifiutare, ritardare o non inoltrare una richiesta e può conservare
identità già conosciute; non può cambiare il destinatario autorizzato
senza invalidare le firme/commitment. L'uso di Tor non garantisce
anonimato assoluto.

# Veylo 1.4 — integrazione gruppi

Gruppi a roster fisso firmato, decisioni di adesione/uscita firmate e
vincolate all'hash del roster; membership verificata prima dei dati,
identità Onion e chiave pubblica fissate nel roster. Le rotte group-only
non autorizzano chat private, avatar o stato online. L'autorizzazione
privata via invito segue il flusso precedente e richiede accettazione.
I messaggi sono replicati dal mittente su canali E2E distinti; nessun membro
inoltra messaggi altrui. ID locali in ingresso separati per gruppo e autore;
ack, revoche e file hanno scope di gruppo. Prove di adesione sincronizzabili,
rifiuto/uscita terminale. Le decisioni di uscita possono richiedere
riconnessione, non c'è garanzia di revoca istantanea.

Test host: 35 nuove verifiche, incluse firma alterata, riuso cross-group,
membro non autorizzato, leave replay, handshake B–C senza socket del
creatore, testo/receipt, allegati a due membri, cancellazione parziale,
interoperabilità con handshake 1.3. Non è un audit indipendente o un
penetration test Android; verifica su tre Android e Tor pubblico non eseguita.
Possibili metadati: chiavi e indirizzi Onion sono noti ai partecipanti,
tempi/volume del traffico possono essere correlati; un partecipante può
conservare o inoltrare contenuti. La perdita del telefono o malware locale
non sono impediti dal protocollo. Nessuna garanzia di anonimato assoluto.

# Aggiornamento 1.3 — revoche, inoltro, appunti, notifiche

- D/H sono frame AEAD autenticati sul canale esistente, con UUID
  validato. Il supporto è negoziato con marker firmato nel nonce
  handshake: conserva il marker status 1.1 e 160 bit casuali.
  Peer 1.2 mantengono status/lettura ma non ricevono frame D/H.
- Una revoca può mutare esclusivamente messaggi ricevuti da quel
  contatto, o ID non ancora ricevuti. Non può mutare messaggi
  propri del destinatario, né di un'altra chat. L'ACK dopo commit
  locale rimuove dalla coda soltanto un UUID in attesa.
  Nessuna conferma se persistenza fallisce o quota revoche raggiunta.
- Tombstone persistenti e ID revocati separati (cap 4000, niente
  eviction tacita) impediscono la ricomparsa di retry. La rimozione
  del contatto elimina tale stato. Possibili attacchi di un contatto
  autorizzato (incluso flooding fino a quota e client che mente
  sul proprio ACK) non equivalgono a vulnerabilità crittografica
  ma restano limiti di affidabilità. Nessuna cancellazione fisica
  garantita su flash o su copie esterne.
- Inoltro crea un UUID distinto. Il riferimento locale al blob
  condiviso resta cifrato e viene eliminato solo se non più
  riferito da alcun messaggio/avatar.
- Appunti: azione esplicita, IS_SENSITIVE su Android >=33. URI
  temporaneo non esportato e con grant Android, solo lettura,
  token casuale, validità cinque minuti, streaming in pipe
  dell'allegato decrittato. L'app di destinazione può conservarne
  i byte; il testo negli appunti è soggetto alle regole Android.
  Il trasferimento dei bytes già consegnati non può essere ritirato.
- Notifica privata predefinita: nessun nome o corpo, con route
  autenticata e UUID, pubblicazione locale. La modalità completa
  è scelta esplicita e divulga nome e contenuto al sottosistema
  Android; listener autorizzati e cronologia notifiche possono
  conservarli. La variante pubblica per Android è generica.
- Test host verificano grammatica, handshake reale con fixture
  1.2 in entrambe le direzioni, AEAD, cancellazione trasferimento
  parziale e formatter/route notifica. Il database cifrato e
  la UI/clipboard/notifiche richiedono collaudo Android reale;
  non è un audit indipendente o garanzia di invulnerabilità.

# Aggiornamento 1.2 — mappe offline e inviti

- Nessun nuovo endpoint o directory. TorInvite verifica l'invito
  firmato anche se veicolato in un link; il parser del link rifiuta
  authority, path, query, fragment, codifica e firma alterati. Il codice
  breve è solo locale, con collisioni teoricamente possibili.
- QR condiviso solo su gesto esplicito, avviso e URI temporaneo read-only;
  cache privata in chiaro e app terze sono superfici di rischio. La
  condivisione esterna non garantisce anonimato. Nessuna apertura
  automatica dei link di mappe; prima un consenso specifico.
- GPS solo provider GPS, non NETWORK_PROVIDER. Nessun geocoder o tile
  server. Mappe importate e CSV sono dati locali non sensibili per
  impostazione; eventuali archivi personali non sono cifrati dal vault.
  Scegliere dati cartografici fidati. Il parser SQLite/codec di Android
  restano superfici native fidate; questa non è una prova di invulnerabilità.
- Il pacchetto posizione viene trattato come allegato FILE con MIME
  riservato. Validazione dei limiti al momento dell'offerta e prima
  dell'archiviazione: numeri finiti, lat/lon validi, lunghezza,
  attribuzione obbligatoria se presente immagine, nessuna URI remota,
  immagine solo JPEG/PNG di 480×288. Su ricezione non si consulta
  alcun indice, non si apre automaticamente un'altra applicazione.
  Snapshot e coordinate sono nel blob cifrato, trasferiti tramite
  canale Onion autenticato; attendibilità del luogo dichiarato
  dipende dal mittente, non dal protocollo.
- Nessun test di penetrazione dinamico su Android fisico, nessuna
  garanzia assoluta di anonimato. Test host e compilazione Java/
  AAPT2/D8 inclusi; verifiche runtime indicate in docs/collaudi/COLLAUDO.txt.

# Aggiornamento 1.1 — privacy lettura, presenza e media

- Stati S/R/Q autenticati e cifrati nello stesso canale Onion, solo
  tra contatti autorizzati, dopo negoziazione firmata della capacità.
  Nessun indice pubblico o servizio di presenza. Non inviare frame
  nuovi ai client 1.0. Test interop per entrambe le direzioni.
- Stato online esplicito, non ricavato da un ACK di consegna o dal
  funzionamento del servizio background; scadenza 50s. I partner
  autorizzati possono comunque inferire disponibilità/timing dagli
  scambi; disabilitare online non rende il dispositivo irraggiungibile.
- Conferme di lettura abilitate di default, reciproche. ACK di
  consegna distinto dalla conferma di vista. Opt-out rimuove le
  ricevute accodate e non le crea mentre disattivato. Non può
  ritirare ricevute già trasmesse. I campi persistono cifrati.
- Viewport e focus limitano le letture automatiche; la ricevuta
  riguarda il client e non prova l'attenzione umana.
- Ricezione automatica esclusivamente da contatti autorizzati;
  quote, digest e validazione già presenti. I file non vengono
  eseguiti né aperti automaticamente in app esterne.
- Audio: MediaDataSource legge chunk AES-GCM autenticati direttamente
  dal vault, riducendo le copie temporanee in chiaro. Decoder
  Android riceve PCM/campioni in RAM. Analisi limitata nel tempo,
  nel numero di task e nella durata. Codec e piattaforma restano
  dipendenze fidate; nessuna affermazione di immunità a file malevoli.
- Foto: trasformazione EXIF prima della ricodifica, nessuna
  esportazione del tag di orientamento o GPS nel JPEG risultante.
  Le copie inviate come file rimangono intenzionalmente originali.
- Non è stato svolto un pen-test dinamico Android né un collaudo
  a schermo spento tra dispositivi reali. I test host e compilazione
  sono riportati separatamente.

---

# Aggiornamento audit 1.0 — background (18 dicembre 2026)

- Ingresso servizio non esportato; avvio da Activity visibile o
  restart del sistema; azione stop mediante PendingIntent immutabile.
- Notifiche generiche, SECRET e localOnly, nessun dato sensibile
  nel testo; i PendingIntent di navigazione sono immutabili e
  verificati con un token casuale locale. L'OS può comunque vedere
  tempi e frequenza degli avvisi; niente push Google o relay chat.
- Admission Tor verifica chiave e Onion prima di accedere alla
  chat; UI assente non rende automatico l'ingresso degli sconosciuti.
  Richieste limitate e cifrate, revocabili cambiando capability.
- Trasferimenti automatici di soli contatti autorizzati, con gli
  stessi limiti di formato, digest, dimensioni e quota. Un contatto
  malevolo già autorizzato può tentare di consumare risorse/quota;
  nessun download viene eseguito come codice o aperto automaticamente.
- Runtime unico per storage e sessioni; una connessione disconnessa
  ripulisce soltanto la propria ricezione incompleta. Le notifiche
  vengono generate dopo salvataggio. I file interrotti ripartono
  da zero, non da un offset persistente.
- L'esecuzione prolungata aumenta batteria e finestra di esposizione
  in memoria delle chiavi; utente può sospendere Tor. Il dispositivo,
  sistema operativo, tastiera e destinatario restano fattori fidati
  o limiti del modello di minaccia; nessuna garanzia di invulnerabilità.
- Esito host: protocollo e storage, fuzzing, Tor locale e 8 nuove
  asserzioni di trasferimento simultaneo superati. Non eseguito
  penetration test dinamico del servizio su Android, collaudo
  reale a schermo spento o su Internet. Vedi docs/collaudi/BUILD_RESULTS.txt.

---

# Veylo 0.9 — regressione di sicurezza e audit difensivo interno

0.9: nuovo accesso facoltativo in sola lettura alle immagini locali
tramite MediaStore, con permesso media immagini e accesso parziale
Android 14+. Android <=32 usa il permesso legacy, che il sistema
concede allo storage condiviso e non solo alle immagini.
La galleria interroga esclusivamente MediaStore.Images, senza storage
generale, scrittura, ricerca audio o video, o nuovi endpoint di rete.
La selezione ha un limite di 10, è volatile e non importa nulla prima
della conferma. La cache delle anteprime è limitata e invalidata quando
il pannello viene chiuso o l'app sospesa. L'importazione usa il flusso
esistente cifrato. Il selettore di sistema rimane disponibile senza
autorizzazione alla galleria. Le nuove funzionalità Android (permessi,
lifecycle, revoca accesso e rendering reale) richiedono test su device.
I 63 test protocollo e 5 Tor isolati risultano PASS, e 10 test
di selezione ordinata/limite/snapshot risultano PASS.

La 0.7 cambia principalmente UI, stato locale non letti e controlli media.
I 17 sorgenti del motore/protocollo/storage/QR sono identici alla 0.6.
I 63 test host e i cinque test Tor isolati sono stati rieseguiti.
Le nuove interazioni grafiche, i dialoghi e la riproduzione Android
non sono stati eseguiti su un dispositivo fisico. Il resto di questo
documento descrive l’audit di base della 0.6, non una certificazione
indipendente della 0.7.

Stato: beta. Non certificato. Nessuna garanzia di anonimato assoluto.

## Cambiamenti rispetto a 0.5
- Rimozione fisica delle implementazioni Nostr/WebRTC, STUN, ricerca
  LAN/UDP, relay testuali, ricerca per numero di telefono e relativi
  metodi del protocollo. Nessun fallback in chiaro o P2P diretto.
- Motore Tor Android Guardian Project 0.4.9.17, binario AAR verificato
  scaricando l'artefatto da Maven Central. SHA256 AAR:
  9ffd3a8dab490733e1b29c7966922a9078989cd4ee386201a57d6c39d1403ddc
  ELF arm64 è eseguibile PIE con segmenti allineati a 16 KiB.
  La verifica del formato ELF non sostituisce esecuzione Android.
- Listener applicativo, SOCKS e ControlPort vincolati a loopback.
  SAFECOOKIE verifica il daemon prima dell'uso, TAKEOWNERSHIP chiude
  il processo alla perdita del controller. OnionTrafficOnly e
  IsolateDestAddr limitano uso e isolamento del proxy.
- ADD_ONION usa chiave privata crittografata a riposo nel Vault;
  nessun servizio Onion configurato per accettare traffico clearnet.
- Invito firmato e capability privata, controllo checksum Onion,
  approvazione umana per contatti nuovi. Nessuna ricerca pubblica.
- Handshake con firme e challenge di sessione, identità Onion/pubblica
  attese, chiavi effimere direzionali, autenticazione AES-GCM,
  contatori rigorosamente ordinati (replay e riflessione respinti).
- Nessun nome reale/telefono richiesto; nickname confermato prima
  della connessione Tor. Avatar trasmesso solo con opt-in in 0.6.
- Blocchi per frame, code, connessioni e file; limiti di durata e quota.
  Non è una difesa assoluta contro DoS.

## Test eseguiti
- 32 assertion OnionProtocolTest PASS (checksum, invito, QR offline,
  handshake bidirezionale, rifiuto, sequenze, SOCKS e fail-closed).
- 31 assertion SecurityAuditTest PASS (archivio cifrato, trasferimento,
  hash errato, traversal, limiti, chunk non richiesti, fuzzing 10.000
  input malformati, schede contatto/GPS).
- 5 assertion contro un vero Tor Linux 0.4.9.15 con rete bloccata
  (ReachableAddresses reject *:*): SAFECOOKIE/TAKEOWNERSHIP,
  SOCKS loopback OnionTrafficOnly, creazione Onion v3, ripristino
  dello stesso indirizzo da chiave e mancato bootstrap senza rete.
  Nessun nodo pubblico contattato durante questo collaudo.
- Compilazione Java SDK35 PASS con dipendenze Android reali.
- AAPT2 compile/link, D8 e assemblaggio APK manuale non firmato: PASS.
  D8 produce warning non bloccanti sui metadata Kotlin 2.1 (dipendenza secp).
- Estrattore Gradle Tor con SHA-256 ufficiale: PASS in progetto Gradle
  isolato. L’AAR contiene classi Java 24 incompatibili con D8 8.6;
  la build 0.6 estrae solo i tre binari nativi e non include classi Tor
  Java né dipendenze transitive non usate.
- AGP :app:assembleDebug non completato: proxy di ambiente non risolve
  plugin Google Maven. Il controllo manuale non equivale alla build AGP.
- Verifica statica dei punti di accesso rete e manifest PASS.

## Limiti e rischi residui
- Non è Tor Browser: usa il motore Tor per un'app di chat. L'ISP può
  osservare l'uso Tor, e correlazioni temporali sono possibili.
  Nessuna protezione completa contro un osservatore globale.
- Non è implementato un ratchet per messaggio, padding di traffico,
  mixnet, rotazione automatica delle identità o bridge Tor.
  È un protocollo applicativo sperimentale sopra Onion Service, non
  un protocollo formalmente verificato. Serve audit indipendente.
- Le chiavi Onion e applicative sono protette a riposo ma in memoria
  durante l'uso; rooting, hooking, malware, accessibilità, tastiera,
  debug/ADB autorizzato possono compromettere la riservatezza.
- Il destinatario, avatar, GPS, contatto, foto/file o canale esterno
  di invito possono identificare la persona. Un invito inoltrato
  consente di chiedere il contatto; l'utente deve approvare.
- La chiave Onion stabile è un identificatore noto ai contatti.
  La chiave applicativa della 0.5 viene conservata: persone che la
  conoscono possono associare il vecchio profilo con il nuovo.
- Loopback può essere raggiungibile anche da altre app sul telefono:
  il ControlPort è protetto con SAFECOOKIE, SOCKS è ristretto agli
  Onion Service, l'endpoint richiede firma/capability o identità nota.
  Un'altra app locale potrebbe tentare DoS; non può per questo solo
  leggere i messaggi cifrati. Un dispositivo compromesso fa eccezione.
- Il demone Tor e le dipendenze native non sono stati sottoposti a
  reverse engineering completo. Il binario Android non è stato
  eseguito su dispositivo/emulatore in questo ambiente; l'avvio
  nativo e scambio su Internet fra due Android restano da collaudare.
- La porta SOCKS usa TCP loopback, non è un VPN per le altre app.
  Non garantisce anonimato dei servizi esterni esplicitamente scelti.
- Dalla 1.0 Tor resta attivo in un servizio foreground Android, ma
  non vi è garanzia di ricezione offline o sotto restrizioni Doze,
  force-stop, riavvio. Tor può essere bloccato dall'operatore.
- Cache in chiaro durante acquisizione/riproduzione, copia esportata
  e destinatario possono trattenere i contenuti. La cancellazione
  locale non è secure wipe forense.

Prima della produzione: release firmata non-debug, test dinamici e
cattura traffico in laboratorio sui propri dispositivi per verificare
assenza traffico non-Tor, test on-device di bootstrap e chiavi,
analisi dipendenze, audit protocollo e pen-test MASVS/MASTG indipendente.

## 1.6 — trasferimenti, reazioni e protezione contenuti
- La finestra dei trasferimenti è limitata a 8 blocchi; ACK oltre la
  finestra inviati vengono rifiutati. Dimensione, digest e AEAD invariati.
- Reazioni negoziate mediante nonce firmato V16, con ricevute e revisione
  monotona; autore della reazione sempre dalla sessione autenticata, non
  dal pacchetto. Verifica del destinatario e appartenenza al gruppo,
  deduplicazione e limiti di dati. I vecchi peer non ricevono frame V16.
- Protezione facoltativa, locale: hash verificato dopo ricezione e prima
  della pubblicazione in chat; confronto link con domini noti. Nessun
  hash privato o contenuto viene trasmesso in rete. I due feed sono
  risorse pubbliche SI-CERT; TLS con verifica hostname, SOCKS Tor con
  DNS remoto su listener temporaneo distinto da quello delle chat.
  Non sono ammessi URL arbitrari, redirect o download oltre le quote.
  Un dataset completo sostituisce il precedente soltanto se parsabile.
  Le firme delle liste non sono crittograficamente separate da HTTPS;
  la fiducia nella fonte e nell'infrastruttura TLS resta necessaria.
  Il nuovo listener SOCKS è loopback, esiste durante l'aggiornamento;
  altri processi locali capaci di raggiungere loopback potrebbero in
  principio usarlo mentre è aperto; non accede alle chat o al vault.
- Test host delle regole, non un antivirus a più motori/euristico o
  un penetration test indipendente. Non dichiarare assenza di malware.
