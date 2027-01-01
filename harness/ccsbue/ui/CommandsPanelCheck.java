// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccue.engine.Side;
import ccsbue.engine.Action;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The commands panel and More… after core v0.226.0: the Turn rules off… button (off, then on and pulsing while an army
 *  plays in Manual), and More…'s Battlefield in its own window, Player Aids and Catch-up
 *  (greyed with nothing left to do, offered at the other side's card play). Optional rules does not show: Samurai Battles
 *  has none that may change in a game. xvfb-run java -cp "build/mod:engine/src:$V/*:build/harness" ccsbue.ui.CommandsPanelCheck */
public final class CommandsPanelCheck {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  static <T extends Component> List<T> find(Container c, Class<T> k, List<T> into) {
    for (Component x : c.getComponents()) { if (k.isInstance(x)) into.add(k.cast(x)); if (x instanceof Container) find((Container) x, k, into); }
    return into;
  }
  static JButton button(Container c, String text) { for (JButton b : find(c, JButton.class, new ArrayList<>())) if (text.equals(b.getText())) return b; return null; }
  /** The More… menu's items (text -> enabled), read from the popup it shows. */
  static Map<String, Boolean> moreItems(JFrame f, JButton more) throws Exception {
    Map<String, Boolean> m = new LinkedHashMap<>();
    SwingUtilities.invokeAndWait(more::doClick);
    Thread.sleep(300);
    SwingUtilities.invokeAndWait(() -> {
      for (MenuElement e : MenuSelectionManager.defaultManager().getSelectedPath()) if (e instanceof JPopupMenu) for (Component c : ((JPopupMenu) e).getComponents()) if (c instanceof JMenuItem) m.put(((JMenuItem) c).getText(), c.isEnabled());
      if (m.isEmpty()) for (JPopupMenu pm : find(f.getLayeredPane(), JPopupMenu.class, new ArrayList<>())) for (Component c : pm.getComponents()) if (c instanceof JMenuItem) m.put(((JMenuItem) c).getText(), c.isEnabled());
      if (m.isEmpty()) for (Window w : Window.getWindows()) if (w.isShowing()) for (JPopupMenu pm : find(w, JPopupMenu.class, new ArrayList<>())) for (Component c : pm.getComponents()) if (c instanceof JMenuItem) m.put(((JMenuItem) c).getText(), c.isEnabled());
      MenuSelectionManager.defaultManager().clearSelectedPath();
    });
    return m;
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    Object[] h = new Object[3];
    SwingUtilities.invokeAndWait(() -> {
      Game g = new Game(Scenario.parse(Scenarios.text("G15")), new Random(11));
      Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s); p.tourStep = -1; p.tourShown = true;
      JFrame f = new JFrame(); f.setContentPane(p); f.setBounds(0, 0, 1440, 875); f.setVisible(true); g.start(); p.refresh(); h[0] = g; h[1] = p; h[2] = f;
    });
    Game g = (Game) h[0]; GamePanel p = (GamePanel) h[1]; JFrame f = (JFrame) h[2];
    Thread.sleep(800);
    ccue.ui.RulesOffButton ro = p.rulesOff;
    check("Turn rules off… is in the commands panel", ro != null && SwingUtilities.isDescendingFrom(ro.button, p.tools));
    check("game begun: Turn rules off… usable (" + ro.button.getText() + ")", ro.button.isEnabled() && I18n.t("ui.rulesOff.off").equals(ro.button.getText()));
    // play on until a turn has ended and the other side is to play its card, with something left to catch up on
    RandomPlayer pl = new RandomPlayer(new Random(5));
    boolean possible = false;
    for (int i = 0; i < 4000 && !possible && g.phase() != Game.Phase.OVER; i++) {
      final int[] st = { 0 };
      SwingUtilities.invokeAndWait(() -> { try { g.apply(pl.choose(g)); } catch (IllegalArgumentException e) { st[0] = 1; } });
      if (g.catchUpAvailable()) {
        Side cu = g.catchUpSide(); Game copy = g.again(); copy.apply(new Action(Action.Type.OVERRIDE, "CATCHUP", cu.name(), "?"));
        possible = copy.catchingUp();
      }
    }
    check("a turn ended with something left to catch up on", possible);
    SwingUtilities.invokeAndWait(p::refresh);
    check("in play: Turn rules off… usable", ro.button.isEnabled() && I18n.t("ui.rulesOff.off").equals(ro.button.getText()));
    JButton more = button(p.tools, I18n.t("ui.panel.more"));
    check("More… found", more != null);
    Map<String, Boolean> items = moreItems(f, more);
    System.out.println("  More…: " + items.keySet());
    String cu = I18n.t("ui.panel.catchUp", I18n.side(g, g.catchUpSide()));
    check("More… has Catch-up, usable", Boolean.TRUE.equals(items.get(cu)));
    check("More… has Battlefield in its own window", items.containsKey(I18n.t("ui.battleWin.menu")));
    check("More… has Player Aids", items.containsKey(I18n.t("ui.panel.playerAids")));
    check("no Optional rules (none may change in Samurai Battles)", !items.containsKey(I18n.t("ui.panel.optionalRules")));
    // catch up: the prompt says so, the side whose turn ended is active again
    Side cs = g.catchUpSide(); int turn = g.turn();
    SwingUtilities.invokeAndWait(() -> { g.apply(new Action(Action.Type.OVERRIDE, "CATCHUP", cs.name(), "test")); p.refresh(); });
    check("catching up: " + cs + " active at turn " + (turn - 1), g.catchingUp() && g.active() == cs && g.turn() == turn - 1);
    String prompt = p.promptText.getText();
    check("prompt starts with Catch-up (" + prompt.replaceAll("<[^>]*>", "").substring(0, Math.min(60, prompt.replaceAll("<[^>]*>", "").length())) + ")", prompt.replaceAll("<[^>]*>", "").startsWith(I18n.t("ui.panel.catchUpPrompt", "").trim()));
    // the rules off: the button says Turn rules on… and pulses
    SwingUtilities.invokeAndWait(() -> { g.apply(new Action(Action.Type.OVERRIDE, "MANUAL", g.active().name(), "1", "test")); p.refresh(); });
    check("rules off: Turn rules on…, pulsing", I18n.t("ui.rulesOff.on").equals(ro.button.getText()) && ro.pulsing());
    Map<String, Boolean> items2 = moreItems(f, more);
    check("rules off: no Catch-up offered while an army plays in Manual", !Boolean.TRUE.equals(items2.get(I18n.t("ui.panel.catchUp", I18n.side(g, g.active().other())))));
    System.out.println(checks + " checks");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
