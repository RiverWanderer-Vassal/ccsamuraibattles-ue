# Commands & Colors: Samurai Battles - Ultimate Edition for Vassal

A fully rules-enforced Commands & Colors: Samurai Battles module for VASSAL 3.8, built on the shared CCN/CCA UE rules engine architecture.

- `engine/` — `ccsbue.engine`: pure-Java rules engine (no VASSAL dependency). A game = scenario + encoded actions carrying their own dice/draws, so saves, logs, online play and undo are replay.
- `engine/src/ccsbue/scenarios/` — the 52 scenarios converted from Mark's v2.0a06 module (`tools/scen/ccsb_to_ue.py`), with `catalogue.tsv` and `links.tsv` (commandsandcolors.net pages).
- `engine/test/` — `Soak` (random games on every scenario, invariants incl. the 30 H&F tokens, replay), `ScriptedRules` (forced-dice rule checks) and `RetreatPlanTest` (point-and-click retreats: every lit end hex, played out on a copy, ends there; args: games per scenario, scenario files).
- `vassal/` — `ccsbue.ui` (Swing view) and `ccsbue.vassal` (VASSAL GameComponent/CommandEncoder).
- `tools/` — `scen/ccsb_to_ue.py` (scenario converter), `build_art.py` (art/ from the v2 module, files copied unchanged), `build_community_art.py` (the reskinned Dragon deck and the Naginata/No-Dachi blocks from commandsandcolors.net), `package.sh` (vmod + git bundle), `dev_build.sh`.
- `core/` — cc-ue-core at the pinned release (`core/SYNCED_FROM.txt`), copied by `tools/sync-core.sh <tag>`; never edited here (`tools/core-drift-check.sh` fails the build if it differs from that tag). Built into the module and the tests.
- `module/` — buildFile, moduledata, CHANGELOG, CREDITS.
- `harness/` — `CCSBHarness` (real VASSAL 3.8.1 under Xvfb (`tools/vassal-lib.sh`): browser, start, play, save, reload, screenshots), `ccsbue/ui/ClickPlay` (a game played only through the interface's clicks and buttons), `ccsbue/ui/UiSoak` (every ready scenario played with the screen redrawn), `ccsbue/ui/Shot` (screenshots), `ClassicImportCheck` (games of the classic Samurai Battles module imported: the five sample logs are in the private art-gmt repo, branch classic-logs-scrubbed, `cc-samurai-battles/classic-logs`; never in this public repo).

Build: `python3 -I tools/build_art.py <v2 module dir> art`, `python3 -I tools/build_community_art.py <SB-event-cards-yuki.pdf> <site images/units dir> art`, then (no rule books: Help › Rules opens GMT's published copies) then `tools/package.sh 0.0.x` → `build/CCSamuraiBattlesUltimate.vmod` and `build/ccsbue-src.bundle`. Notes: `docs/handover.md`.

Rules source: GMT 2020 rule book, Reference Card and Terrain Effects Chart. Art is GMT Games' (and, for the optional deck and the two community units, the commandsandcolors.net community's) and is not stored here; it is built into the module from local sources.

## Copyright and licence
Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx).  
All original game content for Commands & Colors: Samurai Battles is copyright and TM GMT Games, LLC, and may be used only under that policy.  
An unofficial community project; not an official GMT Games release.

### Reusing this module
Anyone considering reusing material from this module, its source or its files must know that the GMT Games content in it (the art, card text, scenario set-ups, rules wording, names and anything else that comes from Commands & Colors: Samurai Battles or its expansions) may be reused only under GMT Games' Fan Creation Policy (https://www.gmtgames.com/t-licensing.aspx), whatever licence covers the module's code. Neither code licence grants any right in GMT Games' content. Questions about it go to GMT Games (licensing@gmtgames.com).

The code is under two licences ([LICENSE](LICENSE) says which files each covers):
- **The game's own code and data** (rules engine, computer opponents, Vassal interface, tests, build and tools; package `ccsbue`): the [Fan Module Source Licence 1.0](LICENSE-FAN-MODULE.md). Source-available, not open source: use, study and modify it only to play Commands & Colors: Samurai Battles in Vassal or CyberBoard, within GMT Games' Fan Creation Policy, free of charge; no ports to other platforms (by AI or otherwise), no reuse for other games, no commercial use. These files carry `SPDX-License-Identifier: LicenseRef-Fan-Module-1.0`.
- **The shared UE core** (`core/`, packages `ccue.*`, and the other files in [core-files.txt](core-files.txt)): the GNU Lesser General Public License 2.1 ([LICENSE-LGPL-2.1.txt](LICENSE-LGPL-2.1.txt)), as Vassal itself.

GMT Games' art, scenarios and card text are not in this repository: `tools/get-scenarios.sh` fetches them from the owner's private art repository (the build and the tests do it when it is missing), so only the owner's account can build the module. GMT's rule books are not in the module either: Help › Rules opens GMT's own published copies. The built module file is published only on its page in the Vassal Game Library at vassalengine.org.

<!-- >>> cc-ue-core workflow (synced by cc-ue-core tools/align-repo.sh) -->
## Workflow
This repo follows the UE git workflow in `RiverWanderer-Vassal/cc-ue-core` `docs/workflow.md` (a branch and pull request per build or fix, squash-merged; tag `vX.Y.Z` and a GitHub Release per build) and the repo standard in `docs/repo-standard.md` there. Shared services: Fair Play (`docs/fair-play.md`), issue reporting (`docs/reporting.md`).
<!-- <<< cc-ue-core workflow -->
