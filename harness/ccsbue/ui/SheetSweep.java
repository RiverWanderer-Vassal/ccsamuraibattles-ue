// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * The browser's GMT view over every battle: SetupSheet.check finds nothing it cannot draw, and each sheet renders.
 * SheetSweep <out dir> <code>… (pictures written for the codes given; "ALL" sweeps the catalogue without pictures).
 */
public final class SheetSweep {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    new File(a[0]).mkdirs();
    int bad = 0, n = 0;
    java.util.List<String> codes = new java.util.ArrayList<>();
    for (int i = 1; i < a.length; i++) if (a[i].equals("ALL")) { for (File f : new File("engine/src/ccsbue/scenarios").listFiles()) if (f.getName().matches("[A-Z]+\\d+\\.txt")) codes.add(f.getName().replace(".txt", "")); } else codes.add(a[i]);
    java.util.Collections.sort(codes);
    for (String c : codes) {
      Game g = new Game(Scenario.parse(Scenarios.text(c))); n++;
      java.util.List<String> p = SetupSheet.check(g);
      if (!p.isEmpty()) { bad++; System.out.println("SHEET " + c + " " + p); }
      java.awt.image.BufferedImage im = SetupSheet.render(g, 1600, false, false, null);
      if (a.length < 12) ImageIO.write(im, "png", new File(a[0], "sheet_" + c + ".png"));
    }
    int clashes = ccue.ui.SheetMap.CLASHES.get(), strays = ccue.ui.SheetMap.STRAYS.get();   // core v0.168.0 / v0.169.0: expect 0 and 0
    System.out.println("RESULT " + (bad == 0 && clashes == 0 && strays == 0 ? "OK" : "FAIL") + " sheets " + n + " battles, " + bad + " with problems, " + clashes + " clashes, " + strays + " stray names");
    System.exit(0);
  }
}
