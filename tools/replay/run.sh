#!/bin/sh
# Usage: tools/replay/run.sh list.txt   (see Replay.kt for the format)
set -e
LIB="${GRADLE_LIB:-/opt/gradle/lib}"
OUT="$(mktemp -d)"
STD=$(ls $LIB/kotlin-stdlib-[0-9]*.jar)
java -cp "$LIB/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath $STD -d "$OUT" core/src/main tools/replay/Replay.kt
java -cp "$OUT:$STD" ReplayKt "$1"
