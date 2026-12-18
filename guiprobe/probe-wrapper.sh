#!/usr/bin/env bash
# Prism "Wrapper command" for the GT New Horizons instance. Prism runs it as
#   probe-wrapper.sh <java> <args...>   with the working directory at the instance's .minecraft.
# Normal launches pass straight through. When run-probe.sh --headless armed the probe (the trigger
# file's second line is "headless"), the game runs inside a headless gamescope instead, so it
# renders at the virtual output's size with no monitor or glasses attached.
# Output size: WxH in the trigger's third line, default 3840x1080.
# A fourth line "nosdlgpu" (run-probe.sh --no-sdlgpu) runs that launch on Angelica's plain GL
# backend instead of SDL GPU, for mods that make raw GL calls SDL GPU can't serve.
trigger="${INST_MC_DIR:-$PWD}/stereoscopic-guiprobe.run"
if [ -f "$trigger" ] && [ "$(sed -n 2p "$trigger")" = "headless" ]; then
  size="$(sed -n 3p "$trigger")"; size="${size:-3840x1080}"
  w="${size%x*}"; h="${size#*x}"
  echo "[probe-wrapper] headless gamescope ${w}x${h}" >&2
  : > "${INST_MC_DIR:-$PWD}/stereoscopic-guiprobe.wrapped"   # run-probe.sh checks this
  if [ "$(sed -n 4p "$trigger")" = "nosdlgpu" ]; then
    args=()
    for a in "$@"; do
      [ "$a" = "-Dangelica.sdlgpu.enable=true" ] && a="-Dangelica.sdlgpu.enable=false"
      args+=("$a")
    done
    set -- "${args[@]}"
    echo "[probe-wrapper] SDL GPU backend off for this launch" >&2
  fi
  export ALSOFT_DRIVERS=null   # OpenAL Soft's null backend: headless runs make no sound
  exec gamescope --backend headless -W "$w" -H "$h" -w "$w" -h "$h" -- "$@"
fi
exec "$@"
