---
name: fineract-contributing
description: Choose an issue for Apache Fineract and prepare a pull request that passes the project's gates, covering Jira triage, keeping a fork up to date, commit messages, signed commits, the AI policy and the checks CI runs. Use when looking for something to work on in Fineract, searching Jira for a FINERACT issue, syncing a fork, writing a commit or PR title, or when the PR title, signature, API compatibility or quality check fails.
---

# Contributing to Fineract

Paths are relative to the repository root. Each rule below comes from the file named next to it;
if this skill and that source disagree, the source wins. The rules for PRs are in
`CONTRIBUTING.md`, "Change Process".

## Update a fork first

```bash
git remote get-url upstream || git remote add upstream https://github.com/apache/fineract.git
git fetch upstream develop --tags
git merge-base --is-ancestor origin/develop upstream/develop && git push origin upstream/develop:develop
```

The last line pushes only when the fork's `develop` has no commits of its own. When it prints and
pushes nothing, list them with `git log upstream/develop..origin/develop` and ask the owner of the
fork whether to move them to a branch first; never overwrite them. Start each branch from
`upstream/develop`.

## Choose an issue

Issues are in Jira, project `FINERACT`: <https://issues.apache.org/jira/projects/FINERACT>.
Reading needs no account:

```bash
curl -sG https://issues.apache.org/jira/rest/api/2/search --data-urlencode \
  'jql=project = FINERACT AND issuetype = Bug AND status = Open AND assignee is EMPTY ORDER BY updated DESC' \
  -d fields=summary,status,priority,components,updated -d maxResults=50
```

For each candidate, before you write code:

1. Check that nobody works on it. "Unassigned" does not mean free: most contributors cannot assign
   an issue to themselves, so they claim it in a comment or link a pull request there. Read all
   comments (add `comment` to `fields`), search the open pull requests for the number, and run
   `git log --oneline upstream/develop --grep=FINERACT-NNNN` for a fix that was merged while the
   issue stayed open. If someone claimed it, choose another one.
2. Reproduce it on current `develop` over HTTP (`fineract-running` skill). Many old issues are
   already fixed; say so on the issue instead.
3. Prefer a small issue with one clear wrong result. An issue that needs a new API field, a new
   configuration or a different calculation needs agreement first, on the issue or on
   dev@fineract.apache.org.

A bug you found yourself needs its own issue: the PR title check looks it up. Creating or
commenting on an issue is public and in the name of the account holder, so show them the text
and get their approval first.

## The gates

| Gate | Rule | Source |
| --- | --- | --- |
| PR title | `FINERACT-NNNN: Imperative summary`, and the issue is `Open` or `In Progress` | `.github/workflows/pr-title-check.yml` |
| Signature | Every commit is signed with a GPG key of the contributor and GitHub shows it as "Verified". An SSH signature fails this check, even when GitHub shows "Verified" for it. Check with `./scripts/verify-signed-commits.sh --base-ref upstream/develop --strict`; without `--strict` it succeeds even when a commit is unsigned | `.github/workflows/verify-commits.yml`, `.asf.yaml` |
| AI use | When an AI tool helped, a trailer `Assisted-By: TOOL-MODEL-VERSION`; the person who submits answers for every line | `CONTRIBUTING.md`, "AI Policy" |
| Quality | `./gradlew spotlessCheck checkstyleMain checkstyleTest spotbugsMain spotbugsTest rat javadoc -x buildJavaSdk`, for a changed benchmark also `checkstyleJmh` | `.github/workflows/build-quality-checks.yml` |
| API | Fails when a published type or path changes in a breaking way, also when the change corrects a wrong type. Adding a field passes | `.github/workflows/verify-api-backward-compatibility.yml` |
| Tests | Unit, Cucumber, integration tests on three databases, E2E and smoke tests | `fineract-testing` skill, `.github/workflows` |

A correction of a wrong published type therefore turns the API gate red, with no way to exempt it.
Put it in a commit of its own, and explain in the PR why no working client can depend on the old
type, as commit `6d386f5528` did.

## The pull request

1. One subject per PR, each commit complete in itself. With one commit, its first line is the PR
   title. The body says what went wrong and why.
2. Do not mix a refactoring into a fix: put it in its own commit.
3. Fill in `.github/pull_request_template.md`. Tick only what you did.
4. Run the tests of the classes you changed and the quality checks before you push. A failure
   that also happens on `upstream/develop` without your change is not yours, but name it in the
   PR.
5. The PR needs an approving review from a committer (`CONTRIBUTING.md`, "Reviews"), who merges it
   with a merge commit. Afterwards the issue is set to resolved with the
   next version as "Fix Version/s".
