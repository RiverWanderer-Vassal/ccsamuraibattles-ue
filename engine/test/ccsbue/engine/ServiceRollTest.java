// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Fair;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.regex.*;

/**
 * Secure dice from the UE dice service (stage 3), against a running copy of it: the fairplay-service repo: npm run migrate:local, a test key pair in .dev.vars (MODULES including CCSBue), npx wrangler dev --local.
 * Run with -Dccsbue.diceUrl=http://localhost:8787 -Dccsbue.diceKey=<the public key it prints>.
 */
public final class ServiceRollTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static final HttpClient HTTP = HttpClient.newHttpClient();
  static final String URL = System.getProperty("ccsbue.diceUrl", "http://localhost:8787");
  static String post(String path, String body) throws Exception {
    return HTTP.send(HttpRequest.newBuilder(URI.create(URL + path)).header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString()).body();
  }
  static String f(String json, String k) { Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*(\"([^\"]*)\"|(\\d+))").matcher(json); return m.find() ? (m.group(2) != null ? m.group(2) : m.group(3)) : null; }
  static String last; static int high = 1;
  static Action seeded(String gid, int seq, Action a) throws Exception {
    String hash = Fair.actionHash(a.core());
    String b = post("/games/" + gid + "/rolls", "{\"n\":" + seq + ",\"actionHash\":\"" + hash + "\"}"); last = b;
    if (f(b, "seed") == null) return null;
    return a.withSeed('S', f(b, "seed"), f(b, "n") + ":" + f(b, "sig"));
  }
  static boolean refused(Game g, Action a) { try { g.applyRecorded(a); return false; } catch (IllegalArgumentException ex) { return true; } }

  public static void main(String[] args) throws Exception {
    check(Fair.serviceAvailable(), "a service key is set (-Dccsbue.diceKey)");
    Fair.SERVICE_MODULE = "CCSBue";
    Scenario sc = Scenario.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(System.getProperty("scen", "engine/src/ccsbue/scenarios/G15.txt"))), "UTF-8"));
    String gid = f(post("/games", "{\"module\":\"CCSBue\",\"label\":\"ServiceRollTest\"}"), "gameId");
    Set<String> opts = new TreeSet<>(Collections.singleton("DICE:" + gid));
    Game g = new Game(sc, new Random(5));
    g.applyRecorded(seeded(gid, 1, Game.startAction(opts)));
    check(gid.equals(g.diceGame()), "the game knows its service id");
    Random r = new Random(5); int secured = 1; boolean undoDone = false, tamperDone = false;
    for (int step = 0; step < 400 && g.phase() != Game.Phase.OVER; step++) {
      Action a = new RandomPlayer(r).choose(g);
      Game copy = Game.replay(sc, g.encodedHistory()); copy.applyRecorded(Action.decode(a.encode()));
      if (!copy.lastStepRevealed()) { g.applyRecorded(Action.decode(a.encode())); continue; }
      int seq = Math.max(g.nextServiceSeq(), high + 1);   // as the client does: numbers used by undone actions stay used
      Action x = seeded(gid, seq, Action.decode(a.core()));
      check(x != null && x.proof().startsWith(seq + ":"), "the number asked for is issued: " + seq + " " + last);
      if (!tamperDone) {
        Action bad = Action.decode(x.encode()); bad.withSeed('S', x.seed().replace(x.seed().charAt(0), x.seed().charAt(0) == 'a' ? 'b' : 'a'), x.proof());
        check(refused(g, bad), "a changed seed is refused");
        Action wrongSeq = seeded(gid, seq, Action.decode(a.core()));   // same answer again (idempotent)
        check(wrongSeq.seed().equals(x.seed()), "asking again gives the same seed");
        tamperDone = true;
      }
      g.applyRecorded(x); secured++; high = Math.max(high, seq);
      if (!undoDone && seq > 20) {   // undo, then a different action at the same number: attempt 2, marked as a re-roll
        List<String> h = g.encodedHistory(); Game u = Game.replay(sc, h.subList(0, h.size() - 1));
        Action other = null;
        for (int tries = 0; tries < 50 && other == null; tries++) {
          Action c = new RandomPlayer(new Random(tries)).choose(u);
          if (c.core().equals(a.core())) continue;
          Game cp = Game.replay(sc, u.encodedHistory()); try { cp.applyRecorded(Action.decode(c.encode())); } catch (IllegalArgumentException ex) { continue; }
          if (cp.lastStepRevealed()) other = c;
        }
        if (other != null) {
          Action no = seeded(gid, u.nextServiceSeq(), Action.decode(other.core()));
          check(no == null && last.contains("different action"), "a used number is refused for a different action: " + last);
          Action y = seeded(gid, seq + 1, Action.decode(other.core()));   // the next number (the client finds it from the audit record)
          check(y != null, "the next number is issued"); high = seq + 1;
          int before = u.logMsgs().size(); u.applyRecorded(y);
          boolean marked = false; for (int i = before; i < u.logMsgs().size(); i++) if (u.logMark(i) == 'R') marked = true;
          check(marked, "a re-roll is marked in the log");
          undoDone = true;
        }
      }
    }
    int[] c = g.randomCounts();
    check(c[1] == 0 && c[0] == secured, "every roll and draw secured, the opening deal included: " + Arrays.toString(c));
    check(Game.replay(sc, g.encodedHistory()).log().equals(g.log()), "replays identically");
    Fair.SERVICE_KEYS.clear(); Fair.SERVICE_KEYS.add("00".repeat(32));
    boolean wrongKey = false; try { Game.replay(sc, g.encodedHistory()); } catch (IllegalArgumentException ex) { wrongKey = true; }
    check(wrongKey, "rolls signed by another key are refused");
    System.out.println("service rolls: secured " + secured + "; passed " + pass + ", failed " + fail);
    if (fail > 0) System.exit(1);
  }
}
