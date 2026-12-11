# Git workflow

## Branch model

Use a reviewed pull-request workflow:

- `main` is the reviewed, runnable line. Do not develop directly on `main`.
- Create one short-lived branch per chapter from the latest `origin/main`, using a name such as `chapter/ch03-ml-kem-aead`.
- Keep the chapter's code, tests, notes, and captured outputs together on that branch. Run formatting and verification before pushing it.
- Push the branch and open a pull request. Review and merge the pull request before continuing from updated `main`.
- Protect `main` on GitHub; require pull requests and passing CI, and disallow force pushes. There is no long-lived `develop` branch to keep synchronized.

Start a chapter branch with:

```sh
git switch main
git pull --ff-only origin main
git switch -c chapter/ch03-ml-kem-aead
```

After the branch is ready and committed, push it and open a pull request:

```sh
git push -u origin chapter/ch03-ml-kem-aead
gh pr create --base main --head chapter/ch03-ml-kem-aead
```

## Chapter snapshots

The canonical environment-check snapshot is `setup-v3`. It uses Java 25, Maven, and the Maven Wrapper in a restricted container, with no framework or runtime-library dependencies. Later chapter snapshots add only the dependencies they need. After a chapter pull request has been reviewed and merged, create an annotated tag on the resulting `main` commit. For example:

```sh
git tag -a ch02-java-toolbox -m "Chapter 2: Standards and Java toolbox"
git push origin ch02-java-toolbox
```

Readers can check out the matching code with `git switch --detach ch02-java-toolbox`. If you fix a published chapter, create a new fix branch and pull request, then create a new tag such as `ch02-java-toolbox.1` after merge; avoid silently rewriting a tag already shared with readers.

## Publishing the setup snapshot

After pushing the branch, publish the annotated setup tag separately:

```sh
git push -u origin main
git push origin setup-v3
```

Enable branch protection for `main` and require the `build` check before merging. Keep GitHub Actions permissions read-only unless a workflow needs more. Never add a personal access token to the repository or a remote URL.
