// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.Card;
import ccsbue.engine.Dragon;
import java.awt.image.BufferedImage;

/** Command and Dragon card faces: the GMT card scans of the v2 module (400 × 546), by file name. */
public final class CardFaces {
  private CardFaces() {}

  /** The scan's file name for a Command card (one of its copies). */
  public static String file(Card c) {
    switch (c) {
      case ORDER_1_LEFT: return "01.png"; case ORDER_1_CENTER: return "20.png"; case ORDER_1_RIGHT: return "22.png";
      case ORDER_2_LEFT: return "24.png"; case ORDER_2_CENTER: return "02.png"; case ORDER_2_RIGHT: return "26.png";
      case ORDER_3_LEFT: return "30.png"; case ORDER_3_CENTER: return "35.png"; case ORDER_3_RIGHT: return "03.png";
      case CRANES_WING: return "44.png"; case FLYING_GEESE: return "06.png"; case OUT_FLANKED: return "46.png";
      case TIGER_TAIL_LEFT: return "48.png"; case TIGER_TAIL_RIGHT: return "10.png";
      case ADVANCE_LEFT: return "04.png"; case ADVANCE_CENTER: return "39.png"; case ADVANCE_RIGHT: return "41.png";
      case ORDER_CIRCLE: return "07.png"; case ORDER_TRIANGLE: return "08.png"; case ORDER_SQUARE: return "09.png";
      case CAVALRY_CHARGE: return "11.png"; case COUNTER_ATTACK: return "15.png"; case FIRST_STRIKE: return "52.png";
      case HOLD_AND_SHOOT: return "12.png"; case INFANTRY_ONSLAUGHT: return "54.png"; case LEADERSHIP: return "14.png";
      case SERPENT_COMMAND: return "56.png"; case SHOGUN: return "05.png";
      default: return "BlankCard.png";
    }
  }
  /** The scan's file name for a Dragon card. */
  public static String file(Dragon d) {
    switch (d) {
      case ASHIGARU_ATTACK: return "Dragon_01.png"; case NINJA_ASSASSIN: return "Dragon_02.png"; case BRAVE_LEADER: return "Dragon_03.png";
      case TACTICAL_WISDOM: return "Dragon_04.png"; case PHYSICIAN: return "Dragon_05.png"; case AMBUSH: return "Dragon_06.png";
      case STRIKE_FEAR: return "Dragon_07.png"; case BLUE_DRAGON: return "Dragon_08.png"; case WISE_ADVISOR: return "Dragon_09.png";
      case TURNCOAT: return "Dragon_10.png"; case DESPERATE_CHARGE: return "Dragon_11.png"; case FIRE_ARROWS: return "Dragon_12.png";
      case BRAVE_MESSENGER: return "Dragon_13.png"; case BRAVERY: return "Dragon_14.png"; case COWARDS: return "Dragon_15.png";
      case FIRE_BY_RANK: return "Dragon_18.png"; case HEAD_COLLECTOR: return "Dragon_19.png"; case KATCHU_KEIBA_VICTOR: return "Dragon_20.png";
      case LEGENDARY_COMBAT: return "Dragon_21.png"; case INSULT: return "Dragon_22.png"; case FOLLOWERS_OF_BISHAMON: return "Dragon_23.png";
      case PERSONAL_CHALLENGE: return "Dragon_24.png"; case MOVE_AS_THE_WIND: return "Dragon_26.png"; case NINJA_THIEF: return "Dragon_27.png";
      case PRACTICE_OF_AIKIDO: return "Dragon_28.png"; case PANIC: return "Dragon_29.png"; case RED_DRAGON: return "Dragon_30.png";
      case RICE_FAMINE: return "Dragon_31.png"; case REVENGE: return "Dragon_32.png"; case SHOT_PROOF_ARMOR: return "Dragon_33.png";
      case SPIRIT_OF_KISHIJOTEN: return "Dragon_34.png"; case SPIRIT_OF_HAYA_JI: return "Dragon_35.png"; case TEA_CEREMONY: return "Dragon_36.png";
      case TIMID_SUCCESS: return "Dragon_37.png"; case WILD_WINDS: return "Dragon_38.png"; case WHITE_DRAGON: return "Dragon_39.png";
      default: return "Dragon_40.png";   // White Fox Spirit
    }
  }
  public static BufferedImage image(Card c) { return c == null ? null : c.isHidden() ? back() : Art.get(file(c)); }   // (hidden hands: a card this computer may not see)
  /** Dragon card faces: GMT's, or the community reskinned deck ("Event cards": layout by Alessandro Crespi after
   *  Minakami Yuki's idea, published on commandsandcolors.net) when that view option is on. Same effects, other names. */
  static boolean yuki() { return ViewOptions.on(ViewOptions.Opt.YUKI_DRAGON_DECK) && Art.get("YukiDragon_BACK.png") != null; }
  public static BufferedImage image(Dragon d) { return d == null ? null : d.isHidden() ? dragonBack() : Art.get(yuki() ? "YukiDragon_" + d.name() + ".png" : file(d)); }   // (hidden hands: a Dragon card this computer may not see)
  public static BufferedImage back() { return Art.get("CommandCardBack.png"); }
  public static BufferedImage dragonBack() { return Art.get(yuki() ? "YukiDragon_BACK.png" : "Dragon_1.png"); }
}
