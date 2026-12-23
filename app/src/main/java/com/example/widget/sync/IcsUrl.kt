package com.example.widget.sync

import java.net.URI
import java.util.Locale

/** Normaliza los enlaces de calendario pegados por el usuario antes de descargarlos. */
object IcsUrl {

    private const val HTTPS = "https://"
    private const val WEBCAL = "webcal://"
    private const val WEBCALS = "webcals://"

    /**
     * Acepta `https://…`, `webcal://…` y `webcals://…`. Los dos últimos se convierten a `https://`
     * porque Android no sabe descargar el esquema `webcal`. Lanza [IllegalArgumentException] con
     * un mensaje legible si el enlace no es válido.
     */
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Escribe el enlace del calendario .ics.")
        }
        val lower = trimmed.lowercase(Locale.ROOT)
        val normalized = when {
            lower.startsWith(WEBCAL) -> HTTPS + trimmed.substring(WEBCAL.length)
            lower.startsWith(WEBCALS) -> HTTPS + trimmed.substring(WEBCALS.length)
            lower.startsWith(HTTPS) -> trimmed
            else -> throw IllegalArgumentException("El enlace debe empezar por https:// o webcal://.")
        }
        val uri = runCatching { URI(normalized) }.getOrNull()
        if (uri == null || uri.host.isNullOrBlank()) {
            throw IllegalArgumentException("El enlace no es válido. Revisa el dominio.")
        }
        return normalized
    }
}
