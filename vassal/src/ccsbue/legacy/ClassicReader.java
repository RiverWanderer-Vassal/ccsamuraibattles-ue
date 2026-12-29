// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.legacy;

import ccsbue.engine.Card;
import ccsbue.engine.ClassicLog;
import ccsbue.engine.ClassicLog.Event;
import ccsbue.engine.ClassicLog.Type;
import ccsbue.engine.Dragon;
import ccsbue.engine.Types;
import ccue.legacy.VassalSave;
import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a game log of the classic Samurai Battles module ("Commands &amp; Colors Samurai Battles", 1.3x and 1.4x) into a
 * ClassicLog: the pieces set out at the start, then, step by step, the cards drawn and played (the card pieces' moves),
 * the pieces' moves, figures and losses (their positions), and the attacks, rolls, banners and turn ends the module
 * reported in the chat. A step undone with Vassal's Undo is left out, with everything it showed.
 *
 * The classic Main Board is a sideways hex grid (hexes 147.4 wide, rows 127.6 apart); pieces right of x 1850 sit on
 * the side board (banners, played cards), not on the battlefield.
 */
public final class ClassicReader {
  private ClassicReader() {}
  static final String BOARD = "Main Map";
  static final int SIDE_BOARD_X = 1850;

  /** The log as a ClassicLog; throws IOException when it is not a classic Samurai Battles game. */
  public static ClassicLog read(File f) throws IOException {
    VassalSave v = VassalSave.read(f);
    if (!isClassic(v)) throw new IOException("not a game of the classic Samurai Battles module");
    ClassicLog log = new ClassicLog(); log.module = v.moduleName; log.version = v.moduleVersion;
    for (VassalSave.Piece p : v.pieces.values()) {
      int[] h = hex(p); if (h == null) continue;
      String col = colour(p); if (col == null) continue;
      boolean leader = isLeader(p);
      log.units.add(new ClassicLog.Unit(p.id, col, p.basicName().trim(), leader ? p.prop("LBL").trim() : null, h[0], h[1], leader ? 1 : figures(p)));
    }
    for (VassalSave.Piece p : v.pieces.values()) {   // the cards already in hand when the log begins
      if (!p.map.endsWith("Player's Hand")) continue;
      Object card = card(p); if (card == null) continue;
      Event x = new Event(card instanceof Card ? Type.DRAW_COMMAND : Type.DRAW_DRAGON, -1); x.colour = p.map.startsWith("Blue") ? "Blue" : "Red"; x.card = ((Enum<?>) card).name(); log.events.add(x);
    }
    Map<String, String[]> at = places(v);   // where each piece is: map, x, y, figures
    Deque<List<Event>> done = new ArrayDeque<>();
    for (int i = 0; i < v.stepCount(); i++) {
      String text = v.stepText(i); List<String> chats = v.chats(i);
      v.playTo(i + 1);
      Map<String, String[]> now = places(v);
      if (text.startsWith("UNDO")) {   // Vassal's Undo: the last step not yet undone, with all it showed
        if (!done.isEmpty()) done.pop();
        at = now; continue;
      }
      List<Event> ev = new ArrayList<>();
      for (String c : chats) chat(log, i, plain(c), ev);
      moves(v, i, at, now, ev);
      at = now; done.push(ev);
    }
    List<List<Event>> steps = new ArrayList<>(done); Collections.reverse(steps);
    for (List<Event> s : steps) log.events.addAll(s);
    return log;
  }

  static boolean isClassic(VassalSave v) {
    if (v.moduleName.toLowerCase(Locale.ROOT).contains("samurai") && !v.moduleName.contains("Ultimate")) return true;
    for (VassalSave.Piece p : v.pieces.values()) if (p.type.contains("Unit Blue") || p.type.contains("Unit Red")) return true;
    return false;
  }

  // ---------------------------------------------------------------- pieces

  /** The piece's hex on the battlefield (column, row), or null when it is not there. */
  static int[] hex(VassalSave.Piece p) { return BOARD.equals(p.map) && p.x < SIDE_BOARD_X ? hexAt(p.x, p.y) : null; }
  public static int[] hexAt(int x, int y) {
    int r = (int) Math.round((y + 17) / 127.6);
    int c = (int) Math.round((x - 44 + (r % 2 == 1 ? 73.7 : 0)) / 147.4);
    return new int[] { c, r };
  }
  static boolean isLeader(VassalSave.Piece p) { String n = p.basicName(); return n.contains("Leader") && !p.prop("LBL").isEmpty() || n.startsWith("Foot Leader") || n.startsWith("Mounted Leader"); }
  /** Blue or Red, for a unit or leader; null for anything else. The classic art names the red pieces' pictures
   *  "Red-..." and leaves the blue ones plain. */
  static String colour(VassalSave.Piece p) {
    if (!isLeader(p) && !p.props().containsKey("Figures")) return null;
    String img = image(p);
    if (img.contains("Red")) return "Red";
    if (img.contains("Blue")) return "Blue";
    return img.isEmpty() ? null : "Blue";
  }
  static String image(VassalSave.Piece p) { Matcher m = IMAGE.matcher(p.type); return m.find() ? m.group(1) : ""; }
  static final Pattern IMAGE = Pattern.compile("piece;[^;]*;[^;]*;([^;]*);");
  static int figures(VassalSave.Piece p) { try { return Integer.parseInt(p.prop("Figures").trim()); } catch (NumberFormatException e) { return -1; } }

  static Map<String, String[]> places(VassalSave v) {
    Map<String, String[]> m = new HashMap<>();
    for (VassalSave.Piece p : v.pieces.values()) m.put(p.id, new String[] { p.map, "" + p.x, "" + p.y, p.prop("Figures").trim() });
    return m;
  }

  /** The pieces' moves, figures and losses in this step, and the cards drawn and played (card pieces moving). */
  static void moves(VassalSave v, int step, Map<String, String[]> was, Map<String, String[]> now, List<Event> ev) {
    for (Map.Entry<String, String[]> e : was.entrySet()) {
      String id = e.getKey(); String[] a = e.getValue(), b = now.get(id);
      VassalSave.Piece p = v.pieces.get(id);
      boolean onA = BOARD.equals(a[0]) && Integer.parseInt(a[1]) < SIDE_BOARD_X;
      boolean onB = b != null && BOARD.equals(b[0]) && Integer.parseInt(b[1]) < SIDE_BOARD_X;
      boolean force = p == null ? false : colour(p) != null;
      if (onA && force && !onB) { Event x = new Event(Type.GONE, step); x.id = id; ev.add(x); continue; }
      if (b == null || p == null) continue;
      if (onA && onB && force) {
        int[] h0 = hexAt(Integer.parseInt(a[1]), Integer.parseInt(a[2])), h1 = hexAt(Integer.parseInt(b[1]), Integer.parseInt(b[2]));
        if (h0[0] != h1[0] || h0[1] != h1[1]) { Event x = new Event(Type.MOVE, step); x.id = id; x.c0 = h0[0]; x.r0 = h0[1]; x.c = h1[0]; x.r = h1[1]; ev.add(x); }
        if (!a[3].equals(b[3]) && !b[3].isEmpty()) { try { Event x = new Event(Type.FIGURES, step); x.id = id; x.n = Integer.parseInt(b[3]); ev.add(x); } catch (NumberFormatException ignored) { } }
        continue;
      }
      if (!onA && onB && force) { Event x = new Event(Type.MOVE, step); x.id = id; int[] h1 = hexAt(Integer.parseInt(b[1]), Integer.parseInt(b[2])); x.c = h1[0]; x.r = h1[1]; ev.add(x); continue; }   // back on the battlefield (or a reinforcement)
      // a card: into a hand from a deck (drawn), or from a hand onto the play area (played)
      boolean handA = a[0].endsWith("Player's Hand"), handB = b[0].endsWith("Player's Hand");
      boolean sideA = BOARD.equals(a[0]) && Integer.parseInt(a[1]) >= SIDE_BOARD_X, sideB = BOARD.equals(b[0]) && Integer.parseInt(b[1]) >= SIDE_BOARD_X;
      if (sideA && handB) {   // from the side board into a hand: the card kept of two (Order One Unit)
        Object card = card(p); if (!(card instanceof Card)) continue;
        Event x = new Event(Type.KEEP, step); x.colour = b[0].startsWith("Blue") ? "Blue" : "Red"; x.card = ((Card) card).name(); ev.add(x); continue;
      }
      if (!handA && !sideA && sideB && a[0].equals("Decks")) {   // from the deck onto the side board
        Object card = card(p); if (!(card instanceof Card)) continue;
        Event x = new Event(Type.DRAW_ASIDE, step); x.card = ((Card) card).name(); ev.add(x); continue;
      }
      if (!handA && handB && !a[0].equals(b[0])) {
        Object card = card(p); if (card == null) continue;
        Event x = new Event(card instanceof Card ? Type.DRAW_COMMAND : Type.DRAW_DRAGON, step); x.colour = b[0].startsWith("Blue") ? "Blue" : "Red"; x.card = ((Enum<?>) card).name(); ev.add(x);
      } else if (handA && BOARD.equals(b[0]) && Integer.parseInt(b[1]) >= SIDE_BOARD_X) {
        Object card = card(p); if (card == null) continue;
        Event x = new Event(card instanceof Card ? Type.PLAY_COMMAND : Type.PLAY_DRAGON, step); x.colour = a[0].startsWith("Blue") ? "Blue" : "Red"; x.card = ((Enum<?>) card).name(); ev.add(x);
      }
    }
  }

  // ---------------------------------------------------------------- cards

  /** The card a classic card piece is: a Card or a Dragon, or null. The Order Units with a symbol cards by their
   *  picture (07, 60: circle; 08, 58: triangle; 09, 59: square), as their names' symbols do not survive every log. */
  static Object card(VassalSave.Piece p) {
    String img = image(p);
    String n = p.basicName();
    if (n.startsWith("Order Units with")) {
      switch (img.replaceAll("\\..*", "")) {
        case "07": case "60": return Card.ORDER_CIRCLE;
        case "08": case "58": return Card.ORDER_TRIANGLE;
        case "09": case "59": return Card.ORDER_SQUARE;
        default: break;
      }
      String l = n.toLowerCase(Locale.ROOT);
      if (l.contains("blue") || l.contains("9660") || l.contains("\u25bc")) return Card.ORDER_TRIANGLE;
      if (l.contains("green") || l.contains("\ud83d\udfe2")) return Card.ORDER_CIRCLE;
      if (l.contains("red") || l.contains("11035") || l.contains("\ud83d\udfe5")) return Card.ORDER_SQUARE;
      return null;
    }
    return byName(n);
  }
  static String key(String s) {
    s = Normalizer.normalize(s.replaceAll("<[^>]*>", ""), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
  }
  static Object byName(String n) {
    String k = key(n);
    for (Card c : Card.values()) if (!c.isHidden() && key(c.title).equals(k)) return c;
    for (Dragon d : Dragon.values()) if (key(d.title).equals(k)) return d;
    if (k.equals("counterattack")) return Card.COUNTER_ATTACK;
    return null;
  }

  // ---------------------------------------------------------------- chat

  static String plain(String c) {
    String s = c.replace("\\", "").replaceAll("<[^>]*>", "");
    return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").trim();
  }
  static final Pattern SIDE = Pattern.compile("\\((Blue|Red)-([^)]*)\\)");
  static final Pattern ROLL = Pattern.compile("\\((Blue|Red)-[^)]*\\) rolls \\d+ dic?e? ?: ([A-Z&, ]+)");
  static final Pattern ATTACK = Pattern.compile("\\((Blue|Red)-[^)]*\\) attacks (FROM|VS) ([^(*]+?)\\s*(\\(|\\*)");
  static final Pattern ORDERED = Pattern.compile("\\((Blue|Red)-[^)]*\\) Ordered ([^(*]+?)\\s*(\\(|\\*)");
  static final Pattern ENDS = Pattern.compile("(Blue|Red) - Ends Turn");
  static final Pattern BANNER = Pattern.compile("(Blue|Red)-.*? Banner (\\d+) Scored");
  static final Pattern HONOR = Pattern.compile("(Blue|Red)-.*? H&F Count\\s+(?:Increased|Decreased) to (\\d+)");

  static void chat(ClassicLog log, int step, String s, List<Event> ev) {
    Matcher m = SIDE.matcher(s); if (m.find()) log.sideLabel.putIfAbsent(m.group(1), m.group(1) + "-" + m.group(2));
    if ((m = ROLL.matcher(s)).find()) {
      Event x = new Event(Type.ROLL, step); x.colour = m.group(1);
      for (String f : m.group(2).split(",")) { Types.Face face = face(f.trim()); if (face != null) x.faces.add(face); }
      if (!x.faces.isEmpty()) ev.add(x); return;
    }
    // one chat line may hold two reports ("attacks FROM unit * | * attacks FROM leader"): each part
    for (String part : s.split("\\*\\s*\\|?\\s*\\*")) {
      if ((m = ATTACK.matcher(part)).find()) { Event x = new Event("FROM".equals(m.group(2)) ? Type.ATTACK_FROM : Type.ATTACK_VS, step); x.colour = m.group(1); x.name = m.group(3).trim(); ev.add(x); continue; }
      if ((m = ORDERED.matcher(part)).find()) { Event x = new Event(Type.ORDERED, step); x.colour = m.group(1); x.name = m.group(2).trim(); ev.add(x); continue; }
    }
    if ((m = ENDS.matcher(s)).find()) { Event x = new Event(Type.END_TURN, step); x.colour = m.group(1); ev.add(x); return; }
    if ((m = BANNER.matcher(s)).find()) { Event x = new Event(Type.BANNERS, step); x.colour = m.group(1); x.n = Integer.parseInt(m.group(2)); ev.add(x); return; }
    if ((m = HONOR.matcher(s)).find()) { Event x = new Event(Type.HONOR, step); x.colour = m.group(1); x.n = Integer.parseInt(m.group(2)); ev.add(x); }
  }
  static Types.Face face(String f) {
    switch (f) {
      case "LIT": return Types.Face.CIRCLE;
      case "MED": return Types.Face.TRIANGLE;
      case "HVY": return Types.Face.SQUARE;
      case "XSW": return Types.Face.SWORD;
      case "FLG": return Types.Face.FLAG;
      case "H&F": return Types.Face.HONOR;
      default: return null;
    }
  }
}
