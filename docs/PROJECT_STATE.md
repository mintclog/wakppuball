# WakppuBall Project State

Last updated: 2026-08-22

## Repository

- GitHub: `mintclog/wakppuball`
- Default branch: `main`
- Shared-work branch: `codex/chatgpt-sync`
- Published baseline before this setup: `33d93f3` (`Initial commit`)

## Product Summary

WakppuBall is an Android app that detects hand gestures with the front camera and lets the user squeeze, rotate, and break a 3D wax ball. Camera frames and selected images are intended to remain on-device.

## Shared Workflow

- GitHub stores the code state that ChatGPT and Codex can both inspect.
- This document records verified implementation status and active context.
- `docs/DECISIONS.md` records why durable choices were made.
- `docs/TODO.md` records concrete unfinished work.
- A ChatGPT or Codex conversation is not a source of truth unless its outcome is committed to the repository.

## Current Git State

The local working tree contains substantial Android source, resource, test, documentation, web, and tooling changes made after the initial commit. Those existing changes were intentionally excluded from the synchronization-setup commit because they have not yet been reviewed and grouped into logical commits.

Notable items requiring classification before publication:

- Android source and resource changes
- New unit tests and GitHub workflow files
- New documentation and web files
- Generated package-manager data under `.pnpm-store/`
- Generated release output under `app/release/`
- A deleted tracked release ZIP under `releases/`

Until those paths are reviewed, GitHub does not represent the full local implementation state.

## How to Hand Off Work

After pushing a change, provide the branch or commit explicitly:

```text
Review mintclog/wakppuball at <branch-or-commit>.
Read docs/PROJECT_STATE.md, docs/DECISIONS.md, and docs/TODO.md first.
```

After implementation, report:

1. Implemented behavior
2. Changed files
3. Commands actually run and their results
4. Known issues or unverified behavior
5. Commit hash and branch

## Known Risks

- The large uncommitted working tree can accidentally produce a mixed commit.
- Release artifacts or local package caches can be published if paths are staged broadly.
- The deletion of the tracked release ZIP may be intentional or accidental and must be confirmed.
- The current local app changes have not been validated as part of this synchronization setup.
