# Git workflow

## Branch model

Use `main` as the trunk and keep changes small and verified:

- For this solo project, make ordinary chapter and maintenance changes directly on `main`; there is no need for a branch and pull request for each small change.
- Pull the latest `main`, make one focused change, run formatting and verification, commit, and push promptly.
- Use a short-lived branch and pull request when another person needs to review the change, when work will take longer and should stay isolated, or when multiple changes are being developed in parallel.
- Avoid long-lived development branches. Keep `main` runnable and do not force-push or rewrite commits already shared with the remote.

For direct work on `main`:

```sh
git switch main
git pull --ff-only origin main
./mvnw spotless:apply
./mvnw clean verify
git add <changed-files>
git commit -m "Describe the change"
git push origin main
```

## Chapter snapshots

The canonical environment-check snapshot is `setup-v3`. It uses Java 25, Maven, and the Maven Wrapper in a restricted container, with no framework or runtime-library dependencies. Later chapter snapshots add only the dependencies they need. After a chapter's code, notes, and verification are complete on `main`, create an annotated tag at that commit and push it. For example:

```sh
git tag -a ch02-java-toolbox -m "Chapter 2: Standards and Java toolbox"
git push origin ch02-java-toolbox
```

Readers can check out the matching code with `git switch --detach ch02-java-toolbox`. If you fix a published chapter, commit the correction on `main` and create a new tag such as `ch02-java-toolbox.1`; avoid silently rewriting a tag already shared with readers.

## Publishing a snapshot

Push the main commit first, then publish the annotated chapter tag that points to it:

```sh
git push origin main
git push origin ch03-ml-kem-envelope
```

Keep force pushes and branch deletion disabled for `main` where the Git host supports those protections. Configure CI to run on pushes and keep GitHub Actions permissions read-only unless a workflow needs more. Never add a personal access token to the repository or a remote URL.
