# Master Plan — Retro Car Dash

## Visión

Dashboard de navegación completo para auto, open source, pensado para una tablet dedicada en el torpedo. Tres capas:

1. **Navegación con mapa + voz** — hoy
2. **Datos del motor por OBD** — próxima ola (hardware pendiente)
3. **Servicios del auto** — favoritos, calendario, tráfico, radares, música, etc.

## Estado actual (v0.3.1)

Fase 1 **completa en escritorio/emulador**. Pendiente de validar en calle.

- ✅ Mapa MapLibre con OpenFreeMap dark + custom style
- ✅ GPS tracking con dot, Chase View 80-20%, God View centrado
- ✅ Toggle de vista tocando el mapa
- ✅ Barra inferior unificada con dos sub-paneles 50/50 (adaptable sin/con ruta)
- ✅ Buscador de destinos con Photon (fuzzy matching sobre OSM)
- ✅ Teclado custom retro con 🎙️ voice input
- ✅ Routing con Stadia Valhalla, ruta dibujada + ETA + tiempo + distancia
- ✅ Voz turn-by-turn en es-AR (TextToSpeech) con mute toggle
- ✅ Iconos de maniobra vectoriales (Material Icons)
- ✅ Próxima maniobra con metros que faltan y texto hasta 2 líneas
- ✅ Reverse geocoding de la calle actual (Nominatim)
- ✅ Chase View forzada al arrancar y al setear ruta nueva
- ✅ Favoritos persistentes con Room (acceso desde buscador, agregar desde long-press y search)
- ✅ Cache de última posición GPS en SharedPreferences (v0.3.1 completa) para distancias de favoritos sin fix fresco
- ✅ Aviso de falla GPS: ícono pixel-art de satélite tachado (naranja `#FF9500`) a la izquierda del botón DESTINO cuando no hay fix fresco (oculto si el GPS anda bien)
- ✅ Búsqueda dentro de la lista de favoritos (filtro case-insensitive por nombre o dirección con `CustomKeyboard`)

## Roadmap

| Etapa | Alcance | Estado |
|-------|---------|--------|
| **v0.1** | Prototipo: mapa + GPS + reverse geocode + Chase/God toggle | ✅ hecha (commit 11-10) |
| **v0.2 UX pulida** | Teclado custom, voz TTS, voice input, layout unificado, color final E60000 | ✅ hecha (commit 11-11) |
| **v0.2.1 Docs + cleanup** | Documentación (AGENTS/docs), refactor de eficiencia, cleanup código muerto | ✅ cerrada (2026-12-04) |
| **v0.3 Favoritos** | Destinos guardados (casa, trabajo, abuela) con nombre custom | ✅ hecha (2026-12-03) |
| **v0.3.1 Last-known-location** | Cache de última posición GPS en SharedPreferences para distancias de favoritos sin fix fresco | ✅ hecha |
| **v0.4 Mapas offline** | Toggle online/offline + PMTiles Argentina generado y copiado a tablet | pendiente |
| **v0.5 Lane guidance** | Flechitas de carril en la barra de próxima maniobra (datos ya en Valhalla) | ✅ hecha (2026-12-04) |
| **v0.6 OBD integration** | OBDLink CX BLE → datos del motor en pantalla (RPM, temp, voltaje) | pendiente hardware |
| **v0.7 Camera rear** | Soporte cámara trasera USB cuando engrana marcha atrás | pendiente hardware |
| **v0.8 Blaupunkt integration** | Control del estéreo Blaupunkt Frankfurt RCM 82 | pendiente hardware |
| **v1.0 Install day** | App 100% confiable en la calle + instalación final en auto | pendiente |

## Backlog menor

- **Sistema de telemetría completo** — futuro: cuando la app corre, va guardando un log estructurado (JSON lines o similar) de todo lo relevante: GPS, llamadas de red, errores, eventos de UI, uso de memoria, estado del location component. Se sincroniza automáticamente con el servidor casa (InfluxDB/Grafana o similar) cuando hay WiFi disponible. El log local actual en `/sdcard/Android/data/com.cpobaid.retrocardash/files/retrocardash_debug.log` es la base de esto y se podría expandir a un pipeline completo.
- Lane guidance con iconos compuestos (un carril con varias flechas simultáneas)
- Iconos y categorías para favoritos
- Sync de favoritos con fuente externa (Google Maps, otro)
- Dirección contínua en ruta larga → probar con dirección de instrucción muy larga para validar 2 líneas de texto
- iDrive-style controller (ESP32 USB HID) — mucho futuro
- Calendario como fuente de destinos sugeridos — futuro
- Alertas de tráfico / radares (HERE Traffic API o TomTom) — futuro
- Sincronización con servidor casa (InfluxDB + Grafana + PostGIS) — futuro

## Decisiones de arquitectura

- **Tablet-based, no RPi**: el "cerebro" es una Samsung Galaxy Tab A11. Un split RPi+ESP32 anterior fue descartado.
- **Sin cuenta Google en la tablet**: F-Droid + APKs via ADB. Objetivo: si roban la tablet no comprometen credenciales.
- **Mapa online por default + offline manual**: no se intenta auto-fallback inteligente. Simple y predecible.
- **Geocoder siempre online**: Photon offline requiere Elasticsearch + 2-4GB RAM, inviable en la Tab A11. Se consulta via BT tethering del celular.
- **Archivo único mientras cabe**: `MainActivity.kt` se mantiene como monolito hasta ~2500 líneas. Split cuando aparezca una segunda pantalla real.
- **Material Icons**: iconos de maniobra son vectoriales de Material (TurnLeft, TurnRight, Straight, Flag, etc.). No unicode arrows.
- **Color centralizado**: `DashColors.ACCENT` único. Cambiar color = 2 líneas.
- **80-20% para Chase View**: el centro visual del mapa está al 80% desde arriba del área visible (no 65% ni 50%). Da más espacio para ver la calle adelante.
- **Cámara y heading por tracking nativo de MapLibre**: `cameraMode = TRACKING_GPS`/`TRACKING` + `zoomWhileTracking`/`tiltWhileTracking`. No se usa `animateCamera` para seguir al dot — compiten entre sí.
- **Áreas táctiles 64dp**: todos los botones principales tienen área clickeable ≥48dp alto × 64dp ancho, para uso en auto con dedos.

## Dependencias externas

| Servicio | Rol | Plan |
|----------|-----|------|
| Stadia Maps Valhalla | Routing | Free tier (API key en `local.properties`) |
| Photon by Komoot | Geocoding | Público, sin key |
| Nominatim OSM | Reverse geocoding | Público, con User-Agent |
| OpenFreeMap | Map tiles | Público, sin key |

**Migración futura:** servidor casa propio corriendo Photon + Valhalla + tiles, consumido via WiFi cuando la tablet esté en casa.

## Plan de mejoras de código

El code review del repo ([CODE_REVIEW_2026-12-03.md](CODE_REVIEW_2026-12-03.md), 39 hallazgos tras la segunda revisión de Claude Opus 5.5: 2 Alta, 21 Media, 16 Baja) y el plan reordenado en tareas chicas están detallados en **[docs/IMPROVEMENT_PLAN.md](IMPROVEMENT_PLAN.md)**. El orden de ejecución prioriza impacto real manejando: **Fase 0** (bugs que se sienten manejando: voz, fallo silencioso de ruteo, búsqueda, ETA/contadores y ciclo de vida del mapa), **Fase 1** (invariantes, fixes chicos, íconos y limpieza), **Fase 2** (refactor de `MainActivity.kt` en 5 pasos) y **Fase 3** (rendimiento en Tab A11), dejando R8/release en postergado y recálculo de ruta (`NAV-01`) en backlog funcional. Cada tarea equivale a un commit atómico verificable con `Shift+F10` en la tablet.
