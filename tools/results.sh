#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
# Results tools (cc-ue-core docs/results.md): compile the core summariser, this game's engine and its hooks
# (results/src/ccsbue/results/CCSBResults.java), then run either the random-play proof or the summariser.
#   tools/results.sh soak <games per scenario>               random games on every scenario, summarised and checked
#   tools/results.sh summarise <vlogs or folders> [--csv f] [--out dir]
# Core: core/ at the pinned release (tools/sync-core.sh).
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd)
CORE=$ROOT/core
OUT=$ROOT/build/results; rm -rf "$OUT"; mkdir -p "$OUT"
[ -d "$ROOT/build/mod/ccsbue/engine" ] || "$ROOT/tools/dev_build.sh"
javac -nowarn -Xlint:none --release 11 -cp "$ROOT/build/mod" -d "$OUT" \
  $(find "$CORE/engine/src/ccue/results" -name '*.java') $(find "$ROOT/results/src" "$ROOT/results/test" -name '*.java') 2>&1 | grep -v "Picked up" || true
V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
CP="$OUT:$ROOT/build/mod:$V/*"   # VASSAL lib: XZ decoding of 3.8 saves and logs
case "$1" in
  soak) shift; java -cp "$CP" ccsbue.results.ResultsSoak "${1:-4}" $(ls "$ROOT"/engine/src/ccsbue/scenarios/*.txt | grep -v notes) ;;
  summarise) shift; java -cp "$CP" ccue.results.Summarise ccsbue.results.CCSBResults "$@" ;;
  *) echo "usage: tools/results.sh soak <n> | summarise <files...>"; exit 2 ;;
esac
