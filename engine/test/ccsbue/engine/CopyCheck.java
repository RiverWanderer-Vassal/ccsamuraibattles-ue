// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;

/**
 * {@link GameCopy} against a replay of the record: bot games in every ready scenario, and every few steps the copy and
 * the replay must agree on the decision asked, the phase, banners, tokens, hands, deck and every field of every piece.
 * The copy must then play on to the end without an exception. Prints the mismatches; exits 1 if any.
 *
 *   java -cp <classes> ccsbue.engine.CopyCheck [games per scenario, default 1] [--every 5] [--scen all|code,...]
 */
public final class CopyCheck {
  public static void main(String[] a) throws Exception {
    int n = 1, every = 5; String scen = "all";
    for (int i = 0; i < a.length; i++) { if (a[i].equals("--every")) every = Integer.parseInt(a[++i]); else if (a[i].equals("--scen")) scen = a[++i]; else n = Integer.parseInt(a[i]); }
    Set<String> want = scen.equals("all") ? null : new HashSet<>(Arrays.asList(scen.split(",")));
    List<Path> files = new ArrayList<>();
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(Paths.get("engine/src/ccsbue/scenarios"), "*.txt")) { for (Path p : ds) if (!p.getFileName().toString().contains(".notes")) files.add(p); }
    Collections.sort(files);
    int checks = 0, nulls = 0, bad = 0, games = 0, playOn = 0;
    for (Path f : files) {
      Scenario sc; try { sc = Scenario.parse(new String(Files.readAllBytes(f), "UTF-8")); } catch (RuntimeException e) { continue; }
      if (want != null && !want.contains(sc.code)) continue;
      if (!sc.ready()) continue;
      for (int i = 0; i < n; i++) {
        long seed = 77L * (i + 1) + sc.code.hashCode();
        Game g = new Game(sc, new Random(seed));
        try { g.start(new TreeSet<>()); } catch (RuntimeException e) { continue; }
        games++;
        HeuristicBot b = new HeuristicBot(); Random r = new Random(seed * 3 + 1); RandomPlayer rp = new RandomPlayer(r);
        int step = 0; String lastKey = null; int lastH = -1;
        while (g.phase() != Game.Phase.OVER && step++ < 4000) {
          Decision d = g.decision(); if (d == null) break;
          if (step % every == 0) {
            Game c = GameCopy.of(g, new Random(seed + step)); checks++;
            if (c == null) nulls++;
            else {
              Game rep = Game.replay(sc, g.encodedHistory());
              String x = dump(c), y = dump(rep);
              if (!x.equals(y)) { bad++; if (bad <= 10) System.out.println(sc.code + " seed " + seed + " step " + step + ": " + diff(x, y)); }
              else if (step % (every * 8) == 0) {   // the copy plays on
                try { playOut(c, new Random(seed + step)); playOn++; } catch (RuntimeException e) { bad++; System.out.println(sc.code + " step " + step + " copy play-on: " + e); }
              }
            }
          }
          String k = String.valueOf(d); int h = g.historySize();
          boolean again = k.equals(lastKey) && h == lastH; lastKey = k; lastH = h;
          Action act = again ? rp.choose(g) : b.choose(g, r);
          try { g.apply(act); } catch (RuntimeException e) { }
        }
      }
    }
    System.out.println("games " + games + ", copies checked " + checks + " (null " + nulls + "), played on " + playOn + ", mismatches " + bad);
    if (bad > 0) System.exit(1);
  }

  static void playOut(Game c, Random r) {
    HeuristicBot b = new HeuristicBot(); RandomPlayer rp = new RandomPlayer(r); String lastKey = null; int lastH = -1, s = 0;
    while (c.phase() != Game.Phase.OVER && s++ < 3000) {
      Decision d = c.decision(); if (d == null) break;
      String k = String.valueOf(d); int h = c.historySize(); boolean again = k.equals(lastKey) && h == lastH; lastKey = k; lastH = h;
      try { c.apply(again ? rp.choose(c) : b.choose(c, r)); } catch (RuntimeException e) { if (again) throw e; }
    }
  }

  static String diff(String x, String y) {
    String[] a = x.split("\n"), b = y.split("\n");
    for (int i = 0; i < Math.min(a.length, b.length); i++) if (!a[i].equals(b[i])) return "copy [" + a[i] + "] replay [" + b[i] + "]";
    return "lengths " + a.length + " v " + b.length;
  }

  static String dump(Game g) throws IllegalAccessException {
    StringBuilder s = new StringBuilder();
    s.append("decision ").append(g.decision()).append('\n').append("phase ").append(g.phase()).append(" active ").append(g.active()).append('\n');
    for (Side sd : Side.values()) s.append(sd).append(" banners ").append(g.banners(sd)).append(" honor ").append(g.honor(sd)).append(" hand ").append(g.hands.get(sd)).append(" dragons ").append(g.dragonHands.get(sd)).append('\n');
    s.append("deck ").append(g.deck).append('\n').append("discard ").append(g.discard).append('\n');
    for (Piece p : g.pieces()) {
      s.append("piece");
      for (Field f : Piece.class.getDeclaredFields()) {
        if (Modifier.isStatic(f.getModifiers())) continue;
        f.setAccessible(true); Object v = f.get(p);
        if (v == null || v instanceof Number || v instanceof Boolean || v instanceof String || v instanceof Enum || v instanceof Character || v instanceof Board.Hex) s.append(' ').append(f.getName()).append('=').append(v);
      }
      s.append('\n');
    }
    return s.toString();
  }
}
