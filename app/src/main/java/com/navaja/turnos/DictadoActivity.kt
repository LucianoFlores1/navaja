package com.navaja.turnos

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.navaja.turnos.avisos.Habla
import com.navaja.turnos.avisos.Programador
import com.navaja.turnos.avisos.Voz
import com.navaja.turnos.datos.Agenda
import com.navaja.turnos.datos.Ajustes
import com.navaja.turnos.datos.Turno
import com.navaja.turnos.ui.C
import com.navaja.turnos.ui.T
import com.navaja.turnos.ui.TemaNavaja
import com.navaja.turnos.ui.diaCorto
import com.navaja.turnos.ui.hhmm
import com.navaja.turnos.voz.Interprete
import com.navaja.turnos.voz.Pedido
import java.time.LocalDateTime

/**
 * Dictado rápido. Se abre encima de la pantalla bloqueada: no muestra la agenda,
 * solo el turno que se acaba de dictar (con Deshacer). Reconocimiento en el teléfono, sin internet.
 */
class DictadoActivity : ComponentActivity() {

    sealed interface Fase {
        data object Escuchando : Fase
        data class Falta(val pedido: Pedido, val pregunta: String) : Fase
        data class Hecho(val turno: Turno, val choque: String?) : Fase
        data class Error(val mensaje: String) : Fase
        data object SinPermiso : Fase
    }

    private var fase by mutableStateOf<Fase>(Fase.Escuchando)
    private var parcial by mutableStateOf("")
    private var nivel by mutableFloatStateOf(0f)
    private var escuchando by mutableStateOf(false)

    private var previo: Pedido? = null
    private var faltaHora = false
    private var reconocedor: SpeechRecognizer? = null
    private var usarLocal = true
    private lateinit var ajustes: Ajustes

    private val permisoMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) escuchar() else fase = Fase.SinPermiso
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Agenda.iniciar(this)
        ajustes = Ajustes(this)

        setContent {
            TemaNavaja {
                PantallaDictado(
                    fase = fase, parcial = parcial, nivel = nivel, escuchando = escuchando,
                    onMic = { if (escuchando) reconocedor?.stopListening() else empezar() },
                    onDeshacer = { deshacer() },
                    onOtro = { previo = null; faltaHora = false; empezar() },
                    onCerrar = { finish() },
                )
            }
        }
        if (savedInstanceState == null) empezar()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        previo = null; faltaHora = false
        empezar()
    }

    override fun onDestroy() {
        reconocedor?.destroy()
        super.onDestroy()
    }

    private fun empezar() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) escuchar()
        else permisoMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun crearReconocedor(ctx: Context): SpeechRecognizer =
        if (usarLocal && Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx))
            SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
        else SpeechRecognizer.createSpeechRecognizer(ctx)

    private fun escuchar() {
        if (!SpeechRecognizer.isRecognitionAvailable(this) && !(Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this))) {
            fase = Fase.Error("Este teléfono no tiene reconocimiento de voz instalado.")
            return
        }
        reconocedor?.destroy()
        val sr = crearReconocedor(this)
        reconocedor = sr
        parcial = ""
        if (fase !is Fase.Falta) fase = Fase.Escuchando
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { escuchando = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { nivel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { escuchando = false; nivel = 0f }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { parcial = it }
            }
            override fun onResults(results: Bundle?) {
                escuchando = false; nivel = 0f
                val textos = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                if (textos.isEmpty()) noEntendi() else procesar(textos)
            }
            override fun onError(error: Int) {
                escuchando = false; nivel = 0f
                val idiomaLocalNoDisponible = error == 12 || error == 13 // LANGUAGE_NOT_SUPPORTED / LANGUAGE_UNAVAILABLE
                if (usarLocal && (idiomaLocalNoDisponible || error == SpeechRecognizer.ERROR_CLIENT)) {
                    usarLocal = false; escuchar(); return
                }
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> noEntendi()
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> fase = Fase.SinPermiso
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                        fase = Fase.Error("Falta el paquete de voz en español sin conexión. Descargalo en Ajustes → Google → Voz.")
                    else -> fase = Fase.Error("No pude escuchar. Tocá el micrófono para probar de nuevo.")
                }
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
        sr.startListening(i)
    }

    private fun noEntendi() {
        fase = if (previo != null) fase else Fase.Error("No te escuché. Tocá el micrófono y decí, por ejemplo: “Luciano mañana a las 3”.")
    }

    private fun interpretar(texto: String): Pedido =
        if (faltaHora && !texto.contains("las") && !texto.contains(":")) Interprete.interpretar("a las $texto")
        else Interprete.interpretar(texto)

    private fun procesar(textos: List<String>) {
        val mejor = textos.maxBy { t ->
            val p = interpretar(t)
            (if (p.cliente != null) 2 else 0) + (if (p.inicio != null) 2 else 0) + (if (p.fecha != null) 1 else 0)
        }
        parcial = mejor
        val n = interpretar(mejor)
        val p = previo
        val junto = Pedido(n.cliente ?: p?.cliente, n.fecha ?: p?.fecha, n.inicio ?: p?.inicio, n.fin ?: p?.fin)
        previo = junto

        val cliente = junto.cliente
        val inicio = junto.inicio
        when {
            cliente == null -> preguntar(junto, "¿Con quién es el turno?", hora = false)
            inicio == null -> preguntar(junto, "¿A qué hora, con $cliente?", hora = true)
            else -> guardar(cliente, junto, inicio)
        }
    }

    private fun preguntar(p: Pedido, pregunta: String, hora: Boolean) {
        faltaHora = hora
        fase = Fase.Falta(p, pregunta)
        // pregunta en voz alta y vuelve a escuchar sola
        Voz.decir(this, pregunta) { if (!isFinishing) escuchar() }
    }

    private fun guardar(cliente: String, p: Pedido, inicio: java.time.LocalTime) {
        val ahora = LocalDateTime.now()
        val fecha = p.fecha ?: if (inicio.isBefore(ahora.toLocalTime())) ahora.toLocalDate().plusDays(1) else ahora.toLocalDate()
        val fin = p.fin ?: inicio.plusMinutes(ajustes.duracion.toLong()).let { if (it.isAfter(inicio)) it else java.time.LocalTime.of(23, 59) }
        val choques = Agenda.choques(fecha, inicio, fin)
        val t = Agenda.nuevo(cliente, fecha, inicio, fin)
        Programador.programar(this, t)
        val choque = choques.firstOrNull()?.let { "Se pisa con ${it.cliente} (${hhmm(it.inicio)})" }
        fase = Fase.Hecho(t, choque)
        previo = null; faltaHora = false
        val frase = Habla.confirmacion(t) + (choques.firstOrNull()?.let { " Ojo: se pisa con ${it.cliente}." } ?: "")
        if (ajustes.voz) Voz.decir(this, frase)
    }

    private fun deshacer() {
        val f = fase as? Fase.Hecho ?: return
        Agenda.borrar(f.turno.id)
        Programador.cancelar(this, f.turno.id)
        fase = Fase.Error("Turno borrado. Tocá el micrófono para dictar otro.")
        if (ajustes.voz) Voz.decir(this, "Turno borrado.")
    }
}

@Composable
private fun PantallaDictado(
    fase: DictadoActivity.Fase, parcial: String, nivel: Float, escuchando: Boolean,
    onMic: () -> Unit, onDeshacer: () -> Unit, onOtro: () -> Unit, onCerrar: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(C.Tinta).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("NAVAJA · DICTADO", style = T.Etiqueta)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onCerrar), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, "Cerrar", tint = C.HuesoTenue)
            }
        }

        Spacer(Modifier.weight(1f))

        when (fase) {
            is DictadoActivity.Fase.Hecho -> {
                val t = fase.turno
                Text("AGENDADO", style = T.Etiqueta.copy(color = C.Salvia))
                Text(t.cliente, style = T.Titulo.copy(fontSize = 36.sp), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                Text("${diaCorto(t.fecha)} · ${hhmm(t.inicio)} – ${hhmm(t.fin)}", style = T.Sub.copy(color = C.Laton), modifier = Modifier.padding(top = 6.dp))
                fase.choque?.let { Text(it, style = T.Chico.copy(color = C.Poste), modifier = Modifier.padding(top = 10.dp)) }
                Spacer(Modifier.height(30.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pastilla("Deshacer", C.Poste, onDeshacer)
                    Pastilla("Dictar otro", C.Laton, onOtro)
                }
                Text("Listo", style = T.Cuerpo.copy(color = C.HuesoTenue), modifier = Modifier.padding(top = 20.dp).clip(RoundedCornerShape(50)).clickable(onClick = onCerrar).padding(horizontal = 24.dp, vertical = 12.dp))
            }
            else -> {
                val titulo = when (fase) {
                    is DictadoActivity.Fase.Falta -> fase.pregunta
                    is DictadoActivity.Fase.Error -> fase.mensaje
                    DictadoActivity.Fase.SinPermiso -> "Para dictar, Navaja necesita usar el micrófono. Tocá el botón y aceptá el permiso."
                    else -> if (escuchando) "Te escucho…" else "Tocá para hablar"
                }
                Text(titulo, style = T.Sub.copy(fontSize = 22.sp, lineHeight = 30.sp), textAlign = TextAlign.Center)
                if (fase is DictadoActivity.Fase.Falta) {
                    val p = fase.pedido
                    val entendi = listOfNotNull(p.cliente, p.fecha?.let { diaCorto(it) }, p.inicio?.let { hhmm(it) }).joinToString(" · ")
                    if (entendi.isNotEmpty()) Text("Entendí: $entendi", style = T.Chico, modifier = Modifier.padding(top = 8.dp))
                }
                Text(
                    if (parcial.isNotBlank()) "“$parcial”" else "Ej: “Luciano mañana a las 3”",
                    style = T.Cuerpo.copy(color = if (parcial.isNotBlank()) C.Hueso else C.HuesoTenue, fontSize = 18.sp),
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 18.dp),
                )
            }
        }

        Spacer(Modifier.weight(1f))

        if (fase !is DictadoActivity.Fase.Hecho) {
            val inf = rememberInfiniteTransition(label = "respira")
            val respira by inf.animateFloat(1f, 1.08f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "r")
            val voz by animateFloatAsState(if (escuchando) 1f + nivel * 0.45f else 1f, label = "v")
            Box(Modifier.padding(bottom = 48.dp).size(180.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(150.dp).scale(if (escuchando) voz else respira).clip(CircleShape).background(C.Laton.copy(alpha = .16f)))
                Box(Modifier.size(120.dp).scale(if (escuchando) (1f + nivel * 0.2f) else 1f).clip(CircleShape).border(1.5.dp, C.Laton.copy(alpha = .5f), CircleShape))
                Box(
                    Modifier.size(96.dp).clip(CircleShape).background(if (escuchando) C.Poste else C.Laton).clickable(onClickLabel = "Hablar", onClick = onMic),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Mic, "Hablar", tint = C.Tinta, modifier = Modifier.size(44.dp)) }
            }
        } else Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun Pastilla(txt: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(
        Modifier.height(54.dp).clip(RoundedCornerShape(50)).border(1.5.dp, color, RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center,
    ) { Text(txt, style = T.Cuerpo.copy(color = color, fontWeight = FontWeight.SemiBold)) }
}
