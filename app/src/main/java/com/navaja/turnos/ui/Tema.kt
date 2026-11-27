package com.navaja.turnos.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/*
 * Identidad "Navaja": la barbería de oficio.
 * Tinta y cuero de fondo, hueso para el texto, latón para lo que se toca,
 * y el rojo del poste de barbero solo para "ahora" y advertencias.
 */
object C {
    val Tinta = Color(0xFF13110F)
    val Cuero = Color(0xFF1D1A17)
    val Cuero2 = Color(0xFF292521)
    val Linea = Color(0xFF3A342E)
    val Hueso = Color(0xFFEFE6D8)
    val HuesoTenue = Color(0xFFA39888)
    val Laton = Color(0xFFD4A84B)
    val LatonOscuro = Color(0xFF6E5622)
    val Poste = Color(0xFFD2462F)
    val Salvia = Color(0xFF86A97F)
}

val Serif = FontFamily.Serif

object T {
    val Gigante = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 64.sp, lineHeight = 60.sp, color = C.Hueso)
    val Titulo = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 34.sp, color = C.Hueso)
    val Sub = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = C.Hueso)
    val Cuerpo = TextStyle(fontSize = 16.sp, color = C.Hueso)
    val Chico = TextStyle(fontSize = 13.sp, color = C.HuesoTenue)
    val Etiqueta = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, color = C.HuesoTenue)
    val Hora = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = C.HuesoTenue)
}

@Composable
fun TemaNavaja(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Laton,
            onPrimary = C.Tinta,
            secondary = C.Poste,
            background = C.Tinta,
            onBackground = C.Hueso,
            surface = C.Cuero,
            onSurface = C.Hueso,
            surfaceVariant = C.Cuero2,
            onSurfaceVariant = C.HuesoTenue,
            outline = C.Linea,
            surfaceContainerLow = C.Cuero,
            surfaceContainer = C.Cuero,
            surfaceContainerHigh = C.Cuero2,
        ),
        typography = Typography(),
        content = content,
    )
}
