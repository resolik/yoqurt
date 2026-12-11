package yoqurt.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import yoqurt.core.Engine
import yoqurt.core.Json

/** Команда import: добавляет функции из выбранного functions.json к имеющимся (одноимённые заменяются). */
fun importFunctions(context: Context, engine: Engine, uri: Uri): String {
    try {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: return "import: cannot open file"
        val incoming = Json.parse(text.removePrefix("\uFEFF"))
        if (incoming !is Map<*, *>) return "import: not a functions file"
        val store = FileStore(context.filesDir)
        val merged = LinkedHashMap<String, Any?>()
        val oldText = store.read(Engine.FUNC_FILE)
        if (oldText != null) {
            val old = try { Json.parse(oldText) } catch (e: Exception) { null }
            if (old is Map<*, *>) for ((k, v) in old) merged[k.toString()] = v
        }
        var n = 0
        for ((k, v) in incoming) {
            if (v is List<*>) {
                merged[k.toString()] = v
                n++
            }
        }
        if (n == 0) return "import: no functions found"
        if (!store.write(Engine.FUNC_FILE, Json.stringify(merged))) return "import: cannot save"
        engine.load()
        return "imported $n functions (fc list)"
    } catch (e: Exception) {
        return "import: " + (e.message ?: "error")
    }
}

/** Команда export: сохраняет все функции в выбранный файл. */
fun exportFunctions(context: Context, uri: Uri): String {
    try {
        val text = FileStore(context.filesDir).read(Engine.FUNC_FILE) ?: "{}"
        val out = context.contentResolver.openOutputStream(uri) ?: return "export: cannot write"
        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return "exported functions.json"
    } catch (e: Exception) {
        return "export: " + (e.message ?: "error")
    }
}

class CopyResult(val name: String?, val error: String?)

/** Копирует выбранный файл в <files>/folder (backgrounds или fonts) и возвращает безопасное имя файла. */
fun copyAsset(context: Context, uri: Uri, folder: String): CopyResult {
    try {
        var shown: String? = null
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) shown = c.getString(0)
        }
        val raw: String = shown ?: uri.lastPathSegment ?: "file"
        val clean = raw.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trim()
        if (clean.isEmpty()) return CopyResult(null, "import: bad file name")
        val dir = File(context.filesDir, folder)
        dir.mkdirs()
        val target = File(dir, clean)
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { out -> input.copyTo(out) }
        } ?: return CopyResult(null, "import: cannot open file")
        return CopyResult(clean, null)
    } catch (e: Exception) {
        return CopyResult(null, "import: " + (e.message ?: "error"))
    }
}
