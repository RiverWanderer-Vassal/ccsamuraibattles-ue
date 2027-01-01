// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.ui.ViewOptions.Opt;
import ccue.ui.GraphicsPower;

/**
 * Light graphics on slow computers (core v0.97.0 GraphicsPower; Mark, 17 Dec 2026: "not just allow - actually turn off
 * and grey out the option to switch it on") and the display options marked under their parent (core standard of
 * 14 Dec 2026), as CCA's check. No Vassal needed:
 *   java -cp "build/mod:<out>" ccsbue.ui.LightGraphicsCheck
 */
public final class LightGraphicsCheck {
  static int fails;
  public static void main(String[] a) {
    ViewOptions.setQuiet(Opt.FIGURES, true); ViewOptions.setQuiet(Opt.ANIMATION, true); ViewOptions.setQuiet(Opt.DICE_ON_BOARD, true);
    GraphicsPower.setMode(GraphicsPower.Mode.FULL);
    check("full: figures on", ViewOptions.on(Opt.FIGURES));
    GraphicsPower.setMode(GraphicsPower.Mode.LIGHT);
    for (Opt o : ViewOptions.HEAVY) check("light: " + o + " off", !ViewOptions.on(o) && ViewOptions.heavyOff(o));
    check("light: figures still chosen", ViewOptions.raw(Opt.FIGURES));
    check("light: a light option untouched (arrows)", ViewOptions.on(Opt.ARROWS) == ViewOptions.raw(Opt.ARROWS) && !ViewOptions.heavyOff(Opt.ARROWS));
    ViewOptions.setQuiet(Opt.ANIMATION, false); check("light: unticking a greyed option is still saved", !ViewOptions.raw(Opt.ANIMATION));
    ViewOptions.setQuiet(Opt.ANIMATION, true);
    check("light: tip says Light", ViewOptions.lightTip().contains("Light"));
    GraphicsPower.setMode(GraphicsPower.Mode.AUTO);
    check("auto, not judged slow: figures back", ViewOptions.on(Opt.FIGURES));
    GraphicsPower.measureNow(8, 8, g -> { try { Thread.sleep(60); } catch (InterruptedException e) { } });   // the one check on this computer found it slow (core v0.246.0)
    check("auto, this computer checked slow: light", !ViewOptions.on(Opt.FIGURES) && ViewOptions.lightTip().contains("too slowly"));
    GraphicsPower.measureNow(8, 8, g -> { });
    ViewOptions.setQuiet(Opt.COMBAT_WINDOW, false); check("no combat window: where the dice go greyed", !ViewOptions.parentOn(Opt.DICE_ON_BOARD) && !ViewOptions.parentOn(Opt.RING_DICE));
    ViewOptions.setQuiet(Opt.COMBAT_WINDOW, true); check("combat window: where the dice go open", ViewOptions.parentOn(Opt.DICE_ON_BOARD));
    for (String k : new String[] { "ui.light.pref", "ui.light.AUTO", "ui.light.FULL", "ui.light.LIGHT", "ui.light.menu", "ui.light.now", "ui.light.tipSet", "ui.light.tipSlow" })
      check(k + " has words", I18n.has(k));
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
  static void check(String what, boolean ok) { if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
}
