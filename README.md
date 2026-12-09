# Java-PQC-Labs

Hands-on Java labs for learning post-quantum cryptography. This repository is the companion codebase for the planned book *Quantum-Safe Java*. Its running sample application is **SettleSafe**, a fictional seller-payout platform used to explore cryptographic migration.

> Educational project only. SettleSafe is not a payment system and must not be used with real financial or personal data.

## What is here

- `src/` — the small Spring Boot application used as the chapter-by-chapter starting point.
- `labs/` — runnable lab instructions organized by chapter.
- `docs/outputs/` — place for short, sanitized outputs captured while running labs.
- `docs/` — architecture, workflow, and publishing notes.

The first milestone is intentionally small: Java 25, current Spring Boot, Maven, a local HTTP API, and a hardened container. Kafka, PQC primitives, certificates, Kubernetes, and cloud examples will arrive as later labs.

## Machine prerequisites

The quick start runs the app in a container; you do **not** need Java or Maven installed on your machine.

- Git 2.23 or newer.
- Docker Desktop with Docker Compose v2 on macOS or Windows, or Docker Engine with the Compose v2 plugin on Linux. Keep Docker running.
- A 64-bit Intel/AMD or ARM64 machine, at least 2 CPU cores, 4 GB RAM available to Docker, and about 5 GB free disk space for the build and images.
- An internet connection for the first build to download the Java/Maven images and dependencies.
- Host port `8080` available.
- `curl` for the copy/paste commands below. On Windows PowerShell, use `Invoke-RestMethod` as shown below.

Optional for running the app outside Docker: JDK 25 and Maven 3.9 or newer.

## Quick start: validate the setup tag

This gives you a known setup snapshot before you begin a chapter. Replace `<your-user>` with the GitHub account that hosts the repository.

```sh
git clone https://github.com/<your-user>/Java-PQC-Labs.git
cd Java-PQC-Labs
git fetch --tags
git switch --detach setup-v1
docker compose up --build -d
```

Check both endpoints:

```sh
curl --fail http://localhost:8080/actuator/health
curl --fail http://localhost:8080/api/v1/status
```

Expected health response: `{"status":"UP"}`. The status response should identify the SettleSafe `ch01-baseline` milestone. In Windows PowerShell, use:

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

## Format and build with Maven

If you have JDK 25 and Maven 3.9+, Spotless keeps Java formatting consistent. Apply formatting before committing, then `verify` checks it:

```sh
mvn spotless:apply
mvn clean verify
```

The container build also runs Maven `verify`, so it checks formatting before packaging the runnable image. Spring Boot manages the dependency versions; the POM currently overrides only Tomcat to use the security-fixed 11.0.29 patch until a newer Spring Boot BOM includes it.

## Branching and releases

See [the Git workflow](docs/git-workflow.md). Use `main` as the stable branch and short-lived branches such as `feat/ch03-ml-kem` or `docs/ch01-baseline`. The `setup-v1` tag is the environment-check milestone; tag chapter snapshots (for example, `ch01-baseline`) once their code is reader-ready.

## Security posture of the local container

The application container runs as a non-root user, drops Linux capabilities, disallows privilege escalation, uses a read-only root filesystem with a small temporary filesystem, applies CPU/memory/process limits, and is published only on the host loopback address. These are useful development defaults, not a substitute for production platform hardening, image signing, vulnerability management, secret management, or a deployment threat model.

Do not put real secrets in Compose files, source control, or captured output. See [SECURITY.md](SECURITY.md).

Weekly Dependabot update pull requests are configured for Maven dependencies, Docker base images, and GitHub Actions. Review each update and let the build checks run before merging; also review vulnerability alerts in the repository's Security tab.
