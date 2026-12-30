// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import java.nio.file.*;
import java.util.*;

/**
 * Player Aids › Statistics without a window: plays random games of the given scenario files, draws the page for the
 * game half way and at the end, and checks it: no text left unfilled, the luck line as the game-over window counts it,
 * and turn by turn present. Writes the last page to <out>/stats.html. Usage: StatsCheck <out> <files...>
 */
public final class StatsCheck {
  public static void main(String[] a) throws Exception {
    int fails = 0, n = 0; String last = "";
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready()) continue;
      Random r = new Random(i); Game g = new Game(sc, r); RandomPlayer pl = new RandomPlayer(r);
      g.start(); String half = null; int steps = 0;
      while (g.phase() != Game.Phase.OVER && steps < 30000) {
        try { g.apply(pl.choose(g)); steps++; } catch (IllegalArgumentException e) { continue; }
        if (steps == 120) half = GameStats.html(sc, g.encodedHistory(), g);
      }
      String end = GameStats.html(sc, g.encodedHistory(), g); n++;
      ccue.results.MatchScore.Figures f = ccsbue.results.GameFigures.of(g);
      String luck = GameStats.luck(f.hits[0], f.expected[0]);
      List<String> bad = new ArrayList<>();
      for (String p : new String[] { half == null ? "" : half, end }) {
        if (p.matches("(?s).*\\{\\d\\}.*")) bad.add("unfilled {n}");
        if (p.contains("ui.aids") || p.contains("face.")) bad.add("raw key");
      }
      if (!end.contains(GameStats.esc(luck))) bad.add("luck " + luck + " not on the page");
      if (!end.contains(I18n.t("ui.aids.stats.byTurn"))) bad.add("no turn by turn");
      if (!bad.isEmpty()) { fails++; System.out.println("FAIL " + sc.code + ": " + bad); }
      last = end;
    }
    Files.createDirectories(Paths.get(a[0])); Files.write(Paths.get(a[0], "stats.html"), last.getBytes("UTF-8"));
    System.out.println(fails == 0 ? "RESULT OK stats (" + n + " games)" : "RESULT FAIL stats " + fails + "/" + n);
  }
}
