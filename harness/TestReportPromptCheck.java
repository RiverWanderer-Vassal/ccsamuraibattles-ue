// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
import VASSAL.build.GameModule;
import ccsbue.engine.*;
import ccsbue.engine.Action;
import ccsbue.vassal.CCSBUEModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The test-report prompt (Mark, 6 Dec 2026; core TestReportPrompt, v0.79.0): a game played to its end here offers
 * nothing at its end ("Wait for the close of the game or the module itself"), then the prompt at its close (a summary and
 * an email, Send, to a local report relay); a second game closed before its end, the prompt again (Not now), its
 * in-play marker written and removed.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -Dccue.reportRelay=http://127.0.0.1:8798 \
 *     -cp "build/mod:$V/*:build/h" TestReportPromptCheck <vmod> <out>
 */
public class TestReportPromptCheck {
  static PrintStream log;
  static final String TITLE = "Send a test report?";
  public static void main(String[] a) throws Exception {
    java.util.prefs.Preferences.userRoot().node("ccsbue/testReports").put("notice", "1");
    String vmod = a[0], out = a[1]; new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/testprompt.log"), true, "UTF-8"); CCSBHarness.log = log;
    closer();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCSBUEModule m = CCSBUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(1440, 860); f.setLocation(0, 0); });
    Thread.sleep(3000);

    play(gm, m, 4000, 42);
    log.println("CHECK over: " + (m.game().phase() == Game.Phase.OVER) + " after " + m.game().historySize() + " actions");
    log.println("CHECK no prompt at the game's end: " + (prompt(10) == null));
    SwingUtilities.invokeLater(() -> gm.getGameState().setup(false));
    JDialog ask = prompt(20);
    log.println("CHECK prompt at the finished game's close: " + (ask != null) + (ask == null ? "" : ", modal " + ask.isModal()));
    if (ask != null) {
      JDialog w = ask;
      SwingUtilities.invokeAndWait(() -> { find(w.getContentPane(), JTextArea.class).setText("A CCSB test summary:\nthe ninja behaved."); find(w.getContentPane(), JTextField.class).setText("tester@example.org"); });
      shot(w, out + "/prompt_over.png");
      click(w, "Send");
      for (int i = 0; i < 60 && w.isVisible(); i++) Thread.sleep(500);
      log.println("CHECK sent and closed: " + !w.isVisible());
    }
    Thread.sleep(2500);
    log.println("CHECK game closed " + (m.game() == null) + ", email remembered " + ccue.vassal.Feedback.rememberedEmail());

    play(gm, m, 12, 7);
    log.println("CHECK second game: " + m.game().historySize() + " actions, marker " + markerAnywhere());
    SwingUtilities.invokeLater(() -> gm.getGameState().setup(false));
    JDialog ask2 = prompt(20);
    log.println("CHECK prompt at the close before the end: " + (ask2 != null));
    if (ask2 != null) { shot(ask2, out + "/prompt_closed.png"); click(ask2, "Not now"); }
    Thread.sleep(2500);
    log.println("CHECK closed: " + (m.game() == null) + ", marker gone " + !markerAnywhere());
    Runtime.getRuntime().halt(0);
  }
  static boolean markerAnywhere() {
    List<File> all = new ArrayList<>(); walkFiles(new File(System.getProperty("user.home")), all, 0);
    for (File f : all) if (f.getName().equals(".test-report-pending.txt")) return true;
    return false;
  }
  static void walkFiles(File d, List<File> out, int depth) { File[] k = d.listFiles(); if (k == null || depth > 6) return; for (File f : k) { if (f.isDirectory()) walkFiles(f, out, depth + 1); else out.add(f); } }

  /** A new game of scenario 001, played by random choices for up to n actions or its end. */
  static void play(GameModule gm, CCSBUEModule m, int n, long seed) throws Exception {
    if (m.game() == null) SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
    Thread.sleep(2500); CCSBHarness.idle();
    SwingUtilities.invokeAndWait(() -> { try {
      java.lang.reflect.Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
      s.invoke(m, "G01", new TreeSet<String>()); } catch (Exception e) { e.printStackTrace(log); } });
    CCSBHarness.idle(); Thread.sleep(800);
    SwingUtilities.invokeAndWait(() -> m.startGame());
    CCSBHarness.idle(); Thread.sleep(800);
    RandomPlayer rp = new RandomPlayer(new Random(seed));
    for (int i = 0; i < n && m.game() != null && m.game().phase() != Game.Phase.OVER; i++) {
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { } });
    }
    CCSBHarness.idle(); Thread.sleep(1500);
  }
  /** VASSAL's dialogs answered (the name, Save Game? No); the test-report prompt left to the check. */
  static void closer() {
    Thread t = new Thread(() -> { while (true) { try { Thread.sleep(400);
      for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible() && !TITLE.equals(((JDialog) w).getTitle())) {
        JDialog d = (JDialog) w;
        if (Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccsbue.keep")) || Boolean.TRUE.equals(d.getRootPane().getClientProperty("ccue.keep")) || !d.isModal()) continue;
        log.println("DIALOG " + d.getTitle());
        String yes = "Game modified".equals(d.getTitle()) ? "(?i)no" : "(?i)ok|yes|finish|continue|close";
        SwingUtilities.invokeLater(() -> { List<Component> all = new ArrayList<>(); walk(d.getContentPane(), all);
          for (Component c : all) if (c instanceof JTextField && !(c instanceof JPasswordField) && ((JTextField) c).getText().isEmpty()) ((JTextField) c).setText("Tester"); else if (c instanceof JPasswordField) ((JPasswordField) c).setText("pw");
          for (Component c : all) if (c instanceof JButton && String.valueOf(((JButton) c).getText()).matches(yes)) { ((JButton) c).doClick(); return; }
          d.dispose(); });
        Thread.sleep(700);
      } } catch (Throwable e) { } } });
    t.setDaemon(true); t.start();
  }
  static JDialog prompt(int n) throws InterruptedException {
    for (int i = 0; i < n; i++) { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && TITLE.equals(((JDialog) x).getTitle())) return (JDialog) x; Thread.sleep(500); }
    return null;
  }
  static void click(JDialog w, String label) throws Exception {
    SwingUtilities.invokeAndWait(() -> { List<Component> all = new ArrayList<>(); walk(w.getContentPane(), all); for (Component c : all) if (c instanceof JButton && label.equals(((JButton) c).getText())) { ((JButton) c).doClick(); return; } });
  }
  static void walk(Container c, List<Component> out) { for (Component k : c.getComponents()) { out.add(k); if (k instanceof Container) walk((Container) k, out); } }
  static <T> T find(Container c, Class<T> k) { for (Component x : c.getComponents()) { if (k.isInstance(x)) return k.cast(x); if (x instanceof Container) { T t = find((Container) x, k); if (t != null) return t; } } return null; }
  static void shot(Component c, String f) throws Exception {
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, c.getWidth()), Math.max(1, c.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> c.paintAll(im.getGraphics()));
    javax.imageio.ImageIO.write(im, "png", new File(f));
  }
}
