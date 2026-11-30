#!/usr/bin/env bash
set -euo pipefail

: "${OOEN_JDK_PATHS:?Run this script with nix develop}"
export VERSION="${VERSION:-0.0.0-dev}"

repo="$(git rev-parse --show-toplevel)"
commit="$(git -C "$repo" rev-parse HEAD)"
work="$(mktemp -d)"
cleanup() {
    for copy in first second; do
        if [[ -f "$work/$copy/.git" ]]; then
            git -C "$repo" worktree remove --force "$work/$copy"
        fi
    done
    rm -rf "$work"
}
trap cleanup EXIT

for copy in first second; do
    git -C "$repo" worktree add --detach "$work/$copy" "$commit"
    (
        cd "$work/$copy"
        options=(
            --no-daemon --no-build-cache --no-configuration-cache
            "-Porg.gradle.java.installations.paths=$OOEN_JDK_PATHS"
            -Porg.gradle.java.installations.auto-detect=false
            -Porg.gradle.java.installations.auto-download=false
            -Pkotlin.compiler.execution.strategy=in-process
        )
        if [[ "$copy" == second ]]; then options+=(--offline); fi
        ./gradlew "${options[@]}" assemble
    )
done

jar="build/libs/opera-omnia-ex-nihilo-$VERSION.jar"
sha256sum "$work/first/$jar" "$work/second/$jar"
cmp "$work/first/$jar" "$work/second/$jar"
