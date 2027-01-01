# Wavely

Widget per la schermata Home, con la sua app, che mostra e comanda il brano in riproduzione in qualunque player Android.
Lo stile è quello di [Voltly](https://github.com/gipasipoca-source/Voltly). Il tema «Copertina» prende il gradiente dai colori del brano in ascolto.

- Copertina di sfondo, uscita audio, titolo, onda animata, tempo, cuore, precedente, pausa, successivo, ripeti. L'onda è scritta da `tools/onda.py`.
- Sfondo del widget: la copertina, oppure trasparente con scritte e tasti bianchi.
- I titoli che non ci stanno nel widget scorrono, anche in pausa.
- A player chiuso, anche dopo un riavvio, widget e app tengono la copertina dell'ultimo brano (`LastCover`, un file solo sul telefono).
- Barra: un tocco salta a quel punto (Android non permette di trascinare dentro un widget; nell'app si può).
- Cuore e ripeti usano i pulsanti del player. Con Metrolist si leggono `TOGGLE_LIKE` e `TOGGLE_REPEAT` e il loro stato.
- Il «mi piace» vale per il brano in ascolto: Metrolist non accetta altro da fuori.
- Uscita audio: un pannello con il volume e i dispositivi collegati. Per passare la musica da uno all'altro serve Android 14 e il permesso «Dispositivi nelle vicinanze», chiesto al primo passaggio.
- Ascolti: minuti, artisti e brani più ascoltati per settimana e mese, e cronologia. I dati restano sul telefono, fuori anche dal backup su Google.
- Timer: pausa dopo un tempo scelto o a fine brano.
- Visualizer: barre, punti, onda, linea, specchio, blocchi, picchi o nastro in fondo allo schermo, sopra le altre app, mentre suona la musica. Colore dalla copertina, uno solo o più colori. Legge il suono riprodotto dal telefono (`android.media.audiofx.Visualizer`), non il microfono: Android chiede però il permesso «Microfono», oltre a «Mostra sopra le altre app». I tocchi passano all'app sotto. L'altezza segue il volume del telefono. Facoltativo: anche sulla schermata di blocco, con un servizio di accessibilità (`LockScreen`) che disegna e basta.
- Lingua: automatica, italiano, inglese, tedesco, francese o spagnolo (Dettagli). I testi della pagina sono in `assets/lang.js`.
- Scelta del player da seguire, oppure automatico.
- Aggiornamenti: all'apertura (al massimo una volta all'ora, si può spegnere) chiede a GitHub l'ultima release, la scarica e apre l'installazione di Android. È l'unico uso della rete e non manda nessun dato.
- Serve l'accesso alle notifiche: è l'unico modo che Android dà per conoscere il brano di altre app.
- Android 12 o successivo.

## Com'è fatta
- `Player`: segue le sessioni multimediali e manda i comandi. `SessionRules`: regole pure, con le prove.
- `ListenClock` e `Listens`: misurano e conservano gli ascolti. `SleepTimer`: il timer.
- `Vivid`: i colori presi dalla copertina per barra, onde e visualizer. `LockScreen`: il permesso per la schermata di blocco.
- `KeepAlive`: la notifica fissa che tiene attiva l'app mentre il visualizer è acceso. `Restart`: riparte dopo un riavvio o un aggiornamento.
- `Visual`: la finestra e la lettura del suono. `Spectrum`: dal suono alle barre. `VisualView`: il disegno. `VisualStyle`: le impostazioni.
- `Updates`: quando cercare e avvisare. `UpdateChecker`, `UpdateRules`, `ApkDownloader`, `Installer`, `ReleaseNotes`: da Voltly.
- `MusicWidget`: il widget (`res/layout/widget.xml`, `widget_low.xml` per le altezze piccole).
- `OutputActivity`: il pannello dell'uscita audio. `OutputSwitch`: il passaggio da un dispositivo all'altro con `MediaRouter2`.
- `MainActivity` e `assets/index.html`: l'app, una pagina in un WebView come in Voltly.

## Compilare
`./gradlew assembleRelease testDebugUnitTest`. Per firmare: copia `keystore.properties.example` in `keystore.properties`.
Le prove disegnano il widget in `app/build/widget-*.png`.

## Pubblicare una release
La fa GitHub (`.github/workflows/release.yml`) quando su `main` arriva una versione nuova:
1. alza `versionCode` e `versionName` in `app/build.gradle`;
2. scrivi le novità in `release/<versione>.md`, con i titoli `## Novità` e `## What's new` (l'app mostra quella nella lingua giusta);
3. unisci la pull request: GitHub compila, prova, firma, controlla che firma e `versionCode` vadano bene rispetto all'ultima release e pubblica.

L'avviso su Play Protect (`release/avviso.md`) e lo SHA-256 si aggiungono da soli. Se la release di quella versione c'è già, non succede niente.
La chiave sta solo nei segreti del repository: `FIRMA_CHIAVE` (il file `.jks` in base64) e `FIRMA_PASSWORD`.

Licenza GPL-3.0, come Voltly.
