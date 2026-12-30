Commands & Colors: Samurai Battles - Ultimate Edition for Vassal (CCSB UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Samurai Battles Ultimate Edition 0.0.74: module description and reuse guide

Generated from the source at packaging (30 Dec 2026, cc-ue-core v0.166.1 (e3e484e)). It travels with the release: `CCSamuraiBattlesUltimate.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Samurai Battles Ultimate Edition (in the Vassal library; outside Vassal, "Commands & Colors: Samurai Battles Ultimate Edition for Vassal")
- **Version:** 0.0.74; **library description:** Ultimate Edition - taking Samurai Battles fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccsbue` (game) on `ccue` (shared core, cc-ue-core v0.166.1 (e3e484e))

A fully rules-enforced Commands & Colors: Samurai Battles module for VASSAL 3.8, built on the shared CCN/CCA UE rules engine architecture.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)
- `tools/package.sh [version] --guest`: the Guest Module (as CCA UE #20), build/CCSamuraiBattlesUltimate-Guest.vmod: the same code, name and version WITHOUT the set-up code (ccsbue/vassal/Setup, the stand-alone runner), the computer players and the playable scenario library; it carries a browse catalogue instead (tools/java BrowseCatalogue).

### What is new in 0.0.74

```
0.0.74 (30 Dec 2026) - Statistics, Confirmed rolls, tournaments
- Player Aids has a Statistics page, live as the game goes on: banners by kind, the dice's luck (hits against
  expected), each die face thrown against its expected count, the rolls by kind, Leader casualty checks, losses by
  kind of unit, and turn by turn.
- A new game option, Confirmed rolls (for a game against a person): the side about to roll presses Roll every time,
  and the other side sees each roll coming: the defender always stands or answers a Close Combat, and sees a Ranged
  Combat, a First Strike or a Battle Back before the dice fall.
- Tournaments: when a Samurai Battles tournament is published, the browser's Group by offers Tournament. Each
  tournament is a heading with its rounds; it opens at your round, shows who you play, sets your side and the
  round's settings, and names the game's log after the tournament. At the end the result can be copied for the
  forum.
- Figures walk (and horses gallop) as they move and retreat in the Figures view.
- Tooltips stay up while the pointer is on them, so long ones can be read to the end.
- Community battles say "(Community)" beside their designer in the browser; battle codes are never cut short.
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

**Translations (keys per language):** da 2333, de 2333, en 1910, es 2333, fr 2333, it 2333, ja 2333, ko 2333, nl 2333, pl 2333, scen_da 504, scen_de 504, scen_es 504, scen_fr 504, scen_it 504, scen_ja 504, scen_ko 504, scen_nl 504, scen_pl 504, scen_zh 504, zh 2333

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
