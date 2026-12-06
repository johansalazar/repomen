package co.edu.uniminuto.reporte

import android.content.Context
import java.security.MessageDigest
import java.util.UUID

/**
 * Enrolamiento del dispositivo: los datos de la persona y el hash del PIN se guardan
 * solo en este teléfono (SharedPreferences privadas). No se envían a la nube.
 */
class Sesion(ctx: Context) {
    private val p = ctx.getSharedPreferences("repomen", Context.MODE_PRIVATE)

    val enrolado: Boolean get() = p.contains("pinHash")
    val nombre: String get() = p.getString("nombre", "") ?: ""
    val documento: String get() = p.getString("documento", "") ?: ""
    val telefono: String get() = p.getString("telefono", "") ?: ""
    val dispositivoId: String get() = p.getString("dispositivoId", "") ?: ""

    fun enrolar(nombre: String, documento: String, telefono: String, pin: String) {
        val id = UUID.randomUUID().toString()
        p.edit()
            .putString("nombre", nombre.trim()).putString("documento", documento.trim())
            .putString("telefono", telefono.trim()).putString("dispositivoId", id)
            .putString("pinHash", hash(pin, id)).apply()
    }

    fun pinCorrecto(pin: String) = hash(pin, dispositivoId) == p.getString("pinHash", null)

    /** Quita el enrolamiento de este dispositivo (los reportes en la nube no se tocan). */
    fun desenrolar() = p.edit().clear().apply()

    private fun hash(pin: String, sal: String): String =
        MessageDigest.getInstance("SHA-256").digest("$sal:$pin".toByteArray())
            .joinToString("") { "%02x".format(it) }
}
