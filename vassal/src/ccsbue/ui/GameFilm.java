// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccue.engine.Side;
import ccue.results.GameLog;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * A finished game as a film (Mark, 11 Nov 2026: "output the game as a video"). Reads a CCSB UE log or save, replays it
 * one action at a time through the engine, and draws the game screen after each one as a frame: what the players saw,
 * the battle dice included. Writes the frames, an ffmpeg concat list (each frame held for as long as its step needs:
 * a roll longer than a move) and the battle log as subtitles timed to the frames, then runs ffmpeg when it is there.
 *   java -Djava.awt.headless=true -Dccsbue.art=art -cp build/mod:<VASSAL lib>/* ccsbue.ui.GameFilm <log.vlog|.vsav> <out dir>
 *   (-Dw=1920 -Dh=1080; -Dfrom=<action> -Dto=<action> for part of a game; -Dfast=1 halves the holds)
 * Possibly core (cc-ue-core docs/seeding.md): the frame list, holds, subtitles and ffmpeg step know no CCA rules; only
 * {@link #frame} (the screen) and {@link #hold} (what a step is) are the game's.
 */
public final class GameFilm {
  final int w, h; final double speed;
  /** The frame's scale against the 1920 x 1080 layout it is drawn in (films are made at 1440p: core "Films at 1440p"). */
  final double u;
  /** The layout's size: the frame at 1080 lines. */
  final int lw, lh;
  final Standalone s; final GamePanel p;

  GameFilm(Game g, int w, int h, double speed) {
    this.w = w; this.h = h; this.speed = speed; u = h / 1080.0; lw = (int) Math.round(w / u); lh = 1080;
    s = new Standalone(g); p = s.panel = new GamePanel(new Watcher(g)); p.board.film = !SCREEN;
    p.setSize(lw, lh); Standalone.layout(p);
  }

  /** The film's host: it only watches. It never acts (a real player's screen may start a game or move on by itself),
   *  holds no seat, and keeps the battlefield the right way up (the bottom side at the bottom). */
  static final class Watcher implements Controller {
    final Game g; Watcher(Game g) { this.g = g; }
    @Override public Game game() { return g; }
    @Override public boolean canAct(ccue.engine.Side s) { return false; }
    @Override public ccue.engine.Side viewSide() { return ccue.engine.Side.BOTTOM; }
    @Override public void act(Action a) { }
    @Override public void requestUndo() { }
    @Override public void requestOverride(Action a) { }
    @Override public boolean tourWanted() { return false; }
    @Override public boolean isHotSeat() { return false; }
    @Override public boolean isObserver() { return true; }
    @Override public String seats(ccue.engine.Side s) { return ""; }
  }

  /** -Dscreen=1: the whole game screen as a player sees it, instead of the film layout. */
  static final boolean SCREEN = "1".equals(System.getProperty("screen"));
  static final int BAR = 56, CAPTION = 250, CARDS = 300;

  /** The frame: the two sides' bars along the top, the battlefield across the full width, and below it this step's
   *  lines of the battle log with the cards in play beside them (no buttons, hands or prompts: a film, not a screen). */
  /** The film's battle log: the lines of the steps before the one showing (core FilmRun films; a picture for a report
   *  shows its own lines only). */
  final List<String> earlier = new ArrayList<>(); List<String> lastCaption = Collections.emptyList(); boolean rolling;
  /** A film frame: {@code first} when the step's lines are new (the last step's go up the log). */
  BufferedImage frame(List<String> caption, boolean first) {
    rolling = true;
    if (first && caption != lastCaption) { earlier.addAll(lastCaption); if (earlier.size() > 40) earlier.subList(0, earlier.size() - 40).clear(); lastCaption = caption; }
    return frame(caption);
  }
  BufferedImage frame(List<String> caption) {
    p.refresh(); p.setSize(lw, lh); Standalone.layout(p); p.doLayout(); p.validate();
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_3BYTE_BGR);
    Graphics2D gr = im.createGraphics();
    gr.scale(u, u);   // drawn in the 1080-line layout, at the film's size
    gr.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    int w = lw, h = lh;
    if (SCREEN) { p.printAll(gr); gr.dispose(); return im; }
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setColor(GamePanel.DARK); gr.fillRect(0, 0, w, h);
    paint(gr, p.leftBar, 0, 0, w / 2, BAR);
    paint(gr, p.rightBar, w / 2, 0, w - w / 2, BAR);
    paint(gr, p.board, 0, BAR, w, h - BAR - CAPTION);
    int cy = h - CAPTION;
    gr.setColor(GamePanel.PARCH); gr.fillRect(0, cy, w - CARDS, CAPTION);
    paint(gr, p.table, w - CARDS, cy, CARDS, CAPTION);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    if (rolling) {   // a film: the battle log runs on, this step's lines in ink, the lines before them fading
      Font font = new Font(Font.SERIF, Font.PLAIN, 26); gr.setFont(font); FontMetrics fm = gr.getFontMetrics();
      List<String[]> all = new ArrayList<>();
      for (String c : earlier) for (String l : wrap(c, fm, w - CARDS - 60)) all.add(new String[] { "o", l });
      for (String c : caption) for (String l : wrap(c, fm, w - CARDS - 60)) all.add(new String[] { "n", l });
      int max = (CAPTION - 24) / fm.getHeight();
      if (all.size() > max) all = all.subList(all.size() - max, all.size());
      int y = cy + 12 + fm.getAscent();
      for (String[] l : all) { gr.setColor(l[0].equals("n") ? new Color(0x2b2a33) : new Color(0x8a8578)); gr.drawString(l[1], 30, y); y += fm.getHeight(); }
      gr.dispose();
      return im;
    }
    gr.setColor(new Color(0x2b2a33)); int size = 30;
    List<String> lines = new ArrayList<>();
    while (true) {   // the step's lines, wrapped, in the largest type that fits
      Font font = new Font(Font.SERIF, Font.PLAIN, size); FontMetrics fm = gr.getFontMetrics(font);
      lines.clear();
      for (String c : caption) lines.addAll(wrap(c, fm, w - CARDS - 60));
      if (lines.size() * fm.getHeight() <= CAPTION - 30 || size <= 16) { gr.setFont(font); break; }
      size -= 2;
    }
    FontMetrics fm = gr.getFontMetrics(); int max = (CAPTION - 30) / fm.getHeight();
    if (lines.size() > max) lines = lines.subList(lines.size() - max, lines.size());   // the latest lines when a step says a lot
    int y = cy + 15 + fm.getAscent();
    for (String l : lines) { gr.drawString(l, 30, y); y += fm.getHeight(); }
    gr.dispose();
    return im;
  }
  static void paint(Graphics2D g, JComponent c, int x, int y, int cw, int ch) {
    c.setSize(cw, ch); c.doLayout(); Standalone.layout(c);
    Graphics2D sub = (Graphics2D) g.create(x, y, cw, ch); c.printAll(sub); sub.dispose();
  }
  static List<String> wrap(String text, FontMetrics fm, int width) {
    List<String> out = new ArrayList<>(); StringBuilder line = new StringBuilder();
    for (String word : text.split(" ")) {
      if (line.length() > 0 && fm.stringWidth(line + " " + word) > width) { out.add(line.toString()); line.setLength(0); }
      if (line.length() > 0) line.append(' ');
      line.append(word);
    }
    if (line.length() > 0) out.add(line.toString());
    return out;
  }

  /** How long a step's result is held to be read once its animation has played (CCN UE's pace): a moment for the eye,
   *  more for each line and roll, the card read, never long. */
  static double hold(Action a, int newLines, int newRolls, double played) {
    if (newLines == 0 && newRolls == 0) return 0.15;
    double t = 0.7 + 0.45 * newLines + (newRolls > 0 ? 0.6 : 0);
    if (a.type == Action.Type.PLAY_CARD) t += 1.2;   // the card is read
    return Math.max(0.3, Math.min(5.0, t - Math.min(played, 1.5)));
  }

  // ---------------------------------------------------------------- the titles and the end (core FilmCards lines)

  static final String GAME = "Commands & Colors: Samurai Battles", GAME_PROSE = "Commands & Colors Samurai Battles", GAME_DESIGNER = "Richard Borg", PUBLISHER = "GMT Games";
  static final Side[] SIDES = { Side.TOP, Side.BOTTOM };
  /** Who held each side, from -Dplayers ("TOP=name|BOTTOM=name"). */
  static final Map<Side, String> PLAYERS = new EnumMap<>(Side.class);
  static void readPlayers(String spec) {
    if (spec == null) return;
    for (String kv : spec.split("\\|")) { int i = kv.indexOf('='); if (i <= 0) continue;
      try { String n = kv.substring(i + 1).trim(); if (!n.isEmpty()) PLAYERS.put(Side.valueOf(kv.substring(0, i).trim()), n); } catch (IllegalArgumentException e) { } }
  }
  static String designer(Scenario sc) { return sc.designer == null || sc.designer.isEmpty() ? GAME_DESIGNER : sc.designer; }
  /** The scenario's collection, any trailing designer taken off; a community scenario says where it comes from. */
  static String collectionLine(Scenario sc) {
    String c = sc.collection == null ? "" : sc.collection.trim();
    if (c.isEmpty() || c.equalsIgnoreCase("Community") || c.equalsIgnoreCase("Other")) return c.equalsIgnoreCase("Other") ? "" : "commandsandcolors.net";
    if (sc.designer != null && !sc.designer.isEmpty() && c.endsWith(sc.designer)) c = c.substring(0, c.length() - sc.designer.length()).replaceAll("[,\\s\u2013-]+$", "");
    return c;
  }
  static String victoryLine(Game g) {
    int a = g.bannersNeeded(Side.TOP), b = g.bannersNeeded(Side.BOTTOM);
    if (a == b) return a > 0 ? I18n.t("ui.film.target", a) : null;
    return I18n.t("ui.film.targetPair", I18n.t("ui.film.targetSide", I18n.side(g, Side.TOP), a), I18n.t("ui.film.targetSide", I18n.side(g, Side.BOTTOM), b));
  }
  static final String LATE = ccue.film.FilmCards.LATE;
  /** The title card (core "Battle film title card"): battle and date, the sides, the target, the scenario's author, its
   *  collection, then (late) when and who played. */
  static List<String[]> openingLines(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    l.add(new String[] { "T", sc.name.isEmpty() ? sc.code : sc.name });
    if (!sc.date.isEmpty()) l.add(new String[] { "D", sc.date });
    l.add(new String[] { "B", I18n.t("ui.film.armies", I18n.side(g, Side.TOP), I18n.side(g, Side.BOTTOM)) });
    String target = victoryLine(g); if (target != null) l.add(new String[] { "V", target });
    l.add(new String[] { "B", I18n.t("ui.film.scenarioBy", GAME_PROSE, designer(sc)) });
    String coll = collectionLine(sc); if (!coll.isEmpty()) l.add(new String[] { "S", coll });
    long played = Long.getLong("played", 0L);
    if (played > 0) l.add(new String[] { "B", I18n.t("ui.film.played", new java.text.SimpleDateFormat("d MMMM yyyy", Locale.UK).format(new Date(played))), LATE });
    if (PLAYERS.containsKey(Side.TOP) && PLAYERS.containsKey(Side.BOTTOM)) l.add(new String[] { "B", I18n.t("ui.film.playersVs", PLAYERS.get(Side.TOP), PLAYERS.get(Side.BOTTOM)), LATE });
    return l;
  }
  /** The result card, with the battle in a few figures. */
  static List<String[]> resultLines(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    l.add(new String[] { "T", sc.name.isEmpty() ? sc.code : sc.name });
    if (!sc.date.isEmpty()) l.add(new String[] { "D", sc.date });
    int bt = g.banners(Side.TOP), bb = g.banners(Side.BOTTOM);
    String result;
    if (g.phase() == Game.Phase.OVER && g.winner() != null) { Side w = g.winner(); result = I18n.t("ui.film.won", I18n.side(g, w), g.banners(w), g.banners(w.other())); }
    else if (g.phase() == Game.Phase.OVER) result = I18n.t("ui.film.draw", bt, bb);
    else result = I18n.t("ui.film.unfinished", I18n.side(g, Side.TOP), bt, I18n.side(g, Side.BOTTOM), bb);
    l.add(new String[] { "R", result });
    l.add(new String[] { "G", "" });
    for (Side s : SIDES) {   // the battle in figures: units and leaders lost on each side
      int units = 0, leaders = 0;
      for (Piece p : g.pieces()) if (p.side == s && p.gone) { if (p.isLeader()) leaders++; else units++; }
      l.add(new String[] { "B", I18n.t("ui.film.losses", I18n.side(g, s), units, leaders) });
    }
    l.add(new String[] { "S", I18n.t("ui.film.turns", g.turnLabel()) });
    return l;
  }
  /** The credits: the players, the game, the software. */
  static List<String[]> creditLines(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    if (!PLAYERS.isEmpty()) {
      l.add(new String[] { "H", I18n.t("ui.film.players") });
      for (Side s : SIDES) if (PLAYERS.containsKey(s)) l.add(new String[] { "B", I18n.side(g, s) + ": " + PLAYERS.get(s) });
      l.add(new String[] { "G", "" });
    }
    l.add(new String[] { "H", I18n.t("ui.film.creditsGame") });
    l.add(new String[] { "B", I18n.t("ui.film.gameBy", GAME, GAME_DESIGNER, PUBLISHER) });
    l.add(new String[] { "B", I18n.t("ui.film.scenarioCredit", sc.name.isEmpty() ? sc.code : sc.name, designer(sc)) });
    l.add(new String[] { "G", "" });
    l.add(new String[] { "H", I18n.t("ui.film.creditsSoftware") });
    l.add(new String[] { "B", I18n.t("ui.film.softwareUe") });
    l.add(new String[] { "S", I18n.t("ui.film.softwareTools") });
    return l;
  }
  /** The module and version, faint, in the bottom right corner (core "A film carries its module and version"). */
  static void watermark(BufferedImage im, double alpha) {
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    int fs = (int) Math.round(im.getHeight() / 77.0); g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, fs));
    FontMetrics fm = g.getFontMetrics(); String v = System.getProperty("version", ""), t = "ccsb-ue for Vassal" + (v.isEmpty() ? "" : " " + v);
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, alpha))));
    g.setColor(new Color(120, 116, 108));
    g.drawString(t, im.getWidth() - fm.stringWidth(t) - (int) Math.round(12 * im.getHeight() / 1080.0), im.getHeight() - Math.max(3, fm.getDescent() + 4));
    g.dispose();
  }

  // ---------------------------------------------------------------- making it (core FilmRun)

  static final ccue.film.Ffmpeg FFMPEG = new ccue.film.Ffmpeg("ccsbue/film", "ccsbue.ffmpeg");
  /** ffmpeg is installed (checked once per session). */
  public static boolean available() { return FFMPEG.available(); }
  static String ffmpeg() { return FFMPEG.path(); }
  /** The film clock's start (any time: the film runs on it, never on the wall clock). */
  static final long FILM_T0 = 1_000_000_000L;
  static final int RATE = ccue.film.FilmRun.RATE;

  /** Art and scenarios read from the module file (when filming for a module's own Record video). */
  static void useModule(File vmod) throws IOException {
    java.util.zip.ZipFile z = new java.util.zip.ZipFile(vmod);
    Art.setLoader(n -> { try { java.util.zip.ZipEntry e = z.getEntry("images/" + n); return e == null ? null : z.getInputStream(e); } catch (IOException ex) { return null; } });
    Scenarios.setLoader(n -> { try { java.util.zip.ZipEntry e = z.getEntry(n); return e == null ? null : z.getInputStream(e); } catch (IOException ex) { return null; } });
  }

  /** "a-b,c-d": the recorded stretches of the game, by action number (from inclusive, to exclusive); none: all of it. */
  static List<int[]> segments(String spec, int size) {
    List<int[]> l = new ArrayList<>();
    if (spec == null || spec.trim().isEmpty()) { l.add(new int[] { 0, size }); return l; }
    for (String part : spec.split(",")) {
      String[] ab = part.trim().split("-");
      int from = Math.max(0, Math.min(size, Integer.parseInt(ab[0]))), to = ab.length > 1 && !ab[1].isEmpty() ? Math.min(size, Integer.parseInt(ab[1])) : size;
      if (to > from) l.add(new int[] { from, to });
    }
    return l;
  }

  /**
   * java ... ccsbue.ui.GameFilm <log or save> <video file, without extension>
   *   -Dccsbue.vmod=<module> (art and scenarios from it) or -Dccsbue.art=<folder>; -Dsegments=a-b,c-d; -Dw -Dh (2560x1440);
   *   -Dplayers=TOP=a|BOTTOM=b; -Dplayed=<ms>; -Dkeep=1 keeps the working files.
   * Core's film maker (ccue.film.FilmRun, the same running order as every UE module's: titles, each step played out at
   * its true speed on the film clock then held to be read, the result, the credits, subtitles and the sound track); this
   * game supplies its board, its steps and its lines (Host). Prints STAGE/PROGRESS lines as it goes and "VIDEO <file>".
   */
  public static void main(String[] a) {
    try { run(a); }
    catch (Throwable t) { System.out.println("ERROR " + t); t.printStackTrace(System.out); System.exit(1); }   // never left hanging (Swing threads)
  }
  static void run(String[] a) throws Exception {
    if (System.getProperty("ccsbue.vmod") != null) useModule(new File(System.getProperty("ccsbue.vmod")));
    else Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    readPlayers(System.getProperty("players"));
    GameLog log = GameLog.read(Paths.get(a[0]), "CCSBUES", "CCSBUEA");
    if (log == null) { System.out.println("ERROR no CCSB UE game in " + a[0]); System.exit(2); }
    String text = Scenarios.text(log.scenarioRef);
    if (text == null) { System.out.println("ERROR unknown scenario " + log.scenarioRef); System.exit(2); }
    if (System.getProperty("played") == null) System.setProperty("played", String.valueOf(new File(a[0]).lastModified()));
    String ff = ffmpeg();
    if (ff == null) { System.out.println("ERROR ffmpeg is not installed"); System.exit(1); }
    File base = new File(a[1]);
    int w = Integer.getInteger("w", 2560) & ~1, h = Integer.getInteger("h", 1440) & ~1;
    Scenario sc = Scenario.parse(text);
    List<Object[]> heard = new ArrayList<>(); Sounds.heardInFilm = heard;
    ccue.show.Clock.startFilm(FILM_T0); ccue.ui.CloseUpCamera.clock = ccue.show.Clock::now;
    Game g = new Game(sc, new Random(0));
    final GameFilm[] f = new GameFilm[1];
    SwingUtilities.invokeAndWait(() -> f[0] = new GameFilm(g, w, h, 1));
    ccue.film.FilmRun run = new ccue.film.FilmRun(new Host(f[0], sc, log.history, heard), ccue.film.FilmStyle.ccn().withProperties(), ff);
    double length;
    try { length = run.run(base); }
    catch (ccue.film.FilmRun.Failed e) { System.out.println("ERROR " + e.getMessage()); System.exit(1); return; }
    Sounds.heardInFilm = null;
    System.out.println("VIDEO " + new File(base.getPath() + ".mp4").getAbsolutePath() + " " + Math.round(length) + " s");
    System.exit(0);
  }

  /** What this game gives core's film run: its board as filmed, the film clock, what a step is, its lines and sounds. */
  static final class Host implements ccue.film.FilmRun.Host {
    final GameFilm f; final Game g; final Scenario sc; final List<String> hist; final List<Object[]> heard;
    Host(GameFilm f, Scenario sc, List<String> hist, List<Object[]> heard) { this.f = f; this.g = f.s.game; this.sc = sc; this.hist = hist; this.heard = heard; }
    Game g() { return f.s.game; }
    final class CStep extends ccue.film.FilmRun.Step {
      Action act; int lines, rolls;
      CStep(int next, List<String> caption) { super(next, caption); }
    }
    @Override public int width() { return f.w; }
    @Override public int height() { return f.h; }
    @Override public double u() { return f.u; }
    @Override public int boardTop() { return (int) Math.round(BAR * f.u); }
    @Override public int stripY() { return f.h - (int) Math.round(CAPTION * f.u); }
    @Override public long t0() { return FILM_T0; }
    @Override public long now() { return ccue.show.Clock.now(); }
    @Override public void advance(long ms) { ccue.show.Clock.advance(ms); }
    @Override public boolean tick() { return f.p.board.filmTick(); }
    @Override public boolean pending() { return ccue.show.Clock.pending(); }
    @Override public boolean drawingOn() { return f.p.board.busy() || f.p.board.diceMoving(); }
    @Override public void held() { }
    @Override public boolean reading() { return false; }
    @Override public BufferedImage frame(List<String> caption, boolean first) { return f.frame(caption, first); }
    @Override public BufferedImage openingFrame() { BufferedImage im = f.frame(Collections.emptyList(), false); f.p.board.filmTick(); return im; }
    @Override public BufferedImage endFrame() { f.earlier.clear(); f.lastCaption = Collections.emptyList(); return f.frame(Collections.emptyList(), false); }
    @Override public void battleBegins() { }
    @Override public ccue.film.FilmRun.Tour tour() { return null; }
    @Override public int size() { return hist.size(); }
    @Override public int turn(int at) { return Integer.parseInt(g().turnLabel()); }
    /** The scenario set out: the steps before the first card, order, move or attack, applied unseen. */
    @Override public int opening() {
      int applied = 0;
      while (applied < hist.size()) {
        Action.Type t = Action.decode(hist.get(applied)).type;
        if (t == Action.Type.PLAY_CARD || t == Action.Type.ORDER || t == Action.Type.MOVE || t == Action.Type.ATTACK) break;
        g().applyRecorded(Action.decode(hist.get(applied++)));
      }
      return applied;
    }
    @Override public List<int[]> stretches() { return segments(System.getProperty("segments"), hist.size()); }
    /** A stretch left out (a recording made in parts): applied unseen; the headline says which turn the film takes up. */
    @Override public ccue.film.FilmRun.Interlude skip(int at, int to) {
      while (at < to) g().applyRecorded(Action.decode(hist.get(at++)));
      return new ccue.film.FilmRun.Interlude(Collections.singletonList(I18n.t("ui.film.resume", g().turnLabel())), Collections.emptyList());
    }
    @Override public void beginInterlude(ccue.film.FilmRun.Interlude i, long ms) { f.p.refresh(); f.p.board.filmTick(); }
    @Override public void endInterlude() { }
    /** One step: the action applied (a run of orders as one step, as CCN's and CCA's films), its log lines the strip's. */
    @Override public ccue.film.FilmRun.Step play(int at) {
      Game gm = g(); int applied = at, lines0 = gm.logMsgs().size(), rolls0 = gm.rolls.size();
      Action act = Action.decode(hist.get(applied++));
      gm.applyRecorded(act);
      while ((act.type == Action.Type.ORDER || act.type == Action.Type.UNORDER) && applied < hist.size()) {
        Action nx = Action.decode(hist.get(applied)); if (nx.type != Action.Type.ORDER && nx.type != Action.Type.UNORDER) break;
        gm.applyRecorded(nx); applied++;
      }
      List<String> caption = new ArrayList<>();
      for (int k = lines0; k < gm.logMsgs().size(); k++) {
        String line = Text.EN.render(gm, gm.logMsgs().get(k)).replaceAll("\\s+", " ").trim();
        if (!line.isEmpty()) caption.add(line);
      }
      CStep s = new CStep(applied, caption); s.act = act; s.lines = caption.size(); s.rolls = gm.rolls.size() - rolls0;
      return s;
    }
    @Override public void begin(ccue.film.FilmRun.Step s) { }
    @Override public void settle(ccue.film.FilmRun.Step s) { }
    @Override public double hold(ccue.film.FilmRun.Step st, double played) { CStep s = (CStep) st; return GameFilm.hold(s.act, s.lines, s.rolls, played); }
    @Override public List<String[]> openingLines() { return GameFilm.openingLines(g()); }
    @Override public List<String[]> resultLines() { return GameFilm.resultLines(g()); }
    @Override public List<String[]> creditLines() { return GameFilm.creditLines(g()); }
    /** No period music yet for Samurai Battles: the film has its battle sounds only. */
    @Override public String music(String kind, String not) { return null; }
    @Override public float musicDb() { return -14f; }
    @Override public List<Object[]> heard() { return heard; }
    @Override public float[] decode(String name, int rate) { byte[] d = Sounds.data(name); return d == null ? null : ccue.film.SoundMix.decode(d, rate); }
    @Override public void mark(BufferedImage im, double alpha, double scale) { watermark(im, alpha); }
    @Override public String title() { return sc.name.isEmpty() ? sc.code : sc.name + (sc.date.isEmpty() ? "" : " - " + sc.date); }
  }
}
