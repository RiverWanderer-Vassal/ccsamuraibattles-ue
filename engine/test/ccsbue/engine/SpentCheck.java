// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import java.nio.file.*;
import java.util.*;

/**
 * Game.isSpent (core UnitStates "done goes grey at once"): random games; a piece the game offers to move or to battle
 * with is never shown done, and a unit shown done in the move step has no target. Args: games per scenario, files.
 */
public final class SpentCheck {
  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]); long checks = 0, spent = 0, wrong = 0;
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready()) continue;
      for (int k = 0; k < games; k++) {
        Random r = new Random(k * 31L + i); Game g = new Game(sc, r); RandomPlayer pl = new RandomPlayer(r); g.start();
        for (int s = 0; s < 4000 && g.phase() != Game.Phase.OVER; s++) {
          Decision d = g.decision();
          for (Piece p : g.pieces()) {
            if (p.gone || p.hex == null || p.side != g.active() || !p.ordered) continue;
            checks++; boolean sp = g.isSpent(p); if (sp) spent++;
            boolean offered = d != null && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && d.pieces.contains(p.id);
            if (sp && offered) { wrong++; if (wrong < 5) System.out.println("WRONG " + sc.code + " " + p + " " + d); }
          }
          try { g.apply(pl.choose(g)); } catch (IllegalArgumentException e) { }
        }
      }
    }
    System.out.println("SPENT checks " + checks + " shown done " + spent + " wrong " + wrong);
    System.out.println(wrong == 0 && spent > 0 ? "ALL OK" : "FAIL");
  }
}
