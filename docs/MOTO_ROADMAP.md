# Moto headUnit – Produkt- und Architekturplan

Stand: 21. Dezember 2026  
Repository: [andreasneu17/moto-headunit](https://github.com/andreasneu17/moto-headunit)  
Upstream: [andreknieriem/open-headunit](https://github.com/andreknieriem/open-headunit)

## 1. Ausgangslage – geprüfter Bestand

Der Fork wurde am 20. Dezember 2026 angelegt. Sein `main`-Branch steht aktuell auf demselben Commit wie `andreknieriem/open-headunit:main`:

- `9b676f57f10c840322d4ac243527b1fb26e1dd65`
- Das Repository ist Kotlin-basiert und verwendet AGPL-3.0.
- `moto-integration` ist der Repository-Default und dient der Google-AI-Studio-Zwei-Wege-Synchronisation. `moto-development` ist der kanonische Produktentwicklungs- und APK-Branch. `main` bleibt unangetastet.
- Das Original hat bereits eine umfangreiche Start-/Einstellungsoberfläche, Android-Auto- und experimentelle CarPlay-Unterstützung, Bluetooth-/Audioverarbeitung, ein Tasten-Mapping und Tag-/Nachtanpassungen.

Wichtige vorhandene Anknüpfungspunkte:

- `HomeFragment.kt`: Datum, Uhrzeit und eine optionale GPS-Geschwindigkeitsanzeige. Die Anzeige liest bereits GPS-Fixes über `LocationManager.GPS_PROVIDER`; es gibt aber noch keinen persistenten Fahrtstrecken- oder Fahrtzeit-Zähler.
- `CustomizationFragment.kt`, `AppThemeManager.kt` und `Settings.kt`: vorhandene Farb-, Hintergrund-, Tag-/Nacht- und Oberflächenoptionen.
- `KeymapFragment.kt` und `MainActivity.dispatchKeyEvent()`: physische Tasten können erkannt und bereits vorhandenen Aktionen zugeordnet werden.
- `BluetoothDevicePicker.kt` und `BluetoothHelper.kt`: vorhandene Bluetooth-Geräteerkennung und Auswahl, derzeit nicht als vollständiger Helm-Headset-Manager.
- `SettingsFragment.kt`: die Einstellungen sind kategorisiert und lassen sich um eine Kategorie „Motorrad“ ergänzen.
- `app/build.gradle.kts`: vorhandene Gradle-Produktdimension `distribution` mit GitHub- und Play-Store-Builds; der GitHub-Build hat derzeit minSdk 16, der Play-Store-Build minSdk 21.

Die konkrete Codebasis sollte bei jeder Upstream-Aktualisierung erneut geprüft werden. Der Plan ist eine Architekturentscheidung, kein Versprechen, dass alle Integrationspunkte ohne Anpassung an künftige Originalversionen unverändert bleiben.

## 2. Empfohlene Organisations- und Upstream-Strategie

### Branch-Modell

`main` bleibt unangetastet. `moto-integration` ist der AI-Studio-Synchronisationszweig; die aktive Produktentwicklung, Integration und installierbaren APKs liegen auf `moto-development`. Die Zweige sind derzeit deutlich divergiert und enthalten unterschiedliche Commits. Änderungen aus AI Studio dürfen deshalb nur gezielt und nach Sichtprüfung übertragen werden; kein pauschaler Merge.

Ablauf:

1. Upstream-Änderungen nach `main` übernehmen (vorzugsweise Fast-Forward, sofern möglich).
2. Upstream-Änderungen nur nach gesonderter Prüfung übernehmen; `main` nicht automatisch verändern.
3. Neue Produktfunktionen auf `moto-development` oder kurzen Feature-Branches entwickeln und dort gezielt integrieren.
4. APKs/Release-Kandidaten aus der geprüften Moto-Buildvariante erzeugen.
5. Allgemein nützliche, nicht motorradspezifische Fehlerkorrekturen möglichst zusätzlich als Pull Request an das Originalprojekt zurückgeben.

Damit bleiben Upstream-Synchronisierung und Moto-Produktentwicklung getrennt. Es wird nicht versucht, den gesamten Originalcode in einen eigenen Neuaufbau zu kopieren.

### Code-Aufteilung

Bevorzugtes Ziel:

- Bestehende Android-Auto-/CarPlay-, USB-, WLAN-, Native-AA-, Bluetooth- und Decoder-Kernlogik im Original belassen.
- Moto-spezifische Funktionen unter einem eigenen Package-Namensraum entwickeln, beispielsweise:
  - `moto.dashboard`
  - `moto.trip`
  - `moto.media`
  - `moto.radio`
  - `moto.bluetooth`
  - `moto.settings`
  - `moto.theme`
- Neue Moto-Layouts, Icons und Texte in eigenen Ressourcen halten.
- In bestehenden Originaldateien nur wenige, klar dokumentierte Integrationspunkte ändern (Einstieg/Navigation, Einstellungen, Manifest/Build-Konfiguration, gegebenenfalls Tastenweiterleitung).
- Keine umfangreichen Kopien von `HomeFragment`, `MainActivity`, Bluetooth- oder Audio-Kernklassen anlegen.

### Eigene Buildvariante

Erster Umsetzungsschritt: Die vorhandene Gradle-Flavor-Dimension `distribution` wurde bewusst beibehalten, damit die Aufgaben `assembleGithubDebug` und `assemblePlaystoreDebug` des Originals unverändert bleiben. Eine zusätzliche Flavor `moto` erzeugt `assembleMotoDebug`; sie erhält `applicationIdSuffix = ".moto"`, `versionNameSuffix = "-moto"` und `minSdk = 23`. Die vorhandenen GitHub- und Play-Store-Flavors bleiben mit ihren bisherigen Mindestversionen erhalten. Ein BuildConfig-Flag `MOTO_EDITION` kennzeichnet die Edition.

Das ist eine pragmatische erste Trennung in einem einzigen APK-/Build-Modul. Falls später separate Moto-GitHub- und Moto-Play-Store-Ausgaben nötig werden, kann eine zweite Flavor-Dimension `edition` ergänzt werden. Die Umstellung sollte erst erfolgen, wenn die Auswirkungen auf sämtliche CI-/Release-Aufgaben bekannt sind.

## 3. Dashboard vor Android Auto

**Erste Umsetzung vorhanden:** `app/src/moto/java/com/andrerinas/openheadunit/moto/dashboard/MotoDashboardActivity.kt` stellt einen eigenen Launcher für die Moto-Edition bereit. Der Moto-Manifest-Overlay entfernt den Launcher-Filter der normalen `MainActivity` nur in dieser Flavor; die ursprüngliche Aktivität bleibt für Android-Auto-Verbindungen und Navigation registriert. Die Cockpit-Schaltfläche übergibt `EXTRA_MOTO_START_CONNECTION` an `MainActivity`. Diese verwendet anschließend die bestehende Auswahl und Startlogik in `HomeFragment`, statt USB/WLAN/Self Mode doppelt zu implementieren.

Das Cockpit zeigt Live-GPS-Geschwindigkeit, Uhrzeit, persistente Fahrtstrecke und Fahrtzeit sowie große Einstiege in lokalen Musikplayer, Internetradio und Helm-Headset-Verwaltung. Die persistente Fahrtmessung läuft in einem separaten Location-Foreground-Service, auch wenn Android Auto das Cockpit überdeckt. Der Cockpit-Tacho selbst nutzt während einer aktiven Fahrt den gespeicherten GPS-Wert des Dienstes.

Die geplante vollständige Moto-Ansicht bleibt eine große und klar strukturierte Dashboard-Ansicht als Start-/Rückkehrfläche, solange keine Projektion angezeigt wird.

Anordnung (konfigurierbar, zunächst Querformat):

- Großer GPS-Tacho als primäres Element.
- Tageskilometer und optional Gesamtkilometer.
- Fahrtdauer seit Fahrtbeginn sowie Zeit seit letztem Reset.
- Uhrzeit und GPS-Status/Genauigkeit.
- Ein kompakter Player mit Titel, Interpret, Wiedergabe/Pause und vor/zurück.
- Ein gut sichtbarer Helm-Headset-Status mit Verbindungsaktion.
- Eine große Schaltfläche „Android Auto starten“; die vorhandene Projektions- und Verbindungslogik bleibt dafür zuständig.

Das Dashboard wird als eigener Screen/Fragment und nicht als weiterer großer Block in der bereits umfangreichen `HomeFragment.kt` umgesetzt. Die Moto-Edition kann diesen Screen als Standardziel verwenden; die normale Edition behält den bisherigen Startbildschirm. Der Start-/Zurückweg, einschließlich des bestehenden `MainActivity`-Launcherfilters und des optionalen `CarLauncherAlias`, muss im konkreten Implementierungsschritt getestet werden, damit es keine zweite App-Launcher-Icon oder einen defekten HOME-Start gibt.

## 4. GPS-Tacho und Fahrtzähler

### Anzeigen und Einheiten

- Geschwindigkeit: km/h, mph oder kn.
- Strecke: km, mi oder nautische Meilen (NM).
- Unabhängige Auswahl von Geschwindigkeits- und Streckeneinheit.
- Fahrtzeit seit Start, gestoppte/pausierte Zeit und Zeit seit letztem Reset.
- Tages-/Tripzähler, optional persistenter Gesamtkilometerzähler.
- Manuelle Fahrt starten, pausieren, fortsetzen und zurücksetzen.
- Optional automatische Fahrt-Erkennung über ein konfigurierbares Bewegungslimit.

### Technische Umsetzung

Ein eigener `TripTrackingService` verwaltet die Fahrt unabhängig vom sichtbaren Fragment. So gehen Messung und Timer nicht verloren, wenn Android Auto die Oberfläche überdeckt. Für eine aktivierte Fahrt wird ein Location-Foreground-Service mit sichtbarer Benachrichtigung verwendet. Der Start erfolgt bewusst aus einer sichtbaren Nutzeraktion heraus. Die Berechtigung und das Verhalten bei Android-Versionen mit strengeren Hintergrundregeln werden pro Version geprüft; eine pauschale dauerhafte Hintergrund-Ortungsberechtigung soll nicht angefordert werden.

Strecke darf nicht einfach aus der Summe beliebiger GPS-Punkte berechnet werden. Es braucht Plausibilitätsfilter für Genauigkeit, Zeitabstand, unrealistische Positionssprünge und GPS-Aussetzer. Stillstandsrauschen darf keinen relevanten Kilometerzuwachs erzeugen. Zeitmessung basiert auf einer monotonen Laufzeituhr (z. B. elapsed realtime), nicht allein auf der verstellbaren Geräteuhr. Fahrtzustand und Zähler werden lokal gespeichert.

Der Fallback-Bootmarker für Geräte ohne verfügbaren System-Bootzähler vergleicht gespeicherte und aktuelle Boot-Epoche jetzt mit überlaufsicherer Subtraktion; fehlende, nicht positive oder arithmetisch überlaufende Marker werden als nicht übereinstimmend behandelt. Regressionstests decken Toleranzgrenzen und Long-Überläufe ab.

Die Fahrtaufzeichnung validiert vor der Übernahme eines GPS-Fixes außerdem endliche Koordinaten innerhalb der geografischen Breiten- und Längengradgrenzen, damit auch die Geschwindigkeitsanzeige keine Messung aus einem fehlerhaften Positionsfix übernimmt. Sowohl Hintergrunddienst als auch sichtbares Dashboard übergeben die tatsächlichen Koordinaten an dieselbe zentrale Fix-Prüfung; die Koordinatenparameter sind verpflichtend, damit neue Aufrufer die Validierung nicht versehentlich über Standardwerte umgehen. Sie prüft zusätzlich den monotonen Zeitstempel jedes GPS-Fixes: Messpunkte mit mehr als 15 Sekunden Verzögerung, unplausibler Zukunftszeit, fehlender/ungültiger Genauigkeit oder mehr als 35 m Genauigkeitsradius werden verworfen. Nach einem verworfenen Fix wird die vorherige Streckenreferenz gelöscht, damit der nächste gültige Punkt keine GPS-Lücke überbrückt. Der Hintergrunddienst invalidiert bei einem verworfenen Fix außerdem sofort den gespeicherten Live-Geschwindigkeitswert, statt den letzten gültigen Wert bis zum regulären 10-Sekunden-Timeout weiterzureichen. Die Grenzwerte sind in `MotoTripLocationPolicy` zentralisiert und durch Unit-Tests abgesichert. Dieselbe Frische- und Genauigkeitsprüfung schützt auch den sichtbaren Dashboard-Tacho vor verspätet eintreffenden GPS-Messpunkten. Die Momentangeschwindigkeit wird außerdem zentral gefiltert: negative, nicht endliche oder über 100 m/s liegende Werte werden nicht angezeigt/gespeichert; Dashboard und Fahrtzähler teilen sich dafür `MotoTripSpeedPolicy`. Wenn Android ab API 26 zusätzlich eine Geschwindigkeitsgenauigkeit liefert, werden Werte mit mehr als 5 m/s Unsicherheit verworfen; Geräte ohne dieses optionale Feld bleiben kompatibel. Die Ablaufzeit eines gespeicherten Tachowerts richtet sich nach dem tatsächlichen monotonen Messzeitpunkt des GPS-Fixes und nicht nach dem späteren Callback-Eingang.

Wichtig: Ein GPS-Tacho kann unter Tunneln, in Häuserschluchten oder bei schwachem Empfang verzögert reagieren. Er ist eine zusätzliche Informationsanzeige und kein Ersatz für einen zugelassenen, fahrzeugintegrierten Geschwindigkeitsmesser.

## 5. Musikplayer und Audioarchitektur

### Lokale Musik

- Auswahl einzelner Dateien oder eines Musikordners auf internem Speicher oder SD-Karte über den Android Storage Access Framework Dateiauswahldialog.
- Persistente Leseberechtigung für ausgewählte Ordner.
- Bei einer neuen Ordnerauswahl wird die Berechtigung des vorherigen Ordners erst freigegeben, wenn neue SAF-Berechtigung und Auswahl dauerhaft gespeichert sind. Beim Löschen wird zuerst die Auswahl entfernt; schlägt das Speichern fehl, bleibt der bisherige Zugriff erhalten.
- Asynchrone Medienbibliotheks-Scans werden bei einem neueren Scan oder beim Verlassen des Screens invalidiert; verspätete Ergebnisse dürfen keine neuere Ordnerauswahl überschreiben.
- Bibliothek mit Interpret, Album, Titel, Playlists, Zufallswiedergabe und Wiederholung.
- Unterstützung gängiger Formate wie MP3, AAC/M4A, FLAC, WAV, Ogg Vorbis und Opus, soweit der verwendete Decoder und das Zielgerät das jeweilige Format unterstützen.
- Optional externe Decoder nur dann ergänzen, wenn reale Testdateien auf Zielgeräten dies erforderlich machen.

### Player-Engine

Empfehlung: AndroidX Media3 ExoPlayer mit `MediaSessionService` bzw. `MediaLibraryService`.

Vorteile:
- Einheitliche Wiedergabe lokaler Dateien und Netzwerkstreams.
- Playlist- und Metadatenverwaltung.
- Medien-Session für Systemoberfläche und externe Steuergeräte.
- Empfang von Play/Pause/Next/Previous über Bluetooth-Headsets und andere Media-Buttons.
- Wiedergabe kann vom Dashboard getrennt im Service weiterlaufen, wenn Android Auto gestartet wird. Die Player- und Radio-Aktivitäten verwerfen außerdem verspätete MediaController-Callbacks, wenn die zugehörige Session-Anfrage bereits beim Verlassen des Screens freigegeben oder durch eine neuere ersetzt wurde.

Die Audio-Fokus- und Lautstärkeübergabe muss mit der bestehenden Open-Headunit-Audioverarbeitung getestet werden. Naviansagen und Systemtöne sollen den Player sinnvoll absenken können; das Starten des Moto-Players darf nicht ungewollt die vorhandene Android-Auto-Audioausgabe stummschalten oder übernehmen.

Die Media3-Abhängigkeiten werden nur in der Moto-Edition eingebunden, damit die bisherige Mindestversion des Standard-Builds nicht angehoben werden muss. Die Moto-Abhängigkeiten für ExoPlayer, HLS und Session sind auf Media3 1.11.2 angehoben; diese Patchversion behebt unter anderem einen Audio-Offload-Zeitstempelfehler bei aufeinanderfolgenden Titeln. Die Aktualisierung ist noch nicht kompiliert oder auf Zielhardware geprüft.

## 6. Internetradio: Radio Browser

Empfohlener Katalog: [Radio Browser](https://www.radio-browser.info/) und seine [öffentliche API](https://docs.radio-browser.info/).

Begründung:
- Community-gepflegtes, weltweites Verzeichnis mit Sendern, Ländern, Sprachen, Tags und Stream-URLs.
- Offene API; die Projektseite erklärt die gesammelten Metadaten als Public Domain und die Server-Software als Open Source/GPL.
- Suche und Filter nach Name, Land, Sprache, Genre/Tags, Codec und Popularität.
- Stationen und Stream-Prüfstatus werden in der Community-Datenbank gepflegt; die App muss also keine eigene globale Senderliste manuell verwalten.
- Die API-Dokumentation beschreibt mehrere föderierte Server und empfiehlt DNS-Erkennung über `all.api.radio-browser.info`, zufällige Serverauswahl und Fallback bei Ausfall.

Umsetzung:
1. Serverliste nach API-Dokumentation dynamisch ermitteln; keinen einzelnen Server als dauerhaften Endpunkt hardcodieren.
   - DNS-Servernamen werden auf eine einzelne gültige Subdomain mit begrenzter DNS-Label-Länge normalisiert; JSON-Fallback und persistierter Servercache akzeptieren ausschließlich HTTPS-Basen ohne Credentials, Port oder Zusatzpfad.
   - Antwortkörper beim Lesen auf 4 MiB begrenzen und Suchergebnisse anhand einer Anforderungs-ID schützen, damit übergroße Antworten oder verspätete parallele Suchläufe die Oberfläche nicht destabilisieren bzw. überschreiben.
   - Eine neuere Suche trennt zusätzlich die aktive HTTP-Verbindung des vorherigen Suchlaufs; Favoritenwechsel und endgültiges Schließen brechen ebenfalls ab, während ein lediglich verdeckter Screen sein Ergebnis noch im Hintergrund übernehmen darf.
2. Einen aussagekräftigen User-Agent mit App-Name und Version senden.
3. Senderlisten paginiert und bedarfsgerecht laden; nicht bei jedem Start die komplette Datenbank abrufen.
4. Favoriten, zuletzt gehört und letzte Katalogabfrage lokal zwischenspeichern.
5. Bei Netzwerkverfügbarkeit regelmäßig aktualisieren (z. B. beim Öffnen des Radio-Bereichs und zusätzlich in einem moderaten Intervall), nicht mit aggressivem Hintergrund-Polling.
6. Bei defektem Stream den nächsten API-Server bzw. eine alternative Stream-URL versuchen und den Fehler sichtbar melden.
7. Sender über die stabile `stationuuid` identifizieren, nicht über die alten, serverabhängigen numerischen IDs.
8. Eine manuelle Sender-URL und lokale Favoriten als Fallback erlauben.

Radio Browser ist ein Verzeichnis, kein Garant für die Verfügbarkeit oder Lizenzierung eines einzelnen Radiosenders. Die eigentlichen Streams werden von den jeweiligen Sendern/Betreibern ausgeliefert. Die App darf deshalb keine ständige Verfügbarkeit jedes Eintrags versprechen.

## 7. Bluetooth-Helm-Headsets und Fernbedienungen

### Helm-Headset

Im Dashboard und in den Einstellungen soll ein eigener Bereich erscheinen:

- Gekoppelte Geräte anzeigen und einen bevorzugten Helm benennen.
- Verbindungsstatus für Audio und gegebenenfalls Freisprechen überwachen.
- Taste „Verbinden / Gerät auswählen“ zum Öffnen der Android-Bluetooth-Geräteoberfläche bzw. des systemseitigen Pairing-Flows.
- Taste „Verbindung trennen“ mit nachvollziehbarer Systemweiterleitung, soweit das Gerät/Android dies öffentlich unterstützt.
- Option „Bevorzugtes Headset automatisch verwenden“: Verbindung erkennen, Status anzeigen und nach Wiederverbindung Audioausgabe sinnvoll routen.

Technische Grenze und tatsächlich genutzte APIs:
- Bis einschließlich Android 16/API 36 existiert kein allgemeiner öffentlicher App-Aufruf, der beliebige gekoppelte Headset-Profile direkt verbindet oder trennt. Moto verwendet dort bewusst die System-Bluetooth-Oberfläche und vertraut für die normale Wiederverbindung auf Android und das Headset.
- Android 17/API 37 ergänzt `BluetoothDevice.connect()` als öffentliche API für bereits gekoppelte Geräte; Moto ruft sie nur nach Nutzeraktion oder als begrenzten Wiederverbindungsversuch auf.
- Android 17/API 37 ergänzt auch `BluetoothDevice.disconnect()`, verlangt jedoch zusätzlich zu `BLUETOOTH_CONNECT` eine Companion-Device-Manager-Zuordnung oder Systemprivilegien. Moto fordert diese Zuordnung erst über den Android-Systemdialog an, wenn der Nutzer ausdrücklich trennt bzw. die automatische Wiederverbindung aktiviert.
- Ab Android 16/API 36 kann Moto mit `CompanionDeviceManager.startObservingDevicePresence()` und einem `CompanionDeviceService` im Hintergrund auf BLE-Präsenz- und Bluetooth-Verbindungsereignisse reagieren. Bei Android 17 kann die Präsenzkomponente daraufhin einen begrenzten Verbindungsversuch auslösen.
- BLE-Geräte können BLE-Reichweitenereignisse (in/out of range) liefern; Bluetooth-Classic-Geräte liefern über dieselbe Companion-Schnittstelle Verbindungs-/Trennereignisse. Classic-only-Geräte liefern damit keinen unabhängigen BLE-Reichweitenstatus; die Wiederverbindung nach einem Abbruch hängt zusätzlich vom Android-/OEM-Bluetooth-Stack und der Headset-Firmware ab. Die Funktion ist ausdrücklich best-effort, keine garantierte Dauerverbindung.
- Versteckte Profile-APIs, Root-Hacks oder nicht öffentliche Hersteller-Schnittstellen werden nicht verwendet.

### Bluetooth-Fernbedienung

- HID-Fernbedienungen mit Steuerkreuz, Enter/Zurück und Media-Tasten unterstützen.
- Standardzuordnung: Steuerkreuz navigiert/fokussiert, Mitte bestätigt, Zurück schließt/kehrt zurück, Play/Pause und Next/Previous steuern den Player.
- Vorhandenes Keymap-System um Moto-Aktionen ergänzen; Nutzer können Tasten anlernen und neu belegen.
- Media3-Medien-Session als zentralen Empfänger für Media-Buttons verwenden.
- Tastenwiederholung, Long-Press und Entprellung testen; Android-Auto-Eingaben dürfen nicht versehentlich doppelt ausgelöst werden.

## 8. Handschuhbedienung und Skins

### Bedienregeln

- Zielgröße zentraler Touch-Buttons: ungefähr 64–80 dp, deutlich größer als die übliche Mindest-Touchfläche.
- Mindestens 12 dp Abstand zwischen kritischen Bedienelementen.
- Keine kleinen Menüs, langen Listen oder präzisen Slider als primäre Fahrbedienung.
- Die wichtigsten Aktionen sind mit einem Tastendruck erreichbar.
- Touch, Steuerkreuz und Media-Buttons müssen parallel funktionieren.
- Einstellungen, Sendersuche und Dateiauswahl als Bedienhandlungen für den Stillstand behandeln.
- Querformat priorisieren, Hochformat aber nicht unbrauchbar machen.

### Vorgesehene Skins

1. **Sunlight / High Contrast:** sehr dunkler Hintergrund, weiße/helle Ziffern, kräftige Akzentfarbe, klare Konturen und keine transparenten Flächen. Für direkte Sonneneinstrahlung.
2. **Night / Amber:** dunkler Hintergrund und warme bernsteinfarbene Anzeige mit reduzierter visueller Blendung.
3. **Monochrome:** schwarz/weiß, sehr hoher Kontrast, Status nicht ausschließlich über Farbe kommunizieren.
4. **Classic Moto:** dezente Instrumentenoptik mit großem Rundtacho.

Skins verwenden eigene Design-Tokens und betreffen primär Moto-Dashboard und Player. Die vorhandenen Open-Headunit-Tag-/Nachtmodi bleiben bestehen. Eine automatische Umschaltung kann vorhandenen Sensor-/Zeitinformationen folgen; die App soll die Displayhelligkeit nicht ungefragt auf Maximum zwingen.

## 9. Moto-Einstellungen

Neue Kategorie „Motorrad“ im vorhandenen Einstellungsmenü, gegliedert in:

- Dashboard: Startbildschirm, Layout, Quer-/Hochformat, automatische Anzeige.
- Tacho & Fahrt: Einheiten, GPS-Qualität, automatische Fahrt-Erkennung, Start/Stop/Reset, Zähler.
- Musik: Ordner/SD-Karte, Bibliothek, Wiedergabeverhalten, Resume.
- Internetradio: Radio Browser, Land/Sprache/Tags, Favoriten, Aktualisierung, Stream-Fallback.
- Helm-Headset: bevorzugtes Gerät, Status, Pairing, automatische Wiederverbindung (best-effort), Audioausgabe.
- Fernbedienung: Geräte-/Tastenerkennung, Zuordnung, Testseite.
- Oberfläche: Skin, Sonnenlichtmodus, Nachtmodus, Button-Größe, Abstände und Orientierung.
- Datenschutz: lokale Speicherung und Ortungs-/Benachrichtigungshinweise.

Einstellungen sollen einzeln deaktivierbar sein; wer nur Android Auto nutzen möchte, muss den Motorrad-Player oder die GPS-Fahrtaufzeichnung nicht aktivieren.

## 10. Weitere sinnvolle Motorradfunktionen – optionale spätere Ausbaustufen

- Regen-/Nässe-Modus mit besonders reduzierter Bedienkomplexität.
- Helligkeits- und Kontrastprofile je Display.
- Schnellzugriff auf zuletzt verwendete Navigations-App.
- Kompakte Statusanzeige für GPS-Empfang, Headset, WLAN und Telefonprojektion.
- Offline-Favoriten und zuletzt gehörte Sender.
- Import/Export der Moto-Einstellungen und Favoriten.
- Optional später: GPX-Aufzeichnung/Export, sofern dies ausdrücklich aktiviert wird.
- Optionale Startsequenz für Zündung/ACC, soweit das jeweilige Gerät ein verlässliches Power-Signal liefert.

## 11. Umsetzung in Etappen

### Phase 0 – Grundlage und Build-Trennung
- [x] `moto-development` als separaten Entwicklungszweig angelegt.
- [x] Moto-Produktvariante mit eigener App-ID und minSdk 23 ergänzt.
- [x] Eigenes Moto-Manifest mit Cockpit-Launcher ergänzt; MainActivity bleibt Verbindungs-/Navigationsziel.
- [x] Startauftrag aus dem Cockpit an die bestehende Verbindungsauswahl weitergereicht.
- [x] Basisdokumentation und Build-Befehl ergänzt.
- [ ] Standard- und Moto-Varianten lokal mit Gradle bauen und Manifest-Mergergebnis prüfen.
- [x] Persistenten Trip-Store, GPS-Tracking-Foreground-Service, Start/Pause/Reset und Dashboard-Anzeigen ergänzt.
- [x] GPS-Distanzfilter und gezielte Unit-Tests für Sprünge, Genauigkeit, Bewegungslücken und Stillstandsrauschen ergänzt.
- [ ] Fahrtzähler auf echter Headunit inkl. Android-Auto-Wechsel, Doze/Standby und GPS-Ausfällen praktisch testen.

Die Hintergrundzeit basiert auf `elapsedRealtime`; der Location-Foreground-Service verwendet `START_STICKY` und periodische Checkpoints. Der aktive Trip-Store speichert auch den GPS-Providerstatus; bei deaktiviertem GPS wird der gecachte Geschwindigkeitswert sofort verworfen und das Cockpit zeigt den Zustand unmittelbar an. Ein künstlicher Handler-Heartbeat-Timeout wurde bewusst entfernt, da Handler während tiefem Geräteschlaf verzögert werden können und sonst eine längere Fahrt fälschlich pausiert würde. Ein tatsächlicher Geräteneustart wird separat erkannt.
- [ ] Moto-Launcher, Android-Auto-Start und Rückkehr auf echter Headunit testen.

CI wurde für diese erste Etappe bewusst nicht ausgelöst oder um eine zusätzliche Build-Matrix erweitert, um Actions-Kontingent und unnötige Builds zu vermeiden. Die tatsächliche Gradle-Kompilierung ist daher noch nicht bestätigt. Die reinen Kotlin-GPS-Policies wurden separat mit `kotlinc` kompiliert und über Grenzwert-Assertions geprüft; das ersetzt weder den Android-Gradle-Build noch die Ausführung der Android-Unit-Test-Suite.

### Phase 1 – Dashboard und Fahrtmessung
- [x] Eigenes Dashboard mit großen Bedienelementen (Grundgerüst).
- [x] GPS-Tacho in km/h. Der Dashboard-Listener bleibt auch bei deaktiviertem GPS registriert und aktualisiert Status/Tacho bei Provider-Ein- und Ausschalten ohne Neustart der Activity.
- [x] Live-GPS-Tacho zeigt nur Geschwindigkeitswerte bei ausreichender Positionsgenauigkeit (max. 35 m), frischem monotonem GPS-Zeitstempel (max. 15 s) und plausibler Geschwindigkeit (max. 360 km/h); falls verfügbar, wird auch die Geschwindigkeitsgenauigkeit (max. 5 m/s Unsicherheit) geprüft. Fehlende oder unplausible Messwerte werden als nicht verfügbar angezeigt.
- [x] Trip-Tracking-Service mit persistenter Tripstrecke und Tripzeit plus kumuliertem Gesamtkilometerzähler und Gesamtfahrzeit; Reset setzt nur die Tripwerte zurück.
- [x] Kumulative Zähler migrieren vorhandene Tripwerte bei einem Upgrade; laufende Gesamtzeit bleibt auch bei Reset und periodischen Checkpoints korrekt.
- [x] Reine Zeitberechnung für Snapshot, Pause, Reset und Checkpoint mit Unit-Tests abgesichert.
- [x] Filtertests für GPS-Sprünge, Genauigkeit, Bewegungslücken und Stillstandsrauschen.
- [x] Umschaltung km/h, mph und kn sowie km, mi und NM in der bestehenden Settings-Oberfläche; deutsche und englische Texte.
- [x] Gesamtkilometer und kumulierte Fahrzeit zusätzlich zu den Werten seit letztem Reset anzeigen; alte Tripdaten beim Upgrade als Startwert übernehmen.
- [ ] Realgeräte-Tests für Android-Auto-Wechsel, Doze, längere GPS-Ausfälle und Prozessneustarts.

### Phase 2 – Musikplayer und Fernbedienung
- [x] Moto-only Media3 ExoPlayer-/MediaSessionService mit eigenem Hintergrund-Wiedergabedienst ergänzt.
- [x] SAF-Ordnerwahl mit dauerhaftem Lesezugriff für internen Speicher und SD-Karte; bei Ordnerwechsel wird die alte Berechtigung erst nach erfolgreicher Übernahme freigegeben.
- [x] Lokale Audio-Dateien scannen (MP3, M4A/AAC, FLAC, WAV, Ogg/Opus und weitere gängige Container; Decoder-Unterstützung hängt vom Android-Gerät ab).
- [x] Verspätete Bibliotheks-Scans bei einer neueren Ordnerauswahl invalidieren; ein weiterhin lebender, nur verdeckter Player-Screen darf den aktuellen Scan im Hintergrund übernehmen. Ein ersetzter Scan wird zusätzlich per Thread-Interrupt kooperativ abgebrochen; Verzeichnisdurchlauf und Metadatenextraktion prüfen den Abbruchstatus. Beim Zurückkehren wird kein zweiter Scan gestartet, solange der vorhandene Scan noch läuft.
- [x] Verzeichnisdurchlauf vor dem globalen 2.000-Titel-Limit pro Ordner alphabetisch sortieren; SAF-Provider liefern keine garantierte Dateireihenfolge, die begrenzte Bibliothek bleibt dadurch bei wiederholten Scans stabil.
- [x] Verspätete Media3-Controller-Callbacks nach Freigabe/Ersetzen der zugehörigen Session-Anfrage verwerfen.
- [x] Bei erfolgreicher Auswahl eines leeren neuen Musikordners die alte Player-Queue löschen; bei Lese-/Scanfehlern die bisherige Queue erhalten.
- [x] Eigenständige, handschuhfreundliche Player-Ansicht mit Quer-/Hochformat, Titelliste, Play/Pause, Titelwechsel, Zufallswiedergabe und Wiederholung (Titel/Alle).
- [x] MediaSession als Steuerweg für Standard-Bluetooth-Medientasten und Android-Systemsteuerung.
- [x] Media3-Wiedergabe verwendet im Moto-Foreground-Service ausdrücklich `C.WAKE_MODE_LOCAL`; ExoPlayer verwaltet damit den CPU-Wake-Lock während aktiver Wiedergabe/Buffering bei ausgeschaltetem Display. Media3 1.9+ nutzt diesen Modus bereits standardmäßig; die explizite Angabe dokumentiert und fixiert die gewünschte Policy für künftige Upgrades, statt einen zuvor fehlenden Wake-Lock zu behaupten. Die bestehende `WAKE_LOCK`-Berechtigung und der `MediaSessionService` sind vorhanden; reale Doze-/Headunit-Dauerprüfung steht noch aus.
- [x] Steuerkreuz links/rechts im Player auf vorherigen/nächsten Titel abbilden; hoch/runter und Mitte für Fokus-/Tastenbedienung belassen.
- [x] Zufallswiedergabe und Wiederholmodi (aus/Titel/Alle) über Media3 aktivieren.
- [ ] Wiedergabe auf realen Headunits/SD-Karten mit unterschiedlichen Providern und Codecs testen.
- [ ] Audio-Fokus gemeinsam mit Android Auto sowie Lautstärke-/Ansagen-Ducking testen.
- [ ] Bibliothek um Künstler/Album-Metadaten, Sortierung, Favoriten und gespeicherte Playlists erweitern.
- [x] Lokalen Musikscan gegen M3U/M3U8-, PLS-, XSPF- und CUE-Playlistdateien absichern, auch wenn Storage-Provider diese irrtümlich als `audio/*` melden.

### Phase 3 – Internetradio
- [x] Radio-Browser-Servererkennung über DNS-Reverse-Lookup und dokumentierte JSON-Serverliste; HTTPS-Round-Robin als Rückfall.
- [x] Sender-Suche nach Name, Land, Sprache und Genre/Tag; Top-Sender und Favoritenansicht.
- [x] Radio-Antwortkörper beim Einlesen auf 4 MiB begrenzen und überholte Suchantworten bei einer neueren Suche oder beim Favoritenwechsel verwerfen; die aktive HTTP-Verbindung wird dabei abgebrochen. Beim endgültigen Beenden des Radioscreens wird ebenfalls abgebrochen, während eine nur verdeckte Activity eine gültige Suche noch abschließen und cachen darf.
- [x] Favoriten dauerhaft lokal speichern; Suchergebnisse pro Filterkombination bis zu sieben Tage offline zwischenspeichern (mit begrenzter Cache-Größe).
- [x] Radio Browser Click-Count nach erfolgreichem Stream-Start melden.
- [x] Wiedergabe über denselben Media3-Player mit HLS-Erkennung; HTTP-Streams werden vor Wiedergabe als unverschlüsselt gekennzeichnet.
- [x] Media3-HTTP-Quelle setzt `allowCrossProtocolRedirects = false` ausdrücklich; das entspricht dem sicheren Media3-Standard und hält die Richtlinie im Moto-Service sichtbar. HTTP-only-Sender bleiben nur nach expliziter Bestätigung abspielbar.
- [x] HTTPS-Sender der aktuellen Treffer-/Favoritenliste bilden eine MediaSession-Warteschlange für Vor/Zurück; HTTP-Sender bleiben isoliert, damit kein unverschlüsselter Stream ohne Bestätigung automatisch gestartet wird.
- [x] Steuerkreuz links/rechts schaltet im Radio zum vorherigen/nächsten Sender; Suchfeld-Pfeiltasten bleiben für die Cursorbewegung verfügbar.
- [x] Senderliste bei geöffneter Radio-Ansicht im 30-Minuten-Abstand aktualisieren und bei erneutem `onStart` frisch suchen, sofern kein aktueller Abruf läuft; eine beim kurzzeitigen Verlassen aktive Suche darf fertig werden. Favoriten bleiben bei aktivem Favoritenmodus lokal erhalten.
- [ ] Ausfall-/Fallbackverhalten und Netzwerkausfälle auf realen Mobilfunknetzen testen.
- [ ] Stream-Codec-Wechsel, HLS, HTTP-Weiterleitungen und längere Wiedergabe auf realer Headunit testen.

### Phase 4 – Helm-Headset
- [x] Eigene handschuhfreundliche Headset-Verwaltung im Moto-Cockpit; gekoppelte Geräte, Gerätenamen und Verbindungsstatus anzeigen.
- [x] Bevorzugtes Helm-/Intercom-Gerät lokal speichern.
- [x] Auf Android 16/API 36 BLE-Präsenzerkennung als eigene Option anbieten; auf Android 17/API 37 dieselbe Option zusätzlich für best-effort-Direktverbindung/Wiederverbindung verwenden. Die Beschriftung unterscheidet Präsenzüberwachung von automatischer Verbindung. Die globale Einstellungsoption wird auf älteren Android-Versionen ausgeblendet, da die Companion-Präsenz-API dort nicht verfügbar ist.
- [x] Das Deaktivieren der gemeinsamen Wiederverbindungsoption stoppt die Android-Companion-Presence-Beobachtung direkt aus den Haupteinstellungen; bei einem Systemfehler bleibt der gespeicherte Gerätebezug für einen späteren Cleanup erhalten.
- [x] Gemeinsame Einstellungen rufen `stopObservingDevicePresence()` erst ab API 36 auf; Android 13–15 vermeiden dadurch einen Aufruf einer noch nicht verfügbaren Framework-Methode.
- [x] Beim erneuten Aktivieren wird eine gespeicherte Geräteadresse nur dann als bereits beobachtet behandelt, wenn auch das lokale Beobachtungs-Flag aktiv ist; nach einem best-effort-Cleanup kann die Presence-Beobachtung dadurch wieder sauber gestartet werden.
- [x] Bluetooth-Berechtigung ab Android 12 zur Laufzeit anfordern.
- [x] Android-System-Bluetooth-Einstellungen als versionsübergreifenden Pairing-/Fallback-Pfad einbinden.
- [x] Android 17/API 37: öffentliche `BluetoothDevice.connect()`-Funktion per Laufzeitprüfung integrieren; zuvor muss das bevorzugte Gerät durch den Nutzer über Companion Device Manager zugeordnet sein.
- [x] Android 17/API 37: direkte `disconnect()`-Funktion nach nutzerbestätigter Companion-Device-Zuordnung integrieren; die Android-API verlangt diese Zuordnung oder Systemprivilegien.
- [x] Optionalen automatischen Wiederverbindungsversuch für das zuvor bevorzugte Headset auf Android 17+ ergänzen; Cooldown verhindert schnelle Wiederholschleifen.
- [x] Den 30-Sekunden-Cooldown und die Android-17-API-Schranke in eine gemeinsame, getestete Policy verlagern; der Hintergrunddienst und der Headset-Manager verwenden dieselben Regeln.
- [x] Auch der Vordergrund-Headset-Manager speichert einen automatischen Verbindungsversuch vor dem Android-API-Aufruf, sodass abgelehnte/fehlerhafte Aufrufe die gemeinsame 30-Sekunden-Sperre einhalten.
- [x] Companion-Device-Presence-Service für Hintergrundereignisse (BLE-Reichweitenwechsel sowie Bluetooth-Verbindungs-/Trennereignisse) ergänzen; App-Prozess muss dabei nicht dauerhaft im Vordergrund bleiben.
- [x] BLE-Reichweitenstatus auf API 36/37 lokal speichern und im Dashboard als „Headset in Reichweite“ anzeigen; direkte Verbindungsversuche bleiben auf API 37+ begrenzt. Der gespeicherte Status wird anhand des monotonen Zeitstempels und Android-Boot-Zählers gegen alte Werte nach Neustarts abgesichert. Beim Deaktivieren oder Wechsel des bevorzugten Geräts wird der Nähewert gelöscht; nach Erteilung der Bluetooth-Berechtigung wird die Beobachtung erneut synchronisiert. Der Status wird nur für die aktuell gespeicherte Companion-Zuordnungs-ID verarbeitet; beim Stoppen wird ausschließlich diese Zuordnung adressiert. Entfernte oder neu genehmigte Zuordnungen invalidieren alte Marker. BLE-Reichweiten- und Bluetooth-Verbindungsänderungen senden zudem einen paketgebundenen internen Broadcast, damit ein geöffnetes Cockpit den Nähe- bzw. Verbindungsstatus sofort neu abfragt. Das QPR-Ereignis `EVENT_ASSOCIATION_REMOVED` wird ab Android 16 QPR 36.1+ reflektiv erkannt, damit der weiterhin auf `compileSdk 36` basierende Code keine direkte Referenz auf die neuere Konstante benötigt. Der interne Empfänger ist separat mit `RECEIVER_NOT_EXPORTED` registriert; der exportierte Bluetooth-Systemempfänger verarbeitet keine app-internen Aktionen.
- [x] Systemische Presence-Beobachtung erst nach expliziter Companion-Zuordnung und nur bei aktivierter automatischer Wiederverbindung einschalten.
- [ ] Verbindungs-/Trennablauf auf Android 17/API 37 und mindestens einer älteren Headunit-Version testen.
- [ ] Profilverhalten mit Cardo, Sena und weiteren gängigen Helm-Intercoms prüfen; Hersteller-/Firmware-Unterschiede dokumentieren.
- [ ] Automatische Wiederverbindung nach Neustart, BLE-Reichweitenverlust, Classic-Abbruch und längerer Standzeit testen; besonders Classic-only-Intercoms können nur vom OEM-Stack begrenzt erkannt werden.
- [ ] Audio-Routing und gleichzeitige Android-Auto-Verbindung auf echter Hardware testen.
- [ ] Optional OEM-spezifische Integrationen nur nach Geräteprüfung.

### Phase 5 – Skins, Handschuhe und Release
- [x] Google-AI-Studio-Importpfad dokumentieren; `moto-integration` bleibt Repository-Default und Synchronisationsziel, `moto-development` ist der kanonische Produktbranch.
- [x] Moto-Prototyp-Workflow ergänzen: `motoDebug`, Moto-Unit-Tests, Paket-/Launcher-/Signaturprüfung, Actions-Artefakt und Veröffentlichung unter `prototype/` auf `moto-development`; der Workflow wird manuell gestartet, Routine-Pushes lösen keine Vollbuilds aus.
- [x] Vier Moto-Skins mit gemeinsamer Farbpalette: Sunlight/Hochkontrast, Dark, Night und Monochrome.
- [x] Skin-Auswahl im bestehenden Einstellungsmenü; alle vier Moto-Bereiche laden die gemeinsame Palette.
- [x] Sichtbares Fokus-/Drück-Feedback für große Bedienflächen; primäre Aktionen nutzen die jeweilige Skin-Akzentfarbe.
- [ ] Kontrast und Lesbarkeit bei direkter Sonneneinstrahlung auf realen Displays messen.
- [ ] Touch-/D-Pad-/Bluetooth-Fernbedienung mit Handschuhen auf echter Headunit testen.
- [ ] Akku-/Temperatur-/GPS-/Audio-Dauerlauf und Release-Checkliste.

Jede Phase wird erst integriert, wenn Build und passende Tests erfolgreich sind. Zuerst lokal testen, CI nur gezielt einsetzen; keine unnötigen Build-Matrizen oder zeitgesteuerten Vollbuilds.

## 12. Qualität und Sicherheit

- GPS-Distanzberechnung mit simulierten Sprüngen, Drift, Aussetzern und Stillstand testen.
- Fahrtzeit nach App-Neustart, Display-Aus und Wechsel in Android Auto prüfen.
- Lokale Wiedergabe mit mehreren Codecs und SD-Karten-Berechtigungen testen.
- Bluetooth-Fernbedienungen mit echten HID- und Media-Key-Geräten testen.
- Helm-Headsets: Companion-Zuordnung, direkte Android-17-Profilverbindung und Rückfall auf System-Bluetooth auf realer Hardware testen.
- Audio-Ausgabe parallel zu Navigationsansagen und Telefon-/Systemtönen prüfen.
- Radio-Verzeichnis bei DNS-/Netzausfall testen.
- Handschuhbedienung bei Sonne, Regen-/Nachtprofil und Vibration prüfen.
- GPS- und Medienfunktionen standardmäßig nur mit nachvollziehbarer Nutzerfreigabe aktivieren; Standortdaten bleiben lokal, solange kein GPX-Export oder eine andere ausdrückliche Freigabe aktiviert wird.
- Keine komplexen Interaktionen während der Fahrt erzwingen. Keine Behauptung, die GPS-Anzeige sei ein zugelassener Fahrzeugtacho.

## 13. Lizenz und Drittkomponenten

Der Fork ist als Fork des Originalprojekts unter AGPL-3.0 gekennzeichnet. Copyright-, Lizenz- und Herkunftshinweise müssen erhalten bleiben. Abgeleitete Änderungen müssen die einschlägigen AGPL-Pflichten beachten, insbesondere bei Verteilung und Netzwerkbetrieb.

Vor Aufnahme jeder Drittbibliothek wird deren Lizenz dokumentiert. Radio-Browser-Metadaten werden laut Projektseite als Public Domain bereitgestellt; die Radio-Browser-Serversoftware steht unter GPL. AndroidX Media3 ist ein AndroidX-Projekt; Lizenzdateien der verwendeten Version werden in der Dependency-Prüfung mitgeführt.

## 14. Quellen

- [Open Headunit – Originalprojekt und Nutzungs-/Buildhinweise](https://github.com/andreknieriem/open-headunit)
- [Open Headunit – README](https://github.com/andreknieriem/open-headunit/blob/main/README.md)
- [Android: Media3 ExoPlayer](https://developer.android.com/media/implement/playback-app)
- [Android: Media3 MediaSession und Medien-Buttons](https://developer.android.com/reference/androidx/media3/session/MediaSession)
- [Android: ExoPlayer unterstützte Formate](https://developer.android.com/media/media3/exoplayer/supported-formats)
- [Android: ExoPlayer Mindestversionen](https://developer.android.com/media/media3/exoplayer/supported-devices)
- [Android: Standortberechtigungen und Foreground Services](https://developer.android.com/develop/sensors-and-location/location/permissions)
- [Android: Bluetooth-Geräte und Profile](https://developer.android.com/develop/connectivity/bluetooth/profiles)
- [Radio Browser – Projekt, API und FAQ](https://www.radio-browser.info/)
- [Radio Browser API-Dokumentation](https://docs.radio-browser.info/)

---

**Empfohlene Produktentscheidung:** Variante A als Code-/Build-Architektur, Variante B als eigenständige Dashboard-Erfahrung. Der Fork behält den Open-Headunit-Kern; die Moto-Edition wird ein klar abgegrenztes Produkt mit eigenen Funktionen und eigener Oberfläche.


### Android-Bluetooth-API-Grenze

Die Android-17-API (Level 37) stellt `BluetoothDevice.connect()` und `disconnect()` öffentlich bereit. Beide Methoden benötigen `BLUETOOTH_CONNECT` und entweder `BLUETOOTH_PRIVILEGED` oder eine Companion-Device-Manager-Zuordnung. Da Moto eine normale Drittanbieter-App ist, verwendet es keine privilegierte Berechtigung: Vor dem direkten Verbinden oder Trennen muss der Nutzer das ausgewählte Gerät daher über den Android-Systemdialog als Companion zuordnen. Ab Android 16/API 36 liefert `CompanionDeviceService.onDevicePresenceEvent()` Präsenzereignisse für zugeordnete Geräte; auf Android 17 nutzt Moto diese Ereignisse für best-effort-Reconnects im Hintergrund. Bei Classic-only-Headsets bleibt die Erkennung vom Bluetooth-Stack und der Firmware abhängig.

Referenzen: [BluetoothDevice.connect/disconnect](https://developer.android.com/reference/android/bluetooth/BluetoothDevice), [CompanionDeviceManager](https://developer.android.com/reference/android/companion/CompanionDeviceManager), [CompanionDeviceService](https://developer.android.com/reference/android/companion/CompanionDeviceService), [DevicePresenceEvent](https://developer.android.com/reference/android/companion/DevicePresenceEvent).

## 11. Aktueller Prototyp- und Qualitätssicherungsstand (23.12.2026)

- Der kanonische Branch für die installierbare Moto-APK ist `moto-development`.
- Der aktuelle erfolgreiche Prototyp-Build ist [GitHub Actions Run #77](https://github.com/andreasneu17/moto-headunit/actions/runs/51323314372), Quellcommit `ed0e89f987a260d4dcfffc239233c82bb5d993ce`.
- APK-Paket-ID: `com.andrerinas.headunitrevived.moto`; SHA-256 und Dateigröße stehen verbindlich in [prototype/BUILD-INFO.md](../prototype/BUILD-INFO.md).
- Build, Moto-Unit-Tests, Paket-/Launcher-/Signaturprüfung sowie Android-API-23- und API-36-Emulatorstarts waren erfolgreich. Der Build enthält die Bluetooth- und Radio-Korrekturen.
- Routine-Pushes starten keinen vollständigen CI-Lauf mehr. Für eine neue installierbare APK wird **Build Moto prototype APK** manuell auf `moto-development` gestartet.
- `moto-integration` bleibt der Default-Branch für AI-Studio-Synchronisation. Er ist derzeit gegenüber `moto-development` divergiert; Änderungen werden nur gezielt übertragen.
- Der Teststatus ist in [prototype/TEST-STATUS.md](../prototype/TEST-STATUS.md) dokumentiert.

### Nächste Abnahmestufe

1. APK auf einer realen Android-Headunit bzw. einem geeigneten Smartphone installieren.
2. GPS-Tacho bei Stillstand, freier Sicht, schwachem Empfang und nach GPS-Aussetzern prüfen; keine veralteten Messwerte als aktuelle Geschwindigkeit anzeigen.
3. Helm-Intercom-Verbindung, BLE-Präsenzereignisse und Android-Versionen getrennt testen. Direkte automatische Verbindung ist API-/Geräteabhängig und darf nicht als universell garantiert dargestellt werden.
4. Bedienbarkeit mit Motorradhandschuhen, Displayhelligkeit, Quer-/Hochformat und Nachtmodus prüfen.
5. Erst nach dieser Hardware-Abnahme weitere Release-/Produktionsaussagen treffen. Bis dahin bleibt die APK ein Debug-Prototyp; Produktänderungen bleiben auf `moto-development`, AI-Studio-Synchronisation auf `moto-integration`.


Bluetooth-Helm-Präsenz: Falls Android keinen System-Bootzähler bereitstellt, wird der beim BLE-Ereignis gespeicherte Boot-Epochenmarker mit dem aktuellen verglichen. Fehlende oder überlaufende Marker werden sicher abgewiesen, damit ein alter „in Reichweite“-Status nach einem Neustart nicht wieder auflebt. Regressionstests decken den Fallback und Neustart-/Überlauffälle ab. Noch nicht ausgeführt oder in einer APK enthalten.


- [x] GPS-Fahrtzähler: `ACTION_START` now reconciles persisted running state if location permission disappears between the dashboard permission check and service startup. The service pauses the timer and clears location/checkpoint work before stopping, instead of leaving a stale running marker. Commit `a58f1bb2f4c89f1b9916d64536cce5a343510c52`; not built or device-tested. Regression/permission-revocation test on real Android remains part of hardware acceptance.

- [x] GPS-Fahrtzähler: Zusätzlich zur `ACTION_START`-Prüfung reconciliert auch `startTracking()` selbst den gespeicherten Zustand, falls die Standortberechtigung zwischen den beiden Prüfungen entzogen wird. Damit sind beide Start-Zeitfenster abgedeckt (`a58f1bb2f4c89f1b9916d64536cce5a343510c52`, `db2a3b8a7725138d6a914d800fd68391b6a8a611`). Noch nicht gebaut oder auf realem Gerät getestet.

- [x] GPS-Fahrtzähler: Fehler beim Registrieren des GPS-Providers (`IllegalArgumentException`) pausieren die Fahrt jetzt, statt einen timerlaufenden Dienst ohne Standortupdates zurückzulassen. Checkpoints werden nur mit registriertem Listener und aktivem Fahrtstatus gestartet. Commit `a424d3d7a44d01b76fb2c093dc6dd049e12c1f75`; noch nicht gebaut oder auf Gerät getestet.

- [x] GPS-Fahrtzähler: Dashboard pausiert gespeicherte Fahrtzeit und den Tracking-Dienst, wenn beim Wiederaufnehmen keine Standortberechtigung mehr vorhanden ist. Eine spätere Berechtigungsfreigabe startet die Fahrt nicht automatisch erneut. Commit `ee08f0f6092ab4c4f44e8aa83fbfd313c7a67f88`; noch nicht gebaut oder auf Gerät getestet.

- [x] GPS-Fahrtzähler: Fehler beim Hochstufen zum Location-Foreground-Service (`SecurityException`/`IllegalStateException`) und bei der Listener-Registrierung führen jetzt zu einheitlicher Bereinigung: Fahrt pausieren, Checkpoints entfernen, Listener abmelden und Dienst stoppen. Commit `167dd9b409b0169e478ae135c01d194f9323db49`; noch nicht gebaut oder auf Gerät getestet.

- [x] Fahrtzeit: Ein beschädigter positiver Startzeitstempel, der in der Zukunft der monotonen Uhr liegt, wird beim nächsten Checkpoint auf den aktuellen Zeitpunkt gesetzt. Keine erfundene Fahrzeit; vorhandene Zähler bleiben erhalten. Die Store-Vorabprüfung blockiert diese Wiederherstellung nicht mehr. Widersprüchliche Regressionserwartung korrigiert, Zukunftsmarker-Test ergänzt. Commits `4a1ef758`, `1a6a77c`, `08806ce`, `5716ef6`; noch nicht getestet/gebaut.

- [x] GPS-Fahrtzähler: Dashboard pausiert den gespeicherten Timer jetzt vor dem Service-Aufruf. Wird `ACTION_PAUSE` wegen eines Android-Startfehlers nicht zugestellt, bleibt keine Phantom-Fahrt aktiv. Scheitert `ACTION_RESTORE`, wird ebenfalls pausiert und die Anzeige aktualisiert. Commit `2552ef180930fd18192b4087c3fc0adc977ffa6f`; noch nicht gebaut/getestet.

- [x] Dashboard-GPS: Providerstatus wird vor der Listener-Registrierung abgefragt. Schlägt die Abfrage während eines Berechtigungswechsels fehl, bleibt kein fälschlich aktives Registrierungsflag zurück; ein späterer Neustart kann GPS erneut anmelden. Commit `0297dad324fdb3b942e49ce19fb48a2598dd3367`; noch nicht gebaut/getestet.

- [x] Bluetooth-Präsenz: Schlägt das Beenden der Companion-Device-Beobachtung fehl oder ist der Manager nicht verfügbar, werden lokaler Beobachtungsmarker und BLE-Status bereinigt. Beim erneuten Aktivieren wird die Registrierung wieder versucht, statt einem möglicherweise veralteten Status zu vertrauen. Commit `daef7afa0e00f34b45303a6b0f3c671584991f15`; noch nicht gebaut/getestet.

- [x] Bluetooth-Präsenz: Auch beim Start der Beobachtung werden veraltete lokale Statusdaten bereinigt, wenn Companion-Device-Funktion oder Manager fehlen bzw. die Registrierung fehlschlägt. Der Fehler wird angezeigt; spätere Aktivierungsversuche starten ohne falschen Beobachtungsmarker. Commit `c064be4e8135738934964a8d4c6fe1705c3e314f`; noch nicht gebaut/getestet.

- [x] Bluetooth-Präsenz: Auch wenn Android die Beobachtungs-API/Funktion nicht mehr anbietet oder keine Geräteadresse mehr gespeichert ist, werden lokale Beobachtungsmarker zuverlässig gelöscht. Damit bleiben keine scheinbar aktiven BLE-Beobachtungen zurück. Commit `29c2905189be517cc4db31bfdafeea9e33fcd8cc`; noch nicht gebaut/getestet.

- [x] Audio-Lifecycle: `AudioModeWatcher` behält den Listener-Verweis bis Android die Abmeldung bestätigt. Bei vorübergehenden Fehlern wird die Abmeldung bis zu drei Mal erneut versucht. Zuvor ging der Verweis bereits vor dem Binder-Aufruf verloren; ein Fehler konnte einen registrierten Listener zurücklassen. Commit `6cbb7bea429bd7c8966dbb2f5112cb8d330281f6`; noch nicht gebaut/getestet.

- [x] Audio-Lifecycle: Ein geplanter Retry zum Abmelden des Audio-Mode-Listeners wird beim Zurückkehren zur Projektion abgebrochen. Die Projektionsaktivität behält dafür dieselbe Watcher-Session über Pause/Resume hinweg, statt eine neue Session anzulegen. Damit kann ein alter Retry den Listener nicht nachträglich aus der wieder aktiven Oberfläche entfernen. Commits `71507d5941c72470b1f52cb2f5f87f1ea4074114`, `61bc3ca0509b7df8c3b3b1b499cb5345fd51af04`, `cb55a03600e9757f4e8e29958e67213b6d35502c`; noch nicht gebaut/getestet.

- [x] Audio-Lifecycle: Der Audio-Mode-Listener hält den Callback während der aktiven Beobachtung zuverlässig. Schlagen alle drei Abmeldeversuche fehl, wird der Callback freigegeben, damit ein von Android zurückgehaltener Listener die Projektionsaktivität nicht dauerhaft im Speicher hält. Beim Resume wird der aktuelle Callback erneut gesetzt. Commits `89d93be1fd5d99c2691a8978bdf148eb91734edc`, `21cbabc12a1808e9debd6cf895f15bb0a5954206`, `45721e1a1a1b08b314f306fdd4e83130d4a33809`; noch nicht gebaut/getestet.

- [x] Audio-Lifecycle: Die Audio-Mode-Beobachtung wird beim Zurückkehren zur Projektion idempotent erneut aktiviert. Der Listener bleibt bewusst auch im Hintergrund aktiv, damit ein eingehender Anruf die Projektion hochholen kann. Falls die erstmalige Registrierung fehlgeschlagen ist, erhält sie beim Resume eine zweite Chance, ohne einen doppelten Listener anzulegen. Commit `0659394e0983c7bede038579fe0a6052077c6664`; noch nicht gebaut/getestet.

- [x] API-Kompatibilität: `MotoHeadsetPresenceService` ist per Ressourcenqualifizierer standardmäßig deaktiviert und wird erst ab API 36 aktiviert. Die Klasse verwendet `CompanionDeviceService` (API 31) und `DevicePresenceEvent` (API 36); ältere Moto-Geräte dürfen diesen Dienst nicht instanziieren. Commits `a4a24663c292eb1ca67cdaf110ccb02336f2116d`, `8a704f385198179741580f583ee536a9e7219756`, `102922952c663201b36eb53983805e0f1e367a5e`; Build/Manifest-Merge noch offen.

- [x] API-Kompatibilität: API-36-Typen und Start/Stopp-Aufrufe zur Companion-Präsenzbeobachtung sind in `MotoCompanionPresenceApi36` (`@RequiresApi(36)`) ausgelagert. `MotoHeadsetActivity` enthält dadurch keine direkten Referenzen mehr auf `ObservingDevicePresenceRequest`. Für die Zuordnung wird der bereits ab API 26 verfügbare `onDeviceFound`-Callback verwendet; der API-33-Callback `onAssociationPending` ist laut Android-Dokumentation funktional gleichwertig, und die erfolgreiche Zuordnung läuft weiterhin über das Activity Result. Commits `90ae95f774edf7bfb50f414fd6100781a2c712ad`, `305810d4b01fda515c71066226719bc443e5aa0a`, `1ad4d824b65786aa7e9e036d3da58daa36fbeb75`; noch nicht gebaut/getestet.

- [x] Manifest-Berechtigungen: Die alten `BLUETOOTH`- und `BLUETOOTH_ADMIN`-Berechtigungen sind auf API 30 begrenzt; Android 12+ nutzt die getrennten modernen Bluetooth-Berechtigungen. Commit `63a09095e289da6f69c77c0731e065838357c369`; Manifest-Merge/Lint/Geräteprüfung stehen aus.

- [x] Android-15-Boot-FGS: `AapService` startet zunächst nur mit `connectedDevice`; `mediaPlayback` wird erst während aktiver Android-Auto-Audiowiedergabe ergänzt und beim Stop wieder entfernt. Der Typ bleibt bei Mikrofon-Promotion/Demotion konsistent. Das verhindert den von Android 15 verbotenen `mediaPlayback`-FGS-Start aus `BOOT_COMPLETED`. Commits `49a69d3c0c921a05c44882a49928c6453d865c50`, `9bf65c855f480614635c67ddce43c2fbf6d4d1ac`, `7f4b598d0e01c493dd931a6aa74a9e2488249bcd`; noch nicht gebaut/getestet.

- [x] Android-13-Benachrichtigungen: Die Moto-Dashboard-App fragt `POST_NOTIFICATIONS` erst beim ausdrücklichen Start einer Fahrt an. Ablehnung blockiert die GPS-Aufzeichnung nicht; der aktive Standort-Foreground-Service läuft weiter und das Dashboard weist auf deaktivierte Benachrichtigungen hin. Die Ablehnung wird gespeichert, damit der Dialog nicht bei jedem Fahrtstart erneut erscheint. Commits `1d069852b17dc5d4e20d861716de7c6f30f154ba`, `174b95c0b9ba2c65fc5ed4c8fef9fa80087d7fe2`, `11412ea20c3c01e4a8327b39db0e59dd6a0e19cc`; noch nicht gebaut/getestet.

- [x] Fahrtzeit-Grenzfalltests ergänzt: beschädigte zukünftige Startzeit beim Pausieren und Zurücksetzen sowie negativer aktueller Monotonic-Zeitwert beim Checkpoint. Commit `becc4c0a3af8e67995ff8b147169ce2663c0f2f0`; Tests noch nicht ausgeführt.

- [x] GPS-Distanzfilter-Grenztests ergänzt: maximal erlaubte GPS-Lücke (20 s), knapp darüber sowie maximal plausible Geschwindigkeit (100 m/s), jeweils inklusive direkter Grenzwertprüfung. Commit `93676ba0e0c91e3ecfb93601fccd3edb6308be3c`; Tests noch nicht ausgeführt.

- [x] GPS-Geschwindigkeit boot-sicher gemacht: Der gespeicherte Live-Speed wird jetzt zusätzlich mit Boot-Zähler bzw. Boot-Epoch verknüpft. Messwerte des vorherigen Geräteboots können nach einem Neustart nicht mehr fälschlich als aktuell erscheinen. Alte Installationen ohne diesen Marker zeigen bis zum nächsten GPS-Fix keinen zwischengespeicherten Speed an. Commits `e2481b27864abc97e6f2eeb0814c88160ffab25c`, `c16b06b10e382d455093933e7a9bfa0beb941650`; Tests noch nicht ausgeführt.
