# Code Review Completo — Retro Car Dash

- **Fecha:** 2026-12-03
- **Revisor inicial:** Gemini 4 Neon (Antigravity) vía T3
- **Segunda revisión (arquitecto):** Claude Opus 5.5
- **Commit revisado:** `2aed7b4` (`main`)
- **Alcance:** `MainActivity.kt` (1.665 líneas), `app/build.gradle.kts`, `gradle/libs.versions.toml`, `AndroidManifest.xml`, `keepRules/rules.keep`, `themes.xml`, `AGENTS.md`, `README.md`, `docs/PROJECT_CONTEXT.md`, `docs/MASTER_PLAN.md`, `docs/IMPLEMENTATION_LOG.md`.
- **Nota metodológica:** Solo inspección estática (sin compilar ni ejecutar tests, siguiendo `AGENTS.md`). Lo que requiere validación en dispositivo o dependencias compiladas se marca explícitamente como *"a verificar"*.

## Resumen ejecutivo

La app tiene una base funcional sólida y decisiones de UX claras para la Samsung Galaxy Tab A11, pero el desarrollo iterativo por múltiples modelos dejó un monolito (`MapScreen` de ~960 líneas dentro de `MainActivity.kt` de 1.665 líneas) con bugs reales de navegación/estado, código muerto y duplicación de parches. Tras la primera auditoría (36 hallazgos) y la **segunda revisión por Claude Opus 5.5** (recalibración de severidades, correcciones de diagnóstico y 3 hallazgos nuevos), el total queda en **39 hallazgos** con severidad ajustada: **2 Alta**, **21 Media**, **16 Baja**.

Los 5 hallazgos más importantes (según impacto real manejando) son:
1. **`BUG-04` (Alta):** El TTS turn-by-turn corre un loop paralelo por distancia en línea recta contra todas las maniobras y colisiona claves por texto repetido; debe eliminarse y reutilizar `nextManeuverIndex`/`nextManeuverDistance` ya calculados, además de cancelar `fetchRoute` concurrente.
2. **`BUG-06` (Alta):** Fallo silencioso al elegir destino (sin red, sin fix GPS o error HTTP): cierra el buscador sin avisar nada, el problema más visible en el auto.
3. **`BUG-10` (Media):** Además de que el ETA se corre hacia adelante cada minuto, los minutos y km restantes nunca disminuyen durante el viaje; y una ruta sin maniobras oculta el botón cancelar.
4. **`BUG-07` (Media):** `isSearching` queda trabado en `true` si el usuario borra el texto por debajo de 2 caracteres mientras Photon responde.
5. **`BUG-01` (Media):** `AndroidView(update = ...)` contiene todo el setup de MapLibre (`getMapAsync`, `setStyle`, listeners); patrón frágil aunque hoy latente, conviene moverlo a inicialización única.

---

## Tabla de hallazgos

| ID | Sev. original | Sev. ajustada | Ubicación | Resumen |
|----|---------------|---------------|-----------|---------|
| `BUG-01` | Alta | Media | `MainActivity.kt:665-780` (`AndroidView.update`) | Setup de `setStyle` y listeners en `update` (patrón frágil, hoy latente) |
| `BUG-02` | Alta | Media | `MainActivity.kt:377-381, 600-616` | Doble llamada a `mapView.onDestroy()` al cerrar la app y listeners sin desregistrar |
| `BUG-03` | Alta | Baja | `MainActivity.kt:1392-1425` (`decodePolyline`) | Sin chequeo de límites `index < len`; Valhalla no trunca y ya se atrapa |
| `BUG-04` | Alta | Alta | `MainActivity.kt:405-447, 850-883` | Loop de voz paralelo incorrecto + colisión de claves TTS; fusionar con loop del panel |
| `BUG-05` | Media | Media | `MainActivity.kt:168-186` (`onCreate`) | Immersive fullscreen solo en `onCreate` *(a verificar en la tablet)* |
| `BUG-06` | Media | Alta | `MainActivity.kt:851-882, 1300-1389` | Fallo silencioso al elegir destino (sin red / sin fix GPS / HTTP ≠ 200), sin aviso ni `.use` |
| `BUG-07` | Media | Media | `MainActivity.kt:318-350` (`LaunchedEffect`) | `isSearching` queda trabado en `true` si el texto baja de 2 chars durante búsqueda |
| `BUG-08` | Media | Media | `MainActivity.kt:637-662` (`LaunchedEffect`) | No observa `mapLibreMapInstance` y usa `LineString` vacío al cancelar ruta |
| `BUG-09` | Media | Media | `MainActivity.kt:285-297` (`DisposableEffect`) | `tts.value` no se nulifica en `onDispose`; `setLanguage("es-AR")` sin fallback |
| `BUG-10` | Media | Media | `MainActivity.kt:931, 1002-1012` | ETA se corre, minutos y km restantes nunca disminuyen; ruta sin maniobras oculta X |
| `BUG-11` | Baja | Baja | `MainActivity.kt:396, 442, 528, 583, 1291, 1382, 1479` | `catch (e: Exception)` en corutinas atrapa `CancellationException` |
| `BUG-12` | Baja | Baja | `MainActivity.kt:1220, 1249-1251` (`searchPlaces`) | Filtro AR post-query con `limit=8` puede recortar todos los resultados |
| `NAV-01` | — *(nueva)* | Media | `MainActivity.kt:450-533` | Sin recálculo de ruta al desviarse; la ruta vieja sigue dibujada y guiando *(backlog)* |
| `INV-01` | Alta | Baja | `MainActivity.kt:1544` (`KeyboardKey`) | Usa `DashColors.DISPLAY_BG` directamente fuera de `DisplayBox` (formalismo sin impacto visual) |
| `INV-02` | Media | Media | `MainActivity.kt:9, 705-706, 891` | Colores inline (`DarkGray`, `#FFFFFF`, `#000000`) y colisión `android.graphics.Color` |
| `INV-03` | Media | Media | `MainActivity.kt:372, 443, 529, 923, 1292` | 5 llamadas `Log.e` sin guard `BuildConfig.DEBUG` |
| `INV-04` | Media | Media | `MainActivity.kt:1005, 1011, 1038, 1122, 1328` | `contentDescription` en inglés, `Locale.getDefault()` y `es-ES` sin documentar |
| `INV-05` | Baja | Baja | `AndroidManifest.xml:7`, `MainActivity.kt:1507-1510` | `ACCESS_COARSE_LOCATION` y `useDefaultLocationEngine(true)` vs "GPS único" *(a verificar)* |
| `INV-06` | Baja | Baja | `values*/themes.xml`, `MainActivity.kt:847-894` | Tema `DarkActionBar` con colores purple/teal en cold start; filas de resultados < 48dp |
| `PERF-01` | Alta | Baja | `MainActivity.kt:212-1172` (`MapScreen`) | Diagnóstico corregido: Compose no recompone por `currentSpeedKmh` no leído; queda limpiar código muerto |
| `PERF-02` | Media | Media | `MainActivity.kt:122-136, 685, 698, 1004, 1468, 1587` | Allocations en recomposición/loops (`SimpleDateFormat`, `DashTextStyles`, `rows`, keywords) |
| `PERF-03` | Media | Media | `MainActivity.kt:321, 554-598, 1459` | `User-Agent` de Nominatim incompleto *(se rechaza subir intervalo a 6 s / 60 m)* |
| `PERF-04` | Baja | Baja | `MainActivity.kt:300-598` | 5 polling loops en `Dispatchers.Main` (incluso sin ruta; fallback haversine en UI thread) |
| `PERF-05` | Baja | Baja | `MainActivity.kt:228, 234, 238, 1349-1360` | Estados calculados/retenidos sin uso (`currentSpeedKmh`, `destination`, `routeInstructions`) |
| `SIMP-01` | Media | Media | `MainActivity.kt:26, 63, 197, 206, 210, 228-238, 384-402, 1213` | Código, estados, parámetro `apiKey` de `searchPlaces` e imports muertos |
| `SIMP-02` | Media | Media | `MainActivity.kt:625-629, 742-770, 865-873, 1023-1168, 1175-1207, 1513-1531` | Lógica de cámara triplicada, bloque calle+volumen duplicado y reset de ruta incompleto |
| `SIMP-03` | Media | Media | `MainActivity.kt:212-1172` (`MapScreen`) | Composable único de ~960 líneas con demasiadas responsabilidades |
| `SIMP-04` | Baja | Baja | `MainActivity.kt:145-146, 792, 940, 1095` y otros | Magic numbers y constantes `BAR_HEIGHT_*_DP` declaradas pero no usadas en UI |
| `SIMP-05` | Baja | Baja | `MainActivity.kt:237, 251, 339, 1282, 1652-1654` | Nombres legacy (`showSearchSheet`), unidades mixtas, string mágico y params `Int` vs `Dp` |
| `UI-01` | — *(nueva)* | Baja | `MainActivity.kt:1429-1438` (`maneuverIcon`) | Vuelta en U/rotonda mapeados a `Refresh` y curvas leves a `Navigation`; usar íconos específicos |
| `LANG-01` | — *(nueva)* | Baja | `MainActivity.kt:1328` (`fetchRoute`) | Valhalla en `es-ES` genera `"Gire"` en vez de voseo (sin `es-AR` en Valhalla) *(backlog)* |
| `ARQ-01` | Media | Media | `MainActivity.kt` (completo) | Propuesta de modularización en paquetes `model/`, `net/`, `nav/`, `ui/` sin cambio funcional |
| `BUILD-01` | Alta | Baja | `app/build.gradle.kts:33-37, 58`, `keepRules/rules.keep` | Release sin R8/minify; hoy solo se usan builds debug (`Shift+F10`) *(postergado)* |
| `BUILD-02` | Media | Media | `app/build.gradle.kts:6-16, 30`, `MainActivity.kt:1310` | `STADIA_MAPS_API_KEY` en `BuildConfig`/query string y parser manual frágil de `local.properties` |
| `BUILD-03` | Media | Media | `app/build.gradle.kts:48-64`, `gradle/libs.versions.toml` | Deps sin uso (`appcompat`, `material`, `ui-tooling-preview`), catálogo parcial y versiones dispares |
| `BUILD-04` | Baja | Baja | `app/build.gradle.kts:26-27`, `AndroidManifest.xml:10`, `ExampleUnitTest.kt` | `versionName = "1.0"` desalineado, `allowBackup = true` y sin tests unitarios reales |
| `DOC-01` | Media | Media | `docs/PROJECT_CONTEXT.md:56, 61-86, 94` | Aún documenta `ColorCalibrationScreen`, `ModalBottomSheet`, `DashColors` parcial y `≈1500 líneas` |
| `DOC-02` | Media | Media | `AGENTS.md`, `docs/PROJECT_CONTEXT.md`, `docs/MASTER_PLAN.md` | Contradicciones sobre `ACCESS_COARSE_LOCATION`, `DISPLAY_BG` en `KeyboardKey`, `Locale` y umbral split |
| `DOC-03` | Baja | Baja | `README.md`, `docs/MASTER_PLAN.md` | No reflejan la estética BMW v0.2.1 ni el overlay full-width de búsqueda |

---

## 1. Bugs reales o probables

### BUG-01 — `AndroidView(update = ...)` reinicializa el mapa y acumula listeners en cada recomposición
- **Severidad:** Alta
- **Ubicación:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt` líneas 665–780 (`MapScreen`)
- **Descripción:** Todo el setup de MapLibre (`view.getMapAsync`, `mapLibreMap.setStyle(...)`, reposicionamiento de cámara a Santa Fe zoom 13, estilizado de capas, `addOnMoveListener`, `addOnMapClickListener` y `enableLocation`) está colocado dentro del bloque `update` de `AndroidView` en lugar de ejecutarse una sola vez en `factory` o en un `LaunchedEffect(mapView)`. En Jetpack Compose, `update` se re-ejecuta en **cada recomposición** donde cambien estados leídos por el scope o por el lambda (`hasLocationPermission`, `isChaseView`, `routeGeometry`, `mapLibreMapInstance`, etc.). Como `MapScreen` recompone cada 500 ms (ver `PERF-01`), esto provoca múltiples llamadas a `setStyle` (recargas visuales/saltos de cámara), registro acumulado de `OnMoveListener` y `OnMapClickListener` (memory leak y múltiples toggles de Chase/God por tap) y llamadas repetidas a `enableLocation`. Además, los callbacks capturan referencias *stale* de `routeGeometry` y `isChaseView`.
- **Propuesta de corrección:** Ejecutar `getMapAsync` y la configuración de estilo/listeners una sola vez (en `factory` o `LaunchedEffect(mapView)`), usando `rememberUpdatedState` para leer `routeGeometry.isNotEmpty()`, `hasLocationPermission` e `isChaseView` dentro de los listeners, y removiendo los listeners en `DisposableEffect.onDispose`.

### BUG-02 — Doble `mapView.onDestroy()` en el ciclo de vida y sin remoción de listeners de mapa
- **Severidad:** Alta
- **Ubicación:** `MainActivity.kt` líneas 377–381 y 600–616 (`MapScreen`, `DisposableEffect(lifecycleOwner)`)
- **Descripción:** `mapView.onDestroy()` se invoca tanto en `Lifecycle.Event.ON_DESTROY` (línea 607) como incondicionalmente en `onDispose` (línea 614). Al destruirse la Activity, Compose dispara `onDispose` además del evento `ON_DESTROY`, llamando `onDestroy()` dos veces sobre el mismo `MapView` (riesgo de crash o corrupción de recursos nativos OpenGL/MapLibre). Adicionalmente, los listeners registrados en `mapLibreMap` (`OnMoveListener`, `OnMapClickListener`) nunca se desregistran y el `LocationComponent` no se desactiva explícitamente en `onDispose` *(a verificar si `mapView.onStop()` detiene internamente el `LocationEngine` en MapLibre 11.13.1)*.
- **Propuesta de corrección:** Guardar una bandera `var isDestroyed = false` para garantizar que `mapView.onDestroy()` se llame a lo sumo una vez, y guardar referencias a `OnMoveListener` / `OnMapClickListener` para removerlos con `removeOnMoveListener` / `removeOnMapClickListener` en `onDispose`.

### BUG-03 — `decodePolyline` sin verificación de límites de cadena (`StringIndexOutOfBoundsException`)
- **Severidad:** Alta
- **Ubicación:** `MainActivity.kt` líneas 1392–1425 (`decodePolyline`)
- **Descripción:** Los dos bucles `do { b = encoded[index++].code - 63 ... } while (b >= 0x20)` (líneas 1403–1407 y 1413–1417) avanzan `index` sin verificar `index < len`. Si Valhalla devuelve una geometría truncada o corrupta, el decodificador lanza `StringIndexOutOfBoundsException`. Hoy la excepción cae en el `catch` vacío de `fetchRoute` y oculta el error, pero es un bug latente si `decodePolyline` se reutiliza.
- **Propuesta de corrección:** Comprobar `if (index >= len) break` antes de leer `encoded[index++]` en ambos bucles `do/while` y descartar el punto parcial si el string terminó abruptamente.

### BUG-04 — Fallas lógicas y condiciones de carrera en TTS turn-by-turn y `fetchRoute`
- **Severidad:** Alta *(se mantiene Alta en 2ª revisión)*
- **Ubicación:** `MainActivity.kt` líneas 405–447 (loop TTS) y 850–883 (handler de selección de destino)
- **Descripción:**
  1. **Dos loops paralelos para "próxima maniobra":** Hoy existen dos loops separados: el del panel (`450–533`, correcto, por índice de shape sobre la ruta) y el de voz (`405–447`, incorrecto, que calcula haversine en línea recta contra **todas** las `routeManeuvers` sin excluir `START_MANEUVER_TYPES` ni maniobras ya pasadas). En calles paralelas o rutas con retorno puede anunciar una maniobra ya superada o muy posterior. Además usa `TextToSpeech.QUEUE_FLUSH`.
  2. **Colisión de claves en `spokenManeuvers`:** Las claves se construyen como `"${maneuver.instruction}_250"` y `"${maneuver.instruction}_50"` (líneas 421–422). Si una ruta tiene dos maniobras con texto idéntico (ej. dos `"Gire a la derecha"`), la segunda nunca se anuncia.
  3. **Race condition en `fetchRoute`:** Al tocar un resultado (línea 854) se lanza una corutina sin cancelar una búsqueda de ruta previa. Dos taps rápidos o una cancelación mientras `fetchRoute` está en vuelo pueden aplicar una ruta obsoleta al volver de red.
- **Propuesta de corrección *(corregida en 2ª revisión)*:** **Eliminar** el loop de voz independiente y disparar el TTS usando directamente `nextManeuverIndex` y `nextManeuverDistance` ya calculados por el loop del panel, con umbrales `200..300 m` y `< 50 m` y claves en `spokenManeuvers` basadas en el índice de maniobra (`"${nextManeuverIndex}_250"`, `"${nextManeuverIndex}_50"`). Menos código y resuelve la causa raíz. Separar la cancelación del `Job` de `fetchRoute` junto con `BUG-06`.

### BUG-05 — Modo immersive fullscreen solo configurado en `onCreate` *(a verificar en la tablet)*
- **Severidad:** Media *(a verificar en la tablet)*
- **Ubicación:** `MainActivity.kt` líneas 168–186 (`MainActivity.onCreate`)
- **Descripción:** `WindowInsetsControllerCompat.hide(systemBars())` solo se llama una vez en `onCreate`. En Android 15 (Tab A11), al regresar de una Activity externa como `RecognizerIntent` (dictado por voz) o tras un swipe de bordes, el sistema suele restaurar la status bar o nav bar y no volver a ocultarlas automáticamente si no se reaplica en `onWindowFocusChanged(hasFocus = true)` *(a verificar comportamiento exacto en la Tab A11 con One UI / Android 15)*.
- **Propuesta de corrección:** Extraer `private fun applyImmersiveMode()` y llamarlo tanto en `onCreate` como en `onWindowFocusChanged(hasFocus: Boolean)` cuando `hasFocus == true` (solo implementar si se reproduce en la tablet).

### BUG-06 — Fallo silencioso al elegir destino (sin red, sin fix GPS o error HTTP) y `destination` inconsistente
- **Severidad:** Media → **Alta** *(subida en 2ª revisión)*
- **Ubicación:** `MainActivity.kt` líneas 851–882 y 1300–1389 (`fetchRoute`)
- **Descripción:**
  1. `fetchRoute` tiene `catch (e: Exception) { // Ignore }` (línea 1382) y descarta silenciosamente cualquier HTTP status != 200 (ej. 401 API key inválida/vacía, 429 rate limit, 400 sin ruta) así como la falta de red o la ausencia de fix GPS (`lastKnownLocation == null`). Si falla, el overlay de búsqueda ya se cerró (línea 851) y el usuario no recibe ningún aviso: en el auto es el fallo más visible y frustrante.
  2. `connection.outputStream.write(...)` (línea 1332) no cierra el stream explícitamente con `.use { ... }`.
  3. `destination = LatLng(...)` (línea 853) se asigna antes de confirmar que `fetchRoute` devolvió una ruta válida.
- **Propuesta de corrección:** Devolver un resultado explícito de error/éxito en `fetchRoute`, cerrar `outputStream` con `.use`, validar `apiKey.isNotBlank()`, guardar un `Job` cancelable para `fetchRoute`, loguear fallos en `BuildConfig.DEBUG` y mostrar un aviso breve en pantalla si falla el ruteo o si todavía no hay fix GPS.

### BUG-07 — `isSearching` queda trabado en `true` si se borra el texto durante una búsqueda
- **Severidad:** Media
- **Ubicación:** `MainActivity.kt` líneas 318–350 (`LaunchedEffect(searchQuery)`)
- **Descripción:** Cuando `searchQuery.length >= 2`, el efecto pone `isSearching = true` (línea 323) antes de llamar `searchPlaces(...)`. Si el usuario presiona backspace dejando `searchQuery.length < 2` mientras la petición HTTP está en curso, Compose cancela la corutina anterior (sin llegar a la línea 345 `isSearching = false`) y ejecuta la rama `else` (líneas 346–349), que **no** resetea `isSearching = false`. El `CircularProgressIndicator` queda girando indefinidamente hasta volver a escribir 2+ caracteres.
- **Propuesta de corrección:** Poner `isSearching = false` en un bloque `finally` dentro del `LaunchedEffect` y/o explícitamente en la rama `else`.

### BUG-08 — `LaunchedEffect(routeGeometry)` no observa `mapLibreMapInstance` y pasa `LineString` vacío al cancelar
- **Severidad:** Media
- **Ubicación:** `MainActivity.kt` líneas 637–662 (`LaunchedEffect(routeGeometry)`)
- **Descripción:**
  1. La clave del efecto es solo `routeGeometry`. Si `routeGeometry` cambia antes de que el mapa o su `style` estén cargados, la ruta no se dibuja cuando el estilo termina de cargar.
  2. Al cancelar una ruta (`routeGeometry = emptyList()`), se construye `LineString.fromLngLats(emptyList())` y se pasa a `source.setGeoJson(feature)`. Según la especificación GeoJSON RFC 7946, un `LineString` debe tener ≥2 posiciones; aunque MapLibre suele tolerarlo, conviene usar `FeatureCollection.fromFeatures(emptyArray())` para limpiar la capa.
- **Propuesta de corrección:** Agregar `mapLibreMapInstance` (y un flag `isStyleLoaded`) como claves del `LaunchedEffect`, y usar `FeatureCollection.fromFeatures(emptyArray())` cuando `routeGeometry.size < 2`.

### BUG-09 — `tts.value` no se nulifica en `onDispose` y `setLanguage("es-AR")` ignora fallo sin fallback
- **Severidad:** Media
- **Ubicación:** `MainActivity.kt` líneas 285–297 (`DisposableEffect(Unit)`)
- **Descripción:**
  1. En `onDispose` (líneas 293–296) se llama `ttsInstance?.stop()` y `ttsInstance?.shutdown()`, pero no se hace `tts.value = null`, dejando una referencia a un motor `TextToSpeech` ya cerrado.
  2. En la línea 289 (`ttsInstance?.language = Locale.forLanguageTag("es-AR")`) no se valida el código de retorno (`LANG_MISSING_DATA` / `LANG_NOT_SUPPORTED`). En una tablet sin Google Services (como la Tab A11), si el motor TTS instalado no tiene voz `es-AR`, las indicaciones pueden silenciarse o leerse en inglés.
- **Propuesta de corrección:** Agregar `tts.value = null` en `onDispose` y verificar el resultado de `setLanguage(Locale.forLanguageTag("es-AR"))` con fallback progresivo a `es-ES` y `es`.

### BUG-10 — ETA se desplaza hacia adelante, minutos/km restantes nunca disminuyen y ruta sin maniobras oculta botón cancelar
- **Severidad:** Media *(ampliado en 2ª revisión)*
- **Ubicación:** `MainActivity.kt` líneas 931 y 1002–1012 (`MapScreen`, bottom bar con ruta)
- **Descripción:**
  1. **ETA y contadores congelados:** `arrivalTimeMillis = System.currentTimeMillis() + routeDuration * 60 * 1000L` suma siempre la duración **total inicial** de la ruta a la hora actual, de modo que cada minuto el ETA se corre 1 minuto hacia el futuro. Además *(ampliación de 2ª revisión)*, `$routeDuration min` y `$routeDistance km` (línea 1011) muestran siempre los totales iniciales y **nunca disminuyen** a medida que el vehículo avanza por la ruta.
  2. **Ruta sin botón cancelar:** La condición de la línea 931 es `if (routeGeometry.isNotEmpty() && nextManeuverIndex < routeManeuvers.size)`. Si Valhalla devuelve una geometría dibujada pero `routeManeuvers` vacío, la ruta queda dibujada en el mapa mientras el bottom bar entra en la rama "sin ruta" (sin botón X para limpiarla).
- **Propuesta de corrección:** Calcular `routeEtaMillis` una vez al recibir la ruta y derivar minutos y km restantes sumando el tiempo y la longitud de las maniobras pendientes desde `nextManeuverIndex` (parseando `time` y `length` de cada maniobra de Valhalla), y desacoplar la visibilidad del panel de ruta activa (`routeGeometry.isNotEmpty()`) de la disponibilidad puntual de una maniobra.

### BUG-11 — `catch (e: Exception)` en corutinas captura `CancellationException`
- **Severidad:** Baja
- **Ubicación:** `MainActivity.kt` líneas 396, 442, 528, 583, 1291, 1382, 1479
- **Descripción:** Los bloques `try/catch (e: Exception)` dentro de los loops de `LaunchedEffect` y funciones `suspend` (`searchPlaces`, `fetchRoute`, `fetchCurrentStreet`) capturan `kotlinx.coroutines.CancellationException` como si fuera un error común, impidiendo la cancelación cooperativa inmediata (en particular durante llamadas de red o debounce rápido).
- **Propuesta de corrección:** Agregar `catch (e: CancellationException) { throw e }` antes de `catch (e: Exception)` en funciones `suspend` y loops de corutinas.

### BUG-12 — Filtro de Argentina post-query en `searchPlaces` con `limit=8` recorta resultados válidos
- **Severidad:** Baja
- **Ubicación:** `MainActivity.kt` líneas 1220 y 1249–1251 (`searchPlaces`)
- **Descripción:** Se piden solo `limit=8` resultados a Photon sin restricción geográfica de país/bbox y luego se filtran en cliente los que tengan `countrycode == "AR"` o `country == "Argentina"`. Si la búsqueda es genérica (o sin GPS fix aún para bias `lat/lon`), los 8 resultados pueden venir de Europa/otros países y el usuario recibe `"Sin resultados"` pese a existir la calle en Argentina. Además contradice parcialmente la meta de portabilidad a otros autos/países (`PROJECT_CONTEXT.md:9`).
- **Propuesta de corrección:** Subir `limit` (ej. `limit=15` o usar `bbox` de Argentina cuando corresponda) o priorizar resultados locales en vez de descartar antes de agotar el límite, documentando la regla de país si es intencional.

---

## 2. Violaciones de invariantes y reglas de seguridad (`AGENTS.md`)

### INV-01 — `KeyboardKey` usa `DashColors.DISPLAY_BG` directamente fuera de `DisplayBox`
- **Severidad:** Alta
- **Ubicación:** `MainActivity.kt` línea 1544 (`KeyboardKey`)
- **Descripción:** `AGENTS.md` (línea 31) establece como invariante estricto: *"Fondo de 'display' (datos): `DashColors.DISPLAY_BG` (`#4A0000`) — exclusivamente usado dentro del composable `DisplayBox { ... }` que envuelve cada dato de la UI. No inline este color en otros lugares."* Sin embargo, `KeyboardKey` aplica `.background(DashColors.DISPLAY_BG, RoundedCornerShape(6.dp))` directamente sin usar `DisplayBox`.
- **Propuesta de corrección:** Implementar `KeyboardKey` envolviendo el texto en `DisplayBox(cornerRadius = 6, horizontalPadding = 0, verticalPadding = 0, ...)` (manteniendo el mismo aspecto pixel-for-pixel) para restaurar el invariante sin cambiar la UI.

### INV-02 — Colores inline fuera de `DashColors` y colisión de imports de `Color`
- **Severidad:** Media
- **Ubicación:** `MainActivity.kt` líneas 9, 129, 134, 705–706, 793, 844, 891, 941, 1096, 1566, 1597
- **Descripción:**
  1. Línea 891 usa `androidx.compose.ui.graphics.Color.DarkGray` inline en `HorizontalDivider` (no existe en `DashColors`).
  2. Líneas 705–706 usan `Color.parseColor("#FFFFFF")` y `Color.parseColor("#000000")` inline para las etiquetas del mapa, en vez de constantes centralizadas en `DashColors` (ej. `MAP_LABEL_HEX`, `MAP_LABEL_HALO_HEX`).
  3. El import `android.graphics.Color` (línea 9) colisiona con `androidx.compose.ui.graphics.Color`, obligando a repetir el nombre completo `androidx.compose.ui.graphics.Color.Black` / `.White` / `.Gray` / `.DarkGray` en más de 10 lugares.
- **Propuesta de corrección:** Usar `import android.graphics.Color as AndroidColor`, importar `androidx.compose.ui.graphics.Color` para Compose y centralizar `DIVIDER`, `BACKGROUND`, `MAP_LABEL_HEX` y `MAP_LABEL_HALO_HEX` en `DashColors`.

### INV-03 — Llamadas `Log.e` sin guard `BuildConfig.DEBUG`
- **Severidad:** Media
- **Ubicación:** `MainActivity.kt` líneas 372, 443, 529, 923, 1292
- **Descripción:** `AGENTS.md` (línea 57) exige envolver los logs de debug con `if (BuildConfig.DEBUG)`. Aunque los `Log.d` en `searchPlaces` ya fueron envueltos en el commit `4cb7e54`, persisten 5 llamadas `Log.e("RetroCarDash", ..., e)` sin guard que en builds `release` imprimen mensajes y stack traces completos en Logcat (en línea 1292 la excepción de `URL`/`HttpURLConnection` puede exponer información de red/host).
- **Propuesta de corrección:** Envolver los logs verbosos/stack traces con `if (BuildConfig.DEBUG)` o crear un helper `DashLog.d` / `DashLog.e` centralizado que respete `BuildConfig.DEBUG`.

### INV-04 — Inconsistencias con el invariante de idioma `es-AR`
- **Severidad:** Media
- **Ubicación:** `MainActivity.kt` líneas 1005, 1011, 1038, 1122, 1328
- **Descripción:** `AGENTS.md` (línea 41) exige UI en español argentino (`es-AR`). Sin embargo:
  - Línea 1038: `contentDescription = "Cancel Route"` y línea 1122: `contentDescription = "Search Destination"` están en inglés (mezclados con `"Silenciar"`, `"Activar voz"`, `"Dictar por voz"`, `"Borrar"`).
  - Líneas 1005 y 1011 usan `Locale.getDefault()` para formato de hora y distancia en km (si la tablet está en inglés, cambia el separador decimal).
  - Línea 1328 envía `"language": "es-ES"` a Valhalla (aceptable porque Valhalla no tiene `es-AR`, pero debería documentarse como excepción conocida).
- **Propuesta de corrección:** Traducir ambos `contentDescription` a `"Cancelar ruta"` y `"Buscar destino"`, usar `Locale.forLanguageTag("es-AR")` como constante compartida `DASH_LOCALE` y documentar `es-ES` en Valhalla.

### INV-05 — Permiso `ACCESS_COARSE_LOCATION` y `useDefaultLocationEngine(true)` frente a "GPS como única fuente" *(a verificar)*
- **Severidad:** Baja
- **Ubicación:** `app/src/main/AndroidManifest.xml` línea 7 y `MainActivity.kt` líneas 1507–1510
- **Descripción:** `AGENTS.md` (línea 43) declara *"GPS como única fuente de ubicación: no WiFi localization, no cell tower. Solo `ACCESS_FINE_LOCATION`."* En el código, `AndroidManifest.xml` declara también `ACCESS_COARSE_LOCATION` (lo cual en Android 12+ suele declararse junto a FINE) y `enableLocation` usa `.useDefaultLocationEngine(true)` de MapLibre. Sin Google Play Services, el engine default de MapLibre recurre a `LocationManager`, que podría usar `NETWORK_PROVIDER` si hay WiFi activo *(a verificar en el código interno de `org.maplibre.gl:android-sdk:11.13.1`)*.
- **Propuesta de corrección:** Verificar en la tablet si `LocationComponent` está usando solo `GPS_PROVIDER`; si se requiere forzar GPS estricto, inyectar un `LocationEngine` configurado exclusivamente con `GPS_PROVIDER`, o actualizar el wording del invariante en `AGENTS.md`.

### INV-06 — Tema XML base puede flashear ActionBar/colores claros en cold start y filas de resultados < 48dp
- **Severidad:** Baja
- **Ubicación:** `app/src/main/res/values/themes.xml` líneas 3–15, `values-night/themes.xml` líneas 3–15 y `MainActivity.kt` líneas 847–894
- **Descripción:**
  1. Ambos `themes.xml` heredan de `Theme.MaterialComponents.DayNight.DarkActionBar` con colores de plantilla (`purple_500`, `purple_700`, `teal_200`) y sin `windowBackground` negro. Durante el arranque en frío (cold start), Android puede dibujar brevemente la barra de título o un fondo no negro antes del primer frame de Compose, rompiendo la estética negro sólido / immersive fullscreen.
  2. En la lista de resultados de búsqueda (`MainActivity.kt:884`), cada fila tiene `padding(vertical = 8.dp)` sobre texto `14sp` (~36–40dp de altura total), por debajo del mínimo de 48dp–64dp recomendado para operar manejando (`MASTER_PLAN.md:61`).
- **Propuesta de corrección:** Cambiar el tema base a un `NoActionBar` con `android:windowBackground = @android:color/black`, `android:statusBarColor = @android:color/black` y `android:navigationBarColor = @android:color/black`; dar `heightIn(min = 52.dp)` a cada ítem de resultado.

---

## 3. Rendimiento en Samsung Galaxy Tab A11 (4 GB RAM)

### PERF-01 — `MapScreen` monolítico y polling muerto de `currentSpeedKmh` *(diagnóstico corregido en 2ª revisión)*
- **Severidad:** Alta → **Baja** *(bajada en 2ª revisión)*
- **Ubicación:** `MainActivity.kt` líneas 212–1172 (`MapScreen`)
- **Descripción:** En la primera revisión se asumió que escribir `currentSpeedKmh` (líneas 228 y 393) y actualizar `nextManeuverDistance` (líneas 241 y 509–523) forzaba recomposiciones de todo `MapScreen` cada 500 ms. **Diagnóstico corregido (2ª revisión):** `currentSpeedKmh` se escribe pero **nunca se lee en composición**, y Jetpack Compose solo invalida scopes que leen el `State`; por su parte, `nextManeuverDistance` se lee dentro del lambda de `DisplayBox`, que es un scope chico. Sigue habiendo un `LaunchedEffect` ocioso escribiendo `currentSpeedKmh` cada 500 ms que conviene eliminar como código muerto.
- **Propuesta de corrección:** Eliminar el polling de `currentSpeedKmh` (junto con `SIMP-01` / `PERF-05`) y, durante el refactor de Fase 2, mantener acotados los scopes de lectura de estado.

### PERF-02 — Allocations repetidas durante recomposición y dentro de loops
- **Severidad:** Media
- **Ubicación:** `MainActivity.kt` líneas 122–136 (`DashTextStyles`), 685, 698 (`setStyle`), 1004–1006 (`SimpleDateFormat`), 1468 (`fetchCurrentStreet`), 1587–1614 (`CustomKeyboard`)
- **Descripción:**
  1. `SimpleDateFormat("HH:mm", Locale.getDefault())` (líneas 1004–1006) se instancia en cada recomposición del bottom bar con ruta (cada 500 ms).
  2. `DashTextStyles.accent(size)` / `.gray(size)` / `.white(size)` construye un nuevo `TextStyle` con `.copy(...)` en cada llamada dentro de cada recomposición (incluidas las 41 teclas del teclado).
  3. En `CustomKeyboard` (líneas 1587–1592), `val rows = listOf(...)` se re-aloca en cada recomposición y cada tecla crea una nueva lambda `{ onKeyPress(key) }`, impidiendo que Compose haga *skipping* de las teclas.
  4. En `setStyle` (líneas 685 y 698), `roadKeywords` y `labelKeywords` se crean en cada iteración del `for (layer in style.layers)` (decenas de capas).
  5. En `fetchCurrentStreet` (línea 1468), `listOf("road", ...)` se re-crea en cada request.
- **Propuesta de corrección:** Mover `rows`, `roadKeywords`, `labelKeywords` y `STREET_ADDRESS_FIELDS` a constantes `private val` top-level; cachear `SimpleDateFormat` con `remember` (o usar `java.time.LocalTime` / `DateTimeFormatter` dado `minSdk = 29`); cachear los `TextStyle` frecuentes en `DashTextStyles`.

### PERF-03 — `User-Agent` incompleto en Nominatim *(cambio de frecuencia rechazado en 2ª revisión)*
- **Severidad:** Media *(solo se mantiene `User-Agent`)*
- **Ubicación:** `MainActivity.kt` líneas 321 (`searchQuery` debounce), 554–598 (loop Nominatim) y 1459 (`User-Agent`)
- **Descripción:**
  1. **`User-Agent` de Nominatim:** La [política de uso de Nominatim](https://operations.osmfoundation.org/policies/nominatim/) exige un `User-Agent` identificable con URL o contacto (hoy es `"RetroCarDash/1.0 (personal-use)"` → riesgo de HTTP 403/429).
  2. **Frecuencia de Nominatim *(propuesta rechazada en 2ª revisión)*:** Hoy la app hace ≤1 req cada 3 s (y solo si avanzó >30 m, con backoff exponencial), lo cual está dentro del límite de 1 req/s de Nominatim. Llevarlo a 6 s / 60 m atrasaría la actualización del nombre de calle al doblar en ciudad.
- **Propuesta de corrección:** Actualizar únicamente el `User-Agent` a `"RetroCarDash/0.2 (+https://github.com/juancruzobaid/retro-car-dash)"` y mantener la frecuencia actual de Nominatim (`3 s` / `30 m`).

### PERF-04 — Cinco loops `LaunchedEffect` con polling continuo en `Dispatchers.Main`
- **Severidad:** Baja
- **Ubicación:** `MainActivity.kt` líneas 300–315, 384–402, 405–447, 450–533, 554–598
- **Descripción:** Hay 5 corutinas activas en paralelo haciendo polling sobre `lastKnownLocation`:
  - `initialChaseApplied` (500 ms hasta el primer fix)
  - `currentSpeedKmh` (500 ms perpetuo — estado muerto)
  - `TTS` (2.000 ms perpetuo, **incluso sin ruta activa**)
  - `nextManeuver` (500 ms perpetuo, **incluso sin ruta activa**)
  - `reverseGeocode` (3.000 ms+ perpetuo)
  Además, el loop de `nextManeuver` corre en `Dispatchers.Main`: cuando dispara el fallback de escaneo completo (`closestDist > 100.0`, línea 485) sobre una ruta larga (Santa Fe → Buenos Aires, miles de puntos), ejecuta miles de cálculos trigonométricos `haversineMeters` directamente en el hilo de UI.
- **Propuesta de corrección:** Condicionar los loops de `nextManeuver` y `TTS` a `LaunchedEffect(mapLibreMapInstance, routeGeometry)` (salir inmediatamente si `routeGeometry.isEmpty()`), y ejecutar el fallback pesado de búsqueda de índice en `withContext(Dispatchers.Default)` o con un único productor de ubicación compartido.

### PERF-05 — Estado duplicado/sin uso retenido en memoria
- **Severidad:** Baja
- **Ubicación:** `MainActivity.kt` líneas 228 (`currentSpeedKmh`), 234 (`destination`), 238 (`routeInstructions`), 1349–1360
- **Descripción:** `routeInstructions` duplica en memoria todos los strings de instrucciones que ya existen en `routeManeuvers.map { it.instruction }`, y `currentSpeedKmh` / `destination` se actualizan sin ningún lector.
- **Propuesta de corrección:** Eliminar los tres estados hasta que una feature real los consuma (ver `SIMP-01`).

---

## 4. Simplificación (código muerto, duplicación, legibilidad)

### SIMP-01 — Código, estados, parámetros e imports muertos heredados de versiones previas
- **Severidad:** Media
- **Ubicación:** `MainActivity.kt` líneas 26, 63, 197, 206, 210, 228, 234, 238, 384–402, 1213, 1349, 1360
- **Descripción:** Restos claros de iteraciones escritas por distintos modelos (v0.1 → Stadia Pelias → Photon → ModalBottomSheet → SearchOverlay):
  - `currentSpeedKmh` (línea 228) y todo el `LaunchedEffect` de polling de velocidad (líneas 384–402): nunca se muestra en UI.
  - `destination` (línea 234): se escribe en líneas 853 y 1024, nunca se lee.
  - `routeInstructions` (línea 238) y `RouteResult.instructions` (línea 206): se llenan en `fetchRoute`, nunca se leen.
  - `ManeuverPoint.distanceToNextMeters` (línea 197): se parsea en `fetchRoute`, nunca se lee.
  - `apiKey: String` en `searchPlaces(...)` (línea 1213): **parámetro sin uso** (residuo de Stadia Pelias antes de migrar a Photon).
  - Imports/anotaciones sin uso: `CircleShape` (línea 26), `import com.cpobaid.retrocardash.BuildConfig` (línea 63, mismo paquete) y `@OptIn(ExperimentalMaterial3Api::class)` (línea 210, residuo del `ModalBottomSheet` eliminado).
  - *Nota de verificación:* `ColorCalibrationScreen` ya fue eliminado en el commit `0bd7c92` y no existe en `MainActivity.kt` (pero sigue listado en `PROJECT_CONTEXT.md`, ver `DOC-01`).
- **Propuesta de corrección:** Eliminar todos los estados, parámetros, campos e imports sin uso en un commit dedicado de limpieza.

### SIMP-02 — Duplicación de lógica de cámara, barra inferior y reset de estado de ruta
- **Severidad:** Media
- **Ubicación:** `MainActivity.kt` líneas 625–629, 742–770, 865–873, 1023–1032, 1045–1084, 1130–1168, 1175–1207, 1513–1531
- **Descripción:**
  1. **Cámara Chase/God triplicada:** La construcción de `CameraPosition` (target desde `lastKnownLocation`, bearing condicional, zoom 18/16, tilt 60/0 y `animateCamera(..., 1000)`) está repetida con leves variaciones en `addOnMapClickListener` (745–769), `applyChaseView` (1182–1206) y `enableLocation` (1514–1530), además de una cuarta variante parcial con `moveCamera(zoomTo)` en `LaunchedEffect(hasLocationPermission)` (625–629).
  2. **Bloque calle + volumen duplicado con inconsistencia:** Las líneas 1045–1084 (bottom bar con ruta) y 1130–1168 (sin ruta) son casi idénticas, pero en la rama con ruta el `Text` tiene `textAlign = TextAlign.Center` (línea 1059) y en la rama sin ruta falta.
  3. **Reset de ruta incompleto:** Al cancelar ruta (líneas 1023–1032) se limpian 7 variables manualmente pero se olvidan `routeDistance = 0.0` y `routeDuration = 0`, que quedan con datos de la ruta anterior.
- **Propuesta de corrección:** Unificar la cámara en una función `applyCameraMode(map, context, isChaseView, hasRoute)`, extraer el composable `StreetAndVolumeRow(...)` y agrupar el estado de ruta en una data class `ActiveRouteState?` (cancelar ruta = asignar `null`, cero resets olvidados).

### SIMP-03 — Composable `MapScreen` monolítico (~960 líneas)
- **Severidad:** Media
- **Ubicación:** `MainActivity.kt` líneas 212–1172 (`MapScreen`)
- **Descripción:** Una sola función concentra ~20 estados `remember`, 2 `rememberLauncherForActivityResult`, 2 `DisposableEffect`, 9 `LaunchedEffect`, configuración completa del mapa, overlay de búsqueda, bottom bar con ruta y sin ruta. Esto dificulta detectar fugas de recomposición (`BUG-01`, `PERF-01`) y eleva el riesgo de regresión en cada cambio.
- **Propuesta de corrección:** Descomponer `MapScreen` en composables enfocados (ver propuesta en `ARQ-01`).

### SIMP-04 — Magic numbers repetidos y constantes declaradas sin usar en UI
- **Severidad:** Baja
- **Ubicación:** `MainActivity.kt` líneas 145–146 vs 792, 940, 1095; además 313, 321, 399, 424–432, 445, 466–467, 485, 531, 570, 594, 653, 676–677, 762–768, 1231–1232, 1317–1318, 1460–1461
- **Descripción:** Aunque ya existen `BAR_HEIGHT_NO_ROUTE_DP = 48` y `BAR_HEIGHT_WITH_ROUTE_DP = 96` (líneas 145–146), el layout vuelve a escribir `48.dp` (líneas 792 y 1095) y `96.dp` (línea 940) en lugar de usar las constantes. También se repiten literales sueltos: tag `"RetroCarDash"` (8 veces), zooms (`13.0`, `16.0`, `18.0`), tilt (`60.0`), timeouts (`5000`), coordenadas de Santa Fe (`-31.6333, -60.7000`), intervalos (`500L`, `2000L`, `3000L`), distancias (`30.0`, `50.0`, `100.0`, `200.0..300.0`).
- **Propuesta de corrección:** Reusar `BAR_HEIGHT_NO_ROUTE_DP.dp` / `BAR_HEIGHT_WITH_ROUTE_DP.dp` en la UI y centralizar constantes de red, navegación y cámara en sus módulos correspondientes.

### SIMP-05 — Nombres confusos, strings mágicos y unidades/tipos inconsistentes
- **Severidad:** Baja
- **Ubicación:** `MainActivity.kt` líneas 237, 251, 339, 1282, 1340–1341, 1539, 1561, 1652–1654
- **Descripción:**
  - `showSearchSheet` (línea 251) mantiene el nombre del viejo `ModalBottomSheet` aunque ahora es un overlay full-width (`showSearchOverlay`).
  - `routeDuration` (línea 237) está en minutos, `RouteResult.durationSeconds` (línea 205) en segundos y en `fetchRoute` las variables locales se llaman `length` y `time` sin unidad.
  - `"No features in response"` (líneas 339 y 1282) funciona como contrato por string mágico entre `searchPlaces` y `MapScreen`, y se usa incluso cuando sí hubo features pero fueron filtrados fuera de Argentina.
  - `DisplayBox` (líneas 1652–1654) y `KeyboardKey`/`KeyboardIconKey` reciben `Int` para paddings/tamaños en vez de `Dp`/`TextUnit`, apartándose de la convención estándar de Compose.
- **Propuesta de corrección:** Renombrar a `showSearchOverlay`, `routeDurationMinutes`, reemplazar el string mágico por un `SearchResponse` tipado (o lista vacía sin error cuando no hay resultados) y usar `Dp` donde corresponda.

---

## 5. Estructura y modularización

### ARQ-01 — Partición propuesta de `MainActivity.kt` (1.665 líneas) en paquetes sin cambiar comportamiento
- **Severidad:** Media
- **Ubicación:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt` (completo)
- **Descripción:** Aunque `PROJECT_CONTEXT.md` (línea 59) y `MASTER_PLAN.md` (línea 57) sugerían mantener un archivo único hasta ~2.500 líneas, el monolito actual ya mezcla 5 responsabilidades distintas (activity/immersive, red HTTP, algoritmos geográficos/navegación, controlador MapLibre y UI Compose) y un composable `MapScreen` de 960 líneas. Esta mezcla es la causa raíz de `BUG-01`, `PERF-01` y `SIMP-02`, y además impide escribir tests unitarios sobre lógica pura (`decodePolyline`, `haversineMeters`, sliding window) sin arrastrar imports de Android/Compose.
- **Propuesta de corrección:** Partir en pasos chicos e incrementales (ver Fase 2 de `docs/IMPROVEMENT_PLAN.md`), preservando exactamente el mismo comportamiento visible y preparando el repo para v0.3 (Favoritos), v0.4 (PMTiles) y v0.6 (OBD):

```text
app/src/main/java/com/cpobaid/retrocardash/
├── MainActivity.kt                  (~45 líneas: ComponentActivity, keep-screen-on, immersive, MapLibre init)
├── model/
│   └── NavigationModels.kt          (SearchResult, SearchResponse, ManeuverPoint, RouteResult, ActiveRouteState, constantes Valhalla)
├── net/
│   ├── HttpHelper.kt                (timeouts, disconnect en finally, re-throw CancellationException, User-Agent)
│   ├── PhotonGeocoder.kt            (searchPlaces)
│   ├── ValhallaRouter.kt            (fetchRoute, decodePolyline)
│   └── NominatimReverseGeocoder.kt  (fetchCurrentStreet)
├── nav/
│   ├── GeoUtils.kt                  (haversineMeters)
│   ├── ManeuverTracker.kt           (sliding window closestShapeIdx + próxima maniobra; 100% testeable con JUnit)
│   ├── VoiceGuidanceController.kt   (TextToSpeech lifecycle, fallback idioma, reglas 250m/50m por índice)
│   └── MapCameraController.kt       (computeMapPadding, applyCameraMode, enableLocation, configureMapStyle)
└── ui/
    ├── theme/
    │   └── DashTheme.kt             (DashColors, DashTextStyles, DisplayBox)
    ├── components/
    │   ├── ManeuverIcons.kt         (maneuverIcon)
    │   ├── CustomKeyboard.kt        (CustomKeyboard, KeyboardKey, KeyboardIconKey)
    │   ├── SearchOverlay.kt         (overlay full-width de búsqueda + resultados + teclado)
    │   └── BottomDashboardBar.kt    (ActiveRouteBar, IdleBottomBar, StreetAndVolumeRow)
    └── map/
        └── MapScreen.kt             (orquestador + MapViewContainer aislado)
```

---

## 6. Build y dependencias

### BUILD-01 — Build `release` sin R8/minificación, `keepRules/rules.keep` vacío y `material-icons-extended` sin recortar
- **Severidad:** Alta
- **Ubicación:** `app/build.gradle.kts` líneas 33–37 y 58; `app/src/main/keepRules/rules.keep` líneas 1–12
- **Descripción:** En `buildTypes.release`, `isMinifyEnabled = false` (y no está configurado `isShrinkResources = true`). El proyecto importa `androidx.compose.material:material-icons-extended` (línea 58), una librería de ~20–30 MB que contiene miles de iconos vectoriales aunque la app solo utiliza 13 (`Backspace`, `RecordVoiceOver`, `VolumeOff`, `VolumeUp`, `Close`, `Flag`, `Navigation`, `Refresh`, `Search`, `Straight`, `SwapHoriz`, `TurnLeft`, `TurnRight`). Sin R8 en release, el APK crece drásticamente y penaliza cold start y memoria DEX en la Tab A11 de 4 GB. Además, `app/src/main/keepRules/rules.keep` solo contiene el template comentado y no tiene reglas revisadas para release *(a verificar consumer ProGuard rules incluidas por MapLibre 11.13.1 al activar R8)*.
- **Propuesta de corrección:** En la fase de hardening release, habilitar `isMinifyEnabled = true` y `isShrinkResources = true` con `proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "src/main/keepRules/rules.keep")` (o validar el mecanismo `keepRules` de AGP 9), y probar el APK release en la Tab A11 verificando MapLibre, GeoJSON y Compose. Como alternativa o complemento para debug builds rápidos, evaluar reemplazar los 13 iconos por recursos vectoriales XML propios y quitar `material-icons-extended` *(opcional, respetar preferencia actual de Material Icons en `MASTER_PLAN.md:58`)*.

### BUILD-02 — Exposición de `STADIA_MAPS_API_KEY` en `BuildConfig`/query string y parsing manual frágil de `local.properties`
- **Severidad:** Media
- **Ubicación:** `app/build.gradle.kts` líneas 6–16, 30 y `MainActivity.kt` línea 1310
- **Descripción:**
  1. **Riesgo de la API key:** `BuildConfig.STADIA_MAPS_API_KEY` compila la clave en texto plano dentro del bytecode DEX del APK (trivialmente extraíble con `jadx`/`strings`), y `fetchRoute` la envía en el query string (`?api_key=$apiKey`), quedando expuesta en proxies o logs intermedios. Para uso privado en la tablet del autor es un riesgo acotado siempre que nunca se publiquen APKs compilados con la clave personal en GitHub Releases y se limiten cuotas/alertas en Stadia Maps.
  2. **Parsing frágil de `local.properties`:** Las líneas 9–15 parsean el archivo con `readLines().forEach { split("=", limit = 2) }` sin ignorar comentarios (`#`) ni procesar escapes estándar de `.properties`, y tampoco emiten advertencia si `stadiaApiKey` resulta vacío (lo que combinado con `BUG-06` produce un fallo silencioso en runtime).
- **Propuesta de corrección:** Reemplazar el parsing manual por `java.util.Properties().apply { localFile.inputStream().use(::load) }`, emitir un `logger.warn(...)` en Gradle si `STADIA_MAPS_API_KEY` está vacía, documentar en `README.md`/`AGENTS.md` no distribuir APKs con clave personal y evaluar migrar el envío de la key a header `Authorization` si Stadia Valhalla lo soporta *(a verificar en docs de Stadia Maps)* o eventualmente al servidor propio planeado.

### BUILD-03 — Dependencias sin uso, mezcla de catálogo TOML con strings hardcoded y versiones rezagadas
- **Severidad:** Media
- **Ubicación:** `app/build.gradle.kts` líneas 48–64 y `gradle/libs.versions.toml` líneas 1–30
- **Descripción:**
  1. **Dependencias potencialmente sin uso:**
     - `libs.androidx.appcompat` (`1.6.1`): `MainActivity` extiende `ComponentActivity`, no `AppCompatActivity` *(a verificar si `themes.xml` o MapLibre la requieren de forma directa)*.
     - `libs.material` (`com.google.android.material:material:1.10.0`): solo referenciada por el tema XML plantilla `Theme.MaterialComponents.DayNight.DarkActionBar`; al pasar a `android:Theme.Material.NoActionBar` (`INV-06`), dejaría de ser necesaria.
     - `libs.androidx.ui.tooling.preview`: no existe ningún `@Preview` en el código (y falta `debugImplementation(libs.androidx.ui.tooling)` si se quisieran previews).
  2. **Catálogo inconsistente:** 3 dependencias clave están hardcoded en `app/build.gradle.kts` líneas 58–60 (`material-icons-extended`, `lifecycle-runtime-compose:2.9.0`, `org.maplibre.gl:android-sdk:11.13.1`) en vez de centralizarse en `gradle/libs.versions.toml`.
  3. **Desfase de versiones:** `gradle/libs.versions.toml` combina `agp = "9.5.1"` y `compileSdk/targetSdk = 37` con `kotlin = "2.0.21"`, `composeBom = "2024.10.00"`, `coreKtx = "1.10.1"` y `activityCompose = "1.9.3"` *(a verificar en Android Studio si hay warnings de deprecación o incompatibilidad entre AGP 9.5.1, Compose BOM 2024.10.00 y `lifecycle-runtime-compose:2.9.0`)*.
- **Propuesta de corrección:** Mover las 3 dependencias hardcoded a `libs.versions.toml`, remover `material`/`appcompat`/`ui-tooling-preview` tras verificar en build que no son requeridas, y planificar una actualización controlada de `composeBom` y `coreKtx`.

### BUILD-04 — `versionName = "1.0"` desalineado, `allowBackup = true` y tests de plantilla sin cobertura
- **Severidad:** Baja
- **Ubicación:** `app/build.gradle.kts` líneas 26–27; `AndroidManifest.xml` línea 10; `app/src/test/.../ExampleUnitTest.kt`
- **Descripción:** `versionName = "1.0"` en `build.gradle.kts` no coincide con el versionado del roadmap (`v0.2` / `v0.2.1` en `MASTER_PLAN.md`). `android:allowBackup="true"` queda habilitado por defecto del template. Además, `ExampleUnitTest.kt` solo tiene el `2 + 2 == 4` de plantilla; no existen tests unitarios para `decodePolyline`, `haversineMeters` ni la lógica de `closestShapeIdx` / próxima maniobra.
- **Propuesta de corrección:** Alinear `versionName` (ej. `"0.2.1"`), evaluar `android:allowBackup="false"` si se almacenan datos locales en el futuro, y agregar tests JUnit puros al extraer `nav/` y `net/` (corridos por el usuario en Mac con `./gradlew test`).

---

## 7. Documentación desactualizada o contradictoria

### DOC-01 — `docs/PROJECT_CONTEXT.md` desactualizado respecto al código actual
- **Severidad:** Media
- **Ubicación:** `docs/PROJECT_CONTEXT.md` líneas 56, 61–86 y 94
- **Descripción:**
  - Línea 68 sigue listando `ColorCalibrationScreen` (eliminado en commit `0bd7c92`).
  - Línea 75 sigue mencionando `ModalBottomSheet` del buscador (reemplazado por overlay full-width en `2aed7b4`).
  - Línea 66 describe `DashColors` solo con `ACCENT` y `ACCENT_HEX`, omitiendo `DISPLAY_BG` y `BUTTON_ICON`.
  - La sección "Organización interna de `MainActivity.kt`" omite `DashTextStyles`, `DisplayBox`, `KeyboardIconKey`, `computeMapPadding`, `START_MANEUVER_TYPES` y `DESTINATION_MANEUVER_TYPES`.
  - Línea 56 indica `≈1500 líneas` cuando el archivo ya tiene `1.665` líneas.
  - Línea 94 documenta `remember { mutableSetOf(...) }` para colecciones no recomponibles, cuando `spokenManeuvers` fue migrado a `Collections.synchronizedSet(mutableSetOf())` en `4cb7e54`.
- **Propuesta de corrección:** Actualizar `docs/PROJECT_CONTEXT.md` cuando se ejecuten las fases 1 y 2 del plan de mejoras.

### DOC-02 — Contradicciones entre `AGENTS.md`, `PROJECT_CONTEXT.md`, `MASTER_PLAN.md` y el código
- **Severidad:** Media
- **Ubicación:** `AGENTS.md` líneas 31, 41, 43, 68; `PROJECT_CONTEXT.md` líneas 13, 59, 130; `MASTER_PLAN.md` línea 57
- **Descripción:**
  1. **Permisos GPS:** `AGENTS.md:43` afirma *"Solo `ACCESS_FINE_LOCATION`"*, pero `AGENTS.md:68`, `PROJECT_CONTEXT.md:130` y `AndroidManifest.xml:7` listan también `ACCESS_COARSE_LOCATION`.
  2. **Uso de `DISPLAY_BG`:** `AGENTS.md:31` prohíbe usar `DashColors.DISPLAY_BG` fuera de `DisplayBox`, pero `KeyboardKey` (`MainActivity.kt:1544`, commit `1bf8472`) lo usa directamente (`INV-01`).
  3. **API de `Locale`:** `AGENTS.md:41` indica `Locale("es", "AR")` (constructor deprecado), mientras el código ya usa `Locale.forLanguageTag("es-AR")`.
  4. **Criterio de modularización:** `PROJECT_CONTEXT.md:59` y `MASTER_PLAN.md:57` fijan el umbral de split en `~2500 líneas` o segunda pantalla real, criterio que quedó superado por la complejidad real de `MapScreen` (960 líneas, `BUG-01`, `PERF-01`).
- **Propuesta de corrección:** Alinear `AGENTS.md`, `PROJECT_CONTEXT.md` y `MASTER_PLAN.md` una vez resueltos `INV-01`, `INV-05` y la Fase 2 del plan de mejoras.

### DOC-03 — `README.md` y `docs/MASTER_PLAN.md` parcialmente desactualizados tras cambios v0.2.1
- **Severidad:** Baja
- **Ubicación:** `README.md` líneas 19, 39, 62; `docs/MASTER_PLAN.md` líneas 11–13, 34, 43–49
- **Descripción:**
  - `README.md` no refleja la estética BMW de v0.2.1 (displays `#4A0000`, botones blancos, street labels blancos, overlay full-width de búsqueda) y en línea 62 solo cita `Compile SDK 37` sin `Target SDK 37`.
  - `docs/MASTER_PLAN.md` mantiene `v0.2` como estado actual sin registrar las entregas de 2026-11-16 (estética BMW, teclado vector, search overlay), ni incluye en el backlog el edge case conocido del padding `48.dp` cuando se agregue edición de destino con ruta activa (`IMPLEMENTATION_LOG.md:20`).
- **Propuesta de corrección:** Actualizar `README.md` y el estado/backlog de `MASTER_PLAN.md` al cerrar v0.2.1.

---

## Segunda revisión (Claude Opus 5.5)

Revisión arquitectónica posterior sobre el informe original (36 hallazgos) para recalibrar severidades según impacto real manejando en la Tab A11, corregir diagnósticos y enfoques, y registrar 3 hallazgos nuevos.

### Ajustes de severidad y criterio

| ID | Cambio | Motivo |
|----|--------|--------|
| `BUG-06` | Media → **Alta** | Fallo silencioso al elegir destino (sin red o sin fix GPS) es el problema más visible en el auto. |
| `BUG-01` | Alta → **Media** | Patrón frágil pero latente: si `update` se re-ejecutara cada 500 ms el mapa saltaría a Santa Fe zoom 13 constantemente, y no ocurre (probable memoización del lambda). Igual se corrige. |
| `BUG-02` | Alta → **Media** | Solo ocurre al cerrar la app. |
| `PERF-01` | Alta → **Baja** | Diagnóstico corregido: `currentSpeedKmh` se escribe pero nunca se lee en composición, y Compose no recompone por estados no leídos; `nextManeuverDistance` se lee dentro del lambda de `DisplayBox` (scope chico). Se mantiene la eliminación de código muerto. |
| `BUG-03` | Alta → **Baja** | Valhalla no devuelve polylines truncadas y la excepción ya se atrapa. |
| `BUILD-01` | Alta → **Baja** | Solo se usan builds debug (`Shift+F10`); el tamaño del APK no importa en la tablet. |
| `INV-01` | Alta → **Baja** | Formalismo, sin impacto visual. |
| `BUG-04` | Se mantiene **Alta** | Con corrección de enfoque (ver abajo): eliminar el loop de voz independiente en vez de parcharlo. |
| `BUG-10` | Se mantiene **Media** | Ampliado: además del ETA que se corre hacia adelante, los minutos y km restantes nunca disminuyen durante el viaje. |
| `BUG-05` | Se mantiene **Media** | Queda *"a verificar en la tablet"* (no tocar hasta reproducir pérdida de immersive en One UI / Android 15). |
| `PERF-03` | Se mantiene **Media** *(acotado)* | **Se rechaza** la propuesta de llevar Nominatim a `6 s / 60 m`: hoy hace ≤1 req cada 3 s, dentro de la política de 1 req/s; hacerlo más lento atrasa el nombre de calle al doblar. Solo se mantiene mejorar el `User-Agent`. |
| Resto | Sin cambios | Conservan su severidad original. |

### Corrección de enfoque — `BUG-04` (TTS turn-by-turn)

En `MainActivity.kt` existen **dos loops** que calculan "la próxima maniobra":
1. El **loop del panel** (`450–533`): correcto, rastrea `closestShapeIdx` sobre la geometría de la ruta con sliding window y selecciona la maniobra siguiente con `beginShapeIndex > closestShapeIdx` excluyendo `START_MANEUVER_TYPES`.
2. El **loop de voz** (`405–447`): incorrecto, recorre todas las maniobras con haversine en línea recta y usa claves por texto de instrucción.

La solución correcta es **eliminar el loop de voz independiente** y que el TTS consuma directamente `nextManeuverIndex` y `nextManeuverDistance` ya calculados por el loop del panel (manteniendo umbrales `200–300 m` y `< 50 m`, con claves en `spokenManeuvers` por índice de maniobra). Resulta en menos código y ataca la causa raíz.

### Hallazgos nuevos

#### NAV-01 — Sin recálculo de ruta al desviarse
- **Severidad:** Media *(funcionalidad faltante → backlog, no Fase 0)*
- **Ubicación:** `MainActivity.kt` líneas 450–533 (`LaunchedEffect` de próxima maniobra)
- **Descripción:** Si el conductor se desvía del recorrido trazado (por ejemplo toma otra calle), el fallback de escaneo completo simplemente busca el punto más cercano de la geometría vieja: no existe detección de desvío ni recálculo automático contra Valhalla. La ruta vieja queda dibujada y guiando.
- **Propuesta de corrección:** Diseñar e implementar detección de off-route (distancia mínima sostenida a la polilínea) + recálculo automático con cooldown/límite de reintentos como feature de backlog.

#### UI-01 — Íconos genéricos en `maneuverIcon` para vuelta en U, rotondas y curvas leves
- **Severidad:** Baja
- **Ubicación:** `MainActivity.kt` líneas 1429–1438 (`maneuverIcon`)
- **Descripción:** `maneuverIcon` mapea vuelta en U y entrada/salida de rotonda (`12, 13, 26, 27`) a `Icons.Filled.Refresh` y curvas leves (`9, 16`) a `Icons.Filled.Navigation`, lo cual es impreciso y no coincide con lo documentado.
- **Propuesta de corrección:** Usar íconos específicos ya disponibles en `material-icons-extended`: `UTurnLeft` / `UTurnRight`, `RoundaboutLeft` / `RoundaboutRight`, `TurnSlightLeft` / `TurnSlightRight` *(nombres exactos a verificar en el build)*.

#### LANG-01 — Valhalla en `es-ES` genera `"Gire"` en lugar de voseo argentino
- **Severidad:** Baja *(backlog, no prioritario)*
- **Ubicación:** `MainActivity.kt` línea 1328 (`fetchRoute`, `"language": "es-ES"`)
- **Descripción:** Valhalla no soporta `es-AR`, por lo que al pedir `es-ES` las instrucciones mostradas y leídas usan formas como `"Gire"` en lugar de voseo (`"Girá"` / `"Doblá"`).
- **Propuesta de corrección:** Mantener `es-ES` por ahora; evaluar a futuro si conviene normalizar textos frecuentes o esperar soporte/servidor propio. No es prioritario.

