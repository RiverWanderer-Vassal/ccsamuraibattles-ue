package ccue.table;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.util.Base64;
import java.util.function.BiConsumer;
import java.util.function.Function;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * A player's identity at the table (spec "Underneath: Identity"). Each module makes a key pair once, from fresh random
 * key material and nothing VASSAL saves, and keeps it in the player's own preferences. Only the public half is ever
 * sent; its fingerprint is the public {@link #tag()} that the seat record keys on. A player proves a tag by signing the
 * host's one-time challenge ({@link #sign}), so a tag copied from the room cannot be used by anyone else, and a second
 * live copy of a tag is refused. Never VASSAL's getUserId(), which is the player's password.
 *
 * <p>{@link #export} and {@link #importFrom} move the identity to another computer under a passphrase (PBKDF2 and
 * AES-GCM), for the secure-hands work ("Move my player identity"), so nothing has to change in the record when it comes.
 */
public final class Identity {
  /** The preference that holds the key pair (PKCS#8 private and X.509 public, Base64, joined by '.'). */
  public static final String PREF = "ccue.table.identity";
  private static final String TAG_DOMAIN = "ccue-table-tag:";
  private final PrivateKey priv; private final PublicKey pub; private final String tag, pubText;

  private Identity(KeyPair kp) {
    priv = kp.getPrivate(); pub = kp.getPublic();
    pubText = Base64.getEncoder().encodeToString(pub.getEncoded());
    tag = tagOf(pubText);
  }

  /** The player's identity from his preferences, made (and stored) the first time. */
  public static Identity load(Function<String, String> get, BiConsumer<String, String> put) {
    String s = get.apply(PREF);
    if (s != null && !s.isEmpty()) try { return new Identity(parse(s)); } catch (GeneralSecurityException | RuntimeException e) { /* unreadable: a new one */ }
    Identity id = fresh();
    put.accept(PREF, id.stored());
    return id;
  }
  /** A new identity from fresh random key material (tests, and the first run). */
  public static Identity fresh() {
    try {
      KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
      g.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
      return new Identity(g.generateKeyPair());
    } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  String stored() { Base64.Encoder b = Base64.getEncoder(); return b.encodeToString(priv.getEncoded()) + "." + b.encodeToString(pub.getEncoded()); }
  static KeyPair parse(String s) throws GeneralSecurityException {
    String[] p = s.split("\\.");
    KeyFactory f = KeyFactory.getInstance("EC");
    PrivateKey k = f.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(p[0])));
    PublicKey q = f.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(p[1])));
    return new KeyPair(q, k);
  }

  /** The public tag: 24 hex digits of the public key's SHA-256 fingerprint. */
  public String tag() { return tag; }
  /** The public key as sent with a hello (Base64). */
  public String publicKey() { return pubText; }

  public static String tagOf(String publicKey) {
    try {
      byte[] h = MessageDigest.getInstance("SHA-256").digest((TAG_DOMAIN + publicKey).getBytes(StandardCharsets.UTF_8));
      StringBuilder b = new StringBuilder(); for (int i = 0; i < 12; i++) b.append(String.format("%02x", h[i] & 0xff));
      return b.toString();
    } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }

  /** A secret for one purpose, derived from the private key (HMAC-SHA256 over its encoding, keyed by the purpose), so it
   *  moves with {@link #export} and never leaves this computer. Hidden hands use {@code secret("cchand1")} as the root of
   *  the seat keys (ccue.engine.Hands.seatKey; docs/fair-play.md rule 13). */
  public byte[] secret(String purpose) {
    try {
      javax.crypto.Mac m = javax.crypto.Mac.getInstance("HmacSHA256");
      m.init(new SecretKeySpec(("ccue-identity-secret:" + purpose).getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return m.doFinal(priv.getEncoded());
    } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }

  /** The answer to a host's challenge: a signature over "ccue-table-proof:" + challenge + ":" + tag. */
  public String sign(String challenge) {
    try {
      Signature s = Signature.getInstance("SHA256withECDSA"); s.initSign(priv);
      s.update(proofText(challenge, tag)); return Base64.getEncoder().encodeToString(s.sign());
    } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  /** Whether {@code signature} proves {@code tag} for this challenge: the key's fingerprint is the tag and it signed. */
  public static boolean verify(String tag, String publicKey, String challenge, String signature) {
    if (tag == null || publicKey == null || signature == null || !tag.equals(tagOf(publicKey))) return false;
    try {
      PublicKey q = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)));
      Signature s = Signature.getInstance("SHA256withECDSA"); s.initVerify(q);
      s.update(proofText(challenge, tag)); return s.verify(Base64.getDecoder().decode(signature));
    } catch (GeneralSecurityException | IllegalArgumentException e) { return false; }
  }
  static byte[] proofText(String challenge, String tag) { return ("ccue-table-proof:" + challenge + ":" + tag).getBytes(StandardCharsets.UTF_8); }

  // ---------------------------------------------------------------- moving it to another computer

  private static final int ITER = 210_000;
  /** The identity as text to carry to another computer, readable only with the passphrase. */
  public String export(char[] passphrase) {
    try {
      SecureRandom r = new SecureRandom(); byte[] salt = new byte[16], iv = new byte[12]; r.nextBytes(salt); r.nextBytes(iv);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key(passphrase, salt), new GCMParameterSpec(128, iv));
      byte[] ct = c.doFinal(stored().getBytes(StandardCharsets.UTF_8));
      return "UEID1:" + Base64.getEncoder().encodeToString(ByteBuffer.allocate(28 + ct.length).put(salt).put(iv).put(ct).array());
    } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }
  /** An exported identity, or null if the passphrase is wrong or the text is not one. Store it with {@link #save}. */
  public static Identity importFrom(String text, char[] passphrase) {
    try {
      if (text == null || !text.startsWith("UEID1:")) return null;
      byte[] all = Base64.getDecoder().decode(text.substring(6).trim());
      byte[] salt = java.util.Arrays.copyOfRange(all, 0, 16), iv = java.util.Arrays.copyOfRange(all, 16, 28), ct = java.util.Arrays.copyOfRange(all, 28, all.length);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(passphrase, salt), new GCMParameterSpec(128, iv));
      return new Identity(parse(new String(c.doFinal(ct), StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException | RuntimeException e) { return null; }
  }
  public void save(BiConsumer<String, String> put) { put.accept(PREF, stored()); }
  private static SecretKeySpec key(char[] pass, byte[] salt) throws GeneralSecurityException {
    byte[] k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(pass, salt, ITER, 256)).getEncoded();
    return new SecretKeySpec(k, "AES");
  }
}
