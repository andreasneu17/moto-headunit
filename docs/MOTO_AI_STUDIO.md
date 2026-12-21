# Moto headUnit mit Google AI Studio

## Verbindlicher Branch

Für Entwicklung, Vorschau und APK-Prototyp ist ausschließlich `moto-development` vorgesehen. Dieser Branch ist im Repository aktuell auch als **Default Branch** eingestellt. `main` ist nicht das Ziel dieses Workflows und wird durch den Moto-Prototyp-Build nicht verändert. Das ist absichtlich so gewählt, weil AI Studios offizielle GitHub-Dokumentation zwar Import und Zwei-Wege-Synchronisation beschreibt, aber keine verlässliche freie Branch-Auswahl dokumentiert; Community-Berichte weisen darauf hin, dass die Synchronisierung dem Default-Branch des Repositories folgt. Neue AI-Studio-Imports sollen deshalb immer von diesem Repository-Default ausgehen.

## Repository in AI Studio öffnen

1. Google AI Studio im **Build**-Bereich öffnen.
2. Im Eingabebereich das Menü **+ / Add files** öffnen und **Import from GitHub** wählen.
3. Das Repository `andreasneu17/moto-headunit` auswählen.
4. Vor dem Arbeiten im GitHub-Bereich der AI-Studio-Einstellungen kontrollieren, dass die Verknüpfung auf dieses Repository und den Branch `moto-development` zeigt.
5. Die Synchronisation nur für diesen Entwicklungsbranch verwenden. Änderungen aus AI Studio sollen in `moto-development` landen; Änderungen aus GitHub werden von dort zurück in die AI-Studio-Arbeitskopie übernommen.

Google AI Studio beschreibt den GitHub-Import und die Zwei-Wege-Synchronisation in seiner [Build-Mode-Dokumentation](https://ai.google.dev/gemini-api/docs/aistudio-build-mode). Native Android-Vorschau und Installation auf ein Gerät werden dort ebenfalls beschrieben.

## Was AI Studio im vorhandenen Projekt vorfindet

Moto headUnit ist bereits ein reguläres Android-/Gradle-Projekt und kein neu erzeugtes Compose-Demo-Projekt. Die Moto-Oberflächen verwenden derzeit Android Activities und die vorhandene AppCompat-/View-Infrastruktur. Das Projekt enthält außerdem nativen C++-Code, CMake, einen eigenen `:contract`-Gradle-Baustein und drei Produkt-Flavours.

Die Build-Toolchain ist festgelegt auf:

| Bestandteil | Projektversion |
| --- | --- |
| Java für den Build | JDK 21 |
| Gradle Wrapper | 8.14.4 |
| Android Gradle Plugin | 8.13.2 |
| Kotlin Gradle Plugin | 2.4.20 |
| compileSdk / targetSdk | 36 / 36 |
| NDK | 29.0.14206865 |
| CMake | 3.22.1 |

Diese vorhandene Gradle-Struktur ist die maßgebliche Projektkonfiguration. Nicht nur für eine AI-Studio-Vorschau auf ein neues Compose-Template umstellen und keine Wrapper-, AGP-, Kotlin-, NDK- oder CMake-Versionen automatisch ersetzen. Bei einem Import kann AI Studio den Quellcode bearbeiten; ob seine jeweilige Vorschau-Umgebung alle nativen Build-Schritte und die gesamte ältere AppCompat-Oberfläche unterstützt, muss praktisch geprüft werden.

## Moto-Prototyp-APK

Jeder passende Push auf `moto-development` startet den Workflow **Build Moto prototype APK**. Er baut ausschließlich die Variante `motoDebug`, führt `testMotoDebugUnitTest` aus, prüft Paketname, Launcher-Label und APK-Signatur und veröffentlicht das Ergebnis:

- Im Branch: `prototype/moto-headunit-prototype.apk`, sofern die APK unter der GitHub-Einzeldateigrenze bleibt.
- Als GitHub-Actions-Artefakt: immer nach erfolgreichem Build, 30 Tage verfügbar.
- Build-Metadaten: `prototype/BUILD-INFO.md` mit Quell-Commit, Run-Link, Dateigröße und SHA-256.

Den Workflow findest du im Repository unter **Actions → Build Moto prototype APK**. Der Build ist ein Debug-Prototyp, kein Play-Store- oder Release-Build und verwendet keine Release-Keystore-Geheimnisse.

### Lokal bauen

Im Repository-Hauptverzeichnis:

```bash
./gradlew :app:assembleMotoDebug
./gradlew :app:testMotoDebugUnitTest
```

Der resultierende APK-Pfad lautet:

```
app/build/outputs/apk/moto/debug/
```

### Auf einem Android-Gerät installieren

Die APK kann aus dem Branch oder aus dem Actions-Artefakt heruntergeladen werden. Mit ADB:

```bash
adb install -r prototype/moto-headunit-prototype.apk
```

Die Moto-Variante verwendet die Paket-ID `com.andrerinas.headunitrevived.moto` und kann neben der normalen Open-Headunit-Variante installiert werden. Eine Debug-APK ist nicht für die Veröffentlichung bestimmt. Der Prototyp-Workflow hält den Debug-Signaturschlüssel über den GitHub-Actions-Cache möglichst stabil, damit Folgeversionen als Update installierbar bleiben. Wird dieser Cache gelöscht oder läuft er ab und ein neuer Schlüssel entsteht, muss eine bereits installierte Prototyp-Version gegebenenfalls zuvor deinstalliert werden.


## Wichtige Grenzen der nativen AI-Studio-Vorschau

Google AI Studio unterscheidet zwischen allgemeinem Build-/Web-Modus und der nativen Android-Vorschau. Die aktuelle Android-spezifische Dokumentation nennt für native Android-Projekte diese Grenzen:

- nur Single-Activity- und Single-Module-Projekte;
- Kotlin mit Jetpack Compose; XML-Layouts und Java-Oberflächen werden nicht unterstützt;
- kein NDK und kein nativer C-/C++-Code;
- der Browser-Emulator stellt Bluetooth nicht bereit, GPS ist nur simuliert und Google Play Services fehlen.

Das bestehende Moto-Projekt erfüllt diese Einschränkungen bewusst nicht: Es besteht aus den Gradle-Modulen `:app` und `:contract`, verwendet die vorhandenen AppCompat-/View-Activities und enthält native C++-Komponenten mit CMake/NDK. Daher ist nicht zugesichert, dass AI Studio die vollständige Moto-App unverändert in seinem nativen Browser-Emulator bauen oder starten kann. Eine Umstellung des produktiven Moto-Codes auf eine künstliche Compose-Einzelmodul-App wäre kein kompatibler Build, sondern eine andere App – sie wird deshalb nicht vorgenommen.

**Verbindlicher Weg für den echten Moto-Prototyp:** GitHub bleibt die Quelle des Android-/Gradle-Projekts, GitHub Actions baut daraus `motoDebug`, und die installierbare APK liegt nach erfolgreichem Workflow unter `prototype/moto-headunit-prototype.apk` sowie als Actions-Artefakt vor. Die APK ist eine eigenständige Debug-App; AI Studio importiert nicht automatisch eine bereits gebaute APK als native Vorschau. Für GPS, Bluetooth/Intercom, Audio und SD-Karten ist ein echtes Android-Gerät bzw. eine Headunit erforderlich.

Die allgemeine [AI-Studio-Build-Dokumentation](https://aistudio.google.com/docs/aistudio-build-mode) beschreibt GitHub-Import und Zwei-Wege-Synchronisation. Die Android-spezifische [Build-Dokumentation](https://aistudio.google.com/docs/aistudio-android) führt zusätzlich auf, dass der Android-Export derzeit nur als ZIP verfügbar ist und GitHub-Export für Android-Projekte noch nicht angeboten wird. Deshalb gilt: Einen bereits funktionierenden GitHub-Link nicht trennen oder durch ein neu erzeugtes AI-Studio-Projekt ersetzen. Für den hier gewünschten Branch-Workflow bleibt `moto-development` maßgeblich; die APK-Erstellung erfolgt unabhängig davon direkt auf diesem Branch.

### Sicherer Arbeitsauftrag für den AI-Studio-Agenten

Beim Prüfen oder Bearbeiten des importierten Repositories soll der Agent:

1. `moto-development` und die vorhandene Android-/Gradle-Struktur beibehalten;
2. keine neue Compose-App im Repository-Root erzeugen und keine Module, AppCompat-Activities, XML-Ressourcen, CMake-/NDK-Komponenten oder vorhandenen Flavours entfernen;
3. Änderungen an der echten Android-App im vorhandenen `:app`-Modul vornehmen und Build-Anweisungen aus dieser Datei beachten;
4. keine APK-Datei als Quellcode behandeln oder die generierte Datei unter `prototype/` überschreiben;
5. nach Quelländerungen den branchgebundenen Workflow **Build Moto prototype APK** verwenden und das Ergebnis über `prototype/BUILD-INFO.md` prüfen.


## Testgrenzen

Eine erfolgreiche APK-Erstellung bestätigt Kompilierung, Paket-Metadaten und Signatur. Sie ersetzt nicht die Prüfung auf einer echten Motorrad-Headunit. Besonders GPS-Empfang, Bluetooth-Intercom-Profile, Android Auto, Audio-Fokus, SD-Karten-Zugriff, Handschuhbedienung und Display-Ablesbarkeit müssen auf realer Hardware geprüft werden.
