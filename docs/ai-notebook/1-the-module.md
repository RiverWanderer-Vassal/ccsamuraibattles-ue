Commands & Colors: Samurai Battles - Ultimate Edition for Vassal (CCSB UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Samurai Battles - Ultimate Edition for Vassal 0.0.94: module description and reuse guide

Generated from the source at packaging (31 Dec 2026, cc-ue-core v0.211.2 (c504f0c)). It travels with the release: `CCSamuraiBattlesUltimate.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Samurai Battles - Ultimate Edition for Vassal (in the Vassal library; outside Vassal, "Commands & Colors: Samurai Battles - Ultimate Edition for Vassal for Vassal")
- **Version:** 0.0.94; **library description:** Taking Samurai Battles fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccsbue` (game) on `ccue` (shared core, cc-ue-core v0.211.2 (c504f0c))

A fully rules-enforced Commands & Colors: Samurai Battles module for VASSAL 3.8, built on the shared CCN/CCA UE rules engine architecture.

### Editions built from this source
- `tools/package.sh [version]`: (commit first: the bundle holds the committed history)
- `tools/package.sh [version] --guest`: the Guest Module (as CCA UE #20), build/CCSamuraiBattlesUltimate-Guest.vmod: the same code, name and version WITHOUT the set-up code (ccsbue/vassal/Setup, the stand-alone runner), the computer players and the playable scenario library; it carries a browse catalogue instead (tools/java BrowseCatalogue).

### What is new in 0.0.94

```
0.0.94 (31 Dec 2026) - Hidden hands, Levy Infantry Swarm, classic Vassal look, lessons
- Privacy notice (Mark, 31 Dec 2026): a game's data is deleted 12 months after the game ends, and a by-email game nobody plays after 90 days instead of 60, with Discord warnings a week and 24 hours before. In every language.
- Tutorial: a course on using the module, 13 rules lessons and 3 Dragon card lessons.
- Lessons now appear in the chosen language.
- Levy Infantry Swarm (rule book): two or more ordered Levy Irregular Infantry units next to the same enemy unit may combine their close combat and roll all their dice at once; the defender battles back against one of them, its choice. New games only.
- Played cards land about twice as large, easy to read on a laptop, and clear from every screen when the turn ends; Varrobot waits up to 5 seconds before ending its turn while its card still shows (core).
- Classic Vassal look: answer "Like the classic Samurai Battles module" in Quick setup, or pick it under Preferences › Look, and the toolbar is laid out as the classic module's, with its own icons (army hands, Decks, Card counts, 1 to 7 dice, Terrain and Units, sound on and off, unit letters, block numbers and icons, Notes, Charts, the card manifest, End turn) and Preferences show only a short list. The new card manifest is a list you open by deck and by card: each card shows how many copies are in hand, in play or discarded, and how many are still hidden, each in its own colour (core). "Ultimate Edition features" under it brings this module's own toolbar and settings back.
- Enlarge cards on hover: Automatic (new default: only when a card is too small to read), Always or Never, in place of the old tick (core).
- F8 now pauses or restarts both clocks, as in the classic modules; a comment on the last action is Ctrl+J (Cmd+J on a Mac) or Shift+F8 (core).
- Clicking an ordered unit that has nothing to battle says why, as a rules note (core).
- Hover cards are drawn inside the module's window (core).
- On the pre-roll prompt, the Roll and Inspire buttons keep their places after an Inspire.
- Translations: one form of address and one word for each game term in every language.
- Battle back or decline: every time a unit may battle back you are asked: Battle Back (+1 die) when a Leader can inspire it, Battle Back, or a red Decline (the rule book's "may battle back"). Varrobot chooses too. New games only.
- Combat ends by itself: when no ordered unit has anything left to battle, the game goes straight to End turn, without a Finish combat press, and Back never stops at an empty combat step. The turn still waits for you. New games only.
- Unit details, in place of "Hover over pieces": With Shift key (new default: a small label with the unit's name and strength, and its full details while you hold Shift, placed clear of the unit), On hover, or Off (core).
- The note under a played card saying how to put it away now shows when you point at the card, and for your first few cards: On hover (default), Always or Off, in Preferences (core).
- Special-rule terrain is named as the rule names it: Lake Yogo (plays as River), and impassable hills marked "In this battle" (core).
- Hidden hands: in a new game against another person, online or by email, each player's Command cards now stay on that player's own computer: the other computer, the saved games and the logs never hold them until the game is over, when every card is shown so films, reports and replays work as before. On by default; untick "Hidden hands" when setting up for a casual game. Both players need this build. Against Varrobot, and for two players at one computer, nothing changes. The Dragon cards are not hidden this way.
- A game started with this build's new rules (Battle back or decline, Combat ends by itself, Levy Infantry Swarm, hidden hands) tells a player with an older module to update, rather than going wrong part-way.
- By email: while the moves made since your last visit are still being shown, the game asks you to wait a moment before acting, so nothing you do can be lost.
- Pieces: Blocks, Figures, One block with a number, One block with strength icons (new), Labels, in that order. Labels and One block always show the strength; the Block counts tick is for Blocks and Figures.
```

### Materials in the module

Counted from the built module `CCSamuraiBattlesUltimate.vmod`. Families are the file-name prefix before the first `_`.

**Images:** 257 files, 37.7 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `cl` | 51 | 0.18 | `cl_BigDice-2RB32.png`, `cl_BigDice-3RB32.png`, `cl_BigDice-4RB32.png` |
| `dragon` | 41 | 4.90 | `Dragon_01.png`, `Dragon_02.png`, `Dragon_03.png` |
| `yukidragon` | 38 | 17.56 | `YukiDragon_AMBUSH.png`, `YukiDragon_ASHIGARU_ATTACK.png`, `YukiDragon_BACK.png` |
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

**Translations (keys per language):** da 2656, de 2656, en 2144, es 2656, fr 2656, it 2656, ja 2656, ko 2656, nl 2656, pl 2656, scen_da 504, scen_de 504, scen_es 504, scen_fr 504, scen_it 504, scen_ja 504, scen_ko 504, scen_nl 504, scen_pl 504, scen_zh 504, zh 2656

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
