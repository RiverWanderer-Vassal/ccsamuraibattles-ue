// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccsbue.engine.Decision.Kind;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * A click on an ordered unit picks it up and never takes its order back (core v0.250.0, OrderedClick.judge; Mark, 2 Jan
 * 2027, all five games). On the real battlefield, through the board's own click handler: with orders left, a unit is
 * ordered by a click, then clicked again: its order stays, ordering ends (not a take-back), the unit is picked up to move
 * and the note counts the orders left. Back gives the orders back (the unit still ordered, the ordering phase again).
 * Right-click offers "Take back the order", which does. The second click of a double-click on the picked-up unit does
 * not end movement. Prints ALL OK.
 *   java -Djava.awt.headless=true -Dccsbue.art=art -cp <classes> ccsbue.ui.OrderedClickCheck
 */
public final class OrderedClickCheck {
  static int fails, cases;
  static void check(boolean ok, String what) { if (ok) System.out.println("ok    " + what); else { fails++; System.out.println("FAIL  " + what); } }

  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    Exception[] err = new Exception[1];
    SwingUtilities.invokeAndWait(() -> { try { run(); } catch (Exception e) { err[0] = e; } });
    if (err[0] != null) { err[0].printStackTrace(); fails++; }
    if (cases == 0) { System.out.println("FAIL  no turn with two orders to give was found"); fails++; }
    System.out.println(fails == 0 ? "ALL OK" : "FAILURES " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void run() throws Exception {
    for (long seed = 1; seed <= 40 && cases < 3; seed++) {
      Game g0 = new Game(Scenario.parse(Scenarios.text("G01")), new Random(seed));
      Standalone s = new Standalone(g0); GamePanel p = s.panel = new GamePanel(s);
      p.setSize(1440, 810); Standalone.layout(p);
      ClickPlay.button(p, I18n.t("ui.panel.startGame"));
      Decision d = s.game.decision();
      if (d.kind != Kind.PLAY_CARD) { System.out.println("seed " + seed + ": " + d.kind); continue; }
      // a Section card that gives two or more orders
      Card pick = null;
      for (Card c : d.cards) if (c.group == Card.Group.SECTION && c.orders(Board.Flank.LEFT) + c.orders(Board.Flank.CENTER) + c.orders(Board.Flank.RIGHT) >= 2) { pick = c; break; }
      if (pick == null) continue;
      p.selectedCard = pick; p.refresh(); ClickPlay.button(p, I18n.t("ui.panel.playCard", I18n.card(pick)));
      d = s.game.decision();
      for (int k = 0; k < 4 && d.kind == Kind.DRAGON; k++) { ClickPlay.button(p, I18n.t("ui.panel.noDragon")); d = s.game.decision(); }   // no Dragon card now
      if (d.kind != Kind.ORDER || d.max < 2) { System.out.println("seed " + seed + ": " + d.kind + " max " + d.max); continue; }
      Piece u = null;
      for (int id : d.pieces) { Piece q = s.game.piece(id); if (!q.isLeader() && q.hex != null && s.game.leaderAt(q.hex) == null) { u = q; break; } }
      if (u == null) { System.out.println("seed " + seed + ": no unit in " + d.pieces); continue; }
      cases++;
      String who = "seed " + seed + " " + pick + ": ";
      ClickPlay.clickPiece(p.board, s.game, u);
      check(s.game.piece(u.id).ordered && s.game.phase() == Game.Phase.ORDER, who + "the first click orders the unit, ordering goes on");
      int hist = s.game.historySize();
      p.flashText = null;
      ClickPlay.clickPiece(p.board, s.game, s.game.piece(u.id));
      List<String> h = s.game.encodedHistory();
      String last = h.get(h.size() - 1);
      check(s.game.piece(u.id).ordered, who + "the second click leaves the order");
      check(!last.startsWith("UNORDER"), who + "no take-back was sent (" + last + ")");
      check(s.game.phase() == Game.Phase.MOVE && s.game.historySize() == hist + 1 && last.startsWith("ORDERS_DONE"), who + "ordering ended, nothing else (" + s.game.phase() + ")");
      check(Objects.equals(p.board.selected, u.id), who + "the unit is picked up to move");
      check(p.flashText != null && p.flashText.equals(I18n.t("ui.order.pickedUp", d.max - 1)), who + "the note counts the orders left: " + p.flashText);
      // the second click of a double-click on it: still picked up, movement goes on
      Point2D at = p.board.centre(u.hex); p.board.layoutView();
      int x = (int) Math.round(p.board.ox + at.getX() * p.board.scale), y = (int) Math.round(p.board.oy + at.getY() * p.board.scale);
      p.board.click(u.hex, new MouseEvent(p.board, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, x, y, 2, false, MouseEvent.BUTTON1));
      check(s.game.phase() == Game.Phase.MOVE && Objects.equals(p.board.selected, u.id) && s.game.historySize() == hist + 1, who + "a double-click's second click does not end movement");
      // Back gives the orders back
      s.requestUndo();
      check(s.game.phase() == Game.Phase.ORDER && s.game.piece(u.id).ordered && s.game.historySize() == hist, who + "Back undoes the end of ordering, the unit keeps its order");
      // right-click: Take back the order
      List<JMenuItem> items = new ArrayList<>();
      BoardCanvas.testMenus = m -> { for (Component c : m.getComponents()) if (c instanceof JMenuItem) items.add((JMenuItem) c); };
      p.board.contextMenu(new MouseEvent(p.board, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, x, y, 1, true, MouseEvent.BUTTON3), u.hex);
      BoardCanvas.testMenus = null;
      JMenuItem tb = null; for (JMenuItem it : items) if (it.getText().startsWith(I18n.t("ui.order.takeBack"))) tb = it;
      check(tb != null, who + "right-click offers \"" + I18n.t("ui.order.takeBack") + "\"");
      if (tb != null) { tb.doClick(); check(!s.game.piece(u.id).ordered && s.game.phase() == Game.Phase.ORDER, who + "and it takes the order back"); }
    }
  }
}
