// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.Msg;
import ccsbue.engine.*;
import ccsbue.engine.Types.Kind;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.*;
import javax.sound.sampled.*;

/**
 * Sound effects, driven by the new log entries and dice rolls since the last screen refresh, so loading or rebuilding a
 * game is silent. From the v4 module: card flip, dice, shuffle and marching feet. Battle sounds by unit type, as CCA UE
 * (its real CC0 recordings, CCA UE tools/sounds_real_ancients.py, and CCN UE's gallop and collapse); a sound the module
 * does not carry is simply not played:
 * <ul>
 *   <li>moving: foot marching; cavalry the gallop;</li>
 *   <li>ranged combat: bow units arrows; arquebusiers a musket shot (CCN UE's);</li>
 *   <li>close combat (and battle back, First Strike): foot the clash of blades (with or without yells, at random);
 *       cavalry charging into it;</li>
 *   <li>a unit eliminated: the collapse.</li>
 * </ul>
 */
public final class Sounds {
  private Sounds() {}
  private static final Map<String, byte[]> DATA = new HashMap<>();
  private static int heard = -1;
  private static Game heardGame;

  /** Called on every refresh: plays the sounds for log entries added since last time (at most one of each per batch). */
  public static void update(Game g) {
    List<Msg> log = g.logMsgs();
    if (g != heardGame && heardGame != null && heard >= 0 && log.size() >= heard && log.size() - heard <= 30) heardGame = g;   // same game rebuilt by an action
    if (g != heardGame || heard < 0 || log.size() < heard || log.size() - heard > 30) { heardGame = g; heard = log.size(); return; }
    if (!ViewOptions.on(ViewOptions.Opt.SOUND)) { heard = log.size(); return; }
    Set<String> done = new HashSet<>();
    int delay = 0;
    for (int i = heard; i < log.size(); i++) {
      String k = log.get(i).key;
      if (k.equals("log.eliminated")) { delay = once(done, "snd_collapse.wav", delay, 0); continue; }
      if (k.equals("log.plays") || k.equals("log.draws")) delay = once(done, "Flip.wav", delay, 0);
      else if (k.equals("log.deckExhausted") || k.equals("log.shogunReshuffle")) delay = once(done, "Shuffle.wav", delay, 0);
      else if (k.equals("log.moves") || k.equals("log.retreats") || k.equals("log.evadeStep") || k.equals("log.momentum") || k.equals("log.cavExtra") || k.equals("log.leaderEvades"))
        delay = once(done, moveSound(g, log.get(i)), delay, 0);
      else if (k.equals("log.roll") || k.equals("log.rollLeader") || k.equals("log.cardRoll") || k.equals("log.leaderCheck") || k.equals("log.marshCheck") || k.equals("log.rampageRoll") || k.equals("log.escape"))
        delay = once(done, "Roll_Dice.wav", delay, 0);
    }
    heard = log.size();
    battle(g);
  }

  /** The movement sound for the unit a log line names: by its kind. */
  static String moveSound(Game g, Msg m) {
    Kind k = kindOf(g, m);
    if (k == null) return "move_foot.wav";
    if (!k.foot) return "snd_move_gallop.wav";   // cavalry
    return "move_foot.wav";
  }
  static Kind kindOf(Game g, Msg m) {
    if (m == null || m.args.length == 0 || !(m.args[0] instanceof Msg.P)) return null;
    try { Piece p = g.piece(((Msg.P) m.args[0]).id); return p.isLeader() ? null : p.kind; } catch (RuntimeException e) { return null; }
  }

  // ---- battle: one sound for each attack's roll, in step with the combat animation (and the battle close-up)
  private static int rollsHeard = -1;
  private static Game rollsGame;
  private static final Random pickRandom = new Random();
  static void battle(Game g) {
    int n = g.rolls.size();
    boolean same = g == rollsGame || (rollsGame != null && rollsHeard >= 0 && n >= rollsHeard && n - rollsHeard <= 6);
    if (!same || rollsHeard < 0 || n < rollsHeard || n - rollsHeard > 6 || !ViewOptions.on(ViewOptions.Opt.SOUND)) { rollsGame = g; rollsHeard = n; return; }
    rollsGame = g;
    int delay = ViewOptions.on(ViewOptions.Opt.BATTLE_CLOSEUP) ? 450 : 0;   // the close-up zooms in first
    for (int i = rollsHeard; i < n; i++) {
      String s = battleSound(g, g.rolls.get(i));
      if (s == null) continue;
      play(s, delay); delay += 900;
    }
    rollsHeard = n;
  }
  /** The sound for one roll, or null if it is not an attack (a Leader check, a Rally, a card's dice). */
  static String battleSound(Game g, Game.Roll r) {
    if (r.title == null || r.title.args.length == 0 || !(r.title.args[0] instanceof Msg.P)) return null;
    String key = r.title.key;
    boolean ranged = key.equals("roll.ranged");
    boolean melee = key.equals("roll.close") || key.equals("roll.bonus") || key.equals("roll.battleBack") || key.equals("roll.firstStrike");
    if (!ranged && !melee) return null;
    Piece a; try { a = g.piece(((Msg.P) r.title.args[0]).id); } catch (RuntimeException e) { return null; }
    Kind k = a.kind;
    if (k == null) return melee ? clash() : "snd_arrows.wav";   // no javelins in this game (the file was never in the module)
    if (ranged) {
      if (k == Kind.AA) return "snd_arquebus.wav";   // arquebusiers: CCN UE's musket shot
      return "snd_arrows.wav";   // bow units
    }
    if (!k.foot) return "snd_cav_melee.wav";
    return clash();
  }
  static String clash() { return pickRandom.nextBoolean() ? "snd_clash_a.wav" : "snd_clash_b.wav"; }
  private static int once(Set<String> done, String name, int delay, int gap) {
    if (!done.add(name)) return delay;
    int at = delay + gap; play(name, at); return at;
  }

  /** When the last sound already scheduled starts (ms clock): moves from a turn-based game's server wait for it, so a
   *  turn's sounds never ring before the hits of the fight before it (as CCN UE). */
  static volatile long pendingUntil;
  public static boolean pending() { return ccue.show.Clock.now() < pendingUntil; }
  /** While a film is made (core FilmRun): every sound heard, {film time (Long), name, gain dB (Float)}, for its sound
   *  track; nothing is played aloud. */
  public static volatile List<Object[]> heardInFilm;
  public static void play(String name, int delayMs) {
    pendingUntil = Math.max(pendingUntil, ccue.show.Clock.now() + Math.max(0, delayMs) + 150);
    if (heardInFilm != null) { ccue.show.Clock.later(delayMs, () -> start(name)); return; }   // on the film clock
    if (delayMs <= 0) { start(name); return; }
    javax.swing.Timer t = new javax.swing.Timer(delayMs, e -> start(name)); t.setRepeats(false); t.start();
  }
  /** The sound's file as the module carries it (the film's sound track reads it), or null. */
  public static byte[] data(String name) { return bytes(name); }
  private static void start(String name) {
    List<Object[]> film = heardInFilm;
    if (film != null) { if (bytes(name) != null) synchronized (film) { film.add(new Object[] { ccue.show.Clock.now(), name, 0f }); } return; }
    byte[] b = bytes(name); if (b == null) return;
    new Thread(() -> {
      try (AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(b))) {
        Clip c = AudioSystem.getClip(); c.open(in);
        c.addLineListener(ev -> { if (ev.getType() == LineEvent.Type.STOP) c.close(); });
        c.start();
      } catch (Exception | LinkageError ignored) { }   // no audio device: stay silent
    }, "ccsbue-sound").start();
  }
  private static synchronized byte[] bytes(String name) {
    return DATA.computeIfAbsent(name, n -> {
      try (InputStream in = Art.stream(n)) { return in == null ? null : in.readAllBytes(); } catch (Exception e) { return null; }
    });
  }
}
