# Contributing

1. Start from an updated `main` branch.
2. Create a short-lived branch named `feat/chNN-short-name`, `docs/chNN-short-name`, or `fix/short-name`.
3. Keep each change focused and use a clear imperative commit message (for example, `Add baseline status endpoint`).
4. Run `./mvnw clean verify` and, when the container changes, `docker compose up --build` and the documented curl commands.
5. Open a pull request to `main`; explain how to reproduce the result and include sanitized output if useful.
6. Merge after review and tag stable chapter snapshots from `main`.

Do not commit secrets, private keys, personal information, or machine-specific build output.

For branch and chapter-tag conventions, review [the maintainer notes](docs/maintainer-notes.md) and [Git workflow](docs/git-workflow.md).
