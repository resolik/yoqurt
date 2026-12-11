package yoqurt.core

/**
 * Минимальный JSON без зависимостей: хватает для functions.json и settings.json
 * и совместим с файлами, которые пишет Python-версия (json.dump).
 * Разбор даёт: Map (с сохранением порядка), List, String, Long, Double, Boolean, null.
 */
object Json {
    fun parse(text: String): Any? {
        val p = Parser(text)
        p.skipWs()
        val v = p.readValue()
        p.skipWs()
        if (p.pos != text.length) throw IllegalArgumentException("лишние данные после JSON")
        return v
    }

    private class Parser(val s: String) {
        var pos = 0

        fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun readValue(): Any? {
            if (pos >= s.length) throw IllegalArgumentException("неожиданный конец")
            val c = s[pos]
            return when {
                c == '{' -> readObject()
                c == '[' -> readArray()
                c == '"' -> readString()
                c == 't' -> literal("true", true)
                c == 'f' -> literal("false", false)
                c == 'n' -> literal("null", null)
                c == '-' || c.isDigit() -> readNumber()
                else -> throw IllegalArgumentException("неожиданный символ '$c' на позиции $pos")
            }
        }

        private fun literal(word: String, value: Any?): Any? {
            if (!s.startsWith(word, pos)) throw IllegalArgumentException("ожидалось $word")
            pos += word.length
            return value
        }

        private fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++
            skipWs()
            if (pos < s.length && s[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                if (pos >= s.length || s[pos] != '"') throw IllegalArgumentException("ожидался ключ")
                val key = readString()
                skipWs()
                if (pos >= s.length || s[pos] != ':') throw IllegalArgumentException("ожидалось :")
                pos++
                skipWs()
                map[key] = readValue()
                skipWs()
                if (pos >= s.length) throw IllegalArgumentException("неожиданный конец")
                if (s[pos] == ',') {
                    pos++
                    continue
                }
                if (s[pos] == '}') {
                    pos++
                    return map
                }
                throw IllegalArgumentException("ожидалась , или }")
            }
        }

        private fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++
            skipWs()
            if (pos < s.length && s[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                skipWs()
                list.add(readValue())
                skipWs()
                if (pos >= s.length) throw IllegalArgumentException("неожиданный конец")
                if (s[pos] == ',') {
                    pos++
                    continue
                }
                if (s[pos] == ']') {
                    pos++
                    return list
                }
                throw IllegalArgumentException("ожидалась , или ]")
            }
        }

        fun readString(): String {
            pos++
            val sb = StringBuilder()
            while (true) {
                if (pos >= s.length) throw IllegalArgumentException("строка не закрыта")
                val c = s[pos++]
                if (c == '"') return sb.toString()
                if (c != '\\') {
                    sb.append(c)
                    continue
                }
                if (pos >= s.length) throw IllegalArgumentException("строка не закрыта")
                val e = s[pos++]
                when (e) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000c')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        if (pos + 4 > s.length) throw IllegalArgumentException("неполный \\u")
                        sb.append(s.substring(pos, pos + 4).toInt(16).toChar())
                        pos += 4
                    }
                    else -> throw IllegalArgumentException("неверный escape \\$e")
                }
            }
        }

        private fun readNumber(): Any {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.' || s[pos] == 'e' || s[pos] == 'E' || s[pos] == '+' || s[pos] == '-')) pos++
            val t = s.substring(start, pos)
            return if (t.any { it == '.' || it == 'e' || it == 'E' }) t.toDouble() else t.toLong()
        }
    }

    /** Запись с отступом в 1 пробел, как json.dump(indent=1, ensure_ascii=False). */
    fun stringify(value: Any?): String {
        val sb = StringBuilder()
        write(sb, value, 0)
        return sb.toString()
    }

    private fun pad(sb: StringBuilder, level: Int) {
        for (i in 0 until level) sb.append(' ')
    }

    private fun write(sb: StringBuilder, v: Any?, level: Int) {
        when (v) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (v) "true" else "false")
            is Int -> sb.append(v.toString())
            is Long -> sb.append(v.toString())
            is Double -> sb.append(v.toString())
            is String -> quote(sb, v)
            is Map<*, *> -> {
                if (v.isEmpty()) {
                    sb.append("{}")
                } else {
                    sb.append("{\n")
                    var first = true
                    for ((k, x) in v) {
                        if (!first) sb.append(",\n")
                        first = false
                        pad(sb, level + 1)
                        quote(sb, k.toString())
                        sb.append(": ")
                        write(sb, x, level + 1)
                    }
                    sb.append("\n")
                    pad(sb, level)
                    sb.append("}")
                }
            }
            is List<*> -> {
                if (v.isEmpty()) {
                    sb.append("[]")
                } else {
                    sb.append("[\n")
                    var first = true
                    for (x in v) {
                        if (!first) sb.append(",\n")
                        first = false
                        pad(sb, level + 1)
                        write(sb, x, level + 1)
                    }
                    sb.append("\n")
                    pad(sb, level)
                    sb.append("]")
                }
            }
            else -> throw IllegalArgumentException("неподдерживаемый тип JSON: " + v.javaClass.name)
        }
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
                c.code < 32 -> sb.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> sb.append(c)
            }
        }
        sb.append('"')
    }
}
