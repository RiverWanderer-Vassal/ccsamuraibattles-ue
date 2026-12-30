Commands & Colors: Samurai Battles - Ultimate Edition for Vassal (CCSB UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Samurai Battles Ultimate Edition 0.0.75: module description and reuse guide

Generated from the source at packaging (30 Dec 2026, cc-ue-core v0.168.0 (15a07ef)). It travels with the release: `CCSamuraiBattlesUltimate.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Samurai Battles Ultimate Edition (in the Vassal library; outside Vassal, "Commands & Colors: Samurai Battles Ultimate Edition for Vassal")
- **Version:** 0.0.75; **library description:** Ultimate Edition - taking Samurai Battles fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccsbue` (game) on `ccue` (shared core, cc-ue-core v0.168.0 (15a07ef))

A fully rules-enforced Commands & Colors: Samurai Battles module for VASSAL 3.8, built on the shared CCN/CCA UE rules engine architecture.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)
- `tools/package.sh [version] --guest`: the Guest Module (as CCA UE #20), build/CCSamuraiBattlesUltimate-Guest.vmod: the same code, name and version WITHOUT the set-up code (ccsbue/vassal/Setup, the stand-alone runner), the computer players and the playable scenario library; it carries a browse catalogue instead (tools/java BrowseCatalogue).

### What is new in 0.0.75

```
0.0.75 (30 Dec 2026) - Solo play, one first run
- Playing both sides yourself against a person, the battle browser (and Quick setup) now offers three ways to handle
  the two hands under "Solo cards": Open hands as before; GMT's CDG Solo System with the Commands & Colors: Samurai
  Battles playsheet (Pack 1, Ken Kuhn); and Richard Borg's Power of Three, as in Mark's own Samurai Battles module.
- CDG Solo System: each side's cards lie in slots A to E down the hand column, A and B face up, with second cards in
  slots by the Command difference, and the Dragon cards face up beside them. The Fate Die is rolled at the start of
  every turn and only the cards it allows can be played; face-down cards are turned up in the slots it names, the
  played slot is refilled face down, and when all five are face up and none can be played, slot A is discarded and
  cards are drawn until one can be. A First Strike face up on the other side's display answers a Close Combat. Seppuku,
  a lost Personal Challenge or a captured command tent costs a random face-up card and 1 from the Max Hand Size, with
  the slots adjusted as the playsheet says; Tedorigawa's Oda lose 1 Max Hand Size when they may not draw. Shogun (and
  every reshuffle) takes the face-down cards from both displays. Order One Unit refills its slot with one card, face
  up. At the end of a turn a side with 2 or fewer Honor & Fortune tokens takes the 2 tokens.
- Power of Three: each side holds three cards it has not seen until its own turn; play one, keep one, the rest are
  discarded and two are drawn (three after Order One Unit). A First Strike may be played from any card held.
- Help › Rules links the Power of Three rules on GMT's site, beside the CDG Solo System rules and playsheets.
- The first start opens one window at a time: Quick setup, then the Start Screen, then Start here for a new player.
  Start here's battle now begins at once against the computer, with your side chosen at random; its battles are
  chosen by rule (always against the computer, never a tournament round), the First Samurai Skirmish first.
- Quick setup no longer speaks of lessons (Samurai Battles has none): it points to Start here's first battle.
- The Privacy window says that tournament schedules are downloaded once a day (nothing about you is sent).
- On the GMT-style map, no Leader's name lies over another's (Uesugi and Takeda battles with Leaders side by side).
- Help and Tools are built as in the other Ultimate Editions: Player Aids comes after Ask AI, this battle's page
  comes first in Community, and Copy debug details stays on More… only.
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

**Translations (keys per language):** da 2363, de 2363, en 1937, es 2363, fr 2363, it 2363, ja 2363, ko 2363, nl 2363, pl 2363, scen_da 504, scen_de 504, scen_es 504, scen_fr 504, scen_it 504, scen_ja 504, scen_ko 504, scen_nl 504, scen_pl 504, scen_zh 504, zh 2363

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
