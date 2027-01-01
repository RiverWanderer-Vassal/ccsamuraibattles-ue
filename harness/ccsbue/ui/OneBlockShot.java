// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** The One block view (core v0.238.0): a Leader of each kind beside foot and cavalry, both armies, alone too.
 *  OneBlockShot OUT.png [-Dtilt=true] [-Dpieces=ONE_BLOCK|BLOCK_ICONS|LABELS] [-Dw= -Dh=]. */
public final class OneBlockShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setPieceKey(System.getProperty("pieces", "ONE_BLOCK"));
    ViewOptions.setQuiet(ViewOptions.Opt.TILT, Boolean.getBoolean("tilt"));
    StringBuilder s = new StringBuilder("code: ONE\ncollection: Chart\nname: One block\nboard: 12 5\nside: TOP Red cards=5 dragons=3 honor=5 colour=red\nside: BOTTOM Blue cards=5 dragons=3 honor=5 first colour=blue\nbanners: 5\n");
    s.append("unit: TOP SSP 2,2 art=Red-SSp2.png\nleader: TOP FOOT 2,2\n");
    s.append("unit: TOP SSP 4,2 art=Red-SSp2.png\nleader: TOP MOUNTED 4,2\n");
    s.append("unit: TOP SSPC 6,2 art=Red-SSpC.png\nleader: TOP FOOT 6,2\n");
    s.append("unit: TOP SSPC 8,2 art=Red-SSpC.png\nleader: TOP MOUNTED 8,2\n");
    s.append("unit: TOP SSP 10,2 art=Red-SSp2.png\nunit: TOP SSPC 11,2 art=Red-SSpC.png\n");
    s.append("unit: BOTTOM SSP 2,4 art=Samurai_Spearmen_v5.png\nleader: BOTTOM FOOT 2,4\n");
    s.append("unit: BOTTOM SSP 4,4 art=Samurai_Spearmen_v5.png\nleader: BOTTOM MOUNTED 4,4\n");
    s.append("unit: BOTTOM SSPC 6,4 art=Samurai_Spearmen_Cavalry.png\nleader: BOTTOM FOOT 6,4\n");
    s.append("unit: BOTTOM SSPC 8,4 art=Samurai_Spearmen_Cavalry.png\nleader: BOTTOM MOUNTED 8,4\n");
    s.append("leader: BOTTOM FOOT 10,4\nleader: BOTTOM MOUNTED 11,4\n");
    final String t = s.toString(); int W = Integer.getInteger("w", 2200), H = Integer.getInteger("h", 1100);
    SwingUtilities.invokeAndWait(() -> {
      try {
        Game g = new Game(Scenario.parse(t), new Random(7));
        Standalone st = new Standalone(g); st.panel = new GamePanel(st); st.panel.setSize(W, H); Standalone.layout(st.panel);
        g.start(); st.panel.refresh(); Standalone.layout(st.panel); st.panel.refresh();
        BoardCanvas b = st.panel.board;
        System.out.println("tilting " + b.tilting() + " oneBlock " + ViewOptions.oneBlock());
        BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = im.createGraphics(); b.printAll(gr); gr.dispose();
        ImageIO.write(im, "png", new File(a[0]));
        System.out.println("board " + b.getWidth() + "x" + b.getHeight());
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    System.exit(0);
  }
}
