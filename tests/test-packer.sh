#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$TMP" app/src/main/java/com/example/build/ApkTemplatePacker.java tests/ApkTemplatePackerTest.java tools/PackRunner.java
java -cp "$TMP" ApkTemplatePackerTest
