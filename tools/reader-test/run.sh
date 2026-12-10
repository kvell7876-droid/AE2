#!/bin/sh
# Checks LLibraryReader against the REAL bytecode of LLibrary's ModelBox (taken from a mod jar that bundles LLibrary, e.g. Mowzie's Mobs).
# It builds boxes with random origin / size / inflate / UV / mirror, reads them back and compares. Needs a JDK 21.
# usage: tools/reader-test/run.sh path/to/mowziesmobs-1_21_1-1_8_2.jar
set -e
JAR="$1"
[ -f "$JAR" ] || { echo "usage: $0 path/to/mod-jar-with-llibrary.jar"; exit 1; }
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$HERE/../.."
OUT="$(mktemp -d)"
unzip -q "$JAR" 'com/ilexiconn/llibrary/*' -d "$OUT/ll"
mkdir -p "$OUT/core" "$OUT/stubs" "$OUT/fake" "$OUT/main"
javac -d "$OUT/core" "$ROOT"/src/main/java/com/assetsextractor/core/*.java
javac -d "$OUT/stubs" $(find "$HERE/stubs" -name '*.java')
javac -cp "$OUT/stubs" -d "$OUT/fake" "$HERE"/fake/*.java
javac -cp "$OUT/core:$OUT/fake" -d "$OUT/main" "$HERE/Main.java"

java -cp "$OUT/main:$OUT/core:$OUT/fake:$OUT/stubs:$OUT/ll" Main
