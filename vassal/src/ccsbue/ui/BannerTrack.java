// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Game;
import ccsbue.engine.Piece;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * A side's Victory Banner track (cc-ue-core standards, "The Victory Banner track"; after CCN UE's, Mark 9 Nov 2026), opened
 * by clicking the banner count on its bar: in the order won, the block of each enemy unit eliminated (with its strength
 * when the step that eliminated it began) or leader lost, a banner for anything else (a camp, a unit off the far side, a
 * hex captured: its words on hover), the turn under each; then the banners still to win as empty slots. A floating,
 * resizeable window that stays in front of the game until closed or the count is clicked again; the blocks scale with it.
 */
final class BannerTrack extends JComponent {
  private static final Map<Side, Window> open = new EnumMap<>(Side.class);
  private static final Map<Side, BannerTrack> tracks = new EnumMap<>(Side.class);

  static void toggle(Component near, GamePanel panel, Side s) {
    Window f = open.get(s);
    if (f != null && f.isDisplayable()) { f.dispose(); open.remove(s); tracks.remove(s); return; }
    Game g = panel.c.game(); if (g == null) return;
    BannerTrack t = new BannerTrack(panel, s);
    Window owner = SwingUtilities.getWindowAncestor(panel);
    JDialog d = new JDialog(owner, I18n.t("ui.track.title", I18n.side(g, s)), Dialog.ModalityType.MODELESS);
    if (owner == null) d.setAlwaysOnTop(true);
    d.setAutoRequestFocus(false); d.getRootPane().putClientProperty("ccsbue.keep", true);
    d.add(t); d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { open.remove(s); tracks.remove(s); } });
    d.setSize(t.preferredWidth(g), 168);
    if (near != null && near.isShowing()) {   // under the bar, kept on the screen
      Point p = near.getLocationOnScreen();
      Rectangle sb = near.getGraphicsConfiguration() != null ? near.getGraphicsConfiguration().getBounds() : new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
      int x = Math.max(sb.x, Math.min(p.x + 40, sb.x + sb.width - d.getWidth())), y = p.y + near.getHeight() + 6;
      if (y + d.getHeight() > sb.y + sb.height) y = Math.max(sb.y, p.y - d.getHeight() - 6);
      d.setLocation(x, y);
    }
    d.setVisible(true);
    open.put(s, d); tracks.put(s, t);
  }
  /** Repaints any open tracks (after each step of play). */
  static void refreshAll() { for (BannerTrack t : tracks.values()) t.repaint(); }
  /** Closes them all (a game closed). */
  static void closeAll() { for (Window f : new ArrayList<>(open.values())) f.dispose(); open.clear(); tracks.clear(); }

  final GamePanel panel; final Side s;
  final List<Rectangle> at = new ArrayList<>(); final List<String> tips = new ArrayList<>();

  BannerTrack(GamePanel panel, Side s) { this.panel = panel; this.s = s; setToolTipText(""); setOpaque(true); }
  int preferredWidth(Game g) { int n = Math.max(g.bannersNeeded(s), g.banners(s)) + 1; return Math.min(1400, Math.max(420, 24 + n * 62)); }

  @Override public String getToolTipText(MouseEvent e) {
    for (int i = 0; i < at.size(); i++) if (at.get(i).contains(e.getPoint())) return tips.get(i);
    return null;
  }

  @Override protected void paintComponent(Graphics g0) {
    Game g = panel.c.game();
    Graphics2D gr = (Graphics2D) g0.create();
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    int W = getWidth(), H = getHeight();
    Color sc = panel.board.sideColor(s);
    gr.setPaint(new GradientPaint(0, 0, sc.darker().darker(), 0, H, sc.darker()));
    gr.fillRect(0, 0, W, H);
    at.clear(); tips.clear();
    if (g == null) { gr.dispose(); return; }
    List<Msg> log = g.bannerLog(s); List<int[]> info = g.bannerInfo(s);
    int have = g.banners(s), need = g.bannersNeeded(s), slots = Math.max(need, Math.max(have, log.size()));
    int pad = 12, best = 24, cols = slots;
    for (int r = 1; r <= Math.max(1, slots); r++) {   // as large as fits, one row if it can
      int c = (slots + r - 1) / r;
      int sw = (W - 2 * pad - (c - 1) * 6) / Math.max(1, c), sh = (H - 2 * pad - (r - 1) * 8) / r;
      int size = Math.min(sw, (int) (sh / 1.32));
      if (size > best) { best = size; cols = c; }
    }
    int sz = Math.max(20, best), cellH = (int) (sz * 1.32), step = sz + 6;
    BufferedImage vb = BoardCanvas.bannerImage(g, s);
    Font num = new Font("SansSerif", Font.BOLD, Math.max(10, sz / 4)), small = new Font("SansSerif", Font.PLAIN, Math.max(9, sz / 6));
    for (int i = 0; i < slots; i++) {
      int row = i / Math.max(1, cols), col = i % Math.max(1, cols);
      int x = pad + col * step, y = pad + row * (cellH + 8);
      Rectangle cell = new Rectangle(x, y, sz, sz);
      if (i < log.size() || i < have) {
        Msg m = i < log.size() ? log.get(i) : null; int[] in = i < info.size() ? info.get(i) : null;
        Piece p = m != null && "banner.piece".equals(m.key) && m.args.length > 0 && m.args[0] instanceof Msg.P ? g.piece(((Msg.P) m.args[0]).id) : null;
        String tip;
        if (p != null) {
          slotBack(gr, cell, panel.board.armyColour(p));
          drawFit(gr, BoardCanvas.art(p), shrink(cell, 0.86));
          if (!p.isLeader() && in != null && in[1] > 0) badge(gr, String.valueOf(in[1]), cell, num);
          tip = p.isLeader() ? I18n.t("ui.track.leader", I18n.piece(g, p)) : I18n.t("ui.track.unit", I18n.piece(g, p), in == null ? 0 : in[1]);
        } else {
          slotBack(gr, cell, null); drawFit(gr, vb, shrink(cell, 0.8));
          tip = m != null ? I18n.r(g, m) : I18n.t("ui.track.banner");
        }
        if (in != null && in[0] > 0) { gr.setFont(small); gr.setColor(new Color(255, 255, 255, 200)); centre(gr, I18n.t("ui.track.turn", (in[0] + 1) / 2), x + sz / 2, y + sz + gr.getFontMetrics().getAscent() + 2); }
        at.add(cell); tips.add(tip);
      } else {   // a banner still to win
        gr.setColor(new Color(0, 0, 0, 60)); gr.fillRoundRect(cell.x, cell.y, sz, sz, 8, 8);
        gr.setColor(new Color(255, 255, 255, 50));
        gr.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 4f, 4f }, 0f));
        gr.drawRoundRect(cell.x + 1, cell.y + 1, sz - 3, sz - 3, 8, 8);
        gr.setFont(small); gr.setColor(new Color(255, 255, 255, 70)); centre(gr, String.valueOf(i + 1), x + sz / 2, y + sz / 2 + 4);
      }
    }
    gr.dispose();
  }
  static Rectangle shrink(Rectangle r, double f) { int w = (int) (r.width * f), h = (int) (r.height * f); return new Rectangle(r.x + (r.width - w) / 2, r.y + (r.height - h) / 2, w, h); }
  static void drawFit(Graphics2D gr, BufferedImage im, Rectangle r) {
    if (im == null) return;
    double sc = Math.min(r.width / (double) im.getWidth(), r.height / (double) im.getHeight());
    int w = (int) (im.getWidth() * sc), h = (int) (im.getHeight() * sc);
    gr.drawImage(im, r.x + (r.width - w) / 2, r.y + (r.height - h) / 2, w, h, null);
  }
  static void slotBack(Graphics2D gr, Rectangle r, Color block) {
    gr.setColor(block != null ? block : new Color(0, 0, 0, 45)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
  }
  static void badge(Graphics2D gr, String t, Rectangle r, Font f) {
    gr.setFont(f); FontMetrics fm = gr.getFontMetrics();
    int d = Math.max(fm.getHeight(), fm.stringWidth(t) + 8), x = r.x + r.width - d + 2, y = r.y + r.height - d + 2;
    gr.setColor(new Color(0, 0, 0, 120)); gr.fillOval(x + 1, y + 2, d, d);
    gr.setColor(new Color(250, 246, 232)); gr.fillOval(x, y, d, d);
    gr.setColor(new Color(40, 34, 28)); gr.setStroke(new BasicStroke(1.2f)); gr.drawOval(x, y, d, d);
    gr.drawString(t, x + (d - fm.stringWidth(t)) / 2, y + (d + fm.getAscent() - fm.getDescent()) / 2);
  }
  static void centre(Graphics2D gr, String t, int cx, int y) { gr.drawString(t, cx - gr.getFontMetrics().stringWidth(t) / 2, y); }
}
