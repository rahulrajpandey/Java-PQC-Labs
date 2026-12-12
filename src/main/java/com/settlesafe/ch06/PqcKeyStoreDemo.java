package com.settlesafe.ch06;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.InvalidAlgorithmParameterException;
import java.security.Key;
import java.security.KeyStore;
import java.security.Signature;
import java.security.cert.CertPathValidator;
import java.security.cert.CertificateFactory;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Set;

/** Loads a PKCS12 merchant key and demonstrates explicit X.509 trust validation. */
public final class PqcKeyStoreDemo {
  private static final char[] STORE_PASSWORD = "changeit".toCharArray();
  private static final byte[] PAYOUT =
      "payout-2048|merchant-042|125.50|USD".getBytes(StandardCharsets.UTF_8);

  private PqcKeyStoreDemo() {}

  public static void main(String[] args) {
    if (args.length != 2) {
      System.err.println("Usage: ch06 <merchant.p12> <trusted-ca.pem>");
      System.exit(2);
    }
    try {
      System.out.println(run(Path.of(args[0]), Path.of(args[1])).toJson());
    } catch (Exception exception) {
      System.err.println("The Java runtime could not run the Chapter 6 key and certificate demo.");
      exception.printStackTrace(System.err);
      System.exit(1);
    }
  }

  static DemoReport run(Path keyStorePath, Path caCertificatePath) throws Exception {
    KeyStore keyStore = KeyStore.getInstance("PKCS12");
    try (InputStream input = Files.newInputStream(keyStorePath)) {
      keyStore.load(input, STORE_PASSWORD);
    }

    Key key = keyStore.getKey("merchant", STORE_PASSWORD);
    if (!(key instanceof java.security.PrivateKey privateKey)) {
      throw new IllegalStateException("The merchant entry does not contain a private key.");
    }
    var chain = keyStore.getCertificateChain("merchant");
    if (chain == null || chain.length < 2 || !(chain[0] instanceof X509Certificate merchant)) {
      throw new IllegalStateException("The merchant entry does not contain its X.509 chain.");
    }
    X509Certificate ca;
    try (InputStream input = Files.newInputStream(caCertificatePath)) {
      ca = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
    }

    merchant.checkValidity();
    ca.checkValidity();
    merchant.verify(ca.getPublicKey());
    var certPath = CertificateFactory.getInstance("X.509").generateCertPath(List.of(merchant));
    var parameters = new PKIXParameters(Set.of(new TrustAnchor(ca, null)));
    parameters.setRevocationEnabled(false);
    CertPathValidator.getInstance("PKIX").validate(certPath, parameters);

    boolean missingTrustRejected = false;
    try {
      CertPathValidator.getInstance("PKIX").validate(certPath, new PKIXParameters(Set.of()));
    } catch (InvalidAlgorithmParameterException expected) {
      missingTrustRejected = true;
    }

    Signature signer = Signature.getInstance("ML-DSA");
    signer.initSign(privateKey);
    signer.update(PAYOUT);
    byte[] signatureBytes = signer.sign();

    Signature verifier = Signature.getInstance("ML-DSA");
    verifier.initVerify(merchant.getPublicKey());
    verifier.update(PAYOUT);
    boolean signatureValid = verifier.verify(signatureBytes);
    byte[] changedPayout = PAYOUT.clone();
    changedPayout[changedPayout.length - 1] ^= 1;
    verifier.initVerify(merchant.getPublicKey());
    verifier.update(changedPayout);
    boolean changedPayoutRejected = !verifier.verify(signatureBytes);

    return new DemoReport(
        Runtime.version().feature(),
        keyStore.getType(),
        privateKey.getAlgorithm(),
        chain.length,
        merchant.getIssuerX500Principal().equals(ca.getSubjectX500Principal()),
        true,
        missingTrustRejected,
        signatureValid,
        changedPayoutRejected);
  }

  record DemoReport(
      int javaFeatureVersion,
      String keystore,
      String privateKeyAlgorithm,
      int certificateChainLength,
      boolean issuerMatchesTrustedCa,
      boolean merchantChainValid,
      boolean missingTrustRejected,
      boolean merchantSignatureValid,
      boolean changedPayoutRejected) {
    String toJson() {
      return """
          {"javaFeatureVersion":%d,"keystore":"%s","privateKeyAlgorithm":"%s","certificateChainLength":%d,"issuerMatchesTrustedCa":%b,"merchantChainValid":%b,"missingTrustRejected":%b,"merchantSignatureValid":%b,"changedPayoutRejected":%b}
          """
          .formatted(
              javaFeatureVersion,
              keystore,
              privateKeyAlgorithm,
              certificateChainLength,
              issuerMatchesTrustedCa,
              merchantChainValid,
              missingTrustRejected,
              merchantSignatureValid,
              changedPayoutRejected)
          .strip();
    }
  }
}
