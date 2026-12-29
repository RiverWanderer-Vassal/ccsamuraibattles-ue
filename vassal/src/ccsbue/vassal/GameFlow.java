// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccsbue.engine.Game;
import ccsbue.results.BattleReport;
import ccsbue.results.GameFigures;
import ccsbue.results.MatchScore;
import ccsbue.results.MatchScore.Tie;
import ccsbue.ui.EndDialog;
import ccsbue.ui.I18n;
import ccsbue.ui.ScenarioBrowser;
import ccsbue.ui.ViewOptions;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * What happens when a game ends (cc-ue-core standards, "Game over and what next"; after CCN UE's GameFlow): the score
 * and how it was won; then Play again, Swap sides (the return game of a Match), or Save and exit (the save, a picture
 * of the battlefield with the score, a battle report). A Match is two games of one scenario with the sides changed for
 * the second, won on banners over both, then by CCA's tie-breaks (luck, leaders lost, blocks lost; Mark 16 Nov 2026),
 * each of which can be switched off. Restart and Restart with sides swapped are on More… during the game. With another
 * player at the table, a restart is asked of him first, and each client changes its own seat. Only a full module sets
 * a game out (the Guest Module asks its opponent to).
 */
final class GameFlow {
  final CCSBUEModule m;
  GameFlow(CCSBUEModule m) { this.m = m; }

  /** The game-over window was shown for this game (its first action and length), so it opens once by itself. */
  String shownFor;
  JDialog open;

  // ---------------------------------------------------------------- game over

  /** After each refresh: the game has just ended (not while a log is stepped through): show the score. */
  void afterAction() {
    Game g = m.game;
    if (g == null || g.phase() != Game.Phase.OVER || replaying() || g.historySize() == 0) return;
    String key = g.encodedHistory().get(0) + "#" + g.historySize();
    if (key.equals(shownFor)) return;
    shownFor = key;
    SwingUtilities.invokeLater(this::showOver);
    // the test report is offered when the game is closed, not now (Mark, 6 Dec 2026: "Wait for the close of the game or the module itself")
  }
  static boolean replaying() {
    GameModule gm = GameModule.getGameModule();
    return gm != null && gm.getBasicLogger() != null && gm.getBasicLogger().isReplaying();
  }

  void showOver() {
    Game g = m.game; if (g == null || g.phase() != Game.Phase.OVER) return;
    if (open != null) open.dispose();
    open = EndDialog.show(m.holder, overModel(g, new String[] { m.playerName(Side.TOP), m.playerName(Side.BOTTOM) }));
  }

  EndDialog.Model overModel(Game g, String[] players) {
    MatchScore.Figures f = GameFigures.of(g);
    Object[] match = MatchScore.parse(g.options());
    boolean second = match != null && (Integer) match[1] == 2 && match[2] != null;
    return new EndDialog.Model() {
      @Override public String title() { return I18n.t("ui.flow.over.title"); }
      @Override public String heading() { return f.winner < 0 ? I18n.t("ui.flow.over.draw") : I18n.t("ui.flow.over.wins", I18n.side(g, f.winner == 0 ? Side.TOP : Side.BOTTOM)); }
      @Override public String sub() {
        String end = endLine(g);
        String s = (end == null ? "" : end + "\n") + I18n.t("ui.flow.over.length", (g.turn() + 1) / 2, g.historySize());
        if (match != null) s += "\n" + I18n.t(second ? "ui.flow.over.match2" : "ui.flow.over.match1");
        return s;
      }
      @Override public String[] columns() { return new String[] { column(g, Side.TOP, players[0]), column(g, Side.BOTTOM, players[1]) }; }
      @Override public int winnerColumn() { return f.winner; }
      @Override public List<EndDialog.Row> rows() { return scoreRows(g, f); }
      @Override public String note() { return null; }
      @Override public List<EndDialog.Button> buttons() {
        boolean can = mayRestart();
        EndDialog.Button matchBtn = second
            ? new EndDialog.Button(I18n.t("ui.flow.btn.matchResult"), null, GameFlow.this::showMatch, true, true)
            : new EndDialog.Button(I18n.t("ui.flow.btn.swap"), I18n.t(can ? "ui.flow.btn.swapTip" : "ui.flow.guestRestart"), () -> restart(true, true), match == null && can, true);
        return EndDialog.buttons(
            new EndDialog.Button(I18n.t("ui.flow.btn.replay"), I18n.t(can ? "ui.flow.btn.replayTip" : "ui.flow.guestRestart"), () -> restart(false, false), false, true),
            matchBtn,
            new EndDialog.Button(I18n.t("ui.flow.btn.exit"), I18n.t("ui.flow.btn.exitTip"), GameFlow.this::exitDialog, false, true),
            new EndDialog.Button(I18n.t("ui.flow.btn.close"), null, () -> { }, false, true));
      }
    };
  }
  static String column(Game g, Side s, String player) { return "<html><center>" + esc(I18n.side(g, s)) + (player == null ? "" : "<br><span style='font-weight:normal'>" + esc(player) + "</span>") + "</center></html>"; }
  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;"); }
  /** The log's closing line (who won and how), in the player's language, or null. */
  static String endLine(Game g) {
    List<Msg> l = g.logMsgs();
    for (int i = l.size() - 1; i >= 0; i--) if (BattleReport.END.contains(l.get(i).key)) return I18n.r(g, l.get(i));
    return null;
  }
  static List<EndDialog.Row> scoreRows(Game g, MatchScore.Figures f) {
    List<EndDialog.Row> r = new ArrayList<>();
    r.add(new EndDialog.Row(I18n.t("ui.flow.row.banners", g.bannersNeeded()), "" + f.banners[0], "" + f.banners[1], null, true, null));
    // the tie-breaks in the Match window's order
    r.add(new EndDialog.Row(I18n.t("ui.flow.row.luck"), luck(f.hits[0], f.expected[0]), luck(f.hits[1], f.expected[1]), null, false, I18n.t("ui.flow.row.luckTip")));
    r.add(new EndDialog.Row(I18n.t("ui.flow.row.leaders"), "" + f.leaders[0], "" + f.leaders[1]));
    r.add(new EndDialog.Row(I18n.t("ui.flow.row.blocks"), "" + f.blocksLost[0], "" + f.blocksLost[1]));
    return r;
  }
  static String luck(double hits, double expected) {
    if (expected <= 0) return "–";
    return Math.round(hits) + " / " + String.format(Locale.ROOT, "%.1f", expected) + "  (" + Math.round(100 * hits / expected) + "%)";
  }

  // ---------------------------------------------------------------- Match over

  static List<Tie> ties() {
    List<Tie> l = new ArrayList<>();
    for (Tie t : Tie.values()) if (ViewOptions.on(opt(t))) l.add(t);
    return l;
  }
  static ViewOptions.Opt opt(Tie t) {
    switch (t) { case LUCK: return ViewOptions.Opt.MATCH_TB_LUCK; case LEADERS: return ViewOptions.Opt.MATCH_TB_LEADERS; default: return ViewOptions.Opt.MATCH_TB_BLOCKS; }
  }

  void showMatch() {
    Game g = m.game; if (g == null) return;
    Object[] match = MatchScore.parse(g.options());
    if (match == null || match[2] == null || g.phase() != Game.Phase.OVER) return;
    if (open != null) open.dispose();
    String a = m.playerName(Side.BOTTOM), b = m.playerName(Side.TOP);   // player A held TOP in game 1 and holds BOTTOM now
    open = EndDialog.show(m.holder, matchModel(g, (MatchScore.Figures) match[2], GameFigures.of(g), a, b));
  }

  EndDialog.Model matchModel(Game g, MatchScore.Figures g1, MatchScore.Figures g2, String nameA, String nameB) {
    boolean same = nameA == null || nameA.equals(nameB);
    String[] who = { same ? I18n.t("ui.flow.match.playerN", 1) : nameA, same ? I18n.t("ui.flow.match.playerN", 2) : nameB };
    String[] cols = { "<html><center>" + esc(who[0]) + "<br><span style='font-weight:normal'>" + esc(I18n.t("ui.flow.match.sides", I18n.side(g, Side.TOP), I18n.side(g, Side.BOTTOM))) + "</span></center></html>",
        "<html><center>" + esc(who[1]) + "<br><span style='font-weight:normal'>" + esc(I18n.t("ui.flow.match.sides", I18n.side(g, Side.BOTTOM), I18n.side(g, Side.TOP))) + "</span></center></html>" };
    return new EndDialog.Model() {
      MatchScore.Result r() { return MatchScore.decide(g1, g2, ties()); }
      @Override public String title() { return I18n.t("ui.flow.match.title"); }
      @Override public String heading() { MatchScore.Result r = r(); return r.winner < 0 ? I18n.t("ui.flow.match.draw") : I18n.t("ui.flow.match.wins", who[r.winner]); }
      @Override public String sub() {
        MatchScore.Result r = r();
        String s = I18n.t("ui.flow.match.sub", r.banners[0], r.banners[1]);
        if (r.decidedBy != null) s += "\n" + I18n.t("ui.flow.match.byTie", I18n.t("ui.flow.tie." + r.decidedBy.name()));
        else if (r.winner < 0) s += "\n" + I18n.t("ui.flow.match.level");
        return s;
      }
      @Override public String[] columns() { return cols; }
      @Override public int winnerColumn() { return r().winner; }
      @Override public List<EndDialog.Row> rows() {
        MatchScore.Result r = r();
        List<EndDialog.Row> l = new ArrayList<>();
        l.add(new EndDialog.Row(I18n.t("ui.flow.match.game", 1), "" + g1.banners[0], "" + g1.banners[1]));
        l.add(new EndDialog.Row(I18n.t("ui.flow.match.game", 2), "" + g2.banners[1], "" + g2.banners[0]));
        l.add(new EndDialog.Row(I18n.t("ui.flow.match.total"), "" + r.banners[0], "" + r.banners[1], null, r.decidedBy == null && r.winner >= 0, null));
        for (Tie t : Tie.values()) {
          String a, b;
          switch (t) {
            case LUCK: a = pct(r.luck(0)); b = pct(r.luck(1)); break;
            case LEADERS: a = "" + r.leaders[0]; b = "" + r.leaders[1]; break;
            default: a = "" + r.blocksLost[0]; b = "" + r.blocksLost[1];
          }
          l.add(new EndDialog.Row(I18n.t("ui.flow.tie." + t.name()), a, b, ViewOptions.on(opt(t)), r.decidedBy == t, I18n.t("ui.flow.tieTip." + t.name())));
        }
        return l;
      }
      @Override public void ticked(int row, boolean on) { int i = row - 3; if (i >= 0 && i < Tie.values().length) ViewOptions.set(opt(Tie.values()[i]), on); }
      @Override public String note() { return I18n.t("ui.flow.match.note"); }
      @Override public List<EndDialog.Button> buttons() {
        return EndDialog.buttons(
            new EndDialog.Button(I18n.t("ui.flow.btn.matchAgain"), I18n.t("ui.flow.btn.matchAgainTip"), () -> restart(true, true), mayRestart(), true),
            new EndDialog.Button(I18n.t("ui.flow.btn.exit"), I18n.t("ui.flow.btn.exitTip"), GameFlow.this::exitDialog, false, true),
            new EndDialog.Button(I18n.t("ui.flow.btn.close"), null, () -> { }, false, true));
      }
    };
  }
  static String pct(double v) { return Double.isNaN(v) ? "–" : Math.round(100 * v) + "%"; }

  // ---------------------------------------------------------------- restart, play again, Match

  /** A restart can be made here: a full module (the Guest never sets a game out), or another player at the table to do it. */
  boolean mayRestart() { return m.setup != null || !Lobby.others().isEmpty(); }

  /** Start this scenario again with the same options: the same sides, or the sides changed. asMatch: the new game is
   *  the return game of a Match (game 1 just ended), or game 1 of a new Match. With another player at the table, he is
   *  asked first; the one with a full module sets it out (the asker when he can). */
  void restart(boolean swap, boolean asMatch) {
    Game g = m.game; if (g == null || m.scenarioName == null) return;
    if (!Lobby.others().isEmpty() && m.mySide() != null) {
      String id = CCSBUEModule.REQ + "-x" + (++m.requestSeq);
      String kind = asMatch ? "MATCH" : swap ? "SWAP" : "SAME";
      pending.put(id, new Object[] { swap, asMatch });
      GameModule.getGameModule().getServer().sendToOthers(new CCSBUEModule.RequestCmd(id, "RESTART", m.mySide().name(), kind + (m.setup != null ? "" : ":THEY")));
      m.panelFlash(I18n.t("ui.flow.restartProposed"));
      return;
    }
    if (m.setup == null) { m.panelFlash(I18n.t("ui.flow.guestRestart")); return; }
    doRestart(swap, asMatch, true);
  }
  /** From More… during a game: confirm first (the game in hand ends; its log is kept). */
  void restartAsked(boolean swap) {
    Game g = m.game; if (g == null || g.historySize() == 0) return;
    int ok = JOptionPane.showConfirmDialog(m.holder, I18n.t(swap ? "ui.flow.restartAskSwap" : "ui.flow.restartAsk"), I18n.t("ui.flow.restartTitle"), JOptionPane.OK_CANCEL_OPTION);
    if (ok == JOptionPane.OK_OPTION) restart(swap, false);
  }
  final Map<String, Object[]> pending = new HashMap<>();

  /** The other player asks to restart: agree (and change seats here when the sides change) or refuse. When the asker
   *  has only the Guest Module (":THEY"), this full module sets the new game out. */
  void answerRestart(CCSBUEModule.RequestCmd r) {
    Game g = m.game; if (g == null) return;
    String[] p = r.payload.split(":");
    String kind = p[0]; boolean weSetUp = p.length > 1 && "THEY".equals(p[1]);
    String who = I18n.side(g, Side.valueOf(r.from));
    String q = I18n.t("MATCH".equals(kind) ? "ui.flow.askMatch" : "SWAP".equals(kind) ? "ui.flow.askSwap" : "ui.flow.askRestart", who);
    int ok = JOptionPane.showConfirmDialog(m.holder, q, I18n.t("ui.flow.restartTitle"), JOptionPane.YES_NO_OPTION);
    boolean yes = ok == JOptionPane.YES_OPTION && (!weSetUp || m.setup != null);
    if (yes && !"SAME".equals(kind)) swapMySeat();
    GameModule.getGameModule().getServer().sendToOthers(new CCSBUEModule.ReplyCmd(r.id, yes));
    if (yes && weSetUp) doRestart(!"SAME".equals(kind), "MATCH".equals(kind), false);
  }
  /** A reply to our restart request; true when it was one. */
  boolean onReply(CCSBUEModule.ReplyCmd r) {
    Object[] run = pending.remove(r.id); if (run == null) return false;
    SwingUtilities.invokeLater(() -> {
      if (!r.accepted) { m.panelFlash(I18n.t("ui.module.declined")); return; }
      boolean swap = (Boolean) run[0], asMatch = (Boolean) run[1];
      if (m.setup != null) doRestart(swap, asMatch, true);
      else if (swap) swapMySeat();   // the Guest: the opponent's full module sets it out; our seat changes here
    });
    return true;
  }

  /** This computer's player takes the other side (a side held here; solo and hot-seat play both and keep them). */
  void swapMySeat() {
    Side mine = m.mySide(); if (mine == null || m.game == null) return;
    m.claimSide(CCSBUEModule.toChoice(CCSBUEModule.rosterName(mine.other())));
  }

  /** mySwap: this client changes its own seat (the asker; the answerer changed his before replying). */
  void doRestart(boolean swap, boolean asMatch, boolean mySwap) {
    Game g = m.game; if (g == null || m.setup == null) return;
    String scen = m.scenarioName;
    Set<String> o = new TreeSet<>();
    for (String x : g.options()) {
      if (x.startsWith("DICE:")) { o.add("SECURE_DICE"); continue; }   // secure dice again, from a new service game
      if (x.equals(ccsbue.engine.HiddenHands.OPTION) || x.equals(ccsbue.engine.HiddenHands.PROOF)) continue;   // hidden hands: the new game asks again
      if (x.startsWith("BY:") || x.startsWith(MatchScore.OPTION)) continue;
      if (x.startsWith("AI:") && swap) {   // the computer takes the side the player leaves
        String[] f = x.split(":", 3);
        if (f.length >= 2) { o.add("AI:" + (f[1].equals("TOP") ? "BOTTOM" : "TOP") + (f.length > 2 ? ":" + f[2] : "")); continue; }
      }
      o.add(x);
    }
    if (asMatch) {
      Object[] match = MatchScore.parse(g.options());
      boolean secondNow = match != null && (Integer) match[1] == 2;
      String id = Integer.toHexString(g.encodedHistory().get(0).hashCode() & 0x7fffffff);
      o.add(secondNow ? MatchScore.option(id, 1, null) : MatchScore.option(match != null ? (String) match[0] : id, 2, GameFigures.of(g)));
    }
    if (swap && mySwap && m.mySide() != null) swapMySeat();
    if (open != null) { open.dispose(); open = null; }
    AutoLog.end();   // this game's log is finished; the new game is logged on its own
    m.startNew(scen, o);
    m.startGame();
  }

  // ---------------------------------------------------------------- save and exit

  /** The folder and base name for the game's exports: beside its log, or a new game folder in the scenario's logs. */
  File[] exportBase() {
    File log = AutoLog.current;
    if (log != null) return new File[] { log.getParentFile(), new File(log.getParentFile(), log.getName().replaceFirst("\\.vlog$", "")) };
    File dir = AutoLog.folder(m.logName()); dir.mkdirs();
    File f = AutoLog.nextFile(dir);
    return new File[] { f.getParentFile(), new File(f.getParentFile(), f.getName().replaceFirst("\\.vlog$", "")) };
  }

  void exitDialog() {
    Game g = m.game; if (g == null) return;
    JCheckBox vsav = new JCheckBox(I18n.t("ui.flow.exit.vsav"), true), jpg = new JCheckBox(I18n.t("ui.flow.exit.jpg"), true), blog = new JCheckBox(I18n.t("ui.flow.exit.blog"), true);
    JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    for (JComponent c : new JComponent[] { vsav, jpg, blog }) p.add(c);
    p.add(Box.createVerticalStrut(6));
    p.add(new JLabel(I18n.t("ui.flow.exit.where", exportBase()[0].getPath())));
    Object[] opts = { I18n.t("ui.flow.exit.saveExit"), I18n.t("ui.flow.exit.saveOnly"), I18n.t("ui.flow.exit.cancel") };
    int ch = JOptionPane.showOptionDialog(m.holder, p, I18n.t("ui.flow.exit.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts, opts[0]);
    if (ch != 0 && ch != 1) return;
    List<String> done = save(vsav.isSelected(), jpg.isSelected(), blog.isSelected());
    if (!done.isEmpty()) GameModule.getGameModule().warn(I18n.t("ui.flow.saved", String.join(", ", done)));
    if (ch == 0) SwingUtilities.invokeLater(() -> GameModule.getGameModule().getGameState().closeGame());
  }

  /** Save the chosen exports beside the game's log; the files written. */
  List<String> save(boolean vsav, boolean jpg, boolean blog) {
    List<String> out = new ArrayList<>();
    Game g = m.game; if (g == null) return out;
    AutoLog.flush();
    File base = exportBase()[1];
    String pic = null;
    if (jpg) {
      File f = new File(base.getPath() + ".jpg");
      try { javax.imageio.ImageIO.write(picture(g), "jpg", f); out.add(f.getName()); pic = f.getName(); } catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    }
    if (blog) {
      File f = new File(base.getPath() + " report.md");
      String md = BattleReport.markdown(g, new String[] { m.playerName(Side.TOP), m.playerName(Side.BOTTOM) }, CCSBUEModule.VERSION, pic, java.time.LocalDate.now());
      try { java.nio.file.Files.write(f.toPath(), md.getBytes(java.nio.charset.StandardCharsets.UTF_8)); out.add(f.getName()); } catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    }
    if (vsav) {
      File f = new File(base.getPath() + ".vsav");
      try { GameModule.getGameModule().getGameState().saveGame(f); out.add(f.getName()); } catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    }
    return out;
  }

  /** The photo of this moment (the map's photo button, as CCA UE): beside the game's log, named by the action, or "end". */
  File photoFile() {
    Game g = m.game; if (g == null || g.historySize() == 0) return null;
    return new File(exportBase()[1].getPath() + (g.phase() == Game.Phase.OVER ? " end" : " action " + g.historySize()) + ".jpg");
  }
  /** Takes the photo (the battlefield as it stands, with its band) into the game's folder; its name on the prompt bar. */
  void takePhoto() {
    Game g = m.game; File f = photoFile(); if (g == null || f == null || f.exists()) return;
    AutoLog.flush();
    try { javax.imageio.ImageIO.write(picture(g), "jpg", f); m.panel.note(I18n.t("ui.photo.saved", f.getName())); }
    catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    m.panel.board().repaint();
  }
  /** The battlefield as it stands, with a band above it naming the battle and the score. */
  BufferedImage picture(Game g) {
    JComponent board = m.panel.board();
    int w = Math.max(400, board.getWidth()), h = Math.max(300, board.getHeight()), band = 44;
    BufferedImage im = new BufferedImage(w, h + band, BufferedImage.TYPE_INT_RGB);
    Graphics2D g2 = im.createGraphics();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g2.setColor(new Color(0x2b2a33)); g2.fillRect(0, 0, w, band);
    MatchScore.Figures f = GameFigures.of(g);
    String title = I18n.text().scenarioPart(g.scenario, "name") + "  —  " + (f.winner < 0 ? I18n.t("ui.flow.over.draw") : I18n.t("ui.flow.over.wins", I18n.side(g, f.winner == 0 ? Side.TOP : Side.BOTTOM)))
        + "  " + I18n.side(g, Side.TOP) + " " + f.banners[0] + " – " + f.banners[1] + " " + I18n.side(g, Side.BOTTOM);
    g2.setColor(new Color(0xf3ecd6)); g2.setFont(new Font("SansSerif", Font.BOLD, 18)); g2.drawString(title, 14, 29);
    g2.translate(0, band);
    if (board.getWidth() > 0 && board.getHeight() > 0) board.printAll(g2);
    g2.dispose();
    return im;
  }
}
