// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.Action;
import ccsbue.engine.Game;
import ccsbue.engine.Scenario;
import ccue.results.GameLog;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/**
 * A CCSB UE game read from its log or save, as films and reports read it. Logs written before 0.0.45 lost the state
 * line of a Back or a Reset (VASSAL's log rewrite stripped a logged compound down to its first part), so the log shows
 * a version line on its own where the game went back, and the steps taken back stay in its record. Each lone version
 * line is read as the point where the game went back: the steps dropped are the fewest (one for a Back, more for a
 * Reset; none for a resync, which sends the same lone line) after which the actions that follow apply. The log file
 * itself is never changed.
 */
public final class LogRead {
  public final String scenarioRef; public final List<String> history;
  /** Steps dropped at lone version lines (a Back or a Reset lost from an older log). */
  public final int dropped;
  private LogRead(String ref, List<String> h, int dropped) { scenarioRef = ref; history = h; this.dropped = dropped; }

  static final String STATE = "CCSBUES\t", ACTION = "CCSBUEA\t", VERSION = "CCSBUEV\t", TEXT = "CCSBUET\t";
  /** The most steps a Reset may have taken back. */
  static final int MAX_BACK = 60;
  /** How many of the actions after a lone version line must apply for a reading to be taken. */
  static final int LOOKAHEAD = 6;

  /** Reads the file; null when it holds no CCSB UE game. */
  public static LogRead read(Path file) throws IOException {
    String text = GameLog.decode(file);
    GameLog plain = GameLog.parse(text, "CCSBUES", "CCSBUEA");
    if (plain == null) return null;
    // the log's events in order: a state line (the history replaced), an action, or a lone version line
    List<Object[]> ev = new ArrayList<>(); String ref = null;
    String[] parts = text.split("\u001b");
    for (int i = 0; i < parts.length; i++) {
      String c = parts[i].startsWith("LOG\t") ? parts[i].substring(4) : parts[i];
      int si = c.indexOf(STATE), ai = c.indexOf(ACTION), vi = c.indexOf(VERSION);
      if (si >= 0 && (ai < 0 || si < ai)) {
        String[] f = c.substring(si).split("\t", 3); if (f.length < 2) continue;
        List<String> nh = new ArrayList<>();
        if (f.length == 3 && !f[2].isEmpty()) for (String x : f[2].split("\u0001")) nh.add(unescape(x));
        ref = unescape(f[1]); ev.add(new Object[] { "S", nh });
      } else if (ai >= 0) {
        String[] f = c.substring(ai).split("\t", 3); if (f.length == 3) ev.add(new Object[] { "A", unescape(f[2]) });
      } else if (vi >= 0) {
        // lone: the next part is not the text or state line sent with it
        String next = i + 1 < parts.length ? parts[i + 1] : "";
        if (!next.contains(TEXT) && !next.contains(STATE)) ev.add(new Object[] { "V" });
      }
    }
    if (ref == null) return new LogRead(plain.scenarioRef, plain.history, 0);
    String sct = Scenarios.text(ref);
    if (sct == null) return new LogRead(plain.scenarioRef, plain.history, 0);
    Scenario sc = Scenario.parse(sct);
    List<String> h = null; int dropped = 0;
    for (int e = 0; e < ev.size(); e++) {
      Object[] x = ev.get(e);
      if (x[0].equals("S")) { @SuppressWarnings("unchecked") List<String> nh = (List<String>) x[1]; h = new ArrayList<>(nh); }
      else if (x[0].equals("A")) { if (h != null) h.add((String) x[1]); }
      else if (h != null) {
        List<String> next = new ArrayList<>();
        for (int k = e + 1; k < ev.size() && next.size() < LOOKAHEAD; k++) { if (!ev.get(k)[0].equals("A")) break; next.add((String) ev.get(k)[1]); }
        if (next.isEmpty()) continue;
        int k = back(sc, h, next);
        if (k > 0) { h = new ArrayList<>(h.subList(0, h.size() - k)); dropped += k; }
      }
    }
    return h == null ? new LogRead(plain.scenarioRef, plain.history, 0) : new LogRead(ref, h, dropped);
  }

  /** How many steps to drop from {@code h} so that {@code next} applies: one first (a Back), then none (a resync), then
   *  more (a Reset); none when nothing fits. */
  static int back(Scenario sc, List<String> h, List<String> next) {
    List<Integer> order = new ArrayList<>(); order.add(1); order.add(0); for (int k = 2; k <= Math.min(MAX_BACK, h.size()); k++) order.add(k);
    for (int k : order) {
      if (k > h.size()) continue;
      if (applies(sc, h.subList(0, h.size() - k), next)) return k;
    }
    return 0;
  }
  static boolean applies(Scenario sc, List<String> prefix, List<String> next) {
    try {
      Game g = new Game(sc, new Random(0));
      for (String s : prefix) g.applyRecorded(Action.decode(s));
      for (String s : next) g.applyRecorded(Action.decode(s));
      return true;
    } catch (RuntimeException ex) { return false; }
  }
  static String unescape(String x) { int n = x.length(); while (n > 0 && x.charAt(n - 1) == '\\') n--; return x.substring(0, n); }
}
