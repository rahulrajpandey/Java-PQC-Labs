package com.settlesafe.ch05;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Provider;
import java.security.SecureRandom;
import java.security.spec.NamedParameterSpec;
import java.util.Arrays;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.KDF;
import javax.crypto.KEM;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.HKDFParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.bouncycastle.crypto.SecretWithEncapsulation;
import org.bouncycastle.crypto.params.AsymmetricKeyParameter;
import org.bouncycastle.crypto.util.PrivateKeyFactory;
import org.bouncycastle.crypto.util.PublicKeyFactory;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.pqc.crypto.xwing.XWingKEMExtractor;
import org.bouncycastle.pqc.crypto.xwing.XWingKEMGenerator;
import org.bouncycastle.pqc.crypto.xwing.XWingPrivateKeyParameters;
import org.bouncycastle.pqc.crypto.xwing.XWingPublicKeyParameters;

/** Demonstrates explicit suite selection, a versioned envelope, and downgrade rejection. */
public final class PqcHybridEnvelopeDemo {
  private static final byte[] MAGIC = {'S', 'S', 'P', 'Q'};
  private static final int FORMAT_VERSION = 2;
  private static final int HEADER_BYTES = 8;
  private static final int HKDF_SALT_BYTES = 32;
  private static final int GCM_NONCE_BYTES = 12;
  private static final int GCM_TAG_BITS = 128;
  private static final int MAX_CIPHERTEXT_BYTES = 1_048_576;
  private static final String KDF_ALGORITHM = "HKDF-SHA256";
  private static final String AEAD_TRANSFORMATION = "AES/GCM/NoPadding";
  private static final byte[] PAYOUT_INSTRUCTION =
      "{\"payoutId\":\"payout-2048\",\"merchantId\":\"merchant-042\",\"amount\":\"125.50\",\"currency\":\"USD\",\"destination\":\"acct-demo-7890\"}"
          .getBytes(StandardCharsets.UTF_8);

  private PqcHybridEnvelopeDemo() {}

  public static void main(String[] args) {
    try {
      System.out.println(runDemo().toJson());
    } catch (GeneralSecurityException exception) {
      System.err.println("The Java runtime could not run the Chapter 5 hybrid-envelope demo.");
      exception.printStackTrace(System.err);
      System.exit(1);
    }
  }

  public static DemoReport runDemo() throws GeneralSecurityException {
    SecureRandom random = new SecureRandom();
    SuiteResult pqOnly = runSuite(CryptoSuite.ML_KEM_768, random);
    SuiteResult hybrid = runSuite(CryptoSuite.X_WING, random);

    boolean downgradeAttemptRejected =
        rejectedByPolicy(
            pqOnly.wireBytes(), pqOnly.recipientKeys().getPrivate(), ReceiverPolicy.REQUIRE_HYBRID);

    byte[] changedCiphertext = hybrid.wireBytes().clone();
    changedCiphertext[changedCiphertext.length - 1] ^= 1;
    boolean tamperedCiphertextRejected = false;
    try {
      open(changedCiphertext, hybrid.recipientKeys().getPrivate(), ReceiverPolicy.REQUIRE_HYBRID);
    } catch (AEADBadTagException expected) {
      tamperedCiphertextRejected = true;
    }

    byte[] unsupportedVersion = hybrid.wireBytes().clone();
    unsupportedVersion[4] = (byte) (FORMAT_VERSION + 1);
    boolean unsupportedVersionRejected =
        rejectedByPolicy(
            unsupportedVersion, hybrid.recipientKeys().getPrivate(), ReceiverPolicy.REQUIRE_HYBRID);

    return new DemoReport(
        Runtime.version().feature(),
        FORMAT_VERSION,
        PAYOUT_INSTRUCTION.length,
        result(pqOnly),
        result(hybrid),
        pqOnly.roundTripMatches(),
        hybrid.roundTripMatches(),
        downgradeAttemptRejected,
        tamperedCiphertextRejected,
        unsupportedVersionRejected);
  }

  private static SuiteResult runSuite(CryptoSuite suite, SecureRandom random)
      throws GeneralSecurityException {
    Provider provider = providerFor(suite);
    KeyPair recipientKeys = generateKeyPair(suite, provider, random);
    SealedEnvelope sealed = seal(PAYOUT_INSTRUCTION, suite, recipientKeys.getPublic(), random);
    byte[] recovered =
        open(sealed.wireBytes(), recipientKeys.getPrivate(), ReceiverPolicy.ALLOW_PQ_ONLY);
    return new SuiteResult(
        suite,
        sealed.kemProvider(),
        sealed.kdfProvider(),
        sealed.aeadProvider(),
        sealed.wireBytes(),
        recipientKeys,
        Arrays.equals(PAYOUT_INSTRUCTION, recovered));
  }

  private static KeyPair generateKeyPair(CryptoSuite suite, Provider provider, SecureRandom random)
      throws GeneralSecurityException {
    KeyPairGenerator generator =
        provider == null
            ? KeyPairGenerator.getInstance(suite.kemName())
            : KeyPairGenerator.getInstance(suite.kemName(), provider);
    generator.initialize(suite.parameters(), random);
    return generator.generateKeyPair();
  }

  private static SealedEnvelope seal(
      byte[] plaintext, CryptoSuite suite, java.security.PublicKey recipient, SecureRandom random)
      throws GeneralSecurityException {
    Provider provider = providerFor(suite);
    EncapsulationResult encapsulated = encapsulate(suite, recipient, provider, random);
    byte[] salt = randomBytes(HKDF_SALT_BYTES, random);
    byte[] nonce = randomBytes(GCM_NONCE_BYTES, random);
    byte[] header = header(suite.id(), encapsulated.ciphertext().length);
    SecretKey aesKey = deriveAesKey(encapsulated.sharedSecret(), salt, suite);

    Cipher aead = Cipher.getInstance(AEAD_TRANSFORMATION);
    aead.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, nonce), random);
    aead.updateAAD(header);
    byte[] ciphertext = aead.doFinal(plaintext);
    byte[] wireBytes = encode(header, encapsulated.ciphertext(), salt, nonce, ciphertext);

    return new SealedEnvelope(
        wireBytes,
        encapsulated.providerName(),
        KDF.getInstance(KDF_ALGORITHM).getProviderName(),
        aead.getProvider().getName());
  }

  private static byte[] open(
      byte[] wireBytes, java.security.PrivateKey recipient, ReceiverPolicy policy)
      throws GeneralSecurityException {
    ParsedEnvelope envelope = parse(wireBytes);
    CryptoSuite suite = CryptoSuite.fromId(envelope.suiteId());
    if (policy == ReceiverPolicy.REQUIRE_HYBRID && !suite.hybrid()) {
      throw new IllegalArgumentException("Receiver policy rejects a non-hybrid suite.");
    }

    Provider provider = providerFor(suite);
    SecretKey sharedSecret = decapsulate(suite, recipient, envelope.encapsulation(), provider);
    SecretKey aesKey = deriveAesKey(sharedSecret, envelope.salt(), suite);

    Cipher aead = Cipher.getInstance(AEAD_TRANSFORMATION);
    aead.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, envelope.nonce()));
    aead.updateAAD(envelope.header());
    return aead.doFinal(envelope.ciphertext());
  }

  private static EncapsulationResult encapsulate(
      CryptoSuite suite, java.security.PublicKey recipient, Provider provider, SecureRandom random)
      throws GeneralSecurityException {
    if (suite == CryptoSuite.ML_KEM_768) {
      KEM kem = KEM.getInstance(suite.kemName());
      KEM.Encapsulator encapsulator = kem.newEncapsulator(recipient);
      KEM.Encapsulated encapsulated = encapsulator.encapsulate();
      return new EncapsulationResult(
          encapsulated.encapsulation(), encapsulated.key(), encapsulator.providerName());
    }

    try {
      AsymmetricKeyParameter keyParameter = PublicKeyFactory.createKey(recipient.getEncoded());
      if (!(keyParameter instanceof XWingPublicKeyParameters publicKey)) {
        throw new GeneralSecurityException("Recipient key is not an X-Wing public key.");
      }
      SecretWithEncapsulation encapsulated =
          new XWingKEMGenerator(random).generateEncapsulated(publicKey);
      try {
        byte[] secretBytes = encapsulated.getSecret();
        try {
          return new EncapsulationResult(
              encapsulated.getEncapsulation(),
              new SecretKeySpec(secretBytes, "RAW"),
              provider.getName());
        } finally {
          Arrays.fill(secretBytes, (byte) 0);
        }
      } finally {
        encapsulated.destroy();
      }
    } catch (IOException | javax.security.auth.DestroyFailedException exception) {
      throw new GeneralSecurityException(
          "Bouncy Castle could not encapsulate with X-Wing.", exception);
    }
  }

  private static SecretKey decapsulate(
      CryptoSuite suite,
      java.security.PrivateKey recipient,
      byte[] encapsulation,
      Provider provider)
      throws GeneralSecurityException {
    if (suite == CryptoSuite.ML_KEM_768) {
      KEM kem = KEM.getInstance(suite.kemName());
      return kem.newDecapsulator(recipient).decapsulate(encapsulation);
    }

    try {
      AsymmetricKeyParameter keyParameter = PrivateKeyFactory.createKey(recipient.getEncoded());
      if (!(keyParameter instanceof XWingPrivateKeyParameters privateKey)) {
        throw new GeneralSecurityException("Recipient key is not an X-Wing private key.");
      }
      byte[] secretBytes = new XWingKEMExtractor(privateKey).extractSecret(encapsulation);
      try {
        return new SecretKeySpec(secretBytes, "RAW");
      } finally {
        Arrays.fill(secretBytes, (byte) 0);
      }
    } catch (IOException exception) {
      throw new GeneralSecurityException(
          "Bouncy Castle could not decapsulate with X-Wing.", exception);
    }
  }

  private static ParsedEnvelope parse(byte[] wireBytes) {
    if (wireBytes == null
        || wireBytes.length < HEADER_BYTES + HKDF_SALT_BYTES + GCM_NONCE_BYTES + 4 + 16) {
      throw new IllegalArgumentException("Envelope is too short.");
    }

    ByteBuffer input = ByteBuffer.wrap(wireBytes);
    for (byte magicByte : MAGIC) {
      if (input.get() != magicByte) {
        throw new IllegalArgumentException("Envelope magic is invalid.");
      }
    }
    int version = Byte.toUnsignedInt(input.get());
    if (version != FORMAT_VERSION) {
      throw new IllegalArgumentException("Unsupported envelope version.");
    }
    int suiteId = Byte.toUnsignedInt(input.get());
    CryptoSuite suite = CryptoSuite.fromId(suiteId);
    int encapsulationLength = Short.toUnsignedInt(input.getShort());
    if (encapsulationLength != suite.encapsulationBytes()) {
      throw new IllegalArgumentException("Invalid encapsulation length.");
    }
    int fixedRemaining = encapsulationLength + HKDF_SALT_BYTES + GCM_NONCE_BYTES + 4;
    if (input.remaining() < fixedRemaining + 16) {
      throw new IllegalArgumentException("Envelope fields are truncated.");
    }

    byte[] header = Arrays.copyOfRange(wireBytes, 0, HEADER_BYTES);
    byte[] encapsulation = new byte[encapsulationLength];
    input.get(encapsulation);
    byte[] salt = new byte[HKDF_SALT_BYTES];
    input.get(salt);
    byte[] nonce = new byte[GCM_NONCE_BYTES];
    input.get(nonce);
    int ciphertextLength = input.getInt();
    if (ciphertextLength < 16 || ciphertextLength > MAX_CIPHERTEXT_BYTES) {
      throw new IllegalArgumentException("Invalid ciphertext length.");
    }
    if (input.remaining() != ciphertextLength) {
      throw new IllegalArgumentException("Envelope has a truncated field or trailing bytes.");
    }
    byte[] ciphertext = new byte[ciphertextLength];
    input.get(ciphertext);
    return new ParsedEnvelope(suiteId, header, encapsulation, salt, nonce, ciphertext);
  }

  private static byte[] encode(
      byte[] header, byte[] encapsulation, byte[] salt, byte[] nonce, byte[] ciphertext) {
    return ByteBuffer.allocate(
            header.length
                + encapsulation.length
                + salt.length
                + nonce.length
                + 4
                + ciphertext.length)
        .put(header)
        .put(encapsulation)
        .put(salt)
        .put(nonce)
        .putInt(ciphertext.length)
        .put(ciphertext)
        .array();
  }

  private static byte[] header(int suiteId, int encapsulationLength) {
    return ByteBuffer.allocate(HEADER_BYTES)
        .put(MAGIC)
        .put((byte) FORMAT_VERSION)
        .put((byte) suiteId)
        .putShort((short) encapsulationLength)
        .array();
  }

  private static SecretKey deriveAesKey(SecretKey sharedSecret, byte[] salt, CryptoSuite suite)
      throws GeneralSecurityException {
    KDF hkdf = KDF.getInstance(KDF_ALGORITHM);
    byte[] info =
        ("SettleSafe|payout-envelope|v" + FORMAT_VERSION + "|" + suite.wireName())
            .getBytes(StandardCharsets.UTF_8);
    return hkdf.deriveKey(
        "AES",
        HKDFParameterSpec.ofExtract().addIKM(sharedSecret).addSalt(salt).thenExpand(info, 32));
  }

  private static Provider providerFor(CryptoSuite suite) {
    return suite == CryptoSuite.X_WING ? new BouncyCastleProvider() : null;
  }

  private static boolean rejectedByPolicy(
      byte[] wireBytes, java.security.PrivateKey privateKey, ReceiverPolicy policy) {
    try {
      open(wireBytes, privateKey, policy);
      return false;
    } catch (GeneralSecurityException | IllegalArgumentException expected) {
      return true;
    }
  }

  private static byte[] randomBytes(int length, SecureRandom random) {
    byte[] bytes = new byte[length];
    random.nextBytes(bytes);
    return bytes;
  }

  private static SuiteReport result(SuiteResult result) {
    return new SuiteReport(
        result.suite().wireName(),
        result.suite().hybrid(),
        result.kemProvider(),
        result.kdfProvider(),
        result.aeadProvider(),
        result.suite().encapsulationBytes(),
        result.wireBytes().length,
        result.wireBytes().length - PAYOUT_INSTRUCTION.length,
        result.roundTripMatches());
  }

  private enum CryptoSuite {
    ML_KEM_768(1, "ML-KEM-768", "ML-KEM", NamedParameterSpec.ML_KEM_768, false, 1088),
    X_WING(2, "X-WING-ML-KEM-768-X25519", "X-WING", new NamedParameterSpec("X-WING"), true, 1120);

    private final int id;
    private final String wireName;
    private final String kemName;
    private final NamedParameterSpec parameters;
    private final boolean hybrid;
    private final int encapsulationBytes;

    CryptoSuite(
        int id,
        String wireName,
        String kemName,
        NamedParameterSpec parameters,
        boolean hybrid,
        int encapsulationBytes) {
      this.id = id;
      this.wireName = wireName;
      this.kemName = kemName;
      this.parameters = parameters;
      this.hybrid = hybrid;
      this.encapsulationBytes = encapsulationBytes;
    }

    static CryptoSuite fromId(int id) {
      for (CryptoSuite suite : values()) {
        if (suite.id == id) {
          return suite;
        }
      }
      throw new IllegalArgumentException("Unsupported cryptographic suite identifier.");
    }

    int id() {
      return id;
    }

    String wireName() {
      return wireName;
    }

    String kemName() {
      return kemName;
    }

    NamedParameterSpec parameters() {
      return parameters;
    }

    boolean hybrid() {
      return hybrid;
    }

    int encapsulationBytes() {
      return encapsulationBytes;
    }
  }

  private enum ReceiverPolicy {
    ALLOW_PQ_ONLY,
    REQUIRE_HYBRID
  }

  private record SealedEnvelope(
      byte[] wireBytes, String kemProvider, String kdfProvider, String aeadProvider) {}

  private record EncapsulationResult(
      byte[] ciphertext, SecretKey sharedSecret, String providerName) {}

  private record ParsedEnvelope(
      int suiteId,
      byte[] header,
      byte[] encapsulation,
      byte[] salt,
      byte[] nonce,
      byte[] ciphertext) {}

  private record SuiteResult(
      CryptoSuite suite,
      String kemProvider,
      String kdfProvider,
      String aeadProvider,
      byte[] wireBytes,
      KeyPair recipientKeys,
      boolean roundTripMatches) {}

  public record SuiteReport(
      String suite,
      boolean hybrid,
      String kemProvider,
      String kdfProvider,
      String aeadProvider,
      int encapsulationBytes,
      int wireBytes,
      int overheadBytes,
      boolean roundTripMatches) {}

  public record DemoReport(
      int javaFeatureVersion,
      int formatVersion,
      int plaintextBytes,
      SuiteReport pqOnly,
      SuiteReport hybrid,
      boolean pqOnlyRoundTripMatches,
      boolean hybridRoundTripMatches,
      boolean downgradeAttemptRejected,
      boolean tamperedCiphertextRejected,
      boolean unsupportedVersionRejected) {
    public String toJson() {
      return """
      {
        "javaFeatureVersion": %d,
        "formatVersion": %d,
        "plaintextBytes": %d,
        "pqOnly": %s,
        "hybrid": %s,
        "pqOnlyRoundTripMatches": %b,
        "hybridRoundTripMatches": %b,
        "downgradeAttemptRejected": %b,
        "tamperedCiphertextRejected": %b,
        "unsupportedVersionRejected": %b
      }
      """
          .formatted(
              javaFeatureVersion,
              formatVersion,
              plaintextBytes,
              suiteJson(pqOnly),
              suiteJson(hybrid),
              pqOnlyRoundTripMatches,
              hybridRoundTripMatches,
              downgradeAttemptRejected,
              tamperedCiphertextRejected,
              unsupportedVersionRejected);
    }

    private static String suiteJson(SuiteReport suite) {
      return """
      {
        "suite": "%s",
        "hybrid": %b,
        "kemProvider": "%s",
        "kdfProvider": "%s",
        "aeadProvider": "%s",
        "encapsulationBytes": %d,
        "wireBytes": %d,
        "overheadBytes": %d,
        "roundTripMatches": %b
      }
      """
          .formatted(
              suite.suite(),
              suite.hybrid(),
              suite.kemProvider(),
              suite.kdfProvider(),
              suite.aeadProvider(),
              suite.encapsulationBytes(),
              suite.wireBytes(),
              suite.overheadBytes(),
              suite.roundTripMatches())
          .replace("\n", "\n  ")
          .stripTrailing();
    }
  }
}
