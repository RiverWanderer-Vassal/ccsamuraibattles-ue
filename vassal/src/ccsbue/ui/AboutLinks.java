// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import java.awt.*;
import javax.swing.*;
import javax.swing.event.HyperlinkEvent;

/**
 * Clickable links in About's line (Mark, 12 Dec 2026: "Produced under GMT Games' Fan Creation Policy", the policy's name
 * an embedded link). Core's FrontDoor.about sets the line in a JLabel, whose links cannot be clicked; this swaps that
 * label for an HTML pane of the same look whose links open in the browser. Possibly core (cc-ue-core docs/seeding.md):
 * FrontDoor could take links in AboutSpec.line itself.
 */
public final class AboutLinks {
  private AboutLinks() {}
  /** GMT Games' Fan Creation Policy. */
  public static final String POLICY_URL = "https://www.gmtgames.com/t-licensing.aspx";
  /** The policy's name as a link, for About's line. */
  public static final String POLICY_LINK = "<a href='" + POLICY_URL + "'>Fan Creation Policy</a>";
  static final int WIDTH = 500;

  /** In the About dialog {@code d}, makes the links of the line that holds an {@code <a href} clickable. */
  public static void apply(JDialog d) {
    if (d == null) return;
    JLabel l = find(d.getContentPane());
    if (l == null) return;
    String html = l.getText();
    String body = html.replaceFirst("(?is)^<html><body[^>]*>", "").replaceFirst("(?is)</body></html>$", "");
    Color fg = l.getForeground(); Font f = l.getFont();
    JEditorPane p = new JEditorPane("text/html", "<html><body style='margin:0;text-align:center;color:" + hex(fg)
        + ";font-family:" + f.getFamily() + ";font-size:" + f.getSize() + "pt'>" + body.replace("<a href=", "<a style='color:#d9a520' href=") + "</body></html>");
    p.setEditable(false); p.setOpaque(false); p.setBorder(null); p.setFocusable(false);
    p.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    p.addHyperlinkListener(e -> {
      if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) VASSAL.tools.BrowserSupport.openURL(e.getURL().toString());
    });
    p.setSize(WIDTH, Short.MAX_VALUE);
    p.setPreferredSize(new Dimension(WIDTH, p.getPreferredSize().height));
    Container parent = l.getParent();
    int i = indexOf(parent, l);
    parent.remove(i); parent.add(p, i);
    Point at = d.getLocation(); Dimension was = d.getSize();
    d.pack();
    d.setLocation(at.x + (was.width - d.getWidth()) / 2, at.y);
  }
  static JLabel find(Container c) {
    for (Component k : c.getComponents()) {
      if (k instanceof JLabel && ((JLabel) k).getText() != null && ((JLabel) k).getText().contains("<a href")) return (JLabel) k;
      if (k instanceof Container) { JLabel l = find((Container) k); if (l != null) return l; }
    }
    return null;
  }
  static int indexOf(Container p, Component c) {
    for (int i = 0; i < p.getComponentCount(); i++) if (p.getComponent(i) == c) return i;
    return -1;
  }
  static String hex(Color c) { return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue()); }
}
