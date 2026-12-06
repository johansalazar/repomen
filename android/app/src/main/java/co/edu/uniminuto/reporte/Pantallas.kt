package co.edu.uniminuto.reporte

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime

private val TIPOS = listOf("choque", "atropello", "volcamiento", "otro")

@Composable
private fun Marca(subtitulo: String) {
    Row(
        Modifier.background(MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(
            painterResource(R.drawable.ic_car), contentDescription = null, modifier = Modifier.size(36.dp),
            colorFilter = ColorFilter.tint(Color(0xFFFFD600))
        )
        Column {
            Text("Repomen", style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(subtitulo, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFF3E0))
        }
    }
}

// ───────────────────────── Enrolamiento (una vez por dispositivo) ─────────────────────────
@Composable
fun PantallaEnrolamiento(sesion: Sesion, onListo: () -> Unit) {
    var nombre by remember { mutableStateOf("") }
    var documento by remember { mutableStateOf("") }
    var telefono by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    val pinOk = pin.length == 4 && pin == pin2
    val ok = nombre.isNotBlank() && documento.isNotBlank() && telefono.isNotBlank() && pinOk

    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Marca("Enrolar este dispositivo")
        Text("Registre sus datos una sola vez en este teléfono. Quedan guardados solo aquí y el PIN se usará para entrar.")
        OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre completo") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(documento, { documento = it }, label = { Text("Documento") }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedTextField(telefono, { telefono = it }, label = { Text("Teléfono") }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        OutlinedTextField(pin, { if (it.length <= 4 && it.all(Char::isDigit)) pin = it }, label = { Text("PIN de 4 dígitos") },
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        OutlinedTextField(pin2, { if (it.length <= 4 && it.all(Char::isDigit)) pin2 = it }, label = { Text("Repita el PIN") },
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            isError = pin2.isNotEmpty() && pin != pin2)
        Button(enabled = ok, modifier = Modifier.fillMaxWidth(), onClick = {
            sesion.enrolar(nombre, documento, telefono, pin); onListo()
        }) { Text("Enrolar dispositivo") }
    }
}

// ───────────────────────── Ingreso con PIN ─────────────────────────
@Composable
fun PantallaLogin(sesion: Sesion, onEntrar: () -> Unit, onDesenrolar: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var confirmar by remember { mutableStateOf(false) }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Marca("Ingresar")
        Text("Hola, ${sesion.nombre}")
        OutlinedTextField(pin, { if (it.length <= 4 && it.all(Char::isDigit)) { pin = it; error = false } },
            label = { Text("PIN") }, visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(), isError = error,
            supportingText = { if (error) Text("PIN incorrecto") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        Button(enabled = pin.length == 4, modifier = Modifier.fillMaxWidth(), onClick = {
            if (sesion.pinCorrecto(pin)) onEntrar() else { error = true; pin = "" }
        }) { Text("Entrar") }
        TextButton(onClick = { confirmar = true }) { Text("Enrolar otra persona en este dispositivo") }
    }
    if (confirmar) AlertDialog(
        onDismissRequest = { confirmar = false },
        title = { Text("Quitar enrolamiento") },
        text = { Text("Se borrarán los datos y el PIN guardados en este teléfono. Los reportes en la nube no se eliminan.") },
        confirmButton = { TextButton(onClick = { confirmar = false; onDesenrolar() }) { Text("Quitar") } },
        dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } }
    )
}

// ───────────────────────── Lista de reportes ─────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaLista(sesion: Sesion, onNuevo: () -> Unit, onEditar: (Reporte) -> Unit, onSalir: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reportes by remember { mutableStateOf<List<Reporte>>(emptyList()) }
    var cargando by remember { mutableStateOf(true) }
    var mensaje by remember { mutableStateOf("") }
    var aEliminar by remember { mutableStateOf<Reporte?>(null) }

    fun cargar() {
        cargando = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { ApiReportes.listar() } }
                .onSuccess { todos -> reportes = todos.filter { it.documento == sesion.documento }; mensaje = "" }
                .onFailure { mensaje = "No se pudo cargar: ${it.message}" }
            cargando = false
        }
    }
    LaunchedEffect(Unit) { cargar() }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Marca("Mis reportes")
            TextButton(onClick = onSalir) { Text("Salir") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onNuevo) { Text("Nuevo reporte") }
            OutlinedButton(onClick = { cargar() }) { Text("Actualizar") }
        }
        if (cargando) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (mensaje.isNotEmpty()) Text(mensaje, color = MaterialTheme.colorScheme.error)
        if (!cargando && reportes.isEmpty() && mensaje.isEmpty()) Text("Aún no tiene reportes.")

        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            reportes.forEach { r ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${r.tipo.replaceFirstChar { it.uppercase() }} – ${r.lugar}", style = MaterialTheme.typography.titleMedium)
                        Text("Accidente: ${r.fechaAccidente.replace('T', ' ')}", style = MaterialTheme.typography.bodySmall)
                        Text(r.descripcion, maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                        val dias = r.diasDesdeCreacion()
                        Text(
                            if (r.eliminable()) "Ya puede eliminarse (${dias} días)"
                            else "Se podrá eliminar en ${Reporte.DIAS_PARA_ELIMINAR - dias} días",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onEditar(r) }) { Text("Editar") }
                            TextButton(enabled = r.eliminable(), onClick = { aEliminar = r }) { Text("Eliminar") }
                        }
                    }
                }
            }
        }
    }

    aEliminar?.let { r ->
        AlertDialog(
            onDismissRequest = { aEliminar = null },
            title = { Text("Eliminar reporte") },
            text = { Text("Se borrará el reporte y sus fotos. No se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    aEliminar = null
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { ApiReportes.eliminar(r.id) } }
                            .onSuccess { mensaje = ""; cargar() }
                            .onFailure { mensaje = "No se pudo eliminar: ${it.message}" }
                    }
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { aEliminar = null }) { Text("Cancelar") } }
        )
    }
}

// ───────────────────────── Crear / Editar (mismo formulario) ─────────────────────────
@Composable
fun PantallaFormulario(sesion: Sesion, original: Reporte?, onTerminar: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val editando = original != null

    var tipo by remember { mutableStateOf(original?.tipo ?: TIPOS[0]) }
    var lugar by remember { mutableStateOf(original?.lugar ?: "") }
    var descripcion by remember { mutableStateOf(original?.descripcion ?: "") }
    var heridos by remember { mutableStateOf(original?.heridos ?: false) }
    var mensaje by remember { mutableStateOf("") }
    var enviando by remember { mutableStateOf(false) }

    // Fotos 1 y 2 obligatorias; 3 y 4 opcionales. Al editar, las ya guardadas cuentan como existentes.
    val fotos = remember { mutableStateListOf<File?>(null, null, null, null) }
    val existentes = original?.fotos ?: listOf(false, false, false, false)
    var indiceActual by remember { mutableIntStateOf(0) }
    var archivoTemporal by remember { mutableStateOf<File?>(null) }

    val tomarFoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = archivoTemporal
        if (ok && f != null) {
            scope.launch {
                val listo = withContext(Dispatchers.IO) { reducirAJpeg(f) }
                if (listo) fotos[indiceActual] = f else mensaje = "No se pudo procesar la foto"
            }
        } else f?.delete()
    }
    val elegirDeGaleria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            val i = indiceActual
            scope.launch {
                val f = withContext(Dispatchers.IO) { copiarDesdeUri(ctx, uri, i) }
                if (f != null) fotos[i] = f else mensaje = "No se pudo leer la imagen elegida"
            }
        }
    }
    fun lanzarCamara(i: Int) {
        val f = archivoFoto(ctx, i)
        archivoTemporal = f; indiceActual = i
        tomarFoto.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f))
    }

    val camposOk = lugar.isNotBlank() && descripcion.isNotBlank()
    val fotosOk = (0..1).all { fotos[it] != null || existentes.getOrElse(it) { false } }
    val puedeGuardar = camposOk && fotosOk && !enviando

    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Marca(if (editando) "Editar reporte" else "Nuevo reporte")
        Text("Reportante: ${original?.reportante ?: sesion.nombre} (doc. ${original?.documento ?: sesion.documento})",
            style = MaterialTheme.typography.bodySmall)

        Text("Tipo de accidente", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TIPOS.forEach { t -> FilterChip(selected = tipo == t, onClick = { tipo = t }, label = { Text(t) }) }
        }
        OutlinedTextField(lugar, { lugar = it }, label = { Text("Lugar") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(descripcion, { descripcion = it }, label = { Text("Descripción") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(heridos, { heridos = it }); Text("Hay heridos") }

        Text("Fotografías (1 y 2 obligatorias)", style = MaterialTheme.typography.titleSmall)
        for (i in 0..3) {
            val estado = when {
                fotos[i] != null -> "✓ nueva lista"
                existentes.getOrElse(i) { false } -> "✓ ya guardada (puede reemplazarla)"
                i < 2 -> "pendiente (obligatoria)"
                else -> "opcional"
            }
            Text("Foto ${i + 1}: $estado")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { lanzarCamara(i) }, modifier = Modifier.weight(1f)) { Text("Cámara") }
                OutlinedButton(onClick = {
                    indiceActual = i
                    elegirDeGaleria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, modifier = Modifier.weight(1f)) { Text("Galería") }
            }
        }

        if (enviando) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!puedeGuardar && !enviando) Text("Complete lugar, descripción y las fotos 1 y 2.", style = MaterialTheme.typography.bodySmall)
        if (mensaje.isNotEmpty()) Text(mensaje, color = MaterialTheme.colorScheme.error)

        Button(enabled = puedeGuardar, modifier = Modifier.fillMaxWidth(), onClick = {
            enviando = true; mensaje = ""
            val form = Formulario(
                original?.reportante ?: sesion.nombre, original?.documento ?: sesion.documento,
                original?.telefono ?: sesion.telefono, tipo, lugar.trim(), descripcion.trim(), heridos,
                original?.fechaAccidente ?: LocalDateTime.now().withNano(0).toString()
            )
            val copia = fotos.toList()
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        if (original == null) ApiReportes.crear(form, copia) else ApiReportes.actualizar(original.id, form, copia)
                    }
                }.onSuccess { onTerminar() }.onFailure { mensaje = "Error: ${it.message}" }
                enviando = false
            }
        }) { Text(if (editando) "Guardar cambios" else "Enviar reporte") }
        OutlinedButton(onClick = onTerminar, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
    }
}
