# Moto headUnit – MediaSession / Bluetooth / Audio-Focus Testplan

Stand: 23.12.2026  
Zielbranch: `moto-development`

## Zweck und Geltungsbereich

Dieser Plan prüft die gemeinsame Media3-MediaSession für lokale Musik und RadioBrowser-Streams. Im Fokus stehen Bluetooth-Headset-/Intercom-Steuerung, Wiedergabe bei ausgeschaltetem Display, Android-Audio-Focus und die Wahrung einer bewusst gesetzten Pause.

Die MediaSession wird durch `MotoMediaPlaybackService` bereitgestellt. Der Service konfiguriert ExoPlayer mit `handleAudioFocus=true`, `setHandleAudioBecomingNoisy(true)` und lokalem Wake-Mode. Die Aktivitäten `MotoMediaPlayerActivity` und `MotoRadioActivity` sind Controller-Oberflächen und sollen für die Hintergrundwiedergabe nicht geöffnet bleiben müssen.

## Testvoraussetzungen

- APK aus dem aktuellen `moto-development`-Commit; Build-Commit und APK-SHA-256 vor Testbeginn notieren.
- Android-Gerät mit API 23 oder höher; für die Freigabe zusätzlich ein Gerät mit API 33+ und möglichst API 34–36.
- Bluetooth-Headset oder Motorrad-Intercom mit AVRCP-Medientasten.
- Lokale Audiodateien in einem über den System-Dateiauswahldialog freigegebenen Ordner.
- Eine HTTPS-Radiostation; optional eine HTTP-Station für die separate Warnungsprüfung.
- Optional zweite Audio-App für reproduzierbare Audio-Focus-Konflikte.

## Testfälle und Akzeptanzkriterien

| ID | Szenario | Schritte | Erwartetes Ergebnis |
|---|---|---|---|
| MS-01 | Bluetooth-Tasten bei ausgeschaltetem Display | Lokalen Titel starten, Display ausschalten, Headset-Tasten Play/Pause, Next und Previous verwenden. | Alle unterstützten Tasten steuern die aktive MediaSession; Wiedergabe bleibt bei Display-aus stabil. |
| MS-02 | Steuerung nach Wechsel Musik → Radio | Musik starten, Radio öffnen und Station starten, Radio-Aktivität schließen, Display ausschalten, Headset-Tasten verwenden. | Radio bleibt die aktive Queue; Tasten steuern Radio und starten nicht versehentlich den vorherigen lokalen Titel. |
| MS-03 | Steuerung nach Wechsel Radio → Musik | Radio starten, Musikplayer öffnen, lokalen Titel auswählen, Player schließen, Display ausschalten, Headset-Tasten verwenden. | Lokale Musik bleibt aktiv und wird über Bluetooth gesteuert. |
| MS-04 | Bewusste Pause vor Verbindungsabbruch | Wiedergabe manuell pausieren, Bluetooth-Headset trennen, erneut verbinden. | Wiedergabe bleibt pausiert; keine selbsttätige Fortsetzung allein durch Wiederverbindung. |
| MS-05 | Headset-/Audioausgabe getrennt während Wiedergabe | Wiedergabe starten und aktive Audioausgabe trennen bzw. Route wechseln. | Bei Android-`AUDIO_BECOMING_NOISY` wird pausiert; keine unerwartete Ausgabe über den Gerätelautsprecher. |
| MS-06 | Kurzzeitiger Audio-Focus-Verlust | Wiedergabe starten, eine zweite App mit kurzzeitigem Audio-Focus (z. B. Navigationsansage) auslösen und beenden. | ExoPlayer verhält sich gemäß Audio-Focus: Ducking oder temporäre Pause je nach Fokusart; nach Fokus-Rückgabe nur dann Fortsetzung, wenn zuvor tatsächlich Wiedergabe aktiv war. |
| MS-07 | Dauerhafter Audio-Focus-Verlust / Telefonanruf | Musik starten, Anruf simulieren bzw. echten Anruf annehmen und beenden. | Keine Überlagerung während des Anrufs; nachher keine Fortsetzung, wenn die Wiedergabe zuvor manuell pausiert wurde. |
| MS-08 | Hintergrund nach UI-Schließen | Musik starten, Player und Radio-Aktivität schließen bzw. zum Dashboard zurückkehren, Display aus. | Foreground-MediaSession-Service hält die aktive Wiedergabe; UI-Schließen beendet nicht ungewollt den Stream. |
| MS-09 | Wechsel der Queue bei bestehender Session | Radio starten, danach im Musikplayer einen lokalen Titel auswählen und umgekehrt. | Die neue Auswahl ersetzt die gemeinsame Queue vollständig; keine vermischten oder alten Queue-Einträge. |
| MS-10 | Wiederöffnung der Player-Oberfläche | Wiedergabe starten, Aktivität verlassen, später wieder öffnen. | Anzeige übernimmt den tatsächlichen MediaSession-Zustand; es wird nicht allein durch Öffnen erneut Play ausgelöst. |
| MS-11 | Eingehende Bluetooth-Mediensteuerung nach Prozess-Neustart | App-Prozess beenden, dann Media-Button aus Headset/System auslösen. | Android darf den Service über den Media-Button-Pfad starten; Verhalten und FGS-Beschränkungen auf API 26+ und API 34+ gesondert notieren. |
| MS-12 | Radio-Stream-Abbruch | HTTPS-Station starten, Netzwerk kurz unterbrechen und wiederherstellen. | Player zeigt einen nachvollziehbaren Fehler-/Wiederherstellungszustand; kein unerwarteter Wechsel auf lokale Queue. |

## Durchführung / Ergebnisprotokoll

Für jeden Fall erfassen:

- Datum/Uhrzeit:
- APK-Quell-Commit:
- APK-SHA-256:
- Gerät / Android-Version / API-Level:
- Headset-/Intercom-Modell und Firmware:
- Media-Typ (lokale Datei / HTTPS-Radio):
- Schritte und tatsächliches Ergebnis:
- Logcat-Auszug (falls Fehler):
- Ergebnis: PASS / FAIL / BLOCKED / NOT RUN

## Freigabekriterien

- MS-01 bis MS-10 müssen auf mindestens einem realen Android-Gerät mit Motorrad-Headset/Intercom bestanden sein.
- MS-01, MS-04, MS-06, MS-07 und MS-08 zusätzlich auf einem zweiten Android/API-Level prüfen, möglichst API 34+.
- Kein Test darf eine manuell pausierte Wiedergabe selbsttätig starten.
- Keine neue Auto-Resume-Logik ergänzen, solange diese Tests nicht belegen, dass die Media3-Standardsteuerung einen konkreten reproduzierbaren Fehler hat.
- Emulator-Tests sind ergänzend; sie ersetzen nicht die Prüfung realer Bluetooth-AVRCP-/Intercom-Hardware.

## Aktueller Status

- Statische Code-/Manifestprüfung: durchgeführt; siehe `prototype/TEST-STATUS.md`.
- Automatisierte Media3-/Audio-Focus-Tests: noch nicht implementiert.
- Reale Headset-/Intercom-Prüfung: NOT RUN.
- Neuer APK-Build nach den jüngsten Quelländerungen: nicht vorhanden; APK #77 bleibt der letzte nachgewiesen erfolgreiche Build.
