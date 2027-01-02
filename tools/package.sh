#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
# Build build/CCSamuraiBattlesUltimate.vmod: engine + UI + VASSAL classes, scenarios, i18n, art (as built by build_art.py,
# copied unchanged; sounds in sounds/), buildFile, moduledata, CHANGELOG, CREDITS; no source in the module (core
# docs/repo-standard.md); the full source as a git bundle beside it. The package is checked by tools/package-check.py.
#   tools/package.sh [version]      (commit first: the bundle holds the committed history)
#   tools/package.sh [version] --guest  the Guest Module (as CCA UE #20), build/CCSamuraiBattlesUltimate-Guest.vmod: the
#     same code, name and version WITHOUT the set-up code (ccsbue/vassal/Setup, the stand-alone runner), the computer
#     players and the playable scenario library; it carries a browse catalogue instead (tools/java BrowseCatalogue). A check
#     fails the build if any set-up class or playable scenario gets in. No bundle.
#   VASSAL_LIB=<VASSAL lib folder>   (default: tools/vassal-lib.sh, VASSAL 3.8.1, as the other UE games)
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
[ -d "$V" ] || { echo "VASSAL lib not found at $V: set VASSAL_LIB"; exit 1; }
# default version: the one in the source (CCSBUEModule.VERSION), never a made-up one
VER=${1:-$(sed -n 's/.*public static final String VERSION = "\([^"]*\)".*/\1/p' "$(cd "$(dirname "$0")/.." && pwd)/vassal/src/ccsbue/vassal/CCSBUEModule.java")}; GUEST=""; [ "$2" = "--guest" ] && GUEST=1
GUEST_SCENARIOS='^(G01)$'   # the scenarios the Guest lists: the first (Mark to choose more)
OUT=CCSamuraiBattlesUltimate.vmod; [ -n "$GUEST" ] && OUT=CCSamuraiBattlesUltimate-Guest.vmod
bash "$ROOT/tools/core-drift-check.sh"   # core/ exactly as its tag, or no build (cc-ue-core docs/repo-standard.md, Mark 29 Dec 2026)
(cd "$ROOT" && python3 -I tools/standards_check.py) || exit 1   # core standards register (core v0.163.0)
[ -d "$ROOT/art" ] || { echo "art/ missing: run python3 -I tools/build_art.py <v4 module dir> art"; exit 1; }
# -i.bak works with both GNU sed and the Mac's own sed
sed -i.bak "s/public static final String VERSION = \"[^\"]*\"/public static final String VERSION = \"$VER\"/" $ROOT/vassal/src/ccsbue/vassal/CCSBUEModule.java && rm -f $ROOT/vassal/src/ccsbue/vassal/CCSBUEModule.java.bak
rm -rf $ROOT/build/mod $ROOT/build/vmod && mkdir -p $ROOT/build/mod $ROOT/build/vmod/images $ROOT/build/vmod/art $ROOT/build/vmod/sounds
javac -Xlint:-options --release 11 -cp "$V/*" -d $ROOT/build/mod $(find $ROOT/engine/src $ROOT/core $ROOT/vassal/src -name '*.java') 2>&1 | grep -v "Picked up\|^Note" || true
compgen -G "$ROOT/engine/src/ccsbue/scenarios/*.txt" >/dev/null || bash $ROOT/tools/get-scenarios.sh
mkdir -p $ROOT/build/mod/ccsbue/i18n $ROOT/build/mod/ccsbue/scenarios $ROOT/build/mod/ccsbue/lessons
cp $ROOT/engine/src/ccsbue/lessons/*.txt $ROOT/build/mod/ccsbue/lessons/   # the tutorial (both builds: the Guest has it too)
cp $ROOT/engine/src/ccsbue/i18n/*.properties $ROOT/build/mod/ccsbue/i18n/
cp $ROOT/engine/src/ccsbue/scenarios/*.txt $ROOT/engine/src/ccsbue/scenarios/*.tsv $ROOT/build/mod/ccsbue/scenarios/
cp -r $ROOT/build/mod/ccsbue $ROOT/build/mod/ccue $ROOT/build/vmod/   # the game and core (core/, the pinned cc-ue-core release)
if [ -n "$GUEST" ]; then   # the Guest Module: no set-up code, no playable library; the browse catalogue instead
  rm -rf $ROOT/build/vmod/ccsbue/scenarios $ROOT/build/vmod/ccsbue/vassal/Setup*.class $ROOT/build/vmod/ccsbue/ui/Standalone*.class
  rm -f $ROOT/build/vmod/ccsbue/engine/RandomPlayer*.class $ROOT/build/vmod/ccsbue/vassal/ComputerPlayers*.class $ROOT/build/vmod/ccsbue/engine/HeuristicBot*.class $ROOT/build/vmod/ccsbue/engine/TurnPlanner*.class $ROOT/build/vmod/ccsbue/engine/AiRules*.class   # no computer players
  for c in Lookahead Fit Features Match Cases Record Candidate Guard Search TrainingData AiReply RulesSoak; do rm -f $ROOT/build/vmod/ccue/ai/$c.class $ROOT/build/vmod/ccue/ai/$c\$*.class; done
  rm -rf $ROOT/build/browsetool && mkdir -p $ROOT/build/browsetool
  javac -Xlint:-options -nowarn --release 11 -cp "$ROOT/build/mod:$V/*" -d $ROOT/build/browsetool $(find $ROOT/tools/java -name '*.java') 2>&1 | grep -v "Picked up\|^Note" || true
  (cd $ROOT && java -Djava.awt.headless=true -cp "$ROOT/build/browsetool:$ROOT/build/mod:$V/*" ccsbue.ui.BrowseCatalogue $ROOT/engine/src/ccsbue/scenarios $ROOT/art $ROOT/build/vmod/ccsbue/browse "$GUEST_SCENARIOS" 2>&1 | grep -v "Picked up")
fi
# the square UE tile (core standards, "The module's own Dock icon"; Mark, 8 Dec 2026): the Dock icon, the legacy About
# Screen's image and the buildFile's aboutImage; drawn from the box cover when art/ has none, so no build needs a manual step
[ -f "$ROOT/art/ue_tile.png" ] || python3 "$ROOT/tools/build_ue_tile.py" "$ROOT/art/box cover.JPG" "$ROOT/art/ue_tile.png" || { echo "art/ue_tile.png missing and could not be drawn from art/box cover.JPG"; exit 1; }
# the films' Japanese music (CC0 / public domain recordings, tools/make_film_music.py --jp), kept in the repo
cp $ROOT/module/film-music/*.wav $ROOT/build/vmod/sounds/ || { echo "module/film-music/*.wav missing"; exit 1; }
for f in $ROOT/art/*; do lf=$(printf %s "$f" | tr A-Z a-z); [ -n "$GUEST" ] && [[ "$lf" == *.pdf ]] && continue; case "$lf" in *.wav|*.mp3) cp "$f" $ROOT/build/vmod/sounds/ ;; */ue_tile.png|*/about.png) cp "$f" $ROOT/build/vmod/images/ ;; *) cp "$f" $ROOT/build/vmod/art/ ;; esac; done   # core standard "Art outside images/": Vassal tiles only what is in images/   # sounds as they are, never re-encoded
# every sound the code names must be in sounds/ (coordinator, 2 Jan 2027: "No build without sounds"; a cloud checkout's art/ has none)
miss=""; for n in $(grep -rhoE '"[A-Za-z0-9_]+\.(wav|mp3)"' $ROOT/vassal/src $ROOT/engine/src | tr -d '"' | sort -u); do [ -f "$ROOT/build/vmod/sounds/$n" ] || miss="$miss $n"; done
[ -z "$miss" ] || { echo "sounds missing from art/:$miss"; exit 1; }
# no GMT rule book in the module (GMT's Fan Creation Policy; Mark, 12 Dec 2026): Help › Rules opens GMT's published copies
find $ROOT/build/vmod -iname '*.pdf' -print -delete | sed 's|^|left out: |'
sed "s/@VERSION@/$VER/" $ROOT/module/buildFile.xml > $ROOT/build/vmod/buildFile.xml
sed "s/@VERSION@/$VER/; s/@DATE@/$(date +%s)000/" $ROOT/module/moduledata > $ROOT/build/vmod/moduledata
[ -n "$GUEST" ] && sed -i.bak 's|<description>[^<]*</description>|<description>Taking Samurai Battles fun to another level! (Guest)</description>|' $ROOT/build/vmod/moduledata && rm -f $ROOT/build/vmod/moduledata.bak
rm -f $ROOT/build/$OUT
# the full licence texts travel with every copy of the module (LICENSE-FAN-MODULE.md, section 1.4; Mark, 12 Dec 2026)
(cd $ROOT/build/vmod && cp $ROOT/module/CHANGELOG.txt $ROOT/module/CREDITS.txt $ROOT/module/LICENSE.txt $ROOT/LICENSE-FAN-MODULE.md $ROOT/LICENSE-LGPL-2.1.txt . && zip -qr -X ../$OUT buildFile.xml moduledata images art sounds ccsbue ccue CHANGELOG.txt CREDITS.txt LICENSE.txt LICENSE-FAN-MODULE.md LICENSE-LGPL-2.1.txt)
ls -la $ROOT/build/$OUT
python3 -I $ROOT/tools/package-check.py $ROOT/build/$OUT || { rm -f $ROOT/build/$OUT; exit 1; }
# Load it as a player would (VASSAL's own class loader, nothing on the classpath): the edition must be the one built.
if command -v xvfb-run >/dev/null 2>&1; then
  mkdir -p $ROOT/build/loadcheck && javac -nowarn -cp "$V/*" -d $ROOT/build/loadcheck $ROOT/harness/loadcheck/LoadCheck.java 2>&1 | grep -v "Picked up" || true
  LC=$(cd /tmp && timeout 180 xvfb-run -a java -Duser.home=$(mktemp -d) -cp "$V/*:$ROOT/build/loadcheck" LoadCheck $ROOT/build/$OUT 2>&1 | grep LOADCHECK)
  echo "$LC"
  WANT="GUEST false"; [ -n "$GUEST" ] && WANT="GUEST true"
  echo "$LC" | grep -q "$WANT" || { echo "WRONG EDITION UNDER VASSAL'S LOADER, build refused"; rm -f $ROOT/build/$OUT; exit 1; }
else
  echo "LOADCHECK SKIPPED: no xvfb-run here; load the module in Vassal (or harness/loadcheck/LoadCheck) before delivering"
fi
if [ -n "$GUEST" ]; then   # the Guest Module can set up nothing: no set-up class, no playable scenario
  BAD=$(unzip -Z1 $ROOT/build/$OUT | grep -E '^ccsbue/scenarios/|^ccsbue/vassal/Setup|^ccsbue/ui/Standalone' || true)
  [ -z "$BAD" ] || { echo "SET-UP CODE OR SCENARIO LIBRARY IN THE GUEST MODULE, build refused:"; echo "$BAD" | head; rm -f $ROOT/build/$OUT; exit 1; }
  PLAYABLE=$(unzip -p $ROOT/build/$OUT 'ccsbue/browse/*.txt' 2>/dev/null | grep -cE '^(unit|leader|terrain|river|tile):' || true)
  [ "$PLAYABLE" = "0" ] || { echo "PLAYABLE SCENARIO LINES IN THE GUEST MODULE ($PLAYABLE), build refused"; rm -f $ROOT/build/$OUT; exit 1; }
  echo "Guest Module: no set-up code, no playable scenarios: OK"
  exit 0
fi
(cd $ROOT && git bundle create -q $ROOT/build/ccsbue-src.bundle --all) && ls -la $ROOT/build/ccsbue-src.bundle
