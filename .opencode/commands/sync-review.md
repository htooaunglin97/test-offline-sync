---
description: Review sync-related changes against FieldSync's offline-sync invariants
agent: coach
---

Use the `fieldsync-reviewer` subagent to review $ARGUMENTS (default: the current uncommitted diff) against FieldSync's synchronization design.

The reviewer must read `docs/ARCHITECTURE.md` §8.2, §8.5–§8.14, §9, §10, §13, and §19, and check sync invariants, idempotency, transaction and lock boundaries, cursor/order correctness, tombstones, authorization, and test coverage. It must not edit files.

Do not edit anything yourself. Present the reviewer's findings in plain language, explain the most important one, and tell me what to inspect or test myself.
