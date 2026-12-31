package com.classagent.app.data

import androidx.compose.runtime.Immutable
import com.classagent.app.domain.model.AgentCardAction
import com.classagent.app.domain.model.AgentCardKind
import com.classagent.app.domain.model.ChatEntry
import java.util.Calendar

@Immutable
data class CourseScheduleItem(
    val id: String,
    val title: String,
    val location: String,
    val dateKey: String, // "YYYYMMDD"
    val startTime: String, // "HH:mm"
    val endTime: String, // "HH:mm"
)

/**
 * Lightweight zero-dependency RFC 5545 .ics calendar parser for university timetables.
 * Extracts VEVENT SUMMARY, LOCATION, DTSTART, DTEND (handles folded lines and TZID/Z formats).
 */
object IcsScheduleParser {
    fun parse(rawIcs: String): List<CourseScheduleItem> {
        // Unfold RFC 5545 continuation lines (CRLF/LF followed by space or tab)
        val unfolded = rawIcs
            .replace("\r\n ", "")
            .replace("\r\n\t", "")
            .replace("\n ", "")
            .replace("\n\t", "")
            .replace("\r\n", "\n")

        val items = mutableListOf<CourseScheduleItem>()
        var inEvent = false
        var summary = ""
        var location = ""
        var startDate = ""
        var startTime = ""
        var endTime = ""
        var idx = 0

        for (rawLine in unfolded.split("\n")) {
            val line = rawLine.trim()
            when {
                line == "BEGIN:VEVENT" -> {
                    inEvent = true
                    summary = ""
                    location = ""
                    startDate = ""
                    startTime = ""
                    endTime = ""
                }
                line == "END:VEVENT" -> {
                    if (inEvent && summary.isNotBlank() && startDate.length == 8) {
                        idx += 1
                        items.add(
                            CourseScheduleItem(
                                id = "ics-$idx-$startDate-$startTime",
                                title = summary,
                                location = location,
                                dateKey = startDate,
                                startTime = startTime.ifBlank { "全天" },
                                endTime = endTime,
                            ),
                        )
                    }
                    inEvent = false
                }
                inEvent -> {
                    val colon = line.indexOf(':')
                    if (colon <= 0) continue
                    val key = line.substring(0, colon).substringBefore(';').uppercase()
                    val value = line.substring(colon + 1).trim()
                    when (key) {
                        "SUMMARY" -> summary = value.replace("\\,", ",").replace("\\;", ";")
                        "LOCATION" -> location = value.replace("\\,", ",").replace("\\;", ";")
                        "DTSTART" -> {
                            val (d, t) = parseDateTime(value)
                            startDate = d
                            startTime = t
                        }
                        "DTEND" -> {
                            val (_, t) = parseDateTime(value)
                            endTime = t
                        }
                    }
                }
            }
        }
        return items.sortedWith(compareBy({ it.dateKey }, { it.startTime }))
    }

    private fun parseDateTime(value: String): Pair<String, String> {
        val clean = value.removeSuffix("Z")
        val datePart = clean.take(8)
        val timePart = if (clean.length >= 13 && clean[8] == 'T') {
            "${clean.substring(9, 11)}:${clean.substring(11, 13)}"
        } else {
            ""
        }
        return datePart to timePart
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
            body = if (summaryLine.isNotBlank()) "$summaryLine。我已按时间排好预习与课后复习节奏，点我或直接回复就能调整。"
            else "已同步课表，点击下方按钮可让我帮你规划今晚学习顺序。",
            timeHint = "源自 .ics 课表",
            actions = listOf(
                AgentCardAction("plan_evening", "按建议安排今晚", isPrimary = true),
                AgentCardAction("dismiss", "知道了"),
            ),
        )
    }
}
