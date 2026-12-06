package co.edu.uniminuto.reporte

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/** Reduce a máx. 2048 px y re-guarda como JPEG (la API solo acepta JPEG/PNG, máx. 10 MB). */
fun reducirAJpeg(f: File): Boolean = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, o)
    var s = 1
    while (o.outWidth / s > 2048 || o.outHeight / s > 2048) s *= 2
    val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })!!
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    true
}.getOrDefault(false)

/** Crea un archivo vacío en la caché de la app para que la cámara guarde la foto. */
fun archivoFoto(ctx: Context, indice: Int): File {
    val dir = File(ctx.cacheDir, "fotos").apply { mkdirs() }
    return File(dir, "foto${indice + 1}_${System.currentTimeMillis()}.jpg")
}

/** Copia la imagen elegida en la galería a la caché de la app y la convierte a JPEG. */
fun copiarDesdeUri(ctx: Context, uri: Uri, indice: Int): File? = runCatching {
    val f = archivoFoto(ctx, indice)
    ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
    if (reducirAJpeg(f)) f else null
}.getOrNull()
