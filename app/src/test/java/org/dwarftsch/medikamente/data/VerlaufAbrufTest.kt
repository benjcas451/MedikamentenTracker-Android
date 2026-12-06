package org.dwarftsch.medikamente.data

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.dwarftsch.medikamente.ui.VerlaufLeser
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * Der Abruf für die Ansicht „Verlauf“ gegen einen nachgestellten Server:
 * richtige Adresse, Schutz wie bei den übrigen Aufrufen, Fehler als Meldung.
 * Die Antwort ist ein erfundenes Beispiel nach Vertrag.
 */
class VerlaufAbrufTest {
    private lateinit var server: MockWebServer

    @Before fun start() { server = MockWebServer().apply { start() } }
    @After fun stopp() { server.shutdown() }

    private fun adresse() = server.url("/medikamenten-tracker/").toString()
    private fun dienst() = ApiService(baseUrl = adresse(), apiKey = "test-schluessel")
    /** Die mitgelieferte Beispielantwort der App (Tests laufen im Modulordner). */
    private fun beispiel(name: String) = java.io.File("src/main/assets/verlauf/$name.json").readText()

    @Test
    fun `fragt den Verlauf mit Zeitraum und Schluessel ab`() = runBlocking {
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(beispiel("medikamente-30t")))
        val antwort = VerlaufLeser.lesen(dienst().getVerlauf("30t"))
        val anfrage = server.takeRequest()
        assertEquals("GET", anfrage.method)
        assertEquals("/medikamenten-tracker/api.php?action=verlauf&zeitraum=30t", anfrage.path)
        assertEquals("test-schluessel", anfrage.getHeader("X-API-Key"))
        assertNull(anfrage.getHeader(CloudflareServiceToken.HEADER_ID))
        assertEquals("medikamente", antwort.app)
        assertEquals(30, antwort.achse.size)
        assertEquals(listOf("balken", "kreis"), antwort.diagramme.map { it.art })
    }

    @Test
    fun `hinter Cloudflare Access geht das Service Token mit`() = runBlocking {
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(beispiel("medikamente-30t")))
        ApiService(
            baseUrl = adresse(),
            apiKey = "test-schluessel",
            cfToken = CloudflareServiceToken("test-id.access", "test-geheimnis"),
        ).getVerlauf("6m")
        val anfrage = server.takeRequest()
        assertEquals("/medikamenten-tracker/api.php?action=verlauf&zeitraum=6m", anfrage.path)
        assertEquals("test-id.access", anfrage.getHeader(CloudflareServiceToken.HEADER_ID))
        assertEquals("test-geheimnis", anfrage.getHeader(CloudflareServiceToken.HEADER_SECRET))
        assertEquals("test-schluessel", anfrage.getHeader("X-API-Key"))
    }

    @Test
    fun `Fehler des Servers kommt als Meldung mit Statuscode`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"Unbekannter Zeitraum"}"""))
        try {
            dienst().getVerlauf("9x")
            fail("Fehler erwartet")
        } catch (e: ApiException) {
            assertEquals(400, e.statusCode)
            assertTrue(e.message.orEmpty().contains("Unbekannter Zeitraum"))
        }
    }

    @Test
    fun `fehlende Verbindung ist ein Netzwerkfehler`() = runBlocking {
        val adresse = adresse()
        server.shutdown()
        try {
            ApiService(baseUrl = adresse, apiKey = "test-schluessel").getVerlauf("30t")
            fail("Fehler erwartet")
        } catch (e: Exception) {
            assertTrue(Netzfehler.aus(e) != null)
        }
    }

    @Test
    fun `lokale Datenbank hat keinen Server und liefert nichts`() = runBlocking {
        val ohneServer = object : MedService {
            override suspend fun getStats() = throw UnsupportedOperationException()
            override suspend fun getEntries(limit: Int?) = throw UnsupportedOperationException()
            override suspend fun addEntry(medikament: String, time: java.time.Instant?) = throw UnsupportedOperationException()
            override suspend fun deleteEntry(id: Long) = throw UnsupportedOperationException()
            override suspend fun undoLast() = throw UnsupportedOperationException()
            override fun dispose() = Unit
        }
        assertNull(ohneServer.getVerlauf("30t"))
    }
}
