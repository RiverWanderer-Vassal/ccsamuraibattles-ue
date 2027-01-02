// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccue.ui.CardPick;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** No button per card (core CardPick, v0.260.0; Mark, 2 Jan 2027), in the real game window with a real mouse: at the
 *  end-of-turn Dragon card discard the prompt has one card button, its list names every card held, a pick discards it; a
 *  click on a marked Dragon card in the hand, docked and in its own window, opens its menu and discards nothing until the
 *  way is clicked; with one card its button names it and the card shows whole; the draw choices work from the same prompt.
 *    xvfb-run -s "-screen 0 1440x900x24" java -Dccsbue.art=art -cp "build/mod:$V/*:build/harness" ccsbue.ui.CardPickCheck [outDir] */
public final class CardPickCheck {
  static int fails, checks; static Robot robot; static String out;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok    " : "FAIL  ") + what); }
  static void settle(int ms) throws Exception { Thread.sleep(ms); SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(60); }
  static void click(Rectangle r) throws Exception { robot.mouseMove(r.x + r.width / 2, r.y + r.height / 3); settle(80); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); settle(350); }
  static void key(int k) throws Exception { robot.keyPress(k); robot.keyRelease(k); settle(250); }
  static Rectangle on(Component c) { return new Rectangle(c.getLocationOnScreen(), c.getSize()); }
  static void shot(String n) throws Exception { if (out != null) javax.imageio.ImageIO.write(robot.createScreenCapture(new Rectangle(0, 0, 1440, 875)), "png", new File(out, n + ".png")); }
  static GamePanel p; static Standalone s; static JFrame f;

  /** A game played on at random to the end-of-turn discard with this many Dragon cards to offer. */
  static void at(boolean window, int cards) throws Exception {
    java.util.prefs.Preferences.userRoot().node("ccsbue/handWindow").putBoolean("hand.detached", window);
    java.util.prefs.Preferences.userRoot().node("ccsbue/hand").put("layout", "BAND");
    SwingUtilities.invokeAndWait(() -> {
      if (f != null) { p.closeWindows(); f.dispose(); }
      Game g = new Game(Scenario.parse(Scenarios.text("G15")), new Random(7)); s = new Standalone(g); p = s.panel = new GamePanel(s); p.tourStep = -1; p.tourShown = true;
      g.start(); RandomPlayer rp = new RandomPlayer(new Random(7));
      for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER; i++) { Decision d = g.decision(); if (d != null && d.kind == Decision.Kind.DRAGON_DISCARD && d.options.size() == cards) break; try { g.apply(rp.choose(g)); } catch (IllegalArgumentException e) { } }
      f = new JFrame(); f.setUndecorated(true); f.setContentPane(p); f.setBounds(0, 0, 1440, 875); f.setVisible(true); p.refresh(); f.validate(); p.board.requestFocus();
    });
    settle(1500); SwingUtilities.invokeAndWait(() -> { p.refresh(); f.toFront(); p.board.setFocusable(true); p.board.requestFocus(); }); settle(300);
  }
  static List<JButton> cardButtons() { List<JButton> l = new ArrayList<>(); for (Component k : p.fixed.getComponents()) if (k instanceof JButton && CardPick.names((JButton) k) != null) l.add((JButton) k); return l; }
  static JButton named(String t) { for (Component k : p.fixed.getComponents()) if (k instanceof JButton && ccue.ui.PromptKit.text((JButton) k).equals(t)) return (JButton) k; return null; }
  static int held() { Decision d = s.game().decision(); return s.game().dragonHand(d.side).size(); }

  public static void main(String[] a) throws Exception {
    out = a.length > 0 ? a[0] : null; if (out != null) new File(out).mkdirs();
    robot = new Robot(); Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.ANIMATION, ViewOptions.Opt.MOVE_ANIM, ViewOptions.Opt.SOUND }) ViewOptions.setQuiet(o, false);
    for (boolean window : new boolean[] { false, true }) {
      String w = window ? "hand window: " : "docked: ";
      at(window, 3); int n = held(), steps = s.game().historySize();
      check(cardButtons().size() == 1 && CardPick.names(cardButtons().get(0)).size() == 3, w + "one card button for three Dragon cards: " + cardButtons().size());
      check(named(I18n.text().option("DRAGON")) != null && named(I18n.text().option("HONOR")) != null, w + "the draw is chosen in the same prompt");
      check(ccue.ui.PromptWrap.overlaps(p.prompt, p.promptText).isEmpty(), w + "the question is whole: " + ccue.ui.PromptWrap.overlaps(p.prompt, p.promptText));
      click(on(cardButtons().get(0))); check(CardPick.isOpen(), w + "its button opens the list"); shot((window ? "window" : "docked") + "-list");
      key(KeyEvent.VK_ESCAPE); check(!CardPick.isOpen(), w + "Escape closes the list"); check(!window || p.hand.isShowing(), w + "and leaves the hand window open");
      check(p.hand.isShowing() && !p.hand.drects.isEmpty(), w + "the hand shows its Dragon cards"); if (!p.hand.isShowing() || p.hand.drects.isEmpty()) continue;
      Rectangle r = new Rectangle(p.hand.drects.get(1)); Point q = p.hand.getLocationOnScreen(); r.translate(q.x, q.y);
      click(r); check(CardPick.isOpen() && held() == n && s.game().historySize() == steps, w + "a click on a Dragon card opens its menu and discards nothing"); shot((window ? "window" : "docked") + "-menu");
      key(KeyEvent.VK_ENTER); check(held() == n - 1 && !CardPick.isOpen(), w + "the way in the menu discards it");
      check(s.game().decision().kind == Decision.Kind.END_CHOICE, w + "then the draw is asked: " + s.game().decision().kind);
    }
    at(false, 1); int n = held();
    check(cardButtons().size() == 1 && ccue.ui.PromptKit.text(cardButtons().get(0)).contains(CardPick.names(cardButtons().get(0)).get(0)), "one card: the button names it");
    if (GamePanel.faceOf(s.game().decision().options.get(0)) == null) System.out.println("skip  one card shown whole: no card pictures in the art folder");
    else check(CardPick.singleShowing(), "one card: shown whole at once"); shot("single");
    ccue.engine.Side side = s.game().decision().side; int hf = s.game().honor(side); click(on(named(I18n.text().option("HONOR"))));
    check(s.game().honor(side) == hf + 2 && !CardPick.singleShowing(), "Take 2 Honor & Fortune from the same prompt: " + hf + " then " + s.game().honor(side));
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " of " + checks + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
}
