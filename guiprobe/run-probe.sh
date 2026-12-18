#!/usr/bin/env bash
# Runs the StereoCraft GUI probe in a Prism instance, then puts the previous jar back.
#   guiprobe/run-probe.sh [script] [instance dir]
# Build the probe jar first: ./gradlew build -Pstereoscopic.guiprobe
set -euo pipefail
repo="$(cd "$(dirname "$0")/.." && pwd)"
script="$(realpath "${1:-$repo/guiprobe/gtnh-gui-matrix.txt}")"
inst="${2:-/gaming/prism/instances/GT New Horizons 2.9.2}"
id="$(basename "$inst")"
mods="$inst/.minecraft/mods"
jar="$repo/build/libs/stereoscopic-0.3.0.jar"

unzip -l "$jar" | grep -q guiprobe/StereoGuiProbe.class \
  || { echo "jar has no probe; build with -Pstereoscopic.guiprobe" >&2; exit 1; }
if pgrep -f "java.*instances/$id" >/dev/null; then
  echo "instance '$id' is running; close it first" >&2; exit 1
fi

stamp="$(date +%Y%m%d-%H%M%S)"
shopt -s nullglob
saved=()
for f in "$mods"/stereoscopic-*.jar; do
  mv "$f" "$f.pre-probe-$stamp.disabled"; saved+=("$f")
done
cp "$jar" "$mods/stereoscopic-probe.jar"
echo "$script" > "$inst/.minecraft/stereoscopic-guiprobe.run"
restore() {
  rm -f "$mods/stereoscopic-probe.jar" "$inst/.minecraft/stereoscopic-guiprobe.run"
  for f in "${saved[@]}"; do mv "$f.pre-probe-$stamp.disabled" "$f"; done
  echo "restored previous jar(s)"
}
trap restore EXIT

echo "launching $id with $script"
prismlauncher --launch "$id" >/dev/null 2>&1 &
for _ in $(seq 1 120); do pgrep -f "java.*instances/$id" >/dev/null && break; sleep 1; done
pgrep -f "java.*instances/$id" >/dev/null || { echo "game did not start" >&2; exit 1; }
echo "game running; waiting for it to exit"
while pgrep -f "java.*instances/$id" >/dev/null; do sleep 5; done
latest="$(ls -td "$inst/.minecraft/screenshots/guiprobe"/*/ 2>/dev/null | head -1)"
echo "output: ${latest:-none}"
[ -n "$latest" ] && cat "$latest/probe-log.txt"
