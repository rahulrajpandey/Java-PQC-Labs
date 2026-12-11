package com.settlesafe.ch02;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.NamedParameterSpec;
import javax.crypto.KEM;
import javax.crypto.SecretKey;

/** Runs the Chapter 2 PQC examples using only the Java security APIs. */
public final class PqcToolboxDemo {
  private static final byte[] DEMO_MESSAGE =
      "SettleSafe synthetic payout instruction: order-123 amount-42.00"
          .getBytes(StandardCharsets.UTF_8);

  private PqcToolboxDemo() {}

  public static void main(String[] args) {
    try {
      System.out.println(runDemo().toJson());
    } catch (GeneralSecurityException exception) {
      System.err.println("The Java runtime could not run the Chapter 2 PQC demo.");
      exception.printStackTrace(System.err);
      System.exit(1);
    }
  }

  public static DemoReport runDemo() throws GeneralSecurityException {
    KeyPairGenerator kemKeyGenerator = KeyPairGenerator.getInstance("ML-KEM");
    kemKeyGenerator.initialize(NamedParameterSpec.ML_KEM_768);
    KeyPair kemKeyPair = kemKeyGenerator.generateKeyPair();

    KEM kem = KEM.getInstance("ML-KEM");
    KEM.Encapsulator encapsulator = kem.newEncapsulator(kemKeyPair.getPublic());
    KEM.Encapsulated encapsulated = encapsulator.encapsulate();
    SecretKey senderSecret = encapsulated.key();
    SecretKey receiverSecret =
        kem.newDecapsulator(kemKeyPair.getPrivate()).decapsulate(encapsulated.encapsulation());
    boolean sharedSecretsMatch =
        MessageDigest.isEqual(senderSecret.getEncoded(), receiverSecret.getEncoded());

    KeyPairGenerator signatureKeyGenerator = KeyPairGenerator.getInstance("ML-DSA");
    signatureKeyGenerator.initialize(NamedParameterSpec.ML_DSA_65);
    KeyPair signatureKeyPair = signatureKeyGenerator.generateKeyPair();

    Signature signature = Signature.getInstance("ML-DSA");
    signature.initSign(signatureKeyPair.getPrivate());
    signature.update(DEMO_MESSAGE);
    byte[] signatureBytes = signature.sign();
    signature.initVerify(signatureKeyPair.getPublic());
    signature.update(DEMO_MESSAGE);
    boolean verified = signature.verify(signatureBytes);

    byte[] tamperedMessage = DEMO_MESSAGE.clone();
    tamperedMessage[tamperedMessage.length - 1] ^= 1;
    signature.initVerify(signatureKeyPair.getPublic());
    signature.update(tamperedMessage);
    boolean tamperedMessageRejected = !signature.verify(signatureBytes);

    return new DemoReport(
        Runtime.version().feature(),
        new KemReport(
            kem.getAlgorithm(),
            NamedParameterSpec.ML_KEM_768.getName(),
            encapsulator.providerName(),
            kemKeyPair.getPublic().getEncoded().length,
            encapsulated.encapsulation().length,
            senderSecret.getEncoded().length,
            sharedSecretsMatch),
        new SignatureReport(
            signature.getAlgorithm(),
            NamedParameterSpec.ML_DSA_65.getName(),
            signature.getProvider().getName(),
            signatureKeyPair.getPublic().getEncoded().length,
            signatureBytes.length,
            verified,
            tamperedMessageRejected));
  }

  public record DemoReport(int javaFeatureVersion, KemReport kem, SignatureReport signature) {
    public String toJson() {
      return """
          {
            "javaFeatureVersion": %d,
            "kem": {
              "algorithm": %s,
              "parameterSet": %s,
              "provider": %s,
              "publicKeyEncodingBytes": %d,
              "encapsulationBytes": %d,
              "sharedSecretBytes": %d,
              "sharedSecretsMatch": %b
            },
            "signature": {
              "algorithm": %s,
              "parameterSet": %s,
              "provider": %s,
              "publicKeyEncodingBytes": %d,
              "signatureBytes": %d,
              "verified": %b,
              "tamperedMessageRejected": %b
            }
          }
          """
          .formatted(
              javaFeatureVersion,
              jsonString(kem.algorithm),
              jsonString(kem.parameterSet),
              jsonString(kem.provider),
              kem.publicKeyEncodingBytes,
              kem.encapsulationBytes,
              kem.sharedSecretBytes,
              kem.sharedSecretsMatch,
              jsonString(signature.algorithm),
              jsonString(signature.parameterSet),
              jsonString(signature.provider),
              signature.publicKeyEncodingBytes,
              signature.signatureBytes,
              signature.verified,
              signature.tamperedMessageRejected);
    }
  }

  public record KemReport(
      String algorithm,
      String parameterSet,
      String provider,
      int publicKeyEncodingBytes,
      int encapsulationBytes,
      int sharedSecretBytes,
      boolean sharedSecretsMatch) {}

  public record SignatureReport(
      String algorithm,
      String parameterSet,
      String provider,
      int publicKeyEncodingBytes,
      int signatureBytes,
      boolean verified,
      boolean tamperedMessageRejected) {}

  private static String jsonString(String value) {
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
  }
}
