#!/bin/bash
# Compila la app. La ruta de este proyecto es demasiado larga para las herramientas de Android, asi que se copia
# a UNA carpeta corta de trabajo y se compila alli.  Uso: construir.sh [tareas de gradle]
set -e
AQUI="$(cd "$(dirname "$0")" && pwd)"; B="${CARATULAS_BUILD:-$LOCALAPPDATA/Temp/caratulas-build}"; B="$(cygpath -u "$B")"
mkdir -p "$B/app"; rm -rf "$B/app/src"; cp -r "$AQUI/app/src" "$AQUI/app/build.gradle.kts" "$B/app/"
cp -r "$AQUI"/{gradle,gradlew,gradlew.bat,gradle.properties,build.gradle.kts,settings.gradle.kts} "$B/"
echo "sdk.dir=$(cygpath -m "$LOCALAPPDATA/Android/Sdk" | sed 's/:/\\:/')" > "$B/local.properties"
cd "$B"; JAVA_HOME='C:\Program Files\Java\jdk-17' ./gradlew --console=plain -q "${@:-:app:assembleCompletaDebug}"
