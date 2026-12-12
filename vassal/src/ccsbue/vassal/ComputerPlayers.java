// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccsbue.engine.Action;
import ccsbue.engine.Game;
import ccsbue.engine.HeuristicBot;
import ccsbue.ui.I18n;
import ccue.ai.Bot;
import ccue.seat.SeatPlayer;
import ccue.seat.SeatPlayers;
import java.util.LinkedHashMap;
import java.util.function.Supplier;

/**
 * Computer players, offered through core's computer seat (cc-ue-core v0.7.0, {@code ccue.seat}): VarRobot, the
 * Standard level ({@link HeuristicBot}, ported from CCA UE's in 0.0.12; Mark, 30 Nov 2026: "develop bots for CCM and
 * CCSB"). Not in the Guest Module (tools/package.sh strips this class and the bot).
 */
final class ComputerPlayers {
  private ComputerPlayers() { }
  static final String ID = "ccsbue-bots", VERSION = "1";
  static final String STANDARD = "STANDARD";

  static SeatPlayer<Game, Action> player(String moduleVersion) {
    LinkedHashMap<String, Supplier<Bot<Game, Action>>> levels = new LinkedHashMap<>();
    levels.put(STANDARD, BOT);
    return SeatPlayer.of(ID, VERSION, moduleVersion, levels, l -> I18n.t("ui.ai.level." + l));
  }
  /** Register the built-in players (once; a second call keeps the first). */
  static void registerBuiltIn(String moduleVersion) { if (BOT != null) SeatPlayers.register(player(moduleVersion), null); }
  /** The bot's maker: VarRobot. */
  static final Supplier<Bot<Game, Action>> BOT = HeuristicBot::new;
}
