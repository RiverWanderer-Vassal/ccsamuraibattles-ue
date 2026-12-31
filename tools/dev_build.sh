#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
# Compile engine + UI + VASSAL classes into build/mod with the i18n bundles and scenarios (for tests and Standalone).
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd); V=${VASSAL_LIB:-$("$(dirname "$0")/vassal-lib.sh")}
(cd $ROOT && python3 -I tools/standards_check.py) || exit 1   # core standards register (core v0.163.0)
rm -rf $ROOT/build/mod && mkdir -p $ROOT/build/mod
javac -Xlint:-options --release 11 -cp "$V/*" -d $ROOT/build/mod $(find $ROOT/engine/src $ROOT/core $ROOT/vassal/src -name '*.java') 2>&1 | grep -v "Picked up\|^Note" || true
compgen -G "$ROOT/engine/src/ccsbue/scenarios/*.txt" >/dev/null || bash $ROOT/tools/get-scenarios.sh
mkdir -p $ROOT/build/mod/ccsbue/i18n $ROOT/build/mod/ccsbue/scenarios $ROOT/build/mod/ccsbue/lessons
cp $ROOT/engine/src/ccsbue/lessons/*.txt $ROOT/build/mod/ccsbue/lessons/   # the tutorial (both builds: the Guest has it too)
cp $ROOT/engine/src/ccsbue/i18n/*.properties $ROOT/build/mod/ccsbue/i18n/
cp $ROOT/engine/src/ccsbue/scenarios/*.txt $ROOT/engine/src/ccsbue/scenarios/*.tsv $ROOT/build/mod/ccsbue/scenarios/
