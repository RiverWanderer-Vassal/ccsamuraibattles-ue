// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;
import ccue.vassal.ServerPlay;
import ccue.vassal.DiceService;
import ccue.engine.Side;
import ccue.engine.Fair;

import ccue.vassal.DiceService;
import ccue.engine.Side;
import ccue.engine.Fair;
import ccsbue.engine.Action;
import ccsbue.engine.*;
import ccsbue.engine.Types.*;
import ccsbue.ui.*;
import java.awt.*;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.AbstractConfigurable;
import VASSAL.build.Buildable;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameComponent;
import VASSAL.build.module.PlayerRoster;
import VASSAL.build.module.documentation.HelpFile;
import VASSAL.command.Command;
import VASSAL.command.CommandEncoder;
import VASSAL.command.NullCommand;

/**
 * Commands & Colors: Samurai Battles - Ultimate Edition for Vassal — the rules-enforced game, hosted in VASSAL.
 *
 * VASSAL provides the window, chat, server play, PBEM logs and save files; the rules engine (ccsbue.engine) holds the
 * game. Every player input is one engine Action, carried in an {@link ActionCmd} with the dice and draws its
 * originating client generated, so all clients, logs and saves replay to the same state. Saves store the scenario
 * code and the action history ({@link StateCmd}).
 *
 * Sides: VASSAL's player roster has "Top", "Bottom" and "Solo". CCA armies change with every scenario (Carthaginian,
 * Roman, Greek…), so the roster names the scenario's two positions, as its set-up map does: Top is the army whose
 * baseline is the top edge in the published scenario, Bottom the other. The module shows them with the army's name
 * ("Top: Carthaginian").
 */
public final class CCSBUEModule extends AbstractConfigurable implements GameComponent, CommandEncoder, Controller {
  static final String P_ACTION = "CCSBUEA\t", P_STATE = "CCSBUES\t", P_REQUEST = "CCSBUEQ\t", P_REPLY = "CCSBUEY\t", P_SETUP = "CCSBUEU\t", P_TEXT = "CCSBUET\t", P_GUEST = "CCSBUEG\t", P_CHECK = "CCSBUEK\t", P_TABLE = "CCSBUEW\t", P_VERSION = "CCSBUEV\t", P_SEATS = "CCSBUEP\t";
  /** Player clocks (core PlayerClocks): game key, record, whether to say it (Pause / Resume). Older modules skip it. */
  static final String P_CLOCKS = "CCSBUEC\t";
  /** The pointer (Pointer.java), live: who, where, x, y, flashing, on; never logged. Its flashes in the log (by email).
   *  Older modules skip both. */
  static final String P_POINTER = "CCSBUEX\t", P_POINTMARK = "CCSBUEM\t";
  /** A line of sight thread shared with Cmd / Ctrl (core LosThread): who, from, to. Never logged; older modules skip it. */
  static final String P_LOS = "CCSBUEH\t";
  static final String P_FLARE = "CCSBUEF\t";
  /** This module's version: the build's, or for tests the one in -Dccsbue.test.version. */
  static String version() { return System.getProperty("ccsbue.test.version", VERSION); }
  /** The game's times (core GameTimes, v0.154.0; as CCN's CCN6T): each action's wall-clock time, the whole record in
   *  every save and in the starting state of the log being written. Older modules skip the tag. */
  static final String P_TIMES = "CCSB6T\t";
  public static final String VERSION = "0.0.111";
  /** The module's full name, as the version messages give it. */
  static final String MODULE_NAME = "Commands & Colors: Samurai Battles - Ultimate Edition for Vassal";
  /** Turn-based games held on the server, with Discord notes and game channels (ServerPlay, from CCN UE by way of CCM UE;
   *  Mark, 29 Dec 2026: "the same level of integration as 12 days"). */
  final ccue.vassal.ServerPlay server = new ccue.vassal.ServerPlay(new ServerHost(this));
  /** Why the last action received failed this computer's rules check, or null; and why the last loadState could not
   *  rebuild its history. A turn-based game reports another seat's refused move to the server's audit page. */
  volatile String refusedWhy, rebuildWhy;
  /** A computer player holds a side (bot games never go on the server: core principle). */
  boolean computerGame() { return game != null && ccue.seat.SeatPlayers.choice(game.options()) != null; }
  /** "0.0.39" against "0.0.40": negative when a is older. */
  static int compareVersions(String a, String b) {
    String[] x = a.split("\\."), y = b.split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? verPart(x[i]) : 0, q = i < y.length ? verPart(y[i]) : 0;
      if (p != q) return Integer.compare(p, q);
    }
    return 0;
  }
  private static int verPart(String s) { try { return Integer.parseInt(s.replaceAll("[^0-9].*$", "")); } catch (NumberFormatException e) { return 0; } }
  /** The name shown in games: signed in with Discord, the account's player name; else the Quick setup's name, else Vassal's. */
  static String localName() {
    try { String an = ccue.vassal.AccountIdentity.get().name(); if (an != null && !an.isEmpty()) return an; } catch (RuntimeException e) { /* not yet */ }
    String n = quickSetup != null ? quickSetup.displayName() : null;
    if (n == null || n.isEmpty()) { Object rn = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME); n = rn == null ? "" : rn.toString(); }
    return n.isEmpty() ? "Player" : n;
  }
  /** Turn-based games waiting for this player: asked when the Start Screen shows (at most every two minutes) and every
   *  five minutes while the module runs; the Start Screen is redrawn with the count, the Dock icon shows it, and the
   *  first time a session the chat says so too (as CCN UE). */
  boolean waitingAnnounced; javax.swing.Timer waitingTimer; int shownWaiting;
  void checkServerGames() {
    if (GraphicsEnvironment.isHeadless()) return;
    if (waitingTimer == null) {
      waitingTimer = new javax.swing.Timer(300_000, e -> { ServerPlay.checkedAt = 0; checkServerGames(); });
      waitingTimer.start();
    }
    if (System.currentTimeMillis() - ServerPlay.checkedAt < 120_000) return;
    ServerPlay.checkedAt = System.currentTimeMillis();
    ServerPlay.checkWaiting(() -> {
      List<String> w = ServerPlay.waiting; int n = w == null ? 0 : w.size();
      ServerPlay.badge(GameModule.getGameModule().getPlayerWindow());   // the count on the Dock icon, as Mail's
      if (frontCard != null && frontCard.isShowing() && shownWaiting != n && !Edition.GUEST) showFrontCard();
      if (n == 0 || waitingAnnounced) return;
      waitingAnnounced = true; GameModule.getGameModule().warn(I18n.t(n == 1 ? "ui.server.waitingChat1" : "ui.server.waitingChat", n));
    });
  }
  /** A turn-based game that could not be held on the server goes on by email: the first turn saved as a file to send. */
  void byEmailNote() { saveForEmail(); }
  static final String ROSTER_TOP = "Top", ROSTER_BOTTOM = "Bottom";

  private static CCSBUEModule instance;
  /** The scenario's code (the key saves and logs carry). */
  String scenarioName;
  /** The text of the scenario in play (#20): it travels with the game (CCSBUET), so a game replays as it was set out and the
   *  Guest Module, which has no library, can open it. */
  String scenarioText;
  Game game;
  GamePanel panel;
  JPanel holder;
  JPanel startCard;
  int requestSeq;
  /** This session's prefix for request ids: random, never GameModule.getUserId(), which is the player's VASSAL password
   *  (cc-ue-core docs/fair-play.md, "The player's password"; CCA 0.1.84). */
  static final String REQ = Fair.nonce().substring(0, 12);
  /** Game over and what next (core standards). */
  final GameFlow flow = new GameFlow(this);
  @Override public void restartGame(boolean swap) { flow.restartAsked(swap); }
  @Override public boolean canRestart() { return flow.mayRestart(); }
  @Override public void showGameOver() { flow.showOver(); }
  @Override public File photoFile() { return flow.photoFile(); }
  @Override public void takePhoto() { flow.takePhoto(); }
  @Override public void afterRefresh() { flow.afterAction(); autoFlags(); autoForced(); tickClocks(); }
  // ---------------------------------------------------------------- player clocks (core PlayerClocks; standards "Player clocks", as CCA)
  /** The clocks, or null: online games only, from their start (an email, file, hot-seat or solo game has none, nor one
   *  that goes online part-way). They travel beside the record (ClocksCmd), never in it. */
  ccue.engine.PlayerClocks clocks;
  /** The game the clocks (or their absence) belong to: its first step; and the step they last saw. */
  String clocksGame; int clocksStep = -1;
  void tickClocks() {
    if (game == null || game.historySize() == 0) return;
    String key = game.scenario.code + "/" + game.encodedHistory().get(0);
    if (!key.equals(clocksGame)) {   // a new game: clocks when it starts online
      clocksGame = key; clocksStep = -1;
      clocks = opponentPresent() && game.historySize() <= 3 ? new ccue.engine.PlayerClocks(Side.TOP.name(), Side.BOTTOM.name()) : null;
    }
    if (clocks == null) return;
    long now = System.currentTimeMillis();
    clocks.hold(game.phase() == Game.Phase.OVER || panel != null && panel.board().busy(), now);
    if (game.historySize() != clocksStep) {   // a step: the clock flips to the side the game now waits on (and a pause ends)
      clocksStep = game.historySize();
      Decision d = game.decision();
      clocks.waitOn(d == null || d.side == null ? null : d.side.name(), now);
    }
  }
  @Override public void afterClockTick() { if (clocks != null && game != null) clocks.hold(game.phase() == Game.Phase.OVER || panel != null && panel.board().busy(), System.currentTimeMillis()); }
  @Override public String clockText(Side s) { return clocks == null ? null : ccue.engine.PlayerClocks.format(clocks.ms(s.name(), System.currentTimeMillis())); }
  @Override public boolean clocksPaused() { return clocks != null && clocks.paused(); }
  @Override public String clocksPausedBy() { return clocks == null ? null : clocks.pausedBy(); }
  @Override public void toggleClocks() {
    if (clocks == null) { if (!observer()) panelFlash(I18n.t("ui.clock.none")); return; }   // F8 in a game without clocks says so (core v0.206.0)
    if (observer()) return;
    long now = System.currentTimeMillis();
    if (clocks.paused()) { clocks.resume(now); panelFlash(I18n.t("ui.clock.resumedBy", myName())); } else { clocks.pause(myName(), now); panelFlash(I18n.t("ui.clock.pausedBy", myName())); }
    if (onServer()) GameModule.getGameModule().getServer().sendToOthers(new ClocksCmd(clocksGame, clocks.encode(now), true));   // the table pauses together
  }
  /** The clocks beside the game: in saves and logs (restore), and to the table on Pause / Resume. */
  public static final class ClocksCmd extends Command {
    final String game, record; final boolean said;
    ClocksCmd(String game, String record, boolean said) { this.game = game; this.record = record; this.said = said; }
    @Override protected void executeCommand() {
      CCSBUEModule m = instance; if (m == null) return;
      ccue.engine.PlayerClocks c = ccue.engine.PlayerClocks.decode(record, System.currentTimeMillis()); if (c == null) return;
      boolean wasPaused = m.clocks != null && m.clocks.paused();
      m.clocks = c; m.clocksGame = game; if (m.game != null) m.clocksStep = m.game.historySize();
      if (said && c.paused() != wasPaused) m.panelFlash(I18n.t(c.paused() ? "ui.clock.pausedBy" : "ui.clock.resumedBy", c.pausedBy() == null || c.pausedBy().isEmpty() ? "?" : c.pausedBy()));
      if (m.panel != null) m.panel.repaint();
    }
    @Override protected Command myUndoCommand() { return null; }
  }
  String forcedDoneFor;
  /** A retreat, evade or leader's retreat with only one way to go is made by itself, and animated like any move (Mark,
   *  16 Nov 2026: "make retreats automatically for those steps where there is no other option"). The engine already
   *  takes a step with one hex by itself; this answers what is left: a leader whose only way is off the battlefield,
   *  and any such choice with a single hex and nothing else. An ordinary logged action; never in Manual or for the computer. */
  void autoForced() {
    Game g = game; if (g == null) return;
    Decision d = g.decision();
    if (d == null || !canActOn(d) || g.manual(d.side) || computerSeatNow(g) != null || replayingLog()) return;
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) return;
    Action a = null;
    if (d.kind == Decision.Kind.LEADER_RETREAT && d.hexes.isEmpty() && d.options.size() == 1 && d.options.contains("OFF")) a = new Action(Action.Type.LEADER_RETREAT, "OFF");
    else if ((d.kind == Decision.Kind.RETREAT || d.kind == Decision.Kind.LEADER_RETREAT) && d.hexes.size() == 1 && d.options.isEmpty() && !d.canDecline)
      a = new Action(d.kind == Decision.Kind.RETREAT ? Action.Type.RETREAT : Action.Type.LEADER_RETREAT, d.hexes.get(0).toString());
    if (a == null) return;
    String key = g.encodedHistory().get(0) + "#" + g.historySize();
    if (key.equals(forcedDoneFor)) return;
    forcedDoneFor = key;
    final Action act = a;
    javax.swing.Timer t = new javax.swing.Timer(450, e -> {   // a moment, so the step before it is seen
      Decision now = game == null ? null : game.decision();
      if (now == null || now.kind != d.kind || game.historySize() != g.historySize()) return;
      try { act(act); } catch (IllegalArgumentException ex) { /* the player answers */ }
    });
    t.setRepeats(false); t.start();
  }
  /** The flags decision answered here already (its game, history length). */
  String flagsDoneFor;
  /** The automatic flags at the retreat question now open (the least the player may choose), and that question's key. */
  String flagFloorKey; int flagFloor;
  @Override public int flagFloor() {
    Game g = game; if (g == null || flagFloorKey == null) return 0;
    Decision d = g.decision(); if (d == null || d.kind != Decision.Kind.IGNORE_FLAGS || g.encodedHistory().isEmpty()) return 0;
    return flagFloorKey.equals(g.encodedHistory().get(0) + "#" + g.historySize()) ? Math.min(flagFloor, d.max) : 0;
  }
  /**
   * Flags answered by themselves (Mark, 16 Nov 2026): a flag that may be ignored, but whose retreat would cost blocks,
   * is ignored; the rest are taken. Worked out by trying each answer on a copy of the game (the retreat played out
   * along its only or first route): the fewest flags ignored that loses no more blocks than ignoring them all. When
   * taking every flag costs nothing, the player still chooses (retreat or hold). The answer is an ordinary logged action.
   * Display option "Flags: ignore those that would cost blocks" (on by default); never in Manual or for the computer.
   */
  void autoFlags() {
    Game g = game; if (g == null || !ViewOptions.on(ViewOptions.Opt.AUTO_FLAGS)) return;
    Decision d = g.decision();
    if (d == null || d.kind != Decision.Kind.IGNORE_FLAGS || !canActOn(d) || g.manual(d.side) || computerSeatNow(g) != null) return;
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy || replayingLog()) return;
    String key = g.encodedHistory().get(0) + "#" + g.historySize();
    if (key.equals(flagsDoneFor)) return;
    flagsDoneFor = key;
    // only flags ignored for free (support, a leader, the unit itself, terrain) are answered here; a Dragon card's are the player's (Mark, 29 Dec 2026)
    int unit = d.subject, max = d.freeMax < 0 ? d.max : Math.min(d.max, d.freeMax); if (max <= 0) return;
    int[] loss = new int[max + 1];
    List<String> h = g.encodedHistory();
    for (int k = 0; k <= max; k++) {
      try {
        Game c = g.again(h);
        int before = c.piece(unit).blocks;
        c.apply(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(k)));
        loss[k] = bestRetreatLoss(c, unit, before, 0, new int[] { 400 });   // the retreat that loses least (its hexes stay the player's)
      } catch (RuntimeException e) { return; }   // anything unexpected: the player answers
    }
    // core FlagIgnore.fewest (v0.152.0, Mark's rule): the fewest flags that lose no more blocks than ignoring all it may,
    // so the unit still retreats as far as is free; when a full retreat costs nothing, the player chooses
    int n = ccue.engine.FlagIgnore.fewest(loss, false, false);
    if (n == ccue.engine.FlagIgnore.ASK || n == 0) return;
    if (ccue.engine.FlagIgnore.askForMore(n, d.max)) {   // core v0.153.0 (Mark: "beyond that, any ignoring is voluntary"): ask at once, the automatic flags the least
      flagFloorKey = key; flagFloor = n;
      SwingUtilities.invokeLater(() -> { if (panel != null) panel.refresh(); panelFlash(I18n.t("ui.flags.autoMore", I18n.piece(game, game.piece(unit)), n)); });
      return;
    }
    SwingUtilities.invokeLater(() -> {
      Decision now = game == null ? null : game.decision();
      if (now == null || now.kind != Decision.Kind.IGNORE_FLAGS || game.historySize() != g.historySize()) return;
      try { act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))); panelFlash(I18n.t("ui.flags.auto", I18n.piece(game, game.piece(unit)), n)); }
      catch (IllegalArgumentException ex) { /* the player answers */ }
    });
  }
  /** The fewest blocks the unit can lose retreating from here, trying each retreat hex (budget: games replayed). */
  public static int bestRetreatLoss(Game c, int unit, int before, int depth, int[] budget) {
    Decision x = c.decision();
    if (depth >= 12 || x == null || x.kind != Decision.Kind.RETREAT || x.subject != unit || x.hexes.isEmpty()) {
      Piece u = c.piece(unit); return before - (u.gone ? 0 : u.blocks);
    }
    int best = Integer.MAX_VALUE;
    List<String> h = c.encodedHistory();
    for (int i = 0; i < x.hexes.size(); i++) {
      Game n = i == x.hexes.size() - 1 || budget[0] <= 0 ? c : c.again(h);
      if (n != c) budget[0]--;
      n.apply(new Action(Action.Type.RETREAT, x.hexes.get(i).toString()));
      best = Math.min(best, bestRetreatLoss(n, unit, before, depth + 1, budget));
      if (n == c) break;   // the last choice (or out of budget) used this copy itself
    }
    return best;
  }
  boolean replayingLog() { GameModule gm = GameModule.getGameModule(); return gm != null && gm.getBasicLogger() != null && gm.getBasicLogger().isReplaying(); }
  final Map<String, Action> pendingOverrides = new HashMap<>();

  // ---------------------------------------------------------------- secure dice between the two clients (see Fair)
  /** This client's chain for this session: its secret, its published commitment and the links used so far. */
  String mySecret, myCommit; int myUsed;
  /** The opponent's commitment and the furthest link of it seen this session (later answers must go further down). */
  String peerCommit, peerMax;
  /** Actions waiting for the opponent's answer: request id -> action (with the value sent). */
  final Map<String, Action> rollPending = new HashMap<>();
  final Map<String, String> rollValue = new HashMap<>(), rollPin = new HashMap<>();
  /** Actions waiting for the opponent's commitment before they can be sent as requests. */
  final List<Action> awaitingCommit = new ArrayList<>();
  javax.swing.Timer rollTimer;
  static final int ROLL_WAIT_MS = 20000;

  void resetSecure() { mySecret = myCommit = peerCommit = peerMax = null; myUsed = 0; rollPending.clear(); rollValue.clear(); awaitingCommit.clear(); if (rollTimer != null) rollTimer.stop(); }
  void sendCommit() {
    if (mySide() == null || GameModule.getGameModule().getServer() == null) return;
    if (!amResponder()) { GameModule.getGameModule().getServer().sendToOthers(new RequestCmd("c" + (++requestSeq), "COMMITQ", mySide().name(), "")); return; }   // ask the other side's responder
    if (mySecret == null) { mySecret = Fair.secret(); myCommit = Fair.link(mySecret, 0); myUsed = 0; }
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd("c" + (++requestSeq), "COMMIT", mySide().name(), myCommit));
  }
  /** Both players online with sides: rolls and draws are agreed between the two clients. */
  boolean securePlay() { return game != null && game.options().contains("SEEDED") && opponentPresent(); }
  /** Would this action roll dice or draw cards? (tried on a copy of the game) */
  boolean needsRandom(Action a) {
    try { Game copy = game.trial(Action.decode(a.core())); return copy.lastStepRevealed(); }
    catch (RuntimeException ex) { return false; }
  }
  void requestRoll(Action a) {
    if (peerCommit == null) { awaitingCommit.add(a); sendCommit(); startRollTimer(); return; }
    String id = REQ + "-r" + (++requestSeq), value = Fair.nonce();
    rollPending.put(id, a); rollValue.put(id, value); rollPin.put(id, peerCommit);
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd(id, "ROLL", mySide().name(), a.core() + "\u0001" + value + "\u0001" + peerCommit));
    panelFlash(I18n.t("ui.module.secureWaiting"));
    startRollTimer();
  }
  void startRollTimer() {
    if (rollTimer == null) { rollTimer = new javax.swing.Timer(ROLL_WAIT_MS, e -> rollTimeout()); rollTimer.setRepeats(false); }
    rollTimer.restart();
  }
  /** No answer from the opponent's client: the player may roll here instead (marked unsecured). */
  void rollTimeout() {
    if (rollPending.isEmpty() && awaitingCommit.isEmpty()) return;
    List<Action> waiting = new ArrayList<>(rollPending.values()); waiting.addAll(awaitingCommit);
    int ok = JOptionPane.showConfirmDialog(holder, I18n.t("ui.module.secureNoAnswer"), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION);
    if (ok != JOptionPane.YES_OPTION) { startRollTimer(); return; }
    rollPending.clear(); rollValue.clear(); awaitingCommit.clear();
    for (Action a : waiting) { try { actLocal(Action.decode(a.core())); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }
  }
  /** The opponent's client asks for our answer: check it, make the seed, apply the action and send it to everyone. */
  void answerRoll(RequestCmd r) {
    String[] p = r.payload.split("\u0001");
    if (p.length != 3 || myCommit == null || !p[2].equals(myCommit)) { GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, false)); sendCommit(); return; }
    Action x;
    try {
      x = Action.decode(p[0]);
      Decision d = game.decision();
      if (x.type != Action.Type.OVERRIDE && x.type != Action.Type.CONCEDE && (d == null || d.side == null || !d.side.name().equals(r.from))) throw new IllegalArgumentException("not their decision");
      String link = Fair.link(mySecret, myUsed + 1);
      x.withSeed('P', Fair.seed(p[1], link, x.core()), p[1] + ":" + link + ":" + myCommit);
      game.applyRecorded(x);
      AutoLog.actionApplied(game, false);   // the opponent's action, rolled here
      timesNow(false);   // rolled and made here, now
      myUsed++;
    } catch (RuntimeException ex) { GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, false)); return; }
    GameModule.getGameModule().sendAndLog(new ActionCmd(r.from, x.encode()));
    recordPrint(); sendCheck();
    AutoLog.flushSoon(); SwingUtilities.invokeLater(ccue.vassal.UeDiscordStatus::changed);
    TestReports.acted(this);   // played here: its report is offered at its close or after a crash (Mark, 6 Dec 2026)
    if (panel != null) panel.refresh();
  }
  /** A secured action arrived: if it answers one of ours, its link must be a fresh one of the opponent's chain. */
  void checkSecured(Action a) {
    if (a.provenance() != 'P' || a.proof() == null) return;
    String[] f = a.proof().split(":");
    if (f.length != 3) return;
    String core = a.core();
    String done = null; for (Map.Entry<String, Action> e : rollPending.entrySet()) if (e.getValue().core().equals(core)) done = e.getKey();
    if (done == null) return;
    boolean ok = f[0].equals(rollValue.get(done)) && f[2].equals(peerCommit) && Fair.stepsTo(f[1], peerMax == null ? peerCommit : peerMax, Fair.CHAIN) > 0;
    rollPending.remove(done); rollValue.remove(done);
    if (ok) peerMax = f[1];
    else GameModule.getGameModule().warn(I18n.t("ui.module.secureFailed"));
    if (rollPending.isEmpty() && rollTimer != null) rollTimer.stop();
  }

  public static CCSBUEModule getInstance() { return instance; }

  // ---------------------------------------------------------------- Buildable / Configurable

  @Override public String[] getAttributeNames() { return new String[0]; }
  @Override public String[] getAttributeDescriptions() { return new String[0]; }
  @Override public Class<?>[] getAttributeTypes() { return new Class<?>[0]; }
  @Override public void setAttribute(String key, Object value) { }
  @Override public String getAttributeValueString(String key) { return null; }
  @Override public Class<?>[] getAllowableConfigureComponents() { return new Class<?>[0]; }
  @Override public HelpFile getHelpFile() { return null; }
  public static String getConfigureTypeName() { return "CCSB Ultimate Edition rules engine"; }
  @Override public void removeFrom(Buildable parent) { ccue.vassal.UeDiscordStatus.stop(); }

  /** The four Settings tabs, the same in every UE game and in this order (core SettingsTabs, standard "Settings in four
   *  tabs"; Mark, 30 Dec 2026): Game Display, Game Manual, Game Setup, Game System; no tab named after the module. */
  static String UI_TAB = "Game Display", MANUAL_TAB = "Game Manual", PREFS_TAB = "Game Setup", SYSTEM_TAB = "Game System";
  /** The Manual tab's options (core "Play levels are core"). */
  static final java.util.EnumSet<ViewOptions.Opt> MANUAL_OPTS = java.util.EnumSet.of(ViewOptions.Opt.MANUAL_CLICKOMATIC, ViewOptions.Opt.MANUAL_HINTS, ViewOptions.Opt.MANUAL_HOVER);
  static String tabOf(ViewOptions.Opt o) { return o == ViewOptions.Opt.AUTO_LOG ? SYSTEM_TAB : GAME_OPTS.contains(o) ? PREFS_TAB : MANUAL_OPTS.contains(o) ? MANUAL_TAB : UI_TAB; }   // Log every game automatically: System (core SettingsTabs.SHARED autoLog, v0.226.0)
  /** Game set-up options (the rest of ViewOptions are Display). */
  static final java.util.EnumSet<ViewOptions.Opt> GAME_OPTS = java.util.EnumSet.of(ViewOptions.Opt.QUICK_START, ViewOptions.Opt.SOLO_SHOW_HANDS, ViewOptions.Opt.PASS_AND_PLAY,
    ViewOptions.Opt.SOLO_RANDOM_FIRST_STRIKE, ViewOptions.Opt.AUTO_LOG, ViewOptions.Opt.YUKI_DRAGON_DECK, ViewOptions.Opt.REACT_ONLY_HOLDING);
  /**
   * Preferences are starting values: applied when a session starts (a new game, or a save or log opened), never live,
   * and nothing in a game writes back to them (in-game choices are for that game only).
   */
  final List<Runnable> prefsApply = new ArrayList<>();
  /** Every setting of this module shown in Preferences, with its default: (configurer, default) pairs, for What I've
   *  changed (core ChangedSettings, v0.128.0). Vassal's own settings are left alone. */
  final List<Object[]> restorable = new ArrayList<>();
  final ccue.vassal.ChangedSettings.Host changedHost = new ccue.vassal.ChangedSettings.Host() {
    public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
    public String where(String key) {
      for (ViewOptions.Opt o : ViewOptions.Opt.values()) if (key.equals("ccsbue." + o.name()) || key.startsWith("ccsbue." + o.name() + ".")) return tabOf(o);
      if (key.equals("ccsbue.DICE_URL") || key.equals("ccsbue.UPDATE_CHECK")) return SYSTEM_TAB;
      return key.startsWith("ccsbue.AI_") ? PREFS_TAB : UI_TAB;
    }
    public String name(VASSAL.configure.Configurer c) { String n = c.getName(); return n == null ? null : n.replace(PREF_SUB_MARK, "").trim().replaceAll(":$", ""); }
    public String prefix() { return "ccsbue."; }
  };

  @Override public void addTo(Buildable parent) {
    ccsbue.ui.BoardCanvas.stepsWaiting = this::stepsWaiting;   // the board is busy while steps wait their turn
    instance = this;
    AutoLog.names = () -> game == null ? null : new String[] { game.scenario.code, logPlayer(Side.TOP), logPlayer(Side.BOTTOM), gameKey(game), ccsbue.ui.Tournaments.logName(game) };   // the log's name (CCN's standard; core LogNames; a tournament game's own name)
    ccue.ui.GraphicsCards.start();   // the graphics card, read in the background for reports (core v0.141.0; no window)
    ccue.ui.ClickLatency.install();   // every click and key timed to the screen's answer, by control (core v0.34.0; shown in test reports)
    ccue.ui.WindowRules.install();   // no window of the module ever stays above another program's (core v0.31.0; Mark, 21 Nov 2026)
    BugReports.install(); BugReports.installFeedback();   // + Feedback… in the scenario browser (core Feedback); errors in this module's code come to its own issue form first (VASSAL 3.8 bug handlers)
    GameModule gm = GameModule.getGameModule();
    // text bundles and scenarios live in the module archive (VASSAL's class loader does not serve them as resources)
    Text.setResourceLoader(name -> { try { return gm.getDataArchive().getInputStream(name); } catch (IOException e) { return null; } });
    Scenarios.setLoader(name -> { try { return gm.getDataArchive().getInputStream(name); } catch (IOException e) { return null; } });
    if (!Edition.GUEST) Scenarios.setUserTexts(UserScenarios::texts);   // My scenarios (Save scenario, New scenario): the Full module only
    Text.setOverrides(lang -> {   // reviewers' corrections: <VASSAL conf dir>/ccsbue/ccsbue_<lang>.properties
      File f = new File(VASSAL.Info.getConfDir(), "ccsbue/ccsbue_" + lang + ".properties");
      try { return f.exists() ? new FileInputStream(f) : null; } catch (IOException e) { return null; }
    });
    I18n.setLanguage(VASSAL.i18n.Resources.getLocale().getLanguage());
    UI_TAB = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.DISPLAY, I18n::t); MANUAL_TAB = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.MANUAL, I18n::t);
    PREFS_TAB = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.SETUP, I18n::t); SYSTEM_TAB = ccue.ui.SettingsTabs.name(ccue.ui.SettingsTabs.Tab.SYSTEM, I18n::t);
    ccue.vassal.SettingsOrder.open(gm.getPrefs(), I18n::t);   // the four Settings tabs in core's order before any setting (v0.226.0)
    gm.addCommandEncoder(this);
    gm.getGameState().addGameComponent(this);
    Art.setLoader(name -> {   // sounds from sounds/ (core repo standard), falling back to images/ for older builds
      boolean sound = name.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(wav|mp3)$");
      if (sound) try { return gm.getDataArchive().getInputStream("sounds/" + name); } catch (IOException e) { /* an older module: images/ */ }
      try { return gm.getDataArchive().getInputStream("art/" + name); } catch (IOException e) { /* an older module: images/ */ }   // core standard "Art outside images/"
      try { return gm.getDataArchive().getInputStream("images/" + name); } catch (IOException e) { return null; }
    });
    ccue.vassal.VassalHooks.guard("old settings", () -> migratePrefs(gm));   // settings carried over from the module's old name (core v0.6.4 names)
    ccue.vassal.HangWatch.start("CCSB UE " + VERSION, () -> AutoLog.folder("x").getParentFile());   // a stalled screen writes "hang <time>.txt" to the logs folder (core v0.8.0)
    holder = new JPanel(new CardLayout());
    holder.setMinimumSize(new Dimension(300, 200));
    holder.add(new JPanel(), "empty");
    if (!Edition.GUEST) {   // tournament schedules (core ccue.tournament): the approved ones fetched at most once a day, off the event thread
      ccsbue.ui.Tournaments.init(VERSION, new File(VASSAL.Info.getConfDir(), "ccsbue/tournaments").toPath());
      Thread tf = new Thread(ccsbue.ui.Tournaments::refresh, "CCSB tournaments"); tf.setDaemon(true); tf.start();
      // who the player is in a tournament: their Discord sign-in, the commandsandcolors.net name and the secret their codes come from (core TournamentSignIn)
      ccue.vassal.TournamentSignIn.wire(ccsbue.ui.Tournaments.P, holder, I18n::t);
    }
    // the game above, VASSAL's chat (server play, PBEM messages) below it: a slim strip until playing online
    JComponent chat = gm.getChatter();
    // the chat indexed with the game's position ("t3.57": turn, action) and saved beside the game's log (core ChatLog;
    // Mark, 30 Nov 2026: "Error reporting and chat logging is key to module development")
    ccue.vassal.VassalHooks.guard("Discord status", this::startDiscord);   // the player's Discord status: "Playing Vassal · C&C Samurai Battles · Nagashino (1575)" (core UeDiscordStatus)
    ccue.vassal.ChatLog.position = () -> game == null ? null : "t" + game.turn() + "." + game.historySize();
    if (chat != null) ccue.vassal.ChatLog.install(chat);
    // VASSAL's chat where the player chose: below the game, beside it, in its own window or folded to the typing line
    // (core ChatPlace, standard "Where the chat sits", as CCA UE and CCN UE)
    gm.getPlayerWindow().getControlPanel().add(ccue.vassal.ChatPlaceLink.install("ccsbue", UI_TAB, I18n::t, holder), BorderLayout.CENTER);
    ScreenLayoutsCcsb.install(this, gm);   // a layout for each set of screens (core ScreenLayouts; standard "A layout for each set of screens")
    // every window's name ends with the game's short id, the main window names the battle (core MainTitle, v0.257.0)
    ccue.vassal.MainTitle.install(gm, "CCSB", "Commands & Colors: Samurai Battles", () -> battleOpen() ? (game.scenario.code + " " + gameKey(game)).trim() : null,
        () -> battleOpen() ? game.scenario.name : null, I18n::t);
    ccsbue.ui.GamePanel.comment = () -> TestReports.comment(this);   // Ctrl/Cmd+J or Shift+F8, More… (test reports and comments)
    newInstall = gm.getPrefs().getStoredValue("ccsbue.QUICK_START") == null;   // none of this module's settings yet: Quick setup first
    // What I've changed (core ChangedSettings, v0.128.0): first on the display tab, and in the Display… menu
    addOpt(gm, UI_TAB, new ccue.vassal.ChangedSettings.Row(gm, changedHost, restorable, prefsApply));
    ccsbue.ui.GamePanel.changedSettings = from -> ccue.vassal.ChangedSettings.show(gm, changedHost, restorable, prefsApply, from);
    // Preferences, four tabs (persisted by VASSAL); starting values only. Vassal makes a tab at its first option, so the
    // Manual options come first after the display tab's first rows, then Setup, then System (core SettingsTabs order)
    java.util.Map<ViewOptions.Opt, VASSAL.configure.Configurer> optCfgs = new java.util.EnumMap<>(ViewOptions.Opt.class);   // shown, by option
    final VASSAL.configure.StringEnumConfigurer[] piecesPick = new VASSAL.configure.StringEnumConfigurer[1]; final String[] pieceNames = new String[ViewOptions.PIECE_KEYS.length];
    java.util.List<ViewOptions.Opt> optOrder = new ArrayList<>(MANUAL_OPTS);
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) if (!MANUAL_OPTS.contains(o)) optOrder.add(o);
    for (ViewOptions.Opt o : optOrder) {
      if (o == ViewOptions.Opt.LABELS || o == ViewOptions.Opt.ONE_BLOCK || o == ViewOptions.Opt.HOVER_SUMMARY) continue;   // with FIGURES and TOOLTIPS, below
      if (o == ViewOptions.Opt.TOOLTIPS) {   // the two hover ticks kept unseen: Unit details takes their place (core v0.208.0)
        for (ViewOptions.Opt t : new ViewOptions.Opt[] { ViewOptions.Opt.TOOLTIPS, ViewOptions.Opt.HOVER_SUMMARY }) {
          VASSAL.configure.BooleanConfigurer kept = new VASSAL.configure.BooleanConfigurer("ccsbue." + t.name(), null, t.def); addOpt(gm, null, kept);
          ViewOptions.setQuiet(t, Boolean.TRUE.equals(kept.booleanValue()));
        }
        // Unit summary on hover (core v0.224.0; Mark, 1 Jan 2027: "leave on/off for the simple summary (on by default),
        // Shift for the full popup is always on"): one tick, on by default, under a new name so no older choice is read
        VASSAL.configure.BooleanConfigurer uc = new VASSAL.configure.BooleanConfigurer("ccsbue." + ccue.ui.UnitDetails.SUMMARY_PREF, I18n.t("ui.unitDetails.summary"), true);
        addOpt(gm, UI_TAB, uc);
        if (uc.getControls() instanceof javax.swing.JComponent) ((javax.swing.JComponent) uc.getControls()).setToolTipText(I18n.t("ui.unitDetails.summaryTip"));
        ccue.ui.UnitDetails.setSummary(!Boolean.FALSE.equals(uc.getValue()));
        uc.addPropertyChangeListener(ev -> ccue.ui.UnitDetails.setSummary(!Boolean.FALSE.equals(uc.getValue())));
        ViewOptions.setUnitSummarySaver(on -> { uc.setValue(on); try { gm.getPrefs().save(); } catch (java.io.IOException ignored) { } });
        optCfgs.put(o, uc); restorable.add(new Object[] { uc, Boolean.TRUE });
        continue;
      }
      if (o == ViewOptions.Opt.FIGURES || o == ViewOptions.Opt.TOOLTIPS) {   // one choice of three (core PieceLook, v0.130.0), kept as the two ticks it replaces
        boolean pieces = o == ViewOptions.Opt.FIGURES;
        ViewOptions.Opt o2 = pieces ? ViewOptions.Opt.LABELS : ViewOptions.Opt.HOVER_SUMMARY;
        VASSAL.configure.BooleanConfigurer a = new VASSAL.configure.BooleanConfigurer("ccsbue." + o.name(), null, o.def), b = new VASSAL.configure.BooleanConfigurer("ccsbue." + o2.name(), null, o2.def);
        VASSAL.configure.BooleanConfigurer c1 = pieces ? new VASSAL.configure.BooleanConfigurer("ccsbue." + ViewOptions.Opt.ONE_BLOCK.name(), null, false) : null;
        VASSAL.configure.BooleanConfigurer c2 = pieces ? new VASSAL.configure.BooleanConfigurer("ccsbue." + ViewOptions.Opt.BLOCK_ICONS.name(), null, false) : null;
        addOpt(gm, null, a); addOpt(gm, null, b); if (c1 != null) { addOpt(gm, null, c1); addOpt(gm, null, c2); }   // kept, not shown
        String[] keys = pieces ? ViewOptions.PIECE_KEYS : new String[] { "FULL", "SUMMARY", "NONE" };
        String[] names = new String[keys.length]; for (int i = 0; i < keys.length; i++) names[i] = I18n.t((pieces ? "ui.pieces." : "ui.prefs.hover.") + keys[i]);
        VASSAL.configure.StringEnumConfigurer pick = new VASSAL.configure.StringEnumConfigurer("ccsbue." + (pieces ? "PIECES" : "HOVER_PIECES"), I18n.t(pieces ? "ui.pieces" : "ui.prefs.hoverPieces"), names);
        addOpt(gm, UI_TAB, pick);
        java.util.function.IntSupplier fromTicks = () -> { boolean x = Boolean.TRUE.equals(a.booleanValue()), y = Boolean.TRUE.equals(b.booleanValue());
          boolean z = c1 != null && Boolean.TRUE.equals(c1.booleanValue()), w = c2 != null && Boolean.TRUE.equals(c2.booleanValue());
          return pieces ? Math.max(0, Arrays.asList(keys).indexOf(ViewOptions.keyOf(x, y, z, w))) : (!x ? 2 : y ? 1 : 0); };
        Runnable toTicks = () -> { int i = Math.max(0, Arrays.asList(names).indexOf(pick.getValueString())); String k = keys[i];
          boolean x = pieces ? k.equals("FIGURES") : i != 2, y = pieces ? k.equals("LABELS") : i == 1;
          if (!Boolean.valueOf(x).equals(a.booleanValue())) a.setValue(x); if (!Boolean.valueOf(y).equals(b.booleanValue())) b.setValue(y);
          ViewOptions.setQuiet(o, x); ViewOptions.setQuiet(o2, y);
          if (c1 != null) { boolean z = k.equals("ONE_BLOCK") || k.equals("BLOCK_ICONS"), w = k.equals("BLOCK_ICONS");
            if (!Boolean.valueOf(z).equals(c1.booleanValue())) c1.setValue(z); ViewOptions.setQuiet(ViewOptions.Opt.ONE_BLOCK, z);
            if (!Boolean.valueOf(w).equals(c2.booleanValue())) c2.setValue(w); ViewOptions.setQuiet(ViewOptions.Opt.BLOCK_ICONS, w); } };
        pick.setValue(names[fromTicks.getAsInt()]); toTicks.run();
        pick.addPropertyChangeListener(e -> toTicks.run());
        java.beans.PropertyChangeListener back = e -> { String t = names[fromTicks.getAsInt()]; if (!t.equals(pick.getValueString())) pick.setValue(t); };
        a.addPropertyChangeListener(back); b.addPropertyChangeListener(back); if (c1 != null) { c1.addPropertyChangeListener(back); c2.addPropertyChangeListener(back); }   // the Quick setup sets the ticks
        prefsApply.add(toTicks);
        optCfgs.put(o, pick); restorable.add(new Object[] { pick, names[0] });
        if (pieces) { piecesPick[0] = pick; System.arraycopy(names, 0, pieceNames, 0, names.length); }
        continue;
      }
      if (o == ViewOptions.Opt.STRENGTH_ICONS || o == ViewOptions.Opt.BLOCK_ICONS) continue;   // Pieces answers now (core v0.210.0 "Pieces choices"), kept with ONE_BLOCK above
      if (o == ViewOptions.Opt.FIGURE_BASES || o == ViewOptions.Opt.FIGURE_ICONS || o == ViewOptions.Opt.FIGURE_LEADER_ICONS) {   // under one answer of Pieces
        VASSAL.configure.BooleanConfigurer cfg = new VASSAL.configure.BooleanConfigurer("ccsbue." + o.name(), PREF_SUB_MARK + o.text(), o.def);
        addOpt(gm, UI_TAB, cfg);
        prefsApply.add(() -> ViewOptions.setQuiet(o, Boolean.TRUE.equals(cfg.booleanValue())));
        optCfgs.put(o, cfg); restorable.add(new Object[] { cfg, o.def });
        final String want = pieceNames[1]; final VASSAL.configure.StringEnumConfigurer pp = piecesPick[0];
        if (pp != null) subOf(cfg, () -> want.equals(pp.getValueString()), pp);
        continue;
      }
      Object[] ch = ViewOptions.choice(o);
      if (ch != null) {   // a choice of two in Preferences too (standards, "The same option, the same words"); stored as before
        VASSAL.configure.BooleanConfigurer stored = new VASSAL.configure.BooleanConfigurer("ccsbue." + o.name(), null, o.def);
        addOpt(gm, null, stored);   // kept, not shown
        String onT = I18n.t((String) ch[2]), offT = I18n.t((String) ch[3]);
        VASSAL.configure.StringEnumConfigurer pick = new VASSAL.configure.StringEnumConfigurer("ccsbue." + o.name() + ".choice", (ViewOptions.PARENT.containsKey(o) ? PREF_SUB_MARK : "") + I18n.t((String) ch[1]), new String[] { onT, offT });
        addOpt(gm, tabOf(o), pick);
        pick.setValue(Boolean.TRUE.equals(stored.booleanValue()) ? onT : offT);   // the stored setting decides (the shown words may change with the language)
        ViewOptions.setQuiet(o, Boolean.TRUE.equals(stored.booleanValue()));
        pick.addPropertyChangeListener(e -> { boolean v = onT.equals(pick.getValueString()); stored.setValue(v); ViewOptions.setQuiet(o, v); });
        stored.addPropertyChangeListener(e -> { boolean v = Boolean.TRUE.equals(stored.booleanValue()); ViewOptions.setQuiet(o, v); String t = v ? onT : offT; if (!t.equals(pick.getValueString())) pick.setValue(t); });
        optCfgs.put(o, pick); restorable.add(new Object[] { pick, o.def ? onT : offT });
        continue;
      }
      // a sub-option under its parent with the branch mark (core standard of 14 Dec 2026)
      VASSAL.configure.BooleanConfigurer cfg = new VASSAL.configure.BooleanConfigurer("ccsbue." + o.name(), (ViewOptions.PARENT.containsKey(o) ? PREF_SUB_MARK : "") + o.text(), o.def);
      addOpt(gm, tabOf(o), cfg);
      prefsApply.add(() -> ViewOptions.setQuiet(o, Boolean.TRUE.equals(cfg.booleanValue())));
      optCfgs.put(o, cfg); restorable.add(new Object[] { cfg, o.def });
    }
    for (java.util.Map.Entry<ViewOptions.Opt, ViewOptions.Opt> e : ViewOptions.PARENT.entrySet()) {   // greyed while the parent is off
      VASSAL.configure.Configurer child = optCfgs.get(e.getKey()), up = optCfgs.get(e.getValue());
      if (child == null || !(up instanceof VASSAL.configure.BooleanConfigurer)) continue;
      VASSAL.configure.BooleanConfigurer pc = (VASSAL.configure.BooleanConfigurer) up;
      subOf(child, () -> Boolean.TRUE.equals(pc.booleanValue()), pc);
    }
    // ---- the answers' side in the question strip (core standard "Answer buttons on the left or right", v0.140.0; from
    // CCN, Mark 22 Dec 2026: "a left hand mode that reverses the order to put the buttons from the left"): right by default
    { final String[] sn = { I18n.t("ui.answers.RIGHT"), I18n.t("ui.answers.LEFT") };
      VASSAL.configure.StringEnumConfigurer sc = new VASSAL.configure.StringEnumConfigurer("ccsbue.ANSWERS_SIDE", I18n.t("ui.answers.pref"), sn);
      sc.setValue(sn[0]); addOpt(gm, UI_TAB, sc); restorable.add(new Object[] { sc, sn[0] });
      Runnable ap = () -> ccsbue.ui.GamePanel.setAnswersLeft(Arrays.asList(sn).indexOf(sc.getValueString()) == 1);
      ap.run(); prefsApply.add(ap); sc.addPropertyChangeListener(e -> ap.run());
    }
    // ---- Graphics (core v0.97.0 GraphicsPower; standard "Light graphics on slow computers"; Mark, 17 Dec 2026: "not just
    // allow - actually turn off and grey out the option to switch it on"): Automatic (light on a computer measured as
    // slow) / Full / Light; the heavy options greyed with the reason while light, the saved choices kept
    { final String[] gk = { "AUTO", "FULL", "LIGHT" }; final String[] gn = new String[3];
      for (int i = 0; i < 3; i++) gn[i] = I18n.t("ui.light." + gk[i]);
      VASSAL.configure.StringEnumConfigurer gc = new VASSAL.configure.StringEnumConfigurer("ccsbue.GRAPHICS", I18n.t("ui.light.pref"), gn);
      gc.setValue(gn[0]); addOpt(gm, UI_TAB, gc); restorable.add(new Object[] { gc, gn[0] });
      Runnable ap = () -> ccue.ui.GraphicsPower.setMode(ccue.ui.GraphicsPower.Mode.valueOf(gk[Math.max(0, Arrays.asList(gn).indexOf(gc.getValueString()))]));
      ap.run(); gc.addPropertyChangeListener(e -> ap.run());
      // hidden: the real frames found this computer too slow in an earlier session (cleared by choosing Full)
      { // the solo card system last chosen (scenario chooser, Quick setup): kept, not shown among the preferences
        VASSAL.configure.StringConfigurer sc = new VASSAL.configure.StringConfigurer("ccsbue.SOLO_SYSTEM", "", "OPEN");
        addOpt(gm, null, sc);
        ViewOptions.setSoloSystem(sc.getValueString(), false);
        ViewOptions.setSoloSaver(m -> { sc.setValue(m); try { gm.getPrefs().save(); } catch (IOException ignored) { } });
      }
      final VASSAL.configure.BooleanConfigurer slow = new VASSAL.configure.BooleanConfigurer("ccsbue.GRAPHICS_SLOW", null, false);
      addOpt(gm, null, slow);
      ccue.ui.GraphicsPower.restore(Boolean.TRUE.equals(slow.booleanValue()));
      ccue.ui.GraphicsPower.setSaver(v -> SwingUtilities.invokeLater(() -> { slow.setValue(v); try { gm.getPrefs().save(); } catch (IOException ignored) { } }));
      gc.addPropertyChangeListener(e -> { if (gn[1].equals(gc.getValueString()) && Boolean.TRUE.equals(slow.booleanValue())) slow.setValue(false); });
      ccue.ui.GraphicsPower.addListener(() -> SwingUtilities.invokeLater(() -> {
        ViewOptions.lightChanged(); lightPrefs(optCfgs);
        if (panel != null) panel.refresh();
        if (ccue.ui.GraphicsPower.light() && panel != null && game != null) gm.warn(I18n.t("ui.light.now"));
      }));
      lightPrefs(optCfgs);
    }
    ViewOptions.setSaver(null);   // in-game choices never write back
    // ---- The game's question is hard to miss (core v0.112.0 PromptAttention; Mark, 22 Dec 2026): the prompt strip's gold
    // edge while the game waits for this screen's answer, strongly in the first games / always / never
    { final String[] ak = { "FIRST_GAMES", "ALWAYS", "NEVER" }; final String[] an = new String[3];
      for (int i = 0; i < 3; i++) an[i] = I18n.t("ui.attention." + ak[i]);
      VASSAL.configure.StringEnumConfigurer ac = new VASSAL.configure.StringEnumConfigurer("ccsbue.PROMPT_ATTENTION", I18n.t("ui.attention.pref"), an);
      ac.setValue(an[0]); addOpt(gm, UI_TAB, ac); restorable.add(new Object[] { ac, an[0] });
      prefsApply.add(() -> ccue.ui.PromptAttention.setMode(ccue.ui.PromptAttention.Mode.valueOf(ak[Math.max(0, Arrays.asList(an).indexOf(ac.getValueString()))])));
      Runnable ap = () -> ccue.ui.PromptAttention.setMode(ccue.ui.PromptAttention.Mode.valueOf(ak[Math.max(0, Arrays.asList(an).indexOf(ac.getValueString()))]));
      ap.run(); ac.addPropertyChangeListener(e -> ap.run());
    }
    ccue.vassal.VassalHooks.guard("tours", () -> Tours.register(gm));
    ScenarioBrowser.hiddenHandsOffered = HiddenPlay.OFFERED;   // hidden hands: built in, offered once switched on
    ccsbue.ui.GamePanel.debugHeader = () -> BugReports.environment();   // the debug details start with the module and computer
    { // the UE dice service's address (for testing another copy of the service; normally left as it is)
      if (System.getProperty("ccsbue.diceUrl") != null) DiceService.url = System.getProperty("ccsbue.diceUrl");   // the module's own test setting (core reads -Dccue.diceUrl)
      VASSAL.configure.StringConfigurer du = new VASSAL.configure.StringConfigurer("ccsbue.DICE_URL", I18n.t("ui.module.diceUrl"), DiceService.HOME);
      addOpt(gm, SYSTEM_TAB, du);
      prefsApply.add(() -> { if (System.getProperty("ccsbue.diceUrl") == null && du.getValueString() != null && !du.getValueString().trim().isEmpty()) DiceService.url = du.getValueString().trim(); });
      prefsApply.add(ccue.vassal.FairPlaySignIn::checkAtStart);   // signed in with Discord? new games then tell Fair Play who started them (core v0.95.0)
    }
    { // hover delay: VASSAL's own module-wide setting (General tab), registered here since the battlefield is the module's own
      String label, tab; try { label = VASSAL.i18n.Resources.getString("CounterDetailViewer.delay_prompt"); tab = VASSAL.i18n.Resources.getString("Prefs.general_tab"); }
      catch (RuntimeException e) { label = "Delay before automatic stack display (ms)"; tab = "General"; }
      VASSAL.configure.IntConfigurer hd = new VASSAL.configure.IntConfigurer(VASSAL.build.module.map.CounterDetailViewer.PREFERRED_DELAY, label, ViewOptions.hoverDelay());
      addOpt(gm, tab, hd);
      ViewOptions.setHoverDelay(hd.getIntValue(ViewOptions.hoverDelay()));
      hd.addPropertyChangeListener(e -> ViewOptions.setHoverDelay(hd.getIntValue(ViewOptions.hoverDelay())));
    }
    SwingUtilities.invokeLater(() -> syncMute(gm));   // after VASSAL's own options are registered
    { // Double-click: no effect / skip to the next phase (always) / only if it can be undone
      String[] modes = ViewOptions.DOUBLE_CLICK_MODES, labels = new String[modes.length];
      for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.dblclick." + modes[i]);
      VASSAL.configure.StringEnumConfigurer dc = new VASSAL.configure.StringEnumConfigurer("ccsbue.DOUBLE_CLICK", I18n.t("ui.dblclick"), labels);
      dc.setValue(labels[2]);
      addOpt(gm, UI_TAB, dc); restorable.add(new Object[] { dc, labels[2] });
      prefsApply.add(() -> { String v = dc.getValueString(); for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) ViewOptions.setDoubleClick(modes[i], false); });
      ViewOptions.setDoubleClickSaver(null);
      saveDoubleClick = m -> { for (int i = 0; i < modes.length; i++) if (modes[i].equals(m)) { dc.setValue(labels[i]); savePrefs(); } };
    }
    { // Enlarge cards on hover: Automatic / Always / Never (core CardZoom, v0.205.0; Mark, 31 Dec 2026: "this becomes the new default")
      String[] modes = ccue.ui.CardZoom.MODES, labels = new String[modes.length];
      for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.cardZoom." + modes[i]);
      VASSAL.configure.StringEnumConfigurer zc = new VASSAL.configure.StringEnumConfigurer("ccsbue." + ccue.ui.CardZoom.PREF, I18n.t("ui.cardZoom.label"), labels);
      zc.setValue(labels[0]);
      addOpt(gm, UI_TAB, zc); restorable.add(new Object[] { zc, labels[0] });
      VASSAL.configure.StringConfigurer moved = new VASSAL.configure.StringConfigurer("ccsbue." + ccue.ui.CardZoom.MOVED, "", "");
      addOpt(gm, null, moved);   // kept, not shown
      ccue.ui.CardZoom.migrateOnce(k -> { Object v = gm.getPrefs().getValue("ccsbue." + k); return v == null ? null : v.toString(); },
        (k, v) -> { if (k.equals(ccue.ui.CardZoom.PREF)) zc.setValue(labels[0]); else gm.getPrefs().setValue("ccsbue." + k, v); savePrefs(); });
      Runnable za = () -> { String v = zc.getValueString(); for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) ccue.ui.CardZoom.set(ccue.ui.CardZoom.parse(modes[i])); };
      za.run(); zc.addPropertyChangeListener(e -> za.run());
    }
    { // The put-away hint under a played card: On hover (default) / Always / Off (core CardLanding.Hint, v0.207.0; Mark,
      // 31 Dec 2026), shown for a player's first few cards too; the count kept here across sessions
      String[] modes = ccue.ui.CardLanding.HINT_MODES, labels = new String[modes.length];
      for (int i = 0; i < modes.length; i++) labels[i] = I18n.t("ui.cardHint." + modes[i]);
      VASSAL.configure.StringEnumConfigurer hc = new VASSAL.configure.StringEnumConfigurer("ccsbue." + ccue.ui.CardLanding.HINT_PREF, I18n.t("ui.cardHint.label"), labels);
      hc.setValue(labels[0]);
      addOpt(gm, UI_TAB, hc); restorable.add(new Object[] { hc, labels[0] });
      VASSAL.configure.IntConfigurer seen = new VASSAL.configure.IntConfigurer("ccsbue." + ccue.ui.CardLanding.HINT_SEEN_PREF, "", 0);
      addOpt(gm, null, seen);   // kept, not shown
      ccue.ui.CardLanding.hintSeen = () -> { Object v = seen.getValue(); return v instanceof Integer ? (Integer) v : 0; };
      ccue.ui.CardLanding.hintSeenSet = n -> { seen.setValue(n); savePrefs(); };
      Runnable ha = () -> { String v = hc.getValueString(); for (int i = 0; i < modes.length; i++) if (labels[i].equals(v) || modes[i].equals(v)) ccue.ui.CardLanding.hint = ccue.ui.CardLanding.parseHint(modes[i]); };
      ha.run(); hc.addPropertyChangeListener(e -> ha.run());
    }
    { // the scenario chooser's opening choice ("mode|side|level|where|solo"), also set by the Quick setup's Usual opponent
      VASSAL.configure.StringConfigurer last = new VASSAL.configure.StringConfigurer("ccsbue.START_CHOICE", "", "");
      addOpt(gm, null, last);   // kept, not shown
      ScenarioBrowser.loadChoice = () -> { Object v = gm.getPrefs().getValue("ccsbue.START_CHOICE"); return v == null || v.toString().isEmpty() ? null : v.toString(); };
      ScenarioBrowser.storeChoice = c -> { gm.getPrefs().setValue("ccsbue.START_CHOICE", c); savePrefs(); };
    }
    if (updatesPublished()) {   // a check for a new version at start-up (core ModuleUpdate; on by default; released builds only)
      updateCheckPref = new VASSAL.configure.BooleanConfigurer("ccsbue.UPDATE_CHECK", st("update.checkPref"), Boolean.TRUE);
      addOpt(gm, SYSTEM_TAB, updateCheckPref);
    }
    quickSetup = ccue.vassal.QuickSetupLink.install("ccsbue", SYSTEM_TAB, I18n::t);   // core Quick setup: the answers, and the name shown in games
    if (quickSetup != null && !quickSetup.answered() && !Edition.GUEST && !java.awt.GraphicsEnvironment.isHeadless()) EARLIER.start();   // the classic module looked for while the module opens (Quick setup's classic look)
    for (Runnable r : prefsApply) r.run();   // the session's starting values
    new javax.swing.Timer(1000, e -> startWatch()).start();   // seats change while a battle waits to start: Start follows (#30)
    new javax.swing.Timer(5000, e -> heartbeat()).start();
    SwingUtilities.invokeLater(this::checkServerGames);   // turn-based games waiting: the Dock count and the chat, even when the browser opens first
    ScenarioBrowser.inMainRoom = Lobby::inMainRoom;   // #43
    MapCache.dir = new File(AutoLog.folder("x").getParentFile(), "cache");   // the Guest's maps from commandsandcolors.net   // #51: a quiet table still compares its copies
    if (Edition.GUEST) {   // #20: the Guest Module says what it is, and tells the table so that Start passes over it
      SwingUtilities.invokeLater(() -> gm.warn(I18n.t("ui.guest.line")));
      new javax.swing.Timer(4000, e -> announceGuest()).start();
    } else computerSeatSetUp(gm);   // play against the computer (core v0.7.0 computer seat), when a computer player is here
    AutoLog.quietPrompts();   // games are logged automatically: no "Start new logfile?" question
    ccue.vassal.VassalHooks.guard("quick start", () -> quickStart(gm));
    measureGraphics();   // light graphics on a slow computer (core v0.97.0): the drawing timed a few seconds after opening
    SwingUtilities.invokeLater(() -> {
      VASSAL.build.module.ServerConnection sv = gm.getServer();
      if (sv != null) sv.addPropertyChangeListener(VASSAL.build.module.ServerConnection.CONNECTED, ev -> SwingUtilities.invokeLater(this::updateRetire));
      updateRetire();
    });
    ccue.vassal.VassalHooks.guard("Help menu", this::addHelpMenu);   // optional start-up steps never stop the module loading (core v0.91.0)
    JButton aids = new ccue.ui.ReadableButton(I18n.t("ui.panel.playerAids"));
    aids.setToolTipText(I18n.t("ui.module.playerAidsTip"));
    PlayerAids.game = () -> game;
    aids.addActionListener(e -> PlayerAids.show(gm.getPlayerWindow()));
    gm.getToolBar().add(aids); PreGameBar.game.add(aids); PreGameBar.toolbar = gm.getToolBar(); PreGameBar.apply();   // no bar, no Vassal buttons, no chat off the battlefield (as CCN UE)
    aidsButton = aids;
    ccue.vassal.VassalHooks.guard("Classic Vassal look", () -> lookSettings(gm));   // the classic module's toolbar in its place (its Charts are the player aids)
    if (!java.awt.GraphicsEnvironment.isHeadless()) ccsbue.ui.HoverStays.install();   // hover text stays up while the pointer is on the control (core standard)
    // #50 (Mark, 14 Nov 2026): no Play online or Resync on the toolbar. Hosting and joining go through New game › Online
    // and Join; Get the game from… and Join a game… are on the More… menu during a game.
  }

  static final int CHAT_ONLINE = 130;
  void openChat(int h) { ccue.ui.ChatPlace.openAtLeast(h); }

  boolean showServerPanel() {
    GameModule gm = GameModule.getGameModule();
    VASSAL.chat.ui.ChatServerControls sc = gm.getServerControls();
    if (sc == null) return false;
    JPanel cp = sc.getControls();
    try {
      if (cp.getTopLevelAncestor() == null) sc.toggleVisible();
      VASSAL.tools.swing.SplitPane sp = null;
      javax.swing.JSplitPane js = ccue.vassal.VassalHooks.chatSplit(sc);   // core's one door to Vassal's internals (v0.91.0)
      if (js instanceof VASSAL.tools.swing.SplitPane) sp = (VASSAL.tools.swing.SplitPane) js;
      if (sp != null) {
        sp.showRight();
        final VASSAL.tools.swing.SplitPane split = sp;
        SwingUtilities.invokeLater(() -> {
          split.revalidate();
          int w = split.getWidth();
          if (w > 900 && (split.getDividerLocation() > w - 300 || split.getDividerLocation() < 300)) split.setDividerLocation(w - 520);
        });
      } else {
        java.awt.Window w = SwingUtilities.getWindowAncestor(cp);
        if (w != null && w != gm.getPlayerWindow()) { w.setVisible(true); w.toFront(); }
      }
      return cp.getTopLevelAncestor() != null && (cp.isVisible() || (sp != null && sp.isRightVisible()));
    } catch (RuntimeException e) { return false; }
  }

  /** Tools: the module's utilities below Vassal's dividing line (Start Screen, Make a video from a game log…), and
   *  Vassal's Load Continuation, Refresh Counters and Debug Window hidden, as CCN UE and CCA UE (core standards, "Module
   *  utilities in Tools", Mark 29 Nov 2026). Vassal builds the menu itself, so its items are hidden again each time it opens. */
  void addToolsMenu() {
    try {
      JMenuBar mb = GameModule.getGameModule().getPlayerWindow().getJMenuBar();
      if (mb == null) return;
      ccue.vassal.ModuleMenus.Tools tl = new ccue.vassal.ModuleMenus.Tools();   // core: after Vassal's line, its unused entries hidden
      if (!Edition.GUEST) tl.startHereAsNew(I18n::t, this::previewAsNew);   // core v0.225.0: the Start Screen as a new player sees it, this session only
      tl.item(st("start.title"), ccue.ui.BrowserLook.tip(st("start.toolbarTip")), this::showFront);
      // Tools › Turn-based games… and Sign in with Discord… (Discord notes, as CCN UE; Mark, 13 Dec 2026: "add discord
      // sign in to all"; 29 Dec 2026: "the same level of integration as 12 days"). The Guest too: it joins turn-based games.
      tl.item(I18n.t("ui.server.menu"), ccue.ui.BrowserLook.tip(I18n.t("ui.server.menuTip")), () -> server.choose(GameModule.getGameModule().getPlayerWindow()));
      JMenuItem claim = tl.item(I18n.t("ui.server.claim"), null, () -> server.claim(GameModule.getGameModule().getPlayerWindow()));
      tl.item(I18n.t("ui.discord.menu"), ccue.ui.BrowserLook.tip(I18n.t("ui.discord.menuTip")), () -> server.discordNotes(GameModule.getGameModule().getPlayerWindow()));
      // Find an opponent (core v0.145.0 Offer and Join): the battle on the board up in a room of its own online
      JMenuItem offer = tl.item(I18n.t("ui.offer.menu"), ccue.ui.BrowserLook.tip(I18n.t("ui.offer.menuTip")), () -> { if (game != null) OnlineOffer.open(GameModule.getGameModule().getPlayerWindow(), game.scenario, mySide() == Side.TOP ? 1 : 0); });
      if (!Edition.GUEST) {
        tl.gameReport((k) -> st(k), () -> showReportDialog(null));   // Make a Game Report… (core v0.172.0; Mark, 30 Dec 2026)
        tl.item(I18n.t("ui.film.fromLog"), ccue.ui.BrowserLook.tip(I18n.t("ui.film.fromLogTip")), this::videoFromLog);
        tl.item(I18n.t("ui.classic.menu"), ccue.ui.BrowserLook.tip(I18n.t("ui.classic.menuTip")), this::importClassic);
      }
      claim.setEnabled(false);
      JMenu tools = tl.install(mb);
      if (tools == null) return;
      tools.addMenuListener(new javax.swing.event.MenuListener() {   // Claim only when the opponent ran out of time
        @Override public void menuSelected(javax.swing.event.MenuEvent e) { claim.setEnabled(server.mayClaim()); offer.setEnabled(game != null && game.winner() == null && !computerGame() && !OnlineOffer.channels().isEmpty()); }
        @Override public void menuDeselected(javax.swing.event.MenuEvent e) { }
        @Override public void menuCanceled(javax.swing.event.MenuEvent e) { }
      });
      // Window: every open window by name, to bring one back from behind the board (core WindowMenu, v0.140.0; standard "Window menu")
      { String help = null; try { help = VASSAL.i18n.Resources.getString("General.help"); } catch (RuntimeException e) { }
        boolean has = false; for (int i = 0; i < mb.getMenuCount(); i++) if (mb.getMenu(i) != null && I18n.t("ui.window.menu").equals(mb.getMenu(i).getText())) has = true;
        if (!has) ccue.vassal.WindowMenu.install(mb, I18n.t("ui.window.menu"), I18n.t("ui.window.none"), help); }
    } catch (RuntimeException e) { /* no Tools menu: Vassal laid out its menus differently */ }
  }

  /** Help › Battle notes: greyed while no game is open (core "Unavailable menu items are greyed out, not hidden"). */
  AbstractAction battleNotesAction;
  /** Help (as CCN UE, Mark 10–13 Nov 2026): Player Aids, Battle notes, the Community links in a menu of their own,
   *  Report an issue, and About (which holds the credits, buying the game and the licence). Copy debug details is on
   *  More…, and Rules › (core RuleBooks). */
  /** Mark's CCSB notebooks once he makes them public: none built in, so the links come only from ai/notebooks.json. */
  static final ccue.vassal.AiNotebooks AI_NOTEBOOKS = new ccue.vassal.AiNotebooks("ccsb", java.util.Map.of()).refresh();
  /** The line Ask AI copies: the game, the scenario, and whose turn and phase it is. */
  String aiContext() {
    ccue.ui.Coach.signal("askai.open");   // asked as the menu item is chosen: the module tutorial's signal
    Game g = game;
    if (g == null || g.scenario == null) return I18n.t("ui.askNb.contextNone");
    String sc = g.scenario.name + (g.scenario.date == null || g.scenario.date.isEmpty() ? "" : " (" + g.scenario.date + ")");
    if (g.phase() == Game.Phase.OVER) return I18n.t("ui.askNb.contextOver", sc);
    String side = g.sideName(g.active());
    return I18n.t("ui.askNb.context", sc, side == null ? "" : side, g.turn(), I18n.t("ui.panel.phase." + g.phase()));
  }
  void addHelpMenu() {
    SwingUtilities.invokeLater(this::addToolsMenu);
    // Help in core's standard order (core ModuleMenus, v0.165.0; standards "Help menu"): Rules ›, Ask AI ›, Player Aids,
    // the game's own aids (Board colours, Battle notes), the Guest's own, Community › (with this scenario's page),
    // Report an issue…, Privacy…, Update this module…; About where the system puts it. Copy debug details is on More….
    ccue.vassal.ModuleMenus.Help h = new ccue.vassal.ModuleMenus.Help();
    // Help › Rules (core RuleBooks): GMT's own published copies of the rule book and the CDG Solo System's rules and
    // playsheets (gmtgames.com), opened in the browser. The module carries no GMT rule book (GMT Fan Creation Policy)
    ccue.vassal.RuleBooks books = new ccue.vassal.RuleBooks("ccsbue", I18n::t)
        .add("ui.rules.base", "-", RULES_URL)
        .add("ui.rules.cdgSolo", "-", CDG_RULES_URL)
        .add("ui.rules.cdgSheet", "-", CDG_SHEETS_URL)
        .add("ui.rules.po3", "-", PO3_URL);   // Power of Three (published for C&C Napoleonics; GMT's own copy)
    // built here rather than by RuleBooks.menu so that choosing a book gives the module tutorial its signal (as CCA UE)
    VASSAL.tools.menu.MenuProxy rules = new VASSAL.tools.menu.MenuProxy(I18n.t("ui.rules.menu"));
    for (ccue.vassal.RuleBooks.Book b : books.offered()) rules.add(new VASSAL.tools.menu.MenuItemProxy(new AbstractAction(I18n.t(b.labelKey)) {
      @Override public void actionPerformed(java.awt.event.ActionEvent e) { ccue.ui.Coach.signal("rules.open"); books.open(GameModule.getGameModule().getPlayerWindow(), b); }
    }));
    h.menu(ccue.vassal.ModuleMenus.Place.RULES, rules);
    // this scenario's page on commandsandcolors.net: first in Community › (where Samurai Battles had it; Mark's ruling on its place is open)
    h.scenarioPageInCommunity(true);
    h.item(ccue.vassal.ModuleMenus.Place.SCENARIO_PAGE, I18n.t("ui.module.menuScenarioPage"), () -> {
      String u = game == null ? null : BattleNotes.scenarioUrl(game.scenario);
      VASSAL.tools.BrowserSupport.openURL(u != null ? u : "https://www.commandsandcolors.net/samuraibattles");
    });
    // Ask AI (core AiNotebooks): links from vassal-module-issues ai/notebooks.json ("ccsb"); none built in
    h.menu(ccue.vassal.ModuleMenus.Place.ASK_AI, AI_NOTEBOOKS.menu(k -> I18n.t("ui." + k), () -> null, this::aiContext));
    h.item(ccue.vassal.ModuleMenus.Place.PLAYER_AIDS, I18n.t("ui.module.menuPlayerAids"), () -> PlayerAids.show(GameModule.getGameModule().getPlayerWindow()));
    h.item(ccue.vassal.ModuleMenus.Place.OWN_AIDS, I18n.t("ui.colours.menu"), () -> ccsbue.ui.BoardColours.show(GameModule.getGameModule().getPlayerWindow()));
    battleNotesAction = (AbstractAction) h.item(ccue.vassal.ModuleMenus.Place.OWN_AIDS, I18n.t("ui.module.menuBattleNotes"), () -> { if (game != null) BattleNotes.show(GameModule.getGameModule().getPlayerWindow(), game); });
    battleNotesAction.setEnabled(game != null);
    if (Edition.GUEST) h.item(ccue.vassal.ModuleMenus.Place.GUEST, ccue.ui.GuestIntro.t((k, a) -> I18n.has(k) ? I18n.t(k, a) : null, "intro.menu"), () -> showGuestWelcome(null));   // the Guest welcome again (core GuestIntro)
    h.links(ccue.vassal.ModuleMenus.Place.COMMUNITY, I18n.t("ui.module.menuCommunity"), new String[][] {
        { "commandsandcolors.net", "https://www.commandsandcolors.net/samuraibattles" },
        { "Vassal Module Support forum", "https://forum.vassalengine.org/c/module-support/11" } });
    { List<String> labels = new ArrayList<>(); List<Runnable> runs = new ArrayList<>();   // Submit ›: a scenario, a variation or a feature request (as Napoleonics)
      for (String kind : BugReports.SUBMIT_FORMS) { labels.add(I18n.t("ui.submit." + kind)); runs.add(() -> BugReports.submit(kind)); }
      h.submenu(ccue.vassal.ModuleMenus.Place.SUBMIT, I18n.t("ui.submit.menu"), labels, runs); }
    h.item(ccue.vassal.ModuleMenus.Place.REPORT, I18n.t("ui.module.menuReportIssue"), BugReports::reportManually);
    h.item(ccue.vassal.ModuleMenus.Place.PRIVACY, I18n.t("ui.privacy.menu"), () -> ccue.ui.PrivacyNotice.show(GameModule.getGameModule().getPlayerWindow(), I18n::t));   // core PrivacyNotice: "Privacy in short", then Full details
    // Help › Update this module… (core ModuleUpdate), in the released builds only (the Guest; versions in vassal-module-issues)
    if (updatesPublished()) h.item(ccue.vassal.ModuleMenus.Place.UPDATE, st("update.menu"), this::showUpdate);
    // About where the system puts it (core ModuleAbout): the macOS application menu's, elsewhere the last item of Help
    h.about(Edition.GUEST ? I18n.t("ui.guest.aboutTitle") : I18n.t("ui.about.menu", "Commands & Colors: Samurai Battles - Ultimate Edition for Vassal"), () -> { if (Edition.GUEST) showGuestScreen(); else showAbout(); });
    h.install();
    // the module's own Dock icon (core DockIcon, standards "The module's own Dock icon"; Mark, 8 Dec 2026): images/ue_tile.png
    ccue.vassal.VassalHooks.guard("Dock icon", ccue.vassal.DockIcon::install);
    ccsbue.ui.GamePanel.reportIssue = BugReports::reportManually;
    ccsbue.ui.GamePanel.debugHeader = () -> "[" + BugReports.MODULE + " " + VERSION + "]\n" + BugReports.environment();
  }
  /** Help › About (the full module): the box picture, the title line, Credits, Buy the game, Licence and Close. */
  /** The module's picture (art/about.png: the box covers fanned, the title, the credits; tools/build_about.py), or null. */
  java.awt.image.BufferedImage aboutPicture;
  java.awt.image.BufferedImage aboutPicture() {
    if (aboutPicture != null) return aboutPicture;
    for (String f : new String[] { "images/about.png", "art/box cover.JPG", "images/box cover.JPG" }) {   // an about picture if built, else the box cover
      try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream(f)) { aboutPicture = javax.imageio.ImageIO.read(in); }   // closed once read
      catch (IOException | RuntimeException ex) { aboutPicture = null; }
      if (aboutPicture != null) break;
    }
    return aboutPicture;
  }
  /** The picture as a label, at most w wide, or the module's name if it is missing. */
  JComponent aboutLabel(int w) {
    java.awt.image.BufferedImage im = aboutPicture();
    if (im == null) { JLabel t = new JLabel("Commands & Colors: Samurai Battles", SwingConstants.CENTER); t.setForeground(new Color(0xe8c870)); t.setFont(t.getFont().deriveFont(Font.BOLD, 26f)); return t; }
    int ww = Math.min(w, im.getWidth()), h = im.getHeight() * ww / im.getWidth();
    return new JLabel(ccue.ui.SharpIcon.of(im, ww, h));   // sharp on scaled screens (core SharpIcon)
  }
  /** Help › About and the Mac's About: the slim About (core FrontDoor.about; standards "The Start Screen and About",
   *  as CCN UE and CCA UE): the picture, the version, Credits, Buy the game, Licence and Close. The start verbs are on
   *  the Start Screen. */
  /** GMT's published rule book and CDG Solo System (Pack 1) rules and playsheets (gmtgames.com, read 12 Dec 2026). */
  static final String RULES_URL = "https://gmtwebsiteassets.s3-us-west-2.amazonaws.com/CC_SamuraiBattles/CC_SamuraiBattles_Rule+Book_FINAL_lowres.pdf",
      CDG_RULES_URL = "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_SoloSystem/CDG_Solo_System_Rules.pdf",
      CDG_SHEETS_URL = "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_SoloSystem/Playsheets_Pack_1.pdf",
      PO3_URL = "https://gmtwebsiteassets.s3-us-west-2.amazonaws.com/ccn/2-1-21UpdatedSoloNapoleonicsupdate.pdf";
  /** GMT Games' Fan Creation Policy notice (Mark, 12 Dec 2026): these three lines, in Help › About (wrapped, never cut
   *  off), LICENSE.txt and the README. */
  public static final String[] GMT_NOTICE = {
      "Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx).",
      "All original game content for Commands & Colors: Samurai Battles is copyright and TM GMT Games, LLC, and may be used only under that policy.",
      "An unofficial community project; not an official GMT Games release." };
  /** About's last line in place of the notice's third (Mark, 12 Dec 2026: "let's not keep repeating 'unofficial'"; the
   *  About picture's old wording, "nice and succinct"). LICENSE.txt and the README keep the notice's three lines. */
  static final String ABOUT_UNOFFICIAL = "Unofficial: not a GMT product, and not endorsed by GMT Games or Richard Borg.";
  /** GMT's notice as About shows it (an HTML line, which wraps; Mark, 12 Dec 2026): "Produced under GMT Games' Fan
   *  Creation Policy", the policy's name a link ({@link ccsbue.ui.AboutLinks}), the copyright line, and
   *  {@link #ABOUT_UNOFFICIAL}. */
  static String gmtNoticeHtml() {
    return "Produced under GMT Games' " + ccsbue.ui.AboutLinks.POLICY_LINK + ".<br>"
        + GMT_NOTICE[1].replace("&", "&amp;").replace("<", "&lt;") + "<br>" + ABOUT_UNOFFICIAL;
  }
  void showAbout() {
    if (ccue.ui.OneWindow.front("ccsb.about")) return;   // one window of each kind (core standards)
    java.awt.Window owner = GameModule.getGameModule().getPlayerWindow();
    ccue.ui.FrontDoor.AboutSpec a = new ccue.ui.FrontDoor.AboutSpec();
    a.t = I18n::t;
    a.title = Edition.GUEST ? I18n.t("ui.guest.aboutTitle") : I18n.t("ui.about.menu", "Commands & Colors: Samurai Battles - Ultimate Edition for Vassal");
    a.name = "Commands & Colors: Samurai Battles";
    a.picture = aboutPicture();
    a.versionLine = Edition.GUEST ? I18n.t("ui.guest.title", VERSION) : I18n.t("ui.browser.version", VERSION);
    // what the module is, then GMT's notice, once each, all readable under the picture (Mark, 12 Dec 2026)
    a.line = I18n.t("about.line") + "<br><br>" + gmtNoticeHtml();
    a.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.module.menuCredits"), null, this::showCredits));
    a.buttons.add(new ccue.ui.FrontDoor.Action(I18n.t("ui.guest.buy"), null, (w, btn) -> ccsbue.ui.Boxes.show(btn)));
    a.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.module.menuLicence"), null, this::showLicence));
    a.closeLabel = I18n.t("ui.module.close");
    a.footerRight = ccue.vassal.ModuleAbout.vassalBadge(new Color(0x9aa4c0));   // Vassal's badge, footer right
    JDialog d = ccue.ui.FrontDoor.about(owner, a);
    {   // Play in your language (core LanguageRow, v0.148.0): each language by its own name; a click says, in it, how to switch
      JComponent row = ccue.ui.LanguageRow.row(I18n.t("ui.alpha.langs"), ccue.ui.LanguageRow.LANGS,
          code -> ccsbue.engine.Text.of(code).t("ui.alpha.langHow", ccue.setup.Settings.where()),
          ccue.ui.FrontDoor.NAVY, new Color(0x9aa4c0), ccue.ui.FrontDoor.GOLD);
      d.getContentPane().add(row); d.pack(); d.setLocationRelativeTo(owner);
    }
    ccsbue.ui.AboutLinks.apply(d);   // the policy's name clickable
    ccue.ui.OneWindow.track("ccsb.about", d);
  }
  /** The Start Screen's words (core StartStrings: this module's text, else core's English). */
  public static String st(String key, Object... args) { return ccue.ui.StartStrings.t((k, x) -> I18n.has(k) ? I18n.t(k, x) : null, key, args); }
  /** The module's change log (CHANGELOG.txt in the module), or null. */
  static String changelog() {
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("CHANGELOG.txt")) { return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException | RuntimeException ex) { return null; }
  }
  /** The Start Screen (core FrontDoor.card; standards "The Start Screen and About", as CCN UE and CCA UE): the picture,
   *  the version, What's new, the verbs (Back to the game while one is in progress; Browse scenarios, Join, Open, Learn; the
   *  Guest: Browse scenarios, Join, Open, Learn), then About… and Quit. */
  private ccue.ui.FrontDoor.Action turnBasedVerb;
  ccue.ui.FrontDoor.Spec frontSpec() {
    GameModule gm = GameModule.getGameModule();
    boolean busy = game != null && game.phase() != Game.Phase.OVER;
    ccue.ui.FrontDoor.Spec s = new ccue.ui.FrontDoor.Spec();
    s.t = I18n::t; s.title = st("start.title");
    s.picture = aboutPicture(); s.name = "Commands & Colors: Samurai Battles";
    s.pictureUrl = GMT_URL;
    s.versionLine = Edition.GUEST ? I18n.t("ui.guest.title", VERSION) : I18n.t("ui.browser.version", VERSION);
    s.privacy = false;   // on About (Mark, 26 Nov 2026)
    s.whatsNewLabel = I18n.t("ui.front.whatsNew", VERSION); s.whatsNew = ccue.ui.FrontDoor.whatsNewAll(changelog(), VERSION);
    s.busy = busy; s.busyTip = I18n.t("ui.front.startBusy");
    if (busy) s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.backToGame"), st("start.backToGameTip"), () -> show("game")).always());
    {   // Turn-based games (as CCN UE): "Your move: N turn-based games" while any wait for this player
      List<String> w = ServerPlay.waiting; final int nw = w == null ? 0 : w.size(); shownWaiting = nw;
      String label = nw == 0 ? I18n.t("ui.server.menu") : I18n.t(nw == 1 ? "ui.server.waiting1" : "ui.server.waiting", nw);
      String tip = nw == 0 ? I18n.t("ui.server.menuTip") : "<html>" + I18n.t("ui.server.waitingTip") + "<br>" + ServerPlay.waitingList() + "</html>";
      ccue.ui.FrontDoor.Action a = ccue.ui.FrontDoor.Action.staying(label, tip, () -> { if (nw > 0) server.chooseWaiting(holder); else server.choose(gm.getPlayerWindow()); });
      turnBasedVerb = nw > 0 ? a.always() : a;
    }
    // Start here (core standard "First battle path"): first until the player has finished a battle, then second, after
    // New game (as CCN UE); never in the Guest Module
    ccue.ui.FrontDoor.Action startHere = !Edition.GUEST && !startHereNever() ? ccue.ui.FrontDoor.Action.staying(startHereLabel(), I18n.t("ui.first.buttonTip"), this::showStartHere) : null;
    if (startHere != null && !busy && !firstBattleDone()) s.verbs.add(startHere);
    // the first verb is Browse scenarios, never "New game" (core v0.172.0 StartStrings; Mark, 30 Dec 2026)
    if (Edition.GUEST) s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.browse"), I18n.t("ui.guest.browseTip"), this::showStart));
    else s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.browse"), st("start.browseTip"), this::newGame));
    if (startHere != null && (busy || firstBattleDone())) s.verbs.add(startHere);
    s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.join"), I18n.t("ui.front.joinTip"), Edition.GUEST ? this::guestJoin
        : () -> Lobby.showJoin(holder, watch -> { skipVassalSidePrompt(); if (watch) watchNext = true; else seatOffer = true; })));
    s.verbs.add(turnBasedVerb);
    s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.open"), I18n.t("ui.front.openTip"), Edition.GUEST ? this::guestOpen : () -> Lobby.showOpen(holder, AutoLog.folder("x").getParentFile())));
    if (!Edition.GUEST) s.verbs.add(ccue.ui.FrontDoor.Action.staying(st("start.report"), st("start.reportTip"), () -> showReportDialog(null)).always());
    s.verbs.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.learn"), I18n.t("ui.front.learnTip"), this::learn).always());
    s.defaultVerb = 0;   // Back to the game, else Start here for a new player, else New game (Guest: Browse scenarios); Enter presses it
    if (!Edition.GUEST) s.buttons.add(ccue.ui.QuickSetup.aboutButton(I18n::t, this::openQuickSetup));
    s.buttons.add(ccue.ui.FrontDoor.Action.staying(st("start.about"), st("start.aboutTip"), this::showAbout));
    if (!busy) s.buttons.add(ccue.ui.FrontDoor.Action.staying(I18n.t("ui.front.quit"), I18n.t("ui.front.quitTip"), () -> {
      JFrame w = gm.getPlayerWindow(); w.dispatchEvent(new java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING)); }));
    s.intro = true;
    return s;
  }

  /** Help > Credits: CREDITS.txt from the module in core's rolling credits window (the "Credits" standard), headed
   *  "Ultimate Edition for Vassal". A line that does not start with "-" is a heading; "- " starts an entry, and indented
   *  lines carry it on. */
  void showCredits() {
    String text;
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("CREDITS.txt")) { text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException | RuntimeException ex) { text = ""; }
    StringBuilder html = new StringBuilder("<h1>Commands &amp; Colors: Samurai Battles<br>Ultimate Edition for Vassal</h1>");
    StringBuilder entry = null; boolean first = true;
    for (String line : text.split("\\r?\\n")) {
      if (first) { first = false; continue; }   // the file's own title line
      String t = line.trim();
      if (t.isEmpty() || !line.startsWith(" ")) { if (entry != null) { html.append("<p class='names'>").append(entry).append("</p>"); entry = null; } }
      if (t.isEmpty()) continue;
      String esc = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
      if (t.startsWith("- ")) entry = new StringBuilder(esc.substring(2));
      else if (line.startsWith(" ") && entry != null) entry.append(' ').append(esc);
      else html.append("<h2>").append(esc).append("</h2>");
    }
    if (entry != null) html.append("<p class='names'>").append(entry).append("</p>");
    ccue.ui.ScrollingCredits.show(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.module.menuCredits"), html.toString(), I18n.t("ui.module.close"));
  }
  /** Help > Licence: LICENSE.txt from the module, in English (the legal text is not translated). */
  void showLicence() {
    String text;
    try (java.io.InputStream in = GameModule.getGameModule().getDataArchive().getInputStream("LICENSE.txt")) { text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (IOException | RuntimeException ex) { text = "See LICENSE.txt in the module."; }
    JTextArea ta = new JTextArea(text, 30, 80); ta.setEditable(false); ta.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 12)); ta.setCaretPosition(0);
    JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), new JScrollPane(ta), I18n.t("ui.module.menuLicence"), JOptionPane.PLAIN_MESSAGE);
  }

  /** VASSAL's "Mute module sounds" and the module's own "Sound effects" setting are kept in step both ways. */
  void syncMute(GameModule gm) {
    try {
      VASSAL.configure.Configurer mute = gm.getPrefs().getOption(VASSAL.build.module.GlobalOptions.SOUND_GLOBAL_MUTE);
      if (mute == null) return;
      boolean[] busy = { false };
      Runnable fromVassal = () -> { if (busy[0]) return; busy[0] = true; try { boolean m = Boolean.TRUE.equals(mute.getValue()); if (ViewOptions.on(ViewOptions.Opt.SOUND) == m) ViewOptions.set(ViewOptions.Opt.SOUND, !m); } finally { busy[0] = false; } };
      mute.addPropertyChangeListener(e -> fromVassal.run());
      ViewOptions.addListener(() -> { if (busy[0]) return; busy[0] = true; try { boolean m = !ViewOptions.on(ViewOptions.Opt.SOUND); if (!Boolean.valueOf(m).equals(mute.getValue())) mute.setValue(m); } finally { busy[0] = false; } });
      if (Boolean.TRUE.equals(mute.getValue())) ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    } catch (Exception | LinkageError e) { }
  }

  /**
   * Straight to the scenario chooser: when the module opens, a new game is started at once instead of VASSAL's welcome
   * wizard (setting, on by default). A player who has not yet given VASSAL a name is asked for it first.
   */
  static final String PREF_SUB_MARK = "    \u2514 ";

  // ---- the Classic Vassal look (as Ancients 0.1.340-0.1.342 and Napoleonics' v4 style; Mark, 31 Dec 2026: "implement
  // classic vassal look"): the classic Samurai Battles module's toolbar (1.41) for a player who came from it, and only a
  // short list of settings, unless "Ultimate Edition features" is on
  /** The settings shown in the Classic Vassal look besides the look's own: the few that stand for the classic module's
   *  own buttons (sound, block letters/numbers/icons) and habits; every other setting keeps its value and works as
   *  before, unseen. The classic module had no Game Options of its own. */
  static final java.util.Set<String> CLASSIC_PREFS = new java.util.HashSet<>(Arrays.asList(
      "ccsbue.SOUND", "ccsbue.PIECES", "ccsbue.STRENGTH",
      "ccsbue." + ccue.ui.UnitDetails.SUMMARY_PREF, "ccsbue." + ccue.ui.CardZoom.PREF, "ccsbue.MANUAL_CLICKOMATIC", "ccsbue.AUTO_LOG"));
  /** The Classic Vassal look (core v0.209.0 ClassicLook): the look setting, the settings filter, the Quick setup bridge. */
  ccue.vassal.ClassicLook look;
  ccue.vassal.ClassicLook look(GameModule gm) {
    if (look == null) look = new ccue.vassal.ClassicLook(gm, new ccue.vassal.ClassicLook.Host() {
      public String prefix() { return "ccsbue."; }
      public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
      public String classicModule() { return I18n.t("ui.classic.earlierModule"); }
      public java.util.Set<String> classicKeys() { return CLASSIC_PREFS; }
      public boolean guest() { return Edition.GUEST; }
      public void applied(boolean classic) { applyLook(classic); }
      public void subOf(VASSAL.configure.Configurer child, java.util.function.BooleanSupplier parentOn, VASSAL.configure.Configurer parent) { CCSBUEModule.subOf(child, parentOn, parent); }
      public void restorable(VASSAL.configure.Configurer c, Object def, String name) { CCSBUEModule.this.restorable.add(new Object[] { c, def instanceof Boolean ? String.valueOf(def) : def }); }
    });
    return look;
  }
  /** A setting in its tab, or kept unseen in the Classic Vassal look when it is not one of the classic few. */
  void addOpt(GameModule gm, String tab, VASSAL.configure.Configurer c) {
    if (c instanceof ccue.vassal.ChangedSettings.Row) gm.getPrefs().addOption(tab, c); else look(gm).add(tab, c);
  }
  /** The Classic Vassal look this session: the classic toolbar, unless "Ultimate Edition features" is on. */
  static boolean CLASSIC;
  JButton aidsButton;
  /** The classic module looked for on this computer (core EarlierModules), for Quick setup's classic answer. */
  static final ccue.vassal.EarlierModules EARLIER = new ccue.vassal.EarlierModules(
      new String[] { "Commands & Colors Samurai Battles", "Commands & Colors: Samurai Battles", "Commands and Colors Samurai Battles", "C&C Samurai Battles" },
      new String[] { "samurai", "ccsb" }, "ccsbue/vassal/CCSBUEModule.class");
  /** Settings: the look (core ClassicLook), starting from the Quick setup's answer. */
  void lookSettings(GameModule gm) {
    ccue.setup.Profile p = null;
    try { p = quickSetup == null || !quickSetup.answered() ? null : quickSetup.stored(); } catch (RuntimeException e) { p = null; }
    look(gm).settings(UI_TAB, ccue.vassal.ClassicLook.cameFromClassic(p));
  }
  /** Lays the toolbar out for the look: the classic buttons (made once) or this module's Player Aids button. */
  void applyLook(boolean want) {
    CLASSIC = want;
    GameModule gm = GameModule.getGameModule(); if (gm == null) return;
    ccue.vassal.VassalHooks.guard("Classic Vassal toolbar", () -> {
      if (want && ClassicToolbar.made.isEmpty()) { ClassicToolbar.install(this, gm.getToolBar()); PreGameBar.game.addAll(ClassicToolbar.made); }
      PreGameBar.wanted = c -> ClassicToolbar.made.contains(c) ? CLASSIC : c != aidsButton || !CLASSIC;   // on the battlefield only, as every game button
      PreGameBar.apply();
      gm.getToolBar().revalidate(); gm.getToolBar().repaint();
    });
  }
  /** The Quick setup's answer changed where the player came from: the look follows. */
  void lookFromQuickSetup(boolean fromClassic) { if (look != null) look.fromQuickSetup(fromClassic); }

  /** A sub-option's control greyed while its parent is off, also as the parent changes in the open dialog. */
  static void subOf(VASSAL.configure.Configurer child, java.util.function.BooleanSupplier parentOn, VASSAL.configure.Configurer parent) {
    Runnable ap = () -> SwingUtilities.invokeLater(() -> setControlsEnabled(child, parentOn.getAsBoolean() && !lightOff(child)));
    parent.addPropertyChangeListener(e -> ap.run());
    for (java.awt.Component x : all(parent.getControls())) {   // the dialog's own control, before OK
      if (x instanceof javax.swing.AbstractButton) ((javax.swing.AbstractButton) x).addActionListener(e -> ap.run());
      if (x instanceof JComboBox) ((JComboBox<?>) x).addActionListener(e -> ap.run());
    }
    ap.run();
  }
  static final String LIGHT_OFF = "ccsbue.lightOff";
  /** Is this control greyed for light graphics just now (lightPrefs marks it)? */
  static boolean lightOff(VASSAL.configure.Configurer c) { return c.getControls() instanceof JComponent && Boolean.TRUE.equals(((JComponent) c.getControls()).getClientProperty(LIGHT_OFF)); }
  static void setControlsEnabled(VASSAL.configure.Configurer c, boolean on) { for (java.awt.Component x : all(c.getControls())) x.setEnabled(on); }
  /** The component and everything inside it. */
  static java.util.List<java.awt.Component> all(java.awt.Component c) {
    java.util.List<java.awt.Component> out = new java.util.ArrayList<>(); if (c == null) return out; out.add(c);
    if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) out.addAll(all(k));
    return out;
  }
  /** Light graphics (core GraphicsPower): each heavy option's control greyed, with the reason as its hover, while the
   *  computer is judged too slow (its sub-options greyed with it); back as its parent says once it is not. The saved
   *  values stay. */
  static void lightPrefs(java.util.Map<ViewOptions.Opt, VASSAL.configure.Configurer> cfgs) {
    String tip = "<html><body style='width:340px'>" + ViewOptions.lightTip() + "</body></html>";
    for (java.util.Map.Entry<ViewOptions.Opt, VASSAL.configure.Configurer> e : cfgs.entrySet()) {
      ViewOptions.Opt o = e.getKey(), p = ViewOptions.PARENT.get(o);
      boolean off = ViewOptions.heavyOff(o) || p != null && ViewOptions.heavyOff(p);
      boolean byParent = p == null || !(cfgs.get(p) instanceof VASSAL.configure.BooleanConfigurer) || Boolean.TRUE.equals(((VASSAL.configure.BooleanConfigurer) cfgs.get(p)).booleanValue());
      VASSAL.configure.Configurer c = e.getValue();
      if (c.getControls() instanceof JComponent) ((JComponent) c.getControls()).putClientProperty(LIGHT_OFF, off);
      for (java.awt.Component x : all(c.getControls())) {
        if (!(x instanceof JComponent)) continue;
        JComponent j = (JComponent) x;
        if (off) { j.setEnabled(false); j.setToolTipText(tip); }
        else { if (tip.equals(j.getToolTipText())) j.setToolTipText(null); j.setEnabled(byParent); }
      }
    }
  }
  /** Light graphics (core GraphicsPower; as CCA and CCN): a few seconds after the module opens, a battlefield-like drawing
   *  at the benchmark size (1440x875) is timed on a background thread. Once per session; never in a film's own process. */
  static boolean graphicsMeasured;
  void measureGraphics() {
    if (graphicsMeasured || Boolean.getBoolean("ccsbue.noGraphicsMeasure") || java.awt.GraphicsEnvironment.isHeadless()) return;
    graphicsMeasured = true;
    javax.swing.Timer d = new javax.swing.Timer(4000, e -> {
      if (GameModule.getGameModule().getPlayerWindow() == null) return;
      int w = 1440, h = 875;   // the 13" laptop's battlefield, whatever the screen (a 5K screen is drawn by the graphics chip)
      ccue.ui.GraphicsPower.measure(w, h, ccue.ui.GraphicsPower.typicalFrame(w, h), null);
    });
    d.setRepeats(false); d.start();
  }

  void quickStart(GameModule gm) {
    try {
      ccue.vassal.VassalHooks.set(gm, "VASSAL.build.GameModule", "wizardSupport", new VASSAL.build.module.WizardSupport() {
        @Override public void showWelcomeWizard() {
          if (!ViewOptions.on(ViewOptions.Opt.QUICK_START)) { super.showWelcomeWizard(); return; }
          gm.getPlayerWindow().setVisible(true);
          if (!gm.isRealName()) try { new VASSAL.tools.UsernameAndPasswordDialog(gm.getPlayerWindow()).setVisible(true); } catch (Exception | LinkageError e) { }
          SwingUtilities.invokeLater(() -> { if (game == null && !gm.getGameState().isGameStarted()) gm.getGameState().setup(true); });
        }
      });
    } catch (Exception | LinkageError e) { /* another VASSAL version: its wizard as usual */ }
    // With VASSAL's welcome wizard switched off (Preferences › General) the wizard code above never runs: start the new
    // game here once the window is up, unless a saved game or log is being opened. A dialog showing at that moment (a
    // name, a message) used to cancel this for good, so the module opened on an empty window (Mark, 12 Nov 2026): now
    // it waits for the dialog to close (up to two minutes).
    final long since = System.currentTimeMillis();
    javax.swing.Timer t = new javax.swing.Timer(800, null);
    t.addActionListener(e -> {
      if (!gm.getPlayerWindow().isShowing()) return;   // still loading
      if (!ViewOptions.on(ViewOptions.Opt.QUICK_START) || game != null || gm.getGameState().isGameStarted()) { t.stop(); return; }
      if (gm.getGameFileMode() == GameModule.GameFileMode.LOADED_GAME || (gm.getGameFile() != null && !gm.getGameFile().isEmpty())) { t.stop(); return; }
      boolean dialog = false;
      for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof java.awt.Dialog && w.isShowing() && ((java.awt.Dialog) w).isModal()) dialog = true;
      if (dialog) { if (System.currentTimeMillis() - since > 120000) t.stop(); return; }   // the wizard or a name dialog is up
      t.stop();
      gm.getGameState().setup(true);
    });
    t.start();
  }


  /** Names the module had before (VASSAL keeps each module's preferences under its name), newest first. */
  static final String[] OLD_NAMES = { "Commands & Colors: Samurai Battles Ultimate Edition", "Commands & Colors: Samurai Battles UE", "Commands & Colors: Samurai Battles - UE" };
  /**
   * The module is named "Commands & Colors: Samurai Battles - Ultimate Edition for Vassal" (Mark, 30 Dec 2026; before that "… Ultimate Edition", core v0.6.4 names): once, its preferences
   * (player name and password, display settings) are carried over from the old name. As CCA UE's migratePrefs.
   */
  static void migratePrefs(GameModule gm) {
    try {
      VASSAL.preferences.Prefs prefs = gm.getPrefs();
      File now = prefs.getFile();
      if (now == null) return;
      Properties mine = new Properties();   // what is saved under the module's name now; an empty value (a default Vassal
      // may already have written, such as SecretName=) is no setting, so it never hides the player's old one
      if (now.exists()) {
        Properties onDisk = new Properties();
        try (FileInputStream in = new FileInputStream(now)) { onDisk.load(in); }
        for (String k : onDisk.stringPropertyNames()) if (!onDisk.getProperty(k).isEmpty()) mine.setProperty(k, onDisk.getProperty(k));
      }
      for (String k : mine.stringPropertyNames()) if (k.startsWith("ccsbue.")) return;   // already has this module's settings
      for (String old : OLD_NAMES) {
        File f = new File(now.getParentFile(), VASSAL.preferences.Prefs.sanitize(old));
        if (!f.exists() || f.equals(now)) continue;
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(f)) { p.load(in); }
        // written to the new file at once: Vassal's Prefs.save() reads the file again and keeps only what is in it or
        // registered by then, so values held only in memory would be lost; anything already saved under the new name wins
        Properties merged = new Properties(); merged.putAll(p); merged.putAll(mine);
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(now)) { merged.store(out, null); }
        Properties stored = ccue.vassal.VassalHooks.storedPrefs(prefs);
        for (String k : p.stringPropertyNames()) {
          if (mine.containsKey(k)) continue;
          VASSAL.configure.Configurer c = prefs.getOption(k);
          if (c != null) c.setValue(p.getProperty(k)); else if (stored != null) stored.setProperty(k, p.getProperty(k));
        }
        return;   // the old file is left as it was, so an older build still finds its settings
      }
    } catch (Exception | LinkageError e) { /* the settings start afresh */ }
  }

  /** VASSAL's Retire button is hidden: the module's own side button does the same job, solo, hot-seat and online. It
   *  stays hidden after a game starts too, when Vassal shows it again (core RetireHidden, v0.225.0). The toolbar's Online
   *  button is core's too (ccue.vassal.OnlineButton): connect or disconnect, Join a game…, leave this game's room for
   *  the Main Room, and the rooms and players in a window of their own, in place of Vassal's server panel. */
  void updateRetire() {
    hookOnlineButton();
    ccue.vassal.RetireHidden.keep();
  }
  void hookOnlineButton() {
    if (ccue.vassal.OnlineButton.hooked()) return;
    ccue.vassal.OnlineButton.pinToolbar();
    ccue.vassal.OnlineButton.hook(new ccue.vassal.OnlineButton.Host() {
      @Override public String t(String key, Object... args) { return I18n.t(key, args); }
      @Override public String joinLabel() { return I18n.t("ui.browser.joinGame"); }
      @Override public void joinGame() { CCSBUEModule.this.joinGame(); }
    });
  }


  // ---------------------------------------------------------------- GameComponent

  @Override public void setup(boolean gameStarting) {
    resetSecure();
    SwingUtilities.invokeLater(this::updateRetire);   // Vassal shows Retire again as a game starts (core RetireHidden, v0.225.0)
    if (gameStarting) for (Runnable r : prefsApply) r.run();   // Preferences as they now stand, for this game
    if (battleNotesAction != null) SwingUtilities.invokeLater(() -> battleNotesAction.setEnabled(game != null));
    if (!gameStarting) {
      AutoLog.flush();   // the game closed: its log written at once, as CCA (the last action's background write may not have landed)
      // its test report offered, over or not, when actions were taken in it here (Mark, 6 Dec 2026: "Wait for the close of
      // the game or the module itself"); modal: Vassal waits for it, quitting too
      try { if (game != null) TestReports.closed(this, AutoLog.current); } catch (RuntimeException | LinkageError e) { e.printStackTrace(); }
      server.close();   // a turn-based game: stop following it
      if (panel != null) panel.closeWindows();   // the game closed: its windows close with it (the log's place is remembered)
      game = null; scenarioName = null; scenarioText = null; carried.clear(); refusedGame = false; redo.clear();
      SwingUtilities.invokeLater(() -> { if (game == null) showFront(); });   // the game closed: back to the front page
      return;
    }
    if (game == null) SwingUtilities.invokeLater(() -> { if (game == null) { Runnable go = () -> { if (game == null) { if (importNow != null) { Runnable r = importNow; importNow = null; r.run(); } else if (newGameNow) { newGameNow = false; showStart(); } else showFront(); } };
      if (TestReports.noticeNeeded() && !GraphicsEnvironment.isHeadless()) TestReports.notice(GameModule.getGameModule().getPlayerWindow(), go); else go.run(); } });   // the alpha's notice first, once (Mark, 16 Nov 2026, as CCN UE)   // a new game: the front page (New game: the scenario chooser)
  }

  /** The game's state to send or save: the scenario's own text (CCSBUET), then the state line (CCSBUES, unchanged). */
  Command state(List<String> history) {
    Command c = new StateCmd(scenarioName, history);
    if (scenarioText != null) c = new TextCmd(scenarioName, scenarioText, Scenarios.notes(scenarioName)).append(c);
    List<String> judged = history;
    if (history.isEmpty() && pendingOptions != null) {   // set out, not started: judged by the start it will have (with who presses it)
      Set<String> o = new TreeSet<>(pendingOptions); o.add(Starter.BY + "BOTTOM:O:x");
      judged = Collections.singletonList(Game.startAction(o).encode());
    }
    return new VersionCmd(VERSION, minVersion(judged)).append(c);   // #47: checked before the game is opened
  }
  /** Sends and logs each command of a compound on its own. VASSAL's log is rewritten after every step, and each rewrite
   *  wraps the logged commands in BasicLogger.LogCommand, which strips the original's subcommands: from the second write
   *  on, a logged compound reaches the file as its first command alone (a Back logged only its version line, so the
   *  game's record, its films and reports kept the step taken back). Sent one by one, every part stays in the log. */
  static void sendAndLogEach(Command c) {
    List<Command> all = new ArrayList<>(); flatten(c, all);
    for (Command x : all) GameModule.getGameModule().sendAndLog(x);
  }
  static void flatten(Command c, List<Command> into) {
    Command[] subs = c.getSubCommands(); c.stripSubCommands(); into.add(c);
    for (Command s : subs) flatten(s, into);
  }
  @Override public Command getRestoreCommand() {
    if (game == null) return new NullCommand();
    Command c = state(historyWithQueued());   // a save holds every step received, shown or not
    if (game.historySize() == 0 && pendingOptions != null) c = c.append(new SetupCmd(scenarioName, pendingOptions));   // set out, not started: its options travel too (#30)
    if (hostId != null) c = c.append(new TableCmd("HOST", hostId, ""));   // a joiner learns whose order the table follows (#51)
    if (!seatNames.isEmpty()) c = c.append(new SeatsCmd(seatNames));   // the seat record travels with the game
    if (clocks != null && clocksGame != null) c = c.append(new ClocksCmd(clocksGame, clocks.encode(System.currentTimeMillis()), false));   // the clocks too
    c = c.append(timesAll());   // and the game's times
    return c;
  }
  /** The game's times (P_TIMES): merged into this computer's record when it is this game's. */
  public static final class TimesCmd extends Command {
    final String key, payload;
    TimesCmd(String key, String payload) { this.key = key == null ? "" : key; this.payload = payload == null ? "" : payload; }
    @Override protected void executeCommand() { ccue.results.GameTimes.merge(key, payload); }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** The whole times record of the game in play (an empty command when there is none). */
  static Command timesAll() { String k = ccue.results.GameTimes.key(); return k.isEmpty() ? new NullCommand() : new TimesCmd(k, ccue.results.GameTimes.all()); }
  static String firstAction(Game g) { return g == null || g.historySize() == 0 ? "" : g.encodedHistory().get(0); }
  /** Time the game's new actions here, now (not while a log is stepped through), and keep a hand-begun log's record current.
   *  received: an action that arrived; with no one else online it came from a log being stepped through, so it keeps the
   *  time it carries in the file. */
  void timesNow(boolean received) {
    if (game == null) return;
    boolean stepped = replayingLog() || received && !onServer();
    ccue.results.GameTimes.seen(firstAction(game), game.historySize(), stepped);
    timesIntoLog();
  }
  private String logBase; private Object logSet;
  /** A log begun by hand (play by email): its starting state gets the game's times as they are now, as the automatic log
   *  does at each save (AutoLog.flush), so the file holds every move's time when Vassal writes it. */
  void timesIntoLog() {
    if (AutoLog.current != null) return;   // the automatic log does this itself
    GameModule gm = GameModule.getGameModule(); VASSAL.build.module.BasicLogger bl = gm == null ? null : gm.getBasicLogger();
    if (bl == null || !bl.isLogging() || bl.isReplaying() || ccue.results.GameTimes.key().isEmpty()) return;
    try {
      final String BL = "VASSAL.build.module.BasicLogger";   // through core's one door to Vassal (VassalHooks, KNOWN row)
      Object cur = ccue.vassal.VassalHooks.get(bl, BL, "beginningState");
      if (!(cur instanceof Command)) return;
      if (cur != logSet) logBase = gm.encode((Command) cur);   // a log begun since: its own starting state
      Command c = logBase == null ? null : gm.decode(logBase);
      if (c == null) return;
      c.append(timesAll()); if (ccue.vassal.VassalHooks.set(bl, BL, "beginningState", c)) logSet = c;
    } catch (RuntimeException e) { /* the times stay in the next save */ }
  }
  void announceHost() { if (hostId != null && onServer()) GameModule.getGameModule().getServer().sendToOthers(new TableCmd("HOST", hostId, "")); }

  // ---------------------------------------------------------------- encoding

  @Override public String encode(Command c) {
    if (c instanceof ActionCmd) return P_ACTION + ((ActionCmd) c).side + "\t" + ((ActionCmd) c).action;
    if (c instanceof StateCmd) { StateCmd s = (StateCmd) c; return P_STATE + s.scenario + "\t" + String.join("\u0001", s.history); }
    if (c instanceof RequestCmd) { RequestCmd r = (RequestCmd) c; return P_REQUEST + r.id + "\t" + r.kind + "\t" + r.from + "\t" + r.payload; }
    if (c instanceof PointerCmd) { PointerCmd p = (PointerCmd) c; return P_POINTER + p.who + "\t" + p.where + "\t" + p.x + "\t" + p.y + "\t" + (p.flash ? 1 : 0) + "\t" + (p.on ? 1 : 0); }
    if (c instanceof PointMarkCmd) { PointMarkCmd p = (PointMarkCmd) c; return P_POINTMARK + p.who + "\t" + p.where + "\t" + p.x + "\t" + p.y; }
    if (c instanceof ReplyCmd) { ReplyCmd r = (ReplyCmd) c; return P_REPLY + r.id + "\t" + r.accepted; }
    if (c instanceof GuestCmd) return P_GUEST + ((GuestCmd) c).id;
    if (c instanceof FlareCmd) return P_FLARE + ((FlareCmd) c).hex + "\t" + ((FlareCmd) c).who;
    if (c instanceof LosCmd) { LosCmd l = (LosCmd) c; return P_LOS + l.who + "\t" + l.from + "\t" + l.to; }
    if (c instanceof TimesCmd) return P_TIMES + ((TimesCmd) c).key + "\t" + ((TimesCmd) c).payload;
    if (c instanceof ClocksCmd) { ClocksCmd k = (ClocksCmd) c; return P_CLOCKS + k.game.replace('\t', ' ') + "\t" + k.record + "\t" + (k.said ? "1" : "0"); }
    if (c instanceof SeatsCmd) { List<String> e = new ArrayList<>(); for (Map.Entry<String, String> x : ((SeatsCmd) c).names.entrySet()) e.add(x.getKey() + "\u0001" + x.getValue()); return P_SEATS + String.join("\u0002", e); }
    if (c instanceof VersionCmd) return P_VERSION + ((VersionCmd) c).made + "\t" + ((VersionCmd) c).min;
    if (c instanceof CheckCmd) { CheckCmd k = (CheckCmd) c; return P_CHECK + k.n + "\t" + k.list + "\t" + k.state + "\t" + k.from + "\t" + k.name + "\t" + k.version; }
    if (c instanceof TableCmd) { TableCmd t = (TableCmd) c; return P_TABLE + t.kind + "\t" + t.from + "\t" + t.payload; }
    if (c instanceof TextCmd) { TextCmd t = (TextCmd) c; Base64.Encoder b = Base64.getEncoder(); java.nio.charset.Charset u = java.nio.charset.StandardCharsets.UTF_8;
      return P_TEXT + t.scenario + "\t" + b.encodeToString(t.text.getBytes(u)) + (t.notes == null || t.notes.isEmpty() ? "" : "\t" + b.encodeToString(t.notes.getBytes(u))); }
    if (c instanceof SetupCmd) { SetupCmd u = (SetupCmd) c; return P_SETUP + u.scenario + "\t" + String.join("\u0001", u.options); }
    return null;
  }

  @Override public Command decode(String s) {
    if (s.startsWith(P_ACTION)) { String[] p = s.substring(P_ACTION.length()).split("\t", 2); return new ActionCmd(p[0], p[1]); }
    if (s.startsWith(P_STATE)) {
      String[] p = s.substring(P_STATE.length()).split("\t", 2);
      List<String> h = p.length < 2 || p[1].isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(p[1].split("\u0001")));
      return new StateCmd(p[0], h);
    }
    if (s.startsWith(P_REQUEST)) { String[] p = s.substring(P_REQUEST.length()).split("\t", 4); return new RequestCmd(p[0], p[1], p[2], p.length > 3 ? p[3] : ""); }
    if (s.startsWith(P_GUEST)) return new GuestCmd(s.substring(P_GUEST.length()));
    if (s.startsWith(P_FLARE)) { String[] p = s.substring(P_FLARE.length()).split("\t", 2); return new FlareCmd(p[0], p.length > 1 ? p[1] : ""); }
    if (s.startsWith(P_LOS)) { String[] p = s.substring(P_LOS.length()).split("\t", -1); return p.length < 3 ? null : new LosCmd(p[0], p[1], p[2]); }
    if (s.startsWith(P_TIMES)) { String[] p = s.substring(P_TIMES.length()).split("\t", 2); return new TimesCmd(p[0], p.length > 1 ? p[1] : ""); }
    if (s.startsWith(P_CLOCKS)) { String[] p = s.substring(P_CLOCKS.length()).split("\t", -1); return p.length < 3 ? null : new ClocksCmd(p[0], p[1], "1".equals(p[2])); }
    if (s.startsWith(P_SEATS)) {
      Map<String, String> m = new TreeMap<>();
      for (String e : s.substring(P_SEATS.length()).split("\u0002")) { int i = e.indexOf('\u0001'); if (i > 0) m.put(e.substring(0, i), e.substring(i + 1)); }
      return new SeatsCmd(m);
    }
    if (s.startsWith(P_VERSION)) { String[] p = s.substring(P_VERSION.length()).split("\t", 2); return new VersionCmd(p[0], p.length > 1 ? p[1] : p[0]); }
    if (s.startsWith(P_CHECK)) { String[] p = s.substring(P_CHECK.length()).split("\t", -1); if (p.length < 6) return null;
      try { return new CheckCmd(Integer.parseInt(p[0]), p[1], p[2], p[3], p[4], p[5]); } catch (NumberFormatException e) { return null; } }
    if (s.startsWith(P_TABLE)) { String[] p = s.substring(P_TABLE.length()).split("\t", 3); return p.length < 2 ? null : new TableCmd(p[0], p[1], p.length > 2 ? p[2] : ""); }
    if (s.startsWith(P_TEXT)) {
      String[] p = s.substring(P_TEXT.length()).split("\t", 3);
      java.nio.charset.Charset u = java.nio.charset.StandardCharsets.UTF_8; Base64.Decoder d = Base64.getDecoder();
      try { return new TextCmd(p[0], new String(d.decode(p.length > 1 ? p[1].trim() : ""), u), p.length > 2 ? new String(d.decode(p[2].trim()), u) : null); }
      catch (IllegalArgumentException e) { return null; }
    }
    if (s.startsWith(P_SETUP)) {
      String[] p = s.substring(P_SETUP.length()).split("\t", 2);
      Set<String> o = new TreeSet<>(); if (p.length > 1 && !p[1].isEmpty()) o.addAll(Arrays.asList(p[1].split("\u0001")));
      return new SetupCmd(p[0], o);
    }
    if (s.startsWith(P_POINTER)) { String[] p = s.substring(P_POINTER.length()).split("\t", -1); if (p.length < 6) return null;
      try { return new PointerCmd(p[0], p[1], Double.parseDouble(p[2]), Double.parseDouble(p[3]), p[4].equals("1"), p[5].equals("1")); } catch (NumberFormatException e) { return null; } }
    if (s.startsWith(P_POINTMARK)) { String[] p = s.substring(P_POINTMARK.length()).split("\t", -1); if (p.length < 4) return null;
      try { return new PointMarkCmd(p[0], p[1], Double.parseDouble(p[2]), Double.parseDouble(p[3])); } catch (NumberFormatException e) { return null; } }
    if (s.startsWith(P_REPLY)) { String[] p = s.substring(P_REPLY.length()).split("\t", 2); return new ReplyCmd(p[0], Boolean.parseBoolean(p[1])); }
    return null;
  }

  // ---------------------------------------------------------------- commands

  /** One player input. Executed on receiving clients and on log replay; the sender has already applied it. */
  /** Another player's pointer (P_POINTER): shown here as a pointing finger. Never logged. */
  public static final class PointerCmd extends Command {
    final String who, where; final double x, y; final boolean flash, on;
    PointerCmd(String who, String where, double x, double y, boolean flash, boolean on) { this.who = who; this.where = where; this.x = x; this.y = y; this.flash = flash; this.on = on; }
    @Override protected void executeCommand() { if (instance != null && !instance.replayingLog()) ccsbue.ui.Pointer.show(who, where, x, y, flash, on); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** A pointer flash in the log (P_POINTMARK): shown while the log is stepped through, when the display option is on. */
  public static final class PointMarkCmd extends Command {
    final String who, where; final double x, y;
    PointMarkCmd(String who, String where, double x, double y) { this.who = who; this.where = where; this.x = x; this.y = y; }
    @Override protected void executeCommand() { if (instance != null && instance.replayingLog() && ccsbue.ui.ViewOptions.on(ccsbue.ui.ViewOptions.Opt.LOG_POINTERS)) ccsbue.ui.Pointer.markFromLog(who, where, x, y); }
    @Override protected Command myUndoCommand() { return null; }
  }
  static String pointerName() { Object rn = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME); return rn == null || rn.toString().isEmpty() ? "Player" : rn.toString(); }
  /** The pointer (Pointer.java, from CCN/CCA UE): live to the other players online, and its flashes into the log (by email). */
  void installPointer() {
    ccsbue.ui.Pointer.install(new ccsbue.ui.Pointer.Link() {
      public void send(String where, double x, double y, boolean flash, boolean on) {
        try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new PointerCmd(me(), where, x, y, flash, on)); } catch (RuntimeException e) { }
      }
      public void mark(String where, double x, double y) {
        if (game == null || game.historySize() == 0 || replayingLog() || observer()) return;
        try { GameModule.getGameModule().sendAndLog(new PointMarkCmd(me(), where, x, y)); } catch (RuntimeException e) { }
      }
      public String me() { return pointerName(); }
    });
  }
  public static final class ActionCmd extends Command {
    final String side, action;
    ActionCmd(String side, String action) { this.side = side; this.action = action; }
    @Override protected void executeCommand() { if (instance != null) instance.receive(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public String getDetails() { return action; }
  }
  /** Whole-game state: scenario code + action history (saves, joins, resync, undo). */
  public static final class StateCmd extends Command {
    final String scenario; final List<String> history;
    StateCmd(String scenario, List<String> history) { this.scenario = scenario; this.history = history; }
    @Override protected void executeCommand() { if (instance != null) instance.loadState(scenario, history); }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** Ask the opponent's client (an override's agreement, a secure roll). Sent to others only (never logged). */
  public static final class RequestCmd extends Command {
    final String id, kind, from, payload;
    RequestCmd(String id, String kind, String from, String payload) { this.id = id; this.kind = kind; this.from = from; this.payload = payload; }
    @Override protected void executeCommand() { if (instance != null) instance.onRequest(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** The scenario's own text, sent and saved just before the state line (#20). A game carrying its text replays from it
   *  (a Community scenario, or one changed since, replays exactly as played); the Guest Module needs it to open a game. */
  public static final class TextCmd extends Command {
    final String scenario, text, notes;   // notes: the battle notes it was played with (from 0.1.30), or null
    TextCmd(String scenario, String text, String notes) { this.scenario = scenario; this.text = text; this.notes = notes; }
    @Override protected void executeCommand() { if (instance != null) { instance.carried.put(scenario, text); if (notes != null) Scenarios.carryNotes(scenario, notes); } }
    @Override protected Command myUndoCommand() { return null; }
  }
  // ---------------------------------------------------------------- the seat record (standards, "Seat record")
  /** Who took each seat, by roster side and player name: the module's own record, beside VASSAL's (which is keyed to
   *  passwords and renamed as a game is opened), in saves and logs; older modules skip it. */
  public static final class SeatsCmd extends Command {
    final Map<String, String> names;
    SeatsCmd(Map<String, String> names) { this.names = new TreeMap<>(names); }
    @Override protected void executeCommand() { if (instance != null) { instance.seatNames.clear(); instance.seatNames.putAll(names); } }
    @Override protected Command myUndoCommand() { return null; }
  }
  final Map<String, String> seatNames = new TreeMap<>();
  /** A screen whose password matches another player's seat: it watches (named here), and takes no seat. */
  String seatClash;
  /** The recorded holder of the seat VASSAL's roster gives this screen (by its password), when that is another name. */
  String recordedHolder() {
    String side = PlayerRoster.getMySide(); if (side == null || side.equals(PlayerRoster.OBSERVER)) return null;
    String n = seatNames.get(side); return n == null || n.equals(myName()) ? null : n;
  }
  String seatText(String rosterSide) { return ScenarioBrowser.sideText(toChoice(rosterSide), game == null ? null : game.scenario); }
  /** "This game's <side> seat was taken by <name>, and your VASSAL password matches theirs. Are you <name>?" Yes: the seat
   *  is recorded under this name (logged). No: this screen watches. Returns true when the seat is this player's. */
  boolean askHolder(String rec) {
    String side = PlayerRoster.getMySide();
    int a = JOptionPane.showConfirmDialog(holder, I18n.t("ui.seat.areYou", rec, seatText(side)), I18n.t("ui.join.samePasswordTitle"), JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (a == JOptionPane.YES_OPTION) {
      Map<String, String> seats = new TreeMap<>(seatNames); seats.put(side, myName());
      Command c = new SeatsCmd(seats); c.execute(); GameModule.getGameModule().sendAndLog(c);
      return true;
    }
    seatClash = rec; if (panel != null) panel.refresh(); clashNote(false);
    return false;
  }
  void clashNote(boolean atTable) {
    String side = PlayerRoster.getMySide();
    JOptionPane.showMessageDialog(holder, I18n.t(atTable ? "ui.join.samePassword" : "ui.seat.notYours", seatClash, side == null ? "" : seatText(side)), I18n.t("ui.join.samePasswordTitle"), JOptionPane.WARNING_MESSAGE);
  }
  /** Joined a table: the seat VASSAL gave this screen by its password is checked against the record. A seat recorded
   *  under another name whose holder is at the table makes this screen a watcher; one whose holder is not here asks "Are
   *  you …?". Your own name on a seat is a rejoin, from any computer. Returns true when the seat question is settled. */
  boolean checkSeatOnJoin() {
    seatClash = null;
    String rec = recordedHolder();
    if (rec != null) {
      boolean there = false; for (VASSAL.chat.Player p : Lobby.others()) if (rec.equals(p.getName())) there = true;
      if (there) { seatClash = rec; if (panel != null) panel.refresh(); clashNote(true); return true; }
      return askHolder(rec);
    }
    String mine = PlayerRoster.getMySide();
    if (mine != null && !mine.equals(PlayerRoster.OBSERVER) && myName().equals(seatNames.get(mine))) return true;   // a rejoin
    if (mine == null || mine.equals(PlayerRoster.OBSERVER)) {   // not given a seat by password: one recorded under this name, if free
      Set<String> taken = takenChoices();
      for (Map.Entry<String, String> e : seatNames.entrySet()) if (e.getValue().equals(myName()) && !taken.contains(toChoice(e.getKey()))) { claimSide(toChoice(e.getKey())); return true; }
    }
    return false;
  }
  /** A game opened here (a save or log, by email or later): the seat VASSAL gives this screen is checked against who
   *  took it. Online, joining checks it. */
  void seatOwnerSoon() {
    if (!Lobby.others().isEmpty()) return;
    javax.swing.Timer t = new javax.swing.Timer(1500, e -> {
      if (game == null || seatClash != null || !Lobby.others().isEmpty()) return;
      String rec = recordedHolder(); if (rec != null) askHolder(rec);
    });
    t.setRepeats(false); t.start();
  }

  // ---------------------------------------------------------------- module versions (#47)
  /** The module a game was made with and the oldest that can play it: sent and saved just before the game (older modules
   *  ignore it). A module older than the game's oldest refuses it in plain words instead of failing part-way. */
  public static final class VersionCmd extends Command {
    final String made, min;
    VersionCmd(String made, String min) { this.made = made; this.min = min; }
    @Override protected void executeCommand() { if (instance != null) instance.versionAhead = this; }
    @Override protected Command myUndoCommand() { return null; }
  }
  /** The versions of the game about to be opened (set just before its state arrives), or null. */
  VersionCmd versionAhead;
  /** Where the modules are to be had. */
  static final String DOWNLOAD_URL = "https://www.commandsandcolors.net/samuraibattles";
  /** The oldest module that can play a game: worked out from the rule options in its start and the steps it uses
   *  (each with the version that brought it in). */
  static String minVersion(List<String> history) {
    List<String> opts = new ArrayList<>(); List<String[]> others = new ArrayList<>();
    for (String a : history) {
      if (a.startsWith("CONCEDE|START")) for (String o : a.split("\\|")) { if (!o.equals("CONCEDE") && !o.equals("START")) opts.add(o); }
      else if (a.startsWith("NOTE")) others.add(new String[] { "ACTION", "NOTE" });
    }
    return RULES.needs(opts, others, VERSION);   // capped: a build before its release number is set never refuses its own games
  }
  /** Every rule option a new game may carry, with the first release that plays it (core RuleVersions, v0.249.0). A game
   *  records the highest; an older module refuses it in plain words instead of playing a rule the old way. An option
   *  missing here fails ccsbue.engine.RuleVersionsCheck. */
  static final ccue.engine.RuleVersions RULES = new ccue.engine.RuleVersions("0.0.1")
      .old("AI_MANUAL_OK", "PLAYERS", "HISTORICAL_COMMAND")   // in the first public code (10 Dec 2026)
      .option("DICE", "0.0.7")
      .option(Game.SEEDED, "0.0.8").option(Game.LEADER_SPLIT, "0.0.8").option(Game.CAV_FIELD_RANGED, "0.0.8")
      .option("AI", "0.0.10").option(Starter.BY, "0.0.10")
      .option(Game.HELD_START, "0.0.15")
      .option(Game.END_CONFIRM, "0.0.58").option("TOUCH_MOVE", "0.0.58")   // TOUCH_MOVE was unlisted until 0.0.108
      .option(Game.CONFIRM_ROLLS, "0.0.74").option("TOURNAMENT", "0.0.74")   // TOURNAMENT unlisted until 0.0.108
      .option("SOLO", "0.0.75")   // CDG Solo System and Power of Three (unlisted until 0.0.108; 0.0.74 did not carry them)
      .option(Game.REACT_SEEN, "0.0.93")
      .option(ccsbue.engine.HiddenHands.OPTION, "0.0.94").option(ccsbue.engine.HiddenHands.PROOF, "0.0.94")   // hidden hands (0.0.43; on, with the two-copy faults fixed, from 0.0.94); PROOF unlisted until 0.0.108
      .option(Game.SWARM, "0.0.94").option(Game.BB_ASK, "0.0.94").option(Game.COMBAT_ENDS, "0.0.94")   // a module before these would play the game differently
      .option(ccue.vassal.FairPlaySignIn.OPTION, "0.0.95")   // two-player games need sign-in (unlisted until 0.0.108)
      .option(ccsbue.engine.HiddenHands.ROLLS, "0.0.96")   // each card tied to the dice rolled so far
      .option(ccsbue.engine.HiddenHands.DRAGONS, "0.0.99")   // the Dragon cards dealt by the service too
      .option(Game.CATCH_UP, "0.0.103")   // More… › Catch-up
      .option(Game.LEADER_UNIT, "0.0.110")   // the Leader's own unit keeps its order while linked units rely on it
      .option(Game.OOU_DRAGON, "0.0.111")   // Order One Unit also draws a Dragon card (the card's own words)
      .other("ACTION", "NOTE", "0.0.10");
  static String max(String a, String b) { return newer(b, a) ? b : a; }
  /** Opening a game: refused if it needs a newer module than this one. */
  /** This module refused the game in front of it as too new: its state, steps and fingerprints are ignored until another
   *  game is opened (said once, not again each time the table sends the game). */
  boolean refusedGame;
  boolean versionOk() {
    VersionCmd v = versionAhead; versionAhead = null;
    if (v == null || !newer(v.min, version())) { refusedGame = false; return true; }
    if (refusedGame) return false;
    refusedGame = true;
    String msg = I18n.t("ui.version.needs", v.min, version());
    GameModule.getGameModule().warn(msg);
    SwingUtilities.invokeLater(() -> {
      Object[] opts = { I18n.t("ui.version.download"), I18n.t("ui.module.close") };
      int k = JOptionPane.showOptionDialog(holder, "<html><body style='width:380px'>" + Lobby.esc(msg) + "</body></html>", I18n.t("ui.version.title"),
          JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, opts, opts[0]);
      if (k == 0) VASSAL.tools.BrowserSupport.openURL(DOWNLOAD_URL);
    });
    return false;
  }
  /** At the table: a one-line note, once a player, when someone plays with another version of the module. */
  final Set<String> versionNoted = Collections.synchronizedSet(new HashSet<>());
  void noteVersion(String from, String name, String version) {
    if (version == null || version.equals(version()) || !versionNoted.add(from)) return;
    GameModule.getGameModule().warn(I18n.t("ui.version.table", name, version, version()));
  }

  // ---------------------------------------------------------------- Get the game from… (#50): a pull, not a push
  @Override public boolean online() { return !Lobby.others().isEmpty(); }
  @Override public boolean canSaveScenario() { return !Edition.GUEST && game != null && !observer(); }
  /** Save scenario (core standards scenario.save, as Medieval UE): asks for its name and designer, writes
   *  Documents/CCSBUE Scenarios/<code>.txt (ScenarioWriter) and lists it in the browser under My scenarios. Nothing is
   *  sent to the other players: it is the player's own file (a game started from it carries its text). */
  @Override public void saveScenario() {
    Game g = game; if (g == null || !g.beforeFirstCard() || Edition.GUEST) return;
    String shown = I18n.has("scen." + g.scenario.code + ".name") ? I18n.t("scen." + g.scenario.code + ".name") : g.scenario.name;
    JTextField nameF = new JTextField(I18n.t("ui.scenario.copyOf", shown), 28), byF = new JTextField(myName(), 28);
    int ok = JOptionPane.showConfirmDialog(holder, new Object[] { I18n.t("ui.scenario.name"), nameF, I18n.t("ui.scenario.designer"), byF, I18n.t("ui.scenario.saveNote") },
        I18n.t("ui.scenario.save"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (ok != JOptionPane.OK_OPTION || nameF.getText().trim().isEmpty()) return;
    String code = ccsbue.engine.ScenarioWriter.newCode(java.time.LocalDateTime.now());
    try {
      File f = UserScenarios.save(code, ccsbue.engine.ScenarioWriter.write(g, code, nameF.getText(), byF.getText()));
      Scenarios.reload();
      JOptionPane.showMessageDialog(holder, I18n.t("ui.scenario.saved", nameF.getText().trim(), f.getPath()), I18n.t("ui.scenario.save"), JOptionPane.INFORMATION_MESSAGE);
    } catch (Exception e) {
      JOptionPane.showMessageDialog(holder, I18n.t("ui.scenario.saveFailed", String.valueOf(e.getMessage())), I18n.t("ui.scenario.save"), JOptionPane.ERROR_MESSAGE);
    }
  }
  @Override public void joinGame() { Lobby.showJoin(holder, watch -> { skipVassalSidePrompt(); if (watch) watchNext = true; else seatOffer = true; }); }
  /** This player's copy replaced by another's through VASSAL's synchronise: the host's (the room's owner) by default; at a
   *  table of three or more the player picks. Nothing is sent to the table as a game action or logged as one. */
  @Override public void getGame() {
    List<VASSAL.chat.Player> others = Lobby.others();
    if (others.isEmpty()) { JOptionPane.showMessageDialog(holder, I18n.t("ui.module.getGameNone"), I18n.t("ui.module.getGame"), JOptionPane.INFORMATION_MESSAGE); return; }
    VASSAL.chat.Player host = Lobby.hostOf(others), from = host;
    if (others.size() > 1) {
      List<String> names = new ArrayList<>(); for (VASSAL.chat.Player p : others) names.add(p == host ? I18n.t("ui.module.getGameHost", p.getName()) : p.getName());
      Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.getGameAsk"), I18n.t("ui.module.getGame"), JOptionPane.QUESTION_MESSAGE, null, names.toArray(), names.get(others.indexOf(host)));
      if (pick == null) return;
      from = others.get(names.indexOf(pick.toString()));
    }
    pullFrom(from);
  }
  void pullFrom(VASSAL.chat.Player from) { GameModule.getGameModule().warn(I18n.t("ui.module.gotGame", from.getName())); Lobby.pullFrom(from); }
  /** Out of step with a player whose module sends no fingerprints (#50): said once for each place, Get the game offered. */
  int outOfStepAt = -1;
  void outOfStep(String why) {
    GameModule.getGameModule().warn(I18n.t("ui.module.outOfStep", why));
    if (game == null || outOfStepAt == game.historySize() || Lobby.others().isEmpty()) return;
    outOfStepAt = game.historySize();
    VASSAL.chat.Player host = Lobby.hostOf(Lobby.others());
    String now = I18n.t("ui.module.getGameNow", host.getName()), later = I18n.t("ui.module.getGameLater");
    int c = JOptionPane.showOptionDialog(holder, I18n.t("ui.module.outOfStepBody", why), I18n.t("ui.module.outOfStepTitle"), JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, new Object[] { now, later }, now);
    if (c == 0) pullFrom(host);
  }

  // ---------------------------------------------------------------- game fingerprints and recovery (#51)
  /** After each action sent online: the action count and the fingerprints of the action list and of the game it builds,
   *  with the sender and his module version. Sent to the others after the action, never logged. A client without them (an
   *  older module) is simply not checked. */
  public static final class CheckCmd extends Command {
    final int n; final String list, state, from, name, version;
    CheckCmd(int n, String list, String state, String from, String name, String version) { this.n = n; this.list = list; this.state = state; this.from = from; this.name = name; this.version = version; }
    @Override protected void executeCommand() { if (instance != null) instance.onCheck(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** The table's own messages: HOST (who hosts: the table's order is his), SYNC (a client asks the host for his copy). */
  public static final class TableCmd extends Command {
    final String kind, from, payload;
    TableCmd(String kind, String from, String payload) { this.kind = kind; this.from = from; this.payload = payload; }
    @Override protected void executeCommand() { if (instance != null) instance.onTable(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  final TableCheck check = new TableCheck();
  /** The player who hosts this table (his copy is the table's order), when known; else the table falls back to the seated
   *  player with the lowest id, which every client works out alike. */
  String hostId;
  String receiveFailed;
  boolean bugReported;
  /** Test hooks (harness): drop the incoming action that would make the history this long; salt this client's state print. */
  int testDrop = Integer.getInteger("ccsbue.test.dropAction", 0);
  final String testSalt = System.getProperty("ccsbue.test.stateSalt", "");
  final boolean testNoCheck = Boolean.getBoolean("ccsbue.test.noCheck");   // test: this client neither sends nor reads fingerprints
  /** The game's state, written out for its fingerprint: everything a player can see or the rules use. */
  /** The first version whose fingerprint leaves hidden cards out (hand sizes only). */
  static final String DIGEST_HIDDEN = "0.0.107";
  String stateDigest() {
    Game g = game; if (g == null) return "";
    StringBuilder b = new StringBuilder(testSalt);
    b.append(g.turn()).append('|').append(g.active()).append('|').append(g.phase()).append('|').append(g.deckSize());
    // with hidden hands each computer knows only its own cards (the other hand is stand-ins): only the hand's size is the
    // same on every computer (as Ancients 0.1.417; before 0.0.107 every hidden-hands game reported a false "bug")
    for (Side sd : Side.values()) b.append('|').append(g.banners(sd)).append(g.hiddenHands() ? "#" + g.hand(sd).size() : String.valueOf(g.hand(sd)));
    Decision d = g.decision(); b.append('|').append(d == null ? "-" : d.kind + ":" + d.side);
    for (Piece p : g.pieces()) b.append('|').append(p.id).append(':').append(p.hex).append(':').append(p.blocks).append(p.gone ? "x" : "");
    return b.toString();
  }
  void recordPrint() { if (game != null) check.recordState(game.historySize(), TableCheck.print(stateDigest())); }
  boolean onServer() { GameModule gm = GameModule.getGameModule(); return gm.getServer() != null && gm.getServer().isConnected(); }
  private String heartbeatSeen = ""; private long heartbeatAt;
  /** Every 5 s: if the game has not moved since the last look (no action carried fingerprints since), send them again, at
   *  most every 8 s, so that a parting after the last move is still found. */
  void heartbeat() {
    if (game == null || game.historySize() == 0 || !onServer() || observer()) return;
    String now = game.historySize() + ":" + TableCheck.listPrint(game.encodedHistory(), game.historySize());
    long t = System.currentTimeMillis();
    if (now.equals(heartbeatSeen) && t - heartbeatAt >= 8000) { heartbeatAt = t; sendCheck(); }
    if (!now.equals(heartbeatSeen)) { heartbeatSeen = now; heartbeatAt = t; }
  }
  void sendCheck() {
    if (game == null || !onServer() || testNoCheck) return;
    List<String> h = game.encodedHistory();
    GameModule.getGameModule().getServer().sendToOthers(new CheckCmd(h.size(), TableCheck.listPrint(h, h.size()), TableCheck.print(stateDigest()), GameModule.getUserId(), myName(), version()));
  }
  /** The table's host: the one who hosted it if he is still here, else the seated player with the lowest id. */
  String tableHost() {
    PlayerRoster pr = roster(); String low = null;
    if (pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      if (pi.playerId.equals(hostId)) return hostId;
      if (sideOfRoster(pi.getSide()) != null && (low == null || pi.playerId.compareTo(low) < 0)) low = pi.playerId;
    }
    return low != null ? low : GameModule.getUserId();
  }
  boolean amHost() { return GameModule.getUserId().equals(tableHost()); }
  javax.swing.Timer behindTimer;
  void onCheck(CheckCmd k) {
    if (game == null || testNoCheck || refusedGame) return;
    noteVersion(k.from, k.name, k.version);
    showAll();   // the check is of every step received, shown or not
    TableCheck.Result r = check.compare(game.encodedHistory(), k.n, k.list, k.state);
    switch (r) {
      case SAME: receiveFailed = null; return;
      case BEHIND:   // the action may still be on its way: look again shortly; still missing, a message was lost
        if (behindTimer != null) behindTimer.stop();
        behindTimer = new javax.swing.Timer(2500, e -> { if (game != null && game.historySize() < k.n) recover("lost", k); });
        behindTimer.setRepeats(false); behindTimer.start();
        return;
      case LISTS_DIFFER:
        if (receiveFailed != null && newer(k.version, version())) {   // an older module here cannot play what a newer one sent
          GameModule.getGameModule().warn(I18n.t("ui.table.update", k.name, k.version, version()));
          receiveFailed = null; return;
        }
        recover("crossed", k); return;
      case STATES_DIFFER:   // a bug: reported and repaired once a session; the same difference again changes nothing more
        if (game.hiddenHands() && newer(DIGEST_HIDDEN, k.version)) return;   // a copy before 0.0.107 fingerprints the cards it holds, which no other computer can see: nothing to compare
        if (bugReported) return;
        bugReported = true; recover("bug", k); return;
    }
  }
  static boolean newer(String a, String b) {
    try { String[] x = a.split("\\."), y = b.split("\\."); for (int i = 0; i < Math.max(x.length, y.length); i++) {
      int p = i < x.length ? Integer.parseInt(x[i]) : 0, q = i < y.length ? Integer.parseInt(y[i]) : 0; if (p != q) return p > q; } }
    catch (RuntimeException e) { }
    return false;
  }
  /** This client's history before it asked the host for his copy, and the steps it made itself (to say which lost the race). */
  List<String> beforeSync; final Set<String> madeHere = Collections.synchronizedSet(new HashSet<>());
  long lastBroadcast; String lastBroadcastPrint = "";
  /** The table parted: the host's copy is the table's order. The host sends his; anyone else asks him for it. */
  /** Recoveries this session, by cause (the harness reads them). */
  final Map<String, Integer> recoveries = new TreeMap<>();
  void recover(String why, CheckCmd k) {
    receiveFailed = null; recoveries.merge(why, 1, Integer::sum);
    if ("bug".equals(why)) reportDifference(k);
    if (amHost()) { broadcastState(why); return; }
    if (beforeSync == null) beforeSync = new ArrayList<>(game.encodedHistory());
    GameModule.getGameModule().getServer().sendToOthers(new TableCmd("SYNC", GameModule.getUserId(), why));
  }
  void broadcastState(String why) {
    if (game == null) return;
    long now = System.currentTimeMillis();
    String print = TableCheck.listPrint(game.encodedHistory(), game.historySize());
    if (now - lastBroadcast < 1500 && lastBroadcastPrint.equals(print)) return;   // one answer for a burst of asks about the same copy
    lastBroadcast = now; lastBroadcastPrint = print; recoveries.merge("sent host copy", 1, Integer::sum);
    sendAndLogEach(state(game.encodedHistory()));
    GameModule.getGameModule().warn(I18n.t("bug".equals(why) ? "ui.table.bugHost" : "ui.table.recoveredHost"));
  }
  void onTable(TableCmd t) {
    if (t.kind.equals("HOST")) { hostId = t.from; return; }
    if (t.kind.equals("SYNC") && amHost()) SwingUtilities.invokeLater(() -> broadcastState(t.payload));
  }
  /** After the host's copy arrived in answer to our ask: say so, and name any step of ours it does not have. */
  void afterSync(List<String> host) {
    if (beforeSync == null) return;
    List<String> mine = beforeSync; beforeSync = null;
    int lost = 0;
    for (int i = TableCheck.agreed(host, mine); i < mine.size(); i++) if (madeHere.contains(mine.get(i)) && !host.contains(mine.get(i))) lost++;
    recoveries.merge("synced", 1, Integer::sum); if (lost > 0) recoveries.merge("steps lost the race", lost, Integer::sum);
    GameModule.getGameModule().warn(I18n.t(lost > 0 ? "ui.table.recoveredLost" : "ui.table.recovered", lost));
  }
  /** Same actions, different games: a bug. The details go to a report file for Help › Report an issue. */
  void reportDifference(CheckCmd k) {
    try {
      File dir = new File(AutoLog.folder("x").getParentFile(), "Reports"); dir.mkdirs();
      File f = new File(dir, "table difference " + new java.text.SimpleDateFormat("yyMMdd-HHmmss").format(new Date()) + ".txt");
      StringBuilder b = new StringBuilder("CCSB UE " + VERSION + (Edition.GUEST ? " (Guest Module)" : "") + "\n");
      b.append("After action ").append(k.n).append(": list ").append(k.list).append(" both; state here ").append(TableCheck.print(stateDigest()))
       .append(", at ").append(k.name).append(" (CCSB UE ").append(k.version).append(") ").append(k.state).append("\n\nState here:\n").append(stateDigest()).append("\n\nActions:\n");
      for (String a : game.encodedHistory()) b.append(a).append("\n");
      java.nio.file.Files.write(f.toPath(), b.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
      GameModule.getGameModule().warn(I18n.t("ui.table.bug", k.name, f.getAbsolutePath()));
    } catch (IOException | RuntimeException e) { GameModule.getGameModule().warn(I18n.t("ui.table.bug", k.name, "-")); }
  }

  /** "This player uses the Guest Module" (#20): sent to the others, never logged. */
  /** A line of sight thread from another player (P_LOS): shown on this board for a while. Never logged. */
  public static final class LosCmd extends Command {
    final String who, from, to;
    LosCmd(String who, String from, String to) { this.who = who == null ? "" : who; this.from = from; this.to = to; }
    @Override protected void executeCommand() {
      if (instance == null || instance.panel == null || instance.replayingLog()) return;
      try { Board.Hex a = Board.parse(from), b = Board.parse(to); SwingUtilities.invokeLater(() -> { if (instance.panel != null) instance.panel.board().losFrom(who, a, b); }); } catch (RuntimeException e) { }
    }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** A flare from another player (P_FLARE; core Flares, v0.147.0): shown on this board at that hex. Never logged. */
  public static final class FlareCmd extends Command {
    final String hex, who;
    FlareCmd(String hex, String who) { this.hex = hex; this.who = who == null ? "" : who; }
    @Override protected void executeCommand() {
      if (instance == null || instance.panel == null || instance.replayingLog()) return;
      try { Board.Hex h = Board.parse(hex); SwingUtilities.invokeLater(() -> { if (instance.panel != null) instance.panel.board().flareAt(h, who); }); } catch (RuntimeException e) { }
    }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** Alt / Option + click: a flare here at once, and to the other players online. */
  @Override public void flare(Board.Hex h) {
    if (panel == null || h == null) return;
    String who = myName(); panel.board().flareAt(h, who);
    try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new FlareCmd(h.toString(), who)); } catch (RuntimeException e) { }
  }
  /** A line of sight thread drawn with Cmd / Ctrl held: to the other players online (core LosThread). */
  @Override public void shareLos(Board.Hex from, Board.Hex to) {
    if (from == null || to == null) return;
    try { VASSAL.build.module.ServerConnection sv = GameModule.getGameModule().getServer(); if (sv != null && sv.isConnected()) sv.sendToOthers(new LosCmd(myName(), from.toString(), to.toString())); } catch (RuntimeException e) { }
  }
  public static final class GuestCmd extends Command {
    final String id;
    GuestCmd(String id) { this.id = id; }
    @Override protected void executeCommand() { if (instance != null && instance.guests.add(id)) SwingUtilities.invokeLater(instance::startWatch); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }
  /** Scenario texts carried by the game being received or loaded (TextCmd), by code. */
  final Map<String, String> carried = new HashMap<>();
  /** The text for a scenario: the one the game carries, else this module's library (none in the Guest Module). */
  String textFor(String code) {
    String t = carried.get(code);
    if (t == null && code != null && code.equals(scenarioName)) t = scenarioText;
    return t != null ? t : Scenarios.text(code);
  }
  /** A battle set out and not yet started: its scenario and start options, shared so that whichever seat presses
   *  Start (the side that moves first, #30) starts the same game. Older modules ignore it. */
  public static final class SetupCmd extends Command {
    final String scenario; final Set<String> options;
    SetupCmd(String scenario, Set<String> options) { this.scenario = scenario; this.options = new TreeSet<>(options); }
    @Override protected void executeCommand() { if (instance != null) instance.setupReceived(this); }
    @Override protected Command myUndoCommand() { return null; }
  }
  public static final class ReplyCmd extends Command {
    final String id; final boolean accepted;
    ReplyCmd(String id, boolean accepted) { this.id = id; this.accepted = accepted; }
    @Override protected void executeCommand() { if (instance != null) instance.onReply(this); }
    @Override protected Command myUndoCommand() { return null; }
    @Override public boolean isLoggable() { return false; }
  }

  // ---------------------------------------------------------------- state handling

  /** The name a scenario's logs are filed under: "Akragas - 406 BC". */
  String logName() { return game == null ? scenarioName : game.scenario.name + (game.scenario.date.isEmpty() ? "" : " - " + game.scenario.date); }

  void loadState(String scen, List<String> history) {
    rebuildWhy = null;
    showQueue.clear();   // the whole game comes with the state: steps still waiting are in it or replaced
    if (!versionOk()) return;   // #47: a game this module is too old for
    String text = textFor(scen);
    if (text == null) { GameModule.getGameModule().warn(I18n.t(Edition.GUEST ? "ui.guest.noText" : "ui.module.unknownScenario", scen)); return; }
    boolean another = false;
    try {
      Game ng = rebuilt(Scenario.parse(text), history);
      if (Edition.GUEST && ccue.seat.SeatPlayers.choice(ng.options()) != null) {   // core standard "The Guest Module" (5): no computer player
        GameModule.getGameModule().warn(I18n.t("ui.guest.computerGame")); return;
      }
      another = game == null || !scen.equals(scenarioName) || (game.historySize() > 0 && !history.isEmpty() && !history.get(0).equals(game.encodedHistory().get(0)));
      if (another) { seatNames.clear(); seatClash = null; }   // another game: its own record follows, if it has one
      game = ng;
      if (game.historySize() > 0) ccue.results.GameTimes.game(firstAction(game));   // its times (the record read with it merges in)
      scenarioName = scen; scenarioText = text;
      check.truncate(game.historySize()); recordPrint();
      afterSync(history);
      if (game.historySize() > 0) pendingOptions = null;   // started (perhaps by another seat): nothing left to start
      if (computer != null) computer.cancel();   // a choice being made for the old state is dropped
    } catch (RuntimeException ex) {
      rebuildWhy = I18n.err(game, ex);
      GameModule.getGameModule().warn(I18n.t("ui.module.rebuildFailed", rebuildWhy));
      return;
    }
    final boolean opened = another;
    SwingUtilities.invokeLater(() -> {
      showGame(); if (game != null && game.historySize() > 0) { AutoLog.begin(logName(), true); AutoLog.flushSoon(); }
      if (seatOffer) { seatOffer = false; SwingUtilities.invokeLater(() -> { if (!checkSeatOnJoin()) changeSide(); restoreVassalSidePrompt(); }); }   // joined a game: take a seat
      else if (watchNext) { watchNext = false; claimSide(ScenarioBrowser.OBSERVER); restoreVassalSidePrompt(); }               // or look on
      else if (opened && game != null && game.historySize() > 0) seatOwnerSoon();   // a game opened here: whose seat is it?
      if (opened && game != null && game.historySize() > 0 && !onServer()) ccue.results.GameTimes.resumed(firstAction(game), game.historySize());   // opened to play on: a new session from the next move here
    });
  }

  // ---------------------------------------------------------------- steps shown in turn (cause before effect)
  /**
   * Steps from the other player wait their turn: each is applied only once the board has taken in and shown the one
   * before (dice landed, hits fallen, moves made, sounds heard). Core's ccue.show.StepQueue (standards "A cause is seen
   * before its effect"), as CCM and CCA: a step not yet taken in is given 1.5 s, more than 24 waiting are applied at once,
   * a step never waits more than 9 s. On the event thread; only while Animation is on.
   */
  final ccue.show.StepQueue<ActionCmd> showQueue = stepQueue();
  ccue.show.StepQueue<ActionCmd> stepQueue() {
    long[] notTakenSince = { 0 };
    ccue.show.StepQueue.Gate gate = () -> {
      if (panel == null || game == null) return false;
      ccsbue.ui.BoardCanvas b = panel.board();
      if (b == null) return false;
      if (!b.caughtUp()) {
        long now = System.currentTimeMillis();
        if (notTakenSince[0] == 0) notTakenSince[0] = now;
        return now - notTakenSince[0] < 1500;
      }
      notTakenSince[0] = 0;
      return b.animating() || ccsbue.ui.Sounds.pending();
    };
    return new ccue.show.StepQueue<ActionCmd>(gate, c -> { notTakenSince[0] = 0; applyReceived(c); }, 24, 300, System::currentTimeMillis).maxWait(9000);
  }
  /** Steps are waiting their turn (the board counts as busy meanwhile). */
  public boolean stepsWaiting() { return showQueue.waiting(); }
  /** Every step waiting applied now, in order: before a save, a check of the table, an undo, a state or this player's own step. */
  void showAll() { if (SwingUtilities.isEventDispatchThread()) showQueue.flush(); }
  /** The game's steps with those still waiting their turn (core StepQueue.pending): a save holds them without applying them. */
  List<String> historyWithQueued() {
    List<ActionCmd> q = showQueue.pending();
    List<String> h = game.encodedHistory();
    if (q.isEmpty()) return h;
    h = new ArrayList<>(h); for (ActionCmd c : q) h.add(c.action);
    return h;
  }

  void receive(ActionCmd c) {
    if (game != null && !refusedGame && panel != null && SwingUtilities.isEventDispatchThread()
        && ccsbue.ui.ViewOptions.on(ccsbue.ui.ViewOptions.Opt.ANIMATION) && (showQueue.waiting() || !panel.board().caughtUp() || panel.board().animating())) { showQueue.offer(c); return; }
    showAll();
    applyReceived(c);
  }
  /** One step from the other player, applied here. */
  void applyReceived(ActionCmd c) {
    refusedWhy = null;
    if (refusedGame) return;
    if (game == null) { GameModule.getGameModule().warn(I18n.t("ui.module.actionBeforeSetup")); return; }
    if (testDrop > 0 && game.historySize() + 1 == testDrop) { testDrop = 0; return; }   // test: a message lost on the way (#51)
    try {
      Action a = Action.decode(c.action);
      game.applyRecorded(a);
      timelineAction(false); timesNow(true);   // the time it arrived here
      checkSecured(a);
      recordPrint();
    } catch (RuntimeException ex) {
      receiveFailed = I18n.err(game, ex); refusedWhy = receiveFailed;   // judged when the sender's fingerprints arrive (#51): crossed, lost, or an older module here
      final String why = receiveFailed;   // no fingerprints within 4 s (a sender without them): out of step, with Get the game (#50)
      javax.swing.Timer t = new javax.swing.Timer(4000, e -> { if (why.equals(receiveFailed)) { receiveFailed = null; outOfStep(why); } });
      t.setRepeats(false); t.start();
    }
    SwingUtilities.invokeLater(() -> { if (panel != null) panel.refresh(); AutoLog.flushSoon(); ccue.vassal.UeDiscordStatus.changed(); });
  }

  /** Options chosen in the browser for a game set out and not yet started. */
  Set<String> pendingOptions;
  @Override public Set<String> setOutOptions() { return pendingOptions; }
  /** Setting out and starting (the Setup class, left out of the Guest Module, #20): found by name; null in the Guest. */
  interface SetupHook { void startNew(String code, Set<String> options); void startGame(); void whereNext(String where); void saveForEmail(); }
  final SetupHook setup = findSetup();
  SetupHook findSetup() {
    try { return (SetupHook) Class.forName("ccsbue.vassal.Setup").getDeclaredConstructor(CCSBUEModule.class).newInstance(this); }
    catch (ReflectiveOperationException | LinkageError | ClassCastException e) { return null; }
  }
  void startNew(String code, Set<String> options) { if (setup != null) setup.startNew(code, options); }
  /** Players already at the table get the battle as set out, with its options (#30). */
  void shareSetup() {
    GameModule gm = GameModule.getGameModule();
    if (game == null || pendingOptions == null || gm.getServer() == null || !gm.getServer().isConnected()) return;
    gm.getServer().sendToOthers(state(game.encodedHistory()).append(new SetupCmd(scenarioName, pendingOptions)));
  }
  void setupReceived(SetupCmd u) {
    if (game == null || game.historySize() > 0 || !u.scenario.equals(scenarioName)) return;
    pendingOptions = new TreeSet<>(u.options);
    SwingUtilities.invokeLater(() -> { if (panel != null) panel.refresh(); });
  }
  /** Seated players (the roster), for the start rule. */
  List<Starter.Seat> seated() {
    List<Starter.Seat> l = new ArrayList<>(); PlayerRoster pr = roster();
    if (pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      Side s = sideOfRoster(pi.getSide()); if (s == null) continue;
      l.add(new Starter.Seat(s, ScenarioBrowser.seatOf(toChoice(pi.getSide())), pi.playerId, pi.playerName, !isGuest(pi)));
    }
    return l;
  }
  /** A Guest Module at that seat (#20 will tell the others; until then every seat has the full module). */
  boolean isGuest(PlayerRoster.PlayerInfo pi) { return guests.contains(pi.playerId) || Edition.GUEST && pi.playerId.equals(GameModule.getUserId()); }
  /** Players at the table who use the Guest Module: each Guest Module says so every few seconds (GuestCmd, not logged). */
  final Set<String> guests = Collections.synchronizedSet(new HashSet<>());
  void announceGuest() {
    GameModule gm = GameModule.getGameModule();
    if (gm.getServer() == null || !gm.getServer().isConnected() || game == null || game.historySize() > 0) return;
    gm.getServer().sendToOthers(new GuestCmd(GameModule.getUserId()));
  }
  /** The seat that presses Start now, or null if no seat has a full module. */
  Starter.Seat starter() { return game == null ? null : Starter.pick(game.scenario.first, seated()); }
  private String startSeen;
  /** While a battle is set out and not started, redraw the prompt when who may press Start changes (a seat taken). */
  void startWatch() {
    if (game == null || game.historySize() > 0 || panel == null) { startSeen = null; return; }
    String now = mayStart() + "|" + startHint() + "|" + (pendingOptions != null);
    if (!now.equals(startSeen)) { startSeen = now; panel.refresh(); }
  }
  @Override public boolean isGuest() { return Edition.GUEST; }
  @Override public boolean mayStart() {
    if (game == null || observer() || Edition.GUEST) return false;
    if (mySide() == null) return true;   // solo and hot-seat: this module presses Start, as before
    Starter.Seat s = starter();
    return s != null && s.id.equals(GameModule.getUserId());
  }
  @Override public String startHint() {
    if (game == null || mayStart()) return null;
    Starter.Seat s = starter();
    if (s == null) return I18n.t("ui.panel.startNobody");
    String army = ScenarioBrowser.army(game.scenario, s.side);
    boolean team = tablePlayers() > 2;
    return team ? I18n.t("ui.panel.startBySeat", s.name, army, I18n.t("ui.seat." + s.pos)) : I18n.t("ui.panel.startBy", s.name, army);
  }
  @Override public Boolean toursOff() { return Edition.GUEST ? null : Tours.off(); }
  @Override public void setToursOff(boolean off) { Tours.setOff(off); }
  @Override public boolean tourWanted() { return !Edition.GUEST && scenarioName != null && Tours.wanted(scenarioName); }
  /** "Start game" on the set-out battlefield or at the end of the tour (the full module only). */
  @Override public void startGame() {
    if (game == null || game.historySize() > 0) return;
    if (setup == null) { panelFlash(I18n.t("ui.guest.cannotStart")); return; }   // #20: only a full module starts a game
    setup.startGame();
  }
  boolean startManual;
  void startWith(Action start) {
    if (start.args.contains(HiddenHands.OPTION)) {   // hidden hands: the opening deal from the service
      try { game.applyRecorded(start); }
      catch (HiddenHands.Need n) {
        String gid = null; for (String o : start.args) if (o.startsWith("DICE:")) gid = o.substring(5);
        hidden.resolve(game, gid, start, n, () -> { try { startWith(start); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }, ex -> panelFlash(I18n.t("ui.hidden.serviceDown", String.valueOf(ex.getMessage()))));
        return;
      }
    } else game.applyRecorded(start);
    afterStart();
  }
  // ---------------------------------------------------------------- results recording (cc-ue-core docs/results.md)
  /** The next log to begin is for a game started on this computer (its START was made here), not a loaded one. */
  boolean startedHere;
  /** Results recording lives in AutoLog (core's TimelineRecorder): these keep CCA's call sites. */
  void timelineBegan() { startedHere = false; }
  /** After an action was applied here: made on this computer (local) or received. */
  void timelineAction(boolean local) { AutoLog.actionApplied(game, local); if (firstCode != null && game != null && game.historySize() > 0) SwingUtilities.invokeLater(this::firstBattleHints); }
  /** The seats this computer's player holds from now on. */
  void recordSeats() { if (game != null && !observer()) AutoLog.seats(this, game.historySize()); }
  void afterStart() {
    startedHere = true;
    if (startManual) { startManual = false; SwingUtilities.invokeLater(() -> {
      for (Side s : Side.values()) if (canAct(s) && canSeeHand(s) && !game.manual(s)) try { requestOverride(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "1", I18n.t("ui.manual.startedIn"))); } catch (IllegalArgumentException e) { }
      if (panel != null) panel.refresh();
    }); }
    Tours.played(scenarioName);
    ccue.results.GameTimes.game(firstAction(game)); timesNow(false);   // timed from the start
    sendAndLogEach(state(game.encodedHistory()));   // the opening deal travels with it
    showGame();
    String ln = logName();
    SwingUtilities.invokeLater(() -> AutoLog.begin(ln, false));   // every game is logged (Documents/C&C Ultimate Edition for Vassal/Samurai Battles)
    if (emailNext) { emailNext = false; SwingUtilities.invokeLater(this::saveForEmail); }
    server.afterStart();   // New game › Turn-based: the game is held on the server from here
  }

  // ---------------------------------------------------------------- starting up (ccnapoleonics-ue #352; built first in CCA)
  /** The chooser comes up at once (New game) instead of the front page. */
  boolean newGameNow;
  /** A classic game imported, to open once the new game is set up (Tools › Import a game from the classic module…). */
  Runnable importNow;
  /** Joined a game online: offer a seat once its state has arrived. */
  boolean seatOffer;
  /** By email: save the first turn once the game has started. */
  boolean emailNext;
  /** Joined to watch: an observer once the game's state has arrived. */
  boolean watchNext;
  /** VASSAL asks a player joining a game for a side, offering the roster's bare names ("Top", "Bottom"); the module
   *  offers the seat itself instead, with the armies' names (changeSide), so VASSAL's question is skipped. */
  void skipVassalSidePrompt() {
    PlayerRoster pr = roster();
    if (pr == null || sideStepOut) return;
    try { GameModule.getGameModule().getGameState().removeGameSetupStep(pr); sideStepOut = true; }   // VASSAL's "which side?" step, until the seat is taken
    catch (RuntimeException | LinkageError e) { /* VASSAL asks as usual */ }
  }
  boolean sideStepOut;
  /** VASSAL's side step goes back once the seat is taken (other ways of joining ask as usual). */
  void restoreVassalSidePrompt() {
    PlayerRoster pr = roster();
    if (pr == null || !sideStepOut) return;
    sideStepOut = false;
    try { GameModule.getGameModule().getGameState().addGameSetupStep(pr); } catch (RuntimeException | LinkageError e) { }
  }
  JPanel frontCard;
  /** The game's page at GMT ("Buy the game"; Mark, 15 Nov 2026). */
  static final String GMT_URL = ccsbue.ui.Boxes.gmtUrl();   // one copy of the address, in Boxes
  /** The Guest Module's front page (#20): the Start Screen (Browse scenarios, Join, Open, Learn), and the Guest
   *  screen over it once a session. */
  void showGuestFront() {
    showFrontCard();
    if (!guestScreenShown) { guestScreenShown = true; SwingUtilities.invokeLater(() -> showGuestWelcome(null)); }   // the Guest welcome, each time the module opens (core GuestIntro)
  }
  /**
   * The Guest welcome (core GuestIntro v0.75.0; Mark, 3 Dec 2026: "an intro to the module for the guest users. fire it
   * every time with an option to skip"; "a 'Get you up and running' tour ... assume transferring from Vassal v4/5"):
   * welcome and the data note, the game window, Good to know. CCSB has one look (its blocks; no figure art yet), so the
   * look page is left out. Shown once each time the module opens, before the Start Screen; Help › Welcome… again.
   */
  void showGuestWelcome(Runnable after) {
    ccue.ui.GuestIntro.Spec s = new ccue.ui.GuestIntro.Spec();
    s.words = (k, a) -> I18n.has(k) ? I18n.t(k, a) : null;
    s.privacy = k -> I18n.t(k);
    s.game = "Commands & Colors: Samurai Battles"; s.version = VERSION; s.picture = aboutPicture();
    s.sideA = new Color(0x2f5fb0); s.sideB = new Color(0xb3261e); s.ground = new Color(0xc9c48e);
    s.parts.addAll(ccue.ui.GuestIntro.standardWindow(s, I18n.has("intro.buttons") ? I18n.t("intro.buttons") : "Back and Reset (take back an action, or the phase), Player Aids, Battle notes (the scenario's special rules), Display… (how the battlefield looks) and More… (comments, the battlefield turned, conceding)"));
    s.tips.addAll(ccue.ui.GuestIntro.standardTips(s, true));
    if (after != null) s.after = after;
    ccue.ui.GuestIntro.show(GameModule.getGameModule().getPlayerWindow(), s);
  }
  boolean guestScreenShown;
  void guestJoin() { Lobby.showJoin(holder, watch -> { skipVassalSidePrompt(); if (watch) watchNext = true; else seatOffer = true; }); }
  void guestOpen() { Lobby.showOpen(holder, AutoLog.folder("x").getParentFile()); }
  /** The Guest start screen (#20 section 0), in the style of CCN UE's About screen: the box picture on the dark blue
   *  panel, the Guest line, How to play, Tutorial, Start game (join on the server, or open a game file), Credits, Buy the
   *  game, Licence, Close. Modeless, fixed size, centred on the player window; also Help › About the Guest Module. */
  void showGuestScreen() {
    GameModule gm = GameModule.getGameModule();
    java.awt.Window owner = gm.getPlayerWindow();
    JDialog dlg = new JDialog(owner, I18n.t("ui.guest.aboutTitle"), java.awt.Dialog.ModalityType.MODELESS);
    JPanel p = new JPanel(new BorderLayout()); p.setBackground(new Color(16, 28, 64)); p.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
    p.add(aboutLabel(900), BorderLayout.CENTER);   // the module's picture, as the start screen (cc-ue-issues #23)
    Color fg = new Color(0xf2ead8);
    JPanel south = new JPanel(); south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS)); south.setOpaque(false);
    JLabel line = new JLabel("<html><div style='text-align:center;width:520px'>" + Lobby.esc(I18n.t("ui.guest.line")) + "</div></html>", SwingConstants.CENTER);
    line.setForeground(fg); line.setAlignmentX(0.5f); line.setBorder(BorderFactory.createEmptyBorder(8, 0, 6, 0)); south.add(line);
    JPanel row1 = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 4)); row1.setOpaque(false);
    JButton video = new ccue.ui.ReadableButton(I18n.t("ui.guest.howToPlay")); video.addActionListener(e -> VASSAL.tools.BrowserSupport.openURL(HOW_TO_PLAY_URL));
    JButton tut = new ccue.ui.ReadableButton(I18n.t("ui.guest.tutorial")); tut.setToolTipText(I18n.t("ui.guest.tutorialTip")); tut.addActionListener(e -> learn());
    JButton start = new ccue.ui.ReadableButton(I18n.t("ui.guest.startGame")); start.setFont(start.getFont().deriveFont(Font.BOLD));
    JRadioButton onServer = new JRadioButton(I18n.t("ui.guest.joinServer"), true), fromFile = new JRadioButton(I18n.t("ui.guest.openFile"));
    ButtonGroup g = new ButtonGroup(); g.add(onServer); g.add(fromFile);
    for (JRadioButton r : new JRadioButton[] { onServer, fromFile }) { r.setOpaque(false); r.setForeground(fg); }
    start.addActionListener(e -> { dlg.dispose(); if (onServer.isSelected()) guestJoin(); else guestOpen(); });
    JButton browse = new ccue.ui.ReadableButton(I18n.t("ui.guest.browse")); browse.setToolTipText(I18n.t("ui.guest.browseTip")); browse.addActionListener(e -> { dlg.dispose(); showStart(); });
    row1.add(video); row1.add(tut); row1.add(browse); row1.add(start); row1.add(onServer); row1.add(fromFile);
    south.add(row1);
    JPanel row2 = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 4)); row2.setOpaque(false);
    java.util.function.BiConsumer<String, Runnable> btn = (t, r) -> { JButton b = new ccue.ui.ReadableButton(t); b.addActionListener(e -> r.run()); row2.add(b); };
    btn.accept(I18n.t("ui.module.menuCredits"), this::showCredits);
    btn.accept(I18n.t("ui.guest.buy"), () -> ccsbue.ui.Boxes.show(dlg));
    btn.accept(I18n.t("ui.module.menuLicence"), this::showLicence);
    btn.accept(I18n.t("ui.module.close"), dlg::dispose);
    south.add(row2);
    p.add(south, BorderLayout.SOUTH);
    dlg.setContentPane(p); dlg.setResizable(false); dlg.pack(); dlg.setLocationRelativeTo(owner);
    dlg.getRootPane().setDefaultButton(start);
    dlg.setVisible(true);
  }
  /** The Start Screen in the module's own window (core FrontDoor.card, as CCN UE and CCA UE). */
  void showFront() {
    checkForUpdate();
    TestReports.startUp();   // a game Vassal closed under last time: its report offered (once a session)
    if (Edition.GUEST) { showGuestFront(); return; }
    showFrontCard();
  }
  /** A newer released version, once the start-up check has found one (core ModuleUpdate). */
  ccue.vassal.ModuleUpdate.Release newerRelease;
  boolean updateChecked;
  VASSAL.configure.BooleanConfigurer updateCheckPref;
  static String updateBuild() { return Edition.GUEST ? "guest" : "full"; }
  /** Released to the public, so Update this module and the start-up check are offered: the Guest only, as CCN and CCM
   *  (the full build goes to testers by hand). */
  static boolean updatesPublished() { return Edition.GUEST; }
  /** The start-up check for a newer version (on by default, in the module's settings), once a session. */
  void checkForUpdate() {
    if (updateChecked || java.awt.GraphicsEnvironment.isHeadless() || !updatesPublished()) return;
    updateChecked = true;
    if (updateCheckPref != null && !Boolean.TRUE.equals(updateCheckPref.getValue())) return;
    ccue.vassal.ModuleUpdate.checkAtStart(DISCORD_ASSET, updateBuild(), VERSION, r -> { newerRelease = r; GameModule.getGameModule().warn(st("start.updateLine", r.version) + " " + st("update.menu")); });
  }
  /** Help › Update this module… (core ModuleUpdate). */
  void showUpdate() {
    ccue.vassal.ModuleUpdate.showDialog(GameModule.getGameModule().getPlayerWindow(), DISCORD_ASSET, updateBuild(), VERSION, newerRelease, (k, x) -> st(k, x));
  }
  // ---------------------------------------------------------------- Start here (core StartHere, v0.146.0/v0.150.0)
  /** The starter battles: small, even battles of the base game. */
  static final String[] STARTERS = { "G01", "G02" };
  static boolean pref(String k) { if (asNew != null && k.startsWith("ccsbue.FIRST_")) return asNew.contains(k); Object v = GameModule.getGameModule().getPrefs().getValue(k); return v != null && Boolean.parseBoolean(v.toString()); }
  static void setPref(String k, boolean v) { if (asNew != null && k.startsWith("ccsbue.FIRST_")) { if (v) asNew.add(k); else asNew.remove(k); return; } ensurePref(k); GameModule.getGameModule().getPrefs().setValue(k, v); savePrefs(); }
  /** Tools › Start here as a new player (core ModuleMenus.Tools.startHereAsNew, v0.225.0): until the module closes the
   *  player is treated as new (no first battle, no lessons done, Start here offered), and nothing of it is saved: the
   *  Start here answers given meanwhile live in this set only. Null when not previewing. */
  static Set<String> asNew;
  Set<String> lessonsAsNew;
  void previewAsNew() { asNew = new HashSet<>(); lessonsAsNew = new TreeSet<>(); showFront(); SwingUtilities.invokeLater(this::showStartHere); }
  static void ensurePref(String k) { if (GameModule.getGameModule().getPrefs().getOption(k) == null) GameModule.getGameModule().getPrefs().addOption(null, new VASSAL.configure.BooleanConfigurer(k, null, Boolean.FALSE)); }
  boolean startHereNever() { ensurePref("ccsbue.FIRST_NEVER"); return pref("ccsbue.FIRST_NEVER"); }
  boolean firstBattleDone() { ensurePref("ccsbue.FIRST_DONE"); return pref("ccsbue.FIRST_DONE"); }
  boolean hintsOn() { ensurePref("ccsbue.FIRST_NOHINTS"); return !pref("ccsbue.FIRST_NOHINTS"); }
  /** A Start here battle is under way: its hints follow the game. */
  String firstCode; ccue.ui.StartHere.Hints hints;
  /** "Start here · step N of 3": the step suggested (core StartHere.suggested), as CCA UE's Start Screen. */
  String startHereLabel() {
    ccue.ui.StartHere.Host c = new ccue.ui.StartHere.Host(); Set<String> done = lessonsDone();
    List<String> rules = rulesLessons(), module = moduleLessons();
    c.rulesStep = !rules.isEmpty(); c.moduleStep = !module.isEmpty(); c.rulesDone = done.containsAll(rules); c.moduleDone = done.containsAll(module); c.knowsBoardGame = knowsBoardGame();
    return ccue.ui.StartHere.steps(c) < 2 ? I18n.t("ui.first.button") : I18n.t("ui.first.buttonStep", ccue.ui.StartHere.suggested(c), ccue.ui.StartHere.steps(c));
  }
  void showStartHere() {
    ccue.ui.StartHere.Host h = new ccue.ui.StartHere.Host();
    h.words = I18n::t;
    // the three steps (core StartHere): the first rules lessons, the module course, then the battle
    Set<String> done = lessonsDone(); List<String> rules = rulesLessons(), module = moduleLessons();
    h.rulesStep = !rules.isEmpty(); h.moduleStep = !module.isEmpty();
    h.rulesDone = done.containsAll(rules); h.moduleDone = done.containsAll(module); h.knowsBoardGame = knowsBoardGame();
    h.openCourse = c -> showTutorial("module".equals(c) ? module : rules);
    h.starters = starters();
    h.play = code -> { firstCode = code; showStart(); if (browser != null) browser.firstBattle(code); };
    // Start here ends in the battle (core v0.167.0, StartHere.Host.start): the starter begins at once, a side at random, against the computer
    h.start = code -> { firstCode = code; showStart(); if (browser != null) { browser.firstBattle(code); browser.pressStart(); if (game != null && game.historySize() == 0 && pendingOptions != null) startGame(); } };   // set out, then begun: no Start the game press
    h.hintsOn = this::hintsOn;
    h.setHints = v -> setPref("ccsbue.FIRST_NOHINTS", !v);
    h.never = () -> { setPref("ccsbue.FIRST_NEVER", true); showFrontCard(); };
    h.windowKey = "ccsb.starthere";
    ccue.ui.StartHere.show(GameModule.getGameModule().getPlayerWindow(), h);
  }
  /** The starter battles by core's rule (StartHere.starters, v0.167.0): playable against the computer, never a
   *  tournament round, boxes owned (Samurai Battles has one box); G01 and G02 first, then the most even, then the smallest. */
  List<ccue.ui.StartHere.Starter> starters() {
    Set<String> inTournaments = new HashSet<>();
    for (ccue.tournament.Schedule t : ccsbue.ui.Tournaments.schedules()) for (ccue.tournament.Schedule.Round r : t.rounds) inTournaments.add(r.scenario);
    List<ccue.ui.StartHere.Candidate> all = new ArrayList<>();
    for (Map.Entry<String, String> e : Scenarios.all().entrySet()) {
      Scenario sc; try { sc = Scenario.parse(e.getValue()); } catch (RuntimeException ex) { continue; }
      if (!sc.ready() || sc.code.isEmpty()) continue;
      int top = 0, bottom = 0; for (Scenario.UnitDef u : sc.units) if (u.side == Side.TOP) top++; else bottom++;
      double lopsided = top + bottom == 0 ? 1 : Math.abs(top - bottom) / (double) (top + bottom) + Math.abs(sc.cards.getOrDefault(Side.TOP, 0) - sc.cards.getOrDefault(Side.BOTTOM, 0)) / 10.0;
      String label = "<html><b>" + Lobby.esc(I18n.has("scen." + sc.code + ".name") ? I18n.t("scen." + sc.code + ".name") : sc.name) + "</b> · " + I18n.t("ui.first.scenario", sc.banners) + "</html>";
      all.add(new ccue.ui.StartHere.Candidate(sc.code, label, ccue.seat.SeatPlayers.available(), inTournaments.contains(sc.code), true, top + bottom, lopsided));
    }
    return ccue.ui.StartHere.starters(all, Arrays.asList(STARTERS), 3);
  }
  /** After a game starts: a Start here battle against the computer gets its hint window. */
  void firstBattleHints() {
    if (firstCode == null || game == null || !firstCode.equals(game.scenario.code)) { firstCode = null; return; }
    firstCode = null; setPref("ccsbue.FIRST_DONE", true);
    if (!hintsOn() || java.awt.GraphicsEnvironment.isHeadless()) return;
    final Game g0 = game;
    hints = new ccue.ui.StartHere.Hints(GameModule.getGameModule().getPlayerWindow(), I18n::t, () -> hintText(g0), () -> game == g0 && g0.phase() == Game.Phase.OVER,
        () -> { }, () -> setPref("ccsbue.FIRST_NOHINTS", true), null, () -> hints = null);
    hints.start();
  }
  /** The hint for the step in hand, or null when the game is gone. */
  String hintText(Game g0) {
    if (game != g0 || panel == null || !panel.isShowing()) return null;
    if (g0.phase() == Game.Phase.OVER) return I18n.t("ui.first.hint.OVER");
    Decision d = g0.decision();
    if (d == null || d.side == null || !canAct(d.side)) return I18n.t("ui.first.hint.WAIT");
    String k = "ui.first.hint." + d.kind.name();
    String goal = I18n.t("ui.first.goal", g0.scenario.banners);
    return (I18n.has(k) ? I18n.t(k) : I18n.t("ui.first.hint.OTHER")) + "<br><br>" + goal;
  }
  void showFrontCard() {
    checkServerGames();
    if (frontCard != null) holder.remove(frontCard);
    frontCard = ccue.ui.FrontDoor.card(frontSpec(), null);
    holder.add(frontCard, "front");
    if (!Edition.GUEST && !startHereNever() && !firstBattleDone()) ccue.ui.StartHere.goldFrame(frontCard, startHereLabel());   // a new player: Start here framed in gold
    show("front");
    JButton def = ccue.ui.FrontDoor.defaultButton(frontCard);
    if (def != null) SwingUtilities.invokeLater(() -> { JRootPane r = SwingUtilities.getRootPane(def); if (r != null) r.setDefaultButton(def); def.requestFocusInWindow(); });
    if (quickSetup != null && !Edition.GUEST && quickSetup.showAtStart(newInstall)) { newInstall = false; SwingUtilities.invokeLater(this::firstRun); }   // a new install: the first run (the Guest has its welcome instead; Quick setup… stays on its Start Screen)
  }

  // ---------------------------------------------------------------- Quick setup and play levels (core QuickSetupGame; core standards "Play levels are core")
  static ccue.vassal.QuickSetupLink quickSetup;
  /** No settings of this module stored when it opened: the Quick setup comes first. */
  boolean newInstall;
  java.util.function.Consumer<String> saveDoubleClick = m -> { };
  static void savePrefs() { try { GameModule.getGameModule().getPrefs().save(); } catch (IOException ignored) { } }
  CcsbQuickSetup quickSetupGame() {
    GameModule gm = GameModule.getGameModule();
    return new CcsbQuickSetup(() -> quickSetup.stored(),
        () -> { Object v = gm.getPrefs().getValue("ccsbue.START_CHOICE"); return v == null ? "" : v.toString(); },
        v -> gm.getPrefs().setValue("ccsbue.START_CHOICE", v),
        (o, v) -> gm.getPrefs().setValue("ccsbue." + o.name(), v),
        m -> saveDoubleClick.accept(m), Edition.GUEST, ccue.seat.SeatPlayers.available());
  }
  /** The first run, one window at a time (core FirstRun, v0.167.0; the 30 Dec 2026 review: no stack of windows at
   *  first launch): Quick setup, then the Start Screen (behind it already), then Start here for a new player. */
  void firstRun() {
    new ccue.ui.FirstRun()
      .step("setup", next -> { JDialog d = openQuickSetup(); if (d == null) next.run(); else d.addWindowListener(ccue.ui.FirstRun.closed(next)); })
      .step("start", next -> { if (frontCard == null || !frontCard.isShowing()) showFrontCard(); next.run(); })
      .step("startHere", next -> {
        if (startHereNever() || firstBattleDone() || game != null) { next.run(); return; }
        showStartHere();
        if (ccue.ui.StartHere.open != null) ccue.ui.StartHere.open.addWindowListener(ccue.ui.FirstRun.closed(next)); else next.run();
      })
      .run();
  }
  JDialog openQuickSetup() {
    if (quickSetup == null || ccue.ui.OneWindow.front("ccsb.quicksetup")) return null;
    JDialog d = quickSetup.open(GameModule.getGameModule().getPlayerWindow(), quickSetupGame(), I18n::t, aboutPicture(), p -> { savePrefs(); if (frontCard != null && frontCard.isShowing()) showFrontCard(); });
    if (d != null) ccue.ui.OneWindow.track("ccsb.quicksetup", d);
    return d;
  }
  /** New game: the scenario chooser (a fresh game when one is open). */
  void newGame() {
    if (Edition.GUEST) { if (game == null) showStart(); else panelFlash(I18n.t("ui.guest.cannotStart")); return; }
    if (game == null && GameModule.getGameModule().getGameState().isGameStarted()) { showStart(); return; }
    newGameNow = true; GameModule.getGameModule().getGameState().setup(true);
    SwingUtilities.invokeLater(() -> { if (newGameNow && game == null) { newGameNow = false; showStart(); } });
  }
  // ---------------------------------------------------------------- classic games (core standards, "Classic logs import and film")
  /** Tools › Import a game from the classic module…: a log or save of the classic Samurai Battles module played through
   *  this module's rules (ccsbue.legacy.ClassicImport), then opened as a game of this module: logged like any game, so
   *  it can be watched, reported and filmed. Where the classic game broke a rule, its battle log says which. */
  void importClassic() {
    java.awt.Window w = GameModule.getGameModule().getPlayerWindow();
    File from = AutoLog.current != null && AutoLog.current.exists() ? AutoLog.current.getParentFile() : null;
    File f = ccue.ui.FilePicker.openOne(w, I18n.t("ui.classic.title"), from, I18n.t("ui.classic.files"), "vlog", "vsav");
    if (f == null) return;
    Thread t = new Thread(() -> {
      try {
        ccsbue.legacy.ClassicImport.Done d = ccsbue.legacy.ClassicImport.run(f);
        SwingUtilities.invokeLater(() -> openImported(d));
      } catch (ccsbue.legacy.ClassicImport.NotClassic e) {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(w, I18n.t("ui.classic.notClassic"), I18n.t("ui.classic.title"), JOptionPane.INFORMATION_MESSAGE));
      } catch (ccsbue.legacy.ClassicImport.NoScenario e) {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(w, I18n.t("ui.classic.noScenario"), I18n.t("ui.classic.title"), JOptionPane.INFORMATION_MESSAGE));
      } catch (Exception | LinkageError e) {
        e.printStackTrace();
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(w, I18n.t("ui.classic.failed", String.valueOf(e.getMessage())), I18n.t("ui.classic.title"), JOptionPane.WARNING_MESSAGE));
      }
    }, "ccsb-classic-import");
    t.setDaemon(true); t.start();
  }
  /** Opens an imported classic game as a new game here (a game in hand is closed first, as New game does). */
  void openImported(ccsbue.legacy.ClassicImport.Done d) {
    Runnable open = () -> {
      String text = Scenarios.text(d.ref); if (text == null) return;
      scenarioName = d.ref; scenarioText = text; carried.clear(); pendingOptions = null;
      try { game = rebuilt(Scenario.parse(text), d.history); }
      catch (RuntimeException ex) { GameModule.getGameModule().warn(I18n.t("ui.classic.failed", I18n.err(game, ex))); game = null; return; }
      if (panel != null) panel.resetTour();
      showGame();
      sendAndLogEach(state(game.encodedHistory()));
      String ln = logName();
      SwingUtilities.invokeLater(() -> AutoLog.begin(ln, false));
      ccsbue.engine.ClassicReplay.Result r = d.result;
      String msg = I18n.t("ui.classic.done", game.scenario.name, r.turns, r.correctedTurns) + (r.endedEarly ? "\n\n" + I18n.t("ui.classic.endedEarly") : "");
      SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), msg, I18n.t("ui.classic.title"), JOptionPane.INFORMATION_MESSAGE));
    };
    if (game == null && GameModule.getGameModule().getGameState().isGameStarted()) { open.run(); return; }
    importNow = open; GameModule.getGameModule().getGameState().setup(true);
    SwingUtilities.invokeLater(() -> { if (importNow != null && game == null) { Runnable r = importNow; importNow = null; r.run(); } });
  }
  /** Learn: the Tutorial first (its lessons, as CCA UE's), then the How-to-play video, the rules FAQ and the player aids. */
  void learn() {
    Object[] opts = { I18n.t("ui.front.tutorial"), I18n.t("ui.front.video"), I18n.t("ui.front.faq"), I18n.t("ui.panel.playerAids"), I18n.t("ui.module.close") };
    int k = JOptionPane.showOptionDialog(holder, "<html><body style='width:360px'>" + I18n.t("ui.front.learnText") + "</body></html>", I18n.t("ui.front.learn"),
        JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts, opts[0]);
    if (k == 0) showTutorial();
    else if (k == 1) VASSAL.tools.BrowserSupport.openURL(HOW_TO_PLAY_URL);
    else if (k == 2) VASSAL.tools.BrowserSupport.openURL("https://www.commandsandcolors.net/samuraibattles/the-game.html");
    else if (k == 3) PlayerAids.show(GameModule.getGameModule().getPlayerWindow());
  }
  /** The lessons finished on this computer (a hidden preference: the ticks on the course list). */
  static final String LESSONS_DONE = "ccsbue.LESSONS_DONE";
  Set<String> lessonsDone() {
    if (lessonsAsNew != null) return new TreeSet<>(lessonsAsNew);   // Start here as a new player: nothing done yet, this session
    GameModule gm = GameModule.getGameModule();
    if (gm.getPrefs().getOption(LESSONS_DONE) == null) gm.getPrefs().addOption(null, new VASSAL.configure.StringConfigurer(LESSONS_DONE, "", ""));
    Set<String> done = new TreeSet<>();
    Object v = gm.getPrefs().getValue(LESSONS_DONE);
    if (v != null) for (String x : v.toString().split(",")) if (!x.trim().isEmpty()) done.add(x.trim());
    return done;
  }
  void lessonDone(Set<String> done) { if (lessonsAsNew != null) { lessonsAsNew.clear(); lessonsAsNew.addAll(done); return; } lessonsDone(); GameModule.getGameModule().getPrefs().setValue(LESSONS_DONE, String.join(",", done)); savePrefs(); }
  /** The lessons Start here's first two steps name: the first rules lessons and the whole module course. */
  static List<String> courseLessons(String course, int max) {
    List<String> l = new ArrayList<>();
    for (ccue.lesson.Lesson x : ccsbue.engine.LessonGame.library()) if (x.course.equals(course) && l.size() < max) l.add(x.id);
    return l;
  }
  static List<String> rulesLessons() { return courseLessons("rules", 6); }   // up to close combat (Leaders come before battle in the rule book)
  static List<String> moduleLessons() { return courseLessons("module", 99); }
  boolean knowsBoardGame() {
    try { return quickSetup.stored().experience == ccue.setup.Profile.Experience.BOARD_GAME; } catch (RuntimeException e) { return false; }
  }
  /** The Tutorial (as CCA UE's): the module course and the rule book's lessons, in the full module and the Guest alike (a
   *  lesson is no game: nothing is saved or logged). */
  void showTutorial() { showTutorial(null); }
  /** A module-course step's "open:": the Start Screen ("front") or the scenario browser ("browser", or "browser.reset" for
   *  a fresh one), when no game is on (a game is never closed for a lesson). */
  void coachOpen(String what) {
    if (game != null || what == null) return;
    switch (what) {
      case "front": showFront(); break;
      case "browser": if (browser == null || !browser.isShowing()) showStart(); break;
      case "browser.reset": showStart(); break;
      default:
    }
  }
  /** The Tutorial; with lessons (Start here's steps 1 and 2) the first of them not yet done starts at once, and finishing
   *  them brings Start here back with the step ticked. */
  void showTutorial(List<String> startAmong) {
    Set<String> done = lessonsDone();
    ccsbue.ui.LessonWindow.opener = this::coachOpen;
    ccsbue.ui.LessonWindow.showCourses(GameModule.getGameModule().getPlayerWindow(), done, id -> {
      done.add(id); lessonDone(done);
      if (startAmong != null && done.containsAll(startAmong) && startAmong.contains(id) && !startHereNever() && !firstBattleDone()) SwingUtilities.invokeLater(this::showStartHere);
    }, startAmong);
  }
  /** The How-to-play video; until the videos are published, the game's page on commandsandcolors.net. */
  static final String HOW_TO_PLAY_URL = "https://www.commandsandcolors.net/samuraibattles";
  /** After the battle is set out: online, host it in one step; by email, start it and save the first turn. */
  void whereNext(String where) { if (setup != null) setup.whereNext(where); }
  /** The waiting room's list: each player in the game and the seat he has taken. */
  String seatsText() {
    StringBuilder sb = new StringBuilder();
    PlayerRoster pr = roster();
    if (pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
      String c = toChoice(pi.getSide());
      sb.append("• ").append(Lobby.esc(pi.playerName)).append(": ").append(Lobby.esc(ScenarioBrowser.sideText(c, game == null ? null : game.scenario))).append("<br>");
    }
    return sb.length() == 0 ? I18n.t("ui.lobby.nobody") : sb.toString();
  }
  void saveForEmail() { if (setup != null) setup.saveForEmail(); }

  // ---------------------------------------------------------------- UI

  /** A battle is open on the battlefield (for the window names). */
  boolean battleOpen() { return game != null && "game".equals(shownCard); }
  void show(String card) { PreGameBar.card(card);   // the toolbar, Vassal's buttons and the chat on the battlefield only (as CCN UE); Window › Chat greyed elsewhere
    shownCard = card; SwingUtilities.invokeLater(() -> fitWindow(card)); SwingUtilities.invokeLater(ccue.ui.WindowNames::refresh);
    SwingUtilities.invokeLater(ccue.vassal.UeDiscordStatus::changed); ((CardLayout) holder.getLayout()).show(holder, card); holder.revalidate(); holder.repaint(); }

  ScenarioBrowser browser;
  void showStart() {
    if (Edition.GUEST && game != null) { showGuestFront(); return; }   // #20: browsing is for the start page, not over a game
    if (startCard != null) holder.remove(startCard);
    startCard = new JPanel(new GridBagLayout());
    startCard.setBackground(new Color(0x2b2a33));
    ScenarioBrowser[] ref = new ScenarioBrowser[1];
    // beside Start: the same Join and Open as the Start Screen's
    ScenarioBrowser.onJoin = Edition.GUEST ? null : () -> Lobby.showJoin(holder, watch -> { skipVassalSidePrompt(); if (watch) watchNext = true; else seatOffer = true; });
    ScenarioBrowser.onOpen = Edition.GUEST ? null : () -> Lobby.showOpen(holder, AutoLog.folder("x").getParentFile());
    ScenarioBrowser.onNewScenario = Edition.GUEST ? null : text -> ccsbue.ui.ScenarioEditor.open(holder, text, myName(),   // New scenario (core standards scenario.new)
        (code, t) -> { File f = UserScenarios.save(code, t); Scenarios.reload(); SwingUtilities.invokeLater(() -> { if (browser != null && browser.isShowing()) showStart(); }); return f.getPath(); });   // the browser lists it at once
    ScenarioBrowser b = new ScenarioBrowser(Scenarios.all().values(), currentChoice(), takenChoices(), VERSION,
        (code, side) -> {
          claimSide(side);
          // Turn-based (as CCN UE): held on the server, rolled online; without the online dice, by email as before
          boolean tb = ScenarioBrowser.EMAIL.equals(ref[0].where()) && ccue.engine.Fair.serviceAvailable();
          Set<String> opts = new TreeSet<>(ref[0].chosenOptions()); if (tb) opts.add("SECURE_DICE");
          startNew(code, opts);
          if (tb) { server.wanted = true; startGame(); } else whereNext(ref[0].where());
        });
    ref[0] = b; browser = b;
    if (Edition.GUEST) b.browseOnly(this::showGuestFront);   // Browse scenarios (Mark, 14 Nov 2026): read, never start
    GridBagConstraints bc = new GridBagConstraints(); bc.gridy = 0; bc.anchor = GridBagConstraints.WEST; bc.insets = new Insets(8, 10, 0, 10);
    startCard.add(ccue.ui.FrontDoor.backButton(st("start.back"), st("start.backTip"), this::showFront), bc);   // ‹ Start Screen (core standards, "The Start Screen and About")
    GridBagConstraints gc = new GridBagConstraints(); gc.gridy = 1; gc.fill = GridBagConstraints.BOTH; gc.weightx = gc.weighty = 1; gc.insets = new Insets(6, 10, 10, 10);
    Dimension nat = b.getPreferredSize();   // the browser's own size: what its layout needs, at least 960 x 640 (the window fits it, within the screen)
    b.setPreferredSize(new Dimension(Math.max(960, nat.width), Math.max(640, nat.height)));
    startCard.add(b, gc);
    holder.add(startCard, "start");
    show("start");
  }
  /** The card the window shows now. */
  String shownCard;
  /**
   * The window fits the page it shows (core standard "launch fit", as CCN UE's fitWindow; Mark, 9 Dec 2026): the Start
   * Screen and the browser get the room they ask for, no more than the screen's usable area, the window centred on its
   * screen. At launch this is the size; later the window only grows to fit a page, never shrinking what the player made
   * bigger. The battlefield asks for the whole screen (maximised once). Waits until the kept screen layouts are back.
   */
  void fitWindow(String card) {
    if (!ScreenLayoutsCcsb.started) return;   // ScreenLayoutsCcsb calls again once the kept layouts are back
    if ("game".equals(card)) { maximiseOnce(); return; }
    JFrame w = GameModule.getGameModule().getPlayerWindow();
    if (w == null || !w.isShowing() || (w.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0 && launchFitted) return;
    Component page = "start".equals(card) ? startCard : "front".equals(card) ? frontCard : null;
    if (page == null || holder.getWidth() <= 0) return;
    Dimension want = page.getPreferredSize(), now = w.getSize();
    int ww = now.width - holder.getWidth() + want.width, wh = now.height - holder.getHeight() + want.height;
    GraphicsConfiguration gc = w.getGraphicsConfiguration();
    Rectangle scr = gc.getBounds(); Insets si = Toolkit.getDefaultToolkit().getScreenInsets(gc);
    Rectangle use = new Rectangle(scr.x + si.left, scr.y + si.top, scr.width - si.left - si.right, scr.height - si.top - si.bottom);
    ww = Math.min(ww, use.width); wh = Math.min(wh, use.height);
    if (launchFitted) { ww = Math.max(ww, now.width); wh = Math.max(wh, now.height); if (ww == now.width && wh == now.height) return; }
    launchFitted = true;
    if ((w.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0) w.setExtendedState(Frame.NORMAL);
    w.setBounds(use.x + (use.width - ww) / 2, use.y + (use.height - wh) / 2, ww, wh);
    w.validate();
  }
  boolean launchFitted;
  void maximiseOnce() {
    if (windowSized) return;
    windowSized = true;
    JFrame w = GameModule.getGameModule().getPlayerWindow();
    if ((w.getExtendedState() & Frame.MAXIMIZED_BOTH) == 0) w.setExtendedState(w.getExtendedState() | Frame.MAXIMIZED_BOTH);
  }
  boolean windowSized;

  // ---------------------------------------------------------------- sides (VASSAL player roster)

  PlayerRoster roster() { List<PlayerRoster> l = GameModule.getGameModule().getComponentsOf(PlayerRoster.class); return l.isEmpty() ? null : l.get(0); }
  /** Roster sides: "Top" / "Bottom" (an army, or its Overall Commander in team play) and the Field General seats
   *  "Top Left", "Top Center", "Top Right", "Top Left+Right" (and Bottom...), the same strings as the side choices. */
  static String toRoster(String choice) {
    if (choice.startsWith(ScenarioBrowser.TOP) || choice.startsWith(ScenarioBrowser.BOTTOM)) return choice;
    switch (choice) { case ScenarioBrowser.SOLO: return PlayerRoster.SOLO; default: return PlayerRoster.OBSERVER; }
  }
  static String toChoice(String rosterSide) {
    if (rosterSide == null) return null;
    for (String b : new String[] { ROSTER_TOP, ROSTER_BOTTOM }) for (char p : ScenarioBrowser.SEAT_POS.toCharArray()) {
      String c = ScenarioBrowser.seatChoice(b, p); if (rosterSide.equalsIgnoreCase(c)) return c;
    }
    if (rosterSide.equals(PlayerRoster.OBSERVER)) return ScenarioBrowser.OBSERVER;
    return ScenarioBrowser.SOLO;
  }
  String currentChoice() { return toChoice(PlayerRoster.getMySide()); }
  Set<String> takenChoices() {
    Set<String> t = new HashSet<>(); PlayerRoster pr = roster(); if (pr == null) return t;
    String me = GameModule.getUserId();
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (!me.equals(pi.playerId) && pi.getSide() != null) {
      String c = toChoice(pi.getSide()); if (c.startsWith(ScenarioBrowser.TOP) || c.startsWith(ScenarioBrowser.BOTTOM)) t.add(c);
    }
    return t;
  }
  /** Take a side in the player roster (sent to the other players and logged). */
  void claimSide(String choice) {
    PlayerRoster pr = roster(); if (pr == null || choice == null || seatClash != null) return;
    if (choice.equals(currentChoice())) return;
    GameModule gm = GameModule.getGameModule();
    String uid = GameModule.getUserId();
    Object rn = gm.getPrefs().getValue(GameModule.REAL_NAME);
    String name = rn == null ? "Player" : rn.toString();
    Command c = new PlayerRoster.Remove(pr, uid);
    c = c.append(new PlayerRoster.Add(pr, uid, name, toRoster(choice)));
    // the seat record: who took the seat, by name (VASSAL's roster names change as a game is opened)
    Map<String, String> seats = new TreeMap<>(seatNames);
    String was = PlayerRoster.getMySide(); if (was != null && name.equals(seats.get(was))) seats.remove(was);
    if (!ScenarioBrowser.OBSERVER.equals(choice) && !ScenarioBrowser.SOLO.equals(choice)) seats.put(toRoster(choice), name);
    if (!seats.equals(seatNames)) c = c.append(new SeatsCmd(seats));
    c.execute();
    sendAndLogEach(c);
    recordSeats();   // results recording: the side taken
  }
  /** Players at the table: the game's, or before the start the set-out options' (PLAYERS:n, Epic only), so that joiners
   *  can take a Field General's seat before the start (#20 pilot: seats were Top/Bottom only until Start). */
  int tablePlayers() {
    if (game == null) return 2;
    if (game.historySize() > 0 || pendingOptions == null || !game.board.isEpic()) return Seats.players(game);
    for (String o : pendingOptions) if (o.startsWith("PLAYERS:")) try { int n = Integer.parseInt(o.substring(8)); if (n == 4 || n == 6 || n == 8) return n; } catch (NumberFormatException e) { }
    return 2;
  }
  @Override public void changeSide() {
    if (seatClash != null) { clashNote(!Lobby.others().isEmpty()); return; }
    Set<String> taken = takenChoices(); String cur = currentChoice();
    List<String> opts = new ArrayList<>();
    String posns = Seats.positions(tablePlayers());
    for (String b : new String[] { ScenarioBrowser.TOP, ScenarioBrowser.BOTTOM }) for (char p : posns.toCharArray()) { String o = ScenarioBrowser.seatChoice(b, p); if (!taken.contains(o)) opts.add(o); }
    for (String o : new String[] { ScenarioBrowser.SOLO, ScenarioBrowser.OBSERVER }) opts.add(o);
    List<String> labels = new ArrayList<>();
    for (String o : opts) labels.add(ScenarioBrowser.sideText(o, game == null ? null : game.scenario));
    String initial = labels.get(cur != null && opts.contains(cur) ? opts.indexOf(cur) : 0);
    Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.playAs"), I18n.t("ui.panel.changeSide"), JOptionPane.QUESTION_MESSAGE, null, labels.toArray(), initial);
    if (pick == null) return;
    Runnable left = hidden.leaving(); claimSide(opts.get(labels.indexOf(pick.toString()))); left.run();   // hidden hands: the seat left is free for another player
    if (panel != null) { Side m = mySide(); panel.board().setFlipped(m == Side.TOP); panel.refresh(); }
  }
  @Override public boolean isHotSeat() { return mySide() == null && !observer(); }
  @Override public boolean isObserver() { return observer(); }
  // ---------------------------------------------------------------- Record video (FilmRecorder, GameFilm)
  private FilmRecorder filmRec; private Game filmRecGame;
  @Override public FilmRecorder recorder() {
    if (game == null || game.historySize() == 0 || scenarioName == null) return null;
    if (filmRecGame != game) {   // once per game object (a new one after an undo or a reload): the note file is the same
      File f = FilmRecorder.fileFor(AutoLog.folder(logName()), scenarioName, game.encodedHistory().subList(0, 1));
      if (filmRec == null || !filmRec.fileEquals(f)) filmRec = new FilmRecorder(f);
      filmRecGame = game;
    }
    return filmRec;
  }
  private Process filming;
  @Override public boolean canMakeVideo() { return GameFilm.available(); }
  /** Record video's Make the video: the recorded stretches of the game in hand. */
  @Override public void makeVideo() {
    FilmRecorder fr = recorder(); if (fr == null || game == null) return;
    final int size = game.historySize(); final String spec = fr.spec(size);
    try {
      File tmp = File.createTempFile("ccsbue-film", ".game");
      java.nio.file.Files.write(tmp.toPath(), (P_STATE + scenarioName + "\t" + String.join("\u0001", game.encodedHistory())).getBytes(java.nio.charset.StandardCharsets.UTF_8));
      film(tmp, spec, fr.steps(size), logName(), true);
    } catch (IOException e) { JOptionPane.showMessageDialog(panel, I18n.t("ui.film.failed", e.getMessage())); }
  }
  /** Make a video from a game log (Tools menu, More…): any CCSB UE .vlog or .vsav, the whole game. */
  @Override public void videoFromLog() {
    if (!GameFilm.available()) { JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.film.noFfmpeg"), I18n.t("ui.film.title"), JOptionPane.INFORMATION_MESSAGE); return; }
    File from = AutoLog.current != null && AutoLog.current.exists() ? AutoLog.current.getParentFile() : AutoLog.folder("x").getParentFile();   // the game in hand's log (Mark, 12 Nov 2026)
    File f = ccue.ui.FilePicker.openOne(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.film.fromLog"), from, I18n.t("ui.film.logFiles"), "vlog", "vsav");   // core FilePicker: the Mac's own panel on a Mac
    if (f == null) return;
    String name = (f.getParentFile() == null ? "" : f.getParentFile().getName() + " ") + f.getName().replaceAll("\\.(vlog|vsav)$", "");
    film(f, "", 0, name, false);
  }
  /** Runs GameFilm in a JVM of its own (the game stays responsive; art and scenarios from this module's file), with a
   *  progress window and a Stop button; the video goes to <logs>/<scenario>/Videos. */
  void film(File gameFile, String spec, int steps, String name, boolean deleteAfter) {
    java.awt.Component owner = panel != null && panel.isShowing() ? panel : GameModule.getGameModule().getPlayerWindow();
    if (filming != null && filming.isAlive()) { JOptionPane.showMessageDialog(owner, I18n.t("ui.film.busy"), I18n.t("ui.film.title"), JOptionPane.INFORMATION_MESSAGE); return; }
    File dir = new File(AutoLog.folder(name.replaceAll(" Game \\d+$", "")), "Videos"); dir.mkdirs();
    File base = new File(dir, name.replaceAll("[\\\\/:*?\"<>|]", "-") + " " + new java.text.SimpleDateFormat("yyyy-MM-dd HH.mm").format(new java.util.Date()));
    String vmod = GameModule.getGameModule().getDataArchive().getName();
    List<String> cmd = new ArrayList<>(Arrays.asList(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath(),
        "-Xmx2500m", "-Djava.awt.headless=true", "-Dccsbue.vmod=" + vmod, "-Dsegments=" + spec,
        "-cp", System.getProperty("java.class.path") + File.pathSeparator + vmod, "ccsbue.ui.GameFilm", gameFile.getPath(), base.getPath()));
    // core v0.100.0 FilmProgress: "Making Video for Vassal: <battle>", the caption above the bar, Stop beside it
    final Process[] running = { null };
    ccue.film.FilmProgress fp = new ccue.film.FilmProgress(SwingUtilities.getWindowAncestor(owner), name, (k, x) -> I18n.has(k) ? I18n.t(k, x) : null,
        () -> { if (running[0] != null) running[0].destroy(); });
    fp.window().getRootPane().putClientProperty("ccsbue.keep", true);
    fp.show();
    Thread t = new Thread(() -> {
      String video = null, error = null;
      try {
        filming = new ProcessBuilder(cmd).redirectErrorStream(true).start(); running[0] = filming;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(filming.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
          String l;
          while ((l = r.readLine()) != null) {
            if (fp.feed(l)) continue;   // PROGRESS, STAGE, TURN: the progress window's
            if (l.startsWith("VIDEO ")) video = l.substring(6).replaceAll(" \\d+ s$", "");
            else if (l.startsWith("ERROR ")) error = l.substring(6);
            else if (l.contains("Exception") && error == null) error = l;
          }
        }
        filming.waitFor();
      } catch (Exception e) { error = String.valueOf(e.getMessage()); }
      finally { if (deleteAfter) gameFile.delete(); }
      final String v = video, err = error;
      fp.close();
      SwingUtilities.invokeLater(() -> {
        if (v == null) { if (err != null) JOptionPane.showMessageDialog(owner, I18n.t("ui.film.failed", err), I18n.t("ui.film.title"), JOptionPane.WARNING_MESSAGE); return; }
        File vf = new File(v);
        Object[] opts = { I18n.t("ui.film.show"), I18n.t("ui.bug.close") };
        int ch = JOptionPane.showOptionDialog(owner, I18n.t("ui.film.done", vf.getName()), I18n.t("ui.film.title"),
            JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, opts, opts[0]);
        if (ch == 0) try { java.awt.Desktop.getDesktop().open(vf.getParentFile()); } catch (Exception ex) { /* the path is in the message */ }
      });
    }, "CCSBUE video"); t.setDaemon(true); t.start();
  }

  // ---------------------------------------------------------------- Report a game (core ReportDialog; ccsbue.ui.GameReport)
  /** Report a game: the open game, one log, several logs of one game joined in play order, or a match. */
  void showReportDialog(ccue.ui.ReportDialog.Source pre) {
    ccue.ui.Coach.signal("report.open");   // the module tutorial
    if (ccue.ui.OneWindow.front("ccsb.report")) return;   // a report is being made: its window comes to the front
    ccue.ui.ReportDialog.Spec s = new ccue.ui.ReportDialog.Spec();
    s.t = (k, x) -> I18n.has(k) ? I18n.t(k, x) : null;
    s.openGame = game == null ? null : logName();
    s.folder = AutoLog.current != null && AutoLog.current.getParentFile() != null ? AutoLog.current.getParentFile() : AutoLog.folder("x").getParentFile();
    s.videoOffered = true;   // without ffmpeg the report is made and the video left out (said in the result)
    s.source = pre != null ? pre : game != null ? ccue.ui.ReportDialog.Source.OPEN : ccue.ui.ReportDialog.Source.ONE;
    s.make = this::makeReport;
    ccue.ui.ReportDialog.show(GameModule.getGameModule().getPlayerWindow(), s);
  }
  void makeReport(ccue.ui.ReportDialog.Request r) {
    String level = r.level.name().toLowerCase(Locale.ROOT);
    try {
      switch (r.source) {
        case OPEN: {
          if (game == null) return;
          File tmp = File.createTempFile("ccsbue-report", ".game");
          java.nio.file.Files.write(tmp.toPath(), (P_STATE + scenarioName + "\t" + String.join("\u0001", game.encodedHistory())).getBytes(java.nio.charset.StandardCharsets.UTF_8));
          runReport(tmp, AutoLog.current, logName(), level, r.video, null, "TOP=" + playerName(Side.TOP) + "|BOTTOM=" + playerName(Side.BOTTOM), null, true); return;
        }
        case MATCH: case ONE: {
          File f = r.game.toFile(); File ret = r.source == ccue.ui.ReportDialog.Source.MATCH && r.returnGame != null ? r.returnGame.toFile() : null;
          runReport(f, f, f.getName().replaceAll("\\.(vlog|vsav)$", ""), level, r.video, ret, null, null, false); return;
        }
        case CHAIN: {
          File first = r.logs.get(0).toFile();
          String base = first.getName().replaceAll("\\.(vlog|vsav)$", "") + " " + I18n.t("ui.greport.joinedName");
          if (r.saveJoined) {   // the joined log beside the first, to replay the whole game in one file
            File j = new File(first.getAbsoluteFile().getParentFile(), base + ".vlog");
            for (int n = 2; j.exists(); n++) j = new File(first.getAbsoluteFile().getParentFile(), base + " (" + n + ").vlog");
            java.nio.file.Files.copy(r.game, j.toPath());
            runReport(j, j, j.getName().replaceAll("\\.vlog$", ""), level, r.video, null, null, null, false);
          } else runReport(r.game.toFile(), r.game.toFile(), base, level, r.video, null, null, first.getAbsoluteFile().getParentFile(), false);
          return;
        }
      }
    } catch (IOException e) { JOptionPane.showMessageDialog(GameModule.getGameModule().getPlayerWindow(), I18n.t("ui.greport.failed", e.getMessage())); }
  }
  /** GameReport in a JVM of its own, with a progress window and a Stop button; the report set goes to a folder of its own
   *  under the log's folder ("Reports"), its text onto the clipboard. */
  void runReport(File gameFile, File log, String name, String level, boolean video, File ret, String players, File into, boolean deleteAfter) {
    java.awt.Component owner = panel != null && panel.isShowing() ? panel : GameModule.getGameModule().getPlayerWindow();
    if (filming != null && filming.isAlive()) { JOptionPane.showMessageDialog(owner, I18n.t("ui.greport.busy"), I18n.t("ui.greport.title"), JOptionPane.INFORMATION_MESSAGE); if (deleteAfter) gameFile.delete(); return; }
    File logDir = into != null ? into : log != null && log.getAbsoluteFile().getParentFile() != null ? log.getAbsoluteFile().getParentFile() : AutoLog.folder(name.replaceAll(" Game \\d+$", ""));
    String stamp = new java.text.SimpleDateFormat("yyyy-MM-dd HH.mm").format(new java.util.Date());
    File dir = new File(new File(logDir, "Reports"), (name + " " + level + " " + stamp).replaceAll("[\\\\/:*?\"<>|]", "-"));
    String vmod = GameModule.getGameModule().getDataArchive().getName();
    List<String> cmd = new ArrayList<>(Arrays.asList(new File(new File(System.getProperty("java.home"), "bin"), "java").getPath(),
        "-Xmx2500m", "-Djava.awt.headless=true", "-Dccsbue.vmod=" + vmod, "-Dreport=" + level, "-Dvideo=" + (video && GameFilm.available() ? "full" : "none"), "-Dversion=" + VERSION));
    if (players != null) cmd.add("-Dplayers=" + players);
    if (log != null && log.isFile()) cmd.add("-Dvlog=" + log.getPath());
    if (ret != null) cmd.add("-Dreturn=" + ret.getPath());
    cmd.addAll(Arrays.asList("-cp", System.getProperty("java.class.path") + File.pathSeparator + vmod, "ccsbue.ui.GameReport", gameFile.getPath(), dir.getPath()));
    JProgressBar bar = new JProgressBar(0, 1); bar.setStringPainted(true); bar.setIndeterminate(true);
    JButton stop = new ccue.ui.ReadableButton(I18n.t("ui.film.cancel"));
    JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(owner), I18n.t("ui.greport.title"), java.awt.Dialog.ModalityType.MODELESS);
    ccue.ui.OneWindow.track("ccsb.report", dlg); dlg.getRootPane().putClientProperty("ccsbue.keep", true);
    JPanel pp = new JPanel(new BorderLayout(8, 8)); pp.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    bar.setPreferredSize(new Dimension(360, 24)); pp.add(bar, BorderLayout.CENTER); pp.add(stop, BorderLayout.EAST);
    JLabel where = new JLabel("<html><div style='width:420px'>" + I18n.t("ui.greport.where", dir.getPath()).replace("&", "&amp;").replace("<", "&lt;") + "</div></html>");
    where.setFont(where.getFont().deriveFont(11.5f)); pp.add(where, BorderLayout.SOUTH);
    dlg.setContentPane(pp); dlg.pack(); dlg.setLocationRelativeTo(owner); dlg.setVisible(true);
    boolean noFfmpeg = video && !GameFilm.available();
    Thread t = new Thread(() -> {
      String folder = null, error = null, report = null, page = null, vid = null;
      try {
        filming = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        stop.addActionListener(e -> filming.destroy());
        try (BufferedReader r = new BufferedReader(new InputStreamReader(filming.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
          String l;
          while ((l = r.readLine()) != null) {
            if (l.startsWith("PROGRESS ") || l.startsWith("VPROGRESS ")) { String[] p = l.split(" "); int d = Integer.parseInt(p[1]), n = Integer.parseInt(p[2]); String key = l.startsWith("V") ? "ui.greport.makingVideo" : "ui.greport.making";
              SwingUtilities.invokeLater(() -> { bar.setIndeterminate(false); bar.setMaximum(Math.max(1, n)); bar.setValue(d); bar.setString(I18n.t(key, d, n)); }); }
            else if (l.startsWith("FOLDER ")) folder = l.substring(7);
            else if (l.startsWith("REPORT ")) report = l.substring(7);
            else if (l.startsWith("PAGE ")) page = l.substring(5);
            else if (l.startsWith("VIDEO ")) vid = l.substring(6);
            else if (l.startsWith("ERROR ")) error = l.substring(6);
            else if (l.contains("Exception") && error == null) error = l;
          }
        }
        filming.waitFor();
      } catch (Exception e) { error = String.valueOf(e.getMessage()); }
      finally { if (deleteAfter) gameFile.delete(); }
      final String fo = folder, err = error, rep = report, pg = page;
      SwingUtilities.invokeLater(() -> {
        dlg.dispose();
        if (fo == null || rep == null) { if (err != null) JOptionPane.showMessageDialog(owner, I18n.t("ui.greport.failed", err), I18n.t("ui.greport.title"), JOptionPane.WARNING_MESSAGE); return; }
        String msg = I18n.t("ui.greport.done", new File(fo).getName());
        try {
          String text = new String(java.nio.file.Files.readAllBytes(new File(rep).toPath()), java.nio.charset.StandardCharsets.UTF_8);
          java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(text), null);
          msg += "\n" + I18n.t("ui.greport.copied");
        } catch (Exception | Error ignored) { }
        if (noFfmpeg) msg += "\n" + I18n.t("ui.film.noFfmpeg");
        Object[] opts = { I18n.t("ui.greport.openPage"), I18n.t("ui.greport.open"), I18n.t("ui.greport.close") };
        int ch = JOptionPane.showOptionDialog(owner, msg, I18n.t("ui.greport.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, opts, opts[0]);
        try { if (ch == 0 && pg != null) java.awt.Desktop.getDesktop().open(new File(pg)); else if (ch == 1) java.awt.Desktop.getDesktop().open(new File(fo)); } catch (Exception ex) { /* the path is in the message */ }
      });
    }, "CCSBUE report"); t.setDaemon(true); t.start();
  }

  // ---------------------------------------------------------------- Discord status (core UeDiscordStatus, as CCN UE and CCA UE)
  /** The Discord asset key of this module's box art in the shared "Vassal" Discord application (Mark uploads it as "ccsb"). */
  static final String DISCORD_ASSET = "ccsb";
  /** "Playing Vassal", then "C&C Samurai Battles · Nagashino (1575)" and "vs Varrobot · Turn 6 · Oda 3 – 2 Takeda" (the battle
   *  and score from the level "The game and the battle" up; the other players' names only at "Everything"), set in the
   *  module's Preferences tab. */
  void startDiscord() {
    ccue.vassal.UeDiscordStatus.Config c = new ccue.vassal.UeDiscordStatus.Config();
    c.name = "C&C Samurai Battles";
    c.discordAsset = DISCORD_ASSET;
    c.libraryProject = null;
    c.moduleUrl = ccue.vassal.UeDiscordStatus.releasesPage("ccsb");   // Get the module: the Guest's releases page
    c.prefsTab = SYSTEM_TAB;
    c.strings = I18n::t;
    c.game = new ccue.vassal.UeDiscordStatus.Game() {
      boolean inBattle() { return game != null && panel != null && panel.isShowing(); }
      @Override public String scenario() {
        if (!inBattle()) return null;
        Scenario sc = game.scenario;
        String name = sc == null || sc.name == null || sc.name.isEmpty() ? scenarioName : sc.name;
        String date = sc == null || sc.date == null ? "" : sc.date.trim();
        return name == null ? null : !date.isEmpty() && !name.contains(date) ? name + " (" + date + ")" : name;
      }
      @Override public String progress() {
        if (!inBattle()) return null;
        Game g = game;
        return I18n.t("ui.discord.turn", g.turnLabel()) + " · " + I18n.t("ui.discord.score", I18n.side(g, Side.TOP), g.banners(Side.TOP), g.banners(Side.BOTTOM), I18n.side(g, Side.BOTTOM));
      }
      @Override public String bot() { return inBattle() && ccue.seat.SeatPlayers.choice(game.options()) != null ? "Varrobot" : null; }
      @Override public boolean reviewing() { return replayingLog(); }
    };
    ccue.vassal.UeDiscordStatus.start(c);
  }

  @Override public void openDiceAudit(String g) { VASSAL.tools.BrowserSupport.openURL(DiceService.auditUrl(g)); }
  @Override public String sideLabel() { String c = currentChoice(); return ScenarioBrowser.sideText(c == null ? ScenarioBrowser.SOLO : c, game == null ? null : game.scenario); }

  void showGame() {
    if (battleNotesAction != null) battleNotesAction.setEnabled(game != null);
    if (game == null) return;
    if (panel == null) { panel = new GamePanel(this); holder.add(panel, "game"); installPointer(); }
    Side mine = mySide();
    panel.board().setFlipped(mine == Side.TOP);
    panel.refresh();
    show("game");
    maximiseOnce();
    if (firstCode != null) SwingUtilities.invokeLater(this::firstBattleHints);   // a Start here battle: its hint window from the first move, before any action (review, 30 Dec 2026)
  }

  // ---------------------------------------------------------------- Controller

  @Override public Game game() { return game; }
  /** Hidden hands: this computer's seat, key and own cards (HiddenPlay). */
  final HiddenPlay hidden = new HiddenPlay(HiddenPlay.of(this));
  @Override public void beforeRefresh() { if (game != null && game.hiddenHands()) hidden.attach(game, mySide()); }

  /** The engine side this client plays, or null for solo/hot-seat (both) or observer. */
  Side mySide() {
    return sideOfRoster(PlayerRoster.getMySide());
  }
  static Side sideOfRoster(String s) {
    String c = toChoice(s);
    if (c == null) return null;
    if (c.startsWith(ROSTER_TOP)) return Side.TOP;
    if (c.startsWith(ROSTER_BOTTOM)) return Side.BOTTOM;
    return null;
  }

  // ---------------------------------------------------------------- Epic team play (Seats)
  /** The name shown in games (seats, logs, rooms): the Quick setup's "Name to show in games", else VASSAL's name (never changed). */
  String myName() {
    String n = quickSetup == null ? "" : quickSetup.displayName();
    if (n != null && !n.isEmpty()) return n;
    Object rn = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME); return rn == null ? "Player" : rn.toString();
  }
  /** The position a roster player sits in now: his roster seat, or the seat he has taken (hot seat). */
  char sittingIn(Side s, String name, String rosterSide) {
    String hot = game == null ? null : game.hotSeats().get(s.name() + "|" + name);
    return hot != null ? hot.charAt(0) : ScenarioBrowser.seatOf(toChoice(rosterSide));
  }
  /** Positions at a side's table with nobody sitting in them. */
  String emptyPositions(Side s) {
    int n = Seats.players(game); StringBuilder e = new StringBuilder();
    Set<Character> sat = new HashSet<>();
    PlayerRoster pr = roster();
    if (pr != null) for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (sideOfRoster(pi.getSide()) == s) sat.add(sittingIn(s, pi.playerName, pi.getSide()));
    if (mySide() == s) sat.add(position(s));
    for (char p : Seats.positions(n).toCharArray()) if (!sat.contains(p)) e.append(p);
    return e.toString();
  }
  @Override public char position(Side s) {
    if (game == null || observer()) return 0;
    Side m = mySide();
    if (m == null) return 'O';
    if (m != s) return 0;
    return sittingIn(s, myName(), PlayerRoster.getMySide());
  }
  @Override public String seats(Side s) {
    if (game == null || !canAct(s)) return "";
    int n = Seats.players(game);
    if (n <= 2 || mySide() == null) return Seats.ALL;
    return Seats.effective(n, position(s), emptyPositions(s));
  }
  @Override public void seats() { hotSeat(); }
  /** More... > Seats (as CCN UE 0.1.55): take an empty seat at your army's table, or go back to your own (logged for everyone). */
  void hotSeat() {
    Side m = mySide();
    if (game == null || m == null || Seats.players(game) <= 2) { panelFlash(I18n.t("ui.module.seatsTeamOnly")); return; }
    char own = ScenarioBrowser.seatOf(toChoice(PlayerRoster.getMySide())), now = position(m);
    List<Character> opts = new ArrayList<>(); List<String> labels = new ArrayList<>();
    if (now != own) { opts.add(own); labels.add(I18n.t("ui.module.seatBack", I18n.t("ui.seat." + own))); }
    for (char p : emptyPositions(m).toCharArray()) if (p != own) { opts.add(p); labels.add(I18n.t("ui.seat." + p)); }
    if (opts.isEmpty()) { panelFlash(I18n.t("ui.module.seatsNone")); return; }
    Object pick = JOptionPane.showInputDialog(holder, I18n.t("ui.module.seatsAsk", I18n.t("ui.seat." + now)), I18n.t("ui.module.seats"), JOptionPane.QUESTION_MESSAGE, null, labels.toArray(), labels.get(0));
    if (pick == null) return;
    char to = opts.get(labels.indexOf(pick.toString()));
    try { act(new Action(Action.Type.NOTE, "SEAT", m.name(), myName(), String.valueOf(own), String.valueOf(to))); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
  }
  /** Secure dice in team play: one client a side answers roll requests and publishes the chain commitment — the
   *  Overall Commander's, else the first Field General present (Center, Left, Right, Left and Right). */
  boolean amResponder() {
    Side m = mySide(); if (m == null) return false;
    PlayerRoster pr = roster(); if (pr == null) return true;
    String best = null; int bestRank = 99;
    for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (sideOfRoster(pi.getSide()) == m) {
      int rank = "OCLRF".indexOf(ScenarioBrowser.seatOf(toChoice(pi.getSide())));
      if (rank < bestRank || (rank == bestRank && pi.playerId.compareTo(best) < 0)) { bestRank = rank; best = pi.playerId; }
    }
    return best == null || best.equals(GameModule.getUserId());
  }
  static String rosterName(Side s) { return s == Side.TOP ? ROSTER_TOP : ROSTER_BOTTOM; }
  boolean observer() {
    String s = PlayerRoster.getMySide();
    return s != null && mySide() == null && !s.toLowerCase(Locale.ROOT).startsWith("solo") && !s.toLowerCase(Locale.ROOT).startsWith("referee") && !s.toLowerCase(Locale.ROOT).startsWith("moderator");
  }

  @Override public boolean canAct(Side s) {
    if (game == null || s == null || observer() || seatClash != null) return false;
    Side m = mySide();
    return m == null || m == s;
  }
  @Override public Side viewSide() {
    Side m = mySide();
    if (m != null) return m;
    Decision d = game.decision();
    return d != null && d.side != null ? d.side : game.active();
  }
  /** The game's key (CCN's standard, Mark 16 Nov 2026): six hex digits of SHA-256 of its first action (the opening deal
   *  with its options and seed), the same on every player's computer, in its log's name. "" before the start. */
  static String gameKey(Game g) {
    String first = g == null ? "" : g.firstStep();
    if (first.isEmpty()) return "";
    try {
      byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(first.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder h = new StringBuilder(); for (int i = 0; i < 3; i++) h.append(String.format("%02x", d[i]));
      return h.toString();
    } catch (java.security.NoSuchAlgorithmException e) { return ""; }
  }
  /** A side's player as the log's name gives it: the computer as Varrobot, else the player who took the side, or "Open". */
  String logPlayer(Side s) {
    if (game == null) return "Open";
    ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(game.options());
    if (c != null && s.name().equals(c.side)) return "Varrobot";
    String n = playerName(s);
    return n == null || n.trim().isEmpty() ? "Open" : n;
  }
  @Override public String playerName(Side s) {
    String any = null;
    for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
      for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) {
        if (rosterName(s).equalsIgnoreCase(pi.getSide())) return pi.playerName;
        if (any == null && sideOfRoster(pi.getSide()) == s) any = pi.playerName;
      }
    return any;
  }

  @Override public void act(Action a) {
    // by email: the moves since the last visit are still being played back (ServerPlay.playBack goes through receive, not
    // here); an action now would land on a partly replayed game and be lost in the resync (Neptune's two-copy test, 31 Dec 2026)
    if (server.playingBack()) { panelFlash(I18n.t("ui.server.playBackWait")); return; }
    showAll();   // never on a position missing a step already received
    Decision d = game.decision();
    boolean concede = a.type == Action.Type.CONCEDE && canAct(Side.valueOf(a.arg(0))) && canSeeHand(Side.valueOf(a.arg(0)));
    boolean note = a.type == Action.Type.NOTE && a.args.size() > 1 && canAct(Side.valueOf(a.arg(1))) && (!"VISIT".equals(a.arg(0)) || canSeeHand(Side.valueOf(a.arg(1))));
    if (a.type != Action.Type.OVERRIDE && !concede && !note && (d == null || !canActOn(d))) throw new IllegalArgumentException(I18n.t("ui.module.notYourDecision"));
    if (!rollPending.isEmpty() || !awaitingCommit.isEmpty() || serviceBusy) { panelFlash(I18n.t("ui.module.secureWaiting")); return; }
    if (game.hiddenHands()) {   // hidden hands: checked as this computer sees it (own cards named shown); a roll, a draw or a reshuffle goes to the service
      hidden.attach(game, mySide());
      Game r = Game.replayHidden(game.scenario, game.encodedHistory(), hidden::opener, k -> hidden.opener('D', k), mySide(), false); Action t = Action.decode(a.core()); HiddenHands.prepare(r, t);
      boolean rolls;
      try { r.applyRecorded(t); rolls = t.random(); }   // (throws if not legal)
      catch (HiddenHands.NeedDeal | HiddenHands.NeedBack n) { rolls = true; }
      catch (HiddenHands.NeedReveal n) { rolls = t.random(); }
      if (rolls) serviceRoll(Action.decode(a.core()), null); else actLocal(a);
      return;
    }
    // a game with secure dice from the UE dice service (email and offline play): the service makes the seed
    if (game.diceGame() != null && needsRandom(a)) {
      Game copy = game.again(); copy.applyRecorded(Action.decode(a.core()));   // legal? (throws if not)
      serviceRoll(Action.decode(a.core()), null); return;
    }
    // online against a connected opponent: an action that rolls or draws is agreed with the opponent's client
    if (securePlay() && needsRandom(a)) {
      Game copy = game.again(); copy.applyRecorded(Action.decode(a.core()));
      requestRoll(Action.decode(a.core())); return;
    }
    actLocal(a);
  }
  /** Waiting for the dice service. */
  boolean serviceBusy;
  /** The highest dice-service number this client has been given (numbers used by undone actions stay used). */
  int serviceHigh;
  /** Ask the dice service for this action's seed (in the background), then apply it as usual. start: the options of a
   *  game being started (the opening deal), or null. If the service cannot be reached, the player may roll here instead. */
  void serviceRoll(Action x, Set<String> start) {
    String gid = start != null ? null : game.diceGame();
    if (start != null) for (String o : start) if (o.startsWith("DICE:")) gid = o.substring(5);
    final String g = gid; final int seq = start != null ? 1 : Math.max(game.nextServiceSeq(), serviceHigh + 1); final String hash = Fair.actionHash(x.core());
    serviceBusy = true; panelFlash(I18n.t("ui.module.serviceWaiting"));
    new Thread(() -> {
      DiceService.Roll r = null; Exception err = null;
      for (int attempt = 0; attempt < 2 && r == null; attempt++) {   // a network failure is tried once more
        try { r = DiceService.roll(g, seq, hash); err = null; }
        catch (DiceService.Refused e) { err = e; break; }
        catch (Exception e) { err = e; }
      }
      final DiceService.Roll res = r; final Exception fail = err;
      SwingUtilities.invokeLater(() -> {
        serviceBusy = false;
        if (res != null) {
          serviceHigh = Math.max(serviceHigh, res.n);
          x.withSeed('S', res.seed, res.n + ":" + res.sig);
          try { if (start != null) startWith(x); else actLocal(x); return; }
          catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); return; }
        }
        // capacity limits and network trouble: the player may roll here (unsecured); a refused number is a fault to report
        boolean fault = fail instanceof DiceService.Refused && !((DiceService.Refused) fail).capacity() && ((DiceService.Refused) fail).status == 409;
        String why = fail == null ? "" : (fail instanceof DiceService.Refused ? ((DiceService.Refused) fail).status + ": " : "") + fail.getMessage();
        // banned (core v0.95.0): said plainly once in the chat, and rolled here, marked not secured; no question
        int ok = ccue.vassal.FairPlaySignIn.refused(fail, holder, I18n::t, null) ? JOptionPane.YES_OPTION : JOptionPane.showConfirmDialog(holder, I18n.t(fault ? "ui.module.serviceRefused" : "ui.module.serviceDown", why), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION, fault ? JOptionPane.WARNING_MESSAGE : JOptionPane.QUESTION_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) return;
        Action local = Action.decode(x.core());
        try { if (start != null) startWith(local); else actLocal(local); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
      });
    }, "ccsbue-dice").start();
  }
  /** A game between two players begun with sign-in required (FairPlaySignIn.OPTION; Mark, 31 Dec 2026: "make it
   *  mandatory", solo aside): nobody acts in it without signing in with Discord; the action is made once they have. */
  private boolean signInFirst(Action a) {
    if (game == null || !game.option(ccue.vassal.FairPlaySignIn.OPTION) || mySide() == null || a.type == Action.Type.CONCEDE || a.type == Action.Type.NOTE
        || ccue.vassal.AccountIdentity.get().signedIn()) return false;
    SwingUtilities.invokeLater(() -> ccue.vassal.FairPlaySignIn.gate(holder, I18n::t, () -> { try { actLocal(a); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }, null));
    return true;
  }

  /** Apply here and send to everyone (randomness, if any, made by this client: unsecured). */
  void actLocal(Action a) {
    if (signInFirst(a)) return;
    Decision d = game.decision();
    if (game.hiddenHands()) {   // hidden hands: own cards named are shown; what the service must do first is asked, then the action is made again
      hidden.attach(game, mySide());
      HiddenHands.prepare(game, a);
      try { game.applyRecorded(a); }
      catch (HiddenHands.Need n) { hidden.resolve(game, game.hiddenGame(), a, n, () -> { try { actLocal(a); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); } }, ex -> panelFlash(I18n.t("ui.hidden.serviceDown", String.valueOf(ex.getMessage())))); return; }
    } else
    game.apply(a);   // throws if illegal; on success a carries its recorded dice and draws
    madeHere.add(a.encode());
    timelineAction(true); timesNow(false);
    if (a.type == Action.Type.NOTE && "SEAT".equals(a.arg(0))) recordSeats();   // a hot seat taken or left
    GameModule.getGameModule().sendAndLog(new ActionCmd(d == null || d.side == null ? "" : d.side.name(), a.encode()));
    server.sent(d == null || d.side == null ? "" : d.side.name());   // a turn-based game: the server gets it too
    recordPrint(); sendCheck();
    AutoLog.flushSoon(); SwingUtilities.invokeLater(ccue.vassal.UeDiscordStatus::changed);
    TestReports.acted(this);   // played here: its report is offered at its close or after a crash (Mark, 6 Dec 2026)
    if (panel != null) { if (SwingUtilities.isEventDispatchThread()) panel.refresh(); else SwingUtilities.invokeLater(panel::refresh); }
  }

  boolean opponentPresent() {
    Side m = mySide();
    if (m == null || GameModule.getGameModule().getServer() == null || !GameModule.getGameModule().getServer().isConnected()) return false;
    for (PlayerRoster pr : GameModule.getGameModule().getComponentsOf(PlayerRoster.class))
      for (PlayerRoster.PlayerInfo pi : pr.getPlayers()) if (sideOfRoster(pi.getSide()) == m.other()) return true;
    return false;
  }

  private String undoSeenAt, undoSeen;
  /** #30: Undo is greyed at a seat that did not take the last step, the hover saying whose it was (worked out once per step). */
  @Override public String undoHint() {
    if (game == null || observer() || mySide() == null || game.historySize() <= 1) return null;   // solo and hot-seat: always this player's
    String key = game.historySize() + "|" + PlayerRoster.getMySide() + "|" + seats(mySide());
    if (key.equals(undoSeenAt)) return undoSeen;
    List<String> h = game.encodedHistory();
    Decision bd = game.again(new ArrayList<>(h.subList(0, h.size() - 1))).decision();
    undoSeen = bd == null || bd.side == null || canActOn(bd) ? null : I18n.t("ui.panel.undoTheirs", ScenarioBrowser.army(game.scenario, bd.side));
    undoSeenAt = key;
    return undoSeen;
  }
  @Override public void requestUndo() {
    showAll();   // Back takes back the last step received too, never one still waiting
    if (game == null || game.historySize() <= 1) return;
    if (!ccue.engine.PlayFlow.undoAllowed(game.option("TOUCH_MOVE"))) { panelFlash(I18n.t("ui.module.undoTouchMove")); return; }   // touch move: nothing is taken back (core PlayFlow)
    if (game.lastStepRevealed()) { panelFlash(I18n.t("ui.module.undoRevealed")); return; }
    List<String> h = game.encodedHistory();
    List<String> back = new ArrayList<>(h.subList(0, h.size() - 1));
    Decision bd = game.again(back).decision();
    if (bd == null || bd.side == null || !canActOn(bd)) { panelFlash(I18n.t("ui.module.undoOwnOnly")); return; }
    redo.undone(h.get(h.size() - 1), h.size());   // Redo can put it back (core Undo.Redo)
    loadState(scenarioName, back);
    sendAndLogEach(state(back));
    ccue.vassal.GameFiles.undone(back.size(), new ArrayList<>(h.subList(back.size(), h.size())), myName());   // the .undo file beside the log (core GameFiles)
    server.undone(back.size());
    GameModule.getGameModule().warn(I18n.t("ui.module.undone"));
  }

  /** The steps undone here, for Redo (core Undo.Redo): a new step or another game clears it by its length. */
  final ccue.engine.Undo.Redo redo = new ccue.engine.Undo.Redo();
  @Override public int redoSteps() { return game != null && redo.canRedo(game.historySize()) ? redo.size() : 0; }
  /** Puts back the last step undone, as a new step: Undo never takes back a roll or a draw, so the step holds neither
   *  and goes through the usual path (sent, logged, and to a turn-based game's room). */
  @Override public void requestRedo() {
    if (game == null) return;
    int size = game.historySize();
    String st = redo.redo(size); if (st == null) return;
    try { act(Action.decode(Action.decode(st).core())); }
    catch (IllegalArgumentException e) { redo.clear(); panelFlash(I18n.err(game, e)); return; }
    if (panel != null) panel.refresh();
  }

  @Override public void requestOverride(Action a) {
    if (!opponentPresent()) { act(a); return; }
    Game copy = game.again();   // legal? (throws if not)
    copy.apply(Action.decode(a.encode()));
    String id = REQ + "-" + (++requestSeq);
    pendingOverrides.put(id, a);
    GameModule.getGameModule().getServer().sendToOthers(new RequestCmd(id, "OVERRIDE", mySide().name(), a.encode()));
    panelFlash(I18n.t("ui.module.overrideProposed"));
  }

  @Override public boolean manualAsked() { for (Action a : pendingOverrides.values()) if ("MANUAL".equals(a.arg(0)) && !"0".equals(a.arg(2))) return true; return false; }
  @Override public void withdrawManual() { pendingOverrides.values().removeIf(a -> "MANUAL".equals(a.arg(0)) && !"0".equals(a.arg(2))); panelFlash(I18n.t("ui.rulesOff.cancelled")); if (panel != null) panel.refresh(); }

  void onRequest(RequestCmd r) {
    if (game == null || mySide() == null || mySide().name().equals(r.from)) return;
    if (r.kind.equals("COMMITQ")) { if (amResponder()) sendCommit(); return; }
    if (r.kind.equals("COMMIT")) {   // the opponent's commitment: keep it, and send ours if they do not have it yet
      boolean fresh = !r.payload.equals(peerCommit);
      peerCommit = r.payload; peerMax = r.payload;
      if (fresh && amResponder()) sendCommit();
      if (!awaitingCommit.isEmpty()) { List<Action> w = new ArrayList<>(awaitingCommit); awaitingCommit.clear(); SwingUtilities.invokeLater(() -> { for (Action a : w) requestRoll(a); }); }
      return;
    }
    if (r.kind.equals("ROLL")) { if (amResponder()) SwingUtilities.invokeLater(() -> answerRoll(r)); return; }
    if (r.kind.equals("RESTART")) { if (amResponder()) SwingUtilities.invokeLater(() -> flow.answerRestart(r)); return; }
    if (!amResponder()) return;   // team play: the Overall Commander answers for his army
    SwingUtilities.invokeLater(() -> {
      String who = I18n.side(game, Side.valueOf(r.from));
      int ok = JOptionPane.showConfirmDialog(holder, I18n.t("ui.module.askOverride", who, describeOverride(r.payload)), I18n.t("ui.module.requestTitle"), JOptionPane.YES_NO_OPTION);
      GameModule.getGameModule().getServer().sendToOthers(new ReplyCmd(r.id, ok == JOptionPane.YES_OPTION));
    });
  }
  String describeOverride(String enc) {
    Action a = Action.decode(enc);
    if ("CATCHUP".equals(a.arg(0)) && game != null) return I18n.t("ui.catchUp.ask", I18n.side(game, Side.valueOf(a.arg(1))), a.args.size() > 2 ? a.arg(2) : "");   // core InGameRules
    if ("MANUAL".equals(a.arg(0)) && game != null) return I18n.t("ui.manual.ask", I18n.side(game, Side.valueOf(a.arg(1))), a.args.size() > 3 ? a.arg(3) : "");   // #32
    return I18n.t("ui.module.overrideDetail", String.join(" ", a.args.subList(0, Math.max(0, a.args.size() - 1))), a.args.isEmpty() ? "" : a.args.get(a.args.size() - 1));
  }
  void onReply(ReplyCmd r) {
    if (flow.onReply(r)) return;
    if (rollPending.containsKey(r.id)) {   // the opponent's client could not answer (e.g. it restarted): ask again with its new commitment
      Action a = rollPending.remove(r.id); rollValue.remove(r.id); String pin = rollPin.remove(r.id);
      SwingUtilities.invokeLater(() -> {
        if (peerCommit != null && !peerCommit.equals(pin)) requestRoll(a);
        else { peerCommit = null; awaitingCommit.add(a); }
      });
      return;
    }
    if (!pendingOverrides.containsKey(r.id)) return;
    Action a = pendingOverrides.remove(r.id);
    SwingUtilities.invokeLater(() -> {
      if (!r.accepted) { panelFlash(I18n.t("ui.module.declined")); return; }
      try { act(Action.decode(a.encode())); } catch (IllegalArgumentException ex) { panelFlash(I18n.err(game, ex)); }
      if (panel != null) panel.refresh();
    });
  }
  void panelFlash(String s) { GameModule.getGameModule().warn(I18n.t("ui.module.flash", s)); }

  // ---------------------------------------------------------------- the computer opponent (cc-ue-core v0.7.0 computer seat)
  /** Runs the computer's seat; null until set up. */
  ComputerSeatTimerRef computer;
  /** A thin holder so the rest of the module needs no generics. */
  static final class ComputerSeatTimerRef {
    final ccue.ui.ComputerSeatTimer<Game, Action> timer;
    ComputerSeatTimerRef(ccue.ui.ComputerSeatTimer<Game, Action> t) { timer = t; }
    void cancel() { timer.cancel(); }
    boolean thinking() { return timer.thinking(); }
  }
  /** The pace preference (Slow, Normal, Fast), set from the step bar too. */
  VASSAL.configure.StringEnumConfigurer aiPacePref; String[] aiPaces;
  /** Stepping through the computer's turn (core v0.82.0 BotStepBar): Pause, Next move, Auto and the pace. */
  final ccue.ui.BotStepBar.Host botStepHost = new ccue.ui.BotStepBar.Host() {
    public String botName() { return "Varrobot"; }
    public boolean botToPlay() { return computer != null && game != null && !replayingLog() && computerSeatNow(game) != null; }
    public boolean thinking() { return computer != null && computer.thinking(); }
    public boolean holding() { return computer != null && computer.timer.loop().holding(); }
    public void setPace(int i) { if (aiPacePref != null && i >= 0 && i < aiPaces.length) aiPacePref.setValue(aiPaces[i]); }
    public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
  };
  @Override public ccue.ui.BotStepBar.Host botSteps() { return computer == null ? null : botStepHost; }
  /** The seat the computer is playing in this game, kept between choices. */
  ccue.seat.SeatPlayer.Seat<Game, Action> computerSeat; Game computerSeatFor; String computerSeatLevel;
  boolean computerUnavailableSaid;
  void computerSeatSetUp(GameModule gm) {
    try { Class.forName("ccsbue.vassal.ComputerPlayers").getDeclaredMethod("registerBuiltIn", String.class).invoke(null, VERSION); }   // the Guest Module carries no computer players (Mark, 16 Nov 2026)
    catch (ReflectiveOperationException | LinkageError e) { /* the Guest: no Opponent choice */ }
    if (!ccue.seat.SeatPlayers.available()) return;
    { // Preferences: the computer's pace, and whether it says why it made each choice
      String[] paces = { I18n.t("ui.prefs.aiPace.slow"), I18n.t("ui.prefs.aiPace.normal"), I18n.t("ui.prefs.aiPace.fast") };
      VASSAL.configure.StringEnumConfigurer pc = new VASSAL.configure.StringEnumConfigurer("ccsbue.AI_PACE", I18n.t("ui.prefs.aiPace"), paces);
      pc.setValue(paces[1]);
      addOpt(gm, PREFS_TAB, pc);
      aiPacePref = pc; aiPaces = paces;
      Runnable ap = () -> { int i = Arrays.asList(paces).indexOf(pc.getValueString()); ccue.seat.SeatPlayers.paceMs = ccue.seat.SeatPlayers.PACE_MS[i < 0 ? 1 : i]; };
      ap.run(); pc.addPropertyChangeListener(e -> ap.run());
      VASSAL.configure.BooleanConfigurer why = new VASSAL.configure.BooleanConfigurer("ccsbue.AI_WHY", I18n.t("ui.prefs.aiWhy"), Boolean.FALSE);
      addOpt(gm, PREFS_TAB, why);
      ccue.seat.SeatPlayers.sayWhy = () -> Boolean.TRUE.equals(why.booleanValue());
    }
    ccue.ui.ComputerSeatTimer<Game, Action> t = new ccue.ui.ComputerSeatTimer<>(new ccue.seat.ComputerSeat.Host<Game, Action>() {
      public Game game() { return game; }
      public ccue.seat.SeatPlayer.Seat<Game, Action> seatFor(Game g) { return computerSeatNow(g); }
      public List<String> history(Game g) { return g.encodedHistory(); }
      public Game copy(Game g, List<String> h) { return Game.replay(g.scenario, h); }
      public void apply(Action a) { Decision d = game.decision(); lastSide = d == null || d.side == null ? "" : d.side.name(); computerAct(a); }
      // every computer step with its reason, for the .why file beside the log (core GameFiles, v0.123.0)
      public void reasoned(Game g, Action a, int index, String reason) { ccue.vassal.GameFiles.why(TestReports.key(game), index, lastSide, a.encode(), reason); }
      public boolean busy() { return panel != null && panel.board().busy(); }
      public boolean revealed(Game g, Action a) { return g.lastStepRevealed() || a.type == Action.Type.PLAY_CARD; }
      public void changed() { if (panel != null) panel.refresh(); }
      public void said(String reason) { GameModule.getGameModule().warn(I18n.t("ui.ai.why", I18n.t("ui.ai.level." + computerSeatLevel), reason)); }
      public void failed(Throwable x) { panelFlash(I18n.t("ui.ai.failed", String.valueOf(x))); }
      // before the step that ends its turn, the computer waits (up to 5 s) while its card still shows here (core v0.204.0;
      // Mark, 31 Dec 2026: "the bot should pause for 5 seconds before ending a turn if a card is still displayed")
      public boolean cardShown(Game g) {
        ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(g.options());
        if (c == null || panel == null) return false;
        Side ai; try { ai = Side.valueOf(c.side); } catch (RuntimeException e) { return false; }
        return panel.board().cardShowing(ai);
      }
      public boolean endsTurn(Game g, Action a) {
        if (!cardShown(g)) return false;   // (the copy only while a card shows)
        return endsTurnOn(g, a);
      }
    }, "ccsbue-ai");
    computer = new ComputerSeatTimerRef(t);
    t.start();
  }
  /** Whether the computer's step ends its turn, tried on a copy of the game. The copy is given a fresh copy of the step:
   *  applied as it was, the copy's fixed dice were written onto the real step, and every roll the computer made while its
   *  card showed came out the same (Napoleonics 0.1.545; here from 0.0.94 to 0.0.108). */
  static boolean endsTurnOn(Game g, Action a) {
    try { Game cp = g.again(); int t = cp.turn(); Side s = cp.active(); cp.apply(a.fresh()); return cp.turn() != t || cp.active() != s; }
    catch (RuntimeException e) { return false; }
  }
  /** A live game rebuilt from its record (a state arriving, a save or log opened, Back, Reset, an imported game), rolling
   *  with its own dice from then on (Game.liveDice). */
  static Game rebuilt(Scenario sc, List<String> history) { return Game.replay(sc, history).liveDice(); }
  /** The computer's seat when the decision in hand is its to answer here, else null. It plays only the side named in the
   *  game's start option, only on the computer of the person playing the other side, never while a person holds that
   *  side, and never while a start, roll or request is still being settled. */
  ccue.seat.SeatPlayer.Seat<Game, Action> computerSeatNow(Game g) {
    if (g != null && g.anyManual() && !g.option("AI_MANUAL_OK")) {   // #32: the computer never plays a side in Manual; it plays its own (Mark, 16 Nov 2026: it stalled while the person's army was in Manual)
      ccue.seat.SeatPlayers.Choice c0 = ccue.seat.SeatPlayers.choice(g.options());
      Side ai0 = null; try { ai0 = c0 == null ? null : Side.valueOf(c0.side); } catch (RuntimeException e) { }
      if (ai0 == null || g.manual(ai0)) return null;
    }
    if (g == null || pendingOptions != null || serviceBusy || !rollPending.isEmpty() || !awaitingCommit.isEmpty() || observer()) return null;
    ccue.seat.SeatPlayers.Choice c = ccue.seat.SeatPlayers.choice(g.options());
    if (c == null) return null;
    Side ai; try { ai = Side.valueOf(c.side); } catch (RuntimeException e) { return null; }
    Decision d = g.decision();
    if (d == null || d.side != ai || d.kind == Decision.Kind.GAME_OVER || g.phase() == Game.Phase.OVER) return null;
    if (mySide() != ai.other() || opponentPresent()) return null;   // a person holds the computer's side: never play for him
    if (computerSeatFor != g || computerSeat == null || !c.level.equals(computerSeatLevel)) {
      ccue.seat.SeatPlayer<Game, Action> p = c.player();
      if (p == null) {   // the game was started with a computer player this module does not have
        if (!computerUnavailableSaid) { computerUnavailableSaid = true; panelFlash(I18n.t("ui.ai.unavailable", c.playerId.isEmpty() ? c.level : c.playerId)); }
        return null;
      }
      if (computerSeatFor != g) ccue.seat.BotSteps.SHARED.reset();   // a new game: the computer plays on (Auto)
      computerSeat = p.seat(c.level); computerSeatFor = g; computerSeatLevel = c.level;
    }
    return computerSeat;
  }
  /** The computer's choice, applied here as a player's own action: with secure dice its roll comes from the service. */
  /** The computer's reason for the choice it is about to make (English), for the .why file. */
  volatile String lastSide = "";
  void computerAct(Action a) {
    if (game.diceGame() != null && needsRandom(a)) {
      Game copy = game.again(); copy.applyRecorded(Action.decode(a.core()));   // legal? (throws if not)
      serviceRoll(Action.decode(a.core()), null); return;
    }
    actLocal(a);
  }
}
