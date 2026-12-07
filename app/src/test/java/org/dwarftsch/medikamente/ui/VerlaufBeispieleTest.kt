package org.dwarftsch.medikamente.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Die Beispielantworten, die die App ohne Server zeigt (lokale Datenbank):
 * für jeden Zeitraum der Ansicht muss eine lesbare Antwort mitgeliefert sein.
 */
class VerlaufBeispieleTest {
    @Test
    fun `zu jedem Zeitraum gibt es eine lesbare Beispielantwort`() {
        for (zeitraum in VERLAUF_ZEITRAEUME) {
            // Tests laufen im Modulordner.
            val text = File("src/main/assets/verlauf/medikamente-$zeitraum.json").readText()
            val zustand = beispielVerlauf(text)
            assertTrue("Beispiel für $zeitraum", zustand is VerlaufZustand.Daten && zustand.beispiel)
            val antwort = (zustand as VerlaufZustand.Daten).antwort
            assertEquals(VERLAUF_VERSION, antwort.version)
            assertEquals("medikamente", antwort.app)
            assertEquals(zeitraum, antwort.zeitraum)
            assertTrue(antwort.diagramme.isNotEmpty() && antwort.diagramme.all { it.bekannt })
        }
    }

    @Test
    fun `der Standard-Zeitraum ist 30 Tage`() {
        assertEquals("30t", HomeUiState().verlaufZeitraum)
        assertTrue(HomeUiState().verlaufZeitraum in VERLAUF_ZEITRAEUME)
    }
}
