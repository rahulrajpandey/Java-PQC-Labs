# Chapter 2 — Standards and the Java Toolbox

**Status:** Works today on the repository's Java 25 baseline. The lab uses only the JDK's built-in ML-KEM and ML-DSA APIs; it does not start Spring.

**Code snapshot:** `ch02-java-toolbox` (create this tag after the chapter commit).

## Goal

Recognize the first three NIST PQC standards, distinguish key establishment from signing, and run a small Java example with each of the two JDK algorithms used in this chapter.

## Coverage

- **FIPS 203 / ML-KEM:** Establish a shared secret with encapsulation and decapsulation. ML-KEM does not encrypt an arbitrary payout payload by itself; a symmetric algorithm uses the shared secret in a later chapter.
- **FIPS 204 / ML-DSA:** Sign bytes and verify the signature.
- **FIPS 205 / SLH-DSA:** Recognize its role as a stateless hash-based signature family. Its Java provider/tooling path is deferred to the signatures chapter.
- **Java toolbox:** `KeyPairGenerator`, `javax.crypto.KEM`, `Signature`, `NamedParameterSpec`, and the security-provider model.
- **What changes in SettleSafe:** A plain Java command in the existing jar demonstrates ephemeral ML-KEM-768 and ML-DSA-65 operations. It prints provider names, lengths, and verification results, never keys or shared secrets. It reuses the setup's SLF4J logging calls and does not start a web server or Spring.

## In the wild

NIST published FIPS 203, 204, and 205 as final standards in August 2024. Google reported that Chrome enabled ML-KEM by default for TLS 1.3 and QUIC on desktop in May 2024, and that ML-KEM was also enabled on Google servers. Cloudflare has described deploying hybrid ML-KEM and X25519 for TLS 1.3 traffic to its servers and internal systems. These are key-establishment deployments: they do not mean that every connection or application signature has already moved to PQC.

**Potential next use:** As support spreads beyond browser-to-edge TLS, teams are likely to assess PQC for service-to-service links, VPNs, and long-lived signed data. Certificate and signing transitions involve separate interoperability and ecosystem work, so this chapter treats those as later topics rather than assuming they follow automatically from ML-KEM adoption.

**Checked 2026-12-10.** See [Google's standards and progress update](https://security.googleblog.com/2024/08/post-quantum-cryptography-standards.html), [Google's ML-KEM transition note](https://security.googleblog.com/2024/09/), and [Cloudflare's deployment overview](https://blog.cloudflare.com/automatically-secure/). These vendor reports describe their own products and traffic; they are examples of adoption, not a general deployment-readiness claim. This first lab demonstrates Java APIs and does not imply that this sample application is a production deployment.

References: [FIPS 203](https://csrc.nist.gov/pubs/fips/203/final), [FIPS 204](https://csrc.nist.gov/pubs/fips/204/final), [FIPS 205](https://csrc.nist.gov/pubs/fips/205/final), and the [Java 25 security standard algorithm names](https://docs.oracle.com/en/java/javase/25/docs/specs/security/standard-names.html).

## Run the lab

From the repository root, run the Java example directly from the existing jar in the project's secured container:

```sh
docker compose run --build --rm settlesafe ch02
```

This one-off command builds the same jar and image used by the setup and runs the `ch02` command without starting the Spring application or publishing a web port. Capture the output here after running it. Provider names and encoded key lengths can vary by JDK vendor. Expect `sharedSecretsMatch` and `verified` to be `true`; the ML-KEM-768 encapsulation is 1088 bytes, the shared secret is 32 bytes, and the ML-DSA-65 signature is 3309 bytes.

The public-key encoding length includes the JDK's key encoding and may differ by provider. Record the actual output in `docs/outputs/` when preparing the book page.

## What can go wrong

- The JVM is older than Java 24 or uses a vendor build without the expected implementation. The container path in this repository uses Java 25.
- `NoSuchAlgorithmException` appears because an algorithm name or provider is unavailable.
- A provider's key encoding adds container/metadata bytes beyond the raw public-key size.
- The KEM shared secret or signature verification result is false; stop and inspect the example rather than treating this as success.
- Readers mistake a KEM for payload encryption or assume this demonstration is a production key lifecycle.

## Confidence check

1. Which operation uses ML-KEM, and which uses ML-DSA?
2. What does each party send or retain in the KEM round trip?
3. Why does this lab report lengths but never print the shared secret or private key?
4. Which standards define these algorithms?

## Go deeper later

Algorithm proofs and lattice mathematics; provider-specific interoperability; Bouncy Castle and SLH-DSA; KDF and AEAD composition in SettleSafe; benchmarks beyond the short size measurements. Payload encryption and crypto-agility belong to subsequent chapters.
