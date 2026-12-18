#!/usr/bin/env bash
# Runs the StereoCraft GUI probe in a Prism instance, then puts the previous jar back.
#   guiprobe/run-probe.sh [--headless[=WxH]] [--no-sdlgpu] [--timeout=MIN] [script] [instance dir]
# Build the probe jar first: ./gradlew build -Pstereoscopic.guiprobe
#
# --headless   run the game in a headless gamescope (default 3840x1080) instead of on a monitor.
#              Needs the instance's Prism wrapper command set to guiprobe/probe-wrapper.sh.
# --no-sdlgpu  with --headless: run that launch on Angelica's GL backend instead of SDL GPU.
# --timeout    minutes before a hung run is killed (default 30).
set -euo pipefail
repo="$(cd "$(dirname "$0")/.." && pwd)"
headless=""
nosdlgpu=""
timeout_min=30
pos=()
for arg in "$@"; do
  case "$arg" in
    --headless) headless="3840x1080" ;;
    --headless=*) headless="${arg#--headless=}" ;;
    --no-sdlgpu) nosdlgpu="nosdlgpu" ;;
    --timeout=*) timeout_min="${arg#--timeout=}" ;;
    -*) echo "unknown option $arg" >&2; exit 2 ;;
    *) pos+=("$arg") ;;
  esac
done
script="$(realpath "${pos[0]:-$repo/guiprobe/gtnh-gui-matrix.txt}")"
inst="${pos[1]:-/gaming/prism/instances/GT New Horizons 2.9.2}"
id="$(basename "$inst")"
mods="$inst/.minecraft/mods"
jar="$repo/build/libs/stereoscopic-0.3.0.jar"
game_pat="java.*instances/$id"

unzip -qq -l "$jar" com/mitchellmarx/stereoscopic/guiprobe/StereoGuiProbe.class >/dev/null 2>&1 \
  || { echo "jar has no probe; build with -Pstereoscopic.guiprobe" >&2; exit 1; }
if pgrep -f "$game_pat" >/dev/null; then
  echo "instance '$id' is running; close it first" >&2; exit 1
fi
if [ -n "$headless" ]; then
  [[ "$headless" =~ ^[0-9]+x[0-9]+$ ]] || { echo "--headless size must be WxH" >&2; exit 2; }
  grep -q '^WrapperCommand=.*probe-wrapper.sh' "$inst/instance.cfg" \
    || { echo "instance wrapper command is not probe-wrapper.sh; headless would show on a monitor" >&2; exit 1; }
fi

stamp="$(date +%Y%m%d-%H%M%S)"
shopt -s nullglob
saved=()
for f in "$mods"/stereoscopic-*.jar; do
  mv "$f" "$f.pre-probe-$stamp.disabled"; saved+=("$f")
done
rm -f "$inst/.minecraft/stereoscopic-guiprobe.wrapped"
cp "$jar" "$mods/stereoscopic-probe.jar"
trigger="$inst/.minecraft/stereoscopic-guiprobe.run"
if [ -n "$headless" ]; then
  printf '%s\nheadless\n%s\n%s\n' "$script" "$headless" "$nosdlgpu" > "$trigger"
else
  echo "$script" > "$trigger"
fi
restore() {
  rm -f "$mods/stereoscopic-probe.jar" "$trigger" "$inst/.minecraft/stereoscopic-guiprobe.wrapped"
  for f in "${saved[@]}"; do mv "$f.pre-probe-$stamp.disabled" "$f"; done
  echo "restored previous jar(s)"
  if [ -z "${prism_was_running:-1}" ] && pgrep -x prismlauncher >/dev/null; then
    pkill -x prismlauncher && echo "closed the Prism window this run opened"
  fi
}
trap restore EXIT

# Prism stays open after the game exits; close it afterwards only if this run started it.
prism_was_running=""
pgrep -x prismlauncher >/dev/null && prism_was_running=1
echo "launching $id with $script${headless:+ (headless $headless)}"
prismlauncher --launch "$id" >/dev/null 2>&1 &
for _ in $(seq 1 120); do pgrep -f "$game_pat" >/dev/null && break; sleep 1; done
pgrep -f "$game_pat" >/dev/null || { echo "game did not start" >&2; exit 1; }
if [ -n "$headless" ] && [ ! -f "$inst/.minecraft/stereoscopic-guiprobe.wrapped" ]; then
  echo "game started without the headless wrapper (Prism did not apply it?); stopping it" >&2
  pkill -f "$game_pat" || true
  exit 1
fi
echo "game running; waiting for it to exit (timeout ${timeout_min}m)"
deadline=$(( $(date +%s) + timeout_min * 60 ))
while pgrep -f "$game_pat" >/dev/null; do
  if [ "$(date +%s)" -ge "$deadline" ]; then
    echo "timed out; stopping the game" >&2
    pkill -f "$game_pat" || true
    sleep 15
    pkill -9 -f "$game_pat" || true
    break
  fi
  sleep 5
done
latest="$(ls -td "$inst/.minecraft/screenshots/guiprobe"/*/ 2>/dev/null | head -1 || true)"
echo "output: ${latest:-none}"
if [ -n "$latest" ]; then cat "$latest/probe-log.txt"; fi
