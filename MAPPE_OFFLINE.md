# YapOn — Cartografia incorporata offline

L'archivio vettoriale mondiale è incluso nell'APK come asset atlas/world.sqlite.gz.
Nel repository Git è suddiviso in tre parti app/atlas/world.sqlite.gz.part-000..002;
Gradle materializeBundledAtlas le ricompone nell'area build/generated e verifica
dimensione e SHA-256 (628f84333a9a465f3d9027267006072c963ff8fbd9a81ce744bd782068e58ce7).
Per aggiornare l'atlante, generare in una directory temporanea, verificare i dati,
suddividere allo stesso modo e aggiornare manifest, dimensione e hash in gradle/atlas.gradle.
Non occorrono download, importazioni o configurazioni. Alla prima visualizzazione
il database viene estratto automaticamente dalla APK nella memoria privata
dell'applicazione e verificato con SHA-256. Dimensioni: 18.141.301 byte compressi,
31.268.864 byte espansi.

## Utilizzo
- Impostazioni > Mappe offline mostra le informazioni e l'anteprima.
- In chat, allegati > Posizione: concedere il permesso GPS preciso per una
  posizione attuale. Il sistema Android può disporre di assistenza GPS propria.
- La mappa viene disegnata in locale: nessun server, tile HTTP, servizio di
  geocodifica, chiave API o richiesta DNS cartografica.
- Il nome di una località vicina può essere suggerito; inserire la via
  manualmente se conosciuta. Verificare sempre prima di inviare.
- L'immagine della mappa è inclusa nel messaggio cifrato e si vede senza
  download di cartografia. Toccando la scheda si apre il visualizzatore locale
  con zoom. La scelta volontaria di un'app esterna avvisa del possibile uso
  della rete da parte di quell'app.
- Le vecchie mappe MBTiles e gli indici CSV già presenti restano compatibili.

## Copertura
Natural Earth a scala regionale: confini nazionali, laghi, coste e strade
principali/regionali (56.329 elementi), con 172.438 luoghi abitati di GeoNames.
Il mondo intero, inclusa l'Italia, è rappresentato. Non è un estratto completo
di OpenStreetMap né uno stradario urbano; non contiene tutti i civici, tutte le
vie o una funzione di navigazione. Non sostituisce un navigatore.

## Provenienza e licenze
- Natural Earth: dati vettoriali di pubblico dominio.
  https://www.naturalearthdata.com/about/terms-of-use/
  https://github.com/nvkelso/natural-earth-vector/tree/master/geojson
  File: ne_10m_admin_0_countries.geojson, ne_50m_admin_0_countries.geojson,
  ne_10m_lakes.geojson, ne_10m_roads.geojson.
- GeoNames: dati cities1000, CC BY 4.0, https://www.geonames.org/
  https://download.geonames.org/export/dump/cities1000.zip
  https://creativecommons.org/licenses/by/4.0/
- Acquisizione 18 dicembre 2026. Dati convertiti in SQLite, coordinate
  quantizzate, geometrie semplificate, campi selezionati e indicizzati; i dati
  di fonte non vengono presentati come originali di Veylo.
- Attribuzione Natural Earth / GeoNames (CC BY 4.0) nel visualizzatore e
  nell'immagine condivisa. La licenza riguarda i dati geografici, non l'app.

## Verifica e riproducibilità
tools/build_atlas.py genera l'archivio da file sorgente; tools/verify_atlas.py
verifica hash, integrità SQLite, copertura e formato geometrie.
Hash SHA-256 dei file fonte:

- cities1000.zip: `54fd91f1c3e205d9556ac8deaa78b99bbec101ec00837572414a99e62836b1f7`
- ne_10m_admin_0_countries.geojson: `239eec57ac17f100a11e2536cffc56752c318b50ae765b0918ff7aab4ce8f255`
- ne_50m_admin_0_countries.geojson: `3e458fc036ad0a66411f2c1e6cac49c5d7bfb81cb1123bc513b22511a2b7fdeb`
- ne_10m_lakes.geojson: `2d036f53dedec578001c5c30c2959ee7d4eebc1306900fa4367c49929ec8f2d9`
- ne_10m_roads.geojson: `66a0c7b438e92fd124822cc5921cfa11042f48c294ade5e0f03f2c6640fd0248`
