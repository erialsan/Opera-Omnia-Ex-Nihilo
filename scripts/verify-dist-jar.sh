#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
version="${VERSION:-0.0.0-dev}"
jar="${1:-build/libs/opera-omnia-ex-nihilo-${version}.jar}"

if [[ ! -f "$jar" ]]; then
    printf 'Distribution JAR not found: %s\n' "$jar" >&2
    exit 1
fi

python3 - "$jar" <<'PY'
import struct
import sys
import zipfile

jar_path = sys.argv[1]
required_entries = [
    "LICENSE",
    "mcmod.info",
    "pack.mcmeta",
    "ooen/fundamentum/Fundamentum.class",
    "ooen/cribrum/Cribrum.class",
    "ooen/materia/Materia.class",
    "ooen/malleus/Malleus.class",
    "ooen/transmutatio/Transmutatio.class",
    "ooen/industria/Industria.class",
    "ooen/compressio/Compressio.class",
    "ooen/vita/Vita.class",
    "ooen/genesis/Genesis.class",
    "ooen/nexus/Nexus.class",
]

with zipfile.ZipFile(jar_path, "r") as zf:
    names = set(zf.namelist())
    missing = [entry for entry in required_entries if entry not in names]
    if missing:
        sys.exit(f"Missing required entries in {jar_path}: {missing}")

    class_count = 0
    bad_versions = []
    for name in names:
        if not name.startswith("ooen/") or not name.endswith(".class"):
            continue
        data = zf.read(name)
        if len(data) < 8 or data[:4] != b"\xca\xfe\xba\xbe":
            bad_versions.append((name, "invalid-magic"))
            continue
        _minor, major = struct.unpack(">HH", data[4:8])
        if major > 52:
            bad_versions.append((name, major))
        class_count += 1

    if class_count == 0:
        sys.exit(f"No ooen/ classes found in {jar_path}")
    if bad_versions:
        sys.exit(f"Non-Java-8 bytecode found in {jar_path}: {bad_versions[:10]}")

print(f"Verified distribution JAR {jar_path}: {class_count} ooen classes (all <= Java 8 / major 52).")
PY
