// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccue.engine.Side;
import ccsbue.ui.Art;
import ccsbue.ui.GamePanel;
import ccsbue.ui.I18n;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/**
 * The Classic Vassal toolbar (as Ancients 0.1.340-0.1.342 and Napoleonics' v4 style; Mark, 31 Dec 2026: "implement
 * classic vassal look"): for a player who came from the classic Samurai Battles module (1.41), the toolbar is laid out as
 * that module's, in its order and with its own icons (art-gmt cc-samurai-battles/sources/classic-toolbar, copied into
 * art/ as cl_*.png by package.sh), unless the setting "Ultimate Edition features" is on. Every button works through this
 * module's own actions:
 * <ul>
 * <li>Top / Bottom army hand (the classic Red and Blue Player): show that army's hand;</li>
 * <li>Decks: the hand in its own window; Card Counts: what is left in each deck and discard pile;</li>
 * <li>1 to 7 dice: dice rolled by hand in Manual (under the rules the module rolls each battle's dice);</li>
 * <li>Terrain and Units windows: the pieces off the battlefield, as a palette, in Manual;</li>
 * <li>Unit sound on / off: the module's sounds;</li>
 * <li>unit letter, block numbers, block icons: the Labels view, strength numbers, strength icons;</li>
 * <li>Notes, Charts and the card manifest: the battle's notes, the player aids and the cards' manifest;</li>
 * <li>End Turn: the phase's finish button (as F12).</li>
 * </ul>
 * Left out, as the module does these itself: Retire (seats are taken in the game's own way), Darker Terrain, the plain
 * 1d6 button, and the map's own zoom and line-of-sight tools. The buttons show only while a game is on the battlefield.
 * Game-only.
 */
final class ClassicToolbar {
  private ClassicToolbar() {}
  static final List<JComponent> made = new ArrayList<>();

  static void install(CCSBUEModule m, JToolBar tb) {
    made.clear();
    add(tb, button("cl_RedIcon32.png", null, I18n.t("ui.classic.handTop")), p -> p.classicHand(Side.TOP));
    add(tb, button("cl_BlueIcon32.png", null, I18n.t("ui.classic.handBottom")), p -> p.classicHand(Side.BOTTOM));
    add(tb, button("cl_CardsIcon.png", null, I18n.t("ui.classic.decks")), GamePanel::classicDecks);
    add(tb, button("cl_Count32.png", null, I18n.t("ui.classic.counts")), GamePanel::classicCounts);
    sep(tb);
    String[] dice = { "cl_BigDiceRB32.png", "cl_BigDice-2RB32.png", "cl_BigDice-3RB32.png", "cl_BigDice-4RB32.png", "cl_BigDice-5RB32.png", "cl_BigDice-6RB32.png", "cl_BigDice-7RB32.png" };
    for (int n = 1; n <= 7; n++) { final int k = n; add(tb, button(dice[n - 1], null, I18n.t("ui.classic.dice", n)), p -> p.classicRoll(k)); }
    sep(tb);
    add(tb, button("cl_icn_layers_map.png", null, I18n.t("ui.classic.terrain")), GamePanel::classicPalette);
    add(tb, button("cl_icn_unit_block.png", null, I18n.t("ui.classic.units")), GamePanel::classicPalette);
    add(tb, button("cl_sound.png", null, I18n.t("ui.classic.soundOn")), p -> p.classicSound(true));
    add(tb, button("cl_mute.png", null, I18n.t("ui.classic.soundOff")), p -> p.classicSound(false));
    add(tb, button("cl_icn_text.png", null, I18n.t("ui.classic.letters")), GamePanel::classicLetters);
    add(tb, button("cl_icn_counter.png", null, I18n.t("ui.classic.numbers")), GamePanel::classicNumbers);
    add(tb, button("cl_icn_bricks.png", null, I18n.t("ui.classic.icons")), GamePanel::classicIcons);
    sep(tb);
    add(tb, button("cl_script_yellow.png", null, I18n.t("ui.classic.notes")), GamePanel::classicNotes);
    add(tb, button("cl_icn_clipboard_invoice.png", null, I18n.t("ui.classic.charts")), GamePanel::classicCharts);
    add(tb, button("cl_Card deck.png", null, I18n.t("ui.classic.manifest")), GamePanel::classicManifest);
    add(tb, button("cl_icn_hourglass.png", null, I18n.t("ui.classic.endTurn")), GamePanel::classicFinish);
    shown(false);
  }

  /** The buttons are there only while a game is on the battlefield (core standards: no toolbar before the game). */
  static void shown(boolean on) {
    for (JComponent c : made) c.setVisible(on);
    if (!made.isEmpty() && made.get(0).getParent() != null) { made.get(0).getParent().revalidate(); made.get(0).getParent().repaint(); }
  }

  static void add(JToolBar tb, JButton b, java.util.function.Consumer<GamePanel> act) {
    b.addActionListener(e -> { CCSBUEModule m = CCSBUEModule.getInstance(); if (m != null && m.panel != null) act.accept(m.panel); });
    tb.add(b); made.add(b);
  }
  static void sep(JToolBar tb) { JToolBar.Separator s = new JToolBar.Separator(); tb.add(s); made.add(s); }

  static JButton button(String art, String text, String tip) {
    JButton b = new ccue.ui.ReadableButton();
    if (text != null) b.setText(text);
    Icon ic = icon(art, 24);
    if (ic != null) b.setIcon(ic); else if (text == null) b.setText(tip);   // (no icon in this build: its name)
    b.setToolTipText(tip); b.setFocusable(false); b.setMargin(new Insets(1, 3, 1, 3));
    return b;
  }
  static Icon icon(String art, int h) {
    BufferedImage im = Art.get(art);
    if (im == null) return null;
    int w = Math.max(1, im.getWidth() * h / im.getHeight());
    return new ImageIcon(im.getScaledInstance(w, h, Image.SCALE_SMOOTH));
  }
}
