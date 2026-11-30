#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
output="$(pwd)/build/client-smoke"
mkdir -p "$output"
game="$(mktemp -d "$output/game.XXXXXX")"
trap 'rm -rf "$game"' EXIT

# LWJGL 2 uses GLX on Linux. Run it inside Xwayland on the private Wayland compositor.
env -u DISPLAY -u WAYLAND_DISPLAY timeout --kill-after=10s 8m \
    wlheadless-run -c weston --renderer gl -- xwayland-run -- \
    scripts/nix-gradle.sh --console=plain -PooenClientSmoke \
    "-PrunClientWorkingDirectory=$game" runClient25 2>&1 | tee "$output/startup.log"

if ! grep -Fq 'OOEN client smoke: title screen drawn' "$output/startup.log"; then
    printf '%s\n' 'Minecraft exited before drawing the title screen.' >&2
    exit 1
fi
