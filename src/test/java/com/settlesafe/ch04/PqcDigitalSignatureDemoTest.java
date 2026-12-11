package com.settlesafe.ch04;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PqcDigitalSignatureDemoTest {
  @Test
  void signsAndVerifiesTheSamePayoutWithJdkAndBouncyCastleAlgorithms() throws Exception {
    PqcDigitalSignatureDemo.DemoReport report = PqcDigitalSignatureDemo.runDemo();

    assertTrue(report.javaFeatureVersion() >= 25);
    assertEquals("ML-DSA", report.mlDsa().algorithm());
    assertEquals("ML-DSA-65", report.mlDsa().parameterSet());
    assertEquals("SUN", report.mlDsa().provider());
    assertEquals(3309, report.mlDsa().signatureBytes());
    assertTrue(report.mlDsa().verified());
    assertTrue(report.mlDsa().alteredMessageRejected());

    assertEquals("SLH-DSA", report.slhDsa().algorithm());
    assertEquals("SLH-DSA-SHA2-192F", report.slhDsa().parameterSet());
    assertEquals("BC", report.slhDsa().provider());
    assertEquals(35664, report.slhDsa().signatureBytes());
    assertTrue(report.slhDsa().verified());
    assertTrue(report.slhDsa().alteredMessageRejected());
    assertFalse(report.toJson().contains("acct-demo-7890"));
  }
}
