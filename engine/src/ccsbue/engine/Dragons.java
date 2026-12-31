// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccsbue.engine.Board.*;
import ccsbue.engine.Game.Phase;
import ccsbue.engine.Types.*;
import java.util.*;
import java.util.function.Consumer;

/**
 * Dragon cards (rule book, Dragon Cards; GMT card faces). Each player may bring at most one Dragon card into play in a
 * game turn, paying its Honor & Fortune cost at once (the tokens sit on the card until the end of the turn). The engine
 * offers a card only in its window, to a player who holds it and can pay.
 */
final class Dragons {
  private Dragons() {}

  // =============================================================== eligibility

  static boolean canPlay(Game g, Side s, Dragon d) {
    return g.dragonPlayed.get(s) == null && g.mayHoldDragon(s, d) && g.honor.get(s) >= d.cost && g.phase != Phase.OVER;   // (hidden Dragon cards: every kind the hand may hold, as every computer sees it)
  }
  /** Cards of this window the side could play now (context-free checks only). */
  static List<Dragon> eligible(Game g, Side s, Dragon.Window w) {
    List<Dragon> l = new ArrayList<>();
    if (g.dragonPlayed.get(s) != null) return l;
    for (Dragon d : g.dragonsMayHold(s)) if (d.window == w && canPlay(g, s, d) && useful(g, s, d)) l.add(d);
    return l;
  }
  // ---- hidden hands: reaction windows pause whenever the side could hold a card, judged only from what the opponent
  // can see (the Dragon discard, cards in play, his own hand, H&F, the board), so the pause reveals nothing.
  /** Reaction windows (on the opponent's turn or answering his action): these pause on possibility, not on holding. */
  static boolean reaction(Dragon.Window w) {
    switch (w) {
      case OPP_CARD: case OPP_LEADER_MOVE: case RESPOND: case AFTER_OPP_CLOSE_ROLL: case AFTER_OPP_RANGED_ROLL: case OPP_GAIN_GROUND: return true;
      default: return false;
    }
  }
  /** Copies of a card the opponent of s cannot account for (so s might hold one). */
  static int unseen(Game g, Side s, Dragon d) {
    if (d == Dragon.NINJA_ASSASSIN && g.option("NO_NINJA_ASSASSIN")) return 0;
    int n = d.count;
    for (Dragon x : g.dragonDiscard) if (x == d) n--;
    if (!g.option(Game.REACT_SEEN)) for (Dragon x : g.dragonHands.get(s.other())) if (x == d) n--;   // (new games: never the opponent's hand)
    for (Dragon x : g.dragonPlayed.values()) if (x == d) n--;
    return Math.max(0, n);
  }
  /** Whether, as far as the opponent can tell, s might play d now (unseen copy, affordable, none played, useful). */
  static boolean possible(Game g, Side s, Dragon d) {
    return g.dragonPlayed.get(s) == null && g.honor.get(s) >= d.cost && g.phase != Phase.OVER && unseen(g, s, d) > 0 && useful(g, s, d);
  }
  static boolean anyPossible(Game g, Side s, Dragon.Window w) {
    for (Dragon d : Dragon.values()) if (d.window == w && possible(g, s, d)) return true;
    return false;
  }
  /** Whether a card has anything to act on now (so the engine does not offer a card that would do nothing). */
  private static boolean useful(Game g, Side s, Dragon d) {
    Side e = s.other();
    switch (d) {
      case NINJA_ASSASSIN: return !leaders(g, e).isEmpty();
      case PHYSICIAN: for (Piece u : g.units(s)) if (u.blocks < u.startBlocks) return true; return false;
      case TURNCOAT: for (Piece u : g.units(e)) if (g.attachedLeader(u) == null && !u.kind.bodyguard()) return true; return false;
      case BLUE_DRAGON: return !waterTargets(g, e).isEmpty();
      case RICE_FAMINE: for (Piece u : g.units(e)) if (u.kind.symbol == Symbol.CIRCLE) return true; return false;
      case TACTICAL_WISDOM: return g.effective != null && singleSection(g.effective) != null;
      case BRAVE_MESSENGER: return g.effective != null && g.effective.group == Card.Group.SECTION && totalOrders(g.effective) <= 3;
      case NINJA_THIEF: return !g.dragonDiscard.isEmpty();
      case WILD_WINDS: return !g.hands.get(e).isEmpty();
      case WISE_ADVISOR: return !g.discard.isEmpty();
      case ASHIGARU_ATTACK: for (Piece u : g.units(s)) if (u.kind == Kind.ASP && u.special == null) return true; return false;   // not Monks or Ninjas
      case FIRE_ARROWS: for (Piece u : g.units(s)) if (u.kind.bow()) return true; return false;
      case FIRE_BY_RANK: for (Piece u : g.units(s)) if (u.kind.arquebus()) return true; return false;
      case MOVE_AS_THE_WIND: for (Piece u : g.units(s)) if (u.kind.infantry()) return true; return false;
      default: return true;
    }
  }
  private static int totalOrders(Card c) { return c.orders(Flank.LEFT) + c.orders(Flank.CENTER) + c.orders(Flank.RIGHT); }
  /** Tactical Wisdom: the section a one-section card names (Order 1/2/3 Units, Advance), or null. */
  private static Flank singleSection(Card c) {
    if (c.advanceFlank() != null) return c.advanceFlank();
    if (c.group != Card.Group.SECTION) return null;
    Flank only = null; int n = 0;
    for (Flank f : Flank.values()) if (c.orders(f) > 0) { only = f; n++; }
    return n == 1 ? only : null;
  }
  private static Card inSection(Card c, Flank f) {
    String base = c.name().substring(0, c.name().lastIndexOf('_') + 1);
    return Card.valueOf(base + f.name());
  }
  static List<Piece> leaders(Game g, Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : g.own(s)) if (p.isLeader()) l.add(p); return l; }
  static List<Piece> waterTargets(Game g, Side s) {
    List<Piece> l = new ArrayList<>();
    for (Piece u : g.units(s)) {
      boolean w = water(g, u.hex);
      for (Hex n : g.board.neighbours(u.hex)) w |= water(g, n);
      if (w) l.add(u);
    }
    return l;
  }
  private static boolean water(Game g, Hex h) { Terrain t = g.board.terrain(h); return t == Terrain.RIVER || t == Terrain.FORD || t == Terrain.BRIDGE; }

  static void pay(Game g, Side s, Dragon d) {
    g.need(canPlay(g, s, d) && g.dragonHands.get(s).contains(d), "err.cannotPlayDragon", d);   // (a hidden card is shown first: HiddenHands.prepare)
    g.dragonHands.get(s).remove(d);
    g.payDragon(s, d.cost);
    g.dragonPlayed.put(s, d);
    g.log("log.playsDragon", s, d, d.cost);
  }

  /** Offer a window's cards to a side: pushes the window and returns true when there is something to offer. */
  static boolean offer(Game g, Side s, Dragon.Window w, Object ctx) {
    if (g.phase == Phase.OVER) return false;
    if (eligible(g, s, w).isEmpty() && !(reaction(w) && anyPossible(g, s, w))) return false;
    g.push(new WindowProc(s, w, ctx));
    return true;
  }

  // =============================================================== the card windows at the start of a turn

  /** After the Command card is played: the opponent's answer (OPP_CARD), then the active player's card alongside it. */
  static final class CardWindows implements Game.Proc {
    int step;
    @Override public Decision run(Game g) {
      if (step == 0) { step = 1; if (offer(g, g.active.other(), Dragon.Window.OPP_CARD, null)) return null; }
      if (step == 1) { step = 2; if (offer(g, g.active, Dragon.Window.ALONGSIDE, null)) return null; }
      if (step == 2) { step = 3; g.procs.pop(); g.beginOrders(); g.procs.push(this); return null; }
      return null;
    }
    @Override public boolean accept(Game g, Action a) { return false; }
  }

  /** A window: the side may play one of the eligible cards, or decline. */
  static final class WindowProc implements Game.Proc {
    final Side side; final Dragon.Window w; final Object ctx; boolean done;
    WindowProc(Side s, Dragon.Window w, Object ctx) { side = s; this.w = w; this.ctx = ctx; }
    @Override public Decision run(Game g) {
      if (done) return null;
      List<Dragon> l = eligible(g, side, w);
      if (l.isEmpty() && !(reaction(w) && anyPossible(g, side, w))) return null;   // a reaction pauses even with no card
      Decision d = g.dec(Decision.Kind.DRAGON, side, "prompt.dragon." + w.name().toLowerCase(Locale.ROOT), side);
      for (Dragon x : l) d.options.add(x.name());
      d.canDecline = true;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type == Action.Type.DECLINE) { done = true; return true; }
      if (a.type != Action.Type.DRAGON) return false;
      Dragon d;
      try { d = Dragon.valueOf(a.arg(0)); } catch (RuntimeException e) { return false; }
      if (!eligible(g, side, w).contains(d)) return false;
      done = true;
      pay(g, side, d);
      apply(g, side, d, ctx);
      return true;
    }
  }

  // =============================================================== effects

  static void apply(Game g, Side s, Dragon d, Object ctx) {
    Side e = s.other();
    switch (d) {
      case ASHIGARU_ATTACK: g.turnEffects.add("ASHIGARU_ATTACK"); break;
      case FIRE_ARROWS: g.turnEffects.add("FIRE_ARROWS"); break;
      case FIRE_BY_RANK: g.turnEffects.add("FIRE_BY_RANK"); break;
      case MOVE_AS_THE_WIND: g.turnEffects.add("WIND"); break;
      case PANIC: g.turnEffects.add("PANIC:" + e); break;
      case FOLLOWERS_OF_BISHAMON: g.turnEffects.add("BISHAMON:" + s); break;
      case WHITE_FOX_SPIRIT: g.turnEffects.add("WHITE_FOX"); break;
      case BRAVE_MESSENGER: g.extraOrders = g.tentDeployed(s) ? 2 : 1; break;
      case WHITE_DRAGON: if (g.solo != null) g.solo.extraCard(g, s); else g.hands.get(s).add(g.drawCard(s)); g.log("log.whiteDragon", s, g.solo != null ? g.solo.level.get(s) : g.hands.get(s).size()); break;
      case TEA_CEREMONY: {
        List<Face> f = g.rollDice(g.command);
        int hf = 0; for (Face x : f) if (x == Face.HONOR) hf++;
        Game.Roll r = g.showRoll(s, Msg.of("roll.dragon", d), f, -1); r.result = Msg.of("result.honor", hf);
        g.log("log.dragonRoll", s, d, Msg.dice(f));
        if (hf > 0) g.gainHonor(s, hf * (g.tentDeployed(s) ? 3 : 2));
        break;
      }
      case WILD_WINDS: {
        List<Card> h = g.hands.get(e);
        Card c;
        if (g.solo != null) c = g.solo.swapRandom(g, e, g.played);   // solo: a random face-up card of the display, the played card in its place face up
        else {
          c = h.remove(g.rand(h.size()));
          if (g.hh != null) g.hh.took(e, c);   // hidden hands: taken by the rule, though a card of the same name may go back
          h.add(g.played);
        }
        g.log("log.wildWinds", e, g.played, c);
        g.played = c; g.effective = c; g.command = g.solo != null ? g.solo.level.get(g.active) : h.size();
        if (c == Card.FIRST_STRIKE) g.turnEffects.add("FIRST_STRIKE_PLAYED");
        break;
      }
      case TACTICAL_WISDOM: {
        Flank cur = singleSection(g.effective);
        List<String> opts = new ArrayList<>(); for (Flank f : Flank.values()) if (f != cur) opts.add(f.name());
        g.push(new Choice(s, "prompt.tacticalWisdom", opts, o -> { g.effective = inSection(g.effective, Flank.valueOf(o)); g.log("log.tacticalWisdom", s, g.effective); }));
        break;
      }
      case NINJA_ASSASSIN:
        g.push(new Pick(s, ids(leaders(g, e)), "prompt.pickLeader", l -> {
          List<Face> f = g.rollDice(1);
          Game.Roll r = g.showRoll(s, Msg.of("roll.dragon", d), f, l.id);
          g.log("log.dragonRollOn", s, d, Msg.p(l), Msg.dice(f));
          if (f.get(0) == Face.SWORD) { r.result = Msg.of("result.leaderHit"); killLeader(g, l); } else r.result = Msg.of("result.leaderMissed");
        }));
        break;
      case PHYSICIAN: {
        List<Piece> l = new ArrayList<>(); for (Piece u : g.units(s)) if (u.blocks < u.startBlocks) l.add(u);
        g.push(new Pick(s, ids(l), "prompt.pickWeakened", u -> {
          boolean all = g.tentDeployed(s) && !Collections.disjoint(g.board.screenSections(u.hex), g.board.screenSections(g.scenario.tent.get(s)));
          int n = all ? u.startBlocks - u.blocks : 1;
          u.blocks += n; g.log("log.physician", Msg.p(u), n, u.blocks);
        }));
        break;
      }
      case TURNCOAT: {
        List<Piece> l = new ArrayList<>(); for (Piece u : g.units(e)) if (g.attachedLeader(u) == null && !u.kind.bodyguard()) l.add(u);
        g.push(new Pick(s, ids(l), "prompt.pickTurncoat", u -> turncoat(g, s, u)));
        break;
      }
      case BLUE_DRAGON:
        for (Piece u : waterTargets(g, e)) {
          if (u.gone || g.phase == Phase.OVER) continue;
          List<Face> f = g.rollDice(1);
          boolean hit = f.get(0).symbol() == u.kind.symbol;
          Game.Roll r = g.showRoll(s, Msg.of("roll.dragon", d), f, u.id); r.result = Msg.of("result.hits", hit ? 1 : 0, 0);
          g.log("log.dragonRollOn", s, d, Msg.p(u), Msg.dice(f));
          if (hit) g.removeBlocks(u, 1, null);
        }
        break;
      case RICE_FAMINE: {
        int n = 0; for (Piece u : g.units(e)) if (u.kind.symbol == Symbol.CIRCLE) n++;
        List<Face> f = g.rollDice(n);
        Game.Roll r = g.showRoll(s, Msg.of("roll.dragon", d), f, -1);
        g.log("log.dragonRoll", s, d, Msg.dice(f));
        int hf = 0; List<Symbol> syms = new ArrayList<>();
        for (Face x : f) { if (x.symbol() != null) syms.add(x.symbol()); else if (x == Face.HONOR) hf++; }
        r.result = Msg.of("result.hits", syms.size(), 0);
        g.push(new SymbolHits(e, syms));
        if (hf > 0) { int unpaid = g.loseHonor(e, 2 * hf); if (unpaid > 0) Honor.lackOfHonor(g, e, unpaid, null, Honor.Cause.DRAGON); }
        break;
      }
      case RED_DRAGON: {
        List<Face> f = g.rollDice(g.tentDeployed(s) ? 4 : 3);
        Game.Roll r = g.showRoll(s, Msg.of("roll.dragon", d), f, -1);
        g.log("log.dragonRoll", s, d, Msg.dice(f));
        List<Symbol> syms = new ArrayList<>(); for (Face x : f) if (x.symbol() != null) syms.add(x.symbol());
        r.result = Msg.of("result.retreats", syms.size());
        g.push(new RedDragonRetreats(e, syms));
        break;
      }
      case NINJA_THIEF: {
        List<String> opts = new ArrayList<>(); for (Dragon x : new LinkedHashSet<>(g.dragonDiscard)) opts.add(x.name());
        g.push(new Choice(s, "prompt.ninjaThief", opts, o -> { Dragon x = Dragon.valueOf(o); g.dragonDiscard.remove(x); g.dragonHands.get(s).add(x); g.log("log.ninjaThief", s, x); }));
        break;
      }
      case WISE_ADVISOR: {
        List<String> opts = new ArrayList<>(); for (Card c : new LinkedHashSet<>(g.discard)) opts.add(c.name());
        g.turnEffects.add("WISE_ADVISOR");
        g.push(new Choice(s, "prompt.wiseAdvisor", opts, o -> { Card c = Card.valueOf(o); g.discard.remove(c); if (g.solo != null) g.solo.addKnown(g, s, c); else g.hands.get(s).add(c); g.log("log.wiseAdvisor", s); }));
        break;
      }
      case INSULT: {
        Piece l = (Piece) ctx;
        Piece u = g.unitAt(l.hex);
        Hex back = l.startHex;
        if (u != null && u != null && g.attachedLeader(u) == l && u.startHex != null && u.moveDone && u.startHex.equals(back)) { g.routedBack(u, u.hex, u.startHex); u.hex = u.startHex; u.noBattle = true; g.log("log.insultUnit", Msg.p(u)); }
        g.routedBack(l, l.hex, back); l.hex = back;
        g.log("log.insult", Msg.p(l));
        break;
      }
      case LEGENDARY_COMBAT: ((Combat.Battle) ctx).seq.fx.add("LEGENDARY"); break;
      case TIMID_SUCCESS: {
        Combat.Battle b = (Combat.Battle) ctx;
        b.seq.fx.add("TIMID");
        Piece a = g.piece(b.att), l = g.attachedLeader(a);
        g.routedBack(a, a.hex, b.attHex); g.routedBack(l, l == null ? null : l.hex, b.attHex);
        a.hex = b.attHex; if (l != null) l.hex = b.attHex;
        g.log("log.timidSuccess", Msg.p(a));
        int unpaid = g.loseHonor(a.side, 2);
        if (unpaid > 0) Honor.lackOfHonor(g, a.side, unpaid, null, Honor.Cause.DRAGON);
        break;
      }
      case SPIRIT_OF_KISHIJOTEN: {
        Combat.Strike st = (Combat.Strike) ctx;
        g.log("log.kishijoten", Msg.dice(st.faces));
        st.faces = g.rollDice(st.faces.size());
        break;
      }
      case BRAVE_LEADER: { Combat.Strike st = (Combat.Strike) ctx; st.seq.fx.add("BRAVE:" + st.def); break; }
      case SHOT_PROOF_ARMOR: { Combat.Strike st = (Combat.Strike) ctx; st.seq.fx.add("SHOT_PROOF:" + st.def); break; }
      default: break;   // cards handled where they are played (before a roll, in movement, in response)
    }
  }
  private static List<Integer> ids(List<Piece> l) { List<Integer> r = new ArrayList<>(); for (Piece p : l) r.add(p.id); return r; }

  /** A leader killed by a Dragon card: a Victory Banner. An Army Commander's remaining Bodyguard blocks stay in the tent. */
  static void killLeader(Game g, Piece l) { g.eliminate(l, null); }

  /** Turncoat: both roll 3 dice, +1 for the most banners, +2 for the most H&F; the most H&F symbols decides (tie: no defection). */
  private static void turncoat(Game g, Side s, Piece u) {
    Side e = s.other();
    int ns = 3, ne = 3;
    if (g.banners.get(s) > g.banners.get(e)) ns++; else if (g.banners.get(e) > g.banners.get(s)) ne++;
    if (g.honor.get(s) > g.honor.get(e)) ns += 2; else if (g.honor.get(e) > g.honor.get(s)) ne += 2;
    List<Face> fs = g.rollDice(ns), fe = g.rollDice(ne);
    int hs = 0, he = 0; for (Face x : fs) if (x == Face.HONOR) hs++; for (Face x : fe) if (x == Face.HONOR) he++;
    g.showRoll(s, Msg.of("roll.turncoat", s), fs, u.id).result = Msg.of("result.honor", hs);
    g.showRoll(e, Msg.of("roll.turncoat", e), fe, u.id).result = Msg.of("result.honor", he);
    g.log("log.turncoatRolls", s, Msg.dice(fs), e, Msg.dice(fe));
    if (hs > he) { u.side = s; u.ordered = false; g.log("log.turncoatDefects", Msg.p(u), s); }
    else g.log("log.turncoatStays", Msg.p(u));
  }

  // =============================================================== before a combat roll (the roller)

  static List<Dragon> eligibleBeforeRoll(Game g, Side s, Combat.Seq seq, Piece a, Piece d, Combat.Strike.Type type) {
    List<Dragon> l = new ArrayList<>();
    if (g.dragonPlayed.get(s) != null) return l;
    boolean close = type != Combat.Strike.Type.RANGED;
    for (Dragon x : g.dragonsMayHold(s)) {
      if (!canPlay(g, s, x)) continue;
      switch (x) {
        case DESPERATE_CHARGE: if (close && a.blocks == 1) l.add(x); break;
        case HEAD_COLLECTOR: if (close && a.ordered && a.side == g.active && g.attachedLeader(a) != null) l.add(x); break;
        case STRIKE_FEAR: if (close && !d.kind.bodyguard()) l.add(x); break;
        case COWARDS: if (!d.kind.bodyguard()) l.add(x); break;
        case PERSONAL_CHALLENGE: if (close && type != Combat.Strike.Type.BATTLE_BACK && canChallenge(g, s, a, d)) l.add(x); break;
        case REVENGE: if (type == Combat.Strike.Type.BATTLE_BACK) l.add(x); break;
        default: break;
      }
    }
    return l;
  }
  static void playBeforeRoll(Game g, Side s, Dragon x, Combat.Seq seq, Piece a, Piece d) {
    pay(g, s, x);
    switch (x) {
      case DESPERATE_CHARGE: seq.fx.add("DESPERATE:" + a.id); break;
      case HEAD_COLLECTOR: seq.fx.add("HEAD:" + a.id); break;
      case STRIKE_FEAR: seq.fx.add("STRIKE_FEAR:" + d.id); break;
      case COWARDS: seq.fx.add("COWARDS:" + d.id); break;
      case REVENGE: seq.fx.add("REVENGE:" + a.id); break;
      case PERSONAL_CHALLENGE: personalChallenge(g, s, a, d); break;
      default: break;
    }
  }

  static boolean canChallenge(Game g, Side s, Piece a, Piece d) {
    if (!canPlay(g, s, Dragon.PERSONAL_CHALLENGE) || a.isLeader() || d.isLeader()) return false;
    Piece la = g.attachedLeader(a), ld = g.attachedLeader(d);
    return la != null && ld != null && !la.gone && !ld.gone;
  }
  /** Personal Challenge between the two units' leaders (see the card). */
  static void personalChallenge(Game g, Side s, Piece a, Piece d) {
    Piece la = g.attachedLeader(a), ld = g.attachedLeader(d);
    if (la == null || ld == null) return;
    Side sa = la.side, sd = ld.side;
    int na = g.solo != null ? g.solo.level.get(sa) : g.hands.get(sa).size() + (sa == g.active ? 1 : 0), nd = g.solo != null ? g.solo.level.get(sd) : g.hands.get(sd).size() + (sd == g.active ? 1 : 0);   // (solo: the Max Hand Size)
    if (s == sa) na += 2; else nd += 2;
    if (g.honor.get(sa) > g.honor.get(sd)) na++; else if (g.honor.get(sd) > g.honor.get(sa)) nd++;
    if (la.status() > ld.status()) na++; else if (ld.status() > la.status()) nd++;
    List<Face> fa = g.rollDice(na), fd = g.rollDice(nd);
    int swa = 0, swd = 0, ha = 0, hd = 0;
    for (Face x : fa) { if (x == Face.SWORD) swa++; else if (x == Face.HONOR) ha++; }
    for (Face x : fd) { if (x == Face.SWORD) swd++; else if (x == Face.HONOR) hd++; }
    g.showRoll(sa, Msg.of("roll.challenge", Msg.p(la)), fa, ld.id).result = Msg.of("result.swords", swa);
    g.showRoll(sd, Msg.of("roll.challenge", Msg.p(ld)), fd, la.id).result = Msg.of("result.swords", swd);
    g.log("log.challenge", Msg.p(la), Msg.dice(fa), Msg.p(ld), Msg.dice(fd));
    if (ha > 0) g.gainHonor(sa, ha);
    if (hd > 0) g.gainHonor(sd, hd);
    Piece loser = swa > swd ? ld : swd > swa ? la : null;
    if (loser == null) { g.log("log.challengeTie"); return; }
    g.removeNoBanner(loser, "log.challengeLost");
    g.discardRandomCommand(loser.side);
  }

  // =============================================================== movement and leader movement

  /** Movement cards the active player may play now, as MOVE decision options ("DRAGON:card"). */
  static List<String> movementCards(Game g) {
    List<String> l = new ArrayList<>();
    for (Dragon x : eligible(g, g.active, Dragon.Window.MOVEMENT)) if (!movementTargets(g, x).isEmpty()) l.add("DRAGON:" + x.name());
    return l;
  }
  static List<Piece> movementTargets(Game g, Dragon x) {
    List<Piece> l = new ArrayList<>();
    for (Piece u : g.units(g.active)) {
      if (!u.ordered || u.efficient || u.moveDone || u.leaderJoined || !Moves.canMove(g, u)) continue;
      if (x == Dragon.KATCHU_KEIBA_VICTOR && !u.kind.cavalry()) continue;
      l.add(u);
    }
    return l;
  }
  /** DRAGON|card|pieceId in the movement phase. */
  static void playInMovement(Game g, Action a) {
    Dragon x = Dragon.valueOf(a.arg(0));
    g.need(x.window == Dragon.Window.MOVEMENT && eligible(g, g.active, Dragon.Window.MOVEMENT).contains(x), "err.cannotPlayDragon", x);
    Piece u = g.piece(a.intArg(1));
    g.need(movementTargets(g, x).contains(u), "err.cannotPlayDragon", x);
    pay(g, g.active, x);
    if (x == Dragon.KATCHU_KEIBA_VICTOR) u.extraMove += 2;
    else { u.extraMove += 1; u.through = true; }
    g.log("log.dragonOn", x, Msg.p(u));
    Moves.decision(g);
  }

  /** After an active leader's move (alone, or with his unit): the opponent may play Insult. */
  static void afterLeaderMove(Game g, Piece l, Hex from) {
    if (offer(g, l.side.other(), Dragon.Window.OPP_LEADER_MOVE, l)) g.decision = null;
  }

  // =============================================================== small procedures

  /** Pick one of these pieces, then act on it. */
  /** What a Pick or Choice does next: Serializable, so the turn planner can copy a game waiting on one (GameCopy). */
  interface Then<T> extends Consumer<T>, java.io.Serializable {}
  static final class Pick implements Game.Proc {
    final Side side; final List<Integer> ids; final String key; final Then<Piece> then; boolean done;
    Pick(Side s, List<Integer> ids, String key, Then<Piece> then) { side = s; this.ids = ids; this.key = key; this.then = then; }
    @Override public Decision run(Game g) {
      if (done || ids.isEmpty()) return null;
      Decision d = g.dec(Decision.Kind.SELECT_PIECE, side, key, side);
      d.pieces.addAll(ids);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE) return false;
      int id = a.intArg(0); if (!ids.contains(id)) return false;
      done = true; then.accept(g.piece(id)); return true;
    }
  }
  /** Choose one of these options, then act on it. */
  static final class Choice implements Game.Proc {
    final Side side; final String key; final List<String> opts; final Then<String> then; boolean done;
    Choice(Side s, String key, List<String> opts, Then<String> then) { side = s; this.key = key; this.opts = opts; this.then = then; }
    @Override public Decision run(Game g) {
      if (done || opts.isEmpty()) return null;
      Decision d = g.dec(Decision.Kind.CHOOSE, side, key, side);
      d.options.addAll(opts);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RESPOND || !opts.contains(a.arg(0))) return false;
      done = true; then.accept(a.arg(0)); return true;
    }
  }
  /** Blocks lost by symbol, the owner choosing among his units with it (Rice Famine). */
  static final class SymbolHits implements Game.Proc {
    final Side side; final Deque<Symbol> left;
    SymbolHits(Side s, List<Symbol> syms) { side = s; left = new ArrayDeque<>(syms); }
    @Override public Decision run(Game g) {
      while (!left.isEmpty() && g.phase != Phase.OVER) {
        List<Integer> c = cands(g, left.peek());
        if (c.isEmpty()) { left.poll(); continue; }
        if (c.size() == 1) { left.poll(); g.removeBlocks(g.piece(c.get(0)), 1, null); continue; }
        Decision d = g.dec(Decision.Kind.SELECT_PIECE, side, "prompt.lackOfHonorPick", Msg.k("symbol." + left.peek().name().toLowerCase(Locale.ROOT)));
        d.pieces.addAll(c); return d;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE || left.isEmpty() || !cands(g, left.peek()).contains(a.intArg(0))) return false;
      left.poll(); g.removeBlocks(g.piece(a.intArg(0)), 1, null); return true;
    }
    private List<Integer> cands(Game g, Symbol s) { List<Integer> l = new ArrayList<>(); for (Piece u : g.units(side)) if (u.kind.symbol == s) l.add(u.id); return l; }
  }
  /** Red Dragon: for each symbol rolled the opponent retreats one unit of his choice with it (paying H&F). */
  static final class RedDragonRetreats implements Game.Proc {
    final Side side; final Deque<Symbol> left;
    RedDragonRetreats(Side s, List<Symbol> syms) { side = s; left = new ArrayDeque<>(syms); }
    @Override public Decision run(Game g) {
      while (!left.isEmpty() && g.phase != Phase.OVER) {
        List<Integer> c = cands(g, left.peek());
        if (c.isEmpty()) { left.poll(); continue; }
        if (c.size() == 1) { left.poll(); retreat(g, g.piece(c.get(0))); return null; }
        Decision d = g.dec(Decision.Kind.SELECT_PIECE, side, "prompt.redDragonPick", Msg.k("symbol." + left.peek().name().toLowerCase(Locale.ROOT)));
        d.pieces.addAll(c); return d;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE || left.isEmpty() || !cands(g, left.peek()).contains(a.intArg(0))) return false;
      left.poll(); retreat(g, g.piece(a.intArg(0))); return true;
    }
    private void retreat(Game g, Piece u) {
      if (g.board.terrain(u.hex) == Terrain.CASTLE) { g.removeBlocks(u, 1, null); return; }
      g.push(new Combat.Retreat(null, u.id, u.kind.retreat));
    }
    private List<Integer> cands(Game g, Symbol s) { List<Integer> l = new ArrayList<>(); for (Piece u : g.units(side)) if (u.kind.symbol == s && !u.kind.bodyguard()) l.add(u.id); return l; }
  }
}
