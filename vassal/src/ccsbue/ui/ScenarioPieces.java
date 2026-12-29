// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccue.engine.Side;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The scenario browser's Game pieces list (core standard "The scenario browser", Game pieces; core PiecesList, v0.157.0):
 * what to set out, counted from the scenario's opening position so it always matches the map: for each side its units
 * by type with their counts, the Leaders by name, then the terrain tiles by kind. Saved as a UTF-8 text file.
 */
final class ScenarioPieces extends ccue.ui.PiecesList {
  Game shown;
  void show(Game g) { shown = g; groups.clear(); if (g != null) build(g); revalidate(); repaint(); }

  void build(Game g) {
    for (Side sd : new Side[] { g.scenario.first, g.scenario.first.other() }) {
      Map<Types.Kind, Integer> by = new LinkedHashMap<>(); Map<Types.Kind, Piece> sample = new HashMap<>(); List<Piece> leaders = new ArrayList<>();
      int units = 0;
      for (Piece p : g.pieces()) {
        if (p.side != sd || p.gone || p.hex == null) continue;
        if (p.isLeader()) { leaders.add(p); continue; }
        units++; by.merge(p.kind, 1, Integer::sum); sample.putIfAbsent(p.kind, p);
      }
      List<Map.Entry<Types.Kind, Integer>> kinds = new ArrayList<>(by.entrySet());
      kinds.sort((a, b) -> b.getValue() - a.getValue());   // the commonest type first
      groups.add(new Group(I18n.side(g, sd) + " — " + I18n.t("ui.pieces.units", units) + (leaders.isEmpty() ? "" : " · " + I18n.t("ui.pieces.leaders", leaders.size())), INK, true));
      Group ug = new Group("", INK, false); groups.add(ug);
      for (Map.Entry<Types.Kind, Integer> e : kinds) {
        Piece p = sample.get(e.getKey()); String n = I18n.kind(e.getKey());
        ug.entries.add(new Entry(BoardCanvas.art(p), null, e.getValue(), I18n.t("ui.pieces.count", e.getValue(), n)).asBlock().named(n));
      }
      if (!leaders.isEmpty()) {
        Group lg = new Group(I18n.t("ui.pieces.leadersOf", I18n.side(g, sd), leaders.size()), INK, false); groups.add(lg);
        Map<String, Integer> nOf = new LinkedHashMap<>(); Map<String, Piece> firstOf = new HashMap<>();   // unnamed Leaders of one kind go on one line
        for (Piece l : leaders) { String n = I18n.piece(g, l); nOf.merge(n, 1, Integer::sum); firstOf.putIfAbsent(n, l); }
        for (Map.Entry<String, Integer> e : nOf.entrySet()) lg.entries.add(new Entry(BoardCanvas.art(firstOf.get(e.getKey())), null, e.getValue(), e.getKey()).asBlock().named(e.getKey()));
      }
    }
    // the terrain: each kind of tile the scenario places, by its picture, with how many
    Map<String, int[]> tiles = new LinkedHashMap<>(); Map<String, String> names = new HashMap<>();
    for (Map.Entry<Board.Hex, String[]> e : g.scenario.tiles.entrySet()) {
      String file = e.getValue()[0];
      tiles.computeIfAbsent(file, k -> new int[1])[0]++;
      names.putIfAbsent(file, I18n.text().raw("terrain." + g.board.terrain(e.getKey()).name()));
    }
    int n = 0; for (int[] c : tiles.values()) n += c[0];
    if (n > 0) {
      Group th = new Group(I18n.t("ui.pieces.terrain", n), INK, true); groups.add(th);
      Group tg = new Group("", INK, false); groups.add(tg);
      List<Map.Entry<String, int[]>> tl = new ArrayList<>(tiles.entrySet());
      tl.sort((a, b) -> { int c = names.get(a.getKey()).compareTo(names.get(b.getKey())); return c != 0 ? c : b.getValue()[0] - a.getValue()[0]; });
      for (Map.Entry<String, int[]> e : tl) {
        String file = e.getKey(), nm = names.get(file);
        java.awt.image.BufferedImage im = Art.get(file); if (im == null) im = Art.get(file.replace('_', ' '));
        tg.entries.add(new Entry(im, null, e.getValue()[0], I18n.t("ui.pieces.count", e.getValue()[0], nm)).named(nm).asTile());
      }
    }
  }

  /** The list as plain text: the scenario, then each side's units by type, its Leaders by name, then the terrain. */
  static String text(Game g) {
    ScenarioPieces p = new ScenarioPieces(); p.show(g);
    Scenario sc = g.scenario;
    List<String> head = new ArrayList<>(Arrays.asList(I18n.t("ui.pieces.textTitle"), sc.code + "  " + sc.name + (sc.date == null || sc.date.isEmpty() ? "" : " (" + sc.date + ")")));
    return p.text(head, (title, k) -> title);
  }
  /** Save the scenario's list as a UTF-8 text file the player chooses. */
  static void save(Component parent, Game g) {
    if (g == null) return;
    java.io.File f = ccue.ui.FilePicker.save(parent, I18n.t("ui.pieces.saveTitle"), null,
      (g.scenario.code + " " + g.scenario.name).replaceAll("[\\\\/:*?\"<>|]", "").trim() + " - " + I18n.t("ui.pieces.fileName") + ".txt");
    if (f == null) return;
    if (!f.getName().contains(".")) f = new java.io.File(f.getParentFile(), f.getName() + ".txt");
    try { java.nio.file.Files.write(f.toPath(), text(g).getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    catch (Exception ex) { JOptionPane.showMessageDialog(parent, I18n.t("ui.pieces.saveFailed", ex.getMessage()), I18n.t("ui.pieces.saveTitle"), JOptionPane.WARNING_MESSAGE); }
  }
}
