// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Board.Terrain;

/**
 * Terrain a scenario's special rule changes, named as the rule does (core standard "Terrain a special rule changes is
 * described by that rule", v0.210.1; Mark, 31 Dec 2026), through core {@link ccue.ui.TerrainByRule}. In Samurai Battles:
 * <ul>
 * <li>plain swaps (rivers made fordable, fences as palisades, shallow fords as open ground): the tile's own name;</li>
 * <li>effect changed: "All hill hexes are impassable" (G04, G26, MY06; scenario option IMPASSABLE_HILLS): Hill, "In this
 *     battle";</li>
 * <li>named by the rule: "Lake Yogo is impassible (river hexes mark the boundaries)" (MY04, MY05): Lake Yogo, "Plays as
 *     River".</li>
 * </ul>
 * The pieces list keeps the tiles' own names (the standard).
 */
public final class TerrainNames {
  private TerrainNames() { }

  /** The words for one hex. */
  public static ccue.ui.TerrainByRule.Shown of(Game g, Hex h) {
    Terrain t = g.board.terrain(h);
    String tile = I18n.t("terrain." + t.name());
    String rule = null; boolean changed = false;
    if (t == Terrain.HILL && g.scenario.option("IMPASSABLE_HILLS")) changed = true;
    if (t == Terrain.RIVER && ("MY04".equals(g.scenario.code) || "MY05".equals(g.scenario.code))) rule = I18n.t("terrain.rule.lakeYogo");
    return ccue.ui.TerrainByRule.of(tile, rule, changed, (k, a) -> I18n.has(k) ? I18n.t(k, a) : null);
  }
  /** The title alone (a tour's or a list's heading). */
  public static String title(Game g, Hex h) { return of(g, h).title; }
}
