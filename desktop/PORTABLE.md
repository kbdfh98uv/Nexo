# NexoAI escritorio nativo

Windows: extraé toda la carpeta y ejecutá Nexo.exe. No requiere instalar Python, Node, navegador ni GTK por separado. Conservá las DLL, certificados y directorios de recursos al lado del ejecutable. No es un único EXE estático.

Linux x86-64: extraé el tar.gz y ejecutá ./Nexo. Requiere GTK 3, libcurl y Jansson compatibles con Ubuntu 22.04; en Debian/Ubuntu: sudo apt install libgtk-3-0 libcurl4 libjansson4 (los nombres pueden variar). No necesita instalar Nexo ni abrir un navegador. No es un AppImage ni un binario universal.

Los chats y las preferencias se guardan en data junto al ejecutable (en Linux bin/data); si la carpeta no es escribible, se intenta usar el directorio de datos del usuario. No hay sincronización con Android. Las API quedan solo en memoria durante la sesión. El archivo apis.txt original contiene secretos: no se comparte ni se sube a GitHub.

Edición preliminar: aún no tiene todas las funciones de Android. No hay voz, dictado, favoritos, ramas, Markdown completo ni pruebas reales de API en CI. Las referencias de archivos adjuntos se envían en el turno actual y no se persisten; las imágenes generadas se guardan en el historial. El aspecto está inspirado en Android, no es una copia exacta.
