package com.navaja.turnos.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.navaja.turnos.avisos.Programador
import com.navaja.turnos.avisos.Voz
import com.navaja.turnos.datos.Agenda
import com.navaja.turnos.datos.Turno
import com.navaja.turnos.voz.Interprete
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private val DIAS_L = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
private val MESES_L = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
fun fechaLarga(d: LocalDate) = "${DIAS_L[d.dayOfWeek.value - 1]} ${d.dayOfMonth} de ${MESES_L[d.monthValue - 1]}"

// ---------- piezas comunes ----------

@Composable
fun Etiqueta(texto: String, modifier: Modifier = Modifier) =
    Text(texto.uppercase(), style = T.Etiqueta, modifier = modifier.padding(top = 18.dp, bottom = 8.dp))

@Composable
fun Ficha(texto: String, elegida: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50))
            .background(if (elegida) C.Laton else C.Cuero2)
            .border(1.dp, if (elegida) C.Laton else C.Linea, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) { Text(texto, style = T.Cuerpo.copy(fontSize = 15.sp, color = if (elegida) C.Tinta else C.Hueso, fontWeight = FontWeight.Medium)) }
}

@Composable
fun BotonGrande(texto: String, habilitado: Boolean = true, color: Color = C.Laton, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(16.dp))
            .background(if (habilitado) color else C.Cuero2)
            .clickable(enabled = habilitado, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(texto, style = T.Cuerpo.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp, color = if (habilitado) C.Tinta else C.HuesoTenue)) }
}

// ---------- NUEVO TURNO: 2 pasos ----------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HojaTurno(b: Borrador, acc: Acciones, onCerrar: () -> Unit) {
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val teclado = LocalSoftwareKeyboardController.current
    val hoy = LocalDate.now()

    var nombre by remember(b) { mutableStateOf(TextFieldValue(b.cliente, TextRange(b.cliente.length))) }
    var paso by remember(b) { mutableIntStateOf(if (b.paso == 1 || b.cliente.isNotBlank()) 1 else 0) }
    var fecha by remember(b) { mutableStateOf(b.fecha ?: hoy) }
    var inicio by remember(b) { mutableStateOf(b.inicio) }
    var fin by remember(b) { mutableStateOf(b.fin ?: b.inicio?.plusMinutes(acc.ajustes.duracion.toLong())) }
    var extender by remember(b) { mutableStateOf(b.inicio != null) }

    ModalBottomSheet(
        onDismissRequest = onCerrar,
        sheetState = estado,
        containerColor = C.Cuero,
        contentColor = C.Hueso,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(40.dp, 4.dp).clip(CircleShape).background(C.Linea)) },
    ) {
        Column(Modifier.padding(horizontal = 22.dp).navigationBarsPadding().imePadding()) {
            // indicador de pasos
            Row(verticalAlignment = Alignment.CenterVertically) {
                Paso("1", "Quién", activo = paso == 0, hecho = paso > 0) { paso = 0 }
                Box(Modifier.padding(horizontal = 10.dp).width(28.dp).height(1.dp).background(C.Linea))
                Paso("2", "Cuándo", activo = paso == 1, hecho = false) { if (nombre.text.isNotBlank()) paso = 1 }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(C.Cuero2).clickable { onCerrar(); acc.escuchar() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Mic, "Dictar el turno", tint = C.Laton, modifier = Modifier.size(20.dp)) }
            }

            if (paso == 0) {
                val foco = remember { FocusRequester() }
                LaunchedEffect(Unit) { delay(250); runCatching { foco.requestFocus() } }
                Etiqueta("¿Quién se sienta?")
                BasicTextField(
                    value = nombre,
                    onValueChange = { nombre = it },
                    textStyle = T.Titulo,
                    cursorBrush = SolidColor(C.Laton),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { if (nombre.text.isNotBlank()) { paso = 1; teclado?.hide() } }),
                    modifier = Modifier.fillMaxWidth().focusRequester(foco).semantics { contentDescription = "Nombre del cliente" },
                    decorationBox = { campo ->
                        Box {
                            if (nombre.text.isEmpty()) Text("Nombre del cliente", style = T.Titulo.copy(color = C.Linea))
                            campo()
                        }
                    },
                )
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(2.dp).background(if (nombre.text.isBlank()) C.Linea else C.Laton))

                val todos = remember { Agenda.clientes() }
                val q = Interprete.normalizar(nombre.text.trim())
                val sugeridos = todos.filter { q.isEmpty() || Interprete.normalizar(it.nombre).contains(q) }.take(12)
                if (sugeridos.isNotEmpty()) {
                    Etiqueta(if (q.isEmpty()) "Habituales" else "Coincidencias")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        sugeridos.forEach { c ->
                            Ficha(if (c.visitas > 1) "${c.nombre}  ·  ${c.visitas}" else c.nombre, elegida = false) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                nombre = TextFieldValue(c.nombre, TextRange(c.nombre.length))
                                teclado?.hide()
                                paso = 1
                            }
                        }
                    }
                } else if (todos.isEmpty()) {
                    Text("Cada cliente que agendes queda guardado: la próxima vez lo elegís con un toque.", style = T.Chico, modifier = Modifier.padding(top = 14.dp))
                }
                Spacer(Modifier.height(22.dp))
                BotonGrande("Siguiente: ¿cuándo?", habilitado = nombre.text.isNotBlank()) { teclado?.hide(); paso = 1 }
                Spacer(Modifier.height(16.dp))
            } else {
                // ---- paso 2 ----
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.Bottom) {
                    Text(Interprete.capitalizar(nombre.text), style = T.Titulo, modifier = Modifier.weight(1f, fill = false))
                    Text("  cambiar", style = T.Chico.copy(color = C.Laton), modifier = Modifier.clickable { paso = 0 }.padding(bottom = 4.dp))
                }

                Etiqueta("Día")
                val dias = remember(hoy) { (0..27).map { hoy.plusDays(it.toLong()) } }
                val listaDias = rememberLazyListState()
                LaunchedEffect(Unit) { dias.indexOf(fecha).takeIf { it > 1 }?.let { listaDias.scrollToItem(it - 1) } }
                LazyRow(state = listaDias, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(dias.size) { i ->
                        val d = dias[i]
                        Ficha(diaCorto(d, hoy), elegida = d == fecha) { fecha = d; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    }
                }

                Row(verticalAlignment = Alignment.Bottom) {
                    Etiqueta("Hora", Modifier.weight(1f))
                    Text(if (extender) "Tocá otro diente para marcar un rango" else "", style = T.Chico.copy(fontSize = 11.sp), modifier = Modifier.padding(bottom = 8.dp))
                }
                val ini = inicio
                val fn = fin
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(ini?.let { hhmm(it) } ?: "--:--", style = T.Gigante.copy(fontSize = 44.sp, color = if (ini != null) C.Hueso else C.Linea))
                    Text("  →  ", style = T.Sub.copy(color = C.HuesoTenue), modifier = Modifier.padding(bottom = 8.dp))
                    Text(fn?.let { hhmm(it) } ?: "--:--", style = T.Gigante.copy(fontSize = 30.sp, color = if (fn != null) C.HuesoTenue else C.Linea), modifier = Modifier.padding(bottom = 4.dp))
                }

                Peine(
                    fecha = fecha, inicio = ini, fin = fn,
                    abre = acc.ajustes.abre, cierra = acc.ajustes.cierra,
                    ignorar = b.editando,
                ) { q ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (ini != null && extender && q.isAfter(ini)) {
                        fin = q.plusMinutes(15).let { if (it.isBefore(q)) LocalTime.of(23, 59) else it }
                        extender = false
                    } else {
                        inicio = q
                        fin = q.plusMinutes(acc.ajustes.duracion.toLong()).let { if (it.isBefore(q)) LocalTime.of(23, 59) else it }
                        extender = true
                    }
                }

                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60, 90).forEach { m ->
                        val actual = if (ini != null && fn != null) java.time.Duration.between(ini, fn).toMinutes().toInt() else -1
                        Ficha(if (m < 60) "$m′" else if (m == 60) "1 h" else "1½ h", elegida = actual == m) {
                            if (ini != null) { fin = ini.plusMinutes(m.toLong()).let { if (it.isBefore(ini)) LocalTime.of(23, 59) else it }; extender = false }
                        }
                    }
                }

                if (ini != null && fn != null) {
                    val choques = Agenda.choques(fecha, ini, fn, ignorar = b.editando)
                    if (choques.isNotEmpty()) {
                        Text(
                            "Se pisa con " + choques.joinToString { "${it.cliente} (${hhmm(it.inicio)})" },
                            style = T.Chico.copy(color = C.Poste), modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    val pasado = LocalDateTime.of(fecha, ini).isBefore(LocalDateTime.now())
                    if (pasado) Text("Ese horario ya pasó.", style = T.Chico.copy(color = C.Poste), modifier = Modifier.padding(top = 6.dp))
                }

                Spacer(Modifier.height(20.dp))
                BotonGrande(
                    if (ini == null) "Elegí una hora" else "${if (b.editando != null) "Mover" else "Agendar"} · ${diaCorto(fecha, hoy)} ${hhmm(ini)}",
                    habilitado = ini != null && nombre.text.isNotBlank(),
                ) {
                    val i2 = inicio ?: return@BotonGrande
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    acc.agendar(Interprete.capitalizar(nombre.text), fecha, i2, fin ?: i2.plusMinutes(acc.ajustes.duracion.toLong()), b.editando)
                    onCerrar()
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun Paso(n: String, txt: String, activo: Boolean, hecho: Boolean, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(vertical = 6.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (activo) C.Laton else if (hecho) C.LatonOscuro else C.Cuero2),
            contentAlignment = Alignment.Center,
        ) {
            if (hecho) Icon(Icons.Filled.Check, null, tint = C.Hueso, modifier = Modifier.size(14.dp))
            else Text(n, style = T.Chico.copy(color = if (activo) C.Tinta else C.HuesoTenue, fontWeight = FontWeight.Bold))
        }
        Text("  $txt", style = T.Chico.copy(color = if (activo) C.Hueso else C.HuesoTenue))
    }
}

/**
 * El peine: cada diente es un cuarto de hora. Las horas son dientes largos con número.
 * Rojo = ocupado, latón = lo que estás eligiendo. Se recorre con el pulgar.
 */
@Composable
private fun Peine(
    fecha: LocalDate, inicio: LocalTime?, fin: LocalTime?, abre: Int, cierra: Int, ignorar: Long?,
    onTocar: (LocalTime) -> Unit,
) {
    val delDia = Agenda.del(fecha).filter { it.id != ignorar }
    val desde = minOf(abre, inicio?.hour ?: abre)
    val hasta = maxOf(cierra, (fin?.hour ?: 0) + 1).coerceAtMost(24)
    val dientes = (desde * 4 until hasta * 4).map { LocalTime.of(it / 4, (it % 4) * 15) }
    val ahora = LocalDateTime.now()
    val lista = rememberLazyListState()

    LaunchedEffect(fecha) {
        val objetivo = inicio ?: if (fecha == ahora.toLocalDate()) ahora.toLocalTime() else LocalTime.of(desde, 0)
        val i = dientes.indexOfFirst { !it.isBefore(objetivo.withSecond(0).withNano(0).let { o -> o.minusMinutes((o.minute % 15).toLong()) }) }
        if (i > 3) lista.scrollToItem(i - 3)
    }

    LazyRow(
        state = lista,
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth().height(86.dp).clip(RoundedCornerShape(14.dp)).background(C.Tinta),
        contentPadding = PaddingValues(horizontal = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        items(dientes.size) { i ->
            val q = dientes[i]
            val qFin = q.plusMinutes(15)
            val elegido = inicio != null && fin != null && !q.isBefore(inicio) && q.isBefore(fin)
            val ocupado = delDia.any { val a = it.inicio.toLocalTime(); val z = it.fin.toLocalTime(); a < qFin && z > q }
            val pasado = LocalDateTime.of(fecha, q).isBefore(ahora.minusMinutes(10))
            val largo = when (q.minute) { 0 -> 50.dp; 30 -> 34.dp; else -> 24.dp }
            val color = when {
                elegido -> C.Laton
                ocupado -> C.Poste.copy(alpha = .75f)
                pasado -> C.Linea.copy(alpha = .5f)
                else -> C.HuesoTenue.copy(alpha = .55f)
            }
            Column(
                Modifier.width(24.dp).height(86.dp)
                    .clickable(enabled = !pasado, onClickLabel = "Elegir ${hhmm(q)}") { onTocar(q) }
                    .semantics { contentDescription = hhmm(q) + if (ocupado) ", ocupado" else "" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                if (q.minute == 0) Text("${q.hour}", style = T.Hora.copy(fontSize = 13.sp, color = if (elegido) C.Laton else C.HuesoTenue), textAlign = TextAlign.Center)
                Box(Modifier.padding(top = 4.dp, bottom = 10.dp).width(if (elegido) 8.dp else 5.dp).height(largo).clip(RoundedCornerShape(3.dp)).background(color))
            }
        }
    }
}

// ---------- DETALLE ----------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HojaDetalle(t: Turno, acc: Acciones, onCerrar: () -> Unit, onMover: () -> Unit) {
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nota by remember(t.id) { mutableStateOf(t.nota) }
    val historial = remember(t.id) { Agenda.turnos.value.filter { it.cliente.equals(t.cliente, true) }.sortedBy { it.inicio } }
    val cerrar = { acc.nota(t, nota); onCerrar() }

    ModalBottomSheet(
        onDismissRequest = cerrar, sheetState = estado, containerColor = C.Cuero, contentColor = C.Hueso,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(40.dp, 4.dp).clip(CircleShape).background(C.Linea)) },
    ) {
        Column(Modifier.padding(horizontal = 22.dp).navigationBarsPadding().imePadding()) {
            Text(t.cliente, style = T.Titulo, modifier = Modifier.padding(top = 10.dp))
            Text("${fechaLarga(t.fecha)} · ${hhmm(t.inicio)} – ${hhmm(t.fin)}", style = T.Chico.copy(fontSize = 15.sp))
            if (historial.size > 1) {
                val previas = historial.filter { it.inicio.isBefore(t.inicio) }
                Text(
                    "${historial.size} turnos en total" + (previas.lastOrNull()?.let { " · el anterior fue el ${it.fecha.dayOfMonth}/${it.fecha.monthValue}" } ?: ""),
                    style = T.Chico, modifier = Modifier.padding(top = 4.dp),
                )
            }

            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Accion(if (t.hecho) "Pendiente" else "Listo", if (t.hecho) Icons.Outlined.Undo else Icons.Filled.Check, C.Salvia, Modifier.weight(1f)) {
                    acc.alternarHecho(t); cerrar()
                }
                Accion("Mover", Icons.Outlined.Schedule, C.Laton, Modifier.weight(1f)) { acc.nota(t, nota); onMover() }
                Accion("Borrar", Icons.Outlined.DeleteOutline, C.Poste, Modifier.weight(1f)) { onCerrar(); acc.borrar(t) }
            }

            Etiqueta("¿Cuándo vuelve?")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 4, 6).forEach { s ->
                    Ficha(if (s == 1) "En 1 semana" else "En $s semanas", elegida = false) { acc.repetir(t, s); cerrar() }
                }
            }

            Etiqueta("Nota")
            BasicTextField(
                value = nota, onValueChange = { nota = it },
                textStyle = T.Cuerpo, cursorBrush = SolidColor(C.Laton),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Cuero2).padding(14.dp),
                decorationBox = { campo ->
                    Box { if (nota.isEmpty()) Text("Degradé, barba, número de máquina…", style = T.Cuerpo.copy(color = C.HuesoTenue)); campo() }
                },
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Accion(txt: String, icono: androidx.compose.ui.graphics.vector.ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(C.Cuero2).clickable(onClick = onClick).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icono, null, tint = color)
        Text(txt, style = T.Chico.copy(color = C.Hueso), modifier = Modifier.padding(top = 6.dp))
    }
}

// ---------- AJUSTES ----------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HojaAjustes(acc: Acciones, onCerrar: () -> Unit) {
    val a = acc.ajustes
    val ctx = acc.ctx
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var aviso by remember { mutableIntStateOf(a.avisoMin) }
    var voz by remember { mutableStateOf(a.voz) }
    var resumenOn by remember { mutableStateOf(a.resumenActivo) }
    var resumen by remember { mutableStateOf(a.resumen) }
    var dur by remember { mutableIntStateOf(a.duracion) }
    var abre by remember { mutableIntStateOf(a.abre) }
    var cierra by remember { mutableIntStateOf(a.cierra) }
    val cerrar = { Programador.reprogramarTodo(ctx); onCerrar() }

    ModalBottomSheet(
        onDismissRequest = cerrar, sheetState = estado, containerColor = C.Cuero, contentColor = C.Hueso,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(40.dp, 4.dp).clip(CircleShape).background(C.Linea)) },
    ) {
        Column(Modifier.padding(horizontal = 22.dp).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Text("Ajustes", style = T.Titulo, modifier = Modifier.padding(top = 6.dp))

            val sinNotif = !NotificationManagerCompat.from(ctx).areNotificationsEnabled()
            val sinExactas = !Programador.puedeExactas(ctx)
            if (sinNotif || sinExactas) {
                Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Poste.copy(alpha = .15f)).padding(14.dp)) {
                    Text("Para que los avisos lleguen a tiempo:", style = T.Cuerpo.copy(fontWeight = FontWeight.SemiBold))
                    if (sinNotif) Text("• Activar notificaciones", style = T.Cuerpo.copy(color = C.Laton), modifier = Modifier.padding(top = 8.dp).clickable {
                        ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                    if (sinExactas && Build.VERSION.SDK_INT >= 31) Text("• Permitir alarmas exactas", style = T.Cuerpo.copy(color = C.Laton), modifier = Modifier.padding(top = 8.dp).clickable {
                        ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                }
            }

            Etiqueta("Aviso antes del turno")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30, 60).forEach { m -> Ficha(if (m < 60) "$m min" else "1 hora", aviso == m) { aviso = m; a.avisoMin = m } }
            }

            Fila("Leer los avisos en voz alta", "Usa la voz del teléfono, sin internet") {
                Switch(voz, { voz = it; a.voz = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.Laton, checkedThumbColor = C.Tinta))
            }
            Text("Probar la voz", style = T.Chico.copy(color = C.Laton), modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                Voz.decir(ctx, "Recordatorio: en $aviso minutos tenés turno con Luciano, a las tres de la tarde.")
            }.padding(vertical = 6.dp))

            Fila("Resumen de la mañana", "Te dice en voz alta los turnos del día") {
                Switch(resumenOn, { resumenOn = it; a.resumenActivo = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.Laton, checkedThumbColor = C.Tinta))
            }
            if (resumenOn) Paso30("A las", hhmm(resumen),
                menos = { resumen = resumen.minusMinutes(30); a.resumen = resumen },
                mas = { resumen = resumen.plusMinutes(30); a.resumen = resumen })

            Etiqueta("Duración de un corte")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 20, 30, 45, 60).forEach { m -> Ficha("$m min", dur == m) { dur = m; a.duracion = m } }
            }

            Etiqueta("Jornada")
            Paso30("Abre", "%02d:00".format(abre), menos = { if (abre > 0) { abre--; a.abre = abre } }, mas = { if (abre < cierra - 1) { abre++; a.abre = abre } })
            Paso30("Cierra", "%02d:00".format(cierra), menos = { if (cierra > abre + 1) { cierra--; a.cierra = cierra } }, mas = { if (cierra < 24) { cierra++; a.cierra = cierra } })

            Etiqueta("Con la voz")
            Text(
                "• Tocá el micrófono y decí: “Luciano mañana a las 3”.\n" +
                    "• Mantené apretado el ícono de Navaja → “Por voz”.\n" +
                    "• En Ajustes rápidos (bajando la cortina) agregá el botón “Turno por voz”.\n" +
                    "• “Ok Google, abrí Turno por voz” abre la app ya escuchando.\n" +
                    "• Con el teléfono bloqueado: el botón de la cortina abre el dictado sin desbloquear. Solo se ve el turno que dictaste, nunca la agenda.\n" +
                    "• En teléfonos que todavía tienen Google Assistant: “Ok Google, agendá un turno con Luciano para mañana a las 3 en Navaja”.",
                style = T.Chico.copy(fontSize = 14.sp, lineHeight = 21.sp),
            )
            Text("Todo se guarda en este teléfono. La app no usa internet.", style = T.Chico, modifier = Modifier.padding(top = 18.dp, bottom = 28.dp))
        }
    }
}

@Composable
private fun Fila(titulo: String, sub: String, control: @Composable () -> Unit) {
    Row(Modifier.padding(top = 18.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = T.Cuerpo)
            Text(sub, style = T.Chico)
        }
        control()
    }
}

@Composable
private fun Paso30(etq: String, valor: String, menos: () -> Unit, mas: () -> Unit) {
    Row(Modifier.padding(top = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(etq, style = T.Cuerpo, modifier = Modifier.weight(1f))
        Boton("−", menos)
        Text(valor, style = T.Sub, modifier = Modifier.width(84.dp), textAlign = TextAlign.Center)
        Boton("+", mas)
    }
}

@Composable
private fun Boton(s: String, onClick: () -> Unit) =
    Box(Modifier.size(44.dp).clip(CircleShape).background(C.Cuero2).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(s, style = T.Sub.copy(color = C.Laton))
    }
