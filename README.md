# Navaja — agenda de turnos para barbería

App Android nativa (Kotlin + Jetpack Compose). **100 % offline**: no pide permiso de internet, no usa IA en la nube ni consume tokens. Los turnos se guardan en el teléfono.

## La experiencia

| Pieza | Qué hace |
|---|---|
| **La Tira** | El día es una tira vertical, como el asentador de cuero de la navaja. Cada turno ocupa su duración real. **Tocás un hueco libre y ya estás agendando a esa hora.** Deslizás a los costados para cambiar de día. |
| **Línea roja** | El rojo del poste de barbero marca "ahora" y el turno que está en el sillón. |
| **Próximo** | Arriba, siempre: "Próximo · Luciano en 25 min". |
| **El Peine** | Para elegir la hora, un peine horizontal: cada diente es un cuarto de hora y los largos son las horas. Rojo = ocupado. Un toque = inicio; otro toque más adelante = rango. |
| **2 pasos** | 1) ¿Quién? → los habituales aparecen primero, un toque. 2) ¿Cuándo? → día + diente del peine → *Agendar*. Un cliente habitual se agenda con 3 toques. |
| **Micrófono** | Botón principal en la zona del pulgar. Decís "Luciano mañana a las 3" y queda agendado. Si falta un dato, abre la hoja ya completada. |
| **Deshacer, no confirmar** | Nada de "¿Está seguro?": se guarda al instante y aparece *Deshacer*. |
| **¿Cuándo vuelve?** | Desde un turno: "En 3 semanas" crea el próximo corte, mismo día y hora. |

## Avisos

- **Notificación flotante** (heads-up) X minutos antes de cada turno (5/10/15/30/60, configurable).
- **Lectura en voz alta** con la voz del teléfono (TextToSpeech, funciona sin internet): *"Recordatorio: en 15 minutos tenés turno con Luciano, a las tres de la tarde."*
- **Resumen de la mañana** hablado: *"Buen día. Hoy tenés 4 turnos. Luciano a las diez de la mañana…"*
- Botón **Escuchar** en la notificación para repetirlo.
- Los avisos se reprograman solos si reiniciás el teléfono o cambia la hora.

## Voz y Google

El intérprete de frases está escrito a mano y corre en el teléfono (`voz/Interprete.kt`). Entiende cosas como:

- "agendá un turno con Luciano para las 3 de la tarde de mañana"
- "Mati el viernes de 10 a 11 y media"
- "con Pedro el lunes entre las 3 y las 5"
- "Ramiro pasado mañana 18hs", "Diego 3/12 a las 11", "con Facu al mediodía"

"A las 3" sin aclarar se toma como 15:00 (horario de barbería: de 1 a 7 es de tarde).

**Formas de agendar hablando:**

1. **Micrófono de la app** — usa el reconocedor de voz del teléfono en modo sin conexión.
2. **Ícono "Turno por voz"** — la app instala un segundo ícono que abre directamente escuchando. Decí **"Ok Google, abrí Turno por voz"** y después dictá el turno.
3. **Mantener apretado el ícono de Navaja → "Por voz"**.
4. **Ajustes rápidos** (bajando la cortina): agregá el botón "Turno por voz". **Funciona con el teléfono bloqueado**: la pantalla de dictado se abre encima del bloqueo y solo muestra el turno recién dictado (con *Deshacer*), nunca la agenda. Si falta un dato, la app lo pregunta en voz alta y vuelve a escuchar.
5. **App Actions de Google Assistant** — `res/xml/shortcuts.xml` declara la acción `AGENDAR_TURNO` con frases en español ("Ok Google, agendá un turno con Luciano para mañana a las 3 en Navaja"). Google la activa solo para apps publicadas en Play Store (alcanza con una prueba interna) y solo en teléfonos que todavía tienen Google Assistant.
6. **Deep link** `navaja://turno?q=Luciano mañana a las 3`, o compartir un texto a Navaja: sirve para Rutinas, Tasker, etc.

> **Importante (noviembre 2026):** Google está reemplazando Assistant por Gemini en casi todos los Android desde septiembre de 2026. Gemini todavía no ofrece a cualquier app una forma pública de recibir "agendá X con Y". Por eso la ruta que siempre funciona es la 2: "Ok Google, abrí Turno por voz" y dictar. Cuando Google abra *AppFunctions* para Gemini, la función `procesar()` de `MainActivity` ya está lista para conectarla.

## Cómo obtener el APK

### Opción A — sin instalar nada (GitHub compila por vos)
1. Creá un repositorio en github.com y subí todos estos archivos.
2. Pestaña **Actions** → se ejecuta *Compilar APK* solo (unos 5 min).
3. Entrá a la ejecución → **Artifacts** → descargá `Navaja-APK`, descomprimilo e instalá el `.apk` (permití "instalar apps desconocidas").

### Opción B — Android Studio
Abrí la carpeta → *Run* ▶ con el teléfono conectado, o `./gradlew assembleRelease`.

> El APK sale firmado con una clave de prueba. Si compilás en otra máquina, desinstalá la versión anterior antes de instalar la nueva. Para publicar en Play Store, configurá tu propia firma en `app/build.gradle.kts`.

## Primer uso (una sola vez)
1. Aceptá el permiso de **notificaciones**.
2. Para el **dictado sin internet**: Ajustes del teléfono → Google → *Voz* / *Reconocimiento de voz sin conexión* → descargá **Español (Argentina o Latinoamérica)**.
3. Para la **voz que lee los avisos**: Ajustes → Accesibilidad → *Salida de texto a voz* → motor de Google → instalá los datos de voz en español.
4. Algunas marcas (Xiaomi, Samsung, Huawei) cortan las alarmas para ahorrar batería: en Ajustes → Batería, poné Navaja en **"Sin restricciones"**.

## Código

```
app/src/main/java/com/navaja/turnos/
├── MainActivity.kt      entrada única: ícono, voz, Google, notificaciones, compartir
├── datos/Agenda.kt      turnos en JSON local, clientes por frecuencia, choques
├── datos/Ajustes.kt     preferencias
├── voz/Interprete.kt    lenguaje natural en español, offline
├── avisos/Avisos.kt     alarmas exactas, notificaciones flotantes, voz (TTS), reinicio, botón de Ajustes rápidos
└── ui/                  Tema, Pantalla (Tira, días, dock), Hojas (2 pasos, Peine, detalle, ajustes)
```

Pruebas del intérprete: `./gradlew test`.
