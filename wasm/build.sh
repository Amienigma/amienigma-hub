#!/usr/bin/env bash
# Builds the studio toy: wasm/step808.cpp -> src/main/resources/static/wasm/step808.{js,wasm}
# Needs Emscripten (emsdk). Usage: source ~/emsdk/emsdk_env.sh && wasm/build.sh
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=src/main/resources/static/wasm
mkdir -p "$OUT"
em++ wasm/step808.cpp -O3 -std=c++17 \
  -sMODULARIZE=1 -sEXPORT_NAME=createStep808 -sENVIRONMENT=web \
  -sFILESYSTEM=0 -sDYNAMIC_EXECUTION=0 -sALLOW_MEMORY_GROWTH=0 -sINITIAL_MEMORY=16MB \
  -sEXPORTED_FUNCTIONS=_st_lanes,_st_steps,_st_set,_st_get,_st_set_bass_note,_st_preset,_st_render,_st_length,_st_freq_buffer,_st_viz \
  -sEXPORTED_RUNTIME_METHODS=HEAPU8,HEAPF32 \
  -o "$OUT/step808.js"
ls -l "$OUT"
