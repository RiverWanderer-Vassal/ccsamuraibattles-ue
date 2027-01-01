# Commands & Colors: Samurai Battles UE — handover (7 Nov 2026, build 0.0.9)

## What exists
- **Repo**: private GitHub `RiverWanderer-Vassal/ccsamuraibattles-ue` (branch `main`); working copy `/home/claude/work/ccsb/ccsbue`; builds go to iCloud Drive `CCUE/CCSB/` (the module) and `CCUE/CCSB/src/ccsbue-src.bundle` (core v0.7.0, issue #27), not Dropbox. Forked from CCA UE; packages `ccsbue.*`.
- **Engine** (`engine/src/ccsbue/engine`, Java 11): same action/replay model as CCN/CCA UE (recorded dice or per-action seed; dice service label `CCSBue`).
  - Rules: GMT 2020 rule book, Reference Card, TEC. Spec and rulings: project doc `claude/ccsb-ue-rules-spec.md`; Dragon cards: `claude/ccsb-dragon-cards.md`.
  - Units SSpC, SBC, SSp, SB, ASp, AB, AA, LI, Bodyguard; foot/mounted Leaders and the Army Commander.
  - All 60 Command cards (incl. Shogun, Counter Attack, First Strike, Serpent Command, Infantry Onslaught).
  - All 40 Dragon cards in their timing windows (`Dragons.java`, `Dragon.Window`). Wise Advisor (card 09, read from the module art): take any card from the Command discard instead of drawing — supersedes the TODO in `claude/ccsb-dragon-cards.md`.
  - Honor & Fortune: 30-token pool (conservation checked in Soak), inspiration, retreat costs, Lack of Honor rolls.
  - Stature and rank sword ignores, leader casualty checks, lone-leader retreat or seppuku, command tent capture (+3 banners), Bodyguard rules, end-of-turn draw (Order One Unit 2-keep-1, Dragon card or 2 H&F, optional discard), surrender at 1 card.
- **Scenarios**: 52 from Mark's v2.0a06 module (G01–G40, MM01, MY01–MY11) converted by `tools/scen/ccsb_to_ue.py` (from the decoded saves; tiles keep the module images). All 52 ready (0.0.9). Scenario lines added for the special rules: `lock:` (G37), `leaderrule: NAME move2|inspire2|inspireplus|rampage`, `tentrush: SIDE n [move] [noroll]`, `efficient:`, `upkeep:`, `withdraw:`, `nobanner:`, `reinforce:`, `hillcommand:`, `honorloss:`, `cardloss:`, `wintent:`, `winwipe:`, `banners: none`, objective `remove=`/`required=`/mode `drain`; unit `special=Monks|Ninja_Troopers|Akazonae`. Readings for Mark to check: G37 Mori/Chosokabe units; MY02 reinforcements (any kind the Alliance started with); MY06 camp is Shibata's (module had it blue); MY07 both villages and 6 banners.
  - Victory objectives (0.0.2, `Objectives.java`): `objective: SIDE|BOTH temp|perm|exit|majority|sections|presence|absent` with `hexes=`, `zone=SIDE` (land joined to that baseline without crossing water), `terrain=`, `kind=`, `min=`, `from=`, `banners=`; `namedbanners: N Name`; `first: roll`; `handgrow: SIDE max`; mode `draw` (no Command draw below min= units in the zone). Zones I chose and Mark may want to check: G05 exit hexes 10,1 11,1 12,1 (beyond the Tajii); G26 the row-4 hexes beside the ravine; G18/G19/G37 line hexes count as centre. G32 as written is fierce: the Oda draw no card until 3 units are across and the Uesugi score every turn from their 2nd while none are, so random play ends about turn 6 — worth a look.
- **Licence and bug reports** (0.0.6): `module/LICENSE.txt` (from the UE patch in Dropbox `CCN/_ue-patches`, adapted); `vassal/.../BugReports.java` sends errors in ccsbue code to `RiverWanderer-Vassal/cc-ue-issues` on form `ccsb-ue.yml` with the fields pre-filled (see `claude/ue-issues-and-common-core.md`); Help › Report an issue (GitHub)… and the error dialog's Report button use the shared `IssueReporter` (from CCM 0.0.5, unchanged apart from the package). Module name (core v0.6.4): "Commands & Colors: Samurai Battles Ultimate Edition"; `CCSBUEModule.OLD_NAMES` carries preferences over from "Commands & Colors: Samurai Battles UE", which stays the name on the issue form (`BugReports.FULL_NAME`, matching `cc-ue-issues`). Harness: `-Dreport=true` tests the report flow.
- **0.0.7** (PRs #2–#4, #6, #7): results recording (TimelineRecorder `.times`/`.seats`, hit faces, end reason, `CCSBResults` hooks; core `ccue.results` via `core/` v0.1.1); secure dice through core's `Fair`/`DiceService`, label `CCSBue` (live service accepts it, 6 Nov); vassalengine.org-only licence; `VASSAL_LIB` and `CCSamuraiBattlesUltimate.vmod`; debug details in issue reports and More… › Copy debug details (as CCN UE 0.1.69; `IssueReporter.Host.debugDetails()`).
- **0.0.8** (PRs #9–#15, tag v0.0.8): core v0.3.0 (`core/`; engine split: `ccue.engine` Side/Msg/GameError/Fair/Wire/Draws, core DiceService and TimelineRecorder; .vmod carries `ccue/`). UE common elements (`claude/ue-common-elements-for-games.md`) all done: new-games options (`Game.NEW_GAMES`: SEEDED, LEADER_SPLIT, CAV_FIELD_RANGED); attached Leaders (separate movement, move-or-select menu); Dragon card windows (already per card text); Preferences on two tabs as starting values + Display… button; overlays; dice tray; hand selection by position (Auto = column: no wide maps); small UI rules; `RulesMatrix`. Merging: Claude merges its own PRs (core workflow.md, 6 Nov).
- **Art**: the module's own images copied unchanged (`tools/build_art.py`, 163 files); `tools/build_community_art.py` adds the reskinned Dragon deck (rendered at 300 dpi from the PDF, 750×1024 crops) and the Naginata/No-Dachi blocks from commandsandcolors.net.
- **UI**: CCN/CCA UE shell; hand cards grow with the hand column up to the zoom size or until the hand no longer fits with a gap (`HandBar.size`); battle log with action icons, unit blocks, die faces, turn bars and the last action highlighted (`LogIcons`), never scrolling sideways (CCA UE 0.1.3 fix); combat dice window auto-placed clear of units in or near the battle (`BoardCanvas.clearSpot`, Mark 4 Nov); board FullBoard3 (cropped 1850×1500; grid X0 42.3, XSTEP 73.7, Y1 112, YSTEP 127.6); H&F/Dragon in the status strip; Dragon hand clickable; card table shows Dragon cards in play, pool and Dragon deck; all new decisions on the prompt bar.

## Results recording (0.0.7, cc-ue-core results)
- VASSAL layer: `TimelineRecorder` (shared file, copy of core's) driven from `AutoLog` (`startTimeline`, `actionApplied`, `seats`): `Game NNN.times` / `.seats` beside each auto-log.
- Engine (recorded only): `Game.Roll.hitFaces`, `hitsRolled`, `hits`, `flags` (set in `Combat.resolve` and leader checks); `Game.endReason` (banners, objective, sudden-death, surrender, concession, draw); the first-player roll in the roll list (`roll.first`).
- Hooks: `results/src/ccsbue/results/CCSBResults.java`, built only by `tools/results.sh` against `core/` (the pinned core release; not in the module). Luck uses the hitting faces as rolled, before sword ignores and armour.
- Proof: `tools/results.sh soak 3` (156 games: every winner and end reason matches; luck +0.13 per 100 dice over 24,570 dice); `tools/results.sh summarise <vlogs>` on real 3.8 logs needs core #9 (XZ) and VASSAL's lib.

## Tests (all passing at 0.0.7)
- `ServiceRollTest`: secure dice against a local fairplay-service (wrangler dev, test key in `-Dccsbue.diceKey`).
- `RulesMatrix` (engine/test): the engine against the module's own charts (Reference Card, Terrain Effects Chart), typed in separately: battle dice for every unit type × attacker terrain × target terrain × close/ranged (1,452), movement and battle-after-entering (240), and every Command card played on turn 1 of every ready scenario (1,120): 2,812 cases.
- `ScriptedRules`: 118 forced-dice checks (incl. objectives, hidden-hand pauses, No-Dachi, Commander killed).
- `Soak`: 208 random games over all 52 scenarios, invariants (incl. H&F = 30) after every action, replay identity.
- `UiSoak`: every ready scenario renders, no missing art.
- `ClickPlay`: games played only through board clicks and prompt buttons (all decision kinds), replay identity.
- `CCSBHarness`: real VASSAL 3.8.0 Player under Xvfb (browser, start, play, save, reload, timelines; `-Dreport=true`: report folder, zip, vsav, URL, debug details replay). Classpath: VASSAL lib + `build/mod` + `build/harness`.

## Build
`tools/dev_build.sh` (classes) · `tools/package.sh 0.0.x` (VASSAL from `VASSAL_LIB`, default `/home/claude/vassal/VASSAL-3.8.0/lib`) → `build/CCSamuraiBattlesUltimate.vmod` + `build/ccsbue-src.bundle` (commit first).

## Mark's answers (4 Nov 2026) and what was done
- Q1 half-hexes: off the battlefield for units and leaders alike — already so (the board has no half-hex positions).
- Q2 field line of sight: the rule book — fields do not block (0.0.3).
- Q3 Commander killed with Bodyguards left: my "book says surrender" was wrong — the rule book is silent. Now as the C&C.net FAQ (RB): the remaining Bodyguard blocks stay in the tent and the tent stays (0.0.4).
- Q4 Bodyguard-loss check: a standard Leader Casualty Check needs every die rolled to be a sword — 2 dice, 2 swords (as built).
- Q5 reaction pauses (CCN UE notes): pause whenever a reaction could be held, judged from public information only; standing "skip this turn / until further notice" choices apply whatever the hand holds (0.0.3). Own-turn Dragon windows still prompt only the holder.
- Q6 Turncoat: same type and blocks (as built: the unit changes sides).
- Q7 Yuki's reskinned deck: added as optional card faces (Display options).
- Q8 expansion units: Samurai Naginata and No-Dachi implemented (rules and blocks from the commandsandcolors.net unit pages). Peasant Militia and Ninja need block stickers (red and blue) — the site has only Zvezda-edition icons — and for the Militia its symbol and block count; Ninja also needs a ruling on how it shows with a foot Leader. No scenario in the module uses any of them; the site's Genpei War scenarios (GP01, GP02) are candidates.

## Next
1. Encode the remaining 12 scenarios (list above).
2. Mark's answers to Q1–Q8.
3. Translations with the CCN UE i18n tools.

## Hidden hands: every card (core row "Hidden hands protect every card", 0.0.99)
New games between two players deal both decks locked by the dice service: the Command deck (service game in the
`HIDDEN_HANDS` option) and the Dragon deck, a second service game tied to the first (`HandService.registerByRoll(...,
mainGame)`, start option `HIDDEN_DRAGONS:<id>`, pile `'D'` in `HiddenHands.DragonPile`, stand-ins `Dragon.X01..X40`).
The module side is generic: `HiddenPlay.ExtraDeck` (pile letter, start option, the deck's cards) lists the extra decks;
`-Dccsbue.hiddenDragons=false` leaves the Dragon deck open (as games begun before 0.0.99, which carry on as they began).
Rules decide from public facts (`Game.mayHoldDragon`); the owner's own offer is cut to the cards they hold
(`Game.decision()`), and the panel passes a Dragon window or pre-roll pause at once when they hold nothing to play.
Checks: engine `HiddenHandsTest` (every other game with hidden Dragon cards), `harness/HiddenServiceCheck` (two module
copies) and `harness/HiddenCardsCheck` (two real Vassal copies and an observer, in one room and by email; the save,
the log, the history and every window's texts at many points, heap dumps searched for unseen cards' salts).

### Hidden hands: formats not yet protected
- Games against the computer (Varrobot): the bot's hand is in the player's own copy of the module. Varrobot answers
  only from the engine's offer and nothing shows it, but the cards are not locked.
- Solo play (CDG Solo System, Power of Three) and pass and play: one person or one screen holds both sides; the
  hand-over screen hides a hand between turns, the save holds both.

## Cross-UE decisions to follow
- Epic and multiplayer formats stay game-side (`claude/ue-repo-layout.md`); any multiplayer format added to CCSB needs the Commander's Guide (`claude/ue-commanders-guide.md`). CCSB has none yet.
- Shared files (the common-core list in `claude/ue-issues-and-common-core.md`): port fixes to all four UEs until `cc-ue-core` exists.

- **Core v0.10.1** (0.0.10): the module holds no source (the bundle has it) and sounds sit in `sounds/` (the loader falls back to `images/`); `tools/package-check.py` (a copy of core's) checks every package; `HangWatch` writes `hang <time>.txt` to the logs folder when the screen stalls.
- **CCA UE port (0.0.10, PR "CCA port"):** CCSB's vassal/ui layer was merged three-way with CCA UE's (base: CCA 0.0.6 = `82bce75`, where CCSB forked; theirs: CCA 0.1.67, package-renamed). New from CCA: `StartPage`, `Lobby`, `Setup`, `TableCheck`, `GameFlow`, `EndDialog`, `BannerTrack`, `CardLanding`, `Dice3D`, `GameFilm`/`FilmRecorder`, `TestReports`, `Boxes` (one box), `MapCache`, `CommandersGuide`/`Edition` (inert), `ComputerPlayers` (no bot yet: no Opponent choice), and in the engine `Seats` (always two players, seat O), `Starter`, `results/` (`GameFigures`, `MatchScore`, `BattleReport`), `Action.Type.NOTE` + `Game.note` (READY, SEAT), `Board.coord`, `Text.LOG/PLAIN/showCoords`, `bannerInfo`, `battleNow`. Left out as CCA-only: Epic (shelf, play buttons, allot/dice dialogs, visits), the solo card systems, optional rules, team rows. Manual (0.0.10, second PR): `Game.MANUAL`, the manual set and spans, `returnCheck` (stacking and blocks; CCSB's hand size changes in play, so it is not counted), `resumeTurn`, and the overrides MANUAL, ORDER, BACK, ROLL (hits: the unit's symbol, swords in Close Combat; a leader: swords), DRAWC, TAKEDISC, DISCARDC, DISCARDR (ScriptedRules `manual()`, LobbyHarness `-Drole=manual`). Hand layouts: `paintDragonsAcross` puts the Dragon cards at the far end of the row, the band and the window; Auto is the column.
- **LobbyHarness** (two clients on a local `VASSAL.chat.node.Server`): each needs its own `-Duser.home` with a VASSAL prefs folder whose module prefs give a different `RealName` and `SecretName`; `-Dscen=G15` by default.
- **Battle sounds** (0.0.10): `art/snd_*.wav`, copied unchanged from iCloud `CCUE/CCA/src/sounds/` (CCA UE's CC0 mixes and CCN UE's gallop/collapse) and `CCUE/CCN/src/sound_candidates/new/snd_musket.wav` as `snd_arquebus.wav`; never in git (art/). `tools/package.sh` puts them in `sounds/`.
- **Guest Module** (0.0.10): `tools/package.sh <ver> --guest` builds `CCSamuraiBattlesUltimate-Guest.vmod` without `Setup`, `Standalone`, the computer players and the scenario library; `tools/java/ccsbue/ui/BrowseCatalogue` writes `ccsbue/browse/` (headers, notes, catalogue, links) for `GUEST_SCENARIOS` (G01 for now: Mark to choose). LoadCheck (VASSAL's own loader) must report the right edition.
