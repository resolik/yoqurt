package yoqurt.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.system.exitProcess

object CrashReport {
    fun install(dir: File) {
        val f = File(dir, "crash.txt")
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            try {
                var root: Throwable = e
                while (root.cause != null) root = root.cause!!
                val head = root.toString() + "\n" +
                    root.stackTrace.take(12).joinToString("\n") { "  at $it" }
                f.writeText(head + "\n\n=== full ===\n" + e.stackTraceToString())
            } catch (ex: Throwable) {
            }
            exitProcess(1)
        }
    }

    fun take(dir: File): String? {
        val f = File(dir, "crash.txt")
        if (!f.isFile) return null
        val t = try { f.readText() } catch (ex: Throwable) { null }
        f.delete()
        return t
    }
}

@Composable
fun CrashScreen(text: String) {
    Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(12.dp)) {
        BasicText(
            text = "Yoqurt crashed:\n\n" + text,
            modifier = Modifier.verticalScroll(rememberScrollState()),
            style = TextStyle(color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 11.sp),
        )
    }
}
