Commands & Colors: Samurai Battles - Ultimate Edition for Vassal (CCSB UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Samurai Battles - Ultimate Edition for Vassal 0.0.110: module description and reuse guide

Generated from the source at packaging (2 Jan 2027, cc-ue-core v0.255.0 (baf0d57)). It travels with the release: `CCSamuraiBattlesUltimate.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Samurai Battles - Ultimate Edition for Vassal (in the Vassal library; outside Vassal, "Commands & Colors: Samurai Battles - Ultimate Edition for Vassal for Vassal")
- **Version:** 0.0.110; **library description:** Taking Samurai Battles fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccsbue` (game) on `ccue` (shared core, cc-ue-core v0.255.0 (baf0d57))

A fully rules-enforced Commands & Colors: Samurai Battles module for VASSAL 3.8, built on the shared CCN/CCA UE rules engine architecture.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)
- `tools/package.sh [version] --guest`: the Guest Module (as CCA UE #20), build/CCSamuraiBattlesUltimate-Guest.vmod: the same code, name and version WITHOUT the set-up code (ccsbue/vassal/Setup, the stand-alone runner), the computer players and the playable scenario library; it carries a browse catalogue instead (tools/java BrowseCatalogue).

### What is new in 0.0.110

```
0.0.110 (2 Jan 2027) - A click means the piece you see
- A click on the battlefield now goes to whatever is drawn on top at that spot: a Leader behind a unit can be clicked wherever the Leader shows, in every view, flat or tilted. Between figures, a click goes to what shows through. So a unit, its Leader, both, or a Leader alone can always be ordered.
- Clicking a piece that already has its order, while orders are left, takes the order back: its outline dims at once and, after a moment (a double-click keeps the order and goes on), the order goes and a note says so. Where the rules keep the order, a note says why. Pointing at an ordered piece says "Take back this order". Clicking one of your pieces that no card can order now says so, instead of nothing happening.
- New games: with a Leadership card, the unit in the Leader's own hex keeps its order while units linked through the Leader are ordered. Games begun with this version ask older copies of the module to update.
- On the tilted battlefield, a press goes to the hex of what is drawn where you press: a block standing over the hex behind it means its own hex, and open ground behind a unit means that ground. Before, about one press in fourteen on a piece went to the wrong hex. Every view, flat and tilted at low, middle and high camera angles, is now checked pixel by pixel; Figures seen from the lowest angle is allowed 1.5% instead of 1%, because a spear there is thinner than a pixel can show.
- Before a battle starts, the side bars already show each side's opening Command cards, Dragon cards and Honour & Fortune tokens.
- Blocks lying along the battlefield's edge for Victory Banners show their bottom edge, as a block lying face up does.
```

### Materials in the module

Counted from the built module `CCSamuraiBattlesUltimate.vmod`. Families are the file-name prefix before the first `_`.

**Images:** 285 files, 38.5 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `cl` | 51 | 0.18 | `cl_BigDice-2RB32.png`, `cl_BigDice-3RB32.png`, `cl_BigDice-4RB32.png` |
| `dragon` | 41 | 4.90 | `Dragon_01.png`, `Dragon_02.png`, `Dragon_03.png` |
| `yukidragon` | 38 | 17.56 | `YukiDragon_AMBUSH.png`, `YukiDragon_ASHIGARU_ATTACK.png`, `YukiDragon_BACK.png` |
| `fig` | 28 | 0.82 | `fig_Army Leader Blue.png`, `fig_Army Leader.png`, `fig_Ashigaru Arquebusiers.png` |
| `red` | 10 | 0.03 | `Red-AA.png`, `Red-AB.png`, `Red-ASP.png` |
| `samurai` | 4 | 0.01 | `Samurai Bowmen Cavalry.png`, `Samurai Bowmen.png`, `Samurai Spearmen Cavalry.png` |
| `unit` | 4 | 0.03 | `unit_blue_naginata.png`, `unit_blue_nodachi.png`, `unit_red_naginata.png` |
| `ashigaru` | 3 | 0.01 | `Ashigaru Arquebusiers.png`, `Ashigaru Bowmen.png`, `Ashigaru Spearmen.png` |
| `army` | 2 | 0.00 | `Army Leader Blue.png`, `Army Leader.png` |
| `bodyguard` | 2 | 0.01 | `Bodyguard Blue.png`, `Bodyguard.png` |
| (single files) | 102 | 14.98 | `01.png`, `02.png`, `03.png` |

**Sounds:** 4 files, 5.2 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `film` | 4 | 5.20 | `film_end.wav`, `film_intro_danmono.wav`, `film_intro_jindaiko.wav` |

**Data resources:** `ccsbue/i18n (.properties)` 21; `ccsbue/lessons (.txt)` 276; `ccsbue/scenarios (.tsv)` 2; `ccsbue/scenarios (.txt)` 104

**Translations (keys per language):** da 2706, de 2706, en 2194, es 2706, fr 2706, it 2706, ja 2706, ko 2706, nl 2706, pl 2706, scen_da 504, scen_de 504, scen_es 504, scen_fr 504, scen_it 504, scen_ja 504, scen_ko 504, scen_nl 504, scen_pl 504, scen_zh 504, zh 2706

**Scenario catalogue** (`scenarios/catalogue.tsv`): 52 scenarios; columns: `code`, `collection`, `name`, `date`, `top`, `bottom`, `banners`, `units_top`, `units_bottom`, `todo`, `skipped`, `warnings`

<details><summary>CREDITS.txt</summary>

```
Commands & Colors: Samurai Battles - Ultimate Edition for Vassal (CCSB UE) - credits (licence terms: LICENSE.txt)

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
- Film music (tools/make_film_music.py): Sakura Sakura (anonymous Edo-period folk melody, public domain) and new pieces,
  played on CC0 samples from VCSL and VSCO-2 CE (Versilian Studios), a shakuhachi recording (Wikimedia Commons, CC0) and a
  rin bell and temple gong (Wikimedia Commons, public domain).
- Battle sounds (cavalry gallop and charge, clash of blades, arrows, a unit eliminated): CCA UE's, mixed from CC0
  recordings (OpenGameArt; no credit required) and CCN UE's gallop and collapse. Arquebus fire: CCN UE's musket shot.
```
</details>
