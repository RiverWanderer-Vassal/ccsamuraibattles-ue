// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;
import ccue.engine.Side;

import ccsbue.engine.*;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Board.Terrain;
import ccsbue.engine.Types.Kind;
import java.util.*;

/**
 * The battle browser's map tours (core standard "The scenario browser", as CCN UE's chooser tours, Mark 4 and 12 Nov
 * 2026), made from the scenario itself so every battle has them: {@link #UNITS} one step per unit type on the
 * battlefield, {@link #LEADERS} one per Leader, {@link #TERRAIN} one per kind of terrain, each lit, with its card; and
 * {@link #OBJECTIVES} the Victory Banner objectives one at a time, then each special rule, lighting the terrain it names.
 */
public final class Tour {
  private Tour() {}
  public static final int UNITS = 0, LEADERS = 1, TERRAIN = 2, OBJECTIVES = 3;
  /** The tours' names as the browser's buttons show them. */
  public static final String[] NAMES = { "units", "leaders", "terrain", "objectives" };

  /** One step: the hexes it lights, its text (HTML body), and the card shown beside it (HTML, or ""). */
  public static final class Step {
    public final List<Hex> lit; public final String text, card;
    Step(List<Hex> lit, String text, String card) { this.lit = lit; this.text = text; this.card = card == null ? "" : card; }
  }

  public static List<Step> steps(Game g, int mode) {
    switch (mode) {
      case UNITS: return units(g);
      case LEADERS: return leaders(g);
      case TERRAIN: return terrain(g);
      default: return objectives(g);
    }
  }

  static List<Side> sides(Game g) { Side f = g.scenario.first == null ? Side.BOTTOM : g.scenario.first; return Arrays.asList(f, f.other()); }

  /** Each unit type of each side, in the order the side's units stand from left to right. */
  static List<Step> units(Game g) {
    List<Step> l = new ArrayList<>();
    for (Side sd : sides(g)) {
      Map<Kind, List<Piece>> by = new LinkedHashMap<>();
      List<Piece> ps = new ArrayList<>(); for (Piece p : g.pieces()) if (p.side == sd && !p.gone && !p.isLeader() && p.hex != null) ps.add(p);
      ps.sort(Comparator.comparingInt((Piece p) -> p.hex.x()).thenComparingInt(p -> p.hex.r));
      for (Piece p : ps) by.computeIfAbsent(p.kind, k -> new ArrayList<>()).add(p);
      for (Map.Entry<Kind, List<Piece>> e : by.entrySet()) {
        List<Hex> lit = new ArrayList<>(); for (Piece p : e.getValue()) lit.add(p.hex);
        Piece first = e.getValue().get(0);
        String t = I18n.t("ui.tour.unitStep", I18n.kind(e.getKey()), I18n.side(g, sd), e.getValue().size(), first.startBlocks);
        l.add(new Step(lit, t, MiniAid.unit(g, first)));
      }
    }
    return l;
  }

  /** Each Leader in turn: who he is with, or that he stands alone. */
  static List<Step> leaders(Game g) {
    List<Step> l = new ArrayList<>();
    for (Side sd : sides(g)) for (Piece p : g.pieces()) {
      if (p.side != sd || p.gone || !p.isLeader() || p.hex == null) continue;
      Piece u = g.unitAt(p.hex);
      String t = I18n.t("ui.tour.leaderStep", I18n.piece(g, p), I18n.side(g, sd)) + " " + (u == null ? I18n.t("ui.tour.leaderAlone") : I18n.t("ui.tour.leaderWith", I18n.piece(g, u)));
      l.add(new Step(Collections.singletonList(p.hex), t, ""));
    }
    if (l.isEmpty()) l.add(new Step(Collections.emptyList(), I18n.t("ui.tour.noLeaders"), ""));
    return l;
  }

  /** Each kind of terrain on the battlefield (open ground left out). */
  static List<Step> terrain(Game g) {
    // by kind, and a kind a special rule names apart (Lake Yogo beside an ordinary river; core TerrainByRule)
    Map<String, List<Hex>> by = new TreeMap<>();
    for (Hex h : g.board.allHexes()) { Terrain t = g.board.terrain(h); if (t != Terrain.CLEAR) by.computeIfAbsent(String.format("%02d", t.ordinal()) + TerrainNames.title(g, h), k -> new ArrayList<>()).add(h); }
    List<Step> l = new ArrayList<>();
    for (Map.Entry<String, List<Hex>> e : by.entrySet())
      l.add(new Step(e.getValue(), "<b>" + TerrainNames.title(g, e.getValue().get(0)) + "</b>: " + I18n.t("ui.tour.terrainStep", e.getValue().size()), MiniAid.terrain(g, e.getValue().get(0))));
    if (l.isEmpty()) l.add(new Step(Collections.emptyList(), I18n.t("ui.tour.noTerrain"), ""));
    return l;
  }

  /** The Victory Banner objectives one at a time, then each special rule, lighting the terrain it names. */
  static List<Step> objectives(Game g) {
    Scenario sc = g.scenario; List<Step> l = new ArrayList<>();
    LinkedHashSet<Integer> objs = new LinkedHashSet<>(); for (Side sd : sides(g)) objs.addAll(g.mapObjectives(sd));
    int n = objs.size(), k = 0;
    for (int i : objs) {
      Scenario.Objective o = sc.objectives.get(i);
      String what = I18n.t(o.required ? "ui.panel.objTipWin" : "perm".equals(o.mode) ? "ui.panel.objTipPerm" : "ui.panel.objTipTemp");
      String who = o.side == null ? I18n.t("ui.tour.objBoth") : I18n.side(g, o.side);
      l.add(new Step(g.objectiveHexes(i), "<b>" + I18n.t("ui.tour.objGroup", ++k, n) + "</b> " + what + (o.banners > 1 ? " ×" + o.banners : "") + " (" + who + ")", ""));
    }
    if (sc.specialRules.isEmpty()) l.add(new Step(Collections.emptyList(), I18n.t("ui.tour.noRules"), ""));
    for (int i = 0; i < sc.specialRules.size(); i++) {
      String spec = GamePanel.ruleTerrain(sc.specialRules.get(i).toLowerCase(Locale.ROOT));
      List<Hex> lit = new ArrayList<>();
      for (String tok : spec.split("\\s+")) for (Hex h : g.board.allHexes()) {
        Terrain t = g.board.terrain(h);
        if (tok.equals("RIVER") ? t == Terrain.RIVER || t == Terrain.FORD || t == Terrain.BRIDGE : GamePanel.terrainToken(tok, t)) if (!lit.contains(h)) lit.add(h);
      }
      l.add(new Step(lit, I18n.t("ui.tour.rule", i + 1, I18n.text().scenarioPart(sc, "rule." + (i + 1))), ""));
    }
    return l;
  }
}
