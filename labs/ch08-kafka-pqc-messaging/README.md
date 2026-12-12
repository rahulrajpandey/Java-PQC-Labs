# Chapter 8 — Protecting Kafka Messages with PQC

**Code snapshot:** `ch08-kafka-pqc-messaging` (tag after the chapter is complete)

**Lab command:** `./labs/ch08-kafka-pqc-messaging/run.sh`

## Chapter goal

Kafka transports and retains records. TLS protects a client-to-broker connection, while message-level encryption protects a record after it reaches the broker and when it is copied to another consumer. This chapter puts both layers in one small producer/consumer flow and makes the PQC message-size cost visible.

By the end, readers can:

- distinguish Kafka's TLS transport protection from encryption inside a record;
- send and receive a payout with the Apache Kafka Java client;
- reuse the Chapter 3 ML-KEM/HKDF/AES-GCM envelope and sign it with Chapter 4 ML-DSA;
- explain why a consumer verifies the signature before decrypting;
- measure the record value overhead and identify information that remains visible; and
- recognize rejection of a changed signature, wrong recipient key, and unsupported envelope version.

## Big idea: secure the connection and the message for different reasons

The Kafka client connects to the broker's TLS listener. TLS protects the connection while it is in transit. The payout value is separately encrypted with ML-KEM-768, HKDF-SHA256, and AES-256-GCM, then signed with ML-DSA-65. The consumer checks that signature before using its ML-KEM private key to decrypt the value.

The message key (`payout-2048`) remains visible to Kafka so it can route and partition the record. TLS does not hide it from the broker. Message encryption does not replace Kafka authentication, authorization, TLS, retention policy, or key management.

## Coverage map

| Covered here | Deferred |
| --- | --- |
| Apache Kafka 4.4.0 single-node KRaft broker and Java producer/consumer | Multi-broker operations, schema registry, and production ACL design |
| TLS on the client-to-broker listener with a temporary ECDSA certificate | SASL configuration, client authentication, and managed certificate rotation |
| Versioned message envelope using the Chapter 3 ML-KEM and AEAD flow | Cross-language serialization and coordinated fleet-wide format rollout |
| ML-DSA signature over the Kafka record key and encrypted envelope | Producer identity provisioning, HSMs, and long-term signing-key lifecycle |
| Size overhead and rejection of tampering, wrong recipient, and unknown format | Throughput benchmarks, compression studies, and large-record tuning |

## In the wild

Kafka is used in production event-streaming systems. Apache Kafka's maintained [Powered By page](https://kafka.apache.org/powered-by/) lists LinkedIn's activity-stream and operational-metrics use, along with other industry deployments. Those examples show Kafka adoption; they are not claims that those systems use this lab's PQC envelope.

PQC application-level message envelopes are a migration design area, not a Kafka feature. This chapter demonstrates how standardized ML-KEM and ML-DSA can be carried in an application-defined record format. A real deployment needs reviewed serialization, key distribution, authorization, interoperability, and operational policies.

**Checked 2026-12-12.** Kafka 4.4.0 is the pinned lab release. Apache's [Java-version guidance](https://kafka.apache.org/44/operations/java-version/) lists Java 25 as fully supported, and the [Kafka Docker guide](https://kafka.apache.org/44/getting-started/docker/) documents the official `apache/kafka:4.4.0` JVM image.

## SettleSafe story

The payout producer uses the recipient's ML-KEM public key to seal the synthetic instruction. It signs the Kafka record key together with the versioned encrypted envelope. The consumer reads the record, verifies the ML-DSA signature, then decrypts the value with the recipient's private key. The broker stores an opaque value, but still sees the topic, record key, timestamps, and normal Kafka metadata.

The demo generates both key pairs for one local run. It demonstrates the message flow and failure behavior; it does not demonstrate distributing or trusting keys between real services.

## Hands-on lab

From the repository root, run:

```sh
./labs/ch08-kafka-pqc-messaging/run.sh
```

The helper starts an isolated Compose project with a one-node Kafka 4.4.0 broker, creates a temporary self-signed ECDSA certificate, and runs the Java client on a private internal network. The client trusts only that temporary broker certificate. The Kafka client-to-broker listener uses TLS; the controller listener stays inside the isolated Compose network. No broker port is published to the host.

When the demo exits, the helper stops and removes the broker and certificate-generation container, then removes the temporary certificate volume. If the demo fails, it prints recent Compose logs before cleanup. The stack uses the dedicated `settlesafe-ch08` Compose project, so cleanup does not stop other chapters' containers. To inspect Kafka logs while the demo is running, use another terminal:

```sh
docker compose --project-name settlesafe-ch08 logs --follow kafka
```

Expected observations:

- `transportSecurity` is `TLS (Kafka SSL listener)`.
- `payoutRoundTripMatches` and `signatureVerified` are `true`.
- `plaintextVisibleInKafkaValue` is `false`, while `recordKeyVisibleToBroker` is `true`.
- `encapsulationBytes` is 1088 for ML-KEM-768; `signatureBytes` is 3309 for ML-DSA-65.
- `recordValueOverheadBytes` compares the encrypted, signed value with the plaintext size. It includes the envelope framing, encapsulation, salt, nonce, AEAD tag, and signature. It excludes Kafka's record framing, the visible key, and broker protocol overhead.
- `tamperedSignatureRejected`, `wrongRecipientRejected`, and `unsupportedFormatRejected` are all `true`.

See the [captured Chapter 8 container output](../../docs/outputs/ch08-kafka-pqc-messaging.md). Partition and offset can vary if the Kafka volume is reused.

The demo uses a compact, versioned Java binary envelope to keep attention on the record boundary. A production format needs a documented cross-language schema and a version-compatibility plan. The report's payload length is not a throughput benchmark.

## What can go wrong

- **The broker starts after the client.** A brief Kafka `Node -1 disconnected` warning can appear while the broker is starting; the app retries broker discovery for up to 45 seconds. If the final JSON result does not appear, inspect `docker compose --project-name settlesafe-ch08 logs kafka` and check that the `ch08-certs` service completed successfully. The helper prints recent service logs automatically on failure.
- **The TLS handshake rejects the broker certificate.** The generated certificate has `DNS:kafka` in its subject alternative names, and the client enables endpoint identification. If the error says the certificate signature or trust path is invalid, rerun the helper to create a fresh isolated stack and certificate. Do not disable hostname checks to work around a mismatch.
- **A changed Kafka key or envelope is accepted.** The signature covers the record key and unsigned envelope bytes. The consumer verifies it before decrypting.
- **A valid signature does not decrypt for this consumer.** The consumer may have the wrong ML-KEM private key. Key identity and key distribution are separate from signature verification.
- **A consumer cannot parse a new envelope version.** Version negotiation and staged deployments must be planned before producers emit a new format.
- **The record is unexpectedly large.** ML-KEM encapsulation and ML-DSA signatures add bytes. Check the full serialized record, Kafka broker/client limits, compression behavior, and downstream systems before choosing a format for production.
- **The reader assumes message-level encryption hides everything.** The Kafka record key and broker metadata remain visible in this example. Decide which routing fields reveal sensitive information.

The broker is a single-node learning setup. It has no SASL identity, ACLs, high availability, persistent data, or production key management. The application-layer signature and encryption do not provide those Kafka operational controls.

## Confidence check

1. What does TLS protect between a Kafka client and broker, and what can the broker still read?
2. Why does the consumer verify the signature before attempting ML-KEM decapsulation?
3. Which fields remain visible even though the payout value is encrypted?
4. What is included in `recordValueOverheadBytes`, and which Kafka costs are excluded?
5. What should be planned before changing the envelope format version?

## References

- [Apache Kafka 4.4 Docker guide](https://kafka.apache.org/44/getting-started/docker/)
- [Apache Kafka 4.4 Java-version guidance](https://kafka.apache.org/44/operations/java-version/)
- [Apache Kafka security overview](https://kafka.apache.org/44/security/security-overview/)
- [Apache Kafka: Powered By](https://kafka.apache.org/powered-by/)
- [NIST FIPS 203: ML-KEM](https://csrc.nist.gov/pubs/fips/203/final)
- [NIST FIPS 204: ML-DSA](https://csrc.nist.gov/pubs/fips/204/final)
