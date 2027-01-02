package com.classagent.app.data

import androidx.compose.runtime.Immutable
import com.classagent.app.domain.model.AgentCardAction
import com.classagent.app.domain.model.AgentCardKind
import com.classagent.app.domain.model.ChatEntry
import com.classagent.app.domain.model.CourseHub
import com.classagent.app.domain.model.CourseMindMapNode
import com.classagent.app.domain.model.CourseTimeSlot
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Calendar
import kotlin.math.abs

@Immutable
data class CourseScheduleItem(
    val id: String,
    val title: String,
    val location: String,
    val dateKey: String, // "YYYYMMDD"
    val startTime: String, // "HH:mm"
    val endTime: String, // "HH:mm"
    val uid: String = "",
    val dayOfWeek: Int = 0, // 1=Mon .. 7=Sun
)

/**
 * Lightweight zero-dependency RFC 5545 .ics calendar parser for university timetables.
 * Supports folded lines, UTC (Z), TZID conversion, weekly/biweekly RRULE expansion,
 * EXDATE exclusions, RECURRENCE-ID overrides, and idempotent CourseHub merging.
 */
object IcsScheduleParser {
    private const val MAX_OCCURRENCES = 64
    private const val MAX_HORIZON_WEEKS = 16L
    private val DATE_FMT = DateTimeFormatter.BASIC_ISO_DATE
    private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
    private val PERIOD_START_MINUTES = listOf(500, 550, 615, 665, 870, 920, 985, 1035, 1140, 1190)

    private data class RawVEvent(
        val uid: String,
        val summary: String,
        val location: String,
        val startDate: LocalDate,
        val startTime: LocalTime?,
        val endTime: LocalTime?,
        val recurrenceDateKey: String?,
        val rrule: String?,
        val exDates: Set<String>,
    )

    private data class WeeklySlot(
        val day: Int,
        val startSlot: Int,
        val endSlot: Int,
        val room: String,
        val timeRange: String,
    )

    fun parse(
        rawIcs: String,
        targetZone: ZoneId = ZoneId.systemDefault(),
    ): List<CourseScheduleItem> {
        // Unfold RFC 5545 continuation lines (CRLF/LF followed by space or tab)
        val unfolded = rawIcs
            .replace("\r\n ", "")
            .replace("\r\n\t", "")
            .replace("\n ", "")
            .replace("\n\t", "")
            .replace("\r\n", "\n")

        val masters = mutableListOf<RawVEvent>()
        val overrides = mutableListOf<RawVEvent>()
        var inEvent = false
        var uid = ""
        var summary = ""
        var location = ""
        var startDate: LocalDate? = null
        var startTime: LocalTime? = null
        var endTime: LocalTime? = null
        var recurrenceDateKey: String? = null
        var rrule: String? = null
        val exDates = mutableSetOf<String>()

        for (rawLine in unfolded.split("\n")) {
            val line = rawLine.trim()
            when {
                line == "BEGIN:VEVENT" -> {
                    inEvent = true
                    uid = ""
                    summary = ""
                    location = ""
                    startDate = null
                    startTime = null
                    endTime = null
                    recurrenceDateKey = null
                    rrule = null
                    exDates.clear()
                }
                line == "END:VEVENT" -> {
                    if (inEvent && summary.isNotBlank() && startDate != null) {
                        val evt = RawVEvent(
                            uid = uid,
                            summary = summary,
                            location = location,
                            startDate = startDate,
                            startTime = startTime,
                            endTime = endTime,
                            recurrenceDateKey = recurrenceDateKey,
                            rrule = rrule,
                            exDates = exDates.toSet(),
                        )
                        if (recurrenceDateKey != null && uid.isNotBlank()) {
                            overrides.add(evt)
                        } else {
                            masters.add(evt)
                        }
                    }
                    inEvent = false
                }
                inEvent -> {
                    val colon = line.indexOf(':')
                    if (colon <= 0) continue
                    val propPart = line.substring(0, colon)
                    val key = propPart.substringBefore(';').uppercase()
                    val params = propPart.substringAfter(';', "")
                    val value = line.substring(colon + 1).trim()
                    when (key) {
                        "UID" -> uid = value
                        "SUMMARY" -> summary = unescapeText(value)
                        "LOCATION" -> location = unescapeText(value)
                        "RRULE" -> rrule = value
                        "DTSTART" -> {
                            val (d, t) = parseDateTimeInZone(value, params, targetZone)
                            startDate = d
                            startTime = t
                        }
                        "DTEND" -> {
                            val (_, t) = parseDateTimeInZone(value, params, targetZone)
                            endTime = t
                        }
                        "RECURRENCE-ID" -> {
                            val (d, _) = parseDateTimeInZone(value, params, targetZone)
                            recurrenceDateKey = d?.format(DATE_FMT)
                        }
                        "EXDATE" -> {
                            value.split(',').forEach { token ->
                                val (d, _) = parseDateTimeInZone(token.trim(), params, targetZone)
                                if (d != null) exDates.add(d.format(DATE_FMT))
                            }
                        }
                    }
                }
            }
        }

        val expandedByOverrideKey = linkedMapOf<String, CourseScheduleItem>()
        val unkeyedItems = mutableListOf<CourseScheduleItem>()
        var idx = 0

        for (evt in masters) {
            val dates = expandDates(evt, targetZone)
            for (date in dates) {
                val dateKey = date.format(DATE_FMT)
                if (dateKey in evt.exDates) continue
                idx += 1
                val startStr = evt.startTime?.format(TIME_FMT) ?: "全天"
                val endStr = evt.endTime?.format(TIME_FMT).orEmpty()
                val item = CourseScheduleItem(
                    id = "ics-$idx-$dateKey-$startStr",
                    title = evt.summary,
                    location = evt.location,
                    dateKey = dateKey,
                    startTime = startStr,
                    endTime = endStr,
                    uid = evt.uid,
                    dayOfWeek = date.dayOfWeek.value,
                )
                if (evt.uid.isNotBlank()) {
                    expandedByOverrideKey["${evt.uid}|$dateKey"] = item
                } else {
                    unkeyedItems.add(item)
                }
            }
        }

        for (ovr in overrides) {
            idx += 1
            val dateKey = ovr.startDate.format(DATE_FMT)
            val startStr = ovr.startTime?.format(TIME_FMT) ?: "全天"
            val endStr = ovr.endTime?.format(TIME_FMT).orEmpty()
            val overrideKey = "${ovr.uid}|${ovr.recurrenceDateKey}"
            expandedByOverrideKey[overrideKey] = CourseScheduleItem(
                id = "ics-ovr-$idx-$dateKey-$startStr",
                title = ovr.summary,
                location = ovr.location,
                dateKey = dateKey,
                startTime = startStr,
                endTime = endStr,
                uid = ovr.uid,
                dayOfWeek = ovr.startDate.dayOfWeek.value,
            )
        }

        val dedup = linkedMapOf<String, CourseScheduleItem>()
        (expandedByOverrideKey.values + unkeyedItems).forEach { item ->
            val key = "${item.uid.ifBlank { item.title.trim() }}|${item.dateKey}|${item.startTime}"
            if (key !in dedup) dedup[key] = item
        }
        return dedup.values.sortedWith(compareBy({ it.dateKey }, { it.startTime }))
    }

    private fun expandDates(evt: RawVEvent, targetZone: ZoneId): List<LocalDate> {
        val ruleStr = evt.rrule ?: return listOf(evt.startDate)
        val parts = ruleStr.split(';').associate { seg ->
            val eq = seg.indexOf('=')
            if (eq > 0) seg.substring(0, eq).uppercase() to seg.substring(eq + 1).uppercase()
            else seg.uppercase() to ""
        }
        if (parts["FREQ"] != "WEEKLY") return listOf(evt.startDate)
        val interval = parts["INTERVAL"]?.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
        val countLimit = parts["COUNT"]?.toIntOrNull()?.coerceIn(1, MAX_OCCURRENCES) ?: MAX_OCCURRENCES
        val untilDate = parts["UNTIL"]?.let { raw ->
            parseDateTimeInZone(raw, "", targetZone).first
        } ?: evt.startDate.plusWeeks(MAX_HORIZON_WEEKS)
        val byDays = parts["BYDAY"]
            ?.split(',')
            ?.mapNotNull { parseByDay(it.trim()) }
            ?.distinct()
            ?.sortedBy { it.value }
            .orEmpty()
            .ifEmpty { listOf(evt.startDate.dayOfWeek) }

        val weekStart = evt.startDate.minusDays((evt.startDate.dayOfWeek.value - 1).toLong())
        val results = mutableListOf<LocalDate>()
        var weekOffset = 0L
        while (results.size < countLimit && weekOffset <= MAX_HORIZON_WEEKS * 2) {
            val currentWeekMonday = weekStart.plusWeeks(weekOffset)
            if (currentWeekMonday.isAfter(untilDate)) break
            for (dow in byDays) {
                val candidate = currentWeekMonday.plusDays((dow.value - 1).toLong())
                if (candidate.isBefore(evt.startDate)) continue
                if (candidate.isAfter(untilDate)) break
                results.add(candidate)
                if (results.size >= countLimit) break
            }
            weekOffset += interval
        }
        return if (results.isEmpty()) listOf(evt.startDate) else results
    }

    private fun parseByDay(token: String): DayOfWeek? = when (token.takeLast(2)) {
        "MO" -> DayOfWeek.MONDAY
        "TU" -> DayOfWeek.TUESDAY
        "WE" -> DayOfWeek.WEDNESDAY
        "TH" -> DayOfWeek.THURSDAY
        "FR" -> DayOfWeek.FRIDAY
        "SA" -> DayOfWeek.SATURDAY
        "SU" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun parseDateTimeInZone(
        value: String,
        params: String,
        targetZone: ZoneId,
    ): Pair<LocalDate?, LocalTime?> {
        if (value.length < 8) return null to null
        val isUtc = value.endsWith("Z", ignoreCase = true)
        val clean = value.removeSuffix("Z").removeSuffix("z")
        val date = runCatching { LocalDate.parse(clean.take(8), DATE_FMT) }.getOrNull()
            ?: return null to null
        if (clean.length < 13 || clean[8] != 'T') {
            return date to null
        }
        val hour = clean.substring(9, 11).toIntOrNull() ?: return date to null
        val min = clean.substring(11, 13).toIntOrNull() ?: return date to null
        val sec = if (clean.length >= 15) clean.substring(13, 15).toIntOrNull() ?: 0 else 0
        val localDt = runCatching { LocalDateTime.of(date, LocalTime.of(hour, min, sec)) }
            .getOrNull() ?: return date to null

        val sourceZone = when {
            isUtc -> ZoneOffset.UTC
            else -> extractTzid(params)?.let { tzid ->
                runCatching { ZoneId.of(tzid) }.getOrNull()
            } ?: targetZone
        }
        val converted = localDt.atZone(sourceZone).withZoneSameInstant(targetZone)
        return converted.toLocalDate() to converted.toLocalTime()
    }

    private fun extractTzid(params: String): String? {
        if (params.isBlank()) return null
        return params.split(';')
            .firstOrNull { it.startsWith("TZID=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim('"')
            ?.takeIf { it.isNotBlank() }
    }

    private fun unescapeText(raw: String): String =
        raw.replace("\\n", "\n")
            .replace("\\N", "\n")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")

    fun inferSlotPair(timeRange: String): Pair<Int, Int> {
        val parts = timeRange.split("-", "–", "~")
        val startMin = parseHhMmMinutes(parts.getOrNull(0).orEmpty()) ?: return 1 to 2
        val endMin = parts.getOrNull(1)?.let { parseHhMmMinutes(it) } ?: (startMin + 45)
        val startSlot = nearestSlot(startMin)
        val endSlotCandidate = nearestSlot((endMin - 45).coerceAtLeast(startMin))
        val endSlot = endSlotCandidate.coerceAtLeast(startSlot)
        return startSlot to endSlot
    }

    private fun parseHhMmMinutes(raw: String): Int? {
        val m = Regex("""(\d{1,2}):(\d{2})""").find(raw.trim()) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || min !in 0..59) return null
        return h * 60 + min
    }

    private fun nearestSlot(minutes: Int): Int {
        var bestIndex = 0
        var bestDiff = Int.MAX_VALUE
        PERIOD_START_MINUTES.forEachIndexed { idx, slotStart ->
            val diff = abs(slotStart - minutes)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIndex = idx
            }
        }
        return bestIndex + 1
    }

    /**
     * Merge imported .ics items into existing CourseHub entities without losing notes, todos,
     * knowledge points, or mind maps, and without duplicating weekly schedule slots.
     */
    fun mergeIntoCourseHubs(
        existingHubs: List<CourseHub>,
        imported: List<CourseScheduleItem>,
    ): List<CourseHub> {
        if (imported.isEmpty()) return existingHubs
        val result = existingHubs.toMutableList()
        val grouped = imported.groupBy { it.title.trim() }.filterKeys { it.isNotBlank() }

        for ((title, items) in grouped) {
            val slots = items.mapNotNull { item ->
                val day = if (item.dayOfWeek in 1..7) {
                    item.dayOfWeek
                } else {
                    runCatching { LocalDate.parse(item.dateKey, DATE_FMT).dayOfWeek.value }.getOrNull()
                } ?: return@mapNotNull null
                val timeRange = when {
                    item.startTime == "全天" -> "08:20-09:55"
                    item.endTime.isNotBlank() -> "${item.startTime}-${item.endTime}"
                    else -> item.startTime
                }
                val (startSlot, endSlot) = inferSlotPair(timeRange)
                WeeklySlot(day, startSlot, endSlot, item.location, timeRange)
            }.distinctBy { Triple(it.day, it.startSlot, it.endSlot) }
            if (slots.isEmpty()) continue

            val existingIdx = result.indexOfFirst { it.name.trim().equals(title, ignoreCase = true) }
            if (existingIdx >= 0) {
                val existing = result[existingIdx]
                val occupied = mutableSetOf<Triple<Int, Int, Int>>()
                if (existing.scheduleEnabled) {
                    occupied.add(Triple(existing.scheduleDay, existing.startSlot, existing.endSlot))
                }
                existing.extraSlots.forEach { s ->
                    occupied.add(Triple(s.day, s.startSlot, s.endSlot))
                }
                val additions = slots.filter { Triple(it.day, it.startSlot, it.endSlot) !in occupied }
                    .map { CourseTimeSlot(it.day, it.startSlot, it.endSlot, it.room) }
                if (additions.isNotEmpty()) {
                    result[existingIdx] = existing.copy(
                        extraSlots = existing.extraSlots + additions,
                    )
                }
            } else {
                val primary = slots.first()
                val extras = slots.drop(1).map { CourseTimeSlot(it.day, it.startSlot, it.endSlot, it.room) }
                val stableId = "ics-course-${title.hashCode().toUInt()}"
                result.add(
                    CourseHub(
                        id = stableId,
                        name = title,
                        teacher = "待补充",
                        room = primary.room.ifBlank { "待补充" },
                        scheduleDay = primary.day,
                        startSlot = primary.startSlot,
                        endSlot = primary.endSlot,
                        timeRange = primary.timeRange,
                        credit = "已导入",
                        colorIndex = result.size % 8,
                        extraSlots = extras,
                        mindMap = CourseMindMapNode("mm-$stableId", "$title 知识框架"),
                    ),
                )
            }
        }
        return result
    }

    fun todayKey(): String {
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return "%04d%02d%02d".format(y, m, d)
    }

    fun buildDynamicBriefCard(courses: List<CourseScheduleItem>): ChatEntry.ProactiveCard {
        val today = todayKey()
        val todayCourses = courses.filter { it.dateKey == today }
        val displayList = if (todayCourses.isNotEmpty()) todayCourses else courses.take(3)
        val isToday = todayCourses.isNotEmpty()
        val summaryLine = displayList.joinToString("、") { c ->
            val loc = if (c.location.isNotBlank()) "（${c.location}）" else ""
            "${c.startTime}《${c.title}》$loc"
        }
        return ChatEntry.ProactiveCard(
            id = "brief-ics-${System.currentTimeMillis()}",
            kind = AgentCardKind.DAILY_BRIEF,
            badge = if (isToday) "今日课表 · 已同步" else "课表已导入 · 近期预览",
            title = if (isToday) "今天共有 ${todayCourses.size} 节课" else "已导入 ${courses.size} 节课程安排",
            body = if (summaryLine.isNotBlank()) "$summaryLine。可根据现有待办和到期复习生成今晚建议。"
            else "已同步课表，点击下方按钮可让我帮你规划今晚学习顺序。",
            timeHint = "源自 .ics 课表",
            actions = listOf(
                AgentCardAction("plan_evening", "查看今晚建议", isPrimary = true),
                AgentCardAction("dismiss", "知道了"),
            ),
        )
    }
}
