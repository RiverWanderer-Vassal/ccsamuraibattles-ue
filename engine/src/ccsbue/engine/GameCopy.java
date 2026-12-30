// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A deep copy of a game as it stands, for the turn planner's play-outs (ported from Medieval's, 30 Dec 2026). The copy
 * shares only what never changes (the scenario, hexes, messages, recorded actions, enums, strings), gets a fresh board
 * with the same terrain and its own random source. Every field of Game is copied by reflection, everything it holds by
 * Java serialization in one stream (shared parts resolved back to the originals), so a field added later is copied too;
 * a type that is not Serializable makes it give up (null), never copy wrongly. Checked against replays by CopyCheck.
 */
final class GameCopy {
  private GameCopy() {}
  static final boolean DEBUG = Boolean.getBoolean("gamecopy.debug");
  /** Fields of Game that are not copied: set by the constructor, or per computer. */
  private static final Set<String> SKIP = new HashSet<>(Arrays.asList("scenario", "board", "rng", "current", "logListener", "steer", "hhBefore", "serviceReroll", "reshuffling"));
  private static volatile List<Field> GAME_FIELDS;

  static Game of(Game g) { return of(g, new SecureRandom()); }
  /** A copy that rolls from {@code rng} (the turn planner's rollouts: the same seed gives the same dice). */
  static Game of(Game g, Random rng) {
    if (g.current != null) return null;   // a step is being applied
    try {
      List<Field> fs = gameFields();
      Object[] vals = new Object[fs.size()], flat = new Object[fs.size()];
      for (int i = 0; i < vals.length; i++) {   // what holds only unchanging things (the record, the log) is copied directly: quick
        Object v = fs.get(i).get(g), f = flat(v);
        if (f != null) { flat[i] = f; vals[i] = null; } else vals[i] = v;
      }
      Game c = new Game(g.scenario, rng);
      c.board.copyFrom(g.board);
      List<Object> shared = new ArrayList<>();
      java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream(1 << 16);
      try (Out out = new Out(bytes, g, shared)) { out.writeObject(vals); }
      Object[] copied;
      try (In in = new In(new java.io.ByteArrayInputStream(bytes.toByteArray()), g, c, shared)) { copied = (Object[]) in.readObject(); }
      for (int i = 0; i < copied.length; i++) put(fs.get(i), c, flat[i] != null ? (flat[i] == NULL ? null : flat[i]) : copied[i]);
      return c;
    } catch (Exception | LinkageError e) { if (DEBUG) e.printStackTrace(); return null; }   // the caller replays instead
  }

  private static List<Field> gameFields() {
    List<Field> l = GAME_FIELDS;
    if (l != null) return l;
    l = new ArrayList<>();
    for (Field f : Game.class.getDeclaredFields()) {
      if (Modifier.isStatic(f.getModifiers()) || SKIP.contains(f.getName()) || f.getName().startsWith("steer")) continue;   // steering (log import, the Yuki relay): never the copy's
      f.setAccessible(true); l.add(f);
    }
    return GAME_FIELDS = l;
  }
  /** A field of the new game: a final one is a container made by the constructor, filled in place. */
  @SuppressWarnings({ "unchecked", "rawtypes" })
  private static void put(Field f, Game c, Object v) throws IllegalAccessException {
    if (!Modifier.isFinal(f.getModifiers())) { f.set(c, v); return; }
    Object mine = f.get(c);
    if (mine instanceof Collection && (v == null || v instanceof Collection)) { ((Collection) mine).clear(); if (v != null) ((Collection) mine).addAll((Collection) v); }
    else if (mine instanceof Map && (v == null || v instanceof Map)) { ((Map) mine).clear(); if (v != null) ((Map) mine).putAll((Map) v); }
    else if (!Objects.equals(mine, v)) throw new IllegalStateException("final " + f.getName());
  }
  private static final Object NULL = new Object();
  private static boolean fixed(Object o) {
    return o == null || o instanceof String || o instanceof Number || o instanceof Boolean || o instanceof Character || o instanceof Enum || shared(o);
  }
  /** A copy of a value that holds only unchanging things (NULL for an unchanging value itself), else null. */
  @SuppressWarnings({ "unchecked", "rawtypes" })
  private static Object flat(Object v) {
    if (v == null) return NULL;
    if (fixed(v)) return v;
    Class<?> k = v.getClass();
    if (v instanceof Collection) {
      for (Object x : (Collection) v) if (!fixed(x)) return null;
      if (k == ArrayList.class) return new ArrayList<>((Collection) v);
      if (k == ArrayDeque.class) return new ArrayDeque<>((Collection) v);
      if (k == HashSet.class) return new HashSet<>((Collection) v);
      if (k == LinkedHashSet.class) return new LinkedHashSet<>((Collection) v);
      if (k == TreeSet.class && ((TreeSet) v).comparator() == null) return new TreeSet<>((Collection) v);
      if (v instanceof EnumSet) return ((EnumSet) v).clone();
      return null;
    }
    if (v instanceof Map) {
      for (Map.Entry e : ((Map<?, ?>) v).entrySet()) if (!fixed(e.getKey()) || !fixed(e.getValue())) return null;
      if (k == HashMap.class) return new HashMap<>((Map) v);
      if (k == LinkedHashMap.class) return new LinkedHashMap<>((Map) v);
      if (k == TreeMap.class && ((TreeMap) v).comparator() == null) return new TreeMap<>((Map) v);
      if (k == EnumMap.class) return new EnumMap<>((EnumMap) v);
      return null;
    }
    return null;
  }
  /** Shared with the original, never copied: they do not change. */
  private static boolean shared(Object o) {
    return o instanceof Board.Hex || o instanceof ccue.engine.Msg || o instanceof ccue.engine.Msg.P || o instanceof ccue.engine.Msg.K
        || o instanceof ccue.engine.Msg.Join || o instanceof ccue.engine.Msg.Dice || o instanceof Scenario || o instanceof Action || o instanceof Board;
  }
  /** Stands for a shared object (by its place in the list), the game or its board in the stream. */
  private static final class Token implements java.io.Serializable { final int n; Token(int n) { this.n = n; } }
  private static final int GAME = -1, BOARD = -2;
  private static final class Out extends java.io.ObjectOutputStream {
    final Game g; final List<Object> shared; final IdentityHashMap<Object, Integer> seen = new IdentityHashMap<>();
    Out(java.io.OutputStream o, Game g, List<Object> shared) throws java.io.IOException { super(o); this.g = g; this.shared = shared; enableReplaceObject(true); }
    @Override protected Object replaceObject(Object o) {
      if (o == g) return new Token(GAME);
      if (o == g.board) return new Token(BOARD);
      if (o != null && shared(o)) { Integer n = seen.get(o); if (n == null) { n = shared.size(); shared.add(o); seen.put(o, n); } return new Token(n); }
      return o;
    }
  }
  private static final class In extends java.io.ObjectInputStream {
    final Game g, c; final List<Object> shared;
    In(java.io.InputStream i, Game g, Game c, List<Object> shared) throws java.io.IOException { super(i); this.g = g; this.c = c; this.shared = shared; enableResolveObject(true); }
    @Override protected Class<?> resolveClass(java.io.ObjectStreamClass d) throws java.io.IOException, ClassNotFoundException {
      try { return Class.forName(d.getName(), false, GameCopy.class.getClassLoader()); }   // the module's own loader (VASSAL)
      catch (ClassNotFoundException e) { return super.resolveClass(d); }
    }
    @Override protected Object resolveObject(Object o) {
      if (!(o instanceof Token)) return o;
      int n = ((Token) o).n;
      return n == GAME ? c : n == BOARD ? c.board : shared.get(n);
    }
  }
}
