package yoqurt.core

/** Значения по умолчанию и тексты. Сгенерировано из Python-прототипа (yoqurt.py), руками не править. */
object Constants {
    const val PROMPT = "~ \$ "
    const val PROMPT_FC = "> "
    const val CURSOR = "_"
    const val DEFAULT_BG = "000000"
    const val MAX_ENTRIES = 1000
    const val MAX_RUNS = 50

    val DEFAULT_VARS: Map<String, String> = linkedMapOf("user" to "user", "host" to "localhost", "cwd" to "~")

    val WELCOME: List<String> = listOf(
        "(cl #ffb6c1)__   __                   _",
        "(cl #ffb6c1)\\ \\ / /___  __ _ _  _ _ _| |_",
        "(cl #ffb6c1) \\ V // _ \\/ _` | || | '_|  _|",
        "(cl #ffb6c1)  |_| \\___/\\__, |\\_,_|_|  \\__|",
        "(cl #ffb6c1)              |_|",
        "",
        "[INFO] Yoqurt ready.",
        "[INFO] Type help for the list of commands.",
        "[INFO] Problem or idea? (cl #2aabee)Telegram @ResolixVozmozen(-cl) | (cl #5865f2)Discord resolikforever(-cl)"
    )

    val HELP_MAIN: List<String> = listOf(
        "Yoqurt commands:",
        "  fc name         record a function",
        "  end name        finish recording",
        "  fc list         list functions",
        "  fc show name    show a function",
        "  fc del name     delete a function",
        "  bg file | off   wallpaper (backgrounds/)",
        "  cl bg #rrggbb   wallpaper colour",
        "  clear           clear the screen",
        "  wipe            clear screen + greeting",
        "  help s          list of S(...) options"
    )

    val HELP_S: List<String> = listOf(
        "S(...) remembers, prints nothing:",
        "  cl #rgb  sz N   text colour / size",
        "  cols N          font size for N columns",
        "  lh N  pad N     line spacing / margin",
        "  rows N          rows visible at once",
        "  ps ps2 cur inp  prompt, cursor, typing",
        "  bg file         wallpaper (backgrounds/)",
        "  cl bg #rgb      wallpaper colour",
        "  font file       font (fonts/)",
        "  wait N          pause, a tap skips it",
        "  back N          redraw the last lines",
        "  clear  wipe     clear the screen",
        "  run name        play another function",
        "  set name        variable {name}",
        "  grt             greeting text",
        "  -x              reset x, e.g. S(-ps):"
    )

    /** Прежние приветствия по умолчанию: если они сохранены в settings.json, заменяются нынешним. */
    val LEGACY_GREETINGS: List<List<Pair<String, String>>> = listOf(
        listOf(
            Pair("T", "Welcome to Make Me Hacker!"),
            Pair("T", ""),
            Pair("T", "Fake a command:  fc name"),
            Pair("T", "Not a real terminal. Nothing here runs."),
            Pair("T", "")
        ),
        listOf(
            Pair("T", "Welcome to Behi!"),
            Pair("T", ""),
            Pair("T", "Fake a command:  fc name"),
            Pair("T", "Not a real terminal. Nothing here runs."),
            Pair("T", "")
        ),
        listOf(
            Pair("T", "(cl #c3c391) ___      _    _ "),
            Pair("T", "(cl #c3c391)| _ ) ___| |_ (_)"),
            Pair("T", "(cl #c3c391)| _ \\/ -_) ' \\| |"),
            Pair("T", "(cl #c3c391)|___/\\___|_||_|_|"),
            Pair("T", ""),
            Pair("T", "[INFO] Behi ready."),
            Pair("T", "[INFO] Type help for the list of commands."),
            Pair("T", "[INFO] Problem or idea? (cl #2aabee)Telegram @ResolixVozmozen(-cl) | (cl #5865f2)Discord resolikforever(-cl)")
        )
    )

    fun defaultGreeting(): List<Pair<String, String>> = WELCOME.map { Pair("T", it) }
}
