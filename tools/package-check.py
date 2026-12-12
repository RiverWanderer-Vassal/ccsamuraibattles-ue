#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
# Copy of cc-ue-core tools/package-check.py (v0.10.1): change it in core.
"""Checks a packaged .vmod before release (cc-ue-core docs/repo-standard.md; seeding audit of 16 Nov 2026).

Fails (exit 1) when the module holds:
  - any source: a .java file, or anything under src/ or docs/ (protection spec: the source does not ship);
  - a sound (.wav, .mp3, .ogg, .aiff) outside sounds/ (repo standard "Sounds in sounds/");
  - with --public: any class or resource whose path matches one of the --forbid patterns (e.g. the bots:
    --forbid 'HeuristicBot' --forbid 'LookaheadBot'); the public module carries no computer players.
Usage: python3 tools/package-check.py <module.vmod> [--public --forbid PATTERN ...]
"""
import argparse, re, sys, zipfile

ap = argparse.ArgumentParser()
ap.add_argument('vmod'); ap.add_argument('--public', action='store_true'); ap.add_argument('--forbid', action='append', default=[])
a = ap.parse_args()
names = zipfile.ZipFile(a.vmod).namelist()
bad = []
for n in names:
    low = n.lower()
    if low.endswith('.java') or low.startswith('src/') or low.startswith('docs/'): bad.append('source: ' + n)
    if re.search(r'\.(wav|mp3|ogg|aiff?)$', low) and not low.startswith('sounds/'): bad.append('sound outside sounds/: ' + n)
    if a.public:
        for f in a.forbid:
            if re.search(f, n): bad.append('not for the public module (%s): %s' % (f, n))
for b in bad[:50]: print('FAIL ' + b)
print('package-check: %d entries, %d problems' % (len(names), len(bad)))
sys.exit(1 if bad else 0)
