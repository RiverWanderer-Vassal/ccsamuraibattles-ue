// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Screenshots of a scenario after N random steps: java -Djava.awt.headless=true -Dccsbue.art=art ... Shot CODE STEPS OUT.png [solo] */
public final class Shot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    if (System.getProperty("hand") != null) java.util.prefs.Preferences.userRoot().node("ccsbue/hand").put("layout", System.getProperty("hand"));   // -Dhand=ROW|BAND|COLUMN|AUTO (kept on this computer)
    if (System.getProperty("yuki") != null) ViewOptions.setQuiet(ViewOptions.Opt.YUKI_DRAGON_DECK, true);
    SwingUtilities.invokeAndWait(() -> {
      try {
        Scenario sc = Scenario.parse(Scenarios.all().get(a[0]));
        Game g = new Game(sc, new Random(7));
        Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.setSize(1440, 810); Standalone.layout(s.panel);
        g.start(); s.panel.refresh();
        RandomPlayer rp = new RandomPlayer(new Random(11));
        int n = Integer.parseInt(a[1]);
        for (int i = 0; i < n && g.phase() != Game.Phase.OVER; i++) { try { g.apply(rp.choose(g)); } catch (IllegalArgumentException e) { i--; } }
        if (System.getProperty("cw") != null)   // go on to the next battle with dice on show and a decision about it
          for (int i = 0; i < 2000 && g.phase() != Game.Phase.OVER; i++) {
            Decision dd = g.decision();
            if (g.rolls.size() > g.battleRollStart && g.rolls.size() > g.turnRollStart && dd != null && dd.kind != Decision.Kind.PLAY_CARD && (dd.kind != Decision.Kind.COMBAT || !dd.pieces.isEmpty())) break;
            try { g.apply(rp.choose(g)); } catch (IllegalArgumentException e) { }
          }
        String stop = System.getProperty("stop");   // go on to a decision of this kind (e.g. IGNORE_FLAGS, RETREAT)
        if (stop != null) for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER && (g.decision() == null || !g.decision().kind.name().equals(stop)); i++) { try { g.apply(rp.choose(g)); } catch (IllegalArgumentException e) { } }
        BoardCanvas.planSync = true;
        s.panel.refresh();
        Decision d = g.decision();
        if (d != null && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && !d.pieces.isEmpty()) { s.panel.board.selected = d.pieces.get(0); s.panel.refresh(); }
        Standalone.layout(s.panel); s.panel.refresh(); Standalone.layout(s.panel);
        String hw = System.getProperty("handw");   // widen the hand column (its divider)
        if (hw != null) for (Component k : s.panel.getComponents()) if (k instanceof JSplitPane) { ((JSplitPane) k).setDividerLocation(Integer.parseInt(hw)); s.panel.validate(); s.panel.doLayout(); Standalone.layout(s.panel); }
        BufferedImage im = new BufferedImage(1440, 810, BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = im.createGraphics(); s.panel.printAll(gr); gr.dispose();
        ImageIO.write(im, "png", new File(a[2]));
        System.out.println(d);
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    System.exit(0);
  }
}
