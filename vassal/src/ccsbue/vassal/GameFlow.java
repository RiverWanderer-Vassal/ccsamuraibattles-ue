// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccsbue.engine.Game;
import ccsbue.results.BattleReport;
import ccsbue.results.GameFigures;
import ccue.results.MatchScore;
import ccue.results.MatchScore.Tie;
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

  /** The game-over and Match windows (core GameOver, v0.121.0: the score rows, Play again, Swap sides (Match), Save and
   *  exit; the Match window with its tie-breaks). The restart, seats and save stay this game's own. */
  final ccue.ui.GameOver over = new ccue.ui.GameOver(new ccue.ui.GameOver.Host() {
    @Override public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
    @Override public Component owner() { return m.holder; }
    @Override public String sideName(int side) { return I18n.side(m.game, side == 0 ? Side.TOP : Side.BOTTOM); }
    @Override public String player(int side) { return m.playerName(side == 0 ? Side.TOP : Side.BOTTOM); }
    @Override public String winsLine(int side) { return I18n.t("ui.flow.over.wins", sideName(side)); }
    @Override public String endLine() { return m.game == null ? null : GameFlow.endLine(m.game); }
    @Override public int turns() { return m.game == null ? 0 : (m.game.turn() + 1) / 2; }
    @Override public int actions() { return m.game == null ? 0 : m.game.historySize(); }
    @Override public MatchScore.Figures figures() { return GameFigures.of(m.game); }
    @Override public int bannersNeeded() { return m.game.bannersNeeded(); }
    @Override public Collection<String> options() { return m.game.options(); }
    @Override public boolean canStart() { return mayRestart(); }
    @Override public void restart(boolean swap, boolean asMatch) { GameFlow.this.restart(swap, asMatch); }
    @Override public void saveAndExit() { exitDialog(); }
    @Override public boolean tie(Tie t) { return ViewOptions.on(opt(t)); }
    @Override public void setTie(Tie t, boolean on) { ViewOptions.set(opt(t), on); }
    @Override public boolean busy() { return m.panel != null && m.panel.board().busy(); }
    // ---- Log result on commandsandcolors.net and the lead-in (core v0.177.0; Mark, 30 Dec 2026: "go with this")
    @Override public boolean sitePages() { return true; }
    @Override public String scenarioPage() { return m.game == null ? null : ccsbue.ui.Scenarios.link(m.game.scenario.code); }
    @Override public java.time.LocalDate endDate() { return ccue.results.GameEnd.live(0).date(); }
    @Override public String botName() { return m.computerGame() ? "Varrobot" : null; }
    @Override public double[] dieChances(int side) { return m.game == null ? null : GameFlow.dieChances(m.game, side == 0 ? Side.TOP : Side.BOTTOM); }
    @Override public int worstDeficit(int side) { return m.game == null ? -1 : GameFlow.worstDeficit(m.game, side == 0 ? Side.TOP : Side.BOTTOM); }
    @Override public ccue.ui.GameOver.Finish finish() { return m.game == null ? null : GameFlow.finish(m.game); }
    @Override public String gameKey() { return m.game == null || m.game.historySize() == 0 ? "" : m.game.encodedHistory().get(0); }
  });

  /** Each die side s threw for hits, as its chance of a hit (the faces that could hit, as the rules decided for that
   *  roll, over the die's six); Leader checks and other rolls not for hits left out. */
  static double[] dieChances(Game g, Side s) {
    List<Double> l = new ArrayList<>();
    for (Game.Roll x : g.rolls()) {
      if (x.side != s || x.hits < 0 || x.hitFaces == null || x.faces.isEmpty()) continue;
      double c = x.hitFaces.size() / 6.0;
      for (int i = 0; i < x.faces.size(); i++) l.add(c);
    }
    double[] out = new double[l.size()]; for (int i = 0; i < out.length; i++) out[i] = l.get(i);
    return out;
  }
  /** The most Victory Banners side s was behind at any point (banners only ever rise in Samurai Battles). */
  static int worstDeficit(Game g, Side s) {
    int mine = 0, theirs = 0, worst = 0;
    for (Msg x : g.logMsgs()) {
      if (!"log.banner".equals(x.key) || x.args.length < 2 || !(x.args[0] instanceof Side) || !(x.args[1] instanceof Number)) continue;
      if (x.args[0] == s) mine = ((Number) x.args[1]).intValue(); else theirs = ((Number) x.args[1]).intValue();
      worst = Math.max(worst, theirs - mine);
    }
    return worst;
  }
  /** How the winner's last banner came, read from the final turn: several banners in that turn, a Leader lost, a unit
   *  that could not retreat, one already down to its last block, or a place held. Units by their formal names with
   *  their clan, as the battle log names them ("a Takeda Ashigaru Infantry Bowmen unit"). */
  /** "a Takeda Ashigaru Infantry Bowmen unit": the formal name with its clan. */
  static String unitName(Game g, ccsbue.engine.Piece p) {
    String formal = I18n.side(g, p.side) + " " + I18n.text().kind(p.kind);
    return I18n.t(formal.matches("(?i)^[aeiou].*") ? "ui.flow.lead.unitAn" : "ui.flow.lead.unit", formal);
  }
  static ccue.ui.GameOver.Finish finish(Game g) {
    if (g.phase() != Game.Phase.OVER || g.winner() == null || g.isDraw()) return null;
    Side w = g.winner();
    List<Msg> bl = g.bannerLog(w); List<int[]> info = g.bannerInfo(w);
    if (bl.isEmpty() || info.size() != bl.size()) return null;
    int lastTurn = info.get(info.size() - 1)[0], inLast = 0;
    for (int[] i : info) if (i[0] == lastTurn) inLast++;
    Msg why = bl.get(bl.size() - 1);
    if (inLast >= 2) {   // a storm of banners: name the last one lost when it was a unit or Leader (core v0.201.0)
      ccue.ui.GameOver.Finish f = new ccue.ui.GameOver.Finish(ccue.ui.GameOver.Finish.Kind.STORM); f.banners = inLast;
      if ("banner.piece".equals(why.key) && why.args.length > 0 && why.args[0] instanceof Msg.P) {
        ccsbue.engine.Piece p = g.piece(((Msg.P) why.args[0]).id);
        if (p != null) f.unit = p.isLeader() ? I18n.r(g, Msg.of("banner.piece", why.args[0])) : unitName(g, p);
      }
      return f;
    }
    if ("banner.piece".equals(why.key) && why.args.length > 0 && why.args[0] instanceof Msg.P) {
      ccsbue.engine.Piece p = g.piece(((Msg.P) why.args[0]).id);
      String name = I18n.r(g, Msg.of("banner.piece", why.args[0]));
      if (p.isLeader()) { ccue.ui.GameOver.Finish f = new ccue.ui.GameOver.Finish(ccue.ui.GameOver.Finish.Kind.LEADER); f.unit = name; return f; }
      String a = unitName(g, p);
      // a retreat it could not complete, in its last log lines
      List<Msg> lm = g.logMsgs(); boolean blocked = false;
      for (int i = lm.size() - 1, n = 0; i >= 0 && n < 12; i--, n++) {
        Msg x = lm.get(i);
        if ("log.retreatBlocked".equals(x.key) && x.args.length > 0 && x.args[0] instanceof Msg.P && ((Msg.P) x.args[0]).id == p.id) { blocked = true; break; }
      }
      if (blocked) { ccue.ui.GameOver.Finish f = new ccue.ui.GameOver.Finish(ccue.ui.GameOver.Finish.Kind.NO_RETREAT); f.unit = a; return attack(g, w, p, true, f); }
      ccue.ui.GameOver.Finish f = new ccue.ui.GameOver.Finish(g.strengthBeforeLoss(p.id) == 1 ? ccue.ui.GameOver.Finish.Kind.PICKED_OFF : ccue.ui.GameOver.Finish.Kind.OTHER);
      f.unit = a; return attack(g, w, p, false, f);
    }
    if ("banner.objective".equals(why.key) || "banner.tent".equals(why.key) || "banner.capture".equals(why.key)) {
      ccue.ui.GameOver.Finish f = new ccue.ui.GameOver.Finish(ccue.ui.GameOver.Finish.Kind.OBJECTIVE);
      f.place = why.args.length > 0 ? I18n.r(g, Msg.of("banner.piece", why.args[0])) : null;
      if ("banner.tent".equals(why.key)) f.place = I18n.r(g, why);
      return f.place == null || f.place.isEmpty() ? new ccue.ui.GameOver.Finish(ccue.ui.GameOver.Finish.Kind.OTHER) : f;
    }
    return new ccue.ui.GameOver.Finish(ccue.ui.GameOver.Finish.Kind.OTHER);
  }

  /** The deciding attack on the lost unit: the winner's last roll at it (who made it, Ranged or Close Combat) and, when
   *  the hits alone took it, the chance of that roll scoring them (as Napoleonics' GameFlow.finish, core v0.199.8). */
  static ccue.ui.GameOver.Finish attack(Game g, Side w, ccsbue.engine.Piece lost, boolean noRetreat, ccue.ui.GameOver.Finish f) {
    List<Game.Roll> rs = g.rolls();
    for (int i = rs.size() - 1; i >= 0; i--) {
      Game.Roll r = rs.get(i);
      if (r.side != w || r.targetId != lost.id || r.title == null || r.title.args.length == 0 || !(r.title.args[0] instanceof Msg.P)) continue;
      ccsbue.engine.Piece by; try { by = g.piece(((Msg.P) r.title.args[0]).id); } catch (RuntimeException e) { break; }
      if (by.isLeader()) break;
      String formal = I18n.side(g, by.side) + " " + I18n.text().kind(by.kind);
      String phrase = I18n.t(formal.matches("(?i)^[aeiou].*") ? "ui.flow.lead.unitAn" : "ui.flow.lead.unit", formal);
      f.attackers = I18n.t("roll.ranged".equals(r.title.key) ? "ui.flow.lead.byRanged" : "ui.flow.lead.byClose", phrase);
      if (!noRetreat && r.hitFaces != null && !r.faces.isEmpty()) {
        double pHit = r.hitFaces.size() / (double) ccsbue.engine.Types.Face.DIE.length;
        int need = Math.max(1, g.strengthBeforeLoss(lost.id));
        double[] d = new double[r.faces.size()]; Arrays.fill(d, pHit);
        f.chance = ccue.results.LuckShare.atLeast(d, need);
      }
      break;
    }
    return f;
  }

  // ---------------------------------------------------------------- game over

  /** After each refresh: the game has just ended (not while a log is stepped through): show the score once the board
   *  has shown the deciding step. */
  void afterAction() {
    Game g = m.game;
    if (g != null && g.phase() != Game.Phase.OVER && g.historySize() > 0 && !replaying()) over.matchBegins();
    if (g == null || g.phase() != Game.Phase.OVER || replaying() || g.historySize() == 0) return;
    over.gameEnded(g.encodedHistory().get(0) + "#" + g.historySize());
    // the test report is offered when the game is closed, not now (Mark, 6 Dec 2026: "Wait for the close of the game or the module itself")
  }
  static boolean replaying() {
    GameModule gm = GameModule.getGameModule();
    return gm != null && gm.getBasicLogger() != null && gm.getBasicLogger().isReplaying();
  }

  void showOver() { Game g = m.game; if (g == null || g.phase() != Game.Phase.OVER) return; over.showOver(); }

  /** The log's closing line (who won and how), in the player's language, or null. */
  static String endLine(Game g) {
    List<Msg> l = g.logMsgs();
    for (int i = l.size() - 1; i >= 0; i--) if (BattleReport.END.contains(l.get(i).key)) return I18n.r(g, l.get(i));
    return null;
  }
  static ViewOptions.Opt opt(Tie t) {
    switch (t) { case LUCK: return ViewOptions.Opt.MATCH_BY_LUCK; case OBJECTIVES: return ViewOptions.Opt.MATCH_BY_OBJECTIVES; case LEADERS: return ViewOptions.Opt.MATCH_BY_LEADERS; default: return ViewOptions.Opt.MATCH_BY_BLOCKS; }
  }

  // ---------------------------------------------------------------- restart, play again, Match

  /** A restart can be made here: a full module (the Guest never sets a game out), or another player at the table to do it. */
  boolean mayRestart() { return m.setup != null || !Lobby.others().isEmpty(); }

  /** Start this scenario again with the same options: the same sides, or the sides changed. asMatch: the new game is
   *  the return game of a Match (game 1 just ended), or game 1 of a new Match. With another player at the table, he is
   *  asked first; the one with a full module sets it out (the asker when he can). */
  void restart(boolean swap, boolean asMatch) {
    Game g = m.game; if (g == null || m.scenarioName == null) return;
    String tag = asMatch ? over.matchTag() : "";   // the starter's tie-breaks, for both players (Mark, 30 Dec 2026)
    if (!Lobby.others().isEmpty() && m.mySide() != null) {
      String id = CCSBUEModule.REQ + "-x" + (++m.requestSeq) + tag;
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
    if ("MATCH".equals(kind)) q = over.askMatch(q, r.id);   // tie-breaks that differ from the standard, told before the start (Mark, 30 Dec 2026)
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
      if (x.equals(ccsbue.engine.HiddenHands.OPTION) || x.equals(ccsbue.engine.HiddenHands.PROOF) || x.equals(ccsbue.engine.HiddenHands.ROLLS) || x.startsWith(ccsbue.engine.HiddenHands.DRAGONS + ":")) continue;   // hidden hands: the new game asks again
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
      o.add(over.nextMatchOption(id, GameFigures.of(g)));
    }
    if (swap && mySwap && m.mySide() != null) swapMySeat();
    over.close();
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
