package com.settlesafe.ch07;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PqcTlsApiDemoTest {
  private static final String STORE_PASSWORD = "changeit";

  @Test
  void negotiatesHybridMtlsAndRejectsInvalidTrustMissingIdentityAndProtocolMismatch(
      @TempDir Path tempDir) throws Exception {
    Path serverStore = tempDir.resolve("server.p12");
    Path serverCertificate = tempDir.resolve("server.pem");
    Path serverTrustStore = tempDir.resolve("server-trust.p12");
    Path clientStore = tempDir.resolve("client.p12");
    Path clientCertificate = tempDir.resolve("client.pem");
    Path clientTrustStore = tempDir.resolve("client-trust.p12");

    generateCertificate(
        "api-server", "CN=localhost", serverStore, serverCertificate, "dns:localhost,ip:127.0.0.1");
    importCertificate("api-server", serverCertificate, serverTrustStore);
    generateCertificate(
        "api-client", "CN=SettleSafe API Client", clientStore, clientCertificate, null);
    importCertificate("api-client", clientCertificate, clientTrustStore);

    PqcTlsApiDemo.DemoReport report =
        PqcTlsApiDemo.run(serverStore, serverTrustStore, clientStore, clientTrustStore);

    assertTrue(report.javaFeatureVersion() >= 25);
    assertEquals("TLSv1.3", report.tlsProtocol());
    assertTrue(report.cipherSuite().startsWith("TLS_"));
    assertEquals("CN=SettleSafe API Client", report.clientCertificateSubject());
    assertEquals(200, report.httpsStatus());
    assertEquals("X25519MLKEM768", report.requiredNamedGroup());
    assertTrue(report.hybridOnlyRequestSucceeded());
    assertTrue(report.clientCertificatePresented());
    assertTrue(report.untrustedCertificateRejected());
    assertTrue(report.missingClientCertificateRejected());
    assertTrue(report.protocolMismatchRejected());
  }

  private static void generateCertificate(
      String alias,
      String distinguishedName,
      Path keyStore,
      Path certificate,
      String subjectAltName)
      throws Exception {
    var generationArguments =
        new java.util.ArrayList<>(
            java.util.List.of(
                "-genkeypair",
                "-alias",
                alias,
                "-dname",
                distinguishedName,
                "-keyalg",
                "EC",
                "-groupname",
                "secp256r1",
                "-sigalg",
                "SHA256withECDSA",
                "-validity",
                "30",
                "-keystore",
                keyStore.toString(),
                "-storetype",
                "PKCS12",
                "-storepass",
                STORE_PASSWORD,
                "-keypass",
                STORE_PASSWORD));
    if (subjectAltName != null) {
      generationArguments.add("-ext");
      generationArguments.add("SAN=" + subjectAltName);
    }
    keytool(generationArguments.toArray(String[]::new));
    keytool(
        "-exportcert",
        "-alias",
        alias,
        "-keystore",
        keyStore.toString(),
        "-storepass",
        STORE_PASSWORD,
        "-rfc",
        "-file",
        certificate.toString());
  }

  private static void importCertificate(String alias, Path certificate, Path trustStore)
      throws Exception {
    keytool(
        "-importcert",
        "-alias",
        alias,
        "-keystore",
        trustStore.toString(),
        "-storetype",
        "PKCS12",
        "-storepass",
        STORE_PASSWORD,
        "-file",
        certificate.toString(),
        "-noprompt");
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
    String output =
        new String(
            process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    if (process.exitValue() != 0) {
      throw new AssertionError("keytool failed: " + output);
    }
  }

  private static boolean isWindows() {
    return System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("win");
  }
}
