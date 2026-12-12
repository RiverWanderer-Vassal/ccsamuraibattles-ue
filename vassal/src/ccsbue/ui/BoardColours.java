// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import java.awt.*;
import java.awt.geom.Path2D;
import javax.swing.*;

/**
 * The outlines the board draws for each unit's state (cc-ue-core standards, "Unit states as outlines", Mark 11 Nov
 * 2026): one family of colours, each outline fading a little into its hex, never a grey cast over the piece. Help ›
 * Board colours shows them all.
 */
public final class BoardColours {
  private BoardColours() { }
  public static final Color ORDERED = new Color(0x3d7be0), MOVED = new Color(0x8cc2f5), BATTLE = new Color(0xe0850a),
      BATTLE_MOVED = new Color(0xf2b448), ATTACKING = new Color(0xffe23c), TARGET = new Color(0xe02828), FINISHED = new Color(0x9a9a9a),
      CAME_FROM = new Color(0x6fa8e8);
  /** Each state, its colour, whether it is dotted, and its words (keys under ui.colours.*). */
  static final Object[][] ALL = {
    { ORDERED, false, "ordered" }, { MOVED, false, "moved" }, { BATTLE, false, "battle" }, { BATTLE_MOVED, false, "battleMoved" },
    { ATTACKING, false, "attacking" }, { TARGET, true, "target" }, { FINISHED, false, "finished" }, { CAME_FROM, true, "cameFrom" } };

  /** The outline on a hex (its path at the hex's edge), fading inwards; dotted for a target or a start hex. */
  static void outline(Graphics2D g, java.util.function.DoubleFunction<Path2D> hex, Color c, boolean dotted) {
    Stroke was = g.getStroke();
    for (int i = 3; i >= 1; i--) {   // the fade into the hex
      g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 34 * i));
      g.setStroke(new BasicStroke(4f + 3.5f * (4 - i)));
      g.draw(hex.apply(4 + 2.2 * (4 - i)));
    }
    if (!dotted) { g.setColor(new Color(40, 30, 10, 90)); g.setStroke(new BasicStroke(1.4f)); g.draw(hex.apply(0.8)); }   // a dark edge, so light colours show on the field
    g.setColor(c);
    g.setStroke(dotted ? new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 2, 8 }, 0) : new BasicStroke(4f));
    g.draw(hex.apply(3));
    g.setStroke(was);
  }

  /** Help › Board colours. */
  public static void show(Window owner) {
    JDialog d = new JDialog(owner, I18n.t("ui.colours.title"), Dialog.ModalityType.MODELESS);
    JPanel p = new JPanel(new GridBagLayout()); p.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
    GridBagConstraints c = new GridBagConstraints(); c.anchor = GridBagConstraints.WEST; c.insets = new Insets(4, 4, 4, 10);
    int row = 0;
    for (Object[] s : ALL) {
      Color col = (Color) s[0]; boolean dot = (Boolean) s[1];
      JComponent sw = new JComponent() {
        @Override protected void paintComponent(Graphics g0) {
          Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
          g.setColor(new Color(0xd8c48a)); g.fillRect(0, 0, getWidth(), getHeight());
          double cx = getWidth() / 2.0, cy = getHeight() / 2.0, r = 20;
          outline(g, in -> hexPath(cx, cy, r - in / 3), col, dot); g.dispose();
        }
      };
      sw.setPreferredSize(new Dimension(56, 46));
      c.gridx = 0; c.gridy = row; p.add(sw, c);
      c.gridx = 1; p.add(new JLabel("<html><b>" + I18n.t("ui.colours." + s[2]) + "</b><br>" + I18n.t("ui.colours." + s[2] + ".tip") + "</html>"), c);
      row++;
    }
    JButton close = new ccue.ui.ReadableButton(I18n.t("ui.module.close")); close.addActionListener(e -> d.dispose());
    c.gridx = 1; c.gridy = row; c.anchor = GridBagConstraints.EAST; p.add(close, c);
    d.setContentPane(p); d.pack(); d.setLocationRelativeTo(owner); d.setVisible(true);
  }
  static Path2D hexPath(double cx, double cy, double r) {
    Path2D h = new Path2D.Double();
    for (int i = 0; i < 6; i++) { double a = Math.toRadians(60 * i - 30); double x = cx + r * Math.cos(a), y = cy + r * Math.sin(a); if (i == 0) h.moveTo(x, y); else h.lineTo(x, y); }
    h.closePath(); return h;
  }
}
