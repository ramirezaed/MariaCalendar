package com.example.widget.ui

import com.example.widget.ics.ParsedCalendar
import com.example.widget.ics.ParsedEvent
import com.example.widget.model.EventPalette
import com.example.widget.util.DateFormats
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale

/**
 * Estado de la pantalla «Seleccionar eventos a importar». Es un modelo puro (sin Compose ni
 * Android) para poder probar los filtros y la resolución de colores en tests JVM.
 *
 * La selección se guarda por `sourceKey`, así que se mantiene al cambiar de filtro o búsqueda.
 * [batchPalette] solo se usa cuando el usuario elige un color común; si es `null` cada calendario
 * conserva su color y las categorías con color propio lo mantienen.
 */
data class ImportPreviewState(
    val parsed: ParsedCalendar,
    val selectedKeys: Set<String> = parsed.events.map { it.sourceKey }.toSet(),
    val searchQuery: String = "",
    val category: String? = null,
    val onlyFuture: Boolean = false,
    val batchPalette: EventPalette? = null,
    val categoryPalettes: Map<String, EventPalette> = emptyMap(),
    val calendarPalettes: Map<String, EventPalette> =
        parsed.calendarNames.associateWith { EventPalette.LAVENDER },
) {

    /** Categorías del archivo o, si no trae `CATEGORIES`, prefijos repetidos en los títulos. */
    val categories: List<String> = parsed.categories.ifEmpty {
        derivePrefixCategories(parsed.events)
    }

    fun effectiveCategories(event: ParsedEvent): List<String> {
        if (event.categories.isNotEmpty()) return event.categories
        val prefix = prefixCategory(event.title) ?: return emptyList()
        return listOf(prefix).filter { prefix in categories }
    }

    /** Eventos que cumplen la búsqueda, la categoría y el filtro «desde hoy». */
    fun visibleEvents(today: LocalDate = LocalDate.now()): List<ParsedEvent> {
        val needle = searchQuery.searchKey()
        return parsed.events.filter { event ->
            val matchesCategory = category == null ||
                effectiveCategories(event).any { it.equals(category, ignoreCase = true) }
            val matchesDate = !onlyFuture ||
                (DateFormats.parseDateOrNull(event.date) ?: LocalDate.MAX) >= today
            val matchesQuery = needle.isEmpty() || event.searchKey().contains(needle)
            matchesCategory && matchesDate && matchesQuery
        }
    }

    /** `true` si todos los eventos visibles con los filtros actuales ya están marcados. */
    fun allVisibleSelected(today: LocalDate = LocalDate.now()): Boolean {
        val visible = visibleEvents(today)
        return visible.isNotEmpty() && visible.all { it.sourceKey in selectedKeys }
    }

    /**
     * Marca o desmarca únicamente los eventos visibles. Si ya estaban todos marcados, los quita;
     * en caso contrario los añade. El resto de la selección se conserva.
     */
    fun toggleVisibleSelection(today: LocalDate = LocalDate.now()): ImportPreviewState {
        val visibleKeys = visibleEvents(today).map { it.sourceKey }.toSet()
        if (visibleKeys.isEmpty()) return this
        return if (allVisibleSelected(today)) {
            copy(selectedKeys = selectedKeys - visibleKeys)
        } else {
            copy(selectedKeys = selectedKeys + visibleKeys)
        }
    }

    /**
     * Color final de un evento: primero el color explícito de su categoría, luego el color común
     * del lote y, si no hay ninguno, el color de su calendario.
     */
    fun colorFor(event: ParsedEvent): EventPalette {
        val categoryColor = effectiveCategories(event)
            .firstNotNullOfOrNull { categoryPalettes[it] }
        return categoryColor
            ?: batchPalette
            ?: calendarPalettes[event.calendarName]
            ?: EventPalette.LAVENDER
    }
}

private fun ParsedEvent.searchKey(): String = buildString {
    append(title)
    append(' ')
    append(description.orEmpty())
    append(' ')
    append(categories.joinToString(" "))
    append(' ')
    append(calendarName)
}.searchKey()

/** Minúsculas y sin tildes: «Reunión» se encuentra buscando «reunion». */
internal fun String.searchKey(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(DIACRITICS, "")
        .lowercase(Locale.ROOT)

private fun prefixCategory(title: String): String? {
    val colon = title.indexOf(':')
    val dash = title.indexOf(" - ")
    val index = listOf(colon, dash).filter { it > 0 }.minOrNull() ?: return null
    return title.substring(0, index).trim().takeIf { it.length in 2..30 }
}

/** Agrupa títulos con el mismo prefijo («Trabajo: reunión», «Trabajo: informe»). */
private fun derivePrefixCategories(events: List<ParsedEvent>): List<String> {
    val counts = events
        .map { it.title }
        .distinct()
        .mapNotNull(::prefixCategory)
        .groupingBy { it }
        .eachCount()
    return counts.filterValues { it >= 2 }.keys.sortedBy { it.lowercase(Locale.ROOT) }
}

private val DIACRITICS = Regex("\\p{M}+")
