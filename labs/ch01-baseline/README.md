# Chapter 1 — The Quantum Threat and Your Baseline

**Purpose:** Set the motivation for a post-quantum migration and establish a known-good Java environment before changing cryptography.

**Environment checkpoint:** `setup-v3`

**Chapter status:** The setup check is runnable; the full threat and application-inventory chapter still needs to be written.

## Why developers should care

Cryptographic migration is a software lifecycle problem as much as an algorithm problem. A future cryptographically relevant quantum computer could undermine widely used public-key systems. Data captured today may also remain sensitive long enough for an attacker to store it and attempt decryption later. That makes the data's confidentiality lifetime part of the migration discussion.

This is not a reason to replace every algorithm immediately. It is a reason to find where public-key cryptography is used, understand what the protected data is worth and for how long, and track which systems and protocols can be changed safely. The later chapters will turn that inventory into concrete changes in SettleSafe.

The first standardized post-quantum algorithms give developers practical building blocks to study: ML-KEM for establishing shared secrets and ML-DSA or SLH-DSA for signatures. They do not remove the need for symmetric encryption, identity checks, key management, compatibility testing, or a careful rollout.

## SettleSafe starting point

SettleSafe is a fictional seller-payout application used only with synthetic data. At this checkpoint it is intentionally a small Java executable: there is no Spring application, HTTP API, database, or real payout flow. The project uses Maven to build and verify the JAR, Java 25 as its runtime baseline, and SLF4J with Logback for console logging.

The `setup-v3` tag is the reproducible environment checkpoint. It confirms that the project can build, run, and print a status response. It is not the complete Chapter 1 application inventory and does not yet demonstrate PQC.

## Run the setup check

Check out the setup checkpoint if you are following the book from its beginning:

```sh
git fetch --tags
git switch --detach setup-v3
```

From the repository root, build and run the check in the restricted Java 25 container:

```sh
docker compose run --build --rm settlesafe
```

Expected JSON on stdout:

```json
{"application":"SettleSafe","javaFeatureVersion":25,"message":"Java and Maven setup is running","milestone":"setup-v3"}
```

The image build runs Maven verification before packaging the JAR. The one-off container then prints its status and is removed. INFO logs go to stderr; the JSON response goes to stdout. The container publishes no ports and has no runtime network access. The first build needs an internet connection to download the base image and Maven dependencies.

See the [captured setup output](../../docs/outputs/ch01-baseline.md) for the verified result.

For the complete machine requirements, container details, and optional host build, see the repository's [quick-start README](../../README.md). For later checkpoints, follow the chapter-specific checkout instructions there.

## Begin an application cryptography inventory

Before changing code, identify cryptographic operations, algorithms, dependencies, and protocol boundaries already present. A useful inventory records the component, purpose, algorithm or protocol, key owner, data lifetime, and the team or system that can change it.

At this starting checkpoint, the application has no payout encryption, key exchange, digital signatures, TLS endpoint, or cryptographic dependency. Its runtime dependencies are for logging. Chapter 2 adds direct JDK ML-KEM and ML-DSA examples; those examples are learning exercises, not production cryptographic flows.

As the project grows, revisit the inventory rather than treating this initial observation as permanent. Search source and dependency declarations, inspect TLS termination and outbound connections, and ask where keys are generated, stored, rotated, and trusted. A source-code search alone cannot discover cryptography performed by a proxy, cloud service, database, or another team's system.

## What to take away

- The quantum risk depends on the kind of cryptography and the lifetime and value of the protected data.
- Migration starts with discovery and prioritization, not a blind algorithm replacement.
- The setup tag is a working foundation; it is not itself the whole first chapter.
- The current baseline contains no application cryptographic flow. Later chapters will add examples deliberately and update the inventory.

## Check your understanding

1. Why might data captured now still matter if a capable quantum computer arrives later?
2. What should a useful cryptography inventory record besides an algorithm name?
3. What does the `setup-v3` checkpoint prove, and what does it not prove?
4. Why can source-code searches miss important cryptographic use in a real system?

## References

- [NIST Post-Quantum Cryptography project](https://csrc.nist.gov/projects/post-quantum-cryptography)
- [NIST FIPS 203: ML-KEM](https://csrc.nist.gov/pubs/fips/203/final)
- [NIST FIPS 204: ML-DSA](https://csrc.nist.gov/pubs/fips/204/final)
- [NIST FIPS 205: SLH-DSA](https://csrc.nist.gov/pubs/fips/205/final)

The discussion here is introductory and does not predict when a cryptographically relevant quantum computer will be available. Use current, authoritative guidance when making migration decisions.
