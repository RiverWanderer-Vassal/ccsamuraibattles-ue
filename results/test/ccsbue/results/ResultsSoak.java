// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.results;

import ccsbue.engine.*;
import ccue.results.Summariser;
import java.nio.file.*;
import java.util.*;

/**
 * The results proof (cc-ue-core handover, Part 1.4): random-play games on every scenario, each summarised by the core
 * summariser through CCSBResults. Checks: the replayed winner, draw and end reason match the live game's; luck over
 * all dice is within chance; no unmapped roll titles.
 *   java -cp <core results>:build/mod:build/results ccsbue.results.ResultsSoak <games per scenario> <scenario files...>
 */
public final class ResultsSoak {
  @SuppressWarnings("unchecked")
  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]);
    CCSBResults hooks = new CCSBResults();
    int total = 0, fails = 0; long dice = 0; double hits = 0, expected = 0;
    Set<String> unmapped = new TreeSet<>(); Map<String, Integer> reasons = new TreeMap<>(), purposes = new TreeMap<>();
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      for (int k = 0; k < games; k++) {
        total++;
        Random r = new Random(k * 104729L + i);
        Game g = new Game(sc, r); RandomPlayer pl = new RandomPlayer(r);
        try {
          g.start();
          int steps = 0, rejects = 0;
          while (g.phase() != Game.Phase.OVER && steps < 20000) {
            try { g.apply(pl.choose(g)); rejects = 0; steps++; }
            catch (IllegalArgumentException e) { if (++rejects > 200) throw new IllegalStateException("stuck at " + g.decision()); }
          }
          Map<String, Object> s = Summariser.summarise(hooks, sc.code, g.encodedHistory(), null, "soak", Map.of());
          Map<String, Object> res = (Map<String, Object>) s.get("result");
          String live = g.phase() != Game.Phase.OVER ? "abandoned" : g.isDraw() ? "draw" : g.winner().name();
          String rep = "abandoned".equals(res.get("outcome")) ? "abandoned" : "draw".equals(res.get("outcome")) ? "draw" : String.valueOf(res.get("winner"));
          if (!live.equals(rep)) throw new IllegalStateException("winner: live " + live + ", summary " + rep);
          if (g.phase() == Game.Phase.OVER && !Objects.equals(g.endReason(), res.get("reason"))) throw new IllegalStateException("reason: live " + g.endReason() + ", summary " + res.get("reason"));
          reasons.merge(String.valueOf(res.get("reason")), 1, Integer::sum);
          for (Object side : ((Map<String, Object>) s.get("dice")).values()) {
            Map<String, Object> d = (Map<String, Object>) side;
            dice += ((Number) d.get("dice")).longValue(); hits += ((Number) d.get("hits")).doubleValue();
            if (d.get("expectedHits") == null) throw new IllegalStateException("expected hits unknown");
            expected += ((Number) d.get("expectedHits")).doubleValue();
            if (d.get("unmappedTitles") != null) unmapped.addAll((List<String>) d.get("unmappedTitles"));
            for (Map.Entry<String, Object> e : ((Map<String, Object>) d.get("byPurpose")).entrySet()) purposes.merge(e.getKey(), ((Number) ((Map<String, Object>) e.getValue()).get("dice")).intValue(), Integer::sum);
          }
        } catch (Throwable e) { fails++; System.out.println("FAIL " + sc.code + " game " + k + ": " + e); }
      }
    }
    double sd = Math.sqrt(dice * 0.25) ;   // a rough bound: hit chances are 1/6 to 1/3 per die
    System.out.printf("games %d, failures %d%n", total, fails);
    System.out.printf("dice %d, hits %.0f, expected %.1f, luck %+.2f per 100 dice (one sd about %.2f)%n", dice, hits, expected, 100 * (hits - expected) / Math.max(1, dice), 100 * sd / Math.max(1, dice));
    System.out.println("end reasons " + reasons);
    System.out.println("dice by purpose " + purposes);
    System.out.println("unmapped titles " + unmapped);
  }
}
