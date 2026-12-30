// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.Side;
import ccsbue.engine.*;
import ccsbue.engine.Board.Terrain;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * New scenario (core standards scenario.new) without Vassal: the editor on a blank battlefield, tools clicked as a
 * player would (tents, terrain, units, Leaders, a place name skipped), saved through a Saver into a folder; the text
 * reads back ready, plays to the end, and is listed among the player's own. Then a copy of G01 saved unchanged keeps
 * its pieces. Pictures in <out>. Needs a display (xvfb-run). Usage: EditorCheck <out>
 */
public final class EditorCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    File out = new File(a[0]); out.mkdirs();
    List<String> fails = new ArrayList<>(); Map<String, String> saved = new LinkedHashMap<>();
    ScenarioEditor.Saver saver = (code, t) -> { saved.put(code, t); return new File(out, code + ".txt").getPath(); };
    SwingUtilities.invokeAndWait(() -> {
      try {
        ScenarioEditor e = new ScenarioEditor(null, ScenarioEditor.BLANK, "Tester", saver);
        e.nameF.setText("Editor test"); e.dateF.setText("1560");
        e.sideBox.setSelectedItem(Side.TOP); e.apply(ScenarioEditor.T_TENT, Board.parse("6,1"));
        e.sideBox.setSelectedItem(Side.BOTTOM); e.apply(ScenarioEditor.T_TENT, Board.parse("6,11"));
        e.terrainBox.setSelectedItem(Terrain.FOREST); e.apply(ScenarioEditor.T_TERRAIN, Board.parse("4,6"));
        e.terrainBox.setSelectedItem(Terrain.HILL); e.apply(ScenarioEditor.T_TERRAIN, Board.parse("8,6"));
        Types.Kind[] ks = { Types.Kind.SSP, Types.Kind.ASP, Types.Kind.AB, Types.Kind.SSPC, Types.Kind.SB };
        for (Side s : Side.values()) {
          e.sideBox.setSelectedItem(s); int row = s == Side.TOP ? 3 : 9;
          for (int i = 0; i < ks.length; i++) { e.kindBox.setSelectedItem(ks[i]); e.apply(ScenarioEditor.T_UNIT, Board.parse((3 + i * 2) + "," + row)); }
          e.leaderKindBox.setSelectedItem(Types.LeaderKind.MOUNTED); e.leaderName.setText(s == Side.TOP ? "Takeda Test" : "");
          e.apply(ScenarioEditor.T_LEADER, Board.parse("5," + row));
        }
        e.apply(ScenarioEditor.T_ERASE, Board.parse("11," + 9));   // right-click: a unit gone
        e.setSize(1400, 900); e.validate(); e.render();
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(1400, 900, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = im.createGraphics(); e.getContentPane().setSize(1400, 860); e.getContentPane().doLayout(); layoutAll(e.getContentPane()); e.getContentPane().paint(g); g.dispose();
        ImageIO.write(im, "png", new File(out, "editor_blank.png"));
        e.save();
        if (saved.size() != 1) fails.add("blank: not saved (status " + e.status.getText() + ")");
        // a copy of G01, saved unchanged
        String g01 = Scenarios.text("G01");
        ScenarioEditor c = new ScenarioEditor(null, g01, "Tester", saver);
        Thread.sleep(1100); c.nameF.setText("G01 copy"); c.save();   // a new code each second
        if (saved.size() != 2) fails.add("copy: not saved (status " + c.status.getText() + ")");
        e.dispose(); c.dispose();
      } catch (Exception ex) { ex.printStackTrace(System.out); fails.add("exception " + ex); }
    });
    List<String> texts = new ArrayList<>(saved.values());
    if (texts.size() == 2) {
      Scenario b = Scenario.parse(texts.get(0));
      if (!b.ready()) fails.add("blank problems " + b.problems);
      if (b.units.size() != 9 || b.leaders.size() != 2 || b.tent.size() != 2) fails.add("blank pieces: units " + b.units.size() + " leaders " + b.leaders.size() + " tents " + b.tent.size());
      if (b.terrain.get(Board.parse("4,6")) != Terrain.FOREST || !b.tiles.containsKey(Board.parse("4,6"))) fails.add("forest or its tile missing");
      if (!ScenarioWriter.saved(b) || !b.code.matches("U\\d{14}")) fails.add("blank not the player's own: " + b.code);
      for (Scenario.UnitDef u : b.units) if (u.art.isEmpty()) fails.add("unit without art " + u.kind);
      Game g = new Game(b, new Random(3)); g.start(); RandomPlayer p = new RandomPlayer(new Random(3)); int st = 0;
      while (g.phase() != Game.Phase.OVER && st < 30000) { try { g.apply(p.choose(g)); st++; } catch (IllegalArgumentException ex) { } }
      if (g.phase() != Game.Phase.OVER) fails.add("blank battle did not finish");
      System.out.println("BLANK played " + st + " steps; winner " + g.winner());
      Scenario c = Scenario.parse(texts.get(1)), o = Scenario.parse(Scenarios.text("G01"));
      if (c.units.size() != o.units.size() || c.leaders.size() != o.leaders.size() || !c.terrain.equals(o.terrain)) fails.add("copy differs from G01");
      // listed among the player's own
      Scenarios.setUserTexts(() -> texts);
      long mine = Scenarios.all().values().stream().filter(t -> ScenarioWriter.saved(Scenario.parse(t))).count();
      if (mine != 2) fails.add("listed own scenarios " + mine);
      java.nio.file.Files.write(new File(out, "blank.txt").toPath(), texts.get(0).getBytes("UTF-8"));
    }
    System.out.println(fails.isEmpty() ? "RESULT OK editor" : "RESULT FAIL " + fails);
    System.exit(0);
  }
  static void layoutAll(java.awt.Container c) { c.doLayout(); for (java.awt.Component k : c.getComponents()) if (k instanceof java.awt.Container) layoutAll((java.awt.Container) k); }
}
