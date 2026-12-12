package com.settlesafe.ch08;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.settlesafe.ch03.PqcPayoutEnvelopeDemo;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SignatureException;
import java.security.spec.NamedParameterSpec;
import java.util.Arrays;
import javax.crypto.AEADBadTagException;
import org.junit.jupiter.api.Test;

class PqcKafkaPayoutDemoTest {
  private static final byte[] RECORD_KEY = "payout-2048".getBytes(StandardCharsets.UTF_8);
  private static final byte[] PAYOUT =
      "{\"payoutId\":\"payout-2048\",\"amount\":\"125.50\",\"currency\":\"USD\"}"
          .getBytes(StandardCharsets.UTF_8);

  @Test
  void encryptsSignsAndRecoversTheKafkaRecord() throws Exception {
    KeyPair recipientKeys = PqcPayoutEnvelopeDemo.newRecipientKeyPair();
    KeyPair signingKeys = newSigningKeyPair();
    byte[] signedValue =
        PqcKafkaPayoutDemo.createSignedValue(RECORD_KEY, PAYOUT, recipientKeys, signingKeys);

    byte[] recovered =
        PqcKafkaPayoutDemo.consume(
            RECORD_KEY, signedValue, recipientKeys.getPrivate(), signingKeys.getPublic());

    assertArrayEquals(PAYOUT, recovered);
    assertFalse(contains(signedValue, PAYOUT));
    assertTrue(signedValue.length > PAYOUT.length);
  }

  @Test
  void rejectsChangedSignatureAndChangedKafkaKey() throws Exception {
    KeyPair recipientKeys = PqcPayoutEnvelopeDemo.newRecipientKeyPair();
    KeyPair signingKeys = newSigningKeyPair();
    byte[] signedValue =
        PqcKafkaPayoutDemo.createSignedValue(RECORD_KEY, PAYOUT, recipientKeys, signingKeys);
    byte[] changedValue = signedValue.clone();
    changedValue[changedValue.length - 1] ^= 1;

    assertThrows(
        SignatureException.class,
        () ->
            PqcKafkaPayoutDemo.consume(
                RECORD_KEY, changedValue, recipientKeys.getPrivate(), signingKeys.getPublic()));
    assertThrows(
        SignatureException.class,
        () ->
            PqcKafkaPayoutDemo.consume(
                "payout-9999".getBytes(StandardCharsets.UTF_8),
                signedValue,
                recipientKeys.getPrivate(),
                signingKeys.getPublic()));
  }

  @Test
  void rejectsWrongRecipientAndUnknownEnvelopeVersion() throws Exception {
    KeyPair recipientKeys = PqcPayoutEnvelopeDemo.newRecipientKeyPair();
    KeyPair signingKeys = newSigningKeyPair();
    byte[] signedValue =
        PqcKafkaPayoutDemo.createSignedValue(RECORD_KEY, PAYOUT, recipientKeys, signingKeys);
    KeyPair wrongRecipient = PqcPayoutEnvelopeDemo.newRecipientKeyPair();

    assertThrows(
        AEADBadTagException.class,
        () ->
            PqcKafkaPayoutDemo.consume(
                RECORD_KEY, signedValue, wrongRecipient.getPrivate(), signingKeys.getPublic()));

    byte[] unknownVersion =
        PqcKafkaPayoutDemo.replaceFormatVersion(signedValue, "settlesafe-kafka-envelope-v2");
    assertThrows(
        IllegalArgumentException.class,
        () ->
            PqcKafkaPayoutDemo.consume(
                RECORD_KEY, unknownVersion, recipientKeys.getPrivate(), signingKeys.getPublic()));
  }

  @Test
  void rejectsTruncatedRecordFraming() throws Exception {
    KeyPair recipientKeys = PqcPayoutEnvelopeDemo.newRecipientKeyPair();
    KeyPair signingKeys = newSigningKeyPair();
    byte[] signedValue =
        PqcKafkaPayoutDemo.createSignedValue(RECORD_KEY, PAYOUT, recipientKeys, signingKeys);
    byte[] truncatedValue = Arrays.copyOf(signedValue, signedValue.length - 1);

    assertThrows(
        IllegalArgumentException.class,
        () ->
            PqcKafkaPayoutDemo.consume(
                RECORD_KEY, truncatedValue, recipientKeys.getPrivate(), signingKeys.getPublic()));
  }

  private static KeyPair newSigningKeyPair() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("ML-DSA");
    generator.initialize(NamedParameterSpec.ML_DSA_65);
    return generator.generateKeyPair();
  }

  private static boolean contains(byte[] value, byte[] content) {
    for (int start = 0; start <= value.length - content.length; start++) {
      boolean matches = true;
      for (int index = 0; index < content.length; index++) {
        if (value[start + index] != content[index]) {
          matches = false;
          break;
        }
      }
      if (matches) {
        return true;
      }
    }
    return false;
  }
}
