// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccsbue.results.BattleReport;
import ccsbue.results.GameFigures;
import ccue.results.MatchScore;
import ccue.engine.Msg;
import ccue.engine.Side;
import ccue.results.GameLog;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.SwingUtilities;

/**
 * Report a game (core ReportDialog; core standards, the Start Screen's "Report a game", after CCA's GameReport), run in a
 * JVM of its own as GameFilm is. Everything goes into one folder for the report set: Report.html, Report.txt, the
 * pictures, the logs and (ticked) Report.mp4.
 * <ul>
 *   <li>Overview: the short form: heading, players, result, the figures and the battlefield at the end; with the return
 *       game, both games and the match total.</li>
 *   <li>Extended: as Overview, then the turns with the cards played, banners won and leaders lost, and a still of the
 *       battlefield at each banner won (at most 12).</li>
 *   <li>Full: every line of the battle log, turn by turn, with a still at every banner won.</li>
 * </ul>
 *   java -Dccsbue.vmod=&lt;vmod&gt; -Dreport=overview|extended|full -Dvideo=none|full [-Dvlog=&lt;log&gt;] [-Dreturn=&lt;log&gt;]
 *        [-Dplayers=TOP=..|BOTTOM=..] [-Dversion=..] ccsbue.ui.GameReport &lt;game file&gt; &lt;report folder&gt;
 * Prints PROGRESS d n, then FOLDER, REPORT, PAGE (and VIDEO) lines, or ERROR.
 */
public final class GameReport {
  static final String HTML = "Report.html", TXT = "Report.txt", VIDEO = "Report";

  public static void main(String[] a) {
    try { run(a); }
    catch (Throwable t) { System.out.println("ERROR " + t); t.printStackTrace(System.out); System.exit(1); }
  }

  /** One game of the report. */
  static final class One { Scenario sc; List<String> hist; File log; Game end; String[] who = { "", "" }; }

  static One load(File f, File log, String players) throws IOException {
    LogRead gl = LogRead.read(f.toPath());   // older logs: a lost Back read from its lone version line
    if (gl == null) throw new IOException("no CCSB UE game in " + f);
    String text = Scenarios.text(gl.scenarioRef);
    if (text == null) throw new IOException("unknown scenario " + gl.scenarioRef);
    One o = new One(); o.sc = Scenario.parse(text); o.hist = gl.history; o.log = log;
    o.end = new Game(o.sc, new Random(0)); for (String h : o.hist) o.end.applyRecorded(Action.decode(h));
    if (players != null) for (String p : players.split("\\|")) {
      int eq = p.indexOf('='); if (eq < 0) continue;
      if (p.startsWith("TOP=")) o.who[0] = p.substring(eq + 1); else if (p.startsWith("BOTTOM=")) o.who[1] = p.substring(eq + 1);
    }
    return o;
  }

  static void run(String[] a) throws Exception {
    if (System.getProperty("ccsbue.vmod") != null) GameFilm.useModule(new File(System.getProperty("ccsbue.vmod")));
    else Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    String level = System.getProperty("report", "overview"), video = System.getProperty("video", "none");
    File gameFile = new File(a[0]), dir = new File(a[1]); dir.mkdirs();
    File log1 = System.getProperty("vlog") != null ? new File(System.getProperty("vlog")) : gameFile;
    List<One> games = new ArrayList<>();
    games.add(load(gameFile, log1, System.getProperty("players")));
    if (System.getProperty("return") != null) games.add(load(new File(System.getProperty("return")), new File(System.getProperty("return")), null));
    One g1 = games.get(0);
    boolean more = !"overview".equals(level), full = "full".equals(level);

    // the stills: the battlefield after each banner won (Extended: the first 12; Full: all), and at the end
    int bannersWon = 0; for (int s = 0; s < 2; s++) bannersWon += g1.end.banners(s == 0 ? Side.TOP : Side.BOTTOM);
    int steps = games.stream().mapToInt(o -> o.hist.size()).sum() + (more ? g1.hist.size() : 0);
    int[] done = { 0 };
    StringBuilder txt = new StringBuilder(), page = new StringBuilder();
    page.append("<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>")
        .append(esc(title(g1))).append("</title><style>").append(CSS).append("</style></head><body><main>");
    for (int i = 0; i < games.size(); i++) {
      One o = games.get(i);
      if (i > 0) { txt.append("\n\n"); page.append("<hr>"); }
      String pic = games.size() > 1 ? "end-" + (i + 1) + ".jpg" : "end.jpg";
      picture(o, o.hist.size(), new File(dir, pic), done, steps);
      shortForm(o, txt, page, pic);
      copyLog(o.log, dir);
    }
    if (games.size() > 1) { String m = matchLine(games); if (m != null) { txt.append("\n").append(m).append('\n'); page.append("<p class='match'>").append(esc(m)).append("</p>"); } }
    if (more) story(g1, full, dir, page, done, steps);
    StringBuilder logs = new StringBuilder(); for (One o : games) logs.append(logs.length() == 0 ? "" : ", ").append(o.log.getName());
    page.append("<p class='logs'>").append(esc(t("ui.greport.logs", logs.toString()))).append("</p>");
    page.append("<p class='credit'>").append(esc("Commands & Colors: Samurai Battles - Ultimate Edition for Vassal" + (System.getProperty("version") == null ? "" : " " + System.getProperty("version")))).append("</p></main></body></html>");
    File t = new File(dir, TXT), h = new File(dir, HTML);
    Files.write(t.toPath(), txt.toString().getBytes(StandardCharsets.UTF_8));
    Files.write(h.toPath(), page.toString().getBytes(StandardCharsets.UTF_8));
    String vid = "none".equals(video) ? null : film(gameFile, dir, level);
    System.out.println("FOLDER " + dir.getAbsolutePath());
    System.out.println("REPORT " + t.getAbsolutePath());
    System.out.println("PAGE " + h.getAbsolutePath());
    if (vid != null) System.out.println("VIDEO " + vid);
    System.exit(0);
  }

  static String t(String k, Object... x) { return I18n.t(k, x); }
  static String title(One o) { return o.sc.name.isEmpty() ? o.sc.code : o.sc.name + (o.sc.date.isEmpty() ? "" : " (" + o.sc.date + ")"); }
  static String side(One o, int s) { return o.end.sideName(s == 0 ? Side.TOP : Side.BOTTOM); }

  /** The short form (C&amp;C.net's): heading with the result, the players and their banners, how it ended, the figures. */
  static void shortForm(One o, StringBuilder txt, StringBuilder page, String pic) {
    MatchScore.Figures f = GameFigures.of(o.end);
    String result = f.winner < 0 ? t(o.end.phase() == Game.Phase.OVER ? "ui.greport.draw" : "ui.greport.unfinished") : t("ui.greport.wins", side(o, f.winner));
    int first = f.winner == 1 ? 1 : 0;   // the winner's banners first
    String head = title(o) + ": " + result + " " + f.banners[first] + "–" + f.banners[1 - first];
    txt.append(head).append("\n\n");
    page.append("<h1>").append(esc(head)).append("</h1><p class='players'>");
    for (int s = 0; s < 2; s++) {
      String l = side(o, s) + (o.who[s].isEmpty() ? "" : " (" + o.who[s] + ")") + ": " + t("ui.greport.banners", f.banners[s]);
      txt.append(l).append('\n'); page.append(esc(l)).append("<br>");
    }
    page.append("</p>");
    List<String> log = o.end.log(); List<Msg> msgs = o.end.logMsgs();
    StringBuilder end = new StringBuilder();
    for (int i = 0; i < msgs.size() && i < log.size(); i++) if (BattleReport.END.contains(msgs.get(i).key)) end.append(end.length() == 0 ? "" : " ").append(log.get(i).trim());
    String lasted = t("ui.greport.lasted", (o.end.turn() + 1) / 2, o.hist.size());
    txt.append('\n').append(end.length() == 0 ? "" : end + " ").append(lasted).append('\n');
    page.append("<p>").append(esc((end.length() == 0 ? "" : end + " ") + lasted)).append("</p>");
    page.append("<table><tr><th></th><th>").append(esc(side(o, 0))).append("</th><th>").append(esc(side(o, 1))).append("</th></tr>");
    row(page, t("ui.greport.figBanners"), "" + f.banners[0], "" + f.banners[1]);
    row(page, t("ui.greport.figLeaders"), "" + f.leaders[0], "" + f.leaders[1]);
    row(page, t("ui.greport.figBlocks"), "" + f.blocksLost[0], "" + f.blocksLost[1]);
    row(page, t("ui.greport.figDice"), luck(f, 0), luck(f, 1));
    page.append("</table>");
    page.append("<figure><img src='").append(pic).append("' alt=''><figcaption>").append(esc(t("ui.greport.endPicture"))).append("</figcaption></figure>");
  }
  static void row(StringBuilder b, String l, String x, String y) { b.append("<tr><td>").append(esc(l)).append("</td><td>").append(esc(x)).append("</td><td>").append(esc(y)).append("</td></tr>"); }
  static String round(double v) { return MatchScore.round(v); }
  static String luck(MatchScore.Figures f, int s) {
    if (f.expected[s] <= 0) return "–";
    return GameReport.round(f.hits[s]) + " / " + GameReport.round(f.expected[s]) + " (" + Math.round(100 * f.hits[s] / f.expected[s]) + "%)";
  }
  /** Both games of a match: each player's banners added up, when both games name both players. */
  static String matchLine(List<One> games) {
    Map<String, Integer> tot = new LinkedHashMap<>();
    for (One o : games) for (int s = 0; s < 2; s++) {
      if (o.who[s].isEmpty()) return null;
      tot.merge(o.who[s], o.end.banners(s == 0 ? Side.TOP : Side.BOTTOM), Integer::sum);
    }
    if (tot.size() != 2) return null;
    List<Map.Entry<String, Integer>> l = new ArrayList<>(tot.entrySet()); l.sort((x, y) -> y.getValue() - x.getValue());
    return t("ui.greport.match", l.get(0).getKey(), l.get(0).getValue(), l.get(1).getKey(), l.get(1).getValue());
  }
  static void copyLog(File log, File dir) throws IOException {
    if (log == null || !log.isFile() || !log.getName().matches("(?i).*\\.(vlog|vsav)$")) return;
    Files.copy(log.toPath(), new File(dir, log.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
  }

  /** The battlefield after {@code upTo} steps, drawn as the film draws it, with that step's lines below. */
  static void picture(One o, int upTo, File out, int[] done, int steps) throws Exception {
    Game g = new Game(o.sc, new Random(0));
    for (int k = 0; k < upTo; k++) { g.applyRecorded(Action.decode(o.hist.get(k))); progress(done, steps); }
    write(still(g, Collections.emptyList()), out);
  }
  static BufferedImage still(Game g, List<String> caption) throws Exception {
    final BufferedImage[] im = new BufferedImage[1];
    SwingUtilities.invokeAndWait(() -> im[0] = new GameFilm(g, 1600, 900, 1).frame(caption));
    return im[0];
  }
  static void write(BufferedImage im, File out) throws IOException { out.getParentFile().mkdirs(); javax.imageio.ImageIO.write(im, "jpg", out); }
  static void progress(int[] done, int steps) { if (++done[0] % 10 == 0 || done[0] == steps) System.out.println("PROGRESS " + Math.min(done[0], steps) + " " + steps); }

  /** Extended and Full: the game turn by turn, with a still at each banner won. */
  static void story(One o, boolean full, File dir, StringBuilder page, int[] done, int steps) throws Exception {
    page.append("<h2>").append(esc(t("ui.greport.story"))).append("</h2>");
    Game g = new Game(o.sc, new Random(0));
    int stills = 0, max = full ? Integer.MAX_VALUE : 12;
    boolean open = false; String heading = null;
    for (int k = 0; k <= o.hist.size(); k++) {
      int lines0 = g.logMsgs().size(), b0 = g.banners(Side.TOP) + g.banners(Side.BOTTOM);
      if (k > 0) { g.applyRecorded(Action.decode(o.hist.get(k - 1))); progress(done, steps); }
      List<Msg> msgs = g.logMsgs(); List<String> log = g.log();
      List<String> mine = new ArrayList<>();
      for (int i = k == 0 ? 0 : lines0; i < msgs.size() && i < log.size(); i++) {
        String key = msgs.get(i).key, line = log.get(i).replaceAll("\\s+", " ").trim();
        if (line.isEmpty()) continue;
        if ("log.turn".equals(key)) { if (open) page.append("</ul>"); open = false; heading = line.replace("—", "").replaceAll("\\s+", " ").trim(); continue; }
        boolean keep = full || STORY.contains(key) || BattleReport.END.contains(key);
        if (!keep) continue;
        mine.add(line);
        if (heading != null) { if (open) page.append("</ul>"); open = false; page.append("<h3>").append(esc(heading)).append("</h3>"); heading = null; }   // a turn's heading only over what it holds
        if (!open) { page.append("<ul>"); open = true; }
        page.append("<li>").append(esc(line)).append("</li>");
      }
      int b1 = g.banners(Side.TOP) + g.banners(Side.BOTTOM);
      if (k > 0 && b1 > b0 && stills < max) {
        String name = String.format("still-%03d.jpg", ++stills);
        write(still(g, mine), new File(new File(dir, "stills"), name));
        if (open) { page.append("</ul>"); open = false; }
        page.append("<figure><img src='stills/").append(name).append("' alt=''></figure>");
      }
    }
    if (open) page.append("</ul>");
  }
  /** Extended's lines: banners won, leaders lost and units eliminated (Full: every line). */
  static final Set<String> STORY = new HashSet<>(Arrays.asList("log.banner", "log.leaderEliminated", "log.leaderLostBattle", "log.eliminated"));

  /** GameFilm in a JVM of its own, into the report's folder; its progress passed on. Full films the whole game;
   *  Overview and Extended its highlights (whole turns that matter, the rest told in brief), as CCN's and CCA's reports. */
  static String film(File gameFile, File dir, String level) throws Exception {
    List<String> cmd = new ArrayList<>(Arrays.asList(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath(), "-Xmx2500m", "-Djava.awt.headless=true"));
    for (String k : new String[] { "ccsbue.vmod", "ccsbue.art", "ccsbue.ffmpeg", "players", "played", "version" }) if (System.getProperty(k) != null) cmd.add("-D" + k + "=" + System.getProperty(k));
    if (!"full".equals(level)) { cmd.add("-Dmode=highlights"); cmd.add("-Dlevel=" + level); }
    cmd.addAll(Arrays.asList("-cp", System.getProperty("java.class.path"), "ccsbue.ui.GameFilm", gameFile.getPath(), new File(dir, VIDEO).getPath()));
    Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
    String video = null;
    try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
      String l;
      while ((l = r.readLine()) != null) {
        if (l.startsWith("PROGRESS ")) System.out.println("VPROGRESS " + l.substring(9));
        else if (l.startsWith("VIDEO ")) video = l.substring(6).replaceAll(" \\d+ s$", "");
        else if (l.startsWith("ERROR ")) System.out.println("NOTE video: " + l.substring(6));
      }
    }
    p.waitFor();
    return video;
  }

  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&#39;"); }
  static final String CSS = "body{margin:0;background:#f4efe3;color:#2a2418;font:17px/1.55 Georgia,'Times New Roman',serif}"
      + "main{max-width:980px;margin:0 auto;padding:28px 18px 60px}h1{font-size:30px;margin:0 0 10px}h2{margin:38px 0 12px;font-size:23px;border-bottom:1px solid #c9bc9c}"
      + "h3{margin:26px 0 6px;font-size:18px;color:#6b5a33}.players{font-weight:bold}table{border-collapse:collapse;margin:10px 0}td,th{padding:3px 12px;border-bottom:1px solid #d8ccb0;text-align:left}"
      + "figure{margin:14px 0 22px}img{width:100%;height:auto;border:1px solid #b9aa86;border-radius:4px}figcaption{font-size:14px;color:#6b5a33}"
      + ".match{font-weight:bold;font-size:19px}.logs,.credit{font-size:14px;color:#6b5a33}hr{border:0;border-top:2px solid #c9bc9c;margin:36px 0}";
}
