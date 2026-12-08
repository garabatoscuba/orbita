#!/bin/bash
# Arma Orbita.apk sin Gradle: aapt2 (recursos) → javac → d8 (dex) → zipalign → apksigner.
# Uso: bash hacer.sh <orbita.html ya preparada con preparar.js> <salida.apk>
# Versiones (las pone publicar.js; si faltan, salen de la hora):
#   VC  número de versión de la app (30000000 + minutos desde el 1-1-2026: siempre sube)
#   VN  nombre de la versión (2026.12.08)
#   PAGINA, PAGINA_FECHA  versión del mapa que va dentro (aaMMddHHmm y 2026-12-08T10:30)
#   APP_FECHA  cuándo se armó la app
# Se firma con la llave de depuración de este equipo (~/.android/debug.keystore): las versiones nuevas tienen que ir
# firmadas con la misma llave para instalarse encima de las de antes.
set -e
PAG="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"; OUT="$2"
case "$OUT" in /*|?:*) ;; *) OUT="$(pwd)/$OUT";; esac
cd "$(dirname "$0")"
SDK="C:/Users/Alpha/AppData/Local/Android/Sdk"; BT="$SDK/build-tools/36.0.0"; JAR="$SDK/platforms/android-35/android.jar"
KS="$HOME/.android/debug.keystore"
AHORA=$(date +%s); BASE=$(date -u -d 2026-01-01 +%s)
VC=${VC:-$(( (AHORA - BASE) / 60 + 30000000 ))}
VN=${VN:-$(date +%Y.%m.%d)}
PAGINA=${PAGINA:-$(date +%y%m%d%H%M)}
PAGINA_FECHA=${PAGINA_FECHA:-$(date +%Y-%m-%dT%H:%M)}
APP_FECHA=${APP_FECHA:-$(date +%Y-%m-%dT%H:%M)}
rm -rf obra && mkdir -p obra/gen obra/clases obra/dex obra/assets
cp "$PAG" obra/assets/orbita.html
printf '{"pagina":%s,"paginaFecha":"%s","appFecha":"%s"}\n' "$PAGINA" "$PAGINA_FECHA" "$APP_FECHA" > obra/assets/version.json
"$BT/aapt2.exe" compile --dir res -o obra/res.zip
"$BT/aapt2.exe" link -o obra/base.apk -I "$JAR" --manifest AndroidManifest.xml -A obra/assets --java obra/gen \
  --min-sdk-version 24 --target-sdk-version 35 --version-code "$VC" --version-name "$VN" obra/res.zip
javac -nowarn -Xlint:-options -source 8 -target 8 -encoding UTF-8 -bootclasspath "$JAR" -classpath "$JAR" -d obra/clases \
  src/app/orbita/laboratorio/Principal.java $(find obra/gen -name '*.java')
"$BT/d8.bat" --release --min-api 24 --lib "$JAR" --output obra/dex $(find obra/clases -name '*.class')
# classes.dex dentro de la APK
powershell -NoProfile -Command "Add-Type -AssemblyName System.IO.Compression.FileSystem; \$z=[System.IO.Compression.ZipFile]::Open('obra/base.apk','Update'); [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(\$z,'obra/dex/classes.dex','classes.dex') | Out-Null; \$z.Dispose()"
"$BT/zipalign.exe" -P 16 -f 4 obra/base.apk obra/alineada.apk
"$BT/apksigner.bat" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey --out "$OUT" obra/alineada.apk
rm -f "$OUT.idsig"
"$BT/apksigner.bat" verify "$OUT"
echo "app $VN ($VC) · mapa $PAGINA"
