// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccue.engine.GameError;
import ccue.engine.Fair;
import ccsbue.engine.Board.*;
import ccsbue.engine.Decision.Kind;
import ccsbue.engine.Types.*;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.security.SecureRandom;
import java.util.*;
import java.util.function.Consumer;

/**
 * The rules engine for Commands & Colors: Samurai Battles. A game is fully determined by its scenario text plus the list of
 * encoded actions (each carrying its own recorded randomness), so saves, network play, logs and undo all reduce to replay.
 * Turn sequence (rule book 5): play a Command card, order units and leaders, move, battle, draw a new card.
 */
public final class Game {
  static {   // this module's values for the shared core (cc-ue-core v0.2.0)
    Fair.SERVICE_MODULE = "CCSBue";
    Fair.addKey(System.getProperty("ccsbue.diceKey"));
    Msg.english = m -> Text.EN.render(null, m);
  }
  /** The line of sight thread: null when from sees to, else the hexes in the way (Combat.losBlockers). */
  public Set<Board.Hex> losBlockers(Board.Hex from, Board.Hex to) { return Combat.losBlockers(this, from, to); }
  public enum Phase { CARD, ORDER, MOVE, COMBAT, MOVE2, END, OVER }

  public final Scenario scenario;
  public final Board board;
  final List<Piece> pieces = new ArrayList<>();
  final EnumMap<Side, List<Card>> hands = new EnumMap<>(Side.class);
  /** Units that may only be ordered with this card until they have been ordered once (scenario "lock:"). */
  final Map<Integer, Card> locked = new HashMap<>();
  /** Units that leave with the scenario's withdrawing Leader (scenario "withdraw:"). */
  final Set<Integer> withdrawing = new TreeSet<>();
  final List<Card> deck = new ArrayList<>(), discard = new ArrayList<>();
  final EnumMap<Side, Integer> banners = new EnumMap<>(Side.class);
  final EnumMap<Side, List<Msg>> bannerLog = new EnumMap<>(Side.class);
  /** The card each side played last (as it took effect), and the section a Leadership Any Section leader was in. */
  final EnumMap<Side, Card> lastPlayed = new EnumMap<>(Side.class);
  /** Dragon cards: hands, deck, discard; the card each side has brought into play this turn (one each per turn). */
  final EnumMap<Side, List<Dragon>> dragonHands = new EnumMap<>(Side.class);
  final List<Dragon> dragonDeck = new ArrayList<>(), dragonDiscard = new ArrayList<>();
  final EnumMap<Side, Dragon> dragonPlayed = new EnumMap<>(Side.class);
  /** Honor & Fortune: each side's reserve, the common pool, and the tokens sitting on played Dragon cards. */
  final EnumMap<Side, Integer> honor = new EnumMap<>(Side.class);
  int pool, onCards;
  public static final int TOKENS = 30;
  /** Effects in force for the rest of this turn (Dragon cards): e.g. PANIC:BOTTOM, BISHAMON:TOP, FIRE_ARROWS, WIND. */
  final Set<String> turnEffects = new TreeSet<>();
  /** Command tents removed (captured). */
  final Set<Side> tentGone = EnumSet.noneOf(Side.class);
  /** Solo card system (CDG Solo System or Power of Three; game options SOLO:CDG / SOLO:PO3), or null. */
  public Solo solo;
  /** Brave Messenger: extra orders in any section this turn. */
  int extraOrders;
  /** The order in which pieces were ordered this turn (Efficient Command takes its extra units from the last). */
  final List<Integer> orderSeq = new ArrayList<>();
  /** Catch-up (core InGameRules): the last turn as it ended, the current turn's scoring before its start-of-turn checks,
   *  a catch-up in progress, and the pieces it may not order again. */
  CatchUp.Turn lastTurn; CatchUp.Start startRec; boolean catchUp; final Set<Integer> catchUpLocked = new TreeSet<>();
  public boolean catchUpAvailable() { return CatchUp.available(this); }
  public boolean catchingUp() { return catchUp; }
  /** The side that may catch up now, or null. */
  public Side catchUpSide() { return catchUpAvailable() ? lastTurn.side : null; }
  /** End of turn: the step reached (0 draw, 1 discard Dragon, 2 Dragon or H&F, 3 done). */
  int endStep;
  /** Order One Unit: the two cards drawn to choose from. */
  final List<Card> drawChoice = new ArrayList<>();
  /** This turn's way for each piece that moved, hex by hex from where it stood (core standard "A move is drawn along a
   *  legal route", Mark 3 Dec 2026): the route the engine found as the move was made, then ground taken and retreats. */
  final Map<Integer, List<Hex>> routes = new HashMap<>();
  /** Ninja Thief: a discarded Dragon card brought into play this turn (its window may still come). */
  Dragon stolen;
  /** Sides that played First Strike this turn: they draw first at the end of the turn. */
  final List<Side> firstStrikeDraws = new ArrayList<>();
  final Deque<Proc> procs = new ArrayDeque<>();
  final List<Action> history = new ArrayList<>();
  final List<String> log = new ArrayList<>();       // English (tests, logs on disk)
  final List<Msg> logMsgs = new ArrayList<>();      // rendered by each client in its own language
  /** The history step that wrote each log line (-1: none) and the side whose action each step was (from CCN/CCA UE,
   *  for the log's bands): display only, never in a save. */
  final List<Integer> logStep = new ArrayList<>();
  final List<Side> stepActor = new ArrayList<>();
  final List<Integer> stepTurn = new ArrayList<>();   // the turn and phase each step was taken in (Reset: core standards "Back and Reset")
  final List<Phase> stepPhase = new ArrayList<>();
  /** For each log line: ' ' no randomness, 'S' from a secured roll or draw, 'U' from an unsecured one, 'R' a re-roll. */
  final List<Character> logMark = new ArrayList<>();
  public static final String SEEDED = "SEEDED";
  /**
   * New games only (0.0.8, the UE common-elements rule for attached Leaders): a unit and its attached Leader that were
   * both ordered separately move separately; without it (older games) the unit carried its Leader along.
   */
  public static final String LEADER_SPLIT = "LEADER_SPLIT";
  /**
   * New games only (0.0.8, found by the rules matrix): the field's cavalry maximum of 2 dice applies to ranged combat
   * too (rule book and Terrain Effects Chart: a cavalry unit on, or attacking a unit on, a field "battles" with at most
   * 2 dice); older games capped only close combat.
   */
  public static final String CAV_FIELD_RANGED = "CAV_FIELD_RANGED";
  /** Games from 0.0.15: the "at turn start" objectives (temp, majority) are evaluated on the set-up, so a side that
   *  occupies one there holds it from the start (core standard "The set-up shows the banners held at the start"; Mark,
   *  1 Dec 2026). Older games replay as they were played. */
  public static final String HELD_START = "HELD_START";
  /** Options every new game starts with: rules changes that must not alter games started before them. */
  /** End turn before the draw (core PlayFlow, v0.143.0): the turn's player presses End turn (draw) before the card is
   *  drawn, so a mistake can still be taken back. Games started before 0.0.58 go on without it. */
  public static final String END_CONFIRM = "END_CONFIRM";
  /** Games from 0.0.93: whether a reaction pause can be left out counts only what the asked player can see (their own
   *  hand, the discard pile, cards face up), never the copies in the opponent's hand, which would tell them where those
   *  are (core standard "Reactions: asked only when there is a real choice", v0.202.3). Older games replay as played. */
  public static final String REACT_SEEN = "REACT_SEEN";
  /** Games from 0.0.94: Levy Infantry Swarm (rule book p. 17): when 2 or more ordered Levy Irregular Infantry units are
   *  adjacent to the same enemy unit and close combat it, they may combine their attack and roll all their dice at once;
   *  the defender battles back against one of them, of its choice, and picks which one a First Strike or Ambush strikes
   *  (Richard Borg's rulings on commandsandcolors.net, LI unit page). Older games replay as played. */
  public static final String SWARM = "SWARM";
  /** Games from 0.0.94: every Battle Back is asked (rule book p.18: the defender "may battle back"; Mark, 31 Dec 2026:
   *  "Ability to decline battle back is an important tactical decision"): Battle Back (+1 die) when a Leader could
   *  inspire, Battle Back, or a red Decline (core row "Battle back or decline", v0.209.3). Older games replay as played. */
  public static final String BB_ASK = "BB_ASK";
  /** Games from 0.0.94: a combat phase with nothing left to battle ends by itself, as part of the last attack's own step
   *  (no Finish combat press, so Back never lands on an empty combat step); the turn still waits at End turn (END_CONFIRM).
   *  Mark, 31 Dec 2026; core standard "Combat ends by itself when it is over" (v0.210.2/3, v0.211.2). */
  public static final String COMBAT_ENDS = "COMBAT_ENDS";
  /** Games from 0.0.103: More… › Catch-up (core InGameRules, rulings as Napoleonics UE) may be used. Games begun before
   *  carry on without it. */
  public static final String CATCH_UP = "CATCH_UP";
  /** Games from 0.0.110: with a Leadership card, the unit in the Leader's own hex keeps its order while units linked
   *  through the Leader are ordered (core v0.250.0, item 5; the card orders "he and up to N linked units"). Older games
   *  replay as played. */
  public static final String LEADER_UNIT = "LEADER_UNIT";
  /** Games from 0.0.111: an Order One Unit card also draws one Dragon card at the end of the turn, as the card itself says
   *  ("In addition draw one Dragon card"; the rule book's card list leaves it out; Richard Borg, BoardGameGeek thread
   *  2651849: in addition to all other card draws and the Dragon card or Honor & Fortune). Mark, 2 Jan 2027. */
  public static final String OOU_DRAGON = "OOU_DRAGON";
  /** An Order One Unit card's Dragon card still to draw this end of turn. */
  boolean oouOwed;
  static final String[] NEW_GAMES = { SEEDED, LEADER_SPLIT, CAV_FIELD_RANGED, HELD_START, END_CONFIRM, REACT_SEEN, SWARM, BB_ASK, COMBAT_ENDS, CATCH_UP, LEADER_UNIT, OOU_DRAGON };
  final Map<String, String> chainHeads = new TreeMap<>();
  public final List<Roll> rolls = new ArrayList<>(); // dice shown to the UI, newest last
  public int turnRollStart, battleRollStart;
  /** Optional rules in force (travel with the START action). */
  final Set<String> options = new TreeSet<>();
  /** Turns each side has completed (scenario rules that start after a side's first turn). */
  final EnumMap<Side, Integer> sideTurns = new EnumMap<>(Side.class);
  /** Scenario objectives already scored (camps captured, extra cards drawn). */
  final Set<String> scored = new TreeSet<>();
  /** Temporary banners held from scenario objectives ("index:SIDE"). */
  final Map<String, Integer> objectiveHeld = new TreeMap<>();
  public int sideTurns(Side s) { return sideTurns.getOrDefault(s, 0); }

  Side active; int turn; Phase phase = Phase.CARD; Side winner; boolean draw;
  /** The card played, the card it acts as (Counter Attack), the side's Command when it was played. */
  Card played, effective; int command;
  Decision decision;
  int overrides;
  /** Leadership: the leader the card was issued to (0: none chosen yet; -1: the one-unit alternative). */
  int leadershipLeader;
  /** Shogun: the dice rolled, and those still to use (circle, triangle, square, flag). */
  int[] symbolsLeft; List<Face> cardDice = new ArrayList<>();
  /** The "order 1 unit of your choice" alternative is in force for this card. */
  boolean oneUnitChoice;
  /** Rolls made when the orders were given: an order can be taken back until anything more is rolled. */
  int rollsAtOrders;

  private Random rng;
  Action current;   // package: GameCopy will not copy mid-step
  private Consumer<String> logListener;

  /** Dice shown to the players: who rolled, why, the faces, and the result once known. */
  public static final class Roll implements java.io.Serializable {
    public final Side side; public final Msg title; public final List<Face> faces; public final int targetId; public Msg result;
    /** For results (cc-ue-core results-hooks): the faces that could score a hit on this roll, as the rules decided at the
     *  time (null for rolls that are not for hits); the hitting faces actually rolled (before sword ignores, armour or
     *  caps); the hits the game counted; the flags rolled. Recorded only: replay never reads them. */
    public Set<Face> hitFaces; public int hitsRolled = -1, hits = -1, flags = -1;
    Roll(Side s, Msg t, List<Face> f, int target) { side = s; title = t; faces = new ArrayList<>(f); targetId = target; }
    /** Marks this a roll for hits: the faces that could hit, and the hits the game counted. */
    Roll hitting(Set<Face> could, int counted, int flagsRolled) {
      hitFaces = could; hits = counted; flags = flagsRolled;
      int n = 0; for (Face f : faces) if (could.contains(f)) n++;
      hitsRolled = n; return this;
    }
    @Override public String toString() { return title + ": " + faces + (result == null ? "" : " — " + result); }
  }

  // ------------------------------------------------------------------ construction / replay

  public Game(Scenario s) { this(s, new SecureRandom()); }
  public Game(Scenario s, Random rng) {
    this.scenario = s; this.board = s.buildBoard(); this.rng = rng;
    for (Side sd : Side.values()) { hands.put(sd, new ArrayList<>()); dragonHands.put(sd, new ArrayList<>()); banners.put(sd, 0); bannerLog.put(sd, new ArrayList<>()); bannerInfo.put(sd, new ArrayList<>()); honor.put(sd, 0); }
    int id = 1;
    for (Scenario.UnitDef u : s.units) {
      Piece p = new Piece(id++, u.side, u.kind, null, null, u.art, u.hex);
      p.blocks = u.blocks; p.startBlocks = u.blocks;   // a scenario may field a unit above or below the normal strength
      p.special = u.special; p.reserve = u.reserve;
      pieces.add(p);
    }
    for (Piece p : pieces) { Card lc = s.locks.get(p.hex); if (lc != null && !p.isLeader()) locked.put(p.id, lc); }
    for (Piece p : pieces) if (!p.isLeader() && s.withdrawHexes.contains(p.hex)) withdrawing.add(p.id);
    for (Scenario.LeaderDef l : s.leaders) { Piece p = new Piece(id++, l.side, null, l.kind, l.name, l.art, l.hex); p.reserve = l.reserve; pieces.add(p); }
    for (Card c : Card.values()) for (int i = 0; i < c.count; i++) deck.add(c);
    for (Dragon c : Dragon.values()) for (int i = 0; i < c.count; i++) if (!(c == Dragon.NINJA_ASSASSIN && s.option("NO_NINJA_ASSASSIN"))) dragonDeck.add(c);
    pool = TOKENS;
  }

  /** Deals the opening hands. Recorded as the first history entry. */
  public void start() { start(Collections.emptySet()); }
  public void start(Set<String> opts) { apply(startAction(opts)); }
  public static Action startAction(Set<String> opts) {
    Set<String> o = new TreeSet<>(opts); o.addAll(Arrays.asList(NEW_GAMES));
    List<String> a = new ArrayList<>(); a.add("START"); a.addAll(o);
    return new Action(Action.Type.CONCEDE, a.toArray(new String[0]));
  }
  public boolean option(String o) { return options.contains(o) || scenario.option(o); }
  public Set<String> options() { return Collections.unmodifiableSet(options); }
  public String diceGame() { for (String o : options) if (o.startsWith("DICE:")) return o.substring(5); return null; }
  /** Set while applying a service action whose number skipped some (numbers used by undone actions): shown as a re-roll. */
  transient boolean serviceReroll;
  public int nextServiceSeq() { return lastServiceN() + 1; }
  /** The highest dice-service number in the history (numbers used by undone actions are skipped, never reused). */
  public int lastServiceN() { int n = 0; for (Action a : history) n = Math.max(n, a.serviceN()); return n; }

  // ------------------------------------------------------------------ hidden hands (HiddenHands; as CCA UE, CCN UE and Neptune UE)
  /** Hidden hands (option HiddenHands.OPTION with service dice), or null. */
  HiddenHands hh;
  /** The hidden-hands view a replay into this game starts with (restore, replayHidden). */
  transient HiddenHands hhBefore;
  /** Hidden hands are in use: Command cards nobody has shown are held as stand-ins (HiddenHands). */
  public boolean hiddenHands() { return hh != null; }
  /** Hidden hands cover the Dragon cards too (a game started with HiddenHands.DRAGONS). */
  public boolean hiddenDragons() { return hh != null && hh.dragons != null; }
  /** Hidden hands: this computer's own cards (k to {card, salt}, or null) and its side, so its own hand shows the cards
   *  they are; omniscient once the game's cards are published. */
  public void hiddenView(java.util.function.IntFunction<String[]> opener, Side viewer, boolean omniscient) { hiddenView(opener, null, viewer, omniscient); }
  /** The same with the Dragon cards' opener too (games started with HiddenHands.DRAGONS). */
  public void hiddenView(java.util.function.IntFunction<String[]> opener, java.util.function.IntFunction<String[]> dragonOpener, Side viewer, boolean omniscient) {
    HiddenHands v = new HiddenHands("", "", true); v.opener = opener; v.dragonOpener = dragonOpener; v.viewer = viewer; v.omniscient = omniscient; hhBefore = v;
    if (hh != null) hh.keep(v);
  }
  /** Hidden hands, pile by pile ('H' the Command cards, 'D' the Dragon cards of a game started with HiddenHands.DRAGONS):
   *  what a computer's part in them needs to know of each pile, with no card type in it. */
  public List<Character> hiddenPiles() { List<Character> l = new ArrayList<>(); if (hh != null) { l.add('H'); if (hh.dragons != null) l.add('D'); } return l; }
  public String hiddenGame(char pile) { return hh == null ? null : pile == 'D' ? (hh.dragons == null ? null : hh.dragons.gameId) : hh.gameId; }
  public List<ccue.engine.Hands.Slot> hiddenHeld(char pile, Side s) { return pile != 'D' ? hiddenHeld(s) : hh == null || hh.dragons == null ? Collections.emptyList() : hh.dragons.held(s); }
  public ccue.engine.Hands.Slot hiddenSlot(char pile, int k) { return pile != 'D' ? hiddenSlot(k) : hh == null || hh.dragons == null ? null : hh.dragons.slots.get(k); }
  public Side hiddenOwner(char pile, int k) { return pile != 'D' ? hiddenOwner(k) : hh == null || hh.dragons == null ? null : hh.dragons.owner.get(k); }
  public boolean hiddenWasShown(char pile, int k) { return pile != 'D' ? hiddenWasShown(k) : hh != null && hh.dragons != null && (hh.dragonsPublished || hh.dragons.shown.containsKey(k)); }
  public int hiddenLastDeal(char pile) { return pile != 'D' ? hiddenLastDeal() : hh == null || hh.dragons == null ? 0 : hh.dragons.lastDeal; }
  public Map<Integer, String[]> hiddenShown(char pile) { return pile != 'D' ? hiddenShown() : hh == null || hh.dragons == null ? Collections.emptyMap() : Collections.unmodifiableMap(hh.dragons.shown); }
  public boolean hiddenPublished(char pile) { return pile != 'D' ? hiddenPublished() : hh != null && hh.dragons != null && hh.dragonsPublished; }
  /** The table note that publishes a pile's cards ("HANDS", "HANDSD"). */
  public static String hiddenPublishNote(char pile) { return pile == 'D' ? HiddenHands.PUBLISH_D : HiddenHands.PUBLISH; }
  private boolean hasHiddenDragon(Side s) { for (Dragon x : dragonHands.get(s)) if (x.isHidden()) return true; return false; }
  /** Hidden hands: a Dragon stand-in is turned into the card it is wherever it lies. */
  void swapDragon(Dragon ph, Dragon d) {
    for (Side sd : Side.values()) Collections.replaceAll(dragonHands.get(sd), ph, d);
    Collections.replaceAll(dragonDiscard, ph, d);
  }
  /** Whether side s may hold Dragon card d as every computer sees it: in hand, or (hidden Dragon cards) among its hidden
   *  cards while not every copy has been seen. */
  boolean mayHoldDragon(Side s, Dragon d) {
    List<Dragon> h = dragonHands.get(s);
    if (h.contains(d)) return true;
    if (hh == null || hh.dragons == null || d.isHidden() || (d == Dragon.NINJA_ASSASSIN && option("NO_NINJA_ASSASSIN"))) return false;
    boolean hidden = false; for (Dragon x : h) if (x.isHidden()) { hidden = true; break; }
    if (!hidden) return false;
    int seen = Collections.frequency(dragonDiscard, d);
    for (Dragon x : dragonPlayed.values()) if (x == d) seen++;
    for (Side sd : Side.values()) seen += Collections.frequency(dragonHands.get(sd), d);
    return seen < d.count;
  }
  /** The Dragon cards side s may hold as every computer sees it (each kind once): its shown cards, and with a hidden card
   *  every kind not all of whose copies are seen. */
  List<Dragon> dragonsMayHold(Side s) {
    List<Dragon> l = new ArrayList<>();
    for (Dragon x : dragonHands.get(s)) if (!x.isHidden() && !l.contains(x)) l.add(x);
    for (Dragon x : Dragon.values()) if (!x.isHidden() && !l.contains(x) && mayHoldDragon(s, x)) l.add(x);
    return l;
  }
  public List<ccue.engine.Hands.Slot> hiddenHeld(Side s) { return hh == null ? Collections.emptyList() : hh.held(s); }
  public ccue.engine.Hands.Slot hiddenSlot(int k) { return hh == null ? null : hh.slots.get(k); }
  public Side hiddenOwner(int k) { return hh == null ? null : hh.owner.get(k); }
  /** Hidden hands: whether the deals are signed with their place in the game (every CCSB game with hidden hands). */
  public boolean hiddenProof() { return hh != null && hh.proof; }
  public String hiddenPlace() { return hh == null ? ccue.engine.Hands.OPENING : hh.place; }
  /** Whether the game has shown card k (played, discarded), or published every card. */
  public boolean hiddenWasShown(int k) { return hh != null && (hh.published || hh.shown.containsKey(k)); }
  public int hiddenLastDeal() { return hh == null ? 0 : hh.lastDeal; }
  /** Hidden hands: the deals asked for so far that this game never used (a turn taken back, or a card asked for early). */
  public int hiddenUnused() { return hh == null ? 0 : hh.unused(); }
  public int hiddenK(Card standIn) { return hh == null ? -1 : hh.kOf(standIn); }
  public Map<Integer, String[]> hiddenShown() { return hh == null ? Collections.emptyMap() : hh.shownCards(); }
  public String hiddenGame() { return hh == null ? null : hh.gameId; }
  public String hiddenModule() { return hh == null ? null : hh.module; }
  public static String hiddenSeat(Side s) { return HiddenHands.seat(s); }
  /** Hidden hands: the card a stand-in is, as this computer knows it (its own cards), else the card as given. */
  public Card seen(Card c) { return hh == null ? c : hh.seen(c); }
  /** Side s holds card c: in its hand, or (the side in play) among Order One Unit's two cards drawn to choose from. */
  boolean holds(Side s, Card c) { return hands.get(s).contains(c) || s == active && drawChoice.contains(c); }
  /** Whether side s may hold card c as every computer sees it: in hand, or (hidden hands) among its hidden cards while
   *  not every copy has been seen. The rules ask on this, never on a hidden card itself. */
  boolean mayHold(Side s, Card c) {
    if (solo != null) return solo.mayPlayOutOfTurn(this, s, c);   // CDG: only face up on the display
    List<Card> h = hands.get(s);
    if (h.contains(c)) return true;
    if (hh == null) return false;
    boolean hidden = false; for (Card x : h) if (x.isHidden()) { hidden = true; break; }
    if (!hidden) return false;
    int seen = Collections.frequency(discard, c) + (played == c ? 1 : 0) + Collections.frequency(drawChoice, c);
    for (Side sd : Side.values()) seen += Collections.frequency(hands.get(sd), c);
    return seen < c.count;
  }
  /** Hidden hands: a stand-in is turned into the card it is wherever it lies (every computer, as the action reveals it). */
  void swapCard(Card ph, Card c) {
    for (Side sd : Side.values()) Collections.replaceAll(hands.get(sd), ph, c);
    Collections.replaceAll(drawChoice, ph, c);
    if (decision != null) Collections.replaceAll(decision.cards, ph, c);
  }
  /** Replays a history with hidden hands seen by this computer (opener: its own cards, or every card once published). */
  public static Game replayHidden(Scenario s, List<String> encoded, java.util.function.IntFunction<String[]> opener, Side viewer, boolean omniscient) { return replayHidden(s, encoded, opener, null, viewer, omniscient); }
  /** The same, with the Dragon cards' opener (games started with HiddenHands.DRAGONS). */
  public static Game replayHidden(Scenario s, List<String> encoded, java.util.function.IntFunction<String[]> opener, java.util.function.IntFunction<String[]> dragonOpener, Side viewer, boolean omniscient) {
    HiddenHands v = new HiddenHands("", "", true); v.opener = opener; v.dragonOpener = dragonOpener; v.viewer = viewer; v.omniscient = omniscient;
    return replay(s, encoded, new SecureRandom(), v);
  }
  /** Hidden hands: the game's cards have been published into it (the game is over). */
  public boolean hiddenPublished() { return hh != null && hh.published; }

  /** This game's own dice from now on: a game rebuilt from its record (Game.replay, opening a save or log, Back, Reset, a
   *  state arriving) rolls with replay's fixed Random(0), so every later roll made here followed one fixed sequence
   *  (Medieval found it, 2 Jan 2027). A live game calls this once rebuilt; copies and trials keep the fixed dice. */
  public Game liveDice() { rng = new SecureRandom(); return this; }
  public static Game replay(Scenario s, List<String> encoded) {
    java.util.function.IntFunction<String[]> pub = HiddenHands.publishedIn(encoded);   // hidden hands, published: every card shown
    if (pub == null) return replay(s, encoded, new Random(0), null);
    HiddenHands v = new HiddenHands("", "", true); v.opener = pub; v.dragonOpener = HiddenHands.publishedDragonsIn(encoded); v.omniscient = true;
    return replay(s, encoded, new Random(0), v);
  }
  /** This game replayed in full; with hidden hands as this computer sees it (its own cards known, as hiddenView set them),
   *  so a trial of this player's move plays their real cards (the Napoleonics bot test of 31 Dec 2026: a replay without
   *  the view treats the player's own cards as unknown). */
  public Game again() { return again(encodedHistory()); }
  /** This game, seen as again() sees it, with this player's action tried on it: with hidden hands the player's own
   *  cards it names are turned up first, as when it is made for real. Throws as apply would (a HiddenHands.NeedDeal when
   *  the action needs a card from the service: legal, and dealt when it is made). */
  public Game trial(Action a) {
    Game c = again(); Action t = Action.decode(a.encode());
    if (c.hh == null) { c.applyRecorded(t); return c; }
    HiddenHands.prepare(c, t);
    for (int i = 0; ; i++) try { c.applyRecorded(t); return c; } catch (HiddenHands.NeedReveal n) { if (i > 3 || !HiddenHands.revealOwn(c, t, n)) throw n; }
  }
  /** The first steps of this game's history replayed, seen as again() sees them. */
  public Game again(List<String> encoded) {
    return hh == null ? replay(scenario, encoded) : replay(scenario, encoded, new java.security.SecureRandom(), hh);
  }
  static Game replay(Scenario s, List<String> encoded, Random rng, HiddenHands view) {
    Game g = new Game(s, rng); g.hhBefore = view;
    for (String e : encoded) g.applyRecorded(Action.decode(e));
    return g;
  }
  /** The first history step, encoded ("" before the opening deal): tells one game from another (PromptAttention's count). */
  public String firstStep() { return history.isEmpty() ? "" : history.get(0).encode(); }
  public List<String> encodedHistory() { List<String> l = new ArrayList<>(); for (Action a : history) l.add(a.encode()); return l; }
  public void setLogListener(Consumer<String> l) { logListener = l; }

  // ------------------------------------------------------------------ public queries

  /** The history step that wrote log line i, or -1 (from CCN/CCA UE). */
  public int logStep(int i) { return i < logStep.size() ? logStep.get(i) : -1; }
  /** The side whose action a history step was, or null. */
  public int stepTurn(int step) { return step >= 0 && step < stepTurn.size() ? stepTurn.get(step) : -1; }
  public Phase stepPhase(int step) { return step >= 0 && step < stepPhase.size() ? stepPhase.get(step) : null; }
  /** Did step i roll dice or draw cards? */
  public boolean stepRevealed(int i) { return i >= 0 && i < history.size() && (!history.get(i).rolls.isEmpty() || history.get(i).seed != null || history.get(i).hiddenParts()); }
  /** A history step's index as the battle log and the Dice record show it ("t4.57": turn 4, step 57; core standards "Dice record"), or null. */
  public String stepIndex(int step) { return step < 0 || step >= stepTurn.size() ? null : "t" + stepTurn.get(step) + "." + step; }
  /** The online dice's roll number of a history step, or 0 (not rolled online). */
  public int serviceNAt(int step) { if (step < 0 || step >= history.size()) return 0; Action a = history.get(step); return a.prov == 'S' ? a.serviceN() : 0; }
  /** How a history step's dice or draw were secured: ' ' none rolled or drawn, 'S' secured (online or both players), 'L' not secured. */
  public char randomAt(int step) { if (!stepRevealed(step)) return ' '; return history.get(step).secured() ? 'S' : 'L'; }
  public Side stepActor(int step) { return step >= 0 && step < stepActor.size() ? stepActor.get(step) : null; }
  Side actorOf(Action a) {
    if (a.type == Action.Type.OVERRIDE && !a.args.isEmpty()) { try { return Side.valueOf(a.args.get(0)); } catch (RuntimeException e) { } }
    return decision != null ? decision.side : null;
  }
  public Decision decision() {
    if (hh != null && hh.dragons != null && decision != null && hh.viewer != null && hh.viewer == decision.side && hasHiddenDragon(decision.side)) {
      // hidden Dragon cards: the question offers every kind the hand may hold (public); this computer's player is offered
      // only the cards in their own hand as it is
      List<Dragon> mine = hh.dragons.seen(dragonHands.get(decision.side));
      Decision d = decision.copyWithCards(hh.seen(decision.cards));
      boolean plays = d.kind == Kind.DRAGON || d.kind == Kind.DRAGON_DISCARD || d.kind == Kind.PREROLL || d.kind == Kind.RESPOND || d.kind == Kind.MOVE;   // (not Ninja Thief's choice from the discards)
      if (plays) d.options.removeIf(o -> { Dragon x = HiddenHands.dragonNamed(o); return x != null && !mine.contains(x); });
      if (d.kind == Kind.RESPOND && !hh.seen(hands.get(decision.side)).contains(Card.FIRST_STRIKE)) d.options.remove("FIRST_STRIKE");
      if (d.kind == Kind.PLAY_CARD && d.side != null) {
        boolean other = false; for (Card c : d.cards) if (!c.isHidden() && c != Card.FIRST_STRIKE) other = true;
        if (other) d.cards.removeIf(c -> c == Card.FIRST_STRIKE);
      }
      return d;
    }
    if (hh != null && decision != null && decision.kind == Kind.RESPOND && hh.viewer == decision.side && hh.viewer != null) {   // hidden hands: a reply only with the card in the seen hand
      Decision d = decision.copyWithCards(decision.cards);
      if (!hh.seen(hands.get(decision.side)).contains(Card.FIRST_STRIKE)) d.options.remove("FIRST_STRIKE");
      return d;
    }
    if (hh == null || decision == null || hh.seen(decision.cards) == decision.cards) return decision;
    Decision d = decision.copyWithCards(hh.seen(decision.cards));   // hidden hands: this computer's own cards as they are
    if (d.kind == Kind.PLAY_CARD && d.side != null) {   // First Strike is offered only when the seen hand has nothing else
      boolean other = false; for (Card c : d.cards) if (!c.isHidden() && c != Card.FIRST_STRIKE) other = true;
      if (other) d.cards.removeIf(c -> c == Card.FIRST_STRIKE);
    }
    return d;
  }
  public Side active() { return active != null ? active : scenario.first; }
  public int turn() { return turn; }
  /** Confirmed rolls (a game option, as CCN UE's Ready and Medieval's CONFIRM_ROLLS): the side about to roll presses Roll
   *  for every roll, and the other side sees each roll coming (defends or answers a Close Combat, sees a Ranged Combat, a
   *  Battle Back or a First Strike) before the dice fall. */
  public static final String CONFIRM_ROLLS = "CONFIRM_ROLLS";
  public boolean confirmRolls() { return options.contains(CONFIRM_ROLLS); }
  public Phase phase() { return phase; }
  public Side winner() { return winner; }
  public boolean isDraw() { return draw; }
  public Card played() { return played; }
  public Card effectiveCard() { return effective; }
  public int command(Side s) { return solo != null ? solo.level.get(s) : hands.get(s).size(); }
  public List<Card> hand(Side s) { return Collections.unmodifiableList(hh == null ? hands.get(s) : hh.seen(hands.get(s))); }   // (hidden hands: this computer's own cards as they are)
  public int deckSize() { return deck.size(); }
  public int discardSize() { return discard.size(); }
  public List<Card> discardPile() { return Collections.unmodifiableList(discard); }
  public int banners(Side s) { return banners.get(s); }
  /** Why the game ended (results; cc-ue-core shared words): banners, objective, sudden-death, surrender, concession,
   *  draw; null while it goes on. Recorded only: replay never reads it. */
  String endReason;
  /** Set while a scenario objective is giving banners, so a win it causes is recorded as "objective". */
  boolean objectiveBanner;
  public String endReason() { return endReason; }
  /** The temporary objective banners held now (they are not in the banner log). */
  /**
   * An ordered piece of the active side with no legal action left this turn, given the board as it is now (core
   * UnitStates "done goes grey at once"; Mark, 29 Dec 2026): it may not move now, and a unit has no target to battle.
   * The board lights it again as soon as it has one (a unit moved out of its line of sight).
   */
  public boolean isSpent(Piece p) {
    if (p.gone || p.hex == null || p.side != active || !(p.ordered || p.detached)) return false;
    if (phase != Phase.MOVE && phase != Phase.MOVE2 && phase != Phase.COMBAT) return false;
    Decision d = decision();
    if (phase != Phase.COMBAT && d != null && d.kind == Decision.Kind.MOVE && d.pieces.contains(p.id)) return false;   // may still move
    if (p.isLeader() || phase == Phase.MOVE2) return true;
    if (phase == Phase.COMBAT && d != null && d.kind == Decision.Kind.COMBAT) return !d.pieces.contains(p.id);
    return Combat.targets(this, p).isEmpty();
  }
  /** The temporary objective banners held now, by objective: {objective index, banners}. */
  public List<int[]> heldObjectives(Side s) { List<int[]> r = new ArrayList<>(); for (Map.Entry<String, Integer> e : objectiveHeld.entrySet()) if (e.getKey().endsWith(":" + s) && e.getValue() > 0) r.add(new int[] { Integer.parseInt(e.getKey().substring(0, e.getKey().indexOf(':'))), e.getValue() }); return r; }
  /** The objectives a side may score on the map that the side bar shows as icons (core ObjectiveIcons, v0.139.0): their
   *  indexes, in scenario order (held each turn: temp, majority; or scored once per hex: perm). */
  public List<Integer> mapObjectives(Side s) {
    List<Integer> r = new ArrayList<>();
    for (int i = 0; i < scenario.objectives.size(); i++) { Scenario.Objective o = scenario.objectives.get(i);
      if ((o.side == null || o.side == s) && ("temp".equals(o.mode) || "majority".equals(o.mode) || "perm".equals(o.mode)) && !Objectives.zone(this, o).isEmpty()) r.add(i); }
    return r;
  }
  /** An objective's hexes. */
  public List<Hex> objectiveHexes(int i) { return new ArrayList<>(Objectives.zone(this, scenario.objectives.get(i))); }
  /** May the side score this objective yet (its from= turn reached)? */
  public boolean objectiveLive(int i, Side s) { return sideTurns.getOrDefault(s, 0) + 1 >= scenario.objectives.get(i).from; }
  /** The banners an objective gives the side now: held (temp, majority), or for perm those its units stand on that are
   *  still to score. */
  public int objectiveNow(int i, Side s) {
    Scenario.Objective o = scenario.objectives.get(i);
    if (!"perm".equals(o.mode)) return Objectives.held(this, i, s);
    int n = 0;
    for (Hex h : Objectives.zone(this, o)) { Piece u = unitAt(h); if (u != null && u.side == s && (o.kind == null || u.kind == o.kind) && !scored.contains("obj" + i + ":" + h)) n += o.banners; }
    return n;
  }
  public int heldObjectiveBanners(Side s) { int n = 0; for (Map.Entry<String, Integer> e : objectiveHeld.entrySet()) if (e.getKey().endsWith(":" + s)) n += e.getValue(); return n; }
  public List<Roll> rolls() { return Collections.unmodifiableList(rolls); }
  public List<Msg> bannerLog(Side s) { return Collections.unmodifiableList(bannerLog.get(s)); }
  public int bannersNeeded() { return scenario.banners; }
  /** The banners side s needs (the same for both sides in CCSB; CCA's per-side form). */
  public int bannersNeeded(Side s) { return scenario.banners; }
  /** { turn won, strength of the unit eliminated (0: none) } for each banner of bannerLog(s), in the same order. */
  public List<int[]> bannerInfo(Side s) { return Collections.unmodifiableList(bannerInfo.get(s)); }
  final EnumMap<Side, List<int[]>> bannerInfo = new EnumMap<>(Side.class);
  /** The strength a unit had before the hits that eliminated it (for the banner track). */
  final Map<Integer, Integer> strengthBeforeLoss = new HashMap<>();
  /** A unit's blocks just before the loss that eliminated it (-1 if not eliminated by a loss): display only. */
  public int strengthBeforeLoss(int id) { return strengthBeforeLoss.getOrDefault(id, -1); }
  void noteBanner(Side s, Msg why) {
    int str = 0;
    if (why != null && why.args.length > 0 && why.args[0] instanceof Msg.P && "banner.piece".equals(why.key)) { Piece p = piece(((Msg.P) why.args[0]).id); str = p.isLeader() ? 0 : strengthBeforeLoss.getOrDefault(p.id, 1); }
    bannerInfo.get(s).add(new int[] { turn, str });
  }
  /** Table notes (core TableNotes): a player reports he has finished, or takes a seat (hot seat). They change nothing
   *  in the game. */
  private void note(Action a) {
    need(a.args.size() >= 3 && turn > 0, "err.notLegalNow");
    Side s = Side.valueOf(a.arg(1));
    switch (a.arg(0)) {
      case HiddenHands.PUBLISH:   // hidden hands: the game over, every card published (either computer may record it)
        need(hh != null && phase == Phase.OVER, "err.notLegalNow");
        if (!hh.published) { hh.publish(this, a.arg(2)); log("log.handsPublished"); }
        break;
      case HiddenHands.PUBLISH_D:   // the Dragon cards, published the same way (after the Command cards)
        need(hh != null && hh.dragons != null && phase == Phase.OVER, "err.notLegalNow");
        hh.publishDragons(this, a.arg(2));
        break;
      case "READY": need(a.arg(2).length() == 1 && "O".contains(a.arg(2)), "err.notLegalNow"); log("log.seatReady", s, Msg.k("seat.pos." + a.arg(2))); break;
      case "SEAT": need(a.args.size() == 5 && a.arg(4).length() == 1 && "O".contains(a.arg(4)), "err.notLegalNow");
        log(a.arg(3).equals(a.arg(4)) ? "log.seatBack" : "log.seatTaken", s, a.arg(2), Msg.k("seat.pos." + a.arg(4))); break;
      default: throw err("err.notLegalNow");
    }
  }
  /** CCA's Epic Overall Commander visit: never in CCSB. */
  public boolean visitedThisTurn(Side s) { return false; }
  /** Hot seats taken (from the notes): player -> position, per side (a player back in his own seat is not listed). */
  public Map<String, String> hotSeats() {
    Map<String, String> m = new LinkedHashMap<>();
    for (Action a : history) if (a.type == Action.Type.NOTE && a.args.size() == 5 && "SEAT".equals(a.arg(0))) {
      String key = a.arg(1) + "|" + a.arg(2);
      if (a.arg(3).equals(a.arg(4))) m.remove(key); else m.put(key, a.arg(4));
    }
    return m;
  }
  /** The battle being fought now (the innermost), as { attacker id, defender id (0 until it is known), target hex }, or
   *  null. For the board's outlines only (standards, "Unit states as outlines"). */
  public Object[] battleNow() {
    for (Proc p : procs) if (p instanceof Combat.Battle) { Combat.Battle b = (Combat.Battle) p; return new Object[] { b.att, b.defId, b.target }; }
    return null;
  }
  // ---- Manual (as CCA UE #32 and CCN UE #282): a side plays by hand, every change a logged override
  /** Manual is offered (the interface shows its menus and the chooser's Play in Manual). */
  public static final boolean MANUAL = true;
  /** The sides playing in Manual, and those of them Supervised (the rules monitor reports). */
  final EnumSet<Side> manual = EnumSet.noneOf(Side.class), supervised = EnumSet.noneOf(Side.class);
  public boolean manual(Side s) { return s != null && manual.contains(s); }
  /** Is any side in Manual (the computer does not play then)? */
  public boolean anyManual() { return !manual.isEmpty(); }
  public boolean supervised(Side s) { return s != null && supervised.contains(s); }
  /** When each side went into Manual (the action count). */
  final Map<Side, Integer> manualFrom = new EnumMap<>(Side.class);
  /** The spans of actions played with an army in Manual, [first, last] (1-based), for the log and the results. */
  final List<int[]> manualSpans = new ArrayList<>();
  public List<int[]> manualSpans() { List<int[]> l = new ArrayList<>(); for (int[] x : manualSpans) l.add(x.clone()); if (!manual.isEmpty()) { int f = Integer.MAX_VALUE; for (int v : manualFrom.values()) f = Math.min(f, v); l.add(new int[] { f, history.size() }); } return l; }
  /** Back to the rules: what must be put right first (empty when the position is sound): one unit and one leader a
   *  hex, blocks within strength. (CCA also counts the hand; in CCSB the hand's size changes in play, so it is not checked.) */
  public List<Msg> returnCheck(Side s) {
    List<Msg> l = new ArrayList<>(); Map<Hex, Integer> units = new HashMap<>(), leaders = new HashMap<>();
    for (Piece p : pieces) {
      if (p.gone || p.hex == null) continue;
      (p.isLeader() ? leaders : units).merge(p.hex, 1, Integer::sum);
      if (!p.isLeader() && (p.blocks < 1 || p.blocks > Math.max(p.kind.blocks, p.startBlocks))) l.add(Msg.of("check.blocks", Msg.p(p), p.blocks));
    }
    for (Map.Entry<Hex, Integer> e : units.entrySet()) if (e.getValue() > 1) l.add(Msg.of("check.stackUnits", e.getKey()));
    for (Map.Entry<Hex, Integer> e : leaders.entrySet()) if (e.getValue() > 1) l.add(Msg.of("check.stackLeaders", e.getKey()));
    return l;
  }
  /** Play resumes at the start of a side's turn: the card in play goes back to its hand, the turn begins again (its
   *  start-of-turn steps are not repeated). */
  void resumeTurn(Side s) {
    if (played != null && !hands.get(active).contains(played) && !discard.contains(played)) hands.get(active).add(played);
    procs.clear(); active = s; cardPending = false; lastTurn = null; catchUp = false; catchUpLocked.clear();
    for (Piece p : pieces) p.resetTurn();
    phase = Phase.CARD; played = effective = null; leadershipLeader = 0; symbolsLeft = null; cardDice.clear(); oneUnitChoice = false;
    dragonPlayed.clear(); turnEffects.clear(); extraOrders = 0; orderSeq.clear(); endStep = 0; oouOwed = false; drawChoice.clear(); stolen = null; routes.clear();
    log("log.resumeTurn", s);
    cardDecision();
  }
  /** The dice the rules give a attacking d now (Manual's combat by hand). */
  public int diceByRules(Piece a, Piece d) { return d == null || d.hex == null ? 0 : previewDice(a, d.hex); }
  public List<String> log() { return Collections.unmodifiableList(log); }
  public List<Msg> logMsgs() { return Collections.unmodifiableList(logMsgs); }
  /** Actions with randomness: {secured, not secured}. */
  public int[] randomCounts() { int s = 0, u = 0; for (Action a : history) if (a.seed != null || !a.rolls.isEmpty()) { if (a.secured()) s++; else u++; } return new int[] { s, u }; }
  public int overrideCount() { return overrides; }
  public String sideName(Side s) { return scenario.sideName.get(s); }
  public List<Piece> pieces() { return Collections.unmodifiableList(pieces); }
  /** Save scenario may be used (core standards scenario.save): the game is not over and no Command card has been played. */
  public boolean beforeFirstCard() {
    if (phase() == Phase.OVER) return false;
    for (Action a : history) if (a.type == Action.Type.PLAY_CARD) return false;
    return true;
  }
  public Piece piece(int id) { for (Piece p : pieces) if (p.id == id) return p; throw new IllegalArgumentException("No piece " + id); }
  /** The units a movement Dragon card (Katchu Keiba Victor, Spirit of Haya-Ji) may be played on now. */
  public List<Piece> dragonMoveTargets(Dragon x) { return Dragons.movementTargets(this, x); }
  public int historySize() { return history.size(); }
  public List<Face> cardDice() { return Collections.unmodifiableList(cardDice); }
  public int honor(Side s) { return honor.get(s); }
  public int pool() { return pool; }
  public int tokensOnCards() { return onCards; }
  public List<Dragon> dragonHand(Side s) { return Collections.unmodifiableList(hh == null || hh.dragons == null ? dragonHands.get(s) : hh.dragons.seen(dragonHands.get(s))); }   // (hidden Dragon cards: this computer's own as they are)
  public int dragonDeckSize() { return dragonDeck.size(); }
  public List<Dragon> dragonDiscardPile() { return Collections.unmodifiableList(dragonDiscard); }
  public Dragon dragonPlayed(Side s) { return dragonPlayed.get(s); }
  public boolean tentGone(Side s) { return tentGone.contains(s); }
  public boolean effect(String e) { return turnEffects.contains(e); }
  /** Piece id's way this turn, from the hex it stood on to where it is (a move's legal route, then any ground taken or
   *  retreat), or null when it has not moved. */
  public List<Hex> route(int id) { List<Hex> r = routes.get(id); return r == null ? null : Collections.unmodifiableList(r); }
  /** Piece p went from {@code from} along {@code way} (each hex after from): added to its way this turn. */
  void routed(Piece p, Hex from, List<Hex> way) {
    if (p == null || from == null) return;
    List<Hex> r = routes.get(p.id);
    if (r == null || !r.get(r.size() - 1).equals(from)) { r = new ArrayList<>(); r.add(from); routes.put(p.id, r); }
    for (Hex h : way) if (!h.equals(r.get(r.size() - 1))) r.add(h);
  }
  /** Piece p, now at {@code from}, is sent back to {@code to} (a move undone by a Dragon card): the way it came, retraced. */
  void routedBack(Piece p, Hex from, Hex to) {
    if (p == null || from == null || to == null || from.equals(to)) return;
    List<Hex> r = routes.get(p.id), way = new ArrayList<>();
    int i = r == null || !r.get(r.size() - 1).equals(from) ? -1 : r.lastIndexOf(to);
    if (i >= 0) for (int j = r.size() - 2; j >= i; j--) way.add(r.get(j)); else way.add(to);
    routed(p, from, way);
  }
  public List<Card> drawChoice() { return Collections.unmodifiableList(hh == null ? drawChoice : hh.seen(drawChoice)); }
  /** I Am Spartacus and Rally: the symbols rolled and not yet used (light, medium, heavy, leader), or null. */
  public int[] symbolsLeft() { return symbolsLeft == null ? null : symbolsLeft.clone(); }
  public boolean lastStepRevealed() { return !history.isEmpty() && (!history.get(history.size() - 1).rolls.isEmpty() || history.get(history.size() - 1).seed != null); }

  public Piece unitAt(Hex h) { if (h == null) return null; for (Piece p : pieces) if (!p.gone && !p.isLeader() && h.equals(p.hex)) return p; return null; }
  public Piece leaderAt(Hex h) { if (h == null) return null; for (Piece p : pieces) if (!p.gone && p.isLeader() && h.equals(p.hex)) return p; return null; }
  public boolean occupied(Hex h) { return unitAt(h) != null || leaderAt(h) != null; }
  public Piece attachedLeader(Piece unit) { return unit.hex == null || unit.isLeader() ? null : leaderAt(unit.hex); }
  public boolean isLoneLeader(Piece p) { return p.isLeader() && !p.gone && p.hex != null && unitAt(p.hex) == null; }
  /** The side's command tent is on the battlefield (deployed and not captured). */
  public boolean tentDeployed(Side s) { return scenario.tent.containsKey(s) && !tentGone.contains(s); }
  /** A side's pieces on the battlefield. */
  List<Piece> own(Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces) if (!p.gone && p.hex != null && p.side == s) l.add(p); return l; }
  List<Piece> units(Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces) if (!p.gone && p.hex != null && p.side == s && !p.isLeader()) l.add(p); return l; }
  /** Pieces waiting off the battlefield to enter (e.g. an ambush force). */
  public List<Piece> reserves(Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces) if (!p.gone && p.hex == null && p.side == s) l.add(p); return l; }
  /** An enemy unit (not a lone leader) next to this hex. */
  boolean adjacentEnemyUnit(Hex h, Side s) { for (Hex n : board.neighbours(h)) { Piece u = unitAt(n); if (u != null && u.side != s) return true; } return false; }
  /** Any enemy piece (unit or lone leader) next to this hex. */
  boolean adjacentEnemy(Hex h, Side s) { for (Hex n : board.neighbours(h)) { Piece u = unitAt(n), l = leaderAt(n); if ((u != null && u.side != s) || (u == null && l != null && l.side != s)) return true; } return false; }

  /** Where an ordered piece may move now (destination -> hexes moved). */
  /** The rule that bars a picked piece's move to a hex ("why.far:2"), or null (core RulesNote). */
  public String whyNot(Piece p, Hex want) { return Moves.whyNot(this, p, want); }
  /** Why the rules refuse this unit an attack on that hex ("why.range:2"), or null (core RulesNote). */
  public String whyNoAttack(Piece p, Hex h) { return Combat.whyNoAttack(this, p, h); }
  /** Why an ordered unit can battle nothing now (a rule key), or null. */
  public String whyNoBattle(Piece p) { return Combat.whyNoBattle(this, p); }
  /** Movement signs for a destination (core MoveSigns): {stop, noBattle}. */
  public boolean[] moveSigns(Piece p, Hex to, int n) { return Moves.signs(this, p, to, n); }
  public Map<Hex, Integer> destinations(Piece p) { return Moves.canMove(this, p) ? Moves.destinations(this, p) : Collections.emptyMap(); }
  /** The order on this piece may still be taken back (UNORDER), re-opening the orders if need be. */
  public boolean canUnorder(Piece p) { return Orders.canUnorder(this, p); }
  /** The piece may leave the battlefield now (MOVE|id|OFF): a scenario exit, or a lone leader off his own baseline. */
  public boolean canExit(Piece p) { return Moves.canExit(this, p); }
  /** What an ordered unit may battle now. */
  public List<Hex> targets(Piece p) { return phase == Phase.COMBAT ? Combat.targets(this, p) : Collections.emptyList(); }
  /** Battle dice the unit would roll against this target now (before any Evade or First Strike), for the UI. */
  public int previewDice(Piece a, Hex t) {
    Piece d = Combat.enemyAt(this, t, a.side); if (d == null) return 0;
    Combat.Strike s = new Combat.Strike(new Combat.Seq(), a, d, Board.distance(a.hex, t) > 1 ? Combat.Strike.Type.RANGED : Combat.Strike.Type.CLOSE);
    return Math.max(0, s.dice(this, a, d));
  }
  /** The die faces that would hit this target now (Click to Roll's preview). */
  public List<Types.Face> previewHits(Piece a, Hex t) {
    Piece d = Combat.enemyAt(this, t, a.side); if (d == null) return new ArrayList<>();
    return new Combat.Strike(new Combat.Seq(), a, d, Board.distance(a.hex, t) > 1 ? Combat.Strike.Type.RANGED : Combat.Strike.Type.CLOSE).hitFaces(this);
  }

  // ------------------------------------------------------------------ action entry

  /** Apply a fresh local action (randomness is generated and recorded). Throws IllegalArgumentException if illegal. */
  public void apply(Action a) {
    if (!a.rolls.isEmpty()) throw new IllegalArgumentException("Fresh actions carry no randomness");
    applyRecorded(a);
  }

  /** Apply an action that may carry recorded randomness (from the network, a log or a save). */
  public void applyRecorded(Action a) {
    int before = history.size();   // the history only grows, at the end of a step that succeeds: encoded only to put a rejected step right (a replay was quadratic)
    try {
      current = a; a.resetDraws();
      if (a.prov == 'P') {
        String[] f = a.proof == null ? new String[0] : a.proof.split(":");
        if (f.length != 3 || !Fair.seed(f[0], f[1], a.core()).equals(a.seed)) throw new IllegalArgumentException("Secure roll does not check out");
        String head = chainHeads.getOrDefault(f[2], f[2]);
        if (Fair.stepsTo(f[1], head, Fair.CHAIN) < 0) throw new IllegalArgumentException("Secure roll does not check out");
        chainHeads.put(f[2], f[1]);
      }
      serviceReroll = false;
      if (a.prov == 'S') {   // from the dice service (cc-ue-core fair-play): proof "n:signature" over this game's id, n, the action's own fingerprint and the seed
        String gid = diceGame();
        if (gid == null && a.type == Action.Type.CONCEDE && "START".equals(a.arg(0))) for (String o : a.args) if (o.startsWith("DICE:")) gid = o.substring(5);
        int n = a.serviceN(), last = lastServiceN();
        String sig = a.proof == null || a.proof.indexOf(':') < 0 ? "" : a.proof.substring(a.proof.indexOf(':') + 1);
        // numbers only go up; a jump means numbers were used by actions later undone (shown as a re-roll)
        boolean ok = gid != null && n > last && (last > 0 || n == 1) && Fair.serviceSigned(Fair.serviceMessage(gid, n, Fair.actionHash(a.core()), a.seed), sig);
        if (!ok) throw new IllegalArgumentException("Dice service roll does not check out");
        serviceReroll = n > last + 1;
      }
      Side actor = actorOf(a); int atTurn = turn; Phase atPhase = phase;
      if (hh != null) hh.begin(this, a);   // hidden hands: the service's deals checked, revealed cards turned up
      dispatch(a);
      pump();
      if (hh != null) { hh.end(this); if (hh.unusedNow > 0) log("log.handsUnused", hh.unusedNow); hh.moved(a); }   // hidden hands: every deal used, every card that left its owner's hand shown
      history.add(a); stepActor.add(actor); stepTurn.add(atTurn); stepPhase.add(atPhase);
    } catch (RuntimeException ex) {
      List<String> enc = new ArrayList<>(); for (int i = 0; i < before && i < history.size(); i++) enc.add(history.get(i).encode());
      if (!noRestore) restore(enc);   // a lesson (LessonGame) rebuilds itself: its hands are not the scenario's
      throw ex instanceof IllegalArgumentException ? ex : new IllegalArgumentException(ex.toString(), ex);
    } finally { current = null; }
  }

  /** A tutorial lesson's game (LessonGame, as CCA UE's): a refused action is not undone here by a replay of the scenario,
   *  which would deal other hands; the lesson rebuilds the game itself. */
  public boolean noRestore;
  /** Put the game back as it was (after a rejected action): replay, then take every field of the replayed game. */
  private void restore(List<String> enc) {
    HiddenHands oldHh = hh != null ? hh : hhBefore;
    Game g = replay(scenario, enc, new Random(0), oldHh);
    try {
      for (Field f : Game.class.getDeclaredFields()) {
        int m = f.getModifiers();
        if (Modifier.isStatic(m)) continue;
        String n = f.getName();
        if (n.equals("scenario") || n.equals("board") || n.equals("rng") || n.equals("current") || n.equals("logListener") || n.equals("steer")) continue;
        f.setAccessible(true);
        Object v = f.get(g);
        if (!Modifier.isFinal(m)) { f.set(this, v); continue; }
        Object mine = f.get(this);
        if (mine instanceof Collection) { ((Collection<Object>) mine).clear(); ((Collection<Object>) mine).addAll((Collection<?>) v); }
        else if (mine instanceof Map) { ((Map<Object, Object>) mine).clear(); ((Map<Object, Object>) mine).putAll((Map<?, ?>) v); }
      }
    } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    // EndTurn and Reinforce are inner classes: the copies made by the replay act on the replay's game, so make them this one's
    List<Proc> ps = new ArrayList<>(procs); procs.clear();
    for (Proc p : ps) {
      if (p instanceof EndTurn) p = new EndTurn();
      else if (p instanceof Reinforce) { Reinforce r = new Reinforce(); r.kind = ((Reinforce) p).kind; p = r; }
      procs.addLast(p);
    }
    if (hh != null) hh.keep(oldHh);   // hidden hands: this computer's key and side stay
  }

  /** Steers the dice and draws of fresh actions (a classic game imported: each roll and draw as its log has it). Each
   *  method returns the wished index, or -1 to leave it to chance; a wished value is recorded in the action like any
   *  roll, so the game replays the same without the steer. Never set in a game played at the table. */
  public interface Steer {
    /** A roll of n dice starts (each die then asks die()). */
    default void rollStarts(int n) {}
    /** A die: its index in Types.Face.DIE. */
    int die();
    /** A Command card drawn by side s: its index in the deck. */
    int card(Side s, List<Card> deck);
    /** A Dragon card drawn by side s: its index in the Dragon deck. */
    int dragon(Side s, List<Dragon> deck);
  }
  /** Not saved: the steer of an import (ClassicReplay), or null. */
  public transient Steer steer;

  int rand(int n) { return rand(n, null); }
  /** A random number below n; wish: asked only for a fresh value, the value a steer wants (or -1 for chance). */
  int rand(int n, java.util.function.IntSupplier wish) {
    int v, w;
    if (current != null && current.rollCursor < current.rolls.size()) {
      v = current.rolls.get(current.rollCursor++);
      if (v < 0 || v >= n) throw new IllegalArgumentException("Recorded random value out of range");
    } else if (wish != null && current != null && current.seed == null && !options.contains(SEEDED) && (w = wish.getAsInt()) >= 0 && w < n) {
      v = w; current.rolls.add(v); current.rollCursor++;
    } else if (current != null && (current.seed != null || options.contains(SEEDED))) {
      if (current.seed == null) { byte[] b = new byte[32]; for (int i = 0; i < 32; i++) b[i] = (byte) rng.nextInt(256); current.withSeed('L', Fair.hex(b), null); }
      current.drew = true;
      v = current.next(n);
    } else {
      v = rng.nextInt(n);
      if (current != null) { current.rolls.add(v); current.rollCursor++; }
    }
    return v;
  }
  Face rollDie() { return Face.DIE[rand(6, steer == null ? null : steer::die)]; }
  List<Face> rollDice(int n) { if (steer != null) steer.rollStarts(n); List<Face> l = new ArrayList<>(); for (int i = 0; i < n; i++) l.add(rollDie()); return l; }
  Roll showRoll(Side s, Msg title, List<Face> f, int target) { Roll r = new Roll(s, title, f, target); rolls.add(r); return r; }

  void log(String key, Object... args) { log(new Msg(key, args)); }
  void log(Msg m) {
    boolean was = Text.PLAIN.get(); Text.PLAIN.set(Boolean.TRUE);
    String s; try { s = Text.EN.render(this, m); } finally { Text.PLAIN.set(was); }
    logMsgs.add(m); log.add(s); logStep.add(current != null ? history.size() : -1);
    logMark.add(current != null && current.drew ? (current.secured() ? (current.prov == 'S' && serviceReroll ? 'R' : 'S') : 'U') : ' ');
    if (logListener != null) logListener.accept(s);
  }
  public char logMark(int i) { return i < logMark.size() ? logMark.get(i) : ' '; }
  public boolean secureGame() { for (Action a : history) if (a.secured()) return true; return false; }
  public String en(Msg m) { return Text.EN.render(this, m); }
  Decision dec(Kind k, Side s, String key, Object... args) { Msg m = new Msg(key, args); return new Decision(k, s, m, en(m)); }
  GameError err(String key, Object... args) { Msg m = new Msg(key, args); return new GameError(m, en(m)); }
  void need(boolean ok, String key, Object... args) { if (!ok) throw err(key, args); }

  // ------------------------------------------------------------------ dispatch

  private void dispatch(Action a) {
    if (a.type == Action.Type.CONCEDE && "START".equals(a.arg(0))) {
      for (int i = 1; i < a.args.size(); i++) options.add(a.args.get(i));
      doStart(); return;
    }
    if (a.type == Action.Type.OVERRIDE) { Overrides.apply(this, a); return; }
    if (a.type == Action.Type.NOTE) { note(a); return; }
    if (a.type == Action.Type.CONCEDE) {
      Side s = Side.valueOf(a.arg(0)); winner = s.other(); phase = Phase.OVER; endReason = "concession";
      log("log.concedes", s, winner); decision = dec(Kind.GAME_OVER, null, "prompt.gameOver"); procs.clear();
      return;
    }
    need(decision != null && phase != Phase.OVER, "err.gameOver");
    if (!procs.isEmpty()) { need(procs.peek().accept(this, a), "err.notLegalNow"); return; }
    switch (decision.kind) {
      case PLAY_CARD: need(a.type == Action.Type.PLAY_CARD, "err.playCard"); playCard(Card.valueOf(a.arg(0))); break;
      case SOLO_FLIP: solo.acceptFlip(this, a); break;
      case ORDER: Orders.accept(this, a); break;
      case MOVE:
        if (a.type == Action.Type.MOVES_DONE) { Moves.done(this); break; }
        if (a.type == Action.Type.UNORDER) { Orders.reopen(this, a); break; }
        if (a.type == Action.Type.DRAGON) { Dragons.playInMovement(this, a); break; }
        need(a.type == Action.Type.MOVE, "err.moveOrFinish");
        if ("OFF".equals(a.arg(1))) { Moves.exit(this, piece(a.intArg(0))); if (phase != Phase.OVER) Moves.decision(this); break; }
        Moves.move(this, piece(a.intArg(0)), Board.parse(a.arg(1)));
        break;
      case COMBAT:
        if (a.type == Action.Type.COMBAT_DONE) { Combat.finish(this); break; }
        if (a.type == Action.Type.UNORDER) { Orders.reopen(this, a); break; }
        need(a.type == Action.Type.ATTACK, "err.battleOrFinish");
        Combat.declare(this, piece(a.intArg(0)), Board.parse(a.arg(1)));
        break;
      default: throw new IllegalArgumentException("Unexpected action " + a);
    }
  }

  /** Run pending procedures until one needs input; then fall back to the phase decision. */
  void pump() {
    for (int guard = 0; guard < 1000; guard++) {
      while (!procs.isEmpty() && phase != Phase.OVER) {
        Proc p = procs.peek();
        Decision d = p.run(this);
        if (phase == Phase.OVER) break;
        if (procs.peek() != p) continue;          // a child procedure was pushed: run it first
        if (d != null) { decision = d; return; }
        procs.pop();
      }
      if (phase == Phase.OVER) { procs.clear(); decision = draw ? dec(Kind.GAME_OVER, null, "prompt.draw") : dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; }
      phaseDecision();
      if (procs.isEmpty()) return;               // the phase decision may itself end the turn (a procedure to run)
    }
    throw new IllegalStateException("procedures do not settle");
  }

  // ------------------------------------------------------------------ turn sequence

  private void doStart() {
    need(turn == 0, "err.alreadyStarted");
    if (options.contains("TOUCH_MOVE")) log("log.optTouchMove");   // touch move, shown in the log at the start (core PlayFlow)
    if (confirmRolls()) log("log.optConfirmRolls");   // Confirmed rolls (core standards "confirmRolls.option", as CCN/CCM)
    solo = Solo.of(this);
    if (options.contains(HiddenHands.OPTION) && hh == null && solo == null) {   // hidden hands: the service deals from here on
      need(diceGame() != null && HiddenHands.supported(this), "err.notLegalNow");
      hh = new HiddenHands(Fair.SERVICE_MODULE, diceGame(), true); if (options.contains(HiddenHands.ROLLS)) hh.rolls = 0;
      String dg = HiddenHands.dragonGame(options); if (dg != null) hh.dragons = hh.new DragonPile(dg);   // the Dragon cards too (a second service game)
      hh.keep(hhBefore); hh.begin(this, current);
    }
    for (Side s : Side.values()) {
      int n = scenario.cards.get(s);
      if (solo == null) for (int i = 0; i < n; i++) hands.get(s).add(drawCard(s, n - i));
      int nd = scenario.dragons.get(s);
      for (int i = 0; i < nd; i++) { Dragon d = drawDragon(s, nd - i); if (d != null) dragonHands.get(s).add(d); }
      int h = Math.min(scenario.honor.get(s), pool); pool -= h; honor.put(s, h);
    }
    if (solo != null) solo.deal(this);
    if (scenario.date.isEmpty()) log("log.scenarioName", Msg.k("@scen.name")); else log("log.scenario", Msg.k("@scen.name"), Msg.k("@scen.date"));
    for (int i = 0; i < scenario.specialRules.size(); i++) log("log.specialRule", Msg.k("@scen.rule." + (i + 1)));
    for (String o : options) if (o.startsWith(Starter.BY)) {   // who pressed Start (games from 0.0.10, as CCA UE)
      String[] b = o.substring(Starter.BY.length()).split(":", 3);
      if (b.length < 3) break;
      if (!b[2].trim().isEmpty()) log("log.startedBy", b[2], Side.valueOf(b[0]));   // no name (Vassal's "newbie"): no line (review, 30 Dec 2026)
      break;
    }
    active = scenario.first; turn = 1;
    if (scenario.rollFirst) active = rollForFirst();
    if (options.contains(HELD_START)) Objectives.setupHeld(this);   // the banners held on the set-up, before the first turn
    turnStart();
  }

  /** Both players roll 5 dice; the most Honor & Fortune symbols goes first (ties re-rolled). */
  Side rollForFirst() {
    while (true) {
      int[] n = new int[2];
      for (Side s : Side.values()) {
        List<Face> f = new ArrayList<>(); for (int i = 0; i < 5; i++) { Face d = rollDie(); f.add(d); if (d == Face.HONOR) n[s.ordinal()]++; }
        showRoll(s, Msg.of("roll.first", s), f, -1).result = Msg.of("result.honor", n[s.ordinal()]);   // in the roll list too (results)
        log("log.firstRoll", s, new Msg.Dice(f), n[s.ordinal()]);
      }
      if (n[0] != n[1]) { Side s = n[0] > n[1] ? Side.values()[0] : Side.values()[1]; log("log.goesFirst", s); return s; }
    }
  }

  /** A card drawn into side s's hand; want: how many this draw is the first of (hidden hands: one deal for them all). */
  Card drawCard(Side s, int want) { return draw(s, want); }
  Card drawCard(Side s) { return draw(s, 1); }
  /** The discards go back into the Command deck (hidden hands: back to the service's deck first). */
  void reshuffleDiscards(String logKey) {
    if (hh != null) hh.reshuffle(this);
    deck.addAll(discard); discard.clear();
    if (logKey != null) log(logKey);
    if (solo != null && !reshuffling) { reshuffling = true; try { solo.reshuffle(this); } finally { reshuffling = false; } }   // CDG: the displays' face-down cards too
  }
  private transient boolean reshuffling;
  private Card draw(Side s, int want) {
    if (deck.isEmpty()) reshuffleDiscards("log.deckExhausted");
    if (deck.isEmpty()) throw new IllegalStateException("No cards left");
    if (hh != null) {   // the service picks the card: the deck here only counts
      Card c = hh.draw(this, s, Math.min(want, deck.size()));
      deck.remove(deck.size() - 1);
      return c;
    }
    return deck.remove(rand(deck.size(), steer == null ? null : () -> steer.card(s, Collections.unmodifiableList(deck))));
  }
  Dragon drawDragon(Side s) { return drawDragon(s, 1); }
  /** A Dragon card drawn for side s; want: how many this draw is the first of (hidden Dragon cards: one deal for them all). */
  Dragon drawDragon(Side s, int want) {
    if (dragonDeck.isEmpty()) { if (hh != null && hh.dragons != null) hh.dragons.reshuffle(this); dragonDeck.addAll(dragonDiscard); dragonDiscard.clear(); if (!dragonDeck.isEmpty()) log("log.dragonDeckExhausted"); }
    if (dragonDeck.isEmpty()) return null;
    if (hh != null && hh.dragons != null) {   // the service picks the card: the deck here only counts
      Dragon d = hh.dragons.draw(this, s, Math.min(want, dragonDeck.size()));
      dragonDeck.remove(dragonDeck.size() - 1);
      return d;
    }
    return dragonDeck.remove(rand(dragonDeck.size(), steer == null ? null : () -> steer.dragon(s, Collections.unmodifiableList(dragonDeck))));
  }

  // ---- Honor & Fortune

  /** Gain H&F from the common pool (nothing when the pool is empty). Returns the tokens gained. */
  int gainHonor(Side s, int n) {
    int k = Math.max(0, Math.min(n, pool));
    if (k > 0) { pool -= k; honor.put(s, honor.get(s) + k); log("log.gainsHonor", s, k, honor.get(s)); }
    else if (n > 0) log("log.poolEmpty", s);
    return k;
  }
  /** Scenario "upkeep:" at the start of the side's turn: 1 H&F while its Leader is on or beyond a row (MY09); true if a
   *  Lack of Honor roll was pushed for a token it could not pay. */
  boolean upkeep() {
    Scenario sc = scenario;
    if (sc.upkeepSide != active) return false;
    for (Piece p : pieces) if (p.isLeader() && !p.gone && p.hex != null && sc.upkeepLeader.equals(p.name)
        && (active == Side.TOP ? p.hex.r <= sc.upkeepRow : p.hex.r >= sc.upkeepRow)) {
      log("log.upkeep", Msg.p(p));
      int unpaid = loseHonor(active, 1);
      if (unpaid > 0) { Honor.lackOfHonor(this, active, unpaid, null, Honor.Cause.DRAGON); return true; }
      return false;
    }
    return false;
  }
  /** Scenario "reinforce:" at the end of a turn (MY02): true if the choice was pushed. */
  boolean reinforce() {
    if (scenario.reinforceSide != active || played == null || !played.drawTwo()) return false;
    if (reinforceHexes().isEmpty() || reinforceKinds().isEmpty()) return false;
    push(new Reinforce()); return true;
  }
  List<Hex> reinforceHexes() { List<Hex> l = new ArrayList<>(); for (Hex h : board.allHexes()) if (board.isBaseline(h, active) && unitAt(h) == null && leaderAt(h) == null && !board.terrain(h).impassable() && !board.blocked(h)) l.add(h); return l; }
  List<Types.Kind> reinforceKinds() { List<Types.Kind> l = new ArrayList<>(); for (Scenario.UnitDef u : scenario.units) if (u.side == active && u.special == null && !u.kind.bodyguard() && !l.contains(u.kind)) l.add(u.kind); return l; }
  final class Reinforce implements Proc {
    Types.Kind kind;
    @Override public Decision run(Game g) {
      if (kind == null) {
        Decision d = dec(Kind.CHOOSE, active, "prompt.reinforce", active);
        for (Types.Kind k : reinforceKinds()) d.options.add("REINF_" + k.name());
        d.options.add("REINF_NONE"); return d;
      }
      Decision d = dec(Kind.SELECT_HEX, active, "prompt.reinforceHex", Msg.k("kind." + kind.name()));
      d.hexes.addAll(reinforceHexes()); return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (kind == null && a.type == Action.Type.RESPOND && a.arg(0) != null && a.arg(0).startsWith("REINF_")) {
        String k = a.arg(0).substring(6);
        if (k.equals("NONE")) { procs.pop(); decision = null; return true; }
        Types.Kind kk = Types.Kind.valueOf(k); if (!reinforceKinds().contains(kk)) return false;
        kind = kk; decision = null; return true;
      }
      if (kind != null && a.type == Action.Type.SELECT_HEX) {
        Hex h = Board.parse(a.arg(0)); if (!reinforceHexes().contains(h)) return false;
        String art = ""; for (Scenario.UnitDef u : scenario.units) if (u.side == active && u.kind == kind) { art = u.art; break; }
        int id = 0; for (Piece p : pieces) id = Math.max(id, p.id);
        Piece p = new Piece(id + 1, active, kind, null, null, art, h);
        pieces.add(p);
        log("log.reinforced", Msg.p(p), h);
        procs.pop(); decision = null; return true;
      }
      return false;
    }
  }
  /** Scenario "withdraw:" at the end of a turn (MY06). */
  void withdraw() {
    if (scenario.withdrawLeader == null || scored.contains("withdraw")) return;
    Piece t = null, w = null;
    for (Piece p : pieces) if (p.isLeader() && !p.gone && p.hex != null) {
      if (scenario.withdrawTrigger.equals(p.name)) t = p;
      if (scenario.withdrawLeader.equals(p.name)) w = p;
    }
    if (t == null || w == null || !board.neighbours(t.hex).contains(w.hex)) return;
    scored.add("withdraw");
    log("log.withdraws", Msg.p(w), Msg.p(t));
    removeNoBanner(w, "log.leaves");
    for (int id : withdrawing) { Piece u = piece(id); if (!u.gone && u.hex != null) removeNoBanner(u, "log.leaves"); }
  }
  /** Scenario "tentrush:" at the end of a turn: true if a Lack of Honor roll was pushed. */
  boolean tentRush() {
    Side s = scenario.tentRushSide;
    if (s == null || !tentDeployed(s.other()) || scored.contains("tentrush")) return false;
    Hex t = scenario.tent.get(s.other());
    boolean near = false;
    for (Hex n : board.neighbours(t)) { Piece u = unitAt(n); if (u != null && u.side == s) near = true; }
    if (!near) return false;
    scored.add("tentrush");
    log("log.tentRush", s, scenario.tentRush);
    int unpaid = loseHonor(s.other(), scenario.tentRush);
    gainHonor(s, scenario.tentRush);
    if (unpaid > 0 && !sc().tentRushNoRoll) { Honor.lackOfHonor(this, s.other(), unpaid, null, Honor.Cause.DRAGON); return true; }
    return false;
  }
  private Scenario sc() { return scenario; }
  /** Scenario sudden-death wins (MY03). */
  void suddenWin(Side s, String key) {
    if (phase == Phase.OVER) return;
    winner = s; phase = Phase.OVER; endReason = "objective"; log(key, s);
  }
  /** Lose H&F back to the pool; returns the tokens that could not be paid. */
  int loseHonor(Side s, int n) {
    int have = honor.get(s), k = Math.min(n, have);
    honor.put(s, have - k); pool += k;
    if (k > 0) log("log.losesHonor", s, k, honor.get(s));
    return n - k;
  }
  /** Spend H&F on a Dragon card (the tokens sit on the card until the end of the turn). */
  void payDragon(Side s, int n) { honor.put(s, honor.get(s) - n); onCards += n; }
  /** H&F passing from one side's reserve to the other's (No-Dachi): as much as the giver has, up to n. */
  void transferHonor(Side from, Side to, int n) {
    int k = Math.min(n, honor.get(from));
    if (k <= 0) return;
    honor.put(from, honor.get(from) - k); honor.put(to, honor.get(to) + k);
    log("log.honorTransfer", to, k, from);
  }
  /** Spend H&F straight back to the pool (inspiration). */
  void spendHonor(Side s, int n) { honor.put(s, honor.get(s) - n); pool += n; }

  void turnStart() {
    startRec = new CatchUp.Start(this);
    turnStartChecks();
    if (phase == Phase.OVER) startRec.overAtStart = true;
  }
  private void turnStartChecks() {
    turnRollStart = battleRollStart = rolls.size();
    for (Piece p : pieces) p.resetTurn();
    phase = Phase.CARD; played = effective = null; leadershipLeader = 0; symbolsLeft = null; cardDice.clear(); oneUnitChoice = false;
    dragonPlayed.clear(); turnEffects.clear(); extraOrders = 0; orderSeq.clear(); endStep = 0; oouOwed = false; drawChoice.clear(); stolen = null; routes.clear();
    log("log.turn", active, turnLabel());
    // a unit occupying the enemy command tent hex at the start of its turn captures it
    Side enemy = active.other();
    if (tentDeployed(enemy)) {
      Hex t = scenario.tent.get(enemy); Piece u = unitAt(t);
      if (u != null && u.side == active && scenario.winTent == active) suddenWin(active, "log.winTent");
      else if (u != null && u.side == active) { captureTent(enemy, u); if (phase == Phase.OVER) { decision = dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; } }
    }
    Objectives.turnStart(this);
    if (phase == Phase.OVER) { decision = dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; }
    if (upkeep()) { cardPending = true; decision = null; return; }   // a Lack of Honor roll first, then the card
    cardDecision();
  }
  /** Set when the turn's card decision waits for a start-of-turn procedure (an upkeep Lack of Honor roll). */
  boolean cardPending;
  /** The start of the turn's card play (or surrender at 1 card). */
  void cardDecision() {
    if (solo != null ? solo.level.get(active) <= 1 : hands.get(active).size() <= 1) {
      winner = active.other(); phase = Phase.OVER; endReason = "surrender"; log("log.surrenders", active, winner);
      decision = dec(Kind.GAME_OVER, null, "prompt.wins", winner); return;
    }
    if (solo != null) { solo.cardDecision(this); return; }
    decision = dec(Kind.PLAY_CARD, active, "prompt.playCard", active);
    for (Card c : hands.get(active)) if (playable(c)) decision.cards.add(c);
  }
  /** The enemy command tent hex is taken: removed, banners, and the owner discards a Command card at random. */
  void captureTent(Side owner, Piece by) {
    tentGone.add(owner);
    board.setTerrain(scenario.tent.get(owner), Board.Terrain.CLEAR);
    log("log.tentCaptured", Msg.p(by), owner);
    discardRandomCommand(owner);
    for (int i = 0; i < scenario.tentBanners && phase != Phase.OVER; i++) gainBanner(owner.other(), Msg.of("banner.tent", owner));
  }
  void discardRandomCommand(Side s) {
    if (solo != null) { Card c = solo.loseRandom(this, s); if (c != null) { discard.add(c); log("log.randomDiscard", s, c); } log("log.cardFewer", s, solo.level.get(s)); return; }
    List<Card> h = hands.get(s);
    if (h.isEmpty()) return;
    Card c = h.remove(rand(h.size())); discard.add(c);
    log("log.randomDiscard", s, c);
  }
  public String turnLabel() { return String.valueOf((turn + 1) / 2); }
  /** First Strike is played only in answer to a Close Combat, unless it is the only card left (then it orders nothing). */
  boolean playable(Card c) {
    if (c != Card.FIRST_STRIKE) return true;
    for (Card o : hands.get(active)) if (o != Card.FIRST_STRIKE && !o.isHidden()) return false;   // (hidden hands: a hidden card may be a First Strike too)
    return true;
  }

  private void playCard(Card c) {
    List<Card> hand = hands.get(active);
    need(hand.contains(c), "err.cardNotInHand");
    need(playable(c), "err.firstStrikeOnlyDefending");
    if (solo != null) { need(decision.cards.contains(c), "err.soloNotAllowed"); command = solo.level.get(active); solo.played(this, c); }
    else { command = hand.size(); hand.remove(c); } played = c; effective = c; phase = Phase.ORDER;
    if (Orders.hillShort(this)) log("log.hillShort", active);
    log("log.plays", active, c);
    if (c == Card.FIRST_STRIKE) { log("log.firstStrikeNoOrders", active); endTurn(); return; }
    // the opponent may answer the card (Followers of Bishamon, White Fox Spirit, Wild Winds); then the active player's
    // Dragon card alongside it; then the orders
    push(new Dragons.CardWindows());
  }

  /** After the Dragon windows: Counter Attack takes its form, and the orders begin. */
  void beginOrders() {
    Card c = played;
    if (c == Card.COUNTER_ATTACK && effective == Card.COUNTER_ATTACK) {
      Card opp = lastPlayed.get(active.other());
      if (opp == null || opp == Card.FIRST_STRIKE || opp == Card.COUNTER_ATTACK) { log("log.counterNoCopy"); noOrdersPossible(); return; }
      effective = opp.mirrored();
      log("log.counterBecomes", effective);
    }
    Orders.begin(this);
  }

  void noOrdersPossible() { log("log.noOrders", active); endTurn(); }

  void phaseDecision() {
    if (phase == Phase.CARD && cardPending) { cardPending = false; cardDecision(); return; }
    if (phase == Phase.MOVE) Moves.decision(this);
    else if (phase == Phase.COMBAT) Combat.decision(this);
    else if (phase == Phase.ORDER) Orders.orderDecision(this);
  }

  /** End of turn (rule book Phase 5): discard and draw a Command card; draw a Dragon card or take 2 H&F. */
  void endTurn() {
    if (catchUp) { CatchUp.end(this); return; }
    phase = Phase.END; procs.clear();
    push(new EndTurn());
  }

  final class EndTurn implements Proc {
    @Override public Decision run(Game g) {
      while (true) {
        switch (endStep) {
          case 0: {
            if (played != null) {
              discard.add(played);
              lastPlayed.put(active, effective != null ? effective : played);
            }
            for (Side s : new ArrayList<>(firstStrikeDraws)) { hands.get(s).add(drawCard(s)); log("log.firstStrikeDraw", s); }
            firstStrikeDraws.clear();
            if (Dragons.offer(g, active, Dragon.Window.END_OF_TURN, null)) { endStep = 10; return null; }
            endStep = 12; continue;
          }
          case 10: endStep = 11; continue;   // after Wise Advisor's window (its answer is the end of the turn)
          case 12: {   // End turn before the draw (core PlayFlow): the player ends the turn, then draws
            endStep = 11;
            if (!ccue.engine.PlayFlow.askEndTurn(false, false, !option(END_CONFIRM))) continue;
            endStep = 13;
            Decision d = dec(Kind.CHOOSE, active, "prompt.endTurnDraw", active); d.options.add("END_TURN");
            return d;
          }
          case 11: {
            if (solo != null) { Decision sd = soloEnd(g); if (sd != null) return sd; continue; }
            Integer grow = scenario.handGrow.get(active);   // scenario rule: the hand grows by 1 a turn up to a maximum
            if (grow != null && hands.get(active).size() + 1 < grow) { hands.get(active).add(drawCard(active)); log("log.handGrows", active, hands.get(active).size() + 1); }
            if (turnEffects.contains("WISE_ADVISOR")) { endStep = 2; continue; }   // took a card from the discard instead
            if (!Objectives.mayDraw(g, active)) { log("log.noDraw", active); endStep = 2; continue; }
            if (played != null && played.drawTwo()) {
              drawChoice.clear(); drawChoice.add(drawCard(active, 2)); drawChoice.add(drawCard(active, 1));
              endStep = 1;
              Decision d = dec(Kind.CHOOSE_CARD, active, "prompt.drawTwo", active); d.cards.addAll(drawChoice); return d;
            }
            hands.get(active).add(drawCard(active)); log("log.draws", active);
            endStep = 2; continue;
          }
          case 2: {   // discard a Dragon card for 1 H&F (only if none was played this turn)
            endStep = 3;
            if (dragonPlayed.get(active) == null && !dragonHands.get(active).isEmpty()) {
              Decision d = dec(Kind.DRAGON_DISCARD, active, "prompt.dragonDiscard", active);
              for (Dragon x : dragonsMayHold(active)) if (!d.options.contains(x.name())) d.options.add(x.name());   // (hidden Dragon cards: every kind the hand may hold; the owner's view shows their own)
              d.canDecline = true; return d;
            }
            continue;
          }
          case 3: {
            endStep = 4;
            if (oouOwed) oouDragon();
            if (solo != null && solo.mode == Solo.Mode.CDG && honor(active) <= 2) { log("log.cdgHonor", active); gainHonor(active, 2); continue; }   // CDG playsheet: 2 or fewer tokens, the side takes 2
            Decision d = dec(Kind.END_CHOICE, active, "prompt.endChoice", active);
            d.options.add("DRAGON"); d.options.add("HONOR");
            return d;
          }
          case 15: { po3Draws(); endStep = 2; continue; }
          case 4: { endStep = 5; withdraw(); if (tentRush()) return null; continue; }   // a Lack of Honor roll runs first
          case 5: { endStep = 6; if (reinforce()) return null; continue; }
          case 6: { finishTurn(); return null; }
          default: return null;
        }
      }
    }
    /** The Order One Unit card's own Dragon card, drawn after the discard question. */
    void oouDragon() {
      oouOwed = false;
      Dragon d = drawDragon(active);
      if (d != null) { dragonHands.get(active).add(d); log("log.oouDragon", active); } else log("log.noDragon", active);
    }
    /** The solo end-of-turn draw: CDG refills the display; Power of Three keeps one card, then draws. */
    private Decision soloEnd(Game g) {
      Integer grow = scenario.handGrow.get(active);   // scenario rule: the Command grows by 1 a turn up to a maximum
      if (grow != null && solo.level.get(active) < grow) { solo.levelChanged(g, active, solo.level.get(active) + 1); log("log.handGrows", active, solo.level.get(active)); }
      if (solo.mode == Solo.Mode.CDG) {
        boolean wise = turnEffects.contains("WISE_ADVISOR"), may = wise || Objectives.mayDraw(g, active);
        if (!may) log("log.noDraw", active);
        solo.refill(g, may, !wise && played != null && played.drawTwo());
        endStep = 2; return null;
      }
      if (solo.needsKeep(g)) { endStep = 14; return solo.askKeep(g); }
      po3Draws(); endStep = 2; return null;
    }
    private void po3Draws() {
      if (!Objectives.mayDraw(Game.this, active)) { log("log.noDraw", active); solo.levelChanged(Game.this, active, solo.level.get(active) - 1); List<Card> h = hands.get(active); while (h.size() < 2) h.add(drawCard(active)); solo.seen.put(active, false); return; }
      boolean more = played != null && played.drawTwo();
      solo.po3Draw(Game.this, active, more);
      if (more) log("log.po3OrderOne", active);
    }
    @Override public boolean accept(Game g, Action a) {
      switch (endStep) {
        case 14: {   // Power of Three: the card kept
          if (a.type != Action.Type.CHOOSE_CARD) return false;
          solo.acceptKeep(g, Card.valueOf(a.arg(0)));
          endStep = 15; return true;
        }
        case 13: {
          if (a.type != Action.Type.RESPOND || !"END_TURN".equals(a.arg(0))) return false;
          endStep = 11; return true;
        }
        case 1: {
          if (a.type != Action.Type.CHOOSE_CARD) return false;
          Card c = Card.valueOf(a.arg(0)); if (!drawChoice.contains(c)) return false;
          drawChoice.remove(c); hands.get(active).add(c); discard.addAll(drawChoice);
          log("log.keepsOne", active); drawChoice.clear();
          oouOwed = option(OOU_DRAGON);   // its Dragon card comes after the discard question (a card drawn at the end of the turn may not be discarded that turn)
          endStep = 2; return true;
        }
        case 3: {
          if (a.type == Action.Type.DECLINE) return true;
          if (a.type != Action.Type.DRAGON) return false;
          Dragon d = Dragon.valueOf(a.arg(0)); if (!dragonHands.get(active).remove(d)) return false;
          dragonDiscard.add(d); log("log.dragonDiscarded", active, d); gainHonor(active, 1);
          return true;
        }
        case 4: {
          if (a.type != Action.Type.RESPOND) return false;
          if ("DRAGON".equals(a.arg(0))) { Dragon d = drawDragon(active); if (d != null) { dragonHands.get(active).add(d); log("log.drawsDragon", active); } else log("log.noDragon", active); }
          else if ("HONOR".equals(a.arg(0))) gainHonor(active, 2);
          else return false;
          return true;
        }
        default: return false;
      }
    }
  }

  private void finishTurn() {
    procs.clear();
    // played Dragon cards: tokens back to the pool, cards to the discard
    for (Dragon d : dragonPlayed.values()) if (d != null) dragonDiscard.add(d);
    pool += onCards; onCards = 0;
    if (played == Card.SHOGUN) {
      reshuffleDiscards(null); if (hh != null && hh.dragons != null) hh.dragons.reshuffle(this); dragonDeck.addAll(dragonDiscard); dragonDiscard.clear(); log("log.shogunReshuffle");
    }
    sideTurns.merge(active, 1, Integer::sum);
    lastTurn = new CatchUp.Turn(this);
    active = active.other(); turn++;
    turnStart();
  }

  // ------------------------------------------------------------------ banners and victory

  /** A unit or leader of side s.other()'s enemy was eliminated: side s gains a Victory Banner. */
  void gainBanner(Side s, Msg why) {
    banners.put(s, banners.get(s) + 1); bannerLog.get(s).add(why); noteBanner(s, why);
    log("log.banner", s, banners.get(s), scenario.banners);
    bannerCards(s);
    checkVictory();
  }
  /** Scenario rule: at a number of banners a side draws extra Command cards (its Command grows). */
  void bannerCards(Side s) {
    int[] bc = scenario.bannerCards.get(s);
    if (bc != null && banners.get(s) >= bc[0] && scored.add("cards:" + s)) {
      if (solo != null) solo.levelChanged(this, s, solo.level.get(s) + bc[1]);
      else for (int i = 0; i < bc[1]; i++) hands.get(s).add(drawCard(s, bc[1] - i));
      log("log.bannerCards", s, bc[1]);
    }
  }
  /** Scenario rule: losing this leader loses the battle at once. */
  /** MY03: tokens and cards lost for own eliminations; a side wiped out loses. */
  void scenarioLosses(Piece p) {
    Integer h = scenario.honorLoss.get(p.side);
    if (h != null) { log("log.lossHonor", Msg.p(p), h); loseHonor(p.side, h); }
    Integer c = scenario.cardLoss.get(p.side);
    if (c != null && !p.isLeader()) {
      int gone = 0; for (Piece q : pieces) if (q.side == p.side && !q.isLeader() && q.gone) gone++;
      if (gone % c == 0) { log("log.lossCard", p.side, c); discardRandomCommand(p.side); }
    }
    Side w = scenario.winWipe;
    if (w != null && p.side == w.other() && !p.isLeader()) {
      boolean any = false; for (Piece q : pieces) if (q.side == p.side && !q.isLeader() && !q.gone && q != p) any = true;
      if (!any) suddenWin(w, "log.winWipe");
    }
  }
  void leaderLost(Piece p) {
    if (p.isLeader() && p.name != null && p.name.equals(scenario.loseWith.get(p.side)) && phase != Phase.OVER) { winner = p.side.other(); phase = Phase.OVER; endReason = "sudden-death"; log("log.leaderLostBattle", Msg.p(p), winner); }
  }
  void checkVictory() {
    if (phase == Phase.OVER || scenario.banners <= 0) return;   // "banners: none": won by the scenario's own conditions
    boolean top = banners.get(Side.TOP) >= scenario.banners && Objectives.requiredMet(this, Side.TOP), bottom = banners.get(Side.BOTTOM) >= scenario.banners && Objectives.requiredMet(this, Side.BOTTOM);
    if (top && bottom) { draw = true; phase = Phase.OVER; endReason = "draw"; log("log.draw"); }
    else if (top || bottom) { winner = top ? Side.TOP : Side.BOTTOM; phase = Phase.OVER; endReason = objectiveBanner ? "objective" : "banners"; log("log.wins", winner); }
  }
  /** Simultaneous losses: banners are counted together, so both sides may reach victory. */
  boolean holdVictory;

  /** Remove a unit's blocks; returns the blocks actually removed. Gives the banner when the last block goes. */
  int removeBlocks(Piece u, int n, Msg why) {
    if (n <= 0 || u.gone) return 0;
    int k = Math.min(n, u.blocks);
    if (k >= u.blocks) strengthBeforeLoss.put(u.id, u.blocks);   // the banner track shows it
    u.blocks -= k;
    if (u.blocks <= 0) {
      if (u.kind != null && u.kind.bodyguard()) { u.blocks = 0; removeNoBanner(u, "log.bodyguardEliminated"); }   // no banner for Bodyguards
      else eliminate(u, why);
    } else log("log.loses", Msg.p(u), k, u.blocks);
    return k;
  }
  void eliminate(Piece p, Msg why) {
    p.gone = true; p.blocks = 0;
    log(p.isLeader() ? "log.leaderEliminated" : "log.eliminated", Msg.p(p));
    leaderLost(p);
    scenarioLosses(p);
    if (!p.isLeader() && scenario.noBanner.contains(p.side + ":" + p.kind)) { p.hex = null; return; }   // scenario: no banner for these
    if (holdVictory) { banners.put(p.side.other(), banners.get(p.side.other()) + 1); bannerLog.get(p.side.other()).add(Msg.of("banner.piece", Msg.p(p))); noteBanner(p.side.other(), Msg.of("banner.piece", Msg.p(p))); log("log.banner", p.side.other(), banners.get(p.side.other()), scenario.banners); }
    else for (int i = 0; i < (p.isLeader() ? scenario.namedBanners.getOrDefault(p.name, scenario.leaderBanners) : 1) && phase != Phase.OVER; i++) gainBanner(p.side.other(), Msg.of("banner.piece", Msg.p(p)));
    p.hex = null;
  }
  /** Taken off without a banner (a leader evading off the battlefield, a war machine crew that escaped). */
  void removeNoBanner(Piece p, String key) { p.gone = true; p.hex = null; log(key, Msg.p(p)); leaderLost(p); }

  // ------------------------------------------------------------------ procedures

  interface Proc extends java.io.Serializable {
    /** Advance; return a Decision when input is needed, or null when finished. */
    Decision run(Game g);
    /** Accept input for the current decision; return false if it is not valid. */
    boolean accept(Game g, Action a);
  }
  void push(Proc p) { procs.push(p); }
  Action currentAction() { return current; }
}
