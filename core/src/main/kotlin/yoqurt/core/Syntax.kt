package yoqurt.core

/**
 * Чистое ядро языка Yoqurt (без экрана и без Android): разбор строк функций, теги (cl)/(sz),
 * аргументы S(...), переменные {имя} и шаблоны {1}. Порт Python-прототипа функция в функцию.
 *
 * Регулярки Python (re.I, \w, \s по Юникоду) переписаны под Java-флаги (?iuU).
 */
object Syntax {
    const val BASE_SP = 13          // обычный размер текста
    const val MIN_SZ = 6            // допустимый размер для (sz N)
    const val MAX_SZ = 48
    const val MAX_WAIT = 600.0      // максимум для S(wait N), секунд

    private const val CL_COLOR = """(?:[0-9a-f]{6}|[0-9a-f]{3})"""

    // Аргументы между буквой и двоеточием: S(grt)(sz 20):текст
    private const val ARG_ALTS = """cl\s*#?@C@|cl\s+bg\s*#?@C@|sz\s*\d{1,2}|wait\s*\d+(?:\.\d+)?|bg\s+[^()]+|font\s+[^()]+|run\s+[^()]+|back(?:\s+\d+)?|clear|set\s+[A-Za-z_]\w*|-set\s+[A-Za-z_]\w*|rows\s+(?:\d{1,3}|auto)|-rows|wipe|cols\s+\d{1,3}|-cols|lh\s+\d+(?:\.\d+)?|-lh|pad\s+\d{1,2}|-pad|-cl|-sz|-bg|-font|grt|-grt|ps2|ps|cur|inp|-ps2|-ps|-cur|-inp"""

    /** Регулярка по шаблону: @C@ - цвет, @ARGS@ - список аргументов. Флаги (?iuU): без учёта регистра, Юникод-классы. */
    // На JVM Юникод-классы включаются флагами (?iuU) и (?U). Android (ICU) их не знает: там Юникод и так включён.
    private fun flagsOk(flags: String): Boolean = try { Regex(flags + "a"); true } catch (e: Exception) { false }
    private val FLAGS_I: String = if (flagsOk("(?iuU)")) "(?iuU)" else "(?i)"
    private val FLAGS_U: String = if (flagsOk("(?U)")) "(?U)" else ""

    private fun rx(pattern: String, ignoreCase: Boolean = true): Regex =
        Regex((if (ignoreCase) FLAGS_I else FLAGS_U) + pattern.replace("@ARGS@", ARG_ALTS).replace("@C@", CL_COLOR))

    private val TAG_RE = rx("""\((?:cl\s*#?(@C@)|sz\s*(\d{1,2})|(-cl)|(-sz))\)""")
    private val LINE_RE = rx("""^\s*([YS])((?:\((?:@ARGS@)\))*):\s?(.*)$""")
    val COLOR_ARG_RE = rx("""^#?(@C@)$""")
    private val S_ONLY_RE = rx("""\((wait|cl\s+bg|bg|font|-bg|-font|back|clear|run|set|-set|rows|-rows|wipe|cols|-cols|lh|-lh|pad|-pad)(?=[\s)])""")
    private val ELEM_RE = rx("""^\((-?)(grt|ps2|ps|cur|inp)\)""")
    private val WAIT_TAG_RE = rx("""\(wait\s*(\d+(?:\.\d+)?)\)""")
    private val RUN_RE = rx("""^\(run\s+([^()]+)\)""")
    private val SET_RE = rx("""^\((-?)set\s+([A-Za-z_]\w*)\)""")
    val PS_RE = rx("""^\(ps2?\)""")
    private val VAR_RE = rx("""\{([A-Za-z_]\w*|\d+|\*)\}""", false)
    private val PH_RE = rx("""\{(\d+|\*)\}""", false)
    private val SYS_RE = rx("""\((?:cl\s*#?(@C@)|sz\s*(\d{1,2})|(-cl)|(-sz)|wait\s*(\d+(?:\.\d+)?)|cl\s+bg\s*#?(@C@)|bg\s+([^()]+)|(-bg)|font\s+([^()]+)|(-font)|(back)(?:\s+(\d+))?|(clear)|rows\s+(\d{1,3}|auto)|(-rows)|(wipe)|cols\s+(\d{1,3})|(-cols)|lh\s+(\d+(?:\.\d+)?)|(-lh)|pad\s+(\d{1,2})|(-pad))\)""")
    private const val CAPTURE = """("[^"]*"|'[^']*'|\S+)"""      // одно слово, можно в кавычках
    private val ANY_TAG = Regex("""\([^)]*\)""")
    private val WS = Regex(FLAGS_U + "\\s+")

    private fun MatchResult.g(i: Int): String? = groups[i]?.value

    // ---------- мелочи ----------

    fun normColor(h: String): String {
        val l = h.lowercase()
        return if (l.length == 3) l.map { "$it$it" }.joinToString("") else l
    }

    fun clampSz(n: Int): Int = maxOf(MIN_SZ, minOf(MAX_SZ, n))

    /** Убрать теги цвета и размера: что останется, то и вводит пользователь. */
    fun stripTags(text: String): String = TAG_RE.replace(text, "")

    fun norm(cmd: String): String = cmd.split(WS).filter { it.isNotEmpty() }.joinToString(" ")

    private fun cpCount(s: String): Int = s.codePointCount(0, s.length)

    /** Строка -> символы по кодовым точкам (как в Python: эмодзи это один символ). */
    private fun chars(s: String): List<String> {
        val out = ArrayList<String>(s.length)
        var i = 0
        while (i < s.length) {
            val n = Character.charCount(s.codePointAt(i))
            out.add(s.substring(i, i + n))
            i += n
        }
        return out
    }

    // ---------- клетки текста ----------

    data class Cell(val ch: String, val color: String?, val size: Int?)

    /**
     * Строка -> клетки (символ, цвет, размер). base* = вид по умолчанию (S(cl) и S(sz)),
     * в styled-тексте дополнительно разбираются теги (cl #цвет), (sz N), (-cl), (-sz).
     */
    fun cellsOf(text: String, baseColor: String?, baseSize: Int?, styled: Boolean): List<Cell> {
        if (!styled) return chars(text).map { Cell(it, baseColor, baseSize) }
        val cells = ArrayList<Cell>()
        var color = baseColor
        var size = baseSize
        var pos = 0
        for (m in TAG_RE.findAll(text)) {
            for (c in chars(text.substring(pos, m.range.first))) cells.add(Cell(c, color, size))
            val g1 = m.g(1)
            val g2 = m.g(2)
            val g3 = m.g(3)
            when {
                g1 != null -> color = normColor(g1)
                g2 != null -> size = clampSz(g2.toInt())
                g3 != null -> color = baseColor
                else -> size = baseSize
            }
            pos = m.range.last + 1
        }
        for (c in chars(text.substring(pos))) cells.add(Cell(c, color, size))
        return cells
    }

    /** Курсор в «выключенной» фазе мигания: те же теги, а видимые символы заменены пробелами. */
    fun blankCursor(cur: String): String {
        val out = StringBuilder()
        var pos = 0
        for (m in TAG_RE.findAll(cur)) {
            out.append(" ".repeat(cpCount(cur.substring(pos, m.range.first)))).append(m.value)
            pos = m.range.last + 1
        }
        out.append(" ".repeat(cpCount(cur.substring(pos))))
        return out.toString()
    }

    /** Во сколько раз символ размера size больше обычного. */
    fun ratio(size: Int?): Double = if (size == null) 1.0 else size / BASE_SP.toDouble()

    class Row(val cells: List<Cell>, val ratio: Double)

    /** Жёсткий перенос по ширине limit (cw = ширина обычного символа). Цвета и размеры при переносе не теряются. */
    fun wrapCells(cells: List<Cell>, limit: Double, cw: Double): List<Row> {
        val rows = ArrayList<List<Cell>>()
        var row = ArrayList<Cell>()
        var used = 0.0
        for (cell in cells) {
            val w = cw * ratio(cell.size)
            if (row.isNotEmpty() && used + w > limit) {
                rows.add(row)
                row = ArrayList()
                used = 0.0
            }
            row.add(cell)
            used += w
        }
        rows.add(row)
        return rows.map { r -> Row(r, r.maxOfOrNull { ratio(it.size) } ?: 1.0) }
    }

    // ---------- разбор строки функции ----------

    data class Parsed(val prefix: String, val text: String)

    /**
     * 'S(sz 20)(grt):текст' -> ('S', '(grt)(sz 20)текст'); null, если это не строка с префиксом.
     * Аргументы до двоеточия переезжают в начало текста; (grt)/(ps)/(cur)/(inp)/(run)/(set) всегда первым.
     */
    fun parseLine(line: String): Parsed? {
        val m = LINE_RE.find(line) ?: return null
        val tags = ANY_TAG.findAll(m.g(2) ?: "").map { it.value }.toList()
        val idx = tags.indexOfFirst { ELEM_RE.containsMatchIn(it) || RUN_RE.containsMatchIn(it) || SET_RE.containsMatchIn(it) }
        val named = idx >= 0 && (RUN_RE.containsMatchIn(tags[idx]) || SET_RE.containsMatchIn(tags[idx]))
        // имена в (run имя) и (set имя) хранят регистр
        val elem = if (idx < 0) "" else if (named) tags[idx] else tags[idx].lowercase()
        val rest = tags.filterIndexed { i, _ -> i != idx }.joinToString("")
        return Parsed(m.g(1)!!.uppercase(), elem + rest + (m.g(3) ?: ""))
    }

    /** Аргументы, которые бывают только у S: grt, ps, ps2, cur, inp, wait, bg, cl bg, font, back, clear, run, set, ... */
    fun lineError(p: Parsed): String? {
        if (p.prefix != "S") {
            val e = ELEM_RE.find(p.text)
            if (e != null) return "Y: cannot have (" + (e.g(1) ?: "") + e.g(2)!!.lowercase() + ")"
            val s = S_ONLY_RE.find(p.text)
            if (s != null) return s.g(1)!!.replace(WS, " ").lowercase() + ": only in S:"
        }
        return null
    }

    // ---------- действия очереди ----------

    sealed class Act {
        data class Say(val text: String) : Act()
        data class Grt(val body: String) : Act()
        data class SetElem(val name: String, val value: String?) : Act()
        data class SetVar(val name: String, val value: String?) : Act()
        data class Cl(val color: String?) : Act()
        data class Sz(val size: Int?) : Act()
        data class Wait(val seconds: Double) : Act()
        data class BgColor(val color: String) : Act()
        data class BgImg(val name: String) : Act()
        data object BgReset : Act()
        data class Font(val name: String?) : Act()
        data class Back(val n: Int) : Act()
        data object Clear : Act()
        data class Rows(val n: Int) : Act()
        data object Wipe : Act()
        data class Cols(val n: Int) : Act()
        data class Lh(val v: Double) : Act()
        data class Pad(val n: Int) : Act()
        data class Run(val name: String, val trigger: String?) : Act()
    }

    private fun waits(body: String): List<Act> =
        WAIT_TAG_RE.findAll(body).map { Act.Wait(minOf(it.g(1)!!.toDouble(), MAX_WAIT)) }.toList()

    /** Строки функции (префикс, текст) -> простые действия. Аргументы S идут слева направо. */
    fun expand(items: List<Pair<String, String>>): List<Act> {
        val acts = ArrayList<Act>()
        for ((prefix, text) in items) {
            val isS = prefix == "S"
            val m = if (isS) ELEM_RE.find(text) else null
            val r = if (isS) RUN_RE.find(text) else null
            val v = if (isS) SET_RE.find(text) else null
            if (!isS) {
                acts.add(Act.Say(text))
            } else if (r != null) {
                val body = text.substring(r.range.last + 1)
                acts.addAll(waits(body))
                val trigger = norm(stripTags(WAIT_TAG_RE.replace(body, "")))
                acts.add(Act.Run(r.g(1)!!.trim(), if (trigger.isEmpty()) null else trigger))
            } else if (v != null) {
                val body = text.substring(v.range.last + 1)
                acts.addAll(waits(body))
                val forget = v.g(1)!!.isNotEmpty()
                acts.add(Act.SetVar(v.g(2)!!, if (forget) null else WAIT_TAG_RE.replace(body, "")))
            } else if (m != null) {
                val name = m.g(2)!!.lowercase()
                var body = text.substring(m.range.last + 1)
                acts.addAll(waits(body))
                body = WAIT_TAG_RE.replace(body, "")
                val reset = m.g(1)!!.isNotEmpty()
                if (name == "grt" && !reset) acts.add(Act.Grt(body))
                else acts.add(Act.SetElem(name, if (reset) null else body))
            } else {
                for (t in SYS_RE.findAll(text)) sysAct(t)?.let { acts.add(it) }
            }
        }
        return acts
    }

    /** Один аргумент S(...) -> действие (номера групп как в SYS_RE). */
    private fun sysAct(t: MatchResult): Act? {
        t.g(1)?.let { return Act.Cl(normColor(it)) }
        t.g(2)?.let { return Act.Sz(clampSz(it.toInt())) }
        if (t.g(3) != null) return Act.Cl(null)
        if (t.g(4) != null) return Act.Sz(null)
        t.g(5)?.let { return Act.Wait(minOf(it.toDouble(), MAX_WAIT)) }
        t.g(6)?.let { return Act.BgColor(normColor(it)) }
        t.g(7)?.let { return Act.BgImg(it.trim()) }
        if (t.g(8) != null) return Act.BgReset
        t.g(9)?.let { return Act.Font(it.trim()) }
        if (t.g(10) != null) return Act.Font(null)
        if (t.g(11) != null) return Act.Back(t.g(12)?.toInt() ?: 1)
        if (t.g(13) != null) return Act.Clear
        t.g(14)?.let { return Act.Rows(if (it.lowercase() == "auto") 0 else maxOf(1, it.toInt())) }
        if (t.g(15) != null) return Act.Rows(0)
        if (t.g(16) != null) return Act.Wipe
        t.g(17)?.let { return Act.Cols(it.toInt()) }
        if (t.g(18) != null) return Act.Sz(null)
        t.g(19)?.let { return Act.Lh(minOf(2.0, maxOf(0.5, it.toDouble()))) }
        if (t.g(20) != null) return Act.Lh(1.0)
        t.g(21)?.let { return Act.Pad(minOf(60, it.toInt())) }
        if (t.g(22) != null) return Act.Pad(8)
        return null
    }

    // ---------- вид набираемого текста ----------

    /** S(inp): цвет и размер из тегов (учитываются только (cl) и (sz), сбросы игнорируются) поверх общего вида. */
    fun inpStyle(inp: String, color: String?, size: Int?): Pair<String?, Int?> {
        var c = color
        var s = size
        for (m in TAG_RE.findAll(inp)) {
            val g1 = m.g(1)
            val g2 = m.g(2)
            if (g1 != null) c = normColor(g1) else if (g2 != null) s = clampSz(g2.toInt())
        }
        return Pair(c, s)
    }

    /** Из текста оставить только теги цвета и размера (для S(inp)). */
    fun tagsOnly(text: String): String = TAG_RE.findAll(text).joinToString("") { it.value }

    // ---------- переменные и аргументы команд ----------

    /**
     * {имя} -> значение (неизвестное остаётся как есть); {{ и }} дают { и }.
     * onlyArgs: подставляются только {1}, {*} и т.п., остальное и {{ }} остаются на потом.
     */
    fun subst(text: String, values: Map<String, String>, onlyArgs: Boolean = false): String {
        var t = text.replace("{{", "\u0000").replace("}}", "\u0001")
        t = VAR_RE.replace(t) { m ->
            val k = m.groupValues[1]
            if (onlyArgs && !(k.all { it.isDigit() } || k == "*")) m.value else (values[k] ?: m.value)
        }
        return if (onlyArgs) t.replace("\u0000", "{{").replace("\u0001", "}}")
        else t.replace("\u0000", "{").replace("\u0001", "}")
    }

    class Trigger(val regex: Regex, val nums: List<String>)

    /** Y: с {1} {*} -> (регулярка, номера по порядку групп). */
    fun triggerRegex(key: String): Trigger {
        val sb = StringBuilder("^")
        val nums = ArrayList<String>()
        var pos = 0
        for (m in PH_RE.findAll(key)) {
            sb.append(Regex.escape(key.substring(pos, m.range.first)))
            val n = m.g(1)!!
            nums.add(n)
            sb.append(if (n == "*") "(.*)" else CAPTURE)
            pos = m.range.last + 1
        }
        sb.append(Regex.escape(key.substring(pos))).append("\$")
        return Trigger(Regex(FLAGS_U + sb.toString()), nums)
    }

    fun hasPlaceholder(key: String): Boolean = PH_RE.containsMatchIn(key)

    /** Длина Y: без {1}/{*} (чем больше, тем конкретнее шаблон). */
    fun literalLength(key: String): Int = cpCount(PH_RE.replace(key, ""))

    fun unquote(v: String): String =
        if (v.length >= 2 && v[0] == v[v.length - 1] && (v[0] == '"' || v[0] == '\'')) v.substring(1, v.length - 1) else v

    /** Разбор строки с кавычками: fc "my test" -> [fc, my test]. Как shlex.split, а при незакрытой кавычке по пробелам. */
    fun splitArgs(line: String): List<String> =
        try {
            shlexSplit(line)
        } catch (e: IllegalArgumentException) {
            line.split(WS).filter { it.isNotEmpty() }.map { it.trim('"', '\'') }
        }

    /** Порт shlex.split (POSIX, без комментариев). */
    private fun shlexSplit(s: String): List<String> {
        val tokens = ArrayList<String>()
        val cur = StringBuilder()
        var inToken = false
        var i = 0
        val n = s.length
        while (i < n) {
            val c = s[i]
            when {
                c == ' ' || c == '\t' || c == '\r' || c == '\n' -> {
                    if (inToken) {
                        tokens.add(cur.toString())
                        cur.setLength(0)
                        inToken = false
                    }
                    i++
                }
                c == '\\' -> {
                    if (i + 1 >= n) throw IllegalArgumentException("No escaped character")
                    cur.append(s[i + 1])
                    inToken = true
                    i += 2
                }
                c == '\'' -> {
                    val end = s.indexOf('\'', i + 1)
                    if (end < 0) throw IllegalArgumentException("No closing quotation")
                    cur.append(s, i + 1, end)
                    inToken = true
                    i = end + 1
                }
                c == '"' -> {
                    i++
                    var closed = false
                    while (i < n) {
                        val d = s[i]
                        if (d == '"') {
                            closed = true
                            i++
                            break
                        }
                        if (d == '\\') {
                            if (i + 1 >= n) throw IllegalArgumentException("No escaped character")
                            val e = s[i + 1]
                            if (e == '"' || e == '\\') cur.append(e) else cur.append(d).append(e)
                            i += 2
                        } else {
                            cur.append(d)
                            i++
                        }
                    }
                    if (!closed) throw IllegalArgumentException("No closing quotation")
                    inToken = true
                }
                else -> {
                    cur.append(c)
                    inToken = true
                    i++
                }
            }
        }
        if (inToken) tokens.add(cur.toString())
        return tokens
    }
}

