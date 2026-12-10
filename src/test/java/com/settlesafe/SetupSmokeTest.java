package com.settlesafe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SetupSmokeTest {
  @Test
  void reportsThatTheJavaAndMavenSetupIsRunning() {
    SettleSafeApplication.SetupStatus status = SettleSafeApplication.status();

    assertEquals("SettleSafe", status.application());
    assertEquals("Java and Maven setup is running", status.message());
    assertEquals("setup-v3", status.milestone());
    assertTrue(status.javaFeatureVersion() >= 25);
  }
}
