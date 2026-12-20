package org.dwarftsch.medikamente.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.dwarftsch.medikamente.R
import org.dwarftsch.medikamente.data.AppSettings
import org.dwarftsch.medikamente.data.CertSource
import org.dwarftsch.medikamente.data.DataSourceMode
import org.dwarftsch.medikamente.data.DemoService
import org.dwarftsch.medikamente.data.LocalBackupService
import org.dwarftsch.medikamente.data.meldung

/** Beschreibung der REST-API (für den Dialog "Aufbau API"). */
private const val API_INFO_TEXT = """
Kurz gesagt

Im Modus "Lokal (SQLite)" bleibt alles auf diesem Gerät. Dann ist diese Seite nicht nötig.

In den Server-Modi speichert die App ihre Einträge auf einem eigenen Server, damit mehrere Geräte dieselben Daten sehen. Dafür braucht der Server eine kleine Schnittstelle (API), die die Aufrufe unten beantwortet. Diese Schnittstelle gehört nicht zur App, man richtet sie selbst ein.

Eigenen Server einrichten

1. Man braucht Webspace oder einen Server mit HTTPS, PHP und einer MariaDB- oder MySQL-Datenbank. Ein übliches Hosting-Paket genügt.
2. In der Datenbank die Tabelle anlegen. Der Befehl dafür steht unter "Aufbau Datenbank".
3. Einen Ordner anlegen, zum Beispiel https://example.org/medikamenten-tracker/, und dort eine Datei api.php ablegen, die die Aufrufe unten beantwortet. Diese Seite enthält alles, was ein Entwickler oder eine KI braucht, um die Datei zu schreiben.
4. Einen langen, zufälligen API-Key festlegen. Der Server antwortet nur, wenn die Anfrage ihn im Header "X-API-Key" mitbringt, sonst mit dem Status 401.
5. In der App die Datenquelle "Server (API-Key)" wählen, als Adresse den Ordner mit Schrägstrich am Ende eintragen (https://example.org/medikamenten-tracker/) und den Key hinterlegen. "api.php" hängt die App selbst an.

Grundregeln

• Alle Antworten sind JSON in UTF-8.
• Fehler kommen als {"error": "Text"} mit passendem HTTP-Status: 400 bei falscher Eingabe, 401 bei fehlendem oder falschem Key, 404 bei unbekanntem Aufruf.
• Zeitpunkte speichert der Server in UTC. In Antworten stehen sie als ISO 8601 mit Zeitzonen-Angabe, zum Beispiel 2026-06-21T14:30:00+02:00.
• Ein Eintrag sieht immer so aus: {"id": 42, "medikament": "Ibuprofen 400mg", "time": "2026-06-21T14:30:00+02:00"}

Diese Aufrufe braucht die App

• GET <Basis-URL>api.php?action=stats
  Füllt die Startseite und die Statistik.
  Antwort: {"today": {...}, "week": {...}, "threeWeeks": {...}, "month": {...}, "last": {...}}
  Die vier Zeiträume sind heute, die letzten 7, 21 und 30 Tage. Jeder enthält "total" (Anzahl der Einträge) und "medikamente", eine Liste wie [{"medikament": "Ibuprofen 400mg", "anzahl": 3}], die häufigsten zuerst.
  "last" ist der letzte Eintrag. Gibt es noch keinen, steht dort null.

• GET <Basis-URL>api.php?action=list
  Alle Einträge, neueste zuerst. Mit &limit=50 nur die neuesten 50 (erlaubt sind 1 bis 1000).
  Antwort: {"last": {...}, "entries": [...], "total": 123}. "total" zählt immer alle Einträge.

• POST <Basis-URL>api.php?action=add
  Legt einen Eintrag an.
  Body: {"medikament": "Ibuprofen 400mg", "time": "2026-06-21T14:30:00+02:00"}
  "medikament" ist freier Text, nicht leer und höchstens 200 Zeichen lang. "time" darf fehlen, dann nimmt der Server die aktuelle Uhrzeit.
  Antwort: {"ok": true, "id": 42, "medikament": "Ibuprofen 400mg", "time": "2026-06-21T14:30:00+02:00"}

• POST <Basis-URL>api.php?action=delete
  Löscht einen Eintrag nach ID. Body: {"id": 42}
  Antwort: {"ok": true, "removed": 42}. "ok" ist false, wenn es die ID nicht gab.

• POST <Basis-URL>api.php?action=undo_last
  Löscht den letzten Eintrag ("Rückgängig").
  Antwort: {"ok": true, "removed": 42}. Gibt es keinen Eintrag, kommt 404.

• GET <Basis-URL>api.php?action=verlauf&zeitraum=7t
  Liefert die fertig gerechneten Diagramme für die Ansicht "Verlauf". Zeiträume: 7t, 30t, 6m, 1j. Bei einem anderen Wert kommt 400.
  Der Aufbau der Antwort steht weiter unten. Fehlt dieser Aufruf auf dem Server, zeigt nur die Ansicht "Verlauf" eine Fehlermeldung, alles andere funktioniert.

Weitere Aufrufe des Servers

Die App nutzt ihn nicht. Er ist praktisch für andere Programme, etwa eine Haussteuerung.

• GET <Basis-URL>api.php?action=last
  Letzter Eintrag, oder null, wenn es keinen gibt.

Antwort von action=verlauf

Der Server rechnet alles aus, die App zeichnet nur. Beispiel, gekürzt:

{"version": 1, "app": "medikamente", "zeitraum": "7t", "zeitzone": "Europe/Berlin",
 "von": "2026-06-04", "bis": "2026-06-10", "buendel": "tag",
 "achse": [{"von": "2026-06-04", "bis": "2026-06-04", "label": "Do", "lang": "Donnerstag, 04.06.2026", "teilweise": false}],
 "zusammenfassung": [{"name": "Gaben", "wert": 12, "einheit": ""}],
 "diagramme": [{"id": "gaben", "art": "balken", "titel": "Gaben pro Tag", "einheit": "", "gestapelt": true,
   "reihen": [{"id": "m0", "name": "Ibuprofen 400mg", "farbe": "data-1", "werte": [1, 2, null]}]}]}

• "achse" hat einen Eintrag je Balken, von alt nach neu. Bei 7t und 30t ist das ein Tag, bei 6m eine Kalenderwoche (26 Wochen), bei 1j ein Monat (12 Monate). "label" ist die kurze Beschriftung, "lang" die ausgeschriebene. "teilweise" ist wahr beim Abschnitt, der noch läuft: heute, die laufende Woche oder der laufende Monat.
• Bei Woche und Monat stehen die Werte als Durchschnitt pro Tag.
• "zusammenfassung" sind die Kennzahlen über den Diagrammen.
• Jedes Diagramm hat "id", "art", "titel" und "einheit".
  art "balken": "gestapelt" (wahr oder falsch) und "reihen". Jede Reihe hat "id", "name", "farbe" und "werte" mit genau so vielen Zahlen wie "achse". null bedeutet Lücke, 0 bedeutet nichts an diesem Tag.
  art "kurve": wie Balken, als Linie gezeichnet.
  art "kreis": "segmente" mit "id", "name", "farbe" und "wert".
• "farbe" ist ein Name von "data-1" bis "data-6", kein Farbwert.

Der Server der Entwickler liefert für den Medikamenten-Tracker: Balken "Gaben pro Tag", gestapelt je Medikament (die fünf häufigsten, der Rest als "Weitere"), und Kreis "Anteile je Medikament". Die App zeichnet jedes Diagramm, das der Server schickt.

Anmeldung

• Die App sendet den Header "X-API-Key: <Key>" in allen Server-Modi mit, sobald ein Key eingetragen ist.
• "Server (API-Key)": Der Key ist der einzige Schutz. Unbedingt HTTPS verwenden.
• "Server (mTLS-API)": zusätzlich ein Client-Zertifikat (client.crt und client.key). Das Zertifikat prüft der Webserver, nicht die api.php. Der Server der Entwickler verlangt bei gültigem Zertifikat keinen Key mehr.
• "Server (Cloudflare Access)": zusätzlich die Header "CF-Access-Client-Id: <ID>" und "CF-Access-Client-Secret: <Secret>". Cloudflare prüft sie, bevor die Anfrage den Server erreicht. Der Key bleibt nötig.
"""

/** Beschreibung der Datenbank auf dem Gerät und der Tabelle eines eigenen Servers (Dialog "Aufbau Datenbank"). */
private const val DB_INFO_TEXT = """
Es gibt zwei Datenbanken, je nach Datenquelle: eine auf diesem Gerät und eine auf dem eigenen Server.

Auf diesem Gerät (Modus "Lokal (SQLite)")

Die App speichert alle Einträge in der Datenbank medikamenten_demo.db im app-privaten Speicher. Andere Apps haben keinen Zugriff, es findet keine Synchronisation statt. Die App legt die Tabelle selbst an, man muss nichts einrichten.

Tabelle "entries":

• id
  INTEGER, Primärschlüssel (Auto-Increment)

• medikament
  TEXT, Name des Medikaments (Freitext)

• time
  TEXT, Zeitpunkt als ISO 8601 in UTC gespeichert (dadurch chronologisch sortierbar), Anzeige in lokaler Zeit

Die Statistik (heute / 7 Tage / 3 Wochen / 30 Tage) wird lokal aus diesen Einträgen berechnet – mit Aufschlüsselung je Medikament wie die Server-API. Die Ansicht "Verlauf" zeigt in diesem Modus nur Beispieldaten, echte Diagramme rechnet ein Server.

Auf dem eigenen Server (Server-Modi)

Der Server braucht eine Tabelle mit denselben Feldern. Für MariaDB oder MySQL legt dieser Befehl sie an:

CREATE TABLE entries (
  id INT AUTO_INCREMENT PRIMARY KEY,
  medikament VARCHAR(200) NOT NULL,
  time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) CHARACTER SET utf8mb4;

• medikament: freier Text, höchstens 200 Zeichen
• time: Zeitpunkt in UTC

Welche Aufrufe der Server beantworten muss, steht unter "Aufbau API".

Sicherung & Gerätewechsel

Android sichert die App automatisch. Was dabei mitgeht, legt die App bewusst unterschiedlich fest:

• Cloud-Backup (über das Google-Konto)
  Nur die Einträge (SQLite). Die Einstellungen bleiben außen vor, weil dort der API-Key steht – der soll nicht auf fremde Server. Nach einer Wiederherstellung aus der Cloud sind also alle Einträge da, Server-Adresse und API-Key müssen aber neu eingetragen werden.

• Direkter Gerätewechsel (altes Gerät → neues Gerät)
  Zusätzlich die Einstellungen inklusive API-Key. Diese Übertragung läuft Ende-zu-Ende-verschlüsselt unmittelbar zwischen den beiden Geräten.

Den Zertifikats-Ordner für mTLS muss man in beiden Fällen neu auswählen: die Leseberechtigung darauf gilt nur auf dem Gerät, auf dem sie erteilt wurde, und lässt sich technisch nicht mitnehmen.

Davon unabhängig bleibt das manuelle JSON-Backup weiter unten – es nimmt die Einträge mit, egal wohin. Beim Wiederherstellen sind Dateien bis 16 MB zulässig; alles darüber lehnt die App ab, statt beim Einlesen den Arbeitsspeicher zu sprengen.
"""

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    certSource: CertSource,
    onZurueck: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var mode by remember { mutableStateOf(settings.mode) }
    var apiUrl by remember { mutableStateOf(settings.apiBaseUrl) }
    var apiKeyUrl by remember { mutableStateOf(settings.apiKeyBaseUrl) }
    var cloudflareUrl by remember { mutableStateOf(settings.cloudflareBaseUrl) }
    var cfClientId by remember { mutableStateOf(settings.cfAccessClientId) }
    var cfClientSecret by remember { mutableStateOf(settings.cfAccessClientSecret) }
    var apiKey by remember { mutableStateOf(settings.apiKey) }
    var apiKeySichtbar by remember { mutableStateOf(false) }
    var certsOk by remember { mutableStateOf(false) }
    var beschaeftigt by remember { mutableStateOf(false) }
    var infoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var restoreBestaetigen by remember { mutableStateOf(false) }

    fun zeige(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    suspend fun pruefeZertifikate(): Boolean =
        runCatching { certSource.readCredentials() }.isSuccess

    LaunchedEffect(Unit) { certsOk = pruefeZertifikate() }

    // Ordner-Auswahl für die mTLS-Zertifikate (Storage Access Framework).
    val ordnerWahl = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching { certSource.uebernehmeOrdner(uri) }
                .onFailure { zeige("Fehler bei der Ordnerauswahl: ${it.meldung()}") }
            scope.launch {
                certsOk = pruefeZertifikate()
                zeige(if (certsOk) "Zertifikate gefunden" else "Keine Zertifikate gefunden")
            }
        }
    }

    // Backup-Export: Ziel-Datei über den System-Speichern-Dialog wählen.
    val backupSpeichern = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            beschaeftigt = true
            scope.launch {
                runCatching {
                    val json = LocalBackupService.exportJson(DemoService(context).exportRows())
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("Datei ließ sich nicht schreiben.")
                    }
                }.fold(
                    onSuccess = { zeige("Backup gespeichert") },
                    onFailure = { zeige("Backup fehlgeschlagen: ${it.meldung()}") },
                )
                beschaeftigt = false
            }
        }
    }

    // Backup-Restore: Quelldatei wählen, validieren, Bestand ersetzen.
    val backupOeffnen = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            beschaeftigt = true
            scope.launch {
                runCatching {
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use {
                            LocalBackupService.leseBegrenzt(it)
                        } ?: error("Datei ließ sich nicht lesen.")
                    }
                    val rows = LocalBackupService.parseUndValidiere(text)
                    DemoService(context).replaceAll(rows)
                    rows.size
                }.fold(
                    onSuccess = { zeige(if (it == 1) "1 Eintrag wiederhergestellt" else "$it Einträge wiederhergestellt") },
                    onFailure = { zeige("Wiederherstellung fehlgeschlagen: ${it.meldung()}") },
                )
                beschaeftigt = false
            }
        }
    }

    Scaffold(
        topBar = { MhKopf(titel = "Einstellungen", onZurueck = onZurueck) },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = Mh.farben.bg,
    ) { innenAbstand ->
        Column(
            modifier = Modifier
                .padding(innenAbstand)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Mh.rand)
                .padding(bottom = Mh.abstand8),
        ) {
            MhGruppenLabel("Datenquelle", Modifier.padding(top = 0.dp))
            ModusZeile(
                gewaehlt = mode == DataSourceMode.API,
                titel = "Server (mTLS-API)",
                untertitel = "Client-Zertifikat, API-Key optional",
            ) { mode = DataSourceMode.API; settings.mode = mode }
            MhTrennlinie()
            ModusZeile(
                gewaehlt = mode == DataSourceMode.API_KEY,
                titel = "Server (API-Key)",
                untertitel = "API-Key empfohlen (ohne Zertifikat)",
            ) { mode = DataSourceMode.API_KEY; settings.mode = mode }
            MhTrennlinie()
            ModusZeile(
                gewaehlt = mode == DataSourceMode.CLOUDFLARE,
                titel = "Server (Cloudflare Access)",
                untertitel = "Service Token, API-Key optional",
            ) { mode = DataSourceMode.CLOUDFLARE; settings.mode = mode }
            MhTrennlinie()
            ModusZeile(
                gewaehlt = mode == DataSourceMode.DEMO,
                titel = "Lokal (SQLite)",
                untertitel = "Einträge bleiben nur auf diesem Gerät",
            ) { mode = DataSourceMode.DEMO; settings.mode = mode }

            // Der API-Key wird in allen Server-Modi mitgesendet, falls
            // hinterlegt – manche Instanzen verlangen mTLS bzw. Cloudflare
            // Access UND Key.
            val apiKeyFeld: @Composable (String?) -> Unit = { hilfe ->
                MhFeld("API-Key", zusatz = "optional", hinweis = hilfe) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            settings.apiKey = it
                        },
                        singleLine = true,
                        textStyle = MhTypo.body,
                        colors = mhFeldFarben(),
                        shape = MhFeldForm,
                        visualTransformation = if (apiKeySichtbar) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                        trailingIcon = {
                            MhSymbolButton(
                                if (apiKeySichtbar) R.drawable.ic_mh_eye_off else R.drawable.ic_mh_eye,
                                if (apiKeySichtbar) "Verbergen" else "Anzeigen",
                                { apiKeySichtbar = !apiKeySichtbar },
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (mode == DataSourceMode.API_KEY) {
                MhGruppenLabel("Server (API-Key)")
                Column(verticalArrangement = Arrangement.spacedBy(Mh.abstand4)) {
                    UrlFeld(wert = apiKeyUrl, onAenderung = {
                        apiKeyUrl = it
                        settings.apiKeyBaseUrl = it
                    })
                    apiKeyFeld("Empfohlen. Ohne API-Key nur für interne Testzwecke.")
                }
            }

            // Cloudflare Access prüft das Service Token am Rand und reicht die
            // Anfrage erst danach an den Server weiter. Der API-Key ist wie im
            // mTLS-Modus optional.
            if (mode == DataSourceMode.CLOUDFLARE) {
                MhGruppenLabel("Server (Cloudflare Access)")
                Column(verticalArrangement = Arrangement.spacedBy(Mh.abstand4)) {
                    UrlFeld(wert = cloudflareUrl, onAenderung = {
                        cloudflareUrl = it
                        settings.cloudflareBaseUrl = it
                    })
                    GeheimFeld(
                        wert = cfClientId,
                        titel = "Client-ID",
                        hinweis = "Client-ID des Service Tokens, endet üblicherweise auf „.access“.",
                        onAenderung = {
                            cfClientId = it
                            settings.cfAccessClientId = it
                        },
                    )
                    GeheimFeld(
                        wert = cfClientSecret,
                        titel = "Client-Secret",
                        hinweis = "Beide Teile nötig. Service Tokens laufen ab, " +
                            "standardmäßig nach einem Jahr.",
                        onAenderung = {
                            cfClientSecret = it
                            settings.cfAccessClientSecret = it
                        },
                    )
                    apiKeyFeld(null)
                }
            }

            if (mode == DataSourceMode.API) {
                MhGruppenLabel("Server (mTLS-API)")
                Column(verticalArrangement = Arrangement.spacedBy(Mh.abstand4)) {
                    UrlFeld(wert = apiUrl, onAenderung = {
                        apiUrl = it
                        settings.apiBaseUrl = it
                    })
                    MhHinweis(
                        certSource.locationLabel ?: "Kein Ordner ausgewählt",
                        titel = if (certsOk) "Zertifikate gefunden" else "Keine Zertifikate gefunden",
                        art = if (certsOk) MhHinweisArt.Erfolg else MhHinweisArt.Fehler,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Mh.abstand2),
                        verticalArrangement = Arrangement.spacedBy(Mh.abstand2),
                    ) {
                        MhZweitButton(
                            "Zertifikats-Ordner wählen",
                            { ordnerWahl.launch(null) },
                            symbol = R.drawable.ic_mh_folder,
                        )
                        MhTextButton("Erneut prüfen", {
                            scope.launch {
                                certsOk = pruefeZertifikate()
                                zeige(if (certsOk) "Zertifikate gefunden" else "Keine Zertifikate gefunden")
                            }
                        }, symbol = R.drawable.ic_mh_refresh)
                    }
                    apiKeyFeld(null)
                }
            }

            if (mode == DataSourceMode.DEMO) {
                MhGruppenLabel("Backup")
                Column(verticalArrangement = Arrangement.spacedBy(Mh.abstand2)) {
                    MhZweitButton(
                        if (beschaeftigt) "Bitte warten …" else "Backup speichern",
                        { backupSpeichern.launch(LocalBackupService.dateiname()) },
                        symbol = R.drawable.ic_mh_save,
                        enabled = !beschaeftigt,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MhZweitButton(
                        "Backup wiederherstellen",
                        { restoreBestaetigen = true },
                        symbol = R.drawable.ic_mh_undo,
                        enabled = !beschaeftigt,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Im Dateidialog zum Beispiel Google Drive als Ziel wählen.",
                        style = MhTypo.small,
                        color = Mh.farben.textSecondary,
                    )
                }
            }

            MhGruppenLabel("Erklärung")
            MhListenZeile(
                "Aufbau API",
                symbol = R.drawable.ic_mh_cloud,
                pfeil = true,
                onClick = { infoDialog = "Aufbau API" to API_INFO_TEXT.trim() },
            )
            MhTrennlinie()
            MhListenZeile(
                "Aufbau Datenbank",
                symbol = R.drawable.ic_mh_file,
                pfeil = true,
                onClick = { infoDialog = "Aufbau Datenbank" to DB_INFO_TEXT.trim() },
            )
        }
    }

    infoDialog?.let { (titel, text) ->
        InfoDialog(titel = titel, text = text, onSchliessen = { infoDialog = null })
    }

    if (restoreBestaetigen) {
        AlertDialog(
            shape = MaterialTheme.shapes.extraLarge,
            onDismissRequest = { restoreBestaetigen = false },
            title = { Text("Backup wiederherstellen?", style = MhTypo.h2) },
            text = {
                Text(
                    "Alle aktuell lokal gespeicherten Einträge werden durch den Inhalt " +
                        "des Backups ersetzt. Dieser Vorgang kann nicht rückgängig gemacht werden.",
                    style = MhTypo.body,
                )
            },
            confirmButton = {
                MhTextButton("Backup auswählen", {
                    restoreBestaetigen = false
                    backupOeffnen.launch(arrayOf("application/json"))
                })
            },
            dismissButton = { MhTextButton("Abbrechen", { restoreBestaetigen = false }) },
        )
    }
}

/** Auswahlzeile mit Optionsfeld: Titel, Nebentext, ganze Zeile tippbar. */
@Composable
private fun ModusZeile(
    gewaehlt: Boolean,
    titel: String,
    untertitel: String,
    onWahl: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = gewaehlt, role = Role.RadioButton, onClick = onWahl)
            .padding(vertical = Mh.abstand2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = gewaehlt,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = Mh.farben.primary,
                unselectedColor = Mh.farben.borderStrong,
            ),
        )
        Spacer(Modifier.width(Mh.abstand3))
        Column {
            Text(titel, style = MhTypo.body.copy(fontWeight = FontWeight.Medium), color = Mh.farben.textStrong)
            Text(untertitel, style = MhTypo.small, color = Mh.farben.textSecondary)
        }
    }
}

/**
 * Verdecktes Eingabefeld mit Auge zum Aufdecken – für die beiden Hälften des
 * Cloudflare Service Tokens.
 */
@Composable
private fun GeheimFeld(
    wert: String,
    titel: String,
    hinweis: String,
    onAenderung: (String) -> Unit,
) {
    var sichtbar by remember { mutableStateOf(false) }
    MhFeld(titel, hinweis = hinweis) {
        OutlinedTextField(
            value = wert,
            onValueChange = onAenderung,
            singleLine = true,
            textStyle = MhTypo.body,
            colors = mhFeldFarben(),
            shape = MhFeldForm,
            visualTransformation = if (sichtbar) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            trailingIcon = {
                MhSymbolButton(
                    if (sichtbar) R.drawable.ic_mh_eye_off else R.drawable.ic_mh_eye,
                    if (sichtbar) "Verbergen" else "Anzeigen",
                    { sichtbar = !sichtbar },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Eingabefeld für eine API-Basis-URL. */
@Composable
private fun UrlFeld(wert: String, onAenderung: (String) -> Unit) {
    MhFeld("API-URL", hinweis = "Basis-URL der API inkl. abschließendem /") {
        OutlinedTextField(
            value = wert,
            onValueChange = onAenderung,
            singleLine = true,
            textStyle = MhTypo.body,
            colors = mhFeldFarben(),
            shape = MhFeldForm,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
