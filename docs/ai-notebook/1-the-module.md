Commands & Colors: Samurai Battles - Ultimate Edition for Vassal (CCSB UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Samurai Battles - Ultimate Edition for Vassal 0.0.82: module description and reuse guide

Generated from the source at packaging (30 Dec 2026, cc-ue-core v0.193.0 (eb62bfb)). It travels with the release: `CCSamuraiBattlesUltimate.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Samurai Battles - Ultimate Edition for Vassal (in the Vassal library; outside Vassal, "Commands & Colors: Samurai Battles - Ultimate Edition for Vassal for Vassal")
- **Version:** 0.0.82; **library description:** Taking Samurai Battles fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccsbue` (game) on `ccue` (shared core, cc-ue-core v0.193.0 (eb62bfb))

A fully rules-enforced Commands & Colors: Samurai Battles module for VASSAL 3.8, built on the shared CCN/CCA UE rules engine architecture.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)
- `tools/package.sh [version] --guest`: the Guest Module (as CCA UE #20), build/CCSamuraiBattlesUltimate-Guest.vmod: the same code, name and version WITHOUT the set-up code (ccsbue/vassal/Setup, the stand-alone runner), the computer players and the playable scenario library; it carries a browse catalogue instead (tools/java BrowseCatalogue).

### What is new in 0.0.82

```
0.0.82 (30 Dec 2026) - "How do you want to play?", one button for many cards, chat only in a game, new name
- The module is now called "Commands & Colors: Samurai Battles - Ultimate Edition for Vassal", as Napoleonics is
  (Mark, 30 Dec 2026). Your settings (name, password, Quick setup answers, display choices) come with it the first
  time you open it.
- When you hold more than three cards to choose from (keeping a card under the Power of Three, playing a Dragon card
  with your Command card, or discarding a Dragon card at the end of your turn for Honor & Fortune), the prompt shows one
  button that opens the cards' pictures to pick from, instead of a long row of buttons running off the prompt. With
  three or fewer, each card keeps its own button.
- The scenario browser asks "How do you want to play?" first: four tiles (Against Varrobot, Against another player, Solo,
  Watch), then only what that answer needs (your army and Varrobot's level; your army and Where; the solo card system).
- The window of cards fits the screen: with many cards they shrink, or go onto a second row.
- The chat shows only during a game, and the usual minimise button puts it away; Window › Chat (F4) brings it back.
- Feedback and the scenario's page go on a line of their own under the tour buttons when that leaves the map more room.
- Match tie-breaks: every option now says that it is one ("Match tie-break 1. Blocks lost: fewer wins"), in the module's
  settings and in the Match window, in all 11 languages.
- A Match (two games, changing sides) is won on total Victory Banners over both games; if level, by fewer blocks lost.
  These two are the accepted way and the default. Dice luck, objective banners and Leaders lost are still offered, but start
  unticked while they are under review (Mark, 30 Dec 2026). Your earlier ticks are not carried over: tick them again if
  you both want them.
- Labels at the same sizes in every game, per piece type (Mark chose medium): foot units 21 mm, mounted units 24 mm, a
  foot Leader on a tall 14 x 18 mm block and a mounted Leader on 18 x 22 mm, his portrait filling it, in front of his
  unit, and the strength as a bold numeral at the lower right.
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

**Translations (keys per language):** da 2536, de 2536, en 2032, es 2536, fr 2536, it 2536, ja 2536, ko 2536, nl 2536, pl 2536, scen_da 504, scen_de 504, scen_es 504, scen_fr 504, scen_it 504, scen_ja 504, scen_ko 504, scen_nl 504, scen_pl 504, scen_zh 504, zh 2536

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
- Battle sounds (cavalry gallop and charge, clash of blades, arrows, a unit eliminated): CCA UE's, mixed from CC0
  recordings (OpenGameArt; no credit required) and CCN UE's gallop and collapse. Arquebus fire: CCN UE's musket shot.
```
</details>
