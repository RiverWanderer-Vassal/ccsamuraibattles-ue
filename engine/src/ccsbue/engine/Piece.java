// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Types.*;

/** A unit (group of blocks) or a leader block. */
public final class Piece implements ccue.engine.Msg.Ref, java.io.Serializable {
  public int id() { return id; }
  public final int id;
  public Side side;            // (Turncoat may change it)
  public final Kind kind;       // null for a leader
  /** Leader type (null for a unit). An Army Commander who leaves his tent acts as a foot leader. */
  public LeaderKind leaderKind;
  public final String name;     // leader name (or null for a unit)
  /** Image name (without .png): the sticker art. */
  public final String art;
  public Hex hex;               // null when off the battlefield
  public int blocks;
  public int startBlocks;
  public boolean gone;
  public String special;
  /** A community special unit (special=Monks, Ninja_Troopers, Akazonae: MY02, MY10, MY03). */
  public boolean is(String s) { return special != null && special.equals(s); }
  public static final String MONKS = "Monks", NINJA = "Ninja Troopers", AKAZONAE = "Akazonae";
  public String reserve;

  // ---- per-turn state (reset at the start of each turn) ----
  public boolean ordered;
  public int moved;             // hexes moved this turn
  public boolean moveDone;
  public boolean battled;
  /** Ordered this turn as one of Efficient Command's extra units (moves only; no card acts on it). */
  public boolean efficient;
  public boolean noBattle;      // may not battle this turn (terrain, moved too far, Insult...)
  public boolean detached;      // a leader ordered to split from his unit
  public boolean leaderJoined;  // a leader joined this unit: it may move no further this turn
  public int fires;             // Hold and Shoot: ranged combats made (2 allowed)
  public int extraDice;         // Shogun (+1) this turn
  public int extraMove;         // Katchu Keiba Victor (+2), Spirit of Haya-Ji (+1)
  public boolean through;       // Spirit of Haya-Ji: may move through units
  public Hex startHex;          // where it began the turn (Insult)

  Piece(int id, Side side, Kind kind, LeaderKind lk, String name, String art, Hex hex) {
    this.id = id; this.side = side; this.kind = kind; this.leaderKind = lk; this.name = name; this.art = art; this.hex = hex;
    this.blocks = kind == null ? 1 : kind.blocks; this.startBlocks = blocks;
  }
  public boolean isLeader() { return kind == null; }
  public boolean isCommander() { return leaderKind == LeaderKind.COMMANDER; }
  public boolean mountedLeader() { return leaderKind == LeaderKind.MOUNTED; }
  public boolean missile() { return kind != null && kind.missile(); }
  public int range() { return kind == null ? 0 : kind.range; }
  /** Leader status for Personal Challenge: commander 3, mounted 2, foot 1. */
  public int status() { return leaderKind == LeaderKind.COMMANDER ? 3 : leaderKind == LeaderKind.MOUNTED ? 2 : 1; }
  public void resetTurn() {
    ordered = false; moved = 0; moveDone = battled = noBattle = detached = leaderJoined = efficient = false;
    fires = 0; extraDice = 0; extraMove = 0; through = false; startHex = hex;
  }
  @Override public String toString() { return "#" + id + " " + (isLeader() ? name : side + " " + kind) + (hex == null ? "" : " @" + hex); }
}
