// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;
import ccue.ui.Magnifier;
import ccue.engine.Side;

import ccue.engine.Side;
import ccsbue.engine.*;
import ccsbue.engine.Action;
import ccsbue.engine.Board.*;
import ccsbue.engine.Decision.Kind;
import ccsbue.engine.Types.*;
import ccsbue.ui.ViewOptions.Opt;
import ccue.ui.LosThread;
import ccue.ui.ProjectingGraphics;
import ccue.ui.TiltView;
import ccue.engine.Msg;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The battlefield: the GMT board, terrain tiles, the blocks, highlights, arrows, dice and combat animation. */
public final class BoardCanvas extends JComponent {
  /** Markers stand off highlights (core MarkerContrast, v0.67.0): CCSB's battlefield is a light sage field (about
   *  #b5b698 on average) with brown and green tiles, so marker edges are a deep ink brown and shadows a little firmer
   *  than core's default. */
  static { ccue.ui.MarkerContrast.palette = new ccue.ui.MarkerContrast.Palette(new Color(0x1f1a0c), new Color(0, 0, 0, 105)); }
  static final double R = 75, SQ3 = Math.sqrt(3);
  /** The CCSB module's board (FullBoard3, cropped to 1850 × 1500): hex centres x = 116 + 147.4 (c−1) on odd rows,
   *  189.7 + 147.4 (c−1) on even rows, y = 112 + 127.6 (r−1). In doubled x: x0 + x·xstep. */
  static final String BOARD_ART = "FullBoard3.png";
  static final double ART_W = 1850, ART_H = 1500, X0 = 42.3, XSTEP = 73.7, Y1 = 112, YSTEP = 127.6, S = R / (YSTEP / 1.5);
  /** Side-colour bands above and below the board art, with the army names. */
  static final double BAND = 28;
  /** Board units per art pixel for the blocks: foot 90 px, cavalry 100, elephants and chariots 110, leaders 57. */
  static final double BLOCK = 0.56;
  static final Color FRAME = new Color(0x2b2a33);

  /** A side's block colour (the scenario's colour=), toned for bands and text. */
  public static Color colour(String name) {
    if (name == null) return new Color(0x6f6f6f);
    switch (name) {
      case "gray": return new Color(0x77777a); case "brown": return new Color(0x7a4f33); case "blue": return new Color(0x3d64c4);
      case "tan": return new Color(0xa0804f); case "purple": return new Color(0x6a3f8f); case "green": return new Color(0x3f7a38);
      case "red": return new Color(0xa3282a); case "orange": return new Color(0xc0661a); default: return new Color(0x6f6f6f);
    }
  }
  /** The Victory Banner block of a side's army (its art prefix). */
  public static BufferedImage bannerImage(Game gm, Side s) { return Art.get(s == Side.TOP ? "RedBanner100.png" : "BlueBanner100.png"); }
  /** The side's emblem in the status strip: its banner. */
  public static BufferedImage sideEmblem(Game gm, Side s) { return bannerImage(gm, s); }
  /** The board art, cropped to the playing area (the module's image carries a margin on the right). */
  static BufferedImage boardArt() {
    BufferedImage src = Art.get(BOARD_ART);
    if (src == null) return null;
    if (cleanFor == src) return clean;
    double k = src.getHeight() / ART_H;   // art pixels per board-art unit
    int w = (int) Math.min(src.getWidth(), Math.round(ART_W * k)), h = (int) Math.min(src.getHeight(), Math.round(ART_H * k));
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); g.drawImage(src, 0, 0, null);
    // without the printed flank letters (the big red and blue L and R in the side borders, two each side; Mark, 31 Dec 2026,
    // as Medieval 0.0.141): each letter's patch of border is covered by the same border two hex rows away (the border repeats
    // every two rows, 2 x YSTEP), so no seam shows
    int p = (int) Math.round(2 * YSTEP * k);
    int[][] boxes = { { 24, 448, 102, 541, p }, { 1762, 447, 1828, 541, p }, { 24, 959, 90, 1053, -p }, { 1749, 955, 1826, 1048, -p } };   // art units: x0, y0, x1, y1, source shift
    for (int[] b : boxes) {
      int x0 = (int) Math.round(b[0] * k), y0 = (int) Math.round(b[1] * k), x1 = (int) Math.round(b[2] * k), y1 = (int) Math.round(b[3] * k);
      g.drawImage(feathered(src.getSubimage(x0, y0 + b[4], x1 - x0, y1 - y0), (int) Math.round(10 * k)), x0, y0, null);
    }
    g.dispose();
    clean = im; cleanFor = src;
    return im;
  }
  private static BufferedImage clean, cleanFor;
  /** The patch with its edges fading out over f pixels, so the parchment's grain shows no edge. */
  static BufferedImage feathered(BufferedImage p, int f) {
    int w = p.getWidth(), h = p.getHeight(); BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
      int d = Math.min(Math.min(x, w - 1 - x), Math.min(y, h - 1 - y));
      int a = f <= 0 || d >= f ? 255 : 255 * d / f;
      o.setRGB(x, y, (a << 24) | (p.getRGB(x, y) & 0xFFFFFF));
    }
    return o;
  }

  final GamePanel panel;
  final Controller c;
  boolean flipped;
  public void setFlipped(boolean f) { flipped = f; repaint(); }
  Integer selected;            // piece selected to move or battle
  Hex hover;
  /** A Command card played, landed over its section (standards, "A card played lands where it acts"). */
  final CardLanding landing = new CardLanding(this);
  /** A Command card of that side still on show on this screen (core CardLanding.showing). */
  public boolean cardShowing(Side s) { return landing.showing(x -> x == s); }
  /** Test harness: point at a hex. */
  public void hoverForTest(Hex h) { hover = h; }
  /** Test harness: put every landed card away, as a click does. */
  /** The harness's check of the tilted battlefield: "tilted=<on> hits=<a>/<b> round=<worst board-unit error>", where a of
   *  the b occupied hexes are found again by a click at their pieces' foot (or meet a piece standing in front), and round is toBoard(toScreen(p)) - p. */
  /** Tests: for every piece moved this turn, the "where it came from" trail goes through the hexes of its recorded way
   *  (a move's legal route, then any retreat), never a straight jump: {checked, bent, wrong}. */
  public int[] trailCheckForTest() {
    Game gm = g(); int[] r = new int[3]; if (gm == null) return r;
    for (Piece p : gm.pieces()) {
      List<Hex> w = cameFromWay(gm, p), rec = gm.route(p.id);
      if (w == null || rec == null || !rec.get(0).equals(turnStart.get(p.id))) continue;
      r[0]++; if (w.size() - 1 > Board.distance(w.get(0), w.get(w.size() - 1))) r[1]++;
      boolean ok = w.equals(rec);
      for (int i = 1; i < w.size(); i++) if (Board.distance(w.get(i - 1), w.get(i)) != 1) ok = false;
      if (!ok) { r[2]++; if (Boolean.getBoolean("trailWhy")) System.err.println("TRAILWRONG " + p.id + " step " + gm.historySize() + " drawn " + w + " recorded " + rec); }
    }
    return r;
  }
  public String tiltCheckForTest() {
    Game gm = g(); if (gm == null) return "no game";
    int n = 0, hit = 0; double worst = 0;
    for (Hex h : gm.board.allHexes()) {
      Point2D c0 = centre(h), s0 = toScreen(c0.getX(), c0.getY()), back = toBoard(s0.getX(), s0.getY());
      worst = Math.max(worst, back.distance(c0));
      if (gm.unitAt(h) == null) continue;
      n++; Point at = new Point((int) Math.round(s0.getX()), (int) Math.round(s0.getY() - 2));
      Hex got = hexAt(at);   // or a piece standing in front of it, nearer the player, whose picture covers that spot
      if (h.equals(got) || got != null && gm.unitAt(got) != null && centre(got).getY() > c0.getY()) hit++;
    }
    return "tilted=" + tilting() + " hits=" + hit + "/" + n + " round=" + String.format(java.util.Locale.ROOT, "%.4f", worst);
  }
  public void sendOffAllForTest() { landing.sendOffAll(); }
  public Point2D toScreenForTest(double x, double y) { return toScreen(x, y); }
  /** A single click on a hex, as the player's (tests). */
  public void clickForTest(Hex h) { click(h, new MouseEvent(this, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 1, 1, 1, false, MouseEvent.BUTTON1)); }
  public Integer selectedForTest() { return selected; }
  double scale = 1, ox, oy;
  final Map<Integer, Hex> turnStart = new HashMap<>();
  int turnSeen = -1;
  /** The game the turn-start positions belong to (its scenario and first step): another game starts them afresh, while
   *  the same game rebuilt by an undo, a resync or a reload keeps them. */
  Game gameSeen; String gameKey; boolean keyBeforeStart;
  String overrideMovePiece;    // piece id awaiting an override destination click
  String manualMovePiece;      // #32: piece id awaiting its Manual destination click
  Integer manualDrag; Point manualDragAt;   // #32: a piece dragged in Manual (a unit; with Shift, its Leader)
  Integer manualAttacker;      // #32: Attack… in Manual, waiting for the target's click
  /** The piece at h that this player may drag in Manual (Shift: the Leader), or null. */
  Piece manualPiece(Hex h, MouseEvent e) {
    Game gm = g(); if (gm == null || h == null || panel == null || gm.historySize() == 0) return null;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h), p = e.isShiftDown() && l != null ? l : u != null ? u : l;
    return p != null && gm.manual(p.side) && c.canAct(p.side) ? p : null;
  }
  final Set<Integer> aids = new LinkedHashSet<>();   // units with a pinned aid
  Point lastMouse = new Point();
  final List<CombatAnim> anims = new ArrayList<>();
  final javax.swing.Timer animTimer = new javax.swing.Timer(33, e -> { anims.removeIf(CombatAnim::done); if (anims.isEmpty()) ((javax.swing.Timer) e.getSource()).stop(); repaint(); });
  private int rollsSeen = -1; private Game rollsGame; private Object rollsFirst;

  // ---------------------------------------------------------------- move animation (hex by hex)

  final Map<Integer, Hex> lastPos = new HashMap<>();
  int lastPosHistory = -1, lastLogSize = -1;
  /** A forced retreat is announced (core standard "A forced retreat is announced", v0.67.0): the unit ringed and its one
   *  way drawn for {@link #FORCED_MS} before it moves. pieceId -> {path of hexes, start time of the slide}. */
  final Map<Integer, Object[]> forced = new HashMap<>();
  static final int FORCED_MS = 1500;
  /** pieceId -> {path of hex centres, start time} */
  final Map<Integer, Object[]> moving = new HashMap<>();
  static final int HEX_MS = 230;
  final javax.swing.Timer moveTimer = new javax.swing.Timer(30, e -> {
    long now = ccue.show.Clock.now();
    moving.values().removeIf(m -> now - (Long) m[1] > (long) HEX_MS * (((List<?>) m[0]).size() - 1));
    forced.values().removeIf(m -> now > (Long) m[1]);
    if (moving.isEmpty() && forced.isEmpty()) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  // ---------------------------------------------------------------- lost blocks lift away and fade

  final Map<Integer, Integer> lastBlocks = new HashMap<>();
  /** {image, x, y, start ms, scale} */
  final List<Object[]> losses = new ArrayList<>();
  static final int LOSS_MS = 1100;
  final javax.swing.Timer lossTimer = new javax.swing.Timer(30, e -> {
    long now = ccue.show.Clock.now();
    losses.removeIf(o -> now - (Long) o[3] > LOSS_MS + 400);
    if (losses.isEmpty()) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  void noteLosses(Game gm, boolean animate) {
    for (Piece p : gm.pieces()) {
      if (p.isLeader()) continue;
      int now = p.gone ? 0 : p.blocks; Integer was = lastBlocks.get(p.id);
      Hex at = p.hex != null ? p.hex : lastPos.get(p.id);
      if (animate && was != null && now < was && at != null && (ViewOptions.on(Opt.ANIMATION) || closeUp())) {
        BufferedImage fig = figArt(p);
        BufferedImage im = fig != null ? fig : art(p);
        if (im != null) {
          Point2D c = centre(at);
          double sc = fig != null ? figHeight(p) / fig.getHeight() : BLOCK;   // figures: the lost group, at its board size
          for (int k = 0; k < was - now; k++) {
            double ox = (k - (was - now - 1) / 2.0) * R * 0.35;
            losses.add(new Object[] { im, c.getX() + ox, c.getY() + R * 0.1, ccue.show.Clock.now() + k * 180L, sc });
          }
          lossTimer.start();
        }
      }
      lastBlocks.put(p.id, now);
    }
  }
  void paintLosses(Graphics2D g0) {
    long now = ccue.show.Clock.now();
    for (Object[] o : losses) {
      double t = (now - (Long) o[3]) / (double) LOSS_MS; if (t < 0) continue;
      t = Math.min(1, t);
      BufferedImage im = (BufferedImage) o[0]; double sc = (Double) o[4];
      double w = im.getWidth() * sc, h = im.getHeight() * sc, x = (Double) o[1], y = (Double) o[2];
      Graphics2D g = (Graphics2D) g0.create();
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.max(0, 1 - Math.max(0, t - 0.35) / 0.65)));
      g.translate(x, y - 40 * t); double z = 1 + 0.25 * t;
      g.drawImage(im, (int) (-w * z / 2), (int) (-h * z / 2), (int) (w * z), (int) (h * z), null);
      g.dispose();
    }
  }

  /** Called on refresh: pieces that changed hex since the last refresh slide there hex by hex. */
  void animateMoves() {
    Game gm = g(); if (gm == null) return;
    int hs = gm.historySize();
    offBoard.refresh();
    boolean small = lastPosHistory >= 0 && hs > lastPosHistory && hs - lastPosHistory <= 3;
    noteLosses(gm, small);
    Map<Integer, List<Hex>> forcedNow = small ? forcedRetreats(gm, lastPosHistory, lastLogSize) : Collections.emptyMap();
    if (small && ViewOptions.on(Opt.MOVE_ANIM)) {
      long now = ccue.show.Clock.now();
      for (Piece p : gm.pieces()) {
        Hex was = lastPos.get(p.id);
        if (p.gone || p.hex == null || was == null || was.equals(p.hex)) continue;
        List<Hex> way = forcedNow.get(p.id);
        if (way == null) for (Map.Entry<Integer, List<Hex>> f : forcedNow.entrySet()) { Piece u = gm.piece(f.getKey()); if (u != null && p.isLeader() && u.hex != null && u.hex.equals(p.hex)) way = f.getValue(); }   // its attached leader goes with it
        long start = way != null ? now + FORCED_MS : now;
        if (way == null || !way.get(0).equals(was)) way = recordedWay(gm, p, was);   // the legal route the engine recorded (core standard)
        List<Point2D> pts = new ArrayList<>(); for (Hex h : way != null && way.get(0).equals(was) ? way : hexPath(gm, was, p.hex, p)) pts.add(centre(h));
        moving.put(p.id, new Object[] { pts, start });
      }
      for (Map.Entry<Integer, List<Hex>> f : forcedNow.entrySet()) {
        forced.put(f.getKey(), new Object[] { f.getValue(), now + FORCED_MS });
        Piece u = gm.piece(f.getKey());
        if (panel != null && u != null) panel.forcedNotice(I18n.t("ui.retreat.forced", I18n.piece(gm, u), f.getValue().size() - 1), FORCED_MS);
      }
      if (!moving.isEmpty()) moveTimer.start();
    }
    lastPos.clear(); for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) lastPos.put(p.id, p.hex);
    lastPosHistory = hs; lastLogSize = gm.logMsgs().size();
  }
  /** Retreats in the steps since {@code fromStep} that nobody chose (no flags or retreat step answered by a player: one
   *  way open, or none to ignore), by unit, with the hexes passed through (start first). */
  static Map<Integer, List<Hex>> forcedRetreats(Game gm, int fromStep, int fromLog) {
    Map<Integer, List<Hex>> out = new LinkedHashMap<>();
    if (fromLog < 0 || fromStep < 0) return out;
    List<String> h = gm.encodedHistory();
    for (int i = fromStep; i < h.size(); i++) {
      Action.Type t = Action.decode(h.get(i)).type;
      if (t == Action.Type.RETREAT || t == Action.Type.IGNORE_FLAGS || t == Action.Type.RESPOND && h.get(i).contains("NRET")) return out;   // a player chose
    }
    List<Msg> log = gm.logMsgs();
    Set<Integer> must = new HashSet<>();
    for (int i = fromLog; i < log.size(); i++) {
      Msg m = log.get(i);
      if (m.key.equals("log.mustRetreat") && m.args.length > 0 && m.args[0] instanceof Msg.P) must.add(((Msg.P) m.args[0]).id);
      if (m.key.equals("log.retreats") && m.args.length >= 3 && m.args[0] instanceof Msg.P && m.args[1] instanceof Hex && m.args[2] instanceof Hex) {
        int id = ((Msg.P) m.args[0]).id;
        if (!must.contains(id)) continue;
        List<Hex> way = out.computeIfAbsent(id, k -> new ArrayList<>());
        if (way.isEmpty()) way.add((Hex) m.args[1]);
        way.add((Hex) m.args[2]);
      }
    }
    return out;
  }
  /** The part of piece p's recorded way this turn from {@code was} to where it is now, or null (core standard "A move is
   *  drawn along a legal route": the route the engine found as the move was made). */
  static List<Hex> recordedWay(Game gm, Piece p, Hex was) {
    List<Hex> r = gm.route(p.id);
    if (r == null || p.hex == null || !r.get(r.size() - 1).equals(p.hex)) return null;
    int i = r.lastIndexOf(was);
    return i < 0 || i == r.size() - 1 ? null : new ArrayList<>(r.subList(i, r.size()));
  }
  /** The hexes the "where it came from" trail passes through for piece p: its recorded way this turn from where it stood
   *  at the turn's start (the move's route, then ground taken or a retreat), or null when none is drawn. */
  List<Hex> cameFromWay(Game gm, Piece p) {
    Hex s = turnStart.get(p.id);
    if (p.gone || p.hex == null || s == null || s.equals(p.hex)) return null;
    List<Hex> w = recordedWay(gm, p, s);
    return w != null ? w : Arrays.asList(s, p.hex);   // a step the engine did not make as a move (a correction): straight
  }
  /** A plausible route for the animation: shortest path over passable hexes not held by other units. */
  static List<Hex> hexPath(Game gm, Hex from, Hex to, Piece p) {
    Map<Hex, Hex> prev = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>(); prev.put(from, from); q.add(from);
    while (!q.isEmpty()) {
      Hex h = q.poll(); if (h.equals(to)) break;
      for (Hex n : gm.board.neighbours(h)) {
        if (prev.containsKey(n)) continue;
        if (!n.equals(to) && (gm.board.terrain(n).impassable() || (gm.unitAt(n) != null && gm.unitAt(n) != p))) continue;
        prev.put(n, h); q.add(n);
      }
    }
    LinkedList<Hex> path = new LinkedList<>();
    if (!prev.containsKey(to)) { path.add(from); path.add(to); return path; }
    for (Hex h = to; ; h = prev.get(h)) { path.addFirst(h); if (h.equals(from)) break; }
    return path;
  }
  /** A moving piece's stride (core ccue.ui.Stride, standards "stride.core"; Mark 3 Dec 2026: figures' legs move as they
   *  move and retreat): {hexes covered, eased as it is drawn; the route's hexes}, or null when it is not moving. */
  double[] strideAt(int id) {
    Object[] m = moving.get(id); if (m == null) return null;
    int hexes = Math.max(1, ((List<?>) m[0]).size() - 1);
    return new double[] { ccue.ui.Stride.travelled((ccue.show.Clock.now() - (Long) m[1]) / (double) HEX_MS, hexes), hexes };
  }
  /** Where a moving piece is drawn now (null when it is not animating). */
  Point2D movingAt(int id) {
    Object[] m = moving.get(id); if (m == null) return null;
    @SuppressWarnings("unchecked") List<Point2D> pts = (List<Point2D>) m[0];
    if (pts.size() < 2) return null;
    double t = (ccue.show.Clock.now() - (Long) m[1]) / (double) HEX_MS;
    if (t < 0) return pts.get(0);   // announced first (a forced retreat): it waits on its hex
    int i = Math.min(pts.size() - 2, (int) t); if (i < 0) return pts.get(0);
    double f = Math.min(1, t - i);
    f = f * f * (3 - 2 * f);
    Point2D a = pts.get(i), b = pts.get(i + 1);
    return new Point2D.Double(a.getX() + (b.getX() - a.getX()) * f, a.getY() + (b.getY() - a.getY()) * f);
  }

  /** A film (core FilmRun) moves the animations on itself, on the film clock: what the timers do, done at the clock's
   *  time (the timers stay stopped). True while anything still moves. */
  public boolean filmTick() {
    long now = ccue.show.Clock.now();
    moving.values().removeIf(m -> now - (Long) m[1] > (long) HEX_MS * (((List<?>) m[0]).size() - 1));
    forced.values().removeIf(m -> now > (Long) m[1]);
    losses.removeIf(o -> now - (Long) o[3] > LOSS_MS + 400);
    anims.removeIf(CombatAnim::done);
    if (camera.active()) { camera.timer().stop(); camera.tick(); }
    for (javax.swing.Timer t : new javax.swing.Timer[] { animTimer, moveTimer, lossTimer, diceTimer }) t.stop();
    return busy() || camera.active() || diceMoving();
  }
  /** Delayed combat animations still to start. */
  int pendingAnims;
  /** Something is still being animated (moves, combat volleys, lost blocks): the battlefield must not be turned yet. */
  public boolean busy() { return !film && stepsWaiting.getAsBoolean() || animating(); }
  /** Something still moving, falling or being shown on the board (the step queue's gate). */
  public boolean animating() { return !anims.isEmpty() || !moving.isEmpty() || !forced.isEmpty() || !losses.isEmpty() || pendingAnims > 0 || camera.active(); }
  /** Steps from the other player are waiting their turn (CCSBUEModule.showQueue): the board counts as busy meanwhile. */
  public static java.util.function.BooleanSupplier stepsWaiting = () -> false;
  /** The board has taken in the game's last step (its position was read after it). */
  public boolean caughtUp() { Game gm = g(); return gm == null || lastPosHistory == gm.historySize(); }

  void animateNewRolls() {
    Game gm = g(); if (gm == null) return;
    int n = gm.rolls.size();
    // dice already seen are not thrown again (core DiceSeen, v0.142.0; standard): a game rebuilt with the same first
    // action and the same rolls (the table's copy, a resync, an undo with no dice) is the same table
    Object first = gm.historySize() == 0 ? null : gm.encodedHistory().get(0);
    boolean same = gm == rollsGame || ccue.ui.DiceSeen.sameTable(rollsFirst, first, rollsSeen, n);
    int what = ccue.ui.DiceSeen.decide(same, rollsSeen, n, false);
    rollsGame = gm; rollsFirst = first;
    if (what != ccue.ui.DiceSeen.NEW || !(ViewOptions.on(Opt.ANIMATION) || ViewOptions.on(Opt.BATTLE_CLOSEUP))) { rollsSeen = n; return; }
    long delay = 0; boolean cuAsked = false;
    for (int i = rollsSeen; i < n; i++) {
      CombatAnim a = CombatAnim.of(gm, gm.rolls.get(i), this::centre);
      if (a == null) continue;
      if (!cuAsked) {   // the battle close-up (as CCN UE 0.1.154): the board zooms in on the two units, then the fire begins
        cuAsked = true; boolean was = !camera.active(); closeUpStart(a.from, a.to);
        if (was && camera.zoomingIn()) delay = CU_IN;
      }
      if (delay == 0) anims.add(a);
      else { pendingAnims++; ccue.show.Clock.later((int) delay, () -> { pendingAnims--; anims.add(a.again()); if (!ccue.show.Clock.filming()) animTimer.start(); }); }
      delay += 900;
    }
    rollsSeen = n;
    camera.holdUntil(ccue.show.Clock.now() + delay + CombatAnim.DUR + CU_HOLD);
    if (!anims.isEmpty()) animTimer.start();
  }

  /**
   * The battle close-up (Mark, 17 Nov 2026: CCN UE's combat animation ideas; CCN UE 0.1.154): for each attack (missile
   * fire, close combat, battle back, First Strike) the battlefield zooms in on the two units, shows them as figures with
   * the fire and the lost blocks, holds a moment and goes back to the view the player had. Leader checks and retreats
   * keep the player's own display. A wheel zoom, a drag or a zoom button meanwhile leaves the view where it is.
   */
  /** The close-up's camera (core CloseUpCamera; standards "Combat zoom", as CCA UE and CCN UE): zoom in, hold, back to the
   *  player's own view; or, with the blocks view, the map left as it is and the battle shown beside it as two pictures,
   *  a duel panel or a circle (Display › Close-up style). */
  final ccue.ui.CloseUpCamera camera = new ccue.ui.CloseUpCamera(new ccue.ui.CloseUpCamera.View() {
    @Override public double zoom() { return userZoom; }
    @Override public double panX() { return panX; }
    @Override public double panY() { return panY; }
    @Override public void set(double z, double px, double py) { userZoom = z; panX = px; panY = py; layoutView(); }
    @Override public int width() { return getWidth(); }
    @Override public int height() { return getHeight() - shelfH(); }
    @Override public double boardW() { return BoardCanvas.this.boardW(); }
    @Override public double boardH() { return BoardCanvas.this.boardH(); }
    @Override public double hexR() { return R; }
    @Override public void repaint() { BoardCanvas.this.repaint(); }
  }, () -> !anims.isEmpty() || pendingAnims > 0 || lossTimer.isRunning());
  static final int CU_IN = ccue.ui.CloseUpCamera.IN_MS, CU_HOLD = ccue.ui.CloseUpCamera.HOLD_MS;
  boolean closeUp() { return camera.active(); }
  /** The close-up is a picture over the map (not the map zoomed in). */
  boolean vignette() { return camera.active() && camera.mode != ccue.ui.CloseUpCamera.Mode.ZOOM; }
  /** The board is being painted inside the close-up's picture. */
  boolean inVignette;
  void closeUpStart(Point2D a, Point2D b) {
    if (!ViewOptions.on(Opt.BATTLE_CLOSEUP) || getWidth() <= 0 || getHeight() <= 0 || a == null || b == null) return;
    if (tilting()) return;   // tilted: no close-up (its pictures and zoom are laid out on the flat board); the fight plays on the battlefield
    // figures: the map itself zooms in on the fight; blocks: the style chosen (Mark, 22 Nov 2026, as CCA UE)
    boolean near = a.distance(b) <= R * Math.sqrt(3) * 2.2;
    String st = ViewOptions.on(Opt.FIGURES) ? "ZOOM" : ViewOptions.closeUpStyle();
    ccue.ui.CloseUpCamera.Mode m = "PAIR".equals(st) ? (near ? ccue.ui.CloseUpCamera.Mode.SPAN : ccue.ui.CloseUpCamera.Mode.PAIR)
        : "DUEL".equals(st) ? ccue.ui.CloseUpCamera.Mode.DUEL : "VIGNETTE".equals(st) ? ccue.ui.CloseUpCamera.Mode.VIGNETTE : ccue.ui.CloseUpCamera.Mode.ZOOM;
    if (m == ccue.ui.CloseUpCamera.Mode.ZOOM && !ViewOptions.on(Opt.WHEEL_ZOOM)) return;
    if (!camera.active()) { camera.mode = m; camera.crowd = this::crowdIn; duelNames(a, b); }
    camera.start(a, b, CombatAnim.DUR);
    Magnifier.hide();
  }
  /** The player zoomed or moved the map: the close-up ends at once, back on the view the player had. */
  void closeUpCancel() { camera.cancel(); }
  /** The duel panel's names and caption, fixed as the close-up starts (a unit may be gone before it ends). */
  String duelAtt, duelDef, duelCap; int duelDice = -1, duelRange;
  final List<Shape> duelKeepOff = new ArrayList<>();
  void duelNames(Point2D a, Point2D b) {
    duelAtt = duelDef = duelCap = null; duelDice = -1; duelKeepOff.clear();
    Game gm = g(); if (gm == null) return;
    Hex ha = null, hb = null; Piece pa = null;
    for (Piece p : gm.pieces()) {
      if (p.hex == null || p.gone || p.isLeader()) continue;
      Point2D c = centre(p.hex);
      if (c.distance(a) < 1) { ha = p.hex; pa = p; duelAtt = I18n.piece(gm, p); }
      if (c.distance(b) < 1) { hb = p.hex; duelDef = I18n.piece(gm, p); }
    }
    if (ha == null || hb == null) return;
    int r = Board.distance(ha, hb); duelRange = r; duelCap = r <= 1 ? I18n.t("ui.duel.close") : I18n.t("ui.duel.ranged", r);
    try { duelDice = gm.previewDice(pa, hb); } catch (RuntimeException e) { duelDice = -1; }
    duelKeepOff.add(new BasicStroke((float) (R * 1.4), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(new Line2D.Double(centre(ha), centre(hb))));   // the volley
    for (Hex h : new Hex[] { ha, hb }) { Point2D c = centre(h); duelKeepOff.add(new Rectangle2D.Double(c.getX() - R * 2.2, c.getY() - R * 2.2, R * 4.4, R * 4.4)); }   // the dice beside each
  }
  /** The caption: the kind of combat, and with the two pictures the attacker's dice ("Range 2 · 2 dice"). */
  String duelCaption() {
    if (duelCap == null || camera.mode != ccue.ui.CloseUpCamera.Mode.PAIR || duelDice <= 0) return duelCap;
    String kind = duelRange <= 1 ? I18n.t("ui.duel.close") : I18n.t("ui.duel.range", duelRange);
    return duelDice == 1 ? I18n.t("ui.duel.die", kind) : I18n.t("ui.duel.dice", kind, duelDice);
  }
  /** The places to keep the pictures off, on screen: the dice, the volley, the combat window. */
  List<Shape> duelAvoid() {
    List<Shape> l = new ArrayList<>();
    AffineTransform t = new AffineTransform(); t.translate(ox, oy); t.scale(scale, scale);
    for (Shape sh : duelKeepOff) l.add(t.createTransformedShape(sh));
    if (cwBounds != null) l.add(t.createTransformedShape(cwBounds));
    return l;
  }
  { camera.duelName = att -> att ? duelAtt : duelDef; camera.duelCaption = this::duelCaption; camera.avoid = this::duelAvoid; }
  /** How many pieces are drawn in a part of the screen (the close-up goes on the clearest side). */
  double crowdIn(Shape sh) {
    Game gm = g(); if (gm == null) return 0;
    int n = 0;
    for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) { Point2D c = centre(p.hex); if (sh.contains(ox + c.getX() * scale, oy + c.getY() * scale)) n++; }
    return n;
  }
  /** The close-up's inside (core CloseUpCamera.Scene): the battlefield at the close-up's view, in a w x h area, with the
   *  figures, the volleys and the losses falling; the dice stay on the map, drawn over it. */
  void paintScene(Graphics2D g, double z, double px, double py, int w, int h) {
    double fit = Math.min(w / boardW(), h / boardH()), sc = fit * z;
    double s0 = scale, x0 = ox, y0 = oy;
    scale = sc; ox = (w - boardW() * sc) / 2 + px; oy = (h - boardH() * sc) / 2 + py; inVignette = true;
    Graphics2D g2 = (Graphics2D) g.create();
    try {
      g2.setColor(FRAME); g2.fillRect(0, 0, w, h);
      g2.translate(ox, oy); g2.scale(sc, sc);
      paintBoard(g2); paintStates(g2); paintPieces(g2); paintLosses(g2);
      for (CombatAnim a : anims) a.paint(g2, R);
    } finally { g2.dispose(); scale = s0; ox = x0; oy = y0; inVignette = false; }
  }
  final javax.swing.Timer hoverTimer = new javax.swing.Timer(450, e -> showHover());

  /** Render a scenario's opening position as a picture (scenario browser preview). */
  public static BufferedImage preview(Game g, int width) { return preview(g, width, false, null, null); }
  /** The chooser's preview (as CCN UE 0.1.59): turned so the army being chosen is at the bottom, and with team play the
   *  sections the chosen seat commands lit, the rest shaded. */
  public static BufferedImage preview(Game g, int width, boolean flip, Side seatSide, String seatSecs) { return preview(g, width, flip, seatSide, seatSecs, false, false); }
  /** The same, tilted and/or without its pieces (the browser's map buttons). */
  public static BufferedImage preview(Game g, int width, boolean flip, Side seatSide, String seatSecs, boolean tilt, boolean terrainOnly) {
    return preview(g, width, flip, seatSide, seatSecs, tilt, terrainOnly, Collections.emptyList());
  }
  /** The hexes a browser tour step lights (core TourHighlight blue), drawn into the preview. */
  public List<Hex> previewLit = Collections.emptyList();
  /** The same with a tour step's hexes lit. */
  public static BufferedImage preview(Game g, int width, boolean flip, Side seatSide, String seatSecs, boolean tilt, boolean terrainOnly, List<Hex> lit) {
    BoardCanvas bc = previewCanvas(g, width, flip, tilt, terrainOnly); bc.previewLit = lit == null ? Collections.emptyList() : lit;
    int h = bc.getHeight();
    BufferedImage im = new BufferedImage(width, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); bc.paintComponent(gr);
    if (seatSide != null && seatSecs != null && !seatSecs.isEmpty()) {
      bc.layoutView();
      gr.translate(bc.ox, bc.oy); gr.scale(bc.scale, bc.scale);
      gr.setColor(new Color(0, 0, 0, 115));
      for (Hex hx : g.board.allHexes()) {
        boolean mine = false;
        for (Board.Flank f : g.board.flanks(hx, seatSide)) if (seatSecs.indexOf("LCR".charAt(f.ordinal())) >= 0) mine = true;
        if (!mine) gr.fill(hexPath(bc.centre(hx), R));
      }
    }
    gr.dispose();
    return im;
  }
  /** A battlefield laid out as the browser's preview picture of that width (for what lies under the pointer there). */
  public static BoardCanvas previewCanvas(Game g, int width, boolean flip, boolean tilt, boolean terrainOnly) {
    Controller stub = new Controller() {
      public Game game() { return g; }
      public boolean canAct(Side s) { return false; }
      public Side viewSide() { return Side.BOTTOM; }
      public void act(Action a) { }
      public void requestUndo() { }
      public void requestOverride(Action a) { }
    };
    BoardCanvas bc = new BoardCanvas(null, stub);
    bc.flipped = flip; bc.previewTilt = tilt; bc.noPieces = terrainOnly;
    int h = (int) Math.round(width * bc.boardH() / bc.boardW());
    bc.setSize(width, h); bc.layoutView();
    return bc;
  }
  /** The hex under a point of the preview picture (null off the battlefield). */
  public Hex previewHexAt(Point p) { layoutView(); return hexAt(p); }
  /** That hex's hover card, as on the battlefield (the piece pictures and the text), or null for plain open ground. */
  public JComponent previewCard(Hex h) {
    if (h == null || g() == null) return null;
    Piece u = noPieces ? null : g().unitAt(h), l = noPieces ? null : g().leaderAt(h);
    if (u == null && l == null && g().board.terrain(h) == Board.Terrain.CLEAR && !g().board.blocked(h)) return null;
    if (u == null && l == null) { JLabel t = new JLabel("<html>" + MiniAid.terrain(g(), h) + "</html>"); t.setOpaque(true); t.setBackground(new Color(0xf6f0dc));
      t.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0x8c7a52)), BorderFactory.createEmptyBorder(4, 7, 4, 7))); return t; }
    return Magnifier.piece(u == null ? null : art(u), l == null ? null : art(l), hoverHtml(h));
  }

  /** The hover's rules note: the picked unit over a hex the rules refuse it (cached while the pointer stays); else null. */
  final ccue.engine.RulesNote.Hover<Game, Piece, Hex> ruleHover = new ccue.engine.RulesNote.Hover<>(RuleNotes.SOURCE);
  String ruleNoteAt(Hex h) {
    Game gm = g(); if (gm == null || h == null || selected == null || panel == null || film) return null;
    Decision d = gm.decision(); if (d == null || !c.canActOn(d)) return null;
    Piece p = gm.piece(selected);
    return p == null ? null : ruleHover.at(gm, p, RuleNotes.kindNow(gm), h, gm.historySize());
  }

  BoardCanvas(GamePanel panel, Controller c) {
    this.panel = panel; this.c = c;
    setOpaque(true);
    if (panel != null) { synchronized (SHOWN) { SHOWN.put(this, Boolean.TRUE); } }   // the module tutorial's anchors
    MouseAdapter m = new MouseAdapter() {
      @Override public void mouseMoved(MouseEvent e) {
        lastMouse = e.getPoint();
        landing.pointer(e.getPoint());   // the put-away hint on hover, and the landed card enlarged when too small (core v0.207.0)
        if (!losDragging) setCursor(losMode ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor());
        String bt = rulesStrip != null && rulesStrip.contains(e.getPoint()) && manualSideHere() != null ? I18n.t("ui.rulesOff.stripTip") : buttonTip(e.getPoint());   // the map's buttons, + and - too (as CCA UE)
        setToolTipText(bt);
        if (bt != null) { if (hover != null) { hover = null; hoverTimer.stop(); Magnifier.hide(); repaint(); } return; }
        if (shelfHover(e.getPoint())) return;
        int eb = overlayAt(e.getPoint()) ? -1 : edgeBannerAt(e.getPoint());   // a banner along the edge: what it was won for
        if (eb >= 0) { setToolTipText(GamePanel.tipHtml(edgeTips.get(eb))); if (hover != null) { hover = null; hoverTimer.stop(); Magnifier.hide(); repaint(); } return; }
        Hex h = overlayAt(e.getPoint()) ? null : hexAt(e.getPoint());   // no hover card under an overlay
        { String rn = ruleNoteAt(h); if (rn == null) rn = takeBackHint(h, e); setToolTipText(rn); }   // a picked unit over a hex the rules refuse it: why not (core RulesNote); over an ordered piece: take back (core OrderedClick)
        if (!Objects.equals(h, hover)) { hover = h; Magnifier.hide(); hoverTimer.setInitialDelay(ViewOptions.hoverDelay()); hoverTimer.restart(); repaint(); }
      }
      @Override public void mouseExited(MouseEvent e) { landing.pointer(null); if (Magnifier.dodge()) return; hover = null; hoverTimer.stop(); Magnifier.hide(); repaint(); }
      @Override public void mousePressed(MouseEvent e) {
        hoverTimer.stop(); Magnifier.hide();
        if (e.isShiftDown()) ccue.ui.UnitDetails.used();   // Shift-click keeps its job (a Leader in Manual): not the details
        if (panel != null && panel.selectedCard != null) { panel.selectedCard = null; panel.refresh(); return; }   // a card waiting for its section: a click elsewhere puts it back
        cwPress = null; aidPress = null;
        if (SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && landing.grab(toBoard(e.getX(), e.getY()).getX(), toBoard(e.getX(), e.getY()).getY(), e.getPoint())) { pressAt = null; return; }   // the landed card
        if (SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && cwHit(e.getPoint())) { cwPress = e.getPoint(); cwMoved = false; pressAt = null; return; }   // the combat window: drag it, or click to close
        Integer ai = aidAt(e.getPoint());
        if (ai != null && SwingUtilities.isLeftMouseButton(e) && !e.isAltDown()) { aidPress = ai; aidPressAt = e.getPoint(); aidMoved = false; pressAt = null; return; }   // a pinned aid: drag it, or click to close
        if (overlayAt(e.getPoint())) { pressAt = null; return; }   // any other button on an overlay: nothing under it reacts
        Hex h = hexAt(e.getPoint());
        if (SwingUtilities.isMiddleMouseButton(e) || (e.isAltDown() && SwingUtilities.isLeftMouseButton(e))) return;   // pan
        if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) { contextMenu(e, h); return; }
        if (SwingUtilities.isLeftMouseButton(e) && zoomClick(e.getPoint())) { pressAt = null; return; }
        if (SwingUtilities.isLeftMouseButton(e) && panel != null && edgeBannerAt(e.getPoint()) >= 0) { pressAt = null; BannerTrack.toggle(BoardCanvas.this, panel, edgeSides.get(edgeBannerAt(e.getPoint()))); return; }   // a banner along the edge: the side's track
        if (SwingUtilities.isLeftMouseButton(e) && rulesStrip != null && rulesStrip.contains(e.getPoint()) && manualSideHere() != null) { pressAt = null; Side ms = manualSideHere(); SwingUtilities.invokeLater(() -> panel.backToRules(ms)); return; }   // the padlock: the rules back on
        if (losMode && SwingUtilities.isLeftMouseButton(e)) {   // the line of sight thread: from the hex pressed to the hex released on
          pressAt = null; losDragging = true; los = h == null ? null : new LosThread<>(h); losModifiers(e); repaint(); return;
        }
        if (SwingUtilities.isLeftMouseButton(e) && manualAttacker == null) { Piece mp = manualPiece(h, e); if (mp != null) { manualDrag = mp.id; manualDragAt = e.getPoint(); pressAt = null; return; } }   // #32: drag it
        pressAt = e.getPoint(); dragged = false;   // a left press acts on release, unless the map was dragged meanwhile
      }
      @Override public void mouseReleased(MouseEvent e) {
        if (losDragging) { losDragging = false; losReleased(e); return; }
        if (landing.holding()) { landing.release(e.getPoint()); return; }
        if (manualDrag != null) {   // #32: dropped: to that hex, as one logged move; on its own hex, nothing
          Piece p = g().piece(manualDrag); Hex to = hexAt(e.getPoint()); manualDrag = null; manualDragAt = null; setCursor(Cursor.getDefaultCursor());
          if (to != null && !to.equals(p.hex)) manual("PLACE", String.valueOf(p.id), to.toString()); else repaint();
          return;
        }
        if (cwPress != null) { if (!cwMoved) { cwClosedAt = rollsKey(); diceFlight.landed(); } cwPress = null; setCursor(Cursor.getDefaultCursor()); repaint(); return; }
        if (aidPress != null) { if (!aidMoved) { aids.remove(aidPress); aidOff.remove(aidPress); } aidPress = null; setCursor(Cursor.getDefaultCursor()); repaint(); return; }
        if (pressAt == null || !SwingUtilities.isLeftMouseButton(e) || e.isAltDown()) { pressAt = null; return; }
        boolean was = dragged; pressAt = null; dragged = false;
        if (was) return;
        Hex h = hexAt(e.getPoint());
        if (h != null) click(h, e);
      }
    };
    addMouseListener(m); addMouseMotionListener(m);
    // Manual: a piece dragged in from Pieces off the battlefield (core OffBoardPalette) is brought back where it is dropped
    setTransferHandler(new TransferHandler() {
      @Override public boolean canImport(TransferHandler.TransferSupport ts) { return ts.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.stringFlavor); }
      @Override public boolean importData(TransferHandler.TransferSupport ts) {
        try {
          String v = (String) ts.getTransferable().getTransferData(java.awt.datatransfer.DataFlavor.stringFlavor);
          if (v == null || !v.startsWith(OFF_FLAVOR) || g() == null) return false;
          Piece p = g().piece(Integer.parseInt(v.substring(OFF_FLAVOR.length())));
          Hex to = hexAt(ts.getDropLocation().getDropPoint());
          if (p == null || !p.gone || to == null) return false;
          if (p.isLeader() ? g().leaderAt(to) != null : g().unitAt(to) != null) { if (panel != null) panel.flash(I18n.t("ui.manual.offBoardTaken")); return false; }
          manual("BACK", String.valueOf(p.id), to.toString()); return true;
        } catch (Exception ex) { return false; }
      }
    });
    MouseAdapter zoom = new MouseAdapter() {
      Point drag;
      boolean panButton(MouseEvent e) { return SwingUtilities.isMiddleMouseButton(e) || (e.isAltDown() && SwingUtilities.isLeftMouseButton(e)); }
      @Override public void mouseWheelMoved(MouseWheelEvent e) {
        if (!ViewOptions.on(Opt.WHEEL_ZOOM) || g() == null) return;
        closeUpCancel();
        if (tilting() && e.isAltDown()) {   // the tilted battlefield: Alt / Option + wheel turns the camera (3 degrees a step)
          tiltSetup();
          if (tilt.setElevation(tilt.elevation() - e.getPreciseWheelRotation() * 3)) { tiltSetup(); layoutView(); Magnifier.hide(); repaint(); }
          return;
        }
        // wheel / two-finger scroll moves the map (Shift: sideways); Ctrl or Cmd + wheel zooms about the pointer
        if (!(e.isControlDown() || e.isMetaDown())) {
          double d = e.getPreciseWheelRotation() * 36;
          if (e.isShiftDown()) { ccue.ui.UnitDetails.used(); panX -= d; } else panY -= d;   // Shift + wheel keeps its job: not the details
          layoutView(); Magnifier.hide(); repaint(); return;
        }
        double old = scale, z = Math.max(1, Math.min(4, userZoom * Math.pow(1.12, -e.getPreciseWheelRotation())));
        if (z == userZoom) return;
        double bx = (e.getX() - ox) / old, by = (e.getY() - oy) / old;
        userZoom = z; layoutView();
        panX += e.getX() - (ox + bx * scale); panY += e.getY() - (oy + by * scale);
        layoutView(); Magnifier.hide(); repaint();
      }
      @Override public void mousePressed(MouseEvent e) {
        if (cwPress != null || aidPress != null || overlayAt(e.getPoint()) || manualDrag != null || landing.holding()) return;
        if (losMode && SwingUtilities.isLeftMouseButton(e) && !e.isAltDown()) { drag = null; return; }   // the line of sight thread, not a pan
        if (panButton(e) || SwingUtilities.isLeftMouseButton(e)) drag = e.getPoint();
        if (SwingUtilities.isMiddleMouseButton(e) && e.getClickCount() == 2) { userZoom = 1; panX = panY = 0; repaint(); }
      }
      @Override public void mouseDragged(MouseEvent e) {
        if (losDragging) { if (los != null) { Hex h = hexAt(e.getPoint()); if (h != null) los.to = h.equals(los.from) ? null : h; losModifiers(e); } repaint(); return; }
        if (landing.holding()) { landing.drag(toBoard(e.getX(), e.getY()).getX(), toBoard(e.getX(), e.getY()).getY(), e.getPoint()); return; }
        if (manualDrag != null) { manualDragAt = e.getPoint(); setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)); repaint(); return; }
        if (cwPress != null && cwBounds != null) {   // move the combat window (it stays where it is put)
          if (!cwMoved && cwPress.distance(e.getPoint()) < 4) return;
          cwMoved = true; setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
          double k = scaleAt(new Point2D.Double(cwBounds.getCenterX(), cwBounds.getCenterY()));   // screen pixels per board unit where it stands
          cwPos = new Point2D.Double(cwBounds.getX() + (e.getX() - cwPress.x) / k, cwBounds.getY() + (e.getY() - cwPress.y) / k);
          cwPress = e.getPoint(); repaint(); return;
        }
        if (aidPress != null) {   // move a pinned aid (it keeps its place beside its unit)
          if (!aidMoved && aidPressAt.distance(e.getPoint()) < 4) return;
          aidMoved = true; setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
          Piece u = g().piece(aidPress); Rectangle2D r = aidRects.get(aidPress);
          if (u.hex != null && r != null) {
            Point2D bp = centre(u.hex), sp = toScreen(bp.getX(), bp.getY());
            aidOff.put(aidPress, new Point2D.Double(r.getX() + e.getX() - aidPressAt.x - sp.getX(), r.getY() + e.getY() - aidPressAt.y - sp.getY()));
          }
          aidPressAt = e.getPoint(); repaint(); return;
        }
        if (drag == null) return;
        if (SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && !dragged) {
          if (pressAt == null || pressAt.distance(e.getPoint()) < 6) return;
          dragged = true; Magnifier.hide(); setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
        closeUpCancel();
        panX += e.getX() - drag.x; panY += e.getY() - drag.y; drag = e.getPoint(); layoutView(); repaint();
      }
      @Override public void mouseReleased(MouseEvent e) { drag = null; setCursor(Cursor.getDefaultCursor()); }
    };
    addMouseWheelListener(zoom); addMouseListener(zoom); addMouseMotionListener(zoom);
    // no Ctrl+0: the keyboard standard (cc-ue-core v0.8.0) keeps only Undo and Esc; the zoom buttons fit the board
    hoverTimer.setRepeats(false);
    ccue.ui.UnitDetails.install();   // Unit details: Shift on its own shows the full details (core v0.208.0)
    if (panel != null) ccue.ui.UnitDetails.listen(() -> SwingUtilities.invokeLater(() -> { if (hover != null && isShowing()) { Magnifier.hide(); hoverTimer.stop(); showHover(); } }));
  }

  Game g() { return c.game(); }

  /** Wheel zoom (1 = fit the window) and pan offsets in screen pixels. */
  double userZoom = 1, panX, panY;
  Point pressAt; boolean dragged;
  /** Fit the board to the window, apply the wheel zoom and keep the board in view when zoomed. */
  /** The browser's GMT view (SetupSheet): the sheet's tan frame, in board units, fills the width; null otherwise. */
  java.awt.geom.Rectangle2D sheetFrame;
  void layoutView() {
    if (sheetFrame != null) { scale = getWidth() / sheetFrame.getWidth(); ox = -sheetFrame.getX() * scale; oy = -sheetFrame.getY() * scale; return; }
    if (!ViewOptions.on(Opt.WHEEL_ZOOM)) { userZoom = 1; panX = panY = 0; }
    int sh = shelfH();
    double fit = Math.min(getWidth() / viewW(), (getHeight() - sh) / viewH());
    scale = fit * userZoom;
    double w = viewW() * scale, h = viewH() * scale;
    double cx = (getWidth() - w) / 2, cy = sh > 0 ? getHeight() - sh - h : (getHeight() - h) / 2;   // Epic: the board sits on its card shelf
    panX = clampPan(panX, cx, w, getWidth()); panY = clampPan(panY, cy, h, getHeight());
    ox = cx + panX; oy = cy + panY;
  }
  static double clampPan(double pan, double centred, double size, double view) {
    double keep = Math.min(size, view) / 3;
    double lo = keep - size - centred, hi = view - keep - centred;
    return Math.max(lo, Math.min(hi, pan));
  }

  // ---------------------------------------------------------------- geometry

  double artW() { return ART_W; }
  double artH() { return ART_H; }
  double x0() { return X0; }
  double y1() { return Y1; }
  double ystep() { return YSTEP; }
  double boardW() { return artW() * S; }
  double boardH() { return artH() * S + 2 * BAND; }
  /** The fraction of the battlefield under a point on this canvas, as the other players' screens can find it whatever
   *  their zoom, pan or view side (the pointer, Pointer.java); null when no game is shown. */
  double[] toBoardFraction(Point c) {
    if (g() == null || scale <= 0) return null;
    Point2D b0 = toBoard(c.x, c.y); double bx = b0.getX(), by = b0.getY(), w = boardW(), h = boardH();
    if (flipped) { bx = w - bx; by = h - by; }
    return new double[] { bx / w, by / h };
  }
  /** The point on this canvas for a fraction of the battlefield (the other players' pointers). */
  Point fromBoardFraction(double fx, double fy) {
    if (g() == null || scale <= 0) return null;
    double w = boardW(), h = boardH(), bx = fx * w, by = fy * h;
    if (flipped) { bx = w - bx; by = h - by; }
    Point2D s0 = toScreen(bx, by);
    return new Point((int) Math.round(s0.getX()), (int) Math.round(s0.getY()));
  }

  Point2D centre(Hex h) {
    double x = (x0() + h.x() * XSTEP) * S, y = BAND + (y1() + (h.r - 1) * ystep()) * S;
    if (flipped) { x = boardW() - x; y = boardH() - y; }
    return new Point2D.Double(x, y);
  }
  static Path2D hexPath(Point2D p, double rr) {
    Path2D path = new Path2D.Double();
    for (int i = 0; i < 6; i++) {
      double a = Math.toRadians(60 * i - 30);
      double x = p.getX() + rr * Math.cos(a), y = p.getY() + rr * Math.sin(a);
      if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
    }
    path.closePath();
    return path;
  }
  /** Which hex a press means (core PressCheck.hexAt, "A press means what is drawn there, on every board"): the hex of the
   *  piece drawn on top there (core PieceHit, recorded as the board was painted), else the hex of the ground under it (flat:
   *  the nearest hex centre; tilted: the same once the tilt is undone onto the ground). Presses, hover, tooltips and the
   *  tour all read it. */
  Hex hexAt(Point pt) {
    if (g() == null) return null;
    return ccue.ui.PressCheck.hexAt(hit, this::hexOfPiece, (x, y) -> groundHex(x, y), pt.x, pt.y);
  }
  /** The hex a recorded piece stands in now, or null (gone since the paint). */
  private Hex hexOfPiece(int id) {
    Piece p; try { p = g().piece(id); } catch (RuntimeException ex) { return null; }
    return p == null || p.gone ? null : p.hex;
  }
  /** The hex of the ground at this screen point, pieces ignored (null off the board). */
  Hex groundHex(double sx, double sy) {
    if (g() == null) return null;
    Point2D bp0 = toBoard(sx, sy); double x = bp0.getX(), y = bp0.getY();
    Hex best = null; double bd = R * R * 0.85;
    for (Hex h : g().board.allHexes()) { Point2D p = centre(h); double d = p.distanceSq(x, y); if (d < bd) { bd = d; best = h; } }
    return best;
  }

  // ---------------------------------------------------------------- zoom buttons (top right of the battlefield)

  /** Drawn for a film (GameFilm): no controls on the battlefield. */
  boolean film;
  /** CCA's Epic card shelf: CCSB has no Epic battles, so there is none. */
  int shelfH() { return 0; }
  void paintShelf(Graphics2D g) { }
  boolean shelfHover(Point p) { return false; }

  /** Record video is on: a red dot and REC at the top left of the battlefield (never in the film itself). */
  void paintRec(Graphics2D g) {
    g.setFont(new Font("SansSerif", Font.BOLD, 13)); FontMetrics fm = g.getFontMetrics();
    String t = I18n.t("ui.film.rec"); int w = fm.stringWidth(t) + 30;
    g.setColor(new Color(0, 0, 0, 150)); g.fillRoundRect(10, 10, w, 24, 12, 12);
    g.setColor(new Color(0xe53935)); g.fillOval(18, 16, 12, 12);
    g.setColor(Color.WHITE); g.drawString(t, 36, 10 + (24 + fm.getAscent() - fm.getDescent()) / 2);
  }
  /** The zoom buttons' left edge on screen: hover cards keep clear of them (as CCN UE). */
  int buttonsLeft() { Point p = new Point(zoomButton(0).x - 6, 0); SwingUtilities.convertPointToScreen(p, this); return p.x; }
  Rectangle zoomButton(int i) { return ccue.ui.BoardButtons.at(getWidth(), i); }
  /** The battlefields made (the module tutorial points at the one showing, the front one first; as CCA UE). */
  static final Map<BoardCanvas, Boolean> SHOWN = new WeakHashMap<>();
  static {
    // the module tutorial's anchors (core Coach): the map buttons down the battlefield's right edge, and the battlefield
    String[] names = { "zoomIn", "zoomOut", "fit", "window", "los" };
    for (int k = 0; k < names.length; k++) { final int i = k; ccue.ui.Coach.region("map." + names[k], () -> onScreenPart(b -> b.zoomButton(i))); }
    ccue.ui.Coach.region("map.board", () -> onScreenPart(b -> new Rectangle(0, 0, b.getWidth(), b.getHeight())));
  }
  static Rectangle onScreenPart(java.util.function.Function<BoardCanvas, Rectangle> part) {
    List<BoardCanvas> l; synchronized (SHOWN) { l = new ArrayList<>(SHOWN.keySet()); }
    BoardCanvas best = null;
    for (BoardCanvas b : l) if (b.isShowing() && (best == null || SwingUtilities.getWindowAncestor(b) != null && SwingUtilities.getWindowAncestor(b).isFocused())) best = b;
    if (best == null) return null;
    Rectangle r = part.apply(best); Point p = best.getLocationOnScreen(); r.translate(p.x, p.y); return r;
  }
  /** The full set of map buttons (core v0.59.0 BoardButtons, as CCN UE and CCA UE; Mark, 30 Nov 2026: "these should be
   *  core already ... Error reporting and chat logging is key to module development"): zoom in, out, the whole
   *  battlefield, its own window (F6), the line of sight eye, a comment on the last action for the test report (F8), a
   *  photo of the battlefield now, and the game's video once it is over. */
  ccue.ui.BoardButtons.State buttons() {
    ccue.ui.BoardButtons.State st = new ccue.ui.BoardButtons.State();
    Game gm = g();
    st.windowOpen = ccue.ui.BattlefieldWindow.isOpen();
    st.los = panel != null && gm != null; st.losOn = losMode;
    st.comment = commentButton();
    java.io.File pf = photoFile();
    st.photo = pf == null ? ccue.ui.BoardButtons.PHOTO_NONE : pf.exists() ? ccue.ui.BoardButtons.PHOTO_TAKEN : ccue.ui.BoardButtons.PHOTO_READY;
    st.photoEnd = pf != null && pf.getName().endsWith(" end.jpg");
    st.video = panel != null && gm != null && gm.phase() == Game.Phase.OVER && c.canMakeVideo();
    st.dice = diceTrayButton(); st.diceOn = st.dice && panel.diceTray.isOpen();   // the dice tray window (core SLOT_DICE, v0.138.0)
    return st;
  }
  java.io.File photoFile() { return panel == null || c == null ? null : c.photoFile(); }
  /** The comment button shows once the game has an action to comment on. */
  public boolean commentButton() { return GamePanel.comment != null && g() != null && g().historySize() > 0; }
  /** The Rules OFF strip as last drawn (screen); a click on it offers the rules back (core standard "The Rules OFF strip
   *  turns the rules back on"). */
  Rectangle rulesStrip;
  /** The reason given when the rules were last turned off (the MANUAL override's reason), or null. */
  String rulesOffReason() {
    Game gm = g(); if (gm == null) return null;
    List<String> h = gm.encodedHistory();
    for (int i = h.size() - 1; i >= 0; i--) {
      String e = h.get(i); if (!e.startsWith("OVERRIDE|MANUAL|")) continue;
      try { Action a = Action.decode(e); if (!"0".equals(a.arg(2)) && a.args.size() > 3) { String w = a.arg(3).trim(); return w.isEmpty() || "-".equals(w) ? null : w; } } catch (RuntimeException x) { }
      return null;
    }
    return null;
  }
  /** The side this screen can turn the rules back on for (in Manual, and its own), or null. */
  Side manualSideHere() { Game gm = g(); if (gm == null) return null; for (Side sd : Side.values()) if (gm.manual(sd) && c.canAct(sd)) return sd; return null; }
  void paintZoomButtons(Graphics2D g) {
    ccue.ui.BoardButtons.paintAll(g, getWidth(), buttons());
  }
  /** The dice tray window's button (core BoardButtons.SLOT_DICE): while a game is on screen. */
  boolean diceTrayButton() { return panel != null && !film && g() != null; }
  /** A brief explanation of the map button under the point, null for none (as CCA UE: "brief explanatory tooltips on
   *  the map buttons"). */
  String buttonTip(Point pt) {
    if (panel == null || film) return null;
    ccue.ui.BoardButtons.State st = buttons(); int i = ccue.ui.BoardButtons.hitAll(getWidth(), pt, st);
    String k = i < 0 ? null : ccue.ui.BoardButtons.tipKey(i, st);
    return k == null ? null : I18n.t(k);
  }
  boolean zoomClick(Point pt) {
    ccue.ui.BoardButtons.State st = buttons();
    int hit = ccue.ui.BoardButtons.hitAll(getWidth(), pt, st);
    if (hit < 0) return false;
    Magnifier.hide();
    switch (hit) {
      case ccue.ui.BoardButtons.WINDOW: if (panel != null) panel.toggleBattleWindow(); return true;
      case ccue.ui.BoardButtons.SLOT_LOS: setLosMode(!losMode); if (losMode) ccue.ui.Coach.signal("map.los"); return true;
      case ccue.ui.BoardButtons.SLOT_COMMENT: SwingUtilities.invokeLater(GamePanel.comment); return true;
      case ccue.ui.BoardButtons.SLOT_PHOTO: { java.io.File f = photoFile(); if (f.exists()) panel.note(I18n.t("ui.photo.taken", f.getName())); else c.takePhoto(); repaint(); return true; }
      case ccue.ui.BoardButtons.SLOT_VIDEO: SwingUtilities.invokeLater(c::makeVideo); return true;
      case ccue.ui.BoardButtons.SLOT_DICE: panel.diceTray.toggle(); repaint(); return true;
      default: break;
    }
    closeUpCancel();
    if (hit == ccue.ui.BoardButtons.FIT) { userZoom = 1; panX = panY = 0; }
    else {
      double old = scale, z = Math.max(1, Math.min(4, userZoom * (hit == ccue.ui.BoardButtons.ZOOM_IN ? 1.25 : 0.8)));
      double cx = getWidth() / 2.0, cy = getHeight() / 2.0, bx = (cx - ox) / old, by = (cy - oy) / old;
      userZoom = z; layoutView(); panX += cx - (ox + bx * scale); panY += cy - (oy + by * scale);
    }
    layoutView(); repaint();
    ccue.ui.Coach.signal(hit == ccue.ui.BoardButtons.ZOOM_IN ? "map.zoomIn" : hit == ccue.ui.BoardButtons.ZOOM_OUT ? "map.zoomOut" : "map.fit");   // the module tutorial
    return true;
  }

  // ---------------------------------------------------------------- the line of sight thread (LosThread; as CCA UE)

  /** The tool is on (the eye under the zoom buttons); Esc or the button again turns it off. */
  public boolean losMode;
  /** This player's thread, and while it is being drawn. */
  LosThread<Hex> los; boolean losDragging;
  /** Other players' shared threads, by who drew them; each fades after LosThread.SHOWN_MS. */
  final Map<String, LosThread<Hex>> losShared = new LinkedHashMap<>();
  final javax.swing.Timer losTimer = new javax.swing.Timer(250, e -> {
    long now = ccue.show.Clock.now(); losShared.values().removeIf(t -> now - t.at > LosThread.SHOWN_MS);
    if (losShared.isEmpty()) ((javax.swing.Timer) e.getSource()).stop(); repaint();
  });
  public void setLosMode(boolean on) {
    losMode = on; losDragging = false; if (!on) los = null;
    setCursor(on ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor());
    if (panel != null) panel.note(I18n.t(on ? "ui.los.on" : "ui.los.off", LosThread.shareKeyName()));
    repaint();
  }
  /** Cmd (Mac) or Ctrl (others) held while drawing: the thread goes to the other players too. */
  void losModifiers(MouseEvent e) { if (los != null) los.shared = LosThread.shareDown(e); }
  /** Another player's thread (shared with Cmd / Ctrl): shown with his name for a while, then it fades. */
  /** Flares (core Flares): rings at a hex with a player's name, for 2.6 s, drawn when another player's module sends one.
   *  Alt / Option + click is the pointer (Pointer.java), never a flare (core thread, 29 Dec 2026: the flare row withdrawn). */
  final ccue.ui.Flares<Hex> flares = new ccue.ui.Flares<>();
  final javax.swing.Timer flareTimer = new javax.swing.Timer(30, e -> { if (!flares.prune(System.currentTimeMillis())) ((javax.swing.Timer) e.getSource()).stop(); repaint(); });
  public void flareAt(Hex h, String who) { if (h == null) return; flares.add(h, who, System.currentTimeMillis()); flareTimer.start(); repaint(); }
  void paintFlares(Graphics2D g) { if (!flares.isEmpty()) flares.paint(g, this::centre, R, System.currentTimeMillis()); }
  public void losFrom(String who, Hex from, Hex to) {
    String k = who == null || who.isEmpty() ? "?" : who;
    losShared.remove(k);
    if (from != null && to != null) { losShared.put(k, new LosThread<>(from, to, true, k)); losTimer.start(); }
    repaint();
  }
  /** The drag ends: a thread from hex to hex stays shown; a click clears it. */
  void losReleased(MouseEvent e) {
    if (los == null) { repaint(); return; }
    Hex h = hexAt(e.getPoint()); if (h != null) los.to = h.equals(los.from) ? null : h;
    if (los.to == null) los = null;
    else if (los.shared && panel != null) panel.c.shareLos(los.from, los.to);
    repaint();
  }
  void paintLosThreads(Graphics2D g) {
    long now = ccue.show.Clock.now();
    for (LosThread<Hex> t : new ArrayList<>(losShared.values())) paintLosThread(g, t, Math.min(1f, (LosThread.SHOWN_MS - (now - t.at)) / 1500f));
    if (los != null) paintLosThread(g, los, 1f);
  }
  void paintLosThread(Graphics2D g, LosThread<Hex> t, float alpha) {
    Game gm = g(); if (gm == null || t == null || t.from == null) return;
    Point2D a = centre(t.from), b = t.to == null ? null : centre(t.to);
    Set<Hex> bl = t.to == null ? null : gm.losBlockers(t.from, t.to);
    List<Shape> shapes = new ArrayList<>(); List<Point2D> crosses = new ArrayList<>();
    if (bl != null) for (Hex h : bl) {
      Point2D c0 = centre(h); shapes.add(hexPath(c0, R - 3));
      double dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), u = ((c0.getX() - a.getX()) * dx + (c0.getY() - a.getY()) * dy) / (dx * dx + dy * dy);
      crosses.add(new Point2D.Double(a.getX() + u * dx, a.getY() + u * dy));   // an x where the line crosses that hex, nearest its centre
    }
    String label = t.to == null ? null : I18n.t(bl == null ? "ui.los.clear" : "ui.los.blocked", Board.distance(t.from, t.to));
    if (label != null && t.who != null) label = I18n.t("ui.los.from", t.who) + "\n" + label;
    else if (label != null && t.shared) label += "\n" + I18n.t("ui.los.shared");
    LosThread.paint(g, a, b, bl != null, shapes, crosses, hexPath(a, R - 4), b == null ? null : hexPath(b, R - 4), false, label, R, alpha);
  }

  // ---------------------------------------------------------------- painting

  @Override protected void paintComponent(Graphics g0) {
    // light graphics are decided once per computer, at the first opening (core v0.246.0 GraphicsPower.measure): no frame is timed in play
    paintComponent0(g0);
  }
  void paintComponent0(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(FRAME); g.fillRect(0, 0, getWidth(), getHeight());
    if (g() == null) { g.dispose(); return; }
    trackTurn();
    layoutView();
    g.translate(ox, oy); g.scale(scale, scale);
    hit.clear(); hit.margin = tilting() ? 0.5 : 3;   // the Leader's margin: half a pixel on the tilted board, where pieces stand smaller (core PressCheck, 1%)
    // what a click means: the pieces as drawn now, in paint order (core PieceHit, v0.251.0)
    try { hitBase = ((Graphics2D) g0).getTransform().createInverse(); } catch (java.awt.geom.NoninvertibleTransformException ex) { hitBase = null; }
    try { if (tilting()) paintTilted(g); else paintFlat(g); } finally { hitBase = null; }
    g.dispose();
    if (vignette()) {   // the close-up beside the battle, over the map (core CloseUpCamera), the dice on top of it
      Graphics2D vg = (Graphics2D) g0.create();
      vg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      camera.paintVignette(vg, this::paintScene); vg.dispose();
      Graphics2D dg = (Graphics2D) g0.create();
      dg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      dg.translate(ox, oy); dg.scale(scale, scale); paintCombatWindow(dg); dg.dispose();
    }
    paintScreen(g0);
    if (panel != null && !film) panel.positionBubble();   // the choices bubble follows a zoom or a pan (core ChoiceBubble)
  }
  void paintFlat(Graphics2D g) {
    paintBoard(g);
    paintEdgeBanners(g);
    paintHighlights(g);
    paintCoords(g);
    paintStates(g);
    if (ViewOptions.on(Opt.ARROWS)) paintCameFrom(g);
    paintPieces(g);
    if (ViewOptions.on(Opt.MOVE_SIGNS)) paintMoveSigns(g);
    paintLosses(g);
    paintLabels(g);
    if (ViewOptions.on(Opt.DICE_PREVIEW)) paintTargetsInfo(g);
    for (CombatAnim a : anims) a.paint(g, R);
    if (!vignette()) paintCombatWindow(g);
    if (panel != null && !film && panel.c.landCards()) { landing.update(g()); landing.paint(g); }
    if (panel != null && !film) paintFlares(g);
    if (panel != null && !film) paintLosThreads(g);   // last: the line of sight on top (core standard, Mark 17 Dec 2026)
  }
  /** What is drawn at screen scale over the battlefield, flat or tilted. */
  void paintScreen(Graphics g0) {
    Graphics2D sg = (Graphics2D) g0.create();   // pinned aids at screen scale, always readable
    sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    paintShelf(sg);
    paintAids(sg);
    if (manualDrag != null && manualDragAt != null && g() != null) {   // #32: the piece being dragged, under the pointer
      Piece p = g().piece(manualDrag); int r = (int) Math.max(14, 26 * scale);
      sg.setColor(new Color(255, 215, 90, 150)); sg.fillOval(manualDragAt.x - r, manualDragAt.y - r, 2 * r, 2 * r);
      sg.setColor(Color.BLACK); sg.setStroke(new BasicStroke(2f)); sg.drawOval(manualDragAt.x - r, manualDragAt.y - r, 2 * r, 2 * r);
      sg.setFont(new Font("SansSerif", Font.BOLD, 11)); String t = I18n.piece(g(), p); sg.drawString(t, manualDragAt.x - sg.getFontMetrics().stringWidth(t) / 2, manualDragAt.y + r + 13);
    }
    rulesStrip = null;
    if (panel != null && !film && g() != null && g().anyManual() && g().phase() != Game.Phase.OVER)   // never in a film (Mark, 2 Dec 2026)
      rulesStrip = ccue.ui.RulesOff.paint(sg, getWidth(), getHeight(), I18n.t("ui.rulesOff.strip"), rulesOffReason());   // core v0.131.0
    if (panel != null && !film) paintZoomButtons(sg);   // not on the scenario browser's preview
    if (panel != null && !film && c.recorder() != null && c.recorder().recording()) paintRec(sg);
    sg.dispose();
  }

  // ---------------------------------------------------------------- the tilted battlefield (core TiltView, as CCA UE)

  /** The tilted view's camera and board pictures. */
  final TiltView tilt = new TiltView();
  /** Drawing tilted now: the option is on, in a game window (never the scenario browser's preview, a film or a picture
   *  made for a report). */
  boolean tilting() { return g() != null && !film && !inVignette && (panel != null && ViewOptions.on(Opt.TILT) || previewTilt) && ccue.ui.PieceSizes.tiltFor(ViewOptions.pieceKeyRaw()); }   // never in Labels (core v0.237.0 tiltFor)
  /** The browser's preview: tilted (its map button, core MapButtons TILT), and terrain only (its TERRAIN_ONLY). */
  public boolean previewTilt, noPieces;
  /** Graphics in board units over this canvas's picture (g in its pixels): lying on the tilted board when tilted. */
  public Graphics2D boardGraphics(Graphics2D g) {
    Graphics2D g2 = (Graphics2D) g.create(); g2.translate(ox, oy); g2.scale(scale, scale);
    if (!tilting()) return g2;
    tiltSetup(); return new ProjectingGraphics(g2, tilt, ProjectingGraphics.Mode.PLANE);
  }
  /** The width and height that the view fits to the window: the board's, or the tilted board's. */
  double viewW() { if (!tilting()) return boardW(); tiltSetup(); return tilt.width(); }
  double viewH() { if (!tilting()) return boardH(); tiltSetup(); return tilt.height(); }
  void tiltSetup() { tilt.setup(boardW(), boardH(), R * 1.3, R); }
  /** A point on this canvas, in board units (on the board's plane when tilted). */
  Point2D toBoard(double sx, double sy) {
    double x = (sx - ox) / scale, y = (sy - oy) / scale;
    if (!tilting()) return new Point2D.Double(x, y);
    tiltSetup(); return tilt.toBoard(x, y);
  }
  /** The side's pieces on the board, as rectangles on the screen (a hex across each), for where the hand's window first
   *  opens (core HandWin.bestPlace: it hides the fewest of them). */
  java.util.List<Rectangle> piecesOnScreen(Game g, Side s, boolean flipAs) {
    boolean was = flipped; flipped = flipAs;   // measured as the board will stand (hot seat turns it for the side to play a moment later)
    try { return piecesOnScreen(g, s); } finally { flipped = was; }
  }
  java.util.List<Rectangle> piecesOnScreen(Game g, Side s) {
    java.util.List<Rectangle> out = new java.util.ArrayList<>();
    if (!isShowing()) return out;
    Point o = getLocationOnScreen(); int d = (int) Math.round(R * 2 * scale);
    for (Piece p : g.pieces()) if (!p.gone && p.hex != null && p.side == s) {
      Point2D c0 = centre(p.hex), q = toScreen(c0.getX(), c0.getY());
      out.add(new Rectangle(o.x + (int) q.getX() - d / 2, o.y + (int) q.getY() - d / 2, d, d));
    }
    return out;
  }
  /** A point in board units, on this canvas. */
  Point2D toScreen(double bx, double by) {
    if (tilting()) { tiltSetup(); Point2D t = tilt.toTilt(bx, by); bx = t.getX(); by = t.getY(); }
    return new Point2D.Double(ox + bx * scale, oy + by * scale);
  }
  /** A click, in board units, on the upright pieces drawn at board point a (the inverse of what paintPieces draws). */
  Point2D toBoardUpright(double sx, double sy, Point2D a) {
    if (!tilting()) return toBoard(sx, sy);
    tiltSetup(); return tilt.toBoardUpright((sx - ox) / scale, (sy - oy) / scale, a);
  }
  /** A screen point is on this box (board units), as drawn: lying on the board when flat, standing up at its centre when
   *  tilted (the combat window: ProjectingGraphics.Mode.UPRIGHT). */
  boolean hitsUpright(Rectangle2D r, double sx, double sy) {
    if (r == null) return false;
    return r.contains(toBoardUpright(sx, sy, new Point2D.Double(r.getCenterX(), r.getCenterY())));
  }
  /** How many screen pixels one board unit is at this board point (R * this is a hex's radius there). */
  double scaleAt(Point2D b) { if (!tilting()) return scale; tiltSetup(); return scale * tilt.scaleAt(b.getX(), b.getY()); }
  /** What the tilted board picture depends on: it is drawn again only when one of these changes. */
  Object layerKey() {
    Game gm = g(); Board b = gm.board;
    long sig = 1;
    for (Hex h : b.allHexes()) sig = sig * 31 + b.terrain(h).ordinal();
    return Arrays.asList(gm, b, gm.scenario, sig, flipped, boardArt(), boardW(), boardH(),
        sideColor(Side.TOP).getRGB(), sideColor(Side.BOTTOM).getRGB(), I18n.side(gm, Side.TOP), I18n.side(gm, Side.BOTTOM), edgeBannersOn());
  }
  /**
   * The battlefield tilted, as seen from the player's chair (core TiltView; CCA UE and CCN UE): g is in tilt units. The
   * board picture comes warped from TiltView; what lies on the board is drawn through a PLANE ProjectingGraphics; the
   * pieces stand up (paintPieces, each hex upright at its own place and size); what is held up to the player (signs,
   * dice, the combat window, the cards landed, animations) is drawn UPRIGHT; the line of sight lies on top of it all.
   */
  void paintTilted(Graphics2D g) {
    tiltSetup();
    Rectangle2D view = new Rectangle2D.Double(-ox / scale, -oy / scale, getWidth() / scale, getHeight() / scale);
    tilt.paintBoard(g, layerKey(), this::paintBoard, -R, -R, boardW() + R, boardH() + R, view, this::repaint);
    ProjectingGraphics pg = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE);
    try {
      paintEdgeBanners(pg);   // lying on the table's edge
      paintHighlights(pg);
      paintCoords(pg);
      paintStates(pg);
      if (ViewOptions.on(Opt.ARROWS)) paintCameFrom(pg);
      paintLabels(pg);
    } finally { pg.dispose(); }
    paintPieces(g);   // each hex upright (see paintPieces)
    ProjectingGraphics ug = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.UPRIGHT);
    try {
      if (ViewOptions.on(Opt.MOVE_SIGNS)) paintMoveSigns(ug);
      paintLosses(ug);
      if (ViewOptions.on(Opt.DICE_PREVIEW)) paintTargetsInfo(ug);
      for (CombatAnim a : anims) a.paint(ug, R);
      paintCombatWindow(ug);
      if (panel != null && !film && panel.c.landCards()) { landing.update(g()); landing.paint(ug); }
    } finally { ug.dispose(); }
    if (panel != null && !film) {   // uppermost, lying on the board: the pieces standing in front never hide it (core standard "The line of sight on top")
      ProjectingGraphics lg = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE);
      try { paintFlares(lg); paintLosThreads(lg); } finally { lg.dispose(); }
    }
  }

  void trackTurn() {
    Game gm = g();
    boolean other = gm != gameSeen, started = keyBeforeStart && gm.historySize() > 0;
    if (other || started) {
      List<String> h = gm.historySize() > 0 ? gm.encodedHistory() : Collections.emptyList();
      String k = gm.scenario.code + "|" + gm.scenario.name + "|" + (h.isEmpty() ? "" : h.get(0));
      if (other && !k.equals(gameKey)) turnSeen = Integer.MIN_VALUE;   // another game: afresh (the same game rebuilt keeps them)
      gameSeen = gm; gameKey = k; keyBeforeStart = h.isEmpty();
    }
    if (gm.turn() != turnSeen) {
      turnSeen = gm.turn(); turnStart.clear();
      for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) turnStart.put(p.id, p.hex);
      selected = null;
    }
  }

  Color sideColor(Side s) {
    Game gm = g();
    if (gm == null) return s == Side.BOTTOM ? new Color(0x77777a) : new Color(0x7a4f33);
    return colour(gm.scenario.colour.get(s));
  }

  void paintBoard(Graphics2D g) {
    Game gm = g(); Board b = gm.board;
    for (Side sd : Side.values()) {   // side bands, named for the army whose baseline they border
      boolean top = (sd == Side.TOP) != flipped;
      double y = top ? 0 : boardH() - BAND;
      boolean plate = edgeBannersOn();   // the banners along the edge take the middle: the name on a plate at the left end (as CCN UE)
      ccue.ui.EdgeBands.band(g, new Rectangle2D.Double(0, y, boardW(), BAND), plate ? null : I18n.side(gm, sd), sideColor(sd));   // core v0.127.0
    }
    BufferedImage art = boardArt();
    if (art != null) {
      AffineTransform at = new AffineTransform();
      if (flipped) { at.translate(boardW(), boardH() - BAND); at.rotate(Math.PI); } else at.translate(0, BAND);
      at.scale(artW() * S / art.getWidth(), artH() * S / art.getHeight());
      g.drawImage(art, at, null);
    } else {
      g.setColor(new Color(0xd8c48a)); g.fill(new Rectangle2D.Double(0, BAND, boardW(), artH() * S));
      g.setColor(new Color(0x8a7a50)); g.setStroke(new BasicStroke(1.5f));
      for (Hex h : b.allHexes()) g.draw(hexPath(centre(h), R));
    }
    Scenario sc = gm.scenario;
    for (Map.Entry<Hex, String[]> e : sc.tiles.entrySet()) {   // the scenario's terrain tiles, as the module placed them
      Hex h = e.getKey();
      if (b.terrain(h) == Terrain.CLEAR && sc.terrain.containsKey(h) && sc.terrain.get(h) != Terrain.CLEAR) continue;   // a captured command tent, a razed village
      tile(g, h, e.getValue()[0], Integer.parseInt(e.getValue()[1]));
    }
  }
  // ---------------------------------------------------------------- Victory Banners along the board's edge

  /** The banners drawn along the edges just now: their cells (board units), hovers and sides, for the hover and the click. */
  final List<Rectangle2D> edgeRects = new ArrayList<>(); final List<String> edgeTips = new ArrayList<>(); final List<Side> edgeSides = new ArrayList<>();
  /** The band's name plates, while the banners are along the edge (the name moves to the plate at the band's left end). */
  boolean edgeBannersOn() { Game gm = g(); return gm != null && ViewOptions.on(Opt.EDGE_BANNERS) && !film; }
  /**
   * Victory Banners along the board's edge (core standard, core {@code ccue.ui.EdgeBanners}, v0.134.0; from CCN UE): each
   * side's banners won lie in the margin beyond its home row of hexes, one in each notch after a hex, in the order won: an
   * eliminated unit's block at its battlefield size with its strength when eliminated, a lost leader's block, an
   * objective's tile with a bright banner (an hourglass while held for the moment), a plain banner for anything else; grey
   * banners in the places still to fill. Hover for details; a click opens the side's Banner track.
   */
  void paintEdgeBanners(Graphics2D g) {
    edgeRects.clear(); edgeTips.clear(); edgeSides.clear();
    Game gm = g(); if (!edgeBannersOn()) return;
    double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
    for (Hex h : gm.board.allHexes()) { double y = centre(h).getY(); minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
    List<Double> topX = new ArrayList<>(), botX = new ArrayList<>();
    for (Hex h : gm.board.allHexes()) { Point2D c = centre(h); if (Math.abs(c.getY() - minY) < 1) topX.add(c.getX()); if (Math.abs(c.getY() - maxY) < 1) botX.add(c.getX()); }
    Collections.sort(topX); Collections.sort(botX);
    Graphics2D g2 = (Graphics2D) g.create();
    try {
      g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      for (Side sd : Side.values()) {
        boolean bottom = (sd == Side.BOTTOM) != flipped;
        List<Double> ax = bottom ? botX : topX;
        double apex = bottom ? maxY + R / 2 : minY - R / 2, edge = bottom ? boardH() : 0;   // the notches' line; the table's edge
        List<Msg> log = gm.bannerLog(sd); List<int[]> info = gm.bannerInfo(sd);
        List<Object[]> marks = new ArrayList<>();   // {piece or null, strength, objective index or -1, temporary, tip}
        for (int i = 0; i < log.size(); i++) {
          Msg m = log.get(i); int[] in = i < info.size() ? info.get(i) : null;
          Piece p = "banner.piece".equals(m.key) && m.args.length > 0 && m.args[0] instanceof Msg.P ? gm.piece(((Msg.P) m.args[0]).id) : null;
          String under = in != null && in[0] > 0 ? " \u2014 " + I18n.t("ui.track.turn", (in[0] + 1) / 2) : "";
          if (p != null) marks.add(new Object[] { p, in == null ? 0 : in[1], -1, false,
              (p.isLeader() ? I18n.t("ui.track.leader", I18n.piece(gm, p)) : I18n.t("ui.track.unit", I18n.piece(gm, p), in == null ? 0 : in[1])) + under });
          else marks.add(new Object[] { null, 0, -1, false, I18n.r(gm, m) + under });
        }
        int permanent = gm.banners(sd) - gm.heldObjectiveBanners(sd);
        while (marks.size() < permanent) marks.add(new Object[] { null, 0, -1, false, I18n.t("ui.track.banner") });
        for (int[] h : gm.heldObjectives(sd)) for (int k = 0; k < h[1]; k++)
          marks.add(new Object[] { null, 0, h[0], true, I18n.t("ui.track.held", BannerTrack.objectiveName(gm, h[0])) });
        int count = Math.max(gm.bannersNeeded(sd), marks.size());
        ccue.ui.EdgeBanners.Layout lay = ccue.ui.EdgeBanners.layout(ax, apex, edge, count, R);
        { // the army's name on a plate in the space before the first banner (as CCN UE): as large as the margin allows
          double tip = bottom ? maxY + R : minY - R, pad = R * 0.12, yc = (tip + edge) / 2;
          double room = (lay != null ? lay.slots.get(0) - lay.size / 2 - (lay.layers - 1) * lay.dx : ax.isEmpty() ? boardW() / 4 : ax.get(0)) - 2 * pad;
          double h = Math.min(Math.abs(edge - tip) * 0.74, R * 0.5); String name = I18n.side(gm, sd);
          while (h > 10 && plateWidth(name, h) > room) h -= 0.5;
          ccue.ui.EdgeBands.plate(g2, pad, yc, h, name, sideColor(sd), false);
        }
        if (lay == null) continue;
        BufferedImage vb = bannerImage(gm, sd);
        if (vb != null) {   // the places still to fill: a grey banner in each
          BufferedImage gv = greyBanner(vb);
          double ps = lay.size * 0.62, pw = vb.getWidth() >= vb.getHeight() ? ps : ps * vb.getWidth() / vb.getHeight(), ph = pw * vb.getHeight() / vb.getWidth();
          Composite c0 = g2.getComposite(); g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.8f));
          for (int i = marks.size(); i < gm.bannersNeeded(sd); i++) { double[] ce = lay.centre(i); g2.drawImage(gv, (int) Math.round(ce[0] - pw / 2), (int) Math.round(ce[1] - ph / 2), (int) Math.round(pw), (int) Math.round(ph), null); }
          g2.setComposite(c0);
        }
        Font f = lay.badgeFont();
        for (int i = 0; i < marks.size(); i++) {
          Object[] mk = marks.get(i); Piece p = (Piece) mk[0]; int obj = (Integer) mk[2];
          Rectangle2D r = lay.cell(i), hit = r;
          if (p != null) {   // the block at its size on the battlefield, held to the margin, standing on the cell's foot
            BufferedImage im = art(p);
            if (im != null) {
              double sc = Math.min(BLOCK, lay.gap * 0.9 / im.getHeight());   // one block at its true size (leaders too)
              double w = im.getWidth() * sc, h = im.getHeight() * sc, ix = r.getCenterX() - w / 2, iy = r.getMaxY() - h;
              // lying on the board's edge: face up, its bottom edge showing below and to the right (core v0.255.0 drawLaidFlat;
              // Mark, 2 Jan 2027, "The flat-lying blocks (on the banner track) should be displaying their bottom rather than top edges")
              ccue.ui.BannerTrack.drawLaidFlat(g2, im, new Rectangle((int) Math.round(ix), (int) Math.round(iy), (int) Math.round(w), (int) Math.round(h)), (double) GROUND.spec.padW / im.getWidth(), 0.16);
              hit = new Rectangle2D.Double(ix, iy, w, h);
              if (!p.isLeader() && (Integer) mk[1] > 0 && ViewOptions.on(Opt.EDGE_BANNER_STRENGTH)) ccue.ui.BannerTrack.badge(g2, String.valueOf(mk[1]), hit.getBounds(), f, !figures());
            }
          } else if (obj >= 0) ccue.ui.EdgeBanners.objective(g2, objectiveTile(gm, obj), vb, r, (Boolean) mk[3]);
          else if (vb != null) {
            double sc = Math.min(lay.size / vb.getWidth(), lay.size / vb.getHeight()) * 0.62, w = vb.getWidth() * sc, h = vb.getHeight() * sc;
            g2.drawImage(vb, (int) Math.round(r.getCenterX() - w / 2), (int) Math.round(r.getCenterY() - h / 2), (int) Math.round(w), (int) Math.round(h), null);
          }
          edgeRects.add(hit); edgeTips.add((String) mk[4]); edgeSides.add(sd);
        }
      }
    } finally { g2.dispose(); }
  }
  /** An objective's terrain tile (its first hex's), for its banner along the edge; null when it has none. */
  BufferedImage objectiveTile(Game gm, int i) {
    if (i < 0 || i >= gm.scenario.objectives.size()) return null;
    for (Hex h : gm.scenario.objectives.get(i).hexes) {
      String[] t = gm.scenario.tiles.get(h); if (t == null) continue;
      BufferedImage im = Art.get(t[0]); if (im == null) im = Art.get(t[0].replace('_', ' '));
      if (im != null) return im;
    }
    return null;
  }
  private static final Map<BufferedImage, BufferedImage> GREY = new WeakHashMap<>();
  static BufferedImage greyBanner(BufferedImage im) {
    return GREY.computeIfAbsent(im, a -> {
      BufferedImage out = new BufferedImage(a.getWidth(), a.getHeight(), BufferedImage.TYPE_INT_ARGB);
      for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
        int c = a.getRGB(x, y), al = c >>> 24, l = (int) (0.3 * ((c >> 16) & 255) + 0.59 * ((c >> 8) & 255) + 0.11 * (c & 255));
        l = 150 + l / 3; out.setRGB(x, y, (al << 24) | (l << 16) | (l << 8) | l);
      }
      return out;
    });
  }
  static double plateWidth(String name, double h) {
    BufferedImage im = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB); Graphics2D g = im.createGraphics();
    try { g.setFont(new Font("Serif", Font.BOLD, Math.max(9, (int) Math.round(h * 0.66)))); return g.getFontMetrics().stringWidth(name.toUpperCase(Locale.ROOT)) + h * 0.9; }
    finally { g.dispose(); }
  }
  /** For tests: the banners drawn along the edges at the last paint. */
  public int edgeBannerCount() { return edgeRects.size(); }
  /** The banner along the edge under a point on this canvas: its index, or -1. */
  int edgeBannerAt(Point pt) {
    if (edgeRects.isEmpty() || tilting()) return -1;
    Point2D b = toBoard(pt.x, pt.y);
    return ccue.ui.EdgeBanners.at(edgeRects, b.getX(), b.getY());   // core v0.138.0
  }
  /** A terrain tile (130 × 150, pointy-topped) on a hex, turned k × 60° clockwise (half a turn more on a turned board). */
  void tile(Graphics2D g, Hex h, String file, int k) {
    BufferedImage im = Art.get(file);
    if (im == null) im = Art.get(file.replace('_', ' '));   // scenario names carry '_' for spaces ("Rampart_Inner")
    if (im == null) return;
    Point2D p = centre(h);
    Graphics2D g2 = (Graphics2D) g.create();
    int rot = Math.floorMod(k + (flipped ? 3 : 0), 6);
    if (rot != 0) g2.rotate(rot * Math.PI / 3, p.getX(), p.getY());
    double w = im.getWidth() * S, hh = im.getHeight() * S;   // the module's tiles are drawn at board scale
    g2.drawImage(im, (int) Math.round(p.getX() - w / 2), (int) Math.round(p.getY() - hh / 2), (int) Math.round(w), (int) Math.round(hh), null);
    g2.dispose();
  }
  /** Ramparts without a tile of their own: an earth bank along each fortified hexside. */
  void paintRampartSides(Graphics2D g, Hex h) {
    Board b = g().board; Point2D p = centre(h);
    for (Hex n : b.ramparts(h)) {
      Point2D q = centre(n);
      double a = Math.atan2(q.getY() - p.getY(), q.getX() - p.getX()), rr = R - 8;
      Point2D c1 = new Point2D.Double(p.getX() + rr * Math.cos(a - Math.PI / 6), p.getY() + rr * Math.sin(a - Math.PI / 6));
      Point2D c2 = new Point2D.Double(p.getX() + rr * Math.cos(a + Math.PI / 6), p.getY() + rr * Math.sin(a + Math.PI / 6));
      g.setStroke(new BasicStroke(10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(110, 60, 30, 230)); g.draw(new Line2D.Double(c1, c2));
      g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(176, 120, 70)); g.draw(new Line2D.Double(c1, c2));
    }
  }

  /** Place names, drawn above the pieces along the hex's lower edge. */
  /** Hex coordinates (Display option; A1 the bottom left hex): small, at the top of each hex, under the pieces. The log
   *  always shows them. */
  void paintCoords(Graphics2D g) {
    if (!ViewOptions.on(Opt.HEX_COORDS)) return;
    Game gm = g();
    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17)); FontMetrics fm = g.getFontMetrics();
    for (Hex h : gm.board.allHexes()) {
      String t = gm.board.coord(h); Point2D c = centre(h);
      float x = (float) (c.getX() - fm.stringWidth(t) / 2.0), y = (float) (c.getY() - R * 0.62);
      g.setColor(new Color(255, 255, 255, 170)); g.drawString(t, x + 1, y + 1);
      g.setColor(new Color(40, 30, 10, 200)); g.drawString(t, x, y);
    }
  }
  void paintLabels(Graphics2D g) {
    if (!ViewOptions.on(Opt.PLACE_LABELS) && g().historySize() > 0) return;   // every place name before the start; Hide: none once it has begun
    Game gm = g(); Board b = gm.board;
    g.setFont(new Font("Serif", Font.BOLD | Font.ITALIC, 14)); g.setColor(new Color(0x2a1d0a));
    for (Hex h : b.allHexes()) {
      String l = b.label(h); if (l == null || l.isEmpty()) continue;
      Point2D p = centre(h);
      drawCentred(g, I18n.text().scenarioText(gm, "label." + h, l), p.getX(), p.getY() + R * 0.92, 3);
    }
  }

  void paintHighlights(Graphics2D g) {
    List<Hex> tour = panel == null ? previewLit : panel.tourHexes();
    if (!tour.isEmpty()) {
      double pulse = panel == null ? 0 : panel.tourPulse();
      for (Hex h : tour) {
        ccue.ui.TourHighlight.light(g, hexPath(centre(h), R - 3));   // tour highlights are medium blue (core TourHighlight)
        Board.Terrain t = g().board.terrain(h);
        if (pulse > 0 && (t == Board.Terrain.FORD || t == Board.Terrain.BRIDGE)) {   // the second phase: fords and bridges flash (core TourPhases)
          Graphics2D f = (Graphics2D) g.create(); f.setColor(new Color(255, 255, 255, (int) Math.round(150 * pulse)));
          f.setStroke(new BasicStroke((float) (R * 0.12))); f.draw(hexPath(centre(h), R - 5)); f.dispose();
        }
      }
      return;
    }
    if (panel != null) for (Hex h : panel.lessonHexes()) ccue.ui.TourHighlight.light(g, hexPath(centre(h), R - 3));   // a lesson step's light, under the play's own highlights
    paintForced(g);
    Decision d = g().decision(); planRetreat(d); if (d == null) return;
    boolean mine = c.canActOn(d);
    Color col = null;
    Map<Hex, RetreatPlan.End> ends = retreatEnds;
    if (mine && !ends.isEmpty()) { paintRetreatEnds(g, d, ends); return; }
    List<Hex> hs = new ArrayList<>();
    if ((d.kind == Kind.MOVE) && selected != null && mine) { hs.addAll(g().destinations(g().piece(selected)).keySet()); col = new Color(80, 200, 90, 110); }
    else if (d.kind == Kind.COMBAT && selected != null && mine) { hs.addAll(g().targets(g().piece(selected))); col = new Color(230, 60, 40, 120); }
    else if (!d.hexes.isEmpty() && mine) {
      hs.addAll(d.hexes);
      col = d.kind == Kind.RETREAT || d.kind == Kind.LEADER_RETREAT ? new Color(255, 160, 40, 130) : d.kind == Kind.BONUS_ATTACK ? new Color(230, 60, 40, 120) : new Color(80, 200, 90, 110);
    }
    if (col != null) for (Hex h : hs) {
      Path2D hp = hexPath(centre(h), R - 3);
      g.setColor(col); g.fill(hp);
      g.setColor(col.darker()); g.setStroke(new BasicStroke(3f)); g.draw(hp);
    }
    if (d.subject > 0) {   // the unit the decision is about (the retreating unit, the defender…)
      Piece s = g().piece(d.subject);
      if (s.hex != null) { g.setColor(new Color(255, 230, 90, 220)); g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 6 }, 0)); g.draw(hexPath(centre(s.hex), R - 5)); }
    }
    if (hover != null) { g.setColor(new Color(255, 255, 255, 120)); g.setStroke(new BasicStroke(3f)); g.draw(hexPath(centre(hover), R - 2)); }
    paintStillToMove(g);
  }

  // ---------------------------------------------------------------- point-and-click retreats (core v0.67.0)

  /** The ends of the retreat the current decision asks about (core standard "Point-and-click retreats"), worked out off
   *  the event thread from a snapshot of the history; empty while working or when there is none. */
  volatile Map<Hex, RetreatPlan.End> retreatEnds = Collections.emptyMap();
  String retreatKey;
  /** Work the plan out at once, on this thread (screenshots and tests). */
  public static boolean planSync;
  void planRetreat(Decision d) {
    Game gm = g();
    if (gm == null || d == null || !RetreatPlan.applies(d) || !c.canActOn(d) || ViewOptions.correction) { retreatEnds = Collections.emptyMap(); retreatKey = null; return; }
    List<String> hist = gm.encodedHistory();
    int floor = d.kind == Kind.IGNORE_FLAGS ? c.flagFloor() : 0;   // the automatic flags are the least (core FlagIgnore.askForMore)
    String key = hist.size() + ":" + (hist.isEmpty() ? "" : hist.get(hist.size() - 1)) + ":" + d.kind + d.subject + ":" + floor;
    if (key.equals(retreatKey)) return;
    retreatKey = key; retreatEnds = Collections.emptyMap();
    Scenario sc = gm.scenario;
    if (planSync) { retreatEnds = RetreatPlan.of(sc, hist, floor); return; }   // screenshots and tests
    ccue.engine.Workers.run(() -> RetreatPlan.of(sc, hist, floor), SwingUtilities::invokeLater,   // the shared workers (core Workers)
        m -> { if (key.equals(retreatKey)) { retreatEnds = m; repaint(); } }, ex -> { });
  }
  /** Every end hex lit, labelled Stay, the hexes moved, Join leader (must stop there) or the blocks lost; the way to the
   *  hex under the pointer drawn from the unit. */
  void paintRetreatEnds(Graphics2D g, Decision d, Map<Hex, RetreatPlan.End> ends) {
    Color col = new Color(255, 160, 40, 130);
    for (RetreatPlan.End e : ends.values()) {
      Path2D hp = hexPath(centre(e.hex), R - 3);
      Color cc = e.stay ? new Color(90, 160, 230, 120) : col;
      g.setColor(cc); g.fill(hp); g.setColor(cc.darker()); g.setStroke(new BasicStroke(3f)); g.draw(hp);
    }
    Piece s = g().piece(d.subject);
    if (s.hex != null) { g.setColor(new Color(255, 230, 90, 220)); g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 6 }, 0)); g.draw(hexPath(centre(s.hex), R - 5)); }
    RetreatPlan.End over = hover == null ? null : ends.get(hover);
    if (over != null && over.path.size() > 1) drawWay(g, over.path, new Color(255, 200, 60, 230));
    for (RetreatPlan.End e : ends.values()) {
      String l = e.stay ? I18n.t("ui.retreat.stay") : String.valueOf(e.distance());
      if (e.joins) l += " · " + I18n.t("ui.retreat.join");
      if (e.lost > 0) l += " · " + I18n.t("ui.retreat.lost", e.lost);
      Point2D p = centre(e.hex);
      tagAt(g, l, p.getX(), p.getY() - R * 0.62);
    }
    if (hover != null) { g.setColor(new Color(255, 255, 255, 120)); g.setStroke(new BasicStroke(3f)); g.draw(hexPath(centre(hover), R - 2)); }
  }
  void drawWay(Graphics2D g, List<Hex> way, Color c) {
    Path2D line = new Path2D.Double();
    for (int i = 0; i < way.size(); i++) { Point2D p = centre(way.get(i)); if (i == 0) line.moveTo(p.getX(), p.getY()); else line.lineTo(p.getX(), p.getY()); }
    g.setColor(new Color(0, 0, 0, 110)); g.setStroke(new BasicStroke(9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(line);
    g.setColor(c); g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(line);
    Point2D a = centre(way.get(way.size() - 2)), b = centre(way.get(way.size() - 1));
    double ang = Math.atan2(b.getY() - a.getY(), b.getX() - a.getX()), L = R * 0.32;
    Path2D head = new Path2D.Double(); head.moveTo(b.getX(), b.getY());
    head.lineTo(b.getX() - L * Math.cos(ang - 0.45), b.getY() - L * Math.sin(ang - 0.45));
    head.lineTo(b.getX() - L * Math.cos(ang + 0.45), b.getY() - L * Math.sin(ang + 0.45)); head.closePath();
    g.fill(head);
  }
  /** A hex label (an end hex's distance, Stay, Join leader): core HexLabel, the look of the dice labels, centred on (x, y). */
  void tagAt(Graphics2D g, String s, double x, double y) {
    double h = Math.max(16, R * 0.36);
    ccue.ui.HexLabel.paint(g, x, y - h / 2, h, null, s, null);
  }
  /** A forced retreat before it moves: the unit ringed and its one way drawn. */
  void paintForced(Graphics2D g) {
    long now = ccue.show.Clock.now();
    for (Object[] f : forced.values()) {
      if (now > (Long) f[1]) continue;
      @SuppressWarnings("unchecked") List<Hex> way = (List<Hex>) f[0];
      if (way.size() > 1) drawWay(g, way, new Color(255, 200, 60, 230));
      g.setColor(new Color(255, 230, 90, 235)); g.setStroke(new BasicStroke(5f)); g.draw(hexPath(centre(way.get(0)), R - 4));
    }
  }
  /** The retreat to this end hex in one click: the flags answered and every step made. */
  boolean clickRetreat(Hex h) {
    RetreatPlan.End e = retreatEnds.get(h);
    if (e == null) return false;
    retreatEnds = Collections.emptyMap(); retreatKey = null;
    for (Action a : e.actions) {
      Decision now = g().decision();
      if (now == null || !RetreatPlan.applies(now)) break;
      act(new Action(a.type, a.args.toArray(new String[0])));
    }
    return true;
  }

  /** Where a unit came from (standards, Mark 9 Nov 2026): pointing at a unit or Leader that has moved this turn shows,
   *  in the movement and combat phases, the hex it started the turn on (a faint dotted blue outline) and a faint
   *  dotted line from there to where it is. */
  /** Movement signs (core standards, MoveSigns; Mark, 20 Nov 2026): while a picked unit's reachable hexes show, each
   *  carries at its upper right a Stop sign where the terrain stops its movement and a No Battle sign where it could not
   *  battle after moving there, as its move would work it out (nothing changed). */
  void paintMoveSigns(Graphics2D g) {
    Decision d = g().decision();
    if (d == null || d.kind != Kind.MOVE || selected == null || !c.canActOn(d) || (panel != null && !panel.tourHexes().isEmpty())) return;
    Piece p = g().piece(selected);
    for (Map.Entry<Hex, Integer> e : g().destinations(p).entrySet()) {
      if (e.getValue() == 0) continue;
      boolean[] s = g().moveSigns(p, e.getKey(), e.getValue());
      if (!s[0] && !s[1]) continue;
      Point2D ct = centre(e.getKey());
      ccue.ui.MoveSigns.paint(g, ct.getX(), ct.getY(), R, s[0], s[1]);
    }
  }

  void paintCameFrom(Graphics2D g) {
    Game gm = g();
    if (gm.historySize() == 0 || hover == null) return;
    Game.Phase ph = gm.phase();
    if (ph != Game.Phase.MOVE && ph != Game.Phase.MOVE2 && ph != Game.Phase.COMBAT) return;
    for (Piece p : new Piece[] { gm.unitAt(hover), gm.leaderAt(hover) }) {
      if (p == null || p.gone || moving.containsKey(p.id)) continue;
      List<Hex> way = cameFromWay(gm, p);
      if (way == null) continue;
      Color c = BoardColours.CAME_FROM;
      Point2D a = centre(way.get(0)), b = centre(way.get(way.size() - 1));
      BoardColours.outline(g, in -> hexPath(a, R - in), new Color(c.getRed(), c.getGreen(), c.getBlue(), 170), true);
      if (a.distance(b) < 1) return;
      // through each hex of the way (as the move went), clear of the two end hexes' centres
      Path2D line = new Path2D.Double();
      for (int i = 0; i < way.size(); i++) {
        Point2D q = centre(way.get(i));
        if (i == 0 || i == way.size() - 1) {
          Point2D o = centre(way.get(i == 0 ? 1 : i - 1)); double dx = o.getX() - q.getX(), dy = o.getY() - q.getY(), len = Math.max(1, Math.hypot(dx, dy));
          q = new Point2D.Double(q.getX() + dx / len * R * 0.4, q.getY() + dy / len * R * 0.4);
        }
        if (i == 0) line.moveTo(q.getX(), q.getY()); else line.lineTo(q.getX(), q.getY());
      }
      g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 150));
      g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 3, 9 }, 0));
      g.draw(line);
      return;
    }
  }

  /** Unit states as outlines (standards, Mark 11 Nov 2026): ordered mid-blue, moved light blue, may still battle amber
   *  (lighter once moved), attacking yellow, the target dotted red, finished grey; each fading into its hex. */
  void paintStates(Graphics2D g) {
    Game gm = g();
    if (gm.historySize() == 0 || gm.phase() == Game.Phase.OVER) return;
    Decision d = gm.decision();
    Game.Phase ph = gm.phase();
    Object[] bt = gm.battleNow();
    int att = bt == null ? 0 : (Integer) bt[0], def = bt == null ? 0 : (Integer) bt[1];
    Hex tgt = bt == null ? null : (Hex) bt[2];
    Integer aim = selected != null && d != null && d.kind == Kind.COMBAT ? selected : null;
    Set<Hex> drawn = new HashSet<>();
    if (tgt != null) { ccue.ui.UnitStates.paint(g, hexPath(centre(tgt), R), ccue.ui.UnitStates.State.TARGET, false, false, R); drawn.add(tgt); }
    else if (def > 0 && gm.piece(def).hex != null) { Hex h = gm.piece(def).hex; ccue.ui.UnitStates.paint(g, hexPath(centre(h), R), ccue.ui.UnitStates.State.TARGET, false, false, R); drawn.add(h); }
    for (Piece p : gm.pieces()) {
      if (p.gone || p.hex == null || p.side != gm.active() || drawn.contains(p.hex)) continue;
      if (p.isLeader() && gm.unitAt(p.hex) != null) continue;   // the unit's outline stands for both
      ccue.ui.UnitStates.State st = state(gm, p, ph, att, aim);
      if (st == null) continue;
      Hex h = p.hex; drawn.add(h);
      int w = orderWait.waiting() ? orderWait.piece() : -1; Piece wl = gm.leaderAt(h);
      if (w >= 0 && (w == p.id || (wl != null && wl.id == w))) {   // its take-back waits the double-click time: shown at once, dimmed (core v0.251.1)
        Graphics2D dg = (Graphics2D) g.create(); dg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.3f));
        ccue.ui.UnitStates.paint(dg, hexPath(centre(h), R), st, selected != null && selected == p.id, false, R); dg.dispose(); continue;
      }
      ccue.ui.UnitStates.paint(g, hexPath(centre(h), R), st, selected != null && selected == p.id, false, R);
    }
  }
  /** The state outline of one of the active side's pieces (core UnitStates, v0.129.0), or null for none. Done (grey) as
   *  soon as it has no legal action left, not at the end of the turn. */
  ccue.ui.UnitStates.State state(Game gm, Piece p, Game.Phase ph, int att, Integer aim) {
    if (p.id == att || (aim != null && aim == p.id)) return ccue.ui.UnitStates.State.ATTACKING;
    if (!p.ordered && !p.detached) return null;
    if (ccue.ui.UnitStates.done(true, gm.isSpent(p), false)) return ccue.ui.UnitStates.State.DONE;
    switch (ph) {
      case ORDER: return ccue.ui.UnitStates.State.ORDERED;
      case MOVE: case MOVE2: return p.moved > 0 ? ccue.ui.UnitStates.State.MOVED : ccue.ui.UnitStates.State.ORDERED;
      case COMBAT: return p.moved > 0 ? ccue.ui.UnitStates.State.CAN_BATTLE_MOVED : ccue.ui.UnitStates.State.CAN_BATTLE;
      default: return null;
    }
  }
  // ---------------------------------------------------------------- blocks

  /** The block picture of a piece (its sticker on a block of its army's colour). */
  static BufferedImage art(Piece p) { return Art.get(artFile(p)); }
  /** The block view's picture: the art's block with its label 1 mm in from the face's edge, a Leader's face at GMT's
   *  16 x 21 or 21 x 26 mm (BlockFaces; core v0.198.1). */
  static BufferedImage blockArt(Piece p) {
    String f = artFile(p);
    return BlockFaces.of(f, Art.get(f), faceMm(p), p.isLeader() ? (p.mountedLeader() ? 26 : 21) : 0);
  }
  /** The module's sticker for a block: red (top) or blue (bottom) army, by unit type; leaders by kind. */
  static String artFile(Piece p) {
    boolean red = p.side == Side.TOP;
    if (p.isLeader()) {
      switch (p.leaderKind) {
        case MOUNTED: return red ? "Red-MountedLeader.png" : "MountedLeader.png";
        case COMMANDER: return red ? "Army Leader.png" : "Army Leader Blue.png";
        default: return p.name != null && p.art != null && p.art.contains("Army_Leader") ? (red ? "Army Leader.png" : "Army Leader Blue.png") : red ? "Red-ArmyLeader.png" : "FootLeader.png";
      }
    }
    switch (p.kind) {
      case SSPC: return red ? "Red-SSpC.png" : "Samurai Spearmen Cavalry.png";
      case SBC: return red ? "Red-SBC.png" : "Samurai Bowmen Cavalry.png";
      case SSP: return red ? "Red-SSp2.png" : "Samurai Spearmen v5.png";
      case SB: return red ? "Red-SSB2.png" : "Samurai Bowmen.png";
      case ASP: return red ? "Red-ASP.png" : "Ashigaru Spearmen.png";
      case AB: return red ? "Red-AB.png" : "Ashigaru Bowmen.png";
      case AA: return red ? "Red-AA.png" : "Ashigaru Arquebusiers.png";
      case LI: return red ? "Red-LI.png" : "Levies Irregular Infantry.png";
      case SN: return red ? "unit_red_naginata.png" : "unit_blue_naginata.png";
      case SND: return red ? "unit_red_nodachi.png" : "unit_blue_nodachi.png";
      default: return red ? "Bodyguard.png" : "Bodyguard Blue.png";
    }
  }
  /** Figures view: the unit's figures cut out of its sticker (made 2x the sticker's size, see tools/fig), or null. */
  BufferedImage figArt(Piece p) {
    return p.isLeader() || !figures() ? null : Art.get("fig_" + artFile(p));
  }
  /** The battlefield drawn as figures: the display's choice, or a battle close-up under way. */
  boolean figures() { return ViewOptions.on(Opt.FIGURES) || camera.active() && (camera.mode == ccue.ui.CloseUpCamera.Mode.ZOOM || inVignette); }
  /** Figures stand a little larger than the picture on the block, and spread wider than blocks. */
  static final double FIG_SIZE = 1.18, FIG_SPREAD_X = 1.30, FIG_SPREAD_Y = 1.20;
  private static final Map<String, Color> frameColours = new HashMap<>();
  /** The colour of an army's blocks, read off the sticker's frame (left edge, half way down). */
  Color armyColour(Piece p) {
    return frameColours.computeIfAbsent(p.art, k -> {
      BufferedImage im = Art.get(k + ".png");
      if (im == null) return sideColor(p.side);
      int y = im.getHeight() / 2; long r = 0, gg = 0, b = 0; int n = 0;
      for (int x = 1; x < Math.max(2, im.getWidth() / 30); x++) { int c = im.getRGB(x, y); if ((c >>> 24) < 128) continue; r += (c >> 16) & 255; gg += (c >> 8) & 255; b += c & 255; n++; }
      return n == 0 ? sideColor(p.side) : new Color((int) (r / n), (int) (gg / n), (int) (b / n));
    });
  }
  /** Foot units stand two up (two files side by side); mounted units, chariots and elephants in one file. */
  static boolean twoUp(Piece u) { return u.kind.foot && u.blocks >= 2 && !u.kind.bodyguard(); }
  static final double FILE_DX = 0.27, FILE_DY = 0.21, TWO_UP_GAP = 0.98;
  /** A block's published face width (Mark 30 Dec 2026, "Yes, all three games": true-size blocks against GMT's 54 mm hex):
   *  foot and the Bodyguard 16 mm, cavalry 21 mm; Leaders 16 x 21 mm (foot Leader, Army Commander) or 21 x 26 mm (mounted). */
  static double faceMm(Piece p) { return p.isLeader() ? (p.mountedLeader() ? 21 : 16) : p.kind.foot ? 16 : 21; }
  /** The scale a piece's block picture is drawn at: its face at true size (core TrueSize), whatever the formation; a bigger
   *  unit is arranged to fit its hex, never shrunk. */
  static double trueScale(Piece p, BufferedImage im) {
    return ccue.ui.TrueSize.scale(faceMm(p), GROUND.spec.faceWidth(im), GROUND.spec.unitsPerMm, BLOCK);
  }
  static double blockScale(Piece u, BufferedImage im) { return trueScale(u, im); }
  /** Block centres (board units, from the hex centre), back block first. */
  static double[][] formation(Piece u, double bw, double bh) {
    int n = Math.max(1, Math.min(u.blocks, 6));
    double dx = bw * FILE_DX, dy = bh * FILE_DY;
    if (twoUp(u)) {
      int deep = (n + 1) / 2; double gap = bw * TWO_UP_GAP;
      double cx = (gap + (deep - 1) * dx) / 2, cy = -(deep - 1) * dy / 2;
      List<double[]> l = new ArrayList<>();
      for (int k = deep - 1; k >= 0; k--) for (int col = 0; col < 2; col++) { int idx = k * 2 + col; if (idx >= n) continue; l.add(new double[] { col * gap + k * dx - cx, -k * dy - cy }); }
      return l.toArray(new double[0][]);
    }
    double[][] f = new double[n][];
    for (int i = 0; i < n; i++) { int j = n - 1 - i; f[i] = new double[] { (j - (n - 1) / 2.0) * dx, -(j - (n - 1) / 2.0) * dy }; }
    return f;
  }
  /** The flat Blocks view's layout (core FlatBlocks, standards "Flat multi-block layout", v0.241.0; Mark, 1 Jan 2027: "the
   *  layout model here is core and intended to be used by all CCue modules") with Samurai Battles' own spacing: a step
   *  back of 0.27 x 0.21 of the block's picture (its look until now), spread up to 2 times while the hex allows; foot
   *  (the Bodyguard too) two up, the files 2.5 mm apart as Medieval's; mounted units in one file; the Leader's block
   *  tucked in behind at the upper left. No counters or markers stand on Samurai Battles' hexes. */
  static final ccue.ui.FlatBlocks FLAT = new ccue.ui.FlatBlocks(flatSpec());
  static ccue.ui.FlatBlocks.Spec flatSpec() {
    ccue.ui.FlatBlocks.Spec s = new ccue.ui.FlatBlocks.Spec();
    s.stepXmm = 0; s.stepYmm = 0; s.stepXshare = FILE_DX; s.stepYshare = FILE_DY;
    s.kMax = 2; s.kMaxMounted = 2; s.fit = true;
    s.twoUpGapFace = 0; s.twoUpGapShare = 1; s.twoUpGapMm = 2.5;   // the files 2.5 mm apart, as Medieval's (coordinator, 1 Jan 2027)
    s.leaderTwoUpX = 0.35; s.leaderTwoUpY = 0.30; s.leaderFileX = 0.30; s.leaderFileY = 0.46;
    return s;
  }
  /** The layout of u's hex in the flat Blocks view (mm from the hex centre, picture centres), or null (tilted, Figures,
   *  Labels, One block, no art). The Leader's place is moved for a narrower Leader: half the difference in from the
   *  widest, and a foot Leader 2 mm lower (Mark, 30 Dec 2026). */
  ccue.ui.FlatBlocks.Layout flatLayout(Piece u) {
    if (u == null || tilting() || figures() || labels() || g() == null) return null;
    BufferedImage im = blockArt(u); if (im == null) return null;
    double upm = labelUpm(), sc = blockScale(u, im);
    ccue.ui.FlatBlocks.Ask a = new ccue.ui.FlatBlocks.Ask();
    a.n = Math.max(1, Math.min(u.blocks, 6)); a.picW = im.getWidth() * sc / upm; a.picH = im.getHeight() * sc / upm; a.faceW = faceMm(u);
    a.sideX = GROUND.spec.padW * sc / upm; a.twoUp = u.kind.foot && a.n >= 2; a.mounted = !u.kind.foot;   // the Bodyguard two up too, as every foot unit
    Piece l = u.hex == null ? null : g().leaderAt(u.hex); BufferedImage li = l == null ? null : blockArt(l);
    if (li != null) { double ls = trueScale(l, li); a.leaderW = li.getWidth() * ls / upm; a.leaderH = li.getHeight() * ls / upm; }
    ccue.ui.FlatBlocks.Layout lay = FLAT.solve(a);
    if (lay.leader == null || l == null) return lay;
    double lm = faceMm(l), in = (21 - lm) / 2, down = lm == 16 ? 2 : 0;
    ccue.ui.FlatBlocks.Layout o = new ccue.ui.FlatBlocks.Layout();
    o.blocks = lay.blocks; o.marker = lay.marker; o.base = lay.base; o.k = lay.k;
    o.leader = new double[] { lay.leader[0] + in, lay.leader[1] + down };
    return o;
  }
  /** The blocks' centres (board units from the hex centre), back block first: core FlatBlocks in the flat Blocks view,
   *  else the formation. */
  double[][] flatForm(Piece u, double iw, double ih) {
    ccue.ui.FlatBlocks.Layout lay = flatLayout(u);
    if (lay == null) return formation(u, iw, ih);
    double upm = labelUpm(); double[][] f = new double[lay.blocks.length][];
    for (int i = 0; i < f.length; i++) f[i] = new double[] { lay.blocks[i][0] * upm, lay.blocks[i][1] * upm };
    return f;
  }
  /** One block and Labels: the unit's and its Leader's face centres (board units from the hex centre; either may be
   *  absent: a unit alone, a Leader alone). One block from core OneBlockLayout (v0.243.0, standards "One block layout"):
   *  a block's face centre flat, or its x and its front face's foot on the ground tilted, made face centres here (oneBox
   *  stands each block on its foot). Labels from core LabelLayout (v0.244.0, standards "Labels layout"; Mark, 1 Jan 2027,
   *  21:48, "Yes to the labels sheet"): label centres, never tilted. The tables' Leader is a mounted Leader's; a foot
   *  Leader's smaller piece keeps the same right edge, and its foot (One block) or its top (Labels, where he stands behind
   *  at the upper right and his top is what shows). Null when neither view is on. */
  Point2D[] onePlaces(Piece u) { return u == null ? null : piecePlaces(u, u.hex == null || g() == null ? null : g().leaderAt(u.hex)); }
  Point2D[] piecePlaces(Piece u, Piece l) {
    if (!labels() || g() == null || (u == null && l == null)) return null;
    boolean one = ViewOptions.oneBlock(), tl = one && tilting();
    ccue.ui.PieceSizes.Kind uk = u == null ? null : labelKind(u), big = ccue.ui.PieceSizes.Kind.LEADER;
    ccue.ui.OneBlockLayout.Mix mix = new ccue.ui.OneBlockLayout.Mix(uk, l != null, ccue.ui.OneBlockLayout.Marker.NONE, false, false, tl);
    ccue.ui.OneBlockLayout.Places p = one ? ccue.ui.OneBlockLayout.get(mix) : ccue.ui.LabelLayout.get(mix);
    if (p == null || (u != null && p.unit == null) || (u == null && p.leader == null)) return null;
    double upm = labelUpm();
    Point2D pu = u == null ? null : new Point2D.Double(p.unit[0] * upm, (p.unit[1] - (tl ? (one ? uk.oneH() : uk.labelH()) / 2 : 0)) * upm);
    Point2D pl = null;
    if (l != null && p.leader != null) {
      ccue.ui.PieceSizes.Kind lk = labelKind(l);
      if (one) {
        double dx = (big.oneW() - lk.oneW()) / 2, dy = (big.oneH() - lk.oneH()) / 2;
        pl = new Point2D.Double((p.leader[0] + dx) * upm, (tl ? p.leader[1] - lk.oneH() / 2 : p.leader[1] + dy) * upm);
      } else {
        double dx = (big.labelW() - lk.labelW()) / 2, dy = (big.labelH() - lk.labelH()) / 2;
        pl = new Point2D.Double((p.leader[0] + dx) * upm, (p.leader[1] - dy) * upm);
      }
    }
    return new Point2D[] { pu, pl };
  }
  /** Where an attached leader stands (offset from the hex centre): tucked in behind the unit, its top showing. */
  Point2D leaderOffset(Piece u) {
    BufferedImage im = art(u);
    if (im == null) return new Point2D.Double(-R * 0.45, -R * 0.42);
    double sc = blockScale(u, im), iw = im.getWidth() * sc, ih = im.getHeight() * sc;
    int n = Math.max(1, Math.min(u.blocks, 6));
    double dx = iw * FILE_DX, dy = ih * FILE_DY;
    // a narrower Leader block stands closer in, by half the difference from the widest (core v0.199.3; Mark 30 Dec 2026:
    // "smaller leader blocks (CCSB foot leader) can be a little closer into their hex")
    double in = (21 - leaderMmAt(u)) / 2 * labelUpm();
    double down = leaderMmAt(u) == 16 ? 2 * labelUpm() : 0;   // a foot Leader 2 mm lower (Mark 30 Dec 2026, 20:32: "lower the foot leader blocks to this Y")
    if (twoUp(u)) {
      int deep = (n + 1) / 2; double gap = iw * TWO_UP_GAP, cx = (gap + (deep - 1) * dx) / 2, cy = -(deep - 1) * dy / 2;
      return new Point2D.Double(deep * dx - cx - iw * 0.35 + in, -deep * dy - cy - ih * 0.30 + down);
    }
    return new Point2D.Double(-(n - 1) / 2.0 * dx - iw * 0.30 + in, -(n - 1) / 2.0 * dy - ih * 0.46 + down);
  }
  /** The room a Leader's name plate keeps inside: his own hex (flat board); none while drawn standing up tilted. */
  java.awt.Shape nameRoom(Piece l) { return l.hex == null || uprightAt != null ? null : hexPath(centre(l.hex), R); }
  /** The attached Leader's block width (mm): 16 for a foot Leader or commander, 21 mounted; the widest when none. */
  double leaderMmAt(Piece u) { Piece l = u == null || u.hex == null ? null : g().leaderAt(u.hex); return l == null ? 21 : faceMm(l); }
  Point2D leaderSpot(Point2D p, Piece u) {
    if (u == null) return p;
    if (leaderFigure(u)) return p;   // figures: his full-length figure behind his unit (Mark 31 Dec 2026)
    if (figures()) return new Point2D.Double(p.getX() - R * 0.58, p.getY() - R * 0.50);   // figures: the leader stands above the unit, to the left
    if (labels()) { Point2D[] o = onePlaces(u); if (o != null && o[1] != null) return new Point2D.Double(p.getX() + o[1].getX(), p.getY() + o[1].getY()); }   // One block and Labels: core OneBlockLayout / LabelLayout
    if (labels()) { Point2D o = labelPlaces(u).leader(labelUpm()); return new Point2D.Double(p.getX() + o.getX(), p.getY() + o.getY()); }
    ccue.ui.FlatBlocks.Layout lay = flatLayout(u);
    if (lay != null && lay.leader != null) return new Point2D.Double(p.getX() + lay.leader[0] * labelUpm(), p.getY() + lay.leader[1] * labelUpm());
    Point2D o = leaderOffset(u);
    return new Point2D.Double(p.getX() + o.getX(), p.getY() + o.getY());
  }
  static final double LEADER_ATTACHED = 0.85, LEADER_ALONE = 1.05;
  /** The hex of an attached leader whose block is under the point, or null. */
  Hex leaderHexAt(Point pt) {
    for (Piece l : g().pieces()) {
      if (!l.isLeader() || l.gone || l.hex == null) continue;
      Piece u = g().unitAt(l.hex); if (u == null) continue;
      Point2D q = toBoardUpright(pt.x, pt.y, centre(l.hex)); double x = q.getX(), y = q.getY();   // standing up on its hex when tilted
      Point2D c0 = leaderSpot(centre(l.hex), u);
      BufferedImage im = art(l); double half = (im == null ? 57 * LEADER_ATTACHED : im.getWidth() * trueScale(l, im)) / 2;
      if (Math.abs(x - c0.getX()) < half && y > c0.getY() - half && y < c0.getY() + (figures() ? half : -half * 0.1)) return l.hex;   // the leader's visible top only: the rest is the unit
    }
    return null;
  }
  /** True when a click lands on the attached leader's block rather than the unit. */
  boolean onLeader(Hex h, MouseEvent e) {
    Piece u = g().unitAt(h), l = g().leaderAt(h);
    if (l == null) return false;
    if (u == null) return true;
    if (!hit.isEmpty()) { Piece hp = pieceHit(e.getPoint()); return hp != null && hp.id == l.id; }   // the Leader drawn on top there (core PieceHit, v0.251.0)
    Point2D c0 = leaderSpot(centre(h), u);
    BufferedImage im = art(l); double half = (im == null ? 57 * LEADER_ATTACHED : im.getWidth() * trueScale(l, im)) / 2 + 3;
    Point2D q = toBoardUpright(e.getX(), e.getY(), centre(h)); double x = q.getX(), y = q.getY();
    return Math.abs(x - c0.getX()) < half && y > c0.getY() - half && y < c0.getY() + (figures() ? half : -half * 0.1);
  }

  // ---------------------------------------------------------------- what a click means (core PieceHit, v0.251.0/.1)
  /** Mark, 2 Jan 2027: "do this by which drawn layer occurs first (highest) at the click point". Every block, figure,
   *  label and Leader is recorded as it is painted, in paint order, in the coordinates clicks come in; only pictures'
   *  drawn pixels count (figures are never padded). Shadows, bases, outlines, plates and numbers are not recorded. */
  final ccue.ui.PieceHit hit = new ccue.ui.PieceHit(3);
  /** Set only while the live battlefield is painted: the inverse of the component's own transform (HiDPI). */
  private AffineTransform hitBase;
  /** The piece drawn on top at a point at the last live paint, or null (none there, or before the first paint). */
  Piece pieceHit(Point pt) {
    if (hit.isEmpty() || g() == null) return null;
    int id = hit.at(pt.x, pt.y); if (id < 0) return null;
    Piece p; try { p = g().piece(id); } catch (RuntimeException ex) { return null; }   // gone since the paint
    return p == null || p.gone || p.hex == null ? null : p;
  }
  private AffineTransform clickTransform(Graphics2D g) { AffineTransform t = new AffineTransform(hitBase); t.concatenate(g.getTransform()); return t; }
  private ccue.ui.PieceHit.Role hitRole(Piece p) { return p.isLeader() ? ccue.ui.PieceHit.Role.LEADER : ccue.ui.PieceHit.Role.UNIT; }
  /** A piece drawn as a shape (a label, a One block block, a standard). */
  void noteShape(Graphics2D g, Piece p, Shape drawn) { noteShape(g, p, drawn, true); }
  /** @param edge the piece's outline is drawn on its edge (a block, a label), so half a line beyond the shape counts too */
  void noteShape(Graphics2D g, Piece p, Shape drawn, boolean edge) {
    if (hitBase == null || g == null || p == null || film) return;
    Shape dev = clickTransform(g).createTransformedShape(drawn);
    hit.add(p.id, hitRole(p), dev);
    if (edge) hit.add(p.id, hitRole(p), EDGE.createStrokedShape(dev));   // the outline drawn on its edge, half outside the shape (a block's bevel line)
  }
  /** A standing block's edge (its picture's soft rim, drawn a pixel beyond the picture), as the piece. */
  void noteEdge(Graphics2D g, Piece p, double[] r) {
    if (hitBase == null || g == null || p == null || film) return;
    hit.add(p.id, hitRole(p), EDGE.createStrokedShape(clickTransform(g).createTransformedShape(new Rectangle2D.Double(r[0], r[1], r[2], r[3]))));
  }
  /** The width of a piece's outline, in screen pixels (core PieceHit counts it as the piece). */
  private static final BasicStroke EDGE = new BasicStroke(1.4f);
  /** A piece drawn as a picture at (x, y), w by h, as drawImage: only its drawn pixels count. */
  void noteArt(Graphics2D g, Piece p, BufferedImage im, double x, double y, double w, double h) {
    if (hitBase == null || g == null || p == null || film) return;
    if (im == null) { noteShape(g, p, new Rectangle2D.Double(x, y, w, h)); return; }
    AffineTransform t = clickTransform(g); t.translate(x, y); t.scale(w / im.getWidth(), h / im.getHeight());
    double sx = Math.hypot(t.getScaleX(), t.getShearY()), sy = Math.hypot(t.getShearX(), t.getScaleY());
    if (sx < 1 && sy < 1) {
      // drawn smaller than the picture (and tilted, perhaps): its pixels as they come out on screen, smoothed together, so
      // a press lands where the soldiers show, not where the picture's own pixels were
      Rectangle bd = t.createTransformedShape(new Rectangle2D.Double(0, 0, im.getWidth(), im.getHeight())).getBounds();
      double fx = t.getTranslateX() - bd.x, fy = t.getTranslateY() - bd.y;
      List<Object> key = Arrays.asList(System.identityHashCode(im), im.getWidth(), im.getHeight(), bd.width, bd.height,
        Math.round(t.getScaleX() * 2000), Math.round(t.getShearX() * 2000), Math.round(t.getShearY() * 2000), Math.round(t.getScaleY() * 2000),
        Math.round(fx * 4), Math.round(fy * 4));
      BufferedImage m;
      synchronized (HIT_MASKS) { m = HIT_MASKS.get(key); }
      if (m == null) {
        m = new BufferedImage(Math.max(1, bd.width), Math.max(1, bd.height), BufferedImage.TYPE_INT_ARGB);
        Graphics2D mg = m.createGraphics();
        mg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        mg.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        AffineTransform mt = AffineTransform.getTranslateInstance(-bd.x, -bd.y); mt.concatenate(t);
        mg.drawImage(im, mt, null); mg.dispose();
        for (int yy = 0; yy < m.getHeight(); yy++) for (int xx = 0; xx < m.getWidth(); xx++) {   // a pixel counts where it is mostly covered (a faint rim does not show)
          int al = m.getRGB(xx, yy) >>> 24; m.setRGB(xx, yy, al >= HIT_ALPHA ? 0xff000000 : 0);
        }
        synchronized (HIT_MASKS) { HIT_MASKS.put(key, m); }
      }
      hit.addImage(p.id, hitRole(p), m, AffineTransform.getTranslateInstance(bd.x, bd.y));
      return;
    }
    hit.addImage(p.id, hitRole(p), im, t);
  }
  /** How covered a pixel of a smaller-drawn picture must be to count as drawn (of 255). */
  static int HIT_ALPHA = Integer.getInteger("ccsbue.hitAlpha", 70);
  /** Pictures as drawn smaller on screen, by picture, size, slant and place within a pixel (core PieceHit reads their
   *  pixels); the last 4000 kept. */
  private static final Map<List<Object>, BufferedImage> HIT_MASKS = new LinkedHashMap<List<Object>, BufferedImage>(256, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<List<Object>, BufferedImage> e) { return size() > 4000; }
  };
  /** A Leader's standard as core LeaderMark.standard draws it (medal, staff and crossbar; not its shadows). */
  static Shape standardShape(double x, double y, double dia, double staff) {
    double r = dia / 2, sw = Math.max(1.6, dia * 0.07), bar = dia * 0.62, by = y + r + dia * 0.12;
    Area a = new Area(new Ellipse2D.Double(x - r, y - r, dia, dia));
    a.add(new Area(new Rectangle2D.Double(x - sw * 0.9, y, sw * 1.8, r + staff + sw * 0.6)));
    a.add(new Area(new Rectangle2D.Double(x - bar / 2, by - sw * 0.7, bar, dia * 0.55 + sw * 0.7)));
    return a;
  }

  /** Power of Three First Strike: the enemy units next to the chosen unit. */
  static List<Hex> soloFsTargets(Game gm, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (p == null || p.hex == null) return l;
    for (Hex n : gm.board.neighbours(p.hex)) { Piece e = gm.unitAt(n); if (e != null && e.side != p.side) l.add(n); }
    return l;
  }

  /** Tests (core PressCheck.measure): hexes whose pieces are left out of the next paints. */
  final Set<Hex> hiddenForTest = new HashSet<>();
  void paintPieces(Graphics2D g0) {
    if (noPieces) return;   // the browser's Terrain only
    Game gm = g(); Decision d = gm.decision();
    List<Hex> hexes = new ArrayList<>(gm.board.allHexes());
    hexes.sort(Comparator.comparingDouble(h -> centre(h).getY()));
    boolean tilted = tilting();
    Graphics2D g = g0;
    try {
    for (Hex h : hexes) {
      Piece u = gm.unitAt(h), l = gm.leaderAt(h);
      if (u == null && l == null || hiddenForTest.contains(h)) continue;
      Point2D p = centre(h);
      Point2D mv = u != null ? movingAt(u.id) : movingAt(l.id);
      if (mv != null) p = mv;
      if (tilted) {   // tilted: this hex's pieces stand up, placed and sized as the board is where they stand
        if (g != g0) g.dispose();
        g = (Graphics2D) g0.create(); g.transform(tilt.upright(p));
        uprightAt = p;
      } else uprightAt = null;
      unitWithLeader = u != null && l != null;
      if (u != null && l != null && (!figures() || leaderFigure(l))) paintLeader(g, l, leaderSpot(p, u), true, d);   // behind the unit's blocks (labels: behind it at the upper right, core PieceSizes.places)
      if (u != null) {
        Point2D pu = p;
        for (CombatAnim a : anims) if (a.shooterId == u.id) { Point2D o = a.lunge(); pu = new Point2D.Double(p.getX() + o.getX(), p.getY() + o.getY()); }
        Point2D[] one = labels() ? onePlaces(u) : null;
        if (one != null) pu = new Point2D.Double(pu.getX() + one[0].getX(), pu.getY() + one[0].getY());   // One block and Labels: core OneBlockLayout / LabelLayout place a unit alone too
        else if (labels() && l != null) { Point2D o = labelPlaces(u).unit(labelUpm()); pu = new Point2D.Double(pu.getX() + o.getX(), pu.getY() + o.getY()); }
        paintUnit(g, u, pu, d);
        if (l != null && figures() && !leaderFigure(l)) paintLeader(g, l, leaderSpot(p, u), true, d);   // figures: the leader stands above the unit
      } else {
        Point2D[] lone = labels() ? piecePlaces(null, l) : null;   // a Leader alone: his place from the same tables (core v0.243.4: no further forward than a lone mounted block)
        paintLeader(g, l, lone != null && lone[1] != null ? new Point2D.Double(p.getX() + lone[1].getX(), p.getY() + lone[1].getY()) : p, false, d);
      }
    }
    } finally { if (g != g0) g.dispose(); uprightAt = null; unitWithLeader = false; }
  }

  // ---- blocks standing on the tilted ground (core StandingBlocks, v0.159.0; standard "Blocks stand on the ground of
  // their hex", the look of the back of the GMT box): each block's foot on the ground inside its own hex, back rows
  // first, a crisp shadow drawn just before each block; an attached Leader on his own block behind the unit (Samurai
  // Battles' Leaders are blocks: core LeaderMark BLOCK). Tilted views only.
  /** The block pictures (art/*.png, about 4.4 px a millimetre): the face from the left and bottom edges, the block's top
   *  and right side 13 px up and 14 px across; units 102 or 115 px, Leaders 62 px wide. */
  static final ccue.ui.StandingBlocks GROUND = new ccue.ui.StandingBlocks(groundSpec());
  static ccue.ui.StandingBlocks.Spec groundSpec() {
    ccue.ui.StandingBlocks.Spec s = new ccue.ui.StandingBlocks.Spec();
    s.hexR = R; s.unitsPerMm = ccue.ui.TrueSize.unitsPerMm(R, ccue.ui.TrueSize.GMT_HEX_MM);
    s.pxPerMm = 4.4; s.depthMm = 8; s.depthX = 13; s.depthY = 13; s.clear = 0; s.padW = 14; s.padH = 13;
    s.leaderMm = 21;   // an attached Leader's block face at true size: room for the widest (a mounted Leader)
    return s;
  }
  /** While paintPieces draws a hex tilted: the board point its upright graphics stands at; else null. */
  Point2D uprightAt;
  /** The hex being drawn has a unit with an attached Leader (the Leader's place is kept behind the unit). */
  boolean unitWithLeader;
  /** Blocks stand each on its own ground (the tilted battlefield, not the film's side panels or the flat view). */
  boolean groundStanding() { return tilting() && uprightAt != null; }
  /** The unit's places on the ground of its hex (mm from its centre, back rows first; the last is the attached Leader's). */
  double[][] groundOf(Piece u, BufferedImage im) {
    boolean cav = !u.kind.foot;
    boolean two = twoUp(u);
    double lm = leaderMmAt(u);   // the Leader placed from his own block's width (core v0.199.3)
    double[][] gr = cav && !two ? GROUND.mountedFile(u.blocks, faceMm(u), unitWithLeader, lm)   // core spacing for a mounted file (v0.181.0)
      : GROUND.ground(u.blocks, two, faceMm(u), unitWithLeader, cav ? 2.0 : 0, cav ? 4 : 1, lm);
    return unitWithLeader ? gr : centredPair(u, gr, counterBoxes(u));
  }
  /** The counters standing by a unit on its hex ({x0, y0, x1, y1} from the hex's centre, board units): none in Samurai
   *  Battles, whose units carry their marks on the block face. */
  List<double[]> counterBoxes(Piece u) { return Collections.emptyList(); }
  /**
   * A unit with no Leader and its counters stand centred in the hex together, as seen (core v0.254.0 CentredPair; Mark,
   * 2 Jan 2027: "the single block &amp; counter combination should be positioned centred within its hex"). With no counter
   * (always, in Samurai Battles) the blocks stay where core StandingBlocks stood them, as in Napoleonics.
   */
  double[][] centredPair(Piece u, double[][] ground, List<double[]> counters) {
    if (counters.isEmpty()) return ground;
    double mm = GROUND.spec.unitsPerMm, side = GROUND.spec.sideMm(), depth = GROUND.spec.depthMm, w = faceMm(u);
    List<double[]> foot = new ArrayList<>(), seen = new ArrayList<>();
    for (double[] o : ground) {
      foot.add(new double[] { (o[0] - w / 2) * mm, (o[1] - depth) * mm, (o[0] + w / 2) * mm, o[1] * mm });
      seen.add(new double[] { (o[0] - w / 2) * mm, (o[1] - depth - w) * mm, (o[0] + w / 2 + side) * mm, o[1] * mm });   // seen as far back as it stands tall
    }
    foot.addAll(counters); seen.addAll(counters);
    double[] d = ccue.ui.CentredPair.shift(seen, foot, R);
    double[][] out = new double[ground.length][];
    for (int i = 0; i < ground.length; i++) { out[i] = ground[i].clone(); out[i][0] += d[0] / mm; out[i][1] += d[1] / mm; }
    return out;
  }
  /** A block picture standing on the ground at foot: its shadow, then the picture; {left, top, width, height}. */
  double[] standBlock(Graphics2D g, Point2D hex, double[] foot, BufferedImage im, double sc) {
    double[] st = GROUND.standOn(tilt, uprightAt, hex, foot, im, sc);
    double w = im.getWidth() * st[2], h = im.getHeight() * st[2], x = st[0] - w / 2, y = st[1] - h / 2;
    GROUND.shadow(g, im, x, y, st[2]);
    ccue.ui.StandingBlocks.drawArt(g, im, x, y, w, h);
    return new double[] { x, y, w, h };
  }

  /** The base cue: the front half of an elliptical base, outlined by state (ordered, can act, selected). */
  void base(Graphics2D g, Piece p, Point2D c0, double w, double hgt, Decision d) {
    Arc2D front = new Arc2D.Double(c0.getX() - w / 2, c0.getY() - hgt / 2, w, hgt, 180, 180, Arc2D.OPEN);
    boolean cand = d != null && d.pieces.contains(p.id) && c.canActPiece(d, p) && ViewOptions.on(Opt.ORDER_HINTS) && (!manualMine(p) || ViewOptions.on(Opt.MANUAL_HINTS) && !ViewOptions.correction);
    boolean sel = selected != null && selected == p.id;
    if (cand && !p.ordered) { g.setColor(new Color(255, 255, 255, 230)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 5 }, 0)); g.draw(front); }
    if (sel) { g.setColor(new Color(255, 250, 120)); g.setStroke(new BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(front); }
    if (!sel && finished(p, d)) {   // done for this turn: grey base and a tick (UE common elements item 9)
      g.setColor(new Color(150, 150, 150, 235)); g.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(front);
      double tx = c0.getX() + w / 2 - 4, ty = c0.getY() + hgt / 2 - 6;
      g.setColor(new Color(0, 0, 0, 170)); g.fill(new Ellipse2D.Double(tx - 9, ty - 9, 18, 18));
      g.setColor(new Color(150, 230, 140)); g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      Path2D t = new Path2D.Double(); t.moveTo(tx - 5, ty); t.lineTo(tx - 1.5, ty + 4); t.lineTo(tx + 5, ty - 4); g.draw(t);
    }
  }
  /** An ordered piece of the side in play that has nothing left to do this turn (moved and battled, or past its chance). */
  boolean finished(Piece p, Decision d) {
    Game gm = g();
    if (!(p.ordered || p.detached) || p.side != gm.active() || p.gone) return false;
    if (d != null && d.pieces.contains(p.id) && (d.kind == Kind.MOVE || d.kind == Kind.COMBAT)) return false;
    switch (gm.phase()) {
      case MOVE: case MOVE2: return p.moveDone && p.isLeader();
      case COMBAT: return p.battled || p.isLeader() || p.noBattle;
      case END: return true;
      default: return false;
    }
  }

  void paintUnit(Graphics2D g, Piece u, Point2D p, Decision d) {
    if (ViewOptions.oneBlock() && !figures() && paintOneBlock(g, u, p, d)) return;
    if (ViewOptions.pieces() == ccue.ui.PieceLook.Style.LABELS && !figures() && paintLabelPiece(g, u, p, d)) return;
    BufferedImage im = blockArt(u);
    int n = u.blocks;
    double sc = im == null ? BLOCK : blockScale(u, im);
    double iw = im == null ? 50 : im.getWidth() * sc, ih = im == null ? 50 : im.getHeight() * sc;
    double[][] f = flatForm(u, iw, ih);
    double minY = 0, maxY = 0; for (double[] o : f) { minY = Math.min(minY, o[1]); maxY = Math.max(maxY, o[1]); }
    BufferedImage fig = figArt(u);
    if (fig != null) {   // figures: spread the formation out; each block is one group of figures
      for (double[] o : f) { o[0] *= FIG_SPREAD_X; o[1] *= FIG_SPREAD_Y; }
      minY = 0; maxY = 0; for (double[] o : f) { minY = Math.min(minY, o[1]); maxY = Math.max(maxY, o[1]); }
      paintFigures(g, u, p, d, im, fig, sc, iw, ih, f, maxY);
      return;
    }
    base(g, u, new Point2D.Double(p.getX(), p.getY() + maxY + ih * 0.42), Math.min(R * 1.65, iw * (twoUp(u) ? 2.3 : 1.6)), R * 0.5, d);
    if (im != null && groundStanding()) {   // tilted: each block on its own place on the ground of its hex (core StandingBlocks)
      double[][] gr = groundOf(u, im); double fx = Double.NaN, fy = 0, fw = iw, fh = ih;
      int blocks = Math.max(1, Math.min(n, 6));
      for (int i = 0; i < blocks && i < gr.length; i++) {
        double[] r = standBlock(g, p, gr[i], im, sc);
        noteArt(g, u, im, r[0], r[1], r[2], r[3]); noteEdge(g, u, r);
        double bx = r[0] + r[2] / 2, by = r[1] + r[3] / 2;
        if (Double.isNaN(fx) || by > fy + 1 || (Math.abs(by - fy) <= 1 && bx > fx)) { fx = bx; fy = by; fw = r[2]; fh = r[3]; }
      }
      paintUnitMarks(g, u, fw, fh, fx, fy, n);
      return;
    }
    Composite old = g.getComposite();
    double frontX = Double.NaN, frontY = 0;
    for (double[] o : f) {
      double bx = p.getX() + o[0], by = p.getY() + o[1];
      if (im != null) g.drawImage(im, (int) (bx - iw / 2), (int) (by - ih / 2), (int) iw, (int) ih, null);
      else { g.setColor(sideColor(u.side)); g.fill(new Rectangle2D.Double(bx - iw / 2, by - ih / 2, iw, ih)); }
      noteArt(g, u, im, (int) (bx - iw / 2), (int) (by - ih / 2), (int) iw, (int) ih);
      if (Double.isNaN(frontX) || by > frontY + 1 || (Math.abs(by - frontY) <= 1 && bx > frontX)) { frontX = bx; frontY = by; }
    }
    g.setComposite(old);
    paintUnitMarks(g, u, iw, ih, frontX, frontY, n);
  }

  /** Figures view: where each block's figure group stands (board units from the hex centre), back first: a back row
   *  and a front row, inside the hex. */
  static double[][] figLayout(Piece u, double figW) {
    int n = Math.max(1, Math.min(u.blocks, 6));
    int back = n / 2, front = n - back;
    double step = Math.min(figW * 0.80, R * (front >= 3 ? 0.50 : 0.66));
    List<double[]> l = new ArrayList<>();
    double by = n == 1 ? -R * 0.05 : -R * 0.26, fy = n == 1 ? -R * 0.05 : R * 0.12;
    for (int i = 0; i < back; i++) l.add(new double[] { (i - (back - 1) / 2.0) * step + (back == front ? step * 0.30 : 0), by });
    for (int i = 0; i < front; i++) l.add(new double[] { (i - (front - 1) / 2.0) * step - (back == front ? step * 0.30 : 0), fy });
    return l.toArray(new double[0][]);
  }
  /** Figures view: the height a unit's figures are drawn at (board units). */
  static double figHeight(Piece u) {
    return u.kind.foot ? R * 0.82 : R * 0.96;
  }

  /** Figures view: a base in the army's block colour, then the figures (back first) with a soft shadow at their feet. */
  void paintFigures(Graphics2D g, Piece u, Point2D p, Decision d, BufferedImage im, BufferedImage fig, double sc, double iw, double ih, double[][] unused, double unusedY) {
    double fh = figHeight(u), fw = fig.getWidth() * fh / fig.getHeight();
    if (fw > R * 1.30) { fw = R * 1.30; fh = fig.getHeight() * fw / fig.getWidth(); }   // wide chariots and elephants
    double[][] f = figLayout(u, fw);
    double minX = 0, maxX = 0; for (double[] o : f) { minX = Math.min(minX, o[0]); maxX = Math.max(maxX, o[0]); }
    double bw = Math.min(R * 1.62, (maxX - minX) + fw * 0.90), bh = R * 0.66;
    Color ac = armyColour(u);
    Ellipse2D baseE = new Ellipse2D.Double(p.getX() - bw / 2, p.getY() + R * 0.22 - bh / 2, bw, bh);
    if (ViewOptions.on(Opt.FIGURE_BASES)) {   // the army's base under the figures (Display › Figure bases)
      g.setColor(new Color(ac.getRed(), ac.getGreen(), ac.getBlue(), 105)); g.fill(baseE);
      g.setColor(ac.darker()); g.setStroke(new BasicStroke(2.4f)); g.draw(baseE);
      noteShape(g, u, new BasicStroke(2.4f).createStrokedShape(baseE), false); noteShape(g, u, baseE, false);   // the base is the unit's too
    }
    base(g, u, new Point2D.Double(p.getX(), baseE.getCenterY()), bw + 8, bh + 8, d);
    Composite old = g.getComposite();
    double frontX = Double.NaN, frontY = 0;
    List<Shape> feet = new ArrayList<>();   // one shadow for the group, on the ground before any figure (core GroupShadow, v0.135.0)
    for (double[] o : f) feet.add(ccue.ui.GroupShadow.foot(p.getX() + o[0], p.getY() + o[1] + fh * 0.48, fw));
    ccue.ui.GroupShadow.paint(g, feet);
    double[] st = strideAt(u.id); ccue.ui.Stride.Gait gait = u.kind.cavalry() ? ccue.ui.Stride.Gait.HORSE : ccue.ui.Stride.Gait.FOOT; int k = 0;
    ccue.ui.GroupShadow.Edges edges = new ccue.ui.GroupShadow.Edges();   // figure on figure: each later figure's faint edge on those drawn (core v0.149.0)
    for (double[] o : f) {
      double bx = p.getX() + o[0], by = p.getY() + o[1];
      int fx = (int) (bx - fw / 2), fy = (int) (by - fh / 2);
      edges.before(g, fig, fx, fy, (int) fw, (int) fh);
      if (st == null) g.drawImage(fig, fx, fy, (int) fw, (int) fh, null);
      else ccue.ui.Stride.draw(g, fig, fx, fy, (int) fw, (int) fh, gait, st[0], st[1], gait == ccue.ui.Stride.Gait.FOOT ? 0 : (k++) * 0.23);   // walking: foot in step, riders a little apart
      edges.after(fig, fx, fy, (int) fw, (int) fh);
      noteArt(g, u, fig, fx, fy, (int) fw, (int) fh);   // only the soldiers drawn: a press between them falls through
      if (Double.isNaN(frontX) || by > frontY + 1 || (Math.abs(by - frontY) <= 1 && bx > frontX)) { frontX = bx; frontY = by; }
    }
    g.setComposite(old);
    paintUnitMarks(g, u, fw, fh, frontX, frontY, u.blocks);
  }

  /**
   * Labels (core PieceLook, v0.130.0; standard "Piece display options"): one counter for the unit, as the classic modules'
   * counters: its block's sticker in a frame of the army's colour, the unit type's letters on a white tag in the top band,
   * and the strength on a white disc at the lower right, or (Strength as block icons) one small block for each up the
   * right-hand edge (standard "Strength on a single block", v0.137.0). False when the art is missing (blocks are drawn).
   */
  boolean paintLabelPiece(Graphics2D g, Piece u, Point2D p, Decision d) {
    BufferedImage pic = sticker(art(u)); if (pic == null) return false;
    // the shared label sizes, per piece type (core PieceSizes, v0.192.0; Mark, 30 Dec 2026: "the same label and single block
    // scales across all games - per piece type", medium): foot 21 mm, mounted 24 mm
    ccue.ui.PieceSizes.Kind kind = labelKind(u); double upm = labelUpm();
    double w = kind.labelW() * upm, h = kind.labelH() * upm, side = FRAME_MM * upm, band = side, tagH = w * 10 / 57.0;   // the Labels view's sizes (core v0.215.0: foot 24 mm, mounted from core)
    // the same army-colour edge all round as the Leaders (core BORDER_MM; Mark 30 Dec 2026: "give CCSB units the same alround
    // colour margin as CCSB leaders"); the type tag sits just inside the top edge
    double x = p.getX() - w / 2, y = p.getY() - h / 2;   // centred on its place (core LabelLayout)
    base(g, u, new Point2D.Double(p.getX(), p.getY() + R * 0.02), R * 1.55, R * 1.2, d);
    // the picture without the sticker's own thin frame, inside a frame in the army's colour as wide as the Leaders'
    BufferedImage face = UNIT_FACES.computeIfAbsent(pic, a -> ccue.ui.PieceSizes.tallFace(a, kind, false, null, 0));
    ccue.ui.PieceLook.labelCounterBevelled(g, face, armyColour(u), x, y, w, h, side, side, ccue.ui.PieceLook.PLAIN);   // face-on with core Bevel's bevel (core v0.244.0, standards "Labels layout")
    noteShape(g, u, new Rectangle2D.Double(x, y, w, h));
    Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    ccue.ui.PieceSizes.codeMm(g, u.kind.name(), p.getX(), y + side + tagH / 2, upm);   // the code in the strength numeral's form, one size on every label (core v0.215.0; Mark 31 Dec 2026)
    // Labels always show the number (core v0.210.0 "Pieces choices"; the strength tick is for Blocks and Figures)
    ccue.ui.PieceSizes.numeralMm(g, u.blocks, x + side, y + band, w - 2 * side, h - band - side, upm);   // Medieval's numeral at its one size (core v0.199.0; Mark 30 Dec 2026)
    if (aa != null) g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
    if (u.special != null) star(g, x + side + 9, y + side + tagH + 9, 9);
    return true;
  }
  /** One block (core v0.238.0, standard "One block at the Labels sizes, standing on the board"): one block for the unit,
   *  its face 85% of its Labels size (core PieceSizes.Kind.oneW/oneH: foot 20.4 mm, mounted 24.9 mm), its top and right
   *  side drawn Kind.oneD deep (in proportion to its face), the label from the Blocks view's block 1 mm in from its edge,
   *  Medieval's numeral on the label or the strength icons up the side. Its bottom edge stands on the board: no shadow in
   *  the flat view, and on the tilted board its foot on the ground where it stands (Mark, 1 Jan 2027: "block bottom edges
   *  should always appear grounded to the board!!"). False when the art is missing. */
  boolean paintOneBlock(Graphics2D g, Piece u, Point2D p, Decision d) {
    BufferedImage im = blockArt(u); double[] lr = im == null ? null : BlockFaces.label(im); if (lr == null) return false;
    double[] f = oneBox(p, labelKind(u));
    double x = f[0], y = f[1], w = f[2], h = f[3], dep = f[4], s = f[5];
    base(g, u, new Point2D.Double(x + w / 2, y + h * 0.75), w * 1.5, h * 0.9, d);
    double[] lab = oneFace(g, im, lr, x, y, w, h, dep, s);
    noteShape(g, u, oneShape(x, y, w, h, dep));
    if (ViewOptions.blockIcons()) ccue.ui.PieceLook.strengthIcons(g, u.blocks, x + w, y, h, h, dep);   // One block, with strength icons: up the block's right side, as deep as the block (core PieceLook)
    else {   // One block always shows its number (core v0.210.0 "Pieces choices")
      Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      ccue.ui.PieceSizes.numeralMm(g, u.blocks, lab[0], lab[1], lab[2], lab[3], labelUpm() * s);
      if (aa != null) g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
    }
    if (u.special != null) star(g, lab[0] + 9 * s, lab[1] + 9 * s, 9 * s);
    return true;
  }
  /** One block: a Leader's own block at his One block size (foot Leader 20.4 x 25.5 mm, mounted 24.9 x 30.8 mm) at his
   *  place behind his unit (core PieceSizes.onePlaces: his foot never lower than the unit's). */
  boolean paintOneBlockLeader(Graphics2D g, Piece l, Point2D p, boolean attached, Decision d) {
    BufferedImage im = blockArt(l); double[] lr = im == null ? null : BlockFaces.label(im); if (lr == null) return false;
    double[] f = oneBox(p, labelKind(l));
    double x = f[0], y = f[1], w = f[2], h = f[3], dep = f[4], s = f[5];
    if (!attached || l.detached || (selected != null && selected == l.id)) base(g, l, new Point2D.Double(x + w / 2, y + h * 0.92), w * 1.6, attached ? 16 : R * 0.4, d);
    oneFace(g, im, lr, x, y, w, h, dep, s);
    noteShape(g, l, oneShape(x, y, w, h, dep));
    if (ViewOptions.on(Opt.LEADER_NAME_PLATES) && l.name != null && !l.name.isEmpty())
      ccue.ui.LeaderName.plate(g, I18n.piece(g(), l), x + w / 2, y - dep, labelUpm() * s, null, nameRoom(l));
    return true;
  }
  /** A One block piece's face {left, top, width, height, depth, scale} for the face centre p (the flat board's place):
   *  flat, the face centred there; tilted (p in the hex's upright frame), the face's bottom edge stood on the ground where
   *  the flat face's bottom edge would lie, scaled as the board is there (core TiltView). */
  double[] oneBox(Point2D p, ccue.ui.PieceSizes.Kind k) {
    double upm = labelUpm(), w = k.oneW() * upm, h = k.oneH() * upm, dep = k.oneD() * upm;
    if (uprightAt == null || tilt == null) return new double[] { p.getX() - w / 2, p.getY() - h / 2, w, h, dep, 1 };
    double fx = p.getX(), fy = p.getY() + h / 2;   // the foot on the flat board
    Point2D tf = tilt.toTilt(fx, fy), l = tilt.toBoardUpright(tf.getX(), tf.getY(), uprightAt);
    double s = tilt.scaleAt(fx, fy) / tilt.scaleAt(uprightAt.getX(), uprightAt.getY());
    return new double[] { l.getX() - w * s / 2, l.getY() - h * s, w * s, h * s, dep * s, s };
  }
  /** Draws a One block block (no shadow: its bottom edge is on the board): the top and the right side dep deep in the
   *  block's colour, lit and shaded as core PieceLook.classicBlock, then the face with the art's label 1 mm in from its
   *  edge; returns the label's {x, y, w, h}. */
  double[] oneFace(Graphics2D g, BufferedImage im, double[] lr, double x, double y, double w, double h, double dep, double s) {
    Color c = new Color((int) lr[5], true);
    Path2D top = new Path2D.Double(); top.moveTo(x, y); top.lineTo(x + dep, y - dep); top.lineTo(x + w + dep, y - dep); top.lineTo(x + w, y); top.closePath();
    Path2D side = new Path2D.Double(); side.moveTo(x + w, y); side.lineTo(x + w + dep, y - dep); side.lineTo(x + w + dep, y + h - dep); side.lineTo(x + w, y + h); side.closePath();
    g.setColor(ccue.ui.PieceLook.shade(c, 1.18)); g.fill(top);
    g.setColor(ccue.ui.PieceLook.shade(c, 0.72)); g.fill(side);
    g.setColor(c); g.fill(new Rectangle2D.Double(x, y, w, h));
    double[] r = ccue.ui.PieceSizes.labelOnBlock(x, y, w, h, labelUpm() * s);
    BufferedImage lab = im.getSubimage((int) Math.round(lr[0]), (int) Math.round(lr[1]), (int) Math.round(Math.min(lr[2], im.getWidth() - lr[0])), (int) Math.round(Math.min(lr[3], im.getHeight() - lr[1])));
    drawSmooth(g, lab, r[0], r[1], r[2], r[3]);
    g.setColor(ccue.ui.PieceLook.shade(c, 0.5)); Stroke st = g.getStroke(); g.setStroke(new BasicStroke((float) Math.max(0.6, 0.8 * s)));
    g.draw(top); g.draw(side); g.draw(new Rectangle2D.Double(x, y, w, h)); g.setStroke(st);
    return r;
  }
  /** A One block block as oneFace draws it: the face, its top and its right side. */
  static Shape oneShape(double x, double y, double w, double h, double dep) {
    Path2D a = new Path2D.Double(); a.moveTo(x, y + h); a.lineTo(x, y); a.lineTo(x + dep, y - dep); a.lineTo(x + w + dep, y - dep); a.lineTo(x + w + dep, y + h - dep); a.lineTo(x + w, y + h); a.closePath();
    return a;
  }
  static void drawSmooth(Graphics2D g, BufferedImage im, double x, double y, double w, double h) {
    Object ip = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    AffineTransform at = new AffineTransform(); at.translate(x, y); at.scale(w / im.getWidth(), h / im.getHeight()); g.drawImage(im, at, null);
    if (ip != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, ip);
  }
  /** Labels on, not Figures (core PieceSizes places and sizes). */
  boolean labels() { return ViewOptions.pieces() == ccue.ui.PieceLook.Style.LABELS && !figures(); }
  /** A piece's label type: foot 21 mm, mounted 24 mm, a foot Leader 14 x 18 mm, a mounted Leader 18 x 22 mm (core PieceSizes). */
  static ccue.ui.PieceSizes.Kind labelKind(Piece p) {
    if (p.isLeader()) return p.mountedLeader() ? ccue.ui.PieceSizes.Kind.LEADER : ccue.ui.PieceSizes.Kind.FOOT_LEADER;
    return p.kind.foot ? ccue.ui.PieceSizes.Kind.FOOT : ccue.ui.PieceSizes.Kind.MOUNTED;
  }
  /** Labels: where a unit and its Leader stand in their hex (core PieceSizes.places, v0.195.0; Mark 30 Dec 2026: "put the
   *  leader behind the unit. and scale to match GMT relative dimensions"). */
  ccue.ui.PieceSizes.Places labelPlaces(Piece u) {
    Piece l = u == null ? null : g().leaderAt(u.hex);
    if (!ViewOptions.oneBlock()) return ccue.ui.PieceSizes.labelPlaces(labelKind(u), l == null ? null : labelKind(l));   // Labels: places at the Labels sizes (core v0.215.0)
    return ccue.ui.PieceSizes.onePlaces(labelKind(u), l == null ? null : labelKind(l));   // One block: 85% of the Labels sizes, thickness counted (core v0.238.0)
  }
  /** Board units a millimetre (a GMT hex at true size). */
  double labelUpm() { return ccue.ui.TrueSize.unitsPerMm(R, ccue.ui.TrueSize.GMT_HEX_MM); }
  private static final Map<BufferedImage, BufferedImage> TALL = new WeakHashMap<>();
  private static final Map<BufferedImage, BufferedImage> UNIT_FACES = new WeakHashMap<>();
  /** Labels: the army-colour frame round every unit and Leader, as wide as the Leaders' own art draws it (3 px on 62 px of
   *  a 21 mm face, about 1 mm; Mark 30 Dec 2026: "give CCSB units the same alround colour margin as CCSB leaders"). */
  static final double FRAME_MM = 1.0;
  /** Labels: a Leader's tall block, the portrait filling its face, edged in the army's colour (core PieceSizes.tallFace). */
  void paintLabelLeader(Graphics2D g, Piece l, Point2D p, boolean attached, Decision d, BufferedImage pic) {
    ccue.ui.PieceSizes.Kind kind = labelKind(l); double upm = labelUpm();
    double w = kind.labelW() * upm, h = kind.labelH() * upm, x = p.getX() - w / 2, y = p.getY() - h / 2;
    Color army = armyColour(l);
    // the picture fitted inside the frame without stretching (core onBlock: the label less 1 mm all round)
    BufferedImage face = TALL.computeIfAbsent(pic, a -> ccue.ui.PieceSizes.onBlock(a, kind.labelW(), kind.labelH()));
    double side = FRAME_MM * upm;
    if (!attached || l.detached || (selected != null && selected == l.id)) base(g, l, new Point2D.Double(p.getX(), p.getY() + h * 0.42), w * 1.6, attached ? 16 : R * 0.4, d);
    ccue.ui.PieceLook.labelCounterBevelled(g, face, army, x, y, w, h, side, side, ccue.ui.PieceLook.PLAIN);   // face-on with core Bevel's bevel (core v0.244.0)
    noteShape(g, l, new Rectangle2D.Double(x, y, w, h));
    if (!ViewOptions.on(Opt.LEADER_NAME_PLATES) || l.name == null || l.name.isEmpty()) return;
    ccue.ui.LeaderName.plate(g, I18n.piece(g(), l), p.getX(), y, upm, null, nameRoom(l));   // a cream plate above him, inside his hex (core v0.199.2)
  }
  /** A Leader block's face alone: inside its 3 px frame, without the block's top (11 px) and right side (11 px), as
   *  the module's Leader stickers draw them (62 px wide). */
  static BufferedImage leaderFace(BufferedImage im) {
    if (im == null) return null;
    return LEADER_FACES.computeIfAbsent(im, a -> {
      int f = Math.max(1, (int) Math.round(a.getWidth() * 3 / 62.0)), side = (int) Math.round(a.getWidth() * 11 / 62.0);
      return a.getSubimage(f, side, a.getWidth() - side - f, a.getHeight() - side - f);
    });
  }
  private static final Map<BufferedImage, BufferedImage> LEADER_FACES = new WeakHashMap<>();
  /** A block's sticker, without the block's top and sides (the art is drawn seen a little from above and to the right). */
  static BufferedImage sticker(BufferedImage im) {
    if (im == null) return null;
    return STICKERS.computeIfAbsent(im, a -> {
      int x = (int) Math.round(a.getWidth() * 0.045), y = (int) Math.round(a.getHeight() * 0.135), w = (int) Math.round(a.getWidth() * 0.82), h = (int) Math.round(a.getHeight() * 0.82);
      w = Math.min(w, a.getWidth() - x); h = Math.min(h, a.getHeight() - y);
      BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); Graphics2D g = out.createGraphics(); g.drawImage(a, -x, -y, null); g.dispose(); return out;
    });
  }
  private static final Map<BufferedImage, BufferedImage> STICKERS = new WeakHashMap<>();
  /** Markers on the front block (special unit gold star, no ranged weapons, bows) and the block count. */
  void paintUnitMarks(Graphics2D g, Piece u, double iw, double ih, double frontX, double frontY, int n) {
    double mx = frontX - iw / 2 + 2, my = frontY - ih / 2 + 2;
    if (u.special != null) { star(g, mx + 9, my + 9, 9); mx += 18; }
    if (!ViewOptions.on(Opt.STRENGTH) && !Double.isNaN(frontX) && figures() && figArt(u) != null && ViewOptions.on(Opt.FIGURE_ICONS)) typeMark(g, u, n, iw, ih, frontX, frontY, false);   // the number off: the symbol stays, it shows side and type
    if (ViewOptions.on(Opt.STRENGTH) && !Double.isNaN(frontX)) {   // the block count, on the front (front-right) block
      BufferedImage im = figures() ? null : blockArt(u); double[] lr = im == null ? null : BlockFaces.label(im);
      if (lr == null && ViewOptions.on(Opt.FIGURE_ICONS)) typeMark(g, u, n, iw, ih, frontX, frontY, true);   // Figures: the strength inside the unit's type symbol (Mark 31 Dec 2026, "C")
      else if (lr == null) { Point2D at = markSpot(u, iw, ih, frontX, frontY); double upm = labelUpm(), gap = ccue.ui.PieceSizes.NUMERAL_GAP_MM * upm; ccue.ui.PieceSizes.numeralMm(g, n, at.getX() + gap, at.getY() + gap + 0.2 * upm, 0, 0, upm); noteNumeral(g, u, at.getX(), at.getY(), upm); }   // unit icons off: the Blocks view's numeral, in the same place
      else {   // blocks: Medieval's numeral at its one size, 6.3 mm, in the label's lower right (core numeralMm, v0.199.0; Mark 30 Dec 2026)
        double k = iw / im.getWidth(), bx = frontX - iw / 2, by = frontY - ih / 2;
        ccue.ui.PieceSizes.numeralMm(g, n, bx + lr[0] * k, by + lr[1] * k, lr[2] * k, lr[3] * k, lr[4] * k);
      }
    }
  }
  /** The strength numeral centred at (cx, cy) is the unit's (core PieceHit): a square as wide as the numeral is tall. */
  void noteNumeral(Graphics2D g, Piece u, double cx, double cy, double upm) {
    double s = ccue.ui.PieceSizes.NUMERAL_MM * upm * 1.1; noteShape(g, u, new Rectangle2D.Double(cx - s / 2, cy - s / 2, s, s), false);
  }
  /** a bold numeral centred at (cx, cy), h tall. */
  static void comboNumber(Graphics2D g0, int n, double cx, double cy, double h, Color c) {
    Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    Font f = new Font("SansSerif", Font.BOLD, 100); java.awt.font.GlyphVector gv = f.createGlyphVector(g.getFontRenderContext(), String.valueOf(n));
    Rectangle2D b = gv.getVisualBounds(); double k = h / b.getHeight();
    java.awt.geom.AffineTransform at = new java.awt.geom.AffineTransform(); at.translate(cx - b.getCenterX() * k, cy - b.getCenterY() * k); at.scale(k, k);
    Shape t = at.createTransformedShape(gv.getOutline()); g.setColor(c); g.fill(t); g.dispose();
  }
  /** the community Naginata and No-Dachi stickers edge their red square in pale pink-white (the others: a thin dark line). */
  static boolean paleEdge(Types.Kind k) { return k == Types.Kind.SN || k == Types.Kind.SND; }
  static final Color PALE_EDGE = new Color(0xfbe3e3);
  /** Figures view: the unit's type symbol below its front figures, inside the hex, with its strength when {@code number}. */
  void typeMark(Graphics2D g, Piece u, int n, double iw, double ih, double frontX, double frontY, boolean number) {
    Point2D at = markSpot(u, iw, ih, frontX, frontY);
    double sz = ccue.ui.PieceSizes.NUMERAL_MM * labelUpm() * 1.55;
    comboSymbol(g, u.kind.symbol, number ? n : -1, at.getX(), at.getY(), sz, sideColor(u.side), paleEdge(u.kind));
    Shape sh = comboShape(u.kind.symbol, at.getX(), at.getY(), sz);   // the symbol and its army edge are the unit's (core PieceHit)
    noteShape(g, u, new BasicStroke((float) Math.max(3.0, sz * 0.40), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(sh), false); noteShape(g, u, sh, false);
  }
  /** The outline comboSymbol fills for this symbol. */
  static Shape comboShape(Types.Symbol k, double cx, double cy, double sz) {
    if (k == Types.Symbol.TRIANGLE) { double h = sz * 1.12; Path2D t = new Path2D.Double(); t.moveTo(cx - h * 0.58, cy - h * 0.42); t.lineTo(cx + h * 0.58, cy - h * 0.42); t.lineTo(cx, cy + h * 0.58); t.closePath(); return t; }
    if (k == Types.Symbol.SQUARE) return new Rectangle2D.Double(cx - sz * 0.45, cy - sz * 0.45, sz * 0.9, sz * 0.9);
    return new Ellipse2D.Double(cx - sz / 2, cy - sz / 2, sz, sz);
  }
  /** Figures view: where a unit's mark goes, below its front figures and inside its hex. */
  Point2D markSpot(Piece u, double iw, double ih, double frontX, double frontY) {
    double upm = labelUpm(), cd = ccue.ui.PieceSizes.NUMERAL_MM * upm * 1.55, cx = frontX + iw * 0.30, cy = frontY + ih * 0.48 + cd * 0.30;
    Point2D hc = centre(u.hex); double vx = cx - hc.getX(), vy = cy - hc.getY(), lim = R * 0.866 - cd / 2 - upm, len = Math.hypot(vx, vy);
    if (len > lim) { cx = hc.getX() + vx * lim / len; cy = hc.getY() + vy * lim / len; }
    return new Point2D.Double(cx, cy);
  }
  /** Figures view: a Leader drawn as his own full-length figure (Mark 31 Dec 2026: "leaders are fully length in this game"),
   *  unless the Leader's standard is chosen or his figure is missing. */
  boolean leaderFigure(Piece l) {
    if (!figures() || ViewOptions.on(Opt.LEADER_STANDARD) || l == null) return false;
    Piece ld = l.isLeader() ? l : l.hex == null ? null : g().leaderAt(l.hex);
    return ld != null && Art.get("fig_" + artFile(ld)) != null;
  }
  /** The white gap between a type symbol and its army-colour edge, so a red army's edge shows round the red square (Mark
   *  hasn't seen it on its own yet: set false to drop it). */
  static final boolean SYMBOL_GAP = true;
  /** The GMT type symbol (Ashigaru Bowmen, Arquebusiers and Levies a green circle, Ashigaru Spearmen a blue triangle, Samurai a
   *  red square, the Bodyguard a black disc with crossed swords) with the strength n in white inside (none when n &lt; 0), the
   *  sticker's own edge, and the army's colour round it when {@code army} is given. */
  static void comboSymbol(Graphics2D g0, Types.Symbol k, int n, double cx, double cy, double sz, Color army, boolean pale) {
    Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Shape sh; Color c;
    if (k == Types.Symbol.CIRCLE) { sh = new Ellipse2D.Double(cx - sz / 2, cy - sz / 2, sz, sz); c = new Color(0x2f9e3f); }
    else if (k == Types.Symbol.TRIANGLE) { double h = sz * 1.12; Path2D t = new Path2D.Double(); t.moveTo(cx - h * 0.58, cy - h * 0.42); t.lineTo(cx + h * 0.58, cy - h * 0.42); t.lineTo(cx, cy + h * 0.58); t.closePath(); sh = t; c = new Color(0x2f86d0); }
    else if (k == Types.Symbol.SQUARE) { sh = new Rectangle2D.Double(cx - sz * 0.45, cy - sz * 0.45, sz * 0.9, sz * 0.9); c = new Color(0xc62a2f); }
    else { sh = new Ellipse2D.Double(cx - sz / 2, cy - sz / 2, sz, sz); c = new Color(0x1c1c1c); }
    float j = BasicStroke.JOIN_ROUND, cp = BasicStroke.CAP_ROUND;
    if (army != null) {   // C: the army's edge outside, a white gap between it and the sticker's own edge (so a red army's edge shows round a red square)
      g.setColor(army); g.setStroke(new BasicStroke((float) Math.max(3.0, sz * 0.40), (int) cp, (int) j)); g.draw(sh);
      if (SYMBOL_GAP) { g.setColor(Color.WHITE); g.setStroke(new BasicStroke((float) Math.max(2.0, sz * 0.20), (int) cp, (int) j)); g.draw(sh); }
    }
    g.setColor(c); g.fill(sh);
    if (k == Types.Symbol.SWORDS) { double a = sz * 0.30; g.setColor(new Color(255, 255, 255, 110)); g.setStroke(new BasicStroke((float) (sz * 0.08), (int) cp, (int) j)); g.draw(new java.awt.geom.Line2D.Double(cx - a, cy - a, cx + a, cy + a)); g.draw(new java.awt.geom.Line2D.Double(cx - a, cy + a, cx + a, cy - a)); }
    // the sticker's own edge: pale pink-white on the Naginata and No-Dachi, a thin dark line on the rest
    if (pale) { g.setColor(PALE_EDGE); g.setStroke(new BasicStroke((float) Math.max(2.0, sz * (army != null ? 0.18 : 0.10)), (int) cp, (int) j)); }
    else { g.setColor(new Color(30, 30, 30, 200)); g.setStroke(new BasicStroke((float) Math.max(1.0, sz * 0.05), (int) cp, (int) j)); }
    g.draw(sh);
    double ny = k == Types.Symbol.TRIANGLE ? cy - sz * 0.06 : cy;   // one number size in every symbol (Mark: it may run past the triangle's edges)
    if (n < 0) { g.dispose(); return; }   // the symbol alone
    if (k == Types.Symbol.TRIANGLE) comboNumber(g, n, cx + sz * 0.02, ny + sz * 0.02, sz * 0.56, new Color(0, 0, 0, 120));   // a soft shadow where it leaves the triangle
    comboNumber(g, n, cx, ny, sz * 0.56, Color.WHITE);
    g.dispose();
  }
  /** The Army Commander's own black block (rule book: "special black blocks"), also once he is a foot Leader in all respects. */
  static boolean commanderBlock(Piece l) { return l.isCommander() || l.art != null && l.art.contains("Army_Leader"); }
  /** A Leader's sticker symbol on a disc in his block's colour, ringed in his army's colour. */
  static void leaderSymbol(Graphics2D g0, ccsbue.engine.Types.LeaderKind k, Color block, Color army, double cx, double cy, double d) {
    Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(block); g.fill(new Ellipse2D.Double(cx - d / 2, cy - d / 2, d, d));
    g.setColor(block.equals(army) ? new Color(20, 20, 20, 200) : army); g.setStroke(new BasicStroke((float) Math.max(1.2, d * (block.equals(army) ? 0.07 : 0.13)))); g.draw(new Ellipse2D.Double(cx - d / 2, cy - d / 2, d, d));
    double r = d * 0.30; g.setColor(Color.WHITE);
    if (k == ccsbue.engine.Types.LeaderKind.MOUNTED) {
      Path2D st = new Path2D.Double(); for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + i * Math.PI / 5, rr = i % 2 == 0 ? r * 1.15 : r * 0.48; if (i == 0) st.moveTo(cx + rr * Math.cos(a), cy + rr * Math.sin(a)); else st.lineTo(cx + rr * Math.cos(a), cy + rr * Math.sin(a)); } st.closePath(); g.fill(st);
    } else if (k == ccsbue.engine.Types.LeaderKind.COMMANDER) {
      Path2D dm = new Path2D.Double(); dm.moveTo(cx, cy - r * 1.25); dm.lineTo(cx + r * 0.75, cy); dm.lineTo(cx, cy + r * 1.25); dm.lineTo(cx - r * 0.75, cy); dm.closePath(); g.fill(dm);
    } else g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    g.dispose();
  }
  static void star(Graphics2D g, double x, double y, double r) {
    Path2D s = new Path2D.Double();
    for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + i * Math.PI / 5, rr = i % 2 == 0 ? r : r * 0.45; if (i == 0) s.moveTo(x + rr * Math.cos(a), y + rr * Math.sin(a)); else s.lineTo(x + rr * Math.cos(a), y + rr * Math.sin(a)); }
    s.closePath();
    g.setColor(new Color(255, 205, 50)); g.fill(s); g.setColor(new Color(90, 60, 0)); g.setStroke(new BasicStroke(1.2f)); g.draw(s);
  }

  /** A Leader as a standard (core LeaderMark; Mark 30 Dec 2026: the standard is a Leader display option in every view): his
   *  head in a medal of his army's colour on a staff, behind his unit with the medal above its blocks. */
  void paintLeaderStandard(Graphics2D g, Piece l, Point2D p, boolean attached, Decision d, BufferedImage im) {
    double bw = ccue.ui.PieceSizes.Kind.FOOT.wMm * labelUpm(), dia = ccue.ui.LeaderMark.medal(bw, attached);
    double[] m = ccue.ui.LeaderMark.stand(p.getX(), p.getY() + bw * 0.5, dia, attached ? p.getY() - bw * 0.6 : Double.NaN);
    if (!attached) base(g, l, new Point2D.Double(p.getX(), p.getY() + bw * 0.5), dia * 1.4, R * 0.4, d);
    BufferedImage lf = leaderFace(im); int hs = (int) Math.round(lf.getWidth() * 0.62), hx = Math.max(0, Math.min(lf.getWidth() - hs, (int) Math.round(lf.getWidth() * 0.56) - hs / 2));
    BufferedImage face = ccue.ui.LeaderMark.face("ccsb-std:" + artFile(l), lf.getSubimage(hx, (int) Math.round(lf.getHeight() * 0.04), hs, hs), 0.0);   // his head and shoulders
    ccue.ui.LeaderMark.standard(g, face, armyColour(l), m[0], m[1], dia, m[2]);
    noteShape(g, l, standardShape(m[0], m[1], dia, m[2]));
    if (ViewOptions.on(Opt.LEADER_NAME_PLATES) && l.name != null && !l.name.isEmpty())
      ccue.ui.LeaderMark.name(g, I18n.piece(g(), l), new Font("Serif", Font.BOLD | Font.ITALIC, attached ? 13 : 15), new Color(0x2a1d0a), m[0], m[1], dia);
  }
  void paintLeader(Graphics2D g, Piece l, Point2D p, boolean attached, Decision d) {
    BufferedImage im = art(l);
    if (leaderFigure(l)) {   // figures: the Leader's own full-length figure, behind his unit, with his sticker's symbol
      BufferedImage fg = Art.get("fig_" + artFile(l));
      if (fg != null) {
        double fh = (l.leaderKind == ccsbue.engine.Types.LeaderKind.MOUNTED ? R * 0.96 : R * 0.86) * 1.08, fw = fg.getWidth() * fh / fg.getHeight();
        double cx = attached ? p.getX() + R * 0.08 : p.getX(), foot = attached ? p.getY() - R * 0.12 : p.getY() + R * 0.36;
        if (!attached) base(g, l, new Point2D.Double(cx, foot), fw * 1.2, R * 0.35, d);
        java.util.List<Shape> ft = new ArrayList<>(); ft.add(ccue.ui.GroupShadow.foot(cx, foot, fw * 0.8)); ccue.ui.GroupShadow.paint(g, ft);
        drawSmooth(g, fg, cx - fw / 2, foot - fh, fw, fh);
        noteArt(g, l, fg, cx - fw / 2, foot - fh, fw, fh);
        if (ViewOptions.on(Opt.FIGURE_LEADER_ICONS)) leaderSymbol(g, commanderBlock(l) ? ccsbue.engine.Types.LeaderKind.COMMANDER : l.leaderKind, commanderBlock(l) ? new Color(0x1c1c1c) : sideColor(l.side), sideColor(l.side), cx + fw * 0.45, foot - fh * 0.86, ccue.ui.PieceSizes.STRENGTH_MM * labelUpm() * 1.05);
        return;
      }
    }
    if (ViewOptions.on(Opt.LEADER_STANDARD) && !figures() && im != null) { paintLeaderStandard(g, l, p, attached, d, im); return; }
    if (labels() && ViewOptions.oneBlock() && paintOneBlockLeader(g, l, p, attached, d)) return;
    if (labels() && im != null) { paintLabelLeader(g, l, p, attached, d, leaderFace(im)); return; }
    im = blockArt(l);
    double sc = im == null ? (attached ? LEADER_ATTACHED : LEADER_ALONE) : trueScale(l, im);   // one true size, attached or alone
    double iw = (im == null ? 57 : im.getWidth()) * sc, ih = (im == null ? 57 : im.getHeight()) * sc;
    if (!attached) base(g, l, new Point2D.Double(p.getX(), p.getY() + ih * 0.42), iw * 1.6, R * 0.4, d);
    else if (l.detached || (selected != null && selected == l.id) || (d != null && d.pieces.contains(l.id) && c.canActPiece(d, l) && d.kind != Kind.ORDER && ViewOptions.on(Opt.ORDER_HINTS)))
      base(g, l, new Point2D.Double(p.getX(), p.getY() + ih * 0.42), iw * 1.4, 16, d);
    if (im != null && groundStanding() && !figures()) {   // tilted: the Leader's block stands on the ground (core StandingBlocks)
      Piece u = attached ? g().unitAt(l.hex) : null; BufferedImage ua = u == null ? null : art(u);
      double[] foot = ua != null ? groundOf(u, ua)[groundOf(u, ua).length - 1] : GROUND.ground(1, false, GROUND.spec.faceMm(im) * sc / (GROUND.spec.unitsPerMm / GROUND.spec.pxPerMm), false, 0, 1)[0];
      double[] r = standBlock(g, uprightAt, foot, im, sc);
      noteArt(g, l, im, r[0], r[1], r[2], r[3]); noteEdge(g, l, r);
      p = new Point2D.Double(r[0] + r[2] / 2, r[1] + r[3] / 2); ih = r[3];
    } else {
    if (im != null) g.drawImage(im, (int) (p.getX() - iw / 2), (int) (p.getY() - ih / 2), (int) iw, (int) ih, null);
    else { g.setColor(sideColor(l.side)); g.fill(new Rectangle2D.Double(p.getX() - iw / 2, p.getY() - ih / 2, iw, ih)); }
    noteArt(g, l, im, (int) (p.getX() - iw / 2), (int) (p.getY() - ih / 2), (int) iw, (int) ih);
    }
    if (!ViewOptions.on(Opt.LEADER_NAME_PLATES) || l.name == null || l.name.isEmpty()) return;
    ccue.ui.LeaderName.plate(g, I18n.piece(g(), l), p.getX(), p.getY() - ih / 2, labelUpm(), null, nameRoom(l));   // a cream plate above him, inside his hex (core v0.199.2)
  }

  void paintTargetsInfo(Graphics2D g) {
    Decision d = g().decision();
    if (d == null || d.kind != Kind.COMBAT || selected == null || !c.canActOn(d)) return;
    Piece a = g().piece(selected);
    for (Hex h : g().targets(a)) {
      int n = g().previewDice(a, h);
      Point2D p = centre(h);
      double x = p.getX() + R * 0.5, y = p.getY() + R * 0.45;
      g.setColor(new Color(170, 20, 20)); g.fill(new Ellipse2D.Double(x - 15, y - 15, 30, 30));
      g.setColor(Color.WHITE); g.setStroke(new BasicStroke(2f)); g.draw(new Ellipse2D.Double(x - 15, y - 15, 30, 30));
      g.setFont(new Font("SansSerif", Font.BOLD, 16)); drawCentred(g, String.valueOf(n), x, y + 6, 0);
    }
  }

  // ---------------------------------------------------------------- dice

  /** The die face pictures of the v4 module. */
  public static BufferedImage face(Face f) {
    switch (f) {
      case CIRCLE: return Art.get("light.png"); case TRIANGLE: return Art.get("medium.png"); case SQUARE: return Art.get("heavy.png");
      case HONOR: return Art.get("DiceHonorFortune75.png"); case FLAG: return Art.get("DiceFlag75.png"); default: return Art.get("DiceCrossedSwords75.png");
    }
  }
  // ---------------------------------------------------------------- dice thrown onto the battlefield (as CCN UE #189)
  /** The thrown dice: core's {@code ccue.ui.Dice3D} drawn as GMT's black dice (17 mm with a 16 mm face, as CCA UE
   *  0.1.249; Mark, 30 Nov 2026), in opposite pairs circle/square, triangle/flag, honour/swords. */
  static final ccue.ui.Dice3D<Face> DICE = ccue.ui.Dice3D.gmt(java.util.List.of(Face.CIRCLE, Face.SQUARE, Face.TRIANGLE, Face.FLAG, Face.HONOR, Face.SWORD), BoardCanvas::face);
  /** When each roll was first shown (roll index -> ms), for the throw; a roll already on show when the game was drawn
   *  (a load, a replay) lies at rest. */
  private final Map<Integer, Long> thrownAt = new HashMap<>(); private Game thrownGame;
  /** The thrown dice were still rolling when last drawn (a film holds its step until they settle). */
  /** Dice in the air, from the throw's own times (core DiceFlight, v0.245.0), never from the dice being painted: light
   *  graphics switched on in mid-throw, or dice clicked away, can't leave it stuck. Films keep the same landing time on
   *  the film's clock (diceUntil), as DiceFlight's clock is the wall clock. */
  final ccue.ui.DiceFlight diceFlight = new ccue.ui.DiceFlight();
  private long diceUntil;
  boolean diceMoving() { return ccue.show.Clock.filming() ? ccue.show.Clock.now() < diceUntil : diceFlight.inAir(); }
  final javax.swing.Timer diceTimer = new javax.swing.Timer(33, e -> { repaint(); diceFlight.stopWhenDown((javax.swing.Timer) e.getSource()); });
  /**
   * The battle's dice thrown onto the battlefield instead of the combat window (Mark, 12 Nov 2026; CCN UE #189): each
   * roll flies from the unit that rolled it, tumbles and settles beside its target with the rolled faces up, true to
   * size (17 mm against the 54 mm hex, at every zoom, as the board scales; Mark, 30 Nov 2026: "dice need to scale as the board scale"); a battle back's dice land beside the attacker. The scoring dice
   * can be ringed (an option, off by default): a hit red, a flag yellow. The caption says who rolls while they fly and
   * the result once they have settled. They stay until the next roll; a click clears them, a drag moves them.
   */
  /** The hexes in the fight shown: each roll's target and the unit that rolled. */
  Set<Hex> combatHexes(Game gm, List<Game.Roll> show) {
    Set<Hex> l = new HashSet<>();
    for (Game.Roll r : show) {
      if (r.targetId > 0) { try { Piece t = gm.piece(r.targetId); Hex h = t.hex != null ? t.hex : lastPos.get(t.id); if (h != null) l.add(h); } catch (RuntimeException ignored) { } }
      if (r.title != null && r.title.args.length > 0 && r.title.args[0] instanceof ccue.engine.Msg.Ref) { try { Piece pc = gm.piece(((ccue.engine.Msg.Ref) r.title.args[0]).id()); if (pc.hex != null) l.add(pc.hex); } catch (RuntimeException ignored) { } }
    }
    return l;
  }
  List<Point2D> centres(Collection<Hex> hs) { List<Point2D> l = new ArrayList<>(); for (Hex h : hs) l.add(centre(h)); return l; }
  /** The part of the battlefield seen (board units). */
  Rectangle2D visibleBoard() {
    if (!tilting()) return new Rectangle2D.Double(-ox / scale, -oy / scale, getWidth() / scale, getHeight() / scale);
    double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
    for (double[] c : new double[][] { { 0, 0 }, { getWidth(), 0 }, { getWidth(), getHeight() }, { 0, getHeight() } }) {
      Point2D b = toBoard(c[0], c[1]); x0 = Math.min(x0, b.getX()); y0 = Math.min(y0, b.getY()); x1 = Math.max(x1, b.getX()); y1 = Math.max(y1, b.getY());
    }
    x0 = Math.max(x0, -R); y0 = Math.max(y0, -R); x1 = Math.min(x1, boardW() + R); y1 = Math.min(y1, boardH() + R);
    return new Rectangle2D.Double(x0, y0, Math.max(0, x1 - x0), Math.max(0, y1 - y0));
  }
  /** Every one of the first n die places is on screen (a little inside the canvas). */
  boolean diceInView(double[][] q, int n, double dieU) {
    if (film || getWidth() <= 0) return true;
    for (int i = 0; i < n; i++) { Point2D c = new Point2D.Double(q[i][0], q[i][1]), sc = toScreen(c.getX(), c.getY()); double r = dieU * scaleAt(c) * 0.75;
      if (sc.getX() - r < 8 || sc.getX() + r > getWidth() - 8 || sc.getY() - r < 8 || sc.getY() + r > getHeight() - 8) return false; }
    return true;
  }
  void paintBoardDice(Graphics2D g, Game gm, List<Game.Roll> show, int from) {
    if (show.isEmpty()) return;
    if (gm != thrownGame) { thrownGame = gm; thrownAt.clear(); for (int i = 0; i < gm.rolls.size(); i++) thrownAt.put(i, 0L); }
    long now = ccue.show.Clock.now();
    boolean rings = ViewOptions.on(Opt.RING_DICE), anim = ViewOptions.on(Opt.ANIMATION) && (!film || ccue.show.Clock.filming());   // a film on its own clock shows the throw
    double unitsPerMm = ccue.ui.Dice3D.unitsPerMm(R * SQ3, ccue.ui.Dice3D.GMT_HEX_MM);
    ccue.ui.DiceLanding.Size ds = ccue.ui.DiceLanding.size(DICE.edge(unitsPerMm), scale, rings);
    double dieU = ds.dieU, gap = ds.gap;
    Rectangle2D all = null; boolean moving = false; long prevEnd = 0; List<Rectangle2D> parts = new ArrayList<>();
    for (int b = 0; b < show.size(); b++) {
      Game.Roll r = show.get(b); int idx = from + b;
      Long t0 = thrownAt.get(idx);
      if (t0 == null) { t0 = anim ? Math.max(now, prevEnd) : 0L; thrownAt.put(idx, t0); }   // rolls of one step land one after another
      double t = t0 == 0 ? 99 : (now - t0) / 1000.0;
      if (t < 0) { moving = true; continue; }
      List<Face> dice = r.faces;
      Hex th = null;
      if (r.targetId > 0) { Piece tp = gm.piece(r.targetId); th = tp.hex != null ? tp.hex : lastPos.get(tp.id); }
      Point2D src = null; Hex srcHex = null;
      if (r.title != null && r.title.args.length > 0 && r.title.args[0] instanceof ccue.engine.Msg.Ref) {
        try { Piece pc = gm.piece(((ccue.engine.Msg.Ref) r.title.args[0]).id()); Hex sh = pc.hex != null ? pc.hex : lastPos.get(pc.id); if (sh != null) { src = centre(sh); srcHex = sh; } } catch (RuntimeException ignored) { }
      }
      // where they land (core DiceLanding, standard "Dice on the battlefield"; Mark: "adopt the CCN approach as standard"):
      // the hexes next to the target or the unit that rolled, best first, the first where no die lies near the middle of a
      // hex in the fight and no such hex holds two, all in view; failing that, in two groups round the fight
      Set<Hex> keep = combatHexes(gm, show);
      List<Point2D> cands = new ArrayList<>();
      if (cwPos != null) cands.add(new Point2D.Double(cwPos.getX() + R, cwPos.getY() + R));   // dragged: where the player put them
      else if (th == null) cands.add(src != null ? src : new Point2D.Double(boardW() / 2, boardH() / 2));
      else {
        List<Hex> near = new ArrayList<>(gm.board.neighbours(th));
        if (srcHex != null) for (Hex q : gm.board.neighbours(srcHex)) if (!near.contains(q)) near.add(q);
        final Point2D fsrc = src; final Hex fth = th;
        near.sort(Comparator.comparingDouble(nb -> ccue.ui.DiceLanding.score(keep.contains(nb), gm.unitAt(nb) != null, gm.leaderAt(nb) != null, Board.distance(nb, fth) == 1, fsrc != null ? centre(nb).distance(fsrc) : 0)));
        for (Hex q : near) cands.add(centre(q));
        if (cands.isEmpty()) cands.add(centre(th));
      }
      int n = dice.size(), per = Math.min(3, Math.max(1, n));
      double rowH = ds.rowH;
      ccue.ui.DiceLanding.Landing ln = ccue.ui.DiceLanding.place(cands, n, b, from, ds, R, boardW(), boardH(), visibleBoard(), 0, 0, cwPos != null ? new ArrayList<>() : centres(keep), q -> diceInView(q, n, dieU));
      double[][] pos = ln.pos; Point2D land = ln.land; int split = ln.split;
      int rows = (Math.min(split, n) + per - 1) / per; per = Math.min(3, Math.max(1, Math.min(split, n)));
      double rowW = per * dieU + (per - 1) * gap;
      double x0 = land.getX() - rowW / 2 + dieU / 2, y0 = land.getY() - (rows - 1) * rowH / 2;
      if (src == null) src = new Point2D.Double(land.getX() + R * 2, land.getY() - R);
      src = new Point2D.Double(Math.max(dieU, Math.min(boardW() - dieU, src.getX())), Math.max(dieU * 1.3, Math.min(boardH() - dieU, src.getY())));
      List<ccue.ui.Dice3D.Throw<Face>> throwsL = new ArrayList<>(); double end = 0;
      for (int i = 0; i < n; i++) {
        double lx = pos[i][0], ly = pos[i][1];
        ccue.ui.Dice3D.Throw<Face> d = DICE.toss(dice.get(i), src.getX(), src.getY(), lx, ly, idx * 104729L + i, i * 0.06);
        throwsL.add(d); end = Math.max(end, d.end());
      }
      if (t0 > 0) prevEnd = t0 + (long) ((end + 0.4) * 1000);
      if (t0 > 0) { long down = t0 + (long) ((end + 0.15) * 1000); if (down > diceUntil) { diceUntil = down; if (!ccue.show.Clock.filming() && down > now) diceFlight.thrown(down - now); } }   // this throw lands then (core DiceFlight)
      List<ccue.ui.Dice3D.Throw<Face>> order = new ArrayList<>(throwsL); final double tt = t; order.sort(Comparator.comparingDouble(d -> d.landed(tt) ? 0 : 1));
      Graphics2D gd = (Graphics2D) g.create();
      gd.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      boolean settled = t >= end + 0.15;
      if (!settled) moving = true;
      if (settled && rings && r.hitFaces != null) {   // the dice that counted, ringed on the table round their base
        int[] eff = DiceEffect.of(gm, idx); int hitsLeft = eff[0], flagsLeft = eff[1];   // only the dice that took effect (no overkill, no flags on the eliminated or ignored)
        for (ccue.ui.Dice3D.Throw<Face> d : throwsL) {
          boolean hit = r.hitFaces.contains(d.face), flag = !hit && d.face == Face.FLAG;
          if (hit) { if (hitsLeft <= 0) continue; hitsLeft--; } else if (flag) { if (flagsLeft <= 0) continue; flagsLeft--; } else continue;
          ccue.ui.DiceLanding.ring(gd, d.lx, d.ly, dieU, hit);
        }
      }
      for (ccue.ui.Dice3D.Throw<Face> d : order) DICE.paint(gd, d, t, dieU);
      String cap; try { cap = settled && r.result != null ? I18n.r(gm, r.result) : r.title != null ? I18n.r(gm, r.title) : ""; } catch (RuntimeException e) { cap = ""; }
      Rectangle2D box = new Rectangle2D.Double(x0 - dieU * 0.9, y0 - dieU * 0.9, rowW + dieU * 0.8, (rows - 1) * rowH + dieU * 1.8);
      if (cap != null && !cap.isEmpty()) {   // under the dice, else above, else beside: never over a unit in the fight (core DiceLanding)
        List<Shape> fightHexes = new ArrayList<>(); for (Hex q : keep) fightHexes.add(hexPath(centre(q), R));
        Rectangle2D capBox = ccue.ui.DiceLanding.caption(gd, cap, land.getX(), box, fightHexes, boardH(), sideColor(r.side), R, scale);
        if (capBox != null) { box.add(capBox); parts.add(capBox); }
      }
      for (ccue.ui.Dice3D.Throw<Face> d : throwsL) parts.add(new Rectangle2D.Double(d.lx - dieU * 0.6, d.ly - dieU * 0.6, dieU * 1.2, dieU * 1.2));   // each die its own part
      gd.dispose();
      if (all == null) all = box; else all.add(box);
    }
    cwBounds = all;   // a click clears them (until the next roll), a drag moves them, as the combat window
    cwParts = parts;  // ...but only a press on a die or a caption: never on a unit beside or between them (core v0.202.0)
    if (moving && !ccue.show.Clock.filming()) { if (!diceTimer.isRunning()) diceTimer.start(); } else diceTimer.stop();
  }
  /** The combat window: every roll of the current battle (attack, battle back, leader checks…), stacked beside the target. */
  /** The combat window's place (board units) while painted, a position the player dragged it to, and the rolls it was closed at. */
  Rectangle2D cwBounds; List<Rectangle2D> cwParts; Point2D cwPos; String cwClosedAt; Point cwPress; boolean cwMoved;
  /** Identifies what the window shows: closing hides it until another roll is made. */
  String rollsKey() { Game gm = g(); return gm == null ? "" : gm.historySize() > 0 ? gm.rolls.size() + "@" + gm.turnRollStart : ""; }
  /** The tray grows on large or zoomed-out maps so that its dice are at least about 40 px on screen (at most 2.2x). */
  double trayScale(int dw) { return Math.max(1, Math.min(2.2, 40.0 / (dw * Math.max(0.05, scale)))); }
  /** A press on the dice: on the battlefield, on one die or caption (core DiceLanding.pressed, v0.202.0); the tray, anywhere in it. */
  boolean cwHit(Point p) {
    if (cwBounds == null) return false;
    if (cwParts != null) return ccue.ui.DiceLanding.pressed(cwParts, r -> hitsUpright(r, p.x, p.y));
    return hitsUpright(cwBounds, p.x, p.y);
  }
  void paintCombatWindow(Graphics2D g) {
    Game gm = g();
    cwBounds = null; cwParts = null;
    if (!ViewOptions.on(Opt.COMBAT_WINDOW)) return;
    if (rollsKey().equals(cwClosedAt)) return;   // closed by the player until the next roll
    int from = Math.max(gm.battleRollStart, gm.turnRollStart);
    if (from >= gm.rolls.size()) {               // nothing rolled yet in this battle: keep the previous roll of this turn on show
      if (gm.rolls.size() <= gm.turnRollStart) return;
      from = gm.rolls.size() - 1;
    }
    // the dice tray shows the last roll only (the full account is in the battle log; UE common elements item 7)
    List<Game.Roll> show = gm.rolls.subList(gm.rolls.size() - 1, gm.rolls.size());
    if (ViewOptions.on(Opt.DICE_ON_BOARD)) { paintBoardDice(g, gm, show, gm.rolls.size() - show.size()); return; }
    Game.Roll first = show.get(0);
    Point2D at = new Point2D.Double(boardW() / 2, boardH() / 2);
    if (first.targetId > 0) { Piece t = gm.piece(first.targetId); Hex th = t.hex != null ? t.hex : lastPos.get(t.id); if (th != null) at = centre(th); }
    int dw = 46, maxN = 1; for (Game.Roll r : show) maxN = Math.max(maxN, r.faces.size());
    double bw = Math.max(300, maxN * (dw + 6) + 30), bh = 124;
    double k = trayScale(dw), w = bw * k, h = bh * k, total = h * show.size() + 6 * (show.size() - 1);
    Point2D best = clearSpot(gm, show, at, w, total);
    double x = best.getX(), y = best.getY();
    if (cwPos != null) { x = Math.max(-w + 60, Math.min(cwPos.getX(), boardW() - 60)); y = Math.max(0, Math.min(cwPos.getY(), boardH() - 40)); }
    cwBounds = new Rectangle2D.Double(x, y, w, total);
    double y0 = y;
    for (Game.Roll r : show) {
      Graphics2D tg = (Graphics2D) g.create(); tg.translate(x, y); tg.scale(k, k);
      paintRollBox(tg, r, 0, 0, bw, bh, dw); tg.dispose(); y += h + 6;
    }
    // close mark (the whole window closes on a click; drag it by any part to move it)
    g.setColor(Color.WHITE); g.setStroke(new BasicStroke(2.4f));
    double cx = x + w - 20, cy = y0 + 15;
    g.draw(new Line2D.Double(cx - 6, cy - 6, cx + 6, cy + 6)); g.draw(new Line2D.Double(cx - 6, cy + 6, cx + 6, cy - 6));
  }
  /** Where the combat window goes: clear of every unit and leader in or near the battle (the targets and their
   *  neighbours, the ordered pieces, the hexes and pieces the current decision offers), as near the target as possible. */
  private String cwSpotKey; private Point2D cwSpot;
  Point2D clearSpot(Game gm, List<Game.Roll> show, Point2D at, double w, double h) {
    Decision d = gm.decision();
    String key = gm.historySize() + "|" + gm.rolls.size() + "|" + (d == null ? "" : d.kind + "" + d.hexes + d.pieces) + "|" + selected + "|" + flipped + "|" + (int) w + "x" + (int) h;
    if (key.equals(cwSpotKey)) return cwSpot;
    Set<Hex> busy = new HashSet<>();
    for (Game.Roll r : show) if (r.targetId > 0) {
      Piece t = gm.piece(r.targetId); Hex th = t.hex != null ? t.hex : lastPos.get(t.id);
      if (th != null) { busy.add(th); busy.addAll(gm.board.neighbours(th)); }
    }
    for (Piece p : gm.pieces()) if (!p.gone && p.hex != null && (p.ordered || p.detached || (selected != null && p.id == selected))) {
      busy.add(p.hex);
      if (!p.isLeader() && p.side == gm.active()) try { busy.addAll(gm.targets(p)); } catch (RuntimeException e) { /* not in a battle phase */ }
    }
    if (d != null) {
      busy.addAll(d.hexes);
      for (int id : d.pieces) { Piece p = gm.piece(id); if (p.hex != null) busy.add(p.hex); }
      if (d.subject > 0) { Piece p = gm.piece(d.subject); if (p.hex != null) { busy.add(p.hex); busy.addAll(gm.board.neighbours(p.hex)); } }
    }
    List<Point2D> discs = new ArrayList<>(); for (Hex hx : busy) discs.add(centre(hx));
    List<Point2D> others = new ArrayList<>();   // other pieces: avoided too where the board allows
    for (Piece p : gm.pieces()) if (!p.gone && p.hex != null && !busy.contains(p.hex)) others.add(centre(p.hex));
    double rr = R * 0.9, bestScore = Double.MAX_VALUE; Point2D best = new Point2D.Double(10, 10);
    double maxX = Math.max(10, boardW() - w - 10), maxY = Math.max(BAND, boardH() - h - BAND);
    for (double y = BAND; y <= maxY + 0.1; y += 16) for (double x = 10; x <= maxX + 0.1; x += 16) {
      int hits = 0;
      for (Point2D c : discs) {
        double nx = Math.max(x, Math.min(c.getX(), x + w)), ny = Math.max(y, Math.min(c.getY(), y + h));
        if ((c.getX() - nx) * (c.getX() - nx) + (c.getY() - ny) * (c.getY() - ny) < rr * rr) hits++;
      }
      int near = 0;
      for (Point2D c : others) {
        double nx = Math.max(x, Math.min(c.getX(), x + w)), ny = Math.max(y, Math.min(c.getY(), y + h));
        if ((c.getX() - nx) * (c.getX() - nx) + (c.getY() - ny) * (c.getY() - ny) < rr * rr * 0.6) near++;
      }
      double cx = x + w / 2, cy = y + h / 2;
      double score = hits * 1e7 + near * 1e4 + at.distance(cx, cy);
      if (score < bestScore) { bestScore = score; best = new Point2D.Double(x, y); }
    }
    cwSpotKey = key; cwSpot = best;
    return best;
  }
  void paintRollBox(Graphics2D g, Game.Roll r, double x, double y, double w, double h, int dw) {
    RoundRectangle2D box = new RoundRectangle2D.Double(x, y, w, h, 16, 16);
    g.setColor(new Color(0, 0, 0, 90)); g.fill(new RoundRectangle2D.Double(x + 5, y + 6, w, h, 16, 16));
    g.setColor(new Color(0xf6f0dc)); g.fill(box);
    Color sc = r.side == null ? Color.DARK_GRAY : sideColor(r.side);
    g.setColor(sc); g.fill(new RoundRectangle2D.Double(x, y, w, 30, 16, 16)); g.fill(new Rectangle2D.Double(x, y + 15, w, 15));
    g.setColor(new Color(0x8c7a52)); g.setStroke(new BasicStroke(2f)); g.draw(box);
    g.setColor(Color.WHITE); g.setFont(new Font("SansSerif", Font.BOLD, 13));
    drawClipped(g, r.side == null ? I18n.r(g(), r.title) : I18n.t("ui.board.trayTitle", I18n.side(g(), r.side)), x + 12, y + 20, w - 44);
    double dx = x + 15;
    for (Face f : r.faces) {
      BufferedImage im = face(f);
      if (im != null) g.drawImage(im, (int) dx, (int) (y + 38), dw, dw, null);
      else { g.setColor(Color.GRAY); g.fillRect((int) dx, (int) (y + 38), dw, dw); }
      dx += dw + 6;
    }
    if (r.faces.isEmpty()) { g.setColor(Color.DARK_GRAY); g.setFont(new Font("SansSerif", Font.ITALIC, 13)); g.drawString(I18n.t("ui.board.noDice"), (float) x + 15, (float) y + 66); }
    g.setColor(new Color(0x3a2a10)); g.setFont(new Font("SansSerif", Font.BOLD, 13));
    drawClipped(g, I18n.r(g(), r.result), x + 15, y + h - 13, w - 30);
  }

  /** A line in a fixed place: smaller type down to 9 pt, then wrapped round its baseline (core TextFit: wrap, never truncate). */
  static void drawClipped(Graphics2D g, String s, double x, double y, double w) {
    if (s == null) return;
    Font f0 = g.getFont();
    while (g.getFontMetrics().stringWidth(s) > w && g.getFont().getSize2D() > 9) g.setFont(g.getFont().deriveFont(g.getFont().getSize2D() - 0.5f));
    FontMetrics fm = g.getFontMetrics();
    List<String> ls = ccue.ui.TextFit.lines(fm, s, (int) Math.max(1, w));
    double lh = fm.getAscent() + fm.getDescent() - 2, y0 = y - (ls.size() - 1) * lh / 2;
    for (int i = 0; i < ls.size(); i++) g.drawString(ls.get(i), (float) x, (float) (y0 + i * lh));
    g.setFont(f0);
  }
  static void drawCentred(Graphics2D g, String s, double x, double y, int halo) {
    FontMetrics fm = g.getFontMetrics(); float sx = (float) (x - fm.stringWidth(s) / 2.0);
    Color c0 = g.getColor();
    if (halo > 0) {
      g.setColor(new Color(255, 255, 240, 210));
      for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) g.drawString(s, sx + dx * 1.6f, (float) y + dy * 1.6f);
    }
    g.setColor(c0);
    g.drawString(s, sx, (float) y);
  }

  // ---------------------------------------------------------------- pinned aids (right-click › Show the unit's aid)

  /** Each pinned aid's place on screen while painted, and where the player dragged it (offset from its unit). */
  final Map<Integer, Rectangle2D> aidRects = new LinkedHashMap<>();
  final Map<Integer, Point2D> aidOff = new HashMap<>();
  Integer aidPress; Point aidPressAt; boolean aidMoved;
  Integer aidAt(Point p) { Integer hit = null; for (Map.Entry<Integer, Rectangle2D> e : aidRects.entrySet()) if (e.getValue().contains(p)) hit = e.getKey(); return hit; }
  /** On an overlay (the dice tray or a pinned aid): nothing under it reacts to the mouse or shows its hover card. */
  boolean overlayAt(Point p) { return cwHit(p) || aidAt(p) != null; }
  void paintAids(Graphics2D g) {
    Game gm = g(); aidRects.clear();
    for (Iterator<Integer> it = aids.iterator(); it.hasNext();) {
      Piece u = gm.piece(it.next());
      if (u.gone || u.hex == null) { it.remove(); continue; }
      JLabel lab = new JLabel("<html>" + MiniAid.unit(gm, u) + "<br><font size=2>" + I18n.t("ui.board.aidCloseHint") + "</font></html>");
      lab.setOpaque(true); lab.setBackground(new Color(0xf6f0dc));
      lab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(sideColor(u.side), 3), BorderFactory.createEmptyBorder(2, 4, 2, 4)));
      BufferedImage sticker = art(u);
      Dimension d = lab.getPreferredSize();
      int iw = sticker == null ? 0 : 58;
      Point2D bp = centre(u.hex);
      Point2D p = toScreen(bp.getX(), bp.getY());
      double rr = R * scale;
      double w = d.width + iw, h = Math.max(d.height, iw);
      double x = p.getX() + rr * 0.9, y = p.getY() - h / 2;
      if (x + w > getWidth() - 4) x = p.getX() - rr * 0.9 - w;
      y = Math.max(4, Math.min(y, getHeight() - h - 4));
      Point2D off = aidOff.get(u.id); if (off != null) { x = p.getX() + off.getX(); y = p.getY() + off.getY(); }
      aidRects.put(u.id, new Rectangle2D.Double(x, y, w, h));
      g.setColor(new Color(0, 0, 0, 80)); g.fill(new Rectangle2D.Double(x + 4, y + 5, w, h));
      g.setColor(new Color(0xf6f0dc)); g.fill(new Rectangle2D.Double(x, y, w, h));
      if (sticker != null) g.drawImage(sticker, (int) x + 3, (int) (y + (h - 52) / 2), 52, 52 * sticker.getHeight() / sticker.getWidth(), null);
      lab.setSize(d);
      Graphics2D lg = (Graphics2D) g.create((int) (x + iw), (int) y, d.width, d.height);
      lab.paint(lg); lg.dispose();
    }
  }

  // ---------------------------------------------------------------- hover

  String hoverHtml(Hex at) {
    Game gm = g();
    StringBuilder sb = new StringBuilder("<html>");
    boolean full = ViewOptions.on(Opt.ACCESSIBLE_TEXT);
    sb.append("<b>").append(I18n.cap(full ? I18n.describe(gm, at) : I18n.place(gm, at))).append("</b><br>");
    Piece u = gm.unitAt(at), l = gm.leaderAt(at);
    if (u != null) {
      sb.append(MiniAid.unit(gm, u));
      if (u.ordered) sb.append("<br><font size=2>").append(I18n.t("ui.board.hover.ordered")).append(u.moved > 0 ? I18n.t("ui.board.stateMoved", u.moved) : "")
        .append(u.battled ? I18n.t("ui.board.stateBattled") : u.noBattle ? I18n.t("ui.board.stateMayNotBattle") : "").append("</font>");
    } else if (l != null) sb.append(I18n.t("ui.board.hover.leaderAlone", I18n.piece(gm, l))).append(l.ordered ? I18n.t("ui.board.hover.leaderOrdered") : "");
    // open ground is left out unless something in the hex changes it (core standard "Hover leaves out open ground")
    if (gm.board.terrain(at) != Terrain.CLEAR || gm.board.blocked(at)) sb.append("<hr>").append(MiniAid.terrain(gm, at));
    Decision d = gm.decision();
    if (d != null && d.kind == Kind.COMBAT && selected != null) {
      Piece a = gm.piece(selected);
      if (gm.targets(a).contains(at)) sb.append("<br><font color='#aa1111'><b>").append(I18n.t("ui.dice", gm.previewDice(a, at))).append("</b></font>");
    }
    return sb.append("</html>").toString();
  }

  void showHover() {
    if (hover == null || g() == null || (!ccue.ui.UnitDetails.any() && !ccue.ui.UnitDetails.full()) || !isShowing()) return;   // summary off and no Shift: no hover (core v0.224.0)
    { Piece hp = g().unitAt(hover) != null ? g().unitAt(hover) : g().leaderAt(hover); if (manualMine(hp) && (!ViewOptions.on(Opt.MANUAL_HOVER) || ViewOptions.correction)) return; }   // #32
    Game gm = g();
    Piece u = gm.unitAt(hover), l = gm.leaderAt(hover);
    if (u != null || l != null) ccue.ui.Coach.signal("hover");   // the module tutorial
    Point sp = new Point(lastMouse); SwingUtilities.convertPointToScreen(sp, this);
    // Unit details (core UnitDetails, v0.208.0; Mark, 31 Dec 2026, "Build as shown"): With Shift key, the small label
    // (army, type and strength) at rest and the full card while Shift is held; On hover, the full card at once
    if (!ccue.ui.UnitDetails.full()) {
      if (u == null && l == null) return;
      // the small label; until the player has used Shift a few times, a faint second line says how to get the full
      // details (core v0.224.0: Mark, 1 Jan 2027, "How to help players discover shift ?" - the coordinator's hint)
      StringBuilder sb = new StringBuilder("<html>");
      if (u != null) sb.append("<b>").append(I18n.piece(gm, u)).append("</b> &nbsp;").append(I18n.t("ui.board.hover.minBlocks", u.blocks));
      if (l != null) sb.append(u != null ? "<br>" : "<b>").append(I18n.piece(gm, l)).append(u != null ? "" : "</b>");
      if (ccue.ui.UnitDetails.hint()) sb.append("<br><span style='color:#8a7f66'><small>").append(I18n.t("ui.unitDetails.hint")).append("</small></span>");
      JLabel lab = new JLabel(sb.append("</html>").toString());
      lab.setOpaque(true); lab.setBackground(new Color(0xf6f0dc));
      lab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(sideColor((u != null ? u : l).side), 2), BorderFactory.createEmptyBorder(3, 6, 3, 6)));
      Magnifier.show(this, "min" + hover, lab, new Point(sp.x + 18, sp.y + 18));
      return;
    }
    if (u != null || l != null) ccue.ui.UnitDetails.shownFull();   // counts toward the label's Shift hint going (core v0.224.0)
    JComponent card = Magnifier.piece(u == null ? null : art(u), l == null ? null : art(l), hoverHtml(hover));
    Window w = SwingUtilities.getWindowAncestor(this);
    if ((u != null || l != null) && w != null && w.isShowing()) {   // a unit's full details: clear of its hex and its neighbours (core UnitDetails.place)
      Point2D cc = centre(hover), ts = toScreen(cc.getX(), cc.getY());
      Point us = new Point((int) Math.round(ts.getX()), (int) Math.round(ts.getY())); SwingUtilities.convertPointToScreen(us, this);
      Magnifier.show(this, "full" + hover, card, ccue.ui.UnitDetails.place(card.getPreferredSize(), us, R * scale, new Rectangle(w.getLocationOnScreen(), w.getSize())));
      return;
    }
    Magnifier.show(this, hover, card, new Point(sp.x + 22, sp.y + 22), buttonsLeft());
  }

  // ---------------------------------------------------------------- input

  /** Is this player playing that piece's army in Manual (its hints, hover and clicks follow the Manual settings)? */
  boolean manualMine(Piece p) { return p != null && g() != null && g().manual(p.side) && c.canAct(p.side); }
  void click(Hex h, MouseEvent e) {
    if (orderWait.waiting()) flushUnorder(e == null || e.getClickCount() < 2);   // a take-back waiting: the double-click's second click keeps the order, any other click lets it happen first
    Game gm = g(); Decision d = gm.decision();
    if (d == null) return;
    if (manualAttacker == null && manualMovePiece == null) {   // #32: correction mode selects; Click-o-Matic orders, marks the attacker
      Piece mp = gm.unitAt(h) != null ? gm.unitAt(h) : gm.leaderAt(h);
      if (manualMine(mp)) {
        if (ViewOptions.correction) { selected = Objects.equals(selected, mp.id) ? null : mp.id; repaint(); panel.refresh(); return; }
        if (ViewOptions.on(Opt.MANUAL_CLICKOMATIC)) {
          if (!mp.ordered) manual("ORDER", String.valueOf(mp.id), "1");
          else if (!mp.isLeader()) { manualAttacker = mp.id; panel.flash(I18n.t("ui.manual.clickTarget", I18n.piece(gm, mp))); }
          else manual("ORDER", String.valueOf(mp.id), "0");
          return;
        }
      }
    }
    if (manualAttacker != null) {   // #32: the target of a combat by hand
      int at = manualAttacker; manualAttacker = null;
      Piece t = g().unitAt(h) != null ? g().unitAt(h) : g().leaderAt(h);
      if (t != null && t.id == at) { manual("ORDER", String.valueOf(at), "0"); return; }   // Click-o-Matic: a third click cancels its order
      if (t != null && t.side != g().piece(at).side) panel.manualCombat(g().piece(at), t); else panel.flash(I18n.t("ui.manual.noTarget"));
      return;
    }
    if (manualMovePiece != null) { String id = manualMovePiece; manualMovePiece = null; manual("PLACE", id, h.toString()); return; }
    if (overrideMovePiece != null) { String id = overrideMovePiece; overrideMovePiece = null; panel.overrideWithReason("PLACE", id, h.toString()); return; }
    if (!c.canActOn(d)) return;
    if (e.getClickCount() >= 2 && skipToNextPhase(gm, d, h, e)) return;   // double-click: on to the next phase
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    boolean leaderClick = l != null && onLeader(h, e);
    switch (d.kind) {
      case ORDER: {
        // the hex orders its unit (an attached leader goes with it); a click on the leader's own block orders the leader
        // separately (to detach)
        Piece p = leaderClick ? l : u != null ? u : l;
        if (p == null) return;
        if (!p.ordered && !p.detached && !d.pieces.contains(p.id)) {
          if (p == u && l != null && d.pieces.contains(l.id)) p = l;   // only the leader can take an order
          else { if (p.side == d.side) panel.flash(I18n.t("ui.order.nothing", I18n.piece(gm, p))); return; }   // never a silent click (core v0.251.0)
        }
        if (!c.canActPiece(d, p)) { panel.flash(I18n.t("ui.panel.notYourSection")); return; }
        if (p.ordered || p.detached) {   // a click on an ordered piece (core OrderedClick, v0.251.0; Mark, 2 Jan 2027: take the order back, visibly)
          ccue.ui.OrderedClick.Verdict v = ccue.ui.OrderedClick.judge(d.pieces.isEmpty() && fullOrdersWorks(gm, d, p), takeBackWorks(gm, p));
          if (v == ccue.ui.OrderedClick.Verdict.MOVE_ON) { orderedClick(gm, d, p); return; }   // every order given: on to movement, this piece picked up
          if (v == ccue.ui.OrderedClick.Verdict.REFUSE) { panel.flash(keptWhy(gm, p)); return; }
          final int id = p.id, step = gm.historySize(); final Hex at = p.hex;
          Runnable back = () -> { Game now = g(); Piece q; try { q = now.piece(id); } catch (RuntimeException ex) { return; }
            if (q != null && now.historySize() == step && Objects.equals(q.hex, at) && (q.ordered || q.detached)) { act(new Action(Action.Type.UNORDER, String.valueOf(id))); if (!g().piece(id).ordered) panel.note(I18n.t("ui.order.takenBack", I18n.piece(g(), g().piece(id)))); } };
          if (e != null && e.getClickCount() == 1 && !"NONE".equals(ViewOptions.doubleClick()) && c.canFinish(d)) {   // a second click within the wait is the double-click (the order stays)
            pendingRun = back; orderWait.start(id, () -> { Runnable r = pendingRun; pendingRun = null; if (r != null) r.run(); repaint(); }); repaint();
          } else back.run();
          return;
        }
        toggleOrder(p); return;
      }
      case MOVE: {
        if (selected != null && gm.destinations(gm.piece(selected)).containsKey(h)) {
          // the hex also holds another piece that could move (a Leader onto a friendly unit, a unit onto a lone
          // Leader): ask which was meant (the UE common-elements rule)
          Piece other = u != null && u.id != selected && d.pieces.contains(u.id) ? u : l != null && l.id != selected && d.pieces.contains(l.id) ? l : null;
          if (other != null) { moveOrSelectMenu(gm.piece(selected), other, h, e); return; }
          int id = selected; selected = null;
          act(new Action(Action.Type.MOVE, String.valueOf(id), h.toString()));
          Decision nd = g().decision();   // the unit can move on (Move-Fire-Move, a leader joining…): keep it picked
          if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(id) && !g().destinations(g().piece(id)).isEmpty()) selected = id;
          repaint(); return;
        }
        if (enemyClick(gm, d, h, e)) return;   // an enemy: movement ends and the battle starts (core PlayFlow)
        if (selected != null && (u == null || !d.pieces.contains(u.id)) && (l == null || !d.pieces.contains(l.id))) {   // a picked unit, a hex it may not reach: why not (core RulesNote)
          String rn = ccue.engine.RulesNote.note(RuleNotes.SOURCE, gm, gm.piece(selected), ccue.engine.RulesNote.Kind.MOVE, h);
          if (rn != null) { panel.flash(rn); return; }
        }
        Integer pick = null;
        if (leaderClick && (d.pieces.contains(l.id) || gm.canUnorder(l))) pick = l.id;
        else if (u != null && (d.pieces.contains(u.id) || gm.canUnorder(u))) pick = u.id;
        else if (l != null && (d.pieces.contains(l.id) || gm.canUnorder(l))) pick = l.id;
        if (pick != null && !c.canActPiece(d, gm.piece(pick))) { panel.flash(I18n.t("ui.panel.notYourSection")); pick = null; }
        selected = Objects.equals(pick, selected) ? null : pick; repaint(); panel.refresh(); return;
      }
      case COMBAT: {
        if (selected != null && gm.targets(gm.piece(selected)).contains(h)) { attack(selected, h); return; }
        if (selected != null && u != null && u.side != gm.piece(selected).side) {   // an enemy it may not attack: why not (core RulesNote)
          String rn = ccue.engine.RulesNote.note(RuleNotes.SOURCE, gm, gm.piece(selected), ccue.engine.RulesNote.Kind.ATTACK, h);
          if (rn != null) { panel.flash(rn); return; }
        }
        if (u != null && u.side == d.side && !d.pieces.contains(u.id) && !Objects.equals(selected, u.id)) {   // an ordered unit with nothing to battle: why (core v0.206.0)
          String why = RuleNotes.noBattle(gm, u); if (why != null) panel.flash(why);
        }
        selected = (u != null && (d.pieces.contains(u.id) || gm.canUnorder(u)) && !Objects.equals(selected, u.id)) ? u.id : null;   // an ordered unit may be picked to take its order back
        if (selected != null && !c.canActPiece(d, u)) { panel.flash(I18n.t("ui.panel.notYourSection")); selected = null; }
        repaint(); panel.refresh(); return;
      }
      case RESPOND: {
        if (u == null || u.id != d.subject) return;
        JPopupMenu m = new JPopupMenu();
        for (String o : d.options) m.add(item(GamePanel.respondLabel(o), () -> act(new Action(Action.Type.RESPOND, o))));
        showMenu(m, e); return;
      }
      case CHOOSE: if (RetreatPlan.applies(d)) clickRetreat(h); return;   // a Ninja's retreat length: by its end hex
      case IGNORE_FLAGS: if (clickRetreat(h)) return; if (u != null && u.id == d.subject) ignoreMenu(d, e); return;
      case RETREAT: if (clickRetreat(h)) return; if (d.hexes.contains(h)) act(new Action(Action.Type.RETREAT, h.toString())); return;
      case LEADER_RETREAT: if (d.hexes.contains(h)) act(new Action(Action.Type.LEADER_RETREAT, h.toString())); return;
      case ADVANCE: if (d.hexes.contains(h)) act(new Action(Action.Type.ADVANCE, h.toString())); else declineByMovingOn(d, u); return;
      case BONUS_ATTACK: if (d.hexes.contains(h)) act(new Action(Action.Type.BONUS_ATTACK, h.toString())); else declineByMovingOn(d, u); return;
      case LEADER_CHECK: if (l != null && l.id == d.subject) act(new Action(Action.Type.ROLL)); return;
      case SELECT_HEX: if (d.hexes.contains(h)) act(new Action(Action.Type.SELECT_HEX, h.toString())); return;   // e.g. a reinforcement's hex (MY02)
      case SELECT_PIECE: {
        Piece p = u != null && d.pieces.contains(u.id) ? u : l != null && d.pieces.contains(l.id) ? l : null;
        if (p != null && c.canActPiece(d, p)) act(new Action(Action.Type.SELECT_PIECE, String.valueOf(p.id)));
        return;
      }
      default:
    }
  }

  // ---------------------------------------------------------------- clicks move on to the next step (core PlayFlow)

  /** A single click that would take back an order waits out the double-click time, the press shown at once (its order
   *  outline dimmed; core OrderedClick.Pending, v0.251.0/.1). */
  final ccue.ui.OrderedClick.Pending orderWait = new ccue.ui.OrderedClick.Pending(); private Runnable pendingRun;
  private void flushUnorder(boolean run) {
    if (!orderWait.waiting()) return;
    orderWait.cancel(); Runnable r = pendingRun; pendingRun = null;
    if (run && r != null) r.run();
    repaint();
  }
  /** The full-orders click would apply to this piece (every order given, ending them reveals nothing, it can then move). */
  boolean fullOrdersWorks(Game gm, Decision d, Piece p) {
    if (!ViewOptions.on(Opt.CLICK_THROUGH) || p == null || !p.ordered || !d.pieces.isEmpty() || !c.canFinish(d)) return false;
    try { Game t = gm.again(); t.apply(new Action(Action.Type.ORDERS_DONE)); Decision td = t.decision(); return !t.lastStepRevealed() && td != null && td.kind == Kind.MOVE && td.pieces.contains(p.id); }
    catch (RuntimeException ex) { return false; }
  }
  /** The rules let this piece's order be taken back now: tried on a copy of the game. */
  boolean takeBackWorks(Game gm, Piece p) {
    if (!gm.canUnorder(p)) return false;
    try { Game t = gm.again(); t.apply(new Action(Action.Type.UNORDER, String.valueOf(p.id))); return true; } catch (RuntimeException ex) { return false; }
  }
  /** Why the rules keep a piece's order (never a silent click). */
  String keptWhy(Game gm, Piece p) {
    String n = I18n.piece(gm, p);
    if (p.hex != null) {
      if (p.isLeader() && gm.unitAt(p.hex) != null) return I18n.t("ui.order.keptLeader", n);
      Piece l = gm.leaderAt(p.hex);
      if (!p.isLeader() && l != null && l.ordered) return I18n.t("ui.order.keptLeaderUnit", n, I18n.piece(gm, l));
      if (p.isLeader()) return I18n.t("ui.order.keptLeader", n);
    }
    return I18n.t("err.cannotUnorder", n);
  }
  private String hintKey; private boolean hintTakes;
  /** Over an ordered piece while orders remain: "Take back this order", or why it is kept (core OrderedClick); else null. */
  String takeBackHint(Hex h, MouseEvent e) {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (h == null || d == null || d.kind != Kind.ORDER || d.pieces.isEmpty() || !c.canActOn(d)) return null;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h), p = l != null && onLeader(h, e) ? l : u != null ? u : l;
    if (p == null || !(p.ordered || p.detached) || !c.canActPiece(d, p)) return null;
    String key = System.identityHashCode(gm) + "|" + gm.historySize() + "|" + p.id;   // tried on a copy once per step and piece
    if (!key.equals(hintKey)) { hintKey = key; hintTakes = takeBackWorks(gm, p); }
    switch (ccue.ui.OrderedClick.judge(false, hintTakes)) {
      case TAKE_BACK: return I18n.t("ui.order.takeBackHint");
      case REFUSE: return keptWhy(gm, p);
      default: return null;
    }
  }

  /** The order phase with every order given: a click on an ordered unit ends ordering and picks the unit up to move. */
  boolean orderedClick(Game gm, Decision d, Piece p) {
    if (!ViewOptions.on(Opt.CLICK_THROUGH) || !d.pieces.isEmpty() || !p.ordered || !c.canFinish(d)) return false;
    act(new Action(Action.Type.ORDERS_DONE));
    Decision nd = g().decision();
    if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(p.id) && c.canActOn(nd)) selected = p.id;
    repaint(); panel.refresh(); return true;
  }
  /** Units outlined as still to move, and the enemy clicked (a second click on it within STILL_MS battles anyway). */
  List<Integer> stillToMove = new ArrayList<>(); Hex stillEnemy; long stillAt;
  static final long STILL_MS = 8000;
  /** Movement, an enemy clicked: when an ordered unit could battle it once movement ends, movement ends and the attack
   *  is made as the same click would in the battle step. The ordered units that have not moved and could not battle from
   *  where they stand are outlined first (core PlayFlow.enemyClick); a second click on the enemy goes on anyway. */
  boolean enemyClick(Game gm, Decision d, Hex h, MouseEvent e) {
    if (!ViewOptions.on(Opt.CLICK_THROUGH) || e == null || !c.canFinish(d) || gm.hiddenHands()) return false;
    Piece en = gm.unitAt(h); if (en == null) en = gm.leaderAt(h);
    if (en == null || en.side == d.side) return false;
    Game t;
    try { t = gm.again(); t.apply(new Action(Action.Type.MOVES_DONE)); }
    catch (RuntimeException ex) { return false; }
    if (t.lastStepRevealed()) return false;   // ending movement would show dice or cards: the player ends it by the button
    Decision td = t.decision();
    if (td == null || td.kind != Kind.COMBAT || !c.canActOn(td)) return false;
    List<Integer> att = new ArrayList<>();
    for (int id : td.pieces) { Piece a = t.piece(id); if (a != null && !a.isLeader() && t.targets(a).contains(h)) att.add(id); }
    if (att.isEmpty()) { panel.flash(I18n.t("ui.board.noneCanBattle", I18n.piece(gm, en))); return true; }
    List<Integer> still = new ArrayList<>();
    for (int id : d.pieces) {
      Piece q = gm.piece(id), tq = t.piece(id);
      if (q == null || q.isLeader() || q.moved > 0 || tq == null || !t.targets(tq).isEmpty()) continue;
      still.add(id);
    }
    boolean again = h.equals(stillEnemy) && System.currentTimeMillis() - stillAt < STILL_MS;
    if (ccue.engine.PlayFlow.enemyClick(still.size(), again) == ccue.engine.PlayFlow.OUTLINE) {   // core PlayFlow
      stillToMove = still; stillAt = System.currentTimeMillis(); stillEnemy = h;
      List<String> names = new ArrayList<>(); for (int id : still) names.add(I18n.piece(gm, gm.piece(id)));
      panel.flash(I18n.t("ui.board.stillToMove", String.join(", ", names), I18n.t(still.size() == 1 ? "ui.board.stillHas" : "ui.board.stillHave"), I18n.piece(gm, en)));
      repaint(); return true;
    }
    stillToMove = new ArrayList<>(); stillEnemy = null; selected = null;
    act(new Action(Action.Type.MOVES_DONE));
    Decision nd = g().decision();
    if (nd == null || nd.kind != Kind.COMBAT) { repaint(); return true; }   // a window first: the player goes on from there
    if (att.size() == 1 && nd.pieces.contains(att.get(0))) { attack(att.get(0), h); return true; }
    panel.flash(I18n.t("ui.board.pickWhich", I18n.piece(g(), en)));
    repaint(); panel.refresh(); return true;
  }
  void paintStillToMove(Graphics2D g) {
    if (stillToMove.isEmpty()) return;
    Game gm = g(); Decision d = gm.decision();
    if (d == null || d.kind != Kind.MOVE || System.currentTimeMillis() - stillAt > STILL_MS) { stillToMove = new ArrayList<>(); return; }
    g.setColor(new Color(255, 200, 30, 230)); g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 9, 6 }, 0));
    for (int id : stillToMove) { Piece p = gm.piece(id); if (p != null && p.hex != null && p.moved == 0) g.draw(hexPath(centre(p.hex), R - 4)); }
  }

  /**
   * An optional choice (gain ground, bonus attack) is declined by clicking the next unit to battle, which is then picked
   * (UE common elements item 9).
   */
  void declineByMovingOn(Decision d, Piece u) {
    if (!d.canDecline || u == null || u.side != d.side || u.id == d.subject) return;
    act(new Action(Action.Type.DECLINE));
    Decision nd = g().decision();
    if (nd != null && nd.kind == Kind.COMBAT && nd.pieces.contains(u.id)) selected = u.id;
    repaint(); panel.refresh();
  }

  /** "Move <piece> here" or "Select <other> to move". */
  void moveOrSelectMenu(Piece sel, Piece other, Hex h, MouseEvent e) {
    JPopupMenu m = new JPopupMenu();
    m.add(item(I18n.t("ui.board.moveHere", I18n.piece(g(), sel)), () -> {
      int id = sel.id; selected = null;
      act(new Action(Action.Type.MOVE, String.valueOf(id), h.toString()));
      Decision nd = g().decision();
      if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(id) && !g().destinations(g().piece(id)).isEmpty()) selected = id;
      repaint();
    }));
    m.add(item(I18n.t("ui.board.selectToMove", I18n.piece(g(), other)), () -> { selected = other.id; repaint(); panel.refresh(); }));
    showMenu(m, e);
  }

  /** The unit's menu when it must decide on flags: retreat in full, or ignore 1 or more (as the prompt's buttons). */
  void ignoreMenu(Decision d, MouseEvent e) {
    JPopupMenu m = new JPopupMenu();
    for (int i = c.flagFloor(); i <= d.max; i++) { final int n = i; m.add(item(i == 0 ? I18n.t("ui.panel.retreatInFull") : I18n.t("ui.panel.ignoreFlags", i), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))))); }
    showMenu(m, e);
  }

  /**
   * Double-click on a piece (setting "Double-click"): end the current phase where that is legitimate (orders are done,
   * movement ends), but only if the piece can act in the next phase; then the piece gets its single click there. The
   * skip is tried on a copy of the game first: if the piece could not act, or (setting "only if it can be undone") the
   * skip would roll dice or draw cards, nothing happens; at Full auto ("always") such a skip asks first (core v0.101.0;
   * Mark, 19 Dec 2026: "wherever double click ends a phase but with a confirmation prompt").
   */
  boolean skipToNextPhase(Game gm, Decision d, Hex h, MouseEvent e) {
    String mode = ViewOptions.doubleClick();
    if ("NONE".equals(mode) || !c.canFinish(d)) return false;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    Piece p = u != null && !(l != null && onLeader(h, e)) ? u : l;
    if (p == null || p.side != d.side) return false;
    List<Action> skip = new ArrayList<>();
    switch (d.kind) {
      case ORDER: if (!p.ordered && d.pieces.contains(p.id)) skip.add(new Action(Action.Type.ORDER, String.valueOf(p.id))); skip.add(new Action(Action.Type.ORDERS_DONE)); break;
      case MOVE: skip.add(new Action(Action.Type.MOVES_DONE)); break;
      default: return false;
    }
    // core DoubleClick (v0.183.0): ending the orders always goes ahead; ending movement needs only that the side can act
    // next, not the double-clicked piece (Mark, 30 Dec 2026: "End movement anyway")
    final boolean endOrders = d.kind == Kind.ORDER;
    ccue.ui.DoubleClick.Verdict v = ccue.ui.DoubleClick.judge(mode, skip, endOrders, () -> new SkipTrial(gm.again()),
        t -> { Decision nd = t.g.decision(); return nd != null && !nd.pieces.isEmpty() && (nd.kind == Kind.MOVE || nd.kind == Kind.COMBAT); });
    if (v == ccue.ui.DoubleClick.Verdict.PASS) return false;
    if (v == ccue.ui.DoubleClick.Verdict.NOTHING) return true;
    if (v == ccue.ui.DoubleClick.Verdict.ASK && !confirmIrrevocable()) return true;
    for (Action a : skip) act(a);
    Decision now = g().decision();
    if (now != null && c.canActOn(now)) { selected = null; click(h, new MouseEvent(this, MouseEvent.MOUSE_CLICKED, e.getWhen(), e.getModifiersEx(), e.getX(), e.getY(), 1, false, e.getButton())); }
    return true;
  }

  /** A copy of the game to try a double-click's skip on (core DoubleClick.Trial). */
  static final class SkipTrial implements ccue.ui.DoubleClick.Trial<Action> {
    final Game g;
    SkipTrial(Game g) { this.g = g; }
    @Override public void apply(Action a) { g.apply(a); }
    @Override public boolean lastRevealed() { return g.lastStepRevealed(); }
  }

  /** Full auto's double-click before a skip that reveals dice or cards: OK ends the phase, Cancel leaves the game as it is
   *  (core v0.101.0). A test may answer for the player. */
  static java.util.function.BooleanSupplier irrevocableAnswer;
  boolean confirmIrrevocable() {
    if (irrevocableAnswer != null) return irrevocableAnswer.getAsBoolean();
    if (GraphicsEnvironment.isHeadless()) return true;
    return JOptionPane.showConfirmDialog(this, I18n.t("ui.dblclick.confirm"), I18n.t("ui.dblclick.confirmTitle"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION;
  }

  void toggleOrder(Piece p) {
    act(new Action(p.ordered || p.detached ? Action.Type.UNORDER : Action.Type.ORDER, String.valueOf(p.id)));
    if (p.detached) panel.note(I18n.t("ui.panel.detached", I18n.piece(g(), p)));   // make a detach order unmistakable
  }
  void attack(int att, Hex h) {
    selected = null;
    Action a = new Action(Action.Type.ATTACK, String.valueOf(att), h.toString());
    if (clickToRoll(att, h, () -> act(a))) return;
    act(a);
  }
  /** The history size when a Click to Roll preview went up (the preview goes if the game moves on). */
  int previewAt = -1;
  /** Click to Roll (core RollPreview, v0.82.0): the dice and the symbols that hit, by the target, before the attack is
   *  sent; Cancel sends nothing and leaves the unit picked. False: not wanted here (the attack goes at once). */
  boolean clickToRoll(int att, Hex h, Runnable go) {
    Game gm = g();
    if (panel == null || gm == null || !ViewOptions.on(Opt.CLICK_TO_ROLL) || GraphicsEnvironment.isHeadless() || testMenus != null) return false;
    Piece a = gm.piece(att), d = gm.unitAt(h); if (d == null) d = gm.leaderAt(h);
    if (a == null || d == null || a.hex == null) return false;
    int n = gm.previewDice(a, h), dist = Board.distance(a.hex, h);
    ccue.ui.RollPreview.Spec s = new ccue.ui.RollPreview.Spec(dist <= 1 ? I18n.t("ui.roll.preview.close", I18n.piece(gm, a), I18n.piece(gm, d)) : I18n.t("ui.roll.preview.ranged", I18n.piece(gm, a), I18n.piece(gm, d), dist), n);
    for (Face f : gm.previewHits(a, h)) s.hit(ccue.ui.SharpIcon.of(face(f), 22, 22), I18n.t("face." + f.name()));
    if (d.isLeader()) s.why(I18n.t("ui.roll.preview.leader"));
    else if (d.kind != null && !d.kind.bodyguard()) s.flags(I18n.t("ui.roll.preview.flags", I18n.piece(gm, d), d.kind.retreat));
    previewAt = gm.historySize();
    final int stepAt = previewAt, id = att;
    Point2D c0 = centre(h);
    Point2D s0 = toScreen(c0.getX(), c0.getY()); Point at = new Point((int) Math.round(s0.getX()), (int) Math.round(s0.getY()));
    ccue.ui.RollPreview.show(this, at, s, I18n::t, go, () -> { Game now = g(); if (now != null && now.historySize() == stepAt) { selected = id; repaint(); if (panel != null) panel.refresh(); } });
    return true;
  }
  void act(Action a) {
    try { c.act(a); } catch (IllegalArgumentException ex) { panel.flash(I18n.err(g(), ex)); }
    panel.refresh();
  }
  /** Tests (ClickPlay) take the battlefield's menus here instead of showing them. */
  public static java.util.function.Consumer<JPopupMenu> testMenus;
  void showMenu(JPopupMenu m, MouseEvent e) { if (testMenus != null) testMenus.accept(m); else m.show(this, e.getX(), e.getY()); }
  /** A change made in Manual: at once, logged, with "Manual" as its reason. */
  /** The drag's text before a piece's id (Pieces off the battlefield). */
  static final String OFF_FLAVOR = "ccsbue-offboard:";
  /** Manual: the pieces off the battlefield of the armies this player has in Manual, to drag back onto a hex (core v0.131.0). */
  public final ccue.ui.OffBoardPalette offBoard = new ccue.ui.OffBoardPalette(new ccue.ui.OffBoardPalette.Host() {
    @Override public String title() { return I18n.t("ui.manual.offBoard"); }
    @Override public String how() { return I18n.t("ui.manual.offBoardHow"); }
    @Override public String none() { return I18n.t("ui.manual.offBoardNone"); }
    @Override public String flavor() { return OFF_FLAVOR; }
    @Override public List<ccue.ui.OffBoardPalette.Group> groups() {
      List<ccue.ui.OffBoardPalette.Group> out = new ArrayList<>(); Game gm = g(); if (gm == null) return out;
      for (Side sd : Side.values()) {
        if (!gm.manual(sd) || !c.canAct(sd)) continue;
        List<ccue.ui.OffBoardPalette.Entry> l = new ArrayList<>();
        for (Piece p : gm.pieces()) if (p.side == sd && p.gone) l.add(new ccue.ui.OffBoardPalette.Entry(p.id, art(p), I18n.piece(gm, p), I18n.t("ui.manual.offBoardTip", I18n.piece(gm, p)), false));
        if (!l.isEmpty()) out.add(new ccue.ui.OffBoardPalette.Group(I18n.side(gm, sd), sideColor(sd), l));
      }
      return out;
    }
  });
  void manual(String op, String... args) {
    List<String> a = new ArrayList<>(); a.add(op); a.addAll(Arrays.asList(args)); a.add("Manual");
    act(new Action(Action.Type.OVERRIDE, a.toArray(new String[0])));
  }
  static JMenuItem item(String s, Runnable r) { JMenuItem i = new JMenuItem(s); i.addActionListener(ev -> r.run()); return i; }

  /** Right-click: the unit's aid and umpire overrides. */
  void contextMenu(MouseEvent e, Hex h) {
    if (h == null || g() == null) return;
    Game gm = g();
    JPopupMenu m = new JPopupMenu();
    JMenuItem title = new JMenuItem(I18n.cap(I18n.describe(gm, h))); title.setEnabled(false); m.add(title);
    Piece au = gm.unitAt(h);
    if (au != null) m.add(item(I18n.t(aids.contains(au.id) ? "ui.board.hideAid" : "ui.board.showAid"), () -> { if (!aids.remove(au.id)) aids.add(au.id); repaint(); }));
    // the strip's buttons for this unit (core UnitMenu; Mark 30 Dec 2026: "play selects unit - then plays, so a right click
    // menu would provide a quick way to do the action in minimum clicks"): select it as a left-click would, then mirror them
    Decision dd = gm.decision();
    if (au != null && panel != null && dd != null && dd.kind == Kind.MOVE && dd.pieces.contains(au.id) && c.canActPiece(dd, au)) {
      selected = au.id; repaint(); panel.refresh();
      ccue.ui.UnitMenu.mirror(m, panel.prompt);
    }
    // Manual (#32): this side's pieces are changed at once, each a logged override, no reason asked and no agreement
    if (panel != null && gm.historySize() > 0) for (Piece p : new Piece[] { gm.unitAt(h), gm.leaderAt(h) }) {
      if (p == null || !gm.manual(p.side) || !c.canAct(p.side)) continue;
      String id = String.valueOf(p.id), who = I18n.piece(gm, p);
      m.addSeparator();
      if (!p.isLeader()) {
        m.add(item(I18n.t("ui.manual.takeHit", who), () -> { if (p.blocks <= 1) manual("REMOVE", id); else manual("BLOCKS", id, String.valueOf(p.blocks - 1)); }));
        JMenuItem rec = item(I18n.t("ui.manual.recoverHit", who), () -> manual("BLOCKS", id, String.valueOf(p.blocks + 1)));
        rec.setEnabled(p.blocks < Math.max(p.kind.blocks, p.startBlocks)); m.add(rec);
      }
      m.add(item(I18n.t(p.ordered ? "ui.manual.unorder" : "ui.manual.order", who), () -> manual("ORDER", id, p.ordered ? "0" : "1")));
      m.add(item(I18n.t("ui.manual.moveTo", who), () -> { manualMovePiece = id; panel.flash(I18n.t("ui.board.clickToPlace", who)); }));
      m.add(item(I18n.t("ui.manual.eliminate", who), () -> manual("REMOVE", id)));
      if (!p.isLeader()) m.add(item(I18n.t("ui.manual.attack", who), () -> { manualAttacker = p.id; panel.flash(I18n.t("ui.manual.clickTarget", who)); }));
    }
    if (panel != null && gm.historySize() > 0 && gm.unitAt(h) == null) {   // #32: a lost piece of an army in Manual brought back here
      JMenu back = new JMenu(I18n.t("ui.manual.bringBack"));
      for (Piece p : gm.pieces()) if (p.gone && gm.manual(p.side) && c.canAct(p.side) && (!p.isLeader() || gm.leaderAt(h) == null)) back.add(item(I18n.piece(gm, p), () -> manual("BACK", String.valueOf(p.id), h.toString())));
      if (back.getItemCount() > 0) { m.addSeparator(); m.add(back); }
    }
    showMenu(m, e);
  }
}
