// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccsbue.engine.Game;
import ccsbue.engine.HiddenHands;
import ccsbue.engine.Starter;
import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Every option a new game can carry has an entry in the module's version list (core RuleVersions, v0.249.0): a game is
 *  started the way the module does it (every choice of the browser switched on, with what Setup adds: online dice, sign-in,
 *  hidden hands with their proof, tied rolls and the Dragon cards' game, who pressed Start, Varrobot, a tournament slot),
 *  and any unlisted option fails. Also checks the source: each literal option the browser or Setup adds is listed.
 *    java -cp <build> ccsbue.vassal.RuleVersionsCheck   (from the repository root) */
public class RuleVersionsCheck {
  static int fails;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  public static void main(String[] a) throws Exception {
    Set<String> o = new TreeSet<>(Arrays.asList(
        "TOUCH_MOVE", Game.CONFIRM_ROLLS, "SOLO:CDG", "SOLO:PO3", "PLAYERS:3", "HISTORICAL_COMMAND",   // ScenarioBrowser.chosenOptions
        "TOURNAMENT:t1:r1:G1:P0:TOP",   // a tournament game (core Schedule.gameOption)
        ccue.seat.SeatPlayers.option("TOP", "Standard", CCSBUEModule.VERSION, ccue.seat.SeatPlayers.find("Standard")),   // Varrobot's seat
        Starter.byOption(Side.BOTTOM, 'O', "Player"),   // Setup: who pressed Start
        "DICE:abc", ccue.vassal.FairPlaySignIn.OPTION, HiddenHands.OPTION, HiddenHands.PROOF, HiddenHands.ROLLS, HiddenHands.DRAGONS + ":def"));   // Setup: online dice, sign-in, hidden hands
    o.removeIf(x -> x == null);
    String start = Game.startAction(o).encode();   // with the rules every new game has (Game.NEW_GAMES)
    List<String> names = new ArrayList<>(); for (String x : start.split("\\|")) if (!x.equals("CONCEDE") && !x.equals("START")) names.add(x);
    List<String> un = CCSBUEModule.RULES.unlisted(names);
    check(un.isEmpty(), "every option of a new game is listed: unlisted " + un);
    check(CCSBUEModule.RULES.newerThan(CCSBUEModule.VERSION).isEmpty(), "no entry newer than this build " + CCSBUEModule.VERSION + ": " + CCSBUEModule.RULES.newerThan(CCSBUEModule.VERSION));
    String need = CCSBUEModule.minVersion(Collections.singletonList(start));
    check("0.0.110".equals(need), "a new game with everything on needs 0.0.110 (the newest entry, LEADER_UNIT): " + need);
    check("0.0.75".equals(CCSBUEModule.RULES.needs(Arrays.asList("SOLO:PO3"), null, CCSBUEModule.VERSION)), "a solo card system needs 0.0.75");
    check("0.0.58".equals(CCSBUEModule.RULES.needs(Arrays.asList("TOUCH_MOVE"), null, CCSBUEModule.VERSION)), "touch move needs 0.0.58");
    check("0.0.1".equals(CCSBUEModule.minVersion(Collections.singletonList("CONCEDE|START"))), "a game with no options needs nothing");
    // the source: literal options the browser and Setup add (those removed before the start excepted)
    Set<String> dropped = new HashSet<>(Arrays.asList("SECURE_DICE", HiddenPlay.NO_OPTION, ccsbue.ui.ScenarioBrowser.PLAY_MANUAL));
    Pattern p = Pattern.compile("\\bo\\.add\\(\"([A-Z_]+)(:[^\"]*)?\"");
    for (String f : new String[] { "vassal/src/ccsbue/ui/ScenarioBrowser.java", "vassal/src/ccsbue/vassal/Setup.java", "vassal/src/ccsbue/vassal/GameFlow.java" }) {
      Path path = Paths.get(f); if (!Files.exists(path)) { check(false, f + " found (run from the repository root)"); continue; }
      Matcher m = p.matcher(new String(Files.readAllBytes(path), "UTF-8"));
      while (m.find()) { String n = m.group(1); if (!dropped.contains(n)) check(CCSBUEModule.RULES.knows(n), f.replaceAll(".*/", "") + " adds " + n + ": listed"); }
    }
    System.out.println(fails == 0 ? "ALL OK" : "FAILURES " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
}
