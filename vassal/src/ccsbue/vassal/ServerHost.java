// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccsbue.engine.Action;
import ccsbue.engine.Decision;
import ccsbue.engine.Game;
import ccsbue.engine.Scenario;
import ccsbue.ui.I18n;
import ccue.engine.Side;
import ccue.vassal.RoomLink;
import ccue.vassal.ServerPlay;
import java.awt.Component;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Samurai Battles' side of turn-based games on the server (core {@link ServerPlay}, v0.240.0, armyName v0.241.1; shared
 * services, step 2): its words, the game open now and its window. The core class is the same lineage as Samurai Battles'
 * old copy (from Medieval, from CCN UE); these are the parts it asks the game for. A hidden-hands game's end records of
 * both decks (the Command cards' and the Dragon cards') stay on each computer.
 */
final class ServerHost implements ServerPlay.Host {
  final CCSBUEModule m;
  ServerHost(CCSBUEModule m) { this.m = m; }

  @Override public String prefix() { return "ccsbue"; }
  @Override public ccue.ui.Strings words() { return I18n::t; }
  @Override public Component holder() { return m.holder; }
  @Override public String version() { return CCSBUEModule.VERSION; }
  @Override public String moduleName() { return CCSBUEModule.MODULE_NAME; }
  @Override public String localName() { return CCSBUEModule.localName(); }
  @Override public boolean gameOpen() { return m.game != null; }
  @Override public List<String> history() { return m.game.encodedHistory(); }
  @Override public int historySize() { return m.game.historySize(); }
  @Override public boolean lastStepRevealed() { return m.game.lastStepRevealed(); }
  @Override public RoomLink.Awaiting awaiting(String mover) { return awaiting(m.game, mover); }
  /** Whose decision comes next in g: the seat, the kind and the turn; null when the game is over. */
  static RoomLink.Awaiting awaiting(Game g, String mover) {
    if (g.winner() != null) return null;
    Decision d = g.decision();
    if (d == null || d.side == null) return new RoomLink.Awaiting(mover, "continue", String.valueOf(g.turn()));
    return new RoomLink.Awaiting(d.side.name(), d.kind.name().toLowerCase(), String.valueOf(g.turn()));
  }
  @Override public ServerPlay.Step replayed(String text, List<String> actions, String mover) {
    Game at = Game.replay(Scenario.parse(text), actions);
    return new ServerPlay.Step(at.lastStepRevealed(), awaiting(at, mover));
  }
  @Override public String firstSeat(String text) {
    Decision d0 = Game.replay(Scenario.parse(text), java.util.Collections.emptyList()).decision();
    return d0 == null || d0.side == null ? null : d0.side.name();
  }
  /** A hidden-hands game's cards once it is over (NOTE|HANDS, and NOTE|HANDSD for the Dragon cards, 0.0.99): each
   *  computer records them itself. */
  @Override public boolean keptHere(String action) {
    return action.startsWith("NOTE|" + ccsbue.engine.HiddenHands.PUBLISH + "|") || action.startsWith("NOTE|" + ccsbue.engine.HiddenHands.PUBLISH_D + "|");
  }
  @Override public String actionKind(String action) { return Action.decode(action).type.name(); }
  @Override public String[] firstRefused(String text, List<String> actions) {
    Game g;
    try { g = new Game(Scenario.parse(text)); } catch (RuntimeException e) { return null; }
    for (int i = 0; i < actions.size(); i++) {
      Action x;
      try { x = Action.decode(actions.get(i)); } catch (RuntimeException e) { return null; }   // a newer module's move: not flagged
      try { g.applyRecorded(x); } catch (RuntimeException e) { return new String[] { String.valueOf(i), I18n.err(g, e) }; }
    }
    return null;
  }
  @Override public boolean busy() { return m.panel != null && m.panel.board().busy() || ccsbue.ui.Sounds.pending(); }
  @Override public void refresh() { if (m.panel != null) m.panel.refresh(); }
  @Override public String mySeat() { Side s = m.mySide(); return s == null ? null : s.name(); }
  @Override public boolean botGame() { return m.computerGame(); }
  @Override public void notOpened(Exception e) { m.byEmailNote(); ccue.vassal.FairPlaySignIn.refused(e, m.holder, I18n::t, null); }
  /** The dice game's label: the battle's name and date, as before. */
  @Override public String serviceLabel() { return m.scenarioName; }   // the code: the joiner loads the scenario by it (as Medieval)
  @Override public String diceGame() { return m.game.diceGame(); }
  /** Samurai Battles' armies as the scenario names them. */
  @Override public Map<String, String> seatArmies() {
    Map<String, String> seats = new LinkedHashMap<>();
    for (Side s : Side.values()) seats.put(s.name(), m.game.scenario.sideName.get(s));
    return seats;
  }
  /** The armies read as the scenario names them, never re-cased (core v0.241.1). */
  @Override public String armyName(String army) { return army; }
  @Override public String rosterName(String seat) { return CCSBUEModule.rosterName(Side.valueOf(seat)); }
  @Override public String scenarioName() { return m.scenarioName; }
  @Override public String scenarioText(String scenario) { return m.textFor(scenario); }
  @Override public void carry(String scenario, String text) { m.carried.put(scenario, text); }
  @Override public String receive(String sd, String action) { m.receive(new CCSBUEModule.ActionCmd(sd, action)); return m.refusedWhy; }
  @Override public void flash(String text) { m.panelFlash(text); }
  @Override public String load(String scenario, List<String> actions, boolean keepCarried) {
    m.loadState(scenario, actions);   // loadState asks no side question and keeps the carried texts
    return m.rebuildWhy;
  }
  @Override public void claimSide(String seat) { m.claimSide(CCSBUEModule.toChoice(CCSBUEModule.rosterName(Side.valueOf(seat)))); }
  @Override public String refusalWhy(Exception e) {
    return ccue.vassal.FairPlaySignIn.signIn(e) || ccue.vassal.FairPlaySignIn.banned(e) ? ccue.vassal.FairPlaySignIn.why(I18n::t, e) : null;
  }
}
