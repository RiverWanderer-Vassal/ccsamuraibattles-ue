// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
import VASSAL.build.GameModule;
import ccsbue.vassal.CCSBUEModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** The hand in a window of its own (core HandWindow, v0.180.0): its title names whose hand it is ("Uesugi hand") and a band
 *  of that army's colour runs inside its edge; then the strip's Reset and ◀ Back (core BackReset) in the opening ORDER step.
 *    xvfb-run java -cp <VASSAL lib>/*:build/harness:build/mod HandWindowCheck <vmod> <out dir> */
public class HandWindowCheck extends CCSBHarness {
  /** As CCSBHarness.killDialogs, but the module's own kept windows (the hand window) stay open. */
  static void answerDialogs() {
    Thread t = new Thread(() -> { while (true) { try { Thread.sleep(300);
      for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible() && !Boolean.TRUE.equals(((JDialog) w).getRootPane().getClientProperty("ccsbue.keep")) && !Boolean.TRUE.equals(((JDialog) w).getRootPane().getClientProperty("ccue.keep"))) {
        JDialog d = (JDialog) w; java.util.List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs); JButton pick = null;
        for (JButton b : bs) if (String.valueOf(b.getText()).matches("(?i)ok|finish|yes|close|continue")) { pick = b; break; }
        final JButton p = pick; SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); }); Thread.sleep(500);
      } } catch (Throwable e) { } } });
    t.setDaemon(true); t.start();
  }
  public static void main(String[] a) throws Exception {
    System.setProperty("ccsbue.testReports", "off");
    String vmod = a[0], out = a[1]; new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/handwindow.log"), true, "UTF-8");
    answerDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule(); CCSBUEModule m = CCSBUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(1440, 810); f.setLocation(0, 0); });
    idle(); Thread.sleep(1500); idle();
    boolean ok = false;
    try {
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true); s.invoke(m, "G15", new TreeSet<String>()); } catch (Exception e) { e.printStackTrace(log); } });
      idle(); Thread.sleep(800);
      SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); Thread.sleep(800);
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
      idle();
      java.lang.reflect.Field prf = ccsbue.ui.GamePanel.class.getDeclaredField("prompt"); prf.setAccessible(true);
      java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
      ccsbue.ui.GamePanel gp = (ccsbue.ui.GamePanel) pf.get(m);
      // play the card so the strip is in ORDER, then order one unit: Reset and Back come alive
      ccsbue.engine.RandomPlayer rp = new ccsbue.engine.RandomPlayer(new Random(3));
      for (int i = 0; i < 200 && (m.game().decision() == null || m.game().decision().kind != ccsbue.engine.Decision.Kind.ORDER); i++)
        SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } });
      SwingUtilities.invokeAndWait(() -> { ccsbue.engine.Decision d = m.game().decision(); if (d != null && !d.pieces.isEmpty()) m.act(new ccsbue.engine.Action(ccsbue.engine.Action.Type.ORDER, String.valueOf(d.pieces.get(0)))); gp.refresh(); });
      idle(); Thread.sleep(600); idle();
      final java.lang.reflect.Field prf0 = prf;
      java.util.List<JButton> bs = new ArrayList<>(); buttons(gm.getPlayerWindow().getContentPane(), bs);
      StringBuilder strip = new StringBuilder(); boolean reset = false, back = false;
      for (JButton b : bs) if (b.isShowing()) { String t = String.valueOf(ccue.ui.PromptKit.text(b)); if (t.equals("Reset") && SwingUtilities.isDescendingFrom(b, (Component) prf.get(gp))) { reset = true; strip.append("[Reset").append(b.isEnabled() ? "" : " greyed").append(']'); }
        if (t.startsWith("\u25c0 Back")) { back = true; strip.append("[Back").append(b.isEnabled() ? "" : " greyed").append(']'); } }
      log.println("STRIP " + strip + " in " + m.game().decision().kind);
      snap(gm, out + "/hw_strip.png");
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method dh = ccsbue.ui.GamePanel.class.getDeclaredMethod("detachHand"); dh.setAccessible(true); dh.invoke(gp); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(1200);   // no idle(): it closes stray dialogs, this window among them
      RootPaneContainer w = (RootPaneContainer) gp.handWin; String title = gp.handWin == null ? null : gp.handWin instanceof Frame ? ((Frame) gp.handWin).getTitle() : ((Dialog) gp.handWin).getTitle();
      if (w != null) SwingUtilities.invokeAndWait(() -> { Container cp = w.getContentPane(); if (cp.getComponentCount() > 0) { JComponent hc = (JComponent) cp.getComponent(0); hc.paintImmediately(hc.getVisibleRect()); } });
      title = gp.handWin == null ? null : gp.handWin instanceof Frame ? ((Frame) gp.handWin).getTitle() : ((Dialog) gp.handWin).getTitle();
      Object border = w == null ? null : ((JComponent) w.getContentPane()).getBorder();
      if (w != null) { BufferedImage im = new BufferedImage(gp.handWin.getWidth(), gp.handWin.getHeight(), BufferedImage.TYPE_INT_RGB); SwingUtilities.invokeAndWait(() -> { Graphics2D g2 = im.createGraphics(); w.getRootPane().paint(g2); g2.dispose(); }); ImageIO.write(im, "png", new File(out + "/hw_window.png")); }
      log.println("HANDWINDOW title " + title + " band " + (border != null));
      ok = title != null && title.endsWith(" hand") && border != null && reset && back;
      // docking back (core HandDock, v0.218.0): a plain drag to the top edge never docks; with Shift held it does
      final Point[] top = new Point[1];
      SwingUtilities.invokeAndWait(() -> { Point o = gp.getLocationOnScreen(); top[0] = new Point(o.x + 200, o.y + 2); gp.handWin.setLocation(top[0]); });
      Thread.sleep(2000);
      boolean plainStays = gp.handWin != null;
      java.lang.reflect.Method ss = ccue.ui.HandDock.class.getDeclaredMethod("setShift", boolean.class); ss.setAccessible(true); ss.invoke(null, true);
      SwingUtilities.invokeAndWait(() -> { if (gp.handWin != null) gp.handWin.setLocation(top[0].x + 30, top[0].y); });
      Thread.sleep(300); snap(gm, out + "/hw_dockzone.png");
      for (int i = 0; i < 20 && gp.handWin != null; i++) Thread.sleep(200);
      boolean shiftDocks = gp.handWin == null; ss.invoke(null, false);
      log.println("HANDDOCK plain drag stays " + plainStays + ", Shift drag docks " + shiftDocks + " (layout " + ccsbue.ui.ViewOptions.handLayout() + ")");
      snap(gm, out + "/hw_docked.png");
      ok &= plainStays && shiftDocks;
      // core v0.225.0: the Online button on the toolbar, Vassal's Retire hidden once a battle is on
      boolean[] tb = new boolean[2];
      SwingUtilities.invokeAndWait(() -> {
        String tip = ccsbue.ui.I18n.t("ui.online.buttonTip");
        for (java.awt.Component c : gm.getToolBar().getComponents()) if (c instanceof javax.swing.AbstractButton && c.isVisible()) {
          String t = ((javax.swing.AbstractButton) c).getToolTipText(); String x = ((javax.swing.AbstractButton) c).getText();
          if (t != null && t.contains(tip.substring(0, 20))) tb[0] = true;
          if ((x != null && x.toLowerCase().contains("retire")) || (t != null && t.toLowerCase().contains("retire"))) tb[1] = true;
        }
      });
      log.println("TOOLBAR online button " + tb[0] + ", Retire shown " + tb[1]);
      ok &= tb[0] && !tb[1];
    } catch (Throwable t) { t.printStackTrace(log); }
    log.println(ok ? "RESULT OK handwindow" : "RESULT FAIL handwindow");
    Runtime.getRuntime().halt(0);
  }
}
