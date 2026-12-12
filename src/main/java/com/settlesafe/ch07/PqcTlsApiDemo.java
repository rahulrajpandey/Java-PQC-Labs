package com.settlesafe.ch07;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsExchange;
import com.sun.net.httpserver.HttpsParameters;
import com.sun.net.httpserver.HttpsServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.TrustManagerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Demonstrates hybrid TLS 1.3 key exchange with a local HTTPS payout API. */
public final class PqcTlsApiDemo {
  private static final Logger LOGGER = LoggerFactory.getLogger(PqcTlsApiDemo.class);
  private static final char[] STORE_PASSWORD = "changeit".toCharArray();
  private static final String HYBRID_GROUP = "X25519MLKEM768";
  private static final String TLS_12 = "TLSv1.2";
  private static final String TLS_13 = "TLSv1.3";
  private static final String RESPONSE =
      "{\"application\":\"SettleSafe\",\"message\":\"TLS 1.3 API reached\",\"milestone\":\"ch07-hybrid-tls\"}";

  private PqcTlsApiDemo() {}

  public static void main(String[] args) {
    if (args.length != 4) {
      System.err.println(
          "Usage: ch07 <server.p12> <server-trust.p12> <client.p12> <client-trust.p12>");
      System.exit(2);
    }
    try {
      System.out.println(
          run(Path.of(args[0]), Path.of(args[1]), Path.of(args[2]), Path.of(args[3])).toJson());
    } catch (Exception exception) {
      System.err.println("The Java runtime could not run the Chapter 7 TLS demo.");
      exception.printStackTrace(System.err);
      System.exit(1);
    }
  }

  static DemoReport run(
      Path serverKeyStorePath,
      Path serverTrustStorePath,
      Path clientKeyStorePath,
      Path clientTrustStorePath)
      throws Exception {
    SSLContext serverContext =
        serverContext(serverKeyStorePath, loadKeyStore(clientTrustStorePath));
    SSLContext trustedClientContext =
        clientContext(loadKeyStore(serverTrustStorePath), clientKeyStorePath);
    SSLContext untrustedClientContext = clientContext(null, clientKeyStorePath);
    SSLContext noCertificateClientContext = clientContext(loadKeyStore(serverTrustStorePath), null);

    Exchange trustedExchange =
        exchange(serverContext, trustedClientContext, new String[] {HYBRID_GROUP});
    boolean hybridRequestSucceeded = trustedExchange.statusCode() == 200;

    boolean untrustedCertificateRejected =
        rejectedByTls(exchange(serverContext, untrustedClientContext, new String[] {HYBRID_GROUP}));

    Exchange noClientCertificate =
        exchange(serverContext, noCertificateClientContext, new String[] {HYBRID_GROUP});
    boolean missingClientCertificateRejected = rejectedByTls(noClientCertificate);

    Exchange protocolMismatch =
        exchange(
            serverContext,
            trustedClientContext,
            new String[] {HYBRID_GROUP},
            new String[] {HYBRID_GROUP},
            new String[] {TLS_13},
            new String[] {TLS_12});
    boolean protocolMismatchRejected = rejectedByTls(protocolMismatch);

    boolean clientCertificatePresented =
        "CN=SettleSafe API Client".equals(trustedExchange.clientCertificateSubject());

    if (!hybridRequestSucceeded
        || !clientCertificatePresented
        || !untrustedCertificateRejected
        || !missingClientCertificateRejected
        || !protocolMismatchRejected) {
      throw new IllegalStateException(
          "Chapter 7 TLS success or expected-failure check did not pass.");
    }

    LOGGER.info(
        "TLS API checks completed: protocol={}, hybridGroupRequired={}, clientCertificatePresented={}, untrustedPeerRejected={}, missingClientCertificateRejected={}, protocolMismatchRejected={}",
        trustedExchange.protocol(),
        HYBRID_GROUP,
        clientCertificatePresented,
        untrustedCertificateRejected,
        missingClientCertificateRejected,
        protocolMismatchRejected);

    return new DemoReport(
        Runtime.version().feature(),
        trustedExchange.protocol(),
        trustedExchange.cipherSuite(),
        trustedExchange.clientCertificateSubject(),
        trustedExchange.statusCode(),
        HYBRID_GROUP,
        hybridRequestSucceeded,
        clientCertificatePresented,
        untrustedCertificateRejected,
        missingClientCertificateRejected,
        protocolMismatchRejected);
  }

  private static Exchange exchange(
      SSLContext serverContext, SSLContext clientContext, String[] clientGroups) throws Exception {
    return exchange(
        serverContext,
        clientContext,
        clientGroups,
        new String[] {HYBRID_GROUP},
        new String[] {TLS_13},
        new String[] {TLS_13});
  }

  private static Exchange exchange(
      SSLContext serverContext,
      SSLContext clientContext,
      String[] clientGroups,
      String[] serverGroups,
      String[] clientProtocols,
      String[] serverProtocols)
      throws Exception {
    HttpsServer server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    ExecutorService executor = Executors.newSingleThreadExecutor();
    server.setHttpsConfigurator(
        new HttpsConfigurator(serverContext) {
          @Override
          public void configure(HttpsParameters parameters) {
            SSLParameters sslParameters = getSSLContext().getDefaultSSLParameters();
            sslParameters.setProtocols(serverProtocols);
            sslParameters.setNamedGroups(serverGroups);
            sslParameters.setNeedClientAuth(true);
            parameters.setSSLParameters(sslParameters);
          }
        });
    server.createContext("/api/v1/status", new StatusHandler());
    server.setExecutor(executor);
    server.start();

    try {
      SSLParameters clientParameters = new SSLParameters();
      clientParameters.setProtocols(clientProtocols);
      clientParameters.setNamedGroups(clientGroups);
      var client =
          java.net.http.HttpClient.newBuilder()
              .sslContext(clientContext)
              .sslParameters(clientParameters)
              .connectTimeout(Duration.ofSeconds(5))
              .version(java.net.http.HttpClient.Version.HTTP_1_1)
              .build();
      var request =
          java.net.http.HttpRequest.newBuilder(
                  URI.create(
                      "https://localhost:" + server.getAddress().getPort() + "/api/v1/status"))
              .timeout(Duration.ofSeconds(5))
              .GET()
              .build();
      try {
        var response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
        var session = response.sslSession().orElseThrow();
        return new Exchange(
            response.statusCode(),
            session.getProtocol(),
            session.getCipherSuite(),
            response.headers().firstValue("X-Demo-Client-Certificate").orElse(""));
      } catch (IOException exception) {
        return new Exchange(0, "", "", "");
      }
    } finally {
      server.stop(0);
      executor.shutdownNow();
      executor.awaitTermination(2, TimeUnit.SECONDS);
    }
  }

  private static boolean rejectedByTls(Exchange exchange) {
    return exchange.statusCode() == 0;
  }

  private static SSLContext serverContext(Path keyStorePath, KeyStore clientTrustStore)
      throws Exception {
    KeyStore keyStore = loadKeyStore(keyStorePath);
    KeyManagerFactory keyManagers =
        KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
    keyManagers.init(keyStore, STORE_PASSWORD);
    TrustManagerFactory trustManagers =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
    trustManagers.init(clientTrustStore);
    SSLContext context = SSLContext.getInstance("TLS");
    context.init(keyManagers.getKeyManagers(), trustManagers.getTrustManagers(), null);
    return context;
  }

  private static SSLContext clientContext(KeyStore trustStore, Path clientKeyStorePath)
      throws Exception {
    TrustManagerFactory trustManagers =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
    trustManagers.init(trustStore);
    KeyManagerFactory keyManagers = null;
    if (clientKeyStorePath != null) {
      keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
      keyManagers.init(loadKeyStore(clientKeyStorePath), STORE_PASSWORD);
    }
    SSLContext context = SSLContext.getInstance("TLS");
    context.init(
        keyManagers == null ? null : keyManagers.getKeyManagers(),
        trustManagers.getTrustManagers(),
        null);
    return context;
  }

  private static KeyStore loadKeyStore(Path path) throws Exception {
    KeyStore keyStore = KeyStore.getInstance("PKCS12");
    try (InputStream input = Files.newInputStream(path)) {
      keyStore.load(input, STORE_PASSWORD);
    }
    return keyStore;
  }

  private static final class StatusHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange exchange) throws IOException {
      byte[] body = RESPONSE.getBytes(StandardCharsets.UTF_8);
      Headers headers = exchange.getResponseHeaders();
      headers.set("Content-Type", "application/json; charset=utf-8");
      if (exchange instanceof HttpsExchange httpsExchange) {
        headers.set(
            "X-Demo-Client-Certificate",
            httpsExchange.getSSLSession().getPeerPrincipal().getName());
      }
      exchange.sendResponseHeaders(200, body.length);
      try (OutputStream output = exchange.getResponseBody()) {
        output.write(body);
      }
    }
  }

  private record Exchange(
      int statusCode, String protocol, String cipherSuite, String clientCertificateSubject) {}

  record DemoReport(
      int javaFeatureVersion,
      String tlsProtocol,
      String cipherSuite,
      String clientCertificateSubject,
      int httpsStatus,
      String requiredNamedGroup,
      boolean hybridOnlyRequestSucceeded,
      boolean clientCertificatePresented,
      boolean untrustedCertificateRejected,
      boolean missingClientCertificateRejected,
      boolean protocolMismatchRejected) {
    String toJson() {
      return """
          {"javaFeatureVersion":%d,"tlsProtocol":"%s","cipherSuite":"%s","clientCertificateSubject":"%s","httpsStatus":%d,"requiredNamedGroup":"%s","hybridOnlyRequestSucceeded":%b,"clientCertificatePresented":%b,"untrustedCertificateRejected":%b,"missingClientCertificateRejected":%b,"protocolMismatchRejected":%b}
          """
          .formatted(
              javaFeatureVersion,
              tlsProtocol,
              cipherSuite,
              clientCertificateSubject,
              httpsStatus,
              requiredNamedGroup,
              hybridOnlyRequestSucceeded,
              clientCertificatePresented,
              untrustedCertificateRejected,
              missingClientCertificateRejected,
              protocolMismatchRejected)
          .strip();
    }
  }
}
