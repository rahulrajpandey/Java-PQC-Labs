# Repository maintainer notes

This file is for people maintaining the code and publishing chapter snapshots. The root README is the reader's start-here guide.

## Local development

- Use JDK 25 for host-side builds. Maven itself is provided by the checked-in Maven Wrapper (`./mvnw`, or `mvnw.cmd` on Windows).
- Run `./mvnw spotless:apply` before committing Java changes and `./mvnw clean verify` to check formatting and build the project.
- For container changes, run `docker compose run --build --rm settlesafe` and confirm the setup JSON reports Java 25 and `setup-v3`.
- The Dockerfile and GitHub Actions workflow use the same wrapper as local development.

## Dependencies and security

- Dependabot is configured in `.github/dependabot.yml` to open weekly update pull requests for Maven dependencies, Docker base images, and GitHub Actions.
- Enable **Dependency graph**, **Dependabot alerts**, and **Dependabot security updates** in the GitHub repository's **Settings → Code security and analysis**. The YAML config schedules version-update PRs; the repository setting enables vulnerability alerts and security-fix PRs.
- Review update PRs and vulnerability alerts. Run CI and inspect dependency changes before merging; do not merge updates blindly.
- Keep the setup project free of runtime framework dependencies. Add a framework only in the chapter that first teaches and uses it, and document why it is needed.
- Application code uses the SLF4J API with Logback as the current backend. When Spring Boot is introduced, let its dependency management align the logging versions and retain the SLF4J calls in application code.
- Follow [SECURITY.md](../SECURITY.md) for reporting vulnerabilities. This is an educational project and must not handle real financial or personal data.

## Branches and chapter snapshots

See [the Git workflow](git-workflow.md) for branch, tag, remote, and release conventions. Keep published tags immutable; publish a new patch tag if a tagged chapter needs a correction.

## Pull requests

Follow [CONTRIBUTING.md](../CONTRIBUTING.md). Keep changes focused, run the wrapper build, and include sanitized command output when it helps a reader reproduce a lab.
