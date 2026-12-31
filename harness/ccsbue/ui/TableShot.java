// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** The card table alone at 2x, after N random steps of a battle: TableShot OUT.png [scenario] [steps]. xvfb-run. */
public final class TableShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    String code = a.length > 1 ? a[1] : "G15"; int steps = a.length > 2 ? Integer.parseInt(a[2]) : 0;
    Game g = new Game(Scenario.parse(Scenarios.text(code)), new Random(3));
    g.start(Collections.emptySet());
    RandomPlayer rp = new RandomPlayer(new Random(5));
    String stop = System.getProperty("stop", "");
    for (int i = 0; i < steps && g.decision() != null; i++) { try { g.apply(rp.choose(g)); } catch (RuntimeException e) { } }
    if (!stop.isEmpty()) for (int i = 0; i < 4000 && g.decision() != null; i++) {
      boolean hit = stop.equals("dragon") ? (g.dragonPlayed(ccue.engine.Side.TOP) != null || g.dragonPlayed(ccue.engine.Side.BOTTOM) != null) : !g.cardDice().isEmpty();
      if (hit) break; try { g.apply(rp.choose(g)); } catch (RuntimeException e) { }
    }
    Standalone st = new Standalone(g);
    SwingUtilities.invokeAndWait(() -> {
      try {
        st.panel = new GamePanel(st);
        JFrame f = new JFrame(); f.add(st.panel); f.setSize(1600, 1000); f.setVisible(true);
        f.validate();
        Component t = st.panel.cardTable(); t.validate(); t.doLayout();
        BufferedImage im = new BufferedImage(t.getWidth() * 2, t.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = im.createGraphics(); g2.scale(2, 2); t.paint(g2); g2.dispose();
        ImageIO.write(im, "png", new File(a[0]));
        System.out.println("table " + t.getWidth() + "x" + t.getHeight());
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    System.exit(0);
  }
}
