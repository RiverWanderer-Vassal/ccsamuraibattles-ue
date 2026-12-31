package ccsbue.engine;

import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import java.util.*;
import java.util.function.IntFunction;

/**
 * Hidden hands (cc-ue-core docs/fair-play.md rule 13; design agreed by Mark 22 Nov 2026; ported from CCA UE 0.1.321's
 * HiddenHands, itself from Neptune UE 0.0.14 and CCN UE, ccnapoleonics-ue PR 262 and the fixes of 28 Dec 2026). The fair play service
 * is the dealer: it keeps the Command deck and sends each card it deals locked to the seat that owns it. Every
 * computer's game is the same public view: a card nobody has shown is held as a stand-in ({@link Card#isHidden()},
 * H01..H64), bound here to the service's card number k and its fingerprint. Only the owner's computer knows what it is
 * ({@link #opener}); the rules decide everything on public information (Game.mayHold: First Strike).
 * <p>Samurai Battles: the Command cards. Order One Unit's two cards drawn at the end of the turn are held as
 * stand-ins too (Game.drawChoice); the one kept stays hidden, the one discarded is shown. Games started with
 * {@link #DRAGONS} have the Dragon cards dealt the same way, from a second service game tied to the first
 * ({@link DragonPile}, pile 'D'; Mark, 31 Dec 2026: "Core standard should be to protect all cards"; as the Napoleonics
 * Tactician pile). Older games keep their Dragon cards as before.
 *
 * <p>Each action carries what the service did for it (Action: {@code |~HD} deals, {@code |~HR} reveals, {@code |~HB}
 * cards given back), so every computer and every replay reaches the same state. A fresh action that needs one of these
 * is refused with a {@link Need} naming it: the module asks the service, adds it to the action and applies it again (the
 * game restores itself after a refused action, as always).
 * <ul>
 * <li>A draw needs a deal for that side ({@link NeedDeal}); the action records the deal and every computer checks the
 *     service's signature. What is signed names the place in the game ({@link #place}), the deals used so far and the
 *     cards given back, so a deal asked for early or anywhere else is refused, and one asked for and not used leaves a gap
 *     in the numbers that both players are told of (review of 27 Dec 2026). Every CCSB game with hidden hands has
 *     {@link #PROOF}.</li>
 * <li>A card that leaves its owner's hand must be shown ({@link NeedReveal}): played or discarded by its owner (who
 *     reveals it), or taken at random by a rule (a named leader lost, a scenario's lost card: the service reveals it,
 *     logged on its audit page). Every computer checks the card against its fingerprint before the rules run.</li>
 * <li>A reshuffle needs the played cards given back to the service's deck ({@link NeedBack}).</li>
 * </ul>
 * Off in bot, hot-seat and offline games ({@link #supported}: every battle can use it). Older games never carry the
 * option and replay as they were.
 */
public final class HiddenHands {
  /** The start option. */
  public static final String OPTION = "HIDDEN_HANDS";
  /** The start option of games whose deals are signed with their place in the game (every CCSB game with hidden hands). */
  public static final String PROOF = "HANDS_PROOF";
  /** The start option of a game whose cards are tied to the dice as well (Mark, 31 Dec 2026; core v0.213.0): each deal
   *  depends on the number of the last service roll the game has used, so a card asked for before a turn's dice is not the
   *  card the game draws. Games without it go on as they were. */
  public static final String ROLLS = "HANDS_ROLLS";
  /** The start option naming the Dragon deck's service game ("HIDDEN_DRAGONS:gameId"): the service deals the Dragon cards
   *  too, as a second game tied to the first (its room and seats). Games without it keep their Dragon cards as before. */
  public static final String DRAGONS = "HIDDEN_DRAGONS";
  /** The Dragon deck's service game in these start options, or null. */
  public static String dragonGame(Collection<String> options) {
    for (String o : options) if (o.startsWith(DRAGONS + ":")) return o.substring(DRAGONS.length() + 1);
    return null;
  }
  /** The Dragon pile, or null (a game without {@link #DRAGONS}). */
  DragonPile dragons;
  /** This computer's own Dragon cards (every one once published): k to {card, salt}, or null. Not state. */
  transient IntFunction<String[]> dragonOpener;
  /** The number of the last service roll used (0: none yet), or -1 in a game not tied to the dice. */
  int rolls = -1;
  /** Tests: deals made by a stand-in dealer carry no service signature. */
  static boolean verify = true;

  final String module, gameId; final boolean proof;
  /** Each stand-in held now and the card number k it stands for. */
  final EnumMap<Card, Integer> live = new EnumMap<>(Card.class);
  /** Every card dealt: its slot (fingerprint and the locked copy), its seat, and once shown its card and salt. */
  final TreeMap<Integer, Hands.Slot> slots = new TreeMap<>();
  final TreeMap<Integer, Side> owner = new TreeMap<>();
  final TreeMap<Integer, String[]> shown = new TreeMap<>();
  /** Shown cards given back to the service's deck (a reshuffle). */
  final TreeSet<Integer> back = new TreeSet<>();
  /** The highest deal number applied. */
  int lastDeal;
  /** The deals used, by number. */
  final TreeSet<Integer> used = new TreeSet<>();
  /** Where the game is: the sum of the actions so far ({@link Hands#nextPlace}), but notes, which either player may record
   *  at any moment. Zeros until the opening deal is made. */
  String place = Hands.OPENING;
  /** An action recorded: the game is at its next place. */
  void moved(Action a) {
    if (a.type == Action.Type.NOTE) return;
    place = Hands.nextPlace(place, a.core() + "|" + (a.seed == null ? "" : a.seed));
    if (rolls >= 0) rolls = Math.max(rolls, a.serviceN());
  }
  /** Deals asked of the service and used by no action, found by the action being applied (both players are told). */
  int unusedNow;
  /** The deals the service has numbered so far that this game never used. */
  int unused() { return lastDeal - used.size() + (dragons == null ? 0 : dragons.lastDeal - dragons.used.size()); }

  /** This computer's own cards (and every card once the game is published): k to {card, salt}, or null. Not state. */
  transient IntFunction<String[]> opener;
  /** The side this computer plays (its hand is shown as the cards they are), or null. Not state. */
  transient Side viewer;
  /** The game is over and published: every view shows the cards as they are. Not state. */
  transient boolean omniscient;

  // the action being applied
  private transient Deque<Object[]> pending;   // {d, Side, List<Slot>, int[] next, action hash, signature}
  private transient String backNow;
  /** This action's reveals of cards it deals itself (drawn face up): k to {card, salt}. */
  private transient Map<Integer, String[]> faceUp;

  /** Cards of the other side this action shows, and how many of each that side held as it began: a rule must take them. */
  private transient Map<Side, List<Card>> others; private transient Map<Card, Integer> heldBefore;

  HiddenHands(String module, String gameId, boolean proof) { this.module = module; this.gameId = gameId; this.proof = proof; }

  HiddenHands copy() {
    HiddenHands h = new HiddenHands(module, gameId, proof);
    h.live.putAll(live); h.slots.putAll(slots); h.owner.putAll(owner); h.shown.putAll(shown); h.back.addAll(back); h.lastDeal = lastDeal; h.used.addAll(used); h.place = place; h.rolls = rolls; h.published = published;
    h.opener = opener; h.viewer = viewer; h.omniscient = omniscient; h.dragonOpener = dragonOpener;
    if (dragons != null) { h.dragons = h.new DragonPile(dragons.gameId); dragons.copyTo(h.dragons); }
    return h;
  }
  /** Takes the transient parts (this computer's key, side) from the game's previous state (a restore). */
  void keep(HiddenHands old) { if (old != null) { opener = old.opener; viewer = old.viewer; omniscient = old.omniscient; dragonOpener = old.dragonOpener; } }

  /** Whether hidden hands can be used in this game (start options set): every Samurai Battles battle can (no special rule
   *  looks into the deck or at a hand's cards; the Dragon cards stay as they are). */
  public static boolean supported(Game g) { return true; }

  /** The Command deck a game deals from (card names, as the service registers it). */
  public static List<String> deckOf(Scenario sc, Set<String> startOptions) {
    List<String> l = new ArrayList<>();
    for (Card c : Card.values()) if (!c.isHidden()) for (int i = 0; i < c.count; i++) l.add(c.name());
    return l;
  }
  /** The Dragon deck a game deals from (card names, as the service registers it): every Dragon card the scenario uses. */
  public static List<String> dragonDeckOf(Scenario sc, Set<String> startOptions) {
    List<String> l = new ArrayList<>();
    for (Dragon d : Dragon.values()) if (!d.isHidden() && !(d == Dragon.NINJA_ASSASSIN && sc.option("NO_NINJA_ASSASSIN"))) for (int i = 0; i < d.count; i++) l.add(d.name());
    return l;
  }
  /** The seat name a side's cards are dealt to. */
  static String seat(Side s) { return s.name(); }
  String context(int k, Side s) { return Hands.context(module, gameId, k, seat(s)); }

  // ---------------------------------------------------------------- what the module asks the service for

  /** A refused fresh action: what it needs from the service before it can be applied. */
  public abstract static class Need extends IllegalArgumentException {
    /** The pile: 'H' the Command cards, 'D' the Dragon cards (a second service game, {@link #DRAGONS}). */
    public final char pile;
    Need(char p, String m) { super(m); pile = p; } }
  /** count cards dealt to side. */
  public static final class NeedDeal extends Need { public final Side side; public final int count;
    /** Where the deal is made, the deals used before it and the cards given back: the service signs them. */
    public final String place, used, back; /** The last roll used, or -1 ({@link #ROLLS}). */ public final int rolls;
    NeedDeal(Side s, int n, String place, String used, String back, int rolls) { this('H', s, n, place, used, back, rolls); }
    NeedDeal(char p, Side s, int n, String place, String used, String back, int rolls) { super(p, "hidden hands: a deal of " + n + " " + p + " to " + s + " is needed"); side = s; count = n; this.place = place; this.used = used; this.back = back; this.rolls = rolls; } }
  /** These cards shown (k: owner's computer reveals its own; another's through the service, for a rule). */
  public static final class NeedReveal extends Need { public final List<Integer> ks; public final List<Side> owners; public final String reason;
    NeedReveal(List<Integer> ks, List<Side> owners, String reason) { this('H', ks, owners, reason); }
    NeedReveal(char p, List<Integer> ks, List<Side> owners, String reason) { super(p, "hidden hands: " + p + " cards " + ks + " must be shown"); this.ks = ks; this.owners = owners; this.reason = reason; } }
  /** These shown cards given back to the service's deck: {k, card, salt}. */
  public static final class NeedBack extends Need { public final List<String[]> cards;
    NeedBack(List<String[]> c) { this('H', c); }
    NeedBack(char p, List<String[]> c) { super(p, "hidden hands: " + c.size() + " " + p + " cards must go back to the deck"); cards = c; } }

  /** A deal as an action records it: "d!seat!slots!sig". */
  public static String dealText(int d, String seat, List<Hands.Slot> slots, String sig) { return d + "!" + seat + "!" + Hands.wire(slots) + "!" + sig; }
  /** A shown card as an action records it: "k!card!salt". */
  public static String revealText(int k, String card, String salt) { return k + "!" + card + "!" + salt; }

  // ---------------------------------------------------------------- applying an action

  /** Before the rules: check the action's deals, and turn every held card it reveals into the card it is. */
  void begin(Game g, Action a) {
    others = new EnumMap<>(Side.class); heldBefore = new HashMap<>(); unusedNow = 0; tookNow = new ArrayList<>();
    Side actor = a.type == Action.Type.NOTE || a.type == Action.Type.OVERRIDE || g.decision == null ? null : g.decision.side;   // (a note or a change of the rules names any side: no card is shown on its word)
    pending = new ArrayDeque<>(); backNow = a.hback; faceUp = new HashMap<>();
    String hash = Fair.actionHash(a.core());
    int d0 = lastDeal; Set<Integer> dealtNow = new HashSet<>();
    for (String t : a.hdeals) {
      String[] f = t.split("!", 4);
      if (f.length != 4) throw new IllegalArgumentException("hidden hands: bad deal");
      int d = Integer.parseInt(f[0]); Side s = Side.valueOf(f[1]); List<Hands.Slot> sl = Hands.unwire(f[2]);
      if (d <= d0 || sl.isEmpty()) throw new IllegalArgumentException("hidden hands: deal " + d + " out of order");
      for (Hands.Slot x : sl) { if (slots.containsKey(x.k) || !dealtNow.add(x.k)) throw new IllegalArgumentException("hidden hands: card " + x.k + " dealt twice"); }
      if (verify && !proof && !Hands.dealSigned(module, gameId, d, hash, seat(s), sl, f[3])) throw new IllegalArgumentException("hidden hands: deal " + d + " does not check out");
      d0 = d; pending.add(new Object[] { d, s, sl, new int[1], hash, f[3] });   // (with proof its signature is checked as it is drawn: draw)
    }
    for (String t : a.hreveals) {
      String[] f = t.split("!", 3);
      if (f.length != 3) throw new IllegalArgumentException("hidden hands: bad reveal");
      int k = Integer.parseInt(f[0]); Card c = Card.valueOf(f[1]);
      if (c.isHidden()) throw new IllegalArgumentException("hidden hands: card " + k + " is not a card");
      if (dealtNow.contains(k)) { faceUp.put(k, new String[] { f[1], f[2] }); continue; }   // dealt by this action: drawn face up
      Card ph = standIn(k);
      if (ph == null) throw new IllegalArgumentException("hidden hands: card " + k + " is not held");
      if (!slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), f[1], f[2]))) throw new IllegalArgumentException("hidden hands: card " + k + " does not match what was dealt");
      live.remove(ph); shown.put(k, new String[] { f[1], f[2] });
      g.swapCard(ph, c);
      if (owner.get(k) != actor) others.computeIfAbsent(owner.get(k), x -> new ArrayList<>()).add(c);
    }
    for (Map.Entry<Side, List<Card>> e : others.entrySet()) for (Card c : e.getValue()) heldBefore.put(c, Collections.frequency(g.hands.get(e.getKey()), c));
    if (dragons != null) dragons.begin(g, a, actor);
    else if (!a.ddeals.isEmpty() || !a.dreveals.isEmpty() || a.dback != null) throw new IllegalArgumentException("hidden hands: no Dragon pile");
  }
  /** Cards a rule of this action took from a hand at random (Wild Winds), each "SIDE:CARD": one may come back as a card
   *  of the same name, so the hand's count alone does not show that it was taken. */
  transient List<String> tookNow = new ArrayList<>();
  void took(Side s, Card c) { if (tookNow != null) tookNow.add(s + ":" + c); }
  /** The stand-in held for card k, or null. */
  Card standIn(int k) { for (Map.Entry<Card, Integer> e : live.entrySet()) if (e.getValue() == k) return e.getKey(); return null; }

  /** A card drawn for side s: the next card of this action's deal to s (its stand-in, or the card itself when the action
   *  shows it as it is drawn). */
  Card draw(Game g, Side s, int want) {
    if (s == null) throw new IllegalStateException("hidden hands: a draw without its seat");
    Object[] d = pending.peek();
    if (d == null || d[1] != s) throw new NeedDeal(s, Math.max(1, want), place, Hands.numberText(used), Hands.numberText(back), rolls);
    @SuppressWarnings("unchecked") List<Hands.Slot> sl = (List<Hands.Slot>) d[2]; int[] next = (int[]) d[3];
    if (next[0] == 0 && proof) {   // the deal was made here in the game, from this deck, for this action
      if (verify && !Hands.dealSigned(module, gameId, (Integer) d[0], place, (String) d[4], seat(s), sl, Hands.numberText(used), Hands.numberText(back), rolls, (String) d[5]))
        throw new IllegalArgumentException("hidden hands: deal " + d[0] + " does not check out");
      unusedNow += (Integer) d[0] - lastDeal - 1;
    }
    Hands.Slot x = sl.get(next[0]++);
    if (next[0] >= sl.size()) { pending.remove(); lastDeal = (Integer) d[0]; used.add(lastDeal); }
    slots.put(x.k, x); owner.put(x.k, s);
    String[] up = faceUp.remove(x.k);
    if (up != null) {   // shown as it is drawn (no CCSB card is; kept as CCN and Neptune have it)
      if (!x.fp.equals(Hands.fingerprint(context(x.k, s), up[0], up[1]))) throw new IllegalArgumentException("hidden hands: card " + x.k + " does not match what was dealt");
      shown.put(x.k, up);
      return Card.valueOf(up[0]);
    }
    for (Card c : Card.values()) if (c.isHidden() && !live.containsKey(c)) { live.put(c, x.k); return c; }
    throw new IllegalStateException("hidden hands: more hidden cards than stand-ins");
  }

  /** The discards go back into the deck: the service must have them back first. */
  void reshuffle(Game g) {
    // a card discarded by this same step is still face down here: shown first, or the cards given back would change once it is (31 Dec 2026)
    List<Integer> down = new ArrayList<>(); List<Side> whose = new ArrayList<>();
    for (Card c : g.discard) if (c.isHidden() && live.containsKey(c)) { down.add(live.get(c)); whose.add(owner.get(live.get(c))); }
    if (!down.isEmpty()) throw new NeedReveal(down, whose, "a card leaves the hand");
    List<String[]> give = new ArrayList<>(); Set<Integer> used = new HashSet<>();
    for (Card c : g.discard) for (Map.Entry<Integer, String[]> e : shown.entrySet())
      if (!back.contains(e.getKey()) && !used.contains(e.getKey()) && e.getValue()[0].equals(c.name()) && !live.containsValue(e.getKey()) && !inHand(g, e.getKey(), c)) {
        used.add(e.getKey()); give.add(new String[] { String.valueOf(e.getKey()), e.getValue()[0], e.getValue()[1] }); break; }
    if (give.isEmpty()) return;
    StringBuilder ks = new StringBuilder(); for (String[] x : give) { if (ks.length() > 0) ks.append(','); ks.append(x[0]); }
    if (!ks.toString().equals(backNow)) throw new NeedBack(give);
    for (String[] x : give) back.add(Integer.parseInt(x[0]));
    backNow = null;
  }
  /** Shown card k is still one of the copies of c held in a hand (shown there, not yet played). */
  private boolean inHand(Game g, int k, Card c) {
    Side s = owner.get(k); if (s == null || !g.hands.get(s).contains(c)) return false;
    int held = Collections.frequency(g.hands.get(s), c), later = 0;   // the hand's copies are the latest shown copies of c owned by s
    for (Map.Entry<Integer, String[]> e : shown.descendingMap().entrySet()) if (owner.get(e.getKey()) == s && e.getValue()[0].equals(c.name()) && !back.contains(e.getKey())) { if (e.getKey() == k) return later < held; later++; }
    return false;
  }

  /** After the rules: every deal used, and every hidden card still in its owner's hand. */
  void end(Game g) {
    if (!pending.isEmpty()) throw new IllegalArgumentException("hidden hands: a deal was not used");
    if (!faceUp.isEmpty()) throw new IllegalArgumentException("hidden hands: a card shown that was not drawn");
    if (backNow != null) throw new IllegalArgumentException("hidden hands: cards given back without a reshuffle");
    for (Map.Entry<Side, List<Card>> e : others.entrySet()) for (Card c : e.getValue())
      if (heldBefore.get(c) - Collections.frequency(g.hands.get(e.getKey()), c) + Collections.frequency(tookNow, e.getKey() + ":" + c) < Collections.frequency(e.getValue(), c)) throw new IllegalArgumentException("hidden hands: a card of the other side shown that no rule takes");
    List<Integer> ks = new ArrayList<>(); List<Side> who = new ArrayList<>();
    for (Map.Entry<Card, Integer> e : live.entrySet()) {
      Side s = owner.get(e.getValue());
      if (!g.holds(s, e.getKey())) { ks.add(e.getValue()); who.add(s); }   // (the hand, or Order One Unit's two cards to choose from)
    }
    if (!ks.isEmpty()) throw new NeedReveal(ks, who, "a card leaves the hand");
    if (dragons != null) dragons.end(g);
    pending = null; faceUp = null;
  }

  // ---------------------------------------------------------------- the Dragon cards: a second pile

  /** The Dragon cards of a game started with {@link #DRAGONS}: dealt by a second service game tied to the first (one deck
   *  per service game), held as stand-ins X01..X40 ({@link Dragon#isHidden()}) until shown, as the Command cards above.
   *  Every deal is signed with the game's place, the Dragon deals used and the Dragon cards given back. A Dragon card
   *  leaves a hand only by being played or discarded by its owner (who shows it); none is taken by a rule. */
  final class DragonPile {
    final String gameId;
    final EnumMap<Dragon, Integer> live = new EnumMap<>(Dragon.class);
    final TreeMap<Integer, Hands.Slot> slots = new TreeMap<>();
    final TreeMap<Integer, Side> owner = new TreeMap<>();
    final TreeMap<Integer, String[]> shown = new TreeMap<>();
    final TreeSet<Integer> back = new TreeSet<>();
    int lastDeal;
    final TreeSet<Integer> used = new TreeSet<>();
    private transient Deque<Object[]> pending;   // {d, Side, List<Slot>, int[] next, action hash, signature}
    private transient String backNow;
    private transient Map<Side, List<Dragon>> others; private transient Map<String, Integer> heldBefore;

    DragonPile(String gameId) { this.gameId = gameId; }
    void copyTo(DragonPile h) { h.live.putAll(live); h.slots.putAll(slots); h.owner.putAll(owner); h.shown.putAll(shown); h.back.addAll(back); h.lastDeal = lastDeal; h.used.addAll(used); }
    String context(int k, Side s) { return Hands.context(module, gameId, k, seat(s)); }
    Dragon standIn(int k) { for (Map.Entry<Dragon, Integer> e : live.entrySet()) if (e.getValue() == k) return e.getKey(); return null; }

    void begin(Game g, Action a, Side actor) {
      pending = new ArrayDeque<>(); backNow = a.dback; others = new EnumMap<>(Side.class); heldBefore = new HashMap<>();
      String hash = Fair.actionHash(a.core());
      int d0 = lastDeal; Set<Integer> dealtNow = new HashSet<>();
      for (String t : a.ddeals) {
        String[] f = t.split("!", 4);
        if (f.length != 4) throw new IllegalArgumentException("hidden hands: bad Dragon deal");
        int d = Integer.parseInt(f[0]); Side s = Side.valueOf(f[1]); List<Hands.Slot> sl = Hands.unwire(f[2]);
        if (d <= d0 || sl.isEmpty()) throw new IllegalArgumentException("hidden hands: Dragon deal " + d + " out of order");
        for (Hands.Slot x : sl) if (slots.containsKey(x.k) || !dealtNow.add(x.k)) throw new IllegalArgumentException("hidden hands: Dragon card " + x.k + " dealt twice");
        d0 = d; pending.add(new Object[] { d, s, sl, new int[1], hash, f[3] });   // (its signature is checked as it is drawn: draw)
      }
      for (String t : a.dreveals) {
        String[] f = t.split("!", 3);
        if (f.length != 3) throw new IllegalArgumentException("hidden hands: bad Dragon reveal");
        int k = Integer.parseInt(f[0]); Dragon c;
        try { c = Dragon.valueOf(f[1]); } catch (IllegalArgumentException e) { throw new IllegalArgumentException("hidden hands: Dragon card " + k + " is not a card"); }
        Dragon ph = standIn(k);
        if (ph == null || c.isHidden()) throw new IllegalArgumentException("hidden hands: Dragon card " + k + " is not held");
        if (!slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), f[1], f[2]))) throw new IllegalArgumentException("hidden hands: Dragon card " + k + " does not match what was dealt");
        live.remove(ph); shown.put(k, new String[] { f[1], f[2] });
        g.swapDragon(ph, c);
        if (owner.get(k) != actor) others.computeIfAbsent(owner.get(k), x -> new ArrayList<>()).add(c);
      }
      for (Map.Entry<Side, List<Dragon>> e : others.entrySet()) for (Dragon c : e.getValue()) heldBefore.put(e.getKey() + ":" + c, Collections.frequency(g.dragonHands.get(e.getKey()), c));
    }

    Dragon draw(Game g, Side s, int want) {
      if (s == null) throw new IllegalStateException("hidden hands: a Dragon draw without its seat");
      Object[] d = pending.peek();
      if (d == null || d[1] != s) throw new NeedDeal('D', s, Math.max(1, want), place, Hands.numberText(used), Hands.numberText(back), rolls);
      @SuppressWarnings("unchecked") List<Hands.Slot> sl = (List<Hands.Slot>) d[2]; int[] next = (int[]) d[3];
      if (next[0] == 0) {   // the deal was made here in the game, from this deck, for this action
        if (verify && !Hands.dealSigned(module, gameId, (Integer) d[0], place, (String) d[4], seat(s), sl, Hands.numberText(used), Hands.numberText(back), rolls, (String) d[5]))
          throw new IllegalArgumentException("hidden hands: Dragon deal " + d[0] + " does not check out");
        unusedNow += (Integer) d[0] - lastDeal - 1;
      }
      Hands.Slot x = sl.get(next[0]++);
      if (next[0] >= sl.size()) { pending.remove(); lastDeal = (Integer) d[0]; used.add(lastDeal); }
      slots.put(x.k, x); owner.put(x.k, s);
      for (Dragon c : Dragon.values()) if (c.isHidden() && !live.containsKey(c)) { live.put(c, x.k); return c; }
      throw new IllegalStateException("hidden hands: more hidden Dragon cards than stand-ins");
    }

    /** The Dragon discards go back into the Dragon deck: the service must have them back first. */
    void reshuffle(Game g) {
      List<Integer> down = new ArrayList<>(); List<Side> whose = new ArrayList<>();
      for (Dragon c : g.dragonDiscard) if (c.isHidden() && live.containsKey(c)) { down.add(live.get(c)); whose.add(owner.get(live.get(c))); }
      if (!down.isEmpty()) throw new NeedReveal('D', down, whose, "a card leaves the hand");
      List<String[]> give = new ArrayList<>(); Set<Integer> taken = new HashSet<>();
      for (Dragon c : g.dragonDiscard) for (Map.Entry<Integer, String[]> e : shown.entrySet())
        if (!back.contains(e.getKey()) && !taken.contains(e.getKey()) && e.getValue()[0].equals(c.name()) && !inHand(g, e.getKey(), c)) {
          taken.add(e.getKey()); give.add(new String[] { String.valueOf(e.getKey()), e.getValue()[0], e.getValue()[1] }); break; }
      if (give.isEmpty()) return;
      StringBuilder ks = new StringBuilder(); for (String[] x : give) { if (ks.length() > 0) ks.append(','); ks.append(x[0]); }
      if (!ks.toString().equals(backNow)) throw new NeedBack('D', give);
      for (String[] x : give) back.add(Integer.parseInt(x[0]));
      backNow = null;
    }
    /** Shown card k is still one of the copies of c in a hand (Ninja Thief takes a card back from the discards). */
    private boolean inHand(Game g, int k, Dragon c) {
      Side s = owner.get(k); if (s == null) return false;
      for (Side h : Side.values()) {
        int held = Collections.frequency(g.dragonHands.get(h), c); if (held == 0) continue;
        int later = 0;   // the hand's copies are the latest shown copies of c
        for (Map.Entry<Integer, String[]> e : shown.descendingMap().entrySet()) if (e.getValue()[0].equals(c.name()) && !back.contains(e.getKey())) { if (e.getKey() == k) return later < held; later++; }
      }
      return false;
    }

    void end(Game g) {
      if (!pending.isEmpty()) throw new IllegalArgumentException("hidden hands: a Dragon deal was not used");
      if (backNow != null) throw new IllegalArgumentException("hidden hands: Dragon cards given back without a reshuffle");
      for (Map.Entry<Side, List<Dragon>> e : others.entrySet()) for (Dragon c : new LinkedHashSet<>(e.getValue()))
        if (heldBefore.get(e.getKey() + ":" + c) - Collections.frequency(g.dragonHands.get(e.getKey()), c) < Collections.frequency(e.getValue(), c)) throw new IllegalArgumentException("hidden hands: a Dragon card of the other side shown that no rule takes");
      List<Integer> ks = new ArrayList<>(); List<Side> who = new ArrayList<>();
      for (Map.Entry<Dragon, Integer> e : live.entrySet()) {
        Side s = owner.get(e.getValue());
        if (!g.dragonHands.get(s).contains(e.getKey())) { ks.add(e.getValue()); who.add(s); }
      }
      if (!ks.isEmpty()) throw new NeedReveal('D', ks, who, "a card leaves the hand");
      pending = null;
    }

    void publishFrom(Game g, Map<Integer, String[]> m) {
      for (Map.Entry<Dragon, Integer> e : new ArrayList<>(live.entrySet())) {
        int k = e.getValue(); String[] c = m.get(k);
        if (c == null) throw new IllegalArgumentException("hidden hands: Dragon card " + k + " is not among the published cards");
        Dragon real;
        try { real = Dragon.valueOf(c[0]); } catch (IllegalArgumentException x) { throw new IllegalArgumentException("hidden hands: Dragon card " + k + " is not a card"); }
        if (real.isHidden() || !slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), c[0], c[1]))) throw new IllegalArgumentException("hidden hands: Dragon card " + k + " does not match what was dealt");
        live.remove(e.getKey()); shown.put(k, c); g.swapDragon(e.getKey(), real);
      }
    }

    /** The card a stand-in is, as this computer knows it, else the stand-in. */
    Dragon seen(Dragon c) {
      if (c == null || !c.isHidden() || dragonOpener == null) return c;
      Integer k = live.get(c); if (k == null) return c;
      if (!omniscient && viewer != owner.get(k) && viewer != null) return c;
      String[] o = dragonOpener.apply(k);
      return o != null && slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), o[0], o[1])) ? Dragon.valueOf(o[0]) : c;
    }
    List<Dragon> seen(List<Dragon> l) {
      boolean any = false; for (Dragon c : l) if (c.isHidden()) { any = true; break; }
      if (!any) return l;
      List<Dragon> out = new ArrayList<>(l.size()); for (Dragon c : l) out.add(seen(c)); return out;
    }
    boolean revealOwn(Action a, NeedReveal n) {
      boolean all = true;
      for (int k : n.ks) {
        String[] o = dragonOpener == null ? null : dragonOpener.apply(k);
        if (o != null && slots.containsKey(k) && slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), o[0], o[1]))) a.withReveal('D', revealText(k, o[0], o[1]));
        else all = false;
      }
      return all;
    }
    List<Hands.Slot> held(Side s) { List<Hands.Slot> l = new ArrayList<>(); for (int k : live.values()) if (owner.get(k) == s) l.add(slots.get(k)); l.sort(Comparator.comparingInt(x -> x.k)); return l; }
    @Override public String toString() { return "D:" + live + "|" + shown.keySet() + "|" + back + "|" + Hands.numberText(used); }
  }

  // ---------------------------------------------------------------- the game over: every card published

  /** The table note that records every card once the service has published them (the game is over):
   *  "NOTE|HANDS|side|k!card!salt;..". Saves and logs then carry every card, so replays, films and reports show them
   *  without the service (as CCN UE, PR 264). */
  public static final String PUBLISH = "HANDS";
  /** The publish note's text: every card dealt. cards: k to {card, salt}. */
  public static String publishText(Map<Integer, String[]> cards) {
    StringBuilder b = new StringBuilder();
    for (Map.Entry<Integer, String[]> c : new TreeMap<>(cards).entrySet()) {
      if (b.length() > 0) b.append(';');
      b.append(revealText(c.getKey(), c.getValue()[0], c.getValue()[1]));
    }
    return b.toString();
  }
  static Map<Integer, String[]> parsePublish(String text) {
    Map<Integer, String[]> m = new HashMap<>();
    if (text == null || text.isEmpty()) return m;
    for (String e : text.split(";")) {
      String[] f = e.split("!", 3);
      if (f.length != 3) throw new IllegalArgumentException("hidden hands: bad published card");
      m.put(Integer.parseInt(f[0]), new String[] { f[1], f[2] });
    }
    return m;
  }
  /** Every card in a recorded history's publish note, as an opener (null if it has none): replays then show them all. */
  static IntFunction<String[]> publishedIn(List<String> encoded) {
    Map<Integer, String[]> all = null;
    for (String e : encoded) if (e.startsWith("NOTE|" + PUBLISH + "|")) all = parsePublish(Action.decode(e).arg(2));
    if (all == null) return null;
    final Map<Integer, String[]> m = all;
    return m::get;
  }
  /** Applies a publish note: each card still hidden is checked against what was dealt and turned into the card it is. */
  void publish(Game g, String text) {
    Map<Integer, String[]> m = parsePublish(text);
    for (Map.Entry<Card, Integer> e : new ArrayList<>(live.entrySet())) {
      int k = e.getValue(); String[] c = m.get(k);
      if (c == null) throw new IllegalArgumentException("hidden hands: card " + k + " is not among the published cards");
      Card real;
      try { real = Card.valueOf(c[0]); } catch (IllegalArgumentException x) { throw new IllegalArgumentException("hidden hands: card " + k + " is not a card"); }
      if (real.isHidden() || !slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), c[0], c[1]))) throw new IllegalArgumentException("hidden hands: card " + k + " does not match what was dealt");
      live.remove(e.getKey()); shown.put(k, c); g.swapCard(e.getKey(), real);
    }
    published = true;
  }
  /** The cards have been published into the game (state). */
  boolean published;
  /** The table note that records every Dragon card once the service has published them: "NOTE|HANDSD|side|k!card!salt;..". */
  public static final String PUBLISH_D = "HANDSD";
  static IntFunction<String[]> publishedDragonsIn(List<String> encoded) {
    Map<Integer, String[]> all = null;
    for (String e : encoded) if (e.startsWith("NOTE|" + PUBLISH_D + "|")) all = parsePublish(Action.decode(e).arg(2));
    if (all == null) return null;
    final Map<Integer, String[]> m = all;
    return m::get;
  }
  /** Applies a Dragon publish note (the Command cards' note comes first). */
  void publishDragons(Game g, String text) { if (dragons != null && !dragonsPublished) { dragons.publishFrom(g, parsePublish(text)); dragonsPublished = true; } }
  boolean dragonsPublished;

  // ---------------------------------------------------------------- this computer's fresh actions

  /** The game went on after this action asked the service for something: its deals are for another place now, so they are
   *  dropped and asked for again (with the cards shown as they were dealt). */
  static void askAgain(Game g, Action a) {
    String now = g.hh == null ? Hands.OPENING : g.hh.place;
    if (a.askedAt != null && !a.askedAt.equals(now)) {
      Set<String> dealt = new HashSet<>(); for (String d : a.hdeals) for (Hands.Slot x : Hands.unwire(d.split("!", 4)[2])) dealt.add(String.valueOf(x.k));
      a.hreveals.removeIf(x -> dealt.contains(x.substring(0, x.indexOf('!')))); a.hdeals.clear(); a.hback = null;
      a.ddeals.clear(); a.dback = null;   // (no Dragon card is drawn face up)
    }
    a.askedAt = now;
  }
  /** Readies a fresh action of this computer's player: the hidden card it names (a card played, chosen or used to react)
   *  is revealed from this computer's own cards. */
  public static Action prepare(Game g, Action a) {
    HiddenHands h = g.hh;
    if (h != null && h.proof) askAgain(g, a);
    if (h != null && h.dragons != null && h.dragonOpener != null && h.viewer != null) prepareDragon(g, h, a);
    if (h == null || h.opener == null || h.viewer == null) return a;
    Decision d = g.decision;
    Card named = null;
    try {
      if (a.type == Action.Type.PLAY_CARD || a.type == Action.Type.CHOOSE_CARD) named = a.arg(0) == null ? null : Card.valueOf(a.arg(0));
      else if (a.type == Action.Type.RESPOND) named = cardOfResponse(a.arg(0));
    } catch (IllegalArgumentException e) { named = null; }
    if (named == null || named.isHidden()) return a;
    Side me = h.viewer;
    if (a.type == Action.Type.CHOOSE_CARD && me == g.active && !g.drawChoice.contains(named)) {   // Order One Unit: the card kept stays hidden (its stand-in named)
      for (Card c : g.drawChoice) if (c.isHidden() && h.seen(c) == named) { a.args.set(0, c.name()); return a; }
      return a;
    }
    if (g.hands.get(me).contains(named)) return a;   // shown already
    for (Card c : g.hands.get(me)) if (c.isHidden() && h.seen(c) == named) {
      int k = h.live.get(c); String[] o = h.opener.apply(k);
      a.withReveal(revealText(k, o[0], o[1])); return a;
    }
    return a;
  }
  /** A Dragon card the action plays or discards (DRAGON|card.., DRAGON|DRAGON:card.., a reaction or a card before the
   *  roll named in a RESPOND) is shown from this computer's own Dragon cards. */
  private static void prepareDragon(Game g, HiddenHands h, Action a) {
    if (a.type != Action.Type.DRAGON && a.type != Action.Type.RESPOND) return;
    Dragon named = dragonNamed(a.arg(0));
    if (named == null) return;
    List<Dragon> mine = g.dragonHands.get(h.viewer);
    if (mine.contains(named)) return;   // shown already
    for (Dragon c : mine) if (c.isHidden() && h.dragons.seen(c) == named) {
      int k = h.dragons.live.get(c); String[] o = h.dragonOpener.apply(k);
      a.withReveal('D', revealText(k, o[0], o[1])); return;
    }
  }
  /** The Dragon card an option names ("CARD" or "DRAGON:CARD"), or null. */
  static Dragon dragonNamed(String o) {
    if (o == null) return null;
    if (o.startsWith("DRAGON:")) o = o.substring(7);
    try { Dragon d = Dragon.valueOf(o); return d.isHidden() ? null : d; } catch (IllegalArgumentException e) { return null; }
  }
  /** The card a reaction plays (First Strike), or null. */
  static Card cardOfResponse(String r) { return "FIRST_STRIKE".equals(r) ? Card.FIRST_STRIKE : null; }
  /** Adds to the action the reveals of this computer's own cards among those needed; true when no other is needed. */
  public static boolean revealOwn(Game g, Action a, NeedReveal n) {
    if (n.pile == 'D') return g.hh != null && g.hh.dragons != null && g.hh.dragons.revealOwn(a, n);
    HiddenHands h = g.hh; boolean all = true;
    for (int k : n.ks) {
      String[] o = h == null || h.opener == null ? null : h.opener.apply(k);
      if (o != null && h.slots.containsKey(k) && h.slots.get(k).fp.equals(Hands.fingerprint(h.context(k, h.owner.get(k)), o[0], o[1]))) a.withReveal(revealText(k, o[0], o[1]));
      else all = false;
    }
    return all;
  }

  // ---------------------------------------------------------------- views

  /** The card a stand-in is, as this computer knows it (its own cards; every card once published), else the stand-in. */
  Card seen(Card c) {
    if (c == null || !c.isHidden() || opener == null) return c;
    Integer k = live.get(c); if (k == null) return c;
    if (!omniscient && viewer != owner.get(k) && viewer != null) return c;
    String[] o = opener.apply(k);
    return o != null && slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), o[0], o[1])) ? Card.valueOf(o[0]) : c;
  }
  List<Card> seen(List<Card> l) {
    boolean any = false; for (Card c : l) if (c.isHidden()) { any = true; break; }
    if (!any) return l;
    List<Card> out = new ArrayList<>(l.size()); for (Card c : l) out.add(seen(c)); return out;
  }
  int kOf(Card ph) { Integer k = live.get(ph); return k == null ? -1 : k; }
  List<Hands.Slot> held(Side s) { List<Hands.Slot> l = new ArrayList<>(); for (int k : live.values()) if (owner.get(k) == s) l.add(slots.get(k)); l.sort(Comparator.comparingInt(x -> x.k)); return l; }
  Map<Integer, String[]> shownCards() { return Collections.unmodifiableMap(shown); }

  /** A public digest of the hidden state (stand-ins and their numbers; the cards shown). */
  @Override public String toString() { return live + "|" + shown.keySet() + "|" + back + "|" + lastDeal + (proof ? "|" + Hands.numberText(used) + "@" + place : "") + (published ? "|published" : "") + (dragons == null ? "" : "/" + dragons + (dragonsPublished ? "|published" : "")); }
}
