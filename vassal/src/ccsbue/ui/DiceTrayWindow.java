// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.Game;
import java.awt.*;
import java.util.List;

/**
 * The dice tray in a window of its own (as v4's Dice Tray; CCN issue 93), opened and shut by the dice button among the
 * battlefield's buttons: the newest roll, drawn as the battlefield's tray draws it, settled, kept until the next roll.
 * Core {@link ccue.ui.DiceTrayWindow} (v0.125.0) holds the window; this game draws the rolls.
 */
final class DiceTrayWindow {
  /** The battlefield tray's box: 124 high for 46-pixel dice. */
  static final double BOX_H = 124, DW = 46;
  private final ccue.ui.DiceTrayWindow<Game.Roll> w;
  DiceTrayWindow(GamePanel panel) {
    w = new ccue.ui.DiceTrayWindow<>(new ccue.ui.DiceTrayWindow.Host<Game.Roll>() {
      @Override public Component owner() { return panel.c.game() == null ? null : panel; }
      @Override public Component board() { return panel.board(); }
      @Override public List<Game.Roll> rolls() { Game g = panel.c.game(); return g == null ? null : g.rolls; }
      @Override public int slots(Game.Roll r) { return Math.max(1, r.faces.size()); }
      @Override public double boxH(Game.Roll r, double wd, int dw) { return BOX_H * dw / DW; }
      @Override public void paintRoll(Graphics2D g, Game.Roll r, double x, double y, double wd, double h, int dw) { panel.board().paintRollBox(g, r, x, y, wd, h, dw); }
      @Override public String title() { return I18n.t("ui.diceTray.title"); }
      @Override public String none() { return I18n.t("ui.diceTray.none"); }
      @Override public java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userRoot().node("ccsbue/diceTrayWindow"); }
    });
  }
  boolean isOpen() { return w.isOpen(); }
  void toggle() { w.toggle(); }
  void close() { w.close(); }
  /** After each step: the newest roll, if there is a new one (or the game changed, or an undo took it back). */
  void update() { w.update(); }
}
