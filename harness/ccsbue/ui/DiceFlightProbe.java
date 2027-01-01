package ccsbue.ui;

/** For CCSBHarness -DdiceFlight (core DiceFlight, v0.245.0): dice in the air and the dice repaint timer, read on the Swing thread. */
public final class DiceFlightProbe {
  /** {dice in the air, dice timer running} as 0/1. */
  public static int[] probe(BoardCanvas b) { return new int[] { b.diceMoving() ? 1 : 0, b.diceTimer.isRunning() ? 1 : 0 }; }
}
