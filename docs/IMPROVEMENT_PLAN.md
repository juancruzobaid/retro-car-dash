# Plan de Implementación de Mejoras — Retro Car Dash

- **Origen:** [CODE_REVIEW_2026-12-03.md](CODE_REVIEW_2026-12-03.md) (auditoría inicial de Gemini 4 Neon vía T3, commit `2aed7b4`).
- **Segunda revisión:** **Plan revisado y reordenado por Claude Opus 5.5 (arquitecto del proyecto)** — tareas más chicas, priorizadas por impacto real manejando en la Tab A11, descartando cambios riesgosos sin beneficio en builds debug.
- **Principio de ejecución:** **1 tarea = 1 hallazgo o grupo mínimo = 1 commit atómico = 1 verificación con `Shift+F10` en la Samsung Galaxy Tab A11.**
- **Decisiones bloqueadas respetadas:** Se mantienen intactos MapLibre 11.13.1, Photon by Komoot, Stadia Maps Valhalla, Nominatim OSM (frecuencia actual `3 s / 30 m`), color `#E60000`, displays `#4A0000` (`DisplayBox`), botones blancos sin fondo, teclado custom in-app, Chase View 80-20%, Material Icons vectoriales, landscape fijo y cero dependencias de Google Play Services.

---

## Fase 0 — Bugs que se sienten manejando

> Objetivo: resolver primero los fallos que afectan directamente la conducción real en el auto, en commits chicos e independientes.

### F0-1 — Fusionar voz turn-by-turn con el loop de próxima maniobra
- **Hallazgos:** `BUG-04` *(enfoque corregido: eliminar el loop de voz independiente)*
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Eliminar por completo el `LaunchedEffect` de voz independiente que recorría todas las maniobras por haversine en línea recta.
  - Disparar el TTS consumiendo directamente `nextManeuverIndex` y `nextManeuverDistance` ya calculados por el loop del panel, respetando los umbrales `200..300 m` y `< 50 m`.
  - Cambiar las claves de `spokenManeuvers` para usar el índice de maniobra (`"${nextManeuverIndex}_250"`, `"${nextManeuverIndex}_50"`) y evitar colisiones en giros con texto repetido.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Trazar una ruta con varios giros repetidos (ej. dos "Gire a la derecha"), avanzar o simular desplazamiento y comprobar que la voz anuncia únicamente la maniobra que muestra el panel (a ~250 m y <50 m), sin anunciar maniobras pasadas ni repetir. Confirmar que el botón mute (`🔊`) corta el audio al instante.

### F0-2 — Aviso en pantalla si falla el ruteo o no hay fix GPS + `Job` cancelable de `fetchRoute`
- **Hallazgos:** `BUG-06`, `BUG-04` *(race condition de `fetchRoute`)*
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Guardar un `Job` cancelable (`routeFetchJob`) para `fetchRoute`: cancelarlo antes de lanzar un nuevo pedido y al cancelar la ruta activa con `X`.
  - Cerrar `connection.outputStream` con `.use`, validar `apiKey.isNotBlank()`, devolver un resultado explícito de éxito/error y loguear fallos bajo `if (BuildConfig.DEBUG)`.
  - Si no hay fix GPS (`lastKnownLocation == null`) o `fetchRoute` falla (sin red, timeout, HTTP ≠ 200), mostrar un aviso breve en pantalla (estilo coherente con la UI) en lugar de cerrar el buscador en silencio.
  - Asignar `destination` (o descartarlo luego en `F1-1`) recién cuando la ruta vuelva válida.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** 1) Desactivar WiFi/hotspot y elegir un destino → debe aparecer aviso breve de error sin quedar colgado. 2) Probar sin fix GPS → debe avisar que falta GPS. 3) Con red y GPS, tocar dos destinos seguidos rápido → debe aplicarse solo el último.

### F0-3 — Destrabar `isSearching` al borrar texto por debajo de 2 caracteres
- **Hallazgos:** `BUG-07`
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - En `LaunchedEffect(searchQuery)`, garantizar `isSearching = false` en un bloque `finally` y/o en la rama `else` (`searchQuery.length < 2`).
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Abrir el buscador, escribir 3–4 letras y apretar backspace rápido mientras el spinner está girando: el indicador de búsqueda debe desaparecer de inmediato al quedar menos de 2 caracteres.

### F0-4 — ETA fijo al recibir ruta, minutos/km restantes dinámicos y botón cancelar siempre disponible
- **Hallazgos:** `BUG-10` *(ampliado en 2ª revisión)*
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Parsear `time` y `length` de cada maniobra de Valhalla en `ManeuverPoint`.
  - Calcular `routeEtaMillis` una sola vez al recibir la ruta (en lugar de sumar la duración total inicial a `System.currentTimeMillis()` en cada recomposición).
  - Calcular los minutos y km restantes sumando el tiempo y la longitud de las maniobras pendientes a partir de `nextManeuverIndex` para que disminuyan a medida que se avanza.
  - Mostrar la barra de ruta activa (incluido el botón `X` de cancelar) siempre que `routeGeometry.isNotEmpty()`, con fallback seguro si `routeManeuvers` viniera vacío.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Trazar una ruta, esperar 2 minutos quieto y confirmar que la hora de llegada (ETA) no se corre hacia adelante; al avanzar por las maniobras, verificar que los minutos y km restantes van bajando y que el botón `X` cancela la ruta limpiamente.

### F0-5 — Setup único de `MapView` fuera de `AndroidView.update` y `onDestroy()` único
- **Hallazgos:** `BUG-01`, `BUG-02`
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Mover `getMapAsync`, `setStyle`, configuración de capas, `addOnMoveListener`, `addOnMapClickListener` y `enableLocation` fuera de `AndroidView.update` hacia una inicialización única (`LaunchedEffect(mapView)` o `factory`), leyendo estados mutables (`routeGeometry.isNotEmpty()`, `hasLocationPermission`, `isChaseView`) con `rememberUpdatedState`.
  - Guardar referencias a `OnMoveListener` / `OnMapClickListener` para removerlos en `DisposableEffect.onDispose`.
  - Proteger `mapView.onDestroy()` con una bandera `var isMapDestroyed = false` para garantizar que no se llame dos veces entre `ON_DESTROY` y `onDispose`.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Abrir la app, esperar fix GPS, tocar el mapa 5 veces seguidas (Chase ↔ God debe alternar exactamente 1 vez por tap sin saltos a Santa Fe), abrir/cerrar búsqueda y cerrar la app por completo revisando Logcat sin crashes de MapLibre/OpenGL.

---

## Fase 1 — Invariantes, fixes chicos y limpieza

> Objetivo: limpiar código muerto y duplicación, cumplir todos los invariantes de `AGENTS.md` y cerrar bugs chicos en commits acotados antes de dividir `MainActivity.kt`.

### F1-1 — Eliminar código muerto, estados sin uso y polling de velocidad
- **Hallazgos:** `SIMP-01`, `PERF-05`, `PERF-01` *(limpieza de código muerto)*
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Eliminar `currentSpeedKmh` y su `LaunchedEffect` de polling cada 500 ms.
  - Eliminar `destination` (si no se consume), `routeInstructions` / `RouteResult.instructions`, `ManeuverPoint.distanceToNextMeters` (si quedó sin uso tras `F0-4`), el parámetro `apiKey` sin uso en `searchPlaces`, `@OptIn(ExperimentalMaterial3Api::class)` y el import `CircleShape`.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** App inicia, busca destino y navega de forma idéntica, sin cambios visuales ni funcionales.

### F1-2 — Unificar lógica de cámara, barra calle+volumen y limpieza de constantes/nombres
- **Hallazgos:** `SIMP-02`, `SIMP-04`, `SIMP-05`
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Unificar la configuración de cámara Chase/God en un helper `applyCameraMode(map, context, isChaseView, hasRoute)`.
  - Extraer `StreetAndVolumeRow` para eliminar el bloque calle+volumen duplicado entre barra con ruta y sin ruta (unificando `textAlign = TextAlign.Center`).
  - Agrupar el estado de ruta en `ActiveRouteState?` para que cancelar ruta sea asignar `null` sin olvidar resets.
  - Reusar `BAR_HEIGHT_NO_ROUTE_DP.dp` / `BAR_HEIGHT_WITH_ROUTE_DP.dp`, renombrar `showSearchSheet` → `showSearchOverlay` y reemplazar el string mágico `"No features in response"`.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Trazar ruta, alternar Chase/God con tap en el mapa, silenciar/activar volumen, cancelar con `X` y confirmar que el panel vuelve limpio a 48dp.

### F1-3 — Cumplir invariantes de colores, `DisplayBox`, logs `BuildConfig.DEBUG` e idioma `es-AR`
- **Hallazgos:** `INV-01`, `INV-02`, `INV-03`, `INV-04`
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Envolver el contenido de `KeyboardKey` en `DisplayBox(cornerRadius = 6, horizontalPadding = 0, verticalPadding = 0)` para que `DashColors.DISPLAY_BG` viva solo dentro de `DisplayBox`.
  - Cambiar `import android.graphics.Color` a `import android.graphics.Color as AndroidColor`, importar `androidx.compose.ui.graphics.Color` y centralizar `DIVIDER`, `BACKGROUND`, `MAP_LABEL_HEX` y `MAP_LABEL_HALO_HEX` en `DashColors`.
  - Envolver las 5 llamadas `Log.e` bajo `if (BuildConfig.DEBUG)`.
  - Traducir `"Cancel Route"` → `"Cancelar ruta"` y `"Search Destination"` → `"Buscar destino"`, y usar `Locale.forLanguageTag("es-AR")` compartido para formato de hora/km.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Aspecto pixel-for-pixel igual: teclado `#4A0000` / `#E60000`, etiquetas de calles blancas con halo negro, ruta `#E60000`, textos de barra formateados en `es-AR`.

### F1-4 — Tema XML negro sólido en cold start y altura táctil de resultados de búsqueda
- **Hallazgos:** `INV-06`
- **Archivos:** `app/src/main/res/values/themes.xml`, `app/src/main/res/values-night/themes.xml`, `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Cambiar el tema base en ambos `themes.xml` a `NoActionBar` con `android:windowBackground = @android:color/black`, `statusBarColor` y `navigationBarColor` negros.
  - Dar `heightIn(min = 52.dp)` con centrado vertical a cada fila del `LazyColumn` de resultados.
- **Riesgo de build:** Bajo *(verificar en Android Studio que el parent del tema resuelva sin errores de atributo)*
- **Verificación manual en la tablet (`Shift+F10`):** Cerrar completamente la app desde Recents y volver a abrirla: arranque negro puro sin flash violeta ni ActionBar; en búsqueda, filas cómodas al tacto.

### F1-5 — Dibujo robusto de capa de ruta y chequeo de límites en `decodePolyline`
- **Hallazgos:** `BUG-08`, `BUG-03`
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Agregar `mapLibreMapInstance` (y estado de estilo cargado) como keys de `LaunchedEffect(routeGeometry, ...)` y limpiar la capa con `FeatureCollection.fromFeatures(emptyArray())` cuando `routeGeometry.size < 2`.
  - Agregar guard `if (index >= len) break` en ambos loops `do/while` de `decodePolyline`.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Trazar una ruta, confirmar que la línea roja `#E60000` se dibuja correctamente y que al presionar `X` desaparece por completo sin errores en Logcat.

### F1-6 — Nulificar `tts.value` en `onDispose` y agregar fallback de idioma TTS
- **Hallazgos:** `BUG-09`
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Asignar `tts.value = null` en `onDispose` tras `stop()`/`shutdown()`.
  - Verificar el retorno de `setLanguage(Locale.forLanguageTag("es-AR"))` y aplicar fallback progresivo `es-AR` → `es-ES` → `es` si falta el paquete de voz.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Confirmar que el TTS habla en español en la Tab A11 sin Google Services y que cerrar/reabrir la app no deja errores de motor TTS cerrado.

### F1-7 — Re-lanzar `CancellationException` en corutinas y ampliar `limit` de Photon
- **Hallazgos:** `BUG-11`, `BUG-12`
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Agregar `catch (e: CancellationException) { throw e }` antes de `catch (e: Exception)` en funciones `suspend` y loops `LaunchedEffect`.
  - Subir `limit=8` a `limit=15` en `searchPlaces` para evitar que el filtro de Argentina recorte resultados válidos.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Buscar calles genéricas (ej. "san martin", "zuviria") con y sin GPS fix reciente, verificando resultados argentinos consistentes y tipeo fluido sin errores en Logcat.

### F1-8 — Íconos específicos de maniobra en `maneuverIcon`
- **Hallazgos:** `UI-01`
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Reemplazar `Icons.Filled.Refresh` para vuelta en U y rotondas (`12, 13, 26, 27`) por `UTurnLeft` / `UTurnRight` y `RoundaboutLeft` / `RoundaboutRight`, y `Icons.Filled.Navigation` para curvas leves (`9, 16`) por `TurnSlightRight` / `TurnSlightLeft` de `material-icons-extended`.
  - **Nota:** los nombres exactos de los íconos (`Icons.Filled.*` vs `Icons.AutoMirrored.Filled.*`) quedan **a verificar en el build** en Android Studio.
- **Riesgo de build:** Medio *(posible `Unresolved reference` si algún ícono difiere de paquete o nombre en Compose BOM 2024.10.00; se detecta inmediatamente al compilar)*
- **Verificación manual en la tablet (`Shift+F10`):** Trazar una ruta que pase por rotonda o giro leve (ej. av. Alem / rotonda en Santa Fe) y confirmar que el ícono coincide con la maniobra.

### F1-9 — Mejorar `User-Agent` de Nominatim
- **Hallazgos:** `PERF-03` *(solo `User-Agent`; se mantiene frecuencia `3 s / 30 m`)*
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Actualizar el header `User-Agent` en `fetchCurrentStreet` a `"RetroCarDash/0.2 (+https://github.com/juancruzobaid/retro-car-dash)"` sin modificar el intervalo de `3 s` ni el umbral de `30 m`.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Confirmar que `"Por {calle}"` sigue respondiendo normalmente con HTTP 200 al moverse.

---

## Fase 2 — Refactor estructural de `MainActivity.kt` (5 pasos)

> Objetivo: dividir el monolito en paquetes limpios (`model/`, `net/`, `nav/`, `ui/`) **sin cambiar comportamiento**. Cada paso es un commit independiente, compilable y verificable con `Shift+F10`.

### F2-1 — Extraer `model/` y `ui/theme/`
- **Hallazgos:** `ARQ-01` (paso 1/5)
- **Archivos:**
  - `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/model/NavigationModels.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/ui/theme/DashTheme.kt` *(nuevo)*
- **Qué hacer:** Mover `SearchResult`, `SearchResponse`, `ManeuverPoint`, `RouteResult`, `ActiveRouteState` y constantes Valhalla a `model/NavigationModels.kt`; mover `DashColors`, `DashTextStyles` y `DisplayBox` a `ui/theme/DashTheme.kt`.
- **Riesgo de build:** Bajo *(movimiento puro + imports)*
- **Verificación manual en la tablet (`Shift+F10`):** Compila e inicia exactamente igual; colores y tipografía sin cambios.

### F2-2 — Extraer capa de red `net/` (Photon, Valhalla, Nominatim)
- **Hallazgos:** `ARQ-01` (paso 2/5)
- **Archivos:**
  - `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/net/PhotonGeocoder.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/net/ValhallaRouter.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/net/NominatimReverseGeocoder.kt` *(nuevo)*
- **Qué hacer:** Extraer `searchPlaces`, `fetchRoute` + `decodePolyline`, y `fetchCurrentStreet`, compartiendo constantes de timeout y `disconnect()` en `finally`.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Probar en vivo las 3 APIs: calle actual ("Por ..."), búsqueda en Photon y ruteo en Valhalla.

### F2-3 — Extraer lógica de navegación y cámara `nav/` *(tests unitarios OPCIONALES)*
- **Hallazgos:** `ARQ-01` (paso 3/5), `BUILD-04` *(tests unitarios — **OPCIONAL**)*
- **Archivos:**
  - `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/nav/GeoUtils.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/nav/ManeuverTracker.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/nav/MapCameraController.kt` *(nuevo)*
  - *(Opcional)* `app/src/test/java/com/cpobaid/retrocardash/NavigationLogicTest.kt` *(nuevo)*
- **Qué hacer:** Mover `haversineMeters` a `GeoUtils.kt`, la lógica pura del sliding window + próxima maniobra a `ManeuverTracker.kt`, y `computeMapPadding` / `applyCameraMode` / `enableLocation` / estilizado MapLibre a `MapCameraController.kt`. **Opcional:** agregar tests JUnit para `decodePolyline`, `haversineMeters` y `ManeuverTracker`.
- **Riesgo de build:** Medio *(verificar firmas de MapLibre y visibilidad)*
- **Verificación manual en la tablet (`Shift+F10`):** Verificar Chase/God View, padding 80-20%, seguimiento de maniobras y voz. *(Si se agregaron los tests opcionales, correr `./gradlew test` en la Mac).*

### F2-4 — Extraer componentes de UI `ui/components/`
- **Hallazgos:** `ARQ-01` (paso 4/5), `SIMP-03`
- **Archivos:**
  - `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/ManeuverIcons.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/CustomKeyboard.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/SearchOverlay.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/BottomDashboardBar.kt` *(nuevo)*
- **Qué hacer:** Extraer `maneuverIcon`, `CustomKeyboard`/`KeyboardKey`/`KeyboardIconKey`, `SearchOverlay` y el bottom bar (`ActiveRouteBar`, `IdleBottomBar`, `StreetAndVolumeRow`) como composables stateless.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Recorrer todos los flujos UI: abrir teclado, escribir, dictar por voz, elegir destino, ver barra 96dp, mutear voz, cancelar ruta y volver a barra 48dp.

### F2-5 — Extraer `ui/map/MapScreen.kt`, dejar `MainActivity.kt` minimalista y alinear docs
- **Hallazgos:** `ARQ-01` (paso 5/5), `DOC-01`, `DOC-02`, `DOC-03`
- **Archivos:**
  - `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/ui/map/MapScreen.kt` *(nuevo)*
  - `AGENTS.md`, `README.md`, `docs/PROJECT_CONTEXT.md`, `docs/MASTER_PLAN.md`
- **Qué hacer:** Mover `MapScreen` a `ui/map/MapScreen.kt` (dejando `MainActivity.kt` en ~45 líneas). Actualizar `PROJECT_CONTEXT.md`, `AGENTS.md`, `MASTER_PLAN.md` y `README.md` reflejando la estructura real, estética BMW, overlay de búsqueda y `Locale.forLanguageTag("es-AR")`.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Prueba end-to-end completa en la tablet (arranque, GPS fix, Chase/God, calle actual, búsqueda, ruta, TTS, cancelación).

---

## Fase 3 — Rendimiento en Tab A11

> Objetivo: reducir allocations en recomposición/loops y evitar trabajo innecesario en el hilo principal cuando no hay ruta activa.

### F3-1 — Cachear allocations en recomposición y loops
- **Hallazgos:** `PERF-02`
- **Archivos:**
  - `app/src/main/java/com/cpobaid/retrocardash/ui/theme/DashTheme.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/CustomKeyboard.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/BottomDashboardBar.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/nav/MapCameraController.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/net/NominatimReverseGeocoder.kt`
- **Qué hacer:**
  - Mover `rows` de `CustomKeyboard`, `roadKeywords`, `labelKeywords` y `STREET_ADDRESS_FIELDS` a constantes `private val` top-level.
  - Reemplazar la creación repetida de `SimpleDateFormat` por `DateTimeFormatter.ofPattern("HH:mm")` (`java.time`, disponible en `minSdk = 29`) o cachearlo con `remember`.
  - Cachear los `TextStyle` frecuentes en `DashTextStyles`.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Navegar con ruta activa y abrir/usar el teclado custom verificando misma apariencia y respuesta fluida.

### F3-2 — Suspender loops sin ruta activa y sacar escaneo completo del hilo UI
- **Hallazgos:** `PERF-04`
- **Archivos:** `app/src/main/java/com/cpobaid/retrocardash/ui/map/MapScreen.kt`
- **Qué hacer:**
  - Condicionar el `LaunchedEffect` de próxima maniobra (+ voz fusionada de `F0-1`) a tener `activeRoute != null` como key, evitando que corra un `while (true)` en vacío sin ruta.
  - Ejecutar el fallback de escaneo completo de `closestShapeIdx` (`closestDist > 100.0`) en `withContext(Dispatchers.Default)` para no bloquear `Dispatchers.Main` en rutas largas.
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Verificar navegación normal en ruta larga (Santa Fe → Buenos Aires) sin tirones en el pan/zoom del mapa, y cancelar ruta confirmando operación fluida en reposo.

---

## Tareas opcionales de build (baja prioridad)

### OPT-1 — Parser estándar de `local.properties` y alinear `versionName` *(OPCIONAL)*
- **Hallazgos:** `BUILD-02` *(solo parser)*, `BUILD-04` *(solo `versionName`)*
- **Archivos:** `app/build.gradle.kts`
- **Qué hacer:**
  - Reemplazar el parsing manual con `split("=")` de `local.properties` por `java.util.Properties().apply { localFile.inputStream().use(::load) }` y emitir `logger.warn(...)` si `STADIA_MAPS_API_KEY` está vacía.
  - Alinear `versionName` con el roadmap (ej. `"0.2.1"`).
- **Riesgo de build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Gradle Sync limpio, build debug y ruteo Valhalla funcionando con la key cargada desde `local.properties`.

---

## Postergado / no hacer por ahora

| Item anterior / Hallazgo | Decisión | Motivo |
|--------------------------|----------|--------|
| `IMP-15` / `BUILD-01` — R8 / `isMinifyEnabled = true` en `release` | **Postergado** | Riesgo alto (puede recortar clases JNI/reflexión de MapLibre) sin beneficio práctico mientras solo se usen builds debug vía `Shift+F10`. |
| `BUILD-03` — Quitar `androidx.appcompat` / `com.google.android.material` | **Postergado** | Riesgo medio de romper build o recursos transitivos con beneficio casi nulo en builds debug. |
| `PERF-03` — Llevar Nominatim a `6 s / 60 m` | **Rechazado** | Hoy hace ≤1 req cada 3 s (dentro de la política de 1 req/s); hacerlo más lento atrasa el nombre de calle al doblar. Solo se aplica el `User-Agent` en `F1-9`. |
| `INV-05` — `ACCESS_COARSE_LOCATION` / `useDefaultLocationEngine(true)` | **Postergado** | Baja prioridad; verificar comportamiento real en la tablet si surge necesidad. |

---

## Backlog funcional

Funcionalidades o mejoras que quedan fuera de este plan de limpieza/bugs:

- **`NAV-01` (Media) — Recálculo automático de ruta al desviarse:** Detectar off-route sostenido respecto a la polilínea actual y solicitar nueva ruta a Valhalla (con cooldown y límite de reintentos).
- **`LANG-01` (Baja) — Voseo argentino en instrucciones de Valhalla:** Evaluar más adelante si conviene adaptar textos frecuentes (`"Gire"` → `"Girá"` / `"Doblá"`) dado que Valhalla no soporta `es-AR`. No prioritario.
- **`BUG-05` (Media, *a verificar*) — Immersive fullscreen tras `RecognizerIntent`:** Si se confirma en la Tab A11 (One UI / Android 15) que las barras reaparecen al volver del dictado por voz, agregar `applyImmersiveMode()` en `onWindowFocusChanged(hasFocus = true)`.

---

## Tabla de trazabilidad actualizada

| Bloque | Tareas | Hallazgos cubiertos | Riesgo máx. |
|--------|--------|---------------------|-------------|
| **Fase 0 — Bugs que se sienten manejando** | `F0-1` a `F0-5` | `BUG-04`, `BUG-06`, `BUG-07`, `BUG-10`, `BUG-01`, `BUG-02` | Bajo |
| **Fase 1 — Invariantes, fixes chicos y limpieza** | `F1-1` a `F1-9` | `SIMP-01`, `SIMP-02`, `SIMP-04`, `SIMP-05`, `PERF-01`, `PERF-05`, `INV-01` a `INV-04`, `INV-06`, `BUG-03`, `BUG-08`, `BUG-09`, `BUG-11`, `BUG-12`, `UI-01`, `PERF-03` *(User-Agent)* | Medio (`F1-8` nombres de íconos) |
| **Fase 2 — Refactor de `MainActivity.kt`** | `F2-1` a `F2-5` | `ARQ-01`, `SIMP-03`, `DOC-01` a `DOC-03`, `BUILD-04` *(tests opcionales)* | Medio (`F2-3`) |
| **Fase 3 — Rendimiento en Tab A11** | `F3-1`, `F3-2` | `PERF-02`, `PERF-04` | Bajo |
| **Opcional (build)** | `OPT-1` | `BUILD-02` *(parser)*, `BUILD-04` *(`versionName`)* | Bajo |
| **Postergado / Rechazado** | — | `BUILD-01` (`IMP-15`), `BUILD-03`, `PERF-03` *(frecuencia Nominatim)*, `INV-05` | — |
| **Backlog funcional** | — | `NAV-01`, `LANG-01`, `BUG-05` *(si se confirma)* | — |
