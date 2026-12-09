# Repository maintainer notes

This file is for people maintaining the code and publishing chapter snapshots. The root README is the reader's start-here guide.

## Local development

- Use JDK 25 for host-side builds. Maven itself is provided by the checked-in Maven Wrapper (`./mvnw`, or `mvnw.cmd` on Windows).
- Run `./mvnw spotless:apply` before committing Java changes and `./mvnw clean verify` to check formatting and build the project.
- For container changes, run `docker compose up --build -d`, check `/actuator/health` and `/api/v1/status`, then stop the stack with `docker compose down`.
- The Dockerfile and GitHub Actions workflow use the same wrapper as local development.

## Dependencies and security

- Dependabot is configured in `.github/dependabot.yml` to open weekly update pull requests for Maven dependencies, Docker base images, and GitHub Actions.
- Enable **Dependency graph**, **Dependabot alerts**, and **Dependabot security updates** in the GitHub repository's **Settings → Code security and analysis**. The YAML config schedules version-update PRs; the repository setting enables vulnerability alerts and security-fix PRs.
- Review update PRs and vulnerability alerts. Run CI and inspect dependency changes before merging; do not merge updates blindly.
- The POM pins Tomcat 11.0.29 until the Spring Boot dependency BOM includes an equivalent or newer security-fixed version. Recheck that override when updating Spring Boot.
- Follow [SECURITY.md](../SECURITY.md) for reporting vulnerabilities. This is an educational project and must not handle real financial or personal data.

## Branches and chapter snapshots

See [the Git workflow](git-workflow.md) for branch, tag, remote, and release conventions. Keep published tags immutable; publish a new patch tag if a tagged chapter needs a correction.

## Pull requests

Follow [CONTRIBUTING.md](../CONTRIBUTING.md). Keep changes focused, run the wrapper build, and include sanitized command output when it helps a reader reproduce a lab.
