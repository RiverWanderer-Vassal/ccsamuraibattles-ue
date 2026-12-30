// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccue.engine.Side;
import ccue.tournament.Players;
import ccue.tournament.Schedule;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/**
 * Tournaments in the module (cc-ue-core docs/tournaments.md; adapted from Medieval's TournamentCheck): a test schedule
 * (Samurai Battles has no real one yet) run on Discord, a player registered and confirmed, the browser's 🏆 Tournament
 * grouping (each tournament a heading, opening at the player's round), the round's locked side and settings, the
 * tournament option at Start, a tournament game played out with its log name and forum post, and its replay.
 * Needs a display (xvfb-run). java -cp "$V/*:build/mod:build/harness" ccsbue.ui.TournamentCheck [shot.png]
 */
public final class TournamentCheck {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static byte[] sha(String t) { try { return java.security.MessageDigest.getInstance("SHA-256").digest(t.getBytes(java.nio.charset.StandardCharsets.UTF_8)); } catch (Exception e) { throw new RuntimeException(e); } }

  static final String JSON = "{\n \"format\": \"ccue-tournament/1\", \"game\": \"CCSB\", \"id\": \"ST01\", \"name\": \"ST01 Test of the Clans\", \"organiser\": \"Test\", \"updated\": \"2026-12-30\",\n"
    + " \"host\": { \"site\": \"discord\", \"signup\": \"https://discord.com/channels/1/2\" },\n"
    + " \"standard\": { \"options\": [], \"secureDice\": true },\n"
    + " \"structure\": [ { \"stage\": \"groups\", \"match\": \"single\", \"scoring\": \"banners\", \"ties\": [\"blocksLost\"], \"advance\": 2 } ],\n"
    + " \"players\": [ { \"name\": \"Gileforn\", \"group\": \"A\" }, { \"name\": \"gonzo\", \"group\": \"B\" } ],\n"
    + " \"rounds\": [ { \"round\": \"training\", \"scenario\": \"G01\", \"training\": true },\n"
    + "   { \"round\": \"R1\", \"scenario\": \"G02\", \"heat\": 1, \"groupSides\": { \"A\": \"TOP\", \"B\": \"BOTTOM\" } },\n"
    + "   { \"round\": \"R2\", \"scenario\": \"G03\", \"heat\": 2, \"groupSides\": { \"B\": \"TOP\", \"A\": \"BOTTOM\" } } ],\n"
    + " \"results\": [], \"reporting\": { \"mode\": \"forum\", \"film\": false }\n}\n";

  public static void main(String[] a) throws Exception {
    java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("tourn");
    Tournaments.init("0.0.74", tmp);
    Players P = Tournaments.P;
    P.today = () -> "2026-12-30";
    check("no schedule carried yet: no tournament grouping", Tournaments.schedules().isEmpty() && ScenarioBrowser.groupChoices().length == 3);
    P.feed = new ccue.tournament.Feed("CCSB", null, new String[] { "ST01.tournament.json" }, n -> JSON);
    Schedule st = Tournaments.byId("ST01");
    check("test schedule reads, no problems", st != null && st.problems(Tournaments.RULES).isEmpty());
    check("side names from the scenario", !Tournaments.RULES.sideName("G02", "TOP").equals("TOP"));
    String[][] acct = { new String[] { "ue1:abc", "Gonzo D" } };
    P.account = () -> acct[0];
    P.secret = pu -> acct[0] == null || acct[0][0] == null ? null : sha(acct[0][0] + "/" + pu);
    Map<String, String> web = new HashMap<>(); P.fetch = web::get; P.registry = "https://berthier.test/tournaments/";
    check("not registered: asked to register", P.who(st) == Players.Who.REGISTER);
    web.put("https://berthier.test/tournaments/ST01", "{\"tournament\":\"ST01\",\"players\":[{\"name\":\"gonzo\",\"code\":\"" + P.code(st) + "\",\"confirmed\":true}]}");
    P.check(st);
    check("registered and confirmed: plays as gonzo", P.who(st) == Players.Who.PLAYER && "gonzo".equals(P.me(st)));

    BufferedImage[] shot = new BufferedImage[1];
    String[] opts = new String[1]; boolean[] lock = new boolean[4];
    SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), ScenarioBrowser.SOLO, Collections.emptySet(), "0.0.74", (c, s) -> { });
      JFrame f = new JFrame(); f.add(b); f.setSize(1440, 875); f.setVisible(true);
      Object first0 = ((javax.swing.tree.DefaultMutableTreeNode) b.tree.getModel().getChild(b.tree.getModel().getRoot(), 0)).getUserObject();
      boolean ok = !first0.toString().contains("ST01") && b.groupBy.getItemCount() == 4 && String.valueOf(b.groupBy.getItemAt(ccue.ui.ScenarioGroups.BY_TOURNAMENT)).startsWith(ccue.ui.TournamentBar.CUP);
      b.groupBy.setSelectedIndex(ccue.ui.ScenarioGroups.BY_TOURNAMENT);
      ok &= b.tourItem != null && "R1".equals(b.tourItem.r.id);   // opens at the player's current round
      javax.swing.tree.TreeModel m = b.tree.getModel(); Object root = m.getRoot(), tn = m.getChild(root, 0);
      lock[0] = ok && tn.toString().contains("ST01") && m.getChildCount(root) == 1 && m.getChildCount(tn) == 3 && b.tree.isExpanded(new javax.swing.tree.TreePath(new Object[] { root, tn }));
      lock[1] = b.sideButtons.get(ScenarioBrowser.BOTTOM).isSelected() && !b.sideButtons.get(ScenarioBrowser.TOP).isEnabled() && !b.sideButtons.get(ScenarioBrowser.SOLO).isEnabled();
      lock[2] = !b.secureDice.isEnabled() && b.secureDice.isSelected() && b.lockNote.isVisible() && b.tourBar.isVisible() && b.tourBar.who.getText().contains("gonzo") && b.touchMove.isEnabled();
      b.touchMove.setSelected(true); lock[2] &= b.chosenOptions().contains("TOUCH_MOVE"); b.touchMove.setSelected(false);
      lock[3] = b.details.getText().contains("Gileforn");
      opts[0] = String.join(",", b.chosenOptions());
      f.validate();
      shot[0] = new BufferedImage(f.getContentPane().getWidth(), f.getContentPane().getHeight(), BufferedImage.TYPE_INT_RGB);
      f.getContentPane().paint(shot[0].getGraphics());
      b.groupBy.setSelectedIndex(0); m = b.tree.getModel(); root = m.getRoot();
      javax.swing.tree.DefaultMutableTreeNode other = (javax.swing.tree.DefaultMutableTreeNode) m.getChild(root, 0);
      b.tree.setSelectionPath(new javax.swing.tree.TreePath(((javax.swing.tree.DefaultMutableTreeNode) other.getFirstLeaf()).getPath()));
      lock[3] &= b.sideButtons.get(ScenarioBrowser.SOLO).isEnabled() && !b.lockNote.isVisible() && !b.chosenOptions().toString().contains("TOURNAMENT") && !b.tourBar.isVisible() && b.secureDice.isEnabled() == ccue.engine.Fair.serviceAvailable();
      f.dispose();
    });
    check("🏆 Tournament: ST01 its own heading, open, three rounds; not under Game box; opens at the player's round", lock[0]);
    check("round 1: side locked to the paired side, Solo off", lock[1]);
    check("round 1: dice preset and locked, touch move free, padlock note, You play as gonzo", lock[2]);
    check("the round names the opponent; another battle frees the settings", lock[3]);
    check("Start carries the tournament option", opts[0].contains("TOURNAMENT:ST01:R1:G1") && opts[0].contains("SECURE_DICE"));
    if (a.length > 0) javax.imageio.ImageIO.write(shot[0], "png", new java.io.File(a[0]));

    Set<String> o = new TreeSet<>(Arrays.asList(opts[0].split(","))); o.remove("SECURE_DICE");
    Scenario sc = Scenario.parse(Scenarios.text("G02"));
    Random rnd = new Random(8); Game g = new Game(sc, rnd); RandomPlayer pl = new RandomPlayer(rnd);
    g.start(o);
    int steps = 0;
    while (g.phase() != Game.Phase.OVER && steps < 30000) { try { g.apply(pl.choose(g)); } catch (IllegalArgumentException e) { } steps++; }
    check("game finished", g.phase() == Game.Phase.OVER);
    check("log name " + Tournaments.logName(g), "ST01-R1-G1-Gileforn-v-gonzo".equals(Tournaments.logName(g)));
    String post = Tournaments.forumPost(g);
    System.out.println(post);
    check("forum post names both players with sides and banners", post != null && post.contains("Gileforn (" + Tournaments.RULES.sideName("G02", "TOP") + "): " + g.banners(Side.TOP))
        && post.contains("gonzo (" + Tournaments.RULES.sideName("G02", "BOTTOM") + "): " + g.banners(Side.BOTTOM)));
    Game rep = Game.replay(sc, g.encodedHistory());
    check("replays with the tournament option", rep.log().equals(g.log()) && Tournaments.logName(rep) != null);
    System.out.println(fails == 0 ? "RESULT OK tournaments" : "RESULT FAIL tournaments " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
}
