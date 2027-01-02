// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;
import ccue.engine.Side;

import ccsbue.engine.Action;
import ccsbue.engine.Decision;
import ccsbue.engine.Piece;
import ccsbue.engine.Seats;
import ccsbue.engine.Game;
import ccue.engine.Side;

/** What the view needs from its host (VASSAL, or the stand-alone window). */
public interface Controller {
  Game game();
  /** Before the panel draws the game: hidden hands' view of this computer's own cards brought up to date. */
  default void beforeRefresh() { }
  /** The options a battle set out but not yet started will begin with, or null (core OpeningCounts). */
  default java.util.Set<String> setOutOptions() { return null; }
  /** May the local user act for this side? (Solo/hot-seat: both; observers: neither.) */
  boolean canAct(Side s);
  /** The side drawn at the bottom of the screen, whose hand is shown. */
  Side viewSide();
  /** Apply a local action and send it to the other players. Throws IllegalArgumentException if illegal. */
  void act(Action a);
  /** Ask to undo the last step (the host decides whether the opponent must agree). */
  void requestUndo();
  /** Redo (core UndoRedo): how many undone steps can be put back now, and put back the last one undone. */
  default int redoSteps() { return 0; }
  default void requestRedo() { }
  /** Propose an umpire override (the host gets the opponent's agreement when one is present). */
  void requestOverride(Action overrideAction);
  /** Turn rules off… (core RulesOffButton): this player has asked the other to agree to Manual and waits. */
  default boolean manualAsked() { return false; }
  /** Take that request back. */
  default void withdrawManual() { }
  /** Display name of the player on a side, if known. */
  default String playerName(Side s) { return null; }
  /** Offer a change of side (VASSAL: player roster). */
  default void changeSide() { }
  /** Label for the local player's current side. */
  default String sideLabel() { return I18n.t("ui.browser.side.solo"); }
  /** The game was set out but not started (the scenario tour runs first): deal, set up and start it now. */
  default void startGame() { }
  /** Why Undo is greyed here (the last step was another seat's), or null when this seat may undo it. */
  default String undoHint() { return null; }
  /** Another player is at this online table (Get the game from… can be used). */
  default boolean online() { return false; }
  /** Save scenario (core standards scenario.save): offered in the Full module while a game is open. */
  default boolean canSaveScenario() { return false; }
  /** Save scenario: the battle as it stands as a scenario of the player's own. */
  default void saveScenario() { }
  /** Get the game from… (#50): replace this copy with another player's (the host's by default). */
  default void getGame() { }
  /** Join a game… (#50): the open games on the server, during a game too (rejoining after a dropped connection). */
  default void joinGame() { }
  /** The Guest Module (#20): it never sets up or starts a game, and never shows Start. */
  default boolean isGuest() { return false; }
  /** Start game may be pressed here (#30: the side that moves first presses it). */
  default boolean mayStart() { return true; }
  /** A played card lands enlarged on the battlefield until clicked away (core CardLanding). Not in a lesson: it would
   *  cover what the step lights, and the lesson's coach shows the card itself. */
  default boolean landCards() { return true; }
  /** Whether Back may take an action back now, when the controller decides it (a lesson: only within the step or try,
   *  never past a roll); null: as the game's history says. */
  default Boolean canUndoNow() { return null; }
  /** Who presses Start, for the hover where it is greyed out; null when it may be pressed here. */
  default String startHint() { return null; }
  /** Whether the scenario tour should be shown before this game starts (the tour setting). */
  default boolean tourWanted() { return true; }
  /** Whether tours are off for future games (null: no such setting here, so no tick on the tour). */
  default Boolean toursOff() { return null; }
  /** The tour's "Don't show these in future games" tick. */
  default void setToursOff(boolean off) { }
  /** True when the local player controls both sides. */
  default boolean isHotSeat() { return true; }
  /** Watching, not playing (the only case where the battlefield may be turned by hand). */
  default boolean isObserver() { return false; }
  /** Record video (FilmRecorder): this player's recorder for the game in hand, or null where films can't be made. */
  default FilmRecorder recorder() { return null; }
  /** Make the video of what has been recorded (GameFilm, in the background). */
  default void makeVideo() { }
  /** Videos can be made here (ffmpeg is installed). */
  default boolean canMakeVideo() { return false; }
  /** Make a video of a whole game from a log or save the player picks. */
  default void videoFromLog() { }
  /** Open the dice service's record of a game in the browser. */
  default void openDiceAudit(String game) { }

  // ---------------------------------------------------------------- Epic team play (see Seats)
  /** The seats the local player holds on a side now ("OLCR": all; "" none). */
  default String seats(Side s) { return canAct(s) ? Seats.ALL : ""; }
  /** The local player's position at a side's table (O, F, L, C, R), or 0 if he has none there. */
  default char position(Side s) { return canAct(s) ? 'O' : 0; }
  /** May the local player answer this decision (through one of his seats)? */
  default boolean canActOn(Decision d) { return d != null && d.side != null && game() != null && Seats.meets(seats(d.side), Seats.forDecision(game(), d)); }
  /** May he end this step (Done ordering, end movement, end battles)? */
  default boolean canFinish(Decision d) { return d != null && d.side != null && game() != null && Seats.meets(seats(d.side), Seats.toFinish(game(), d)); }
  /** May he act on this piece for this decision? */
  default boolean canActPiece(Decision d, Piece p) { return p != null && canActOn(d) && Seats.pieceOk(game(), d, p, seats(d.side)); }
  /** More... > Seats: take an empty seat at one's army's table, or go back to one's own (VASSAL only). */
  default void seats() { }
  /** May he see this side's hand (the Overall Commander's)? */
  default boolean canSeeHand(Side s) { return seats(s).indexOf('O') >= 0; }
  /** Game over and what next (core standards): restart this battle, the same sides or swapped (asking any other player
   *  first); whether it can be done here; the game-over window again; and a hook after each refresh. */
  default void restartGame(boolean swap) { }
  default boolean canRestart() { return false; }
  default void showGameOver() { }
  default void afterRefresh() { }
  /** Flags ignored for the player at this retreat question (core FlagIgnore.askForMore): the least they may choose; 0 = any. */
  default int flagFloor() { return 0; }
  /** Player clocks (core PlayerClocks, standards "Player clocks"; online games from their start): this side's time as
   *  h:mm:ss, or null when the game has no clocks; whether they are paused; Pause / Resume for the table. */
  default String clockText(Side s) { return null; }
  default boolean clocksPaused() { return false; }
  default String clocksPausedBy() { return null; }
  default void toggleClocks() { }
  /** Each second while the clocks show: hold them while the battlefield shows dice or moves. */
  default void afterClockTick() { }
  /** The map's photo button (as CCA UE): the file this moment's photo goes to (null: no button), and taking it. */
  default java.io.File photoFile() { return null; }
  default void takePhoto() { }
  /** A line of sight thread drawn with Cmd / Ctrl held: to the other players online (never logged). */
  default void shareLos(ccsbue.engine.Board.Hex from, ccsbue.engine.Board.Hex to) { }
  /** Alt / Option + click (core Flares): rings here at once, and on the other players' boards online. */
  default void flare(ccsbue.engine.Board.Hex h) { }
  /** The computer player's step bar (core BotStepBar: Pause, Next move, Auto, speed), or null with no computer player. */
  default ccue.ui.BotStepBar.Host botSteps() { return null; }
}
