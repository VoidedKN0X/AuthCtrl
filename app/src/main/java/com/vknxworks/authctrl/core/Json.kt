package com.vknxworks.authctrl.core

/**
 * A small JSON reader and writer, enough for the vault and the import/export formats. Plain Kotlin, so the
 * vault and every importer can be unit-tested without Android (Android's org.json is not available there).
 * Numbers keep their original text, so large counters survive a round trip exactly.
 */
sealed interface J

data object JNull : J
data class JBool(val value: Boolean) : J
data class JNum(val raw: String) : J {
    constructor(v: Long) : this(v.toString())
    constructor(v: Int) : this(v.toString())
}
data class JStr(val value: String) : J
data class JArr(val items: List<J>) : J
data class JObj(val fields: Map<String, J>) : J {
    operator fun get(key: String): J? = fields[key]
    fun has(key: String) = fields.containsKey(key) && fields[key] !is JNull

    fun str(key: String): String = (fields[key] as? JStr)?.value ?: throw FormatException("Missing text \"$key\"")
    fun optStr(key: String): String? = (fields[key] as? JStr)?.value
    fun long(key: String): Long = optLong(key) ?: throw FormatException("Missing number \"$key\"")
    fun optLong(key: String): Long? = when (val v = fields[key]) {
        is JNum -> v.raw.toLongOrNull() ?: v.raw.toDoubleOrNull()?.toLong()
        is JStr -> v.value.trim().toLongOrNull()
        else -> null
    }
    fun int(key: String): Int = long(key).toInt()
    fun optInt(key: String): Int? = optLong(key)?.toInt()
    fun optBool(key: String): Boolean? = when (val v = fields[key]) {
        is JBool -> v.value
        else -> null
    }
    fun obj(key: String): JObj = fields[key] as? JObj ?: throw FormatException("Missing object \"$key\"")
    fun optObj(key: String): JObj? = fields[key] as? JObj
    fun arr(key: String): JArr = fields[key] as? JArr ?: throw FormatException("Missing list \"$key\"")
    fun optArr(key: String): JArr? = fields[key] as? JArr
}

/** Builds a [JObj] keeping the order the fields are added in. */
fun jsonObject(vararg pairs: Pair<String, Any?>): JObj {
    val map = LinkedHashMap<String, J>()
    for ((k, v) in pairs) map[k] = toJ(v)
    return JObj(map)
}

fun toJ(v: Any?): J = when (v) {
    null -> JNull
    is J -> v
    is String -> JStr(v)
    is Boolean -> JBool(v)
    is Int -> JNum(v)
    is Long -> JNum(v)
    is List<*> -> JArr(v.map { toJ(it) })
    else -> throw IllegalArgumentException("Can't write ${v::class.simpleName} as JSON")
}

object Json {
    fun parse(text: String): J {
        val p = Parser(text)
        p.ws()
        val v = p.value(0)
        p.ws()
        if (p.i != text.length) throw FormatException("Unexpected text after JSON at ${p.i}")
        return v
    }

    fun parseObject(text: String): JObj = parse(text) as? JObj ?: throw FormatException("Not a JSON object")

    /** Writes [v] indented with four spaces, like Aegis's own exports. */
    fun write(v: J, indent: Int = 4): String = StringBuilder().also { write(it, v, indent, 0) }.toString()

    private fun write(sb: StringBuilder, v: J, indent: Int, depth: Int) {
        when (v) {
            JNull -> sb.append("null")
            is JBool -> sb.append(if (v.value) "true" else "false")
            is JNum -> sb.append(v.raw)
            is JStr -> quote(sb, v.value)
            is JArr -> {
                if (v.items.isEmpty()) { sb.append("[]"); return }
                sb.append('[')
                v.items.forEachIndexed { i, item ->
                    if (i > 0) sb.append(',')
                    newline(sb, indent, depth + 1)
                    write(sb, item, indent, depth + 1)
                }
                newline(sb, indent, depth)
                sb.append(']')
            }
            is JObj -> {
                if (v.fields.isEmpty()) { sb.append("{}"); return }
                sb.append('{')
                var first = true
                for ((k, item) in v.fields) {
                    if (!first) sb.append(',')
                    first = false
                    newline(sb, indent, depth + 1)
                    quote(sb, k)
                    sb.append(if (indent > 0) ": " else ":")
                    write(sb, item, indent, depth + 1)
                }
                newline(sb, indent, depth)
                sb.append('}')
            }
        }
    }

    private fun newline(sb: StringBuilder, indent: Int, depth: Int) {
        if (indent <= 0) return
        sb.append('\n')
        repeat(indent * depth) { sb.append(' ') }
    }

    private fun quote(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c == '\b' -> sb.append("\\b")
                c == '\u000C' -> sb.append("\\f")
                c < ' ' -> sb.append(String.format("\\u%04x", c.code))
                else -> sb.append(c)
            }
        }
        sb.append('"')
    }

    private class Parser(val s: String) {
        var i = 0

        fun ws() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t' || s[i] == '﻿')) i++
        }

        fun value(depth: Int): J {
            if (depth > 64) throw FormatException("JSON nested too deeply")
            if (i >= s.length) throw FormatException("Unexpected end of JSON")
            return when (val c = s[i]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> JStr(string())
                't' -> word("true", JBool(true))
                'f' -> word("false", JBool(false))
                'n' -> word("null", JNull)
                else -> if (c == '-' || c.isDigit()) number() else throw FormatException("Unexpected character in JSON at $i")
            }
        }

        private fun word(w: String, v: J): J {
            if (!s.startsWith(w, i)) throw FormatException("Bad JSON at $i")
            i += w.length
            return v
        }

        private fun number(): J {
            val start = i
            if (s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) i++
            val raw = s.substring(start, i)
            if (raw.toDoubleOrNull() == null) throw FormatException("Bad number in JSON at $start")
            return JNum(raw)
        }

        private fun string(): String {
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) throw FormatException("Unterminated text in JSON")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) throw FormatException("Bad escape in JSON")
                        when (val e = s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) throw FormatException("Bad escape in JSON")
                                val code = s.substring(i, i + 4).toIntOrNull(16) ?: throw FormatException("Bad escape in JSON")
                                sb.append(code.toChar())
                                i += 4
                            }
                            else -> throw FormatException("Bad escape in JSON")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun arr(depth: Int): J {
            i++
            val items = ArrayList<J>()
            ws()
            if (i < s.length && s[i] == ']') { i++; return JArr(items) }
            while (true) {
                ws()
                items.add(value(depth + 1))
                ws()
                if (i >= s.length) throw FormatException("Unterminated list in JSON")
                when (s[i++]) {
                    ',' -> continue
                    ']' -> return JArr(items)
                    else -> throw FormatException("Expected , or ] in JSON at ${i - 1}")
                }
            }
        }

        private fun obj(depth: Int): J {
            i++
            val map = LinkedHashMap<String, J>()
            ws()
            if (i < s.length && s[i] == '}') { i++; return JObj(map) }
            while (true) {
                ws()
                if (i >= s.length || s[i] != '"') throw FormatException("Expected a name in JSON at $i")
                val key = string()
                ws()
                if (i >= s.length || s[i] != ':') throw FormatException("Expected : in JSON at $i")
                i++
                ws()
                map[key] = value(depth + 1)
                ws()
                if (i >= s.length) throw FormatException("Unterminated object in JSON")
                when (s[i++]) {
                    ',' -> continue
                    '}' -> return JObj(map)
                    else -> throw FormatException("Expected , or } in JSON at ${i - 1}")
                }
            }
        }
    }
}
