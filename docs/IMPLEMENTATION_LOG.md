# Implementation Log — Retro Car Dash

> Entradas más recientes al principio. Cada entrega real suma una entrada con `Qué / Hecho / Pendiente / Refs`.

## 2026-12-13 — Rediseño sistema de cámara/tracking GPS

**Qué:** usuario reportó en calle que el dot se movía pero la cámara quedaba quieta, y que miraba "de costado" en vez de desde atrás. Diagnóstico: el código mezclaba tracking nativo de MapLibre con `animateCamera` manual (compitiendo entre sí), y el move listener apagaba el tracking al primer toque sin re-activarlo.

**Hecho:**
- `applyChaseView` migrado a tracking nativo puro: `cameraMode = TRACKING_GPS` + `renderMode = GPS` + `zoomWhileTracking(18)` + `tiltWhileTracking(60)`. Sin `animateCamera` que compita.
- Nueva función `applyGodView` con mismo patrón pero `cameraMode = TRACKING` + tilt 0 + zoom 16.
- `enableLocation` simplificado: removido `animateCamera` final, usa `zoomWhileTracking`/`tiltWhileTracking`.
- `renderMode = COMPASS` cambiado a `GPS` en todo el proyecto (el puck ahora muestra flecha de dirección).
- `OnMoveListener` rediseñado: en lugar de matar tracking para siempre, pausa 10s y se auto-reactiva vía nuevo `LaunchedEffect` que chequea cada 1s.
- Map click listener toggle Chase/God simplificado para usar las nuevas funciones.
- `GnssStatus.Callback` agregado: reporta satélites visibles/usados en fix al `DiagLogger` y al `DebugScreen` (ayuda a confirmar si problema de GPS es físico de posición de la tablet).

**Pendiente:** de validar en calle con tablet en el torpedo (vista al parabrisas).

**Refs:** commit nuevo.

---

## 2026-12-04 — Instrumentación GPS/sistema + robustez

**Qué:** Usuario reportó que la app se tilda en calle y pierde GPS sin que el indicador de satélite tachado se active. Paquete de diagnóstico + preventivo.

**Hecho:**
- Fix del indicador GPS: ahora `hasFreshGpsFix` se basa en el timestamp del último update (threshold 15s), no en `lastKnownLocation != null` (que persistía indefinidamente). Nuevos states `lastGpsUpdateMs` y `lastKnownLocationTime` con comparación en el loop de 500ms.
- `DiagLogger` singleton: escribe a `/sdcard/Android/data/com.cpobaid.retrocardash/files/retrocardash_debug.log` (via `context.getExternalFilesDir(null)`, sin permisos extra en Android 10+). Rotación a 5MB (`.log.1`). API para `gpsFix`/`gpsLost`/`netCall`/`error`/`memory`/`log`. Llamadas distribuidas en los puntos críticos (loops GPS, net calls de Photon/Nominatim/Valhalla, catches, memoria cada 30s).
- `DebugScreen`: overlay full-screen accesible por triple-tap en la esquina superior izquierda (80x80dp). Muestra en tiempo real GPS (último fix, total, lat/lon, accuracy, estado), Net (Photon/Nominatim/Valhalla con timestamps y resultado), System (memoria, batería, uptime), Log file (path + size). Refresca cada 1s.
- Watchdog del location component: cada 10s chequea edad del último update; si pasa 30s, re-activa el location component via disable/enable.
- Nominatim: timeout 5s (connect + read), backoff exponencial 10s → 20s → 40s → 60s max, reset en primer success.

**Pendiente diagnóstico próxima vez en calle:**
- Abrir `DebugScreen` antes de cerrar la app, screenshot.
- Recuperar el log via ADB pull: `adb pull /sdcard/Android/data/com.cpobaid.retrocardash/files/retrocardash_debug.log`.

**Refs:** commit nuevo.

---

## 2026-12-04 — UX: indicador GPS cambia a pixel-art de satélite tachado (modo aviso)

**Qué:** cambiar el indicador GPS del dot color-coded (3 estados) a un ícono pixel-art de satélite tachado en naranja, posicionado a la izquierda del botón DESTINO en el bottom bar sin ruta, visible solo cuando no hay fix fresco. Minimalismo: cuando anda bien, nada en pantalla.

**Hecho:**
- Nuevo `res/drawable/ic_satellite_off_pixel.xml` (vector pixel-art 24x24, monocromo para tintarlo desde Compose).
- Removido `gpsIndicatorColor` y el dot GPS de ambos estados del bottom bar (con y sin ruta).
- Nuevo Icon en el sub-panel izquierdo del bottom bar sin ruta, a la izquierda del botón DESTINO, con tint `#FF9500`, visible solo si no hay fix fresco.
- Polling de `hasFreshGpsFix` mantenido (para la condición de visibilidad del icono).
- Cuando hay ruta activa, no se muestra el aviso (comportamiento consciente para v1; se puede iterar).

**Refs:** commit nuevo.

---

## 2026-12-04 — Cleanup v0.2.1 cerrado + GPS indicator + búsqueda en favoritos

**Qué:** paquete de cleanup pendiente de v0.2.1 más dos features chicos del backlog.

**Hecho:**
- Cleanup: eliminado `ColorCalibrationScreen` (código muerto; el acento final #E60000 está decidido hace meses; ya borrado de `MainActivity.kt` y ahora removida la referencia pendiente en docs). Verificado que no queden imports huérfanos.
- Indicador GPS: dot chico color-coded al lado del botón de volumen en el bottom bar. ACCENT = fix fresco, ámbar = usando cache del SharedPreferences, gris = sin posición. Da feedback inmediato del estado del GPS sin agregar texto.
- Búsqueda en lista de favoritos: input de filtro en el header del FavoritesScreen que reutiliza el CustomKeyboard. Filtra case-insensitive sobre nombre y dirección. El filtro se limpia al cerrar la pantalla.

**Refs:** commit nuevo.

---

## 2026-12-04 — v0.5: Lane guidance visual

**Qué:** mostrar los carriles de la próxima maniobra como una fila de iconos de flechas arriba del maneuver box del bottom bar, con los carriles recomendados en rojo ACCENT y los válidos pero no recomendados en gris.

**Hecho:**
- Nueva data class `Lane` (directions, valid, active, activeDirection).
- Campo opcional `lanes: List<Lane>?` en `ManeuverPoint`.
- Parseo de `lanes` en `fetchRoute` (optJSONArray, defensivo, sin crashear si falta).
- Helpers `laneIcon(bitmask)` que mapea bits de Valhalla a ImageVector de Material, y `laneDisplayDirection(lane)` que elige la dirección a dibujar.
- Composable `LaneGuidanceRow` que renderiza los carriles filtrando los irrelevantes (ni valid ni active).
- Integración en `MapScreen`: overlay BottomStart con width 50% posicionado encima del maneuver box cuando hay ruta y lanes renderables.

**Pendiente (backlog v0.5.1):**
- Iconos compuestos para lanes que permiten múltiples direcciones a la vez (hoy se muestra solo la activa).

**Refs:** commit nuevo.

---

## 2026-12-04 — v0.3.1: last-known-location cache para distancias de favoritos

**Qué:** antes, si la app arrancaba sin GPS fresco los favoritos aparecían ordenados alfabéticamente aunque la posición del auto no hubiera cambiado. Ahora se persiste la última posición conocida y se usa como fallback.

**Hecho:**
- Nuevo `SharedPreferences` "retrocardash_loc_cache" con keys `last_lat`, `last_lon`, `last_ts`.
- Nuevo state `cachedLocation` que se lee al startup.
- Nuevo `LaunchedEffect` que persiste la posición cada 30s mientras la app está activa (solo si hay fix fresco).
- `FavoritesScreen` ahora decide la referencia con prioridad: fix fresco > cache persistido > orden alfabético.
- Display de distancia por fila usa la misma referencia.

**Refs:** commit nuevo.

---

## 2026-12-04 — UX favoritos: abrir lista tras guardar + alinear columnas

**Qué:** dos pulidos de UX en el feature favoritos v1.

**Hecho:**
- Tras guardar un favorito, el `SaveFavoriteOverlay` ahora setea `showFavorites = true` además de limpiar su propio estado, así el usuario queda viendo su nuevo favorito en la lista.
- En `FavoritesScreen`, la columna izquierda (distancia) alinea el texto a la derecha y la columna derecha (nombre) alinea el texto a la izquierda, con los textos "pegados" al medio para mejor legibilidad.

**Refs:** commit nuevo.

---

## 2026-12-04 — Fix: Room en IO thread + uppercase en input de favoritos

**Qué:** corregir dos bugs del feature favoritos v1.

**Hecho:**
- Bug 1 (crash al guardar): envueltas las llamadas a `favoriteDao.insert()` y `favoriteDao.delete()` en `withContext(Dispatchers.IO)` + try/catch con Log.e. El DAO suspend generado por KSP en esta combinación de versiones no estaba ruteando a IO internamente.
- Bug 2 (mayúsculas): forzado uppercase automático en el input de nombre de favorito. El CustomKeyboard no tiene tecla Shift por diseño (all-caps retro), así que el onChar y los prellenados ahora aplican `.uppercase(Locale.getDefault())` siempre.

**Refs:** commit nuevo.

---

## 2026-12-03 — Fix KSP2 bytecode compilation (Java 17 toolchain + non-suspend Room DAO)

**Qué:** resolver el error de compilación de `:app:kspDebugKotlin` (`unexpected jvm signature V`) configurando Java 17 toolchain en Gradle y adaptando la interfaz `FavoriteDao` para KSP2.

**Hecho:**
- `app/build.gradle.kts`: configurado `compileOptions` con `JavaVersion.VERSION_17`, `jvmToolchain(17)` y `JvmTarget.JVM_17`.
- `FavoriteDao.kt`: removido modificador `suspend` de operaciones de escritura/borrado (`insert`, `update`, `delete`, `deleteById`) asignando tipos de retorno explícitos (`Long` / `Int`). Evita el error de firmas `V` sintéticas en KSP2.
- Build verificado con éxito (`assembleDebug`).

**Pendiente:** Ninguno.

**Refs:** `app/build.gradle.kts`, `FavoriteDao.kt`.

---

## 2026-12-03 — Upgrade Kotlin & KSP for AGP 9 JVM signature compatibility

**Qué:** actualizar versiones de Kotlin (2.1.20) y KSP (2.1.20-1.0.31) en `gradle/libs.versions.toml` para resolver el fallo de `:app:kspDebugKotlin` (`unexpected jvm signature V`) producido por la incompatibilidad de KSP 2.0.x con el bytecode de AGP 9.

**Hecho:**
- Actualizado `kotlin = "2.1.20"` y `ksp = "2.1.20-1.0.31"` en `gradle/libs.versions.toml`.
- Gradle Sync ejecutado con éxito.

**Pendiente:** Ninguno.

**Refs:** `gradle/libs.versions.toml`.

---

## 2026-12-03 — Fix AGP 9 + KSP sourceSets compatibility

**Qué:** agregar `android.disallowKotlinSourceSets=false` en `gradle.properties` para desactivar el bloqueo de AGP 9 a `kotlin.sourceSets` que KSP necesita para registrar archivos generados.

**Hecho:**
- Agregado `android.disallowKotlinSourceSets=false` al final de `gradle.properties`.
- Gradle Sync ejecutado con éxito.

**Pendiente:** Ninguno.

**Refs:** `gradle.properties`.

---

## 2026-12-03 — Favoritos v1 (Room, acceso desde buscador, agregar desde long-press y search)

**Qué:** implementar v0.3 de favoritos. Persistencia local con Room, acceso desde el panel derecho del buscador, dos puntos de agregado (long-press y search result), lista ordenada por cercanía (fallback alfabético), input de nombre custom opcional.

**Hecho:**
- Nuevos archivos en `data/`: Favorite (entity), FavoriteDao, AppDatabase (singleton).
- Build: agregado KSP plugin + Room 2.6.1 (runtime, ktx, compiler) en `gradle/libs.versions.toml`, `build.gradle.kts` y `app/build.gradle.kts`.
- MainActivity: nuevo panel derecho del buscador = botón "⭐ FAVORITOS" (reemplaza al street name solo cuando el buscador está abierto).
- FavoritesScreen: overlay full-screen con LazyColumn, filas de 2 columnas (distancia | nombre), orden por distancia (fallback alfabético), empty state con instrucciones.
- Tap en favorito → arma ruta como search result. Long-press → confirmación de borrado.
- Long-press overlay del mapa: botón ⭐ GUARDAR agregado entre IR y X.
- Search result: botón ⭐ en cada item (no interfiere con el tap de navegar).
- SaveFavoriteOverlay: input de nombre (prellenado con dirección), CustomKeyboard reutilizado, botones GUARDAR / CANCELAR. Si el nombre queda vacío, se guarda la dirección completa como nombre.

**Pendiente (v0.3.1):**
- Last-known-location cache: guardar la última posición conocida en SharedPreferences para calcular distancias de favoritos incluso sin fix nuevo al abrir la app.

**Backlog v0.4+:**
- Iconos custom por favorito (Material icons seleccionables).
- Agrupar favoritos por categoría (casa, trabajo, familia).
- Sincronización con favoritos de Google Maps u otra fuente desde el celular (editar en el cel, aparecer en la tablet).

**Refs:** commit nuevo.

---

## 2026-12-03 — Long press en el mapa para navegar a un punto arbitrario

**Qué:** permitir al usuario mantener presionado un punto en el mapa y marcarlo como destino sin pasar por el buscador por texto.

**Hecho:**
- Nuevos states `longPressPoint: LatLng?` y `longPressAddress: String?`.
- Nuevo `LaunchedEffect(longPressPoint)` dispara reverse geocode con `fetchCurrentStreet()` y setea `longPressAddress`.
- Segundo `LaunchedEffect(longPressPoint)` dibuja/limpia un marker en el mapa: dos `CircleLayer` sobre la misma `GeoJsonSource`, uno de halo (radius 22, alpha 0.3) y uno central (radius 10, opaco), ambos con color ACCENT.
- Listener `addOnMapLongClickListener` en el `setStyle` callback, setea `longPressPoint`.
- Overlay nuevo en `Alignment.TopCenter` cuando `longPressPoint != null`: DisplayBox con "IR A: {calle}" (o "IR A ESTE PUNTO" si el reverse falla), más una segunda línea chica "(reemplazará ruta actual)" cuando ya hay una ruta activa. Debajo dos botones: "IR" (DisplayBox clickeable) y "X" (icono blanco sobre fondo circular negro).
- "IR" dispara `fetchRoute` y arma la ruta como el click en un search result (incluye `applyChaseView`, limpia `spokenManeuvers` y `lastClosestShapeIdx`).
- "X" limpia el estado y oculta el marker.

**Refs:** commit nuevo.

---

## 2026-12-03 — Segunda revisión del code review (Claude Opus 5.5) y plan de mejoras reordenado (solo documentación)

**Qué:** Incorporación de la segunda revisión arquitectónica (Claude Opus 5.5) en el code review y reescritura del plan de mejoras en tareas más chicas, priorizadas por impacto real manejando en la Tab A11, sin tocar código ni compilar.

**Hecho:**
- Actualizado `docs/CODE_REVIEW_2026-12-03.md`: agregada columna `Sev. ajustada` en la tabla, nueva sección final `Segunda revisión (Claude Opus 5.5)` con motivos de cada ajuste (`BUG-06` Media→Alta; `BUG-01`/`BUG-02` Alta→Media; `PERF-01`/`BUG-03`/`BUILD-01`/`INV-01` Alta→Baja; corrección de enfoque en `BUG-04` eliminando el loop de voz paralelo; ampliación de `BUG-10`; rechazo del cambio de frecuencia de Nominatim en `PERF-03`), 3 hallazgos nuevos (`NAV-01` Media, `UI-01` Baja, `LANG-01` Baja) y resumen ejecutivo actualizado (**39 hallazgos**: **2 Alta**, **21 Media**, **16 Baja**; nuevo top 5: `BUG-04`, `BUG-06`, `BUG-10`, `BUG-07`, `BUG-01`).
- Reescrito `docs/IMPROVEMENT_PLAN.md` en commits más chicos (`1 tarea = 1 hallazgo o grupo mínimo = 1 Shift+F10`): **Fase 0** (`F0-1` a `F0-5`: bugs que se sienten manejando), **Fase 1** (`F1-1` a `F1-9`: invariantes, fixes chicos, `UI-01`, `User-Agent` y limpieza), **Fase 2** (`F2-1` a `F2-5`: refactor de `MainActivity.kt` con tests marcados como opcionales), **Fase 3** (`F3-1`, `F3-2`: rendimiento), **Opcional** (`OPT-1`: parser `local.properties` y `versionName`), **Postergado** (`IMP-15`/R8, quitar `appcompat`/`material`, frecuencia Nominatim) y **Backlog funcional** (`NAV-01`, `LANG-01`, `BUG-05` si se confirma), más tabla de trazabilidad actualizada.
- Actualizada la sección `Plan de mejoras de código` en `docs/MASTER_PLAN.md`.

**Pendiente:**
- Comenzar la ejecución del plan por **Fase 0** (`F0-1` `BUG-04`, luego `F0-2` `BUG-06`, `F0-3` `BUG-07`, `F0-4` `BUG-10`, `F0-5` `BUG-01`+`BUG-02`), validando cada commit en la Tab A11 con `Shift+F10`.

**Refs:** `docs/CODE_REVIEW_2026-12-03.md`, `docs/IMPROVEMENT_PLAN.md`, `docs/MASTER_PLAN.md`, commit `docs: segunda revisión del code review y plan de mejoras reordenado`.

---

## 2026-12-03 — Code review completo y plan de mejoras (solo documentación)

**Qué:** Auditoría integral de `MainActivity.kt` (1.665 líneas), configuración de Gradle/manifest/recursos y documentación (`AGENTS.md`, `README.md`, `PROJECT_CONTEXT.md`, `MASTER_PLAN.md`, `IMPLEMENTATION_LOG.md`) realizada por Gemini 4 Neon (Antigravity) vía T3, sin modificar código ni compilar.

**Hecho:**
- Creado `docs/CODE_REVIEW_2026-12-03.md` con resumen ejecutivo, tabla y detalle de **36 hallazgos** (**7 Alta**, **19 Media**, **10 Baja**) en 7 categorías: bugs, invariantes/seguridad, rendimiento en Tab A11, simplificación, estructura, build/dependencias y documentación.
- Principales riesgos detectados: `BUG-01` (`AndroidView.update` reinicializa mapa y acumula listeners en cada recomposición), `PERF-01` (`MapScreen` recompone cada 500 ms incluso por `currentSpeedKmh` muerto), `BUG-02` (doble `mapView.onDestroy()`), `BUG-04` (colisión de claves TTS / maniobras pasadas / race en `fetchRoute`), `INV-01` (`KeyboardKey` usa `DISPLAY_BG` fuera de `DisplayBox`) y `BUILD-01` (`release` sin R8 con `material-icons-extended` completo).
- Creado `docs/IMPROVEMENT_PLAN.md` con 15 tareas atómicas (`IMP-01` a `IMP-15`) organizadas en 4 fases (Fase 0: bugs Alta, Fase 1: invariantes y limpieza, Fase 2: modularización paso a paso de `MainActivity.kt`, Fase 3: rendimiento y build release), respetando todas las decisiones bloqueadas del proyecto.
- Agregada la sección "Plan de mejoras de código" en `docs/MASTER_PLAN.md` apuntando a `docs/IMPROVEMENT_PLAN.md`.

**Pendiente:**
- Ejecutar `docs/IMPROVEMENT_PLAN.md` tarea por tarea (comenzando por Fase 0: `IMP-01`, `IMP-02`, `IMP-03`), validando cada commit en la Tab A11 con `Shift+F10`.

**Refs:** `docs/CODE_REVIEW_2026-12-03.md`, `docs/IMPROVEMENT_PLAN.md`, commit `docs: code review completo y plan de mejoras (Gemini 4 Neon)`.

---

## 2026-11-16 — Búsqueda de destino: overlay full-width del mapa, bottom bar visible, toggle con DESTINO

**Qué:** Eliminar el `ModalBottomSheet` (traía el drag-handle blanco arriba y el padding de la gesture bar abajo, no coherente con la estética de la app) y reemplazar por un overlay negro sólido que ocupa todo el ancho y toda la altura del mapa (sin tapar el bottom bar inferior de 48dp). La metáfora es "el botón DESTINO se expande en teclado".

**Hecho:**
- Nuevo overlay custom dentro del `Box` principal, posicionado con `Alignment.TopCenter`, `fillMaxSize()` con `padding(bottom = 48.dp)` para dejar ver el bottom bar. Declarado antes del bottom bar para que éste quede encima.
- Fondo negro sólido (`Color.Black`), sin drag handle, sin insets de system bars.
- Layout interno: input display → status → `Box` con `weight(1f)` para los resultados (ocupan el espacio sobrante y hacen scroll si hay muchos) → `CustomKeyboard` abajo con su altura natural.
- Toggle: tap en DESTINO del bottom bar cambia `showSearchSheet = !showSearchSheet` (D1).
- Sin botón X aparte (D1).
- Sin animación (D3). Pulido futuro con `AnimatedVisibility` slide-up.
- La etiqueta "Destino" no cambia al estar abierto el teclado (D4).
- Al seleccionar un resultado: se cierra el overlay, limpia `searchQuery` y traza la ruta (comportamiento idéntico al anterior).

**Pendiente:**
- Posible edge case: si el usuario abre el teclado y YA hay una ruta activa, el bottom bar es de 96dp (no 48dp) y el padding del overlay quedaría corto. Hoy el DESTINO solo existe en el modo sin ruta, así que no se puede dar; tenerlo presente cuando introduzcamos "editar destino" en modo con ruta.
- Animación slide-up para la próxima versión.
- Verificar build en Android Studio (`Shift+F10`).

**Refs:** commit "feat: search overlay full-width sobre el mapa, bottom bar siempre visible".

## 2026-11-16 — Fix: RecordVoiceOver no vive en AutoMirrored

**Qué:** El build fallaba con `Unresolved reference 'RecordVoiceOver'` en el import y el uso.

**Hecho:**
- Cambiar el import y el uso a `Icons.Filled.RecordVoiceOver` (`AutoMirrored` solo tiene iconos con direccionalidad).
- `Backspace` se queda en `AutoMirrored` (ese sí tiene direccionalidad).

**Pendiente:** Verificar build en Android Studio (`Shift+F10`).

**Refs:** commit "fix: RecordVoiceOver no vive en Icons.AutoMirrored.Filled" (sigue a `1bf8472`).

## 2026-11-16 — Teclado custom con estética BMW + icono de comando de voz

**Qué:** El teclado custom adopta el mismo lenguaje visual del bottom bar (commit `09ecdac`): datos = display rojizo con texto acento, controles = icono blanco sobre negro. Además se reemplazan los emojis del mic y backspace por iconos vectoriales de Material.

**Hecho:**
- `KeyboardKey` ahora usa `DISPLAY_BG` + `DashTextStyles.accent(size)` (teclas = mini displays de dato). Se eliminan los params `backgroundColor` / `textColor`.
- Nuevo `KeyboardIconKey` para teclas de control (mic + backspace): fondo negro + icono blanco (`BUTTON_ICON`).
- Icono del mic: `Icons.AutoMirrored.Filled.RecordVoiceOver` reemplaza el emoji 🎙️. Es el estándar de Material para "voice command", mismo icono usado en botones del volante de autos modernos (silueta de perfil con ondas de voz saliendo de la boca).
- Icono del backspace: `Icons.AutoMirrored.Filled.Backspace` reemplaza el emoji ⌫, por coherencia con el mic y con el resto de la UI (vector icons en lugar de emojis).
- `ESPACIO` sigue como `KeyboardKey` (inserta un carácter, se lee como input de dato).

**Pendiente:** Verificar build en Android Studio (no compilado por el agente; si `RecordVoiceOver`/`Backspace` no resuelven, revisar la dependencia `material-icons-extended`).

**Refs:** commit `feat: teclado con estetica BMW y mic como RecordVoiceOver vector`.

## 2026-11-16 — Fix: Modifier.padding mezclaba `start` con `vertical`

**Qué:** Error de compilación en `MainActivity.kt:984:26` ("None of the following candidates is applicable"). La llamada `.padding(start = 8.dp, vertical = 4.dp)` mezclaba `start` (solo existe en el overload de 4 args: start/top/end/bottom) con `vertical` (solo existe en el overload de 2 args: horizontal/vertical), y Compose lo rechaza.

**Hecho:**
- Única ocurrencia, en el Row derecho (50%) de la rama sin ruta del bottom bar. Reemplazada por `.padding(start = 8.dp, top = 4.dp, bottom = 4.dp)` (padding equivalente con el overload de 4 args).
- Verificado con `grep -nE "\.padding\(start = .*, vertical = "` → sin resultados.

**Refs:** commit `fix: replace invalid padding(start=, vertical=) with padding(start=, top=, bottom=)`. Rompió en `09ecdac`.

## 2026-11-16 — Estética tipo tablero BMW: displays rojizos para datos, botones blancos para controles, labels blancos en el mapa

**Qué:** Shift estético grande. Inspirado en el tablero clásico BMW (foto que mandó Juan): los datos viven en "displays" con fondo rojo oscuro y texto rojo-acento (`#E60000`), los controles son icono blanco sobre negro sin fondo propio. En el mapa, los nombres de calles pasan a BLANCO para que la paleta roja del overlay no compita con la información del mapa; el acento rojo queda reservado para la línea de la ruta y los datos de la UI.

**Hecho:**
- **DashColors amplía:**
  - `DISPLAY_BG = Color(0xFF4A0000)` — fondo de los displays (rojizo oscuro, estilo instrument cluster BMW).
  - `BUTTON_ICON = Color.White` — tint para iconos de botones (X cancelar, volumen).
  - `ACCENT` queda igual, ahora usado para texto de displays y la flecha de maniobra.
- **Nuevo composable `DisplayBox { content }`** — wrapper que aplica fondo rojizo + rounded corners 4dp + padding interno configurable. Centra su contenido. Puede recibir `.clickable {}` externamente cuando el display también funciona como botón (ej. "Destino").
- **Mapa: street labels en blanco:**
  - En `setStyle` block: `PropertyFactory.textColor(Color.parseColor("#FFFFFF"))` (antes `DashColors.ACCENT_HEX`). Mantiene halo negro grueso 4.0f + blur 1.0f para contraste.
- **Bottom bar con ruta (96dp):**
  - Izquierda: flecha de maniobra grande (sin fondo, tint ACCENT) + DisplayBox pequeño con "A {d}m" + DisplayBox grande con la instrucción (2 líneas, centered).
  - Derecha superior: DisplayBox con "HH:mm · N min · X km" + botón X (icono blanco en 64dp clickable box, sin fondo).
  - Derecha inferior: DisplayBox con "Por {calle}" + botón volumen (icono blanco).
- **Bottom bar sin ruta (48dp):**
  - Izquierda: DisplayBox clickable con "Destino" + lupa (lupa sigue en ACCENT porque el display entero es el "botón" visualmente).
  - Derecha: DisplayBox con "Por {calle}" + botón volumen blanco.

**Reglas de color aplicadas:**
- "Dato" → DisplayBox (fondo rojizo) + texto `DashTextStyles.accent(size)` (rojo).
- "Control puro" (X, 🔊) → sin fondo, `tint = BUTTON_ICON` (blanco).
- "Control+dato híbrido" (Destino clickable) → DisplayBox + icono interno en ACCENT. El display en sí es el affordance clickable.
- Flecha de maniobra → ACCENT sin fondo (es el "dato principal" que se mira primero; grande + rojo = alta jerarquía visual).

**Pendiente:**
- Probar en la tablet y ajustar `DISPLAY_BG` si el `#4A0000` se ve muy oscuro o muy visible en el panel cálido.
- Evaluar si vale la pena dar más contraste al "A Xm" y al display de instrucción (padding/tamaños finos).
- Teclado custom NO fue tocado — iteración separada si querés aplicarle la misma estética.

**Refs:** commit `feat: BMW-inspired display aesthetic for bottom bar + white street labels`.

---

## 2026-11-16 — Centralizar TextStyle en `DashTextStyles`

**Qué:** Los `Text` de la UI repetían el mismo quinteto `color = ACCENT, fontSize = Xsp, fontWeight = Bold, fontFamily = Monospace` en 8 lugares distintos. Cambiar la tipografía global requería tocar cada call.

**Hecho:**
- Nuevo `object DashTextStyles` con 3 fábricas:
  - `accent(sizeSp: Int): TextStyle` — rojo acento + bold + mono (el "primary" de la app)
  - `gray(sizeSp: Int): TextStyle` — gris + mono, para textos secundarios tipo status
  - `white(sizeSp: Int): TextStyle` — blanco + mono, para contenido neutral (search results, input placeholder)
- Un `BASE_MONO = TextStyle(fontFamily = FontFamily.Monospace)` interno + `.copy()` para no repetir el fontFamily en cada factory.
- Migrados los 8 `Text`:
  - "A {d}m" bajo el icono de maniobra → `accent(13)`
  - Instrucción de maniobra (2 líneas) → `accent(20).copy(lineHeight = 26.sp)` + `maxLines = 2`
  - "HH:mm · N min · X km" → `accent(16)` + `textAlign Center`
  - "Por {calle}" en bar con ruta y sin ruta → `accent(18)`
  - "Destino" (sin ruta) → `accent(20)`
  - Input display del teclado → `gray(18)` si blank, `white(18)` si tiene texto
  - Status del search → `gray(12)`
  - Rows del search result list → `white(14)`
- `KeyboardKey` NO migrado: su `fontSize`/`color` son parámetros del composable (por diseño) y la fábrica no encaja.

**Impacto:** cambiar fuente global = 1 línea. Textos consistentes por regla no por disciplina. Comportamiento idéntico (los pixels se renderizan igual).

**Refs:** commit `refactor: centralize TextStyle in DashTextStyles object`.

---

## 2026-11-16 — Backoff exponencial en el loop de reverse geocode

**Qué:** Si la conexión a Nominatim está rota (sin internet, servidor caído, timeout), el loop reintentaba cada 3 s indefinidamente. Esto consume batería (coroutine activa, request, parse) y es poco respetuoso con el servicio cuando el fallo se prolonga.

**Hecho:**
- Variable local `consecutiveFailures: Int` dentro del `LaunchedEffect`.
- Delay efectivo: `3000L shl consecutiveFailures` → 3 s, 6 s, 12 s, 24 s, 48 s (capped en 48 s con `coerceAtMost(4)` sobre el exponente).
- Se distingue "intentó y falló" (incrementa) vs "no intentó porque no se movió" (resetea el contador, parked = estado saludable).
- Se resetea en el primer éxito, volviendo a 3 s inmediatamente.

**Notas:**
- `fetchCurrentStreet` retorna `null` tanto en falla de red como en "no hay calle acá" (ej. ruta sin OSM). Para simplicidad, ambos casos cuentan como falla y disparan backoff. No es ideal pero es benigno — en zonas sin calles cercanas, retrás los retries lejos de ser malo.
- Aplicable solo a este loop. Los otros loops activos (speed polling cada 500 ms, TTS loop cada 2 s, next maneuver cada 500 ms) no hacen red.

**Pendiente:** E.

**Refs:** commit `perf: exponential backoff on reverse geocode failures`.

---

## 2026-11-16 — Skip reverse geocode cuando la posición no cambió significativamente

**Qué:** El loop de reverse geocode (Nominatim) corría cada 3 s incondicionalmente, incluso con el auto parado (semáforos, tráfico lento, estacionado). Nominatim tiene una política de uso razonable (<1 req/s por usuario) y además es trabajo desperdiciado porque el nombre de la calle no cambia si no te moviste.

**Hecho:**
- Variables locales `lastGeoLat`, `lastGeoLon` dentro del `LaunchedEffect` (se descartan si la Composition se desmonta).
- Antes de llamar `fetchCurrentStreet`, se calcula `haversineMeters(lastGeoLat, lastGeoLon, currentLat, currentLon)` y solo se llama si > 30 m.
- Cuando el geocode responde con éxito (`street != null`), se actualizan `lastGeoLat`/`lastGeoLon` como "última posición geocodeada".
- Inicio: `Double.NaN` como marcador de "nunca geocodeado todavía" — primera iteración siempre dispara.

**Impacto esperado:** con el auto parado, ~0 requests a Nominatim en lugar de 20/minuto. Con auto en movimiento lento (<10 m/s), request cada ~3-6 segundos efectivos. Con auto rápido, cada 3 s como antes. Mejora especialmente la vida de la data móvil y el respeto a los términos de Nominatim.

**Pendiente:** D, E.

**Refs:** commit `perf: skip reverse geocode when user hasn't moved 30m+`.

---

## 2026-11-16 — Sliding window para búsqueda de closestShapeIdx

**Qué:** El loop de "próxima maniobra" (cada 500 ms) recorría TODA la geometría de la ruta para encontrar el punto más cercano al usuario. En rutas largas (SF→Rosario tiene cientos de puntos, SF→BA miles) esto es trabajo redundante porque el usuario normalmente avanza linealmente.

**Hecho:**
- Nuevo state `lastClosestShapeIdx: Int` (mutableIntStateOf) que persiste el índice encontrado la vez anterior.
- El loop ahora busca primero en una ventana `[max(0, last-5), min(size-1, last+50)]`: 5 puntos hacia atrás (por si el fix GPS retrocedió un poco) y 50 adelante (cubre varios cientos de metros de ruta en avance normal).
- Si la distancia mínima en la ventana es > 100 m, se asume que el usuario se desvió de la ruta o está en un reroute y cae a búsqueda completa como fallback.
- El state se resetea a 0 en los dos puntos donde la ruta cambia: al setear una ruta nueva (en el handler del search result) y al cancelar la ruta activa (en el botón X).

**Impacto esperado:** en navegación normal, la búsqueda baja de O(n) a O(55) por tick, independiente del largo de la ruta. En rutas largas de ~1000+ puntos es 20× más rápido. Comportamiento visible = idéntico.

**Pendiente:** C, D, E.

**Refs:** commit `perf: sliding window for closestShapeIdx lookup`.

---

## 2026-11-16 — Remover `ColorCalibrationScreen` muerto

**Qué:** Borrado del composable `ColorCalibrationScreen` que no se usa desde que decidimos el color final (`#E60000`). Ocupaba 45 líneas al principio del archivo y confundía al lector.

**Hecho:**
- Eliminada la función `@Composable fun ColorCalibrationScreen(modifier: Modifier)` completa (de línea 122 a ~166 pre-refactor).
- Si en el futuro hace falta volver a calibrar un color, se re-crea localmente — la lógica es trivial (una `Column` con 8 `Box` de 70dp cada uno).

**Pendiente:** B, C, D, E del plan de mejoras con impacto.

**Refs:** commit `chore: remove unused ColorCalibrationScreen`.

---

## 2026-11-16 — Refactor de eficiencia y bug fixes seguros (sin cambio funcional)

**Qué:** Barrido de 10 mejoras al código que NO cambian la funcionalidad visible pero arreglan bugs sutiles, eliminan allocations en loops hot, cierran conexiones HTTP correctamente y reducen duplicación.

**Hecho:**
- **TTS init fix:** la referencia dentro del callback del `TextToSpeech` constructor usaba `tts.value` (null en ese momento) → ahora captura un `var ttsInstance` local por closure (Kotlin captura por referencia), garantizando que `.language = es-AR` se setee cuando el init callback dispara.
- **Constantes de tipos de maniobra:** `listOf(1,2,3)` y `listOf(4,5,6)` creados en cada tick del loop de maniobra (cada 500ms) → `private val START_MANEUVER_TYPES`, `DESTINATION_MANEUVER_TYPES` top-level, zero allocations.
- **Logs envueltos en `BuildConfig.DEBUG`:** `Log.d("RetroCarDash", "Search URL: ...")`, `"Response code: ..."`, `"Response body: ..."` → solo se emiten en builds debug. En release no interpolan strings ni imprimen el body completo.
- **`connection.responseCode` leído dos veces** en `searchPlaces` → reemplazado por la variable `responseCode` ya guardada.
- **`maneuverIcon` con casos duplicados:** `11 → TurnRight` y `10, 18, 20, 23 → TurnRight` en líneas separadas → agrupado en `10, 11, 18, 20, 23 → TurnRight`. Idem para TurnLeft, Navigation (slight), Refresh (u-turn + roundabout).
- **Helper `computeMapPadding(displayMetrics, hasRoute, isChaseView): IntArray`** + constantes `BAR_HEIGHT_NO_ROUTE_DP`, `BAR_HEIGHT_WITH_ROUTE_DP`, `CHASE_TOP_PADDING_RATIO` → reemplaza lógica duplicada en 3 lugares (`LaunchedEffect` de padding, `addOnMapClickListener`, `applyChaseView`).
- **`HttpURLConnection.disconnect()` en `finally`** en las 3 funciones de red (`searchPlaces`, `fetchRoute`, `fetchCurrentStreet`) → evita conexiones colgantes en el pool interno.
- **`spokenManeuvers.clear()` al cancelar ruta:** antes el set de IDs ya hablados nunca se limpiaba, por lo que una ruta nueva con la misma instrucción textual (ej. "Girar a la derecha") no era anunciada. Ahora se limpia junto con el reset del resto del estado de ruta.
- **`tts.value?.stop()` al desactivar `ttsEnabled`:** el botón de mute dejaba de disparar nuevos `speak()` pero el que estaba en curso seguía sonando hasta el final. Ahora se detiene inmediatamente.
- **`spokenManeuvers` thread-safe:** era un `mutableSetOf<String>()` ordinario que el LaunchedEffect podía `.add()` mientras el handler del botón cancelar lo `.clear()` desde el UI thread → `Collections.synchronizedSet(mutableSetOf())`.

**Pendiente:**
- Parte 3: 5 mejoras con impacto en comportamiento (borrar `ColorCalibrationScreen`, optimizar closest-shape-idx con ventana, skip reverse geocode en reposo, backoff exponencial, centralizar `TextStyle`).

**Refs:** commit `refactor: 10 safe efficiency and bug fixes (no functional changes)`.

---

## 2026-11-16 — Setup de documentación y workflow

**Qué:** Estandarización de documentación del repo siguiendo el patrón del proyecto `robert`: `AGENTS.md` en raíz + `docs/PROJECT_CONTEXT.md` + `docs/MASTER_PLAN.md` + `docs/IMPLEMENTATION_LOG.md`.

**Hecho:**
- `AGENTS.md`: reglas de arranque, invariantes (color único, sin Google Services, landscape fijo, teclado custom), reglas de seguridad (secrets en `local.properties`, logs con `BuildConfig.DEBUG`, `HttpURLConnection.disconnect()`), convenciones, scripts.
- `docs/PROJECT_CONTEXT.md`: stack completo con versiones, estructura del repo, organización interna de `MainActivity.kt` (16 bloques en orden), convenciones, dependencias críticas, variables de entorno, target físico (Tab A11, panel cálido), permisos, flujos clave (búsqueda, voz, próxima maniobra, Chase vs God).
- `docs/MASTER_PLAN.md`: visión por capas (navegación → OBD → servicios), estado actual v0.2 con checklist, roadmap v0.1 → v1.0, decisiones de arquitectura, dependencias externas.
- `docs/IMPLEMENTATION_LOG.md`: este archivo.
- `README.md`: actualizado a v0.2 con features reales (voz, voice input, Valhalla, Photon, layout unificado) — antes era v0.1 desactualizado.
- Workflow permanente: cada task nueva suma una entrada arriba de este archivo + commit + push a `main`.

**Pendiente:**
- Refactor de eficiencia y bug fixes (10 items identificados, próximo commit).
- Mejoras con impacto (A-E: borrar `ColorCalibrationScreen`, optimizar closest-shape-idx, skip reverse geocode en reposo, backoff en loops, centralizar `TextStyle`).

**Refs:** commit `docs: add AGENTS, docs/ structure and update README to v0.2`.

---

## 2026-11-11 — UI unificada, voz turn-by-turn, dictado y navegación mejorada

**Qué:** Rediseño completo del layout inferior, integración de voz (turn-by-turn + dictado), nombres de calles como carteles flotantes, Chase View automática al arrancar y al setear ruta. Centrado del mapa 80-20% relativo al área visible real.

**Hecho:**
- **Layout unificado:** panel inferior único de 50/50 (izquierda/derecha), altura condicional 48dp (sin ruta) / 96dp (con ruta). Sin ruta: "Destino 🔍" clickeable + "Por {calle}" + 🔊. Con ruta: icono grande de maniobra (75% alto) + "A {d}m" (25% alto) + instrucción hasta 2 líneas; a la derecha: hora de llegada + tiempo + distancia centrado, calle actual centrada, X y 🔊 alineados verticalmente contra la derecha.
- **Áreas táctiles:** botones (X, 🔊) son `Box` fillMaxHeight × 64dp con `.clickable`, no `IconButton` apretados.
- **Voz turn-by-turn TTS** (es-AR): avisa a 200-300m ("En X metros...") y a <50m ("doblar..."), con anti-repetición en set de ids.
- **Dictado por voz** con `RecognizerIntent` (es-AR): botón 🎙️ en fila inferior del teclado reemplaza a "BUSCAR". Texto reconocido va a `searchQuery` y Photon dispara con el mismo debounce.
- **Teclado custom reorganizado:** fila final `[🎙️] [ESPACIO wide] [⌫]`.
- **Lógica correcta de próxima maniobra:** usa `begin_shape_index` sobre el `closestShapeIdx` del usuario en la ruta (ya no la maniobra más cercana en línea recta, que mostraba la de inicio). Saltea tipos Start (1/2/3). Fallback a destino (4/5/6) al final de ruta.
- **Nombres de calles como carteles flotantes:** `SYMBOL_PLACEMENT_LINE_CENTER` (un label por calle), `TEXT_PITCH_ALIGNMENT_VIEWPORT` + `TEXT_ROTATION_ALIGNMENT_VIEWPORT` (siempre horizontales en pantalla), `textHaloWidth = 4.0f` + `textHaloBlur = 1.0f` (se despegan visualmente de las líneas).
- **Chase View forzada:** `applyChaseView()` función compartida. Llamada en: primer GPS fix al arrancar (`initialChaseApplied`), al setear ruta nueva (después de `fetchRoute` exitoso), al tap manual del mapa.
- **Centrado 80-20% sobre área visible:** `padding top = 0.6 × (screenHeight - barHeight)`, `padding bottom = barHeight`. God View: `padding top = 0` (dot centrado en área visible). Aplicado sincrónicamente en `map click listener` y en `applyChaseView` para evitar race con animateCamera.
- **Icono flechas:** vector `ImageVector` de Material (TurnLeft, TurnRight, TurnSharp, Straight, Flag, Refresh para rotonda/u-turn, SwapHoriz para merge), reemplazan los unicode arrows.
- **Color final:** `#E60000` (compensando el panel cálido de la Tab A11). Centralizado en `DashColors`.
- **Oculto nombre calle actual del mapa:** filtro con `Expression.not(Expression.eq(Expression.get("name"), currentStreetName))` para evitar duplicado con el widget inferior.
- **Tap en el mapa toggle Chase/God**: elimina el FAB de recenter.
- **Botón cancelar ruta más grande** (36dp touch, 24dp icon).

**Pendiente:**
- Nada bloqueante. La app está lista para probar en la calle.

**Refs:** commit `47a2382` ("feat: UI unificada, voz turn-by-turn, dictado y navegacion mejorada").

---

## 2026-11-10 — Teclado custom, Photon geocoder, color del tablero y UX del mapa

**Qué:** Primera ola de pulidos: reemplazo del geocoder Stadia Pelias (sin cobertura de Santa Fe) por Photon by Komoot, teclado custom que reemplaza el IME de Android, color del acento centralizado tras varias iteraciones, UX del mapa afinada.

**Hecho:**
- **Photon by Komoot** reemplaza Stadia Maps Pelias para geocoding. Fuzzy matching sobre OSM, cobertura completa de Argentina, sin API key. Encuentra "zuviria" → "José María Zuviría".
- `local.properties` + `BuildConfig` para inyectar `STADIA_MAPS_API_KEY` (gitignored, nunca committeada).
- **`DashColors` object** centraliza el acento. Cambiar color = 2 líneas.
- Iteración de color: `#FF4500` (muy naranja en la tablet) → `#FF3300` → `#FF1500` → `#FF0000` → `#E60000` (final, panel LCD de la Tab A11 es cálido).
- **`ColorCalibrationScreen`** composable para calibración visual futura (8 opciones lado a lado).
- **Nombre de calle actual oculto del mapa** (evita duplicado con widget "Por {calle}").
- **Botón cancelar ruta más visible** (36dp touch target).
- **Teclado custom Compose** (QWERTY + números + ñ + espacio + backspace + BUSCAR). Elimina la barra negra inferior de Android.
- **MapLibre 11.13.1** (16KB page alignment correcto para Android nuevos).

**Pendiente:**
- Voz turn-by-turn (próxima entrega).
- Dictado por voz (próxima entrega).
- Rediseño del layout inferior (próxima entrega).

**Refs:** commit `48bbe11` ("feat: teclado custom, Photon geocoder, color del tablero y UX del mapa").

---

## 2026-11-10 — v0.1 Prototipo inicial

**Qué:** Primera versión funcional de la app con mapa + GPS + Chase/God view + reverse geocode + display de velocidad.

**Hecho:**
- MapLibre 11.13.1 integrado con OpenFreeMap dark style.
- GPS tracking con dot blue, offset al 65% del top de la pantalla.
- Dos modos de cámara: Chase View (default, 3D, zoom 18, tilt 60°) y God View (2D, zoom 16, norte arriba).
- Toggle de modo con FAB arriba-izquierda.
- Display de velocidad en km/h abajo-izquierda.
- Nombre de la calle actual via Nominatim OSM reverse geocoding ("Por {calle}") abajo-centro.
- Fullscreen landscape immersive. `FLAG_KEEP_SCREEN_ON`.
- Sin Google Play Services.

**Pendiente:**
- Routing, buscar destino, voz, teclado custom, etc. (vienen en entregas siguientes).

**Refs:** commit inicial del repo.
