// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccsbue.engine.Types.*;
import ccsbue.results.GameFigures;
import ccue.engine.Side;
import ccue.results.MatchScore;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The Statistics page of the Player Aids (core standards register "stats.tab"; ported from CCN's GameStats, Mark 11 Nov
 * 2026: "the full page of improved stats as a player aid tab"), live for the game in hand, side by side: the result so
 * far (banners by kind, side turns), the dice (hits against expected as the game-over window counts it, each face against
 * its expected count, the rolls by kind, Leader casualty checks), the losses (blocks, units by kind, Leaders) and turn by
 * turn. Every figure comes from what the game already records ({@link GameFigures}, the game's rolls), worked out by
 * replaying the game's own record off the event thread. Only what both players have seen is counted (never a hand).
 * Display only: no rule reads it.
 */
public final class GameStats extends JPanel {
  private final java.util.function.Supplier<Game> game;
  private final JEditorPane pane = new JEditorPane("text/html", "");
  private final javax.swing.Timer timer;
  private Object shownFor; private int shownSize = -1; private String shownLast; private boolean busy;

  public GameStats(java.util.function.Supplier<Game> game) {
    super(new BorderLayout());
    this.game = game;
    pane.setEditable(false); pane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    pane.setFont(new JLabel().getFont());
    JScrollPane sp = new JScrollPane(pane); sp.getVerticalScrollBar().setUnitIncrement(20); sp.setBorder(null);
    add(sp);
    pane.setText(page(I18n.t("ui.aids.stats.working")));
    timer = new javax.swing.Timer(2000, e -> refresh());   // live: looked at again every two seconds while on screen
    addHierarchyListener(e -> { if (isShowing()) { timer.start(); refresh(); } else timer.stop(); });
  }

  void refresh() {
    Game g = game.get();
    if (g == null) { pane.setText(page(I18n.t("ui.aids.stats.noGame"))); shownFor = null; return; }
    final List<String> hist = g.encodedHistory();
    String last = hist.isEmpty() ? "" : hist.get(hist.size() - 1);
    if (busy || (g == shownFor && hist.size() == shownSize && last.equals(shownLast))) return;
    busy = true;
    final Scenario sc = g.scenario; final int size = hist.size();
    new SwingWorker<String, Void>() {
      @Override protected String doInBackground() { return html(sc, hist, g); }
      @Override protected void done() {
        busy = false;
        try { String h = get(); shownFor = g; shownSize = size; shownLast = last; int y = scrollY(); pane.setText(h); restore(y); }
        catch (Exception ex) { pane.setText(page(I18n.t("ui.aids.stats.failed"))); }
      }
    }.execute();
  }
  int scrollY() { JViewport v = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, pane); return v == null ? 0 : v.getViewPosition().y; }
  void restore(int y) { SwingUtilities.invokeLater(() -> { JViewport v = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, pane); if (v != null) v.setViewPosition(new Point(0, Math.max(0, Math.min(y, pane.getHeight() - v.getHeight())))); }); }

  /** A roll's kind, from its title. */
  static String purpose(Game.Roll r) {
    String k = r.title == null ? "" : r.title.key;
    switch (k) {
      case "roll.ranged": return "ranged";
      case "roll.close": return "melee";
      case "roll.bonus": return "bonus";
      case "roll.battleBack": return "battle_back";
      case "roll.firstStrike": return "first_strike";
      default: return "special";
    }
  }

  /**
   * The page for a game's record (static: the harness draws it without a window). The record is replayed step by step
   * to put each roll on the side turn it was thrown in; if that cannot be done (a hidden hand not yet shown), the live
   * game's own figures are used and the turn-by-turn table is left out.
   */
  static String html(Scenario sc, List<String> hist, Game live) {
    Game g; Map<Game.Roll, Integer> turnOf = new IdentityHashMap<>(); Map<Integer, Side> movers = new HashMap<>();
    try {
      g = new Game(sc, new Random(0));
      for (String e : hist) {
        int t = g.turn(), n = g.rolls.size(); Side mover = g.active();
        g.applyRecorded(ccsbue.engine.Action.decode(e));
        if (t > 0) movers.putIfAbsent(t, mover);
        for (int i = n; i < g.rolls.size(); i++) turnOf.put(g.rolls.get(i), t);
      }
    } catch (RuntimeException ex) { g = live; turnOf.clear(); movers.clear(); }
    MatchScore.Figures f = GameFigures.of(g);
    Side[] sides = { Side.TOP, Side.BOTTOM };
    StringBuilder b = new StringBuilder();
    b.append("<h2>").append(esc(I18n.t("ui.aids.stats.heading", sc.name))).append("</h2>");
    int turns = (g.turn() + 1) / 2;
    b.append("<p class=sub>").append(esc(I18n.t(g.phase() == Game.Phase.OVER ? "ui.aids.stats.over" : "ui.aids.stats.live", turns, hist.size()))).append("</p>");

    // ---- the result so far
    section(b, I18n.t("ui.aids.stats.result"), g);
    row(b, I18n.t("ui.flow.row.banners", g.bannersNeeded()), "" + f.banners[0], "" + f.banners[1], true);
    int[] units = new int[2], leaders = new int[2];
    for (int i = 0; i < 2; i++) { units[i] = f.banners[i] - f.objective[i] - GameFigures.leadersLost(g, sides[1 - i]); leaders[i] = GameFigures.leadersLost(g, sides[1 - i]); }
    row(b, sub(I18n.t("ui.aids.stats.banner.unit")), "" + units[0], "" + units[1], false, true);
    if (leaders[0] + leaders[1] > 0) row(b, sub(I18n.t("ui.aids.stats.banner.leader")), "" + leaders[0], "" + leaders[1], false, true);
    if (f.objective[0] + f.objective[1] > 0) row(b, sub(I18n.t("ui.aids.stats.banner.objective")), "" + f.objective[0], "" + f.objective[1], false, true);
    if (!movers.isEmpty()) {
      int[] sideTurns = new int[2];
      for (Side s : movers.values()) sideTurns[s == Side.TOP ? 0 : 1]++;
      row(b, I18n.t("ui.aids.stats.sideTurns"), "" + sideTurns[0], "" + sideTurns[1], false);
    }
    b.append("</table>");

    // ---- the dice
    section(b, I18n.t("ui.aids.stats.dice"), g);
    row(b, I18n.t("ui.flow.row.luck"), luck(f.hits[0], f.expected[0]), luck(f.hits[1], f.expected[1]), true);
    int[] hitRolls = new int[2], hitDice = new int[2], thrown = new int[2];
    int[][] faces = new int[2][Face.DIE.length];
    Map<String, double[][]> byPurpose = new LinkedHashMap<>();   // kind -> side -> {rolls, dice, hits, expected}
    for (String p : new String[] { "ranged", "melee", "battle_back", "first_strike", "bonus", "special" }) byPurpose.put(p, new double[2][4]);
    int[][] checks = new int[2][2];   // side -> {rolled, leaders hit}
    TreeMap<Integer, double[][]> byTurn = new TreeMap<>();
    for (Game.Roll r : g.rolls) {
      if (r.side == null) continue;
      int s = r.side == Side.TOP ? 0 : 1;
      thrown[s] += r.faces.size();
      for (Face x : r.faces) faces[s][x.ordinal()]++;
      if (r.title != null && "roll.leaderCheck".equals(r.title.key)) { checks[s][0]++; if (r.hits > 0) checks[s][1]++; }
      if (r.hits < 0 || r.hitFaces == null || r.hitFaces.isEmpty() || r.faces.isEmpty()) continue;
      double exp = r.faces.size() * r.hitFaces.size() / 6.0;
      hitRolls[s]++; hitDice[s] += r.faces.size();
      boolean check = r.title != null && "roll.leaderCheck".equals(r.title.key);   // on its own line below
      double[] p = check ? new double[4] : byPurpose.get(purpose(r))[s]; p[0]++; p[1] += r.faces.size(); p[2] += r.hits; p[3] += exp;
      Integer t = turnOf.get(r);
      if (t != null && t > 0) { double[] x = byTurn.computeIfAbsent(t, k -> new double[2][3])[s]; x[0] += r.faces.size(); x[1] += r.hits; x[2] += exp; }
    }
    row(b, I18n.t("ui.aids.stats.luckPer100"), per100(f.hits[0], f.expected[0], hitDice[0]), per100(f.hits[1], f.expected[1], hitDice[1]), false);
    row(b, I18n.t("ui.aids.stats.hitRolls"), hitRolls[0] + " · " + hitDice[0], hitRolls[1] + " · " + hitDice[1], false);
    row(b, I18n.t("ui.aids.stats.thrown"), "" + thrown[0], "" + thrown[1], false);
    for (Face face : Face.DIE) {
      String[] v = new String[2];
      for (int i = 0; i < 2; i++) {
        int n = faces[i][face.ordinal()]; double exp = thrown[i] / 6.0;
        v[i] = n + " / " + String.format(Locale.ROOT, "%.1f", exp) + (exp > 0 ? "  (" + Math.round(100 * n / exp) + "%)" : "");
      }
      row(b, sub(I18n.t("ui.aids.stats.face", I18n.t("face." + face.name()))), v[0], v[1], false, true);
    }
    for (Map.Entry<String, double[][]> e : byPurpose.entrySet()) {
      double[][] p = e.getValue();
      if (p[0][0] + p[1][0] == 0) continue;
      row(b, I18n.t("ui.aids.stats.purpose." + e.getKey()), purposeCell(p[0]), purposeCell(p[1]), false);
    }
    if (checks[0][0] + checks[1][0] > 0)
      row(b, I18n.t("ui.aids.stats.leaderChecks"), I18n.t("ui.aids.stats.ofWhichHit", checks[0][0], checks[0][1]), I18n.t("ui.aids.stats.ofWhichHit", checks[1][0], checks[1][1]), false);
    b.append("</table>");

    // ---- the losses
    section(b, I18n.t("ui.aids.stats.losses"), g);
    row(b, I18n.t("ui.flow.row.blocks"), "" + f.blocksLost[0], "" + f.blocksLost[1], true);
    int[][] lost = new int[2][4]; int[] leadersGone = new int[2];
    for (Piece p : g.pieces()) {
      if (!p.gone) continue;
      int s = p.side == Side.TOP ? 0 : 1;
      if (p.isLeader()) { leadersGone[s]++; continue; }
      lost[s][0]++; lost[s][p.kind.cavalry() ? 1 : p.kind.samurai() ? 2 : 3]++;
    }
    row(b, I18n.t("ui.aids.stats.units"), "" + lost[0][0], "" + lost[1][0], false);
    String[] kinds = { "cav", "samurai", "ashigaru" };
    for (int k = 0; k < 3; k++) if (lost[0][k + 1] + lost[1][k + 1] > 0) row(b, sub(I18n.t("ui.aids.stats.kind." + kinds[k])), "" + lost[0][k + 1], "" + lost[1][k + 1], false, true);
    row(b, I18n.t("ui.aids.stats.leaders"), "" + f.leaders[0], "" + f.leaders[1], false);
    row(b, I18n.t("ui.aids.stats.dicePerBlock"), per(hitDice[0], f.blocksLost[1]), per(hitDice[1], f.blocksLost[0]), false);
    b.append("</table>");

    // ---- turn by turn
    if (!byTurn.isEmpty()) {
      section(b, I18n.t("ui.aids.stats.byTurn"), g);
      double[][] run = new double[2][2];
      for (Map.Entry<Integer, double[][]> e : byTurn.entrySet()) {
        int t = e.getKey(); Side mover = movers.get(t);
        String[] v = new String[2];
        for (int i = 0; i < 2; i++) {
          double[] x = e.getValue()[i];
          run[i][0] += x[1]; run[i][1] += x[2];
          v[i] = x[0] == 0 ? "–" : esc(I18n.t("ui.aids.stats.turnCell2", (int) x[0], (int) x[1], String.format(Locale.ROOT, "%.1f", x[2]), pct(x[1], x[2])))
              + "  <span class=soft>" + esc(I18n.t("ui.aids.stats.soFar", pct(run[i][0], run[i][1]))) + "</span>";
        }
        row(b, esc(mover == null ? I18n.t("ui.aids.stats.turnNo", t) : I18n.t("ui.aids.stats.turn", t, I18n.side(g, mover))), v[0], v[1], false, true, true);
      }
      b.append("</table><p class=note>").append(esc(I18n.t("ui.aids.stats.turnNote2"))).append("</p>");
    }
    b.append("<p class=note>").append(esc(I18n.t("ui.aids.stats.note"))).append(' ').append(esc(I18n.t("ui.aids.stats.dieNoteSb"))).append("</p>");
    return page(b.toString());
  }

  static String sub(String label) { return "&nbsp;&nbsp;&nbsp;" + esc(label); }
  static String page(String body) {
    return "<html><head><style>body{font-family:sans-serif;font-size:12pt;color:#2b2418;background:#fffdf6;margin:10px 16px}"
        + "h2{font-size:16pt;margin:4px 0 2px 0} h3{font-size:13pt;margin:14px 0 4px 0;color:#6b5a37}"
        + "p.sub{color:#6b5a37;margin:0 0 4px 0} p.note{color:#6b5a37;font-size:10pt;font-style:italic;margin:6px 0}"
        + "td{padding:3px 10px 3px 4px;border-bottom:1px solid #e6dcc2} th{padding:3px 10px 3px 4px;border-bottom:2px solid #2b2418;text-align:left}"
        + "td.sub{color:#4a3f2a;font-size:11pt} .soft{color:#8c8577}</style></head><body>" + body + "</body></html>";
  }
  static void section(StringBuilder b, String title, Game g) {
    b.append("<h3>").append(esc(title)).append("</h3><table cellspacing=0 width='100%'><tr><th width='44%'></th><th width='28%'>").append(esc(I18n.side(g, Side.TOP)))
        .append("</th><th width='28%'>").append(esc(I18n.side(g, Side.BOTTOM))).append("</th></tr>");
  }
  static void row(StringBuilder b, String label, String a, String c, boolean bold) { row(b, label, a, c, bold, false); }
  static void row(StringBuilder b, String label, String a, String c, boolean bold, boolean sub) { row(b, label, a, c, bold, sub, false); }
  /** A row; the label may carry HTML (already escaped), a value plain text or (html) markup. */
  static void row(StringBuilder b, String label, String a, String c, boolean bold, boolean sub, boolean html) {
    String o = bold ? "<b>" : "", x = bold ? "</b>" : "", cls = sub ? " class=sub" : "";
    b.append("<tr><td").append(cls).append('>').append(o).append(label.contains("&nbsp;") || html ? label : esc(label)).append(x).append("</td><td").append(cls).append('>')
        .append(o).append(html || a.contains("<span") ? a : esc(a)).append(x).append("</td><td").append(cls).append('>').append(o).append(html || c.contains("<span") ? c : esc(c)).append(x).append("</td></tr>");
  }
  static String luck(double hits, double expected) {
    if (expected <= 0) return "–";
    return Math.round(hits) + " / " + String.format(Locale.ROOT, "%.1f", expected) + "  (" + Math.round(100 * hits / expected) + "%)";
  }
  static String per100(double hits, double expected, int dice) {
    if (dice <= 0) return "–";
    double d = 100 * (hits - expected) / dice;
    return (d > 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", d);
  }
  static String purposeCell(double[] p) {
    if (p[0] == 0) return "–";
    return I18n.t("ui.aids.stats.purposeCell", (int) p[0], (int) p[1], (int) p[2], String.format(Locale.ROOT, "%.1f", p[3])) + (p[3] > 0 ? " (" + Math.round(100 * p[2] / p[3]) + "%)" : "");
  }
  static String pct(double hits, double expected) { return expected > 0 ? Math.round(100 * hits / expected) + "%" : "–"; }
  static String per(int dice, int blocks) { return blocks <= 0 ? "–" : String.format(Locale.ROOT, "%.1f", dice / (double) blocks); }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}
