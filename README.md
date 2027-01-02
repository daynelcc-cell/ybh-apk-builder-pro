# YBH APK BUILDER PRO

Generador de una aplicación Android tipo WebView/Capacitor que abre una página HTTPS existente. No compila el sitio web dentro del APK: la aplicación necesita conexión a Internet para cargar la dirección configurada.

## Generar el APK

1. Abre **Actions → Build Android APK → Run workflow**.
2. Introduce la URL HTTPS, el nombre de la aplicación y el identificador Android.
3. Deja **Publish release** desactivado si solo quieres probar el APK.
4. Ejecuta el workflow y espera a que termine correctamente.
5. Descarga `Your-Bridge-Home.apk` desde el artefacto `android-apk`.

Los artefactos de prueba tienen una retención de 14 días.

## Enlace directo permanente mediante GitHub Releases

Para publicar una versión descargable fuera de los artefactos:

1. Ejecuta manualmente el workflow.
2. Activa **Publish release**.
3. Indica una etiqueta nueva, por ejemplo `v1.0.1`.
4. Espera a que el workflow termine correctamente.

Si la publicación termina bien, el APK se adjunta a GitHub Releases con el nombre `Your-Bridge-Home.apk`. El enlace de descarga de la versión más reciente sigue este patrón:

https://github.com/daynelcc-cell/ybh-apk-builder-pro/releases/latest/download/Your-Bridge-Home.apk

No compartas ese enlace como disponible hasta que exista una Release publicada y el archivo se haya verificado.

## Firma y limitaciones

El workflow genera un **APK debug**, firmado con la clave de depuración temporal de GitHub Actions. Es adecuado para pruebas e instalación manual, pero no equivale a una versión de producción firmada con una clave privada estable. No usar para actualizaciones de una app ya distribuida con otra firma ni para publicación en Google Play.

La app depende de la URL remota configurada. Si el sitio no está disponible o el dispositivo no tiene Internet, el contenido no podrá cargarse.
