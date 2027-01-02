// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Decision.Kind;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import ccsbue.engine.Action;

/**
 * A click means the piece drawn on top there (core v0.251.0/.1 PieceHit and OrderedClick; Mark, 2 Jan 2027: "Ability to
 * order the unit with attached leader, the unit and leader individually or the leader alone is fundamental"; "do this by
 * which drawn layer occurs first (highest) at the click point"). In every view (Blocks flat and tilted, with and without
 * the Leader's standard; One block flat and tilted; Labels; Figures flat and tilted), at two zooms, on Nagashino's opening:
 * <ul>
 * <li>every unit and Leader on the board is recorded as drawn, shows at least 15% of itself and 9 mm2 (normal zoom),
 *     and the middle of what shows of it means that piece;</li>
 * <li>where a Leader shows between his unit's pieces (Figures), a press there orders the Leader alone;</li>
 * <li>a Section card: the unit's click orders the unit (its Leader going with it), the Leader's click orders the Leader
 *     alone, both clicks order both (either order);</li>
 * <li>a Leadership card: either click orders the Leader and the unit;</li>
 * <li>a Leader alone in the hex: the click orders the Leader;</li>
 * <li>a click on an ordered piece while orders remain takes its order back after the double-click time and says so; a
 *     double-click keeps it.</li>
 * </ul>
 * Prints ALL OK.  java -Djava.awt.headless=false (xvfb-run) -Dccsbue.art=art -cp <classes>:engine/src:$V/* ccsbue.ui.LeaderClickCheck
 */
public final class LeaderClickCheck {
  static int fails, oks;
  static void check(String what, boolean ok) { if (!ok || Boolean.getBoolean("verbose")) System.out.println((ok ? "ok    " : "FAIL  ") + what); if (ok) oks++; else fails++; }
  /** name, pieces (BLOCKS/ONE/LABELS/FIGURES), tilted, standard */
  static final Object[][] VIEWS = {
    { "Blocks flat", "BLOCKS", false, false }, { "Blocks flat, standard", "BLOCKS", false, true },
    { "Blocks tilted", "BLOCKS", true, false }, { "Blocks tilted, standard", "BLOCKS", true, true },
    { "One block flat", "ONE", false, false }, { "One block tilted", "ONE", true, false },
    { "Labels", "LABELS", false, false },
    { "Figures flat", "FIGURES", false, false }, { "Figures tilted", "FIGURES", true, false } };
  static String scenText;
  static long seed; static Card section, leadership; static int unit, leader;

  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false); ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);
    scenText = Scenarios.text("G01");
    find();
    System.out.println("seed " + seed + ": " + section + " and " + leadership + ", unit " + unit + " with Leader " + leader);
    for (Object[] v : VIEWS) for (double zoom : new double[] { 1, 2.5 }) {
      String tag = v[0] + " x" + zoom + ": ";
      Set<Integer> r;
      r = clicks(v, zoom, tag, section, false, unit);
      check(tag + "the unit's click orders the unit, its Leader going with it (" + r + ")", r.contains(unit) && !r.contains(-leader));
      r = clicks(v, zoom, tag, section, false, leader);
      check(tag + "the Leader's click orders the Leader alone (" + r + ")", r.contains(-leader) && !r.contains(unit));
      int g0 = gaps;
      r = clicks(v, zoom, tag, section, false, -leader);
      if (gaps > g0) check(tag + "a press where the Leader shows between the unit's pieces orders the Leader alone (" + r + ")", r.contains(-leader) && !r.contains(unit));
      r = clicks(v, zoom, tag, section, false, unit, leader);
      check(tag + "the unit, then the Leader: both ordered (" + r + ")", r.contains(unit) && (r.contains(leader) || r.contains(-leader)));
      r = clicks(v, zoom, tag, section, false, leader, unit);
      check(tag + "the Leader, then the unit: both ordered (" + r + ")", r.contains(unit) && (r.contains(leader) || r.contains(-leader)));
      r = clicks(v, zoom, tag, leadership, false, unit);
      check(tag + "Leadership card, the unit's click orders both (" + r + ")", r.contains(unit) && r.contains(leader));
      r = clicks(v, zoom, tag, leadership, false, leader);
      check(tag + "Leadership card, the Leader's click orders both (" + r + ")", r.contains(unit) && r.contains(leader));
      r = clicks(v, zoom, tag + "alone: ", section, true, leader);
      check(tag + "a Leader alone is ordered by the click (" + r + ")", r.contains(leader) || r.contains(-leader));
    }
    takeBack();
    System.out.println("gaps where a Leader shows between the unit's pieces, pressed: " + gaps + "; views with none: " + gapless);
    System.out.println(fails == 0 ? "ALL OK (" + oks + " checks)" : fails + " FAILED of " + (oks + fails));
    System.exit(fails == 0 ? 0 : 1);
  }

  /** A seed whose first hand holds a Section card giving two or more orders to a unit with an attached Leader, and a
   *  Leadership card that reaches the same pair. */
  static void find() {
    for (long s = 1; s <= 400; s++) {
      Game g = game(s, false);
      Decision d = g.decision(); if (d.kind != Kind.PLAY_CARD) continue;
      Card sec = null, lead = null; int uu = 0, ll = 0;
      for (Card c : d.cards) if (c.group == Card.Group.LEADERSHIP) lead = c;
      if (lead == null) continue;
      for (Card c : d.cards) if (c.group == Card.Group.SECTION) {
        Game t = played(s, c, false); Decision td = t.decision();
        if (td.kind != Kind.ORDER || td.max < 2) continue;
        for (Piece p : t.pieces()) if (!p.isLeader() && !p.gone && p.hex != null && p.side == td.side && td.pieces.contains(p.id)) {
          Piece l = t.leaderAt(p.hex); if (l == null || !td.pieces.contains(l.id)) continue;
          Game lt = played(s, lead, false); Decision ld = lt.decision();
          if (ld.kind != Kind.ORDER || !ld.pieces.contains(l.id) && !ld.pieces.contains(p.id)) continue;
          sec = c; uu = p.id; ll = l.id; break;
        }
        if (sec != null) break;
      }
      if (sec != null) { seed = s; section = sec; leadership = lead; unit = uu; leader = ll; return; }
    }
    throw new IllegalStateException("no seed found");
  }
  static Game game(long s, boolean lone) {
    String text = scenText;
    if (lone) text = moveUnitAway(text);
    Game g = new Game(Scenario.parse(text), new Random(s)); g.start(); return g;
  }
  /** The unit of the Leader's hex set up one hex away (the Leader alone). */
  static String moveUnitAway(String text) {
    Game g0 = new Game(Scenario.parse(text), new Random(1));
    Piece u = null; for (Piece p : g0.pieces()) if (p.id == unit) u = p;
    Hex h = u.hex;
    for (Hex n : g0.board.neighbours(h)) if (g0.unitAt(n) == null && g0.leaderAt(n) == null && g0.board.terrain(n) == Board.Terrain.CLEAR) {
      String[] lines = text.split("\n", -1);
      for (int i = 0; i < lines.length; i++) if (lines[i].startsWith("unit:") && lines[i].contains(posOf(h))) { lines[i] = lines[i].replace(posOf(h), posOf(n)); return String.join("\n", lines); }
    }
    throw new IllegalStateException("no empty hex beside " + h);
  }
  static String posOf(Hex h) { return " " + h.c + "," + h.r + " "; }
  static Game played(long s, Card c, boolean lone) {
    Game g = game(s, lone);
    g.apply(new Action(Action.Type.PLAY_CARD, c.name()));
    for (int k = 0; k < 4 && g.decision().kind == Kind.DRAGON; k++) g.apply(new Action(Action.Type.DECLINE));
    return g;
  }

  static int gaps; static Set<String> gapless = new TreeSet<>();
  static void sizes(String tag, Game g, BoardCanvas b, double zoom) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      double pxPerMm = b.labelUpm() * b.scale;
      for (Piece q : g.pieces()) if (!q.gone && q.hex != null) {
        double share = b.hit.shownShare(q.id), mm2 = b.hit.shownArea(q.id) / (pxPerMm * pxPerMm);
        check(tag + "piece " + q.id + " shows " + Math.round(share * 100) + "% (" + Math.round(mm2) + " mm2)", share >= 0.15 && (zoom > 1 || mm2 >= 9));
      }
    });
  }
  /** A point the Leader owns with the unit drawn on two sides of it, or null. */
  static Point gap(Game g, BoardCanvas b, int leaderId) {
    Piece l = g.piece(leaderId), u = g.unitAt(l.hex); if (u == null) return null;
    Point[] out = new Point[1];
    try { SwingUtilities.invokeAndWait(() -> {
      Point2D m = b.hit.middle(leaderId); if (m == null) return;
      int span = (int) (BoardCanvas.R * b.scale * 1.2);
      for (int dy = -span; dy <= span && out[0] == null; dy += 2) for (int dx = -span; dx <= span && out[0] == null; dx += 2) {
        int x = (int) m.getX() + dx, y = (int) m.getY() + dy;
        if (b.hit.at(x, y) != leaderId) continue;
        boolean lr = run(b, x, y, -1, 0, u.id) && run(b, x, y, 1, 0, u.id), ud = run(b, x, y, 0, -1, u.id) && run(b, x, y, 0, 1, u.id);
        if (lr || ud) out[0] = new Point(x, y);
      }
    }); } catch (Exception e) { throw new RuntimeException(e); }
    return out[0];
  }
  static boolean run(BoardCanvas b, int x, int y, int sx, int sy, int u) { for (int k = 1; k <= 12; k++) if (b.hit.at(x + sx * k, y + sy * k) == u) return true; return false; }

  static void view(Object[] v) {
    String pk = (String) v[1];
    ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, pk.equals("FIGURES")); ViewOptions.setQuiet(ViewOptions.Opt.LABELS, pk.equals("LABELS"));
    ViewOptions.setQuiet(ViewOptions.Opt.ONE_BLOCK, pk.equals("ONE")); ViewOptions.setQuiet(ViewOptions.Opt.BLOCK_ICONS, false);
    ViewOptions.setQuiet(ViewOptions.Opt.TILT, (Boolean) v[2]); ViewOptions.setQuiet(ViewOptions.Opt.LEADER_STANDARD, (Boolean) v[3]);
  }
  static GamePanel panel(Object[] v, double zoom, Game g, int focus) {
    view(v);
    Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
    p.setSize(1440, 875); Standalone.layout(p); p.refresh();
    BoardCanvas b = p.board; b.userZoom = zoom; b.panX = b.panY = 0; b.layoutView();
    if (zoom > 1) { Hex hx = g.piece(focus).hex; for (int it = 0; it < 6; it++) { Point2D cc = b.centre(hx); Point2D s0 = b.toScreen(cc.getX(), cc.getY()); b.panX += b.getWidth() / 2.0 - s0.getX(); b.panY += b.getHeight() / 2.0 - s0.getY(); b.layoutView(); } }
    return p;
  }
  static long when = System.currentTimeMillis();
  /** The card played, then a press on the middle of each piece named (negative: a gap where that Leader shows), 5 s apart;
   *  returns the ordered pieces (a detached Leader as its id negated). */
  static Set<Integer> clicks(Object[] v, double zoom, String tag, Card card, boolean lone, int... ids) throws Exception {
    Object[] h = new Object[2];
    SwingUtilities.invokeAndWait(() -> { Game g = played(seed, card, lone); h[0] = g; h[1] = panel(v, zoom, g, Math.abs(ids[0])); });
    Game g = (Game) h[0]; BoardCanvas b = ((GamePanel) h[1]).board;
    for (int id : ids) {
      paint(b, (Boolean) v[2]);
      Point2D[] m = new Point2D[1]; boolean[] all = { true };
      SwingUtilities.invokeAndWait(() -> {
        for (Piece q : g.pieces()) if (!q.gone && q.hex != null && !b.hit.ids().contains(q.id)) all[0] = false;
        m[0] = b.hit.middle(Math.abs(id));
      });
      check(tag + "every unit and Leader recorded as drawn", all[0]);
      int pid = Math.abs(id);
      if (id == ids[0] && !lone) sizes(tag, g, b, zoom);
      Point pt;
      if (id < 0) { pt = gap(g, b, pid); if (pt == null) { gapless.add(tag); continue; } gaps++; }
      else { check(tag + "piece " + id + " shows", m[0] != null); if (m[0] == null) continue; pt = new Point((int) Math.round(m[0].getX()), (int) Math.round(m[0].getY())); }
      int at = b.hit.at(pt.x, pt.y);
      check(tag + "the " + (id < 0 ? "gap where Leader " + pid + " shows" : "middle of piece " + id) + " means it (got " + at + ")", at == pid);
      final Point fpt = pt; final long t = when += 5000;
      SwingUtilities.invokeAndWait(() -> { Hex hx = b.hexAt(fpt); b.click(hx, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, t, 0, fpt.x, fpt.y, 1, false, MouseEvent.BUTTON1)); });
      Thread.sleep(ccue.ui.OrderedClick.WAIT_MS + 150); SwingUtilities.invokeAndWait(() -> { });
    }
    Set<Integer> out = new TreeSet<>();
    for (Piece q : g.pieces()) if (q.detached) out.add(-q.id); else if (q.ordered) out.add(q.id);
    return out;
  }
  /** A click on an ordered unit while orders remain: the order goes after the double-click time, the note says so; a
   *  double-click (the second click inside the wait) keeps the order. */
  static void takeBack() throws Exception {
    Object[] v = VIEWS[0];
    Object[] h = new Object[2];
    SwingUtilities.invokeAndWait(() -> { Game g = played(seed, section, false); h[0] = g; h[1] = panel(v, 1, g, unit); });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; BoardCanvas b = p.board;
    Runnable press = () -> { };
    for (int round = 0; round < 2; round++) {
      paint(b, false);
      Point2D m = b.hit.middle(unit); Point pt = new Point((int) m.getX(), (int) m.getY());
      long t = when += 5000;
      SwingUtilities.invokeAndWait(() -> b.click(b.hexAt(pt), new MouseEvent(b, MouseEvent.MOUSE_CLICKED, t, 0, pt.x, pt.y, 1, false, MouseEvent.BUTTON1)));
      if (round == 0) check("takeBack: the first click orders the unit", g.piece(unit).ordered);
      else {
        check("takeBack: the click on the ordered unit waits (order still there, the press shown)", g.piece(unit).ordered && b.orderWait.waiting());
        Thread.sleep(ccue.ui.OrderedClick.WAIT_MS + 200); SwingUtilities.invokeAndWait(() -> { });
        check("takeBack: after the double-click time the order is taken back", !g.piece(unit).ordered && g.decision().kind == Kind.ORDER);
        check("takeBack: the note says so: " + p.flashText, I18n.t("ui.order.takenBack", I18n.piece(g, g.piece(unit))).equals(p.flashText));
      }
      Thread.sleep(50);
    }
    // order it again, then a double-click: the order stays
    paint(b, false);
    Point2D m = b.hit.middle(unit); Point pt = new Point((int) m.getX(), (int) m.getY());
    long t0 = when += 5000;
    SwingUtilities.invokeAndWait(() -> b.click(b.hexAt(pt), new MouseEvent(b, MouseEvent.MOUSE_CLICKED, t0, 0, pt.x, pt.y, 1, false, MouseEvent.BUTTON1)));
    check("takeBack: ordered again", g.piece(unit).ordered);
    long t1 = when += 5000;
    SwingUtilities.invokeAndWait(() -> {
      b.click(b.hexAt(pt), new MouseEvent(b, MouseEvent.MOUSE_CLICKED, t1, 0, pt.x, pt.y, 1, false, MouseEvent.BUTTON1));
      b.click(b.hexAt(pt), new MouseEvent(b, MouseEvent.MOUSE_CLICKED, t1 + 150, 0, pt.x, pt.y, 2, false, MouseEvent.BUTTON1));
    });
    Thread.sleep(ccue.ui.OrderedClick.WAIT_MS + 200); SwingUtilities.invokeAndWait(() -> { });
    check("takeBack: a double-click keeps the order (" + g.decision().kind + ")", g.piece(unit).ordered);
  }
  static void paint(BoardCanvas b, boolean tilt) throws Exception {
    BufferedImage im = new BufferedImage(Math.max(1, b.getWidth()), Math.max(1, b.getHeight()), BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); });
    if (tilt) for (int q = 0; q < 60; q++) { Thread.sleep(20); SwingUtilities.invokeAndWait(() -> { }); }
    SwingUtilities.invokeAndWait(() -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); });
  }
}
