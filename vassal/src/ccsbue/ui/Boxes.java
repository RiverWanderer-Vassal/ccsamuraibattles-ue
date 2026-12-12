// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.Scenario;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/**
 * The GMT box of Commands &amp; Colors: Samurai Battles (as CCA UE's boxes): its cover (art/box cover.JPG, GMT art:
 * never committed) and its page at GMT. The scenario browser shows the box a scenario comes from; Buy the game shows it.
 */
public final class Boxes {
  private Boxes() { }
  public static final class Box {
    public final String id, art, url; final String[] needs;
    Box(String id, String art, String url, String... needs) { this.id = id; this.art = art; this.url = url; this.needs = needs; }
    public String title() { return I18n.t("ui.box." + id); }
    public BufferedImage cover() { return Art.get(art); }
    /** The other boxes GMT says this one needs. */
    public List<Box> needs() { List<Box> l = new ArrayList<>(); for (String n : needs) l.add(byId(n)); return l; }
  }
  public static final Box[] ALL = {
    new Box("base", "box cover.JPG", "https://www.gmtgames.com/p-724-commands-colors-samurai-battles.aspx"),
  };
  static Box byId(String id) { for (Box b : ALL) if (b.id.equals(id)) return b; return null; }

  /** The GMT box a scenario comes from, or null (community scenarios). */
  public static Box of(Scenario s) {
    String c = s == null ? "" : s.collection;
    return c.equals("GMT Base Game") ? byId("base") : null;
  }

  static void open(Box b) { try { Desktop.getDesktop().browse(new java.net.URI(b.url)); } catch (Exception e) { } }

  /** A cover at the given height, opening the box's GMT page when clicked. */
  public static JLabel coverLabel(Box b, int h) {
    JLabel l = new JLabel();
    BufferedImage im = b.cover();
    if (im != null) l.setIcon(new ImageIcon(im.getScaledInstance(im.getWidth() * h / im.getHeight(), h, Image.SCALE_SMOOTH)));
    else l.setText(b.title());
    l.setToolTipText(I18n.t("ui.box.open", b.title()));
    l.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    l.addMouseListener(new MouseAdapter() { @Override public void mouseClicked(MouseEvent e) { open(b); } });
    return l;
  }

  /** Buy the game: the six boxes, each with its title, opening its GMT page. */
  public static void show(Component near) {
    Window w = near instanceof Window ? (Window) near : near == null ? null : SwingUtilities.getWindowAncestor(near);
    JDialog d = new JDialog(w, I18n.t("ui.box.title"), Dialog.ModalityType.MODELESS);
    JPanel p = new JPanel(new BorderLayout(0, 10)); p.setBackground(new Color(16, 28, 64)); p.setBorder(BorderFactory.createEmptyBorder(14, 14, 10, 14));
    JLabel head = new JLabel(I18n.t("ui.box.head"), SwingConstants.CENTER); head.setForeground(new Color(0xf2ead8)); p.add(head, BorderLayout.NORTH);
    JPanel row = new JPanel(new GridLayout(1, ALL.length, 12, 0)); row.setOpaque(false);
    for (Box b : ALL) {
      JPanel c = new JPanel(new BorderLayout(0, 6)); c.setOpaque(false);
      JLabel cov = coverLabel(b, 230); cov.setHorizontalAlignment(SwingConstants.CENTER); c.add(cov, BorderLayout.CENTER);
      JLabel t = new JLabel("<html><div style='text-align:center;width:150px'>" + b.title() + "</div></html>", SwingConstants.CENTER);
      t.setForeground(new Color(0xf2ead8)); t.setFont(t.getFont().deriveFont(11f)); c.add(t, BorderLayout.SOUTH);
      row.add(c);
    }
    p.add(row, BorderLayout.CENTER);
    JButton close = new ccue.ui.ReadableButton(I18n.t("ui.module.close")); close.addActionListener(e -> d.dispose());
    JPanel s = new JPanel(new FlowLayout(FlowLayout.CENTER)); s.setOpaque(false); s.add(close); p.add(s, BorderLayout.SOUTH);
    d.setContentPane(p); d.pack(); d.setLocationRelativeTo(w); d.setVisible(true);
  }
}
