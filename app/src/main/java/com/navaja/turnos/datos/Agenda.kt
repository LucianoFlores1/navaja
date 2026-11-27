package com.navaja.turnos.datos

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.Executors

data class Turno(
    val id: Long,
    val cliente: String,
    val inicio: LocalDateTime,
    val fin: LocalDateTime,
    val nota: String = "",
    val hecho: Boolean = false,
) {
    val fecha: LocalDate get() = inicio.toLocalDate()
    val minutos: Long get() = java.time.Duration.between(inicio, fin).toMinutes()
}

data class Cliente(val nombre: String, val visitas: Int, val ultima: LocalDateTime)

/**
 * Agenda local: todo vive en un archivo JSON dentro del teléfono.
 * Lectura en memoria (instantánea) y escritura atómica en segundo plano.
 */
object Agenda {
    private val zona: ZoneId get() = ZoneId.systemDefault()
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var archivo: File
    private val _turnos = MutableStateFlow<List<Turno>>(emptyList())
    val turnos: StateFlow<List<Turno>> = _turnos.asStateFlow()
    @Volatile private var listo = false

    @Synchronized
    fun iniciar(ctx: Context) {
        if (listo) return
        archivo = File(ctx.filesDir, "turnos.json")
        _turnos.value = leer()
        listo = true
    }

    fun del(dia: LocalDate): List<Turno> =
        _turnos.value.filter { it.fecha == dia }.sortedBy { it.inicio }

    fun buscar(id: Long): Turno? = _turnos.value.firstOrNull { it.id == id }

    /** Clientes ordenados por frecuencia y recencia: los habituales aparecen primero. */
    fun clientes(): List<Cliente> =
        _turnos.value.groupBy { it.cliente.trim().lowercase() }
            .map { (_, ts) ->
                val ultimo = ts.maxBy { it.inicio }
                Cliente(ultimo.cliente, ts.size, ultimo.inicio)
            }
            .sortedWith(compareByDescending<Cliente> { it.visitas }.thenByDescending { it.ultima })

    fun guardar(t: Turno) {
        val lista = _turnos.value.filterNot { it.id == t.id } + t
        _turnos.value = lista.sortedBy { it.inicio }
        persistir()
    }

    fun nuevo(cliente: String, fecha: LocalDate, inicio: LocalTime, fin: LocalTime, nota: String = ""): Turno {
        val t = Turno(
            id = System.currentTimeMillis(),
            cliente = cliente.trim(),
            inicio = LocalDateTime.of(fecha, inicio),
            fin = LocalDateTime.of(fecha, if (fin.isAfter(inicio)) fin else inicio.plusMinutes(30)),
            nota = nota,
        )
        guardar(t)
        return t
    }

    fun borrar(id: Long): Turno? {
        val t = buscar(id) ?: return null
        _turnos.value = _turnos.value.filterNot { it.id == id }
        persistir()
        return t
    }

    /** Turnos que se pisan con un horario dado (para avisar choques). */
    fun choques(fecha: LocalDate, inicio: LocalTime, fin: LocalTime, ignorar: Long? = null): List<Turno> {
        val a = LocalDateTime.of(fecha, inicio)
        val b = LocalDateTime.of(fecha, fin)
        return _turnos.value.filter { it.id != ignorar && it.inicio < b && it.fin > a }
    }

    private fun persistir() {
        val copia = _turnos.value
        io.execute {
            val arr = JSONArray()
            copia.forEach { t ->
                arr.put(JSONObject().apply {
                    put("id", t.id)
                    put("cliente", t.cliente)
                    put("inicio", t.inicio.atZone(zona).toInstant().toEpochMilli())
                    put("fin", t.fin.atZone(zona).toInstant().toEpochMilli())
                    put("nota", t.nota)
                    put("hecho", t.hecho)
                })
            }
            val tmp = File(archivo.parentFile, "turnos.json.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(archivo)) { archivo.delete(); tmp.renameTo(archivo) }
        }
    }

    private fun leer(): List<Turno> = runCatching {
        if (!archivo.exists()) return emptyList()
        val arr = JSONArray(archivo.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Turno(
                id = o.getLong("id"),
                cliente = o.getString("cliente"),
                inicio = LocalDateTime.ofInstant(Instant.ofEpochMilli(o.getLong("inicio")), zona),
                fin = LocalDateTime.ofInstant(Instant.ofEpochMilli(o.getLong("fin")), zona),
                nota = o.optString("nota", ""),
                hecho = o.optBoolean("hecho", false),
            )
        }.sortedBy { it.inicio }
    }.getOrDefault(emptyList())
}
