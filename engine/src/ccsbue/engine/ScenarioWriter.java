// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Save scenario (core standards "Save scenario and New scenario", register scenario.save; as Medieval UE 0.0.90 and
 * CCN UE 0.1.210): the battle as it now stands, written back as scenario text that the browser reads like any other.
 * Every line of the scenario played is kept (terrain, tiles, sides, tents, rules, objectives, reserves) except its unit:
 * and leader: lines, written again from the pieces: where each now stands, its blocks, and what it set up with. The
 * header names the new scenario and its designer; it is never official. No players, seats, options or history.
 */
public final class ScenarioWriter {
  private ScenarioWriter() { }

  /** The collection the browser lists saved scenarios under. */
  public static final String COLLECTION = "My scenarios";

  /** Is this one of the player's own (saved) scenarios? */
  public static boolean saved(Scenario s) { return s != null && !s.official && COLLECTION.equals(s.collection); }

  private static boolean replaced(String key) {
    switch (key) {
      case "code": case "name": case "designer": case "official": case "collection": case "campaign": case "unit": case "leader": return true;
      default: return false;
    }
  }
  private static String key(String line) { int k = line.indexOf(':'); return k < 0 ? "" : line.substring(0, k).trim().toLowerCase(Locale.ROOT); }

  /** The scenario text: header, then the scenario's own lines (pieces left out), then a unit: line for each unit and a
   *  leader: line for each Leader as they stand. */
  public static String write(Game g, String code, String name, String designer) {
    Scenario s = g.scenario;
    StringBuilder b = new StringBuilder();
    b.append("code: ").append(clean(code)).append('\n');
    b.append("collection: ").append(COLLECTION).append('\n');
    b.append("name: ").append(clean(name)).append('\n');
    if (designer != null && !designer.trim().isEmpty()) b.append("designer: ").append(clean(designer)).append('\n');
    b.append("official: no\n");
    b.append("# Saved from ").append(clean(s.name)).append(s.code.isEmpty() ? "" : " (" + s.code + ")").append('\n');
    for (String raw : s.source.split("\n")) {
      String line = raw.trim();
      if (!line.isEmpty() && !line.startsWith("#") && replaced(key(line))) continue;
      if (line.startsWith("# TODO")) continue;
      b.append(raw.replaceAll("\\s+$", "")).append('\n');
    }
    for (String l : pieceLines(g)) b.append(l).append('\n');
    return b.toString();
  }

  /** unit: and leader: lines for the pieces as they stand (an eliminated piece is left out; a reserve stays off). */
  public static List<String> pieceLines(Game g) {
    List<String> units = new ArrayList<>(), leaders = new ArrayList<>();
    for (Piece p : g.pieces()) {
      if (p.gone) continue;
      if (p.hex == null && p.reserve == null) continue;   // off the battlefield with no way back on
      String where = p.hex != null ? p.hex.toString() : "off";
      List<String> w = new ArrayList<>();
      if (p.isLeader()) {
        w.add("leader:"); w.add(p.side.name()); w.add((p.leaderKind == null ? Types.LeaderKind.FOOT : p.leaderKind).name()); w.add(where);
        if (p.name != null && !p.name.isEmpty()) w.add("name=" + p.name.replace(' ', '_'));
        if (p.art != null && !p.art.isEmpty()) w.add("art=" + p.art);
        if (p.reserve != null) w.add("reserve=" + p.reserve);
        leaders.add(String.join(" ", w));
        continue;
      }
      w.add("unit:"); w.add(p.side.name()); w.add(p.kind.name()); w.add(where);
      if (p.art != null && !p.art.isEmpty()) w.add("art=" + p.art);
      if (p.blocks != p.kind.blocks) w.add("blocks=" + p.blocks);
      if (p.special != null) w.add("special=" + p.special.replace(' ', '_'));
      if (p.reserve != null) w.add("reserve=" + p.reserve);
      units.add(String.join(" ", w));
    }
    units.addAll(leaders);
    return units;
  }

  /** A scenario code for a saved scenario: "U" and the date and time, unique enough for one player's folder. */
  public static String newCode(java.time.LocalDateTime t) {
    return String.format(Locale.ROOT, "U%04d%02d%02d%02d%02d%02d", t.getYear(), t.getMonthValue(), t.getDayOfMonth(), t.getHour(), t.getMinute(), t.getSecond());
  }
  private static String clean(String x) { return x == null ? "" : x.replace('\n', ' ').replace('\r', ' ').trim(); }
}
