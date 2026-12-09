# Git workflow

## Branch model

Use a simple trunk-based workflow:

- `main` is the reviewed, runnable line. Protect it on GitHub after creating the remote repository; require pull requests and passing CI, and disallow force pushes.
- Work on short-lived branches such as `feat/ch03-ml-kem`, `docs/ch02-standards`, and `fix/container-health`.
- Merge small pull requests into `main`. There is no long-lived `develop` branch to keep synchronized.

## Chapter snapshots

The initial environment-check snapshot is tagged `setup-v1`. After a chapter's code and prose are stable on `main`, create an annotated tag. For example:

```sh
git tag -a ch01-baseline -m "Chapter 1: SettleSafe baseline"
git push origin ch01-baseline
```

Readers can check out the matching code with `git switch --detach ch01-baseline`. If you fix a published chapter, make the fix on `main` and create a new tag such as `ch01-baseline.1`; avoid silently rewriting a tag already shared with readers.

## Initial GitHub setup

Create an empty GitHub repository named `Java-PQC-Labs` (do not add a README, license, or `.gitignore`, since this local repository already has them). Then connect it and publish the setup tag:

```sh
git remote add origin https://github.com/<your-user>/Java-PQC-Labs.git
git push -u origin main
git push origin setup-v1
```

Enable branch protection for `main` and require the `build` check before merging. Keep GitHub Actions permissions read-only unless a workflow needs more. Never add a personal access token to the repository or a remote URL.
