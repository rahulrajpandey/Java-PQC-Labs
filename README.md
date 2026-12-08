# Java-PQC-Labs

Hands-on Java labs for learning post-quantum cryptography. This repository is the companion codebase for the planned book *Quantum-Safe Java*. Its running sample application is **SettleSafe**, a fictional seller-payout platform used to explore cryptographic migration.

> Educational project only. SettleSafe is not a payment system and must not be used with real financial or personal data.

## What is here

- `src/` — the small Spring Boot application used as the chapter-by-chapter starting point.
- `labs/` — runnable lab instructions organized by chapter.
- `docs/outputs/` — place for short, sanitized outputs captured while running labs.
- `docs/` — architecture, workflow, and publishing notes.

The first milestone is intentionally small: Java 25, Maven, a local HTTP API, and a hardened container. Kafka, PQC primitives, certificates, Kubernetes, and cloud examples will arrive as later labs.

## Run locally with containers

Requirements: Docker Desktop or Docker Engine with Compose v2.

```sh
docker compose up --build
```

In another terminal:

```sh
curl http://localhost:8080/api/v1/status
curl http://localhost:8080/actuator/health
```

Stop with `Ctrl+C`, or run `docker compose down` in a second terminal. The API is published only on `127.0.0.1` on the host. The app uses a bridge network so the host can reach that published port; containers on this network can make outbound connections. Later labs can put databases and other backend services on a separate internal-only network.

## Build with Maven

Requirements: JDK 25 and Maven 3.9+.

```sh
mvn clean verify
mvn spring-boot:run
```

## Branching and releases

See [the Git workflow](docs/git-workflow.md). Use `main` as the stable branch and short-lived branches such as `feat/ch03-ml-kem` or `docs/ch01-baseline`. Tag chapter milestones (for example, `ch01-baseline`) so readers can check out the exact code associated with a post or book section.

## Security posture of the local container

The application container runs as a non-root user, drops Linux capabilities, disallows privilege escalation, uses a read-only root filesystem with a small temporary filesystem, applies CPU/memory/process limits, and is published only on the host loopback address. These are useful development defaults, not a substitute for production platform hardening, image signing, vulnerability management, secret management, or a deployment threat model.

Do not put real secrets in Compose files, source control, or captured output. See [SECURITY.md](SECURITY.md).
