# Chapter 3 — Protect a Payout with ML-KEM

**Code snapshot:** `ch03-ml-kem-envelope` (tag after the chapter pull request is merged)

**Lab command:** `docker compose run --build --rm settlesafe ch03`

## Chapter goal

Chapter 2 showed that ML-KEM can establish a shared secret. This chapter turns that primitive into a useful application flow: a sender protects a synthetic payout instruction for a recipient, and the recipient recovers it. Readers will see why a KEM is only one part of data protection and how a key-derivation function (KDF) and authenticated encryption fit around it.

By the end, readers should be able to:

- trace a payout envelope from sender to recipient;
- explain what ML-KEM, HKDF, and AES-GCM each contribute;
- inspect the public envelope fields without revealing the secret or plaintext;
- verify that the intended recipient recovers the original synthetic payload; and
- observe that changing ciphertext causes authenticated decryption to fail.

This is a focused core-Java lab. It does not add Spring, a database, a network service, a third-party provider, or real payment data.

## The SettleSafe story

Imagine that a payout service must prepare an instruction so that only the receiving service can read it. The sender has the recipient's ML-KEM public key. The recipient keeps the corresponding private key. The sender should not encrypt the whole instruction with a public-key algorithm; instead, the two sides establish keying material, derive a symmetric key, then protect the instruction with an authenticated-encryption algorithm.

The lab uses a fictional instruction such as:

```json
{"payoutId":"payout-2048","merchantId":"merchant-042","amount":"125.50","currency":"USD","destination":"acct-demo-7890"}
```

These values are synthetic. The example does not connect to a bank, move money, persist keys, or prove that the recipient public key belongs to the intended service.

## One message, three cryptographic jobs

1. **ML-KEM-768 establishes secret material.** The sender encapsulates to the recipient's public key. The output is a shared secret and an encapsulation. The encapsulation can travel with the message; the shared secret stays in memory.
2. **HKDF-SHA-256 derives the AES key.** The sender and recipient independently derive the same 256-bit AES key from the shared secret, a fresh salt, and a context string that identifies this use. The salt and context are not secrets. The context keeps this derived key tied to this SettleSafe envelope use.
3. **AES-256-GCM encrypts and authenticates the instruction.** A fresh 96-bit nonce and a 128-bit authentication tag are used. The envelope's version and algorithm identifiers are also supplied as additional authenticated data (AAD). If ciphertext or authenticated header data changes, decryption must fail.

```mermaid
sequenceDiagram
    participant Sender
    participant Recipient
    Recipient->>Sender: ML-KEM public key (already trusted)
    Sender->>Sender: Encapsulate; derive AES key with HKDF
    Sender->>Sender: AES-GCM encrypt payout JSON
    Sender->>Recipient: Version, algorithm, encapsulation, salt, nonce, ciphertext + tag
    Recipient->>Recipient: Decapsulate; derive same AES key
    Recipient->>Recipient: AES-GCM authenticate and decrypt
    Note over Sender,Recipient: The shared secret, AES key, and plaintext are not sent in the envelope
```

The `PayoutEnvelope` object groups the data that a real transport would carry: envelope version, KEM name and parameter set, encapsulation, HKDF salt, GCM nonce, and ciphertext with its tag. The example passes this object directly between methods so the chapter can focus on the cryptographic flow. Defining a durable wire format, parser, key identifiers, replay policy, and key rotation is outside this lab and belongs in later system-design work.

## Why the example uses all three

ML-KEM does not encrypt arbitrary-length application data. AES-GCM is designed to encrypt that payload efficiently and report whether it was modified. HKDF maps the KEM output to a key for this specific purpose and context. Each layer has one job, which makes the flow easier to review and evolve.

The envelope is not an authenticated identity protocol. Anyone who substitutes an untrusted public key could cause a sender to create an envelope for the wrong recipient. In a real system, the application needs an authenticated way to obtain and validate recipient keys. AEAD authenticates the ciphertext under the derived key; it does not certify who owns the public key.

The lab also attempts to open the envelope with a different recipient's private key. ML-KEM decapsulation is designed to produce secret-looking output even when the input does not match; the wrong key therefore derives a different AES key, and AES-GCM rejects the message when its tag does not verify. The result demonstrates why a KEM's decapsulation output should not be treated as a success signal by itself.

## What the code uses

- `KeyPairGenerator` and `NamedParameterSpec.ML_KEM_768` for the recipient's demo key pair.
- `javax.crypto.KEM` to create the encapsulation and recover the shared secret.
- `javax.crypto.KDF` with `HKDF-SHA256` and `HKDFParameterSpec` to derive an AES key.
- `Cipher.getInstance("AES/GCM/NoPadding")` and `GCMParameterSpec` for authenticated encryption.
- A fresh random HKDF salt and GCM nonce for each envelope.
- Fixed algorithm and context values in the demo to keep the example readable; the envelope explicitly carries the version and KEM parameter set.

The application JAR dispatches the command to a plain Java class. It reuses the Maven, Java 25, logging, and restricted-container setup from the earlier chapters. Java 25 includes the `KDF` and `HKDFParameterSpec` APIs used here; support in a different Java release or provider should be checked rather than assumed.

## Where developers see this pattern

The production example most readers encounter first is TLS. Modern TLS uses public-key key establishment to derive traffic secrets, then symmetric authenticated encryption to protect application records. Google reported that Chrome enabled hybrid post-quantum key exchange for TLS 1.3 and QUIC on desktop, and later described its transition from the pre-standard Kyber draft to standardized ML-KEM. Cloudflare has reported hybrid ML-KEM and X25519 key agreement for TLS traffic to its servers and internal systems.

Those deployments use protocol-defined TLS handshakes and traffic-key schedules; this chapter's local envelope is not TLS or HPKE. It teaches the same separation of responsibilities in a small inspectable example. Potential future application areas include protecting queued payout records, exported archives, or service-to-service messages where message-level encryption is needed in addition to transport protection. Each case still needs trusted key distribution, recipient lifecycle, replay handling, and a versioned interoperable format.

**Checked 2026-12-11.** Vendor examples describe their own deployments. See [Google's Chrome hybrid key-exchange update](https://security.googleblog.com/2024/09/a-new-path-for-kyber-on-web.html), [Cloudflare's ML-KEM deployment overview](https://blog.cloudflare.com/automatically-secure/), and [Cloudflare's recent origin key-exchange deployment notes](https://blog.cloudflare.com/automatic-key-exchange-for-origins/).

## Run the lab

From the repository root:

```sh
docker compose run --build --rm settlesafe ch03
```

The container builds and verifies the Java 25 JAR, then runs the chapter command with no published port and no runtime network access. The command prints sizes and booleans, not the payout JSON, private key, shared secret, or derived AES key.

Expected observations:

- `parameterSet` is `ML-KEM-768` and `kdf` is `HKDF-SHA256`.
- `aead` is `AES/GCM/NoPadding`.
- `encapsulationBytes` is 1088; `hkdfSaltBytes` is 32; `gcmNonceBytes` is 12.
- `ciphertextBytesIncludingTag` is 16 bytes longer than the plaintext because the GCM tag is included.
- With the 120-byte sample instruction, the envelope's binary fields total 1268 bytes, or 1148 bytes beyond the plaintext. This excludes field framing, algorithm labels, and any Base64 expansion used by a text transport.
- `payoutRoundTripMatches`, `wrongRecipientRejected`, and `tamperedCiphertextRejected` are all `true`.

See the [captured Java 25 container output](../../docs/outputs/ch03-ml-kem-envelope.md). Provider names and encoding details can vary by runtime.

## What can go wrong

- **The KEM is mistaken for bulk encryption.** It establishes secret material; HKDF and AES-GCM protect the message.
- **Tampered ciphertext decrypts.** Treat that as a failed lab; successful authenticated decryption must verify the GCM tag.
- **A nonce is reused with the same AES key.** GCM requires nonce uniqueness for each key. This demo derives a fresh key for each envelope and generates a fresh nonce; a production design must define and enforce nonce rules across its full key lifetime.
- **The recipient key is trusted because decryption works.** A valid envelope proves only that the matching private key can open it. It does not establish the identity or authorization of the key owner.
- **The example is treated as a production protocol.** There is no durable serialization, key discovery, identity binding, replay defense, persistence, or operational key management.

## Check your understanding

1. Which envelope fields may be sent openly, and which values must remain secret?
2. Why derive a key with HKDF instead of passing the KEM secret directly to AES-GCM?
3. What does the GCM tag tell the recipient when decryption succeeds?
4. Why does this example still need a trusted way to obtain the recipient public key?
5. What additional engineering is needed before this could be a durable interoperable message format?

## Further reading

- [Java 25 `KEM` API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/javax/crypto/KEM.html)
- [Java 25 `KDF` API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/javax/crypto/KDF.html)
- [Java 25 `HKDFParameterSpec` API](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/javax/crypto/spec/HKDFParameterSpec.html)
- [NIST SP 800-56C Rev. 2: Key derivation for key-establishment schemes](https://csrc.nist.gov/pubs/sp/800/56/c/r2/final)
- [NIST SP 800-38D: GCM and GMAC](https://csrc.nist.gov/pubs/sp/800/38/d/final)
- [RFC 5869: HKDF](https://www.rfc-editor.org/rfc/rfc5869)

## Scope boundary

This chapter creates a single-recipient ML-KEM envelope and demonstrates integrity failure. It does not introduce hybrid classical/PQ key exchange, signatures, certificates, storage, APIs, cloud KMS, or production message formats. Chapter 5 covers hybrid migration and crypto-agility; subsequent chapters address trust, TLS, and deployment boundaries.
