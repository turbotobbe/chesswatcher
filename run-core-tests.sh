#!/bin/sh
# Runs the logic tests with the Kotlin compiler that ships inside Gradle.
set -e
LIB="${GRADLE_LIB:-/opt/gradle/lib}"
OUT="$(mktemp -d)"
java -cp "$LIB/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
  -classpath "$(ls $LIB/kotlin-stdlib-[0-9]*.jar)" -d "$OUT" core/src
java -cp "$OUT:$(ls $LIB/kotlin-stdlib-[0-9]*.jar)" CoreTestKt
