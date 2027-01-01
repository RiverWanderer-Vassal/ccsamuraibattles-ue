// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.GameError;
import ccue.engine.Side;
import ccue.ui.ManifestPrivacy;
import ccsbue.engine.*;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.*;
import javax.swing.*;

/**
 * Core's card manifest privacy test (core v0.212.1; Mark, 31 Dec 2026: "it is absolutely essential that manifest feature
 * does not reveal any information to a player or observer that is not known to them") on Samurai Battles' manifest. At
 * many points of many random games, for every viewer the game has: each player of a two-player game (also by email: the
 * same seat between moves), an observer, one person playing both sides with hands hidden, pass and play (nobody pressed,
 * and the deciding side pressed), Power of Three (drawn cards unseen until the side's turn) and the CDG Solo System (the
 * display's face-down cards). Two checks from core's ManifestPrivacy: (1) no card shown in more places than the viewer
 * knows of (own hand as the rules let him see it, Dragon cards of his own side, the card in play, both discard piles since
 * the last reshuffle; worked out here from the game, not by the manifest's code), and (2) dealing the cards the viewer
 * can't know differently (both decks, the hands and Dragon cards he can't see, a CDG display's face-down cards) changes
 * not one character of the list. Run under xvfb-run (pass and play needs a showing window) with
 * -cp "$V/*:build/mod:build/harness"; prints ALL OK.
 */
public final class ManifestPrivacyCheck {
  static Field F_DECK, F_HANDS, F_DDECK, F_DHANDS, F_CARD, F_GATE;
  static Constructor<Solo.Slotted> SLOT;
  @SuppressWarnings("unchecked") static List<Card> deck(Game g) throws Exception { return (List<Card>) F_DECK.get(g); }
  @SuppressWarnings("unchecked") static List<Card> hand(Game g, Side s) throws Exception { return ((EnumMap<Side, List<Card>>) F_HANDS.get(g)).get(s); }
  @SuppressWarnings("unchecked") static List<Dragon> ddeck(Game g) throws Exception { return (List<Dragon>) F_DDECK.get(g); }
  @SuppressWarnings("unchecked") static List<Dragon> dhand(Game g, Side s) throws Exception { return ((EnumMap<Side, List<Dragon>>) F_DHANDS.get(g)).get(s); }

  /** Who is looking: which sides he acts for, and how the game shows hands to him. */
  enum Kind { PLAYER, OBSERVER, SOLO_HIDDEN, PASS_PLAY }

  static Controller seat(Standalone s0, Set<Side> mine, boolean observer) {
    return new Controller() {
      public Game game() { return s0.game(); }
      public boolean canAct(Side x) { return mine.contains(x); }
      public Side viewSide() { return mine.size() == 1 ? mine.iterator().next() : Side.BOTTOM; }
      public void act(ccsbue.engine.Action x) { }
      public void requestUndo() { }
      public void requestOverride(ccsbue.engine.Action x) { }
      @Override public boolean isObserver() { return observer; }
      @Override public boolean isHotSeat() { return !observer; }
    };
  }

  /** The side whose cards one person playing both sides may look at now (the rules: the side deciding, else the active side). */
  static Side deciding(Game g) {
    Decision d = g.decision();
    if (d != null && d.side != null) return d.side;
    return g.active();
  }

  /** The Command cards of side s that this viewer knows of, by the rules (never by the manifest's code). */
  static List<Card> knownHand(Game g, Side s, Set<Side> sees) throws Exception {
    List<Card> out = new ArrayList<>();
    if (g.solo != null && g.solo.mode == Solo.Mode.CDG) {   // the display's face-up cards lie open on the table
      for (List<Solo.Slotted> slot : g.solo.display.get(s)) for (Solo.Slotted x : slot) if (x.up) out.add(x.card);
      return out;
    }
    if (!sees.contains(s)) return out;
    if (g.solo != null && g.solo.mode == Solo.Mode.PO3 && !Boolean.TRUE.equals(g.solo.seen.get(s))) {   // drawn cards unseen until the side's turn
      Card k = g.solo.kept.get(s); if (k != null && hand(g, s).contains(k)) out.add(k);
      Decision d = g.decision();
      if (d != null && d.side == s && d.options.contains("FIRST_STRIKE")) for (Card c : hand(g, s)) if (c == Card.FIRST_STRIKE && k != c) out.add(c);
      return out;
    }
    out.addAll(hand(g, s));
    return out;
  }
  static boolean knowsDragons(Game g, Side s, Set<Side> sees) { return sees.contains(s) || g.solo != null && g.solo.mode == Solo.Mode.CDG; }

  static Map<String, Integer> known(Game g, Set<Side> sees) throws Exception {
    Map<String, Integer> k = new HashMap<>();
    for (Side s : Side.values()) {
      for (Card c : knownHand(g, s, sees)) k.merge(I18n.card(c), 1, Integer::sum);
      if (knowsDragons(g, s, sees)) for (Dragon c : dhand(g, s)) k.merge(I18n.dragon(c), 1, Integer::sum);
    }
    if (g.played() != null) k.merge(I18n.card(g.played()), 1, Integer::sum);
    for (Card c : g.discardPile()) k.merge(I18n.card(c), 1, Integer::sum);
    for (Dragon c : g.dragonDiscardPile()) k.merge(I18n.dragon(c), 1, Integer::sum);
    return k;
  }

  /** Deal again every card the viewer can't know; the second Runnable puts everything back. */
  static Runnable[] redeal(Game g, Set<Side> sees, long seed) throws Exception {
    List<Card> d = deck(g); List<Card> dOld = new ArrayList<>(d);
    List<Dragon> dd = ddeck(g); List<Dragon> ddOld = new ArrayList<>(dd);
    Map<Side, List<Card>> hOld = new EnumMap<>(Side.class); Map<Side, List<Dragon>> dhOld = new EnumMap<>(Side.class);
    Map<Side, List<List<Solo.Slotted>>> dispOld = new EnumMap<>(Side.class);
    boolean cdg = g.solo != null && g.solo.mode == Solo.Mode.CDG;
    for (Side s : Side.values()) {
      hOld.put(s, new ArrayList<>(hand(g, s))); dhOld.put(s, new ArrayList<>(dhand(g, s)));
      if (cdg) { List<List<Solo.Slotted>> c = new ArrayList<>(); for (List<Solo.Slotted> slot : g.solo.display.get(s)) c.add(new ArrayList<>(slot)); dispOld.put(s, c); }
    }
    Runnable deal = () -> { try {
      Random r = new Random(seed);
      // Command cards
      List<Card> pool = new ArrayList<>(d);
      Map<Side, List<Card>> keep = new EnumMap<>(Side.class);
      for (Side s : Side.values()) {
        List<Card> kn = new ArrayList<>(knownHand(g, s, sees)); keep.put(s, kn);
        if (cdg) { for (List<Solo.Slotted> slot : g.solo.display.get(s)) for (Solo.Slotted x : slot) if (!x.up) pool.add(x.card); }
        else { List<Card> rest = new ArrayList<>(hand(g, s)); for (Card c : kn) rest.remove(c); pool.addAll(rest); }
      }
      Collections.shuffle(pool, r); int i = 0;
      for (Side s : Side.values()) {
        if (cdg) {
          List<Card> all = new ArrayList<>();
          for (List<Solo.Slotted> slot : g.solo.display.get(s)) for (int j = 0; j < slot.size(); j++) {
            if (!slot.get(j).up) slot.set(j, SLOT.newInstance(pool.get(i++), false));
            all.add(slot.get(j).card);
          }
          List<Card> h = hand(g, s); h.clear(); h.addAll(all);
        } else {
          List<Card> h = hand(g, s); List<Card> kn = new ArrayList<>(keep.get(s));
          for (int j = 0; j < h.size(); j++) { if (kn.remove(h.get(j))) continue; h.set(j, pool.get(i++)); }
        }
      }
      for (int j = 0; j < d.size(); j++) d.set(j, pool.get(i++));
      // Dragon cards
      List<Dragon> dpool = new ArrayList<>(dd);
      for (Side s : Side.values()) if (!knowsDragons(g, s, sees)) dpool.addAll(dhand(g, s));
      Collections.shuffle(dpool, r); int k = 0;
      for (Side s : Side.values()) if (!knowsDragons(g, s, sees)) { List<Dragon> h = dhand(g, s); for (int j = 0; j < h.size(); j++) h.set(j, dpool.get(k++)); }
      for (int j = 0; j < dd.size(); j++) dd.set(j, dpool.get(k++));
    } catch (Exception e) { throw new RuntimeException(e); } };
    Runnable undo = () -> { try {
      d.clear(); d.addAll(dOld); dd.clear(); dd.addAll(ddOld);
      for (Side s : Side.values()) {
        List<Card> h = hand(g, s); h.clear(); h.addAll(hOld.get(s));
        List<Dragon> dh = dhand(g, s); dh.clear(); dh.addAll(dhOld.get(s));
        if (cdg) { List<List<Solo.Slotted>> disp = g.solo.display.get(s); for (int j = 0; j < disp.size(); j++) { disp.get(j).clear(); disp.get(j).addAll(dispOld.get(s).get(j)); } }
      }
    } catch (Exception e) { throw new RuntimeException(e); } };
    return new Runnable[] { deal, undo };
  }

  static List<ccue.ui.CardManifest.Deck> manifest(GamePanel gp) {
    Game g = gp.c.game();
    return CardManifest.decksOf(g, gp::shownHand, gp::dragonUp);
  }

  static int windowChecks, minimisedChecks;
  /**
   * The real manifest window across a hand-over (core v0.214.0): opened from the card table's button, open or minimised,
   * after the game reports the change of viewer (GamePanel.viewerCheck, as its refresh does) every line in the window is
   * the list for the viewer now (checked private above), never what the side before saw.
   */
  static List<String> windowCheck(String who, GamePanel gp, boolean minimise) {
    List<String> bad = new ArrayList<>();
    if (!ccue.ui.CardManifest.isOpen(CardManifest.PREFS)) ((AbstractButton) gp.table.manifestButton).doClick();
    java.awt.Window win = null; for (java.awt.Window w : java.awt.Window.getWindows()) if ("ccue.cardManifest".equals(w.getName()) && w.isDisplayable()) win = w;
    if (win == null) { bad.add(who + ": the button opened no window"); return bad; }
    if (win instanceof java.awt.Frame) ((java.awt.Frame) win).setExtendedState(minimise ? java.awt.Frame.ICONIFIED : java.awt.Frame.NORMAL);
    if (minimise) minimisedChecks++;
    windowChecks++;
    gp.viewerCheck();
    JTree tree = find(win, JTree.class);
    if (tree == null) { bad.add(who + ": no list in the window"); return bad; }
    List<String> got = new ArrayList<>(); walk((javax.swing.tree.DefaultMutableTreeNode) tree.getModel().getRoot(), got);
    List<String> want = new ArrayList<>(); for (ccue.ui.CardManifest.Line l : ccue.ui.CardManifest.build(CardManifest.host(gp.c::game, gp::shownHand, gp::dragonUp, gp::manifestViewer))) want.add(l.text);
    if (!got.equals(want)) bad.add(who + (minimise ? " (minimised)" : "") + ": window shows " + got + " but the viewer may see " + want);
    return bad;
  }
  static void walk(javax.swing.tree.DefaultMutableTreeNode n, List<String> out) {
    for (int i = 0; i < n.getChildCount(); i++) { javax.swing.tree.DefaultMutableTreeNode k = (javax.swing.tree.DefaultMutableTreeNode) n.getChildAt(i); out.add(String.valueOf(k.getUserObject())); walk(k, out); }
  }
  static <T> T find(java.awt.Container c, Class<T> t) {
    for (java.awt.Component k : c.getComponents()) { if (t.isInstance(k)) return t.cast(k); if (k instanceof java.awt.Container) { T f = find((java.awt.Container) k, t); if (f != null) return f; } }
    return null;
  }

  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    F_DECK = Game.class.getDeclaredField("deck"); F_HANDS = Game.class.getDeclaredField("hands");
    F_DDECK = Game.class.getDeclaredField("dragonDeck"); F_DHANDS = Game.class.getDeclaredField("dragonHands");
    F_GATE = ccue.ui.HandOver.class.getDeclaredField("gate");
    for (Field f : new Field[] { F_DECK, F_HANDS, F_DDECK, F_DHANDS, F_GATE }) f.setAccessible(true);
    SLOT = Solo.Slotted.class.getDeclaredConstructor(Card.class, boolean.class); SLOT.setAccessible(true);
    ViewOptions.setQuiet(ViewOptions.Opt.SOLO_SHOW_HANDS, false);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false); ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    int games = Integer.getInteger("games", 12);
    Map<String, Integer> views = new TreeMap<>(); int[] reshuffles = { 0 }, dragonsHeld = { 0 }, unseenSlots = { 0 }, unseenPo3 = { 0 };
    List<String> problems = new ArrayList<>();
    List<String> codes = new ArrayList<>(Scenarios.all().keySet()); Collections.sort(codes);
    String[] modes = { "", "SOLO:PO3", "SOLO:CDG" };
    int played = 0;
    for (String code : codes) {
      if (played >= games) break;
      if (System.getProperty("only") != null && !Arrays.asList(System.getProperty("only").split(",")).contains(code)) continue;   // -Donly=G12: those battles alone
      Scenario sc; try { sc = Scenario.parse(Scenarios.text(code)); } catch (RuntimeException e) { continue; }
      played++;
      for (String mode : modes) for (int run = 0; run < 2; run++) {
        final int fr = run; final String fm = mode;
        Object[] box = new Object[1];
        SwingUtilities.invokeAndWait(() -> {
          try {
            Game g = new Game(sc, new Random(fr * 31 + 5 + fm.length()));
            g.start(fm.isEmpty() ? Collections.emptySet() : Collections.singleton(fm));
            box[0] = g;
          } catch (RuntimeException e) { box[0] = e; }
        });
        if (!(box[0] instanceof Game)) { System.out.println("skip " + code + " " + mode + ": " + box[0]); continue; }
        Game g = (Game) box[0];
        Standalone st = new Standalone(g);
        Map<String, GamePanel> panels = new LinkedHashMap<>(); Map<String, Kind> kinds = new HashMap<>(); Map<String, Set<Side>> mine = new HashMap<>();
        JFrame[] frame = new JFrame[1];
        SwingUtilities.invokeAndWait(() -> {
          st.panel = new GamePanel(st);
          if (fm.isEmpty()) {
            for (Side s : Side.values()) { panels.put(s.name(), new GamePanel(seat(st, EnumSet.of(s), false))); kinds.put(s.name(), Kind.PLAYER); mine.put(s.name(), EnumSet.of(s)); }
          }
          panels.put("observer", new GamePanel(seat(st, EnumSet.noneOf(Side.class), true))); kinds.put("observer", Kind.OBSERVER); mine.put("observer", EnumSet.noneOf(Side.class));
          panels.put("one person, hands hidden", new GamePanel(seat(st, EnumSet.allOf(Side.class), false))); kinds.put("one person, hands hidden", Kind.SOLO_HIDDEN); mine.put("one person, hands hidden", EnumSet.allOf(Side.class));
          if (fm.isEmpty()) {
            GamePanel pp = new GamePanel(seat(st, EnumSet.allOf(Side.class), false));
            frame[0] = new JFrame(); frame[0].add(pp); frame[0].setSize(1200, 800); frame[0].setVisible(true);
            panels.put("pass and play", pp); kinds.put("pass and play", Kind.PASS_PLAY); mine.put("pass and play", EnumSet.allOf(Side.class));
          }
        });
        RandomPlayer rp = new RandomPlayer(new Random(run * 17 + 3 + mode.length()));
        int lastDiscard = 0;
        for (int i = 0; i < 1500 && g.phase() != Game.Phase.OVER && g.decision() != null; i++) {
          boolean[] okStep = { true };
          SwingUtilities.invokeAndWait(() -> { try { g.apply(rp.choose(g)); } catch (GameError e) { okStep[0] = false; } });   // on the screen's thread: the pass and play window paints the game
          if (!okStep[0]) continue;
          if (g.discardPile().size() < lastDiscard) reshuffles[0]++;
          lastDiscard = g.discardPile().size();
          if (i % 5 != 0 || g.phase() == Game.Phase.OVER) continue;
          for (Side x : Side.values()) if (!dhand(g, x).isEmpty()) dragonsHeld[0]++;
          if (g.solo != null && g.solo.mode == Solo.Mode.CDG) for (Side x : Side.values()) for (List<Solo.Slotted> slot : g.solo.display.get(x)) for (Solo.Slotted y : slot) if (!y.up) unseenSlots[0]++;
          if (g.solo != null && g.solo.mode == Solo.Mode.PO3) for (Side x : Side.values()) if (!Boolean.TRUE.equals(g.solo.seen.get(x)) && hand(g, x).size() > 1) unseenPo3[0]++;
          final int fi = i;
          SwingUtilities.invokeAndWait(() -> {
            try {
              ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, false);
              for (Map.Entry<String, GamePanel> e : panels.entrySet()) {
                String name = e.getKey(); GamePanel gp = e.getValue(); Kind kind = kinds.get(name);
                Set<Side> sees;
                switch (kind) {
                  case PLAYER: sees = mine.get(name); break;
                  case OBSERVER: sees = EnumSet.noneOf(Side.class); break;
                  case SOLO_HIDDEN: { Side dsd = deciding(g); sees = dsd == null ? EnumSet.noneOf(Side.class) : EnumSet.of(dsd); break; }
                  default: {   // pass and play: nobody pressed on even checks, the deciding side pressed on odd ones
                    ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, true);
                    Object gate = F_GATE.get(gp.handOver());
                    Side dsd = deciding(g);
                    if ((fi / 5) % 2 == 1 && dsd != null) { gate.getClass().getMethod("reveal", String.class).invoke(gate, dsd.name()); sees = EnumSet.of(dsd); }
                    else { gate.getClass().getMethod("reset").invoke(gate); sees = EnumSet.noneOf(Side.class); }
                    if (!gp.passPlay()) problems.add(code + " pass and play not on");
                    problems.addAll(windowCheck(code + " run " + fr + " step " + fi + " pass and play window", gp, (fi / 10) % 2 == 1));
                  }
                }
                Runnable[] rd = redeal(g, sees, fi * 101L + fr);
                String who = code + (fm.isEmpty() ? "" : " " + fm) + " run " + fr + " step " + fi + " " + name;
                problems.addAll(ManifestPrivacy.check(who, () -> manifest(gp), known(g, sees), rd[0], rd[1]));
                views.merge(fm.isEmpty() ? name : fm + " " + name, 1, Integer::sum);
                ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, false);
              }
            } catch (Exception ex) { throw new RuntimeException(ex); }
          });
        }
        SwingUtilities.invokeAndWait(() -> ccue.ui.CardManifest.closeAll());
        if (frame[0] != null) SwingUtilities.invokeAndWait(() -> frame[0].dispose());
      }
    }
    for (String p : problems.subList(0, Math.min(25, problems.size()))) System.out.println("BAD " + p);
    System.out.println("views " + views);
    System.out.println("pass and play window checks " + windowChecks + " (" + minimisedChecks + " minimised)");
    System.out.println("reshuffles " + reshuffles[0] + ", Dragon hands held " + dragonsHeld[0] + ", CDG face-down cards " + unseenSlots[0] + ", Power of Three unseen hands " + unseenPo3[0]);
    int total = 0; for (int v : views.values()) total += v;
    boolean ok = problems.isEmpty() && total > 0 && reshuffles[0] > 0 && dragonsHeld[0] > 0 && unseenSlots[0] > 0 && unseenPo3[0] > 0 && windowChecks > 0 && minimisedChecks > 0;
    System.out.println(ok ? "ALL OK (" + total + " views)" : "FAILED " + problems.size());
    System.exit(ok ? 0 : 1);
  }
}
