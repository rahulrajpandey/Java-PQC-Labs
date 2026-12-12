# Java-PQC-Labs

Hands-on Java labs for learning post-quantum cryptography. The repository's evolving sample project is **SettleSafe**, a fictional seller-payout platform used to explore cryptographic migration.

> Educational project only. SettleSafe is not a payment system and must not be used with real financial or personal data.

## What is here

- `src/` — the Java application and its smoke test.
- `labs/` — runnable chapter instructions, including the TLS 1.3 hybrid lab in Chapter 7.
- `docs/` — maintainer notes, Git workflow, and sanitized lab outputs.
- `pom.xml` and `mvnw` — the Maven build and checked-in Maven Wrapper. Bouncy Castle is used for the Chapter 4 SLH-DSA and Chapter 5 X-Wing examples; the other examples use JDK services.
- `Dockerfile` and `compose.yaml` — restricted containers for building and running the setup check and chapter labs.

The setup checkpoint uses Java 25 and Maven to build a small executable JAR. SLF4J and Logback provide console logging throughout the project.

## Machine prerequisites

You need Git and Docker with Docker Compose v2. You do **not** need Java or Maven installed on the host.

- Git 2.23 or newer.
- Docker Desktop with Docker Compose v2 on macOS or Windows, or Docker Engine with the Compose v2 plugin on Linux. Keep Docker running.
- A 64-bit Intel/AMD or ARM64 machine, at least 2 CPU cores, 4 GB RAM available to Docker, and about 5 GB free disk space for the build and images.
- An internet connection for the first build to download the Java/Maven images and dependencies.

For an optional host build, install JDK 25. The included Maven Wrapper downloads Maven automatically.

## Where to start

Start from the tested `setup-v3` snapshot. Clone the repository and check out that tag:

```sh
git clone https://github.com/rahulrajpandey/Java-PQC-Labs.git
cd Java-PQC-Labs
git fetch --tags
git switch --detach setup-v3
```

## Quick start

Build and run the setup check in the same restricted Java 25 container used by the labs:

```sh
docker compose run --build --rm settlesafe
```

Expected output:

```json
{"application":"SettleSafe","javaFeatureVersion":25,"message":"Java and Maven setup is running","milestone":"setup-v3"}
```

The command builds the JAR, runs its smoke test during the image build, starts the application once, prints its status, and removes the container. INFO log entries go to stderr; the JSON status goes to stdout. It publishes no ports and the runtime container has no network access.

## Check out a chapter tag

After the setup works, fetch tags and switch to the exact chapter snapshot linked from the chapter notes. For example:

```sh
git fetch --tags
git switch --detach ch02-java-toolbox
docker compose run --build --rm settlesafe ch02
```

The detached checkout lets you run that chapter's exact code without changing it. Return to the development branch with `git switch main`. To experiment from a tag, create your own branch: `git switch -c my-chapter-experiment ch02-java-toolbox`.

Chapter 6 uses the Java 25 JDK image to run `keytool` and the certificate lab:

```sh
docker compose run --build --rm ch06
```

Chapter 7 adds a local HTTPS API and checks hybrid TLS negotiation:

```sh
docker compose run --build --rm ch07
```

Chapter 8 sends a versioned, ML-KEM-encrypted and ML-DSA-signed payout through Kafka over TLS:

```sh
./labs/ch08-kafka-pqc-messaging/run.sh
```

The helper runs the demo in an isolated Compose project and removes its Kafka broker, certificate container, and temporary volumes when it exits. Other chapter containers are unaffected.

Chapter 9 deploys the core-Java status API to a local Kubernetes cluster using kind:

```sh
./labs/ch09-kubernetes-deployment/run.sh up
```

In a second terminal, start the local tunnel and leave it running:

```sh
./labs/ch09-kubernetes-deployment/run.sh port-forward
```

In a third terminal, send the HTTP request through that tunnel:

```sh
curl --fail http://127.0.0.1:18080/api/v1/status
```

The helper downloads pinned `kind` and `kubectl` binaries into the ignored `.tools/` directory, verifies their published SHA-256 checksums, and keeps its kubeconfig separate from your default contexts. Stop the local cluster when finished:

```sh
./labs/ch09-kubernetes-deployment/run.sh down
```

## Optional: build on your machine

With JDK 25 installed, use the included Maven Wrapper:

```sh
./mvnw spotless:apply
./mvnw clean verify
java -jar target/settlesafe.jar
```

On Windows, use `mvnw.cmd` in PowerShell. The container build runs the same `verify` checks before packaging the JAR.

## Container security

The runtime container uses a non-root user, drops Linux capabilities, disallows privilege escalation, has a read-only root filesystem with a small temporary filesystem, and has CPU, memory, and process limits. Its network is disabled. These are useful development defaults, not a substitute for production platform hardening, image signing, vulnerability management, secret management, or a deployment threat model.

Do not put real secrets in Compose files, source control, or captured output. See [SECURITY.md](SECURITY.md).
