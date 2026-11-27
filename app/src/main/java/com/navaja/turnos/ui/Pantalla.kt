package com.navaja.turnos.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.navaja.turnos.datos.Agenda
import com.navaja.turnos.datos.Turno
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private const val BASE = 5000
private val DIAS_CORTOS = listOf("LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB", "DOM")
private val DIAS = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")

fun hhmm(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)
fun hhmm(t: LocalDateTime) = hhmm(t.toLocalTime())
fun diaCorto(d: LocalDate, hoy: LocalDate = LocalDate.now()) = when (d) {
    hoy -> "Hoy"
    hoy.plusDays(1) -> "Mañana"
    else -> "${DIAS[d.dayOfWeek.value - 1].take(3)} ${d.dayOfMonth}"
}

/** Lo que se está por agendar: viene del botón, de un toque en la tira, de la voz o de Google. */
data class Borrador(
    val cliente: String = "",
    val fecha: LocalDate? = null,
    val inicio: LocalTime? = null,
    val fin: LocalTime? = null,
    val editando: Long? = null,
    val paso: Int = 0,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Pantalla(
    acc: Acciones,
    entrada: Borrador?,
    onEntradaUsada: () -> Unit,
    irAFecha: LocalDate?,
    onFechaUsada: () -> Unit,
    snack: SnackbarHostState,
) {
    val turnos by Agenda.turnos.collectAsState()
    var ahora by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); ahora = LocalDateTime.now() } }
    val hoy = ahora.toLocalDate()

    val pager = rememberPagerState(initialPage = BASE) { BASE * 2 }
    val scope = rememberCoroutineScope()
    val dia = hoy.plusDays((pager.currentPage - BASE).toLong())

    var hoja by remember { mutableStateOf<Borrador?>(null) }
    var detalle by remember { mutableStateOf<Long?>(null) }
    var verAjustes by remember { mutableStateOf(false) }

    LaunchedEffect(entrada) { if (entrada != null) { hoja = entrada; onEntradaUsada() } }
    LaunchedEffect(irAFecha) {
        if (irAFecha != null) {
            pager.scrollToPage(BASE + Duration.between(hoy.atStartOfDay(), irAFecha.atStartOfDay()).toDays().toInt())
            onFechaUsada()
        }
    }

    Scaffold(
        containerColor = C.Tinta,
        snackbarHost = {
            SnackbarHost(snack) { d ->
                Snackbar(d, containerColor = C.Hueso, contentColor = C.Tinta, actionColor = C.Poste, shape = RoundedCornerShape(14.dp))
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            Column(Modifier.fillMaxSize()) {
                Encabezado(dia, hoy, ahora, turnos, onAjustes = { verAjustes = true }, onHoy = {
                    scope.launch { pager.animateScrollToPage(BASE) }
                }, onTurno = { detalle = it })
                FranjaDias(dia, hoy, turnos) { d ->
                    scope.launch { pager.animateScrollToPage(BASE + Duration.between(hoy.atStartOfDay(), d.atStartOfDay()).toDays().toInt()) }
                }
                HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
                    val d = hoy.plusDays((page - BASE).toLong())
                    Tira(
                        dia = d,
                        turnos = turnos.filter { it.fecha == d },
                        ahora = ahora,
                        abre = acc.ajustes.abre,
                        cierra = acc.ajustes.cierra,
                        onHueco = { h -> hoja = Borrador(fecha = d, inicio = h, fin = h.plusMinutes(acc.ajustes.duracion.toLong())) },
                        onTurno = { detalle = it },
                    )
                }
            }
            Dock(
                modifier = Modifier.align(Alignment.BottomCenter),
                onVoz = { acc.escuchar() },
                onNuevo = { hoja = Borrador(fecha = dia) },
            )
        }
    }

    hoja?.let { b ->
        HojaTurno(b, acc, onCerrar = { hoja = null })
    }
    detalle?.let { id ->
        val t = turnos.firstOrNull { it.id == id }
        if (t != null) HojaDetalle(t, acc, onCerrar = { detalle = null }, onMover = {
            detalle = null
            hoja = Borrador(t.cliente, t.fecha, t.inicio.toLocalTime(), t.fin.toLocalTime(), editando = t.id, paso = 1)
        })
    }
    if (verAjustes) HojaAjustes(acc, onCerrar = { verAjustes = false })
}

@Composable
private fun Encabezado(
    dia: LocalDate, hoy: LocalDate, ahora: LocalDateTime, turnos: List<Turno>,
    onAjustes: () -> Unit, onHoy: () -> Unit, onTurno: (Long) -> Unit,
) {
    val delDia = turnos.filter { it.fecha == dia }
    Column(Modifier.statusBarsPadding().padding(start = 22.dp, end = 10.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (dia) { hoy -> "HOY"; hoy.plusDays(1) -> "MAÑANA"; hoy.minusDays(1) -> "AYER"; else -> DIAS[dia.dayOfWeek.value - 1].uppercase() },
                style = T.Etiqueta.copy(color = if (dia == hoy) C.Poste else C.HuesoTenue),
            )
            Spacer(Modifier.weight(1f))
            if (dia != hoy) {
                Text("Volver a hoy", style = T.Chico.copy(color = C.Laton), modifier = Modifier
                    .clip(RoundedCornerShape(50)).clickable(onClick = onHoy).padding(horizontal = 12.dp, vertical = 8.dp))
            }
            IconButton(onClick = onAjustes) { Icon(Icons.Outlined.Tune, "Ajustes", tint = C.HuesoTenue) }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${dia.dayOfMonth}", style = T.Gigante)
            Column(Modifier.padding(start = 12.dp, bottom = 8.dp)) {
                Text(MESES[dia.monthValue - 1], style = T.Sub.copy(color = C.Laton))
                Text(
                    when (delDia.size) { 0 -> "sin turnos"; 1 -> "1 turno"; else -> "${delDia.size} turnos" } +
                        (delDia.filter { it.hecho }.size.takeIf { it > 0 }?.let { " · $it listos" } ?: ""),
                    style = T.Chico,
                )
            }
        }
        if (dia == hoy) {
            val proximo = turnos.filter { !it.hecho && it.fin.isAfter(ahora) && it.fecha == hoy }.minByOrNull { it.inicio }
            if (proximo != null) {
                val min = Duration.between(ahora, proximo.inicio).toMinutes()
                val cuando = when {
                    min <= 0 -> "en el sillón ahora"
                    min < 60 -> "en $min min"
                    else -> "a las ${hhmm(proximo.inicio)}"
                }
                Row(
                    Modifier.padding(top = 10.dp, end = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(C.Cuero).clickable { onTurno(proximo.id) }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Pulso(if (min <= 15) C.Poste else C.Laton)
                    Spacer(Modifier.width(10.dp))
                    Text("Próximo  ", style = T.Chico)
                    Text(proximo.cliente, style = T.Cuerpo.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(cuando, style = T.Chico.copy(color = if (min <= 15) C.Poste else C.Laton))
                }
            }
        }
    }
}

@Composable
private fun Pulso(color: Color) {
    val inf = rememberInfiniteTransition(label = "pulso")
    val a by inf.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(9.dp).alpha(a).clip(CircleShape).background(color))
}

/** Dos semanas a la vista; un punto por turno. */
@Composable
private fun FranjaDias(dia: LocalDate, hoy: LocalDate, turnos: List<Turno>, onElegir: (LocalDate) -> Unit) {
    val estado = rememberLazyListState()
    val dias = remember(hoy) { (-1..20).map { hoy.plusDays(it.toLong()) } }
    LaunchedEffect(dia) {
        val i = dias.indexOf(dia)
        if (i >= 0) estado.animateScrollToItem((i - 2).coerceAtLeast(0))
    }
    val porDia = remember(turnos) { turnos.groupingBy { it.fecha }.eachCount() }
    LazyRow(
        state = estado,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
    ) {
        items(dias.size) { i ->
            val d = dias[i]
            val sel = d == dia
            val n = porDia[d] ?: 0
            Column(
                Modifier.width(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (sel) C.Laton else Color.Transparent)
                    .border(1.dp, if (sel) C.Laton else if (d == hoy) C.Poste.copy(alpha = .6f) else C.Linea, RoundedCornerShape(14.dp))
                    .clickable { onElegir(d) }
                    .padding(vertical = 8.dp)
                    .semantics { contentDescription = "${DIAS[d.dayOfWeek.value - 1]} ${d.dayOfMonth}, $n turnos" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(DIAS_CORTOS[d.dayOfWeek.value - 1], style = T.Etiqueta.copy(fontSize = 9.sp, letterSpacing = 1.sp, color = if (sel) C.Tinta else C.HuesoTenue))
                Text("${d.dayOfMonth}", style = T.Sub.copy(color = if (sel) C.Tinta else C.Hueso))
                Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(n.coerceAtMost(4)) {
                        Box(Modifier.size(4.dp).clip(CircleShape).background(if (sel) C.Tinta else C.Laton))
                    }
                }
            }
        }
    }
}

/**
 * La tira del día: como el asentador de cuero de la navaja.
 * Cada hueco libre se toca para agendar ahí mismo; los turnos cuelgan con su duración real.
 */
@Composable
private fun Tira(
    dia: LocalDate, turnos: List<Turno>, ahora: LocalDateTime, abre: Int, cierra: Int,
    onHueco: (LocalTime) -> Unit, onTurno: (Long) -> Unit,
) {
    val dpMin: Dp = 1.5.dp
    val desde = minOf(abre, turnos.minOfOrNull { it.inicio.hour } ?: abre)
    val hasta = maxOf(cierra, turnos.maxOfOrNull { it.fin.hour + if (it.fin.minute > 0) 1 else 0 } ?: cierra).coerceAtMost(24)
    val total = (hasta - desde) * 60
    val scroll = rememberScrollState()
    val densidad = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val esHoy = dia == ahora.toLocalDate()

    LaunchedEffect(dia) {
        val foco = when {
            esHoy -> (ahora.hour - desde) * 60 + ahora.minute - 50
            turnos.isNotEmpty() -> (turnos.first().inicio.hour - desde) * 60 - 30
            else -> 0
        }.coerceAtLeast(0)
        scroll.scrollTo(with(densidad) { (dpMin * foco.toFloat()).roundToPx() })
    }

    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        if (turnos.isEmpty()) {
            Text(
                "Día libre. Tocá cualquier horario para agendar, o usá el micrófono.",
                style = T.Chico, modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 4.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(dpMin * total.toFloat() + 24.dp).padding(top = 12.dp)) {
            // líneas de hora
            for (h in desde until hasta) {
                val y = dpMin * ((h - desde) * 60).toFloat()
                Row(Modifier.offset(y = y - 9.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("%02d".format(h), style = T.Hora, modifier = Modifier.width(56.dp).padding(start = 22.dp))
                    Box(Modifier.weight(1f).height(1.dp).background(C.Linea))
                }
                Box(Modifier.offset(x = 64.dp, y = y + dpMin * 30f).width(14.dp).height(1.dp).background(C.Linea))
            }
            // huecos de 15 minutos: tocar = agendar ahí
            val cuartos = total / 15
            for (q in 0 until cuartos) {
                val h = LocalTime.of(desde, 0).plusMinutes(q * 15L)
                val pasado = LocalDateTime.of(dia, h).isBefore(ahora.minusMinutes(15))
                Box(
                    Modifier.offset(x = 60.dp, y = dpMin * (q * 15).toFloat())
                        .fillMaxWidth().height(dpMin * 15f)
                        .clickable(enabled = !pasado, onClickLabel = "Agendar a las ${hhmm(h)}") {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onHueco(h)
                        }
                )
            }
            // línea de "ahora" — el rojo del poste
            if (esHoy && ahora.hour in desde until hasta) {
                val y = dpMin * ((ahora.hour - desde) * 60 + ahora.minute).toFloat()
                Row(Modifier.offset(y = y - 4.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(54.dp))
                    Box(Modifier.size(9.dp).clip(CircleShape).background(C.Poste))
                    Box(Modifier.weight(1f).height(2.dp).background(C.Poste))
                }
            }
            // turnos
            turnos.forEach { t ->
                val y = dpMin * ((t.inicio.hour - desde) * 60 + t.inicio.minute).toFloat()
                val alto = maxOf(dpMin * t.minutos.toFloat() - 3.dp, 46.dp)
                TarjetaTurno(
                    t, ahora,
                    Modifier.offset(x = 70.dp, y = y + 1.dp).padding(end = 86.dp).fillMaxWidth().height(alto),
                ) { onTurno(t.id) }
            }
        }
        Spacer(Modifier.height(140.dp))
    }
}

@Composable
private fun TarjetaTurno(t: Turno, ahora: LocalDateTime, modifier: Modifier, onClick: () -> Unit) {
    val enCurso = !t.hecho && !ahora.isBefore(t.inicio) && ahora.isBefore(t.fin)
    val pasado = t.fin.isBefore(ahora)
    val acento = when { t.hecho -> C.Salvia; enCurso -> C.Poste; else -> C.Laton }
    Row(
        modifier.clip(RoundedCornerShape(12.dp))
            .background(if (enCurso) C.Cuero2 else C.Cuero)
            .border(1.dp, if (enCurso) C.Poste else C.Linea, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .alpha(if (pasado && !enCurso) 0.55f else 1f)
            .semantics { contentDescription = "Turno con ${t.cliente} a las ${hhmm(t.inicio)}" },
    ) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(acento))
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).weight(1f)) {
            Text(
                t.cliente, style = T.Sub.copy(fontSize = 18.sp, textDecoration = if (t.hecho) TextDecoration.LineThrough else null),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text("${hhmm(t.inicio)} – ${hhmm(t.fin)} · ${t.minutos} min" + if (t.nota.isNotBlank()) " · ${t.nota}" else "", style = T.Chico, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (t.hecho) Icon(Icons.Filled.Check, null, tint = C.Salvia, modifier = Modifier.padding(10.dp).size(18.dp))
    }
}

/** Zona del pulgar: el micrófono es el protagonista. */
@Composable
private fun Dock(modifier: Modifier, onVoz: () -> Unit, onNuevo: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "anillo")
    val s by inf.animateFloat(1f, 1.18f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "s")
    Box(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, C.Tinta.copy(alpha = .92f), C.Tinta)))
            .navigationBarsPadding().padding(top = 30.dp, bottom = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                Modifier.height(56.dp).clip(RoundedCornerShape(50)).border(1.5.dp, C.Laton, RoundedCornerShape(50))
                    .clickable(onClickLabel = "Nuevo turno", onClick = onNuevo).padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, null, tint = C.Laton)
                Spacer(Modifier.width(6.dp))
                Text("Turno", style = T.Cuerpo.copy(color = C.Laton, fontWeight = FontWeight.SemiBold))
            }
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(76.dp).scale(s).clip(CircleShape).background(C.Laton.copy(alpha = .18f)))
                Box(
                    Modifier.size(68.dp).clip(CircleShape).background(C.Laton)
                        .clickable(onClickLabel = "Agendar por voz", onClick = onVoz),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Mic, "Agendar por voz", tint = C.Tinta, modifier = Modifier.size(32.dp)) }
            }
        }
    }
}
