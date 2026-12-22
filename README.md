# Medikamenten-Tracker (Android + Wear OS)

Native Android-App zur Erfassung eingenommener Medikamente (Freitext +
Zeitpunkt), mit eigenständiger Wear-OS-App. Kotlin, Jetpack Compose,
AGP 9 mit Built-in Kotlin. Portiert von einer Flutter-App — Bestandsdaten
und -einstellungen werden beim Update nahtlos übernommen (Details unten).

Schwester-Repos: **MedikamentenTracker-XCode** (iOS + watchOS, gleicher
Funktionsumfang, gleiches Design) und **StillzeitTracker-Android/-XCode**
(gleiche Architektur- und Design-Familie).

---

## Module

| Modul | Was | applicationId |
|---|---|---|
| `:app` | Telefon-App (Compose, Material 3) | `org.dwarftsch.medikamente` |
| `:wear` | Wear-OS-App (Compose for Wear OS) | `org.dwarftsch.medikamente` (namespace `…medikamente.wear`) |

Beide Module tragen **dieselbe applicationId** — Voraussetzung dafür, dass
Play die Uhr-App als Wear-Variante derselben App ausliefert und die
Data-Layer-API Telefon und Uhr einander zuordnet. Deshalb niemals beide
Debug-Varianten wahllos installieren: `:wear:installDebug` würde auf einem
Telefon-Emulator die Telefon-App ersetzen. Immer gezielt per
`adb -s <gerät> install` arbeiten.

## Einrichtung auf einem neuen Gerät

1. Repo klonen, in **Android Studio** öffnen — fertig. Es gibt keine
   externen Abhängigkeiten außer Maven-Artefakten.
2. **JDK:** Der Gradle-Daemon provisioniert sich sein JDK (Version 25)
   selbst über `gradle/gradle-daemon-jvm.properties` (Foojay-Resolver).
   Zum *Starten* des Gradle-Launchers genügt irgendein JDK 17–25 —
   Achtung: ein zu neues JDK im PATH (z. B. 26) kann den Launcher brechen;
   dann `JAVA_HOME` z. B. auf das JBR von Android Studio setzen
   (`/Applications/Android Studio.app/Contents/jbr/Contents/Home`).
3. **Signing (nur für Release-Builds nötig):** `key.properties` nach dem
   Muster von `key.properties.example` im Repo-Root anlegen. Die Datei und
   der Keystore (`*.jks`) sind gitignored und dürfen **nie** eingecheckt
   werden. Ohne `key.properties` signieren Release-Builds automatisch mit
   dem Debug-Key (lokal baubar, aber nicht Play-tauglich). Es gilt derselbe
   Upload-Key wie bei der abgelösten Flutter-App (Play verlangt für Updates
   derselben applicationId denselben Schlüssel).

## Bauen & Testen

```bash
# Debug-APKs
./gradlew :app:assembleDebug :wear:assembleDebug

# Unit-Tests der Handy-App (Ansicht „Verlauf“: Einlesen, Ablauf, Abruf)
./gradlew :app:testDebugUnitTest

# Release (signiert, falls key.properties vorhanden)
./gradlew :app:assembleRelease :wear:assembleRelease

# Play-Bundles; buildNumber steuert den versionCode (siehe Versionierung)
./gradlew :app:bundleRelease :wear:bundleRelease -PbuildNumber=123

# Wear-App gezielt auf dem Uhr-Emulator installieren und starten
adb -s <wear-emulator> install -r wear/build/outputs/apk/debug/wear-debug.apk
adb -s <wear-emulator> shell am start \
  -n org.dwarftsch.medikamente/org.dwarftsch.medikamente.wear.MainActivity
```

Die Wear-App verlangt keine gekoppelte Uhr zum Starten — ohne erreichbares
Telefon zeigt sie den zuletzt gespiegelten Stand bzw. „Handy nicht
erreichbar“ mit Reconnect-Button.

## Versionierung

- `versionName`: manuell in `app/` und `wear/build.gradle.kts`.
  **Konvention:** Major/Minor (1.x.x, x.1.x) sind über alle Plattformen
  (Android **und** iOS) identisch; die Patch-Stelle darf pro Plattform
  divergieren.
- `versionCode`: `-PbuildNumber=<n>` (lokaler Fallback im Buildfile).
  Die CI übergibt `100 + github.run_number`; die Uhr addiert fest `+1000`.
  Play verlangt strikt steigende Codes **pro Formfaktor-Track**; die
  Flutter-App nutzte `run_number` direkt (zuletzt ≤ 6), der 100er-Versatz
  liegt sicher darüber.

## CI / Releases (`.github/workflows/build-aab.yml`)

Manuell per *workflow_dispatch*. Ein Lauf:

1. baut signierte **APKs** (Telefon + Wear) und hängt sie an ein
   GitHub-Release (`v<version>-<run_number>`) — direkt installierbar,
2. baut zusätzlich **App Bundles** und lädt sie in die Play-Tracks
   (`alpha` bzw. `wear:alpha`) — nur wenn der Schalter `play_upload`
   (Default: an) gesetzt ist.

**Play-Besonderheiten (bei Stillzeit hart erarbeitet):**
- Wear OS braucht einen **eigenen Formfaktor-Track**, der in der Console
  einmalig aktiviert werden muss. Telefon- und Wear-Bundle werden in
  **getrennten Schritten** (= getrennten Play-Edits) hochgeladen.
- Track-Namen sind **case-sensitiv** — schlägt der Wear-Upload mit
  „track not found“ fehl, listet die Fehlermeldung die verfügbaren Namen
  (bei Stillzeit hieß der Track `wear:Alpha`).
- Play verteilt aus dem Wear-Track automatisch an gekoppelte Uhren.

Benötigte **Repository-Secrets** (nur Namen, Werte niemals dokumentieren;
identische Namen wie im abgelösten Flutter-Repo — von dort übernehmen):
`PLAY_KEYSTORE_BASE64`, `PLAY_KEYSTORE_PASSWORD`, `PLAY_KEY_ALIAS`,
`PLAY_KEY_PASSWORD`, `PLAY_SERVICE_ACCOUNT_JSON`.

## Herkunft & Datenmigration (Flutter → nativ)

Die App ersetzt eine Flutter-App unter derselben applicationId
(`org.dwarftsch.medikamente`). Beim Update bleiben alle Nutzerdaten
erhalten:

- **SQLite:** identische Datei `medikamenten_demo.db`
  (Standard-Datenbankpfad), identisches Schema, `user_version 1`.
  Zeitstempel als ISO 8601 UTC (lexikalisch sortierbar); der Parser
  toleriert auch die Mikrosekunden-Präzision alter Dart-Einträge.
- **Einstellungen:** einmalige Migration aus `FlutterSharedPreferences`
  (Keys mit Präfix `flutter.`) in die nativen Prefs, siehe `AppSettings`.
- **SAF-Berechtigung** des Zertifikats-Ordners überlebt das Update.

## Sicherung & Gerätewechsel (Auto-Backup / D2D)

`app/src/main/res/xml/data_extraction_rules.xml` (API 31+) und
`backup_rules.xml` (bis API 30) sind bewusst als **Whitelist** gepflegt —
sobald ein `<include>` gesetzt ist, wandert ausschließlich das Aufgeführte
mit. Vorher standen dort die unveränderten Android-Studio-Vorlagen, also
komplett auskommentiert und ohne `<device-transfer>`; damit war ungeregelt,
was in ein Cloud-Backup geht.

| | Cloud-Backup | Geräte-Transfer (D2D) |
|---|---|---|
| Einträge (`medikamenten_demo.db`) | ✅ | ✅ |
| `medikamenten_settings.xml` (Server-URL, **API-Key**) | ❌ | ✅ |

Begründung: Das Cloud-Backup liegt bei Google, der Geräte-Transfer läuft
Ende-zu-Ende-verschlüsselt direkt zwischen zwei Geräten. Der API-Key steht
im Klartext in den Prefs und hat auf fremden Servern nichts zu suchen —
nach einer Cloud-Wiederherstellung sind die Einträge da, Server-Adresse und
Key müssen aber neu eingetragen werden.

Eingebunden wird jeweils der **ganze** Datenbank-Ordner (`domain="database"
path="."`), nicht nur die `.db`-Datei: SQLite läuft im WAL-Modus, ohne
`-wal` käme ein veralteter Stand zurück.

`cert_folder_uri` (SAF-Ordner der mTLS-Zertifikate) ist in beiden Fällen
wertlos — die persistierte Leseberechtigung gilt nur auf dem Gerät, das sie
erteilt hat. `CertSource` prüft `persistedUriPermissions` und fragt den
Ordner sauber neu ab.

Beim Ändern der Regeln daran denken: **jedes neue `<include>` erweitert die
Whitelist, jede neue Prefs-Datei fehlt sonst stillschweigend.**

Die In-App-Erklärung dazu steht in `DB_INFO_TEXT` (Einstellungen → „Aufbau
Datenbank“) und muss mitgezogen werden.

## Architektur (`:app`)

```
Models.kt                    MedEntry/MedCount/PeriodStats/MedStats, ISO-Parser
data/MedService.kt           gemeinsames Interface der Datenquellen
data/DemoService.kt          lokale SQLite (sqflite-kompatibel)
data/ApiService.kt           REST-Client (OkHttp; api.php-Actions + mTLS)
data/Netzfehler.kt           Einordnung: nie gesendet vs. mehrdeutig
data/OfflineService.kt       Offline-Hülle, Warteschlange + Lesestand,
                             Verbindungswache (ConnectivityManager)
data/CloudflareServiceToken.kt Service-Token-Header + Erkennung der
                             Access-Abweisung (Redirect auf die Login-Seite)
data/ClientCertificates.kt   PEM (crt/key) -> SSLSocketFactory, inkl. PKCS#1->#8
data/CertSource.kt           SAF-Ordner mit client.crt/client.key
data/AppSettings.kt          Prefs + Flutter-Migration
data/LocalBackupService.kt   JSON-Backup, Format kompatibel zu iOS/Flutter (Import max. 16 MB)
wear/WearRequestService.kt   Data-Layer-RPC-Endpunkt für die Uhr
ui/…                         Compose-UI (Theme, Home, Settings, Dialoge)
ui/MhVerlauf.kt, MhDiagramm.kt  Ansicht „Verlauf“ (Baustein aus dem Guide)
```

**Datenquellen (vom Nutzer wählbar):** Server per mTLS-Client-Zertifikat
(API-Key optional zusätzlich), Server per API-Key (`X-API-Key`-Header),
Server hinter Cloudflare Access per Service Token (API-Key ebenfalls
optional zusätzlich) oder lokale SQLite ohne Sync.

Der Cloudflare-Modus (seit 2.1.0) sendet `CF-Access-Client-Id` und
`CF-Access-Client-Secret` (Prefs-Schlüssel `cf_access_client_id`,
`cf_access_client_secret`). Beide Hälften gehen nur gemeinsam raus — ein
halbes Token weist Cloudflare genauso ab wie gar keines.

**Access-Abweisung:** Ohne gültiges Token antwortet Cloudflare nicht mit
einem Fehler, sondern leitet auf die Login-Seite des Teams um. OkHttp folgt
dem, sodass eine HTML-Seite mit Status 200 ankommt. `ApiService` erkennt das
am Host der finalen Anfrage (Subdomain von `cloudflareaccess.com`) bzw. an
einem 403 mit `cf-ray`-Header und meldet es als Token-Problem. Die Uhr ist
davon nicht betroffen: sie spricht nie selbst mit dem Server.

## Offline-Betrieb

Bricht die Verbindung weg, bleibt die App benutzbar. `OfflineService` legt
sich dafür über die Server-Quelle (nur in den Server-Modi, nicht im Demo).

**Lesen:** Nach jedem erfolgreichen Laden liegen Einträge und Statistik als
JSON in `filesDir/offline/` (getrennt, weil die Oberfläche beide nebenläufig
lädt). Scheitert das Laden an einem Netzwerkfehler, zeigt die App diesen Stand
statt einer leeren Liste.

**Schreiben:** Was nicht rausging, landet in einer Warteschlange und geht
raus, sobald die Verbindung steht. In die Warteschlange darf eine Aktion
**nur** bei `UnknownHostException`, `ConnectException`,
`NoRouteToHostException` oder `SSLException` — dann hat sie den Server
nachweislich nie erreicht. Ein `SocketTimeout` oder jede andere `IOException`
bleibt mehrdeutig: Der Server könnte den Eintrag längst haben, ein zweiter
Versuch legte dann einen zweiten an.

**Warteschlange.** Neue Einträge bekommen eine negative lokale ID und
erscheinen sofort in der Liste (mit Uhr-Symbol). Eine Löschung, die einen noch
wartenden Eintrag trifft, entfernt dessen `Anlegen`-Aktion ersatzlos — dadurch
beziehen sich alle verbleibenden Löschungen auf echte Server-IDs. Solange
etwas ansteht, geht auch ein neuer Schreibzugriff hinten dran statt am Stau
vorbei.

**`undoLast` wird bewusst nicht vorgemerkt.** Wartet noch ein Eintrag, nimmt
die App ihn direkt aus der Warteschlange. Ist die Warteschlange leer, muss der
Server ran; offline meldet das einen Fehler. Grund: Die API kennt für
`undoLast` keine ID, beim Nachholen träfe es womöglich einen Eintrag, den
jemand anders inzwischen angelegt hat.

**Statistik.** Wartende Einträge werden vollständig eingerechnet, inklusive
der Aufschlüsselung je Medikament — hier sind es reine Zählungen.

**Abgearbeitet** wird vor jedem Laden und sobald der `ConnectivityManager`
wieder ein Netz meldet. Beim ersten Verbindungsfehler bricht der Durchlauf ab,
der Rest bleibt in der Reihenfolge stehen. Vom Server inhaltlich
zurückgewiesene Aktionen fliegen raus und werden einmal gemeldet. Geschrieben
wird über eine Nebendatei mit anschliessendem Umbenennen.

Die Ablage hängt am Zugang (Modus + Basis-URL).

## Ansicht „Verlauf“

Unter „Eintragen | Verlauf“ zeigt die App Diagramme über 7 Tage, 30 Tage,
6 Monate und 1 Jahr: Gaben pro Tag (gestapelt je Medikament, die fünf
häufigsten und „Weitere“) und die Anteile je Medikament. **Der Server rechnet
alles aus, die App zeichnet nur** (Format:
[`docs/verlauf-vertrag.md`](docs/verlauf-vertrag.md), Version 1).
Kommt auf dem Server ein Diagramm dazu, erscheint es
ohne neues Release. Die „Statistik“ unter „Eintragen“ (aus `?action=stats`)
bleibt, wie sie war.

- `ui/MhVerlauf.kt`: Modell, Einlesen, Skala und Zahlformat, Zwischenspeicher,
  Ablauf „Server, sonst letzter Stand“. `ui/MhDiagramm.kt`: Balken, Kurve,
  Ring, Legende, Hinweis beim Antippen, Werte als Tabelle. Beide Dateien
  kommen unverändert aus dem Guide-Bausatz (`native/android`).
- Geladen wird beim Öffnen der Ansicht, beim Wechsel des Zeitraums und über
  „Aktualisieren“. Nach einem neuen oder gelöschten Eintrag (auch von der Uhr)
  gilt der gezeigte Verlauf als veraltet und wird beim nächsten Öffnen neu
  geholt.
- **Ohne Verbindung** erscheint die zuletzt geladene Antwort des Zeitraums mit
  „Stand: …“; gibt es keine, ein Satz statt leerer Diagramme. Die Ablage hängt
  am Zugang (Modus + Basis-URL) und am Zeitraum.
- **Lokale Datenbank (ohne Server):** fest mitgelieferte Beispielantwort
  (`assets/verlauf/medikamente-*.json`, erfundene Zahlen), als Beispiel
  gekennzeichnet. Die App rechnet auch dort nichts selbst.
- Die Uhr-App hat keinen Verlauf.

## Watch-Protokoll (Data-Layer-API)

Die Uhr sendet `MessageClient.sendRequest` an den Pfad
`/medikamente/request`; `WearRequestService` antwortet. JSON, UTF-8,
gleiche Hülle wie bei Stillzeit:

```
Anfrage:  {"action": "...", "arguments": { ... }}
Antwort:  {"ok": true, "data": { ... }}  bzw.  {"ok": false, "error": "..."}
```

Aktionen: `getDashboard` (Heute-/7-Tage-Zähler + letzte 12 Einträge),
`createEntry` (`{"medikament": "...", "time"?: ISO8601}`), `undoLast`.
Die Uhr hat **keine eigene Datenquelle** — alles läuft über die auf dem
Telefon gewählte Quelle (wie bei der Apple-Watch-Variante). Sie spiegelt
das letzte Dashboard lokal und bietet die zuletzt verwendeten Medikamente
als Ein-Tipp-Kacheln an. Das Telefon meldet die Capability
`medikamente_phone_app` (res/values/wear.xml).

## REST-API & Datenmodell

Basis-URL konfiguriert der Nutzer in den Einstellungen; alle Endpunkte
liegen unter `<Basis-URL>api.php`. Alle Antworten JSON.

| Endpunkt | Zweck |
|---|---|
| `GET api.php?action=stats` | Statistik je Zeitraum (today, week, threeWeeks, month) mit total + Zählung je Medikament, plus `last` |
| `GET api.php?action=verlauf&zeitraum=7t\|30t\|6m\|1j` | Fertig gerechnete Antwort für die Ansicht „Verlauf“ (Verlauf-Vertrag Version 1): Achse, Kennzahlen, Diagramme |
| `GET api.php?action=list[&limit=N]` | Einträge, neueste zuerst |
| `GET api.php?action=last` | letzter Eintrag |
| `POST api.php?action=add` | Eintrag anlegen: `{"medikament": "...", "time": "<ISO8601, optional>"}` |
| `POST api.php?action=delete` | Eintrag löschen: `{"id": 42}` |
| `POST api.php?action=undo_last` | letzten Eintrag löschen (404 = keiner vorhanden) |

Eintrag: `id`, `medikament` (Freitext), `time` (ISO 8601). Fehler:
`{"error": "..."}` mit passendem HTTP-Status. Die lokale Tabelle
`entries(id, medikament, time)` spiegelt exakt dieses Modell.

Die App nutzt alle Aufrufe außer `last`; der ist für andere Programme da (z. B. Home Assistant).
Grenzen des Servers: `medikament` nicht leer und höchstens 200 Zeichen, `limit` 1 bis 1000.

### Eigenen Server einrichten

Die Server-Seite gehört nicht zu diesem Repo. Wer einen eigenen Server betreiben will, braucht HTTPS, PHP und
MariaDB/MySQL, diese Tabelle und eine `api.php`, die die Aufrufe oben beantwortet und den Header `X-API-Key`
prüft (sonst `401`). Dieselbe Anleitung steht in der App unter Einstellungen → „Aufbau API“ und
„Aufbau Datenbank“.

```sql
CREATE TABLE entries (
  id INT AUTO_INCREMENT PRIMARY KEY,
  medikament VARCHAR(200) NOT NULL,
  time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP  -- UTC
) CHARACTER SET utf8mb4;
```

## Design-System „Minze & Honig“ 2.0

Quelle der Wahrheit: Guide `DesignGuide` (`DESIGN_GUIDE.md`,
`tokens/design-tokens.json`). Im Code: `app/…/ui/MhTheme.kt` (Rollen hell/dunkel,
Figtree-Typo, Radien, Abstände, `MhTheme {}`) und `app/…/ui/MhBausteine.kt`
(Kopf, Buttons, Segmentschalter, Listen, Hinweise, Felder). Die Uhr nutzt
`wear/…/wear/ui/MhTheme.kt` (nur die Dunkel-Rollen und Figtree). Kernregeln:

- **Farbe ist Signal, keine Fläche.** Genau eine Hauptaktion je Ansicht
  („Anlegen“): Minze-700 mit weißer Schrift, im Dunkeln Minze-400 mit dunkler
  Schrift. Alles andere ist Haarlinie oder reiner Text, „Löschen“ und
  „Rückgängig“ sind roter Text.
- **Haarlinien und Weißraum** statt Karten mit Schatten: Letzter Eintrag,
  Statistik und Einträge sind Listen mit 1-dp-Linien.
- **Nur Rollen**, nie Skalenwerte (`Mh.farben.primary`, `textSecondary` …).
  Dunkel: Grund `#1F2221`, Flächen `#262A28`, Linien `#343A36`, farbiger Text
  nur aus den Stufen 200/300.
- **Typografie:** ausschließlich **Figtree** 400/500/600 (eingebettet, OFL —
  Lizenz in `app/src/main/assets/OFL_FIGTREE.txt` und `licenses/`), keine
  Kursive, kein Bold. Titel linksbündig, große Zahlen dünn in Textfarbe.
- **Symbole:** eigene Liniensymbole (`res/drawable/ic_mh_*.xml`, 1,5 px
  Strich) statt Emojis und Material-Icons.
- **Form:** Radius 6 (Auswahl) / 10 (Buttons, Felder) / 14 (Karten) /
  20 (Dialoge). Touch-Ziele mindestens 48 dp.
- **Uhr:** nur Farben und Schrift aus 2.0, Aufbau unverändert; immer dunkel.
- Hell/Dunkel folgt dem System, Dynamic Color bleibt aus. Kontraste nach
  Guide Abschnitt 10; Farbe nie als einziger Informationsträger.

## Sicherheit / was nie ins Repo darf

`key.properties`, `*.jks`, Play-Service-Account-JSON, API-Keys,
Server-URLs von Nutzern. Die `.gitignore` deckt das ab — bei neuen
Secrets zuerst dort eintragen, dann anlegen.
