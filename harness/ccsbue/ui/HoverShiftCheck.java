// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import java.awt.*;
import java.util.*;
import javax.swing.*;

/** Unit summary on hover (core v0.224.0; Mark, 1 Jan 2027: "leave on/off for the simple summary (on by default), Shift
 *  for the full popup is always on"): resting on a unit gives the small label (with "Hold Shift for details" until Shift
 *  has been used three times), Shift gives the full details whether the summary is on or off, nothing without Shift
 *  when it is off. xvfb-run java -cp "build/mod:engine/src:$V/*:build/harness" ccsbue.ui.HoverShiftCheck */
public final class HoverShiftCheck {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  static void shift(boolean on) throws Exception {
    java.lang.reflect.Method m = ccue.ui.UnitDetails.class.getDeclaredMethod("setShift", boolean.class); m.setAccessible(true); m.invoke(null, on);
  }
  static String shownText() throws Exception {
    java.lang.reflect.Field f = ccue.ui.Magnifier.class.getDeclaredField("shownContent"); f.setAccessible(true);
    return text((Component) f.get(null));
  }
  static String text(Component c) {
    if (c instanceof JLabel) return ((JLabel) c).getText();
    if (c instanceof Container) for (Component k : ((Container) c).getComponents()) { String t = text(k); if (t != null) return t; }
    return null;
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    ccue.ui.UnitDetails.KeyState.override = () -> null;   // no key state asked of the system: the test says when Shift is down
    java.lang.reflect.Method ut = ccue.ui.UnitDetails.class.getDeclaredMethod("usesForTest", int.class); ut.setAccessible(true); ut.invoke(null, 0);
    Object[] h = new Object[2];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text("G15")), new Random(7));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s); p.tourStep = -1; p.tourShown = true;
      JFrame f = new JFrame(); f.setContentPane(p); f.setBounds(0, 0, 1440, 875); f.setVisible(true); g.start(); p.refresh(); h[0] = g; h[1] = p;
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; BoardCanvas b = p.board();
    Thread.sleep(800);
    Piece unit = null; for (Piece q : g.pieces()) if (!q.isLeader() && q.hex != null) { unit = q; break; }
    final Piece u = unit;
    String hint = I18n.t("ui.unitDetails.hint");
    for (int round = 0; round < 4; round++) {
      final int r = round;
      SwingUtilities.invokeAndWait(() -> { ViewOptions.setUnitSummary(true); ccue.ui.Magnifier.hide(); b.hover = u.hex; b.lastMouse = new Point(200, 200); b.showHover(); });
      String t = shownText(); Object k = ccue.ui.Magnifier.key();
      check("summary on, no Shift (" + r + " Shift uses): small label", k != null && k.toString().startsWith("min"));
      check("summary on, no Shift: hint " + (r < 3 ? "shown" : "gone") + " (" + t + ")", t != null && t.contains(hint) == (r < 3));
      shift(true);
      SwingUtilities.invokeAndWait(() -> { ccue.ui.Magnifier.hide(); b.showHover(); });
      k = ccue.ui.Magnifier.key();
      check("summary on, Shift: full details", k != null && k.toString().startsWith("full"));
      shift(false);
    }
    SwingUtilities.invokeAndWait(() -> { ViewOptions.setUnitSummary(false); ccue.ui.Magnifier.hide(); b.showHover(); });
    check("summary off, no Shift: nothing", ccue.ui.Magnifier.key() == null);
    shift(true);
    SwingUtilities.invokeAndWait(() -> { ccue.ui.Magnifier.hide(); b.showHover(); });
    Object k = ccue.ui.Magnifier.key();
    check("summary off, Shift: full details", k != null && k.toString().startsWith("full"));
    shift(false);
    check("HoverLevel follows (" + ViewOptions.hover() + ")", ViewOptions.hover() == ccue.ui.HoverLevel.NONE);
    SwingUtilities.invokeAndWait(() -> ViewOptions.setUnitSummary(true));
    System.out.println(checks + " checks");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
