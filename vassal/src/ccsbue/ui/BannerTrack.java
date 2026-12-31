// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Game;
import ccsbue.engine.Piece;
import ccsbue.engine.Scenario;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * A side's Victory Banner track: core {@code ccue.ui.BannerTrack} (v0.124.0) with Samurai Battles' slots, opened by
 * clicking the banner count on its bar. In the order won, the block of each enemy unit eliminated (with its strength when
 * the step that eliminated it began, on its army's colour) or leader lost, a banner for anything else (words on hover), the
 * turn under each; past a faint line the temporary objective banners held now; then the banners still to win.
 */
final class BannerTrack {
  private BannerTrack() { }

  static void toggle(Component near, GamePanel panel, Side s) {
    if (panel.c.game() == null) return;
    ccue.ui.BannerTrack.toggle(near, panel, s, host(panel, s));
  }
  static void refreshAll() { ccue.ui.BannerTrack.refreshAll(); }
  static void closeAll() { ccue.ui.BannerTrack.closeAll(); }

  static ccue.ui.BannerTrack.Host host(GamePanel panel, Side s) {
    return new ccue.ui.BannerTrack.Host() {
      Game g() { return panel.c.game(); }
      @Override public String title() { Game g = g(); return I18n.t("ui.track.title", g == null ? "" : I18n.side(g, s)); }
      @Override public Color sideColor() { return panel.board.sideColor(s); }
      @Override public int needed() { Game g = g(); return g == null ? 0 : g.bannersNeeded(s); }
      @Override public BufferedImage banner() { return BoardCanvas.bannerImage(g(), s); }
      @Override public boolean numeral() { return ViewOptions.pieces() != ccue.ui.PieceLook.Style.FIGURES; }   // the strength as the board shows it: the numeral but in Figures (core v0.199.0)
      @Override public void decorate(JDialog d) { d.getRootPane().putClientProperty("ccsbue.keep", true); }
      @Override public List<ccue.ui.BannerTrack.Slot> won() {
        Game g = g(); List<ccue.ui.BannerTrack.Slot> r = new ArrayList<>(); if (g == null) return r;
        List<Msg> log = g.bannerLog(s); List<int[]> info = g.bannerInfo(s);
        for (int i = 0; i < log.size(); i++) {
          Msg m = log.get(i); int[] in = i < info.size() ? info.get(i) : null;
          String under = in != null && in[0] > 0 ? I18n.t("ui.track.turn", (in[0] + 1) / 2) : null;
          Piece p = "banner.piece".equals(m.key) && m.args.length > 0 && m.args[0] instanceof Msg.P ? g.piece(((Msg.P) m.args[0]).id) : null;
          if (p != null) {
            boolean strength = !p.isLeader() && in != null && in[1] > 0;
            String tip = p.isLeader() ? I18n.t("ui.track.leader", I18n.piece(g, p)) : I18n.t("ui.track.unit", I18n.piece(g, p), in == null ? 0 : in[1]);
            r.add(ccue.ui.BannerTrack.Slot.unit(BoardCanvas.art(p), panel.board.armyColour(p), strength ? String.valueOf(in[1]) : null, under, tip));
          } else r.add(ccue.ui.BannerTrack.Slot.banner(under, I18n.r(g, m)));
        }
        int permanent = g.banners(s) - g.heldObjectiveBanners(s);   // any banner the log does not name
        while (r.size() < permanent) r.add(ccue.ui.BannerTrack.Slot.banner(null, I18n.t("ui.track.banner")));
        return r;
      }
      @Override public List<ccue.ui.BannerTrack.Slot> held() {
        Game g = g(); List<ccue.ui.BannerTrack.Slot> r = new ArrayList<>(); if (g == null) return r;
        for (int[] h : g.heldObjectives(s)) {
          String name = objectiveName(g, h[0]);
          for (int k = 0; k < h[1]; k++) r.add(ccue.ui.BannerTrack.Slot.held(null, name, I18n.t("ui.track.held", name)));
        }
        return r;
      }
    };
  }
  /** An objective's name: the terrain of its first hex (a castle, a village), else "Objective". */
  static String objectiveName(Game g, int i) {
    if (i < 0 || i >= g.scenario.objectives.size()) return I18n.t("ui.track.objective");
    Scenario.Objective o = g.scenario.objectives.get(i);
    if (o.terrain != null) return I18n.t("terrain." + o.terrain.name());
    for (Hex h : o.hexes) return TerrainNames.title(g, h);   // as a special rule names it (core TerrainByRule)
    return I18n.t("ui.track.objective");
  }
}
