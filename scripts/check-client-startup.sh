#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
output="$(pwd)/build/client-smoke"
mkdir -p "$output"
game="$(mktemp -d "$output/game.XXXXXX")"
trap 'rm -rf "$game"' EXIT
mkdir -p "$game/xdg-data"

# runClient25 uses lwjgl3ify. Unset DISPLAY so the client can only use Wayland.
env -u DISPLAY -u WAYLAND_DISPLAY XDG_DATA_HOME="$game/xdg-data" \
    XDG_SESSION_TYPE=wayland SDL_VIDEO_DRIVER=wayland timeout --kill-after=10s 8m \
    wlheadless-run -c weston --renderer pixman -- \
    scripts/nix-gradle.sh --console=plain -PooenClientSmoke \
    "-PrunClientWorkingDirectory=$game" -x setupHotswapAgent25 runClient25 2>&1 | tee "$output/startup.log"

if ! grep -Fq 'OOEN client smoke: title screen drawn' "$output/startup.log"; then
    printf '%s\n' 'Minecraft exited before drawing the title screen.' >&2
    exit 1
fi
