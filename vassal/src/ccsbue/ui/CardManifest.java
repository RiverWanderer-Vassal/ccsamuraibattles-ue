// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.Side;
import ccue.ui.CardManifest.Deck;
import ccue.ui.CardManifest.Place;
import ccue.ui.CardManifest.Role;
import ccue.ui.CardManifest.Row;
import ccsbue.engine.Card;
import ccsbue.engine.Dragon;
import ccsbue.engine.Game;

import java.awt.Component;
import java.util.*;

/**
 * Samurai Battles' card manifest on core's twisty list (core v0.209.0 CardManifest; Mark, 31 Dec 2026: "not a spreadsheet
 * but a twisty list in the hierachy; Deck type (number of cards); card name (number of) - the individual status"): the
 * Command cards and the Dragon cards, each card with where its copies are. Only places this player may see are reported
 * (a hand they may see, the card in play, the discard piles; Dragon cards lie face up in both hands); core counts the rest
 * as Hidden. Game-only.
 */
public final class CardManifest {
  private CardManifest() {}

  /** Opens the manifest, or closes it when it is open. */
  public static java.awt.Window toggle(Component near, java.util.function.Supplier<Game> game, java.util.function.Function<Side, List<Card>> seen, java.util.function.Predicate<Side> dragonSeen, java.util.function.Supplier<String> viewer) {
    return ccue.ui.CardManifest.toggle(near, I18n.t("ui.manifest.title"), host(game, seen, dragonSeen, viewer), PREFS);
  }
  /** The one prefs node: the card table's button and the Classic toolbar's open the same window (core v0.214.0). */
  static final String PREFS = "ccsbue/cardManifest";

  /** The small list button in the card table (core v0.214.0 CardManifest.button; Mark, 31 Dec 2026). */
  public static javax.swing.JComponent button(int size, Runnable open) { return ccue.ui.CardManifest.button(host(() -> null, s -> Collections.emptyList(), s -> false, () -> ""), size, open); }

  static ccue.ui.CardManifest.Host host(java.util.function.Supplier<Game> game, java.util.function.Function<Side, List<Card>> seen, java.util.function.Predicate<Side> dragonSeen, java.util.function.Supplier<String> viewer) {
    return new ccue.ui.CardManifest.Host() {
      @Override public List<Deck> decks() { Game g = game.get(); return g == null ? Collections.emptyList() : decksOf(g, seen, dragonSeen); }
      @Override public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
      @Override public String viewer() { return viewer.get(); }   // who looks: a change rebuilds the list at once, twisties shut
    };
  }

  /**
   * The decks as this viewer may see them: a hand's card is listed only where the screen shows its face ({@code seen}:
   * GamePanel.shownHand, so solo with hands hidden, pass and play, Power of Three's unseen draws, a CDG display's face-down cards and observers list nothing
   * more than the screen shows), and a side's Dragon cards only where the screen shows them ({@code dragonSeen}). Every
   * other copy reads Hidden. Core v0.212.1 ManifestPrivacy, harness ManifestPrivacyCheck.
   */
  static List<Deck> decksOf(Game g, java.util.function.Function<Side, List<Card>> seen, java.util.function.Predicate<Side> dragonSeen) {
    List<Deck> out = new ArrayList<>();
    Map<Side, List<Card>> shown = new EnumMap<>(Side.class); for (Side s : Side.values()) shown.put(s, seen.apply(s));
    List<Row> cmd = new ArrayList<>();
    for (Card c : Card.values()) {
      if (c.count <= 0) continue;
      List<Place> ps = new ArrayList<>();
      for (Side s : Side.values()) { int n = 0; for (Card x : shown.get(s)) if (x == c) n++; if (n > 0) ps.add(new Place(Role.IN_HAND, I18n.t("ui.classic.mfHand", I18n.side(g, s)), n)); }
      boolean inHand = false; for (Side s : Side.values()) if (shown.get(s).contains(c)) inHand = true;
      if (g.played() == c && !inHand) ps.add(new Place(Role.IN_PLAY, null, 1));   // still shown in the hand it came from, else in play
      int d = 0; for (Card x : g.discardPile()) if (x == c) d++;
      if (d > 0) ps.add(new Place(Role.DISCARDED, null, d));
      cmd.add(new Row(I18n.card(c), c.count, ps));
    }
    out.add(new Deck(I18n.t("ui.classic.mfCommand"), cmd));
    List<Row> dr = new ArrayList<>();
    for (Dragon c : Dragon.values()) {
      int copies = c == Dragon.NINJA_ASSASSIN && g.scenario.option("NO_NINJA_ASSASSIN") ? 0 : c.count;   // a card the scenario leaves out
      if (copies <= 0) continue;
      List<Place> ps = new ArrayList<>();
      for (Side s : Side.values()) if (dragonSeen.test(s)) { int n = 0; for (Dragon x : g.dragonHand(s)) if (x == c) n++; if (n > 0) ps.add(new Place(Role.IN_HAND, I18n.t("ui.classic.mfHand", I18n.side(g, s)), n)); }   // secret from the other side (rule book)
      int d = 0; for (Dragon x : g.dragonDiscardPile()) if (x == c) d++;
      if (d > 0) ps.add(new Place(Role.DISCARDED, null, d));
      dr.add(new Row(I18n.dragon(c), copies, ps));
    }
    out.add(new Deck(I18n.t("ui.classic.mfDragon"), dr));
    return out;
  }

  /** The classic Card Counts: what is left in each deck and discard pile. */
  public static String counts(Game g) {
    return g == null ? "" : I18n.t("ui.classic.countsText", g.deckSize(), g.discardSize(), g.dragonDeckSize(), g.dragonDiscardPile().size());
  }
}
