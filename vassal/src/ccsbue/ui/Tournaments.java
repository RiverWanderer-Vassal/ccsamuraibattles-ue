// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccue.engine.Side;
import ccue.tournament.*;
import java.nio.file.*;
import java.util.*;

/**
 * The tournaments this module knows (core {@code ccue.tournament}, docs/tournaments.md; ported from Medieval, its PRs
 * 122 and 123): the approved schedules fetched at most once a day, else those the module was built with
 * (ccsbue/scenarios/tournaments.txt, when the private art repository has one). Where the player stands is core's
 * (Players); this class keeps what needs Samurai Battles' rules: the tournament log name and the forum post at the end
 * of a tournament game. No Vassal here.
 */
public final class Tournaments {
  private Tournaments() {}
  static String version = "0";
  /** The game's side of the seam: scenario codes and names, side names, option keys. */
  public static final TournamentRules RULES = new TournamentRules() {
    public String game() { return "CCSB"; }
    public String version() { return version; }
    public boolean hasScenario(String code) { return Scenarios.text(code) != null; }
    public String scenarioName(String code) { Scenario s = scenario(code); return s == null ? code : ScenarioBrowser.name(s); }
    public String sideName(String code, String side) { Scenario s = scenario(code); return s == null ? side : ScenarioBrowser.army(s, Side.valueOf(side)); }
    /** The settings a schedule may preset (the browser's tick boxes; the battle rules come with each scenario). */
    public boolean knowsOption(String key) { return KEYS.contains(key); }
  };
  static final Set<String> KEYS = new HashSet<>(Arrays.asList(Schedule.SECURE_DICE, "TOUCH_MOVE", Game.CONFIRM_ROLLS, ScenarioBrowser.PLAY_MANUAL, ScenarioBrowser.HIDDEN_HANDS));
  static Scenario scenario(String code) { String t = Scenarios.text(code); try { return t == null ? null : Scenario.parse(t); } catch (RuntimeException e) { return null; } }

  /** The tournaments and this player's place in them (core ccue.tournament.Players). */
  public static final Players P = new Players("CCSB", RULES, "tournaments.txt", n -> Scenarios.read("ccsbue/scenarios/" + n));
  static { P.userAgent = "CCSamuraiBattlesUltimate"; }

  /** Called once at start with the module's version and a folder of its own for fetched schedules. */
  public static void init(String moduleVersion, Path folder) { version = moduleVersion; P.init(folder); }
  /** Fetches the approved schedules if a day has passed (call off the event thread). */
  public static void refresh() { P.refresh(); }
  public static List<Schedule> schedules() { return P.schedules(); }
  public static Schedule byId(String id) { return P.byId(id); }

  /** The game's tournament schedule and option fields, or null for a game outside a tournament. */
  static Object[] of(Game g) {
    String[] f = g == null ? null : Schedule.fromOptions(g.options());
    Schedule s = f == null ? null : byId(f[0]);
    return s == null ? null : new Object[] { s, f };
  }
  /** "SB01-R1-G1-PlayerA-v-PlayerB" for a tournament game's log, or null. */
  public static String logName(Game g) {
    Object[] o = of(g); if (o == null) return null;
    Schedule s = (Schedule) o[0]; String[] f = (String[]) o[1];
    Schedule.Pair p = s.pairOf(f); if (p == null) return null;
    Schedule.Round r = s.round(f[1]);
    for (Schedule.Slot sl : s.slots(r, p.a)) if (String.valueOf(sl.game).equals(f[2])) return TournamentText.logName(s, sl);
    return null;
  }
  /** The result as players post it on the forum, once the game is over; null before, or outside a tournament. */
  public static String forumPost(Game g) {
    Object[] o = of(g); if (o == null || g.phase() != Game.Phase.OVER) return null;
    Schedule s = (Schedule) o[0];
    int[] banners = { g.banners(Side.TOP), g.banners(Side.BOTTOM) };
    int[] lost = { ccsbue.results.GameFigures.blocksLost(g, Side.TOP), ccsbue.results.GameFigures.blocksLost(g, Side.BOTTOM) };
    Schedule.Result r = s.resultOf((String[]) o[1], banners, lost);
    return r == null ? null : TournamentText.forumPost(s, RULES, r);
  }
}
