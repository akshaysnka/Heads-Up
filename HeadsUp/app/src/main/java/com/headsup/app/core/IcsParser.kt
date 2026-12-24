package com.headsup.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class IcsFormatException(message: String) : Exception(message)

/** Reads the Brightspace calendar feed. */
object IcsParser {
    const val SCOPE = "feed:calendar"
    private const val CLASS_MEETING_REPEATS = 3
    private val suffix = Regex(""" - (Due|Available|Availability Starts|Availability Ends)$""")
    private val link = Regex("""https://[^\s\\<>"]+""")

    private data class Entry(
        val uid: String, val title: String, val tag: String?, val course: String, val at: Long, val url: String?,
    )

    fun parse(text: String, now: Long, zone: ZoneId): List<Fetched> {
        val lines = unfold(text)
        if (lines.none { it.equals("BEGIN:VCALENDAR", true) } || lines.none { it.equals("END:VCALENDAR", true) }) {
            throw IcsFormatException("Not a complete calendar file")
        }
        val entries = blocks(lines).mapNotNull { entry(it, zone) }

        val dueTitles = entries.filter { it.tag == "Due" }.map { it.course to it.title }.toSet()
        val meetings = entries.filter { it.tag == null }.groupingBy { it.course to it.title }.eachCount()
            .filterValues { it >= CLASS_MEETING_REPEATS }.keys

        return entries.mapNotNull { e ->
            val key = e.course to e.title
            val kind = when (e.tag) {
                "Due" -> Kind.DEADLINE
                "Availability Ends" -> if (key in dueTitles) return@mapNotNull null else Kind.DEADLINE
                null -> if (key in meetings) return@mapNotNull null else Kind.EVENT
                else -> return@mapNotNull null
            }
            if (e.at < now - 14 * DAY) return@mapNotNull null
            Fetched("cal:${e.uid}", SCOPE, e.course, e.title, kind, e.at, e.url)
        }.distinctBy { it.id }
    }

    private fun unfold(text: String): List<String> {
        val out = ArrayList<String>()
        text.removePrefix("\uFEFF").split("\r\n", "\n", "\r").forEach { line ->
            if (line.startsWith(" ") || line.startsWith("\t")) {
                if (out.isNotEmpty()) out[out.lastIndex] = out.last() + line.substring(1)
            } else out += line
        }
        return out
    }

    private fun blocks(lines: List<String>): List<List<String>> {
        val out = ArrayList<List<String>>()
        var current: ArrayList<String>? = null
        var nested = 0
        for (line in lines) {
            when {
                line.equals("BEGIN:VEVENT", true) -> { current = ArrayList(); nested = 0 }
                line.equals("END:VEVENT", true) -> { current?.let { out += it }; current = null }
                current != null && line.startsWith("BEGIN:", true) -> nested++
                current != null && line.startsWith("END:", true) -> nested--
                nested == 0 -> current?.add(line)
            }
        }
        return out
    }

    private fun entry(lines: List<String>, zone: ZoneId): Entry? {
        val props = HashMap<String, Pair<String, String>>()
        for (line in lines) {
            val colon = valueColon(line)
            if (colon < 0) continue
            val head = line.substring(0, colon)
            props.putIfAbsent(head.substringBefore(';').uppercase(), head.substringAfter(';', "") to line.substring(colon + 1))
        }
        if (props["STATUS"]?.second.equals("CANCELLED", true)) return null
        val raw = unescape(props["SUMMARY"]?.second.orEmpty()).trim()
        val (params, value) = props["DTSTART"] ?: return null
        val at = time(params, value.trim(), zone) ?: return null
        val course = unescape(props["LOCATION"]?.second.orEmpty()).trim()
        val match = suffix.find(raw)
        val title = (if (match != null) raw.removeRange(match.range) else raw).trim().ifEmpty { "Untitled" }
        val uid = props["UID"]?.second?.trim().orEmpty().ifEmpty { "$course/$raw/$at" }
        val url = link.find(unescape(props["DESCRIPTION"]?.second.orEmpty()))?.value
        return Entry(uid, title, match?.groupValues?.get(1), course, at, url)
    }

    /** The colon that starts the value. Colons inside quoted parameters do not count. */
    private fun valueColon(line: String): Int {
        var quoted = false
        line.forEachIndexed { i, c ->
            if (c == '"') quoted = !quoted
            if (c == ':' && !quoted) return i
        }
        return -1
    }

    private fun unescape(s: String): String {
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                out.append(if (s[i + 1] == 'n' || s[i + 1] == 'N') '\n' else s[i + 1])
                i += 2
            } else out.append(s[i++])
        }
        return out.toString()
    }

    private val stamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    private fun time(params: String, value: String, zone: ZoneId): Long? = runCatching {
        val moment: ZonedDateTime = if (value.length == 8) {
            // All day: treat as due at the end of that day.
            LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE).atTime(LocalTime.of(23, 59)).atZone(zone)
        } else if (value.endsWith("Z", true)) {
            LocalDateTime.parse(value.dropLast(1), stamp).atZone(ZoneOffset.UTC)
        } else {
            val tzid = Regex("""TZID="?([^;"]+)""", RegexOption.IGNORE_CASE).find(params)?.groupValues?.get(1)
            val named = tzid?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            LocalDateTime.parse(value, stamp).atZone(named ?: zone)
        }
        moment.toInstant().toEpochMilli()
    }.getOrNull()
}

/** Checks that a pasted link is the UB Learns private calendar feed, and tidies it. */
object CalendarLink {
    fun clean(input: String, host: String, scheme: String = "https"): String? {
        val url = input.trim().replace(Regex("^webcals?://", RegexOption.IGNORE_CASE), "https://")
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val ok = uri.scheme.equals(scheme, true) && uri.userInfo == null && uri.host.equals(host, true) &&
            uri.path.orEmpty().endsWith("/feed.ics") && uri.query.orEmpty().contains("token=")
        return if (ok) url else null
    }
}
