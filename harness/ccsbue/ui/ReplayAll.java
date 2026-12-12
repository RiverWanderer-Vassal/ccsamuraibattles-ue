// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;
import ccsbue.engine.*; import ccue.results.GameLog; import java.nio.file.*; import java.util.*;
/** Replays every CCSB UE log or save given (each step through the engine as recorded) and reports any refused: old games
 *  must keep replaying after a rules change (put a new rule behind a start marker, as Game.EPIC_RULES).
 *    java -Djava.awt.headless=true -cp build/mod:build/harness:<VASSAL lib>/* ccsbue.ui.ReplayAll <logs…> */
public class ReplayAll { public static void main(String[] a) throws Exception {
  int ok = 0, bad = 0, skip = 0;
  for (String f : a) {
    GameLog log; try { log = GameLog.read(Paths.get(f), "CCSBUES", "CCSBUEA"); } catch (Exception e) { skip++; continue; }
    if (log == null) { skip++; continue; }
    String text = Scenarios.text(log.scenarioRef); if (text == null) { skip++; continue; }
    Game g = new Game(Scenario.parse(text)); int i = 0;
    try { for (String h : log.history) { g.applyRecorded(Action.decode(h)); i++; } ok++; }
    catch (RuntimeException e) { bad++; System.out.println("REJECTED " + f + " at " + i + "/" + log.history.size() + ": " + e.getMessage()); }
  }
  System.out.println("replayed " + ok + ", rejected " + bad + ", skipped " + skip);
}}
