---
name: update-template
description: Adopt a new release of agile-project-template directly on main, without a backlog item - fetch the release named by backlog template-check, copy the project-agnostic files, run the migrations of major releases in between, check the backlog and commit, pushing only after the user confirms. Run only on explicit user request.
disable-model-invocation: true
---

# Update the template

Rules: `docs/process/release.md` §2; read it first. `backlog` is `python3 .agents/tools/backlog.py`. Run only because the user explicitly asked. The user's arguments may name the target release (`vX.Y.Z`); otherwise use the latest one.

This is not a backlog item: do not add an item, create a branch or merge. Everything is one commit on `main`.

## 1. Checks

1. The current branch is `main` and the working tree is clean. If not, stop and ask the user to resolve it; do not switch branches, stash or discard changes automatically. If `main` has an upstream, run `git pull --ff-only`; stop if it fails.
2. If `AGENTS.md` still shows "Template not initialized", stop: run `kickoff` first.
3. `backlog template-check --format json`: read `current`, `latest`, `level` and `template`. If the `Process version` or the `Template` line is missing, ask the user for the template repository and the version the project is on. If the state is `current` and the user named no other release, report it and stop. The target is the user's release or `latest`; it must be newer than `current`.
4. Report the items `In Progress` or `Blocked` (`backlog list --status "In Progress"`, `backlog list --status Blocked`) and the unmerged item branches (`git branch -a --no-merged main`): they keep the previous process until they take `main` in. With parallel work, stop if workers are running and ask the user to wait for them or confirm.

## 2. Fetch the release

Clone the template into a temporary directory outside the repository (`<tmp>` below), with its tags:

```bash
git clone --quiet --filter=blob:none <template> <tmp>
git -C <tmp> tag --list 'v*'
```

Read what changed between `v<current>` and the target:

- the release notes of every release in between (`gh release view vX.Y.Z --repo <owner>/<name>` when the template is on GitHub and `gh` is available; otherwise the annotated tags and `git -C <tmp> log --oneline v<current>..v<target>`);
- for a major step, `Updating the process in existing projects` in `README.md` of the target (`git -C <tmp> show v<target>:README.md`).

Summarize to the user the changes, the level and the migration steps, and wait for confirmation before changing files.

## 3. Copy

Check out the target in `<tmp>` (`git -C <tmp> switch --detach v<target>`) and update the project-agnostic files listed in `docs/process/release.md` §2 **of the target**:

1. Before overwriting, compare each file of the project with the same file at `v<current>` (`git -C <tmp> diff --no-index` or `git -C <tmp> show v<current>:<path>`). A file changed locally is a deviation: list it and ask the user whether to overwrite it or record the deviation in `Process overrides` of `AGENTS.md`. If the tag `v<current>` does not exist, list the differences instead.
2. Copy every file of the target in those paths. Delete the files that `git -C <tmp> diff --name-status v<current> v<target>` shows as deleted or renamed away; never delete other files of the project, such as its own skills.
3. In `docs/PROCESS.md` keep the project's `Template` line; `Process version` becomes the target.
4. Optional parts (`.pi/extensions/`, `.agents/skills/backlog-overlay/`, the `SessionStart` hook) are updated only if the project has them; if the target adds a new optional part, ask the user.
5. Merge the template rules of `.gitignore` and the `SessionStart` hook of `.claude/settings.json` into the project's files, keeping the project's own entries.
6. Keep `.claude/skills` a symlink to `../.agents/skills`.

## 4. Migrate

For each major release in between, apply its migration steps in order: run the migration commands with `--dry-run` first, show their output and run them for real only when it reports no problems. Fix by hand the mentions they list in `AGENTS.md`, `README.md` and `docs/`. Apply the optional adoptions of the notes (for example new `AGENTS.md` settings) only if the user wants them.

## 5. Verify and commit

1. Run `backlog check` and `git diff --check`; fix any inconsistency. No closing gate is needed unless the migration touched product code, which it should not.
2. Check that the references to `PROCESS §N` and `process/<name> §N` in `AGENTS.md`, `README.md` and `docs/` still exist.
3. Show the user `git status --short` and a summary of the diff.
4. Create exactly one commit on `main` with all the changes: `chore(template): adopt template v<target>` (description in the project language), the body listing the releases adopted and the migrations run.
5. Remove `<tmp>`.
6. Ask the user whether to push. Only on confirmation, and if `main` has an upstream, run `git push`; if it is rejected because the upstream moved, run `git pull --rebase`, `backlog check` and push again; on a conflict run `git rebase --abort`, keep the commit and report.

Report to the user: the versions (from → to), the files changed, deleted or kept as deviations, the migrations run, the items and branches still on the previous process, the commit and the push result.
