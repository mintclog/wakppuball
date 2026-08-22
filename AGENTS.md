# Repository Instructions

## Project

- Name: WakppuBall (`왁뿌볼`)
- Platform: Android
- Purpose: Detect hand gestures on-device and interact with a 3D wax ball.

## Start of Work

Before changing code, read:

1. `docs/PROJECT_STATE.md`
2. `docs/DECISIONS.md`
3. `docs/TODO.md`

Inspect the relevant implementation and the current Git diff before editing.

## Development Rules

- Preserve existing behavior, architecture, style, and public APIs unless the task requires a change.
- Prefer the smallest correct change. Avoid unrelated refactors and dependencies.
- Do not delete files or change schemas, package versions, build configuration, or signing configuration without explaining the risk first.
- Never read, edit, stage, or publish secrets, signing keys, tokens, credentials, `.env` contents, or local deployment configuration.
- Do not claim a test passed unless the command was run and its result was observed.
- Keep user changes intact when the working tree is dirty.

## Git Rules

- Work on a feature branch instead of committing directly to `main`.
- Stage only explicitly reviewed paths. Do not use `git add .`, `git add -A`, or `git add --all`.
- Do not commit generated build output, package-manager stores, APK/AAB files, or signing material.
- Keep commits focused and record the commit hash in the handoff when work is published.

## Shared Project Memory

After a meaningful completed change:

- Update `docs/PROJECT_STATE.md` with the verified current state.
- Update `docs/TODO.md` by completing or adding concrete follow-up work.
- Update `docs/DECISIONS.md` only when a durable product or technical decision is made.

These files are the shared handoff context for ChatGPT and Codex. Code and test results remain the source of truth.
