# nexo. 3.1 Android — adaptación inicial

Proyecto de aplicación Android nativa (Java + Android Views), sin WebView ni dependencias gráficas externas. Derivado de Nexo 3.1 para Windows: conserva literalmente sus cuatro perfiles de asistencia y adapta el protocolo Gemini REST/SSE. No es una recompilación del binario Win32. Android 8.0 o superior (API 26); sin bibliotecas nativas, no depende de una ABI específica.

## Compilar con GitHub (sin SDK local)

1. Extraer este ZIP, crear un repositorio en GitHub y subir **el contenido** de la carpeta, incluyendo `.github/workflows/android.yml`.
2. En Actions, seleccionar «Compilar Nexo Android» y ejecutar el workflow (también se ejecuta al hacer push).
3. Si termina correctamente, descargar el artefacto `Nexo-Android-APK`, extraer `app-debug.apk` e instalarlo en Android autorizando la instalación desde la fuente que corresponda. El APK debug está firmado con la clave de depuración del entorno de compilación; distintas claves pueden impedir actualizar una instalación anterior sin desinstalarla.

## Compilar con Android Studio

Abrir esta carpeta como proyecto Gradle. Usar JDK 17, Android SDK Platform 35, Android Gradle Plugin 8.7.3 y Gradle 8.9. Sincronizar y elegir Build > Build APK(s). Con Gradle 8.9 instalado y ANDROID_HOME configurado, ejecutar `build-android.bat` (Windows) o `./build-android.sh` (Linux/macOS). No se incluye Gradle Wrapper porque su binario no está disponible en este entorno. Resultado esperado: `app/build/outputs/apk/debug/app-debug.apk`.

## Uso previsto

Abrir Nexo, pulsar el engranaje y pegar una clave de Google AI Studio. La clave permanece en memoria durante la sesión y no se escribe en el historial. Se envían solicitudes HTTPS directamente a Google Gemini. Seleccionar Cotidiano, Entrenamiento, Liceo o Programación y el nivel de razonamiento. El selector de razonamiento se aplica al modelo Gemini 3.1 Flash-Lite. Para otro identificador de Gemini se omite el parámetro, a fin de no asumir compatibilidad. El historial se guarda en almacenamiento privado de la app; incluye contenido de archivos adjuntos. No se sincroniza con Windows. No hay telemetría propia. Google aplica sus propias condiciones y cuotas.

## Estado y limitaciones

- Código de la interfaz móvil, solicitudes Gemini, historial, búsqueda, temas, cuatro perfiles, razonamiento, adjuntos, copiar y regenerar: escritos, **sin validación Android**.
- Los proveedores distintos de Gemini, Markdown avanzado, voz, importación/exportación, favoritos y sincronización Windows/Android no están portados todavía.
- Sin APK en esta entrega: no hay Android SDK, Gradle, AAPT/D8 ni emulador instalados; el intento de descargar el SDK falló por falta de conectividad. El workflow incluido no fue ejecutado.
- Pruebas locales: perfiles y lector SSE con JDK, análisis sintáctico Java. No se verificaron enlace con APIs Android, UI, API real, instalación ni rendimiento. Es un proyecto alfa pendiente de compilación y pruebas en un dispositivo.
