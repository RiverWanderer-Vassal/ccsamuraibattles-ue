// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
import VASSAL.build.GameModule;
import ccsbue.vassal.CCSBUEModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** The hand in its own window by default (core v0.248.0; Mark, 2 Jan 2027): on a fresh computer the window is closed
 *  before the game, opens by itself once the cards are dealt, is sized for the scenario's hand (Command cards across its
 *  full width) and the board keeps the strip's room throughout. Shoots the whole screen.
 *    xvfb-run -s "-screen 0 WxHx24" java -Duser.home=<fresh home> -cp <VASSAL lib>/*:build/harness:build/mod HandFitShots <vmod> <out dir> <scenario> <W> <H> */
public class HandFitShots extends CCSBHarness {
  public static void main(String[] a) throws Exception {
    System.setProperty("ccsbue.testReports", "off");
    String vmod = a[0], out = a[1], scen = a[2]; int W = Integer.parseInt(a[3]), H = Integer.parseInt(a[4]); new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/handfit-" + scen + "-" + W + ".log"), true, "UTF-8");
    HandWindowCheck.answerDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule(); CCSBUEModule m = CCSBUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setBounds(0, 0, W, H); });
    Thread.sleep(1500);
    boolean ok = true;
    try {
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true); s.invoke(m, scen, new TreeSet<String>()); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(1500);
      SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setBounds(0, 0, W, H); f.validate(); });   // after the module's own launch fit
      Thread.sleep(1500);
      java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
      ccsbue.ui.GamePanel gp = (ccsbue.ui.GamePanel) pf.get(m);
      java.lang.reflect.Field bf = ccsbue.ui.GamePanel.class.getDeclaredField("board"); bf.setAccessible(true);
      JComponent board = (JComponent) bf.get(gp);
      int[] boardBefore = { board.getWidth(), board.getHeight() };
      boolean before = gp.handWin != null;
      log.println("SET OUT: hand window " + (before ? "OPEN" : "closed") + ", board " + boardBefore[0] + "x" + boardBefore[1]);
      ok &= !before;
      shoot(out + "/handfit-" + scen + "-" + W + "-setout.png");
      SwingUtilities.invokeAndWait(() -> m.startGame()); Thread.sleep(800);
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
      for (int i = 0; i < 40 && gp.handWin == null; i++) Thread.sleep(250);
      Thread.sleep(2500);   // the window fitted to its frame
      boolean open = gp.handWin != null;
      Rectangle wb = open ? gp.handWin.getBounds() : null;
      ccue.engine.Side s = m.game().active();
      log.println("DEALT: hand window " + (open ? "OPEN " + wb : "closed") + ", " + s + " holds " + m.game().hand(s).size() + " (scenario " + m.game().scenario.cards.get(s) + "), board " + board.getWidth() + "x" + board.getHeight());
      log.println("HANDFIT " + scen + " " + W + "x" + H + " cards " + m.game().scenario.cards.get(s) + " window " + (wb == null ? "-" : wb.width + "x" + wb.height));
      ok &= open && board.getWidth() == boardBefore[0];   // (its height follows the prompt: the tour's two lines, the game's one)
      shoot(out + "/handfit-" + scen + "-" + W + "-dealt.png");
    } catch (Throwable t) { t.printStackTrace(log); ok = false; }
    log.println(ok ? "ALL OK" : "FAILED");
    System.exit(0);
  }
  static void shoot(String path) throws Exception {
    BufferedImage im = new Robot().createScreenCapture(new Rectangle(Toolkit.getDefaultToolkit().getScreenSize()));
    ImageIO.write(im, "png", new File(path));
  }
}
