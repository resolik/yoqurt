package yoqurt.app

import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import yoqurt.core.Assets
import yoqurt.core.Cancelable
import yoqurt.core.Scheduler
import yoqurt.core.Store

/** functions.json и settings.json лежат во внутренней папке приложения. */
class FileStore(private val dir: File) : Store {
    override fun read(name: String): String? =
        try {
            val f = File(dir, name)
            if (f.isFile) f.readText() else null
        } catch (e: Exception) {
            null
        }

    override fun write(name: String, text: String): Boolean =
        try {
            File(dir, name).writeText(text)
            true
        } catch (e: Exception) {
            false
        }
}

/** Таймер для S(wait N) на главном потоке. */
class HandlerScheduler : Scheduler {
    private val handler = Handler(Looper.getMainLooper())

    override fun schedule(seconds: Double, action: () -> Unit): Cancelable {
        val r = Runnable { action() }
        handler.postDelayed(r, (seconds * 1000).toLong())
        return object : Cancelable {
            override fun cancel() {
                handler.removeCallbacks(r)
            }
        }
    }
}

/** Обои из <files>/backgrounds, шрифты из <files>/fonts. Экран читает wallpaper и fontFamily. */
class FileAssets(private val dir: File) : Assets {
    var wallpaper by mutableStateOf<ImageBitmap?>(null)
    var fontFamily by mutableStateOf<FontFamily?>(null)

    private fun bgFile(name: String) = File(File(dir, "backgrounds"), name)
    private fun fontFile(name: String) = File(File(dir, "fonts"), name)

    override fun backgroundExists(name: String): Boolean = bgFile(name).isFile
    override fun fontExists(name: String): Boolean = fontFile(name).isFile

    override fun applyBackground(color: String, image: String): Boolean {
        if (image.isEmpty()) {
            wallpaper = null
            return true
        }
        return try {
            val path = bgFile(image).absolutePath
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 2400 || bounds.outHeight / sample > 2400) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(path, opts)
            if (bmp == null) {
                false
            } else {
                wallpaper = bmp.asImageBitmap()
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    override fun loadFont(name: String?): Boolean {
        if (name == null) {
            fontFamily = null
            return true
        }
        return try {
            fontFamily = FontFamily(Typeface.createFromFile(fontFile(name)))
            true
        } catch (e: Exception) {
            false
        }
    }
}
