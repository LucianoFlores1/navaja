package com.navaja.turnos.datos

import android.content.Context
import java.time.LocalTime

/** Preferencias del barbero. Todo local. */
class Ajustes(ctx: Context) {
    private val p = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    /** Minutos antes del turno en que suena el aviso. */
    var avisoMin: Int
        get() = p.getInt("aviso", 15)
        set(v) = p.edit().putInt("aviso", v).apply()

    /** Hora del resumen hablado de la mañana ("Hoy tenés 5 turnos..."). */
    var resumen: LocalTime
        get() = LocalTime.ofSecondOfDay(p.getInt("resumen", 8 * 3600 + 30 * 60).toLong())
        set(v) = p.edit().putInt("resumen", v.toSecondOfDay()).apply()

    var resumenActivo: Boolean
        get() = p.getBoolean("resumenActivo", true)
        set(v) = p.edit().putBoolean("resumenActivo", v).apply()

    /** Leer los avisos en voz alta. */
    var voz: Boolean
        get() = p.getBoolean("voz", true)
        set(v) = p.edit().putBoolean("voz", v).apply()

    /** Duración por defecto de un corte. */
    var duracion: Int
        get() = p.getInt("duracion", 30)
        set(v) = p.edit().putInt("duracion", v).apply()

    /** Jornada visible en el peine de horarios. */
    var abre: Int
        get() = p.getInt("abre", 9)
        set(v) = p.edit().putInt("abre", v).apply()

    var cierra: Int
        get() = p.getInt("cierra", 21)
        set(v) = p.edit().putInt("cierra", v).apply()
}
