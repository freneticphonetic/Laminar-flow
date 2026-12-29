#!/usr/bin/env bash
# Desktop fallback for building an independently installable Workshop project.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
if [ "$#" != 4 ]; then
  echo "Usage: $0 project.workshop.json output.apk signing-keystore alias" >&2; exit 2
fi
PROJECT="$(realpath "$1")"; OUTPUT="$(realpath -m "$2")"; KEYSTORE="$(realpath "$3")"; ALIAS="$4"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
: "${SDK:?Set ANDROID_SDK_ROOT to your SDK}"
BUILD_TOOLS="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)"
test -x "$BUILD_TOOLS/apksigner" && test -x "$BUILD_TOOLS/zipalign"
readarray -t INFO < <(python3 - "$PROJECT" <<'PY'
import json,sys
p=json.load(open(sys.argv[1]))
assert p.get('formatVersion',1) in (1,2,3,4,5) and isinstance(p.get('objects'),list)
assert isinstance(p['id'],str) and isinstance(p['name'],str)
print(p['id'].replace('\n',' '));print(p['name'].replace('\n',' '))
PY
)
test "${#INFO[@]}" -eq 2
cd "$ROOT"
FLAGS=()
if [ "${GRADLE_OFFLINE:-1}" = 1 ]; then FLAGS+=(--offline); fi
./gradlew "${FLAGS[@]}" :runner:assembleRelease
TEMP="$(mktemp -d)"; trap 'rm -rf "$TEMP"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$TEMP" app/src/main/java/com/example/build/ApkTemplatePacker.java tools/PackRunner.java
PACKAGE="$(java -cp "$TEMP" PackRunner runner/build/outputs/apk/release/runner-release-unsigned.apk "$TEMP/unsigned.apk" "${INFO[0]}" "${INFO[1]}" "$PROJECT")"
"$BUILD_TOOLS/zipalign" -P 16 -f 4 "$TEMP/unsigned.apk" "$TEMP/aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "$ALIAS" --min-sdk-version 24 --out "$TEMP/signed.apk" "$TEMP/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose --min-sdk-version 24 "$TEMP/signed.apk"
"$BUILD_TOOLS/zipalign" -c -P 16 4 "$TEMP/signed.apk"
mkdir -p "$(dirname "$OUTPUT")"
cp "$TEMP/signed.apk" "$OUTPUT"
printf 'Built %s (%s)\n' "$OUTPUT" "$PACKAGE"
