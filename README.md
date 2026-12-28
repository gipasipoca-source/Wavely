# Wavely

Widget per la schermata Home, con la sua app, che mostra e comanda il brano in riproduzione in qualunque player Android.
Lo stile e i temi sono quelli di [Voltly](https://github.com/gipasipoca-source/Voltly).

- Copertina di sfondo, uscita audio, titolo, onda animata, tempo, cuore, precedente, pausa, successivo, ripeti.
- Barra: un tocco salta a quel punto (Android non permette di trascinare dentro un widget; nell'app si può).
- Cuore e ripeti usano i pulsanti del player. Con Metrolist si leggono `TOGGLE_LIKE` e `TOGGLE_REPEAT` e il loro stato.
- Preferiti: l'elenco dei «mi piace» si legge da Metrolist quando si apre l'app. Metrolist accetta un cambio solo per il brano in ascolto.
- Uscita audio: un pannello con il volume e i dispositivi collegati. Per passare la musica da uno all'altro serve Android 14 e il permesso «Dispositivi nelle vicinanze», chiesto al primo passaggio.
- Scelta del player da seguire, oppure automatico.
- Nessun permesso di rete. Serve l'accesso alle notifiche: è l'unico modo che Android dà per conoscere il brano di altre app.
- Android 12 o successivo.

## Com'è fatta
- `Player`: segue le sessioni multimediali e manda i comandi. `SessionRules`: regole pure, con le prove.
- `Metrolist`: legge i «mi piace» dalla libreria multimediale di Metrolist.
- `MusicWidget`: il widget (`res/layout/widget.xml`, `widget_low.xml` per le altezze piccole).
- `OutputActivity`: il pannello dell'uscita audio. `OutputSwitch`: il passaggio da un dispositivo all'altro con `MediaRouter2`.
- `MainActivity` e `assets/index.html`: l'app, una pagina in un WebView come in Voltly.

## Compilare
`./gradlew assembleRelease testDebugUnitTest`. Per firmare: copia `keystore.properties.example` in `keystore.properties`.
Le prove disegnano il widget in `app/build/widget-*.png`.

Licenza GPL-3.0, come Voltly.
