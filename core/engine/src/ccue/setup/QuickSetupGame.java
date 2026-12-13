package ccue.setup;

/**
 * What a game supplies to the Quick setup (docs/quick-setup.md): its current settings read back as a profile, and the
 * profile turned into its own preferences. Core asks only what the game can do; a game answers false for a choice it
 * does not have yet, and the page leaves that answer out.
 */
public interface QuickSetupGame {
  /** The player's settings now, as levels (the stored answers, or the game's preferences read back). */
  Profile current();
  /** Set the game's preferences from the profile. Called on the event thread; must be quick (set values only).
   *  Never touch VASSAL's global settings (mute, hover delay) or the log pointer flashes (core standard). */
  void apply(Profile p);
  /** Whether the game offers this way of drawing units (CCA has no Labels yet). */
  default boolean offers(Profile.Units u) { return true; }
  /** Whether the game has a Key moments sound level yet (until then the answer is left out). */
  default boolean offersKeyMoments() { return false; }
  /** False in the Guest build: there is no Start, so no Usual opponent page. */
  default boolean offersOpponent() { return true; }
  /** Whether the game has this solo system (CCN has no CDG Solo System yet; Normal is always there). */
  default boolean offers(Profile.SoloMode m) { return m == Profile.SoloMode.NORMAL; }
  /** The game's name for its earlier VASSAL module of this kind, as it reads after "I've played" (CCN: RULES_FREE "the
   *  v4 module", ASSISTED "the v5 module"); null when it has none. The play style page says which each style is closest
   *  to (TABLE: RULES_FREE; ADMIN: ASSISTED). */
  default String earlierModule(Profile.Earlier e) { return null; }
  /** Whether the game keeps a layout for each screen arrangement (ccue.ui.ScreenLayouts) and so asks Laptop or desktop. */
  default boolean offersScreen() { return false; }
  /** Whether the computer player is in this build (the VarRobot answer). */
  default boolean offersComputer() { return true; }
  /** Whether game results are sent yet (the tick shows only once the service runs). */
  default boolean offersResults() { return false; }
  /** The player's Discord account name when signed in (it is then the name shown in games, and the page shows it
   *  greyed instead of the name field); null when not signed in. */
  default String accountName() { return null; }
}
