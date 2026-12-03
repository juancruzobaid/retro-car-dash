# Plan de Implementación de Mejoras — Retro Car Dash

- **Origen:** [CODE_REVIEW_2026-12-03.md](CODE_REVIEW_2026-12-03.md) (revisión de Gemini 4 Neon vía T3, commit `2aed7b4`).
- **Principio de ejecución:** **1 tarea = 1 commit atómico = 1 verificación con `Shift+F10` en la Samsung Galaxy Tab A11.**
- **Decisiones bloqueadas respetadas:** Se mantienen intactos MapLibre 11.13.1, Photon by Komoot, Stadia Maps Valhalla, Nominatim OSM, color `#E60000`, displays `#4A0000` (`DisplayBox`), botones blancos sin fondo, teclado custom in-app, Chase View 80-20%, Material Icons vectoriales, landscape fijo y cero dependencias de Google Play Services.

---

## Fase 0 — Fixes de bugs de severidad Alta (y bugs de estabilidad inmediatos)

> Objetivo: eliminar los fallos que causan recargas del mapa, fugas de listeners, doble `onDestroy()`, crashes potenciales y errores de voz/ruteo antes de tocar estructura.

### IMP-01 — Sacar `getMapAsync` / `setStyle` / listeners fuera de `AndroidView.update` y evitar doble `onDestroy()`
- **Hallazgos que resuelve:** `BUG-01`, `BUG-02`
- **Archivos afectados:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Mover la inicialización de `MapView` (`getMapAsync`, `setStyle`, listeners `OnMoveListener`/`OnMapClickListener`) de `AndroidView.update` a un `LaunchedEffect(mapView)` que corra una sola vez.
  - Leer `routeGeometry.isNotEmpty()`, `hasLocationPermission` e `isChaseView` vía `rememberUpdatedState` dentro de los callbacks.
  - Guardar referencias a `OnMoveListener` / `OnMapClickListener` para removerlos en `DisposableEffect.onDispose`.
  - Proteger `mapView.onDestroy()` con una bandera `var isMapDestroyed = false` para no llamarlo en `ON_DESTROY` y otra vez en `onDispose`.
- **Riesgo de romper el build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Abrir la app, esperar fix GPS, tocar el mapa 5 veces seguidas (Chase ↔ God debe alternar exactamente 1 vez por tap sin saltos a Santa Fe), abrir/cerrar búsqueda y rotar/cerrar la app sin crash en Logcat.

### IMP-02 — Proteger límites de `decodePolyline` y corregir TTS turn-by-turn + cancelación de `fetchRoute` concurrente
- **Hallazgos que resuelve:** `BUG-03`, `BUG-04`, `BUG-09`
- **Archivos afectados:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Agregar chequeo `if (index >= len) break` en ambos loops de `decodePolyline`.
  - Cambiar las claves de `spokenManeuvers` a `"${idx}_${maneuver.beginShapeIndex}_250"` y `"_50"`; filtrar solo maniobras con `beginShapeIndex > lastClosestShapeIdx` y `type !in START_MANEUVER_TYPES`; usar `QUEUE_ADD` cuando haya una frase en curso.
  - Guardar el `Job` del `fetchRoute` en `MapScreen` para cancelar cualquier request previo al seleccionar otro destino o tocar X.
  - En TTS `DisposableEffect`: setear `tts.value = null` en `onDispose` y hacer fallback `es-AR` → `es-ES` → `es` si `setLanguage` devuelve `LANG_MISSING_DATA` / `LANG_NOT_SUPPORTED`.
- **Riesgo de romper el build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Trazar una ruta con varios giros repetidos ("Gire a la derecha"), comprobar que la voz se escucha en español, tocar dos destinos seguidos rápido y confirmar que queda el último y que mute (`🔊`) corta el audio al instante.

### IMP-03 — Corregir bugs de estado en búsqueda, dibujo de ruta, ETA y modo immersive
- **Hallazgos que resuelve:** `BUG-05`, `BUG-06`, `BUG-07`, `BUG-08`, `BUG-10`, `BUG-11`
- **Archivos afectados:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Reaplicar immersive fullscreen en `MainActivity.onWindowFocusChanged(hasFocus = true)`.
  - Resetear `isSearching = false` en `finally` / rama `else` de `LaunchedEffect(searchQuery)`.
  - Agregar `mapLibreMapInstance` a `LaunchedEffect(routeGeometry, mapLibreMapInstance)` y limpiar la capa con `FeatureCollection.fromFeatures(emptyArray())` cuando `routeGeometry.size < 2`.
  - Cerrar `connection.outputStream` con `.use`, validar `apiKey.isNotBlank()`, loguear error de `fetchRoute` en `BuildConfig.DEBUG` y mostrar un aviso breve si falla el ruteo.
  - Fijar la visibilidad del bottom bar con ruta a `routeGeometry.isNotEmpty()` (con fallback seguro si `routeManeuvers` está vacío) y calcular `routeEtaMillis` al momento de recibir la ruta (en vez de sumar `routeDuration` a `System.currentTimeMillis()` en cada recomposición).
  - Re-lanzar `CancellationException` en todos los `catch (e: Exception)` de corutinas.
- **Riesgo de romper el build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Escribir una búsqueda y borrar rápido con backspace (el spinner nunca debe quedar trabado); abrir dictado por voz (`RecordVoiceOver`) y volver (status/nav bar deben seguir ocultas); trazar una ruta y esperar 2 minutos verificando que el ETA no se desplace hacia adelante; desconectar WiFi y probar elegir un destino para ver manejo limpio del fallo.

---

## Fase 1 — Cumplimiento de invariantes y limpieza

> Objetivo: cumplir al 100% con `AGENTS.md`, borrar código muerto y eliminar duplicaciones antes de partir el archivo.

### IMP-04 — Cumplir invariantes de colores, `DisplayBox`, logs `BuildConfig.DEBUG` e idioma `es-AR`
- **Hallazgos que resuelve:** `INV-01`, `INV-02`, `INV-03`, `INV-04`
- **Archivos afectados:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Reescribir `KeyboardKey` usando `DisplayBox(cornerRadius = 6, horizontalPadding = 0, verticalPadding = 0)` para que `DashColors.DISPLAY_BG` solo se use dentro de `DisplayBox`.
  - Cambiar `import android.graphics.Color` a `import android.graphics.Color as AndroidColor`, importar `androidx.compose.ui.graphics.Color`, y centralizar `DIVIDER`, `BACKGROUND`, `MAP_LABEL_HEX` y `MAP_LABEL_HALO_HEX` en `DashColors`.
  - Envolver las 5 llamadas `Log.e` con `if (BuildConfig.DEBUG)` (o helper `logDebug`/`logError`).
  - Traducir `"Cancel Route"` → `"Cancelar ruta"` y `"Search Destination"` → `"Buscar destino"`, y usar `Locale.forLanguageTag("es-AR")` en formato de hora/km.
- **Riesgo de romper el build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Visualmente idéntico: bottom bar con/sin ruta, teclado custom con teclas `#4A0000` y texto `#E60000`, etiquetas de mapa blancas con halo negro, ruta roja `#E60000`.

### IMP-05 — Eliminar código muerto, duplicación de cámara/barra inferior y magic numbers
- **Hallazgos que resuelve:** `SIMP-01`, `SIMP-02`, `SIMP-04`, `SIMP-05`, `PERF-05`, `BUG-12`
- **Archivos afectados:** `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Eliminar `currentSpeedKmh` + su `LaunchedEffect` de polling (500 ms), `destination`, `routeInstructions` / `RouteResult.instructions`, `ManeuverPoint.distanceToNextMeters`, el parámetro no usado `apiKey` de `searchPlaces`, `@OptIn(ExperimentalMaterial3Api::class)` y el import `CircleShape`.
  - Unificar la lógica de cámara en `applyCameraMode(map, context, isChaseView, hasRoute)` (usada en `addOnMapClickListener`, `applyChaseView` y `enableLocation`).
  - Extraer composable interno `StreetAndVolumeRow` para eliminar la duplicación del bottom bar (unificando `textAlign = TextAlign.Center`).
  - Agrupar el estado de ruta activa en `ActiveRouteState?` (cancelar = asignar `null`, reseteando también distancia/duración).
  - Reusar `BAR_HEIGHT_NO_ROUTE_DP.dp` / `BAR_HEIGHT_WITH_ROUTE_DP.dp` en la UI, renombrar `showSearchSheet` → `showSearchOverlay`, quitar el string mágico `"No features in response"`, y subir `limit=15` en Photon para mitigar el recorte por filtro AR.
- **Riesgo de romper el build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Buscar destino ("zuviria"), trazar ruta, alternar Chase/God con tap en el mapa, silenciar/activar voz, cancelar ruta con X y verificar que vuelve al panel 48dp limpio.

### IMP-06 — Tema XML negro sólido en cold start y altura táctil de resultados de búsqueda
- **Hallazgos que resuelve:** `INV-06`
- **Archivos afectados:** `app/src/main/res/values/themes.xml`, `app/src/main/res/values-night/themes.xml`, `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
- **Qué hacer:**
  - Cambiar el tema en `values/themes.xml` y `values-night/themes.xml` a un `NoActionBar` con `android:windowBackground = @android:color/black`, `statusBarColor` y `navigationBarColor` negros.
  - Dar `heightIn(min = 52.dp)` con centrado vertical a cada ítem de resultado en el `LazyColumn` de búsqueda.
- **Riesgo de romper el build:** Bajo *(verificar que el parent del tema exista sin errores de atributo al compilar)*
- **Verificación manual en la tablet (`Shift+F10`):** Cerrar completamente la app (swipe desde Recents) y abrirla de nuevo: el arranque debe ser negro puro sin flash violeta ni ActionBar; en búsqueda, las filas deben sentirse cómodas al dedo.

---

## Fase 2 — Refactor estructural (partir `MainActivity.kt` paso a paso)

> Objetivo: dividir el monolito en paquetes limpios (`model/`, `net/`, `nav/`, `ui/`) **sin cambiar comportamiento**. Cada paso deja el proyecto 100% compilable y verificable con `Shift+F10`.

### IMP-07 — Extraer `model/` y `ui/theme/`
- **Hallazgos que resuelve:** `ARQ-01` (paso 1/5)
- **Archivos afectados:**
  - `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/model/NavigationModels.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/ui/theme/DashTheme.kt` *(nuevo)*
- **Qué hacer:** Mover `SearchResult`, `SearchResponse`, `ManeuverPoint`, `RouteResult`, `ActiveRouteState` y constantes Valhalla a `model/NavigationModels.kt`; mover `DashColors`, `DashTextStyles` y `DisplayBox` a `ui/theme/DashTheme.kt`.
- **Riesgo de romper el build:** Bajo (movimiento puro + imports)
- **Verificación manual en la tablet (`Shift+F10`):** Compila e inicia exactamente igual; colores y tipografía sin cambios.

### IMP-08 — Extraer capa de red `net/` (Photon, Valhalla, Nominatim)
- **Hallazgos que resuelve:** `ARQ-01` (paso 2/5)
- **Archivos afectados:**
  - `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/net/PhotonGeocoder.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/net/ValhallaRouter.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/net/NominatimReverseGeocoder.kt` *(nuevo)*
- **Qué hacer:** Extraer `searchPlaces` a `PhotonGeocoder.kt`, `fetchRoute` + `decodePolyline` a `ValhallaRouter.kt` y `fetchCurrentStreet` a `NominatimReverseGeocoder.kt` (compartiendo constantes de timeout y `disconnect()` en `finally`).
- **Riesgo de romper el build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Verificar las 3 APIs en vivo: nombre de calle actual ("Por ..."), búsqueda de destino en Photon y trazado de ruta en Valhalla.

### IMP-09 — Extraer lógica de navegación y mapa `nav/` + tests unitarios puros
- **Hallazgos que resuelve:** `ARQ-01` (paso 3/5), `BUILD-04` (tests unitarios)
- **Archivos afectados:**
  - `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/nav/GeoUtils.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/nav/ManeuverTracker.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/nav/MapCameraController.kt` *(nuevo)*
  - `app/src/test/java/com/cpobaid/retrocardash/NavigationLogicTest.kt` *(nuevo)*
- **Qué hacer:** Mover `haversineMeters` a `GeoUtils.kt`, la lógica pura del sliding window + selección de próxima maniobra a `ManeuverTracker.kt`, y `computeMapPadding` / `applyCameraMode` / `enableLocation` / estilizado MapLibre a `MapCameraController.kt`. Agregar tests JUnit puros para `decodePolyline` (incluyendo truncado), `haversineMeters` y `ManeuverTracker`.
- **Riesgo de romper el build:** Medio (asegurar firmas de MapLibre y visibilidad `internal` para tests)
- **Verificación manual en la tablet (`Shift+F10` + `./gradlew test` en Mac):** Correr `./gradlew test` en la Mac (todos en verde) y verificar en la tablet Chase/God View, padding 80-20% y actualización de próxima maniobra.

### IMP-10 — Extraer componentes de UI `ui/components/`
- **Hallazgos que resuelve:** `ARQ-01` (paso 4/5), `SIMP-03`
- **Archivos afectados:**
  - `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/ManeuverIcons.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/CustomKeyboard.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/SearchOverlay.kt` *(nuevo)*
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/BottomDashboardBar.kt` *(nuevo)*
- **Qué hacer:** Extraer `maneuverIcon`, `CustomKeyboard`/`KeyboardKey`/`KeyboardIconKey`, el overlay de búsqueda y el bottom bar (`ActiveRouteBar`, `IdleBottomBar`, `StreetAndVolumeRow`) como composables stateless que reciben estado + callbacks.
- **Riesgo de romper el build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Recorrer todos los flujos UI: abrir teclado, escribir, dictar por voz, elegir destino, ver barra 96dp, mutear voz, cancelar ruta y volver a barra 48dp.

### IMP-11 — Extraer `ui/map/MapScreen.kt` y dejar `MainActivity.kt` minimalista + actualizar docs
- **Hallazgos que resuelve:** `ARQ-01` (paso 5/5), `DOC-01`, `DOC-02`, `DOC-03`
- **Archivos afectados:**
  - `app/src/main/java/com/cpobaid/retrocardash/MainActivity.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/ui/map/MapScreen.kt` *(nuevo)*
  - `AGENTS.md`, `README.md`, `docs/PROJECT_CONTEXT.md`, `docs/MASTER_PLAN.md`
- **Qué hacer:** Mover `MapScreen` a `ui/map/MapScreen.kt` (con sub-composable `MapViewContainer` que aísla `AndroidView`), dejando `MainActivity.kt` en ~45 líneas. Actualizar la documentación (`PROJECT_CONTEXT.md`, `AGENTS.md`, `MASTER_PLAN.md`, `README.md`) reflejando el árbol de paquetes real, la estética BMW, el overlay de búsqueda, `Locale.forLanguageTag("es-AR")` y la aclaración sobre permisos/Valhalla `es-ES`.
- **Riesgo de romper el build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Prueba end-to-end completa en la tablet (arranque, GPS fix, Chase/God, calle actual, búsqueda, ruta, TTS, cancelación).

---

## Fase 3 — Rendimiento en Tab A11 y Build Release

> Objetivo: minimizar CPU/RAM/datos móviles en la Tab A11 de 4 GB y dejar un build `release` limpio, chico y seguro.

### IMP-12 — Aislar recomposiciones, cachear allocations y suspender loops inactivos
- **Hallazgos que resuelve:** `PERF-01`, `PERF-02`, `PERF-04`
- **Archivos afectados:**
  - `app/src/main/java/com/cpobaid/retrocardash/ui/theme/DashTheme.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/CustomKeyboard.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/ui/components/BottomDashboardBar.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/ui/map/MapScreen.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/nav/MapCameraController.kt`
- **Qué hacer:**
  - Pasar `nextManeuverDistance` como lambda `() -> Int` o aislar su lectura en un sub-composable pequeño para que los ticks de 500 ms no recompongan `MapScreen` ni `MapViewContainer`.
  - Mover `rows` de `CustomKeyboard`, `roadKeywords`, `labelKeywords` y `STREET_ADDRESS_FIELDS` a constantes top-level; usar `DateTimeFormatter.ofPattern("HH:mm")` (Java Time, API 26+) en vez de instanciar `SimpleDateFormat` en composición; cachear los `TextStyle` comunes en `DashTextStyles`.
  - Cambiar los `LaunchedEffect` de `nextManeuver` y `TTS` para que tengan `activeRoute != null` como key y no corran ningún `while(true)` cuando no hay ruta activa; ejecutar el fallback de escaneo completo de `closestShapeIdx` en `withContext(Dispatchers.Default)`.
- **Riesgo de romper el build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** Con ruta activa, verificar que la distancia "A Xm" se actualiza cada 500 ms con fluidez, sin tirones en el pan/zoom del mapa; sin ruta activa, confirmar en Android Studio Profiler / Logcat baja actividad CPU en reposo.

### IMP-13 — Afinar política de Nominatim (`User-Agent` + frecuencia) y debounce de Photon
- **Hallazgos que resuelve:** `PERF-03`, `INV-05` *(verificación)*
- **Archivos afectados:**
  - `app/src/main/java/com/cpobaid/retrocardash/net/NominatimReverseGeocoder.kt`
  - `app/src/main/java/com/cpobaid/retrocardash/ui/map/MapScreen.kt`
- **Qué hacer:**
  - Actualizar `User-Agent` a `"RetroCarDash/0.2 (+https://github.com/juancruzobaid/retro-car-dash)"`.
  - Ajustar el loop de reverse geocode para respetar mejor la política de uso de Nominatim: aumentar el intervalo base a `6000L` ms y el umbral de desplazamiento a `60.0` m (o `100.0` m a velocidad de ruta), manteniendo el backoff exponencial en fallos.
  - Subir el debounce de búsqueda en Photon de `400 ms` a `600 ms` para evitar ráfagas de requests mientras se tipea con el teclado custom.
  - Verificar en calle/tablet si `useDefaultLocationEngine(true)` respeta GPS-only o si requiere ajustar `AGENTS.md` / inyectar `GPS_PROVIDER`.
- **Riesgo de romper el build:** Bajo
- **Verificación manual en la tablet (`Shift+F10`):** En prueba de calle (o mock GPS), verificar que "Por {calle}" se actualiza al doblar de calle sin saturar Nominatim, y que tipear una dirección en el teclado custom responde sin cortes ni solicitudes excesivas.

### IMP-14 — Limpiar `build.gradle.kts` / `libs.versions.toml` y mejorar carga de `local.properties`
- **Hallazgos que resuelve:** `BUILD-02`, `BUILD-03`, `BUILD-04`
- **Archivos afectados:** `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/main/AndroidManifest.xml`
- **Qué hacer:**
  - Reemplazar el parsing manual de `local.properties` por `java.util.Properties` y emitir `logger.warn(...)` si `STADIA_MAPS_API_KEY` está vacía.
  - Mover `material-icons-extended`, `lifecycle-runtime-compose` y `org.maplibre.gl:android-sdk` al catálogo `gradle/libs.versions.toml`.
  - Eliminar dependencias no usadas (`libs.material`, `libs.androidx.appcompat`, `libs.androidx.ui.tooling.preview`) — previa verificación de que `themes.xml` ya usa `android:Theme.Material.NoActionBar` (`IMP-06`).
  - Alinear `versionName` (ej. `"0.2.1"`) y evaluar `android:allowBackup="false"`.
- **Riesgo de romper el build:** Medio *(remover `appcompat`/`material` puede requerir verificar si MapLibre o `themes.xml` dependen de algún recurso/estilo transitivo; si falla el sync/build, revertir solo esa línea)*
- **Verificación manual en la tablet (`Shift+F10`):** Gradle Sync limpio sin errores, `./gradlew assembleDebug` + `Shift+F10` en la tablet, mapa + búsqueda + ruta + iconos funcionando.

### IMP-15 — Habilitar R8 (`isMinifyEnabled = true`) y validar `keepRules` para APK `release`
- **Hallazgos que resuelve:** `BUILD-01`
- **Archivos afectados:** `app/build.gradle.kts`, `app/src/main/keepRules/rules.keep`
- **Qué hacer:**
  - Activar `isMinifyEnabled = true` e `isShrinkResources = true` en `buildTypes.release` para recortar los miles de iconos no usados de `material-icons-extended` y reducir tamaño/RAM del APK.
  - Verificar las consumer rules de MapLibre 11.13.1 y agregar en `app/src/main/keepRules/rules.keep` únicamente las reglas necesarias si R8 recorta alguna clase invocada por JNI/reflexión.
  - Documentar en `README.md` que los APKs release públicos no deben incluir la `STADIA_MAPS_API_KEY` personal.
- **Riesgo de romper el build:** Alto *(R8 puede recortar clases de MapLibre/GeoJSON o fallar por reglas faltantes en el primer build release; requiere probar explícitamente `./gradlew assembleRelease` e instalar el APK release en la tablet)*
- **Verificación manual en la tablet:** Compilar APK release en Mac, verificar reducción de tamaño de APK (esperado: caída fuerte al recortar `material-icons-extended`), instalar vía ADB y probar en la tablet: mapa, estilo OpenFreeMap, dot GPS, búsqueda Photon, ruta Valhalla, TTS y teclado.

---

## Resumen de fases y trazabilidad

| Fase | Tareas | Hallazgos cubiertos | Riesgo máx. |
|------|--------|---------------------|-------------|
| **Fase 0 — Bugs Alta y estabilidad** | `IMP-01` a `IMP-03` | `BUG-01` a `BUG-11` | Bajo |
| **Fase 1 — Invariantes y limpieza** | `IMP-04` a `IMP-06` | `INV-01` a `INV-04`, `INV-06`, `SIMP-01`, `SIMP-02`, `SIMP-04`, `SIMP-05`, `PERF-05`, `BUG-12` | Bajo |
| **Fase 2 — Refactor estructural** | `IMP-07` a `IMP-11` | `ARQ-01`, `SIMP-03`, `BUILD-04` (tests), `DOC-01` a `DOC-03` | Medio |
| **Fase 3 — Rendimiento y Release** | `IMP-12` a `IMP-15` | `PERF-01` a `PERF-04`, `INV-05`, `BUILD-01` a `BUILD-04` | Alto (`IMP-15`) |
