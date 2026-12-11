package yoqurt.core

import yoqurt.core.Syntax.Act
import yoqurt.core.Syntax.Cell

/** Кусок записи истории: текст со своим видом по умолчанию, запомненным в момент добавления. */
class Seg(val text: String, val styled: Boolean, val color: String?, val size: Int?)

interface Cancelable {
    fun cancel()
}

/** Таймер для S(wait N). На Android это Handler, в тестах поддельный. */
interface Scheduler {
    fun schedule(seconds: Double, action: () -> Unit): Cancelable
}

/** Хранилище файлов functions.json и settings.json. */
interface Store {
    fun read(name: String): String?
    fun write(name: String, text: String): Boolean
}

/** Всё, что связано с файлами и экраном: обои и шрифты. */
interface Assets {
    fun backgroundExists(name: String): Boolean
    fun fontExists(name: String): Boolean

    /** Применить цвет обоев и картинку (пустое имя = без картинки). false, если картинку не удалось загрузить. */
    fun applyBackground(color: String, image: String): Boolean

    /** Загрузить шрифт из fonts/ (null = обычный). false, если не получилось. */
    fun loadFont(name: String?): Boolean
}

/**
 * Движок терминала без экрана: история, приветствие, функции, очередь воспроизведения с паузами,
 * переменные и настройки. Порт класса Terminal из Python-прототипа; отрисовку делает UI,
 * который читает состояние и вызывается через onChange.
 */
class Engine(
    private val store: Store,
    private val assets: Assets,
    private val scheduler: Scheduler,
) {
    companion object {
        const val FUNC_FILE = "functions.json"
        const val SET_FILE = "settings.json"
        private val DEFAULTS: Map<String, String> = mapOf(
            "ps" to Constants.PROMPT, "ps2" to Constants.PROMPT_FC, "cur" to Constants.CURSOR, "inp" to "",
        )
    }

    /** Блок функции: строка Y: (с тегами) и ответные строки. */
    private class Block(val y: String) {
        val out = ArrayList<Pair<String, String>>()
    }

    private class PatternTrigger(val regex: Regex, val nums: List<String>, val block: Block, val literal: Int)
    private class Hit(val block: Block, val args: Map<String, String>)

    class Recording(val name: String) {
        val items = ArrayList<Pair<String, String>>()
    }

    private sealed class Q {
        class Raw(val prefix: String, val text: String) : Q()
        class Do(val act: Act) : Q()
    }

    // ---- состояние, которое читает UI ----
    val entries = ArrayList<List<Seg>>()
    var greeting: List<Pair<String, String>> = Constants.defaultGreeting()
    val funcs = LinkedHashMap<String, List<Pair<String, String>>>()
    var recording: Recording? = null
    val vars = LinkedHashMap<String, String>()
    var textColor: String? = null
    var textSize: Int? = null
    var ps: String = Constants.PROMPT
    var ps2: String = Constants.PROMPT_FC
    var cur: String = Constants.CURSOR
    var inp: String = ""
    var font: String = ""
    var rows: Int = 0
    var lineMul: Double = 1.0
    var pad: Int = 8
    var bgColor: String = Constants.DEFAULT_BG
    var bgImage: String = ""
    var playing: Boolean = false
        private set
    var input: String = ""
        private set

    /** Размеры области текста в пикселях, их сообщает UI (нужны для S(cols N)). */
    var limit: Double = 300.0
    var cw: Double = 10.0

    var onChange: () -> Unit = {}

    // ---- внутреннее ----
    private val triggers = HashMap<String, Block>()
    private var patterns = ArrayList<PatternTrigger>()
    private var args: Map<String, String> = emptyMap()
    private val queue = ArrayList<Q>()
    private var grt = ArrayList<Pair<String, String>>()
    private var skipping = false
    private var timer: Cancelable? = null
    private var runs = 0
    private var added = 0

    // ================= ввод и события UI =================

    /** Набор текста. Пока играет функция, набирать нельзя. */
    fun setInput(text: String) {
        input = if (playing) "" else text
        onChange()
    }

    /** Enter. */
    fun submit() {
        if (playing) {
            input = ""
            onChange()
            return
        }
        val line = input
        input = ""
        push(echoSegs(line, false))
        if (recording != null) record(line) else run(line)
        onChange()
    }

    /** Тап по экрану: во время паузы пропускает все паузы. Возвращает true, если тап обработан. */
    fun tap(): Boolean {
        if (!playing) return false
        skip()
        return true
    }

    // ================= оформление строк =================

    /** Приглашение с тегами: PS2 во время записи fc, иначе PS. Пробел в конце добавляется сам. */
    fun psText(): String {
        val t = Syntax.subst(if (recording != null) ps2 else ps, values())
        val vis = Syntax.stripTags(t)
        return if (vis.isNotEmpty() && !vis.endsWith(" ")) "$t " else t
    }

    /** Вид набираемого текста: S(inp) поверх общего вида. */
    fun typedStyle(): Pair<String?, Int?> = Syntax.inpStyle(inp, textColor, textSize)

    private fun echoSegs(typed: String, styled: Boolean): List<Seg> {
        val (color, size) = typedStyle()
        return listOf(Seg(psText(), true, textColor, textSize), Seg(typed, styled, color, size))
    }

    /** Строка ввода: приглашение, набранный текст и курсор, у каждого свой вид по умолчанию. */
    fun liveCells(cursorOn: Boolean): List<Cell> {
        val (color, size) = typedStyle()
        val c = if (cursorOn) cur else Syntax.blankCursor(cur)
        return Syntax.cellsOf(psText(), textColor, textSize, true) +
            Syntax.cellsOf(input, color, size, false) +
            Syntax.cellsOf(c, textColor, textSize, true)
    }

    fun segCells(segs: List<Seg>): List<Cell> {
        val out = ArrayList<Cell>()
        for (s in segs) out.addAll(Syntax.cellsOf(s.text, s.color, s.size, s.styled))
        return out
    }

    fun greetingCells(): List<List<Cell>> = greeting.map { Syntax.cellsOf(it.second, null, null, true) }

    // ================= история =================

    fun say(text: String, styled: Boolean = false) {
        push(listOf(Seg(text, styled, textColor, textSize)))
    }

    private fun push(segs: List<Seg>) {
        entries.add(segs)
        if (playing) added++
        if (entries.size > Constants.MAX_ENTRIES) entries.subList(0, entries.size - Constants.MAX_ENTRIES).clear()
        onChange()
    }

    // ================= переменные =================

    private fun values(): Map<String, String> {
        val d = LinkedHashMap<String, String>(Constants.DEFAULT_VARS)
        d.putAll(vars)
        d.putAll(args)
        return d
    }

    /** Подстановка {имя} прямо перед выполнением строки. В S(ps) и S(ps2) только {1}, {*}: остальное при показе. */
    private fun substText(prefix: String, text: String): String =
        if (prefix == "S" && Syntax.PS_RE.containsMatchIn(text)) Syntax.subst(text, args, true)
        else Syntax.subst(text, values())

    /** Приветствие запоминает цвет и размер, которые действовали на момент его установки. */
    private fun baked(body: String): String {
        val tc = textColor
        val ts = textSize
        val head = (if (tc != null && tc.isNotEmpty()) "(cl #$tc)" else "") + (if (ts != null && ts != 0) "(sz $ts)" else "")
        return head + body
    }

    // ================= функции и триггеры =================

    private fun rebuildTriggers() {
        triggers.clear()
        val found = ArrayList<PatternTrigger>()
        for (items in funcs.values) {
            var current: Block? = null
            for ((prefix, text) in items) {
                if (prefix == "Y") {
                    val cmd = Syntax.norm(Syntax.stripTags(text))
                    if (cmd.isEmpty()) {
                        current = null
                        continue
                    }
                    val block = Block(text)
                    current = block
                    if (Syntax.hasPlaceholder(cmd)) {
                        val t = Syntax.triggerRegex(cmd)
                        found.add(PatternTrigger(t.regex, t.nums, block, Syntax.literalLength(cmd)))
                    } else {
                        triggers[cmd] = block
                    }
                } else {
                    current?.out?.add(Pair(prefix, text))
                }
            }
        }
        patterns = ArrayList(found.sortedByDescending { it.literal })      // конкретный шаблон раньше общего
    }

    /** Введённая команда -> (блок функции, аргументы {0} {1} ...). Точное Y: важнее шаблона. */
    private fun match(cmd: String): Hit? {
        val exact = triggers[cmd]
        if (exact != null) return Hit(exact, mapOf("0" to cmd))
        for (p in patterns) {
            val m = p.regex.find(cmd) ?: continue
            val a = LinkedHashMap<String, String>()
            a["0"] = cmd
            for (i in p.nums.indices) {
                val g = m.groupValues[i + 1]
                a[p.nums[i]] = if (p.nums[i] == "*") g else Syntax.unquote(g)
            }
            return Hit(p.block, a)
        }
        return null
    }

    /** Блок функции name для S(run): первый Y-блок или тот, чей Y совпадает с cmd. Возвращает (строки, ошибка). */
    private fun findBlock(name: String, cmd: String?): Pair<List<Pair<String, String>>?, String?> {
        val items = funcs[name] ?: return Pair(null, "run: no such function: $name")
        val out = ArrayList<Pair<String, String>>()
        var found = false
        for ((prefix, text) in items) {
            if (prefix == "Y") {
                if (found) break
                found = cmd == null || Syntax.norm(Syntax.stripTags(text)) == cmd
            } else if (found) {
                out.add(Pair(prefix, text))
            }
        }
        if (!found) return Pair(null, "run: no such command in $name: $cmd")
        return Pair(out, null)
    }

    // ================= команды =================

    private fun fc(a: List<String>) {
        if (a.isEmpty()) {
            say("usage: fc name           record a function (finish with: end name)")
            say("       fc list           list functions")
            say("       fc show name      show a function")
            say("       fc del name       delete a function")
        } else if (a == listOf("list")) {
            if (funcs.isEmpty()) say("no functions")
            for ((name, items) in funcs) say("$name (${items.count { it.first == "Y" }})")
        } else if ((a[0] == "show" || a[0] == "del") && a.size > 1) {
            val name = a.drop(1).joinToString(" ")
            val items = funcs[name]
            if (items == null) {
                say("fc: no such function: $name")
            } else if (a[0] == "show") {
                for ((prefix, text) in items) say(if (prefix == "Y" || prefix == "S") "$prefix: $text" else text)
            } else {
                funcs.remove(name)
                save()
                rebuildTriggers()
            }
        } else if (a[0] == "show" || a[0] == "del") {
            say("usage: fc ${a[0]} name")
        } else {
            recording = Recording(a.joinToString(" "))
        }
    }

    /** Строка, введённая во время записи функции. */
    private fun record(line: String) {
        val rec = recording ?: return
        val parts = Syntax.splitArgs(line)
        if (parts.isNotEmpty() && parts[0] == "end" && parts.size <= 2) {
            val name = rec.name
            if (parts.size == 2 && parts[1] != name) {
                say("end: expected \"$name\"")
                return
            }
            val items = ArrayList(rec.items)
            recording = null
            if (items.none { it.first == "Y" && it.second.isNotBlank() }) {
                say("function \"$name\" has no Y: line, not saved")
                return
            }
            funcs[name] = items
            save()
            rebuildTriggers()
            return
        }
        val parsed = Syntax.parseLine(line)
        if (parsed != null) {
            val err = Syntax.lineError(parsed)
            if (err != null) {
                say(err)
                return
            }
            rec.items.add(Pair(parsed.prefix, parsed.text))
        } else {
            rec.items.add(Pair("T", line))                 // ответный текст (T внутри, вводить не нужно)
        }
    }

    private fun run(line: String) {
        val cmd = Syntax.norm(line)
        if (cmd.isEmpty()) return
        val parsed = Syntax.parseLine(line)
        if (parsed != null) {
            val err = Syntax.lineError(parsed)
            if (err != null) {
                say(err)
                return
            }
            if (parsed.prefix == "S") {                    // S(...): прямо в терминале
                play(listOf(Pair(parsed.prefix, parsed.text)), emptyMap())
                return
            }
        }
        val a = Syntax.splitArgs(cmd)
        val head = a.firstOrNull() ?: ""
        if (head == "fc") {
            fc(a.drop(1))
        } else if (cmd == "clear") {
            entries.clear()
        } else if (cmd == "wipe") {
            entries.clear()
            greeting = emptyList()
            saveSettings()
        } else if (head == "help") {
            val lines = if (a.size > 1 && a[1].lowercase() == "s") Constants.HELP_S else Constants.HELP_MAIN
            for (l in lines) say(l)
        } else if (head == "bg") {
            bg(a.drop(1))
        } else if (head == "cl" && a.getOrNull(1) == "bg") {
            clBg(a.drop(2))
        } else {
            val hit = match(cmd)
            if (hit == null) {
                say("bash: $head: command not found")
                return
            }
            entries[entries.size - 1] = echoSegs(Syntax.subst(hit.block.y, hit.args, true), true)   // красится, как записано в Y:
            play(hit.block.out, hit.args)
        }
    }

    private fun bg(a: List<String>) {
        if (a.isEmpty()) {
            say("usage: bg file          wallpaper from backgrounds/")
            say("       bg off           remove wallpaper")
            say("       cl bg #rrggbb    wallpaper colour")
            return
        }
        val err = setBgImage(a.joinToString(" "))
        if (err != null) {
            say(err)
            return
        }
        saveSettings()
    }

    private fun clBg(a: List<String>) {
        val m = if (a.size == 1) Syntax.COLOR_ARG_RE.find(a[0]) else null
        if (m == null) {
            say("usage: cl bg #rrggbb")
            return
        }
        setBgColor(m.groupValues[1])
        saveSettings()
    }

    // ================= обои, шрифт, размеры =================

    private fun plainName(name: String): Boolean = !name.contains('/') && !name.contains('\\')

    private fun applyBg(): Boolean {
        val ok = assets.applyBackground(bgColor, bgImage)
        if (!ok) bgImage = ""
        return ok
    }

    /** Картинка на обои из backgrounds/ ('off' убирает). Возвращает текст ошибки или null. */
    private fun setBgImage(name: String): String? {
        if (name.lowercase() == "off") {
            bgImage = ""
            applyBg()
            return null
        }
        if (name.isEmpty() || !plainName(name) || !assets.backgroundExists(name)) return "bg: backgrounds/$name: no such file"
        val previous = bgImage
        bgImage = name
        if (!applyBg()) {
            bgImage = previous
            applyBg()
            return "bg: cannot load $name"
        }
        return null
    }

    /** Цвет обоев; картинка при этом убирается. */
    @JvmName("applyGreeting")
    private fun setBgColor(hex: String) {
        bgColor = Syntax.normColor(hex)
        bgImage = ""
        applyBg()
    }

    /** Шрифт из fonts/ (null = обычный). Возвращает текст ошибки или null. */
    private fun setFont(name: String?): String? {
        if (name != null && (!plainName(name) || !assets.fontExists(name))) return "font: fonts/$name: no such file"
        val previous = font
        font = name ?: ""
        if (!assets.loadFont(name)) {
            font = previous
            assets.loadFont(if (previous.isEmpty()) null else previous)
            return "font: cannot load $name"
        }
        onChange()
        return null
    }

    /** S(cols N): размер шрифта, при котором в строку влезает N символов (самый крупный из допустимых). */
    private fun setCols(n: Int) {
        val cols = maxOf(10, n)
        var best = Syntax.MIN_SZ
        for (sz in Syntax.MAX_SZ downTo Syntax.MIN_SZ) {
            if (cols * cw * Syntax.ratio(sz) <= limit) {
                best = sz
                break
            }
        }
        textSize = if (best == Syntax.BASE_SP) null else best
    }

    // ================= приветствие и элементы =================

    /** items: (префикс, текст). Если везде пусто, приветствие убирается. */
    @JvmName("applyGreeting")
    private fun setGreeting(items: List<Pair<String, String>>) {
        greeting = if (items.all { Syntax.stripTags(it.second).isBlank() }) emptyList() else items
        saveSettings()
        onChange()
    }

    /** S(ps / ps2 / cur / inp): новое значение; null = вернуть по умолчанию. */
    private fun setElement(name: String, value: String?) {
        if (name == "grt") {                               // сюда доходит только S(-grt):
            setGreeting(Constants.defaultGreeting())
            return
        }
        var v = value
        if (v == null) v = DEFAULTS.getValue(name) else if (name == "inp") v = Syntax.tagsOnly(v)   // inp хранит только цвет и размер
        when (name) {
            "ps" -> ps = v
            "ps2" -> ps2 = v
            "cur" -> cur = v
            "inp" -> inp = v
        }
    }

    // ================= проигрывание функций =================

    /**
     * Сыграть строки функции по очереди. Пока идёт S(wait), ввод заблокирован, а тап пропускает паузы.
     * a: слова введённой команды ({0}, {1}, ...). Переменные подставляются в строку прямо перед её выполнением.
     */
    private fun play(items: List<Pair<String, String>>, a: Map<String, String>) {
        queue.clear()
        for ((p, t) in items) queue.add(Q.Raw(p, t))
        grt = ArrayList()
        playing = true
        skipping = false
        runs = 0
        added = 0
        args = LinkedHashMap(a)
        step()
    }

    private fun step() {
        timer = null
        while (queue.isNotEmpty()) {
            val q = queue.removeAt(0)
            if (q is Q.Raw) {                              // строка функции: подставить переменные и разобрать
                val acts = Syntax.expand(listOf(Pair(q.prefix, substText(q.prefix, q.text))))
                queue.addAll(0, acts.map { Q.Do(it) })
                continue
            }
            val act = (q as Q.Do).act
            when (act) {
                is Act.Say -> say(act.text, true)
                is Act.Grt -> grt.add(Pair("S", baked(act.body)))      // приветствие запоминает вид на этот момент
                is Act.Cl -> textColor = act.color
                is Act.Sz -> textSize = act.size
                is Act.SetElem -> setElement(act.name, act.value)
                is Act.SetVar -> if (act.value == null) vars.remove(act.name) else vars[act.name] = act.value
                is Act.BgColor -> setBgColor(act.color)
                is Act.BgImg -> {
                    val err = setBgImage(act.name)
                    if (err != null) say(err)
                }
                is Act.BgReset -> {
                    bgColor = Constants.DEFAULT_BG
                    bgImage = ""
                    applyBg()
                }
                is Act.Font -> {
                    val err = setFont(act.name)
                    if (err != null) say(err)
                }
                is Act.Clear -> entries.clear()
                is Act.Wipe -> {                           // весь текст, вместе с приветствием
                    entries.clear()
                    greeting = emptyList()
                }
                is Act.Rows -> rows = act.n
                is Act.Cols -> setCols(act.n)
                is Act.Lh -> {
                    lineMul = act.v
                    onChange()
                }
                is Act.Pad -> {
                    pad = act.n
                    onChange()
                }
                is Act.Back -> {
                    val n = minOf(act.n, added)            // только строки, которые добавила сама функция
                    if (n > 0) {
                        entries.subList(entries.size - n, entries.size).clear()
                        added -= n
                    }
                }
                is Act.Run -> {
                    runs++
                    if (runs > Constants.MAX_RUNS) {
                        queue.clear()
                        say("run: too many nested runs")
                    } else {
                        val (block, err) = findBlock(act.name, act.trigger)
                        if (err != null || block == null) {
                            say(err ?: "")
                        } else {
                            queue.addAll(0, block.map { Q.Raw(it.first, it.second) })   // блок играется на месте вызова
                        }
                    }
                }
                is Act.Wait -> {
                    if (skipping) continue
                    timer = scheduler.schedule(act.seconds) { step() }
                    onChange()
                    return
                }
            }
        }
        playing = false
        args = emptyMap()
        if (grt.isNotEmpty()) {
            setGreeting(ArrayList(grt))
            grt = ArrayList()
        }
        saveSettings()
        onChange()
    }

    /** Тап во время ожидания: пропустить все паузы и сразу доиграть функцию. */
    private fun skip() {
        timer?.cancel()
        skipping = true                                    // дальше все S(wait) пропускаются
        step()
    }

    // ================= сохранение и загрузка =================

    private fun readJson(name: String): Any? =
        try {
            val text = store.read(name)
            if (text == null) null else Json.parse(text)
        } catch (e: Exception) {
            null
        }

    private fun pyStr(v: Any?): String = when (v) {
        null -> "None"
        is Boolean -> if (v) "True" else "False"
        else -> v.toString()
    }

    fun load() {
        funcs.clear()
        val f = readJson(FUNC_FILE)
        if (f is Map<*, *>) {
            for ((k, v) in f) {
                val items = ArrayList<Pair<String, String>>()
                if (v is List<*>) {
                    for (it in v) {
                        if (it is List<*> && it.size >= 2) items.add(Pair(pyStr(it[0]), pyStr(it[1])))
                    }
                }
                funcs[k.toString()] = items
            }
        }
        val raw = readJson(SET_FILE)
        val s: Map<*, *> = if (raw is Map<*, *>) raw else emptyMap<String, Any?>()
        try {
            val g = s["greeting"] as? List<*>
            if (g != null) {
                val saved = ArrayList<Pair<String, String>>()
                for (it in g) {
                    val pair = it as? List<*> ?: throw IllegalArgumentException("не пара")
                    if (pair.size != 2) throw IllegalArgumentException("не пара")
                    saved.add(Pair(pyStr(pair[0]), pyStr(pair[1])))
                }
                if (Constants.LEGACY_GREETINGS.none { it == saved }) greeting = saved   // прежнее приветствие по умолчанию заменяется нынешним
            }
        } catch (e: Exception) {
            // нет сохранённого приветствия: остаётся по умолчанию
        }
        val bgc = pyStr(s["bg_color"] ?: Constants.DEFAULT_BG).trimStart('#')
        bgColor = if (Syntax.COLOR_ARG_RE.containsMatchIn(bgc)) Syntax.normColor(bgc) else Constants.DEFAULT_BG
        bgImage = pyStr(s["bg_image"] ?: "")
        val tc = pyStr(s["text_color"] ?: "").trimStart('#')
        textColor = if (Syntax.COLOR_ARG_RE.containsMatchIn(tc)) Syntax.normColor(tc) else null
        val tsRaw = s["text_size"]
        val ts = when (tsRaw) {
            is Long -> tsRaw.toInt()
            is Double -> tsRaw.toInt()
            is String -> tsRaw.trim().toIntOrNull() ?: 0
            else -> 0
        }
        textSize = if (ts != 0) Syntax.clampSz(ts) else null
        (s["ps"] as? String)?.let { ps = it }
        (s["ps2"] as? String)?.let { ps2 = it }
        (s["cur"] as? String)?.let { cur = it }
        (s["inp"] as? String)?.let { inp = it }
        val fnt = s["font"]
        if (fnt is String && fnt.isNotEmpty() && assets.fontExists(fnt)) font = fnt
        val r = s["rows"]
        rows = if (r is Long && r > 0 && r <= 200) r.toInt() else 0
        val lm = s["lh"]
        lineMul = if (lm is Number && lm.toDouble() >= 0.5 && lm.toDouble() <= 2.0) lm.toDouble() else 1.0
        val pd = s["pad"]
        pad = if (pd is Long && pd >= 0 && pd <= 60) pd.toInt() else 8
        val v = s["vars"]
        vars.clear()
        if (v is Map<*, *>) for ((k, x) in v) vars[k.toString()] = pyStr(x)
        rebuildTriggers()
        applyBg()
        if (font.isNotEmpty()) assets.loadFont(font)
        onChange()
    }

    private fun writeJson(name: String, data: Any?) {
        if (!store.write(name, Json.stringify(data))) say("could not save $name")
    }

    private fun save() {
        val m = LinkedHashMap<String, Any?>()
        for ((name, items) in funcs) m[name] = items.map { listOf(it.first, it.second) }
        writeJson(FUNC_FILE, m)
    }

    private fun saveSettings() {
        val m = LinkedHashMap<String, Any?>()
        m["greeting"] = if (greeting == Constants.defaultGreeting()) null else greeting.map { listOf(it.first, it.second) }
        m["bg_color"] = bgColor
        m["bg_image"] = bgImage
        m["text_color"] = textColor ?: ""
        m["text_size"] = textSize ?: 0
        m["ps"] = ps
        m["ps2"] = ps2
        m["cur"] = cur
        m["inp"] = inp
        m["font"] = font
        m["vars"] = LinkedHashMap(vars)
        m["rows"] = rows
        m["lh"] = lineMul
        m["pad"] = pad
        writeJson(SET_FILE, m)
    }
}
