# Chapter 2 — Standards and the Java Toolbox

**Code snapshot:** [`ch02-java-toolbox`](../../README.md#check-out-a-chapter-tag)

**Lab command:** `docker compose run --build --rm settlesafe ch02`

## Chapter goal

Post-quantum cryptography (PQC) can feel like a list of unfamiliar algorithm names. This chapter gives those names a practical shape. We will recognize the first NIST standards, distinguish key establishment from digital signatures, and use Java's security APIs to run one example of each.

By the end, a reader should be able to:

- explain what ML-KEM and ML-DSA each do, and where SLH-DSA fits;
- run the JDK's ML-KEM-768 and ML-DSA-65 implementations;
- identify the Java API objects and provider that perform the operations;
- interpret the lengths and boolean results printed by the lab; and
- explain why this short demonstration is not yet an application encryption design.

The chapter stays with core Java. SettleSafe is a plain Java command in the existing executable JAR; it does not start Spring or a web server. Later chapters can build application layers on top of these primitives once the reader has seen what the Java security APIs do.

## The standards landscape

NIST finalized three initial PQC standards in August 2024. They solve different problems, so it is useful to learn the purpose alongside the name.

| Standard | Algorithm | Role in this book |
| --- | --- | --- |
| FIPS 203 | ML-KEM | Establishes a shared secret between parties using encapsulation and decapsulation. |
| FIPS 204 | ML-DSA | Creates and verifies digital signatures. |
| FIPS 205 | SLH-DSA | A stateless hash-based signature family; introduced here, with provider and coding details deferred to the signatures chapter. |

ML-KEM is a key-encapsulation mechanism (KEM). It does not directly encrypt a payout instruction, file, or arbitrary-length message. Its job is to help two parties arrive at the same secret. An application normally feeds that secret into a key-derivation function (KDF), then uses a symmetric authenticated-encryption algorithm (AEAD) for the actual data. That complete composition is the subject of a later chapter.

ML-DSA is a digital-signature algorithm. A signer uses a private key to sign bytes; a verifier uses the corresponding public key to check the signature against those bytes. A successful check establishes that the signature matches the message and key. It does not, by itself, establish whose key it is or whether the message is authorized. Trust, identity, and application policy need their own design.

SLH-DSA is another standardized signature family, based on hash functions. Readers should know that the option exists, but this first toolbox chapter does not add a second signature provider or a second implementation path. That keeps the first runnable example focused; the later signatures chapter can compare families and provider choices with context.

## What the lab does

The `ch02` command generates temporary key pairs, exercises each operation, and prints a small JSON report. No key or shared secret is printed or saved. The message is a fixed, synthetic example used only for the signature demonstration.

### ML-KEM: arrive at the same secret

The lab generates an ML-KEM-768 key pair. Think of the public key as the input a sender needs and the private key as material retained by the recipient. The sender encapsulates to the public key, producing an encapsulation to send and a secret. The recipient decapsulates that encapsulation with the private key and obtains the corresponding secret.

```mermaid
sequenceDiagram
    participant Sender
    participant Recipient
    Recipient->>Sender: ML-KEM public key (conceptual input)
    Sender->>Sender: Encapsulate to public key
    Sender->>Recipient: Encapsulation
    Recipient->>Recipient: Decapsulate with private key
    Note over Sender,Recipient: Both sides derive the same shared secret
```

In a real protocol, the public key and encapsulation need an authenticated, well-defined exchange. This small in-process example generates both sides' material itself, so it demonstrates the API round trip rather than a network protocol or a trust decision. The report's `sharedSecretsMatch` field compares the two derived values without revealing them.

The KEM output is a keying input, not the encrypted payout. A later chapter will connect key establishment to a KDF and AEAD so the reader can see the full path from a shared secret to protected application data.

### ML-DSA: verify the exact bytes

The lab generates an ML-DSA-65 key pair, signs the synthetic message, and verifies that signature against the original bytes. It then flips one bit in a copy of the message and checks the same signature against the changed bytes. The first check should succeed; the changed-message check should fail.

This negative case is useful because it makes verification concrete: the signature is tied to the bytes that were signed. It still does not prove that the generated key belongs to a known merchant, nor does it model certificate validation, key rotation, or authorization. Those are application and trust-management topics for later chapters.

## Java's security toolbox

The code uses standard Java security entry points rather than a framework:

- `KeyPairGenerator` creates the ML-KEM and ML-DSA key pairs.
- `NamedParameterSpec` selects ML-KEM-768 and ML-DSA-65.
- `javax.crypto.KEM` performs encapsulation and decapsulation.
- `Signature` signs and verifies the message.
- `getInstance(...)` asks Java's provider system for an implementation of an algorithm.

The selected provider is included in the report. Java's provider model allows implementations to be supplied by the runtime or an added security provider. Algorithm availability and details can vary by runtime vendor and provider, which is why the lab reports the Java feature version and provider names. The project container fixes the runtime to Java 25 so readers have a repeatable starting point.

The output also includes encoded public-key lengths, encapsulation length, shared-secret length, and signature length. Encoded key lengths describe the provider's key representation; do not assume they are always identical across providers or equivalent to a raw mathematical parameter size. The boolean fields are the functional checks: `sharedSecretsMatch`, `verified`, and `tamperedMessageRejected` should all be `true`.

## Where this is being used

The standards are new, but deployment work is already underway. Google reported enabling ML-KEM by default for TLS 1.3 and QUIC in desktop Chrome in May 2024 and enabling it on Google servers. Cloudflare has described deploying hybrid ML-KEM and X25519 for TLS 1.3 traffic to its servers and internal systems. These examples concern key establishment in network connections; they do not mean all application signatures or stored data have already migrated.

As support spreads, developers are likely to assess PQC for service-to-service connections, VPNs, and long-lived signed data. Each setting has its own compatibility, identity, key-management, and rollout requirements. A primitive working in a local demo is a useful first step, not evidence that a production system is ready.

**Checked 2026-12-10.** These vendor reports describe their own products and traffic; they are examples of adoption, not a general deployment-readiness claim. See [Google's standards and progress update](https://security.googleblog.com/2024/08/post-quantum-cryptography-standards.html), [Google's ML-KEM transition note](https://security.googleblog.com/2024/09/), and [Cloudflare's deployment overview](https://blog.cloudflare.com/automatically-secure/).

## Run the lab

From the repository root, run the chapter command in the project's restricted Java 25 container:

```sh
docker compose run --build --rm settlesafe ch02
```

The command builds the existing executable JAR and runs its `ch02` mode. It does not launch a web server or publish a port. The container has no network access at runtime. The first build needs an internet connection to download the Java image and Maven dependencies.

Expected observations:

- Java feature version is 25.
- The algorithm and parameter-set names identify ML-KEM-768 and ML-DSA-65.
- `sharedSecretsMatch`, `verified`, and `tamperedMessageRejected` are all `true`.
- With the current Java 25 image, the ML-KEM encapsulation is 1088 bytes, its shared secret is 32 bytes, and the ML-DSA-65 signature is 3309 bytes.
- Provider names and encoded public-key lengths can vary with the runtime or provider.

See the [captured Java 25 output](../../docs/outputs/ch02-java-toolbox.md). The values above are orientation, not a replacement for the observed output from a reader's environment.

## What can go wrong

- **An algorithm is unavailable.** `NoSuchAlgorithmException` can mean the runtime/provider does not support the requested algorithm name. Confirm that the command is running in the repository's Java 25 container.
- **The output differs in a length or provider name.** Providers can use different encodings and names. Check the algorithm, parameter set, and functional booleans first.
- **A boolean is false.** Treat that as a failed lab, not a successful run. Inspect the operation and runtime rather than copying the output as expected.
- **The KEM is mistaken for message encryption.** It produces a shared secret; the later KDF and AEAD steps protect application data.
- **A valid signature is mistaken for identity.** Verification checks a signature against a public key. The application still has to establish that the key is trusted and what the signer is allowed to do.

## Check your understanding

1. Which party uses the ML-KEM private key, and what is sent to the other party?
2. Why is the KEM shared secret not itself the encrypted payout instruction?
3. What does the failed verification after changing one bit demonstrate?
4. What does a successful signature verification establish, and what does it leave unanswered?
5. Which NIST standards define ML-KEM, ML-DSA, and SLH-DSA?

## Further reading

- [NIST FIPS 203: ML-KEM](https://csrc.nist.gov/pubs/fips/203/final)
- [NIST FIPS 204: ML-DSA](https://csrc.nist.gov/pubs/fips/204/final)
- [NIST FIPS 205: SLH-DSA](https://csrc.nist.gov/pubs/fips/205/final)
- [Java 25 standard algorithm names](https://docs.oracle.com/en/java/javase/25/docs/specs/security/standard-names.html)

## Scope of this chapter

This chapter is an introduction and a practical checkpoint. It does not cover the mathematical constructions, production key lifecycle, certificates, provider interoperability, benchmarking, or a full encrypted message flow. Those topics build on this working vocabulary in later chapters. The examples use ephemeral keys and synthetic bytes only; SettleSafe is an educational project, not a payment system.
