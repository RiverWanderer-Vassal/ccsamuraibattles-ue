// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

/**
 * The player aids: this battle's notes, the CCA reference sheets, the Terrain Chart and the expansions' reference
 * cards (the GMT sheets of the v4 module). One window, a tab per sheet, fit-to-width with zoom.
 */
public final class PlayerAids {
  private PlayerAids() {}
  private static JFrame frame;

  static void add(JTabbedPane t, String title, Component c) { if (c != null) t.addTab(title, c); }
  /** One printed page, fit to width, zoomable. */
  /** One printed sheet, whole, in core's viewer (v0.156.0, standard "Player aids are whole sheets"): opens with the whole
   *  sheet in view, wheel zoom at the pointer, drag, double-click fits; Zoom out, Zoom in, Whole sheet, Full width. */
  static Component page(String img) {
    for (String name : img.split("\\|")) {   // "sharp|fallback": the 300 dpi GMT sheet (0.0.70) where the module has it, else the old chart
      Dimension d = Art.size(name); if (d == null) continue;
      return new ccue.ui.AidViewer(d, () -> Art.fresh(name), (k, a) -> I18n.t(k, a));
    }
    return null;
  }
  /** Several printed pages as sub-tabs (those present). */
  /** Pages with their own tab names (null when none of the images is in the module). */
  static Component named(String[] imgs, String[] names) {
    JTabbedPane p = new JTabbedPane(JTabbedPane.BOTTOM); int n = 0; Component only = null;
    for (int i = 0; i < imgs.length; i++) { Component c = page(imgs[i]); if (c != null) { p.addTab(names[i], c); only = c; n++; } }
    return n == 0 ? null : n == 1 ? only : p;
  }
  static Component pages(String... imgs) {
    JTabbedPane p = new JTabbedPane(); Component only = null; int n = 0;
    for (int i = 0; i < imgs.length; i++) { Component c = page(imgs[i]); if (c != null) { p.addTab(I18n.t("ui.aids.page", i + 1), c); only = c; n++; } }
    return n == 0 ? null : n == 1 ? only : p;
  }

  /** The game whose Battle Notes head the aids (set by the host). */
  public static java.util.function.Supplier<ccsbue.engine.Game> game = () -> null;
  private static Object shownFor;
  /** The game strip's button: opens the aids, and a second press closes them (UE common elements item 9). */
  public static void toggle(Component near) {
    if (frame != null && frame.isDisplayable() && frame.isVisible()) { frame.dispose(); frame = null; return; }
    show(near);
  }
  /** The page last shown (its tab's title), opened first next time. */
  private static String lastTab;
  public static void show(Component near) {
    ccue.ui.Coach.signal("aids.open");   // the module tutorial
    ccsbue.engine.Game cur = game.get(); Object key = cur == null ? "" : cur.scenario;
    if (frame != null && frame.isDisplayable() && shownFor == key) { frame.setState(java.awt.Frame.NORMAL); frame.setVisible(true); frame.toFront(); return; }   // already open: bring it forward
    shownFor = key;
    if (frame != null) frame.dispose();
    frame = new JFrame(I18n.t("ui.aids.title"));
    JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);
    if (cur != null) { JScrollPane sp = new JScrollPane(BattleNotes.pane(cur.scenario, cur)); sp.getVerticalScrollBar().setUnitIncrement(20); tabs.addTab(I18n.t("ui.panel.battleNotes"), sp); }
    add(tabs, I18n.t("ui.aids.reference"), pages("ChartUnit1.jpg|ChartUnit1Base950.png", "ChartUnit2.jpg|ChartUnit2Base950.png"));
    add(tabs, I18n.t("ui.aids.terrain"), page("ChartTerrain.jpg|ChartTerrainBase950.png"));
    add(tabs, I18n.t("ui.aids.dice"), page("ChartDice.jpg|ChartDiceBase950.png"));
    if (cur != null) tabs.addTab(I18n.t("ui.aids.tabStats"), new GameStats(game));   // the game's figures, live (core standards "stats.tab")
    if (tabs.getTabCount() == 0) tabs.addTab(I18n.t("ui.aids.tab"), new JLabel(I18n.t("ui.aids.missing"), SwingConstants.CENTER));
    int at = lastTab == null ? -1 : tabs.indexOfTab(lastTab);   // opens on the last page used (keyboard standard)
    if (at >= 0) tabs.setSelectedIndex(at);
    tabs.addChangeListener(e -> { int i = tabs.getSelectedIndex(); if (i >= 0) lastTab = tabs.getTitleAt(i); });
    frame.getRootPane().registerKeyboardAction(e -> frame.setVisible(false), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);   // Esc closes it again
    frame.add(tabs);
    Dimension sc = Toolkit.getDefaultToolkit().getScreenSize();
    frame.setSize(Math.min(1000, sc.width - 80), Math.min(1000, sc.height - 80));
    frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
    frame.setVisible(true);
  }
}
