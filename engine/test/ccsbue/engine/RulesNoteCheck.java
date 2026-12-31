// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccsbue.engine.Board.Hex;
import java.nio.file.*;
import java.util.*;

/**
 * Rules notes and movement signs against the engine (core RulesNote, MoveSigns): random games on the scenarios given;
 * at every move, no reason is given for a hex the unit may reach and the hexes it may not reach mostly have one; the No
 * Battle sign predicted for the move made matches the unit's state after it; at every combat, no reason for a target.
 * Args: games per scenario, scenario files.
 */
public final class RulesNoteCheck {
  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]), fails = 0, moves = 0, signChecks = 0;
    Map<String, Integer> reasons = new TreeMap<>();
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready()) continue;
      for (int k = 0; k < games; k++) {
        Random r = new Random(k * 104729L + i);
        Game g = new Game(sc, r); RandomPlayer pl = new RandomPlayer(r);
        g.start();
        int steps = 0;
        while (g.phase() != Game.Phase.OVER && steps++ < 20000) {
          Decision d = g.decision();
          if (d != null && d.kind == Decision.Kind.MOVE) for (int id : d.pieces) {
            Piece p = g.piece(id); Map<Hex, Integer> dest = g.destinations(p);
            for (Hex h : g.board.allHexes()) {
              String w = g.whyNot(p, h);
              if (w != null && dest.containsKey(h)) { fails++; System.out.println("FAIL reason for a reachable hex " + sc.code + " " + p + " " + h + " " + w); }
              if (w != null) reasons.merge(w.replaceAll(":.*", ""), 1, Integer::sum);
            }
            for (Map.Entry<Hex, Integer> e : dest.entrySet()) g.moveSigns(p, e.getKey(), e.getValue());
          }
          if (d != null && d.kind == Decision.Kind.COMBAT) for (Piece p : g.units(g.active)) if (p.ordered && !p.gone && p.hex != null) {   // core v0.206.0: an ordered unit that can't battle says why
            String w = g.whyNoBattle(p); boolean can = d.pieces.contains(p.id);
            if (can == (w != null)) { fails++; System.out.println("FAIL whyNoBattle " + (can ? "reason for a unit that can battle " : "no reason for a unit that can't ") + sc.code + " " + p + " " + w); }
            if (w != null) reasons.merge("noBattle " + w.replaceAll(":.*", ""), 1, Integer::sum);
          }
          if (d != null && d.kind == Decision.Kind.COMBAT) for (int id : d.pieces) {
            Piece p = g.piece(id); List<Hex> t = g.targets(p);
            for (Piece e : g.pieces()) if (!e.gone && e.hex != null && e.side != p.side) {
              String w = g.whyNoAttack(p, e.hex);
              if (w != null && t.contains(e.hex)) { fails++; System.out.println("FAIL reason for a target " + sc.code + " " + p + " " + e.hex + " " + w); }
              if (w != null) reasons.merge(w.replaceAll(":.*", ""), 1, Integer::sum);
            }
          }
          Action x = pl.choose(g);
          boolean[] want = null; Piece mp = null;
          if (x.type == Action.Type.MOVE && d != null && d.kind == Decision.Kind.MOVE && x.args.size() >= 2) {
            try {
              mp = g.piece(Integer.parseInt(x.args.get(0))); Hex to = Board.parse(x.args.get(1));
              Integer n = g.destinations(mp).get(to);
              if (n != null && !mp.isLeader()) want = g.moveSigns(mp, to, n); else mp = null;
            } catch (RuntimeException ex) { mp = null; }
          }
          try { g.apply(x); } catch (IllegalArgumentException ex) { continue; }
          if (want != null && mp != null) {
            moves++;
            if (g.phase() == Game.Phase.MOVE || g.phase() == Game.Phase.COMBAT) { signChecks++;
              if (want[1] != mp.noBattle) { fails++; System.out.println("FAIL No Battle sign " + want[1] + " but noBattle " + mp.noBattle + " " + sc.code + " " + mp); } }
          }
        }
      }
    }
    System.out.println("reasons " + reasons + "; moves " + moves + ", sign checks " + signChecks);
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}
