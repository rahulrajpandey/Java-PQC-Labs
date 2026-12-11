package com.settlesafe.ch05;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PqcHybridEnvelopeDemoTest {
  @Test
  void supportsVersionedPqAndHybridSuitesAndRejectsDowngrades() throws Exception {
    PqcHybridEnvelopeDemo.DemoReport report = PqcHybridEnvelopeDemo.runDemo();

    assertTrue(report.javaFeatureVersion() >= 25);
    assertEquals(2, report.formatVersion());
    assertEquals("ML-KEM-768", report.pqOnly().suite());
    assertEquals(1088, report.pqOnly().encapsulationBytes());
    assertEquals("SunJCE", report.pqOnly().kemProvider());
    assertTrue(report.pqOnlyRoundTripMatches());

    assertEquals("X-WING-ML-KEM-768-X25519", report.hybrid().suite());
    assertTrue(report.hybrid().hybrid());
    assertEquals(1120, report.hybrid().encapsulationBytes());
    assertEquals("BC", report.hybrid().kemProvider());
    assertTrue(report.hybridRoundTripMatches());

    assertTrue(report.downgradeAttemptRejected());
    assertTrue(report.tamperedCiphertextRejected());
    assertTrue(report.unsupportedVersionRejected());
  }
}
