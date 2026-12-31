package com.ael.rafiqi

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File

/** Shares a picture that says a surah was recited by heart. It carries no name and no score. */
fun Context.shareCard(title: Title) {
    val name = getString(R.string.surah_name, title.name, title.arabic)
    val picture = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(picture)
    val green = 0xFF1B6E3C.toInt()
    canvas.drawColor(green)
    canvas.drawRoundRect(60f, 60f, 1020f, 1290f, 60f, 60f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFAF6EC.toInt() })
    canvas.drawCircle(540f, 300f, 130f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = green })
    getDrawable(R.drawable.ic_mark)!!.apply { setBounds(340, 100, 740, 500) }.draw(canvas)
    fun write(text: String, size: Float, middle: Float, ink: Int, font: Typeface) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = ink; typeface = font }
        val lines = StaticLayout.Builder.obtain(text, 0, text.length, paint, 860).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        canvas.save()
        canvas.translate(110f, middle - lines.height / 2f)
        lines.draw(canvas)
        canvas.restore()
    }
    write(title.arabic, 150f, 640f, green, resources.getFont(R.font.amiri_quran))
    write(getString(R.string.card_text, name), 58f, 900f, 0xFF2B2A27.toInt(), Typeface.DEFAULT_BOLD)
    write("الحمد لله", 64f, 1060f, green, resources.getFont(R.font.amiri_quran))
    write(getString(R.string.app_name), 42f, 1200f, 0xFF6B665A.toInt(), Typeface.DEFAULT)
    val file = File(cacheDir, "shared/Rafiqi ${title.number}.png")
    file.parentFile!!.mkdirs()
    file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("image/png").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(this, "$packageName.shared", file)),
            null,
        ),
    )
}
