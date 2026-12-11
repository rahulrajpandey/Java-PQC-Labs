package com.settlesafe.ch04;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Provider;
import java.security.Signature;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.NamedParameterSpec;
import org.bouncycastle.jcajce.spec.SLHDSAParameterSpec;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

/** Compares JDK ML-DSA with provider-supplied SLH-DSA on the same synthetic payout bytes. */
public final class PqcDigitalSignatureDemo {
  private static final byte[] PAYOUT_AUTHORIZATION =
      "{\"payoutId\":\"payout-2048\",\"merchantId\":\"merchant-042\",\"amount\":\"125.50\",\"currency\":\"USD\",\"destination\":\"acct-demo-7890\"}"
          .getBytes(StandardCharsets.UTF_8);

  private PqcDigitalSignatureDemo() {}

  public static void main(String[] args) {
    try {
      System.out.println(runDemo().toJson());
    } catch (GeneralSecurityException exception) {
      System.err.println("The Java runtime could not run the Chapter 4 signature demo.");
      exception.printStackTrace(System.err);
      System.exit(1);
    }
  }

  public static DemoReport runDemo() throws GeneralSecurityException {
    Provider bouncyCastle = new BouncyCastleProvider();
    SignatureResult mlDsa =
        signAndVerify(
            "ML-DSA", NamedParameterSpec.ML_DSA_65, null, NamedParameterSpec.ML_DSA_65.getName());
    SignatureResult slhDsa =
        signAndVerify(
            "SLH-DSA",
            SLHDSAParameterSpec.slh_dsa_sha2_192f,
            bouncyCastle,
            SLHDSAParameterSpec.slh_dsa_sha2_192f.getName());

    return new DemoReport(
        Runtime.version().feature(),
        PAYOUT_AUTHORIZATION.length,
        toReport(mlDsa),
        toReport(slhDsa));
  }

  private static SignatureResult signAndVerify(
      String algorithm, AlgorithmParameterSpec parameters, Provider provider, String parameterSet)
      throws GeneralSecurityException {
    KeyPairGenerator keyPairGenerator =
        provider == null
            ? KeyPairGenerator.getInstance(algorithm)
            : KeyPairGenerator.getInstance(algorithm, provider);
    keyPairGenerator.initialize(parameters);
    KeyPair keyPair = keyPairGenerator.generateKeyPair();

    Signature signer =
        provider == null
            ? Signature.getInstance(algorithm)
            : Signature.getInstance(algorithm, provider);
    signer.initSign(keyPair.getPrivate());
    signer.update(PAYOUT_AUTHORIZATION);
    byte[] signatureBytes = signer.sign();
    String providerName = signer.getProvider().getName();

    Signature verifier =
        provider == null
            ? Signature.getInstance(algorithm)
            : Signature.getInstance(algorithm, provider);
    verifier.initVerify(keyPair.getPublic());
    verifier.update(PAYOUT_AUTHORIZATION);
    boolean verified = verifier.verify(signatureBytes);

    byte[] alteredAuthorization = PAYOUT_AUTHORIZATION.clone();
    alteredAuthorization[alteredAuthorization.length - 1] ^= 1;
    verifier.initVerify(keyPair.getPublic());
    verifier.update(alteredAuthorization);
    boolean alteredMessageRejected = !verifier.verify(signatureBytes);

    return new SignatureResult(
        algorithm,
        parameterSet,
        providerName,
        keyPair.getPublic().getEncoded().length,
        signatureBytes.length,
        verified,
        alteredMessageRejected);
  }

  private static SignatureReport toReport(SignatureResult result) {
    return new SignatureReport(
        result.algorithm(),
        result.parameterSet(),
        result.provider(),
        result.publicKeyEncodingBytes(),
        result.signatureBytes(),
        result.verified(),
        result.alteredMessageRejected());
  }

  private record SignatureResult(
      String algorithm,
      String parameterSet,
      String provider,
      int publicKeyEncodingBytes,
      int signatureBytes,
      boolean verified,
      boolean alteredMessageRejected) {}

  public record SignatureReport(
      String algorithm,
      String parameterSet,
      String provider,
      int publicKeyEncodingBytes,
      int signatureBytes,
      boolean verified,
      boolean alteredMessageRejected) {}

  public record DemoReport(
      int javaFeatureVersion,
      int payoutAuthorizationBytes,
      SignatureReport mlDsa,
      SignatureReport slhDsa) {
    public String toJson() {
      return """
          {
            "javaFeatureVersion": %d,
            "payoutAuthorizationBytes": %d,
            "mlDsa": {
              "algorithm": "%s",
              "parameterSet": "%s",
              "provider": "%s",
              "publicKeyEncodingBytes": %d,
              "signatureBytes": %d,
              "verified": %b,
              "alteredMessageRejected": %b
            },
            "slhDsa": {
              "algorithm": "%s",
              "parameterSet": "%s",
              "provider": "%s",
              "publicKeyEncodingBytes": %d,
              "signatureBytes": %d,
              "verified": %b,
              "alteredMessageRejected": %b
            }
          }
          """
          .formatted(
              javaFeatureVersion,
              payoutAuthorizationBytes,
              mlDsa.algorithm(),
              mlDsa.parameterSet(),
              mlDsa.provider(),
              mlDsa.publicKeyEncodingBytes(),
              mlDsa.signatureBytes(),
              mlDsa.verified(),
              mlDsa.alteredMessageRejected(),
              slhDsa.algorithm(),
              slhDsa.parameterSet(),
              slhDsa.provider(),
              slhDsa.publicKeyEncodingBytes(),
              slhDsa.signatureBytes(),
              slhDsa.verified(),
              slhDsa.alteredMessageRejected());
    }
  }
}
