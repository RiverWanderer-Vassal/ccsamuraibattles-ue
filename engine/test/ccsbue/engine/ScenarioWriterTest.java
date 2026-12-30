// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/**
 * Save scenario (core standards scenario.save): every scenario, set out, written back by ScenarioWriter and read again
 * gives the same battle (pieces, sides, terrain, objectives, rules), and it plays to the end. Usage: ScenarioWriterTest <files…>
 */
public final class ScenarioWriterTest {
  public static void main(String[] a) throws Exception {
    int fails = 0, n = 0;
    for (String f : a) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(f)), "UTF-8"));
      if (!sc.ready()) continue;
      n++;
      try {
        Game g = new Game(sc, new Random(n));
        if (!g.beforeFirstCard()) throw new IllegalStateException("not before the first card at the start");
        String code = ScenarioWriter.newCode(java.time.LocalDateTime.of(2026, 12, 30, 10, 0, n % 60));
        String text = ScenarioWriter.write(g, code, "Copy of " + sc.name, "Tester");
        Scenario back = Scenario.parse(text);
        List<String> p = new ArrayList<>();
        if (!back.ready()) p.add("problems " + back.problems);
        if (!ScenarioWriter.saved(back)) p.add("not listed as the player's own");
        if (!back.code.equals(code)) p.add("code " + back.code);
        if (back.units.size() != sc.units.size()) p.add("units " + sc.units.size() + " -> " + back.units.size());
        if (back.leaders.size() != sc.leaders.size()) p.add("leaders " + sc.leaders.size() + " -> " + back.leaders.size());
        if (!back.terrain.equals(sc.terrain)) p.add("terrain differs");
        if (!back.tent.equals(sc.tent)) p.add("tents differ");
        if (back.objectives.size() != sc.objectives.size() || back.specialRules.size() != sc.specialRules.size()) p.add("objectives or rules differ");
        for (Side s : Side.values()) if (!Objects.equals(back.cards.get(s), sc.cards.get(s)) || !Objects.equals(back.dragons.get(s), sc.dragons.get(s)) || !Objects.equals(back.honor.get(s), sc.honor.get(s))) p.add("side " + s + " differs");
        Game g2 = new Game(back, new Random(n));
        if (!ScenarioWriter.pieceLines(g2).equals(ScenarioWriter.pieceLines(g))) p.add("pieces differ:\n  " + ScenarioWriter.pieceLines(g) + "\n  " + ScenarioWriter.pieceLines(g2));
        // and the copy plays
        g2.start(); RandomPlayer pl = new RandomPlayer(new Random(n)); int steps = 0, rej = 0;
        while (g2.phase() != Game.Phase.OVER && steps < 30000) { try { g2.apply(pl.choose(g2)); steps++; rej = 0; } catch (IllegalArgumentException e) { if (++rej > 200) throw e; } }
        if (g2.phase() != Game.Phase.OVER) p.add("copy did not finish");
        if (g2.beforeFirstCard()) p.add("still before the first card after a whole game");
        if (!p.isEmpty()) { fails++; System.out.println("FAIL " + sc.code + ": " + p); }
      } catch (Throwable e) { fails++; System.out.println("FAIL " + sc.code + ": " + e); e.printStackTrace(System.out); }
    }
    System.out.println(fails == 0 ? "ALL " + n + " SCENARIOS WRITE AND READ BACK" : fails + " OF " + n + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
