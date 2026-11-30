#!/usr/bin/env bash
set -euo pipefail

: "${OOEN_JDK_PATHS:?Run this script with nix develop}"
export VERSION="${VERSION:-0.0.0-dev}"

exec ./gradlew \
    --no-daemon --no-build-cache --no-configuration-cache \
    "-Porg.gradle.java.installations.paths=$OOEN_JDK_PATHS" \
    -Porg.gradle.java.installations.auto-detect=false \
    -Porg.gradle.java.installations.auto-download=false \
    -Pkotlin.compiler.execution.strategy=in-process \
    "$@"
