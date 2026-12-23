package com.example.widget.ics

import com.example.widget.model.EventPalette
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

/**
 * Parser de iCalendar pensado para exportaciones de Google Calendar.
 *
 * Soporta líneas plegadas, eventos de día completo, zonas horarias, eventos de varios días,
 * DURATION, RRULE (DAILY/WEEKLY/MONTHLY/YEARLY con BYDAY, BYMONTHDAY, BYMONTH, COUNT y UNTIL),
 * EXDATE, RDATE, RECURRENCE-ID y eventos cancelados.
 *
 * Las repeticiones se expanden a una ventana de [monthsBack] meses hacia atrás y [monthsForward]
 * hacia delante para que la base local no crezca sin límite.
 */
class IcsParser(
    private val displayZone: ZoneId = ZoneId.systemDefault(),
    private val today: LocalDate = LocalDate.now(displayZone),
    private val monthsBack: Long = 18,
    private val monthsForward: Long = 24,
) {

    private val windowStart: LocalDate = today.minusMonths(monthsBack)
    private val windowEnd: LocalDate = today.plusMonths(monthsForward)

    fun parse(
        rawText: String,
        fallbackCalendarName: String = "Calendario importado",
    ): ParsedCalendar {
        val safeFallback = fallbackCalendarName
            .substringBeforeLast('.')
            .ifBlank { "Calendario importado" }
        val (rawEvents, invalidCount) = parseRawEvents(
            lines = unfold(rawText.removePrefix("\uFEFF")),
            fallbackCalendarName = safeFallback,
        )

        // Las recurrencias modificadas (RECURRENCE-ID) se emiten como eventos sueltos y también
        // excluyen la ocurrencia original del evento maestro.
        val overrideKeysByUid: Map<String, Set<String>> = rawEvents
            .filter { it.recurrenceId != null }
            .groupBy { it.uid }
            .mapValues { (_, events) ->
                events.mapNotNull { it.recurrenceId?.key(displayZone) }.toSet()
            }

        val output = LinkedHashMap<String, ParsedEvent>()
        rawEvents.forEach { raw ->
            if (raw.cancelled) return@forEach
            when {
                raw.recurrenceId != null -> {
                    emitSingle(
                        raw = raw,
                        occurrence = raw.start.asOccurrence(raw),
                        identityKey = raw.recurrenceId.key(displayZone),
                        output = output,
                    )
                }

                raw.rule != null -> {
                    emitRecurring(
                        raw = raw,
                        overriddenKeys = overrideKeysByUid[raw.uid].orEmpty(),
                        output = output,
                    )
                }

                else -> {
                    emitSingle(
                        raw = raw,
                        occurrence = raw.start.asOccurrence(raw),
                        identityKey = raw.start.key(displayZone),
                        output = output,
                    )
                }
            }
        }

        val events = output.values.sortedWith(
            compareBy<ParsedEvent>(
                { it.date },
                { if (it.allDay) 0 else 1 },
                { it.startTime },
                { it.title.lowercase(Locale.ROOT) },
            )
        )
        val calendarNames = events
            .map { it.calendarName }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedBy { it.lowercase(Locale.ROOT) }

        return ParsedCalendar(
            events = events,
            calendarNames = calendarNames,
            skipped = invalidCount + rawEvents.count { it.cancelled },
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Emisión de eventos
    // ---------------------------------------------------------------------------------------------

    private fun emitRecurring(
        raw: RawEvent,
        overriddenKeys: Set<String>,
        output: MutableMap<String, ParsedEvent>,
    ) {
        val eventZone = (raw.start as? TimedTemporal)?.zone ?: displayZone
        val excluded = buildSet {
            raw.exDates.forEach { add(it.key(displayZone)) }
            addAll(overriddenKeys)
        }

        val occurrences = expandRule(raw, eventZone)
        occurrences.forEach { occurrence ->
            val identity = occurrence.identityKey(eventZone, displayZone)
            if (identity !in excluded) {
                emitOccurrence(raw, occurrence, identity, output)
            }
        }

        // RDATE añade instancias explícitas que no forman parte de RRULE.
        raw.rDates.forEach { rDate ->
            val occurrence = rDate.asOccurrence(raw) ?: return@forEach
            if (occurrence.date < windowStart || occurrence.date > windowEnd) return@forEach
            val identity = occurrence.identityKey(eventZone, displayZone)
            if (identity !in excluded) {
                emitOccurrence(raw, occurrence, identity, output)
            }
        }
    }

    private fun emitSingle(
        raw: RawEvent,
        occurrence: Occurrence?,
        identityKey: String,
        output: MutableMap<String, ParsedEvent>,
    ) {
        if (occurrence == null) return
        emitOccurrence(raw, occurrence, identityKey, output)
    }

    private fun emitOccurrence(
        raw: RawEvent,
        occurrence: Occurrence,
        identityKey: String,
        output: MutableMap<String, ParsedEvent>,
    ) {
        if (occurrence.isAllDay) {
            val days = raw.allDayLength()
            repeat(days.toInt().coerceAtMost(MAX_ALL_DAY_SEGMENTS)) { offset ->
                val date = occurrence.date.plusDays(offset.toLong())
                addEvent(
                    output = output,
                    raw = raw,
                    date = date,
                    startTime = "00:00",
                    endTime = "23:59",
                    allDay = true,
                    identityKey = identityKey,
                )
            }
            return
        }

        val eventZone = (raw.start as? TimedTemporal)?.zone ?: displayZone
        val startZoned = occurrence.dateTime.atZone(eventZone)
        val durationSeconds = raw.timedDurationSeconds()
        val startDisplay = startZoned.withZoneSameInstant(displayZone).toLocalDateTime()
        val endDisplay = startZoned
            .plusSeconds(durationSeconds)
            .withZoneSameInstant(displayZone)
            .toLocalDateTime()

        if (startDisplay.toLocalDate() == endDisplay.toLocalDate()) {
            addEvent(
                output = output,
                raw = raw,
                date = startDisplay.toLocalDate(),
                startTime = startDisplay.toLocalTime().format(HOUR_MINUTE),
                endTime = endDisplay.toLocalTime().format(HOUR_MINUTE),
                allDay = false,
                identityKey = identityKey,
            )
            return
        }

        var day = startDisplay.toLocalDate()
        val lastDay = endDisplay.toLocalDate()
        var guard = 0
        while (day <= lastDay && guard < MAX_ALL_DAY_SEGMENTS) {
            val endsAtMidnight = day == lastDay && endDisplay.toLocalTime() == LocalTime.MIDNIGHT
            if (endsAtMidnight && lastDay > startDisplay.toLocalDate()) break

            val startTime = if (day == startDisplay.toLocalDate()) {
                startDisplay.toLocalTime()
            } else {
                LocalTime.MIDNIGHT
            }
            val endTime = if (day == lastDay) {
                endDisplay.toLocalTime()
            } else {
                LocalTime.of(23, 59)
            }

            addEvent(
                output = output,
                raw = raw,
                date = day,
                startTime = startTime.format(HOUR_MINUTE),
                endTime = endTime.format(HOUR_MINUTE),
                allDay = false,
                identityKey = identityKey,
            )
            day = day.plusDays(1)
            guard++
        }
    }

    private fun addEvent(
        output: MutableMap<String, ParsedEvent>,
        raw: RawEvent,
        date: LocalDate,
        startTime: String,
        endTime: String,
        allDay: Boolean,
        identityKey: String,
    ) {
        val sourceKey = buildString {
            append(raw.calendarName)
            append('|')
            append(raw.uid)
            append('|')
            append(identityKey)
            append('|')
            append(date)
        }
        output[sourceKey] = ParsedEvent(
            title = raw.title,
            date = date.toString(),
            startTime = startTime,
            endTime = endTime,
            allDay = allDay,
            calendarName = raw.calendarName,
            sourceKey = sourceKey,
            categories = raw.categories,
            description = raw.description,
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Expansión de recurrencias
    // ---------------------------------------------------------------------------------------------

    private fun expandRule(raw: RawEvent, eventZone: ZoneId): List<Occurrence> {
        val rule = raw.rule ?: return emptyList()
        val start = raw.start
        val startDate = start.date
        val startTime = (start as? TimedTemporal)?.value?.toLocalTime() ?: LocalTime.MIDNIGHT
        val timedUntil = (rule.until as? TimedTemporal)?.inZone(eventZone)
        val dateUntil = rule.until?.date
        val stopDate = minOf(windowEnd, dateUntil ?: windowEnd)
        if (startDate > stopDate) return emptyList()

        val result = mutableListOf<Occurrence>()
        var produced = 0
        var stopped = false
        var iterations = 0

        fun addCandidate(date: LocalDate) {
            if (stopped || date < startDate || date > stopDate) return
            val dateTime = date.atTime(startTime)
            if (timedUntil != null && dateTime.isAfter(timedUntil)) {
                stopped = true
                return
            }
            if (rule.count != null && produced >= rule.count) {
                stopped = true
                return
            }
            produced++
            if (date >= windowStart && date <= windowEnd) {
                result += Occurrence(
                    date = date,
                    dateTime = dateTime,
                    isAllDay = start is DateTemporal,
                )
            }
        }

        when (rule.frequency) {
            Frequency.DAILY -> {
                var cursor = startDate
                while (!stopped && cursor <= stopDate && iterations < MAX_ITERATIONS) {
                    if (matchesCommonFilters(cursor, rule)) addCandidate(cursor)
                    cursor = cursor.plusDays(rule.interval.toLong())
                    iterations++
                }
            }

            Frequency.WEEKLY -> {
                val weekStart = startDate.with(
                    TemporalAdjusters.previousOrSame(rule.weekStart)
                )
                val weekDays = rule.byDay.ifEmpty {
                    listOf(ByDaySpec(ordinal = null, dayOfWeek = startDate.dayOfWeek))
                }
                var week = weekStart
                while (!stopped && week <= stopDate && iterations < MAX_ITERATIONS) {
                    val candidates = weekDays
                        .map { week.with(TemporalAdjusters.nextOrSame(it.dayOfWeek)) }
                        .distinct()
                        .sorted()
                    candidates.forEach { date ->
                        if (!stopped && date >= startDate && date <= stopDate &&
                            matchesCommonFilters(date, rule)
                        ) {
                            addCandidate(date)
                        }
                    }
                    week = week.plusWeeks(rule.interval.toLong())
                    iterations++
                }
            }

            Frequency.MONTHLY -> {
                var month = YearMonth.from(startDate)
                while (!stopped && month.atDay(1) <= stopDate && iterations < MAX_ITERATIONS) {
                    if (rule.byMonth.isEmpty() || month.monthValue in rule.byMonth) {
                        monthlyCandidates(month, rule, startDate.dayOfMonth)
                            .filter { it >= startDate }
                            .forEach { addCandidate(it) }
                    }
                    month = month.plusMonths(rule.interval.toLong())
                    iterations++
                }
            }

            Frequency.YEARLY -> {
                var year = startDate.year
                while (!stopped && LocalDate.of(year, 1, 1) <= stopDate &&
                    iterations < MAX_ITERATIONS
                ) {
                    val months = rule.byMonth.ifEmpty { listOf(startDate.monthValue) }.sorted()
                    months.forEach { monthValue ->
                        if (!stopped && monthValue in 1..12) {
                            monthlyCandidates(
                                month = YearMonth.of(year, monthValue),
                                rule = rule,
                                fallbackDay = startDate.dayOfMonth,
                            )
                                .filter { it >= startDate }
                                .forEach { addCandidate(it) }
                        }
                    }
                    year += rule.interval
                    iterations++
                }
            }
        }

        return result
    }

    private fun matchesCommonFilters(date: LocalDate, rule: RecurrenceRule): Boolean {
        if (rule.byMonth.isNotEmpty() && date.monthValue !in rule.byMonth) return false
        if (rule.byMonthDay.isNotEmpty()) {
            val monthDays = rule.byMonthDay
                .mapNotNull { resolveMonthDay(date.year, date.monthValue, it) }
                .toSet()
            if (date !in monthDays) return false
        }
        if (rule.byDay.isNotEmpty() &&
            rule.byDay.none { it.dayOfWeek == date.dayOfWeek }
        ) {
            return false
        }
        return true
    }

    private fun monthlyCandidates(
        month: YearMonth,
        rule: RecurrenceRule,
        fallbackDay: Int,
    ): List<LocalDate> {
        val byMonthDay = if (rule.byMonthDay.isEmpty()) {
            emptySet()
        } else {
            rule.byMonthDay
                .mapNotNull { resolveMonthDay(month.year, month.monthValue, it) }
                .toSet()
        }

        val byDay = if (rule.byDay.isEmpty()) {
            emptySet()
        } else {
            rule.byDay.flatMap { spec ->
                if (spec.ordinal == null) {
                    (1..month.lengthOfMonth()).mapNotNull { day ->
                        val date = month.atDay(day)
                        date.takeIf { it.dayOfWeek == spec.dayOfWeek }
                    }
                } else {
                    listOfNotNull(nthWeekdayOfMonth(month, spec))
                }
            }.toSet()
        }

        val days = when {
            byMonthDay.isNotEmpty() && byDay.isNotEmpty() -> byMonthDay intersect byDay
            byMonthDay.isNotEmpty() -> byMonthDay
            byDay.isNotEmpty() -> byDay
            else -> setOfNotNull(resolveMonthDay(month.year, month.monthValue, fallbackDay))
        }
        return days.sorted()
    }

    private fun resolveMonthDay(year: Int, month: Int, value: Int): LocalDate? {
        val length = YearMonth.of(year, month).lengthOfMonth()
        val day = when {
            value > 0 -> value
            value < 0 -> length + value + 1
            else -> return null
        }
        return if (day in 1..length) LocalDate.of(year, month, day) else null
    }

    private fun nthWeekdayOfMonth(month: YearMonth, spec: ByDaySpec): LocalDate? {
        val ordinal = spec.ordinal ?: return null
        val date = if (ordinal > 0) {
            val first = month.atDay(1).with(TemporalAdjusters.nextOrSame(spec.dayOfWeek))
            first.plusWeeks((ordinal - 1).toLong())
        } else {
            val last = month.atEndOfMonth()
                .with(TemporalAdjusters.previousOrSame(spec.dayOfWeek))
            last.minusWeeks((-ordinal - 1).toLong())
        }
        return date.takeIf { YearMonth.from(it) == month }
    }

    // ---------------------------------------------------------------------------------------------
    // Parseo de componentes y propiedades
    // ---------------------------------------------------------------------------------------------

    private fun parseRawEvents(
        lines: List<String>,
        fallbackCalendarName: String,
    ): Pair<List<RawEvent>, Int> {
        val stack = ArrayDeque<String>()
        val events = mutableListOf<RawEvent>()
        var currentCalendarName: String? = null
        var builder: EventBuilder? = null
        var invalid = 0

        lines.forEach { line ->
            val content = splitContentLine(line) ?: return@forEach
            when (content.name) {
                "BEGIN" -> {
                    val component = content.value.trim().uppercase(Locale.ROOT)
                    stack.addLast(component)
                    when (component) {
                        "VCALENDAR" -> currentCalendarName = null
                        "VEVENT" -> builder = EventBuilder()
                    }
                }

                "END" -> {
                    val component = content.value.trim().uppercase(Locale.ROOT)
                    if (component == "VEVENT" && builder != null) {
                        val raw = builder?.build(
                            calendarName = currentCalendarName ?: fallbackCalendarName,
                            displayZone = displayZone,
                        )
                        if (raw == null) invalid++ else events += raw
                        builder = null
                    }
                    if (stack.lastOrNull() == component) {
                        stack.removeLast()
                    } else if (stack.isNotEmpty()) {
                        stack.removeLast()
                    }
                }

                "X-WR-CALNAME" -> {
                    if (stack.lastOrNull() == "VCALENDAR") {
                        currentCalendarName = unescapeText(content.value).trim()
                            .ifBlank { null }
                    }
                }

                else -> {
                    if (stack.lastOrNull() == "VEVENT") {
                        builder?.accept(content)
                    }
                }
            }
        }

        return events to invalid
    }

    private fun splitContentLine(line: String): ContentLine? {
        val colonIndex = indexOfOutsideQuotes(line, ':')
        if (colonIndex <= 0) return null
        val head = line.substring(0, colonIndex)
        val value = line.substring(colonIndex + 1)
        val headParts = splitOutsideQuotes(head, ';')
        if (headParts.isEmpty()) return null

        val name = headParts.first().trim().uppercase(Locale.ROOT)
        if (name.isEmpty()) return null

        val params = buildMap {
            headParts.drop(1).forEach { part ->
                val separator = part.indexOf('=')
                if (separator > 0) {
                    val key = part.substring(0, separator).trim().uppercase(Locale.ROOT)
                    val paramValue = part.substring(separator + 1)
                        .trim()
                        .removeSurrounding("\"")
                    put(key, paramValue)
                }
            }
        }
        return ContentLine(name = name, params = params, value = value)
    }

    private fun parseTemporal(
        rawValue: String,
        params: Map<String, String> = emptyMap(),
        defaultZone: ZoneId = displayZone,
    ): IcsTemporal? {
        val value = rawValue.trim()
        if (value.isEmpty()) return null
        val valueType = params["VALUE"]?.uppercase(Locale.ROOT)
        if (valueType == "DATE" || !value.contains('T')) {
            val datePart = value.take(8)
            return runCatching {
                DateTemporal(LocalDate.parse(datePart, DateTimeFormatter.BASIC_ISO_DATE))
            }.getOrNull()
        }

        val datePart = value.substringBefore('T')
        val timePartRaw = value.substringAfter('T')
        val isUtc = timePartRaw.endsWith("Z", ignoreCase = true)
        val timePart = timePartRaw.removeSuffix("Z").removeSuffix("z").padEnd(6, '0')
        if (datePart.length != 8 || timePart.length < 6) return null

        return runCatching {
            val date = LocalDate.parse(datePart, DateTimeFormatter.BASIC_ISO_DATE)
            val hour = timePart.substring(0, 2).toInt()
            val minute = timePart.substring(2, 4).toInt()
            val second = timePart.substring(4, 6).toInt()
            val local = LocalDateTime.of(date, LocalTime.of(hour, minute, second))
            val zone = when {
                isUtc -> ZoneOffset.UTC
                !params["TZID"].isNullOrBlank() -> resolveZone(params["TZID"])
                else -> defaultZone
            }
            TimedTemporal(local, zone)
        }.getOrNull()
    }

    private fun resolveZone(tzId: String?): ZoneId {
        if (tzId.isNullOrBlank()) return displayZone
        val cleaned = tzId.trim().removeSurrounding("\"").removePrefix("/")
        val candidates = buildList {
            add(cleaned)
            if (cleaned.contains("Tzfile/")) add(cleaned.substringAfter("Tzfile/"))
            add(cleaned.substringAfterLast('/'))
        }
        return candidates.firstNotNullOfOrNull { candidate ->
            runCatching { ZoneId.of(candidate) }.getOrNull()
        } ?: displayZone
    }

    private fun parseRule(rawRule: String, defaultZone: ZoneId): RecurrenceRule? {
        val values = rawRule.split(';')
            .mapNotNull { part ->
                val separator = part.indexOf('=')
                if (separator <= 0) null
                else part.substring(0, separator).uppercase(Locale.ROOT) to
                    part.substring(separator + 1)
            }
            .toMap()

        val frequency = when (values["FREQ"]?.uppercase(Locale.ROOT)) {
            "DAILY" -> Frequency.DAILY
            "WEEKLY" -> Frequency.WEEKLY
            "MONTHLY" -> Frequency.MONTHLY
            "YEARLY" -> Frequency.YEARLY
            else -> return null
        }

        val interval = values["INTERVAL"]?.toIntOrNull()?.takeIf { it > 0 } ?: 1
        val count = values["COUNT"]?.toIntOrNull()?.takeIf { it > 0 }
        val until = values["UNTIL"]?.let { parseTemporal(it, defaultZone = defaultZone) }
        val byDay = values["BYDAY"]
            ?.split(',')
            ?.mapNotNull(::parseByDay)
            .orEmpty()
        val byMonthDay = values["BYMONTHDAY"]
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull()?.takeIf { day -> day in -31..31 && day != 0 } }
            .orEmpty()
        val byMonth = values["BYMONTH"]
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull()?.takeIf { month -> month in 1..12 } }
            .orEmpty()
        val weekStart = parseWeekday(values["WKST"]) ?: DayOfWeek.MONDAY

        return RecurrenceRule(
            frequency = frequency,
            interval = interval,
            count = count,
            until = until,
            byDay = byDay,
            byMonthDay = byMonthDay,
            byMonth = byMonth,
            weekStart = weekStart,
        )
    }

    private fun parseByDay(value: String): ByDaySpec? {
        val text = value.trim().uppercase(Locale.ROOT)
        val match = BY_DAY_REGEX.matchEntire(text) ?: return null
        val ordinal = match.groupValues[1].takeIf { it.isNotBlank() }?.toIntOrNull()
        val day = parseWeekday(match.groupValues[2]) ?: return null
        return ByDaySpec(ordinal = ordinal, dayOfWeek = day)
    }

    private fun parseWeekday(value: String?): DayOfWeek? = when (value?.trim()?.uppercase(Locale.ROOT)) {
        "MO" -> DayOfWeek.MONDAY
        "TU" -> DayOfWeek.TUESDAY
        "WE" -> DayOfWeek.WEDNESDAY
        "TH" -> DayOfWeek.THURSDAY
        "FR" -> DayOfWeek.FRIDAY
        "SA" -> DayOfWeek.SATURDAY
        "SU" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun parseDuration(value: String): DurationSpec? {
        val match = DURATION_REGEX.matchEntire(value.trim()) ?: return null
        val sign = if (match.groupValues[1] == "-") -1L else 1L
        val weeks = match.groupValues[2].toLongOrNull() ?: 0L
        val days = match.groupValues[3].toLongOrNull() ?: 0L
        val hours = match.groupValues[4].toLongOrNull() ?: 0L
        val minutes = match.groupValues[5].toLongOrNull() ?: 0L
        val seconds = match.groupValues[6].toLongOrNull() ?: 0L
        val totalDays = (weeks * 7 + days) * sign
        val totalSeconds = (hours * 3600 + minutes * 60 + seconds) * sign
        if (totalDays == 0L && totalSeconds == 0L) return null
        return DurationSpec(days = totalDays, seconds = totalSeconds)
    }

    private fun unfold(text: String): List<String> {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val lines = mutableListOf<String>()
        normalized.split('\n').forEach { line ->
            if (line.startsWith(' ') || line.startsWith('\t')) {
                if (lines.isNotEmpty()) {
                    lines[lines.lastIndex] = lines.last() + line.substring(1)
                }
            } else {
                lines += line
            }
        }
        return lines.filter { it.isNotBlank() }
    }

    private fun unescapeText(value: String): String {
        val builder = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char == '\\' && index + 1 < value.length) {
                when (val next = value[index + 1]) {
                    'n', 'N' -> builder.append(' ')
                    ',', ';', '\\' -> builder.append(next)
                    else -> builder.append(next)
                }
                index += 2
            } else {
                builder.append(char)
                index++
            }
        }
        return builder.toString().replace(Regex("\\s+"), " ").trim()
    }

    /** Separa `CATEGORIES` por comas sin romper las comas escapadas (`\,`). */
    private fun parseCategories(value: String): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        value.forEach { char ->
            when {
                escaped -> {
                    current.append(char)
                    escaped = false
                }

                char == '\\' -> {
                    current.append(char)
                    escaped = true
                }

                char == ',' -> {
                    parts += current.toString()
                    current.clear()
                }

                else -> current.append(char)
            }
        }
        parts += current.toString()
        return parts
            .map(::unescapeText)
            .filter { it.isNotBlank() }
            .distinct()
    }

    private fun indexOfOutsideQuotes(text: String, target: Char): Int {
        var inQuotes = false
        text.forEachIndexed { index, char ->
            when (char) {
                '"' -> inQuotes = !inQuotes
                target -> if (!inQuotes) return index
            }
        }
        return -1
    }

    private fun splitOutsideQuotes(text: String, separator: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        text.forEach { char ->
            when {
                char == '"' -> {
                    inQuotes = !inQuotes
                    current.append(char)
                }

                char == separator && !inQuotes -> {
                    result += current.toString()
                    current.clear()
                }

                else -> current.append(char)
            }
        }
        result += current.toString()
        return result
    }

    // ---------------------------------------------------------------------------------------------
    // Modelo interno
    // ---------------------------------------------------------------------------------------------

    private data class ContentLine(
        val name: String,
        val params: Map<String, String>,
        val value: String,
    )

    private inner class EventBuilder {
        private var uid: String? = null
        private var summary: String? = null
        private var description: String? = null
        private var dtStart: ContentLine? = null
        private var dtEnd: ContentLine? = null
        private var duration: String? = null
        private var rule: String? = null
        private var status: String? = null
        private var recurrenceId: ContentLine? = null
        private val categories = mutableListOf<String>()
        private val exDates = mutableListOf<ContentLine>()
        private val rDates = mutableListOf<ContentLine>()

        fun accept(line: ContentLine) {
            when (line.name) {
                "UID" -> uid = line.value.trim()
                "SUMMARY" -> summary = line.value
                "DESCRIPTION" -> description = line.value
                "CATEGORIES" -> categories += parseCategories(line.value)
                "DTSTART" -> dtStart = line
                "DTEND" -> dtEnd = line
                "DURATION" -> duration = line.value
                "RRULE" -> rule = line.value
                "STATUS" -> status = line.value.trim()
                "RECURRENCE-ID" -> recurrenceId = line
                "EXDATE" -> exDates += line
                "RDATE" -> rDates += line
            }
        }

        fun build(calendarName: String, displayZone: ZoneId): RawEvent? {
            val startLine = dtStart ?: return null
            val start = parseTemporal(startLine.value, startLine.params, displayZone)
                ?: return null
            val startZone = (start as? TimedTemporal)?.zone ?: displayZone
            val end = dtEnd?.let {
                parseTemporal(it.value, it.params, startZone)
            }
            val exDateValues = exDates.flatMap { line ->
                line.value.split(',').mapNotNull { value ->
                    parseTemporal(value, line.params, startZone)
                }
            }.toSet()
            val rDateValues = rDates.flatMap { line ->
                line.value.split(',').mapNotNull { value ->
                    parseTemporal(value, line.params, startZone)
                }
            }
            val recurrenceIdValue = recurrenceId?.let {
                parseTemporal(it.value, it.params, startZone)
            }
            val title = unescapeText(summary.orEmpty()).ifBlank { "(Sin título)" }
            val stableUid = uid?.takeIf { it.isNotBlank() } ?: UUID.nameUUIDFromBytes(
                "$calendarName|$title|${start.key(displayZone)}".toByteArray()
            ).toString()

            return RawEvent(
                uid = stableUid,
                title = title,
                start = start,
                end = end,
                duration = duration?.let { parseDuration(it) },
                rule = rule?.let { parseRule(it, startZone) },
                exDates = exDateValues,
                rDates = rDateValues,
                recurrenceId = recurrenceIdValue,
                calendarName = calendarName.ifBlank { "Calendario importado" },
                cancelled = status?.equals("CANCELLED", ignoreCase = true) == true,
                categories = categories.toList(),
                description = description?.let(::unescapeText)?.takeIf { it.isNotBlank() },
            )
        }
    }

    private data class RawEvent(
        val uid: String,
        val title: String,
        val start: IcsTemporal,
        val end: IcsTemporal?,
        val duration: DurationSpec?,
        val rule: RecurrenceRule?,
        val exDates: Set<IcsTemporal>,
        val rDates: List<IcsTemporal>,
        val recurrenceId: IcsTemporal?,
        val calendarName: String,
        val cancelled: Boolean,
        val categories: List<String> = emptyList(),
        val description: String? = null,
    ) {
        fun allDayLength(): Long {
            val startDate = start.date
            val endDate = end?.date
            var days = if (endDate != null) {
                ChronoUnit.DAYS.between(startDate, endDate)
            } else {
                0L
            }
            if (days <= 0 && duration != null) {
                days = duration.days + ceil(duration.seconds / 86_400.0).toLong()
            }
            return days.coerceAtLeast(1L)
        }

        fun timedDurationSeconds(): Long {
            val timedStart = start as? TimedTemporal ?: return 3_600L
            val timedEnd = end as? TimedTemporal
            if (timedEnd != null) {
                val startZoned = timedStart.value.atZone(timedStart.zone)
                val endZoned = timedEnd.value.atZone(timedEnd.zone)
                val seconds = Duration.between(startZoned, endZoned).seconds
                if (seconds > 0) return seconds
            }
            if (duration != null) {
                val seconds = duration.days * 86_400 + duration.seconds
                if (seconds > 0) return seconds
            }
            return 3_600L
        }
    }

    private sealed interface IcsTemporal {
        val date: LocalDate
        fun key(displayZone: ZoneId): String
        fun asOccurrence(raw: RawEvent): Occurrence?
    }

    private data class DateTemporal(val value: LocalDate) : IcsTemporal {
        override val date: LocalDate get() = value
        override fun key(displayZone: ZoneId): String = "D:$value"
        override fun asOccurrence(raw: RawEvent): Occurrence = Occurrence(
            date = value,
            dateTime = value.atStartOfDay(),
            isAllDay = true,
        )
    }

    private data class TimedTemporal(
        val value: LocalDateTime,
        val zone: ZoneId,
    ) : IcsTemporal {
        override val date: LocalDate get() = value.toLocalDate()

        fun inZone(target: ZoneId): LocalDateTime =
            value.atZone(zone).withZoneSameInstant(target).toLocalDateTime()

        override fun key(displayZone: ZoneId): String = "T:${inZone(displayZone)}"

        override fun asOccurrence(raw: RawEvent): Occurrence {
            val eventZone = (raw.start as? TimedTemporal)?.zone ?: zone
            return Occurrence(
                date = value.toLocalDate(),
                dateTime = inZone(eventZone),
                isAllDay = false,
            )
        }
    }

    private data class Occurrence(
        val date: LocalDate,
        val dateTime: LocalDateTime,
        val isAllDay: Boolean,
    ) {
        fun identityKey(eventZone: ZoneId, displayZone: ZoneId): String = if (isAllDay) {
            "D:$date"
        } else {
            "T:${dateTime.atZone(eventZone).withZoneSameInstant(displayZone).toLocalDateTime()}"
        }
    }

    private data class DurationSpec(
        val days: Long,
        val seconds: Long,
    )

    private data class ByDaySpec(
        val ordinal: Int?,
        val dayOfWeek: DayOfWeek,
    )

    private data class RecurrenceRule(
        val frequency: Frequency,
        val interval: Int,
        val count: Int?,
        val until: IcsTemporal?,
        val byDay: List<ByDaySpec>,
        val byMonthDay: List<Int>,
        val byMonth: List<Int>,
        val weekStart: DayOfWeek,
    )

    private enum class Frequency {
        DAILY,
        WEEKLY,
        MONTHLY,
        YEARLY,
    }

    private companion object {
        val HOUR_MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        val BY_DAY_REGEX = Regex("^([+-]?\\d{1,2})?(MO|TU|WE|TH|FR|SA|SU)$")
        val DURATION_REGEX = Regex(
            "^([+-])?P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$",
            RegexOption.IGNORE_CASE,
        )
        const val MAX_ITERATIONS = 100_000
        const val MAX_ALL_DAY_SEGMENTS = 400
    }
}

data class ParsedEvent(
    val title: String,
    val date: String,
    val startTime: String,
    val endTime: String,
    val allDay: Boolean,
    val calendarName: String,
    val sourceKey: String,
    /** Categorías declaradas en `CATEGORIES`, sin repetir y en el orden del archivo. */
    val categories: List<String> = emptyList(),
    /** Descripción del evento (`DESCRIPTION`), usada para la búsqueda en la vista previa. */
    val description: String? = null,
) {
    fun toCalendarEvent(colorHex: String): com.example.widget.data.CalendarEvent =
        com.example.widget.data.CalendarEvent(
            title = title,
            date = date,
            startTime = startTime,
            endTime = endTime,
            colorHex = colorHex,
            allDay = allDay,
            calendarName = calendarName,
            sourceKey = sourceKey,
        )
}

data class ParsedCalendar(
    val events: List<ParsedEvent>,
    val calendarNames: List<String>,
    val skipped: Int = 0,
    /** Categorías distintas encontradas en el archivo, ordenadas alfabéticamente. */
    val categories: List<String> = events
        .flatMap { it.categories }
        .distinct()
        .sortedBy { it.lowercase(Locale.ROOT) },
) {
    val defaultColorHex: String get() = EventPalette.LAVENDER.hex
}
