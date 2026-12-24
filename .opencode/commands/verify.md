---
description: Run FieldSync tests and production build, then report results
agent: coach
---

Run the repository checks from the project root using the allowed commands: `make test-backend` and `make test-frontend`. Run them separately so failures are clear.

Do not start the dev stack, modify files, or run any git write command. If a command needs approval or is blocked, report that instead of working around it.

Report exactly:

1. The commands run.
2. Pass/fail counts and failing test names with the relevant error excerpt.
3. The frontend production bundle size and whether budgets pass.
4. Whether the working tree is still clean after the checks.

If everything passes, state that clearly. End by suggesting the smallest next verification step if something failed.
