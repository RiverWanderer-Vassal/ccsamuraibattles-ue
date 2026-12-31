#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
# The scenario set-ups and notes are GMT Games' publisher material, so they are not in this public repository: they live in
# the private art repo (RiverWanderer-Vassal/art-gmt, cc-samurai-battles/scenarios). This fetches them (a shallow, sparse clone into
# ${VASSAL_ART_CACHE:-~/.cache/vassal-module-art}/art-gmt, never under iCloud, Dropbox or Documents; run again to update),
# checks cc-samurai-battles/MANIFEST.sha256, and copies them to engine/src/ccsbue/scenarios/, which is git-ignored, so the build and the tests find them where
# they always did. Needs read access to art-gmt (the owner's account).
set -euo pipefail
cd "$(dirname "$0")/.."
REPO=RiverWanderer-Vassal/art-gmt; GAME=cc-samurai-battles; SUB=$GAME/scenarios
CACHE=${VASSAL_ART_CACHE:-${XDG_CACHE_HOME:-$HOME/.cache}/vassal-module-art}; CACHE=${CACHE/#\~/$HOME}
case "$CACHE" in *"Mobile Documents"*|*[Dd]ropbox*|*/Documents/*|*/Documents) echo "refusing an art cache under iCloud, Dropbox or Documents: $CACHE"; exit 2;; esac
CLONE="$CACHE/art-gmt"; export GIT_TERMINAL_PROMPT=0
if [ ! -d "$CLONE/.git" ]; then
  mkdir -p "$CACHE"
  git clone -q --depth 1 --filter=blob:none --sparse "https://github.com/$REPO.git" "$CLONE"
  git -C "$CLONE" sparse-checkout set --no-cone "/$SUB/" "/$GAME/i18n/" "/$GAME/MANIFEST.sha256" "/$GAME/sources/classic-toolbar/" "/$GAME/sources/figures/"
else
  git -C "$CLONE" sparse-checkout add "/$SUB/" "/$GAME/i18n/" "/$GAME/MANIFEST.sha256" "/$GAME/sources/classic-toolbar/" "/$GAME/sources/figures/"
  git -C "$CLONE" fetch -q --depth 1 origin HEAD
  git -C "$CLONE" reset -q --hard FETCH_HEAD
fi
[ -d "$CLONE/$SUB" ] || { echo "no $SUB in $REPO"; exit 1; }
( cd "$CLONE/$GAME" && python3 - <<'PY'
import hashlib, os, sys
bad = n = 0
for line in open('MANIFEST.sha256', encoding='utf-8'):
    if not line.strip(): continue
    h, f = line.rstrip('\n').split(None, 1); f = f.lstrip('*').removeprefix('./')
    if not f.startswith(('scenarios/', 'i18n/')): continue
    n += 1
    if not os.path.isfile(f) or hashlib.sha256(open(f, 'rb').read()).hexdigest() != h:
        bad += 1; print('MANIFEST MISMATCH:', f)
if bad or not n: sys.exit(1)
print(f'manifest: {n} scenario and scenario-text files match')
PY
)
mkdir -p engine/src/ccsbue/scenarios
cp "$CLONE/$SUB"/* engine/src/ccsbue/scenarios/
echo "scenarios: $(ls engine/src/ccsbue/scenarios | wc -l) files from $SUB"
# The scenarios' text in the module's languages (art-gmt cc-samurai-battles/i18n): built into git-ignored bundles.
rm -rf tools/i18n/scen; mkdir -p tools/i18n/scen
if [ -d "$CLONE/$GAME/i18n" ]; then cp "$CLONE/$GAME/i18n"/*.scen.json tools/i18n/scen/ 2>/dev/null || true; fi
python3 tools/i18n/scen.py write >/dev/null && echo "scenario text: $(ls tools/i18n/scen | grep -vc "^en\.") languages from $GAME/i18n"
# The Classic Vassal look's toolbar icons (the classic 1.41 module's own, art-gmt cc-samurai-battles/sources/classic-toolbar):
# into art/ as cl_<name>, where ccsbue.vassal.ClassicToolbar looks for them
if [ -d "$CLONE/$GAME/sources/classic-toolbar/images" ]; then
  mkdir -p art; for f in "$CLONE/$GAME/sources/classic-toolbar/images"/*; do cp "$f" "art/cl_$(basename "$f")"; done
  echo "classic toolbar icons: $(ls art | grep -c '^cl_') in art/"
fi
# The Figures view's cut-outs (art-gmt cc-samurai-battles/sources/figures, fig_<block art name>.png): into art/ as they are
if [ -d "$CLONE/$GAME/sources/figures" ]; then
  mkdir -p art; for f in "$CLONE/$GAME/sources/figures"/fig_*.png; do cp "$f" art/; done
  echo "figure cut-outs: $(ls art | grep -c '^fig_') in art/"
fi
