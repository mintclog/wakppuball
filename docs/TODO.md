# Project TODO

Last updated: 2026-08-22

## Synchronization Setup

- [x] Confirm the local GitHub remote.
- [x] Confirm ChatGPT/Codex GitHub access to `mintclog/wakppuball`.
- [x] Create the `codex/chatgpt-sync` feature branch.
- [x] Add repository instructions and shared project-memory documents.
- [x] Push the synchronization-setup commit and verify the remote branch.

## Review Before Publishing Existing Local Work

- [ ] Review every modified and untracked path and identify the intended feature scope.
- [ ] Confirm whether deletion of the tracked release ZIP under `releases/` is intentional.
- [ ] Keep `.pnpm-store/` out of Git.
- [ ] Keep `app/release/` APK/AAB output out of Git.
- [ ] Review the existing `.gitignore` modifications before committing them.
- [ ] Split the Android, audio, test, documentation, web, and tooling work into logical commits.
- [ ] Run the relevant build, unit tests, and lint checks before reporting the work as validated.
- [ ] Update `docs/PROJECT_STATE.md` with verified feature status after those commits are published.

## Recurring Handoff Checklist

- [ ] Update project state after meaningful completed work.
- [ ] Record durable decisions with their reasons.
- [ ] Remove completed tasks and add concrete follow-ups.
- [ ] Include the pushed branch and commit hash in the handoff.
