# La scheda su Google Play

In `it-IT/` e `en-US/` ci sono i testi e le immagini della scheda, con i nomi che usa
[fastlane](https://docs.fastlane.tools/actions/supply/). `alt.txt` ha il testo alternativo di ogni immagine.

Le immagini le disegna `boards.html`, con i caratteri e l'icona dell'app, attorno alle schermate vere che stanno in
`raw/`. Se cambia un titolo basta rifarle:

```powershell
python store\render.py
```

Se cambia l'app vanno rifatte anche le schermate, su un emulatore con uno schermo di 1080 × 1636 a densità 320:

```powershell
adb shell wm size 1080x1636
adb shell wm density 320
adb shell screencap -p /sdcard/home.png
adb pull /sdcard/home.png store\raw\it-IT\home.png
```

Quelle per i tablet, in `images/tenInchScreenshots/`, vanno come sono: 2560 × 1440 a densità 320, senza trasparenza.
