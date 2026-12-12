// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.Scenario;
import ccue.ui.RuleIndex;
import java.util.*;
import java.util.regex.Pattern;

/**
 * The scenario browser's filter by special rule type (core standard "The scenario browser"; core {@link RuleIndex},
 * v0.58.0, as CCA UE's RuleTypes). A CCSB scenario's types are the rule keys it plays under: each {@code option:}, each
 * objective's kind (OBJ_TEMP, OBJ_PERM, OBJ_EXIT...), each Leader rule (LEADER_MOVE2...), and the rules its other lines
 * make (exits, captures, the Command Tent rush, named banners, Honor and card losses, locked cards, impassable hexes, a
 * growing hand). Names: ruletype.KEY, else the key in words; categories by ruletype.cat.KEY, else the table below.
 */
public final class RuleTypes {
  private RuleTypes() { }
  static final Map<String, Pattern> MATCH = new LinkedHashMap<>();
  static {
    MATCH.put("victory", Pattern.compile("^OBJ_|BANNER|^EXIT$|^CAPTURE$|WIN|TENT_RUSH|LOSE_WITH|NO_BANNER"));
    MATCH.put("command", Pattern.compile("CARD|HAND|HONOR|DRAGON|ORDER|COMMAND|UPKEEP|EFFICIENT"));
    MATCH.put("leaders", Pattern.compile("^LEADER_|NINJA|ASSASSIN"));
    MATCH.put("terrain", Pattern.compile("RIVER|FORD|HILL|PALISADE|IMPASSABLE|BRIDGE|FOREST|CASTLE|RAMPART"));
    MATCH.put("movement", Pattern.compile("MOVE|RETREAT|WITHDRAW|RAMPAGE"));
    MATCH.put("setup", Pattern.compile("REINF|RESERVE|ENTER|ARRIV"));
  }
  static final Pattern KEY = Pattern.compile("[A-Z][A-Z0-9_]+");

  /** The rule types of a scenario (its keys), in its own order. */
  static Set<String> of(Scenario s) {
    Set<String> t = new LinkedHashSet<>();
    for (Scenario.Objective o : s.objectives) t.add("OBJ_" + o.mode.toUpperCase(Locale.ROOT));
    if (!s.exits.isEmpty()) t.add("EXIT");
    if (!s.captures.isEmpty()) t.add("CAPTURE");
    if (s.tentRushSide != null) t.add("TENT_RUSH");
    if (!s.namedBanners.isEmpty()) t.add("NAMED_BANNERS");
    if (!s.honorLoss.isEmpty()) t.add("HONOR_LOSS");
    if (!s.cardLoss.isEmpty()) t.add("CARD_LOSS");
    if (!s.locks.isEmpty()) t.add("LOCKED_CARDS");
    if (!s.impassable.isEmpty()) t.add("IMPASSABLE_HEXES");
    if (!s.handGrow.isEmpty()) t.add("HAND_GROW");
    if (!s.loseWith.isEmpty()) t.add("LOSE_WITH");
    if (!s.noBanner.isEmpty()) t.add("NO_BANNER");
    if (s.upkeepSide != null) t.add("UPKEEP");
    if (s.efficientSide != null) t.add("EFFICIENT");
    for (Set<String> rules : s.leaderRules.values()) for (String r : rules) t.add("LEADER_" + r.toUpperCase(Locale.ROOT));
    for (String o : s.options) if (KEY.matcher(o).matches()) t.add(o);
    return t;
  }
  static final RuleIndex<Scenario> INDEX = new RuleIndex<>(RuleTypes::of, MATCH, k -> I18n.text().rawOr(k, null), I18n::t);
  static String label(String key) { return INDEX.label(key); }
  static boolean matches(Scenario s, String filter) { return INDEX.matches(s, filter); }
  static String filterText(String filter) { return INDEX.filterText(filter); }
}
