// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.legacy;

import ccsbue.engine.ClassicLog;
import ccsbue.engine.ClassicReplay;
import ccsbue.engine.Scenario;
import ccsbue.ui.Scenarios;
import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * A classic Samurai Battles game made a game of this module (Tools › Import a game from the classic module…): the log
 * read (ClassicReader), the battle found by its set-up among this module's scenarios, and the game played through the
 * rules (ClassicReplay). Quick (a second or so for a long game): no network, no files written.
 */
public final class ClassicImport {
  private ClassicImport() {}

  /** An imported game: its scenario, its record, and how the replay went. */
  public static final class Done {
    public final String ref; public final List<String> history; public final ClassicReplay.Result result;
    Done(String ref, List<String> history, ClassicReplay.Result result) { this.ref = ref; this.history = history; this.result = result; }
  }
  /** The file is not a game of the classic module. */
  public static final class NotClassic extends IOException { NotClassic(String m) { super(m); } }
  /** No battle of this module is set out as the classic game was. */
  public static final class NoScenario extends IOException { NoScenario() { super("no scenario fits"); } }

  public static Done run(File f) throws IOException {
    ClassicLog log;
    try { log = ClassicReader.read(f); } catch (IOException e) { throw new NotClassic(e.getMessage()); }
    ClassicReplay.Match m = ClassicReplay.match(log, scenarios());
    if (m == null) throw new NoScenario();
    ClassicReplay.Result r = ClassicReplay.run(log, m);
    return new Done(m.ref, r.game.encodedHistory(), r);
  }

  /** This module's scenarios, parsed, by code. */
  public static Map<String, Scenario> scenarios() {
    Map<String, Scenario> out = new TreeMap<>();
    for (Map.Entry<String, String> e : Scenarios.all().entrySet()) { try { out.put(e.getKey(), Scenario.parse(e.getValue())); } catch (RuntimeException ignored) { } }
    return out;
  }

  /** The game as a one-line game file (its state line), which films and reports read like a log. */
  public static String stateText(Done d) { return "CCSBUES\t" + d.ref + "\t" + String.join("\u0001", d.history); }
}
