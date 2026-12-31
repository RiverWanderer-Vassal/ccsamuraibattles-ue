// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.Side;
import ccsbue.engine.Card;
import ccsbue.engine.Dragon;
import ccsbue.engine.Game;

import java.awt.*;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * Classic Vassal's card manifest (the classic module's "Player aid: card manifest", from Ancients 0.1.340): every Command
 * and Dragon card the battle plays with, how many copies, how many are in the discards, in play, in this player's own
 * hand, and how many are still to come (in a deck or a hand this player can't see: never which). It follows the game as
 * it goes. Only what the player can already see is counted apart (core standard on known and unknown cards). Game-only.
 */
public final class CardManifest {
  private CardManifest() {}
  static JDialog open;

  /** Opens the manifest, or closes it when it is open. */
  public static void toggle(Component near, java.util.function.Supplier<Game> game, java.util.function.Predicate<Side> seen) {
    if (open != null && open.isShowing()) { open.dispose(); open = null; return; }
    Game g = game.get(); if (g == null) return;
    Window w = near == null ? null : SwingUtilities.getWindowAncestor(near);
    JDialog d = new JDialog(w, I18n.t("ui.classic.manifestTitle"), Dialog.ModalityType.MODELESS);
    d.setName("ccsbue.cardManifest");
    Model m = new Model(game, seen); m.reload();
    JTable t = new JTable(m);
    t.setRowHeight(Math.max(20, t.getFontMetrics(t.getFont()).getHeight() + 4));
    t.setAutoCreateRowSorter(true);
    DefaultTableCellRenderer num = new DefaultTableCellRenderer(); num.setHorizontalAlignment(SwingConstants.CENTER);
    for (int i = 1; i < m.getColumnCount(); i++) { t.getColumnModel().getColumn(i).setCellRenderer(num); t.getColumnModel().getColumn(i).setPreferredWidth(i == 4 ? 130 : 80); }
    t.getColumnModel().getColumn(0).setPreferredWidth(260);
    JLabel foot = new JLabel(); foot.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
    Runnable upd = () -> { m.reload(); foot.setText(counts(game.get())); };
    upd.run();
    javax.swing.Timer tick = new javax.swing.Timer(1000, e -> upd.run()); tick.start();   // follows the game as cards are drawn and played
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { tick.stop(); if (open == d) open = null; } });
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    d.add(new JScrollPane(t), BorderLayout.CENTER); d.add(foot, BorderLayout.SOUTH);
    d.setSize(760, Math.min(760, 120 + t.getRowHeight() * m.getRowCount()));
    d.setLocationRelativeTo(near);
    d.setVisible(true);
    open = d;
  }

  /** The classic Card Counts: what is left in each deck and discard pile. */
  public static String counts(Game g) {
    return g == null ? "" : I18n.t("ui.classic.countsText", g.deckSize(), g.discardSize(), g.dragonDeckSize(), g.dragonDiscardPile().size());
  }

  static final class Model extends AbstractTableModel {
    final java.util.function.Supplier<Game> game; final java.util.function.Predicate<Side> seen;
    final java.util.List<String> names = new java.util.ArrayList<>();
    final java.util.List<int[]> rows = new java.util.ArrayList<>();
    Model(java.util.function.Supplier<Game> game, java.util.function.Predicate<Side> seen) { this.game = game; this.seen = seen; }
    void reload() {
      Game g = game.get(); if (g == null) return;
      java.util.List<String> ns = new java.util.ArrayList<>(); java.util.List<int[]> rs = new java.util.ArrayList<>();
      for (Card c : Card.values()) {
        int copies = c.count; if (copies <= 0) continue;
        int disc = 0; for (Card x : g.discardPile()) if (x == c) disc++;
        int play = g.played() == c ? 1 : 0;
        int mine = 0; for (Side s : Side.values()) if (seen.test(s)) for (Card x : g.hand(s)) if (x == c) mine++;
        if (play == 1) for (Side s : Side.values()) if (seen.test(s) && g.hand(s).contains(c)) { play = 0; break; }   // still shown in the hand it came from
        ns.add(I18n.card(c)); rs.add(new int[] { copies, disc, play, mine, Math.max(0, copies - disc - play - mine) });
      }
      // Dragon cards (face up in Samurai Battles: both hands are seen); a card a scenario leaves out has no copies
      int total = g.dragonDeckSize() + g.dragonDiscardPile().size(); for (Side s : Side.values()) total += g.dragonHand(s).size();
      for (Dragon c : Dragon.values()) {
        int disc = 0; for (Dragon x : g.dragonDiscardPile()) if (x == c) disc++;
        int held = 0; for (Side s : Side.values()) for (Dragon x : g.dragonHand(s)) if (x == c) held++;
        int copies = c == Dragon.NINJA_ASSASSIN && g.scenario.option("NO_NINJA_ASSASSIN") ? 0 : c.count; if (copies <= 0 || total == 0) continue;   // a card the scenario leaves out
        ns.add(I18n.text().dragon(c)); rs.add(new int[] { copies, disc, 0, held, Math.max(0, copies - disc - held) });
      }
      names.clear(); names.addAll(ns); rows.clear(); rows.addAll(rs);
      fireTableDataChanged();
    }
    @Override public int getRowCount() { return names.size(); }
    @Override public int getColumnCount() { return 6; }
    @Override public String getColumnName(int c) {
      return I18n.t(new String[] { "ui.classic.colCard", "ui.classic.colCopies", "ui.classic.colDiscards", "ui.classic.colInPlay", "ui.classic.colHands", "ui.classic.colToCome" }[c]);
    }
    @Override public Class<?> getColumnClass(int c) { return c == 0 ? String.class : Integer.class; }
    @Override public Object getValueAt(int r, int c) { return c == 0 ? names.get(r) : (Object) rows.get(r)[c - 1]; }
  }
}
