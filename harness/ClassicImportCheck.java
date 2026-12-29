// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
import ccsbue.engine.*;
import ccsbue.legacy.ClassicReader;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Imports classic Samurai Battles logs (ClassicReader + ClassicReplay) and reports how each went: the scenario found,
 * turns played, turns that needed corrections, and the corrections' reasons. Takes .vlog files, or the plain game text
 * of one (the scrubbed copies in art-gmt cc-samurai-battles/classic-logs, which it wraps as a log). Prints
 * "CLASSIC <file> ..." per log and "RESULT OK" when every log imported to its end. -Dverbose=true lists each turn.
 *   java -cp "$V/*:build/mod:build/harness" ClassicImportCheck classic-1.txt ...
 */
public class ClassicImportCheck {
  public static void main(String[] a) throws Exception {
    Map<String, Scenario> scens = ccsbue.legacy.ClassicImport.scenarios();
    String filmDir = System.getProperty("filmDir");
    boolean ok = true, verbose = Boolean.getBoolean("verbose");
    for (String f : a) {
      File in = new File(f); File z = in.getName().endsWith(".txt") ? wrap(in) : in;
      ClassicLog log = ClassicReader.read(z);
      ClassicReplay.Match m = ClassicReplay.match(log, scens);
      if (m == null) { System.out.println("CLASSIC " + in.getName() + " no scenario fits"); ok = false; continue; }
      if (verbose) {
        for (ClassicLog.Unit u : log.units) if (!m.ids.containsKey(u.id)) System.out.println("  unmatched classic " + u);
        Game g0 = new Game(m.scenario); java.util.Set<Integer> got = new java.util.HashSet<>(m.ids.values());
        for (Piece p : g0.pieces()) if (p.hex != null && !got.contains(p.id())) System.out.println("  unmatched here " + (p.isLeader() ? "leader " + p.name : p.kind.name) + " " + p.side + " @" + p.hex);
      }
      ClassicReplay.Result r = ClassicReplay.run(log, m);
      Game g = r.game;
      int ends = 0; for (ClassicLog.Event e : log.events) if (e.type == ClassicLog.Type.END_TURN) ends++;
      // the game must replay from its own record, with no steer
      Game again = Game.replay(m.scenario, g.encodedHistory());
      boolean same = again.encodedHistory().equals(g.encodedHistory()) && again.turn() == g.turn();
      System.out.println("CLASSIC " + in.getName() + " scenario " + m.ref + " fit " + String.format(Locale.ROOT, "%.2f", m.fit()) + " sides " + m.colourSide
          + " | classic turns " + ends + " played " + r.turns + " corrected " + r.correctedTurns + " corrections " + r.corrections + " notes " + r.notes
          + " | steps " + g.historySize() + " banners " + g.banners(ccue.engine.Side.values()[0]) + "-" + g.banners(ccue.engine.Side.values()[1]) + " phase " + g.phase() + (r.endedEarly ? " (rules ended it early)" : "") + " replays " + same);
      if (verbose) for (String s : r.report) System.out.println("  " + s);
      if (Boolean.getBoolean("notes")) for (ccue.engine.Msg msg : g.logMsgs()) { String t = ccsbue.ui.I18n.r(g, msg); if (msg.key.startsWith("log.classic") || msg.key.startsWith("log.override")) System.out.println("    LOG " + t); }
      if (filmDir != null) {   // a game file for GameFilm (the state line)
        File out = new File(filmDir, in.getName().replaceAll("\\.[a-z]+$", "") + ".ccsb");
        Files.write(out.toPath(), ("CCSBUES\t" + m.ref + "\t" + String.join("\u0001", g.encodedHistory())).getBytes("UTF-8"));
        System.out.println("  game file " + out);
      }
      if (!same || r.turns == 0) ok = false;
    }
    System.out.println(ok ? "RESULT OK" : "RESULT FAIL");
  }
  static File wrap(File txt) throws IOException {
    File z = File.createTempFile("classic", ".vlog"); z.deleteOnExit();
    try (ZipOutputStream o = new ZipOutputStream(new FileOutputStream(z))) {
      o.putNextEntry(new ZipEntry("savedGame")); o.write(Files.readAllBytes(txt.toPath())); o.closeEntry();
      o.putNextEntry(new ZipEntry("moduledata")); o.write("<data><name>Commands &amp; Colors Samurai Battles</name><version>?</version></data>".getBytes("UTF-8")); o.closeEntry();
    }
    return z;
  }
}
