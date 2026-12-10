# Git workflow

## Branch model

Use a simple trunk-based workflow:

- `main` is the reviewed, runnable line. Protect it on GitHub after creating the remote repository; require pull requests and passing CI, and disallow force pushes.
- Work on short-lived branches such as `feat/ch03-ml-kem`, `docs/ch02-standards`, and `fix/container-health`.
- Merge small pull requests into `main`. There is no long-lived `develop` branch to keep synchronized.

## Chapter snapshots

The canonical environment-check snapshot is `setup-v3`. It uses Java 25, Maven, and the Maven Wrapper in a restricted container, with no framework or runtime-library dependencies. Later chapter snapshots add only the dependencies they need. After a chapter's code and prose are stable on `main`, create an annotated tag. For example:

```sh
git tag -a ch02-java-toolbox -m "Chapter 2: Standards and Java toolbox"
git push origin ch02-java-toolbox
```

Readers can check out the matching code with `git switch --detach ch02-java-toolbox`. If you fix a published chapter, make the fix on `main` and create a new tag such as `ch02-java-toolbox.1`; avoid silently rewriting a tag already shared with readers.

## Publishing the setup snapshot

After pushing the branch, publish the annotated setup tag separately:

```sh
git push -u origin main
git push origin setup-v3
```

Enable branch protection for `main` and require the `build` check before merging. Keep GitHub Actions permissions read-only unless a workflow needs more. Never add a personal access token to the repository or a remote URL.
