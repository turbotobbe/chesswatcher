#!/bin/sh
# Usage: sh tools/replay/run.sh <folder with the unzipped recording>
set -e
LIB="${GRADLE_LIB:-/opt/gradle/lib}"
OUT="$(mktemp -d)"
java -cp "$LIB/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
  -classpath "$(ls $LIB/kotlin-stdlib-[0-9]*.jar)" -d "$OUT" core/src/main tools/replay/Replay.kt
java -cp "$OUT:$(ls $LIB/kotlin-stdlib-[0-9]*.jar)" ReplayKt "$1"
