package com.settlesafe.ch02;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PqcToolboxDemoTest {
  @Test
  void runsKemAndSignatureExamplesUsingTheJdk() throws Exception {
    PqcToolboxDemo.DemoReport report = PqcToolboxDemo.runDemo();

    assertTrue(report.javaFeatureVersion() >= 25);
    assertEquals("ML-KEM", report.kem().algorithm());
    assertEquals("ML-KEM-768", report.kem().parameterSet());
    assertEquals(1088, report.kem().encapsulationBytes());
    assertEquals(32, report.kem().sharedSecretBytes());
    assertTrue(report.kem().sharedSecretsMatch());
    assertEquals("ML-DSA", report.signature().algorithm());
    assertEquals("ML-DSA-65", report.signature().parameterSet());
    assertEquals(3309, report.signature().signatureBytes());
    assertTrue(report.signature().verified());
    assertTrue(report.signature().tamperedMessageRejected());
    assertFalse(report.toJson().contains("synthetic payout instruction"));
  }
}
