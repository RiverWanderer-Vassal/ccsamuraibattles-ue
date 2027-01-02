// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import java.util.*;

/**
 * Core v0.250.0, item 5 (Mark, 2 Jan 2027): with a Leadership card, the unit in the Leader's own hex keeps its order
 * while units linked through the Leader are ordered (option LEADER_UNIT, new games from 0.0.110); older games still allow
 * it. Plays random games until a Leadership card has a Leader, the unit in the Leader's hex and a linked unit ordered, then
 * checks that the unit may not be un-ordered (and UNORDER is refused), and that the same game without the option still
 * allows it. Prints ALL OK.
 *   java -cp <classes> ccsbue.engine.LeaderUnitOrderTest
 */
public final class LeaderUnitOrderTest {
  public static void main(String[] a) {
    int fails = 0, found = 0;
    String[] codes = { "G01", "G02", "G15", "G03", "G04" };
    outer:
    for (String code : codes) for (long seed = 1; seed <= 400 && found < 6; seed++) {
      Game g = new Game(scenario(code), new Random(seed));
      g.start();
      if (!g.option(Game.LEADER_UNIT)) { System.out.println("FAIL new games lack LEADER_UNIT"); fails++; break outer; }
      RandomPlayer rp = new RandomPlayer(new Random(seed * 7 + 1));
      for (int i = 0; i < 1500 && g.phase() != Game.Phase.OVER; i++) {
        Piece u = leaderUnitCase(g);
        if (u != null) {
          found++;
          if (g.canUnorder(u)) { System.out.println("FAIL " + code + " seed " + seed + ": the Leader's own unit may be un-ordered"); fails++; }
          try { g.again().apply(new Action(Action.Type.UNORDER, String.valueOf(u.id))); System.out.println("FAIL " + code + " seed " + seed + ": UNORDER accepted"); fails++; }
          catch (RuntimeException expected) { }
          // the same game begun without the option (as a game from before 0.0.110) still allows it
          List<String> h = new ArrayList<>(g.encodedHistory());
          Action st = Action.decode(h.get(0)); st.args.remove(Game.LEADER_UNIT); h.set(0, st.encode());
          Game old = Game.replay(g.scenario, h);
          Piece ou = old.piece(u.id);
          if (old.option(Game.LEADER_UNIT)) { System.out.println("FAIL the option could not be left out"); fails++; }
          else if (!old.canUnorder(ou)) { System.out.println("FAIL " + code + " seed " + seed + ": an old game refuses it too"); fails++; }
          break;
        }
        Decision d = g.decision(); if (d == null) break;
        Action act = rp.choose(g);
        if (act == null) break;
        if (act.type == Action.Type.UNORDER && d.kind == Decision.Kind.ORDER) continue;
        try { g.apply(act); } catch (RuntimeException e) { break; }
      }
    }
    if (found == 0) { System.out.println("FAIL no Leadership turn with a linked unit was found"); fails++; }
    System.out.println("cases " + found);
    System.out.println(fails == 0 ? "ALL OK" : "FAILURES " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }

  static final Map<String, Scenario> SCEN = new HashMap<>();
  static Scenario scenario(String code) {
    return SCEN.computeIfAbsent(code, c -> {
      try { return Scenario.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("engine/src/ccsbue/scenarios/" + c + ".txt")), "UTF-8")); }
      catch (java.io.IOException e) { throw new RuntimeException(e); }
    });
  }
  /** The ordering phase of a Leadership card with its Leader, the unit in the Leader's hex and a linked unit ordered. */
  static Piece leaderUnitCase(Game g) {
    if (g.phase() != Game.Phase.ORDER || g.effective == null || g.effective.group != Card.Group.LEADERSHIP || g.oneUnitChoice || g.leadershipLeader <= 0) return null;
    Piece l = g.piece(g.leadershipLeader); if (l == null || !l.ordered || l.hex == null) return null;
    Piece u = g.unitAt(l.hex); if (u == null || !u.ordered) return null;
    for (Piece q : g.pieces()) if (q.ordered && q.side == l.side && q.hex != null && !q.hex.equals(l.hex)) return u;
    return null;
  }
}
