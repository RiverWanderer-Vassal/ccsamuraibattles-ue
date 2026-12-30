Commands & Colors: Samurai Battles - Ultimate Edition for Vassal (CCSB UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Samurai Battles Ultimate Edition 0.0.79: module description and reuse guide

Generated from the source at packaging (30 Dec 2026, cc-ue-core v0.173.0 (23abf3f)). It travels with the release: `CCSamuraiBattlesUltimate.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Samurai Battles Ultimate Edition (in the Vassal library; outside Vassal, "Commands & Colors: Samurai Battles Ultimate Edition for Vassal")
- **Version:** 0.0.79; **library description:** Ultimate Edition - taking Samurai Battles fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccsbue` (game) on `ccue` (shared core, cc-ue-core v0.173.0 (23abf3f))

A fully rules-enforced Commands & Colors: Samurai Battles module for VASSAL 3.8, built on the shared CCN/CCA UE rules engine architecture.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)
- `tools/package.sh [version] --guest`: the Guest Module (as CCA UE #20), build/CCSamuraiBattlesUltimate-Guest.vmod: the same code, name and version WITHOUT the set-up code (ccsbue/vassal/Setup, the stand-alone runner), the computer players and the playable scenario library; it carries a browse catalogue instead (tools/java BrowseCatalogue).

### What is new in 0.0.79

```
0.0.79 (30 Dec 2026) - Buttons that stay put
- The prompt and its buttons now run across the top of the window, above both armies' bars.
- The prompt's buttons keep their places from one press to the next while a tour or a run of questions lasts: a button
  that does not apply is greyed in its place instead of vanishing, so nothing slides under your pointer. On a tour,
  Back is greyed on the first page and Next on the last; Start game and End tour have a place of their own.
- Settings now has the same four tabs as every Ultimate Edition module: Game Display, Game Manual, Game Setup and Game
  System.
- The Start Screen's first button is Browse scenarios, and Tools has Make a Game Report….
```

### Materials in the module

Counted from the built module `CCSamuraiBattlesUltimate.vmod`. Families are the file-name prefix before the first `_`.

**Images:** 206 files, 37.5 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `dragon` | 41 | 4.90 | `Dragon_01.png`, `Dragon_02.png`, `Dragon_03.png` |
| `yukidragon` | 38 | 17.56 | `YukiDragon_AMBUSH.png`, `YukiDragon_ASHIGARU_ATTACK.png`, `YukiDragon_BACK.png` |
| `red` | 10 | 0.03 | `Red-AA.png`, `Red-AB.png`, `Red-ASP.png` |
| `samurai` | 4 | 0.01 | `Samurai Bowmen Cavalry.png`, `Samurai Bowmen.png`, `Samurai Spearmen Cavalry.png` |
| `unit` | 4 | 0.03 | `unit_blue_naginata.png`, `unit_blue_nodachi.png`, `unit_red_naginata.png` |
| `ashigaru` | 3 | 0.01 | `Ashigaru Arquebusiers.png`, `Ashigaru Bowmen.png`, `Ashigaru Spearmen.png` |
| `army` | 2 | 0.00 | `Army Leader Blue.png`, `Army Leader.png` |
| `bodyguard` | 2 | 0.01 | `Bodyguard Blue.png`, `Bodyguard.png` |
| (single files) | 102 | 14.98 | `01.png`, `02.png`, `03.png` |

**Data resources:** `ccsbue/i18n (.properties)` 21; `ccsbue/scenarios (.tsv)` 2; `ccsbue/scenarios (.txt)` 104

**Translations (keys per language):** da 2426, de 2426, en 1996, es 2426, fr 2426, it 2426, ja 2426, ko 2426, nl 2426, pl 2426, scen_da 504, scen_de 504, scen_es 504, scen_fr 504, scen_it 504, scen_ja 504, scen_ko 504, scen_nl 504, scen_pl 504, scen_zh 504, zh 2426

**Scenario catalogue** (`scenarios/catalogue.tsv`): 52 scenarios; columns: `code`, `collection`, `name`, `date`, `top`, `bottom`, `banners`, `units_top`, `units_bottom`, `todo`, `skipped`, `warnings`

<details><summary>CREDITS.txt</summary>

```
Commands & Colors: Samurai Battles Ultimate Edition (CCSB UE) - credits (licence terms: LICENSE.txt)

- Commands & Colors: Samurai Battles is designed by Richard Borg and published by GMT Games, LLC (c) 2020 GMT Games.
  The game's art (board, terrain tiles, block stickers, Command and Dragon cards, charts) is GMT Games' and is used under
  GMT's Vassal permission, as published at gmtgames.com. Rules text summarised here is from the GMT rule book.
- CCSB UE: module by Mark Benson (rules engine and interface, after his Commands & Colors: Napoleonics and Ancients
  Ultimate Editions). All rights reserved for the module's own code.
- The CCSB v2 Vassal module (Mark Benson), whose art, scenario set-ups and sounds this module uses.
- Community scenarios (MM, MY series) published via commandsandcolors.net: by their designers (MY: Minakami Yuki).
- Community reskinned Dragon card deck ("Event cards", optional card faces): layout by Alessandro Crespi after the idea
  of Minakami Yuki, published via commandsandcolors.net (November 2025).
- Varrobot, the computer opponent: Mark Benson's UE bot design (CCN UE's and CCA UE's heuristic player, ported to CCSB),
  with his tactical guidance; Close Combat and First Strike judgement after the CCA strategies FAQ on commandsandcolors.net.
- MM01 by Mark McG, published via commandsandcolors.net.
- Samurai Naginata and Samurai No-Dachi unit blocks and rules: the commandsandcolors.net unit pages (GMT Edition, custom).
- Card flip, dice, shuffle and marching sounds from the v2 module.
- Battle sounds (cavalry gallop and charge, clash of blades, arrows, a unit eliminated): CCA UE's, mixed from CC0
  recordings (OpenGameArt; no credit required) and CCN UE's gallop and collapse. Arquebus fire: CCN UE's musket shot.
```
</details>
