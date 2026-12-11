package yoqurt.core

import yoqurt.core.Syntax.Act
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Эталонные тесты. Ожидаемые значения получены запуском Python-прототипа (yoqurt.py) на тех же входах.
 * Файл создан автоматически; не править руками: перегенерируйте из прототипа.
 */
class SyntaxGoldenTest {
    private fun n(x: Any?): String = x?.toString() ?: "None"

    private fun fmtParsed(p: Syntax.Parsed?): String = if (p == null) "None" else p.prefix + "|" + p.text

    private fun fmtAct(a: Act): String = when (a) {
        is Act.Say -> "say|" + a.text
        is Act.Grt -> "grt|" + a.body
        is Act.SetElem -> "set|" + a.name + "|" + n(a.value)
        is Act.SetVar -> "setvar|" + a.name + "|" + n(a.value)
        is Act.Cl -> "cl|" + n(a.color)
        is Act.Sz -> "sz|" + n(a.size)
        is Act.Wait -> "wait|" + a.seconds
        is Act.BgColor -> "bgcolor|" + a.color
        is Act.BgImg -> "bgimg|" + a.name
        is Act.BgReset -> "bgreset|"
        is Act.Font -> "font|" + n(a.name)
        is Act.Back -> "back|" + a.n
        is Act.Clear -> "clear|"
        is Act.Rows -> "rows|" + a.n
        is Act.Wipe -> "wipe|"
        is Act.Cols -> "cols|" + a.n
        is Act.Lh -> "lh|" + a.v
        is Act.Pad -> "pad|" + a.n
        is Act.Run -> "run|" + a.name + "|" + n(a.trigger)
    }

    private fun fmtActs(acts: List<Act>): String = acts.joinToString(" ; ") { fmtAct(it) }

    private class R(var text: String, val color: String?, val size: Int?)

    private fun runs(cells: List<Syntax.Cell>): String {
        val out = ArrayList<R>()
        for (c in cells) {
            val last = out.lastOrNull()
            if (last != null && last.color == c.color && last.size == c.size) last.text += c.ch
            else out.add(R(c.ch, c.color, c.size))
        }
        return out.joinToString("¦") { it.text + "|" + n(it.color) + "|" + n(it.size) }
    }

    private val values = mapOf(
"user" to "ubuntu", "host" to "h", "cwd" to "/tmp", "1" to "a.txt", "2" to "b", "*" to "rest of line", "0" to "cmd a.txt", "d" to "(cl #12488b)", "c" to "#0f0", "a" to "A")

    @Test
    fun parseLine() {
        val cases = listOf(
            "S(grt):Welcome" to "S|(grt)Welcome",
            "S(grt):Welcome to Termux!" to "S|(grt)Welcome to Termux!",
            "S(ps):(cl #3ddc84)user(-cl)@host" to "S|(ps)(cl #3ddc84)user(-cl)@host",
            "S(ps2): > " to "S|(ps2)> ",
            "S(ps):" to "S|(ps)",
            "S(PS):UP" to "S|(ps)UP",
            "S(cur):(cl #0f0)█" to "S|(cur)(cl #0f0)█",
            "S(inp):(cl #ffd400)(sz 16)" to "S|(inp)(cl #ffd400)(sz 16)",
            "S(-ps):" to "S|(-ps)",
            "S(-ps2):" to "S|(-ps2)",
            "S(-cur):" to "S|(-cur)",
            "S(-inp):" to "S|(-inp)",
            "S(-grt):" to "S|(-grt)",
            "Y(cl #ff0000):hi MMH!" to "Y|(cl #ff0000)hi MMH!",
            "Y:touch {1}" to "Y|touch {1}",
            "Y:ls -l" to "Y|ls -l",
            "Y(sz 20):big" to "Y|(sz 20)big",
            "S(cl #0f0):" to "S|(cl #0f0)",
            "S(CL #F00):" to "S|(CL #F00)",
            "S(cl ff0000):" to "S|(cl ff0000)",
            "S(-cl):" to "S|(-cl)",
            "S(sz 20):" to "S|(sz 20)",
            "S(-sz):" to "S|(-sz)",
            "S(cl #0f0)(sz 16):" to "S|(cl #0f0)(sz 16)",
            "S(wait 1.5):" to "S|(wait 1.5)",
            "S(wait 2)(cl #f00):" to "S|(wait 2)(cl #f00)",
            "S(wait 9999):" to "S|(wait 9999)",
            "S(wait 1)(wait 2):" to "S|(wait 1)(wait 2)",
            "S(run My Look):" to "S|(run My Look)",
            "S(run MyLook):b" to "S|(run MyLook)b",
            "S(run look)(wait 1):" to "S|(run look)(wait 1)",
            "S(RUN Look):" to "S|(RUN Look)",
            "S(set d):(cl #12488b)" to "S|(set d)(cl #12488b)",
            "S(-set d):" to "S|(-set d)",
            "S(set cwd)(sz 20):{1}" to "S|(set cwd)(sz 20){1}",
            "S(set x)(wait 1):v" to "S|(set x)(wait 1)v",
            "S(SET Name):Val" to "S|(SET Name)Val",
            "S(rows 20):" to "S|(rows 20)",
            "S(rows auto):" to "S|(rows auto)",
            "S(rows 0):" to "S|(rows 0)",
            "S(-rows):" to "S|(-rows)",
            "S(wipe):" to "S|(wipe)",
            "S(clear):" to "S|(clear)",
            "S(back):" to "S|(back)",
            "S(back 3):" to "S|(back 3)",
            "S(cols 80):" to "S|(cols 80)",
            "S(-cols):" to "S|(-cols)",
            "S(lh 0.9):" to "S|(lh 0.9)",
            "S(lh 5):" to "S|(lh 5)",
            "S(lh 0.1):" to "S|(lh 0.1)",
            "S(-lh):" to "S|(-lh)",
            "S(pad 4):" to "S|(pad 4)",
            "S(pad 99):" to "S|(pad 99)",
            "S(-pad):" to "S|(-pad)",
            "S(bg photo.png):" to "S|(bg photo.png)",
            "S(bg off):" to "S|(bg off)",
            "S(bg my photo.png):" to "S|(bg my photo.png)",
            "S(cl bg #112233):" to "S|(cl bg #112233)",
            "S(cl bg 123):" to "S|(cl bg 123)",
            "S(-bg):" to "S|(-bg)",
            "S(font mono.ttf):" to "S|(font mono.ttf)",
            "S(-font):" to "S|(-font)",
            "S(grt)(cl #00f):Blue" to "S|(grt)(cl #00f)Blue",
            "S(grt)(sz 20)(cl #f00):x" to "S|(grt)(sz 20)(cl #f00)x",
            "S(wait 2)(bg photo.png)(font mono.ttf):" to "S|(wait 2)(bg photo.png)(font mono.ttf)",
            "S(cl #f00)(sz 10)(-cl)(-sz):" to "S|(cl #f00)(sz 10)(-cl)(-sz)",
            "S(cl #f00)(grt):Red greeting" to "S|(grt)(cl #f00)Red greeting",
            "S(ps)(cl #f00):root# " to "S|(ps)(cl #f00)root# ",
            "Y(grt):x" to "Y|(grt)x",
            "Y(ps):x" to "Y|(ps)x",
            "Y(wait 2):x" to "Y|(wait 2)x",
            "Y(back):x" to "Y|(back)x",
            "Y(clear):x" to "Y|(clear)x",
            "Y(bg a.png):x" to "Y|(bg a.png)x",
            "Y(cl bg #fff):x" to "Y|(cl bg #fff)x",
            "Y(font f.ttf):x" to "Y|(font f.ttf)x",
            "Y(-bg):x" to "Y|(-bg)x",
            "Y(run x):a" to "Y|(run x)a",
            "Y(set x):y" to "Y|(set x)y",
            "Y(rows 5):x" to "Y|(rows 5)x",
            "Y(wipe):x" to "Y|(wipe)x",
            "Y(cols 80):x" to "Y|(cols 80)x",
            "Y(lh 1):x" to "Y|(lh 1)x",
            "Y(pad 1):x" to "Y|(pad 1)x",
            "hello" to "None",
            "I:old" to "None",
            "T:text" to "None",
            "" to "None",
            " S(cl #f00):" to "S|(cl #f00)",
            "s(grt): lower" to "S|(grt)lower",
            "S (cl #f00):" to "None",
            "S(cl #f00)x:" to "None",
            "S(unknown):x" to "None",
            "S:plain" to "S|plain",
            "Y:plain" to "Y|plain",
            "Y: spaced" to "Y|spaced",
            "S(grt):text with (cl #f00)inline(-cl) tags" to "S|(grt)text with (cl #f00)inline(-cl) tags",
            "S(grt):  two spaces" to "S|(grt) two spaces",
            "S(ps):{user}@{host}:{cwd}\$" to "S|(ps){user}@{host}:{cwd}\$",
            "S(grt):[INFO] ok" to "S|(grt)[INFO] ok",
            "S(cl bg #112233)(cl #f00):" to "S|(cl bg #112233)(cl #f00)",
            "S(cl bgx):" to "None",
            "S(wait 0.5)(back 2)(clear)(wipe):" to "S|(wait 0.5)(back 2)(clear)(wipe)",
            "S(rows 10)(cols 60)(lh 1.2)(pad 3):" to "S|(rows 10)(cols 60)(lh 1.2)(pad 3)",
        )
        for ((input, expected) in cases) assertEquals(expected, fmtParsed(Syntax.parseLine(input)), "parseLine: " + input)
    }

    @Test
    fun lineError() {
        val cases = listOf(
            "S(grt):Welcome" to "None",
            "S(grt):Welcome to Termux!" to "None",
            "S(ps):(cl #3ddc84)user(-cl)@host" to "None",
            "S(ps2): > " to "None",
            "S(ps):" to "None",
            "S(PS):UP" to "None",
            "S(cur):(cl #0f0)█" to "None",
            "S(inp):(cl #ffd400)(sz 16)" to "None",
            "S(-ps):" to "None",
            "S(-ps2):" to "None",
            "S(-cur):" to "None",
            "S(-inp):" to "None",
            "S(-grt):" to "None",
            "Y(cl #ff0000):hi MMH!" to "None",
            "Y:touch {1}" to "None",
            "Y:ls -l" to "None",
            "Y(sz 20):big" to "None",
            "S(cl #0f0):" to "None",
            "S(CL #F00):" to "None",
            "S(cl ff0000):" to "None",
            "S(-cl):" to "None",
            "S(sz 20):" to "None",
            "S(-sz):" to "None",
            "S(cl #0f0)(sz 16):" to "None",
            "S(wait 1.5):" to "None",
            "S(wait 2)(cl #f00):" to "None",
            "S(wait 9999):" to "None",
            "S(wait 1)(wait 2):" to "None",
            "S(run My Look):" to "None",
            "S(run MyLook):b" to "None",
            "S(run look)(wait 1):" to "None",
            "S(RUN Look):" to "None",
            "S(set d):(cl #12488b)" to "None",
            "S(-set d):" to "None",
            "S(set cwd)(sz 20):{1}" to "None",
            "S(set x)(wait 1):v" to "None",
            "S(SET Name):Val" to "None",
            "S(rows 20):" to "None",
            "S(rows auto):" to "None",
            "S(rows 0):" to "None",
            "S(-rows):" to "None",
            "S(wipe):" to "None",
            "S(clear):" to "None",
            "S(back):" to "None",
            "S(back 3):" to "None",
            "S(cols 80):" to "None",
            "S(-cols):" to "None",
            "S(lh 0.9):" to "None",
            "S(lh 5):" to "None",
            "S(lh 0.1):" to "None",
            "S(-lh):" to "None",
            "S(pad 4):" to "None",
            "S(pad 99):" to "None",
            "S(-pad):" to "None",
            "S(bg photo.png):" to "None",
            "S(bg off):" to "None",
            "S(bg my photo.png):" to "None",
            "S(cl bg #112233):" to "None",
            "S(cl bg 123):" to "None",
            "S(-bg):" to "None",
            "S(font mono.ttf):" to "None",
            "S(-font):" to "None",
            "S(grt)(cl #00f):Blue" to "None",
            "S(grt)(sz 20)(cl #f00):x" to "None",
            "S(wait 2)(bg photo.png)(font mono.ttf):" to "None",
            "S(cl #f00)(sz 10)(-cl)(-sz):" to "None",
            "S(cl #f00)(grt):Red greeting" to "None",
            "S(ps)(cl #f00):root# " to "None",
            "Y(grt):x" to "Y: cannot have (grt)",
            "Y(ps):x" to "Y: cannot have (ps)",
            "Y(wait 2):x" to "wait: only in S:",
            "Y(back):x" to "back: only in S:",
            "Y(clear):x" to "clear: only in S:",
            "Y(bg a.png):x" to "bg: only in S:",
            "Y(cl bg #fff):x" to "cl bg: only in S:",
            "Y(font f.ttf):x" to "font: only in S:",
            "Y(-bg):x" to "-bg: only in S:",
            "Y(run x):a" to "run: only in S:",
            "Y(set x):y" to "set: only in S:",
            "Y(rows 5):x" to "rows: only in S:",
            "Y(wipe):x" to "wipe: only in S:",
            "Y(cols 80):x" to "cols: only in S:",
            "Y(lh 1):x" to "lh: only in S:",
            "Y(pad 1):x" to "pad: only in S:",
            "hello" to "NOPARSE",
            "I:old" to "NOPARSE",
            "T:text" to "NOPARSE",
            "" to "NOPARSE",
            " S(cl #f00):" to "None",
            "s(grt): lower" to "None",
            "S (cl #f00):" to "NOPARSE",
            "S(cl #f00)x:" to "NOPARSE",
            "S(unknown):x" to "NOPARSE",
            "S:plain" to "None",
            "Y:plain" to "None",
            "Y: spaced" to "None",
            "S(grt):text with (cl #f00)inline(-cl) tags" to "None",
            "S(grt):  two spaces" to "None",
            "S(ps):{user}@{host}:{cwd}\$" to "None",
            "S(grt):[INFO] ok" to "None",
            "S(cl bg #112233)(cl #f00):" to "None",
            "S(cl bgx):" to "NOPARSE",
            "S(wait 0.5)(back 2)(clear)(wipe):" to "None",
            "S(rows 10)(cols 60)(lh 1.2)(pad 3):" to "None",
        )
        for ((input, expected) in cases) {
            val p = Syntax.parseLine(input)
            val actual = if (p == null) "NOPARSE" else (Syntax.lineError(p) ?: "None")
            assertEquals(expected, actual, "lineError: " + input)
        }
    }

    @Test
    fun expandSingleLine() {
        val cases = listOf(
            "S(grt):Welcome" to "grt|Welcome",
            "S(grt):Welcome to Termux!" to "grt|Welcome to Termux!",
            "S(ps):(cl #3ddc84)user(-cl)@host" to "set|ps|(cl #3ddc84)user(-cl)@host",
            "S(ps2): > " to "set|ps2|> ",
            "S(ps):" to "set|ps|",
            "S(PS):UP" to "set|ps|UP",
            "S(cur):(cl #0f0)█" to "set|cur|(cl #0f0)█",
            "S(inp):(cl #ffd400)(sz 16)" to "set|inp|(cl #ffd400)(sz 16)",
            "S(-ps):" to "set|ps|None",
            "S(-ps2):" to "set|ps2|None",
            "S(-cur):" to "set|cur|None",
            "S(-inp):" to "set|inp|None",
            "S(-grt):" to "set|grt|None",
            "Y(cl #ff0000):hi MMH!" to "say|(cl #ff0000)hi MMH!",
            "Y:touch {1}" to "say|touch {1}",
            "Y:ls -l" to "say|ls -l",
            "Y(sz 20):big" to "say|(sz 20)big",
            "S(cl #0f0):" to "cl|00ff00",
            "S(CL #F00):" to "cl|ff0000",
            "S(cl ff0000):" to "cl|ff0000",
            "S(-cl):" to "cl|None",
            "S(sz 20):" to "sz|20",
            "S(-sz):" to "sz|None",
            "S(cl #0f0)(sz 16):" to "cl|00ff00 ; sz|16",
            "S(wait 1.5):" to "wait|1.5",
            "S(wait 2)(cl #f00):" to "wait|2.0 ; cl|ff0000",
            "S(wait 9999):" to "wait|600.0",
            "S(wait 1)(wait 2):" to "wait|1.0 ; wait|2.0",
            "S(run My Look):" to "run|My Look|None",
            "S(run MyLook):b" to "run|MyLook|b",
            "S(run look)(wait 1):" to "wait|1.0 ; run|look|None",
            "S(RUN Look):" to "run|Look|None",
            "S(set d):(cl #12488b)" to "setvar|d|(cl #12488b)",
            "S(-set d):" to "setvar|d|None",
            "S(set cwd)(sz 20):{1}" to "setvar|cwd|(sz 20){1}",
            "S(set x)(wait 1):v" to "wait|1.0 ; setvar|x|v",
            "S(SET Name):Val" to "setvar|Name|Val",
            "S(rows 20):" to "rows|20",
            "S(rows auto):" to "rows|0",
            "S(rows 0):" to "rows|1",
            "S(-rows):" to "rows|0",
            "S(wipe):" to "wipe|",
            "S(clear):" to "clear|",
            "S(back):" to "back|1",
            "S(back 3):" to "back|3",
            "S(cols 80):" to "cols|80",
            "S(-cols):" to "sz|None",
            "S(lh 0.9):" to "lh|0.9",
            "S(lh 5):" to "lh|2.0",
            "S(lh 0.1):" to "lh|0.5",
            "S(-lh):" to "lh|1.0",
            "S(pad 4):" to "pad|4",
            "S(pad 99):" to "pad|60",
            "S(-pad):" to "pad|8",
            "S(bg photo.png):" to "bgimg|photo.png",
            "S(bg off):" to "bgimg|off",
            "S(bg my photo.png):" to "bgimg|my photo.png",
            "S(cl bg #112233):" to "bgcolor|112233",
            "S(cl bg 123):" to "bgcolor|112233",
            "S(-bg):" to "bgreset|",
            "S(font mono.ttf):" to "font|mono.ttf",
            "S(-font):" to "font|None",
            "S(grt)(cl #00f):Blue" to "grt|(cl #00f)Blue",
            "S(grt)(sz 20)(cl #f00):x" to "grt|(sz 20)(cl #f00)x",
            "S(wait 2)(bg photo.png)(font mono.ttf):" to "wait|2.0 ; bgimg|photo.png ; font|mono.ttf",
            "S(cl #f00)(sz 10)(-cl)(-sz):" to "cl|ff0000 ; sz|10 ; cl|None ; sz|None",
            "S(cl #f00)(grt):Red greeting" to "grt|(cl #f00)Red greeting",
            "S(ps)(cl #f00):root# " to "set|ps|(cl #f00)root# ",
            "Y(grt):x" to "say|(grt)x",
            "Y(ps):x" to "say|(ps)x",
            "Y(wait 2):x" to "say|(wait 2)x",
            "Y(back):x" to "say|(back)x",
            "Y(clear):x" to "say|(clear)x",
            "Y(bg a.png):x" to "say|(bg a.png)x",
            "Y(cl bg #fff):x" to "say|(cl bg #fff)x",
            "Y(font f.ttf):x" to "say|(font f.ttf)x",
            "Y(-bg):x" to "say|(-bg)x",
            "Y(run x):a" to "say|(run x)a",
            "Y(set x):y" to "say|(set x)y",
            "Y(rows 5):x" to "say|(rows 5)x",
            "Y(wipe):x" to "say|(wipe)x",
            "Y(cols 80):x" to "say|(cols 80)x",
            "Y(lh 1):x" to "say|(lh 1)x",
            "Y(pad 1):x" to "say|(pad 1)x",
            "hello" to "say|hello",
            "I:old" to "say|I:old",
            "T:text" to "say|T:text",
            "" to "say|",
            " S(cl #f00):" to "cl|ff0000",
            "s(grt): lower" to "grt|lower",
            "S (cl #f00):" to "say|S (cl #f00):",
            "S(cl #f00)x:" to "say|S(cl #f00)x:",
            "S(unknown):x" to "say|S(unknown):x",
            "S:plain" to "",
            "Y:plain" to "say|plain",
            "Y: spaced" to "say|spaced",
            "S(grt):text with (cl #f00)inline(-cl) tags" to "grt|text with (cl #f00)inline(-cl) tags",
            "S(grt):  two spaces" to "grt| two spaces",
            "S(ps):{user}@{host}:{cwd}\$" to "set|ps|{user}@{host}:{cwd}\$",
            "S(grt):[INFO] ok" to "grt|[INFO] ok",
            "S(cl bg #112233)(cl #f00):" to "bgcolor|112233 ; cl|ff0000",
            "S(cl bgx):" to "say|S(cl bgx):",
            "S(wait 0.5)(back 2)(clear)(wipe):" to "wait|0.5 ; back|2 ; clear| ; wipe|",
            "S(rows 10)(cols 60)(lh 1.2)(pad 3):" to "rows|10 ; cols|60 ; lh|1.2 ; pad|3",
        )
        for ((input, expected) in cases) {
            val p = Syntax.parseLine(input)
            val items = listOf((p?.prefix ?: "T") to (p?.text ?: input))
            assertEquals(expected, fmtActs(Syntax.expand(items)), "expand: " + input)
        }
    }

    @Test
    fun expandFunctions() {
        val cases = listOf(
            listOf("T" to "Installing...", "S" to "(wait 2)", "T" to "Done {1}!") to "say|Installing... ; wait|2.0 ; say|Done {1}!",
            listOf("S" to "(cl #f00)(sz 16)", "T" to "red small", "S" to "(-cl)", "S" to "(-sz)") to "cl|ff0000 ; sz|16 ; say|red small ; cl|None ; sz|None",
            listOf("S" to "(grt)(cl #e5b800)art", "S" to "(grt)", "S" to "(grt)tag line") to "grt|(cl #e5b800)art ; grt| ; grt|tag line",
            listOf("S" to "(ps)(cl #3ddc84){user}@{host}(-cl):{cwd}\$", "S" to "(cur)(cl #0f0)█", "S" to "(set d)(cl #12488b)", "T" to "{d}Desktop") to "set|ps|(cl #3ddc84){user}@{host}(-cl):{cwd}\$ ; set|cur|(cl #0f0)█ ; setvar|d|(cl #12488b) ; say|{d}Desktop",
            listOf("S" to "(wipe)", "S" to "(back 2)", "S" to "(wait 0.3)(back)", "T" to "x") to "wipe| ; back|2 ; wait|0.3 ; back|1 ; say|x",
        )
        for ((items, expected) in cases) assertEquals(expected, fmtActs(Syntax.expand(items)), "expand: " + items)
    }

    @Test
    fun subst() {
        val cases = listOf(
            Triple("Hello {user}", false, "Hello ubuntu"),
            Triple("{user}@{host}:{cwd}\$", false, "ubuntu@h:/tmp\$"),
            Triple("{1} -> {2}", false, "a.txt -> b"),
            Triple("run {*}", false, "run rest of line"),
            Triple("{0}", false, "cmd a.txt"),
            Triple("{{x}} {{{user}}}", false, "{x} {{user}}"),
            Triple("{zzz} {a}", false, "{zzz} A"),
            Triple("{d}Desktop", false, "(cl #12488b)Desktop"),
            Triple("(cl {c})text", false, "(cl #0f0)text"),
            Triple("{user}@{host}:{cwd}\$", true, "{user}@{host}:{cwd}\$"),
            Triple("{1} {user}", true, "a.txt {user}"),
            Triple("{{x}} {1}", true, "{{x}} a.txt"),
            Triple("", false, ""),
            Triple("no vars", false, "no vars"),
            Triple("{ }", false, "{ }"),
            Triple("{*}{*}", false, "rest of linerest of line"),
        )
        for ((text, only, expected) in cases) assertEquals(expected, Syntax.subst(text, values, only), "subst: " + text)
    }

    @Test
    fun splitArgs() {
        val cases = listOf(
            "fc test" to "2:fc¦test",
            "fc \"my test\"" to "2:fc¦my test",
            "fc 'my test'" to "2:fc¦my test",
            "cl bg #fff" to "3:cl¦bg¦#fff",
            "bg my photo.png" to "3:bg¦my¦photo.png",
            "touch \"a b\" c" to "3:touch¦a b¦c",
            "echo 'single quoted' x" to "3:echo¦single quoted¦x",
            "a\\ b c" to "2:a b¦c",
            "\"unclosed" to "1:unclosed",
            "fc 'unclosed" to "2:fc¦unclosed",
            "say \"he said \\\"hi\\\"\"" to "2:say¦he said \"hi\"",
            "x \"\"" to "2:x¦",
            "back\\\\slash" to "1:back\\slash",
            "a  b   c" to "3:a¦b¦c",
            "   lead" to "1:lead",
            "trail   " to "1:trail",
            "" to "0:",
            "it's" to "1:it's",
            "a\"b c\"d" to "1:ab cd",
            "a'b c'd" to "1:ab cd",
            "x\\" to "1:x\\",
            "пример \"много слов\"" to "2:пример¦много слов",
            "say \"a\\b\"" to "2:say¦a\\b",
            "q \"\"x\"\"" to "2:q¦x",
            "S(cl #f00):hi there" to "3:S(cl¦#f00):hi¦there",
        )
        for ((input, expected) in cases) {
            val t = Syntax.splitArgs(input)
            assertEquals(expected, t.size.toString() + ":" + t.joinToString("¦"), "splitArgs: " + input)
        }
    }

    @Test
    fun triggerMatch() {
        val cases = listOf(
            Triple("touch {1}", "touch a.txt", "1=a.txt"),
            Triple("touch {1}", "touch \"my file.txt\"", "1=my file.txt"),
            Triple("touch {1}", "touch", "nomatch"),
            Triple("touch {1}", "touch a b", "nomatch"),
            Triple("say {*}", "say hello big world", "*=hello big world"),
            Triple("say {*}", "say", "nomatch"),
            Triple("mv {1} {2}", "mv a b", "1=a;2=b"),
            Triple("mv {1} {2}", "mv a", "nomatch"),
            Triple("git commit {*}", "git commit -m x", "*=-m x"),
            Triple("git {*}", "git status", "*=status"),
            Triple("cd {1}", "cd /tmp", "1=/tmp"),
            Triple("cd {1}", "cd 'a b'", "1=a b"),
            Triple("a.b {1}", "a.b x", "1=x"),
            Triple("a.b {1}", "aXb x", "nomatch"),
            Triple("(x) {1}", "(x) y", "1=y"),
            Triple("{1}", "word", "1=word"),
            Triple("{*}", "", "*="),
            Triple("{*}", "anything here", "*=anything here"),
            Triple("pre {1} mid {2} post", "pre A mid B post", "1=A;2=B"),
            Triple("ls -l", "ls -l", ""),
        )
        for ((key, cmd, expected) in cases) {
            val t = Syntax.triggerRegex(key)
            val mm = t.regex.find(cmd)
            val actual = if (mm == null) "nomatch" else t.nums.indices.joinToString(";") { i ->
                val g = mm.groupValues[i + 1]
                t.nums[i] + "=" + (if (t.nums[i] == "*") g else Syntax.unquote(g))
            }
            assertEquals(expected, actual, "trigger: " + key + " <- " + cmd)
        }
    }

    @Test
    fun cellsOf() {
        val cases = listOf(
            listOf<Any?>("hello", null, null, false) to "hello|None|None",
            listOf<Any?>("(cl #f00)red(-cl) plain", null, null, true) to "red|ff0000|None¦ plain|None|None",
            listOf<Any?>("(cl #f00)red(-cl) plain", "00ff00", 20, true) to "red|ff0000|20¦ plain|00ff00|20",
            listOf<Any?>("a(sz 20)BIG(-sz)b", null, null, true) to "a|None|None¦BIG|None|20¦b|None|None",
            listOf<Any?>("(cl #abc)x", null, null, true) to "x|aabbcc|None",
            listOf<Any?>("(sz 99)x(sz 1)y", null, null, true) to "x|None|48¦y|None|6",
            listOf<Any?>("(cl #f00)", null, null, true) to "",
            listOf<Any?>("", null, null, true) to "",
            listOf<Any?>("(cl #f00)(cl #0f0)z", null, null, true) to "z|00ff00|None",
            listOf<Any?>("typed (cl #f00) literal", "ffd400", 16, false) to "typed (cl #f00) literal|ffd400|16",
            listOf<Any?>("Привет (cl #0f0)мир(-cl)!", null, null, true) to "Привет |None|None¦мир|00ff00|None¦!|None|None",
            listOf<Any?>("a😀b", "00ff00", null, false) to "a😀b|00ff00|None",
            listOf<Any?>("(cl #f00)😀(-cl)x", null, null, true) to "😀|ff0000|None¦x|None|None",
            listOf<Any?>("(cl bg #f00)x", null, null, true) to "(cl bg #f00)x|None|None",
            listOf<Any?>("(cl red)x", null, null, true) to "(cl red)x|None|None",
        )
        for ((args, expected) in cases) {
            val cells = Syntax.cellsOf(args[0] as String, args[1] as String?, args[2] as Int?, args[3] as Boolean)
            assertEquals(expected, runs(cells), "cellsOf: " + args[0])
        }
    }

    @Test
    fun blankCursor() {
        val cases = listOf(
            "_" to " ",
            "(cl #0f0)█" to "(cl #0f0) ",
            "(cl #0f0)(sz 20)ab(-cl)" to "(cl #0f0)(sz 20)  (-cl)",
            "" to "",
            "x(cl #f00)yz" to " (cl #f00)  ",
        )
        for ((input, expected) in cases) assertEquals(expected, Syntax.blankCursor(input), "blankCursor: " + input)
    }

    @Test
    fun wrapCells() {
        val cases = listOf(
            listOf<Any?>("abcdefghij", null, null, false, 40.0, 10.0) to "abcd@1.0/efgh@1.0/ij@1.0",
            listOf<Any?>("(cl #f00)aaaa(-cl)bbbb(sz 26)cccc", null, null, true, 60.0, 10.0) to "aaaabb@1.0/bbcc@2.0/cc@2.0",
            listOf<Any?>("(sz 26)abcdef", null, null, true, 100.0, 10.0) to "abcde@2.0/f@2.0",
            listOf<Any?>("", null, null, false, 50.0, 10.0) to "@1.0",
            listOf<Any?>("exactly ten", null, null, false, 100.0, 10.0) to "exactly te@1.0/n@1.0",
            listOf<Any?>("a😀b😀c", null, null, false, 20.0, 10.0) to "a😀@1.0/b😀@1.0/c@1.0",
        )
        for ((args, expected) in cases) {
            val cells = Syntax.cellsOf(args[0] as String, args[1] as String?, args[2] as Int?, args[3] as Boolean)
            val rows = Syntax.wrapCells(cells, args[4] as Double, args[5] as Double)
            val actual = rows.joinToString("/") { r -> r.cells.joinToString("") { it.ch } + "@" + r.ratio }
            assertEquals(expected, actual, "wrapCells: " + args[0])
        }
    }

    @Test
    fun small() {
        val cases = listOf(
            "  a   b  " to "a b",
            "x" to "x",
            "" to "",
            "a\tb\nc" to "a b c",
            "  " to "",
        )
        for ((input, expected) in cases) assertEquals(expected, Syntax.norm(input), "norm: " + input)
    }

    @Test
    fun normColor() {
        val cases = listOf(
            "F00" to "ff0000",
            "FFcc00" to "ffcc00",
            "abc" to "aabbcc",
            "ABCDEF" to "abcdef",
        )
        for ((input, expected) in cases) assertEquals(expected, Syntax.normColor(input), "normColor: " + input)
    }

    @Test
    fun stripTags() {
        val cases = listOf(
            "(cl #f00)a(-cl)b(sz 20)c" to "abc",
            "no tags" to "no tags",
            "(cl bg #fff)x" to "(cl bg #fff)x",
            "(wait 1)y" to "(wait 1)y",
        )
        for ((input, expected) in cases) assertEquals(expected, Syntax.stripTags(input), "stripTags: " + input)
    }

}
