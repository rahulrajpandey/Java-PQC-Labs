# Chapter 4 — Sign a Payout with ML-DSA and SLH-DSA

**Code snapshot:** `ch04-digital-signatures` (tag after the chapter is complete)

**Lab command:** `docker compose run --build --rm settlesafe ch04`

## Chapter goal

Chapter 3 protected payout data for a recipient. This chapter adds a different property: a merchant signs an authorization so a verifier can check that the exact bytes have not changed and that the signature matches the merchant's public key.

Readers will:

- generate and use ML-DSA-65 with the Java 25 built-in provider;
- generate and use the SLH-DSA-SHA2-192f parameter set with Bouncy Castle (reported by the provider as `SLH-DSA-SHA2-192F`);
- see verification succeed for the original payout and fail after one byte changes;
- compare public-key encoding and signature sizes from both providers; and
- explain why verification alone does not establish the signer's identity or business authority.

The lab uses synthetic payout bytes, ephemeral keys, core Java JCA APIs, and one explicitly selected third-party provider for SLH-DSA. It does not start Spring, connect to a payment service, or persist keys.

## The SettleSafe story

A merchant authorizes a payout instruction. SettleSafe receives the instruction, signature, and a public key associated with that merchant. The receiver verifies the signature over the exact instruction bytes before considering the request.

The demo signs the same synthetic payout record used in the earlier labs. It generates separate ephemeral key pairs for ML-DSA and SLH-DSA, signs the bytes with each private key, verifies each signature with its public key, then changes one byte and verifies again. The altered-message verification must fail for both algorithms.

A signature is not encryption: anyone who can read the signed message can still read it. Chapter 3's AES-GCM envelope addresses confidentiality for a recipient. This chapter isolates signing so readers can understand the separate role; combining the two is a later system-design exercise.

## What signatures establish

A successful verification means that the signature is valid for the message bytes and public key supplied to the verifier. Changing the amount, destination, encoding, or any other byte changes the signed input and should invalidate the check.

Verification does not tell the application who owns that public key. A real service must bind the public key to a trusted merchant identity, define authorization policy, protect private keys, and handle key revocation and rotation. Those are not provided by the signature primitive.

## Java 25 support and the Bouncy Castle provider

The Java 25 provider set used by this lab supplies ML-DSA through the built-in `SUN` provider. The stock Java 25 JDK providers do **not** supply SLH-DSA out of the box. For the SLH-DSA example, the project adds Bouncy Castle's `bcprov-jdk18on` dependency and passes a `BouncyCastleProvider` instance directly to the JCA calls.

This is a dated statement about the stock Java 25 provider set checked on 2026-12-11. JDK and provider support can change. Readers using a later JDK should check that release's provider and standard-algorithm documentation before assuming that the external dependency is still needed. The project pins Bouncy Castle 1.87 for this snapshot; refresh the dependency and verify its release notes before publishing an updated edition.

The example uses JCA interfaces (`KeyPairGenerator` and `Signature`) for both algorithms. Only the provider selection and parameter specification differ. It uses Bouncy Castle as a provider object rather than globally changing the process-wide provider order.

## Comparing these two parameter sets

The lab compares ML-DSA-65 and SLH-DSA-SHA2-192f, both selected at NIST's security category 3. They use different constructions and their sizes are not the only selection criterion. The SLH-DSA `f` variant favors faster signing with a larger signature than its `s` counterpart; this demo chooses one set to keep the exercise concise.

The report prints each public-key encoding and signature length. These are the provider's encodings for the selected parameter sets. They are useful engineering measurements for the message format and storage story, not a complete performance benchmark or a universal comparison across all parameter sets.

## Where this is being used

Digital signatures already underpin code signing, firmware updates, certificates, and signed business records. Post-quantum signature deployment is progressing across developer and infrastructure products. For example, Google Cloud announced general availability of ML-DSA and SLH-DSA signing in Cloud KMS in July 2026. That is a concrete managed-service option; it does not mean every certificate ecosystem, operating system, or code-signing workflow accepts these algorithms today.

Long-lived software and firmware signatures are a potential migration focus because a device may need to verify them years after release. NIST's 2026 draft SP 800-230 discusses additional SLH-DSA parameter sets for limited signature use cases such as software, firmware, and digital certificates. That publication is a draft, so treat it as planning context rather than a finalized requirement.

**Checked 2026-12-11.** See [Google Cloud's ML-DSA and SLH-DSA Cloud KMS announcement](https://cloud.google.com/blog/products/identity-security/future-proofing-data-integrity-quantum-safe-digital-signatures-in-cloud-kms), [NIST FIPS 204](https://csrc.nist.gov/pubs/fips/204/final), [NIST FIPS 205](https://csrc.nist.gov/pubs/fips/205/final), and [NIST's draft SP 800-230](https://csrc.nist.gov/pubs/sp/800/230/ipd).

## Run the lab

From the repository root:

```sh
docker compose run --build --rm settlesafe ch04
```

The container builds and verifies the Java 25 JAR, including the pinned Bouncy Castle dependency, and runs the signature demo. The output contains algorithm names, providers, byte counts, and booleans; it does not print payout contents, keys, or signature bytes.

Expected observations:

- Java feature version is 25.
- ML-DSA-65 uses provider `SUN`; SLH-DSA uses provider `BC`.
- Both `verified` and `alteredMessageRejected` fields are `true` for each algorithm.
- ML-DSA-65 signatures are 3309 bytes; SLH-DSA-SHA2-192F signatures are 35664 bytes in the pinned provider/runtime.
- Provider key encodings and execution timing can vary with the provider and runtime.

See the [captured Java 25 container output](../../docs/outputs/ch04-digital-signatures.md). The length comparison is a useful prompt to discuss protocol, database-column, certificate, and network-size assumptions.

## What can go wrong

- **`NoSuchAlgorithmException` for SLH-DSA.** The JDK's built-in providers do not supply it in this Java 25 setup. Confirm that the Bouncy Castle dependency is present and the code requests the `BC` provider.
- **A signature verifies after the message changes.** Treat that as a failed lab. Verification must use the same exact bytes that were signed.
- **A verified signature is mistaken for identity.** The public key must be trusted and bound to the intended merchant outside this operation.
- **A signature is mistaken for encryption.** Signing does not hide the payout contents. Use an encryption flow when confidentiality is also required.
- **Signature lengths are assumed to be tiny.** The measured SLH-DSA signature is much larger than the ML-DSA signature; interfaces and storage need room for that choice.
- **Provider availability is treated as a JDK guarantee.** The algorithms available from `getInstance` depend on the JDK release and installed providers.

## Check your understanding

1. What data does the signature verify: parsed business fields or the exact encoded bytes?
2. What does a valid signature prove, and what does the application still need to establish?
3. Why can a signature be verified by someone who does not know the private key?
4. Why does the lab use the JDK provider for ML-DSA and Bouncy Castle for SLH-DSA?
5. What engineering cost might a 35-kilobyte signature create compared with a 3-kilobyte signature?

## Further reading

- [NIST FIPS 204: ML-DSA](https://csrc.nist.gov/pubs/fips/204/final)
- [NIST FIPS 205: SLH-DSA](https://csrc.nist.gov/pubs/fips/205/final)
- [Java 25 security provider documentation](https://docs.oracle.com/en/java/javase/25/security/oracle-providers.html)
- [Java 25 standard algorithm names](https://docs.oracle.com/en/java/javase/25/docs/specs/security/standard-names.html)
- [Bouncy Castle Java 1.87 release](https://www.bouncycastle.org/resources/new-release-bouncy-castle-java-1-87/)
- [Bouncy Castle Java 1.87 provider API for SLH-DSA parameters](https://downloads.bouncycastle.org/java/docs/bcprov-jdk18on-javadoc/org/bouncycastle/jcajce/spec/SLHDSAParameterSpec.html)

## Scope boundary

This chapter demonstrates standalone signatures and a provider comparison. It does not define canonical serialization, certificates, trust stores, key lifecycle, composite/hybrid signatures, timestamping, or a production code-signing format. The next chapters build on these primitives when trust, hybrid migration, APIs, and deployment become part of the lesson.
