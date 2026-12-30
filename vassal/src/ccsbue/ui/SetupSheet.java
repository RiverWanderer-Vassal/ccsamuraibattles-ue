package ccsbue.ui;

import ccsbue.engine.Board;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Board.Terrain;
import ccsbue.engine.Game;
import ccsbue.engine.Piece;
import ccsbue.engine.Scenario;
import ccue.engine.Side;
import ccue.ui.SheetMap;

import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The browser's GMT view (core SheetMap, v0.160.0; as CCN UE's setup sheets, Napoleonics PR 338): every battle, the fan
 * battles too, drawn as GMT's scenario book prints its maps. White hexes in a tan frame, the battle's own terrain tiles,
 * the dotted section lines, each unit's block sticker with its type beside it, Leaders as stars with their names, the
 * place names where they can be read, and each army's name on a ribbon at its own edge.
 */
final class SetupSheet {
  private SetupSheet() { }
  static final double R = BoardCanvas.R;

  /** The printing the sheet follows: GMT's scenario book (a 12 x 11 battlefield, each battle's map on its page). */
  static SheetMap.Layout layout(Game g) { return SheetMap.BOOK; }

  /** The battlefield laid out as the sheet picture of that width: its scale and offsets find the hex under a point. */
  static BoardCanvas probe(Game g, int width, boolean flip) {
    BoardCanvas bc = BoardCanvas.previewCanvas(g, width, flip, false, false);
    Rectangle2D f = frame(bc);
    bc.sheetFrame = f;
    bc.setSize(width, (int) Math.round(f.getHeight() * width / f.getWidth()));
    bc.layoutView();
    return bc;
  }
  /** The tan frame in board units: the hexes' extent and the book's margins (the ribbons sit above and below the rows). */
  static Rectangle2D frame(BoardCanvas bc) {
    double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y0 = Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
    for (Hex h : bc.g().board.allHexes()) { Point2D c = bc.centre(h); x0 = Math.min(x0, c.getX()); x1 = Math.max(x1, c.getX()); y0 = Math.min(y0, c.getY()); y1 = Math.max(y1, c.getY()); }
    double hw = BoardCanvas.SQ3 / 2 * R;
    SheetMap.Layout lay = layout(bc.g()); double side = lay.frameSide, end = lay.frameEnd;
    return new Rectangle2D.Double(x0 - hw - side * R, y0 - R - end * R, x1 - x0 + 2 * hw + 2 * side * R, y1 - y0 + 2 * R + 2 * end * R);
  }
  /** The opening position as GMT's sheet, width pixels wide (turned round when flip); terrainOnly leaves out the pieces;
   *  a tour step's hexes lit. */
  static BufferedImage render(Game g, int width, boolean flip, boolean terrainOnly, List<Hex> lit) {
    BoardCanvas bc = probe(g, width, flip);
    bc.noPieces = terrainOnly;
    BufferedImage im = new BufferedImage(bc.getWidth(), bc.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics();
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    gr.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    gr.setColor(layout(g).tan); gr.fillRect(0, 0, im.getWidth(), im.getHeight());
    gr.translate(bc.ox, bc.oy); gr.scale(bc.scale, bc.scale);
    SheetMap.paint(gr, describe(bc, terrainOnly));
    if (lit != null) for (Hex h : lit) ccue.ui.TourHighlight.light(gr, BoardCanvas.hexPath(bc.centre(h), R - 3));   // a browser tour step's hexes
    gr.dispose();
    return im;
  }

  /** The sheet for a battlefield laid out by bc. */
  static SheetMap.Sheet describe(BoardCanvas bc, boolean terrainOnly) {
    Game gm = bc.g(); Board b = gm.board; boolean flip = bc.flipped;
    SheetMap.Sheet s = new SheetMap.Sheet(R); SheetMap.Layout lay = layout(gm); s.layout = lay;
    Rectangle2D f = frame(bc); s.frame = f;
    for (Hex h : b.allHexes()) s.hexes.add(bc.centre(h));
    s.terrain = g -> terrain(bc, g);
    s.shade = shade(bc, f);
    for (int ex : b.sectionLines()) s.sections.add(new double[] { bc.centre(Board.fromX(ex, ex % 2 == 1 ? 1 : 2)).getX(), f.getY(), f.getMaxY(), 0 });
    labels(bc, s);
    if (!terrainOnly) {
      for (Piece p : gm.pieces()) {
        if (p.gone || p.hex == null || p.isLeader() || !b.onBoard(p.hex)) continue;
        boolean atTop = (p.side == Side.TOP) != flip;
        s.units.add(new SheetMap.Unit(bc.centre(p.hex), BoardCanvas.sticker(BoardCanvas.art(p)), code(p), SheetMap.INK, atTop));
      }
      for (Piece l : gm.pieces()) {
        if (l.gone || l.hex == null || !l.isLeader() || !b.onBoard(l.hex)) continue;
        boolean atTop = (l.side == Side.TOP) != flip;
        String name = l.name == null || l.name.trim().isEmpty() ? null : I18n.piece(gm, l);   // a named Leader (a plain "Red Foot Leader" goes unnamed, as the book prints it)
        Color fill = bc.sideColor(l.side);
        s.leaders.add(new SheetMap.Leader(bc.centre(l.hex), gm.unitAt(l.hex) != null, atTop, fill, fill.darker().darker(), SheetMap.INK, name));
      }
    }
    for (Side sd : Side.values()) {
      String name = ScenarioBrowser.army(gm.scenario, sd); if (name == null || name.isEmpty()) continue;
      Color fill = bc.sideColor(sd);
      boolean atTop = (sd == Side.TOP) != flip;
      double out = (lay.frameEnd - lay.ribbonOut) * R;
      double y = atTop ? f.getY() + out : f.getMaxY() - out;
      s.ribbons.add(new SheetMap.Ribbon(name, f.getCenterX(), y, fill, light(fill) ? SheetMap.INK : Color.WHITE, fill.darker().darker()));
    }
    return s;
  }
  /** A unit's code on the sheet: its type, as the scenario book's legend names them (SSp for Samurai Spearmen...). */
  static String code(Piece u) {
    switch (u.kind) {
      case SSPC: return "SSpC";
      case SSP: return "SSp";
      case ASP: return "ASp";
      case SND: return "SNd";
      default: return u.kind.name();
    }
  }
  static boolean light(Color c) { return 0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue() > 150; }

  /** The battle's terrain: the same tiles (and the same picture of each) as the painted battlefield. */
  static void terrain(BoardCanvas bc, Graphics2D g) {
    Game gm = bc.g(); Board b = gm.board; Scenario sc = gm.scenario;
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    for (Map.Entry<Hex, String[]> e : sc.tiles.entrySet()) {
      Hex h = e.getKey();
      if (b.terrain(h) == Terrain.CLEAR && sc.terrain.containsKey(h) && sc.terrain.get(h) != Terrain.CLEAR) continue;
      bc.tile(g, h, e.getValue()[0], Integer.parseInt(e.getValue()[1]));
    }
    for (Hex h : b.allHexes()) if (b.blocked(h) && !sc.tiles.containsKey(h)) SheetMap.closed(g, bc.centre(h), R);
  }
  /** How light the sheet is under each point (0 black, 1 white), so SheetMap sets each name where it reads. */
  static java.util.function.ToDoubleFunction<Point2D> shade(BoardCanvas bc, Rectangle2D f) {
    double k = 0.4;
    BufferedImage im = new BufferedImage((int) Math.ceil(f.getWidth() * k), (int) Math.ceil(f.getHeight() * k), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics();
    g.setColor(layout(bc.g()).tan); g.fillRect(0, 0, im.getWidth(), im.getHeight());
    g.scale(k, k); g.translate(-f.getX(), -f.getY());
    g.setColor(SheetMap.PAPER); for (Hex h : bc.g().board.allHexes()) g.fill(SheetMap.hex(bc.centre(h), R));
    terrain(bc, g);
    g.dispose();
    return p -> {
      int x = (int) ((p.getX() - f.getX()) * k), y = (int) ((p.getY() - f.getY()) * k);
      if (x < 0 || y < 0 || x >= im.getWidth() || y >= im.getHeight()) return 0.7;
      int c = im.getRGB(x, y);
      return (0.299 * (c >> 16 & 255) + 0.587 * (c >> 8 & 255) + 0.114 * (c & 255)) / 255;
    };
  }
  /**
   * The place names, as the book sets them: in black beside the place, above to the right or left, else beside it, else
   * below, wherever it is clear of the pieces and other names; then in the hex itself or the hexes round it, on one line
   * or two.
   */
  static void labels(BoardCanvas bc, SheetMap.Sheet s) {
    Game gm = bc.g(); Board b = gm.board; SheetMap.Layout lay = layout(gm); double size = lay.placeCap * R;
    for (Hex h : b.allHexes()) {
      String l = b.label(h); if (l == null || l.trim().isEmpty()) continue;
      String text = I18n.text().scenarioText(gm, "label." + h, l).trim();
      Point2D p = bc.centre(h);
      Color ink = b.terrain(h) == Terrain.RIVER ? new Color(0x2F6FB0) : SheetMap.INK;
      double w = width(text, size) / R;
      double ac = lay.placeAcross + w / 2, bs = lay.placeBeside + w / 2, ab = lay.placeAbove;
      double[][] at = { { ac, -ab }, { -ac, -ab }, { bs, 0 }, { ac, ab }, { -ac, ab }, { -bs, 0 }, { 0, -ab }, { 0, ab }, { 0, 1.5 }, { 0, -1.5 } };
      SheetMap.Label lb = null;
      for (double[] q : at) {
        Point2D sp = new Point2D.Double(p.getX() + q[0] * R, p.getY() + q[1] * R);
        if (lb == null) lb = new SheetMap.Label(text, sp.getX(), sp.getY(), 0, size, 0, ink, false, true); else { lb.spots.add(sp); lb.spotText.add(null); }
      }
      String two = twoLines(text);
      List<Object[]> extra = new ArrayList<>();
      List<Point2D> near = new ArrayList<>(); near.add(p); for (Hex n : b.neighbours(h)) near.add(bc.centre(n));
      for (Point2D c : near) for (double dy : new double[] { 0, 0.42, -0.42, 0.92, -0.92 }) for (String tx : two == null ? new String[] { text } : new String[] { text, two }) {
        Point2D sp = new Point2D.Double(c.getX(), c.getY() + dy * R);
        extra.add(new Object[] { sp, tx, sp.distance(p) + (tx == two ? R * 0.25 : 0) });
      }
      extra.sort(java.util.Comparator.comparingDouble(o -> (double) o[2]));
      for (Object[] o : extra) { lb.spots.add((Point2D) o[0]); lb.spotText.add(o[1] == text ? null : (String) o[1]); }
      lb.preferWhite = true; lb.home = p;
      s.labels.add(lb);
    }
  }
  static String twoLines(String t) {
    if (t.contains("\n") || !t.trim().contains(" ")) return null;
    t = t.trim(); int best = -1;
    for (int i = t.indexOf(' '); i >= 0; i = t.indexOf(' ', i + 1)) if (best < 0 || Math.abs(i - t.length() / 2.0) < Math.abs(best - t.length() / 2.0)) best = i;
    return t.substring(0, best) + "\n" + t.substring(best + 1);
  }
  static double width(String t, double cap) { return SheetMap.serifCap(Font.PLAIN, cap).getStringBounds(t, new java.awt.font.FontRenderContext(null, true, true)).getWidth(); }

  /** What the sheet cannot draw for a game (empty: everything): a tile or sticker whose art is missing, a side with no name. */
  static List<String> check(Game gm) {
    List<String> out = new ArrayList<>();
    for (Map.Entry<Hex, String[]> e : gm.scenario.tiles.entrySet()) {
      String file = e.getValue()[0];
      if (Art.get(file) == null && Art.get(file.replace('_', ' ')) == null) out.add(e.getKey() + " tile " + file + ": no art");
    }
    for (Piece p : gm.pieces()) {
      if (p.gone || p.hex == null || !gm.board.onBoard(p.hex)) continue;
      if (!p.isLeader() && BoardCanvas.sticker(BoardCanvas.art(p)) == null) out.add(p.hex + " " + p.kind + ": no sticker");
    }
    for (Side sd : Side.values()) if (ScenarioBrowser.army(gm.scenario, sd).isEmpty()) out.add(sd + ": no army name for the ribbon");
    return out;
  }
}
