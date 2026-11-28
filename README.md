<div align="center">
  <img src="docs/logo.svg" width="92" alt="Logo de NexoAI" />
  <h1>NexoAI</h1>
  <p><strong>Tu asistente inteligente, en cualquier pantalla.</strong></p>
  <p>Un asistente de IA personalizable para Android, Windows, Linux y la web. Conversá, aprendé, programá y creá imágenes desde una misma interfaz.</p>
  <p>
    <a href="https://github.com/kbdfh98uv/Nexo/actions/workflows/android.yml"><img src="https://github.com/kbdfh98uv/Nexo/actions/workflows/android.yml/badge.svg?branch=main" alt="Android CI" /></a>
    <a href="https://github.com/kbdfh98uv/Nexo/actions/workflows/multiplatform.yml"><img src="https://github.com/kbdfh98uv/Nexo/actions/workflows/multiplatform.yml/badge.svg?branch=feature%2Fmultiplatform" alt="Multiplatform CI" /></a>
    <img src="https://img.shields.io/badge/Desktop-C%20%2B%20GTK-37c978" alt="C y GTK" />
    <img src="https://img.shields.io/badge/Android-8.0%2B-37c978" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Web-HTML%20%2F%20JS-158a72" alt="HTML y JavaScript" />
  </p>
  <p><a href="#descargas">Descargas</a> · <a href="#funciones">Funciones</a> · <a href="#configuración">Configuración</a> · <a href="#compilar">Compilar</a></p>
</div>

## Una interfaz pensada para cada pantalla

![NexoAI: captura real del escritorio con barra lateral y tarjetas](https://raw.githubusercontent.com/kbdfh98uv/Nexo/main/docs/screenshots/desktop.png)

*Vista de la compilación de escritorio del commit [1c12dd8](https://github.com/kbdfh98uv/Nexo/commit/1c12dd84b74e55c761d9774a427eb244f9dd3d97), capturada automáticamente en Linux con GTK y Cairo. La versión mostrada corresponde a la rama de desarrollo `feature/multiplatform`.*

![Detalle de las cuatro tarjetas del asistente](https://raw.githubusercontent.com/kbdfh98uv/Nexo/main/docs/screenshots/features.png)

*Detalle ampliado de la misma captura real: Crear imagen, Programar, Aprender y Explorar ideas. No son renders conceptuales.*

## Funciones

- **Conversación multimodal:** Gemini para texto con respuestas progresivas y generación de imágenes mediante Cloudflare Workers AI o Gemini Image.
- **Cuatro modos:** Cotidiano, Entrenamiento, Liceo y Programación.
- **Imágenes:** generación y edición con referencias en los modelos compatibles, previa confirmación del consumo de cuota.
- **Archivos:** imágenes, PDF y texto; hasta ocho adjuntos y 12 MiB por mensaje.
- **Código:** bloques monoespaciados con acciones para copiar y descargar.
- **Personalización:** temas, tipografía, tamaño del texto y preferencias del asistente.
- **Historial local:** conversaciones y exportación Markdown, sin servicio de sincronización propio.

### Plataformas

| Plataforma | Implementación | Requisitos y diferencias |
| --- | --- | --- |
| Android | Java, Android Views, Markwon | Android 8.0+. Voz, dictado, Markdown, favoritos y borradores. |
| Windows | C, GTK 3, Cairo | x64. Ejecutable portable con DLL y recursos incluidos. |
| Linux | C, GTK 3, Cairo | x86-64, glibc compatible con Ubuntu 22.04 y sesión gráfica. |
| Web | HTML, CSS y JavaScript | Navegador moderno. Un archivo HTML; sujeto a las políticas CORS de las API. |

Las aplicaciones de escritorio no usan Electron, WebView, Python ni un servidor local. La edición web es independiente.

## Descargas

Las compilaciones de GitHub Actions permiten probar las versiones sin compilar manualmente. Es posible que GitHub solicite iniciar sesión para descargar los artefactos; estos tienen una retención limitada.

| Plataforma | Descargar | Instrucciones |
| --- | --- | --- |
| Windows x64 | [Nexo-Windows-x64](https://github.com/kbdfh98uv/Nexo/actions/runs/46176528743/artifacts/15275678099) | Extraer toda la carpeta y ejecutar `Nexo.exe`. |
| Linux x64 | [Nexo-Linux-x64](https://github.com/kbdfh98uv/Nexo/actions/runs/46176528743/artifacts/15275681924) | Extraer el archivo y ejecutar `./Nexo`. |
| HTML | [Nexo-HTML](https://github.com/kbdfh98uv/Nexo/actions/runs/46176528743/artifacts/15276360049) | Extraer y abrir `index.html`. |
| Android | [Compilaciones APK](https://github.com/kbdfh98uv/Nexo/actions/workflows/android.yml) | Elegir una ejecución exitosa, extraer `app-debug.apk` e instalar. |

> Las descargas de escritorio y HTML de esta tabla son de una compilación verificada de la rama [feature/multiplatform](https://github.com/kbdfh98uv/Nexo/tree/feature/multiplatform). Para futuras versiones consultá [todas las compilaciones](https://github.com/kbdfh98uv/Nexo/actions/workflows/multiplatform.yml). Android se mantiene en su versión 5.2.

## Configuración

NexoAI utiliza tus propias credenciales de los proveedores. Abrí **Configuración → Conexión** y cargá las claves manualmente o importá un archivo `apis.txt` UTF-8:

```text
Gemini
API: TU_CLAVE_GEMINI
Cloudflare
API: TU_TOKEN_CLOUDFLARE
ID: TU_ACCOUNT_ID
```

- Gemini: [Google AI Studio](https://aistudio.google.com/apikey).
- Cloudflare: [Workers AI](https://developers.cloudflare.com/workers-ai/).
- Elegí los modelos, proveedor visual y modo de respuesta en **Configuración → Asistente**.

**No subas apis.txt al repositorio.** Las claves se cifran localmente en Android y se mantienen en memoria durante la sesión en escritorio y HTML. Las API requieren Internet y pueden generar cargos según el proveedor, modelo y cuenta.

## Compilar

### Escritorio: Windows y Linux

Usá la rama de desarrollo para el diseño más reciente.

```bash
git clone -b feature/multiplatform https://github.com/kbdfh98uv/Nexo.git
cd Nexo
make -C desktop
make -C desktop test
```

Dependencias de desarrollo: compilador C, pkg-config, GTK 3, libcurl, Jansson y glib-compile-resources. En Windows se utiliza MSYS2 UCRT64. Consultá [PORTABLE.md](https://github.com/kbdfh98uv/Nexo/blob/feature/multiplatform/desktop/PORTABLE.md) para el empaquetado.

### Android

Requiere JDK 17, Android SDK 35, Gradle 8.9 y Android Gradle Plugin 8.7.3.

```bash
gradle --no-daemon :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Al instalar una actualización de depuración, verificá la firma y exportá las conversaciones antes de desinstalar una versión anterior.

### HTML

Abrí `web/index.html` en un navegador moderno. No requiere compilación.

## Estructura

| Directorio | Contenido |
| --- | --- |
| `app/` | Aplicación Android |
| `desktop/` | Cliente nativo de escritorio y empaquetado portable |
| `web/` | Cliente HTML independiente |
| `docs/` | Documentación y capturas |
| `.github/workflows/` | Compilaciones y pruebas automatizadas |

## Privacidad y estado del proyecto

NexoAI no ejecuta los modelos localmente: los mensajes y adjuntos enviados se procesan en los servidores del proveedor seleccionado. No incorpora telemetría propia ni sincronización entre plataformas. El historial se guarda en el dispositivo; la versión HTML conserva el historial textual y no persiste los archivos binarios.

El cliente de escritorio y la edición web todavía están en desarrollo. Las funciones avanzadas de voz, favoritos y Markdown completo no tienen paridad entre plataformas. Aunque las últimas pruebas automáticas de compilación y arranque finalizaron correctamente, no incluyen llamadas con credenciales reales; queda pendiente perfeccionar el diseño en ventanas estrechas. No se declara una licencia de distribución hasta que el proyecto incluya un archivo LICENSE.

[Historial de desarrollo de Android](docs/android-history.md) · [Reportar un problema](https://github.com/kbdfh98uv/Nexo/issues)

---

<div align="center"><strong>NexoAI</strong> · Un espacio para pensar, aprender y crear.</div>
