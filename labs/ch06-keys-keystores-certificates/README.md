# Chapter 6 — Keys, Keystores, and Certificates

**Code snapshot:** `ch06-keys-keystores-certificates` (tag after the chapter is complete)

**Lab command:** `docker compose run --build --rm ch06`

## Chapter goal

Chapter 4 showed that an ML-DSA key can sign a payout instruction. This chapter makes the key durable, associates the merchant public key with an X.509 certificate, and makes trust an explicit input to verification.

By the end, readers can:

- explain the difference between a private key, its certificate, and a trust anchor;
- create a PKCS12 key store with Java 25 `keytool`;
- issue a merchant certificate from a short-lived local ML-DSA certificate authority;
- load the private key and certificate chain using Java's `KeyStore` API;
- validate an X.509 path against an explicitly trusted CA; and
- recognize that a valid signature does not establish who owns the signing key unless the key is trusted.

## Big idea: a certificate is a claim, trust comes from policy

A certificate binds a public key to names and other constraints, and its issuer signs that claim. Parsing a certificate or checking its signature alone does not make it trustworthy. An application must validate the path to a trust anchor it accepts, check relevant validity and usage constraints, and apply its own identity policy.

The lab uses a private, temporary CA and a synthetic merchant. The CA certificate is passed directly as a trust anchor so the example stays small. A real PKI commonly has intermediates, certificate distribution and revocation, name and purpose checks, managed CA keys, and operational controls. Those are beyond this first-edition lab.

## Coverage map

| Covered here | Deferred |
| --- | --- |
| PKCS12 key store and private-key retrieval | HSMs, cloud KMS, hardware-backed keys, and key ceremonies |
| ML-DSA CA and merchant certificate creation with `keytool` | Production CA operations, enrollment, renewal, and revocation |
| X.509 parsing, issuer signature, and PKIX path validation | Full multi-intermediate PKI and application identity policy |
| Explicit trust-anchor success and missing-trust failure | Browser/WebPKI policy, CT, OCSP, and TLS deployment |
| Merchant signing and modified-payout rejection | Key rotation, backup, access control, and audit integration |

## In the wild

The format and algorithm support are moving at different speeds. [RFC 9881](https://www.rfc-editor.org/rfc/rfc9881.html) specifies ML-DSA identifiers for X.509 certificates and certificate revocation lists. That makes ML-DSA certificates a standards-defined option; it does not mean every public CA, browser, TLS stack, or Java provider accepts them today. Google's published PQC roadmap describes work to transition its certificate authorities to issue ML-DSA certificates, illustrating a concrete direction for internal and external PKI. Check current CA, client, and provider support before treating that roadmap as an available service.

Java 25 documents `PKCS12` as a required `KeyStore` type and includes `keytool` for creating key pairs, certificate requests, and certificate imports. In this lab the JDK creates the temporary credentials; application code loads and validates them using standard Java APIs.

**Checked 2026-12-12.** ML-DSA certificates are **Works today** for this controlled Java 25 lab using `keytool` and the JDK. Interoperable public TLS issuance and broad client trust remain ecosystem-dependent; this lab makes no universal support claim.

## SettleSafe story

SettleSafe needs to verify that a signed payout authorization came from the merchant key associated with a trusted merchant certificate. The lab creates a local CA, has it issue a merchant certificate, and stores the merchant private key plus certificate chain in `merchant.p12`. Java loads that entry, validates the merchant path using the CA supplied as a trust anchor, and verifies an ML-DSA signature over synthetic payout fields.

The CA private key and merchant key exist only in the container's temporary `/tmp` directory. The script deletes that directory when it exits. The password `changeit` is a public demo value; never use it for a real keystore.

## Hands-on lab

From the repository root, run:

```sh
docker compose run --build --rm ch06
```

The Chapter 6 image uses the Java 25 JDK because the lab invokes `keytool`. It has no network, runs as an unprivileged user, drops capabilities, and keeps generated private material in a disposable temporary directory.

The script runs these operations in order:

1. Create an ML-DSA-65 local CA key pair and self-signed CA certificate.
2. Create a separate ML-DSA-65 merchant key pair and certificate request.
3. Sign the merchant request with the local CA and install the issued certificate and CA certificate into a PKCS12 store.
4. Load the merchant private key and chain in Java, check validity and the CA signature, and validate the path using the CA as the explicit trust anchor.
5. Show that validation with no trust anchor is rejected, verify an ML-DSA signature over the payout, and show that a changed payout does not verify.

Expected result fields include `"keystore":"PKCS12"`, `"privateKeyAlgorithm":"ML-DSA"`, `"certificateChainLength":2`, `"merchantChainValid":true`, `"missingTrustRejected":true`, `"merchantSignatureValid":true`, and `"changedPayoutRejected":true`.

The temporary key store is not persisted or mounted into the host. If you want to inspect the generated certificate yourself, temporarily add `keytool -list -v -keystore merchant.p12 -storetype PKCS12 -storepass changeit` inside `run.sh` before its cleanup trap runs. Do not commit generated keys or certificates.

See the [captured Java 25 container output](../../docs/outputs/ch06-keys-keystores-certificates.md). The key material is regenerated for every run, so certificate fingerprints and generated signatures are intentionally not part of the output.

## What can go wrong

- **The certificate parses, so the reader assumes it is trusted.** Parsing only establishes that its encoding is understood. Validate the path against a trust anchor chosen by policy.
- **There is no trust anchor.** PKIX validation cannot establish a path without an accepted anchor. The demo reports `missingTrustRejected: true`.
- **The merchant certificate is issued by a different CA.** Issuer names can look plausible while the signature/path is invalid. Keep trust material explicit and validate cryptographically.
- **The private key is stored in a keystore but the password is weak.** PKCS12 is a storage format, not a key-management program. Use a real secret-handling and access-control design outside this disposable demo.
- **The private key is copied into logs or source control.** The script uses an ephemeral container directory and prints only booleans and metadata. Never print or commit private key material.
- **The signature verifies but the payout changed.** Verification must use the exact canonical bytes the signer intended. The demo mutates one byte and expects rejection; it does not define a production serialization format.
- **A reader expects every Java 25 distribution or client to support ML-DSA certificates.** JDK algorithm support, certificate profile compatibility, TLS support, and ecosystem trust are separate checks. Re-test the exact runtime and peers.

## Confidence check

1. What does the merchant certificate prove, and what does it not prove by itself?
2. Why is the CA passed as a trust anchor instead of trusting any certificate that parses?
3. What does the PKCS12 file contain, and why must its password be protected?
4. Why does a successful ML-DSA signature check not replace certificate path validation?
5. Which production lifecycle concerns did this lab intentionally leave out?

## Go deeper in a later edition

Explore intermediate CA chains, path-building differences across providers, certificate profiles and name constraints, revocation, TLS client/server authentication, CA key ceremonies, HSM/KMS integration, key rotation, and public-trust interoperability. Composite ML-DSA certificates and their adoption should be revisited against the then-current standards and client support.

## References

- [RFC 9881: ML-DSA for X.509 PKI](https://www.rfc-editor.org/rfc/rfc9881.html)
- [Oracle Java 25 `keytool` documentation](https://docs.oracle.com/en/java/javase/25/docs/specs/man/keytool.html)
- [Java 25 `KeyStore` API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/security/KeyStore.html)
- [Java 25 `CertPathValidator` API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/security/cert/CertPathValidator.html)
- [Google Cloud: PQC roadmap](https://cloud.google.com/blog/products/identity-security/pqc-in-plaintext-google-clouds-post-quantum-cryptography-roadmap)
