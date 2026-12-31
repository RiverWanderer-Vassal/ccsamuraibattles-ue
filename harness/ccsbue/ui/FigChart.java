// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Every unit type and Leader, both armies, in the Figures view: FigChart OUT.png [CODE] (no CODE: the chart; CODE: that battle). */
public final class FigChart {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setPieceKey(System.getProperty("pieces", "FIGURES"));
    ViewOptions.setQuiet(ViewOptions.Opt.STRENGTH, true);
    if (System.getProperty("bases") != null) ViewOptions.setQuiet(ViewOptions.Opt.FIGURE_BASES, Boolean.getBoolean("bases"));
    if (System.getProperty("strength") != null) ViewOptions.setQuiet(ViewOptions.Opt.STRENGTH, Boolean.getBoolean("strength"));
    if (System.getProperty("icons") != null) ViewOptions.setQuiet(ViewOptions.Opt.FIGURE_ICONS, Boolean.getBoolean("icons"));
    if (System.getProperty("leaderIcons") != null) ViewOptions.setQuiet(ViewOptions.Opt.FIGURE_LEADER_ICONS, Boolean.getBoolean("leaderIcons"));
    String text;
    if (a.length > 1) text = Scenarios.all().get(a[1]);
    else {
      StringBuilder s = new StringBuilder("code: CHART\ncollection: Chart\nname: Every unit\nboard: 12 5\nside: TOP Red cards=5 dragons=3 honor=5 colour=red\nside: BOTTOM Blue cards=5 dragons=3 honor=5 first colour=blue\nbanners: 5\n");
      String[] k = { "SSPC", "SBC", "SSP", "SB", "SN", "SND", "ASP", "AB", "AA", "LI", "BG" };
      String[] red = { "Red-SSpC.png", "Red-SBC.png", "Red-SSp2.png", "Red-SSB2.png", "unit_red_naginata.png", "unit_red_nodachi.png", "Red-ASP.png", "Red-AB.png", "Red-AA.png", "Red-LI.png", "Bodyguard.png" };
      String[] blue = { "Samurai_Spearmen_Cavalry.png", "Samurai_Bowmen_Cavalry.png", "Samurai_Spearmen_v5.png", "Samurai_Bowmen.png", "unit_blue_naginata.png", "unit_blue_nodachi.png", "Ashigaru_Spearmen.png", "Ashigaru_Bowmen.png", "Ashigaru_Arquebusiers.png", "Levies_Irregular_Infantry.png", "Bodyguard_Blue.png" };
      for (int i = 0; i < k.length; i++) { s.append("unit: TOP ").append(k[i]).append(' ').append(i + 1).append(",1 art=").append(red[i]).append("\n"); s.append("unit: BOTTOM ").append(k[i]).append(' ').append(i + 1).append(",5 art=").append(blue[i]).append("\n"); }
      s.append("leader: TOP FOOT 2,2\nleader: TOP MOUNTED 4,2\nunit: TOP BG 6,2 art=Bodyguard.png\nleader: TOP COMMANDER 6,2 art=Army_Leader.png\ntile: 6,2 CommandTent-166-163.png 0\nleader: TOP FOOT 7,3 name=Commander art=Army_Leader.png\nunit: TOP SSP 9,2 art=Red-SSp2.png\nleader: TOP FOOT 9,2\nunit: TOP SSPC 11,2 art=Red-SSpC.png\nleader: TOP MOUNTED 11,2\n");
      s.append("leader: BOTTOM FOOT 2,4\nleader: BOTTOM MOUNTED 4,4\nunit: BOTTOM BG 6,4 art=Bodyguard_Blue.png\nleader: BOTTOM COMMANDER 6,4 art=Army_Leader_Blue.png\ntile: 6,4 CommandTent-166-163.png 0\nunit: BOTTOM SSP 9,4 art=Samurai_Spearmen_v5.png\nleader: BOTTOM FOOT 9,4\nunit: BOTTOM SSPC 11,4 art=Samurai_Spearmen_Cavalry.png\nleader: BOTTOM MOUNTED 11,4\n");
      text = s.toString();
    }
    final String t = text; int W = Integer.getInteger("w", 2600), H = Integer.getInteger("h", 1100);
    SwingUtilities.invokeAndWait(() -> {
      try {
        Scenario sc = Scenario.parse(t);
        Game g = new Game(sc, new Random(7));
        Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.setSize(W, H); Standalone.layout(s.panel);
        g.start(); s.panel.refresh(); Standalone.layout(s.panel); s.panel.refresh();
        BoardCanvas b = s.panel.board;
        BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = im.createGraphics(); b.printAll(gr); gr.dispose();
        ImageIO.write(im, "png", new File(a[0]));
        System.out.println("board " + b.getWidth() + "x" + b.getHeight());
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    System.exit(0);
  }
}
