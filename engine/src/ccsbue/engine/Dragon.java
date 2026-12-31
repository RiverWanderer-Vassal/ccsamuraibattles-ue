// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

/**
 * The 40 Dragon cards (GMT 2020 core deck, 37 titles). Cost = Honor & Fortune paid when played. The window says when a card
 * may be played (rule book, Dragon Cards: "A Dragon card must always be played during its indicated phase of play").
 */
public enum Dragon {
  //                                                 n  cost window
  ASHIGARU_ATTACK("Ashigaru Attack",                1, 1, Window.ALONGSIDE),
  NINJA_ASSASSIN("Ninja Assassin",                  1, 2, Window.ALONGSIDE),
  BRAVE_LEADER("Brave Leader",                      2, 1, Window.AFTER_OPP_CLOSE_ROLL),
  TACTICAL_WISDOM("Tactical Wisdom",                2, 1, Window.ALONGSIDE),
  PHYSICIAN("Physician",                            1, 1, Window.ALONGSIDE),
  AMBUSH("Ambush",                                  1, 2, Window.RESPOND),
  STRIKE_FEAR("Strike Fear",                        1, 2, Window.BEFORE_OWN_CLOSE),
  BLUE_DRAGON("Blue Dragon",                        1, 1, Window.ALONGSIDE),
  TURNCOAT("Turncoat",                              1, 4, Window.ALONGSIDE),
  DESPERATE_CHARGE("Desperate Charge",              1, 0, Window.BEFORE_OWN_CLOSE),
  FIRE_ARROWS("Fire Arrows",                        1, 1, Window.ALONGSIDE),
  BRAVE_MESSENGER("Brave Messenger",                1, 1, Window.ALONGSIDE),
  BRAVERY("Bravery",                                1, 1, Window.RESPOND),
  COWARDS("Cowards",                                1, 1, Window.BEFORE_OWN_CLOSE),
  FIRE_BY_RANK("Fire by Rank",                      1, 1, Window.ALONGSIDE),
  HEAD_COLLECTOR("Head Collector",                  1, 1, Window.BEFORE_OWN_CLOSE),
  KATCHU_KEIBA_VICTOR("Katchu Keiba Victor",        1, 1, Window.MOVEMENT),
  LEGENDARY_COMBAT("Legendary Combat",              1, 1, Window.AFTER_SUCCESS),
  INSULT("Insult",                                  1, 2, Window.OPP_LEADER_MOVE),
  FOLLOWERS_OF_BISHAMON("Followers of Bishamon",    1, 3, Window.OPP_CARD),
  PERSONAL_CHALLENGE("Personal Challenge",          2, 1, Window.BEFORE_OWN_CLOSE),
  MOVE_AS_THE_WIND("Move as the Wind",              1, 2, Window.ALONGSIDE),
  NINJA_THIEF("Ninja Thief",                        1, 2, Window.ALONGSIDE),
  PRACTICE_OF_AIKIDO("Practice of Aikido",          1, 1, Window.RESPOND),
  PANIC("Panic",                                    1, 3, Window.ALONGSIDE),
  RED_DRAGON("Red Dragon",                          1, 3, Window.ALONGSIDE),
  RICE_FAMINE("Rice Famine",                        1, 2, Window.ALONGSIDE),
  REVENGE("Revenge",                                1, 1, Window.BEFORE_BATTLE_BACK),
  SHOT_PROOF_ARMOR("Shot Proof Armor",              1, 1, Window.AFTER_OPP_RANGED_ROLL),
  SPIRIT_OF_KISHIJOTEN("Spirit of Kishijoten",      1, 1, Window.AFTER_OWN_CLOSE_ROLL),
  SPIRIT_OF_HAYA_JI("Spirit of Haya-Ji",            1, 1, Window.MOVEMENT),
  TEA_CEREMONY("Tea Ceremony",                      1, 1, Window.ALONGSIDE),
  TIMID_SUCCESS("Timid Success",                    1, 1, Window.OPP_GAIN_GROUND),
  WILD_WINDS("Wild Winds",                          1, 2, Window.OPP_CARD),
  WHITE_DRAGON("White Dragon",                      1, 2, Window.ALONGSIDE),
  WHITE_FOX_SPIRIT("White Fox Spirit",              1, 3, Window.OPP_CARD),
  WISE_ADVISOR("Wise Advisor",                      1, 3, Window.END_OF_TURN),
  // hidden hands: a Dragon card nobody has shown is held as a stand-in, as the Command cards are (Card H01..H64; Mark,
  // 31 Dec 2026: "protect dragon cards"); no copies in the deck, no window
  X01("Hidden Dragon card", 0, 0, Window.HIDDEN), X02("Hidden Dragon card", 0, 0, Window.HIDDEN), X03("Hidden Dragon card", 0, 0, Window.HIDDEN), X04("Hidden Dragon card", 0, 0, Window.HIDDEN), X05("Hidden Dragon card", 0, 0, Window.HIDDEN), X06("Hidden Dragon card", 0, 0, Window.HIDDEN), X07("Hidden Dragon card", 0, 0, Window.HIDDEN), X08("Hidden Dragon card", 0, 0, Window.HIDDEN), X09("Hidden Dragon card", 0, 0, Window.HIDDEN), X10("Hidden Dragon card", 0, 0, Window.HIDDEN), X11("Hidden Dragon card", 0, 0, Window.HIDDEN), X12("Hidden Dragon card", 0, 0, Window.HIDDEN), X13("Hidden Dragon card", 0, 0, Window.HIDDEN), X14("Hidden Dragon card", 0, 0, Window.HIDDEN), X15("Hidden Dragon card", 0, 0, Window.HIDDEN), X16("Hidden Dragon card", 0, 0, Window.HIDDEN), X17("Hidden Dragon card", 0, 0, Window.HIDDEN), X18("Hidden Dragon card", 0, 0, Window.HIDDEN), X19("Hidden Dragon card", 0, 0, Window.HIDDEN), X20("Hidden Dragon card", 0, 0, Window.HIDDEN), X21("Hidden Dragon card", 0, 0, Window.HIDDEN), X22("Hidden Dragon card", 0, 0, Window.HIDDEN), X23("Hidden Dragon card", 0, 0, Window.HIDDEN), X24("Hidden Dragon card", 0, 0, Window.HIDDEN), X25("Hidden Dragon card", 0, 0, Window.HIDDEN), X26("Hidden Dragon card", 0, 0, Window.HIDDEN), X27("Hidden Dragon card", 0, 0, Window.HIDDEN), X28("Hidden Dragon card", 0, 0, Window.HIDDEN), X29("Hidden Dragon card", 0, 0, Window.HIDDEN), X30("Hidden Dragon card", 0, 0, Window.HIDDEN), X31("Hidden Dragon card", 0, 0, Window.HIDDEN), X32("Hidden Dragon card", 0, 0, Window.HIDDEN), X33("Hidden Dragon card", 0, 0, Window.HIDDEN), X34("Hidden Dragon card", 0, 0, Window.HIDDEN), X35("Hidden Dragon card", 0, 0, Window.HIDDEN), X36("Hidden Dragon card", 0, 0, Window.HIDDEN), X37("Hidden Dragon card", 0, 0, Window.HIDDEN), X38("Hidden Dragon card", 0, 0, Window.HIDDEN), X39("Hidden Dragon card", 0, 0, Window.HIDDEN), X40("Hidden Dragon card", 0, 0, Window.HIDDEN);

  /** When a card may be played (from the card's Phase of Play). */
  public enum Window {
    ALONGSIDE,             // alongside your Command card (before orders)
    OPP_CARD,              // after your opponent's Command card is played (before it acts)
    MOVEMENT,              // during your movement (on one of your ordered units)
    OPP_LEADER_MOVE,       // in reaction to your opponent's leader movement
    BEFORE_OWN_CLOSE,      // before your close combat roll (you are attacking)
    RESPOND,               // before your opponent's close combat roll (you are defending)
    AFTER_OWN_CLOSE_ROLL,  // after your close combat roll
    AFTER_OPP_CLOSE_ROLL,  // after your opponent's close combat roll
    AFTER_OPP_RANGED_ROLL, // after one of your opponent's ranged combat rolls
    BEFORE_BATTLE_BACK,    // before your battle back roll
    AFTER_SUCCESS,         // after your successful close combat
    OPP_GAIN_GROUND,       // in reaction to your opponent's unit gaining ground
    END_OF_TURN,           // at the end of your turn
    HIDDEN                 // a stand-in (hidden hands): never played as itself
  }

  public final String title; public final int count, cost; public final Window window;
  Dragon(String t, int n, int c, Window w) { title = t; count = n; cost = c; window = w; }
  /** A stand-in for a Dragon card nobody has shown (hidden hands). */
  public boolean isHidden() { return window == Window.HIDDEN; }
  @Override public String toString() { return title; }
}
