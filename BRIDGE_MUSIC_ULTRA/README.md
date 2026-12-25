# BRIDGE MUSIC ULTRA — Android

Aplicación Android nativa independiente para reproducir música y vídeo local mediante AndroidX Media3. No utiliza Supabase, Cloudflare ni servicios de pago.

## Compilación
El workflow `.github/workflows/build-bridge-music-ultra.yml` compila el APK de depuración desde esta carpeta y lo publica como artefacto de GitHub Actions.

## Incluido
- Interfaz oscura premium con detalles dorados e icono adaptativo.
- Selector del sistema para archivos de audio y vídeo locales.
- Reproducción con Media3/ExoPlayer.
- Navegación Música, Vídeo, Biblioteca y Premium.
- Pantalla Premium informativa sin pagos activados.

## Pendiente
Escaneo automático de biblioteca, listas persistentes, ecualizador completo, subtítulos seleccionables, reproducción en segundo plano/pantalla bloqueada, Picture-in-Picture, pruebas en dispositivos y firma de versión release. La compatibilidad de formatos depende de los decodificadores Android.

## YOUR BRIDGE HOME identity

BRIDGE MUSIC ULTRA remains a standalone Android application. Its interface and launcher icon use the YOUR BRIDGE HOME navy-and-gold identity. The local music and video library remains on the device; no website integration, Supabase backend, paid service, or subscription is required.

## Herramientas locales añadidas

- Biblioteca con búsqueda, escaneo del dispositivo e importación manual.
- Favoritos, recientes y listas de reproducción persistentes.
- Cola editable, reproducción aleatoria, repetición y mini reproductor con progreso.
- Temporizador de apagado y ecualizador del sistema cuando el dispositivo lo admite.
- Reproductor de vídeo local mediante Media3.

La reproducción en segundo plano con servicio multimedia y controles de pantalla bloqueada sigue pendiente de implementación y pruebas. El temporizador funciona mientras la actividad permanece activa.
