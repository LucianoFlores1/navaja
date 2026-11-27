package com.navaja.turnos.voz

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class InterpreteTest {
    private val hoy = LocalDate.of(2026, 11, 27) // viernes

    private fun ok(frase: String, cliente: String?, fecha: LocalDate?, inicio: String?, fin: String? = null) {
        val p = Interprete.interpretar(frase, hoy)
        assertEquals(frase, Pedido(cliente, fecha, inicio?.let(LocalTime::parse), fin?.let(LocalTime::parse)), p)
    }

    @Test fun frasesTipicas() {
        ok("ok Google, agenda una cita o turno con Luciano para las 3 de la tarde de mañana", "Luciano", hoy.plusDays(1), "15:00")
        ok("turno con Juan Pérez pasado mañana a las 17:30", "Juan Pérez", hoy.plusDays(2), "17:30")
        ok("Mati el viernes de 10 a 11 y media", "Mati", LocalDate.of(2026, 12, 4), "10:00", "11:30")
        ok("el 5 de diciembre a las nueve con Carlos", "Carlos", LocalDate.of(2026, 12, 5), "09:00")
        ok("anotame a Nico hoy a las cuatro y cuarto", "Nico", hoy, "16:15")
        ok("con Pedro el lunes entre las 3 y las 5", "Pedro", LocalDate.of(2026, 11, 30), "15:00", "17:00")
        ok("Ramiro mañana 18hs", "Ramiro", hoy.plusDays(1), "18:00")
        ok("turno con Lucho el sábado a las 10 de la mañana", "Lucho", hoy.plusDays(1), "10:00")
        ok("con Tomás a las 9 menos cuarto", "Tomás", null, "08:45")
        ok("Agustín el 12 a las 2", "Agustín", LocalDate.of(2026, 12, 12), "14:00")
        ok("con Facu al mediodía", "Facu", null, "12:00")
        ok("nuevo turno con Ana María López el martes que viene a la una", "Ana María López", LocalDate.of(2026, 12, 1), "13:00")
        ok("Diego 3/12 a las 11", "Diego", LocalDate.of(2026, 12, 3), "11:00")
        ok("con Seba de 3 a 4", "Seba", null, "15:00", "16:00")
    }
}
