package com.example.widget.sync

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class HttpIcsDownloaderTest {

    private fun serveOnce(statusLine: String, body: String, block: (String) -> Unit) {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val worker = thread(start = true, isDaemon = true, name = "ics-test-server") {
            runCatching {
                server.accept().use { socket ->
                    socket.soTimeout = 5_000
                    val reader = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    val header = "HTTP/1.1 $statusLine\r\n" +
                        "Content-Type: text/calendar; charset=utf-8\r\n" +
                        "Content-Length: ${bytes.size}\r\n" +
                        "Connection: close\r\n\r\n"
                    val output = socket.getOutputStream()
                    output.write(header.toByteArray(Charsets.ISO_8859_1))
                    output.write(bytes)
                    output.flush()
                }
            }
        }
        try {
            block("http://127.0.0.1:${server.localPort}/calendario.ics")
        } finally {
            runCatching { server.close() }
            worker.join(3_000)
        }
    }

    @Test
    fun `descarga el texto utf8 del calendario`() {
        val body = "BEGIN:VCALENDAR\r\nX-WR-CALNAME:Reunión\r\nEND:VCALENDAR\r\n"
        serveOnce("200 OK", body) { url ->
            val text = runBlocking { HttpIcsDownloader().fetch(url) }
            assertEquals(body, text)
        }
    }

    @Test
    fun `un codigo http de error lanza una excepcion con el codigo`() {
        serveOnce("404 Not Found", "no encontrado") { url ->
            val error = assertThrows(IOException::class.java) {
                runBlocking { HttpIcsDownloader().fetch(url) }
            }
            assertTrue(error.message.orEmpty().contains("404"))
        }
    }

    @Test
    fun `un archivo mayor que el limite se rechaza`() {
        serveOnce("200 OK", "BEGIN:VCALENDAR\n" + "x".repeat(100)) { url ->
            val error = assertThrows(IOException::class.java) {
                runBlocking { HttpIcsDownloader(maxBytes = 20).fetch(url) }
            }
            assertTrue(error.message.orEmpty().contains("tamaño"))
        }
    }
}
