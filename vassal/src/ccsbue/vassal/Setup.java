// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import VASSAL.build.GameModule;
import VASSAL.build.module.PlayerRoster;
import ccsbue.engine.*;
import ccsbue.ui.*;
import ccue.engine.Side;
import ccue.vassal.DiceService;
import java.io.File;
import java.io.IOException;
import java.util.*;
import javax.swing.*;

/**
 * Setting out and starting a battle (the full module only). The Guest Module is built without this class (ccancients-ue
 * #20, Mark 14 Nov 2026): it has no code to set out or start a game, so it cannot be turned into a full module by
 * changing a file; the module finds this class by name and, without it, is the Guest Module (Edition.GUEST).
 */
final class Setup implements CCSBUEModule.SetupHook {
  private final CCSBUEModule m;
  Setup(CCSBUEModule m) { this.m = m; }

  /** A battle set out on the battlefield (with its tour if wanted); nothing is dealt or rolled until Start. */
  @Override public void startNew(String code, Set<String> options) {
    String text = code == null ? null : Scenarios.text(code);
    if (text == null) return;
    m.scenarioName = code; m.scenarioText = text; m.carried.clear(); m.game = new Game(Scenario.parse(text));
    m.pendingOptions = new TreeSet<>(options);
    if (m.panel != null) m.panel.resetTour();
    m.showGame();
    m.shareSetup();
  }

  /** Start game: pressed by the side that moves first (#30). */
  @Override public void startGame() {
    Game game = m.game;
    if (game == null || game.historySize() > 0) return;
    if (!m.mayStart()) { m.panelFlash(m.startHint()); return; }
    if (m.pendingOptions == null) { m.panelFlash(I18n.t("ui.panel.startWaitSetup")); return; }
    Set<String> o = new TreeSet<>(m.pendingOptions); m.pendingOptions = null;
    m.startManual = o.remove(ScenarioBrowser.PLAY_MANUAL);   // #32: set out by the rules, then this player's armies in Manual
    Side me = m.mySide();
    if (me != null) o.add(Starter.byOption(me, ScenarioBrowser.seatOf(CCSBUEModule.toChoice(PlayerRoster.getMySide())), realName(m.myName())));   // the log says who pressed it (only by a name the player chose)
    //   // Epic: all the cards first, then the orders (Mark, 16 Nov 2026)
    beginGame(game, o);
  }

  void beginGame(Game g, Set<String> options) {
    final boolean solo = m.mySide() == null || ccue.seat.SeatPlayers.choice(options) != null || m.computerGame();
    // two players: both sign in with Discord (Mark, 31 Dec 2026: "make it mandatory", solo aside)
    if (!solo && !options.contains(ccue.vassal.FairPlaySignIn.OPTION)) {
      Set<String> so = new TreeSet<>(options); so.add(ccue.vassal.FairPlaySignIn.OPTION);
      ccue.vassal.FairPlaySignIn.gate(m.holder, I18n::t, () -> beginGame(g, so), () -> { m.pendingOptions = options; if (m.panel != null) m.panel.refresh(); });
      return;
    }
    if (options.contains("SECURE_DICE")) {   // secure dice from the UE dice service: register the game; the opening deal comes from it too
      Set<String> o = new TreeSet<>(options); o.remove("SECURE_DICE");
      m.serviceBusy = true; m.panelFlash(I18n.t("ui.module.serviceWaiting"));
      String label = m.logName();   // the scenario and its date only: never GameModule.getUserId(), the VASSAL password (core docs/fair-play.md)
      final boolean hide = HiddenPlay.wanted(g.scenario, o, m.mySide() != null && !m.computerGame());   // hidden hands: with the service's dice, two players, never against the computer
      final Side me = m.mySide(); final Map<Character, ccue.engine.Hands.SeatKey> handKeys = new HashMap<>(); final List<String> extraDecks = new ArrayList<>();
      new Thread(() -> {
        String gid = null; Exception err = null; boolean dealt = false;
        try { gid = DiceService.newGame(label, solo); } catch (Exception e) { err = e; }
        if (gid != null && hide) {   // the service deals the Command cards: registered with the deck and both seats
          Set<String> ho = new TreeSet<>(o); ho.add("DICE:" + gid); ho.add(HiddenHands.OPTION);
          try { List<String> more = HiddenPlay.register(gid, g.scenario, ho, label); handKeys.putAll(m.hidden.claimNew(gid, more, me)); extraDecks.addAll(more); dealt = true; } catch (Exception e) { System.err.println("CCSBUE: hidden hands not used (" + e + ")"); }   // (the Dragon cards too, a second game tied to it)
        }
        final String id = gid; final Exception fail = err; final boolean hid = dealt;
        SwingUtilities.invokeLater(() -> {
          m.serviceBusy = false;
          if (id == null) {
            // sign-in needed (offered once a session) or banned (said plainly): the game starts without Fair Play dice (core v0.95.0)
            if (ccue.vassal.FairPlaySignIn.signIn(fail) || ccue.vassal.FairPlaySignIn.banned(fail)) {
              m.panelFlash(ccue.vassal.FairPlaySignIn.why(I18n::t, fail));
              beginGame(g, o);
              SwingUtilities.invokeLater(() -> ccue.vassal.FairPlaySignIn.refused(fail, m.holder, I18n::t, null));
              return;
            }
            int ok = JOptionPane.showConfirmDialog(m.holder, I18n.t("ui.module.serviceDown", fail == null ? "" : fail.getMessage()), I18n.t("ui.module.secureTitle"), JOptionPane.YES_NO_OPTION);
            if (ok == JOptionPane.YES_OPTION) beginGame(g, o); else m.pendingOptions = options;
            return;
          }
          o.add("DICE:" + id); m.serviceHigh = 0;
          o.remove(HiddenPlay.NO_OPTION); if (hid) { o.add(HiddenHands.OPTION); o.add(HiddenHands.PROOF); if (HiddenPlay.tied(id)) o.add(HiddenHands.ROLLS); o.addAll(extraDecks); m.hidden.starting(id, extraDecks, me, handKeys); } else if (hide) m.panelFlash(I18n.t("ui.hidden.notUsed"));
          m.serviceRoll(Game.startAction(o), o);
        });
      }, "ccsbue-dice").start();
      return;
    }
    Set<String> plain = new TreeSet<>(options); plain.remove(HiddenPlay.NO_OPTION);
    g.start(plain);
    m.afterStart();
  }

  /** After the battle is set out: online, host it in one step; by email, start it and save the first turn. */
  @Override public void whereNext(String where) {
    if (ScenarioBrowser.ONLINE.equals(where)) {
      m.hostId = GameModule.getUserId();   // #51: this table's order is the host's
      Lobby.host(m.holder, m.logName(), () -> { m.announceHost(); Lobby.waiting(m.holder, m::seatsText, () -> m.game == null || m.game.historySize() > 0); });
    } else if (ScenarioBrowser.EMAIL.equals(where)) {
      m.emailNext = true; startGame();
    }
  }

  /** By email: the game is started and saved, ready to send (the logs folder, named as the logs). */
  @Override public void saveForEmail() {
    Game game = m.game; if (game == null) return;
    File dir = AutoLog.folder(m.logName()); dir.mkdirs();
    File f = new File(dir, m.logName() + " - " + new java.text.SimpleDateFormat("yyMMdd-HHmm").format(new Date()) + " - by email.vsav");
    try { GameModule.getGameModule().getGameState().saveGame(f); }
    catch (IOException | RuntimeException e) { GameModule.getGameModule().warn(I18n.t("ui.front.emailFailed", String.valueOf(e.getMessage()))); return; }
    boolean mine = m.mySide() == game.active();
    JOptionPane.showMessageDialog(m.holder, "<html><body style='width:400px'>" + I18n.t(mine ? "ui.front.emailSavedYou" : "ui.front.emailSavedThem", Lobby.esc(f.getAbsolutePath())) + "</body></html>",
        I18n.t("ui.browser.where.EMAIL"), JOptionPane.INFORMATION_MESSAGE);
  }
  /** A name the player chose, or "" for none (Vassal's default "newbie"). */
  static String realName(String n) { return n == null || n.trim().isEmpty() || n.trim().equalsIgnoreCase("newbie") ? "" : n; }
}
