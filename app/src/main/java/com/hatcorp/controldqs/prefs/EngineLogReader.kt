package com.hatcorp.controldqs.prefs

import java.io.File
import java.io.RandomAccessFile
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Reads the end of ctrld's log file and strips its terminal colour codes. */
object EngineLogReader {
    private val ANSI = Regex("\u001B\\[[0-9;]*[A-Za-z]")
    private const val MAX_BYTES = 192 * 1024

    fun tail(file: File, maxLines: Int = 400): List<String> {
        if (!file.isFile) return emptyList()
        val text = RandomAccessFile(file, "r").use { raf ->
            val start = (raf.length() - MAX_BYTES).coerceAtLeast(0)
            raf.seek(start)
            val bytes = ByteArray((raf.length() - start).toInt())
            raf.readFully(bytes)
            String(bytes, Charsets.UTF_8)
        }
        return clean(text, maxLines)
    }

    /** Splits [text] into lines, drops colour codes and blank lines, keeps the last [maxLines]. */
    fun clean(text: String, maxLines: Int, zone: ZoneId = ZoneId.systemDefault()): List<String> =
        text.lineSequence()
            .map { it.replace(ANSI, "").trimEnd() }
            .filter { it.isNotBlank() }
            .toList()
            .takeLast(maxLines)
            .map { readable(it, zone) }

    private val CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val STAMP = Regex("""^(\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d)(?:\.\d+)?(Z|[+-]\d\d:\d\d)""")

    /**
     * ctrld's timestamps look like "2026-12-11T09:37:20Z.336" (milliseconds after the zone),
     * which [Instant.parse] rejects, so read the seconds and the zone and ignore the rest.
     */
    internal fun parseTime(value: String): Instant? {
        val m = STAMP.find(value) ?: return null
        val (seconds, offset) = m.destructured
        return runCatching { OffsetDateTime.parse(seconds + if (offset == "Z") "+00:00" else offset).toInstant() }.getOrNull()
    }

    /**
     * ctrld writes one JSON object per line. Turns it into "15:07:20 INFO message key=value".
     * Lines that aren't a flat JSON object are returned unchanged.
     */
    fun readable(line: String, zone: ZoneId = ZoneId.systemDefault()): String {
        val fields = FlatJson.parse(line) ?: return line
        val message = fields["message"] ?: return line
        val time = fields["time"]?.let { parseTime(it) }?.let { CLOCK.format(it.atZone(zone)) }
        val level = fields["level"]?.uppercase()
        val extras = fields.filterKeys { it !in setOf("level", "time", "message") }
            .entries.joinToString(" ") { (k, v) -> "$k=$v" }
        return listOfNotNull(time, level, message, extras.ifEmpty { null }).joinToString(" ")
    }
}

/** Just enough JSON to read a flat object of strings, numbers and booleans. Later duplicate keys are ignored. */
internal object FlatJson {
    fun parse(text: String): Map<String, String>? {
        val s = text.trim()
        if (!s.startsWith("{") || !s.endsWith("}")) return null
        val out = LinkedHashMap<String, String>()
        var i = 1

        fun skipSpace() { while (i < s.length && s[i].isWhitespace()) i++ }

        fun readString(): String? {
            if (s.getOrNull(i) != '"') return null
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val e = s.getOrNull(i++) ?: return null
                        when (e) {
                            'n' -> sb.append('\n')
                            't' -> sb.append('\t')
                            'r' -> sb.append('\r')
                            'u' -> {
                                if (i + 4 > s.length) return null
                                sb.append(s.substring(i, i + 4).toIntOrNull(16)?.toChar() ?: return null)
                                i += 4
                            }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return null
        }

        while (true) {
            skipSpace()
            if (s.getOrNull(i) == '}') return out
            val key = readString() ?: return null
            skipSpace()
            if (s.getOrNull(i++) != ':') return null
            skipSpace()
            val value = if (s.getOrNull(i) == '"') {
                readString() ?: return null
            } else {
                val start = i
                while (i < s.length && s[i] != ',' && s[i] != '}') i++
                s.substring(start, i).trim().takeIf { it.isNotEmpty() && it[0] != '{' && it[0] != '[' } ?: return null
            }
            out.putIfAbsent(key, value)
            skipSpace()
            when (s.getOrNull(i++)) {
                ',' -> continue
                '}' -> return out
                else -> return null
            }
        }
    }
}
