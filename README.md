# Órbita

El mapa de Órbita para el teléfono y la tableta Android. Es lo mismo que `Orbita.exe` en el ordenador: solo el mapa, sin los ajustes del laboratorio.

## Instalarla

En el teléfono o la tableta, abre este enlace en el navegador y luego abre el archivo que se baja:

**https://github.com/garabatoscuba/orbita/raw/HEAD/descargas/Orbita.apk**

- Android pedirá permiso para instalar apps desde el navegador (o desde Archivos). Actívalo y vuelve.
- Si sale Play Protect, toca «Instalar de todas formas»: la app no viene de la Play Store.
- Ábrela con internet la primera vez para que carguen las letras y los iconos.

Esto se hace una sola vez. Después se actualiza sola.

## Actualizarla

En la app, toca el botón **(i)** que está encima de los del zoom y luego **Actualizar**:

- Si solo cambió el mapa, la app lo baja y se pone en el momento, sin reinstalar nada.
- Si cambió la app, la baja y Android pide confirmar la instalación. La primera vez, Android pide además permiso para que Órbita instale su versión nueva.

Cuando hay algo nuevo, el botón lleva un punto. La app lo revisa sola al abrirse, como mucho cada 3 horas.

## Qué hay aquí

- `descargas/`: lo que bajan las apps. `version.json` dice qué versión hay; `orbita.html` es el mapa; `Orbita.apk` es la app.
- `android/`: el código de la app, que se arma sin Gradle (`hacer.sh`). `preparar.js` deja la página en solo el mapa, igual que el .exe, y le añade «Acerca de».
- `publicar.js`: arma y sube lo nuevo.

```
node publicar.js ruta/al/laboratorio.html
```

La app se firma con la llave de depuración del ordenador donde se arma (`~/.android/debug.keystore`). Las versiones nuevas tienen que salir firmadas con esa misma llave para instalarse encima.
