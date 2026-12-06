package co.edu.uniminuto.reporte

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier

/** Paleta llamativa: rojo, naranja y amarillo sobre fondo cálido. */
val RepomenColores = lightColorScheme(
    primary = Color(0xFFE53935), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFCDD2), onPrimaryContainer = Color(0xFF7F0000),
    secondary = Color(0xFFFF9800), onSecondary = Color.Black,
    secondaryContainer = Color(0xFFFFE082), onSecondaryContainer = Color(0xFF3E2723),
    tertiary = Color(0xFF1E88E5),
    background = Color(0xFFFFFBF5), surface = Color(0xFFFFFBF5),
    surfaceVariant = Color(0xFFFFF3E0), outline = Color(0xFFE53935)
)

/** Pantallas de Repomen. La navegación es un simple estado: no se necesita librería extra. */
sealed interface Pantalla {
    data object Enrolar : Pantalla
    data object Login : Pantalla
    data object Lista : Pantalla
    data object Crear : Pantalla
    data class Editar(val reporte: Reporte) : Pantalla
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sesion = Sesion(this)
        setContent {
            MaterialTheme(colorScheme = RepomenColores) {
                Surface(Modifier.fillMaxSize().statusBarsPadding()) {
                    var pantalla by remember {
                        mutableStateOf<Pantalla>(if (sesion.enrolado) Pantalla.Login else Pantalla.Enrolar)
                    }
                    when (val p = pantalla) {
                        Pantalla.Enrolar -> PantallaEnrolamiento(sesion) { pantalla = Pantalla.Lista }
                        Pantalla.Login -> PantallaLogin(
                            sesion, onEntrar = { pantalla = Pantalla.Lista },
                            onDesenrolar = { sesion.desenrolar(); pantalla = Pantalla.Enrolar }
                        )
                        Pantalla.Lista -> PantallaLista(
                            sesion, onNuevo = { pantalla = Pantalla.Crear },
                            onEditar = { pantalla = Pantalla.Editar(it) },
                            onSalir = { pantalla = Pantalla.Login }
                        )
                        Pantalla.Crear -> PantallaFormulario(sesion, null) { pantalla = Pantalla.Lista }
                        is Pantalla.Editar -> PantallaFormulario(sesion, p.reporte) { pantalla = Pantalla.Lista }
                    }
                }
            }
        }
    }
}
