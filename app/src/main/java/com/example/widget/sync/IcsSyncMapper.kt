package com.example.widget.sync

import com.example.widget.data.CalendarEvent
import com.example.widget.data.CalendarSubscription
import com.example.widget.data.EventSourceType
import com.example.widget.ics.ParsedCalendar

/** Convierte los eventos parseados de una suscripción en filas de Room con claves propias. */
object IcsSyncMapper {

    fun sourceKey(subscriptionId: String, originalSourceKey: String): String =
        "url:$subscriptionId|$originalSourceKey"

    fun map(subscription: CalendarSubscription, parsed: ParsedCalendar): List<CalendarEvent> =
        parsed.events
            .map { event ->
                event.toCalendarEvent(colorHex = subscription.colorHex).copy(
                    calendarName = subscription.name,
                    sourceKey = sourceKey(subscription.id, event.sourceKey),
                    sourceType = EventSourceType.URL,
                    sourceId = subscription.id,
                )
            }
            .distinctBy { it.sourceKey }
}
