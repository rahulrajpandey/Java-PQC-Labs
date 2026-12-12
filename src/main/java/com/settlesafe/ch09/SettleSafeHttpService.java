package com.settlesafe.ch09;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A small core-Java HTTP service used by the Chapter 9 Kubernetes lab. */
public final class SettleSafeHttpService {
  private static final Logger LOGGER = LoggerFactory.getLogger(SettleSafeHttpService.class);
  private static final int DEFAULT_PORT = 8080;
  private static final String DEFAULT_MILESTONE = "ch09-kubernetes";
  private static final Pattern MILESTONE_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,64}");

  private SettleSafeHttpService() {}

  public static void serve() {
    int port = readPort(System.getenv("SETTLESAFE_PORT"));
    String milestone = readMilestone(System.getenv("SETTLESAFE_MILESTONE"));
    try {
      HttpServer server = createServer(port, milestone);
      Runtime.getRuntime()
          .addShutdownHook(
              new Thread(
                  () -> {
                    LOGGER.info("Stopping SettleSafe HTTP service");
                    server.stop(2);
                  },
                  "settlesafe-shutdown"));
      server.start();
      LOGGER.info(
          "SettleSafe HTTP service started: port={}, milestone={}, javaFeatureVersion={}",
          port,
          milestone,
          Runtime.version().feature());
      new CountDownLatch(1).await();
    } catch (IOException exception) {
      LOGGER.error("Could not start SettleSafe HTTP service on port {}", port, exception);
      System.exit(1);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      LOGGER.warn("SettleSafe HTTP service was interrupted", exception);
      System.exit(1);
    }
  }

  static HttpServer createServer(int port, String milestone) throws IOException {
    HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
    server.createContext("/api/v1/status", exchange -> handleStatus(exchange, milestone));
    server.createContext("/health/live", exchange -> handleHealth(exchange, "/health/live"));
    server.createContext("/health/ready", exchange -> handleHealth(exchange, "/health/ready"));
    return server;
  }

  private static void handleStatus(HttpExchange exchange, String milestone) throws IOException {
    if (!"/api/v1/status".equals(exchange.getRequestURI().getPath())) {
      respond(exchange, 404, "{\"error\":\"not found\"}");
      return;
    }
    if (!"GET".equals(exchange.getRequestMethod())) {
      exchange.getResponseHeaders().set("Allow", "GET");
      respond(exchange, 405, "{\"error\":\"method not allowed\"}");
      return;
    }
    respond(
        exchange,
        200,
        "{\"application\":\"SettleSafe\",\"javaFeatureVersion\":%d,\"message\":\"Kubernetes deployment is running\",\"milestone\":\"%s\"}"
            .formatted(Runtime.version().feature(), milestone));
  }

  private static void handleHealth(HttpExchange exchange, String expectedPath) throws IOException {
    if (!expectedPath.equals(exchange.getRequestURI().getPath())) {
      respond(exchange, 404, "{\"error\":\"not found\"}");
      return;
    }
    if (!"GET".equals(exchange.getRequestMethod())) {
      exchange.getResponseHeaders().set("Allow", "GET");
      respond(exchange, 405, "{\"error\":\"method not allowed\"}");
      return;
    }
    respond(exchange, 200, "{\"status\":\"UP\"}");
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
    exchange.getResponseHeaders().set("Cache-Control", "no-store");
    exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
    try (exchange) {
      exchange.sendResponseHeaders(status, bytes.length);
      exchange.getResponseBody().write(bytes);
    }
  }

  private static int readPort(String value) {
    if (value == null || value.isBlank()) {
      return DEFAULT_PORT;
    }
    try {
      int port = Integer.parseInt(value);
      if (port < 1 || port > 65_535) {
        throw new NumberFormatException("Port must be between 1 and 65535.");
      }
      return port;
    } catch (NumberFormatException exception) {
      throw new IllegalArgumentException("SETTLESAFE_PORT must be a valid TCP port.", exception);
    }
  }

  private static String readMilestone(String value) {
    if (value == null || value.isBlank()) {
      return DEFAULT_MILESTONE;
    }
    if (!MILESTONE_PATTERN.matcher(value).matches()) {
      throw new IllegalArgumentException(
          "SETTLESAFE_MILESTONE must contain 1 to 64 letters, numbers, dots, underscores, or hyphens.");
    }
    return value;
  }
}
