# Java-PQC-Labs

Hands-on Java labs for learning post-quantum cryptography. This repository is the companion codebase for the planned book *Quantum-Safe Java*. Its running sample application is **SettleSafe**, a fictional seller-payout platform used to explore cryptographic migration.

> Educational project only. SettleSafe is not a payment system and must not be used with real financial or personal data.

## What is here

- `src/` — the small Spring Boot application used as the chapter-by-chapter starting point.
- `labs/` — runnable lab instructions organized by chapter.
- `docs/outputs/` — place for short, sanitized outputs captured while running labs.
- `docs/` — architecture notes and sanitized lab outputs.

The first milestone is intentionally small: Java 25, current Spring Boot, Maven, a local HTTP API, and a hardened container. Kafka, PQC primitives, certificates, Kubernetes, and cloud examples will arrive as later labs.

## Machine prerequisites

The quick start runs the app in a container; you do **not** need Java or Maven installed on your machine.

- Git 2.23 or newer.
- Docker Desktop with Docker Compose v2 on macOS or Windows, or Docker Engine with the Compose v2 plugin on Linux. Keep Docker running.
- A 64-bit Intel/AMD or ARM64 machine, at least 2 CPU cores, 4 GB RAM available to Docker, and about 5 GB free disk space for the build and images.
- An internet connection for the first build to download the Java/Maven images and dependencies.
- Host port `8080` available.
- `curl` for the copy/paste commands below. On Windows PowerShell, use `Invoke-RestMethod` as shown below.

For the quick start, install only Git and Docker with Docker Compose v2, and have internet access. You do **not** need Java or Maven on the host. For the optional host build, install JDK 25; the included Maven Wrapper downloads Maven automatically.

## Where to start

Start from the tested `setup-v2.1` snapshot. Clone the repository and check out that tag:

```sh
git clone https://github.com/rahulrajpandey/Java-PQC-Labs.git
cd Java-PQC-Labs
git fetch --tags
git switch --detach setup-v2.1
```

## Quick start

Build and start the application:

```sh
docker compose up --build -d
```

Check the status endpoint:

```sh
curl --fail http://localhost:8080/api/v1/status
```

Expected response:

```json
{"application":"SettleSafe","message":"Educational baseline is running","milestone":"ch01-baseline"}
```

Check the health endpoint:

```sh
curl --fail http://localhost:8080/actuator/health
```

Expected response:

```json
{"groups":["liveness","readiness"],"status":"UP"}
```

In Windows PowerShell, use:

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8080/api/v1/status
```

Stop the container when done:

```sh
docker compose down
```

`docker compose build` only builds the image. `docker compose up --build` builds **and starts** the app. The API port is published only on `127.0.0.1` on the host. Its bridge network allows host access to that published port and also allows outbound connections from the container; later labs can put backend services on a separate internal-only network.

## Check out a chapter tag

After the setup works, fetch tags and switch to the exact chapter snapshot you want to follow. Replace the example tag with the one linked from that chapter (for example, `ch01-baseline` once it is published):

```sh
git fetch --tags
git switch --detach ch01-baseline
docker compose up --build
```

The detached checkout lets you run the chapter's exact code without changing it. Press `Ctrl+C` to stop the app, then return to the latest development branch with `git switch main`. To experiment from a tag, create your own branch: `git switch -c my-chapter-experiment ch01-baseline`.

## Optional: build on your machine

If you have JDK 25, use the included Maven Wrapper. It downloads the pinned Maven version on first run, so a separate Maven installation is not needed:

```sh
./mvnw spotless:apply
./mvnw clean verify
```

The container build runs the same `verify` checks before packaging the runnable image. On Windows, use `.\mvnw.cmd` in PowerShell.

## Security posture of the local container

The application container runs as a non-root user, drops Linux capabilities, disallows privilege escalation, uses a read-only root filesystem with a small temporary filesystem, applies CPU/memory/process limits, and is published only on the host loopback address. These are useful development defaults, not a substitute for production platform hardening, image signing, vulnerability management, secret management, or a deployment threat model.

Do not put real secrets in Compose files, source control, or captured output. See [SECURITY.md](SECURITY.md).
