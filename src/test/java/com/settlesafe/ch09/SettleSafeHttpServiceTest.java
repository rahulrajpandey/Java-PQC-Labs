package com.settlesafe.ch09;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

class SettleSafeHttpServiceTest {
  private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

  @Test
  void reportsStatusAndConfiguredMilestone() throws Exception {
    HttpServer server = startServer();
    try {
      HttpResponse<String> response = get(server, "/api/v1/status");

      assertEquals(200, response.statusCode());
      assertTrue(response.body().contains("\"application\":\"SettleSafe\""));
      assertTrue(response.body().contains("\"milestone\":\"ch09-test\""));
      assertEquals(
          "application/json; charset=utf-8",
          response.headers().firstValue("Content-Type").orElseThrow());
    } finally {
      server.stop(0);
    }
  }

  @Test
  void exposesSeparateLivenessAndReadinessChecks() throws Exception {
    HttpServer server = startServer();
    try {
      HttpResponse<String> liveness = get(server, "/health/live");
      HttpResponse<String> readiness = get(server, "/health/ready");

      assertEquals(200, liveness.statusCode());
      assertEquals("{\"status\":\"UP\"}", liveness.body());
      assertEquals(200, readiness.statusCode());
      assertEquals("{\"status\":\"UP\"}", readiness.body());
    } finally {
      server.stop(0);
    }
  }

  @Test
  void rejectsUnknownRoutesAndUnsupportedMethods() throws Exception {
    HttpServer server = startServer();
    try {
      HttpResponse<String> unknownRoute = get(server, "/api/v1/missing");
      HttpResponse<String> unsupportedMethod =
          HTTP_CLIENT.send(
              HttpRequest.newBuilder(uri(server, "/api/v1/status"))
                  .POST(HttpRequest.BodyPublishers.noBody())
                  .build(),
              HttpResponse.BodyHandlers.ofString());

      assertEquals(404, unknownRoute.statusCode());
      assertEquals(405, unsupportedMethod.statusCode());
      assertEquals("GET", unsupportedMethod.headers().firstValue("Allow").orElseThrow());
    } finally {
      server.stop(0);
    }
  }

  private static HttpServer startServer() throws IOException {
    HttpServer server = SettleSafeHttpService.createServer(0, "ch09-test");
    server.start();
    return server;
  }

  private static HttpResponse<String> get(HttpServer server, String path) throws Exception {
    return HTTP_CLIENT.send(
        HttpRequest.newBuilder(uri(server, path)).GET().build(),
        HttpResponse.BodyHandlers.ofString());
  }

  private static URI uri(HttpServer server, String path) {
    return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
  }
}
