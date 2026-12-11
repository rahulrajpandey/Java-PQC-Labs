package com.settlesafe.ch03;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.spec.NamedParameterSpec;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KDF;
import javax.crypto.KEM;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.HKDFParameterSpec;

/** Demonstrates a complete ML-KEM, HKDF, and AES-GCM payout envelope. */
public final class PqcPayoutEnvelopeDemo {
  private static final String KEM_ALGORITHM = "ML-KEM";
  private static final String PARAMETER_SET = "ML-KEM-768";
  private static final String KDF_ALGORITHM = "HKDF-SHA256";
  private static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";
  private static final String ENVELOPE_VERSION = "settlesafe-payout-v1";
  private static final int AES_KEY_BYTES = 32;
  private static final int HKDF_SALT_BYTES = 32;
  private static final int GCM_NONCE_BYTES = 12;
  private static final int GCM_TAG_BITS = 128;
  private static final byte[] HKDF_INFO =
      "SettleSafe payout envelope v1 AES-256-GCM key".getBytes(StandardCharsets.UTF_8);
  private static final byte[] PAYOUT_INSTRUCTION =
      "{\"payoutId\":\"payout-2048\",\"merchantId\":\"merchant-042\",\"amount\":\"125.50\",\"currency\":\"USD\",\"destination\":\"acct-demo-7890\"}"
          .getBytes(StandardCharsets.UTF_8);

  private PqcPayoutEnvelopeDemo() {}

  public static void main(String[] args) {
    try {
      System.out.println(runDemo().toJson());
    } catch (GeneralSecurityException exception) {
      System.err.println("The Java runtime could not run the Chapter 3 payout-envelope demo.");
      exception.printStackTrace(System.err);
      System.exit(1);
    }
  }

  public static DemoReport runDemo() throws GeneralSecurityException {
    KeyPair recipientKeys = newRecipientKeyPair();
    SealedEnvelope sealed = sealWithDetails(PAYOUT_INSTRUCTION, recipientKeys.getPublic());
    PayoutEnvelope envelope = sealed.envelope();
    byte[] recovered = open(envelope, recipientKeys.getPrivate());
    boolean payoutRoundTripMatches = Arrays.equals(PAYOUT_INSTRUCTION, recovered);

    KeyPair otherRecipientKeys = newRecipientKeyPair();
    boolean wrongRecipientRejected = false;
    try {
      open(envelope, otherRecipientKeys.getPrivate());
    } catch (javax.crypto.AEADBadTagException expected) {
      wrongRecipientRejected = true;
    }

    byte[] changedCiphertext = envelope.ciphertext();
    changedCiphertext[0] ^= 1;
    PayoutEnvelope tamperedEnvelope =
        new PayoutEnvelope(
            envelope.version(),
            envelope.kemAlgorithm(),
            envelope.parameterSet(),
            envelope.encapsulation(),
            envelope.salt(),
            envelope.nonce(),
            changedCiphertext);
    boolean tamperedCiphertextRejected = false;
    try {
      open(tamperedEnvelope, recipientKeys.getPrivate());
    } catch (javax.crypto.AEADBadTagException expected) {
      tamperedCiphertextRejected = true;
    }

    return new DemoReport(
        Runtime.version().feature(),
        PARAMETER_SET,
        KDF_ALGORITHM,
        CIPHER_TRANSFORMATION,
        sealed.kemProvider(),
        sealed.kdfProvider(),
        sealed.cipherProvider(),
        PAYOUT_INSTRUCTION.length,
        envelope.encapsulation().length,
        envelope.salt().length,
        envelope.nonce().length,
        envelope.ciphertext().length,
        payoutRoundTripMatches,
        wrongRecipientRejected,
        tamperedCiphertextRejected);
  }

  public static KeyPair newRecipientKeyPair() throws GeneralSecurityException {
    KeyPairGenerator generator = KeyPairGenerator.getInstance(KEM_ALGORITHM);
    generator.initialize(NamedParameterSpec.ML_KEM_768);
    return generator.generateKeyPair();
  }

  public static PayoutEnvelope seal(byte[] plaintext, java.security.PublicKey recipientPublicKey)
      throws GeneralSecurityException {
    return sealWithDetails(plaintext, recipientPublicKey).envelope();
  }

  private static SealedEnvelope sealWithDetails(
      byte[] plaintext, java.security.PublicKey recipientPublicKey)
      throws GeneralSecurityException {
    if (plaintext == null || recipientPublicKey == null) {
      throw new IllegalArgumentException("Plaintext and recipient public key are required.");
    }

    KEM kem = KEM.getInstance(KEM_ALGORITHM);
    KEM.Encapsulator encapsulator = kem.newEncapsulator(recipientPublicKey);
    KEM.Encapsulated encapsulated = encapsulator.encapsulate();
    SecureRandom random = new SecureRandom();
    byte[] salt = randomBytes(HKDF_SALT_BYTES, random);
    byte[] nonce = randomBytes(GCM_NONCE_BYTES, random);
    KeyDerivation derivation = deriveAesKey(encapsulated.key(), salt);

    Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
    cipher.init(Cipher.ENCRYPT_MODE, derivation.key(), new GCMParameterSpec(GCM_TAG_BITS, nonce));
    cipher.updateAAD(additionalAuthenticatedData(ENVELOPE_VERSION, KEM_ALGORITHM, PARAMETER_SET));
    byte[] ciphertext = cipher.doFinal(plaintext);

    return new SealedEnvelope(
        new PayoutEnvelope(
            ENVELOPE_VERSION,
            KEM_ALGORITHM,
            PARAMETER_SET,
            encapsulated.encapsulation(),
            salt,
            nonce,
            ciphertext),
        encapsulator.providerName(),
        derivation.providerName(),
        cipher.getProvider().getName());
  }

  public static byte[] open(PayoutEnvelope envelope, java.security.PrivateKey recipientPrivateKey)
      throws GeneralSecurityException {
    if (envelope == null || recipientPrivateKey == null) {
      throw new IllegalArgumentException("Envelope and recipient private key are required.");
    }
    if (!ENVELOPE_VERSION.equals(envelope.version())
        || !KEM_ALGORITHM.equals(envelope.kemAlgorithm())
        || !PARAMETER_SET.equals(envelope.parameterSet())) {
      throw new IllegalArgumentException("Unsupported payout envelope version or algorithm.");
    }
    if (envelope.salt().length != HKDF_SALT_BYTES
        || envelope.nonce().length != GCM_NONCE_BYTES
        || envelope.ciphertext().length < GCM_TAG_BITS / 8) {
      throw new IllegalArgumentException("Payout envelope fields have invalid lengths.");
    }

    KEM kem = KEM.getInstance(KEM_ALGORITHM);
    SecretKey sharedSecret =
        kem.newDecapsulator(recipientPrivateKey).decapsulate(envelope.encapsulation());
    SecretKey aesKey = deriveAesKey(sharedSecret, envelope.salt()).key();

    Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
    cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, envelope.nonce()));
    cipher.updateAAD(
        additionalAuthenticatedData(
            envelope.version(), envelope.kemAlgorithm(), envelope.parameterSet()));
    return cipher.doFinal(envelope.ciphertext());
  }

  private static KeyDerivation deriveAesKey(SecretKey sharedSecret, byte[] salt)
      throws GeneralSecurityException {
    KDF hkdf = KDF.getInstance(KDF_ALGORITHM);
    SecretKey key =
        hkdf.deriveKey(
            "AES",
            HKDFParameterSpec.ofExtract()
                .addIKM(sharedSecret)
                .addSalt(salt)
                .thenExpand(HKDF_INFO, AES_KEY_BYTES));
    return new KeyDerivation(key, hkdf.getProviderName());
  }

  private static byte[] additionalAuthenticatedData(
      String version, String kemAlgorithm, String parameterSet) {
    return (version + "|" + kemAlgorithm + "|" + parameterSet + "|application/json")
        .getBytes(StandardCharsets.UTF_8);
  }

  private static byte[] randomBytes(int length, SecureRandom random) {
    byte[] bytes = new byte[length];
    random.nextBytes(bytes);
    return bytes;
  }

  public record PayoutEnvelope(
      String version,
      String kemAlgorithm,
      String parameterSet,
      byte[] encapsulation,
      byte[] salt,
      byte[] nonce,
      byte[] ciphertext) {
    public PayoutEnvelope {
      encapsulation = encapsulation.clone();
      salt = salt.clone();
      nonce = nonce.clone();
      ciphertext = ciphertext.clone();
    }

    @Override
    public byte[] encapsulation() {
      return encapsulation.clone();
    }

    @Override
    public byte[] salt() {
      return salt.clone();
    }

    @Override
    public byte[] nonce() {
      return nonce.clone();
    }

    @Override
    public byte[] ciphertext() {
      return ciphertext.clone();
    }
  }

  public record DemoReport(
      int javaFeatureVersion,
      String parameterSet,
      String kdfAlgorithm,
      String cipherTransformation,
      String kemProvider,
      String kdfProvider,
      String cipherProvider,
      int plaintextBytes,
      int encapsulationBytes,
      int saltBytes,
      int nonceBytes,
      int ciphertextBytes,
      boolean payoutRoundTripMatches,
      boolean wrongRecipientRejected,
      boolean tamperedCiphertextRejected) {
    public String toJson() {
      return """
          {
            "javaFeatureVersion": %d,
            "kem": "ML-KEM",
            "parameterSet": "%s",
            "kdf": "%s",
            "aead": "%s",
            "kemProvider": "%s",
            "kdfProvider": "%s",
            "cipherProvider": "%s",
            "plaintextBytes": %d,
            "encapsulationBytes": %d,
            "hkdfSaltBytes": %d,
            "gcmNonceBytes": %d,
            "ciphertextBytesIncludingTag": %d,
            "binaryFieldBytesExcludingFraming": %d,
            "binaryFieldOverheadBytes": %d,
            "payoutRoundTripMatches": %b,
            "wrongRecipientRejected": %b,
            "tamperedCiphertextRejected": %b
          }
          """
          .formatted(
              javaFeatureVersion,
              parameterSet,
              kdfAlgorithm,
              cipherTransformation,
              kemProvider,
              kdfProvider,
              cipherProvider,
              plaintextBytes,
              encapsulationBytes,
              saltBytes,
              nonceBytes,
              ciphertextBytes,
              binaryFieldBytesExcludingFraming(),
              binaryFieldOverheadBytes(),
              payoutRoundTripMatches,
              wrongRecipientRejected,
              tamperedCiphertextRejected);
    }

    public int binaryFieldBytesExcludingFraming() {
      return encapsulationBytes + saltBytes + nonceBytes + ciphertextBytes;
    }

    public int binaryFieldOverheadBytes() {
      return binaryFieldBytesExcludingFraming() - plaintextBytes;
    }
  }

  private record KeyDerivation(SecretKey key, String providerName) {}

  private record SealedEnvelope(
      PayoutEnvelope envelope, String kemProvider, String kdfProvider, String cipherProvider) {}
}
