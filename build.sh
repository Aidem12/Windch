#!/bin/bash
# Builds the app. This project's path may be too long for the Android tools, so it is copied
# to ONE short work folder and built there.  Usage: build.sh [gradle tasks]
set -e
AQUI="$(cd "$(dirname "$0")" && pwd)"; B="${CARATULAS_BUILD:-$LOCALAPPDATA/Temp/caratulas-build}"; B="$(cygpath -u "$B")"
mkdir -p "$B/app"; rm -rf "$B/app/src"; cp -r "$AQUI/app/src" "$AQUI/app/build.gradle.kts" "$B/app/"
cp -r "$AQUI"/{gradle,gradlew,gradlew.bat,gradle.properties,build.gradle.kts,settings.gradle.kts} "$B/"
echo "sdk.dir=$(cygpath -m "$LOCALAPPDATA/Android/Sdk" | sed 's/:/\\:/')" > "$B/local.properties"
cd "$B"; JAVA_HOME='C:\Program Files\Java\jdk-17' ./gradlew --console=plain -q "${@:-:app:assembleCompletaDebug}"
