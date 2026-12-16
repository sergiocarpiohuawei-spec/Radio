<p align="center"><img src="docs/logo.png" width="128" alt="Radio Carpio"></p>

# Radio Carpio

Radio en directo para Android, sin anuncios ni ventanas que interrumpan.

## Instalar

1. En el móvil, descarga **[apk/RadioCarpio.apk](apk/RadioCarpio.apk)** (botón de descarga de GitHub).
2. Ábrelo. La primera vez Android pedirá permiso para instalar apps desde el navegador: acéptalo.
3. Las siguientes versiones se instalan desde la propia app: **Ajustes → Buscar actualizaciones**.

## Qué hace

- 11 emisoras de serie (SER, COPE, Onda Cero, RNE, LOS40, Cadena 100, Europa FM, Rock FM, Kiss FM, Cadena Dial, Radio MARCA).
- Favoritas en cuadrícula: mantén pulsado para reordenar o quitar.
- Explorar: más de 1.700 emisoras españolas ([Radio-Browser](https://www.radio-browser.info)) con filtros por zona y género.
- Añadir emisoras pegando su enlace.
- Chromecast, altavoces Google/Nest y grupos de altavoces.
- Notificación, pantalla de bloqueo y Android Auto.
- Si una emisora se cae, busca otro enlace sola.
- Temporizador para dormir y despertador.

## Publicar una versión nueva

1. Añade la versión arriba del todo en `CHANGELOG.md` (`## 0.4 — fecha` y una lista de novedades) y sube la versión en `app/build.gradle.kts`.
2. Compila el APK firmado con la clave de Radio Carpio (`./gradlew assembleRelease` con `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS=radiocarpio` y `KEY_PASSWORD`).
3. Ejecuta `python3 tools/publicar.py`: copia el APK a `apk/RadioCarpio.apk` y regenera `version.json`.
4. Sube los cambios a `main`. La app lee `version.json` y ofrece la actualización con las novedades acumuladas.

Guarda una copia de la clave de firma: sin ella las versiones nuevas no se instalan encima.
