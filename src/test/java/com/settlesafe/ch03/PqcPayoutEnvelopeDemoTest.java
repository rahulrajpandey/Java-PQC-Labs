package com.settlesafe.ch03;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import javax.crypto.AEADBadTagException;
import org.junit.jupiter.api.Test;

class PqcPayoutEnvelopeDemoTest {
  @Test
  void derivesAKeyAndProtectsTheSyntheticPayout() throws Exception {
    PqcPayoutEnvelopeDemo.DemoReport report = PqcPayoutEnvelopeDemo.runDemo();

    assertTrue(report.javaFeatureVersion() >= 25);
    assertEquals("ML-KEM-768", report.parameterSet());
    assertEquals("HKDF-SHA256", report.kdfAlgorithm());
    assertEquals("AES/GCM/NoPadding", report.cipherTransformation());
    assertEquals(1088, report.encapsulationBytes());
    assertEquals(32, report.saltBytes());
    assertEquals(12, report.nonceBytes());
    assertEquals(report.plaintextBytes() + 16, report.ciphertextBytes());
    assertEquals(1268, report.binaryFieldBytesExcludingFraming());
    assertEquals(1148, report.binaryFieldOverheadBytes());
    assertTrue(report.payoutRoundTripMatches());
    assertTrue(report.wrongRecipientRejected());
    assertTrue(report.tamperedCiphertextRejected());
    assertFalse(report.toJson().contains("acct-demo-7890"));
  }

  @Test
  void rejectsCiphertextWhoseAuthenticatedTagNoLongerMatches() throws Exception {
    var recipientKeys = PqcPayoutEnvelopeDemo.newRecipientKeyPair();
    byte[] plaintext = "{\"message\":\"synthetic payout\"}".getBytes(StandardCharsets.UTF_8);
    var envelope = PqcPayoutEnvelopeDemo.seal(plaintext, recipientKeys.getPublic());
    byte[] changedCiphertext = envelope.ciphertext();
    changedCiphertext[0] ^= 1;
    var tamperedEnvelope =
        new PqcPayoutEnvelopeDemo.PayoutEnvelope(
            envelope.version(),
            envelope.kemAlgorithm(),
            envelope.parameterSet(),
            envelope.encapsulation(),
            envelope.salt(),
            envelope.nonce(),
            changedCiphertext);

    assertThrows(
        AEADBadTagException.class,
        () -> PqcPayoutEnvelopeDemo.open(tamperedEnvelope, recipientKeys.getPrivate()));
  }

  @Test
  void rejectsAnUnsupportedEnvelopeVersion() throws Exception {
    var recipientKeys = PqcPayoutEnvelopeDemo.newRecipientKeyPair();
    var envelope =
        PqcPayoutEnvelopeDemo.seal(
            "{\"message\":\"synthetic payout\"}".getBytes(StandardCharsets.UTF_8),
            recipientKeys.getPublic());
    var changedVersion =
        new PqcPayoutEnvelopeDemo.PayoutEnvelope(
            "settlesafe-payout-v2",
            envelope.kemAlgorithm(),
            envelope.parameterSet(),
            envelope.encapsulation(),
            envelope.salt(),
            envelope.nonce(),
            envelope.ciphertext());

    assertThrows(
        IllegalArgumentException.class,
        () -> PqcPayoutEnvelopeDemo.open(changedVersion, recipientKeys.getPrivate()));
  }
}
