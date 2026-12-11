# Chapter 5 — Hybrid Cryptography and Crypto-Agility

**Code snapshot:** `ch05-hybrid-crypto-agility` (tag after the chapter is complete)

**Lab command:** `docker compose run --build --rm settlesafe ch05`

## Chapter goal

Chapter 3 used ML-KEM by itself to protect a payout for a recipient. Chapter 5 adds an explicitly named hybrid suite and shows how an application can make cryptographic choices visible, versioned, and governed by receiver policy.

By the end, readers can:

- distinguish a post-quantum-only KEM from a hybrid KEM;
- select an algorithm suite through one application boundary rather than scattering provider names across the code;
- read a versioned envelope that identifies its suite and has strict field lengths;
- bind the version and suite identifier to the encrypted content; and
- reject a weaker suite when policy requires hybrid protection, without silently retrying another algorithm.

## Big idea: hybrid does not mean “try another algorithm if one fails”

A hybrid key-establishment scheme combines a traditional algorithm with a post-quantum algorithm under a defined construction. Its security depends on the actual construction, not merely on concatenating two outputs or trying two decryptions. Use a published, analyzed profile and a maintained implementation. Do not invent an application-specific combiner.

This lab compares the JDK's ML-KEM-768 with Bouncy Castle's X-Wing KEM, which combines X25519 and ML-KEM-768. ML-KEM-768 uses Java's `javax.crypto.KEM` API. In the Java 25 plus Bouncy Castle 1.87 setup used here, `KEM.getInstance("X-WING", bc)` fails because that provider does not expose X-Wing as a JCA `KEM` service. The chapter uses Bouncy Castle's supported lightweight `XWingKEMGenerator` and `XWingKEMExtractor` APIs for X-Wing instead. Both suites then feed their shared secret into the same HKDF-SHA256 and AES-256-GCM envelope flow. The code does not implement X-Wing's internals or a custom hybrid combiner.

## Coverage map

| Covered here | Deferred |
| --- | --- |
| Explicit suite identifiers and a single suite-selection boundary | TLS negotiation and certificate authentication (Chapter 7) |
| Versioned envelope framing and strict length checks | A general-purpose production message protocol |
| KDF context tied to the envelope version and selected suite | Formal proofs or custom hybrid combiners |
| A receiver policy that can require hybrid mode | Fleet-wide compatibility negotiation and rollout telemetry |
| Downgrade, malformed-version, and ciphertext-tampering failures | Key storage, certificates, service endpoints, and production operations |

## In the wild

Hybrid key establishment is moving into real protocol specifications. [IETF RFC 10024](https://datatracker.ietf.org/doc/html/rfc10024), published in August 2026, defines X25519MLKEM768 and two other PQ/T hybrid key-agreement groups specifically for TLS 1.3. Those groups belong to TLS's handshake and transcript rules; their construction must not be copied as a generic application-message combiner.

Bouncy Castle 1.87 includes X-Wing support, but support for an algorithm does not guarantee that every Java cryptography interface exposes it. This lab's Java 25 run showed that the provider does not register X-Wing as a `javax.crypto.KEM` service; its lightweight KEM generator and extractor work for the example. Bouncy Castle describes X-Wing as the X25519 and ML-KEM-768 hybrid from an IETF Internet-Draft. Treat that implementation as a practical library example whose draft/version status must be checked before a real deployment. The X-Wing API used in this lab is not the TLS 1.3 group from RFC 10024.

NIST [SP 800-227](https://csrc.nist.gov/pubs/sp/800/227/final) gives general guidance for using KEMs, including hybrid constructions and key combiners. Recheck the standards, provider support, and peer interoperability when publishing a later edition; algorithm names and draft profiles can change.

**Checked 2026-12-11.** Current labels for this chapter: ML-KEM-768 **Works today** in the Java 25 runtime used by the repo; X-Wing **Works with a provider** using the pinned Bouncy Castle release. The demo does not claim that this envelope is a standard wire protocol or production-ready profile.

## SettleSafe story

SettleSafe sends a synthetic payout instruction in an encrypted envelope. The producer chooses a suite from a small, explicit catalog. The envelope carries its format version and suite identifier so the receiver never guesses which cryptography was used.

The receiver has a policy. A migration-stage receiver may explicitly allow the ML-KEM-only suite. A stricter receiver requires hybrid mode and rejects an ML-KEM-only envelope before decapsulation. If a peer or an operation fails, the code does not catch the error and retry with a weaker suite.

## Version 2 envelope format

The lab uses a compact binary frame:

```text
magic(4) | version(1) | suite-id(1) | encapsulation-length(2) |
encapsulation | HKDF salt(32) | GCM nonce(12) |
ciphertext-length(4) | AES-GCM ciphertext-and-tag
```

The two suite identifiers map to fixed algorithms and expected encapsulation sizes: `1` is ML-KEM-768 (1088 bytes), and `2` is X-Wing (1120 bytes in this provider profile). The receiver rejects unknown versions, unknown suites, truncated frames, trailing bytes, and unexpected field lengths.

The eight-byte frame header is supplied as AES-GCM additional authenticated data. HKDF's info string includes the format version and suite name. Changing the suite or version therefore cannot be treated as a harmless metadata edit. The receiver also applies its minimum-suite policy before doing cryptographic work.

## Hands-on lab

From the repository root:

```sh
docker compose run --build --rm settlesafe ch05
```

The Java 25 container builds the JAR and runs both suites. The output contains provider names, frame sizes, and booleans only; it does not print payout data, keys, or ciphertext bytes.

Expected observations:

- The envelope format version is `2` for both suites.
- ML-KEM-768 uses the JDK provider; X-Wing uses Bouncy Castle. HKDF and AES-GCM use the JDK provider.
- Both encrypted payout round trips match the original synthetic instruction.
- X-Wing adds an X25519 component and has a larger encapsulation/frame than ML-KEM-768 alone.
- An ML-KEM-only envelope is rejected when receiver policy requires hybrid mode.
- An attempted downgrade to ML-KEM-only is rejected when receiver policy requires hybrid mode; unsupported versions and modified ciphertext are also rejected.

See the [captured Java 25 container output](../../docs/outputs/ch05-hybrid-crypto-agility.md). Exact provider labels and sizes should be taken from a reader's run if their provider or runtime differs.

## What can go wrong

- **A hybrid label is treated as a security guarantee.** Confirm the specific construction, version, provider, and peer support. Two algorithms used side by side are not automatically a secure hybrid.
- **The receiver silently retries with a weaker suite.** A fallback triggered by arbitrary decryption or negotiation errors can become a downgrade path. Make compatibility an explicit policy and reject suites below the configured minimum.
- **The suite identifier is unauthenticated.** An attacker may alter algorithm metadata. Bind the version and suite header to the AEAD operation and validate policy before decapsulation.
- **`NoSuchAlgorithmException` for `KEM.getInstance("X-WING", bc)`.** In this Java 25 and Bouncy Castle 1.87 setup, X-Wing is not registered as a JCA `KEM` service. Use the supported Bouncy Castle X-Wing lightweight API shown in the lab, and check both algorithm and API-service availability for other provider versions.
- **The reader assumes every provider has the same algorithms.** JCA standardizes API shapes; providers and JDK versions determine which services are available.
- **A TLS hybrid group is copied into an application protocol.** TLS's transcript, key schedule, and negotiation rules are part of its security analysis. Use a profile designed for the application protocol instead.
- **A frame parser trusts lengths from the network.** Validate lengths, enforce bounds, reject trailing bytes, and test malformed frames before allocating or invoking a provider.

## Confidence check

1. What security property does combining X25519 with ML-KEM aim to preserve during migration?
2. Why does the receiver need to know the suite identifier before decapsulation?
3. Why is silently retrying a weaker suite after an error dangerous?
4. Which header bytes are authenticated, and what happens if the suite ID changes?
5. Why can’t a TLS 1.3 hybrid group automatically serve as a generic encrypted-message format?

## Go deeper in a later edition

This first edition keeps the lab to one migration choice and one policy check. A deeper treatment can compare standardized hybrid profiles across TLS, messaging, and KEM APIs; examine interoperability vectors; cover key rotation and mixed-version fleets; and benchmark handshake size, latency, and failure rates across real providers.

## References

- [NIST FIPS 203: ML-KEM](https://csrc.nist.gov/pubs/fips/203/final)
- [NIST SP 800-227: Recommendations for Key-Encapsulation Mechanisms](https://csrc.nist.gov/pubs/sp/800/227/final)
- [IETF RFC 10024: PQ/T Hybrid Key Agreement Mechanisms for TLS 1.3](https://datatracker.ietf.org/doc/html/rfc10024)
- [Bouncy Castle 1.87 X-Wing provider API](https://downloads.bouncycastle.org/java/docs/bcprov-jdk18on-javadoc/org/bouncycastle/jcajce/provider/asymmetric/xwing/package-summary.html)
- [Bouncy Castle `XWingKEMGenerator`](https://downloads.bouncycastle.org/java/docs/bcprov-jdk18on-javadoc/org/bouncycastle/pqc/crypto/xwing/XWingKEMGenerator.html) and [ `XWingKEMExtractor`](https://downloads.bouncycastle.org/java/docs/bcprov-jdk18on-javadoc/org/bouncycastle/pqc/crypto/xwing/XWingKEMExtractor.html)
- [Java 25 `KEM` API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/javax/crypto/KEM.html)
- [Java 25 `KDF` API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/javax/crypto/KDF.html)
