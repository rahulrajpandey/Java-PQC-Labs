# Chapter 8 output: Protecting Kafka Messages with PQC

**Command used for this capture:** `docker compose run --build --rm ch08`

**Environment:** Eclipse Temurin JDK 25 container, Java feature version 25, Temurin `25.0.5.1+2-LTS`; Apache Kafka 4.4.0.

**Captured:** 2026-12-12.

The container built and verified successfully. Compose generated temporary broker certificates, started the one-node Kafka broker with a TLS client listener, and ran the Java producer/consumer demo. The first client connection attempt can log a transient `Node -1 disconnected` warning while the broker starts; the client retries. This run completed successfully. The output contains no payout plaintext, keys, or signature bytes.

```json
{
  "javaFeatureVersion": 25,
  "topic": "settlesafe-payouts-v1",
  "partition": 0,
  "offset": 0,
  "transportSecurity": "TLS (Kafka SSL listener)",
  "pqcEnvelope": "ML-KEM-768 + HKDF-SHA256 + AES-256-GCM",
  "signature": "ML-DSA-65",
  "plaintextBytes": 120,
  "kafkaRecordValueBytes": 4677,
  "recordValueOverheadBytes": 4557,
  "encapsulationBytes": 1088,
  "signatureBytes": 3309,
  "payoutRoundTripMatches": true,
  "signatureVerified": true,
  "plaintextVisibleInKafkaValue": false,
  "recordKeyVisibleToBroker": true,
  "tamperedSignatureRejected": true,
  "wrongRecipientRejected": true,
  "unsupportedFormatRejected": true
}
```

The partition and offset can vary when the Kafka data volume is reused. The record key remains visible to the broker; the payout value is encrypted. `recordValueOverheadBytes` includes the application envelope and signature, but excludes Kafka record framing, the visible key, and broker protocol overhead.

This output was captured before the Chapter 8 cleanup helper was added. The current lab command is `./labs/ch08-kafka-pqc-messaging/run.sh`; it runs the same Compose client and removes the chapter's Kafka services and temporary certificate volume when the demo exits.
