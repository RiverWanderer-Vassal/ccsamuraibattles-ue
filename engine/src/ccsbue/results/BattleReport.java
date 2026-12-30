// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.results;

import ccue.results.MatchScore;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccsbue.engine.*;
import java.util.*;

/**
 * A battle report for a blog or forum post (core standards, "Game over and what next"; after CCN UE's), in Markdown,
 * from the game's own English log: the result, the score, and a turn-by-turn summary of the cards played, banners won
 * and leaders lost. Saved beside the game's log as "&lt;name&gt; report.md".
 */
public final class BattleReport {
  private BattleReport() {}
  static final Set<String> STORY = new HashSet<>(Arrays.asList("log.banner", "log.leaderEliminated", "log.leaderLostBattle", "log.eliminated"));
  static final Set<String> CARDS = new HashSet<>(Arrays.asList("log.plays", "log.playsDragon"));
  /** The log lines that end a battle. */
  public static final Set<String> END = new HashSet<>(Arrays.asList("log.wins", "log.draw", "log.concedes", "log.leaderLostBattle", "log.drawMargin", "log.drawNoExit", "log.sunsetDraw"));

  public static String markdown(Game g, String[] players, String version, String picture, java.time.LocalDate day) {
    Scenario sc = g.scenario;
    MatchScore.Figures f = GameFigures.of(g);
    String[] side = { g.sideName(Side.TOP), g.sideName(Side.BOTTOM) };
    StringBuilder b = new StringBuilder();
    String winner = f.winner < 0 ? null : side[f.winner];
    b.append("# ").append(sc.name).append(sc.date.isEmpty() ? "" : " (" + sc.date + ")").append(": ")
        .append(winner == null ? (g.phase() == Game.Phase.OVER ? "a draw" : "not finished") : winner + " wins")
        .append(' ').append(f.banners[0]).append('–').append(f.banners[1]).append("\n\n");
    b.append("*Commands & Colors: Samurai Battles - Ultimate Edition for Vassal ").append(version).append(", scenario ").append(sc.code)
        .append(day == null ? "" : ", played " + day).append(".*\n\n");
    if (picture != null) b.append("![The battlefield at the end](").append(picture.replace(" ", "%20")).append(")\n\n");
    b.append("**").append(side[0]).append("**").append(who(players, 0)).append(": ").append(f.banners[0]).append(" banners. ")
        .append("**").append(side[1]).append("**").append(who(players, 1)).append(": ").append(f.banners[1]).append(" banners. ")
        .append(g.bannersNeeded()).append(" to win.\n\n");
    List<String> log = g.log(); List<Msg> msgs = g.logMsgs();
    b.append("## Result\n\n");
    boolean any = false;
    for (int i = 0; i < msgs.size(); i++) if (END.contains(msgs.get(i).key)) { b.append(log.get(i)).append("\n\n"); any = true; }
    if (!any) b.append(g.phase() == Game.Phase.OVER ? "The game is over.\n\n" : "The game was not finished.\n\n");
    b.append("The battle lasted ").append((g.turn() + 1) / 2).append(" turns (").append(g.historySize()).append(" actions).\n\n");
    b.append("| | ").append(side[0]).append(" | ").append(side[1]).append(" |\n|---|---|---|\n");
    row(b, "Victory Banners", "" + f.banners[0], "" + f.banners[1]);
    row(b, "Blocks lost", "" + f.blocksLost[0], "" + f.blocksLost[1]);   // straight after the banners (core v0.189.0)
    row(b, "Dice: hits / expected", luck(f, 0), luck(f, 1));
    row(b, "Leaders lost", "" + f.leaders[0], "" + f.leaders[1]);
    b.append("\n## Turn by turn\n\n");
    String turn = null; List<String> items = new ArrayList<>();
    for (int i = 0; i < msgs.size(); i++) {
      String k = msgs.get(i).key;
      if (k.equals("log.turn")) { flush(b, turn, items); turn = log.get(i).replace("—", "").trim(); items = new ArrayList<>(); continue; }
      if (CARDS.contains(k) || STORY.contains(k) || END.contains(k)) items.add(log.get(i));
    }
    flush(b, turn, items);
    return b.toString();
  }
  static String who(String[] players, int i) { return players == null || players.length <= i || players[i] == null || players[i].isEmpty() ? "" : " (" + players[i] + ")"; }
  static void row(StringBuilder b, String label, String a, String c) { b.append("| ").append(label).append(" | ").append(a).append(" | ").append(c).append(" |\n"); }
  static String round(double v) { return MatchScore.round(v); }
  static String luck(MatchScore.Figures f, int s) {
    if (f.expected[s] <= 0) return "–";
    return round(f.hits[s]) + " / " + round(f.expected[s]) + " (" + Math.round(100 * f.hits[s] / f.expected[s]) + "%)";
  }
  static void flush(StringBuilder b, String turn, List<String> items) {
    if (turn == null && items.isEmpty()) return;
    b.append("- **").append(turn == null ? "Before the first turn" : turn).append("**");
    if (items.isEmpty()) { b.append(": no cards played or banners won.\n"); return; }
    b.append('\n');
    for (String s : items) b.append("  - ").append(s).append('\n');
  }
}
