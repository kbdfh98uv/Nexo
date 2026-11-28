# NexoAI Android 4.7

Asistente nativo de Android (Java + Android Views y Markwon), sin WebView ni navegador integrado. Android 8.0 o superior. Usa la API Gemini de Google con una personalidad configurable propia, cuatro modos de asistencia y streaming SSE.

## Instalar

Desde Actions → Compilar Nexo Android, elegí una ejecución exitosa de la versión deseada. Descargá el artefacto Nexo-Android-APK, extraé app-debug.apk e instalalo. El APK de depuración puede utilizar una firma distinta en cada entorno: si Android rechaza una actualización, no desinstales la aplicación sin antes exportar tus conversaciones. El identificador de paquete se mantiene.

## Funciones

- Clave Gemini cifrada localmente con AES-GCM y Android Keystore; system prompt, preferencias e historial persistentes.
- Cuatro modos, razonamiento configurable para Gemini 3.1 Flash-Lite, temas y tamaño de fuente.
- Respuestas progresivas con Markdown, copiar, compartir, editar mensajes de texto y regenerar.
- Borradores de texto por chat, favoritos, historial buscable, búsqueda dentro de una conversación y exportación Markdown.
- Selección de varios adjuntos (imágenes, PDF y texto) en segundo plano; límite de 12 MiB de archivos por mensaje, máximo ocho por selección. Los adjuntos pendientes no se conservan al cambiar de conversación.
- Dictado a través del servicio de reconocimiento de voz instalado en Android, que puede tener sus propias políticas y usar la red; no se envía audio a Gemini desde NexoAI. Lectura de respuestas con una voz local en español del motor TTS de Android, si está instalada.
- Animaciones nativas y opción de reducir movimiento.

## Compilar

JDK 17, Android SDK 35, Android Gradle Plugin 8.7.3, Gradle 8.9. Ejecutar `gradle --no-daemon :app:assembleDebug` desde la raíz. El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions compila y ejecuta las pruebas del núcleo (SSE, modos y personalidad).

## Privacidad y limitaciones

La app no incluye telemetría propia. Los mensajes y adjuntos enviados se procesan mediante Gemini; el historial y borradores se almacenan en el espacio privado de la app. Las exportaciones incluyen texto y nombres de adjuntos, no los binarios ni la clave API. No hay sincronización con Windows. Los proveedores distintos de Gemini no están portados. La compilación CI no sustituye las pruebas funcionales y visuales en un dispositivo real; la disponibilidad de voz depende del dispositivo.

## Modelos y generación de imágenes (4.6)

- Tocá el encabezado de NexoAI para seleccionar modelos Gemini de texto; se conserva el modelo anterior al actualizar. La compatibilidad, cuota y facturación dependen de la cuenta y del modelo. Los modelos personalizados usan el razonamiento predeterminado si no hay una configuración conocida.
- El compositor muestra un selector de imagen y otro de salida automática, imagen o texto. Cloudflare usa FLUX.2 Klein 9B por defecto; permite seleccionar Klein 4B, Dev o Schnell. FLUX.2 usa multipart y admite hasta cuatro referencias reducidas localmente a un máximo de 480 px por lado, más formatos cuadrado, horizontal, vertical o compacto. Schnell no edita imágenes ni usa dimensiones personalizadas. Gemini Image es una opción explícita alternativa.
- Configuración → Conexión → Proveedor de imágenes: Account ID y token Workers AI de Cloudflare. El token se cifra con Android Keystore. No hay cambios automáticos a servicios de pago. La generación requiere confirmación y el límite gratuito es compartido por la cuenta. El historial local guarda imágenes generadas, pero las copias JSON son de texto y no incluyen imágenes ni credenciales.
- Las imágenes se generan en servidores remotos, no en el teléfono. Se requiere conexión a Internet. No se ha realizado una prueba de API con credenciales reales en CI.

## Importación local de claves (4.7)

En Configuración → Conexión → Importar APIs desde .txt, seleccioná un archivo UTF-8 con este formato:

```text
Gemini
API: TU_CLAVE_GEMINI
Cloudflare
API: TU_TOKEN_CLOUDFLARE
ID: TU_ACCOUNT_ID
```

Se valida que estén los tres valores, sin mostrar las claves. Confirmar reemplaza ambas credenciales cifradas y selecciona Cloudflare para imágenes. No se realiza ninguna llamada de red al importar. El TXT original contiene secretos en claro: no subirlo al repositorio ni adjuntarlo al chat. La validación de formato no comprueba si las credenciales son válidas ante los proveedores.

## Asistente multimodal integrado (4.8)

En Auto, Gemini recibe el contexto y una función declarada `create_image`. Puede pedir una imagen nueva o una edición, incluso con solicitudes breves referidas a la conversación. NexoAI valida los argumentos y confirma el proveedor y el consumo antes de ejecutar la herramienta visual. Conserva la descripción contextual y el resultado real en el mismo historial. El texto de confirmación de Cloudflare se prepara con Gemini, sin una segunda llamada al modelo. No se ejecuta JSON escrito en texto ni se inventan resultados. El historial textual conserva la descripción de imágenes generadas, no sus píxeles para análisis; adjuntá la imagen si necesitás analizarla. Se conserva la salida manual y la ruta directa de imágenes si no hay clave Gemini. Cada llamada de orquestación consume cuota de Gemini; la imagen consume la cuota del proveedor elegido. No se ha realizado una prueba de API real en CI.

## Chat minimalista (4.9)

- Configuración → Asistente reúne los modelos de texto e imagen, tipo de respuesta, modo de asistencia y razonamiento. El tipo de respuesta manual sigue siendo para el próximo mensaje; luego vuelve a Auto.
- El compositor tiene tres elementos: `+` para adjuntar, dictar, ampliar el editor y acceder a ideas; campo de texto; enviar/detener.
- Mantené presionado un mensaje para copiar, seleccionar texto o editar. Las respuestas también tienen acciones por pulsación prolongada. Tocá el título para buscar y administrar el chat. Tocá una imagen para ampliarla o mantenela presionada para guardarla.

## Personalización y código (5.0)

Configuración → Apariencia incluye seis fondos (incluido hexadecimal personalizado), degradado opcional, cinco familias tipográficas del sistema y tamaño de chat de 12 a 28 sp. Los colores se adaptan al tema claro/oscuro para conservar legibilidad. Las respuestas con bloques de código de nivel superior muestran tarjetas monoespaciadas con copiar y descargar por bloque. Los bloques anidados y los bloques de mensajes del usuario también están accesibles desde la pulsación prolongada. La lectura en voz alta excluye bloques de código Markdown, código en línea y HTML; el texto sin marcado puede seguir leyéndose. Las preferencias se guardan localmente.

## Interfaz visual (5.1)

La bienvenida incluye una ilustración vectorial original dibujada con Canvas y cuatro accesos visuales. Configuración incorpora pestañas con iconos, tarjetas del asistente, una vista previa del chat, muestras de fondo y tipografía, y un selector ilustrado de formato FLUX.2. Las herramientas del compositor son una cuadrícula compacta; los menús contextuales e historial usan iconos. No hay nuevas dependencias ni recursos gráficos externos.

## Navegación compacta (5.2)

Título integrado en el encabezado, estados de finalización ocultos, progreso y errores visibles. Historial con favoritos, hoy, ayer, últimos 7 días y anteriores; las conversaciones sin fecha previa quedan en Anteriores. Pulsación prolongada para administrarlas. Diálogos de hasta 600 dp y tarjetas de imagen redondeadas. Sin nuevas dependencias.


## Windows, Linux y HTML (edición experimental)

Windows y Linux tienen cliente de escritorio **compilado en C**, con GTK 3, Cairo, libcurl y Jansson. No usan navegador, servidor local, Electron, WebView, Python ni Node en ejecución. Los assets CSS y SVG se compilan como GResource; la bienvenida también se dibuja con Cairo. La paleta y estructura reproducen el diseño verde de Android.

En Actions → **Compilar Nexo multiplataforma nativo** se generan:
- Nexo-Windows-x64: extraé toda la carpeta, ejecutá Nexo.exe. Incluye DLL y recursos de GTK.
- Nexo-Linux-x64: extraé el tar.gz y ejecutá ./Nexo. Incluye GTK 3, libcurl, Jansson y dependencias enlazadas; requiere glibc compatible con Ubuntu 22.04 y una sesión gráfica. No requiere instalar Nexo.
- Nexo-HTML: abrí index.html en un navegador moderno. Edición separada; las llamadas directas a las API dependen de CORS.

Compilación de escritorio: make -C desktop, make -C desktop test. Dependencias de desarrollo: compilador C, pkg-config, GTK 3, libcurl, Jansson y glib-compile-resources. En Windows, MSYS2 UCRT64. CI prueba el núcleo y el arranque gráfico. No se prueban credenciales reales. La versión Android queda intacta.

Para detalles y diferencias funcionales, ver [desktop/PORTABLE.md](desktop/PORTABLE.md). La edición HTML conserva claves en memoria y solo persiste el historial textual.
