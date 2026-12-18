#!/usr/bin/env bash
# Runs one of these StereoCraft probe scripts with GUI Probe (a separate dev mod), using this
# checkout's build in place of the instance's stereoscopic-*.jar for the run.
#   guiprobe/run-probe.sh [GUI Probe options] [script]     default script: gtnh-gui-matrix.txt
# Build both first: ./gradlew build here, and ./gradlew build in GUI Probe ($GUIPROBE_HOME,
# default /gaming/projects/mc_mods/GuiProbe). Options (--headless, --no-sdlgpu, --timeout,
# --instance) are GUI Probe's tools/run-probe.sh options.
set -euo pipefail
repo="$(cd "$(dirname "$0")/.." && pwd)"
probe_home="${GUIPROBE_HOME:-/gaming/projects/mc_mods/GuiProbe}"
jar="$repo/build/libs/stereoscopic-0.3.0.jar"
[ -f "$jar" ] || { echo "no $jar; run ./gradlew build" >&2; exit 1; }
opts=()
script=""
for arg in "$@"; do
  case "$arg" in
    -*) opts+=("$arg") ;;
    *) script="$arg" ;;
  esac
done
exec "$probe_home/tools/run-probe.sh" ${opts[@]+"${opts[@]}"} \
  "--swap=stereoscopic-*.jar=$jar" "${script:-$repo/guiprobe/gtnh-gui-matrix.txt}"
