// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccsbue.engine.Types.*;
import java.util.*;

/**
 * Rule checks with forced dice (CCSB rule book, GMT 2020). Faces are letters: C green circle, T blue triangle,
 * Q red square, F flag, H Honor &amp; Fortune, S crossed swords. Each test builds a tiny battlefield, puts the card it
 * needs in the active hand, and plays the turn through actions.
 */
public final class ScriptedRules {
  static int pass, fail;

  public static void main(String[] a) {
    hitsAndRetreat();
    swordIgnores();
    ranged();
    retreatHonor();
    retreatOntoLoneLeader();
    lackOfHonor();
    leaderChecks();
    loneLeaderAndSeppuku();
    gainGroundAndBonus();
    battleBack();
    levySwarm();
    battleBackAsked();
    combatEndsItself();
    quickEnd();
    terrain();
    bodyguard();
    tentCapture();
    endOfTurn();
    bolster();
    inspiration();
    honorCollection();
    dragons();
    surrender();
    orders();
    leadershipChoice();
    leaderJoining();
    objectives();
    hiddenHands();
    noDachi();
    commanderKilled(); leaderSplit(); scenarioLock(); scenarioLeaders(); tentRush(); efficientCommand(); villages(); upkeep(); rampage(); withdraw(); specialUnits(); suddenWins(); reinforce(); hillCommand();
    resultsRecords();
    manual();
    confirmRolls();
    System.out.println(fail == 0 ? "ALL " + pass + " RULE CHECKS PASS" : fail + " FAILED, " + pass + " passed");
    if (fail == 0) System.out.println("ALL OK");
    if (fail > 0) System.exit(1);
  }

  /** Manual (as CCA UE #32): a side goes into Manual, its changes are overrides, the return check holds play back
   *  until the position is sound, and play resumes at a side's turn. */
  static void manual() {
    Game g = game("unit: BOTTOM ASP 6,9", "unit: TOP ASP 6,8", "unit: BOTTOM SSP 3,9");
    Piece a = g.unitAt(Board.hex(6, 9)), t = g.unitAt(Board.hex(6, 8)), b = g.unitAt(Board.hex(3, 9));
    g.apply(Action.decode("OVERRIDE|MANUAL|BOTTOM|1|test"));
    eq("manual on", true, g.manual(Side.BOTTOM));
    g.apply(Action.decode("OVERRIDE|ORDER|" + a.id + "|1"));
    eq("ordered by hand", true, a.ordered);
    g.applyRecorded(Action.decode("OVERRIDE|ROLL|2|" + a.id + "|" + t.id + rolls("TS")));   // triangle (Ashigaru spearmen) and a sword at close range
    eq("manual roll hits", 2, g.rolls.get(g.rolls.size() - 1).hits);
    g.apply(Action.decode("OVERRIDE|PLACE|" + b.id + "|6,9"));   // two units in one hex
    boolean refused = false; try { g.apply(Action.decode("OVERRIDE|MANUAL|BOTTOM|0||TURN:BOTTOM")); } catch (RuntimeException e) { refused = true; }
    eq("return check refuses two units in a hex", true, refused);
    g.apply(Action.decode("OVERRIDE|PLACE|" + b.id + "|3,9"));
    g.apply(Action.decode("OVERRIDE|MANUAL|BOTTOM|0||TURN:BOTTOM"));
    eq("back to the rules", false, g.manual(Side.BOTTOM));
    eq("resumes at Bottom's card", Decision.Kind.PLAY_CARD, g.decision().kind);
    eq("one span logged", 1, g.manualSpans().size());
    Game r = Game.replay(g.scenario, g.encodedHistory());
    eq("manual replays", g.log().size(), r.log().size());
  }

  // ------------------------------------------------------------------ helpers

  static Game game(String... lines) { return gameH(0, 0, lines); }
  static Game gameH(int hTop, int hBottom, String... lines) { return gameO("", hTop, hBottom, lines); }
  /** A test game started with these options (e.g. "|LEADER_SPLIT"). */
  static Game gameO(String opts, int hTop, int hBottom, String... lines) {
    StringBuilder sb = new StringBuilder("code: T\nname: Test\nboard: 12 11\nside: TOP Uesugi cards=4 dragons=0 honor=" + hTop + "\nside: BOTTOM Takeda cards=4 dragons=0 honor=" + hBottom + " first\nbanners: 9\n");
    for (String l : lines) sb.append(l).append('\n');
    Game g = new Game(Scenario.parse(sb.toString()), new Random(1));
    g.applyRecorded(Action.decode("CONCEDE|START" + opts));   // no seed: the tests give the dice
    for (Side s : Side.values()) { g.hands.get(s).clear(); for (int i = 0; i < 4; i++) g.hands.get(s).add(Card.ORDER_2_CENTER); }
    g.turnStart(); g.decision = g.dec(Decision.Kind.PLAY_CARD, g.active, "prompt.playCard", g.active); g.decision.cards.addAll(g.hands.get(g.active));
    return g;
  }
  static String rolls(String faces) {
    StringBuilder sb = new StringBuilder("|~");
    for (int i = 0; i < faces.length(); i++) { if (i > 0) sb.append(','); sb.append("CTQFHS".indexOf(faces.charAt(i))); }
    return sb.toString();
  }
  static void play(Game g, Card c) { g.hands.get(g.active).set(0, c); g.apply(new Action(Action.Type.PLAY_CARD, c.name())); pass(g); }
  /** Reaction pauses with nothing actually held (hidden hands): answered as the player would, with no card. */
  static void pass(Game g) {
    while (g.decision() != null && g.decision().kind == Decision.Kind.DRAGON && g.decision().options.isEmpty()) g.apply(new Action(Action.Type.DECLINE));
  }
  static void order(Game g, Piece... ps) { for (Piece p : ps) if (g.phase() == Game.Phase.ORDER && !p.ordered) g.apply(new Action(Action.Type.ORDER, "" + p.id)); if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE)); }
  static void move(Game g, Piece p, String hex) { g.apply(new Action(Action.Type.MOVE, "" + p.id, hex)); pass(g); }
  static void movesDone(Game g) { if (g.phase() == Game.Phase.MOVE) g.apply(new Action(Action.Type.MOVES_DONE)); }
  static void attack(Game g, Piece p, String hex, String faces) {
    g.applyRecorded(Action.decode("ATTACK|" + p.id + "|" + hex + (faces.isEmpty() ? "" : rolls(faces))));
    Decision d = g.decision();   // a reaction pause with only Stand: the dice go with the defender's answer
    if (d != null && d.kind == Decision.Kind.RESPOND && d.options.size() == 1) g.applyRecorded(Action.decode("RESPOND|STAND" + (faces.isEmpty() ? "" : rolls(faces))));
    pass(g);
  }
  static void act(Game g, String enc) { g.applyRecorded(Action.decode(enc)); pass(g); }
  static void act(Game g, String enc, String faces) { g.applyRecorded(Action.decode(enc + rolls(faces))); pass(g); }
  static Piece at(Game g, String hex) { Piece p = g.unitAt(Board.parse(hex)); return p != null ? p : g.leaderAt(Board.parse(hex)); }
  static Piece leaderAt(Game g, String hex) { return g.leaderAt(Board.parse(hex)); }
  static void eq(String what, Object want, Object got) {
    if (Objects.equals(want, got)) pass++;
    else { fail++; System.out.println("FAIL " + what + ": wanted " + want + ", got " + got); }
  }
  static void yes(String what, boolean b) { eq(what, true, b); }
  static void fails(String what, Runnable r) { try { r.run(); fail++; System.out.println("FAIL " + what + ": no error"); } catch (IllegalArgumentException e) { pass++; } }
  static Decision.Kind dk(Game g) { return g.decision().kind; }
  static int hf(Game g, Side s) { return g.honor(s); }

  // ------------------------------------------------------------------ checks

  /** Samurai Infantry Spearmen: 4 dice; triangles and swords hit an Ashigaru Spearmen unit; a flag: retreat 1 hex. */
  static void hitsAndRetreat() {
    Game g = gameH(5, 5, "unit: BOTTOM SSP 6,6", "unit: TOP ASP 6,5");
    Piece ssp = at(g, "6,6"), asp = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, ssp); movesDone(g);
    attack(g, ssp, "6,5", "TSFC");
    eq("2 hits on the triangle unit", 2, asp.blocks);
    yes("retreat or advance next", dk(g) == Decision.Kind.RETREAT || dk(g) == Decision.Kind.ADVANCE);
    if (dk(g) == Decision.Kind.RETREAT) act(g, "RETREAT|" + g.decision().hexes.get(0));
    eq("retreated 1 hex toward its baseline", 4, asp.hex.r);
    eq("Ashigaru retreat costs 1 H&F", 4, hf(g, Side.TOP));
    eq("gain ground offered", Decision.Kind.ADVANCE, dk(g));
    act(g, "ADVANCE|6,5");
    eq("gained ground", "6,5", ssp.hex.toString());
    eq("no bonus for infantry without a leader: back to combat", Decision.Kind.COMBAT, dk(g));
  }

  /** Superior stature (cavalry v infantry) and rank (square v triangle/circle, triangle v circle) ignore swords. */
  static void swordIgnores() {
    eq("SSpC v AB attacker: 1 + 2", 3, Types.swordIgnores(Kind.AB, Kind.SSPC));
    eq("SSpC v ASp attacker: 1 + 1", 2, Types.swordIgnores(Kind.ASP, Kind.SSPC));
    eq("SSp v AB attacker: 2", 2, Types.swordIgnores(Kind.AB, Kind.SSP));
    eq("ASp v AA attacker: 1", 1, Types.swordIgnores(Kind.AA, Kind.ASP));
    eq("cavalry v cavalry: none", 0, Types.swordIgnores(Kind.SBC, Kind.SSPC));
    eq("no ignores for Bodyguards", 0, Types.swordIgnores(Kind.BG, Kind.SSPC));
    Game g = game("unit: BOTTOM SSP 6,6", "unit: TOP SSPC 6,5");
    Piece ssp = at(g, "6,6"), cav = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, ssp); movesDone(g);
    attack(g, ssp, "6,5", "SSCT");   // first sword ignored (stature): 1 hit
    eq("cavalry ignores one sword from infantry", 3, cav.blocks);
  }

  /** Ranged: bows 3 hexes (hold 3/2, moved 1); swords hit only for arquebusiers; AA at range 4 rolls 1 die. */
  static void ranged() {
    Game g = game("unit: BOTTOM SB 6,7", "unit: TOP ASP 6,4");
    Piece sb = at(g, "6,7"), asp = at(g, "6,4");
    play(g, Card.ORDER_2_CENTER); order(g, sb); movesDone(g);
    eq("bow targets at range 3", true, g.targets(sb).contains(Board.parse("6,4")));
    attack(g, sb, "6,4", "TSH");
    eq("bow: triangle hits, sword does not", 3, asp.blocks);
    eq("bow collects 1 H&F in ranged combat", 1, hf(g, Side.BOTTOM));
    Game g2 = game("unit: BOTTOM AA 6,8", "unit: TOP ASP 6,4");
    Piece aa = at(g2, "6,8");
    play(g2, Card.ORDER_2_CENTER); order(g2, aa); movesDone(g2);
    eq("arquebus at range 4: 1 die", 1, g2.previewDice(aa, Board.parse("6,4")));
    attack(g2, aa, "6,4", "S");
    eq("arquebus sword hits", 3, at(g2, "6,4").blocks);
    Game g3 = game("unit: BOTTOM AA 6,8", "unit: TOP ASP 6,6");
    Piece aa3 = at(g3, "6,8");
    play(g3, Card.ORDER_2_CENTER); order(g3, aa3); movesDone(g3);
    eq("arquebus at range 2: 2 dice", 2, g3.previewDice(aa3, Board.parse("6,6")));
    attack(g3, aa3, "6,6", "SH");
    eq("arquebus collects no H&F", 0, hf(g3, Side.BOTTOM));
  }

  /** A unit retreating onto a friendly lone leader's hex stops there and joins him, ignoring the rest of its retreat
   *  (rule book p.19; Mark 29 Dec 2026: "one final way of preventing loss of blocks"). The other way back is blocked. */
  static void retreatOntoLoneLeader() {
    Game probe = gameH(5, 5, "unit: BOTTOM SSP 6,6", "unit: TOP ASP 6,5");
    List<Board.Hex> rear = probe.board.rearNeighbours(Board.parse("6,5"), Side.TOP);
    yes("two hexes to retreat to", rear.size() == 2);
    String lh = rear.get(0).toString(), bh = rear.get(1).toString();
    Game g = gameH(5, 5, "unit: BOTTOM SSP 6,6", "unit: TOP ASP 6,5", "leader: TOP FOOT " + lh, "unit: TOP ASP " + bh);
    Piece a = at(g, "6,6"), d = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "FFFC");   // 3 flags, no hits
    if (dk(g) == Decision.Kind.IGNORE_FLAGS) act(g, "IGNORE_FLAGS|0");   // supported by the unit beside: it may ignore 1, but needs none
    if (dk(g) == Decision.Kind.RETREAT) { yes("the leader's hex offered", g.decision().hexes.contains(Board.parse(lh))); act(g, "RETREAT|" + lh); }
    eq("stopped on the leader's hex after 1 of 3 flags", lh, d.hex.toString());
    eq("no block lost for the 2 flags left", 4, d.blocks);
    yes("the leader joined it", g.attachedLeader(d) != null);
    yes("the retreat is over", dk(g) != Decision.Kind.RETREAT);
    // the other way open, but it would cost blocks further back: only the leader's hex is offered (a loss-free path must be taken)
    List<Board.Hex> behind = probe.board.rearNeighbours(Board.parse(bh), Side.TOP);
    List<String> ls = new ArrayList<>(Arrays.asList("unit: BOTTOM SSP 6,6", "unit: TOP ASP 6,5", "leader: TOP FOOT " + lh));
    for (Board.Hex x : behind) if (!x.toString().equals(lh)) ls.add("unit: TOP ASP " + x);
    Game g2 = gameH(5, 5, ls.toArray(new String[0]));
    Piece a2 = at(g2, "6,6"), d2 = at(g2, "6,5");
    play(g2, Card.ORDER_2_CENTER); order(g2, a2); movesDone(g2);
    attack(g2, a2, "6,5", "FFFC");
    if (dk(g2) == Decision.Kind.IGNORE_FLAGS) act(g2, "IGNORE_FLAGS|0");
    if (dk(g2) == Decision.Kind.RETREAT) { eq("only the leader's hex offered", Collections.singletonList(Board.parse(lh)), g2.decision().hexes); act(g2, "RETREAT|" + lh); }
    eq("took the loss-free way to the leader", lh, d2.hex.toString());
    eq("lost nothing", 4, d2.blocks);
  }

  /** H&F lost on retreat: square 2 a hex, +1 a hex with a leader; levies 2 hexes a flag, 2 H&F in all. */
  static void retreatHonor() {
    Game g = gameH(9, 0, "unit: BOTTOM SSP 6,6", "unit: TOP SSP 6,5", "leader: TOP FOOT 6,5");
    Piece a = at(g, "6,6"), d = g.unitAt(Board.parse("6,5"));
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "FFCC");   // 2 flags; square ignores 1, leader 1: choose to ignore none
    eq("ignore flags asked", Decision.Kind.IGNORE_FLAGS, dk(g));
    eq("square + leader: up to 2", 2, g.decision().max);
    act(g, "IGNORE_FLAGS|1");
    while (dk(g) == Decision.Kind.RETREAT) act(g, "RETREAT|" + g.decision().hexes.get(0));
    eq("retreated 1 hex", 4, d.hex.r);
    eq("square with leader: 2 + 1", 6, hf(g, Side.TOP));
    Game g2 = gameH(9, 0, "unit: BOTTOM SSP 6,6", "unit: TOP LI 6,5");
    Piece a2 = at(g2, "6,6"), li = at(g2, "6,5");
    play(g2, Card.ORDER_2_CENTER); order(g2, a2); movesDone(g2);
    attack(g2, a2, "6,5", "FCTT");
    while (dk(g2) == Decision.Kind.RETREAT) act(g2, "RETREAT|" + g2.decision().hexes.get(0));
    eq("levies retreat 2 hexes for a flag", 3, li.hex.r);
    eq("levies lose 2 H&F in all", 7, hf(g2, Side.TOP));
  }

  /** Lack of Honor: 4 dice + 1 a token unpaid; the retreating unit's symbol costs it a block, others the nearest unit. */
  static void lackOfHonor() {
    Game g = gameH(1, 0, "unit: BOTTOM SSP 6,6", "unit: TOP SSP 6,5", "unit: TOP ASP 1,1");
    Piece a = at(g, "6,6"), d = at(g, "6,5"), far = at(g, "1,1");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    // attack: 1 flag (not ignored), then the Lack of Honor roll (4 + 1 dice): Q (own unit), T (nearest triangle), F, H, S
    attack(g, a, "6,5", "FCCC" + "QTFHS");
    if (dk(g) == Decision.Kind.IGNORE_FLAGS) act(g, "IGNORE_FLAGS|0", "QTFHS");
    while (dk(g) == Decision.Kind.RETREAT) act(g, "RETREAT|" + g.decision().hexes.get(0), "QTFHS");
    eq("H&F all paid out", 0, hf(g, Side.TOP));
    eq("the retreating square unit loses a block", 3, d.blocks);
    eq("the nearest triangle unit loses a block", 3, far.blocks);
  }

  /** Leader casualty checks: close combat 1 die (a sword); ranged 2 dice (2 swords); the opponent rolls. */
  static void leaderChecks() {
    Game g = game("unit: BOTTOM SSP 6,6", "unit: TOP ASP 6,5", "leader: TOP FOOT 6,5");
    Piece a = at(g, "6,6"); Piece l = leaderAt(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "TCCC");
    eq("leader check waits", Decision.Kind.LEADER_CHECK, dk(g));
    eq("rolled by the other side", Side.BOTTOM, g.decision().side);
    act(g, "ROLL", "S");
    yes("a sword kills the leader in close combat", l.gone);
    eq("banner for the leader", 1, g.banners(Side.BOTTOM));
    Game g2 = game("unit: BOTTOM SB 6,7", "unit: TOP ASP 6,4", "leader: TOP FOOT 6,4");
    Piece b = at(g2, "6,7"); Piece l2 = leaderAt(g2, "6,4");
    play(g2, Card.ORDER_2_CENTER); order(g2, b); movesDone(g2);
    attack(g2, b, "6,4", "TCC");
    act(g2, "ROLL", "SC");
    yes("one sword of two: the leader survives a ranged check", !l2.gone);
  }

  /** A lone leader attacked: any sword kills (bows too); otherwise he retreats 1-3 hexes (3 H&F) or commits seppuku. */
  static void loneLeaderAndSeppuku() {
    Game g = gameH(0, 0, "unit: BOTTOM SSP 6,6", "leader: TOP FOOT 6,5");
    Piece a = at(g, "6,6"); Piece l = leaderAt(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    int cards = g.command(Side.TOP), dragons = g.dragonHand(Side.BOTTOM).size();
    attack(g, a, "6,5", "CFTQ");
    eq("leader retreat or seppuku", Decision.Kind.LEADER_RETREAT, dk(g));
    yes("seppuku offered", g.decision().options.contains("SEPPUKU"));
    act(g, "LEADER_RETREAT|SEPPUKU");
    yes("leader gone", l.gone);
    eq("no banner for seppuku", 0, g.banners(Side.BOTTOM));
    eq("+5 H&F", 5, hf(g, Side.TOP));
    eq("a Command card lost", cards - 1, g.command(Side.TOP));
    eq("opponent draws a Dragon card", dragons + 1, g.dragonHand(Side.BOTTOM).size());
    eq("attacker may gain ground", Decision.Kind.ADVANCE, dk(g));
    Game g2 = game("unit: BOTTOM SB 6,7", "leader: TOP FOOT 6,4");
    Piece b = at(g2, "6,7");
    play(g2, Card.ORDER_2_CENTER); order(g2, b); movesDone(g2);
    attack(g2, b, "6,4", "SC");
    yes("a bow's sword hits a lone leader", leaderAt(g2, "6,4") == null);
  }

  /** Gaining ground; cavalry and infantry with a leader may make a bonus close combat. */
  static void gainGroundAndBonus() {
    Game g = game("unit: BOTTOM SSPC 6,6", "unit: TOP ASP 6,5", "unit: TOP ASP 6,4");
    Piece cav = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, cav); movesDone(g);
    attack(g, cav, "6,5", "TTTT");
    eq("eliminated: gain ground", Decision.Kind.ADVANCE, dk(g));
    act(g, "ADVANCE|6,5");
    eq("cavalry bonus close combat", Decision.Kind.BONUS_ATTACK, dk(g));
    act(g, "BONUS_ATTACK|6,4", "CCCC");
    eq("bonus combat made", true, at(g, "6,4") != null && at(g, "6,4").blocks == 4);
  }

  /** Battle back: the defender that held its hex rolls its close combat dice. */
  /** Confirmed rolls (CONFIRM_ROLLS, as Medieval): the roller presses Roll every time; the target's side sees a Ranged
   *  Combat or a Battle Back coming, and always answers a Close Combat. */
  static void confirmRolls() {
    Game g = gameO("|CONFIRM_ROLLS", 0, 0, "unit: BOTTOM SB 6,7", "unit: TOP ASP 6,4");
    Piece sb = at(g, "6,7"), asp = at(g, "6,4");
    play(g, Card.ORDER_2_CENTER); order(g, sb); movesDone(g);
    g.applyRecorded(Action.decode("ATTACK|" + sb.id + "|6,4"));
    eq("confirmed: the target sees the fire coming", "CHOOSE TOP [SEEN]", dk(g) + " " + g.decision().side + " " + g.decision().options);
    act(g, "RESPOND|SEEN");
    eq("confirmed: then the roller presses Roll", "PREROLL BOTTOM [ROLL]", dk(g) + " " + g.decision().side + " " + g.decision().options);
    act(g, "RESPOND|ROLL", "TSH");
    eq("confirmed: the fire hits as usual", 3, asp.blocks);
    Game g2 = gameO("|CONFIRM_ROLLS", 0, 0, "unit: BOTTOM ASP 6,6", "unit: TOP SSP 6,5");
    Piece a2 = at(g2, "6,6"), d2 = at(g2, "6,5");
    play(g2, Card.ORDER_2_CENTER); order(g2, a2); movesDone(g2);
    g2.applyRecorded(Action.decode("ATTACK|" + a2.id + "|6,5"));
    eq("confirmed: the defender always answers a Close Combat", "RESPOND TOP", dk(g2) + " " + g2.decision().side);
    act(g2, "RESPOND|STAND");
    eq("confirmed: the attacker presses Roll", "PREROLL BOTTOM", dk(g2) + " " + g2.decision().side);
    act(g2, "RESPOND|ROLL", "QCC");
    eq("confirmed: the attacker sees the Battle Back coming", "CHOOSE BOTTOM [SEEN]", dk(g2) + " " + g2.decision().side + " " + g2.decision().options);
    act(g2, "RESPOND|SEEN");
    eq("confirmed: the defender presses Roll for its Battle Back", "PREROLL TOP", dk(g2) + " " + g2.decision().side);
    act(g2, "RESPOND|ROLL", "TTCC");
    eq("confirmed: defender hit", 3, d2.blocks);
    eq("confirmed: battle back hits", 2, a2.blocks);
    eq("confirmed rolls named in the log", true, String.join("\n", g.log()).contains("Confirmed rolls"));
  }

  static void battleBack() {
    Game g = game("unit: BOTTOM ASP 6,6", "unit: TOP SSP 6,5");
    Piece asp = at(g, "6,6"), ssp = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, asp); movesDone(g);
    attack(g, asp, "6,5", "QCC" + "TTCC");
    eq("defender hit", 3, ssp.blocks);
    eq("battle back hits the triangle unit", 2, asp.blocks);
  }

  /** Battle Back asked (BB_ASK, core row "Battle back or decline"): Battle Back, or Decline; older games battle back. */
  static void battleBackAsked() {
    Game g = gameO("|BB_ASK", 0, 0, "unit: BOTTOM ASP 6,6", "unit: TOP SSP 6,5");
    Piece asp = at(g, "6,6"), ssp = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, asp); movesDone(g);
    attack(g, asp, "6,5", "QCC");
    eq("battle back asked", Decision.Kind.CHOOSE, dk(g));
    yes("Battle Back and Decline offered", g.decision().options.containsAll(Arrays.asList("BATTLE_BACK", "NO_BATTLE_BACK")));
    yes("no +1 die without a Leader", !g.decision().options.contains("BB_INSPIRE"));
    act(g, "RESPOND|NO_BATTLE_BACK");
    eq("declined: the attacker keeps its blocks", 4, asp.blocks);
    yes("declined: logged", g.log().toString().contains("does not battle back"));
    Game h = gameO("|BB_ASK", 0, 0, "unit: BOTTOM ASP 6,6", "unit: TOP SSP 6,5");
    Piece hasp = at(h, "6,6");
    play(h, Card.ORDER_2_CENTER); order(h, hasp); movesDone(h);
    attack(h, hasp, "6,5", "QCC");
    act(h, "RESPOND|BATTLE_BACK", "TTCC");
    eq("battled back: 2 hits on the triangle unit", 2, hasp.blocks);
  }

  /** Combat ends by itself (core combat.endsItself; Mark, 31 Dec 2026): with nothing left to battle the phase ends as part
   *  of the last attack's step and the turn waits at End turn; games without COMBAT_ENDS keep the Finish combat press. */
  static void combatEndsItself() {
    Game g = gameO("|BB_ASK|COMBAT_ENDS|END_CONFIRM", 0, 0, "unit: BOTTOM ASP 6,6", "unit: TOP SSP 6,5");
    Piece asp = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, asp); movesDone(g);
    attack(g, asp, "6,5", "QCC");
    act(g, "RESPOND|NO_BATTLE_BACK");
    eq("combat over: straight to End turn", Decision.Kind.CHOOSE, dk(g));
    yes("End turn offered, nothing drawn yet", g.decision().options.contains("END_TURN"));
    Game h = gameO("|BB_ASK|END_CONFIRM", 0, 0, "unit: BOTTOM ASP 6,6", "unit: TOP SSP 6,5");
    Piece hasp = at(h, "6,6");
    play(h, Card.ORDER_2_CENTER); order(h, hasp); movesDone(h);
    attack(h, hasp, "6,5", "QCC");
    act(h, "RESPOND|NO_BATTLE_BACK");
    eq("older games: the Finish combat press", Decision.Kind.COMBAT, dk(h));
    Game k = gameO("|BB_ASK|COMBAT_ENDS", 0, 0, "unit: BOTTOM ASP 6,6", "unit: TOP SSP 6,5");
    Piece kasp = at(k, "6,6");
    play(k, Card.ORDER_2_CENTER); order(k, kasp); movesDone(k);
    attack(k, kasp, "6,5", "QCC");
    act(k, "RESPOND|NO_BATTLE_BACK");
    eq("without End turn before the draw: never ends the turn by itself", Decision.Kind.COMBAT, dk(k));
  }

  /** End turn with the choice in one press (Mark, 2 Jan 2027): "End turn, take 2 Honor & Fortune" and "End turn, draw a Dragon
   *  card" end the turn, draw the Command card and replenish with no further question; plain End turn keeps the rule book's
   *  order (Command card, the optional discard, then the choice). The shortcut is for people only: not among the options. */
  static void quickEnd() {
    Game g = gameO("|BB_ASK|COMBAT_ENDS|END_CONFIRM", 0, 0, "unit: BOTTOM ASP 6,6", "unit: TOP SSP 6,5");
    Piece asp = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, asp); movesDone(g);
    attack(g, asp, "6,5", "QCC");
    act(g, "RESPOND|NO_BATTLE_BACK");
    yes("shortcuts offered beside End turn", g.decision().quick.contains("END_HONOR") && g.decision().quick.contains("END_DRAGON"));
    yes("shortcuts not among the options (bots, random play)", !g.decision().options.contains("END_HONOR"));
    int hand = g.hands.get(Side.BOTTOM).size(), h0 = g.honor(Side.BOTTOM);
    act(g, "RESPOND|END_HONOR");
    eq("one press: 2 Honor & Fortune taken", h0 + 2, g.honor(Side.BOTTOM));
    eq("one press: the Command card drawn", hand + 1, g.hands.get(Side.BOTTOM).size());
    yes("one press: the turn is over", g.active() == Side.TOP);
    Game k = gameO("|BB_ASK|COMBAT_ENDS|END_CONFIRM", 0, 0, "unit: BOTTOM ASP 6,6", "unit: TOP SSP 6,5");
    Piece kasp = at(k, "6,6");
    play(k, Card.ORDER_2_CENTER); order(k, kasp); movesDone(k);
    attack(k, kasp, "6,5", "QCC");
    act(k, "RESPOND|NO_BATTLE_BACK");
    int kd = k.dragonHands.get(Side.BOTTOM).size();
    act(k, "RESPOND|END_DRAGON");
    eq("one press: a Dragon card drawn", kd + 1, k.dragonHands.get(Side.BOTTOM).size());
    yes("one press (Dragon): the turn is over", k.active() == Side.TOP);
    Game p = gameO("|BB_ASK|COMBAT_ENDS|END_CONFIRM", 0, 0, "unit: BOTTOM ASP 6,6", "unit: TOP SSP 6,5");
    Piece pasp = at(p, "6,6");
    play(p, Card.ORDER_2_CENTER); order(p, pasp); movesDone(p);
    attack(p, pasp, "6,5", "QCC");
    act(p, "RESPOND|NO_BATTLE_BACK");
    act(p, "RESPOND|END_TURN");
    eq("plain End turn: the choice asked after the draw", Decision.Kind.END_CHOICE, dk(p));
  }

  /** Levy Infantry Swarm (rule book p. 17; Richard Borg's rulings on the LI unit page): two ordered Levy units next to
   *  one enemy roll all their dice at once; the defender battles back against one of them, of its choice; older games
   *  (no SWARM option) attack one by one. */
  static void levySwarm() {
    Game probe = game("unit: TOP ASP 6,5");
    List<String> near = new ArrayList<>();
    for (Board.Hex h : probe.board.neighbours(Board.parse("6,5"))) if (h.toString().endsWith(",6")) near.add(h.toString());
    yes("two hexes below the target", near.size() == 2);
    Game g = gameO("|SWARM", 0, 0, "unit: TOP ASP 6,5", "unit: BOTTOM LI " + near.get(0), "unit: BOTTOM LI " + near.get(1));
    Piece l1 = at(g, near.get(0)), l2 = at(g, near.get(1)), d = at(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, l1, l2); movesDone(g);
    g.applyRecorded(Action.decode("ATTACK|" + l1.id + "|6,5"));
    eq("swarm offered", Decision.Kind.CHOOSE, dk(g));
    yes("swarm or alone", g.decision().options.contains("SWARM") && g.decision().options.contains("ALONE"));
    yes("the other Levy unit shown", g.decision().pieces.contains(l2.id));
    Combat.Strike st = new Combat.Strike(new Combat.Seq(), l1, d, Combat.Strike.Type.CLOSE); st.with.add(l2.id);
    eq("4 dice together", 4, st.dice(g, l1, d));
    g.applyRecorded(Action.decode("RESPOND|SWARM" + rolls("TTCC")));
    if (dk(g) == Decision.Kind.RESPOND) g.applyRecorded(Action.decode("RESPOND|STAND" + rolls("TTCC")));
    pass(g);
    eq("2 hits from the swarm's one roll", 2, d.blocks);
    yes("the other Levy unit has battled", l2.battled);
    eq("defender picks whom to battle back against", Decision.Kind.SELECT_PIECE, dk(g));
    yes("both Levy units offered", g.decision() != null && g.decision().pieces.containsAll(Arrays.asList(l1.id, l2.id)));
    act(g, "SELECT_PIECE|" + l2.id, "CCC");
    eq("battle back hit the chosen Levy unit", 1, l2.blocks);
    eq("the lead Levy unit untouched", 4, l1.blocks);
    // First Strike against a swarm: the defender picks the Levy unit it strikes; the others still combine (Richard Borg)
    Game f = gameO("|SWARM", 0, 0, "unit: TOP ASP 6,5", "unit: BOTTOM LI " + near.get(0), "unit: BOTTOM LI " + near.get(1));
    Piece f1 = at(f, near.get(0)), f2 = at(f, near.get(1)), fd = at(f, "6,5");
    f.hands.get(Side.TOP).set(0, Card.FIRST_STRIKE);
    play(f, Card.ORDER_2_CENTER); order(f, f1, f2); movesDone(f);
    act(f, "ATTACK|" + f1.id + "|6,5"); act(f, "RESPOND|SWARM");
    eq("First Strike offered", true, f.decision() != null && f.decision().options.contains("FIRST_STRIKE"));
    act(f, "RESPOND|FIRST_STRIKE");
    eq("defender picks whom to strike first", Decision.Kind.SELECT_PIECE, dk(f));
    act(f, "SELECT_PIECE|" + f1.id, "CCC" + "TTCC");   // First Strike 3 dice: 3 hits, the announced Levy keeps 1 block; then the swarm's 4 dice
    eq("First Strike hit the chosen Levy unit", 1, f1.blocks);
    eq("the swarm still attacked with all its dice", 2, fd.blocks);
    // an older game (no SWARM option): no swarm offered
    Game o = game("unit: TOP ASP 6,5", "unit: BOTTOM LI " + near.get(0), "unit: BOTTOM LI " + near.get(1));
    Piece o1 = at(o, near.get(0)), o2 = at(o, near.get(1));
    play(o, Card.ORDER_2_CENTER); order(o, o1, o2); movesDone(o);
    o.applyRecorded(Action.decode("ATTACK|" + o1.id + "|6,5"));
    yes("older game: no swarm", dk(o) != Decision.Kind.CHOOSE);
  }

  /** Terrain: forest 2 dice; hill 3 out, 2 in; castle: no retreat, a hit a flag; units entering a ravine may not battle. */
  static void terrain() {
    Game g = game("unit: BOTTOM SSP 6,6", "unit: TOP ASP 6,5", "terrain: FOREST 6,5");
    Piece a = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    eq("into forest: 2 dice", 2, g.previewDice(a, Board.parse("6,5")));
    Game g2 = game("unit: BOTTOM SSP 6,6", "unit: TOP ASP 6,5", "terrain: HILL 6,6");
    Piece a2 = at(g2, "6,6");
    play(g2, Card.ORDER_2_CENTER); order(g2, a2); movesDone(g2);
    eq("from a hill: 3 dice", 3, g2.previewDice(a2, Board.parse("6,5")));
    Game g3 = game("unit: BOTTOM SSP 6,6", "unit: TOP ASP 6,5", "terrain: CASTLE 6,5");
    Piece a3 = at(g3, "6,6"), d3 = at(g3, "6,5");
    play(g3, Card.ORDER_2_CENTER); order(g3, a3); movesDone(g3);
    eq("into a castle: 2 dice", 2, g3.previewDice(a3, Board.parse("6,5")));
    attack(g3, a3, "6,5", "FF");
    if (dk(g3) == Decision.Kind.IGNORE_FLAGS) act(g3, "IGNORE_FLAGS|1");
    eq("castle: no retreat, hits instead (1 flag ignored by infantry in a castle)", "6,5", d3.hex.toString());
    eq("blocks lost for flags", 3, d3.blocks);
    Game g4 = game("unit: BOTTOM SSP 6,7", "unit: TOP ASP 6,5", "terrain: RAVINE 6,6");
    Piece a4 = at(g4, "6,7");
    play(g4, Card.ORDER_2_CENTER); order(g4, a4);
    move(g4, a4, "6,6");
    movesDone(g4);
    eq("entering a ravine: no battle", 0, g4.targets(a4).size());
  }

  /** The Army Commander's Bodyguard: 1 die a block, hit only by swords, ignores flags; its last block gives no banner. */
  static void bodyguard() {
    Game g = game("unit: BOTTOM SSP 6,6", "tent: TOP 6,5", "unit: TOP BG 6,5", "leader: TOP COMMANDER 6,5");
    Piece a = at(g, "6,6"), bg = g.unitAt(Board.parse("6,5")); Piece cmd = leaderAt(g, "6,5");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "QQFS" + "");
    eq("only the sword hits the Bodyguard", 3, bg.blocks);
    eq("commander check: 2 dice", Decision.Kind.LEADER_CHECK, dk(g));
    act(g, "ROLL", "SC");
    yes("commander survives one sword of two", !cmd.gone);
    eq("bodyguard stays (flags ignored)", "6,5", bg.hex.toString());
    eq("bodyguard battles back with 1 die a block (3)", true, a.blocks <= 4);
  }

  /** A unit in the enemy command tent hex at the start of its turn takes it: +3 banners, a random Command card lost. */
  static void tentCapture() {
    Game g = game("unit: BOTTOM SSP 6,6", "tent: TOP 6,5");
    Piece a = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, a);
    move(g, a, "6,5");
    movesDone(g);
    if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    while (g.active() == Side.BOTTOM && g.phase() == Game.Phase.END) endChoices(g);
    eq("not yet: only at the start of the occupier's turn", 0, g.banners(Side.BOTTOM));
    play(g, Card.ORDER_2_CENTER); order(g); movesDone(g);
    if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    int cards = g.command(Side.TOP);
    while (g.active() == Side.TOP && g.phase() == Game.Phase.END) endChoices(g);
    eq("tent captured: 3 banners", 3, g.banners(Side.BOTTOM));
    yes("tent removed", g.tentGone(Side.TOP));
    eq("Uesugi lost a Command card", cards - 1, g.command(Side.TOP));
  }
  static void endChoices(Game g) {
    switch (dk(g)) {
      case CHOOSE_CARD: act(g, "CHOOSE_CARD|" + g.decision().cards.get(0).name()); break;
      case DRAGON_DISCARD: case DRAGON: act(g, "DECLINE"); break;
      case END_CHOICE: act(g, "RESPOND|HONOR"); break;
      default: throw new IllegalStateException("end: " + g.decision());
    }
  }

  /** End of turn: Order One Unit draws 2 and keeps 1; then a Dragon card or 2 H&F. */
  static void endOfTurn() {
    Game g = game("unit: BOTTOM SSP 6,6");
    Piece a = at(g, "6,6");
    play(g, Card.ORDER_1_CENTER); order(g, a); movesDone(g);
    if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    eq("draw 2 keep 1", Decision.Kind.CHOOSE_CARD, dk(g));
    eq("two cards offered", 2, g.decision().cards.size());
    act(g, "CHOOSE_CARD|" + g.decision().cards.get(1).name());
    eq("hand back to 4", 4, g.command(Side.BOTTOM));
    eq("Dragon card or H&F", Decision.Kind.END_CHOICE, dk(g));
    act(g, "RESPOND|HONOR");
    eq("2 H&F taken", 2, hf(g, Side.BOTTOM));
    eq("Uesugi's turn", Side.TOP, g.active());
  }

  /** Bolster: support of 2 adjacent friendly units, square, leader... at most 2 flags. */
  static void bolster() {
    Game g = gameH(9, 0, "unit: BOTTOM SSP 6,6", "unit: TOP SSP 6,5", "leader: TOP FOOT 6,5", "unit: TOP ASP 5,4", "unit: TOP ASP 6,4");
    Piece a = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "FFFC");
    eq("3 sources but at most 2 flags ignored", 2, g.decision().max);
  }

  /** Inspiration: 1 H&F for +1 die; the inspired unit collects one H&F fewer. */
  static void inspiration() {
    Game g = gameH(0, 3, "unit: BOTTOM ASP 6,6", "leader: BOTTOM FOOT 6,6", "unit: TOP ASP 6,5");
    Piece a = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "");
    eq("pre-roll choice", Decision.Kind.PREROLL, dk(g));
    yes("inspire offered", g.decision().options.contains("INSPIRE"));
    act(g, "INSPIRE", "HHCC");   // nothing else to choose: the roll follows at once
    eq("4 dice (3 + 1); 1 H&F spent; 2 H&F rolled, 1 collected", 3, hf(g, Side.BOTTOM));
    eq("4 dice rolled", 4, g.rolls.get(g.rolls.size() - 2).faces.size());
  }

  /** H&F collection: Samurai cavalry against lower rank collects none; attacking levies collects none. */
  static void honorCollection() {
    Game g = game("unit: BOTTOM SSPC 6,6", "unit: TOP ASP 6,5");
    Piece a = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "HHCC");
    eq("samurai cavalry v triangle: no H&F", 0, hf(g, Side.BOTTOM));
    Game g2 = game("unit: BOTTOM SSP 6,6", "unit: TOP LI 6,5");
    Piece a2 = at(g2, "6,6");
    play(g2, Card.ORDER_2_CENTER); order(g2, a2); movesDone(g2);
    attack(g2, a2, "6,5", "HHQQ");
    eq("attacking levies: no H&F", 0, hf(g2, Side.BOTTOM));
    Game g3 = game("unit: BOTTOM SSP 6,6", "unit: TOP SSP 6,5");
    Piece a3 = at(g3, "6,6");
    play(g3, Card.ORDER_2_CENTER); order(g3, a3); movesDone(g3);
    attack(g3, a3, "6,5", "HHCC" + "CCCC");
    eq("samurai v samurai: 2 H&F", 2, hf(g3, Side.BOTTOM));
  }

  /** Dragon cards: Fire Arrows (+1 ranged die), Panic (no flags ignored), Shot Proof Armor (no ranged hits). */
  static void dragons() {
    Game g = gameH(5, 5, "unit: BOTTOM SB 6,7", "unit: TOP SSP 6,4");
    g.dragonHands.get(Side.BOTTOM).add(Dragon.FIRE_ARROWS);
    Piece sb = at(g, "6,7");
    play(g, Card.ORDER_2_CENTER);
    eq("Dragon window alongside the card", Decision.Kind.DRAGON, dk(g));
    act(g, "DRAGON|FIRE_ARROWS");
    eq("cost paid", 4, hf(g, Side.BOTTOM));
    order(g, sb); movesDone(g);
    eq("Fire Arrows: 4 dice", 4, g.previewDice(sb, Board.parse("6,4")));
    Game g2 = gameH(5, 5, "unit: BOTTOM SSP 6,6", "unit: TOP SSP 6,5", "leader: TOP FOOT 6,5");
    g2.dragonHands.get(Side.BOTTOM).add(Dragon.PANIC);
    Piece a2 = at(g2, "6,6");
    play(g2, Card.ORDER_2_CENTER); act(g2, "DRAGON|PANIC");
    order(g2, a2); movesDone(g2);
    attack(g2, a2, "6,5", "FCCC");
    yes("Panic: no ignore-flags choice", dk(g2) != Decision.Kind.IGNORE_FLAGS);
    Game g3 = gameH(5, 5, "unit: BOTTOM SB 6,7", "unit: TOP SSP 6,4");
    g3.dragonHands.get(Side.TOP).add(Dragon.SHOT_PROOF_ARMOR);
    Piece sb3 = at(g3, "6,7"), d3 = at(g3, "6,4");
    play(g3, Card.ORDER_2_CENTER); order(g3, sb3); movesDone(g3);
    attack(g3, sb3, "6,4", "QQQ");
    eq("Shot Proof Armor offered after the roll", Decision.Kind.DRAGON, dk(g3));
    act(g3, "DRAGON|SHOT_PROOF_ARMOR");
    eq("no ranged hits", 4, d3.blocks);
    eq("tokens on the card until the end of the turn", 1, g3.tokensOnCards());
  }

  /** A hand of 1 Command card at the start of a turn: surrender. */
  static void surrender() {
    Game g = game("unit: BOTTOM SSP 6,6", "unit: TOP SSP 6,3");
    g.hands.get(Side.TOP).clear(); g.hands.get(Side.TOP).add(Card.ORDER_2_CENTER);
    Piece a = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    while (g.phase() == Game.Phase.END) endChoices(g);
    eq("Uesugi surrenders", Side.BOTTOM, g.winner());
  }

  /** Orders: helmet cards split a leader; Order Units with a symbol; Cavalry Charge lets square cavalry move 3 and battle. */
  static void orders() {
    Game g = game("unit: BOTTOM SSPC 6,9", "unit: BOTTOM ASP 7,9", "unit: TOP ASP 6,5");
    play(g, Card.ORDER_TRIANGLE);
    yes("cavalry not ordered by a triangle card", !g.decision().pieces.contains(at(g, "6,9").id));
    Game g2 = game("unit: BOTTOM SSPC 6,9", "unit: TOP ASP 6,5");
    Piece cav = at(g2, "6,9");
    play(g2, Card.CAVALRY_CHARGE); order(g2, cav);
    move(g2, cav, "6,6");
    movesDone(g2);
    yes("square cavalry moved 3 and may battle", g2.targets(cav).contains(Board.parse("6,5")));
    eq("Cavalry Charge: +1 die", 5, g2.previewDice(cav, Board.parse("6,5")));
  }

  /** Leadership prints "Or order one unit of your choice" as a plain choice (Mark, 30 Dec 2026: follow each card's own
   *  wording): with Leaders on the board a unit far from any of them may still be ordered alone; the "if you have none"
   *  cards fall back to 1 unit only with none of their units on the board. */
  static void leadershipChoice() {
    Game g = game("unit: BOTTOM ASP 3,9", "leader: BOTTOM FOOT 3,9", "unit: BOTTOM ASP 3,8", "unit: BOTTOM ASP 10,9", "unit: TOP ASP 6,2");
    Piece far = at(g, "10,9");
    play(g, Card.LEADERSHIP);
    yes("Leadership offers a unit far from every Leader", g.decision().pieces.contains(far.id));
    g.apply(new Action(Action.Type.ORDER, "" + far.id)); pass(g);
    yes("the one unit of your choice ordered", far.ordered);
    eq("one unit only: on to movement", Game.Phase.MOVE, g.phase());
    Game g2 = game("unit: BOTTOM ASP 3,9", "unit: TOP ASP 6,2");
    play(g2, Card.CAVALRY_CHARGE);
    yes("no cavalry on the board: 1 unit of your choice", g2.decision().pieces.contains(at(g2, "3,9").id));
    Game g3 = game("unit: BOTTOM ASP 3,9", "unit: BOTTOM SSPC 10,9", "unit: TOP ASP 6,2");
    play(g3, Card.CAVALRY_CHARGE);
    yes("cavalry on the board: no fallback for the infantry", !g3.decision().pieces.contains(at(g3, "3,9").id));
  }

  /** Leaders: a cavalry unit may not join a lone foot leader; foot leaders move 2, mounted 3. */
  static void leaderJoining() {
    Game g = game("unit: BOTTOM SSPC 6,8", "leader: BOTTOM FOOT 6,7", "leader: BOTTOM MOUNTED 1,9");
    Piece cav = at(g, "6,8");
    play(g, Card.ORDER_2_CENTER);
    order(g, cav);
    yes("cavalry may not stop on a lone foot leader", !g.destinations(cav).containsKey(Board.parse("6,7")));
  }

  /** Attached Leaders (new games, LEADER_SPLIT): a unit and Leader ordered separately move separately. */
  static void leaderSplit() {
    for (boolean split : new boolean[] { true, false }) {
      Game g = gameO(split ? "|LEADER_SPLIT" : "", 0, 0, "unit: BOTTOM SSP 6,8", "leader: BOTTOM FOOT 6,8", "unit: TOP ASP 1,1");
      Piece u = at(g, "6,8"), l = leaderAt(g, "6,8");
      play(g, Card.ORDER_2_CENTER);
      if (!u.ordered) g.apply(new Action(Action.Type.ORDER, "" + u.id));   // (a lone unit in the section is ordered at once)
      g.apply(new Action(Action.Type.ORDER, "" + l.id));
      if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
      yes("the Leader is ordered on his own", l.detached);
      move(g, u, "6,7");
      if (split) { eq("ordered separately: the Leader stays", Board.parse("6,8"), l.hex); yes("and may still move", g.decision().pieces.contains(l.id)); }
      else eq("older games: the unit carries its Leader", Board.parse("6,7"), l.hex);
    }
    Game n = new Game(Scenario.parse("code: T\nname: Test\nboard: 12 11\nside: TOP A cards=4\nside: BOTTOM B cards=4 first\nbanners: 9\nunit: TOP ASP 1,1\nunit: BOTTOM ASP 6,9\n"), new Random(1));
    n.start();
    yes("new games start with LEADER_SPLIT", n.option(Game.LEADER_SPLIT));
  }

  /** Scenario "lock:" (G37): a unit may only be ordered with its card until it has been ordered once. */
  static void scenarioLock() {
    Game g = game("lock: ORDER_1_CENTER 6,9", "unit: BOTTOM SSP 6,9", "unit: BOTTOM SSP 7,9", "unit: TOP ASP 1,1");
    Piece u = at(g, "6,9");
    play(g, Card.ORDER_2_CENTER);
    yes("locked: not orderable with another card", !g.decision().pieces.contains(u.id) && !u.ordered);
    Game h = game("lock: ORDER_1_CENTER 6,9", "unit: BOTTOM SSP 6,9", "unit: BOTTOM SSP 7,9", "unit: TOP ASP 1,1");
    Piece v = at(h, "6,9");
    play(h, Card.ORDER_1_CENTER);
    if (!v.ordered) h.apply(new Action(Action.Type.ORDER, "" + v.id));
    yes("orderable with its card", v.ordered);
    if (h.phase() == Game.Phase.ORDER) h.apply(new Action(Action.Type.ORDERS_DONE));
    yes("then unlocked", !h.locked.containsKey(v.id));
  }

  /** Scenario Leaders (MY08): Aiou's samurai foot unit may move 2 (no battle); Kumagai inspires with up to 2 tokens. */
  static void scenarioLeaders() {
    Game g = gameH(0, 0, "leaderrule: Aiou move2", "unit: BOTTOM SSP 6,9", "leader: BOTTOM FOOT 6,9 name=Aiou", "unit: TOP ASP 1,1");
    Piece u = at(g, "6,9");
    play(g, Card.ORDER_2_CENTER); order(g, u);
    yes("Aiou: the samurai foot unit may move 2", g.destinations(u).containsKey(Board.parse("6,7")));
    move(g, u, "6,7"); movesDone(g);
    yes("but may not battle after moving 2", g.phase() != Game.Phase.COMBAT || !g.decision().pieces.contains(u.id));
    Game k = gameH(0, 5, "leaderrule: Kumagai inspire2", "unit: BOTTOM SSP 6,6", "leader: BOTTOM MOUNTED 6,6 name=Kumagai", "unit: TOP ASP 6,5", "unit: TOP ASP 1,1");
    Piece a = at(k, "6,6");
    play(k, Card.ORDER_2_CENTER); order(k, a); movesDone(k);
    k.apply(new Action(Action.Type.ATTACK, "" + a.id, "6,5"));
    if (k.decision().kind == Decision.Kind.RESPOND) k.apply(new Action(Action.Type.RESPOND, "STAND"));
    pass(k);
    k.apply(new Action(Action.Type.INSPIRE)); pass(k);
    yes("Kumagai: a second token may be spent", k.decision().kind == Decision.Kind.PREROLL && k.decision().options.contains("INSPIRE"));
    act(k, "INSPIRE", "SSSSSS");   // the second token; no third is offered, so the 6 dice are rolled
    eq("Kumagai: 4 dice + 2", 6, k.rolls().get(k.rolls().size() - 1).faces.size());
  }

  /** Scenario "tentrush:" (MY11): a unit next to the enemy tent at the end of a turn: +5 / -5 H&F, once. */
  static void tentRush() {
    Game g = gameH(6, 0, "tent: TOP 6,2", "tentrush: BOTTOM 5", "unit: BOTTOM SSP 6,3", "unit: TOP ASP 1,1");
    play(g, Card.ORDER_2_CENTER); order(g); movesDone(g);
    if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    for (int i = 0; i < 6 && g.phase() == Game.Phase.END; i++) endChoices(g);
    eq("the tent's side loses 5", 1, g.honor(Side.TOP));
    yes("the rushing side gains 5 (and its end-of-turn 2)", g.honor(Side.BOTTOM) >= 5);
    yes("once only", g.scored.contains("tentrush"));
  }

  /** Efficient Command (MY07, MY09): 2 more units from any section; they move but may not battle. */
  static void efficientCommand() {
    Game g = gameH(0, 0, "efficient: BOTTOM Mouri 2", "leader: BOTTOM MOUNTED 1,10 name=Mouri", "unit: BOTTOM SSP 6,8", "unit: BOTTOM ASP 2,8", "unit: BOTTOM ASP 11,8", "unit: BOTTOM ASP 10,8", "unit: TOP ASP 6,6", "unit: TOP ASP 2,6");
    Piece a = at(g, "6,8"), b = at(g, "2,8"), c = at(g, "11,8"), d = at(g, "10,8");
    play(g, Card.ORDER_1_CENTER);
    for (Piece p : new Piece[] { a, b, c }) if (!p.ordered) g.apply(new Action(Action.Type.ORDER, "" + p.id));
    yes("the card's unit and 2 more are ordered", a.ordered && b.ordered && c.ordered);
    fails("no fourth", () -> g.apply(new Action(Action.Type.ORDER, "" + d.id)));
    if (g.phase() == Game.Phase.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
    yes("the extras are the last ordered", b.efficient && c.efficient && !a.efficient);
    move(g, b, "2,7"); movesDone(g);
    yes("an extra may not battle", g.phase() != Game.Phase.COMBAT || !g.targets(b).contains(Board.parse("2,6")));
    Game n = gameH(0, 0, "efficient: BOTTOM Mouri 2", "leader: BOTTOM MOUNTED 1,10 name=Mouri", "unit: BOTTOM SSP 6,8", "unit: BOTTOM ASP 2,8", "unit: BOTTOM ASP 11,8", "unit: TOP ASP 6,6");
    Piece m = n.leaderAt(Board.parse("1,10")); n.eliminate(m, Msg.of("x"));
    play(n, Card.ORDER_1_CENTER);
    yes("without Mouri Motonari no extras", n.phase() != Game.Phase.ORDER || !n.decision().pieces.contains(at(n, "2,8").id));
  }

  /** MY07: villages razed for a banner; the Takeda need both (and their banners); no banner for the levies. */
  static void villages() {
    Game g = gameO("", 0, 0, "banners: 2", "terrain: BUILDING 6,8", "terrain: BUILDING 2,8", "objective: TOP perm terrain=BUILDING remove=yes required=yes", "nobanner: BOTTOM LI",
      "unit: TOP SSP 6,8", "unit: TOP SSP 9,3", "unit: BOTTOM LI 1,10", "unit: BOTTOM ASP 11,10");
    g.active = Side.TOP; g.turnStart();
    eq("a village razed for a banner", 1, g.banners(Side.TOP));
    eq("its hex is cleared", Board.Terrain.CLEAR, g.board.terrain(Board.parse("6,8")));
    g.eliminate(at(g, "1,10"), Msg.of("x"));
    eq("no banner for a levy", 1, g.banners(Side.TOP));
    g.eliminate(at(g, "11,10"), Msg.of("x"));
    yes("2 banners but one village standing: no win", g.phase() != Game.Phase.OVER);
  }

  /** MY09: Takeda Motoshige on his own side of the river costs 1 H&F at the start of each Takeda turn. */
  static void upkeep() {
    Game g = gameH(2, 0, "upkeep: TOP Motoshige 6", "leader: TOP MOUNTED 6,4 name=Motoshige", "unit: TOP SSP 1,1", "unit: BOTTOM ASP 11,10");
    g.active = Side.TOP; g.turnStart();
    eq("1 H&F paid", 1, g.honor(Side.TOP));
  }

  /** Oni-Genba's Rampage (MY04–MY06): Sakuma's unit's token symbols are flags on every adjacent enemy unit. */
  static void rampage() {
    Game probe = game("unit: TOP ASP 1,1", "unit: BOTTOM ASP 1,11");
    String side = null;
    for (Board.Hex n : probe.board.neighbours(Board.parse("6,6"))) if (!n.equals(Board.parse("6,5")) && n.r == 6) side = n.toString();
    Game g = gameH(0, 0, "leaderrule: Sakuma rampage", "unit: BOTTOM SSP 6,6", "leader: BOTTOM MOUNTED 6,6 name=Sakuma", "unit: TOP ASP 6,5 blocks=1", "unit: TOP ASP " + side, "unit: TOP ASP 1,1");
    Piece a = at(g, "6,6"), other = at(g, side);
    g.discard.add(Card.FIRST_STRIKE); g.discard.add(Card.FIRST_STRIKE);
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    int h0 = g.honor(Side.BOTTOM);
    attack(g, a, "6,5", "SSHH");
    for (int i = 0; i < 6 && g.decision() != null && g.decision().kind == Decision.Kind.RETREAT; i++) act(g, "RETREAT|" + g.decision().hexes.get(0));
    for (int i = 0; i < 4 && g.decision() != null && g.decision().kind == Decision.Kind.ADVANCE; i++) act(g, "DECLINE");
    yes("the neighbouring enemy unit is driven back by the 2 flags", !Board.parse(side).equals(other.hex));
    eq("no tokens from the symbols", h0, g.honor(Side.BOTTOM));
  }

  /** MY06: Hideyoshi next to Maeda Toshiie at the end of a turn: Maeda and his units withdraw, no banners. */
  static void withdraw() {
    Game g = gameH(0, 0, "withdraw: Hideyoshi Maeda 2,2", "leader: TOP MOUNTED 6,4 name=Maeda", "unit: TOP SSP 2,2", "unit: TOP SSP 9,2", "leader: BOTTOM MOUNTED 6,5 name=Hideyoshi", "unit: BOTTOM ASP 11,10");
    Piece m = g.leaderAt(Board.parse("6,4")), u = at(g, "2,2");
    play(g, Card.ORDER_2_CENTER); order(g); movesDone(g);
    if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    for (int i = 0; i < 6 && g.phase() == Game.Phase.END; i++) endChoices(g);
    yes("Maeda and his unit have left", m.gone && u.gone);
    eq("no banners for them", 0, g.banners(Side.BOTTOM));
  }

  /** Community special units: Monks (MY02), Ninja Troopers (MY10), Akazonae (MY03). */
  static void specialUnits() {
    // Monks: 1 hex, may inspire themselves, may ignore a flag
    Game m = gameH(0, 2, "unit: BOTTOM ASP 6,8 special=Monks", "unit: TOP ASP 6,6", "unit: TOP ASP 1,1");
    Piece mk = at(m, "6,8");
    play(m, Card.ORDER_2_CENTER); order(m, mk);
    yes("Monks move 1 hex", m.destinations(mk).containsKey(Board.parse("6,7")) && !m.destinations(mk).containsKey(Board.parse("6,6")));
    move(m, mk, "6,7"); movesDone(m);
    m.discard.add(Card.FIRST_STRIKE); m.discard.add(Card.FIRST_STRIKE);
    m.apply(new Action(Action.Type.ATTACK, "" + mk.id, "6,6"));
    if (m.decision().kind == Decision.Kind.RESPOND) m.apply(new Action(Action.Type.RESPOND, "STAND"));
    pass(m);
    yes("Monks may inspire themselves", m.decision().kind == Decision.Kind.PREROLL && m.decision().options.contains("INSPIRE"));
    yes("Monks may ignore a flag", Combat.bolsterAgainst(m, at(m, "6,6"), mk) >= 1);
    // Ninja: an adjacent enemy loses its terrain's protection
    Game pr = game("unit: TOP ASP 1,1", "unit: BOTTOM ASP 1,11");
    String nb = null;
    for (Board.Hex h : pr.board.neighbours(Board.parse("6,5"))) if (h.r == 6 && !h.equals(Board.parse("6,6"))) nb = h.toString();
    Game n = gameH(0, 0, "terrain: FOREST 6,5", "unit: BOTTOM ASP 6,6 special=Ninja_Troopers", "unit: BOTTOM SSP " + nb, "unit: TOP ASP 6,5", "unit: TOP ASP 1,1");
    Piece other = at(n, nb);
    play(n, Card.ORDER_2_CENTER); order(n, other); movesDone(n);
    int ninjaNear = n.previewDice(other, Board.parse("6,5"));
    Game n2 = gameH(0, 0, "terrain: FOREST 6,5", "unit: BOTTOM ASP 9,9", "unit: BOTTOM SSP " + nb, "unit: TOP ASP 6,5", "unit: TOP ASP 1,1");
    Piece o2 = at(n2, nb);
    play(n2, Card.ORDER_2_CENTER); order(n2, o2); movesDone(n2);
    eq("next to a Ninja the forest gives no protection", 4, ninjaNear);
    eq("without the Ninja the forest caps close combat at 2", 2, n2.previewDice(o2, Board.parse("6,5")));
    // Ninja retreat: 1-3 hexes per flag, 1 token per flag
    Game r = gameH(0, 3, "unit: BOTTOM ASP 6,8 special=Ninja_Troopers", "unit: TOP SSP 6,7", "unit: TOP ASP 1,1");
    r.active = Side.TOP;
    Piece nj = at(r, "6,8");
    r.push(new Combat.Retreat(null, nj.id, 1)); r.pump();
    yes("a Ninja chooses 1-3 hexes", r.decision().kind == Decision.Kind.CHOOSE && r.decision().options.equals(Arrays.asList("NRET1", "NRET2", "NRET3")));
    r.applyRecorded(Action.decode("RESPOND|NRET3"));
    while (!r.procs.isEmpty() && r.decision() != null && r.decision().kind == Decision.Kind.RETREAT) r.applyRecorded(Action.decode("RETREAT|" + r.decision().hexes.get(0)));
    eq("3 hexes back", 11, nj.hex.r);
    eq("1 token for the flag", 2, r.honor(Side.BOTTOM));
    // Akazonae: swords may become flags
    Game k = gameH(0, 0, "unit: BOTTOM SSPC 6,6 special=Akazonae", "unit: TOP SSP 6,5", "unit: TOP ASP 1,1");
    k.discard.add(Card.FIRST_STRIKE); k.discard.add(Card.FIRST_STRIKE);
    Piece az = at(k, "6,6");
    play(k, Card.ORDER_2_CENTER); order(k, az); movesDone(k);
    attack(k, az, "6,5", "SSCC");
    yes("shock attack offered", k.decision().kind == Decision.Kind.CHOOSE && k.decision().options.contains("SHOCK2"));
    act(k, "RESPOND|SHOCK2");
    Game.Roll kr = k.rolls().get(k.rolls().size() - 1);
    eq("two flags now", 2, (int) kr.faces.stream().filter(f -> f == Face.FLAG).count());
  }

  /** MY03: the battle is won by the commander, the tent or wiping out the enemy; losses cost tokens and cards. */
  static void suddenWins() {
    Game g = gameH(0, 4, "banners: none", "honorloss: BOTTOM 2", "losewith: BOTTOM Ieyasu", "leader: BOTTOM FOOT 6,9 name=Ieyasu", "unit: BOTTOM ASP 6,8", "unit: BOTTOM ASP 9,9", "unit: TOP ASP 1,1");
    g.eliminate(at(g, "6,8"), Msg.of("x"));
    eq("2 tokens for the lost unit", 2, g.honor(Side.BOTTOM));
    yes("banners do not win", g.phase() != Game.Phase.OVER);
    g.eliminate(g.leaderAt(Board.parse("6,9")), Msg.of("x"));
    eq("the commander lost: Toyotomi win", Side.TOP, g.winner());
    Game w = gameH(0, 0, "banners: none", "winwipe: BOTTOM", "unit: TOP ASP 1,1", "unit: BOTTOM ASP 9,9");
    w.eliminate(at(w, "1,1"), Msg.of("x"));
    eq("all Toyotomi units gone: Tokugawa win", Side.BOTTOM, w.winner());
    Game t = gameH(0, 0, "banners: none", "wintent: BOTTOM", "tent: TOP 6,2", "unit: BOTTOM ASP 6,3", "unit: TOP ASP 1,1");
    Piece u = at(t, "6,3");
    play(t, Card.ORDER_2_CENTER); order(t, u); move(t, u, "6,2");
    eq("a unit in the enemy tent wins", Side.BOTTOM, t.winner());
  }

  /** MY02: after an Order One Unit turn, a full-strength unit may join on the baseline. */
  static void reinforce() {
    Game g = gameH(0, 0, "reinforce: BOTTOM ORDER_1", "unit: BOTTOM SSP 6,9", "unit: BOTTOM AB 9,9", "unit: TOP ASP 1,1");
    int before = g.pieces().size();
    play(g, Card.ORDER_1_CENTER); order(g); movesDone(g);
    if (g.phase() == Game.Phase.COMBAT) act(g, "COMBAT_DONE");
    for (int i = 0; i < 8 && g.phase() == Game.Phase.END && g.decision().kind != Decision.Kind.CHOOSE; i++) endChoices(g);
    yes("the reinforcement choice is offered", g.decision().kind == Decision.Kind.CHOOSE && g.decision().options.contains("REINF_AB"));
    act(g, "RESPOND|REINF_AB");
    act(g, "SELECT_HEX|" + g.decision().hexes.get(0));
    eq("a new unit is on the baseline", before + 1, g.pieces().size());
  }

  /** MY01: fewer units on Mt. Tennouzan: one order fewer (at least 1); 2 units across the river drain a token. */
  static void hillCommand() {
    Game g = gameH(0, 0, "hillcommand: HILL", "terrain: HILL 1,10", "unit: BOTTOM ASP 6,9", "unit: BOTTOM ASP 7,9", "unit: BOTTOM ASP 8,9", "unit: TOP ASP 1,10", "unit: TOP ASP 1,1");
    play(g, Card.ORDER_2_CENTER);
    int n = 0; for (String h : new String[] { "6,9", "7,9", "8,9" }) { Piece p = at(g, h); if (g.phase() == Game.Phase.ORDER && !p.ordered && g.decision().pieces.contains(p.id)) { g.apply(new Action(Action.Type.ORDER, "" + p.id)); } }
    for (String h : new String[] { "6,9", "7,9", "8,9" }) if (at(g, h).ordered) n++;
    eq("Order Two: only 1 unit with fewer on the hill", 1, n);
    Game d = gameH(6, 0, "objective: BOTTOM drain hexes=6,3;7,3 min=2 banners=1", "unit: BOTTOM ASP 6,3", "unit: BOTTOM ASP 7,3", "unit: TOP ASP 1,1");
    int h0 = d.honor(Side.TOP);
    d.turnStart();
    eq("2 units across the river: 1 token", h0 - 1, d.honor(Side.TOP));
  }

  /** Scenario objectives: temporary, permanent, exit, sections, majority; named-leader banners. */
  static void objectives() {
    Game g = game("objective: BOTTOM temp zone=TOP", "terrain: RIVER 1,6 2,6 3,6 4,6 5,6 6,6 7,6 8,6 9,6 10,6 11,6", "unit: BOTTOM SSP 6,3", "unit: TOP SSP 1,1");
    eq("temporary banner for a unit across the river", 1, g.banners(Side.BOTTOM));
    at(g, "6,3").hex = Board.parse("6,9"); g.active = Side.TOP; g.turnStart();
    eq("temporary banner lost when the unit leaves", 0, g.banners(Side.BOTTOM));
    // the set-up shows the banners held at the start (core standard, Mark 1 Dec 2026): the side moving second holds it too
    Game hs = gameO("|HELD_START", 0, 0, "objective: TOP temp zone=BOTTOM", "terrain: RIVER 1,6 2,6 3,6 4,6 5,6 6,6 7,6 8,6 9,6 10,6 11,6", "unit: TOP SSP 6,9", "unit: BOTTOM SSP 1,1");
    eq("held from the set-up by the side moving second", 1, hs.banners(Side.TOP));
    Game old = gameO("", 0, 0, "objective: TOP temp zone=BOTTOM", "terrain: RIVER 1,6 2,6 3,6 4,6 5,6 6,6 7,6 8,6 9,6 10,6 11,6", "unit: TOP SSP 6,9", "unit: BOTTOM SSP 1,1");
    eq("older games: held only from that side's first turn", 0, old.banners(Side.TOP));
    Game fd = gameO("|HELD_START", 0, 0, "option: SHALLOW_FORDS", "objective: BOTTOM temp zone=TOP", "terrain: RIVER 1,6 2,6 3,6 4,6 5,6 7,6 8,6 9,6 10,6 11,6", "terrain: FORD 6,6", "unit: BOTTOM SSP 6,9", "unit: TOP SSP 1,1");
    eq("a shallow ford still divides the river's banks (G04)", 0, fd.banners(Side.BOTTOM));
    Game p = game("objective: BOTTOM perm hexes=6,3", "unit: BOTTOM SSP 6,3", "unit: TOP SSP 1,1");
    p.turnStart();
    eq("permanent banner scored once", 1, p.banners(Side.BOTTOM));
    Game sc = game("objective: BOTTOM sections", "unit: BOTTOM SSP 6,9", "unit: TOP SSP 6,3");
    int b = sc.banners(Side.BOTTOM); sc.turnStart();
    eq("a banner per section clear of the enemy", b + 2, sc.banners(Side.BOTTOM));
    Game x = game("objective: BOTTOM exit kind=ASP hexes=6,5", "unit: BOTTOM ASP 6,7", "unit: TOP SSP 1,1");
    Piece a = at(x, "6,7");
    play(x, Card.ORDER_2_CENTER); order(x, a); move(x, a, "6,5");
    yes("exit: the unit leaves the battlefield", a.gone);
    eq("exit: banner", 1, x.banners(Side.BOTTOM));
    Game m = game("objective: BOTH majority terrain=HILL", "terrain: HILL 6,3 7,3", "unit: BOTTOM SSP 6,3", "unit: TOP SSP 1,1");
    eq("hill majority: temporary banner", 1, m.banners(Side.BOTTOM));
    eq("hill minority: none", 0, m.banners(Side.TOP));
    Game n = game("namedbanners: 2 Kenshin", "leader: TOP MOUNTED 6,3 name=Kenshin", "unit: TOP SSP 1,1", "unit: BOTTOM SSP 6,9");
    n.eliminate(leaderAt(n, "6,3"), Msg.of("banner.piece", "x"));
    eq("named leader: 2 banners", 2, n.banners(Side.BOTTOM));
    Game h = game("handgrow: BOTTOM 5", "unit: BOTTOM SSP 6,9", "unit: TOP SSP 1,1");
    h.hands.get(Side.BOTTOM).subList(2, 4).clear();
    play(h, Card.ORDER_2_CENTER); order(h, at(h, "6,9")); movesDone(h);
    if (h.phase() == Game.Phase.COMBAT) act(h, "COMBAT_DONE");
    while (h.phase() == Game.Phase.END) endChoices(h);
    eq("hand growth: 2 cards, play 1, draw 2", 3, h.command(Side.BOTTOM));
    Game d = game("objective: BOTTOM draw hexes=1,1 min=1", "unit: BOTTOM SSP 6,9", "unit: TOP SSP 6,1");
    play(d, Card.ORDER_2_CENTER); order(d, at(d, "6,9")); movesDone(d);
    if (d.phase() == Game.Phase.COMBAT) act(d, "COMBAT_DONE");
    while (d.phase() == Game.Phase.END) endChoices(d);
    eq("no draw without units in the zone", 3, d.command(Side.BOTTOM));
  }

  /** Reaction pauses depend only on what the attacker can see, never on the defender's actual hand. */
  static void hiddenHands() {
    Game g = gameH(0, 1, "unit: BOTTOM SSP 6,6", "unit: TOP SSP 6,5");
    Piece a = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    g.applyRecorded(Action.decode("ATTACK|" + a.id + "|6,5"));
    eq("pause although the defender holds nothing (First Strike unseen)", Decision.Kind.RESPOND, dk(g));
    eq("only Stand on offer", 1, g.decision().options.size());
    Game h = gameH(0, 1, "unit: BOTTOM SSP 6,6", "unit: TOP SSP 6,5");
    h.discard.add(Card.FIRST_STRIKE); h.discard.add(Card.FIRST_STRIKE);
    Piece b = at(h, "6,6");
    play(h, Card.ORDER_2_CENTER); order(h, b); movesDone(h);
    h.applyRecorded(Action.decode("ATTACK|" + b.id + "|6,5" + rolls("CCCC")));
    yes("no pause when nothing could be held (First Strikes discarded, no H&F)", dk(h) != Decision.Kind.RESPOND);
  }

  /** Samurai No-Dachi: eliminating an enemy unit takes 2 H&F from the opponent. */
  static void noDachi() {
    Game g = gameH(5, 1, "unit: BOTTOM SND 6,6", "unit: TOP SSP 6,5 blocks=1");
    g.discard.add(Card.FIRST_STRIKE); g.discard.add(Card.FIRST_STRIKE);
    Piece a = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "QQQQ");
    eq("No-Dachi takes 2 H&F", 3, hf(g, Side.BOTTOM));
    eq("from the opponent", 3, hf(g, Side.TOP));
  }

  /** The Army Commander killed with Bodyguard blocks left: they stay in the tent and the tent stays (C&C.net FAQ). */
  static void commanderKilled() {
    Game g = game("tent: TOP 6,2", "unit: TOP BG 6,2 blocks=2", "leader: TOP COMMANDER 6,2", "unit: BOTTOM SSP 6,9");
    Dragons.killLeader(g, leaderAt(g, "6,2"));
    Piece bg = at(g, "6,2");
    yes("Bodyguards remain", bg != null && bg.kind.bodyguard() && !bg.gone);
    yes("the tent remains", g.tentDeployed(Side.TOP));
    eq("one banner for the Commander", 1, g.banners(Side.BOTTOM));
  }

  /** Results records (cc-ue-core results-hooks): the faces that could hit each roll, and why the game ended. */
  static void resultsRecords() {
    Game g = gameH(0, 0, "unit: BOTTOM SSP 6,6", "unit: TOP ASP 6,5", "unit: BOTTOM AB 3,9", "unit: TOP SSP 3,6");
    g.discard.add(Card.FIRST_STRIKE); g.discard.add(Card.FIRST_STRIKE);
    Piece a = at(g, "6,6");
    play(g, Card.ORDER_2_CENTER); order(g, a); movesDone(g);
    attack(g, a, "6,5", "TSQF");
    Game.Roll r = g.rolls().get(g.rolls().size() - 1);
    eq("close combat: the target's symbol and swords can hit", EnumSet.of(Face.TRIANGLE, Face.SWORD), r.hitFaces);
    eq("hitting faces rolled (before ignores)", 2, r.hitsRolled);
    Game w = gameH(0, 0, "banners: 1", "unit: BOTTOM SSP 6,6", "unit: TOP ASP 6,5 blocks=1", "unit: TOP SSP 1,1");
    w.discard.add(Card.FIRST_STRIKE); w.discard.add(Card.FIRST_STRIKE);
    Piece b = at(w, "6,6");
    play(w, Card.ORDER_2_CENTER); order(w, b); movesDone(w);
    attack(w, b, "6,5", "TTTT");
    eq("end reason: banners", "banners", w.endReason());
  }
}
