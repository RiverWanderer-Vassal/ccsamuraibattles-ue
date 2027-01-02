// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.swing.*;

/** Find a copy is core's window with the three shop links for the player's country (core standard "Find a copy").
 *  FindCopyCheck [OUT.png] [-Dccue.country=GB]: opens it, prints each box's links, checks the window holds a link per
 *  shop and the GMT page is the game's, saves a picture. Prints ALL OK. Needs a display (xvfb-run). */
public final class FindCopyCheck {
  public static void main(String[] a) throws Exception {
    int bad = 0;
    for (Boxes.Box b : Boxes.ALL) {
      ccue.ui.Boxes.Box c = b.core();
      System.out.println("BOX " + b.id + " gmt " + c.url + " | bgg " + c.bgg + " | search " + c.search);
      System.out.println("  BoardGamePrices " + ccue.ui.Boxes.pricesUrl(c.search));
      System.out.println("  GeekMarket " + ccue.ui.Boxes.geekMarketUrl(c.bgg));
      System.out.println("  eBay " + ccue.ui.Boxes.ebayUrl(c.search));
      if (c.search == null || c.bgg <= 0) { System.out.println("FAIL no search words or BoardGameGeek id"); bad++; }
    }
    if (!Boxes.gmtUrl().contains("p-973-commands-colors-samurai-battles-2nd-printing")) { System.out.println("FAIL GMT page " + Boxes.gmtUrl()); bad++; }
    final JDialog[] d = new JDialog[1];
    SwingUtilities.invokeAndWait(() -> { Boxes.show(null); for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isShowing()) d[0] = (JDialog) w; });
    Thread.sleep(1500);
    if (d[0] == null) { System.out.println("FAIL no window"); System.exit(1); }
    final int[] links = { 0 }; final StringBuilder names = new StringBuilder();
    SwingUtilities.invokeAndWait(() -> walk(d[0].getContentPane(), links, names));
    System.out.println("WINDOW \"" + d[0].getTitle() + "\" links:" + names);
    for (String s : new String[] { "BoardGamePrices", "GeekMarket", "eBay" }) if (names.indexOf(s) < 0) { System.out.println("FAIL no " + s + " link"); bad++; }
    if (a.length > 0) {
      SwingUtilities.invokeAndWait(() -> {
        BufferedImage im = new BufferedImage(d[0].getWidth(), d[0].getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics(); d[0].paint(g); g.dispose();
        try { javax.imageio.ImageIO.write(im, "png", new File(a[0])); } catch (Exception e) { throw new RuntimeException(e); }
      });
    }
    System.out.println(bad == 0 ? "ALL OK" : "FAILED " + bad);
    System.exit(bad == 0 ? 0 : 1);
  }
  static void walk(Container c, int[] n, StringBuilder names) {
    for (Component k : c.getComponents()) {
      if (k instanceof JLabel && ((JLabel) k).getText() != null && ((JLabel) k).getText().contains("<u>")) { n[0]++; names.append(' ').append(((JLabel) k).getText().replaceAll("<[^>]+>", "")); }
      if (k instanceof Container) walk((Container) k, n, names);
    }
  }
}
