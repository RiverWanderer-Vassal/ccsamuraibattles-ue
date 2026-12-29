// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import ccsbue.engine.Board.*;
import ccsbue.engine.Types.*;
import java.util.*;

/**
 * A scenario in a small line-based text format (converted from the CCSB v2.0a06 module's set-ups), e.g.
 * <pre>
 * code: 001
 * collection: Core Game
 * name: Akragas
 * date: 406 BC
 * board: 13 9
 * side: TOP Carthaginian cards=5 commander=Himilco colour=brown art=car
 * side: BOTTOM Syracusan cards=6 first commander=Daphnaeus colour=gray art=rom
 * banners: 5
 * terrain: HILL 3,4 5,4
 * river: 4,5 river 2
 * rampart: 6,8 NE NW
 * unit: TOP HI 4,2 art=car_inf_hv blocks=3 special=Sacred_Band
 * leader: TOP Himilco 5,2 art=car_leader
 * rule: The rivers are impassable.
 * </pre>
 * Rules that change play are separate keys (option:, objective:) so the text of the published rule stays as printed.
 */
public final class Scenario {
  public String name = "", date = "", code = "", collection = "Other", campaign = "", designer = "";
  public boolean official = true;
  public int cols = 12, rows = 11, banners = 5;
  /** Banners for capturing (removing) an enemy command tent (rule book: 3 unless the scenario says otherwise). */
  public int tentBanners = 3;
  /** Banners for each leader eliminated (some scenarios: 2). */
  public int leaderBanners = 1;
  public final EnumMap<Side, String> sideName = new EnumMap<>(Side.class);
  public final EnumMap<Side, Integer> cards = new EnumMap<>(Side.class);
  public final EnumMap<Side, String> commander = new EnumMap<>(Side.class);
  /** Opening Dragon cards and Honor & Fortune tokens per side (battle notes). */
  public final EnumMap<Side, Integer> dragons = new EnumMap<>(Side.class), honor = new EnumMap<>(Side.class);
  /** Command tent hex per side (the Army Commander and Bodyguard start in it). */
  public final EnumMap<Side, Hex> tent = new EnumMap<>(Side.class);
  /** Block colour per side (gray, brown, blue, tan, purple, green, red, orange) and the army's art prefix. */
  public final EnumMap<Side, String> colour = new EnumMap<>(Side.class), art = new EnumMap<>(Side.class);
  public Side first = Side.TOP;
  public final Map<Hex, Terrain> terrain = new LinkedHashMap<>();
  public final Map<Hex, String> labels = new LinkedHashMap<>();
  /** River and coast tiles as drawn: hex -> {image, rotation}. */
  public final Map<Hex, String[]> riverTiles = new LinkedHashMap<>();
  /** Other tiles as drawn (city walls and gates, ramparts): hex -> {image, rotation k = k x 60 degrees clockwise}. */
  public final Map<Hex, String[]> tiles = new LinkedHashMap<>();
  /** Ramparts: hex -> forward-facing hexsides (screen directions E, NE, NW, W, SW, SE). */
  public final Map<Hex, List<String>> ramparts = new LinkedHashMap<>();
  public static final class UnitDef { public Side side; public Kind kind; public Hex hex; public String art = "", special, reserve; public int blocks; }
  public static final class LeaderDef { public Side side; public LeaderKind kind = LeaderKind.FOOT; public String name, art = "", reserve; public Hex hex; }
  /** Scenario rules: impassable hexes; hand growth (draw 2 a turn up to N cards); extra cards at a banner count;
   *  the leader whose loss loses the battle; exits for banners; captures for banners; reserves entering by a card. */
  public final Set<Hex> impassable = new LinkedHashSet<>();
  public final EnumMap<Side, Integer> handGrow = new EnumMap<>(Side.class);
  public final EnumMap<Side, int[]> bannerCards = new EnumMap<>(Side.class);
  public final EnumMap<Side, String> loseWith = new EnumMap<>(Side.class);
  public static final class Exit { public Side side; public Set<Flank> flanks = EnumSet.noneOf(Flank.class); public int banners = 1; }
  public final List<Exit> exits = new ArrayList<>();
  public static final class Capture { public Side side; public Terrain terrain; public int banners = 1; }
  public final List<Capture> captures = new ArrayList<>();
  /** "lock: CARD hex…": the units starting on these hexes may only be ordered with this card, until first ordered (G37). */
  public final Map<Hex, Card> locks = new LinkedHashMap<>();
  /** Victory objectives (see Objectives). side null = both sides. */
  public static final class Objective { public Side side; public String mode; public Set<Hex> hexes = new LinkedHashSet<>(); public Side zoneSide; public Terrain terrain; public Types.Kind kind; public int min = 1, banners = 1, from = 1; Set<Hex> cached; boolean cachedFords;
    /** perm: the hex is razed (cleared) when scored (MY07 villages); required: the side must score every hex to win. */
    public boolean remove, required; }
  /** "nobanner: SIDE KIND": eliminating these units gives no Victory Banner (MY07: the Mouri levies). */
  public final Set<String> noBanner = new HashSet<>();
  public final List<Objective> objectives = new ArrayList<>();
  /** Banners for eliminating a named leader (instead of leaderbanners). */
  public final Map<String, Integer> namedBanners = new LinkedHashMap<>();
  /** The first player is found by a roll: 5 dice each, most H&F symbols (re-roll ties). */
  public boolean rollFirst;
  /** "tentrush: SIDE n": once, when a turn ends with a unit of SIDE next to the enemy command tent, SIDE gains n H&F and
   *  the enemy loses n (a Lack of Honor roll for any it cannot pay) (MY11 Uedahara). */
  public Side tentRushSide; public int tentRush;
  /** tentrush options: "move" (also checked when a unit ends a move), "noroll" (no Lack of Honor roll for unpaid tokens; MY03). */
  public boolean tentRushMove, tentRushNoRoll;
  /** MY03: "honorloss: SIDE n" (n H&F per own unit or Leader eliminated), "cardloss: SIDE n" (a random Command card per n
   *  own units eliminated), "wintent: SIDE" (wins by a unit in the enemy command tent), "winwipe: SIDE" (wins when the enemy
   *  has no units left). */
  public final Map<Side, Integer> honorLoss = new EnumMap<>(Side.class), cardLoss = new EnumMap<>(Side.class);
  public Side winTent, winWipe;
  /** "reinforce: SIDE ORDER_1": at the end of each SIDE turn in which it played an Order One Unit card it may place a
   *  full-strength unit of a kind it started with on a free hex of its baseline (MY02). */
  public Side reinforceSide;
  /** "hillcommand: TERRAIN": a side with fewer units on that terrain than the enemy orders one unit fewer than its card
   *  says, at least 1 (MY01: Mt. Tennouzan). */
  public Terrain hillCommand;
  /** Named Leaders with scenario abilities (MY08, MY09): "leaderrule: NAME move2" (an attached samurai foot unit may move
   *  2 and not battle, or 1 and battle), "leaderrule: NAME inspire2" (up to 2 tokens, +1 die each, per close combat). */
  public final Map<String, Set<String>> leaderRules = new HashMap<>();
  /** "efficient: SIDE Leader_Name n" (MY07, MY09 Efficient Command): while the Leader is on the battlefield the side may
   *  order n more units from any section; they may move but not battle, and no card acts on them. */
  public Side efficientSide; public String efficientLeader; public int efficientN;
  /** "upkeep: SIDE Leader_Name row": at the start of each SIDE turn, 1 H&F while the Leader is on its own side of that row,
   *  the row included (MY09: Takeda Motoshige on the Takeda side of the Matauchigawa). */
  public Side upkeepSide; public String upkeepLeader; public int upkeepRow;
  /** "withdraw: Trigger_Leader Leader_Name hex…": at the end of any turn with the trigger Leader next to the named Leader,
   *  that Leader and the units that started on the hexes leave the battlefield, no banners (MY06: Maeda Toshiie). */
  public String withdrawTrigger, withdrawLeader; public final List<Hex> withdrawHexes = new ArrayList<>();
  public boolean leaderRule(Piece l, String r) { return l != null && l.name != null && leaderRules.getOrDefault(l.name, Collections.emptySet()).contains(r); }
  public static final class Reserve { public String group; public Side side; public int afterTurns = 1; public Set<Card> cards = EnumSet.noneOf(Card.class); }
  public final List<Reserve> reserves = new ArrayList<>();
  public Reserve reserve(String group) { for (Reserve r : reserves) if (r.group.equals(group)) return r; return null; }
  public final List<UnitDef> units = new ArrayList<>();
  public final List<LeaderDef> leaders = new ArrayList<>();
  /** Scenario rule switches, e.g. MARIAN_LEGIONS:BOTTOM, SACRED_BAND, FORDABLE_RIVERS. */
  public final Set<String> options = new TreeSet<>();
  public final List<String> specialRules = new ArrayList<>();
  /** The scenario's FAQ (core RuleTags.faqHtml): {author, date (may be empty), text}, from its #faq: lines. */
  public final List<String[]> faqs = new ArrayList<>();
  /** What still needs encoding by hand before the scenario plays as published (TODO lines, odd set-ups). */
  public final List<String> problems = new ArrayList<>();
  /** The scenario plays as published: no TODO left in its conversion, a set-up the rules engine accepts. */
  public boolean ready() { return problems.isEmpty(); }
  public final String source;

  private Scenario(String src) { source = src; }

  public static Scenario parse(String text) {
    Scenario s = new Scenario(text);
    for (String raw : text.split("\n")) {
      String line = raw.trim();
      if (line.startsWith("# TODO")) { s.problems.add(line.substring(7).trim()); continue; }
      if (line.regionMatches(true, 0, "#faq:", 0, 5)) {   // "#faq: author | date | text": a ruling on this scenario, shown after its special rules (a comment, so older modules skip it; as CCN UE)
        String[] p = line.substring(5).split("\\|", 3);
        if (p.length == 3) s.faqs.add(new String[] { p[0].trim(), p[1].trim(), p[2].trim() }); else s.faqs.add(new String[] { "", "", line.substring(5).trim() });
        continue;
      }
      if (line.isEmpty() || line.startsWith("#")) continue;
      int k = line.indexOf(':');
      if (k < 0) throw new IllegalArgumentException("Bad scenario line: " + line);
      String key = line.substring(0, k).trim().toLowerCase(Locale.ROOT), val = line.substring(k + 1).trim();
      String[] w = val.split("\\s+");
      switch (key) {
        case "name": s.name = val; break;
        case "date": s.date = val; break;
        case "code": s.code = val; break;
        case "collection": s.collection = val; break;
        case "campaign": s.campaign = val; break;
        case "designer": s.designer = val; break;
        case "official": s.official = !val.equalsIgnoreCase("no"); break;
        case "board": s.cols = Integer.parseInt(w[0]); s.rows = Integer.parseInt(w[1]); break;
        case "banners": if (w[0].equals("none")) { s.banners = 0; break; } { java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)").matcher(w[0]); if (m.find()) s.banners = Integer.parseInt(m.group(1)); else { s.banners = 6; s.problems.add("banners: " + val); } break; }
        case "side": {
          Side sd = Side.valueOf(w[0]);
          s.sideName.put(sd, w[1].replace('_', ' '));
          for (int i = 2; i < w.length; i++) {
            if (w[i].startsWith("cards=")) s.cards.put(sd, Integer.parseInt(w[i].substring(6)));
            else if (w[i].equals("first")) s.first = sd;
            else if (w[i].startsWith("commander=")) s.commander.put(sd, w[i].substring(10).replace('_', ' '));
            else if (w[i].startsWith("colour=")) s.colour.put(sd, w[i].substring(7));
            else if (w[i].startsWith("dragons=")) s.dragons.put(sd, Integer.parseInt(w[i].substring(8)));
            else if (w[i].startsWith("honor=")) s.honor.put(sd, Integer.parseInt(w[i].substring(6)));
            else if (w[i].startsWith("art=")) s.art.put(sd, w[i].substring(4));
          }
          break;
        }
        case "terrain": {
          Terrain t = Terrain.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) s.terrain.put(Board.parse(w[i]), t);
          break;
        }
        case "river": s.riverTiles.put(Board.parse(w[0]), new String[] { w[1], w.length > 2 ? w[2] : "0" }); break;
        case "tile": s.tiles.put(Board.parse(w[0]), new String[] { w[1], w.length > 2 ? w[2] : "0" }); break;
        case "rampart": s.ramparts.put(Board.parse(w[0]), new ArrayList<>(Arrays.asList(w).subList(1, w.length))); break;
        case "label": { int sp = val.indexOf(' '); s.labels.put(Board.parse(val.substring(0, sp)), val.substring(sp + 1).trim()); break; }
        case "unit": {
          UnitDef u = new UnitDef(); u.side = Side.valueOf(w[0]); u.kind = Kind.valueOf(w[1]); u.hex = w[2].equals("off") ? null : Board.parse(w[2]); u.blocks = u.kind.blocks;
          for (int i = 3; i < w.length; i++) {
            if (w[i].startsWith("art=")) u.art = w[i].substring(4);
            else if (w[i].startsWith("blocks=")) u.blocks = Integer.parseInt(w[i].substring(7));
            else if (w[i].startsWith("special=")) u.special = w[i].substring(8).replace('_', ' ');
            else if (w[i].startsWith("reserve=")) u.reserve = w[i].substring(8);
          }
          s.units.add(u);
          break;
        }
        case "leader": {
          // leader: TOP FOOT|MOUNTED|COMMANDER c,r [name=Takeda_Shingen] [art=...]
          LeaderDef l = new LeaderDef(); l.side = Side.valueOf(w[0]); l.kind = LeaderKind.valueOf(w[1]); l.hex = w[2].equals("off") ? null : Board.parse(w[2]);
          for (int i = 3; i < w.length; i++) { if (w[i].startsWith("art=")) l.art = w[i].substring(4); else if (w[i].startsWith("reserve=")) l.reserve = w[i].substring(8); else if (w[i].startsWith("name=")) l.name = w[i].substring(5).replace('_', ' '); }
          s.leaders.add(l);
          break;
        }
        case "option": s.options.addAll(Arrays.asList(w)); break;
        case "tent": s.tent.put(Side.valueOf(w[0]), Board.parse(w[1])); s.terrain.put(Board.parse(w[1]), Terrain.TENT); break;
        case "tentbanners": s.tentBanners = Integer.parseInt(w[0]); break;
        case "leaderbanners": s.leaderBanners = Integer.parseInt(w[0]); break;
        case "impassable": for (String x : w) s.impassable.add(Board.parse(x)); break;
        case "handgrow": s.handGrow.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "bannercards": s.bannerCards.put(Side.valueOf(w[0]), new int[] { Integer.parseInt(w[1]), Integer.parseInt(w[2]) }); break;
        case "losewith": s.loseWith.put(Side.valueOf(w[0]), val.substring(val.indexOf(' ') + 1).replace('_', ' ')); break;
        case "exit": { Exit x = new Exit(); x.side = Side.valueOf(w[0]); for (int i = 1; i < w.length; i++) { if (w[i].startsWith("banners=")) x.banners = Integer.parseInt(w[i].substring(8)); else for (String f : w[i].split(",")) x.flanks.add(Flank.valueOf(f)); } s.exits.add(x); break; }
        case "capture": { Capture c = new Capture(); c.side = Side.valueOf(w[0]); c.terrain = Terrain.valueOf(w[1]); if (w.length > 2) c.banners = Integer.parseInt(w[2]); s.captures.add(c); break; }
        case "reserve": { Reserve r = new Reserve(); r.group = w[0]; r.side = Side.valueOf(w[1]); for (int i = 2; i < w.length; i++) { if (w[i].startsWith("after=")) r.afterTurns = Integer.parseInt(w[i].substring(6)); else for (String c : w[i].split(",")) r.cards.add(Card.valueOf(c)); } s.reserves.add(r); break; }
        case "rule": s.specialRules.add(val); break;
        case "lock": for (int i = 1; i < w.length; i++) s.locks.put(Board.parse(w[i]), Card.valueOf(w[0])); break;
        case "objective": {
          Objective o = new Objective(); o.side = w[0].equals("BOTH") ? null : Side.valueOf(w[0]); o.mode = w[1];
          for (int i = 2; i < w.length; i++) {
            String ok = w[i].substring(0, w[i].indexOf('=')), v = w[i].substring(w[i].indexOf('=') + 1);
            switch (ok) {
              case "hexes": for (String x : v.split(";")) o.hexes.add(Board.parse(x)); break;
              case "zone": o.zoneSide = Side.valueOf(v); break;
              case "terrain": o.terrain = Terrain.valueOf(v); break;
              case "kind": o.kind = Types.Kind.valueOf(v); break;
              case "min": o.min = Integer.parseInt(v); break;
              case "from": o.from = Integer.parseInt(v); break;
              case "banners": o.banners = Integer.parseInt(v); break;
              case "remove": o.remove = v.equals("yes"); break;
              case "required": o.required = v.equals("yes"); break;
              default: throw new IllegalArgumentException("objective: " + w[i]);
            }
          }
          s.objectives.add(o); break;
        }
        case "namedbanners": s.namedBanners.put(val.substring(val.indexOf(' ') + 1).replace('_', ' '), Integer.parseInt(w[0])); break;
        case "first": if (w[0].equals("roll")) s.rollFirst = true; break;
        case "tentrush": s.tentRushSide = Side.valueOf(w[0]); s.tentRush = Integer.parseInt(w[1]); for (int i = 2; i < w.length; i++) { if (w[i].equals("move")) s.tentRushMove = true; if (w[i].equals("noroll")) s.tentRushNoRoll = true; } break;
        case "honorloss": s.honorLoss.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "cardloss": s.cardLoss.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "hillcommand": s.hillCommand = Terrain.valueOf(w[0]); break;
        case "reinforce": s.reinforceSide = Side.valueOf(w[0]); break;
        case "wintent": s.winTent = Side.valueOf(w[0]); break;
        case "winwipe": s.winWipe = Side.valueOf(w[0]); break;
        case "nobanner": s.noBanner.add(w[0] + ":" + w[1]); break;
        case "withdraw": s.withdrawTrigger = w[0].replace('_', ' '); s.withdrawLeader = w[1].replace('_', ' '); for (int i = 2; i < w.length; i++) s.withdrawHexes.add(Board.parse(w[i])); break;
        case "upkeep": s.upkeepSide = Side.valueOf(w[0]); s.upkeepLeader = w[1].replace('_', ' '); s.upkeepRow = Integer.parseInt(w[2]); break;
        case "efficient": s.efficientSide = Side.valueOf(w[0]); s.efficientLeader = w[1].replace('_', ' '); s.efficientN = Integer.parseInt(w[2]); break;
        case "leaderrule": s.leaderRules.computeIfAbsent(w[0].replace('_', ' '), x -> new HashSet<>()).add(w[1]); break;
        default: break;   // unknown keys are kept in the source only (forward compatible)
      }
    }
    for (Side sd : Side.values()) { s.cards.putIfAbsent(sd, 5); s.dragons.putIfAbsent(sd, 3); s.honor.putIfAbsent(sd, 5); s.sideName.putIfAbsent(sd, sd.name()); }
    Set<Hex> seen = new HashSet<>();
    for (UnitDef u : s.units) {
      if (u.hex == null) { if (u.reserve == null || s.reserve(u.reserve) == null) s.problems.add("unit off the battlefield without a reserve rule"); continue; }
      Terrain t = s.terrain.get(u.hex);
      if (t != null && t.impassable()) s.problems.add("unit on " + t + " at " + u.hex);
      if (!seen.add(u.hex)) s.problems.add("two units at " + u.hex);
    }
    return s;
  }

  public Board buildBoard() {
    Board b = new Board(cols, rows);
    for (Map.Entry<Hex, Terrain> e : terrain.entrySet()) b.setTerrain(e.getKey(), e.getValue());
    for (Map.Entry<Hex, String> e : labels.entrySet()) b.setLabel(e.getKey(), e.getValue());
    for (Hex h : impassable) b.block(h);
    if (option("SHALLOW_FORDS")) for (Map.Entry<Hex, Terrain> e : terrain.entrySet()) if (e.getValue() == Terrain.FORD) b.setTerrain(e.getKey(), Terrain.CLEAR);
    if (option("IMPASSABLE_HILLS")) for (Map.Entry<Hex, Terrain> e : terrain.entrySet()) if (e.getValue() == Terrain.HILL) b.block(e.getKey());
    for (Map.Entry<Hex, List<String>> e : ramparts.entrySet()) for (String d : e.getValue()) { Hex n = Board.step(e.getKey(), d); if (n != null) b.addRampart(e.getKey(), n); }
    return b;
  }
  public boolean option(String o) { return options.contains(o); }
}
