package com.settlesafe.ch06;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PqcKeyStoreDemoTest {
  private static final String STORE_PASSWORD = "changeit";

  @Test
  void loadsMerchantChainAndRejectsMissingTrustAndChangedPayout(@TempDir Path tempDir)
      throws Exception {
    Path caStore = tempDir.resolve("ca.p12");
    Path caCertificate = tempDir.resolve("ca.pem");
    Path merchantStore = tempDir.resolve("merchant.p12");
    Path request = tempDir.resolve("merchant.csr");
    Path merchantCertificate = tempDir.resolve("merchant.pem");

    keytool(
        "-genkeypair",
        "-alias",
        "local-ca",
        "-dname",
        "CN=SettleSafe Local CA",
        "-keyalg",
        "ML-DSA",
        "-groupname",
        "ML-DSA-65",
        "-sigalg",
        "ML-DSA-65",
        "-ext",
        "bc:c",
        "-ext",
        "ku=keyCertSign,cRLSign",
        "-validity",
        "30",
        "-keystore",
        caStore.toString(),
        "-storetype",
        "PKCS12",
        "-storepass",
        STORE_PASSWORD,
        "-keypass",
        STORE_PASSWORD);
    keytool(
        "-exportcert",
        "-alias",
        "local-ca",
        "-keystore",
        caStore.toString(),
        "-storepass",
        STORE_PASSWORD,
        "-rfc",
        "-file",
        caCertificate.toString());
    keytool(
        "-genkeypair",
        "-alias",
        "merchant",
        "-dname",
        "CN=SettleSafe Merchant",
        "-keyalg",
        "ML-DSA",
        "-groupname",
        "ML-DSA-65",
        "-sigalg",
        "ML-DSA-65",
        "-validity",
        "30",
        "-keystore",
        merchantStore.toString(),
        "-storetype",
        "PKCS12",
        "-storepass",
        STORE_PASSWORD,
        "-keypass",
        STORE_PASSWORD);
    keytool(
        "-certreq",
        "-alias",
        "merchant",
        "-keystore",
        merchantStore.toString(),
        "-storepass",
        STORE_PASSWORD,
        "-file",
        request.toString());
    keytool(
        "-gencert",
        "-alias",
        "local-ca",
        "-keystore",
        caStore.toString(),
        "-storepass",
        STORE_PASSWORD,
        "-infile",
        request.toString(),
        "-outfile",
        merchantCertificate.toString(),
        "-rfc",
        "-validity",
        "30",
        "-ext",
        "ku=digitalSignature");
    keytool(
        "-importcert",
        "-alias",
        "local-ca",
        "-keystore",
        merchantStore.toString(),
        "-storepass",
        STORE_PASSWORD,
        "-file",
        caCertificate.toString(),
        "-noprompt");
    keytool(
        "-importcert",
        "-alias",
        "merchant",
        "-keystore",
        merchantStore.toString(),
        "-storepass",
        STORE_PASSWORD,
        "-file",
        merchantCertificate.toString(),
        "-noprompt");

    PqcKeyStoreDemo.DemoReport report = PqcKeyStoreDemo.run(merchantStore, caCertificate);

    assertTrue(report.javaFeatureVersion() >= 25);
    assertEquals("PKCS12", report.keystore());
    assertEquals("ML-DSA", report.privateKeyAlgorithm());
    assertEquals(2, report.certificateChainLength());
    assertTrue(report.issuerMatchesTrustedCa());
    assertTrue(report.merchantChainValid());
    assertTrue(report.missingTrustRejected());
    assertTrue(report.merchantSignatureValid());
    assertTrue(report.changedPayoutRejected());
  }

  private static void keytool(String... arguments) throws Exception {
    Path executable =
        Path.of(System.getProperty("java.home"), "bin", isWindows() ? "keytool.exe" : "keytool");
    var command = new java.util.ArrayList<String>();
    command.add(executable.toString());
    command.addAll(java.util.List.of(arguments));
    Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
    boolean completed = process.waitFor(Duration.ofSeconds(30).toMillis(), TimeUnit.MILLISECONDS);
    if (!completed) {
      process.destroyForcibly();
      throw new AssertionError("keytool timed out: " + String.join(" ", command));
    }
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    if (process.exitValue() != 0) {
      throw new AssertionError("keytool failed: " + output);
    }
  }

  private static boolean isWindows() {
    return System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("win");
  }
}
