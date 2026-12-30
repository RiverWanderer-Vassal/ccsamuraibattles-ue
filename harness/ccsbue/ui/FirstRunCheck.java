// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.vassal.CCSBUEModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * The first run in real Vassal (core FirstRun, v0.167.0), from a home with none of this module's settings: Quick setup
 * opens alone; once it is closed Start here opens (the Start Screen behind it), never two of the module's windows at
 * once; pressing a starter begins the battle at once against the computer. Usage (xvfb, fresh home):
 * FirstRunCheck <vmod> <out>. Prints RESULT OK first run or RESULT FAIL ….
 */
public final class FirstRunCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    System.setProperty("ccsbue.testReports", "off");
    new File(a[1]).mkdirs();
    log = new PrintStream(new FileOutputStream(a[1] + "/firstrun.log"), true, "UTF-8");
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    List<String> fails = new ArrayList<>();
    JDialog qs = waitFor(d -> CCSBUEModule.getInstance() != null && named(d, "QUICK"), 90000, null);
    if (qs == null) { finish(Collections.singletonList("Quick setup did not open"), a[1]); return; }
    log.println("OPEN 1: " + qs.getTitle());
    Thread.sleep(2500);
    List<JDialog> up = visible(); if (up.size() != 1) fails.add("with Quick setup up, " + up.size() + " windows: " + titles(up));
    SwingUtilities.invokeAndWait(qs::dispose);
    JDialog sh = waitFor(d -> d != qs && find(d.getContentPane(), "first.play.") != null, 20000, null);
    if (sh == null) { fails.add("Start here did not open after Quick setup"); finish(fails, a[1]); return; }
    log.println("OPEN 2: " + sh.getTitle());
    Thread.sleep(1500);
    up = visible(); if (up.size() != 1) fails.add("with Start here up, " + up.size() + " windows: " + titles(up));
    JButton b = find(sh.getContentPane(), "first.play.");
    log.println("STARTER: " + b.getName() + " " + b.getText());
    List<String> names = new ArrayList<>(); all(sh.getContentPane(), names); log.println("STARTERS: " + names);
    SwingUtilities.invokeAndWait(b::doClick);
    CCSBUEModule m = CCSBUEModule.getInstance();
    for (int i = 0; i < 60 && (m.game() == null || m.game().historySize() == 0); i++) Thread.sleep(500);
    if (m.game() == null || m.game().historySize() == 0) fails.add("pressing the starter began no battle");
    else {
      log.println("GAME: " + m.game().scenario.code + " options " + m.game().options());
      if (!b.getName().endsWith(m.game().scenario.code)) fails.add("began " + m.game().scenario.code + ", not the starter");
      try {
        java.lang.reflect.Field bf = CCSBUEModule.class.getDeclaredField("browser"); bf.setAccessible(true); ScenarioBrowser br = (ScenarioBrowser) bf.get(m);
        log.println("BROWSER: opponent enabled " + br.opponent.isEnabled() + " index " + br.opponent.getSelectedIndex() + " of " + br.opponent.getItemCount() + " where " + br.where() + " sides " + br.sideButtons.keySet() + " sel " + br.sideButtons.entrySet().stream().filter(e -> e.getValue().isSelected()).map(Map.Entry::getKey).findFirst().orElse("none"));
      } catch (Exception e) { e.printStackTrace(log); }
      if (ccue.seat.SeatPlayers.choice(m.game().options()) == null) fails.add("not against the computer: " + m.game().options());
    }
    finish(fails, a[1]);
  }
  static void finish(List<String> fails, String out) {
    log.println(fails.isEmpty() ? "RESULT OK first run" : "RESULT FAIL " + fails);
    System.out.println(fails.isEmpty() ? "RESULT OK first run" : "RESULT FAIL " + fails);
    Runtime.getRuntime().halt(0);
  }
  static boolean named(JDialog d, String key) { return d.getName() != null && d.getName().toUpperCase().contains(key) || String.valueOf(d.getTitle()).toLowerCase().contains("quick setup"); }
  interface P { boolean ok(JDialog d); }
  static JDialog waitFor(P p, long ms, JDialog not) throws Exception {
    long t0 = System.currentTimeMillis();
    while (System.currentTimeMillis() - t0 < ms) {
      for (JDialog d : visible()) if (d != not && p.ok(d)) return d;
      Thread.sleep(300);
    }
    log.println("WAITED, up: " + titles(visible()));
    return null;
  }
  static List<JDialog> visible() { List<JDialog> l = new ArrayList<>(); for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isShowing()) l.add((JDialog) w); return l; }
  static String titles(List<JDialog> l) { StringBuilder s = new StringBuilder(); for (JDialog d : l) s.append("'").append(d.getTitle()).append("' "); return s.toString(); }
  static JButton find(Container c, String prefix) {
    for (Component k : c.getComponents()) {
      if (k instanceof JButton && k.getName() != null && k.getName().startsWith(prefix)) return (JButton) k;
      if (k instanceof Container) { JButton b = find((Container) k, prefix); if (b != null) return b; }
    }
    return null;
  }
  static void all(Container c, List<String> out) {
    for (Component k : c.getComponents()) {
      if (k instanceof JButton && k.getName() != null && k.getName().startsWith("first.play.")) out.add(k.getName().substring(11));
      if (k instanceof Container) all((Container) k, out);
    }
  }
}
