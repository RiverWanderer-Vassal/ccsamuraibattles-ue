// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.Scenario;
import java.awt.*;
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
    public final String id, art, url, search; public final int bgg; final String[] needs;
    Box(String id, String art, String url, int bgg, String search, String... needs) { this.id = id; this.art = art; this.url = url; this.bgg = bgg; this.search = search; this.needs = needs; }
    public String title() { return I18n.t("ui.box." + id); }
    public BufferedImage cover() { return Art.get(art); }
    /** The other boxes GMT says this one needs. */
    public List<Box> needs() { List<Box> l = new ArrayList<>(); for (String n : needs) l.add(byId(n)); return l; }
    /** This box as core's (the shop links come from its search words and BoardGameGeek id). */
    public ccue.ui.Boxes.Box core() { return new ccue.ui.Boxes.Box(title(), cover(), url, search, bgg); }
  }
  public static final Box[] ALL = {
    new Box("base", "box cover.JPG", "https://www.gmtgames.com/p-973-commands-colors-samurai-battles-2nd-printing.aspx", 259066, "Commands & Colors Samurai Battles"),
  };
  /** The game's page at GMT (the one copy of the address; the About picture opens it too). */
  public static String gmtUrl() { return ALL[0].url; }
  static Box byId(String id) { for (Box b : ALL) if (b.id.equals(id)) return b; return null; }

  /** The GMT box a scenario comes from, or null (community scenarios). */
  public static Box of(Scenario s) {
    String c = s == null ? "" : s.collection;
    return c.equals("GMT Base Game") ? byId("base") : null;
  }

  /** A cover at the given height, opening the box's GMT page when clicked (core's coverLabel). */
  public static JLabel coverLabel(Box b, int h) { return ccue.ui.Boxes.coverLabel(b.core(), h, I18n.t("ui.box.open", b.title())); }

  /** Find a copy: core's window (core standard "Find a copy", as Ancients and Medieval): the box opening its GMT page,
   *  with BoardGamePrices, GeekMarket and eBay for the player's country under it. */
  public static void show(Component near) {
    List<ccue.ui.Boxes.Box> l = new ArrayList<>(); for (Box b : ALL) l.add(b.core());
    ccue.ui.Boxes.show(near, I18n.t("ui.box.title"), I18n.t("ui.box.head"), I18n.t("ui.module.close"),
        b -> I18n.t("ui.box.open", b.title), site -> I18n.t("ui.box.linkTip", site), l);
  }
}
