# YapOn — design 2.4
Motto: Talk freely. Stay private
Logo: fumetto menta con Y in negativo su fondo petrolio #123A43; simbolo #77F2CD.
Stessa geometria per launcher adattivo, icona monocromatica e simbolo in-app.
Il tema e l'architettura delle schermate restano quelli consolidati.

## Presentazioni private 2.4
Pagina intera con due azioni introduzione, raggruppamento per stato,
schede con icona e titolo, data, stato in pill e istruzioni essenziali.
Pulsanti espliciti direttamente sulle schede, rosso per annullamenti e
cestino per le voci concluse, Svuota per tutta la cronologia.
Selettori a pagina intera; condivisione da graffetta separa YapOn
dalla rubrica del telefono, senza esporre contatti non approvati.

## Menu 2.3
Superficie #FFFFFF / #192936; raggio 18dp; margine minimo 12dp;
larghezza massima 304dp, ombra 9dp, righe almeno 52dp; icone 36dp su
riquadri menta. Azioni distruttive rosse, separate dalle azioni ordinarie.
Feedback ripple, chiusura esterna e Back, scorrimento per finestre piccole.
La schermata sottostante resta riconoscibile con una velatura leggera.

## Storico del design precedente
# Veylo — design 0.9
Riferimento: mockup Veylo a otto schermate approvato nella conversazione.
Il layout è costruito con viste Android native responsive, non screenshot del mockup.
- Colori: #007D81 petrolio, #C9F0E7 menta, #15243C inchiostro, #F7F9FA sfondo, #7365B7 accento rete/privacy (tonalità accessibili alternate).
- Logo originale vettoriale V + fumetto, icona launcher coordinata.
- Home: toolbar petrolio, stato Tor, search, schede Chat/Contatti/Profilo, righe con ora e non letti effettivi, azione Nuova chat.
- Onboarding: logo centrale, pseudonimo, Inizia, nessun telefono.
- Conversazione: header contatto, stato peer reale, pattern geometrico, bolle chiare/menta, foto, audio, file, posizione, rubrica, composer e microfono.
- Allegati: pannello inferiore Veylo con griglia Foto recenti, badge numerati e invio esplicito, barra a quattro azioni Fotocamera/File/Posizione/Contatto. Altre foto apre selettore Android.
- Nuovo contatto: Scansiona QR e Incolla invito, accesso fotocamera/immagine, stato richieste reali.
- Profilo: avatar con camera, nome editabile, QR reale, Condividi invito/Rigenera invito, switch condivisione avatar (default OFF).
- Privacy: stato Tor, sole connessioni chat Onion, identità/inviti, verifica contatto, screenshot, diagnostica.
- Tema scuro: segue l'impostazione Android; adattamento nativo della stessa gerarchia e palette.
- Cancella chat, Elimina contatto e foto locale sono nelle informazioni/menu del singolo contatto.
Differenze intenzionali rispetto ai contenuti dimostrativi: nessuna chat precompilata; avatar con iniziali quando non impostato; QR effettivo solo quando Tor pronto; scansione fotografica o da immagine invece di preview live, audio con progresso temporale effettivo anziché onda fittizia. 
Prove visive su telefono necessarie: la corrispondenza al singolo pixel non è certificata.

0.8: Nuova chat apre la rubrica Contatti (ordine alfabetico, ricerca privata locale); il FAB Nuovo contatto apre aggiunta tramite QR o invito.
