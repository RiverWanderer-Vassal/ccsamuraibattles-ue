// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.Side;
import ccsbue.engine.*;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Decision.Kind;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Plays a scenario through the interface's own input handlers only: clicks on the battlefield (pieces, hexes, the
 * leader's block) and on the prompt bar's buttons, choosing at random among what the decision offers. Every rejected
 * click (a flash in the prompt bar) is counted; the game must keep moving.
 *   java -Djava.awt.headless=true -Dccsbue.art=art -cp build/mod:build/harness ccsbue.ui.ClickPlay [code] [steps] [seed]
 */
public final class ClickPlay {
  static int flashes, clicks, menus;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    String code = a.length > 0 ? a[0] : "G01"; int steps = a.length > 1 ? Integer.parseInt(a[1]) : 400; long seed = a.length > 2 ? Long.parseLong(a[2]) : 5;
    Exception[] err = new Exception[1];
    SwingUtilities.invokeAndWait(() -> { try { run(code, steps, seed); } catch (Exception e) { err[0] = e; } });
    if (err[0] != null) { err[0].printStackTrace(); System.exit(1); }
    System.exit(0);
  }
  static void run(String code, int steps, long seed) {
    Game g0 = new Game(Scenario.parse(Scenarios.text(code)), new Random(seed));
    Standalone s = new Standalone(g0); GamePanel p = s.panel = new GamePanel(s);
    p.setSize(1440, 810); Standalone.layout(p);
    Random r = new Random(seed);
    BoardCanvas.testMenus = m -> {   // a battlefield menu (move-or-select…): pick one of its items at random
      menus++; java.util.List<JMenuItem> it = new java.util.ArrayList<>();
      for (Component c : m.getComponents()) if (c instanceof JMenuItem && ((JMenuItem) c).isEnabled()) it.add((JMenuItem) c);
      if (!it.isEmpty()) it.get(r.nextInt(it.size())).doClick();
    };
    button(p, I18n.t("ui.panel.startGame"));
    Map<Kind, Integer> kinds = new EnumMap<>(Kind.class);
    int stuck = 0, lastHist = -1;
    for (int i = 0; i < steps && s.game.phase() != Game.Phase.OVER; i++) {
      Game g = s.game; Decision d = g.decision();
      kinds.merge(d.kind, 1, Integer::sum);
      p.flashText = null; p.forcedText = null;   // a passing "no choice" notice would hide the buttons for a moment
      step(p, g, d, r);
      if (p.flashText != null) { flashes++; System.out.println("FLASH " + d.kind + ": " + p.flashText); }
      if (s.game.historySize() == lastHist) { if (++stuck > 40) { System.out.println("STUCK at " + s.game.decision()); break; } } else { stuck = 0; lastHist = s.game.historySize(); }
    }
    Game g = s.game;
    // the history replays to the same game
    boolean same = Game.replay(g.scenario, g.encodedHistory()).encodedHistory().equals(g.encodedHistory());
    System.out.println("CLICKS " + clicks + " (retreats by end hex " + planClicks + ") cards picked " + cards + " passed " + passed + " covered " + covered + " menus " + menus + " actions " + g.historySize() + " turn " + g.turnLabel() + " banners " + g.banners(Side.TOP) + "-" + g.banners(Side.BOTTOM)
      + " phase " + g.phase() + " rejected " + flashes + " replay " + same + " decisions " + kinds);
    if (stuck > 40 || !same || cards == 0) throw new IllegalStateException(stuck > 40 ? "stuck" : !same ? "the history does not replay" : "no card was ever picked");
    System.out.println("ALL OK");
  }

  static void step(GamePanel p, Game g, Decision d, Random r) {
    BoardCanvas b = p.board;
    if (d.kind == Kind.DRAGON || d.kind == Kind.DRAGON_DISCARD || d.kind == Kind.PREROLL || d.kind == Kind.RESPOND) {   // no card that could answer: the panel passes it at once by itself
      p.refreshPrompt(); boolean any = false; for (Component c : p.fixed.getComponents()) any |= c instanceof JButton;
      if (!any) { passed++; if (d.kind == Kind.RESPOND) p.declineReaction(d); else p.act(d.kind == Kind.PREROLL ? new ccsbue.engine.Action(ccsbue.engine.Action.Type.RESPOND, "ROLL") : new ccsbue.engine.Action(ccsbue.engine.Action.Type.DECLINE)); return; }
    }
    switch (d.kind) {
      case PLAY_CARD: { Card c = d.cards.get(r.nextInt(d.cards.size())); p.selectedCard = c; p.refresh(); button(p, I18n.t("ui.panel.playCard", I18n.card(c))); return; }
      case ORDER: {
        if (d.pieces.isEmpty() || r.nextInt(5) == 0) { button(p, I18n.t("ui.panel.doneOrdering", "").replaceAll("\\(.*", "")); return; }
        clickPiece(b, g, g.piece(d.pieces.get(r.nextInt(d.pieces.size())))); return;
      }
      case MOVE: {
        if (d.pieces.isEmpty() || r.nextInt(5) == 0) { button(p, I18n.t("ui.panel.finishMovement")); return; }
        Piece pc = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
        List<Hex> ds = new ArrayList<>(g.destinations(pc).keySet());
        if (ds.isEmpty()) { button(p, I18n.t("ui.panel.finishMovement")); return; }
        b.selected = null; clickPiece(b, g, pc);
        if (b.selected == null) return;
        clickHex(b, ds.get(r.nextInt(ds.size()))); return;
      }
      case COMBAT: {
        List<Piece> must = new ArrayList<>();
        if (must.isEmpty() && (d.pieces.isEmpty() || r.nextInt(8) == 0)) { button(p, I18n.t("ui.panel.finishCombat")); return; }
        Piece pc = must.isEmpty() ? g.piece(d.pieces.get(r.nextInt(d.pieces.size()))) : must.get(0);
        List<Hex> ts = g.targets(pc);
        b.selected = null; clickPiece(b, g, pc);
        clickHex(b, ts.get(r.nextInt(ts.size()))); return;
      }
      case RESPOND: { String o = d.options.get(r.nextInt(d.options.size())); if (GamePanel.isCardOption(o)) card(p, I18n.text().option(o)); else button(p, GamePanel.respondLabel(o)); return; }
      case IGNORE_FLAGS: if (r.nextBoolean() && planClick(p, b, r)) return; { int n = r.nextInt(d.max + 1); button(p, n == 0 ? I18n.t("ui.panel.retreatInFull") : I18n.t("ui.panel.ignoreFlags", n)); return; }
      case RETREAT: if (r.nextBoolean() && planClick(p, b, r)) return; clickHex(b, d.hexes.get(r.nextInt(d.hexes.size()))); return;
      case LEADER_RETREAT: if (d.options.contains("SEPPUKU") && (d.hexes.isEmpty() || r.nextInt(6) == 0)) { button(p, I18n.text().option("SEPPUKU")); return; } if (d.options.contains("OFF") && (d.hexes.isEmpty() || r.nextInt(4) == 0)) button(p, I18n.t("ui.panel.retreatOff")); else clickHex(b, d.hexes.get(r.nextInt(d.hexes.size()))); return;
      case ADVANCE: if (r.nextInt(4) == 0) button(p, I18n.t("ui.panel.stay")); else clickHex(b, d.hexes.get(r.nextInt(d.hexes.size()))); return;
      case BONUS_ATTACK: if (r.nextInt(4) == 0) button(p, I18n.t("ui.panel.noBonusAttack")); else clickHex(b, d.hexes.get(r.nextInt(d.hexes.size()))); return;
      case LEADER_CHECK: if (r.nextBoolean()) button(p, I18n.t("ui.panel.rollLeaderCheck")); else clickHex(b, g.piece(d.subject).hex); return;
      case SELECT_PIECE: if (d.pieces.isEmpty() || (d.canDecline && r.nextInt(5) == 0)) button(p, I18n.t("ui.panel.done")); else clickPiece(b, g, g.piece(d.pieces.get(r.nextInt(d.pieces.size())))); return;
      case SELECT_HEX: clickHex(b, d.hexes.get(r.nextInt(d.hexes.size()))); return;
      case CHOOSE: if (ccsbue.engine.RetreatPlan.applies(d) && r.nextBoolean() && planClick(p, b, r)) return;
      case END_CHOICE: { String o = d.options.get(r.nextInt(d.options.size())); button(p, I18n.text().option(o)); return; }
      case PREROLL: { String o = r.nextInt(3) == 0 ? d.options.get(r.nextInt(d.options.size())) : "ROLL"; if (!d.options.contains(o)) o = d.options.get(0); if (GamePanel.isCardOption(o)) { card(p, I18n.text().option(o)); return; } button(p, o.equals("ROLL") ? "Roll " : I18n.text().option(o)); return; }
      case DRAGON: case DRAGON_DISCARD: {
        boolean dr = d.kind == Kind.DRAGON;
        if (GamePanel.endWithDiscard(g, d) && r.nextInt(3) > 0) { button(p, I18n.text().option(r.nextBoolean() ? "DRAGON" : "HONOR")); return; }   // the draw in the same prompt (Mark, 2 Jan 2027)
        if (!GamePanel.endWithDiscard(g, d) && (d.options.isEmpty() || r.nextInt(3) > 0)) { button(p, I18n.t(dr ? "ui.panel.noDragon" : "ui.panel.keepDragons")); return; }
        card(p, I18n.text().option(d.options.get(r.nextInt(d.options.size())))); return;
      }
      case CHOOSE_CARD: p.act(new ccsbue.engine.Action(ccsbue.engine.Action.Type.CHOOSE_CARD, d.cards.get(r.nextInt(d.cards.size())).name())); clicks++; return;   // (picked in the card picture window)
      default: throw new IllegalStateException("ClickPlay cannot handle " + d.kind);
    }
  }
  /** Point-and-click retreats: a click on one of the lit end hexes (the whole retreat at once). */
  static int planClicks;
  static boolean planClick(GamePanel p, BoardCanvas b, Random r) {
    BoardCanvas.planSync = true; p.refresh(); b.planRetreat(p.c.game().decision());
    List<Hex> ends = new ArrayList<>(b.retreatEnds.keySet());
    if (ends.isEmpty()) return false;
    planClicks++; clickHex(b, ends.get(r.nextInt(ends.size()))); return true;
  }
  /** A click on a piece: an attached leader on its own block, otherwise the hex centre. */
  static void clickPiece(BoardCanvas b, Game g, Piece pc) {
    if (pc.hex == null) { GamePanel p = (GamePanel) javax.swing.SwingUtilities.getAncestorOfClass(GamePanel.class, b); button(p, g.decision().kind == Decision.Kind.ORDER ? I18n.t("ui.panel.callReserve", pc.reserve) : I18n.t("ui.panel.enter", I18n.piece(g, pc))); return; }
    Point2D at = b.centre(pc.hex);
    if (pc.isLeader() && g.unitAt(pc.hex) != null) { at = b.leaderSpot(at, g.unitAt(pc.hex)); at = new Point2D.Double(at.getX(), at.getY() - 12); }   // the leader block's visible top
    click(b, at, pc.hex);
  }
  static int covered, passed, cards;
  static void clickHex(BoardCanvas b, Hex h) { click(b, b.centre(h), h); }
  static void click(BoardCanvas b, Point2D boardPt, Hex expect) {
    b.layoutView();
    int x = (int) Math.round(b.ox + boardPt.getX() * b.scale), y = (int) Math.round(b.oy + boardPt.getY() * b.scale);
    Hex h = b.hexAt(new Point(x, y));
    if (!expect.equals(h)) { covered++; h = expect; }   // a neighbour's piece is drawn over the spot: counted, and the hex is clicked
    clicks++;
    b.click(h, new MouseEvent(b, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, x, y, 1, false, MouseEvent.BUTTON1));
  }
  /** A card picked from the prompt's one card button (core CardPick). */
  static void card(GamePanel p, String name) {
    p.refreshPrompt();
    for (Component c : p.fixed.getComponents()) if (c instanceof JButton && c.isEnabled()) { List<String> n = ccue.ui.CardPick.names((JButton) c); if (n != null && n.contains(name)) { clicks++; cards++; ccue.ui.CardPick.choose((JButton) c, n.indexOf(name)); return; } }
    throw new IllegalStateException("no card '" + name + "' on offer");
  }
  /** Click the prompt bar's button whose text starts with this. */
  static void button(GamePanel p, String text) {
    p.refreshPrompt();
    for (Component c : p.fixed.getComponents()) if (c instanceof JButton && c.isEnabled() && ccue.ui.PromptKit.text((JButton) c).startsWith(text.trim())) { clicks++; ((JButton) c).doClick(); return; }
    StringBuilder sb = new StringBuilder(); for (Component c : p.fixed.getComponents()) if (c instanceof JButton) sb.append('[').append(ccue.ui.PromptKit.text((JButton) c)).append(']');
    throw new IllegalStateException("no button '" + text + "' in " + sb);
  }
}
