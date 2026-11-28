package com.navaja.turnos.avisos

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.navaja.turnos.MainActivity
import com.navaja.turnos.R
import com.navaja.turnos.datos.Agenda
import com.navaja.turnos.datos.Ajustes
import com.navaja.turnos.datos.Turno
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

const val CANAL_TURNOS = "turnos"
const val CANAL_RESUMEN = "resumen"
private const val RC_RESUMEN = 1

/** Frases naturales para la voz: 15:30 -> "las tres y media de la tarde". */
object Habla {
    fun hora(t: LocalTime): String {
        var h = t.hour
        var m = t.minute
        var menos = false
        if (m == 45) { h = (h + 1) % 24; menos = true; m = 0 }
        val h12 = when (val x = h % 12) { 0 -> 12; else -> x }
        val art = if (h12 == 1) "la una" else "las $h12"
        val min = when {
            menos -> " menos cuarto"
            m == 0 -> ""
            m == 15 -> " y cuarto"
            m == 30 -> " y media"
            else -> " y $m"
        }
        val periodo = when (h) {
            in 0..5 -> " de la madrugada"
            in 6..11 -> " de la mañana"
            12 -> " del mediodía"
            in 13..19 -> " de la tarde"
            else -> " de la noche"
        }
        return art + min + periodo
    }

    fun dia(d: LocalDate, hoy: LocalDate = LocalDate.now()): String = when (d) {
        hoy -> "hoy"
        hoy.plusDays(1) -> "mañana"
        hoy.plusDays(2) -> "pasado mañana"
        else -> {
            val nombres = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
            val meses = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto",
                "septiembre", "octubre", "noviembre", "diciembre")
            "el ${nombres[d.dayOfWeek.value - 1]} ${d.dayOfMonth} de ${meses[d.monthValue - 1]}"
        }
    }

    fun confirmacion(t: Turno): String =
        "Listo. Turno con ${t.cliente}, ${dia(t.fecha)} a ${hora(t.inicio.toLocalTime())}."

    fun aviso(t: Turno, faltan: Long): String {
        val cuando = when {
            faltan <= 1 -> "ahora"
            faltan < 60 -> "en $faltan minutos"
            else -> "hoy"
        }
        return "Recordatorio: $cuando tenés turno con ${t.cliente}, a ${hora(t.inicio.toLocalTime())}."
    }

    fun resumen(ts: List<Turno>): String = when (ts.size) {
        0 -> "Buen día. Hoy no tenés turnos agendados."
        else -> {
            val primeros = ts.take(4).joinToString(", ") { "${it.cliente} a ${hora(it.inicio.toLocalTime())}" }
            val resto = if (ts.size > 4) ", y ${ts.size - 4} más" else ""
            val n = if (ts.size == 1) "un turno" else "${ts.size} turnos"
            "Buen día. Hoy tenés $n. $primeros$resto."
        }
    }
}

/** Lector de voz del teléfono (TextToSpeech): funciona sin internet con las voces instaladas. */
object Voz {
    fun decir(ctx: Context, texto: String, alTerminar: () -> Unit = {}) {
        val app = ctx.applicationContext
        val main = Handler(Looper.getMainLooper())
        var tts: TextToSpeech? = null
        var terminado = false
        fun fin() {
            if (terminado) return
            terminado = true
            main.post { runCatching { tts?.shutdown() }; alTerminar() }
        }
        tts = TextToSpeech(app) { estado ->
            val motor = tts
            if (estado != TextToSpeech.SUCCESS || motor == null) fin() else hablarCon(motor, texto) { fin() }
        }
        main.postDelayed({ fin() }, 30_000)
    }

    private fun hablarCon(motor: TextToSpeech, texto: String, fin: () -> Unit) {
            val ar = Locale("es", "AR")
            val r = motor.setLanguage(ar)
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                val es = motor.setLanguage(Locale("es", "ES"))
                if (es == TextToSpeech.LANG_MISSING_DATA || es == TextToSpeech.LANG_NOT_SUPPORTED) motor.setLanguage(Locale("es"))
            }
            motor.setSpeechRate(1.0f)
            motor.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            motor.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) = fin()
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = fin()
            })
            motor.speak(texto, TextToSpeech.QUEUE_FLUSH, Bundle(), "navaja")
    }
}

object Programador {

    fun crearCanales(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val t = NotificationChannel(CANAL_TURNOS, "Avisos de turnos", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Aviso flotante antes de cada turno"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 120, 180)
        }
        val r = NotificationChannel(CANAL_RESUMEN, "Resumen del día", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Resumen hablado de los turnos de hoy"
        }
        nm.createNotificationChannel(t)
        nm.createNotificationChannel(r)
    }

    private fun pi(ctx: Context, tipo: String, id: Long, rc: Int): PendingIntent {
        val i = Intent(ctx, AvisoReceiver::class.java).putExtra("tipo", tipo).putExtra("id", id)
            .setAction("navaja.$tipo.$id")
        return PendingIntent.getBroadcast(ctx, rc, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun rc(id: Long) = ((id % 1_000_000_000L).toInt() + 10)

    private fun alarma(ctx: Context, cuando: LocalDateTime, p: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val ms = cuando.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exacta = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exacta) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p)
        }
    }

    fun programar(ctx: Context, t: Turno) {
        val aviso = t.inicio.minusMinutes(Ajustes(ctx).avisoMin.toLong())
        val ahora = LocalDateTime.now()
        val p = pi(ctx, "turno", t.id, rc(t.id))
        if (t.hecho || !t.inicio.isAfter(ahora)) { cancelarPi(ctx, p); return }
        alarma(ctx, if (aviso.isAfter(ahora)) aviso else ahora.plusSeconds(5), p)
    }

    fun cancelar(ctx: Context, id: Long) = cancelarPi(ctx, pi(ctx, "turno", id, rc(id)))

    private fun cancelarPi(ctx: Context, p: PendingIntent) =
        ctx.getSystemService(AlarmManager::class.java).cancel(p)

    fun programarResumen(ctx: Context) {
        val a = Ajustes(ctx)
        val p = pi(ctx, "resumen", 0, RC_RESUMEN)
        if (!a.resumenActivo) { cancelarPi(ctx, p); return }
        var cuando = LocalDate.now().atTime(a.resumen)
        if (!cuando.isAfter(LocalDateTime.now())) cuando = cuando.plusDays(1)
        alarma(ctx, cuando, p)
    }

    fun reprogramarTodo(ctx: Context) {
        Agenda.iniciar(ctx)
        val ahora = LocalDateTime.now()
        Agenda.turnos.value.filter { it.inicio.isAfter(ahora) }.forEach { programar(ctx, it) }
        programarResumen(ctx)
    }

    fun puedeExactas(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
}

object Notificador {
    private fun abrir(ctx: Context, fecha: LocalDate?): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("fecha", fecha?.toString())
        return PendingIntent.getActivity(ctx, fecha?.hashCode() ?: 0, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun escuchar(ctx: Context, texto: String, rc: Int): PendingIntent {
        val i = Intent(ctx, AvisoReceiver::class.java).putExtra("tipo", "hablar").putExtra("texto", texto)
            .setAction("navaja.hablar.$rc")
        return PendingIntent.getBroadcast(ctx, rc + 7, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun mostrar(ctx: Context, canal: String, idNotif: Int, titulo: String, texto: String, hablado: String, fecha: LocalDate?) {
        val n = NotificationCompat.Builder(ctx, canal)
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(0xFFD4A84B.toInt())
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(abrir(ctx, fecha))
            .addAction(R.drawable.ic_mic, "Escuchar", escuchar(ctx, hablado, idNotif))
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(idNotif, n)
        } catch (_: SecurityException) { /* sin permiso de notificaciones */ }
    }
}

class AvisoReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pendiente = goAsync()
        val main = Handler(Looper.getMainLooper())
        var cerrado = false
        val cerrar: () -> Unit = {
            if (!cerrado) { cerrado = true; runCatching { pendiente.finish() } }
        }
        // El sistema da ~10 s a un receptor; liberamos antes. La voz sigue si ya empezó.
        main.postDelayed({ cerrar() }, 9_000)

        Agenda.iniciar(ctx)
        val ajustes = Ajustes(ctx)
        var hablar: String? = null

        when (intent.getStringExtra("tipo")) {
            "turno" -> {
                val t = Agenda.buscar(intent.getLongExtra("id", -1))
                if (t != null && !t.hecho) {
                    val faltan = java.time.Duration.between(LocalDateTime.now(), t.inicio).toMinutes().coerceAtLeast(0)
                    val hhmm = "%02d:%02d".format(t.inicio.hour, t.inicio.minute)
                    val texto = if (faltan > 1) "En $faltan min · ${t.minutos} min de sillón" else "Es ahora · ${t.minutos} min de sillón"
                    hablar = Habla.aviso(t, faltan)
                    Notificador.mostrar(ctx, CANAL_TURNOS, (t.id % Int.MAX_VALUE).toInt(), "$hhmm · ${t.cliente}", texto, hablar, t.fecha)
                }
            }
            "resumen" -> {
                val hoy = Agenda.del(LocalDate.now()).filter { !it.hecho }
                Programador.programarResumen(ctx) // mañana otra vez
                if (hoy.isNotEmpty()) {
                    hablar = Habla.resumen(hoy)
                    val lista = hoy.joinToString("\n") { "%02d:%02d  %s".format(it.inicio.hour, it.inicio.minute, it.cliente) }
                    Notificador.mostrar(ctx, CANAL_RESUMEN, 1, "Hoy: ${hoy.size} turno${if (hoy.size == 1) "" else "s"}", lista, hablar, LocalDate.now())
                }
            }
            "hablar" -> hablar = intent.getStringExtra("texto")
        }

        val frase = hablar
        if (frase != null && (ajustes.voz || intent.getStringExtra("tipo") == "hablar")) {
            Voz.decir(ctx, frase) { cerrar() }
        } else cerrar()
    }
}

class ArranqueReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Programador.reprogramarTodo(ctx)
    }
}

/** Botón en los Ajustes rápidos: bajar la cortina → "Turno por voz". */
class TileVoz : TileService() {
    override fun onClick() {
        super.onClick()
        // La pantalla de dictado se muestra encima del bloqueo: no hace falta desbloquear.
        val i = Intent(this, com.navaja.turnos.DictadoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            val p = PendingIntent.getActivity(this, 99, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            startActivityAndCollapse(p)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}
