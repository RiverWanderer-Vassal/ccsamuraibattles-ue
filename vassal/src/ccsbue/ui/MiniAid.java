// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccsbue.engine.Board.*;
import ccsbue.engine.Types.*;
import java.util.*;

/**
 * The compact unit and terrain aid shown on hover: in the spirit of the CCSB Reference Card — a name band in the unit's
 * symbol colour (green circle, blue triangle, red square) with its blocks, then one row with its movement, ranged
 * weapons, Close Combat dice and retreat per flag, followed by its notes (swords ignored, H&F, flags).
 */
public final class MiniAid {
  private MiniAid() {}

  static String symbolColour(Symbol s) { return s == Symbol.CIRCLE ? "#3f9a3a" : s == Symbol.TRIANGLE ? "#2f7fd0" : s == Symbol.SQUARE ? "#c0302a" : "#333333"; }
  static String th(String s) { return "<td bgcolor='#d9d9d9' align=center><font size=2><i>" + s + "</i></font></td>"; }
  static String td(String s) { return "<td align=center><b>" + s + "</b></td>"; }

  /** Name band, blocks, and the unit's values (before terrain, cards and leaders). */
  public static String unit(Game gm, Piece u) {
    Kind k = u.kind;
    StringBuilder sb = new StringBuilder();
    sb.append("<table cellspacing=0 cellpadding=2 border=0><tr><td bgcolor='").append(symbolColour(k.symbol)).append("' nowrap><b><font color='white'>")
      .append(I18n.piece(gm, u)).append("</font></b></td><td nowrap>&nbsp;<font size=4>");
    int full = Math.max(u.startBlocks, u.blocks);
    for (int i = 0; i < full; i++) sb.append(i < u.blocks ? "&#x25A0;" : "<font color='#aaaaaa'>&#x25A1;</font>");
    sb.append("</font></td></tr></table>");
    String move = k.bodyguard() ? "0" : k.moveBattle < k.move ? (k.moveBattle == 0 ? I18n.t("ui.aid.moveNoBattle", k.move) : I18n.t("ui.aid.moveBattle", k.move, k.moveBattle)) : String.valueOf(k.move);
    String ranged = !k.missile() ? "–" : k.arquebus() ? I18n.t("ui.aid.rangedAA") : I18n.t("ui.aid.ranged", k.range, k.hold, k.moved);
    String cc = k.bodyguard() ? I18n.t("ui.aid.ccBodyguard") : String.valueOf(k.cc);
    String retreat = k.bodyguard() ? "–" : I18n.t("ui.aid.retreatHf", k.retreat, k == Kind.LI ? I18n.t("ui.aid.hfTotal", 2) : I18n.t("ui.aid.hfPerHex", k.honorPerHex()));
    sb.append("<table cellspacing=1 cellpadding=2 border=0><tr>").append(th(I18n.t("ui.aid.colMove"))).append(th(I18n.t("ui.aid.colRanged")))
      .append(th(I18n.t("ui.aid.colClose"))).append(th(I18n.t("ui.aid.colRetreat")))
      .append("</tr><tr>").append(td(move)).append(td(ranged)).append(td(cc)).append(td(retreat)).append("</tr></table>");
    List<String> notes = new ArrayList<>();
    if (k.symbol == Symbol.SQUARE) notes.add(I18n.t("ui.aid.ignoreFlag"));
    if (k.cavalry()) notes.add(I18n.t("ui.aid.stature"));
    if (k.symbol == Symbol.SQUARE) notes.add(I18n.t("ui.aid.rankSquare"));
    if (k.symbol == Symbol.TRIANGLE) notes.add(I18n.t("ui.aid.rankTriangle"));
    if (k.bow()) notes.add(I18n.t("ui.aid.bow"));
    if (k.arquebus()) notes.add(I18n.t("ui.aid.arquebus"));
    if (k.cavalry() && k.samurai()) notes.add(I18n.t("ui.aid.cavalryHf"));
    if (k == Kind.LI) notes.add(I18n.t("ui.aid.levies"));
    if (k.bodyguard()) notes.add(I18n.t("ui.aid.bodyguard"));
    if (k.noDachi()) notes.add(I18n.t("ui.aid.noDachi"));
    if (u.special != null) notes.add(I18n.t("ui.aid.special", u.special));
    Piece l = gm.attachedLeader(u);
    if (l != null) notes.add(I18n.t("ui.aid.leader", I18n.piece(gm, l)));
    if (!notes.isEmpty()) sb.append("<font size=2>• ").append(String.join("<br>• ", notes)).append("</font>");
    return sb.toString();
  }

  /** Terrain: its name and how it affects movement and battle. */
  public static String terrain(Game gm, Hex h) {
    Terrain t = gm.board.terrain(h);
    ccue.ui.TerrainByRule.Shown sh = TerrainNames.of(gm, h);   // as a special rule names it (core TerrainByRule)
    StringBuilder sb = new StringBuilder("<b>").append(sh.title).append("</b>");
    if (sh.note != null) sb.append(" <font size=2><i>").append(sh.note).append("</i></font>");
    if (I18n.has("ui.aid.terrain." + t.name())) sb.append("<br><font size=2>").append(I18n.t("ui.aid.terrain." + t.name())).append("</font>");
    if (gm.board.blocked(h)) sb.append("<br><font size=2>").append(I18n.t("ui.aid.impassable")).append("</font>");
    return sb.toString();
  }
}
