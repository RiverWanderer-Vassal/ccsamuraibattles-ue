// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccue.results.TimelineRecorder;
import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import ccsbue.ui.I18n;
import ccsbue.ui.ViewOptions;
import java.io.File;
import java.lang.reflect.Field;
import java.util.List;

/**
 * Every game is logged without asking: Documents/C&amp;C Ultimate Edition for Vassal/Samurai Battles/&lt;scenario&gt;/&lt;game&gt;/&lt;game&gt;.vlog, a standard VASSAL log file
 * (open it with File › Load Saved Game to step through it). The file is rewritten after each action, so it is
 * always complete, even if VASSAL is closed without ending the log. On by default (Preferences › CCA Ultimate Edition).
 *
 * VASSAL's logger has no API to start a log on a given file without a file chooser, so this sets the logger's own
 * fields as its "Begin logfile" does (VASSAL 3.8 BasicLogger.beginOutput), with the file chosen here.
 */
final class AutoLog {
  private AutoLog() {}
  static File current;
  /** The game as the log began, encoded: VASSAL's write() appends the moves to its starting state each time it runs, so
   *  a fresh copy is put back before every save (otherwise the moves would be written again and again). */
  private static String startState;
  private static int retries;

  static boolean on() { return ViewOptions.on(ViewOptions.Opt.AUTO_LOG); }

  /** No "Start new logfile?" question at the start of a session while automatic logging is on. */
  static void quietPrompts() {
    try {
      if (on()) { GameModule.getGameModule().getPrefs().setValue("PromptNewLogAtStart", Boolean.FALSE); GameModule.getGameModule().getPrefs().setValue("PromptNewLogEnd", Boolean.FALSE); }
    } catch (RuntimeException ignored) { }
  }

  /** The game's folder name inside Documents/C&amp;C Ultimate Edition for Vassal (core LogFolders), and the folder it had before. */
  static final String GAME = "Samurai Battles", OLD = "CCSBUE Logs";
  /**
   * The logs folder (Mark, 24 Nov 2026): Documents/C&amp;C Ultimate Edition for Vassal/Samurai Battles. The first call in a
   * session moves the old Documents/CCSBUE Logs in (core LogFolders: never overwrites, never deletes).
   */
  static File base() { return ccue.vassal.LogFolders.forGame(GAME, OLD); }
  /** The logs folder for a scenario: &lt;logs folder&gt;/&lt;scenario name&gt;. */
  static File folder(String scenario) {
    String safe = scenario == null ? "Unknown" : scenario.replace("\u2014", "-").replace("\u2013", "-").replaceAll("[\\\\/:*?\"<>|]", "-").trim();
    if (safe.length() > 80) safe = safe.substring(0, 80).trim();
    return new File(base(), safe);
  }
  private static boolean movedTold;
  /** Once a session, after the old folder was moved: say where the games went (and what stayed behind). */
  static void tellMoved(GameModule gm) {
    if (movedTold) return; movedTold = true;
    ccue.vassal.LogFolders.Moved m = ccue.vassal.LogFolders.moved(GAME);
    if (m == null || gm == null) return;
    if (m.any()) gm.warn(I18n.t("ui.log.moved", m.from.getPath(), m.to.getPath()));
    if (!m.left.isEmpty()) gm.warn(I18n.t("ui.log.movedLeft", m.left.size(), m.from.getPath()));
  }
  /** The game's {scenario code, player 1 (TOP), player 2 (BOTTOM), game key} for its log name (set by the module), or null. */
  static java.util.function.Supplier<String[]> names = () -> null;
  /**
   * The game's log (CCN's standard, Mark 16 Nov 2026; core LogNames): "CCSB&lt;code&gt;-&lt;player 1&gt;Vs&lt;player 2&gt;-&lt;key&gt;/" with
   * the log and its companions inside, the key being the same on every player's computer; a later session of the same
   * game goes in the same folder as &lt;name&gt;-2.vlog and so on. Without a key yet: the old "Game NNN/Game NNN.vlog".
   * Earlier logs keep their names and are read as before.
   */
  static File nextFile(File dir) {
    String[] nm = null; try { nm = names.get(); } catch (RuntimeException ignored) { }
    if (nm != null && nm.length > 3 && nm[3] != null && !nm[3].isEmpty()) {
      String name = ccue.vassal.LogNames.name("CCSB", nm[0], nm[1], nm[2], nm[3]);
      File game = new File(dir, name);
      if (!game.isDirectory() && !game.mkdirs()) return ccue.vassal.LogNames.session(dir, name);
      return ccue.vassal.LogNames.session(game, name);
    }
    int n = 1;
    String[] in = dir.list();
    if (in != null) for (String s : in) if (s.matches("Game \\d+(\\..*)?")) n = Math.max(n, Integer.parseInt(s.replaceAll("\\D", "")) + 1);
    String name = String.format("Game %03d", n);
    File game = new File(dir, name);
    if (!game.isDirectory() && !game.mkdirs()) return new File(dir, name + ".vlog");   // cannot make the folder: beside the others
    return new File(game, name + ".vlog");
  }

  /**
   * A seat that was open when the log was named has been taken (as CCN's): the game's folder and files take the player's
   * name. Only "Open" is replaced; a name already given is never changed.
   */
  static void fillOpen() {
    File cur = current; if (cur == null) return;
    String[] nm; try { nm = names.get(); } catch (RuntimeException e) { return; }
    if (nm == null || nm.length < 4 || nm[3] == null || nm[3].isEmpty()) return;
    File dir = cur.getParentFile(); if (dir == null) return;
    String have = dir.getName(), p1 = nm[1], p2 = nm[2];
    if (have.equals(ccue.vassal.LogNames.name("CCSB", nm[0], p1, p2, nm[3])) || !have.contains("Open")) return;
    String to = null;
    for (String[] c : new String[][] { { "Open", p2 }, { p1, "Open" }, { "Open", "Open" } })
      if (have.equals(ccue.vassal.LogNames.name("CCSB", nm[0], c[0], c[1], nm[3])))
        to = ccue.vassal.LogNames.name("CCSB", nm[0], "Open".equals(c[0]) ? p1 : c[0], "Open".equals(c[1]) ? p2 : c[1], nm[3]);
    if (to == null || to.equals(have)) return;
    File newDir = new File(dir.getParentFile(), to);
    if (newDir.exists()) return;
    GameModule gm = GameModule.getGameModule(); BasicLogger bl = gm == null ? null : gm.getBasicLogger();
    try {
      java.nio.file.Files.move(dir.toPath(), newDir.toPath());
      File[] fs = newDir.listFiles();
      if (fs != null) for (File f : fs) if (f.getName().startsWith(have)) f.renameTo(new File(newDir, to + f.getName().substring(have.length())));
      String cn = cur.getName();
      File moved = new File(newDir, cn.startsWith(have) ? to + cn.substring(have.length()) : cn);
      current = moved;
      if (bl != null) set(bl, "outputFile", moved);
      if (gm != null) gm.setGameFile(moved.getName(), GameModule.GameFileMode.LOGGING_GAME);
      if (timeline != null) timeline = new TimelineRecorder(moved.toPath());
      ccue.vassal.ChatLog.saveTo(ccue.vassal.LogNames.beside(moved, " chat.txt").toPath());
    } catch (Exception ignored) { /* stays under its first name */ }
  }

  /** Start logging this game (a new game, or a saved game opened to continue it). Not while a log is being replayed. */
  /** Called when a log file begins (results recording). */
  static Runnable onBegin;
  static void begin(String scenario) { begin(scenario, true); }
  /** @param resumed a saved game or log opened to continue it (else a new game, its START just applied here) */
  static void begin(String scenario, boolean resumed) {
    if (Boolean.getBoolean("ccsbue.debugLog")) System.err.println("AUTOLOG begin on=" + on() + " scen=" + scenario);
    if (!on()) return;
    GameModule gm = GameModule.getGameModule(); if (gm == null) return;
    BasicLogger bl = gm.getBasicLogger();
    if (Boolean.getBoolean("ccsbue.debugLog")) System.err.println("AUTOLOG logger=" + bl + " logging=" + (bl != null && bl.isLogging()) + " replaying=" + (bl != null && bl.isReplaying()));
    if (bl == null || bl.isLogging() || bl.isReplaying()) return;
    try {
      File dir = folder(scenario);
      if (!dir.isDirectory() && !dir.mkdirs()) return;
      File f = nextFile(dir);
      VASSAL.command.Command start = gm.getGameState().isGameStarted() ? gm.getGameState().getRestoreCommand() : null;
      if (start == null) {   // a saved game still loading: try again when it has finished
        if (retries++ < 20) { javax.swing.Timer t = new javax.swing.Timer(500, e -> begin(scenario, resumed)); t.setRepeats(false); t.start(); }
        return;
      }
      retries = 0;
      set(bl, "outputFile", f);
      ((List<?>) get(bl, "logOutput")).clear();
      set(bl, "nextUndo", -1);
      startState = gm.encode(start);
      set(bl, "beginningState", start);
      set(bl, "dontUndoPast", 0);
      action(bl, "undoAction", false);
      action(bl, "endLogAction", false);   // the log ends and is saved by itself; no "save the log?" question on closing
      action(bl, "newLogAction", false);
      gm.setGameFile(f.getName(), GameModule.GameFileMode.LOGGING_GAME);
      Object prompt = gm.getPrefs().getValue("promptLogComment");
      try { gm.getPrefs().setValue("promptLogComment", Boolean.FALSE); } catch (RuntimeException ignored) { }
      set(bl, "metadata", new VASSAL.build.module.metadata.SaveMetaData());
      try { if (prompt != null) gm.getPrefs().setValue("promptLogComment", prompt); } catch (RuntimeException ignored) { }
      current = f;
      ccue.vassal.GameFiles.log = () -> current;   // the reasons (.why) and undos (.undo) beside this log (core GameFiles)
      if (!resumed) ccue.vassal.GameFiles.newGame();
      ccue.vassal.ChatLog.saveTo(ccue.vassal.LogNames.beside(f, " chat.txt").toPath());   // the chat, indexed, beside the log
      startTimeline(f, resumed);
      if (onBegin != null) try { onBegin.run(); } catch (RuntimeException ignored) { }
      tellMoved(gm);
      gm.warn(I18n.t("ui.module.autoLog", f.getPath()));
      bl.write();
    } catch (Exception | LinkageError e) {
      current = null;
      if (Boolean.getBoolean("ccsbue.debugLog")) e.printStackTrace();
      gm.warn(I18n.t("ui.module.autoLogFailed", String.valueOf(e.getMessage())));
    }
  }

  // ---- results: the game's timeline and seats beside its log (cc-ue-core docs/results-format.md)
  /** The timeline of the game being logged ("Game NNN.times" / "Game NNN.seats"), or null. */
  static TimelineRecorder timeline;
  static void startTimeline(File f, boolean resumed) {
    CCSBUEModule m = CCSBUEModule.getInstance();
    ccsbue.engine.Game g = m == null ? null : m.game;
    timeline = new TimelineRecorder(f.toPath());
    if (g == null) return;
    if (resumed) timeline.resume(g.historySize()); else timeline.action(g.historySize() - 1, true);
    seats(m, g.historySize() - 1);
  }
  /** An action was applied here: made on this computer (local) or received. */
  static void actionApplied(ccsbue.engine.Game g, boolean local) {
    if (timeline != null && g != null && current != null) timeline.action(g.historySize() - 1, local);
  }
  /** This computer's player holds these sides from this action on (both in hot seat or solo; none as observer). */
  static void seats(CCSBUEModule m, int from) {
    if (timeline == null || m == null) return;
    ccue.engine.Side mine = m.mySide();
    if (mine != null) timeline.seats(Math.max(0, from), mine.name(), "*");
    else if (m.isHotSeat()) for (ccue.engine.Side s : ccue.engine.Side.values()) timeline.seats(Math.max(0, from), s.name(), "*");
  }
  /** This game's log is finished (a restart): the next game is logged in a file of its own. */
  static void end() {
    File f = current;
    ccue.vassal.ChatLog.saveTo(null);
    if (f == null) return;
    flush();
    GameModule gm = GameModule.getGameModule();
    BasicLogger bl = gm == null ? null : gm.getBasicLogger();
    try {
      if (bl != null && f.equals(get(bl, "outputFile"))) {
        ((List<?>) get(bl, "logOutput")).clear();
        set(bl, "outputFile", null); set(bl, "beginningState", null); set(bl, "nextUndo", -1);
        action(bl, "newLogAction", true);
      }
    } catch (Exception ignored) { }
    current = null; startState = null; timeline = null;
  }

  /**
   * Save the log after an action, so it is complete whenever the game is closed: compressed and written in the
   * background by core's LogSaver (as CCA and CCN). VASSAL's own write, made here after every action until now, also
   * started a new Java process each time to tell its Module Manager (Mark's iMac, 3 Dec 2026: one every 1 to 3 seconds);
   * the background write does not (core v0.73.1). The Module Manager is told when the log is written at once
   * ({@link #flush()}: a report, the game closing or restarting).
   */
  static void flushSoon() { flush(true); }
  /** The game's English battle log, each line headed by the index of the action that wrote it. */
  static String battleText(ccsbue.engine.Game g) {
    StringBuilder b = new StringBuilder(); List<String> l = g.log();
    for (int i = 0; i < l.size(); i++) { int k = g.logStep(i); b.append(k < 0 ? "    " : String.format("%4d", k)).append("  ").append(l.get(i)).append('\n'); }
    return b.toString();
  }
  /** Save the log now (a report, the game closing or restarting). */
  static void flush() { flush(false); }
  static void flush(boolean background) {
    if (background && !javax.swing.SwingUtilities.isEventDispatchThread()) { javax.swing.SwingUtilities.invokeLater(() -> flush(true)); return; }
    GameModule gm = GameModule.getGameModule(); if (gm == null || current == null) return;
    { // the battle log beside it ("<log> battle.txt", English, each line with its action index; core GameFiles): at the
      // game's end and when it is closed (before the check below: Vassal may have ended its log first)
      CCSBUEModule mm = CCSBUEModule.getInstance();
      if (mm != null && mm.game != null && mm.game.historySize() > 0 && (!background || mm.game.phase() == ccsbue.engine.Game.Phase.OVER)) ccue.vassal.GameFiles.battleLog(current, battleText(mm.game));
    }
    BasicLogger bl = gm.getBasicLogger();
    try {
      if (bl == null || !current.equals(get(bl, "outputFile"))) { current = null; return; }   // the game was closed or another log begun
      fillOpen(); if (current == null) return;
      if (startState != null) { VASSAL.command.Command b = gm.decode(startState); b.append(CCSBUEModule.timesAll()); set(bl, "beginningState", b); }   // with the game's times as they are now
      // a finished game's files are the ones players share: VASSAL's roster lines carry each player's password, so
      // they are replaced with the side taken (core RosterScrub, v0.13.0). Never while the game is in progress.
      final File f = current;
      Runnable scrub = () -> {
        CCSBUEModule m = CCSBUEModule.getInstance();
        try { if (m != null && m.game != null && m.game.phase() == ccsbue.engine.Game.Phase.OVER) ccue.vassal.RosterScrub.scrubFile(f); } catch (java.io.IOException ignored) { }
      };
      if (background) ccue.vassal.LogSaver.write(bl, scrub, null); else { ccue.vassal.LogSaver.writeNow(bl); scrub.run(); }
    } catch (Exception e) { /* try again after the next action */ }
  }

  private static Field field(String n) throws NoSuchFieldException {   // through core's one door to Vassal's internals (v0.91.0)
    Field f = ccue.vassal.VassalHooks.field("VASSAL.build.module.BasicLogger", n);
    if (f == null) throw new NoSuchFieldException(n);
    return f;
  }
  private static void set(BasicLogger bl, String n, Object v) throws Exception { field(n).set(bl, v); }
  private static Object get(BasicLogger bl, String n) throws Exception { return field(n).get(bl); }
  private static void action(BasicLogger bl, String n, boolean on) throws Exception { Object a = get(bl, n); if (a instanceof javax.swing.Action) ((javax.swing.Action) a).setEnabled(on); }
}
