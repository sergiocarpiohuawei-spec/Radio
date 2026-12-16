<p align="center"><img src="docs/logo.png" width="128" alt="Radio Carpio"></p>

# Radio Carpio

Radio en directo para Android, sin anuncios ni ventanas que interrumpan.

## Instalar

1. En el móvil, abre la página de **[Releases](../../releases/latest)** y descarga `RadioCarpio-X.Y.apk`.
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

1. Añade la sección de la versión arriba del todo en `CHANGELOG.md` (`## 0.2 — fecha` y una lista de novedades).
2. Crea y sube la etiqueta: `git tag v0.2 && git push origin v0.2`.
3. GitHub Actions compila el APK firmado y crea la Release con esas novedades; la app la detecta sola.

La firma usa los secretos del repositorio `KEYSTORE_BASE64` y `KEYSTORE_PASSWORD`. Guarda una copia de la clave: sin ella no se pueden publicar actualizaciones que se instalen encima.
