package com.navaja.turnos.ui

import android.content.Context
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.navaja.turnos.avisos.Habla
import com.navaja.turnos.avisos.Programador
import com.navaja.turnos.avisos.Voz
import com.navaja.turnos.datos.Agenda
import com.navaja.turnos.datos.Ajustes
import com.navaja.turnos.datos.Turno
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Todo lo que cambia la agenda pasa por acá: guarda, programa el aviso y ofrece deshacer. */
class Acciones(
    val ctx: Context,
    private val snack: SnackbarHostState,
    private val scope: CoroutineScope,
    val escuchar: () -> Unit,
) {
    val ajustes = Ajustes(ctx)

    fun agendar(cliente: String, fecha: LocalDate, inicio: LocalTime, fin: LocalTime, editando: Long? = null, hablar: Boolean = false): Turno {
        val finOk = if (fin.isAfter(inicio)) fin else minOf(inicio.plusMinutes(ajustes.duracion.toLong()).takeIf { it.isAfter(inicio) } ?: LocalTime.of(23, 59), LocalTime.of(23, 59))
        val viejo = editando?.let { Agenda.buscar(it) }
        val t = if (viejo != null) {
            val n = viejo.copy(cliente = cliente.trim(), inicio = LocalDateTime.of(fecha, inicio), fin = LocalDateTime.of(fecha, finOk), hecho = false)
            Agenda.guardar(n); n
        } else Agenda.nuevo(cliente, fecha, inicio, finOk)
        Programador.programar(ctx, t)
        if (hablar && ajustes.voz) Voz.decir(ctx, Habla.confirmacion(t))

        val msg = (if (viejo != null) "Movido: " else "Agendado: ") + "${t.cliente} · ${diaCorto(t.fecha)} ${hhmm(t.inicio)}"
        scope.launch {
            val r = snack.showSnackbar(msg, actionLabel = "Deshacer", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) {
                if (viejo != null) { Agenda.guardar(viejo); Programador.programar(ctx, viejo) }
                else { Agenda.borrar(t.id); Programador.cancelar(ctx, t.id) }
            }
        }
        return t
    }

    fun borrar(t: Turno) {
        Agenda.borrar(t.id)
        Programador.cancelar(ctx, t.id)
        scope.launch {
            val r = snack.showSnackbar("Turno de ${t.cliente} borrado", actionLabel = "Deshacer", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) { Agenda.guardar(t); Programador.programar(ctx, t) }
        }
    }

    fun alternarHecho(t: Turno) {
        val n = t.copy(hecho = !t.hecho)
        Agenda.guardar(n)
        if (n.hecho) Programador.cancelar(ctx, n.id) else Programador.programar(ctx, n)
    }

    fun nota(t: Turno, nota: String) {
        if (nota.trim() != t.nota) Agenda.guardar(t.copy(nota = nota.trim()))
    }

    /** "¿Cuándo vuelve?": mismo día de la semana y hora, dentro de N semanas. */
    fun repetir(t: Turno, semanas: Int) {
        val f = t.fecha.plusWeeks(semanas.toLong())
        agendar(t.cliente, f, t.inicio.toLocalTime(), t.fin.toLocalTime())
    }

    fun avisar(msg: String) { scope.launch { snack.showSnackbar(msg) } }
}
