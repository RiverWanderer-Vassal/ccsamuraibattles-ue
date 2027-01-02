// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccue.engine.GameError;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Rendered check of the hand strip in every layout (core HandStrip; Mark, 1 Jan 2027: "do make the hand window / panel
 *  handling absolutely core for CCUE"; Napoleonics' harness/HandStripCheck): every card (Command and Dragon) and the
 *  detach button on the strip, the button present, at 1024x700, 1440x875 and 2560x1400, then the hand window at its
 *  opening size and at its smallest. Pictures to the folder given (optional).
 *    xvfb-run java -cp "build/mod:$V/*:build/harness" ccsbue.ui.HandStripCheck [outDir] */
public final class HandStripCheck {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static void shoot(Component c, String out, String tag) {
    if (out == null || c.getWidth() <= 0) return;
    BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); c.paintAll(gr); gr.dispose();
    try { javax.imageio.ImageIO.write(im, "png", new File(out, tag + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
  }
  static void strip(GamePanel.HandBar b, String tag, boolean wantButton) {
    check(tag + ": painted", b.strip != null);
    if (b.strip == null) return;
    check(tag + ": " + b.strip.problems(), b.strip.problems().isEmpty());
    if (wantButton) check(tag + ": the detach button", b.winR != null && new Rectangle(0, 0, b.getWidth(), b.getHeight()).contains(b.winR));
    Rectangle in = new Rectangle(0, 0, b.getWidth() + 8, b.getHeight());
    for (Rectangle r : b.rects) check(tag + ": Command card drawn off the strip " + r, in.contains(r));
    for (Rectangle r : b.drects) check(tag + ": Dragon card drawn off the strip " + r, in.contains(r));
    System.out.println(tag + ": " + b.strip.kind + " " + b.rects.size() + " Command + " + b.drects.size() + " Dragon cards, card " + b.strip.cw + "x" + b.strip.ch + ", button " + b.winR);
  }
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : null; if (out != null) new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    GamePanel.handPrefs().clear();
    String keep = ViewOptions.handLayout();
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text(System.getProperty("scen", "G15"))), new Random(7));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
      p.tourStep = -1; p.tourShown = true;
      JFrame f = new JFrame(); f.setContentPane(p); f.setBounds(0, 0, 1440, 875); f.setVisible(true);
      g.start(); p.refresh(); h[0] = s; h[1] = p; h[2] = f;
    });
    Standalone s = (Standalone) h[0]; GamePanel p = (GamePanel) h[1]; JFrame f = (JFrame) h[2];
    // core v0.248.0 (Mark, 2 Jan 2027): on a fresh computer the hand is in its own window, and the board has the strip's room
    // even before the cards are dealt; a player who docked it keeps the strip (the rest of this check)
    String[] first = new String[1]; SwingUtilities.invokeAndWait(() -> first[0] = p.handMode());
    check("fresh computer: the hand in its own window by default (" + first[0] + ")", "WINDOW".equals(first[0]));
    SwingUtilities.invokeAndWait(() -> { p.handWindow.dock("BAND"); });
    // play on until the side to play holds Dragon cards, so both groups show
    RandomPlayer rp = new RandomPlayer(new Random(3));
    SwingUtilities.invokeAndWait(() -> {
      Game g = s.game;
      for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d != null && d.kind == Decision.Kind.PLAY_CARD && g.dragonHand(d.side).size() >= 2) break;
        try { g.apply(rp.choose(g)); } catch (GameError e) { }
      }
      p.refresh();
    });
    for (Dimension size : new Dimension[] { new Dimension(1440, 875), new Dimension(1024, 700), new Dimension(2560, 1400) })
      for (String layout : ViewOptions.HAND_LAYOUTS) {
        if (layout.equals("AUTO")) continue;
        SwingUtilities.invokeAndWait(() -> { f.setSize(size); ViewOptions.setHandLayout(layout); p.placed = null; p.placeHands(); p.refresh(); f.validate(); });
        Thread.sleep(500);
        SwingUtilities.invokeAndWait(() -> {
          String tag = layout + "-" + size.width + "x" + size.height;
          p.hand.paintImmediately(0, 0, p.hand.getWidth(), p.hand.getHeight());
          shoot(f.getContentPane(), out, tag);
          System.out.println(tag + ": hand " + p.hand.getWidth() + "x" + p.hand.getHeight() + " horizontal " + p.hand.horizontal + " divider " + p.left.getDividerLocation() + " want " + p.handColumnWidth() + " pref " + GamePanel.handPrefs().getInt("column", -1));
          check(tag + ": the hand is on the screen", p.hand.isShowing());
          if (p.hand.isShowing()) strip(p.hand, tag, true);
        });
      }
    // the hand's own window: at its opening size, then at its smallest
    SwingUtilities.invokeAndWait(() -> { f.setSize(1440, 875); ViewOptions.setHandLayout("BAND"); p.placed = null; p.placeHands(); p.detachHand(); });
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> {
      Window w = p.handWindow.window();
      check("window open", w != null && p.handWin == w);
      check("window: the hand is in it", w != null && SwingUtilities.getWindowAncestor(p.hand) == w);
      p.hand.paintImmediately(0, 0, p.hand.getWidth(), p.hand.getHeight());
      strip(p.hand, "window-" + (w == null ? 0 : w.getWidth()) + "x" + (w == null ? 0 : w.getHeight()), false);
      check("window: no detach button in the window", p.hand.winR == null);
      check("window: its fit known", p.hand.need != null);
      String t = w instanceof Dialog ? ((Dialog) w).getTitle() : w instanceof Frame ? ((Frame) w).getTitle() : "";
      check("window: its title names whose hand it is (" + t + ")", t != null && t.endsWith("hand"));
      System.out.println("window title: " + t);
      if (w != null) shoot(w, out, "window");
      if (w != null) w.setSize(100, 60);   // smaller than it may be: kept at core's smallest
    });
    Thread.sleep(800);
    SwingUtilities.invokeAndWait(() -> {
      Window w = p.handWindow.window();
      check("window: kept at least 320x140 (" + (w == null ? "-" : w.getWidth() + "x" + w.getHeight()) + ")", w != null && w.getWidth() >= 320 && w.getHeight() >= 140);
      p.hand.paintImmediately(0, 0, p.hand.getWidth(), p.hand.getHeight());
      strip(p.hand, "window-smallest", false);
      if (w != null) shoot(w, out, "window-smallest");
      p.handWindow.dock("ROW");
    });
    Thread.sleep(600);
    SwingUtilities.invokeAndWait(() -> {
      check("docked: window gone", !p.handWindow.isOpen() && p.handWin == null);
      check("docked: layout ROW", "ROW".equals(ViewOptions.handLayout()));
      check("docked: the hand back on the screen", p.hand.isShowing() && SwingUtilities.getWindowAncestor(p.hand) == f);
      p.hand.paintImmediately(0, 0, p.hand.getWidth(), p.hand.getHeight());
      if (p.hand.isShowing()) strip(p.hand, "docked-ROW", true);
    });
    ViewOptions.setHandLayout(keep); GamePanel.handPrefs().clear();
    System.out.println(checks + " checks");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
