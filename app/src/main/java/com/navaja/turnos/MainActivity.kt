package com.navaja.turnos

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.navaja.turnos.avisos.Programador
import com.navaja.turnos.datos.Agenda
import com.navaja.turnos.ui.Acciones
import com.navaja.turnos.ui.Borrador
import com.navaja.turnos.ui.Pantalla
import com.navaja.turnos.ui.TemaNavaja
import com.navaja.turnos.voz.Interprete
import com.navaja.turnos.voz.Pedido
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class NavajaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Agenda.iniciar(this)
        Programador.crearCanales(this)
        Programador.programarResumen(this)
    }
}

class MainActivity : ComponentActivity() {

    private var pendiente by mutableStateOf<Intent?>(null)
    private var entrada by mutableStateOf<Borrador?>(null)
    private var irAFecha by mutableStateOf<LocalDate?>(null)
    private var acc: Acciones? = null

    private val reconocedor = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val textos = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
        if (textos.isEmpty()) return@registerForActivityResult
        // De las alternativas que propone el reconocedor, nos quedamos con la más completa.
        val mejor = textos.maxBy { t ->
            val p = Interprete.interpretar(t)
            (if (p.cliente != null) 2 else 0) + (if (p.inicio != null) 2 else 0) + (if (p.fecha != null) 1 else 0)
        }
        procesar(Interprete.interpretar(mejor), confirmarConVoz = true)
    }

    private val permisos = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Agenda.iniciar(this)
        if (savedInstanceState == null) pendiente = intent

        // Pedimos todo la primera vez con el teléfono desbloqueado, así el dictado en la pantalla bloqueada ya funciona.
        val faltan = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.RECORD_AUDIO)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (faltan.isNotEmpty()) permisos.launch(faltan.toTypedArray())

        setContent {
            TemaNavaja {
                val snack = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val a = remember { Acciones(this, snack, scope, escuchar = { escuchar() }) }
                acc = a
                LaunchedEffect(pendiente) {
                    val i = pendiente ?: return@LaunchedEffect
                    pendiente = null
                    delay(120)
                    manejar(i)
                }
                Pantalla(
                    acc = a,
                    entrada = entrada, onEntradaUsada = { entrada = null },
                    irAFecha = irAFecha, onFechaUsada = { irAFecha = null },
                    snack = snack,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendiente = intent
    }

    fun escuchar() {
        startActivity(Intent(this, DictadoActivity::class.java))
    }

    /** Dictado con la ventana del reconocedor del sistema (respaldo). */
    fun escucharConSistema() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Ej: “Luciano mañana a las 3”")
        try {
            reconocedor.launch(i)
        } catch (e: ActivityNotFoundException) {
            acc?.avisar("Este teléfono no tiene reconocimiento de voz instalado")
        }
    }

    /** Punto único de entrada: ícono, accesos directos, notificaciones, Google Assistant, compartir texto. */
    private fun manejar(i: Intent) {
        val datos = i.data
        val esVoz = i.component?.className?.endsWith("TurnoPorVoz") == true || datos?.getQueryParameter("voz") == "1"
        if (esVoz) { escuchar(); return }
        if (datos?.getQueryParameter("nuevo") == "1") { entrada = Borrador(fecha = LocalDate.now()); return }

        i.getStringExtra("fecha")?.takeIf { datos == null && i.action != Intent.ACTION_SEND && i.getStringExtra("cliente") == null }?.let {
            irAFecha = runCatching { LocalDate.parse(it) }.getOrNull(); return
        }

        if (i.action == Intent.ACTION_SEND) {
            i.getStringExtra(Intent.EXTRA_TEXT)?.let { procesar(Interprete.interpretar(it), confirmarConVoz = true) }
            return
        }

        fun param(k: String): String? = (datos?.getQueryParameter(k) ?: i.getStringExtra(k))?.trim()?.takeIf { it.isNotEmpty() }

        val q = param("q")
        if (q != null) { procesar(Interprete.interpretar(q), confirmarConVoz = true); return }

        val cliente = param("cliente")
        val fechaTxt = param("fecha")
        val horaTxt = param("hora")
        if (cliente == null && fechaTxt == null && horaTxt == null) return

        // Google entrega fecha ISO (2026-11-28) y hora ISO (15:00 / 15:00:00 / T15:00:00); si no, interpretamos el texto.
        val fecha = fechaTxt?.let { f -> runCatching { LocalDate.parse(f.take(10)) }.getOrNull() ?: Interprete.interpretar(f).fecha }
        val hora = horaTxt?.let { h ->
            runCatching { LocalTime.parse(h.removePrefix("T").take(8)) }.getOrNull()
                ?: Interprete.interpretar(if (h.any { it.isDigit() } && !h.contains("las")) "a las $h" else h).inicio
        }
        val nombre = cliente?.let { c ->
            // Por si Google mandó la frase entera en el nombre ("Luciano mañana a las 3")
            val p = Interprete.interpretar("con $c")
            p.cliente ?: Interprete.capitalizar(c)
        }
        procesar(Pedido(nombre, fecha, hora, null), confirmarConVoz = true)
    }

    /** Con nombre y hora se agenda directo (con "Deshacer"); si falta algo se abre la hoja ya completada. */
    private fun procesar(p: Pedido, confirmarConVoz: Boolean) {
        val a = acc ?: return
        val ahora = LocalDateTime.now()
        val fecha = p.fecha ?: when {
            p.inicio != null && p.inicio.isBefore(ahora.toLocalTime()) -> ahora.toLocalDate().plusDays(1)
            else -> ahora.toLocalDate()
        }
        val cliente = p.cliente
        val inicio = p.inicio
        if (cliente != null && inicio != null) {
            val fin = p.fin ?: inicio.plusMinutes(a.ajustes.duracion.toLong())
            val t = a.agendar(cliente, fecha, inicio, fin, hablar = confirmarConVoz)
            irAFecha = t.fecha
        } else {
            entrada = Borrador(cliente = cliente ?: "", fecha = fecha, inicio = inicio, fin = p.fin)
        }
    }
}
