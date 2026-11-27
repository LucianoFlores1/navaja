package com.navaja.turnos.voz

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * Resultado de interpretar una frase hablada o escrita.
 * Cualquier campo puede venir vacío: la app completa lo que falte.
 */
data class Pedido(
    val cliente: String?,
    val fecha: LocalDate?,
    val inicio: LocalTime?,
    val fin: LocalTime?,
)

/**
 * Intérprete 100 % local (sin internet, sin IA, sin tokens) de frases en español rioplatense:
 *   "agendá un turno con Luciano para las 3 de la tarde de mañana"
 *   "Mati el viernes de 10 a 11 y media"
 *   "turno con Juan Pérez pasado mañana a las 17:30"
 *   "el 5 de diciembre a las nueve con Carlos"
 */
object Interprete {

    private data class Tok(val original: String, val n: String)
    private data class Hora(val desde: Int, val hasta: Int, val h: Int, val m: Int, val periodo: Boolean)

    private val numeros = mapOf(
        "un" to 1, "uno" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5,
        "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10, "once" to 11,
        "doce" to 12, "trece" to 13, "catorce" to 14, "quince" to 15, "dieciseis" to 16,
        "diecisiete" to 17, "dieciocho" to 18, "diecinueve" to 19, "veinte" to 20,
        "veintiuno" to 21, "veintidos" to 22, "veintitres" to 23, "veinticinco" to 25,
        "treinta" to 30, "cuarenta" to 40, "cuarenta y cinco" to 45,
    )

    private val meses = mapOf(
        "enero" to 1, "febrero" to 2, "marzo" to 3, "abril" to 4, "mayo" to 5, "junio" to 6,
        "julio" to 7, "agosto" to 8, "septiembre" to 9, "setiembre" to 9, "octubre" to 10,
        "noviembre" to 11, "diciembre" to 12,
    )

    private val dias = mapOf(
        "lunes" to DayOfWeek.MONDAY, "martes" to DayOfWeek.TUESDAY, "miercoles" to DayOfWeek.WEDNESDAY,
        "jueves" to DayOfWeek.THURSDAY, "viernes" to DayOfWeek.FRIDAY, "sabado" to DayOfWeek.SATURDAY,
        "domingo" to DayOfWeek.SUNDAY,
    )

    /** Palabras que nunca forman parte del nombre del cliente. */
    private val ruido = setOf(
        "ok", "okey", "hey", "oye", "google", "navaja", "agenda", "agendame", "agendar", "agendá", "agenda",
        "agendame", "anota", "anotame", "anotar", "reserva", "reservame", "reservar", "pone", "poneme",
        "poner", "crea", "crear", "nuevo", "nueva", "turno", "turnos", "cita", "citas", "un", "una", "con",
        "para", "a", "al", "las", "la", "el", "los", "de", "del", "en", "por", "favor", "y", "hoy", "manana",
        "pasado", "este", "esta", "proximo", "proxima", "que", "viene", "entre", "desde", "hasta", "hs",
        "horas", "hora", "tarde", "noche", "mediodia", "punto", "media", "cuarto", "menos", "me", "le", "lo",
        "corte", "cortar", "barba", "pelo", "agendalo", "agendala", "registra", "registrar", "registrame",
        "sobre", "tipo", "eh", "che", "dale", "porfa", "por favor",
    )

    private val cortaNombre = setOf(
        "para", "a", "al", "las", "la", "el", "de", "del", "en", "hoy", "manana", "pasado", "entre",
        "desde", "hasta", "y", "este", "esta", "proximo", "proxima", "por", "que",
    )

    fun normalizar(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    private fun tokenizar(texto: String): List<Tok> =
        texto.replace(Regex("[,;!¡¿?\"]"), " ")
            .replace(Regex("(\\d)\\s*(hs|h|pm|am)\\b", RegexOption.IGNORE_CASE), "$1 $2")
            .split(Regex("\\s+"))
            .map { it.trim('.', ' ') }
            .filter { it.isNotBlank() }
            .map { Tok(it, normalizar(it)) }

    private fun numero(t: String?): Int? = when {
        t == null -> null
        t.all { it.isDigit() } && t.length <= 2 -> t.toInt()
        else -> numeros[t]
    }

    fun interpretar(texto: String, hoy: LocalDate = LocalDate.now()): Pedido {
        val t = tokenizar(texto)
        val usado = BooleanArray(t.size)
        fun n(i: Int) = t.getOrNull(i)?.n

        // ---------- FECHA ----------
        var fecha: LocalDate? = null
        var i = 0
        while (i < t.size) {
            val w = t[i].n
            when {
                w == "hoy" -> { fecha = hoy; usado[i] = true }
                w == "pasado" && n(i + 1) == "manana" -> {
                    fecha = hoy.plusDays(2); usado[i] = true; usado[i + 1] = true; i++
                }
                w == "manana" && !(n(i - 1) == "la" && (n(i - 2) == "de" || n(i - 2) == "por")) -> {
                    fecha = hoy.plusDays(1); usado[i] = true
                }
                w in dias -> {
                    val objetivo = dias.getValue(w)
                    var d = (objetivo.value - hoy.dayOfWeek.value + 7) % 7
                    val esteDia = n(i - 1) == "este" || n(i - 1) == "hoy"
                    if (d == 0 && !esteDia) d = 7
                    if (n(i - 1) == "proximo" || n(i + 1) == "que" && n(i + 2) == "viene") {
                        if (d == 0) d = 7
                    }
                    fecha = hoy.plusDays(d.toLong()); usado[i] = true
                    if (n(i + 1) == "que" && n(i + 2) == "viene") { usado[i + 1] = true; usado[i + 2] = true }
                    // "el viernes 12" -> el número es el día
                    val num = numero(n(i + 1))
                    if (num != null && num in 1..31 && n(i + 2) != "y" && n(i + 2) != "hs") {
                        fecha = diaDelMes(num, null, hoy); usado[i + 1] = true
                    }
                }
                Regex("^(\\d{1,2})/(\\d{1,2})(/(\\d{2,4}))?$").matches(w) -> {
                    val g = Regex("^(\\d{1,2})/(\\d{1,2})(/(\\d{2,4}))?$").find(w)!!.groupValues
                    val d = g[1].toInt(); val m = g[2].toInt()
                    if (m in 1..12 && d in 1..31) {
                        var y = g[4].toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: hoy.year
                        var f = runCatching { LocalDate.of(y, m, d) }.getOrNull()
                        if (f != null && g[4].isEmpty() && f.isBefore(hoy)) { y++; f = runCatching { LocalDate.of(y, m, d) }.getOrNull() }
                        if (f != null) { fecha = f; usado[i] = true }
                    }
                }
                // "el 5", "el 5 de diciembre", "5 de diciembre"
                (w == "el" || n(i + 2)?.let { it in meses } == true && n(i + 1) == "de") -> {
                    val idx = if (w == "el") i + 1 else i
                    val num = numero(n(idx))
                    if (num != null && num in 1..31 && n(idx + 1) != "y") {
                        val mes = if (n(idx + 1) == "de" && n(idx + 2) in meses) meses[n(idx + 2)] else null
                        // Si es "el 5" sin mes y lo sigue "hs"/"de la tarde" es una hora, no un día
                        val pareceHora = mes == null && (n(idx + 1) in setOf("hs", "horas", "pm", "am") ||
                            (n(idx + 1) == "de" && n(idx + 2) == "la"))
                        if (!pareceHora) {
                            fecha = diaDelMes(num, mes, hoy)
                            if (w == "el") usado[i] = true
                            usado[idx] = true
                            if (mes != null) { usado[idx + 1] = true; usado[idx + 2] = true }
                            i = if (mes != null) idx + 2 else idx
                        }
                    }
                }
            }
            i++
        }

        // ---------- HORAS ----------
        val horas = mutableListOf<Hora>()
        i = 0
        while (i < t.size) {
            if (usado[i]) { i++; continue }
            val w = t[i].n
            var inicioIdx = -1
            var h: Int? = null
            var m = 0

            val hhmm = Regex("^(\\d{1,2})[:.](\\d{2})$").find(w)
            if (hhmm != null) {
                h = hhmm.groupValues[1].toInt(); m = hhmm.groupValues[2].toInt(); inicioIdx = i
            } else if (w == "mediodia") {
                h = 12; inicioIdx = i
            } else {
                val num = numero(w)
                if (num != null && num in 0..23) {
                    val prev = n(i - 1)
                    val next = n(i + 1)
                    val conPrefijo = prev in setOf("las", "la", "de", "desde", "entre", "hasta", "a", "tipo", "eso") ||
                        (prev == "y" && horas.isNotEmpty())
                    val conSufijo = next in setOf("hs", "h", "horas", "pm", "am") ||
                        (next == "de" && n(i + 2) == "la") || (next == "y" && n(i + 2) in setOf("media", "cuarto"))
                    val esDia = prev == "el" || (next == "de" && n(i + 2) in meses)
                    if (!esDia && (conPrefijo || conSufijo)) { h = num; inicioIdx = i }
                }
            }

            if (h == null) { i++; continue }
            var fin = inicioIdx
            var periodo = false

            // minutos: "y media", "y cuarto", "y 10", "menos cuarto", "en punto"
            val a = n(fin + 1)
            if (a == "y") {
                val b = n(fin + 2)
                val mins = when (b) { "media" -> 30; "cuarto" -> 15; else -> numero(b)?.takeIf { it in 1..59 } }
                if (mins != null && hhmm == null) {
                    // "cuarenta y cinco" dicho en dos palabras
                    var extra = 0
                    if (mins == 40 && n(fin + 3) == "y" && numero(n(fin + 4)) == 5) { extra = 5; fin += 2 }
                    m = mins + extra; fin += 2
                }
            } else if (a == "menos") {
                val b = n(fin + 2)
                val mins = when (b) { "cuarto" -> 15; else -> numero(b)?.takeIf { it in 1..30 } }
                if (mins != null) { h -= 1; if (h < 0) h = 23; m = 60 - mins; fin += 2 }
            } else if (a == "en" && n(fin + 2) == "punto") fin += 2

            // período: "de la mañana/tarde/noche", "del mediodía", "pm", "am", "hs"
            when {
                n(fin + 1) == "de" && n(fin + 2) == "la" && n(fin + 3) in setOf("manana", "tarde", "noche", "madrugada") -> {
                    val p = n(fin + 3)
                    if ((p == "tarde" || p == "noche") && h < 12) h += 12
                    if (p == "manana" && h == 12) h = 0
                    periodo = true; fin += 3
                }
                n(fin + 1) == "del" && n(fin + 2) == "mediodia" -> { periodo = true; fin += 2 }
                n(fin + 1) == "pm" -> { if (h < 12) h += 12; periodo = true; fin += 1 }
                n(fin + 1) == "am" -> { if (h == 12) h = 0; periodo = true; fin += 1 }
                n(fin + 1) in setOf("hs", "h", "horas") -> { periodo = h > 12 || h == 0; fin += 1 }
            }
            if (h > 12 || h == 0) periodo = true

            // incluir el prefijo ("a las", "de", "desde"...) como usado
            var desde = inicioIdx
            while (desde - 1 >= 0 && n(desde - 1) in setOf("las", "la", "a", "de", "desde", "entre", "hasta", "para", "tipo", "eso", "y")) {
                if (n(desde - 1) == "y" && horas.isEmpty()) break
                desde--
            }
            for (k in desde..fin) if (k in usado.indices) usado[k] = true
            horas += Hora(desde, fin, h, m.coerceIn(0, 59), periodo)
            i = fin + 1
        }

        // Horario típico de barbería: "a las 3" = 15:00, "a las 9" = 09:00
        fun ajustar(x: Hora): LocalTime {
            var h = x.h
            if (!x.periodo && h in 1..7) h += 12
            return LocalTime.of(h % 24, x.m)
        }

        var inicio = horas.getOrNull(0)?.let { ajustar(it) }
        var fin = horas.getOrNull(1)?.let { segunda ->
            var f = ajustar(segunda)
            if (inicio != null && !f.isAfter(inicio) && !segunda.periodo && f.hour < 12) f = f.plusHours(12)
            f
        }
        if (inicio != null && fin != null && !fin.isAfter(inicio)) fin = null

        // ---------- CLIENTE ----------
        var cliente: String? = null
        val idxCon = t.indices.firstOrNull { t[it].n == "con" && !usado[it] }
        if (idxCon != null) {
            val partes = mutableListOf<String>()
            var k = idxCon + 1
            while (k < t.size && partes.size < 3 && !usado[k] && t[k].n !in cortaNombre) {
                partes += t[k].original; k++
            }
            if (partes.isNotEmpty()) cliente = partes.joinToString(" ")
        }
        if (cliente == null) {
            // la racha más larga de palabras que no son ruido ni fecha/hora
            var mejor = emptyList<String>()
            var actual = mutableListOf<String>()
            for (k in t.indices) {
                val ok = !usado[k] && t[k].n !in ruido && numero(t[k].n) == null && t[k].n.any { it.isLetter() }
                if (ok) actual.add(t[k].original) else { if (actual.size > mejor.size) mejor = actual; actual = mutableListOf() }
            }
            if (actual.size > mejor.size) mejor = actual
            if (mejor.isNotEmpty()) cliente = mejor.take(3).joinToString(" ")
        }

        return Pedido(cliente?.let { capitalizar(it) }, fecha, inicio, fin)
    }

    private fun diaDelMes(dia: Int, mes: Int?, hoy: LocalDate): LocalDate? {
        if (mes != null) {
            var f = runCatching { LocalDate.of(hoy.year, mes, dia) }.getOrNull() ?: return null
            if (f.isBefore(hoy)) f = runCatching { LocalDate.of(hoy.year + 1, mes, dia) }.getOrNull() ?: return null
            return f
        }
        var base = hoy.withDayOfMonth(1)
        if (dia < hoy.dayOfMonth) base = base.plusMonths(1)
        repeat(3) {
            runCatching { return base.withDayOfMonth(dia) }
            base = base.plusMonths(1)
        }
        return null
    }

    fun capitalizar(s: String): String =
        s.trim().split(Regex("\\s+")).joinToString(" ") { p ->
            p.lowercase().replaceFirstChar { it.titlecase() }
        }
}
