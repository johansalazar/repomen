package co.edu.uniminuto.reporte

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Duration
import java.time.Instant

/** Datos editables del formulario (los mismos campos que valida la API). */
data class Formulario(
    val reportante: String, val documento: String, val telefono: String,
    val tipo: String, val lugar: String, val descripcion: String,
    val heridos: Boolean, val fechaAccidente: String
)

/** Reporte tal como lo devuelve la API. `fotos[i]` indica si la foto i+1 existe. */
data class Reporte(
    val id: String, val reportante: String, val documento: String, val telefono: String,
    val tipo: String, val lugar: String, val descripcion: String, val heridos: Boolean,
    val fechaAccidente: String, val fotos: List<Boolean>, val creadoUtc: String
) {
    /** Días completos transcurridos desde que se creó el reporte. */
    fun diasDesdeCreacion(): Long =
        runCatching { Duration.between(Instant.parse(creadoUtc), Instant.now()).toDays() }.getOrDefault(0)

    /** Regla de negocio: solo se puede eliminar después de 30 días. */
    fun eliminable(): Boolean = diasDesdeCreacion() >= DIAS_PARA_ELIMINAR

    companion object { const val DIAS_PARA_ELIMINAR = 30L }
}

/** Cliente del CRUD en Cloud Run (OkHttp, llamadas bloqueantes: usar fuera del hilo principal). */
object ApiReportes {
    private val http = OkHttpClient()
    private val base = BuildConfig.API_URL.trimEnd('/') + "/api/reportes"

    private fun req(url: String) = Request.Builder().url(url).header("X-Api-Key", BuildConfig.API_KEY)

    private fun cuerpo(f: Formulario, fotos: List<File?>): MultipartBody {
        val b = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("reportante", f.reportante).addFormDataPart("documento", f.documento)
            .addFormDataPart("telefono", f.telefono).addFormDataPart("tipo", f.tipo)
            .addFormDataPart("lugar", f.lugar).addFormDataPart("descripcion", f.descripcion)
            .addFormDataPart("heridos", f.heridos.toString()).addFormDataPart("fechaAccidente", f.fechaAccidente)
        fotos.forEachIndexed { i, file ->
            if (file != null)
                b.addFormDataPart("foto${i + 1}", file.name, file.asRequestBody("image/jpeg".toMediaType()))
        }
        return b.build()
    }

    private fun ejecutar(r: Request): String = http.newCall(r).execute().use {
        val t = it.body?.string().orEmpty()
        if (!it.isSuccessful) error(runCatching { JSONObject(t).optString("error") }.getOrNull()
            ?.takeIf { m -> m.isNotBlank() } ?: "Error del servidor (HTTP ${it.code})")
        t
    }

    // CREATE
    fun crear(f: Formulario, fotos: List<File?>): String =
        JSONObject(ejecutar(req(base).post(cuerpo(f, fotos)).build())).getString("id")

    // READ (lista completa)
    fun listar(): List<Reporte> {
        val a = JSONArray(ejecutar(req(base).build()))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            val fs = o.getJSONArray("fotos")
            Reporte(
                o.getString("id"), o.getString("reportante"), o.getString("documento"), o.getString("telefono"),
                o.getString("tipo"), o.getString("lugar"), o.getString("descripcion"), o.getBoolean("heridos"),
                o.getString("fechaAccidente"), (0 until fs.length()).map { i -> !fs.isNull(i) }, o.getString("creadoUtc")
            )
        }
    }

    // UPDATE (las fotos que no se envían se conservan)
    fun actualizar(id: String, f: Formulario, fotos: List<File?>) {
        ejecutar(req("$base/$id").put(cuerpo(f, fotos)).build())
    }

    // DELETE
    fun eliminar(id: String) {
        ejecutar(req("$base/$id").delete().build())
    }
}
