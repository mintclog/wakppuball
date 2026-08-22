# Project Decisions

## D-001: Use GitHub as the Shared Bridge

- Date: 2026-08-22
- Status: Accepted

### Decision

Use the `mintclog/wakppuball` GitHub repository as the shared code and project-memory bridge between ChatGPT and Codex.

### Reason

Chat conversations are separate and can omit local code state. A pushed branch or commit gives both tools an explicit, reviewable snapshot.

### Consequence

Local-only changes are not considered shared until they are reviewed, committed, and pushed.

## D-002: Keep Durable Context in Repository Documents

- Date: 2026-08-22
- Status: Accepted

### Decision

Use three documents with separate responsibilities:

- `PROJECT_STATE.md`: verified current state and handoff context
- `DECISIONS.md`: durable product and technical decisions with reasons
- `TODO.md`: concrete unfinished work

### Reason

Separating current state, rationale, and tasks reduces stale or duplicated context.

## D-003: Publish Through Focused Feature-Branch Commits

- Date: 2026-08-22
- Status: Accepted

### Decision

Create feature branches from `main`, stage only reviewed paths, and keep generated artifacts out of commits.

### Reason

The current working tree contains unrelated and generated files. Selective staging protects existing work and makes ChatGPT review reliable.
