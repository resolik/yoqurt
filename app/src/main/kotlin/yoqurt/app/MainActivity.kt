package yoqurt.app

import android.app.Application
import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.delay
import yoqurt.core.Engine
import yoqurt.core.Syntax

/** Держит движок, чтобы он переживал поворот экрана. tick растёт при каждом onChange: так экран перерисовывается. */
class TerminalViewModel(app: Application) : AndroidViewModel(app) {
    val assets = FileAssets(app.filesDir)
    var tick by mutableIntStateOf(0)
    val engine = Engine(FileStore(app.filesDir), assets, HandlerScheduler())

    init {
        engine.onChange = { tick++ }
        engine.load()
    }
}

class MainActivity : ComponentActivity() {
    private val vm: TerminalViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReport.install(filesDir)
        val report = CrashReport.take(filesDir)
        if (report != null) {
            setContent { CrashScreen(report) }
            return
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
        )
        setContent { TerminalScreen(vm) }
    }
}

private val DEFAULT_TEXT = Color(0xFFE0E0E0)

private fun hexColor(hex: String): Color =
    try {
        Color(("FF" + hex).toLong(16))
    } catch (e: Exception) {
        DEFAULT_TEXT
    }

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TerminalScreen(vm: TerminalViewModel) {
    val engine = vm.engine
    val tick = vm.tick                       // чтение состояния подписывает экран на изменения
    val density = LocalDensity.current
    val context = LocalContext.current
    // Команды import и export: выбор файла functions.json (их перехватывает приложение, а не движок).
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) engine.say(importFunctions(context, engine, uri))
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) engine.say(exportFunctions(context, uri))
    }
    // import bg и import font: файл копируется в папку приложения и сразу применяется.
    val bgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val r = copyAsset(context, uri, "backgrounds")
            if (r.name == null) {
                engine.say(r.error ?: "import: error")
            } else {
                engine.setInput("bg " + r.name)
                engine.submit()
            }
        }
    }
    val fontLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val r = copyAsset(context, uri, "fonts")
            if (r.name == null) {
                engine.say(r.error ?: "import: error")
            } else {
                engine.setInput("S(font " + r.name + "):")
                engine.submit()
            }
        }
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    var blink by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            blink = !blink
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val lines = ArrayList<List<Syntax.Cell>>()
    lines.addAll(engine.greetingCells())
    for (e in engine.entries) lines.add(engine.segCells(e))
    if (!engine.playing) lines.add(engine.liveCells(blink))

    LaunchedEffect(lines.size, tick) {
        if (lines.isNotEmpty()) listState.scrollToItem(lines.size - 1)
    }

    val family = vm.assets.fontFamily ?: FontFamily.Monospace
    val bg = hexColor(engine.bgColor)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (!engine.tap()) {
                    focus.requestFocus()
                    keyboard?.show()
                }
            },
    ) {
        val wp = vm.assets.wallpaper
        if (wp != null) {
            Image(
                bitmap = wp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(engine.pad.dp)
                .onSizeChanged { s ->
                    engine.limit = s.width.toDouble()
                    engine.cw = with(density) { 13.sp.toPx() }.toDouble() * 0.6
                },
        ) {
            items(lines) { cells -> TerminalLine(cells, engine.lineMul, family) }
        }
        // Невидимое поле: принимает ввод с клавиатуры, а рисует строку сам движок.
        BasicTextField(
            value = engine.input,
            onValueChange = { engine.setInput(it) },
            modifier = Modifier
                .size(1.dp)
                .alpha(0f)
                .focusRequester(focus),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = {
                val typed = engine.input.trim()
                val cmd = typed.lowercase().split(Regex("\\s+")).joinToString(" ")
                val special = cmd == "import" || cmd == "export" || cmd == "import bg" || cmd == "import font"
                if (special && engine.recording == null && !engine.playing) {
                    engine.say(engine.psText() + typed, true)
                    engine.setInput("")
                    when (cmd) {
                        "import" -> importLauncher.launch(arrayOf("*/*"))
                        "import bg" -> bgLauncher.launch(arrayOf("image/*"))
                        "import font" -> fontLauncher.launch(arrayOf("*/*"))
                        else -> exportLauncher.launch("functions.json")
                    }
                } else {
                    engine.submit()
                }
            }),
        )
    }
}

@Composable
fun TerminalLine(cells: List<Syntax.Cell>, lineMul: Double, family: FontFamily) {
    var maxRatio = 1.0
    val text = buildAnnotatedString {
        if (cells.isEmpty()) append(" ")
        for (c in cells) {
            val r = Syntax.ratio(c.size)
            if (r > maxRatio) maxRatio = r
            val col = c.color?.let { hexColor(it) } ?: DEFAULT_TEXT
            withStyle(SpanStyle(color = col, fontSize = (13 * r).sp)) { append(c.ch) }
        }
    }
    BasicText(
        text = text,
        style = TextStyle(
            color = DEFAULT_TEXT,
            fontFamily = family,
            fontSize = 13.sp,
            lineHeight = (13 * maxRatio * 1.25 * lineMul).sp,
        ),
    )
}
